package osrsps.game

import io.github.oshai.kotlinlogging.KotlinLogging
import net.rsprot.protocol.game.outgoing.misc.player.MessageGame
import net.rsprot.protocol.message.OutgoingGameMessage
import osrsps.game.dialogue.DialogueText
import osrsps.game.script.Op
import osrsps.game.script.OpTarget
import osrsps.game.script.ScriptRunner
import osrsps.game.zone.ZoneObj
import osrsps.game.zone.Zones
import osrsps.map.CollisionFlag
import osrsps.map.CollisionMap
import osrsps.map.LocShape
import osrsps.map.Reach
import osrsps.map.RouteTarget

private val logger = KotlinLogging.logger {}

/**
 * An item spawn: [count] of obj [id] on a tile for anyone to take, back [respawnTicks] after it is taken on an empty
 * world. See [GroundObjs.respawnDelay] for how a busier world shortens that.
 */
data class ObjSpawn(val id: Int, val count: Int, val x: Int, val z: Int, val level: Int, val respawnTicks: Int = GroundObjs.DEFAULT_RESPAWN_TICKS) {
    init {
        require(id >= 0 && count >= 1) { "Bad obj spawn $id x $count" }
        require(respawnTicks >= 1) { "An obj spawn needs a respawn time of at least 1 tick, not $respawnTicks" }
    }
}

/**
 * Items on the ground: dropping them from the inventory, walking to them and taking them, the timers that turn a drop
 * public and make it disappear, and item spawns that come back after they are taken. What each client is sent is
 * [Zones]' business.
 *
 * Timers count down once a tick, in [process], before any player's input. So a drop made during tick T turns public at
 * the start of tick T + 100. Which phase of the tick live runs them in is not known.
 */
