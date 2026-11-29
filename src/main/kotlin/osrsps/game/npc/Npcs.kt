package osrsps.game.npc

import osrsps.game.GameRandom
import osrsps.game.NpcType
import osrsps.game.Player
import osrsps.map.CollisionFlag
import osrsps.map.CollisionMap
import osrsps.map.Reach
import osrsps.map.Steps
import osrsps.map.Tile
import kotlin.math.abs
import kotlin.math.sign

/**
 * Every NPC in the world, and how they move: wandering near their spawn, walking a patrol, or following a player or
 * another NPC, one tile a tick. An NPC busy with a player ([Npc.engagedWith]) stands still, unless it
 * is fighting someone ([Npc.target]).
 *
 * From the OSRS Wiki ("Wander radius", "Pathfinding"): an NPC picks a tile inside the square of its wander radius
 * around its spawn, then walks to it, and it does so even if something has taken it outside that square. NPCs walk
 * "naively": diagonally toward the tile, then straight once no diagonal is left.
 *
 * Guessed, not from the wiki or a recording, and marked where they are used: how often an idle NPC picks a new tile
 * ([WANDER_CHANCE]), which straight step it tries when the diagonal is blocked, that it gives up when no step is
 * possible, and that NPCs can't walk into each other.
 *
 * Every random roll comes from [random], one NPC at a time in index order, so a seed gives the same paths.
 * Only touched on the game thread.
 */