class GroundObjs(
    private val zones: Zones,
    private val objTypes: ObjTypes,
    private val scripts: ScriptRunner,
    private val collision: CollisionMap,
    /** Whether the player with this save key is in the world, a dropped connection waiting to reconnect included. */
    private val isOnline: (String) -> Boolean,
    /** Players in the world, for respawn times. */
    private val population: () -> Int,
    /** Called after a player takes an obj another player (this save key) put down, to save them both. */
    private val handedOver: (Player, String) -> Unit = { _, _ -> },
    /** Called after a player takes an obj a player (this save key, perhaps their own) put down, before [handedOver]. */
    private val taken: (Player, String, ZoneObj) -> Unit = { _, _, _ -> },
    /** Each player's words for the game messages ([GameLines]). */
    private val words: (Player) -> DialogueText = { DialogueText.NONE },
    /** Whether what the player drops now stays theirs alone, never turning public: a raid member down. */
    private val dropsStayPrivate: (Player) -> Boolean = { false },
    /** Where a take goes instead of the inventory, when it all fits there: an open looting bag in the Wilderness. */
    private val takeInto: (Player, ObjType, Int) -> Inventory? = { _, _, _ -> null },
    private val send: (Player, OutgoingGameMessage) -> Unit = { player, message -> player.session.queue(message) },
) {
    /** Objs whose timers are running, in the order they were put down. */
    private val timed = LinkedHashSet<ZoneObj>()

    /** The spawn each spawned obj came from. */
    private val spawned = HashMap<ZoneObj, ObjSpawn>()

    private class Respawn(val spawn: ObjSpawn, var ticksLeft: Int)

    private val respawns = ArrayList<Respawn>()

    /** The item spawns, for tests and commands. */
    val spawns: List<ObjSpawn> get() = spawnList

    private val spawnList = ArrayList<ObjSpawn>()

    /** Puts [spawn]'s obj on the ground now, for everyone, and brings it back each time it is taken. */
    fun addSpawn(spawn: ObjSpawn) {
        val type = requireNotNull(objTypes[spawn.id]) { "No obj type ${spawn.id} for $spawn" }
        require(type.stackable || spawn.count == 1) { "$spawn: only stackable objs can spawn more than one to a stack" }
        spawnList += spawn
        makeRoom(spawn.x, spawn.z, spawn.level, 1, owner = null)
        placeSpawn(spawn)
    }

    private fun placeSpawn(spawn: ObjSpawn) {
        val obj = ZoneObj(spawn.id, spawn.count, spawn.x, spawn.z, spawn.level)
        zones.addObj(obj)
        spawned[obj] = spawn
    }

    /**
     * Drops the whole stack in [slot] on the player's tile. It is theirs alone for [DROP_PRIVATE_TICKS], then everyone's
     * if it can be traded, and it disappears [DROP_DESPAWN_TICKS] after the drop. An untradeable item never turns
     * public, and its timer stands still while its owner is logged out (wiki, Drop).
     *
     * The warning before dropping a valuable item is [DropWarnings]'s. Not built: the Wilderness rules, and items placed
     * on tables.
     */
    fun drop(player: Player, slot: Int): ZoneObj? {
        val held = player.inventory[slot] ?: return null
        val type = objTypes[held.id] ?: run {
            logger.warn { "${player.username} dropped unknown obj ${held.id}" }
            return null
        }
        // A raid member down keeps their drops to themselves (exploit review round 18, R18A-1), or a standing friend could
        // pick up everything a death RAID-2 makes of getting out was to take. Guessed: live's raid rules aren't known.
        val neverPublic = !type.tradeable || dropsStayPrivate(player)
        if (!fitsOnTile(type, held.count, player.x, player.z, player.level, player.saveKey, neverPublic)) {
            message(player, words(player)[GameLines.TILE_FULL])
            return null
        }
        player.inventory.remove(slot)
        player.sound(SOUND_PUT_DOWN)
        return addPrivate(type, held.count, player.x, player.z, player.level, player.saveKey, DROP_PRIVATE_TICKS, DROP_DESPAWN_TICKS, neverPublic = neverPublic)
    }

    /**
     * Puts [count] of [type] in [player]'s inventory, and what doesn't fit on their tile as if they had dropped it: for
     * items content hands over. Guessed: what live does with a full inventory differs from one NPC to the next.
     */
    fun give(player: Player, type: ObjType, count: Int) {
        val added = player.inventory.add(type, count)
        if (added < count) {
            addPrivate(type, count - added, player.x, player.z, player.level, player.saveKey, DROP_PRIVATE_TICKS, DROP_DESPAWN_TICKS)
        }
    }

    /**
     * Puts [count] of [type] down for [owner] (a save key) alone, turning public after [privateTicks] unless
     * [neverPublic], and gone after [despawnTicks] (or never, with [ZoneObj.NEVER]). Drops, and later NPC loot, come
     * through here.
     *
     * A stackable obj lands on [owner]'s private stack of the same item on that tile, if there is one, as RSMod does,
     * and the stack keeps its timers. Guessed: live may restart them, but ObjCount carries no times, so the client would
     * then count down the old ones anyway. Anything else goes down one per obj. With [merge] false it never joins a
     * stack, so it keeps timers of its own, as a PvP death's loot does. [droppedBy] is whose it was, [owner] by default.
     */
    fun addPrivate(
        type: ObjType,
        count: Int,
        x: Int,
        z: Int,
        level: Int,
        owner: String,
        privateTicks: Int,
        despawnTicks: Int,
        neverPublic: Boolean = !type.tradeable,
        droppedBy: String = owner,
        merge: Boolean = true,
    ): ZoneObj {
        require(count >= 1) { "Can't put $count of $type on the ground" }
        val stack = if (merge) stackFor(type, count, x, z, level, owner, neverPublic) else null
        if (stack != null) {
            zones.setObjCount(stack, stack.count + count)
            return stack
        }
        val pieces = if (type.stackable) 1 else count
        require(pieces <= MAX_SPLIT) { "Won't put $count separate ${type.name} on one tile" }
        makeRoom(x, z, level, pieces, owner)
        var last: ZoneObj? = null
        repeat(pieces) {
            val obj = ZoneObj(
                type.id, if (type.stackable) count else 1, x, z, level, owner = owner, droppedBy = droppedBy,
                ticksUntilPublic = privateTicks, ticksUntilDespawn = despawnTicks, neverPublic = neverPublic,
            )
            zones.addObj(obj)
            timed += obj
            last = obj
        }
        return last!!
    }

    /** Puts [count] of [type] down for everyone, gone after [despawnTicks] or never. Non-stackable objs go down one each. */
    fun addPublic(type: ObjType, count: Int, x: Int, z: Int, level: Int, despawnTicks: Int = ZoneObj.NEVER, droppedBy: String? = null): List<ZoneObj> {
        require(count >= 1) { "Can't put $count of $type on the ground" }
        val pieces = if (type.stackable) 1 else count
        require(pieces <= MAX_SPLIT) { "Won't put $count separate ${type.name} on one tile" }
        makeRoom(x, z, level, pieces, owner = null)
        return List(pieces) {
            val obj = ZoneObj(type.id, if (type.stackable) count else 1, x, z, level, droppedBy = droppedBy, ticksUntilDespawn = despawnTicks)
            zones.addObj(obj)
            if (despawnTicks != ZoneObj.NEVER) timed += obj
            obj
        }
    }

    /** [owner]'s private stack of [type] on the tile that [count] more would join, or null if there is none. */
    private fun stackFor(type: ObjType, count: Int, x: Int, z: Int, level: Int, owner: String, neverPublic: Boolean): ZoneObj? {
        if (!type.stackable) return null
        return zones.objsAt(x, z, level).firstOrNull {
            it.id == type.id && it.owner == owner && it.neverPublic == neverPublic && it.count.toLong() + count <= Int.MAX_VALUE
        }
    }

    /** Whether [owner] dropping [count] of [type] on the tile stays within [MAX_PER_TILE]. */
    /** Whether [count] of [type], [owner]'s, fits on a tile without [makeRoom] taking anything off it, as [addPrivate] would put it. */
    fun fits(type: ObjType, count: Int, x: Int, z: Int, level: Int, owner: String): Boolean =
        fitsOnTile(type, count, x, z, level, owner, !type.tradeable)

    private fun fitsOnTile(type: ObjType, count: Int, x: Int, z: Int, level: Int, owner: String, neverPublic: Boolean): Boolean {
        if (stackFor(type, count, x, z, level, owner, neverPublic) != null) return true
        return zones.objsAt(x, z, level).size + (if (type.stackable) 1 else count) <= MAX_PER_TILE
    }

    /**
     * Removes the oldest objs on a tile until [pieces] more fit within [MAX_PER_TILE]. Guessed: the Wiki gives the limit
     * but not what happens past it; a player's own drop is refused instead ([drop]), so this only acts on loot, ammo and
     * content putting objs down on a full tile.
     *
     * Only objs anyone could take, or [owner]'s own, make room: another player's private drop is never pushed off, so
     * a gift, loot or ammo brought down on purpose can't delete it (the second exploit review, 29 Oct 2026). When that
     * isn't enough, the tile goes over the limit by what is left. That is bounded: each owner's next obj there pushes
     * off their own first, and zone packets are split to fit ([osrsps.game.zone.Zones]).
     */
    private fun makeRoom(x: Int, z: Int, level: Int, pieces: Int, owner: String?) {
        val objs = zones.objsAt(x, z, level)
        val over = objs.size + pieces - MAX_PER_TILE
        if (over <= 0) return
        // A loot key on the floor holds a whole kill's loot: never pushed off (exploit review R71A-3).
        val taken = objs.filter { (it.owner == null || it.owner == owner) && it.id !in osrsps.game.content.LootKeys.KEYS }.take(over)
        logger.info { "Tile $x, $z, $level is full; removing its ${taken.size} oldest objs that may go, of $over" }
        taken.forEach(::remove)
    }

    /** Removes everything on a tile. Spawns there come back as if taken. Returns how many objs went. */
    fun clear(x: Int, z: Int, level: Int): Int {
        val objs = zones.objsAt(x, z, level)
        objs.forEach(::remove)
        return objs.size
    }

    /**
     * Forgets every obj, timer and spawn on the tiles from [fromX], [fromZ] to [toX], [toZ], sending nothing: for an
     * instance's area at its end, when nobody is left to see it. The objs themselves go with the area's zones
     * ([Zones.forgetArea]), which the caller clears after this.
     */
    fun forgetArea(fromX: Int, fromZ: Int, toX: Int, toZ: Int) {
        fun inArea(x: Int, z: Int) = x in fromX..toX && z in fromZ..toZ
        timed.removeIf { inArea(it.x, it.z) }
        spawned.keys.removeIf { inArea(it.x, it.z) }
        respawns.removeIf { inArea(it.spawn.x, it.spawn.z) }
        spawnList.removeIf { inArea(it.x, it.z) }
    }

    /** Takes [obj] off the ground, as content using it up does. Returns false if it was already gone. */
    fun remove(obj: ZoneObj): Boolean {
        if (!zones.removeObj(obj)) return false
        timed -= obj
        spawned.remove(obj)?.let { respawns += Respawn(it, respawnDelay(it)) }
        return true
    }

    /**
     * Uses one of [obj] where it lies for [player], as laying a trap from the floor does: like [take], it must still be
     * there for them, and a drop another player put down counts as handed over ([handedOver] saves the dropper). The
     * raid's supply count ([taken]) doesn't apply: nothing is used where it lies in an instance.
     */
    fun useOne(player: Player, obj: ZoneObj): Boolean {
        if (!zones.hasObj(obj) || !obj.visibleTo(player.saveKey)) return false
        val dropper = obj.droppedBy
        if (!removeOne(obj)) return false
        if (dropper != null && dropper != player.saveKey) handedOver(player, dropper)
        return true
    }

    /**
     * Takes one of [obj] off the ground: the whole obj when it is the last, else one off its stack (a Hunter trap laid
     * from a stack its owner dropped there). Returns false if it was already gone.
     */
    fun removeOne(obj: ZoneObj): Boolean {
        if (!zones.hasObj(obj)) return false
        if (obj.count <= 1) return remove(obj)
        zones.setObjCount(obj, obj.count - 1)
        return true
    }

    /**
     * How long [spawn] takes to come back: the wiki's ⌊BaseRate × (4000 − Population) / 4000⌋ (Item spawn), with the
     * players in the world as the population, counted when it is taken. At least a tick.
     */
    fun respawnDelay(spawn: ObjSpawn): Int {
        val players = population().coerceIn(0, MAX_POPULATION)
        return (spawn.respawnTicks.toLong() * (MAX_POPULATION - players) / MAX_POPULATION).toInt().coerceAtLeast(1)
    }

    /** Runs a tick of the timers: objs turning public, disappearing, and spawns coming back. */
    fun process() {
        val iterator = timed.iterator()
        while (iterator.hasNext()) {
            val obj = iterator.next()
            if (!zones.hasObj(obj)) {
                iterator.remove()
                continue
            }
            val owner = obj.owner
            // Wiki (Drop): an untradeable item's timer pauses while its owner is logged out.
            val paused = owner != null && obj.neverPublic && !isOnline(owner)
            if (obj.ticksUntilDespawn != ZoneObj.NEVER && !paused && --obj.ticksUntilDespawn <= 0) {
                iterator.remove()
                remove(obj)
                continue
            }
            // After the despawn count, so the others are sent the time that is really left.
            if (owner != null && !obj.neverPublic && --obj.ticksUntilPublic <= 0) zones.revealObj(obj)
        }
        val waiting = respawns.iterator()
        while (waiting.hasNext()) {
            val respawn = waiting.next()
            if (--respawn.ticksLeft > 0) continue
            val spawn = respawn.spawn
            if (zones.objsAt(spawn.x, spawn.z, spawn.level).size >= MAX_PER_TILE) {
                // Guessed: a spawn waits for room on a full tile rather than pushing a player's drop off it.
                respawn.ticksLeft = 0
                continue
            }
            waiting.remove()
            placeSpawn(spawn)
        }
    }

    /** Whether an obj [id] that [player] dropped (or was dropped for them) still lies anywhere, private or public. */
    fun hasDropped(player: Player, id: Int): Boolean = timed.any { it.id == id && it.droppedBy == player.saveKey && zones.hasObj(it) }

    /** The objs [player] can see on a tile, oldest first. */
    fun visibleAt(player: Player, x: Int, z: Int, level: Int): List<ZoneObj> =
        zones.objsAt(x, z, level).filter { it.visibleTo(player.saveKey) }

    /** The obj [player] means by a click on [id] on a tile: guessed to be the oldest one they can see there. */
    fun find(player: Player, id: Int, x: Int, z: Int, level: Int): ZoneObj? =
        visibleAt(player, x, z, level).firstOrNull { it.id == id }

    /** The item spawn [obj] came from, or null if it wasn't spawned. */
    fun spawnOf(obj: ZoneObj): ObjSpawn? = spawned[obj]

    /** Respawns that are waiting, as (spawn, ticks left), for commands and tests. */
    fun pendingRespawns(): List<Pair<ObjSpawn, Int>> = respawns.map { it.spawn to it.ticksLeft }

    /**
     * A click on [option] (1 to 5) of obj [id] on a tile. Returns the interaction to walk to it with, or null when the
     * player can't see such an obj there or it has no such option: the client was behind, so the click is dropped.
     */
    fun click(player: Player, id: Int, x: Int, z: Int, option: Int): GroundObjInteraction? {
        val type = objTypes[id] ?: return null
        if (option !in 1..5 || type.ops.getOrNull(option - 1) == null) {
            logger.info { "${player.username} sent op $option on $type on the ground, which has no such option" }
            return null
        }
        if (find(player, id, x, z, player.level) == null) return null
        return GroundObjInteraction(id, x, z, player.level, option)
    }

    /**
     * Runs option [option] on [obj] again from the next tick's movement phase, as RS2's `p_opobj` does: the way lighting
     * logs keeps going. As for a loc ([osrsps.game.loc.LocInteractions.repeat]), anything that replaces the player's
     * interaction ends it, and so does the obj going. The handler gets an [Op] with [Op.repeat] set.
     */
    fun repeat(player: Player, obj: ZoneObj, option: Int) {
        player.interaction = GroundObjInteraction(obj.id, obj.x, obj.z, obj.level, option, repeat = true)
    }

    /**
     * Walking to obj [id] on [x], [z] to use [option] on it. An obj on a tile the player can walk on is reached by
     * standing on it; one on a tile they can't (a table) from any tile beside it with no wall between, as a 1x1 ground
     * decoration is (see [Reach]). Inferred from how items on tables work on live and RSMod's reach rule, not measured.
     */
    inner class GroundObjInteraction(
        val id: Int,
        val x: Int,
        val z: Int,
        val level: Int,
        val option: Int,
        /** Set by [repeat]: the handler asked to run again, the player didn't click. */
        val repeat: Boolean = false,
    ) : Interaction {
        /** Where the route goes; decided at the click, so a table put down meanwhile doesn't move it. */
        val target: RouteTarget =
            if (collision[x, z, level] and CollisionFlag.BLOCK_WALK == 0) RouteTarget.tile(x, z)
            else RouteTarget.loc(x, z, LocShape.GROUND_DECOR, 0, 1, 1, 0)

        override fun tryInteract(player: Player): Boolean {
            if (player.level != level) return true
            // Guessed: an obj that vanished while the player walked to it just ends the walk, with no message. A
            // re-running action on it (lighting logs someone took) stops its animation, as for a loc.
            val obj = find(player, id, x, z, level) ?: return true.also { if (repeat) player.anim(-1) }
            if (!Reach.reached(collision, level, player.x, player.z, target)) return false
            player.waypoints.clear()
            run(player, obj, option, far = player.x != x || player.z != z, repeat = repeat)
            return true
        }
    }

    /**
     * The player reached [obj]: the content handler for [option] runs if there is one, else Take for op3. Taking from
     * beside the tile waits a tick, then plays human_pickuptable (seq 832), as RSMod does (rev 233).
     */
    private fun run(player: Player, obj: ZoneObj, option: Int, far: Boolean, repeat: Boolean = false) {
        if (scripts.trigger(player, Op(OpTarget.GROUND_OBJ, obj.id, option, groundObj = obj, repeat = repeat))) return
        if (option != TAKE_OPTION) {
            message(player, words(player)[GameLines.NOTHING_INTERESTING])
            return
        }
        if (!far) {
            take(player, obj)
            return
        }
        val type = objTypes[obj.id] ?: return
        if (takeInto(player, type, obj.count) == null && !fits(player.inventory, type, obj.count)) {
            message(player, words(player)[GameLines.NO_SPACE])
            return
        }
        scripts.start(player) {
            delay(1)
            player.anim(ANIM_PICKUP_TABLE)
            take(player, obj)
        }
    }

    /**
     * Takes [obj] into [player]'s inventory if it fits. Returns false, after telling them why, if it doesn't or is gone.
     * Messages are RSMod's (rev 233), not checked against live.
     */
    fun take(player: Player, obj: ZoneObj): Boolean {
        if (!zones.hasObj(obj) || !obj.visibleTo(player.saveKey)) {
            message(player, words(player)[GameLines.TOO_LATE])
            return false
        }
        val type = objTypes[obj.id] ?: return false
        val into = takeInto(player, type, obj.count) ?: player.inventory
        if (!fits(into, type, obj.count)) {
            message(player, words(player)[GameLines.NO_SPACE])
            return false
        }
        remove(obj)
        into.add(type, obj.count)
        // Guessed: only a take that worked makes the sound; RSMod plays it before checking.
        player.sound(SOUND_PICK)
        // Whose it was, not who can see it: a drop has no owner left once it has turned public.
        val dropper = obj.droppedBy
        if (dropper != null) taken(player, dropper, obj)
        if (dropper != null && dropper != player.saveKey) handedOver(player, dropper)
        return true
    }

    /**
     * Takes at most [count] of [obj] for [player] and destroys the rest of its stack, as scroll boxes past their tier's
     * cap are on pickup. Like [take], it must still be there for them; a [count] of 0 only destroys it. Returns false,
     * after telling them why, if nothing happened.
     */
    fun takeUpTo(player: Player, obj: ZoneObj, count: Int): Boolean {
        if (!zones.hasObj(obj) || !obj.visibleTo(player.saveKey)) {
            message(player, words(player)[GameLines.TOO_LATE])
            return false
        }
        if (count <= 0) return remove(obj)
        val type = objTypes[obj.id] ?: return false
        if (!fits(player.inventory, type, minOf(count, obj.count))) {
            message(player, words(player)[GameLines.NO_SPACE])
            return false
        }
        if (count < obj.count) zones.setObjCount(obj, count)
        return take(player, obj)
    }

    /** Whether all of [count] of [type] would go into [inventory]. */
    fun fits(inventory: Inventory, type: ObjType, count: Int): Boolean {
        if (!type.stackable) return inventory.freeSlots >= count
        val have = inventory.count(type.id)
        if (have > 0) return have + count <= Inventory.MAX_STACK
        return inventory.freeSlots > 0
    }

    private fun message(player: Player, text: String) = send(player, MessageGame(CHATTYPE_GAMEMESSAGE, text))

    companion object {
        /** Wiki (Drop, Dropped items): a drop is the dropper's alone for 60 seconds. */
        const val DROP_PRIVATE_TICKS = 100

        /**
         * Wiki (Drop): a tradeable drop turns public after 60 seconds and disappears 120 seconds later; an untradeable
         * one disappears after 180 seconds. Both are 3 minutes from the drop. The Dropped items page gives 200 ticks for
         * tradeable monster drops instead: see [LOOT_DESPAWN_TICKS].
         */
        const val DROP_DESPAWN_TICKS = 300

        /** Wiki (Dropped items): tradeable monster drops stay 200 ticks. For NPC loot, later. */
        const val LOOT_DESPAWN_TICKS = 200

        /** Guessed, as RSMod's default: the wiki gives no respawn times, and each spawn should set its own. */
        const val DEFAULT_RESPAWN_TICKS = 100

        /** Synths put_down and pick2 and seq human_pickuptable, by RSMod's rev 233 symbol names. */
        const val SOUND_PUT_DOWN = 2739
        const val SOUND_PICK = 2582
        const val ANIM_PICKUP_TABLE = 832

        /** Take is op3 for every obj on the ground, as the cache's default ground options have it. */
        const val TAKE_OPTION = 3

        /** The wiki's respawn formula counts players out of 4,000; a full world (2,000) halves the time. */
        private const val MAX_POPULATION = 4000

        /**
         * Wiki (Drop): 128 different items fit on one tile. What live does past that isn't known, so this only stops
         * one call putting down more than that many separate objs.
         */
        const val MAX_SPLIT = 128

        /**
         * Objs on one tile at most, a stack counting as one: OSRS Wiki, Drop ("The limit to the number of different items
         * that can fit on one game tile is 128"). It also keeps a zone's full resend within reach of its packets.
         */
        const val MAX_PER_TILE = 128

        private const val CHATTYPE_GAMEMESSAGE = 0
    }
}