class Npcs(
    private val collision: CollisionMap,
    private val random: GameRandom,
) {
    private val npcs = arrayOfNulls<Npc>(MAX_NPCS)

    /** How many NPCs cover each tile, by [tileKey]. */
    private val occupied = HashMap<Int, Int>()

    val count: Int get() = npcs.count { it != null }

    /**
     * Every NPC, in index order, hidden ones too ([Npc.hidden]): for the engine's own loops (timers, effects, removal)
     * and admin commands. Anything that looks for an NPC to do something with asks [inPlay] or [near].
     */
    val all: Sequence<Npc> get() = npcs.asSequence().filterNotNull()

    /**
     * The NPCs in play, in index order: every one that isn't hidden. What content asks when it looks an NPC up by type
     * or place (a gate's guard, a stall's owner), so a hidden one is out of that too.
     */
    val inPlay: Sequence<Npc> get() = all.filter { !it.hidden }

    operator fun get(index: Int): Npc? = npcs.getOrNull(index)

    /** Puts a new NPC in the world at its spawn on [tick]. Returns null when every slot is taken. */
    fun add(spawn: NpcSpawn, tick: Long = 0): Npc? {
        // Index 0 is left free, as players leave theirs.
        val index = (1 until MAX_NPCS).firstOrNull { npcs[it] == null } ?: return null
        val npc = Npc(index, spawn)
        npc.spawnTick = tick
        npcs[index] = npc
        occupy(npc, 1)
        return npc
    }

    fun remove(npc: Npc) {
        if (npcs[npc.index] !== npc) return
        occupy(npc, -1)
        npcs[npc.index] = null
    }

    /**
     * Has [npc] follow [player] until [stopFollowing]: it walks after them and stops beside them, the way an NPC
     * chases its target in combat. It walks naively, as NPCs do (OSRS Wiki, "Pathfinding"), so a wall between them can
     * hold it up. It faces them while it follows. Pets trail a tile behind instead; that isn't modelled.
     */
    fun follow(npc: Npc, player: Player) {
        if (npc.hidden) return
        npc.following = player
        npc.destination = null
        // Busy with someone, it keeps facing them; release turns it to the player it follows.
        if (npc.engagedWith == null) npc.face(player)
    }

    fun stopFollowing(npc: Npc) {
        if (npc.following == null) return
        npc.following = null
        if (npc.engagedWith == null) npc.resetFace()
    }

    /**
     * Has [npc] follow [leader], another NPC, until [stopFollowingNpc], [leader] leaves the world or dies, or it gets
     * more than [FOLLOW_RANGE] tiles away: it walks after it as it would after a player and stops beside it, keeping
     * to its own [MoveRestrict]. A duckling follows a duck this way (RSMod's duck hunt, which ends in the follow mode).
     */
    fun followNpc(npc: Npc, leader: Npc) {
        require(leader !== npc) { "$npc can't follow itself" }
        if (npc.hidden) return
        npc.leader = leader
        npc.destination = null
    }

    fun stopFollowingNpc(npc: Npc) {
        npc.leader = null
    }

    /** Lets go of [player] everywhere: they left the world. NPCs following or busy with them go back to what they did. */
    fun forget(player: Player, stillBusy: (Player) -> Boolean = { true }) {
        for (npc in all) if (npc.following === player) stopFollowing(npc)
        leave(player, stillBusy)
    }

    /**
     * [player] turned to something else (walked off, clicked another NPC or a loc, teleported, left): NPCs busy with
     * them pass to their next waiting player who is [stillBusy], or go back to what they did, and they stop waiting on
     * any NPC.
     */
    fun leave(player: Player, stillBusy: (Player) -> Boolean = { true }) {
        for (npc in all) {
            npc.waiting.remove(player)
            if (npc.engagedWith === player) handOver(npc, npc.engagedTick, stillBusy)
        }
    }

    /** [npc] is busy with [player], from [tick]: it stops, faces them, and doesn't wander until [release]. */
    fun engage(npc: Npc, player: Player, tick: Long) {
        npc.waiting.remove(player)
        npc.engagedWith = player
        npc.engagedTick = tick
        npc.destination = null
        npc.face(player)
    }

    /** [player] used an option on [npc] while it was busy with someone else; it turns to them when that one is done. */
    fun wait(npc: Npc, player: Player) {
        if (npc.engagedWith !== player && player !in npc.waiting) npc.waiting += player
    }

    /**
     * [npc]'s player is done with it: the oldest waiting player who is [stillBusy] with it takes over from [tick], or,
     * with none, it goes back to what it was doing. Guessed, as live NPCs talk to several players at once.
     */
    fun handOver(npc: Npc, tick: Long, stillBusy: (Player) -> Boolean = { true }) {
        while (npc.waiting.isNotEmpty()) {
            val next = npc.waiting.removeAt(0)
            if (stillBusy(next)) {
                engage(npc, next, tick)
                return
            }
        }
        release(npc)
    }

    fun release(npc: Npc) {
        npc.waiting.clear()
        if (npc.engagedWith == null) return
        npc.engagedWith = null
        val following = npc.following
        if (following != null) npc.face(following) else npc.resetFace()
    }

    /**
     * Takes [npc] out of play where it stands ([Npc.hidden]): it leaves its tiles free, drops its walk, whoever it
     * followed and whoever it was busy with, and stands still till [show], whoever asks it to step or follow (a boss
     * fight's steps go on); only [teleport] moves it. What clients see and who was fighting it are
     * [osrsps.game.World.hide]'s. Returns false for one that is gone or hidden already.
     */
    fun hide(npc: Npc): Boolean {
        if (npcs[npc.index] !== npc || npc.hidden) return false
        occupy(npc, -1)
        npc.hidden = true
        npc.destination = null
        npc.following = null
        npc.leader = null
        npc.retreatingFrom = null
        release(npc)
        return true
    }

    /** Puts a hidden [npc] back into play on the tiles it stands on. Returns false for one that is gone or not hidden. */
    fun show(npc: Npc): Boolean {
        if (npcs[npc.index] !== npc || !npc.hidden) return false
        npc.hidden = false
        occupy(npc, 1)
        return true
    }

    /**
     * Moves [npc] straight to [x], [z] on [level] (its own unless given), as a fishing spot moves: the client draws it
     * there with no walk in between (NPC info's teleport with jump). Anything it was walking to is dropped.
     */
    fun teleport(npc: Npc, x: Int, z: Int, level: Int = npc.level) {
        if (npcs[npc.index] !== npc) return
        occupy(npc, -1)
        npc.x = x
        npc.z = z
        npc.level = level
        npc.destination = null
        occupy(npc, 1)
        npc.avatar?.teleport(npc.level, x, z, true)
    }

    /**
     * Whether [npc] could go [steps] steps of [dx], [dz] in a straight line from where it stands, as the map has it (walls
     * and blocked tiles; other NPCs aren't counted): for a charge that is never made into a wall (Brutus).
     */
    fun clearLine(npc: Npc, dx: Int, dz: Int, steps: Int): Boolean {
        val size = npc.type.size
        for (i in 0 until steps) {
            if (!Steps.canStep(collision, npc.level, npc.x + dx * i, npc.z + dz * i, dx, dz, size)) return false
        }
        return true
    }

    /**
     * The NPCs on [level] whose south-west tile is within [radius] tiles of [x], [z] on both axes: those in play
     * ([inPlay]), or with [hidden] the hidden ones too (::npcs lists them).
     */
    fun near(x: Int, z: Int, level: Int, radius: Int, hidden: Boolean = false): List<Npc> =
        (if (hidden) all else inPlay).filter { it.level == level && abs(it.x - x) <= radius && abs(it.z - z) <= radius }.toList()

    /**
     * Counts every NPC's freeze and freeze immunity down a tick. The world calls it at the start of the NPC phase, before
     * spells land and before [process], so a tick's spells, its movement and the next casts all see the same counts.
     */
    fun countDownFreezes() {
        for (npc in npcs) {
            if (npc == null) continue
            if (npc.freezeTicks > 0) {
                if (--npc.freezeTicks == 0) npc.freezeImmunityTicks = FREEZE_IMMUNITY_TICKS
            } else if (npc.freezeImmunityTicks > 0) {
                npc.freezeImmunityTicks--
            }
        }
    }

    /**
     * Shows [npc] as [type] for [ticks], then as its spawn's type again: its options, name and examine are the new
     * type's meanwhile, for every player (RSMod's npcChangeType; the NPC info's transformation block tells the client).
     * Its hitpoints and fight stay as they were.
     */
    fun transform(npc: Npc, type: NpcType, ticks: Int) {
        require(ticks > 0) { "a transformation of $ticks ticks" }
        npc.transformedTo = type
        npc.transformTicks = ticks
        npc.avatar?.extendedInfo?.transformation(type.id)
    }

    /** Counts every transformed NPC down a tick, changing back those whose time is up. Once a tick, with the freezes. */
    fun countDownTransforms() {
        for (npc in npcs) {
            if (npc == null || npc.transformedTo == null) continue
            if (--npc.transformTicks > 0) continue
            npc.transformedTo = null
            npc.avatar?.extendedInfo?.transformation(npc.spawn.type.id)
            npc.transformEnded?.invoke()
        }
    }

    /** One tick of movement for every NPC, in index order. */
    fun process() {
        for (npc in npcs) {
            // A hidden one stands where it is; a boss fight moves it with [teleport] if it should come back elsewhere.
            if (npc == null || npc.hidden) continue
            val frozen = npc.freezeTicks > 0
            val following = npc.following
            val fleeing = npc.retreatingFrom
            if (fleeing != null) {
                if (npc.holdTicks > 0) npc.holdTicks--
                if (!frozen) flee(npc, fleeing)
                continue
            }
            if (npc.holdTicks > 0) {
                // Being fought, it stands and faces its attacker, unless it fights back: then it chases them. Guessed.
                npc.holdTicks--
                if (following == null) continue
            } else if (npc.attacker != null && npc.target == null) {
                // The fight is over for it: nobody's any more, and it looks where it did before (guessed).
                npc.attacker = null
                if (npc.engagedWith == null) {
                    if (following != null) npc.face(following) else npc.resetFace()
                }
            }
            when {
                // Frozen, it stands; it can still hit whoever is beside it (OSRS Wiki, Freeze: movement only).
                frozen -> continue
                // Guessed: an NPC busy with a player doesn't move, even if it follows someone, unless it is fighting:
                // then it goes after its target, so one player's open dialogue can't pin it while another attacks it.
                npc.engagedWith != null && npc.target == null -> continue
                following != null -> chase(npc, following)
                // Fighting someone it isn't walking after (a caster or archer with them in range and sight): it stands
                // where it is rather than wandering off, and forgets any walk it had planned. Guessed.
                npc.target != null -> {
                    npc.destination = null
                    continue
                }
                npc.leader != null -> trail(npc, npc.leader!!)
                npc.spawn.patrol.isNotEmpty() -> patrol(npc)
                else -> wander(npc)
            }
            step(npc)
        }
    }

    /**
     * Freezes [npc] for [ticks]: it can't move this tick or the [ticks] - 1 after, and then can't be frozen again for the
     * [FREEZE_IMMUNITY_TICKS] it moves in after (OSRS Wiki, Freeze: 5 ticks, 3 seconds, of immunity after every bind
     * and ice spell). False, and nothing changes, while it is frozen or immune. Called from the combat phase, which
     * comes after [countDownFreezes] and before [process] in a tick, so the tick it is frozen on is its first tick
     * standing. Guessed: the NPC side of it works as the Wiki says
     * the player side does; the Wiki's freeze page is about players.
     */
    fun freeze(npc: Npc, ticks: Int): Boolean {
        require(ticks > 0) { "a freeze of $ticks ticks" }
        if (npc.freezeTicks > 0 || npc.freezeImmunityTicks > 0) return false
        npc.freezeTicks = ticks
        npc.destination = null
        return true
    }

    /**
     * One step after [target]. Beside them it stays put. Under them it steps out, trying west, east, south, then north
     * (guessed order). Otherwise it steps toward them, diagonally first, never onto their tile, so from a corner it
     * slides along to their side. Guessed: it gives up when the target is on another level or more than
     * [FOLLOW_RANGE] tiles away.
     */
    private fun chase(npc: Npc, target: Player) {
        val tooFar = !npc.huntsAnywhere && (abs(target.x - npc.x) > FOLLOW_RANGE || abs(target.z - npc.z) > FOLLOW_RANGE)
        if (target.level != npc.level || tooFar) {
            stopFollowing(npc)
            return
        }
        approach(npc, target.x, target.z)
    }

    /**
     * One step after [leader], as [chase] steps after a player, toward its south-west tile; it lets go of a leader that
     * has left the world, died, or is out of reach as a player would be. Guessed, as in [chase]: the give-up range.
     */
    private fun trail(npc: Npc, leader: Npc) {
        if (npcs[leader.index] !== leader || leader.outOfPlay || leader.level != npc.level ||
            abs(leader.x - npc.x) > FOLLOW_RANGE || abs(leader.z - npc.z) > FOLLOW_RANGE
        ) {
            stopFollowingNpc(npc)
            return
        }
        approach(npc, leader.x, leader.z)
    }

    /** One step toward the one-tile target at [targetX], [targetZ], or out from under it; see [chase]. */
    private fun approach(npc: Npc, targetX: Int, targetZ: Int) {
        val size = npc.type.size
        if (Reach.reachedEntity(collision, npc.level, npc.x, npc.z, size, targetX, targetZ, 1, 1)) return
        val (sx, sz) = if (npc.covers(targetX, targetZ)) {
            // The side that clears the target in the fewest steps; a 3x3 or bigger NPC can need several ticks.
            STEP_OUT.sortedBy { (dx, dz) -> stepsToClear(npc, dx, dz, targetX, targetZ) }.firstOrNull { (dx, dz) -> canStep(npc, dx, dz) }
                ?: return
        } else {
            // Toward the target from the nearest edge of the NPC, so a big NPC lines up with them.
            val dx = if (targetX < npc.x) -1 else if (targetX >= npc.x + size) 1 else 0
            val dz = if (targetZ < npc.z) -1 else if (targetZ >= npc.z + size) 1 else 0
            sequenceOf(dx to dz, dx to 0, 0 to dz)
                .filter { (sx, sz) -> sx != 0 || sz != 0 }
                .firstOrNull { (sx, sz) -> !overlaps(npc.x + sx, npc.z + sz, size, targetX, targetZ) && canStep(npc, sx, sz) }
                ?: return
        }
        // Fighting, it keeps within its max range of its spawn (OSRS Wiki, Retreat: almost always 7 tiles), standing
        // at the edge rather than stepping past it. Guessed that this is the same range a chasing NPC keeps to. An
        // unleashed one ([Npc.unleashed]) keeps to none.
        if (npc.target != null && !npc.unleashed && (abs(npc.x + sx - npc.spawn.x) > MAX_RANGE || abs(npc.z + sz - npc.spawn.z) > MAX_RANGE)) return
        move(npc, sx, sz)
    }

    /**
     * [npc] takes one step after [player] now, as a chase does ([follow]), whatever it is doing: for a boss whose fight
     * sets its pace, as Dreadnoth crawls a tile every two ticks (raid step 20a). Beside them it stays put.
     */
    fun stepTowards(npc: Npc, player: Player) {
        if (npcs[npc.index] !== npc || npc.hidden || npc.freezeTicks > 0 || player.level != npc.level) return
        approach(npc, player.x, player.z)
    }

    /**
     * [npc] takes one step toward the tile ([x], [z]) now, whatever it is doing, diagonally first and then along either
     * axis, as [step] walks to a destination: for a fight that walks its adds itself, as Xarth's corpses walk to him
     * (raid step 19b), fought or not. Frozen, blocked or there already, it stays.
     */
    fun stepToward(npc: Npc, x: Int, z: Int) {
        if (npcs[npc.index] !== npc || npc.hidden || npc.freezeTicks > 0) return
        val dx = (x - npc.x).sign
        val dz = (z - npc.z).sign
        val (sx, sz) = sequenceOf(dx to dz, dx to 0, 0 to dz)
            .filter { (sx, sz) -> sx != 0 || sz != 0 }
            .firstOrNull { (sx, sz) -> canStep(npc, sx, sz) }
            ?: return
        move(npc, sx, sz)
    }

    /**
     * One step away from [player], retreating ([osrsps.game.combat.MeleeCombat]): straight away diagonally first, then
     * along either axis, never past its max range of its spawn, standing when it can't. Guessed, as the Wiki says only
     * that it runs away within its max range.
     */
    private fun flee(npc: Npc, player: Player) {
        val dx = (npc.x - player.x).sign
        val dz = (npc.z - player.z).sign
        val steps = if (dx == 0 && dz == 0) STEP_OUT.asSequence() else sequenceOf(dx to dz, dx to 0, 0 to dz).filter { (sx, sz) -> sx != 0 || sz != 0 }
        val (sx, sz) = steps.firstOrNull { (sx, sz) ->
            abs(npc.x + sx - npc.spawn.x) <= MAX_RANGE && abs(npc.z + sz - npc.spawn.z) <= MAX_RANGE && canStep(npc, sx, sz)
        } ?: return
        move(npc, sx, sz)
    }

    /** Steps [npc] must take in direction [dx], [dz] (one of [STEP_OUT]) until it no longer covers the target's tile. */
    private fun stepsToClear(npc: Npc, dx: Int, dz: Int, targetX: Int, targetZ: Int): Int {
        val size = npc.type.size
        return when {
            dx < 0 -> npc.x + size - targetX
            dx > 0 -> targetX - npc.x + 1
            dz < 0 -> npc.z + size - targetZ
            else -> targetZ - npc.z + 1
        }
    }

    private fun overlaps(x: Int, z: Int, size: Int, tileX: Int, tileZ: Int) = tileX in x until x + size && tileZ in z until z + size

    private fun wander(npc: Npc) {
        val range = npc.spawn.wander
        // Rolls only for NPCs that can wander and are standing, so a still NPC never uses up a roll. Guessed.
        if (range == 0 || npc.destination != null) return
        // Guessed: 1 in 8 a tick, as the 2004Scape project's RS2 engine has it; not measured on OSRS.
        if (!random.chance(1, WANDER_CHANCE)) return
        val x = npc.spawn.x + random.between(-range, range)
        val z = npc.spawn.z + random.between(-range, range)
        if (x != npc.x || z != npc.z) npc.destination = Tile(x, z)
    }

    /**
     * The next stop is set once the last one is reached and its wait has passed: an NPC that arrives on tick t with a
     * wait of n stands from t + 1 to t + n and steps off on t + n + 1, as in RS2 (the 2004Scape project). Guessed: a
     * stop it gives up on, blocked, counts as reached, so it waits where it stopped and then heads for the next one.
     */
    private fun patrol(npc: Npc) {
        if (npc.destination != null) return
        if (npc.patrolWait > 0) {
            npc.patrolWait--
            return
        }
        val patrol = npc.spawn.patrol
        val stop = patrol[npc.patrolIndex]
        npc.destination = Tile(stop.x, stop.z)
        npc.patrolWait = stop.wait
        npc.patrolIndex = (npc.patrolIndex + 1) % patrol.size
    }

    /**
     * One step of [npc] towards [x], [z] now, as a walk would take it (diagonal first, then along x, then z): for a boss
     * fight that walks its boss to a tile while it is being fought, which [process] would otherwise hold still (Ocellus
     * going corner to corner, raid step 24a). False when it is there already or every way is blocked.
     */
    fun stepTo(npc: Npc, x: Int, z: Int): Boolean {
        if (npcs[npc.index] !== npc || npc.hidden || npc.freezeTicks > 0) return false
        npc.destination = Tile(x, z)
        val before = npc.x to npc.z
        step(npc)
        npc.destination = null
        return before != (npc.x to npc.z)
    }

    /** One naive step toward the destination. */
    private fun step(npc: Npc) {
        val target = npc.destination ?: return
        val dx = (target.x - npc.x).sign
        val dz = (target.z - npc.z).sign
        if (dx == 0 && dz == 0) {
            npc.destination = null
            return
        }
        // Guessed: with the diagonal blocked, the x step is tried before the z step.
        val (sx, sz) = sequenceOf(dx to dz, dx to 0, 0 to dz)
            .filter { (sx, sz) -> sx != 0 || sz != 0 }
            .firstOrNull { (sx, sz) -> canStep(npc, sx, sz) }
            ?: run {
                // Guessed: a blocked NPC gives up on the tile and picks another later.
                npc.destination = null
                return
            }
        move(npc, sx, sz)
        if (npc.x == target.x && npc.z == target.z) npc.destination = null
    }

    private fun move(npc: Npc, dx: Int, dz: Int) {
        occupy(npc, -1)
        npc.x += dx
        npc.z += dz
        occupy(npc, 1)
        npc.avatar?.walk(dx, dz)
    }

    /**
     * Whether [npc] can take one step of [dx], [dz]: the map allows it, its [MoveRestrict] does, and no other NPC stands
     * in the way.
     */
    fun canStep(npc: Npc, dx: Int, dz: Int): Boolean {
        if (npc.spawn.restrict == MoveRestrict.NOMOVE) return false
        val size = npc.type.size
        val blocked = npc.spawn.restrict == MoveRestrict.BLOCKED
        val block = if (blocked) CollisionFlag.BLOCK_WALK and CollisionFlag.FLOOR.inv() else CollisionFlag.BLOCK_WALK
        val need = if (blocked) CollisionFlag.FLOOR else 0
        if (!Steps.canStep(collision, npc.level, npc.x, npc.z, dx, dz, size, block, need)) return false
        if (!restrictAllows(npc, dx, dz)) return false
        // Inferred from live, where NPCs don't stack: tiles the NPC steps onto must be free of others. Players don't
        // block NPCs here; that isn't checked. One that passes through NPCs ([Npc.passesNpcs]) doesn't look.
        if (npc.passesNpcs) return true
        for (tx in npc.x + dx until npc.x + dx + size) {
            for (tz in npc.z + dz until npc.z + dz + size) {
                if (!npc.covers(tx, tz) && (occupied[tileKey(tx, tz, npc.level)] ?: 0) > 0) return false
            }
        }
        return true
    }

    /**
     * Whether [npc] could stand with its south-west tile on [x], [z] as the map and its [MoveRestrict] have it: nothing
     * blocks any tile it would cover, a blocked NPC's tiles are all water, and an indoors or outdoors one's are all
     * roofed or all open. Other NPCs aren't counted.
     */
    /**
     * The tiles beside [npc]'s sides (not its corners) that one step out from under it reaches: for a fight that puts its
     * adds next to the boss, so none lands behind a wall or across a thin edge from it.
     */
    fun openBeside(npc: Npc): List<Tile> = openAround(npc.level, npc.x, npc.z, npc.type.size)

    /** [openBeside] for anything [size] tiles across with its south-west tile on [x], [z]: a player, at size 1. */
    fun openAround(level: Int, x: Int, z: Int, size: Int = 1): List<Tile> {
        val out = ArrayList<Tile>()
        for (i in 0 until size) {
            if (Steps.canStep(collision, level, x, z + i, -1, 0)) out += Tile(x - 1, z + i)
            if (Steps.canStep(collision, level, x + size - 1, z + i, 1, 0)) out += Tile(x + size, z + i)
            if (Steps.canStep(collision, level, x + i, z, 0, -1)) out += Tile(x + i, z - 1)
            if (Steps.canStep(collision, level, x + i, z + size - 1, 0, 1)) out += Tile(x + i, z + size)
        }
        return out
    }

    /** Whether an NPC [size] tiles across that walks as most do could stand with its south-west tile on [x], [z]. */
    fun fits(size: Int, level: Int, x: Int, z: Int): Boolean =
        (x until x + size).all { tx -> (z until z + size).all { tz -> collision[tx, tz, level] and CollisionFlag.BLOCK_WALK == 0 } }

    fun canStand(npc: Npc, x: Int, z: Int): Boolean {
        val restrict = npc.spawn.restrict
        val size = npc.type.size
        for (tx in x until x + size) {
            for (tz in z until z + size) {
                val flags = collision[tx, tz, npc.level]
                val ok = when (restrict) {
                    MoveRestrict.BLOCKED -> flags and CollisionFlag.FLOOR != 0 && flags and (CollisionFlag.BLOCK_WALK and CollisionFlag.FLOOR.inv()) == 0
                    MoveRestrict.INDOORS -> flags and CollisionFlag.BLOCK_WALK == 0 && flags and CollisionFlag.ROOF != 0
                    MoveRestrict.OUTDOORS -> flags and CollisionFlag.BLOCK_WALK == 0 && flags and CollisionFlag.ROOF == 0
                    MoveRestrict.NORMAL -> flags and CollisionFlag.BLOCK_WALK == 0
                    // Its own tile only, wherever it was put: it may stand in a wall.
                    MoveRestrict.NOMOVE -> x == npc.spawn.x && z == npc.spawn.z
                }
                if (!ok) return false
            }
        }
        return true
    }

    /**
     * An indoors NPC needs a roof over every tile the step crosses, an outdoors one open sky: the tiles it moves onto
     * and, for a diagonal, both tiles beside the corner, as RS2's step checks read each of them (the 2004Scape
     * project's route finder). Inferred, not seen on live.
     */
    private fun restrictAllows(npc: Npc, dx: Int, dz: Int): Boolean {
        val restrict = npc.spawn.restrict
        if (restrict != MoveRestrict.INDOORS && restrict != MoveRestrict.OUTDOORS) return true
        val size = npc.type.size
        val offsets = if (dx != 0 && dz != 0) listOf(dx to 0, 0 to dz, dx to dz) else listOf(dx to dz)
        for ((ox, oz) in offsets) {
            for (tx in npc.x + ox until npc.x + ox + size) {
                for (tz in npc.z + oz until npc.z + oz + size) {
                    if (npc.covers(tx, tz)) continue
                    val roofed = collision[tx, tz, npc.level] and CollisionFlag.ROOF != 0
                    if (roofed != (restrict == MoveRestrict.INDOORS)) return false
                }
            }
        }
        return true
    }

    private fun occupy(npc: Npc, change: Int) {
        // A hidden NPC covers no tile, wherever it is moved to meanwhile.
        if (npc.hidden) return
        val size = npc.type.size
        for (tx in npc.x until npc.x + size) {
            for (tz in npc.z until npc.z + size) {
                val key = tileKey(tx, tz, npc.level)
                val count = (occupied[key] ?: 0) + change
                if (count <= 0) occupied.remove(key) else occupied[key] = count
            }
        }
    }

    private fun tileKey(x: Int, z: Int, level: Int) = (level shl 28) or (x shl 14) or z

    companion object {
        /** A [transform] that lasts as long as the NPC does, as a boss's forms do. */
        const val FOREVER = Int.MAX_VALUE

        /** RSProt's NPC indices run to 65534; far more than one test world needs. */
        const val MAX_NPCS = 32_768

        /** An idle wandering NPC picks a tile with a chance of 1 in this, each tick. Guessed; see [wander]. */
        const val WANDER_CHANCE = 8

        /** A following NPC gives up on a target further than this on either axis. Guessed; see [chase]. */
        const val FOLLOW_RANGE = 32

        /** How far from its spawn, on either axis, an NPC walks after a player it fights; see [chase]. */
        const val MAX_RANGE = 7

        /** Ticks after a freeze ends before another can take; see [freeze]. */
        const val FREEZE_IMMUNITY_TICKS = 5

        private val STEP_OUT = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
    }
}
