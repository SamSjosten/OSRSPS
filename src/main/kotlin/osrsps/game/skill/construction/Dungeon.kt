package osrsps.game.skill.construction

import io.github.oshai.kotlinlogging.KotlinLogging
import osrsps.game.GameLines
import osrsps.game.Player
import osrsps.game.Skill
import osrsps.game.World
import osrsps.game.combat.HitsplatType
import osrsps.game.content.arriveDelay
import osrsps.game.content.message
import osrsps.game.dialogue.Lines
import osrsps.game.npc.Npc
import osrsps.game.npc.NpcSpawn
import osrsps.game.script.ScriptContext
import osrsps.game.skill.SuccessRoll
import osrsps.game.zone.ZoneLoc
import osrsps.map.Tile

private val logger = KotlinLogging.logger {}

/** The dungeon's words (keys only; the words are in data/dialogue.txt). */
object DungeonLines : Lines("construction_dungeon", "Player-owned house dungeon") {
    val DOOR_LOCKED = line("door_locked", "Open on a dungeon door by anyone but the house's owner (the Dungeon page: others pick or force the lock; no source for the words)")
    val PICK_FAILED = line("pick_failed", "Pick-lock on a dungeon door, failed (no source)")
    val PICK_DONE = line("pick_done", "Pick-lock on a dungeon door, done (no source)")
    val FORCE_FAILED = line("force_failed", "Force on a dungeon door, failed (no source)")
    val FORCE_DONE = line("force_done", "Force on a dungeon door, done (no source)")
    val CHALLENGE_TITLE = line("challenge_title", "Challenge-mode on a throne room's lever: the prompt (the Throne room page: it sets challenge mode; no source for the words)")
    val CHALLENGE_ON = line("challenge_on", "The prompt's option turning challenge mode on (no source)")
    val CHALLENGE_OFF = line("challenge_off", "The prompt's option turning it off (no source)")
    val CHALLENGE_NOW_ON = line("challenge_now_on", "Challenge mode turned on (no source)")
    val CHALLENGE_NOW_OFF = line("challenge_now_off", "Challenge mode turned off (no source)")
    val TRAP_DODGED = line("trap_dodged", "A dungeon trap dodged (no source)")
    val SPIKE_TRAP = line("spike_trap", "A spike trap sprung: hurt and thrown back (no source)")
    val MAN_TRAP = line("man_trap", "A man trap sprung (no source)")
    val TANGLE_VINE = line("tangle_vine", "A tangle vine sprung: held (no source)")
    val MARBLE_TRAP = line("marble_trap", "A marble trap sprung: Agility lowered (no source)")
    val TELEPORT_TRAP = line("teleport_trap", "A teleport trap sprung (no source)")
}

/**
 * Construction step CON10f: the dungeon's doors and traps, and challenge mode, from the Wiki's Dungeon (Construction),
 * Door space, Trap space, Throne room, door pages (Oak door, Steel-plated door, Marble door) and trap pages (Spike trap,
 * Man trap, Tangle vine, Marble trap, Teleport trap), read 2026-11-29.
 *
 * - A door is opened by its owner; anyone else picks the lock (Thieving, better with a lockpick) or forces it
 *   (Strength), each a roll on the door pages' charts ([DOORS]: oak 10 to 250, a lockpick 60 to 250; steel 5 to 125 and
 *   55 to 125; marble 2 to 50 and 52 to 50), giving 10, 15 or 20 XP in that skill. Both leaves open together.
 * - The owner turns challenge mode on and off with a throne room lever's Challenge-mode (the Throne room page: it
 *   "activate[s] the house Dungeon monsters and traps"). Its PvP mode waits for guests (step CON11).
 * - In challenge mode, out of building mode, a trap stepped onto springs unless dodged: 30 to 210 on the Agility chart
 *   (Mod Ash's 12% at level 1, 47% at 50 and 82% at 99), a dodge giving 5, 7.5, 10, 15 or 20 Agility XP. A spike trap
 *   hurts 3 to 5 and throws the player back; a man trap hurts 9 to 11; a tangle vine holds them (about five seconds,
 *   the Dungeon page); a marble trap lowers Agility by a twentieth of its level, plus one; a teleport trap sends them up
 *   to twenty tiles away, or into the oubliette's pit where the dungeon has one (step CON10h, [Oubliette.pit]).
 * - Out of building mode a trap shows its hidden form (`poh_trap_1_hidden` to `_5_hidden`).
 *
 * Construction step CON10g: the dungeon's guards, from the Wiki's Guard space page and each guard's page (read
 * 2026-11-29). A guard built on a guard space (`poh_skeleton` to `poh_hellhound`) stands as its monster out of building
 * mode ([GUARDS]); in challenge mode it attacks nearby players ("Guards are activated when challenge mode is turned on and
 * will attack nearby players", the Dungeon page). Monsters in a house count for no Slayer task and give no XP (the Guard
 * space page). Their fighting numbers are in npc-combat.json.
 *
 * GUESSED: the owner opens without a roll; picking and forcing take [PICK_TICKS] and do nothing on a failure but say
 * so; challenge mode lasts until the house is built again; traps never spring on the owner, and a player meets at most one every [TRAP_COOLDOWN] ticks; a sprung trap shows itself
 * from then on; the vine holds for [VINE_TICKS]; the teleport trap's landing is a random tile of the dungeon that can
 * be stood on and walked to; the marble trap drains from the current level. The messages have no source. For the guards: out of
 * challenge mode they stand still and can't be attacked; in it they attack anyone in reach, the owner too; one killed
 * stays dead until the house is built again; they drop nothing.
 */
class Dungeon(private val world: World, private val houses: Houses) {
    /** A door's tier: its closed and open leaves, and its lock's numbers. */
    class Door(val left: Int, val right: Int, val leftOpen: Int, val rightOpen: Int, val pick: Pair<Int, Int>, val lockpick: Pair<Int, Int>, val xpTenths: Int)

    /** A trap: its loc, hidden form and dodge XP (tenths). */
    enum class Trap(val loc: Int, val hidden: Int, val dodgeXpTenths: Int) {
        SPIKE(13356, 13361, 50),
        MAN(13357, 13362, 75),
        TANGLE_VINE(13358, 13363, 100),
        MARBLE(13359, 13364, 150),
        TELEPORT(13360, 13365, 200),
        ;

        companion object {
            fun at(loc: Int): Trap? = entries.firstOrNull { it.loc == loc || it.hidden == loc }
        }
    }

    fun register() {
        for (door in DOORS) {
            world.doors.registerDouble(door.left, door.leftOpen, door.right, door.rightOpen)
            for (leaf in listOf(door.left, door.right)) {
                world.handlers.onLoc(leaf, OPEN) { op -> arriveDelay(); open(player, op.loc ?: return@onLoc) }
                world.handlers.onLoc(leaf, PICK_LOCK) { op -> arriveDelay(); unlock(this, op.loc ?: return@onLoc, door, force = false) }
                world.handlers.onLoc(leaf, FORCE) { op -> arriveDelay(); unlock(this, op.loc ?: return@onLoc, door, force = true) }
            }
            // Its open leaves shut for the owner only, as the oubliette's cages (exploit review R74A-2).
            for (open in listOf(door.leftOpen, door.rightOpen)) Oubliette.ownerCloses(world, houses, open)
        }
        for (lever in LEVERS) world.handlers.onLoc(lever, CHALLENGE_MODE) { op -> arriveDelay(); challengeMode(this, op.loc ?: return@onLoc) }
        world.stepHooks += ::stepped
        // A run stops on a trap, so its effect starts there and a second trap past it is stepped onto, and checked, on its
        // own step (Codex review on #1118; as the Agility Arena's floor traps).
        world.stepStops += ::onLiveTrap
        val shutOut = world.combat.shutOut
        world.combat.shutOut = { player, npc -> (npc.type.id in GUARD_NPCS && !active(npc)) || shutOut(player, npc) }
        val spares = world.aggression.spares
        world.aggression.spares = { npc, player -> (npc.type.id in GUARD_NPCS && !active(npc)) || spares(npc, player) }
        val noXp = world.combat.noXp
        world.combat.noXp = { npc -> npc.type.id in GUARD_NPCS || noXp(npc) }
    }

    /** Whether [player] stands on a trap that would spring: in a house's dungeon in challenge mode, out of building mode. */
    private fun onLiveTrap(player: Player): Boolean {
        if (player.level != House.DUNGEON) return false
        val house = houses.houseAt(player.x, player.z) ?: return false
        if (!trapsLive(player, house)) return false
        return world.locs.at(player.x, player.z, House.DUNGEON).any { Trap.at(it.id) != null }
    }

    /**
     * Whether [house]'s traps spring for [player]: challenge mode, out of building mode, not its owner, and no trap of it
     * in the last [TRAP_COOLDOWN] ticks (exploit review R73A-1: pacing between a trap's tiles farmed the dodge XP).
     */
    private fun trapsLive(player: Player, house: Houses.Open): Boolean {
        if (!house.challenge || house.buildingMode || house.owner == player.saveKey) return false
        val last = lastTrap[player.saveKey] ?: return true
        return world.tick - last >= TRAP_COOLDOWN
    }

    /** The tick each player last met a trap, by save key. */
    private val lastTrap = HashMap<String, Long>()

    /**
     * [house]'s challenge mode on or off. Off, its guards drop whoever they fight, as an ongoing fight checks neither
     * [active] nor shut-out (Codex review on #1119).
     */
    internal fun setChallenge(house: Houses.Open, on: Boolean) {
        house.challenge = on
        if (on) return
        for (npc in world.npcs.all) {
            if (npc.type.id !in GUARD_NPCS || npc.target == null || !house.instance.contains(npc.x, npc.z)) continue
            npc.target = null
            world.npcs.stopFollowing(npc)
        }
    }

    /** Whether guard [npc]'s house is in challenge mode, so it fights. */
    private fun active(npc: Npc): Boolean = houses.houseAt(npc.x, npc.z)?.let { it.challenge && !it.buildingMode } == true

    /** Out of building mode, guard [built] on its space [loc] stands there as its monster; false for anything else. */
    internal fun post(loc: ZoneLoc, built: Int): Boolean {
        val npc = GUARDS[built] ?: return false
        val type = world.npcTypes[npc] ?: return true.also { logger.warn { "No guard type $npc" } }
        val spawned = world.spawnNpc(NpcSpawn(type, loc.x, loc.z, loc.level, source = "house dungeon guard", respawns = false))
        logger.info { "A ${type.name} guards ${loc.x}, ${loc.z} (${spawned != null})" }
        return true
    }

    /** Open on a closed door: its owner opens it; anyone else finds it locked. */
    private fun open(player: Player, loc: ZoneLoc) {
        val house = houses.houseAt(loc.x, loc.z) ?: return world.message(player, GameLines.NOTHING_INTERESTING)
        if (house.owner != player.saveKey) return world.message(player, DungeonLines.DOOR_LOCKED)
        world.doors.toggle(loc, OPEN, player.saveKey)
    }

    /** Pick-lock or Force on a closed [door]'s leaf [loc]: the roll, then the door open with the skill's XP, or a message. */
    private suspend fun unlock(context: ScriptContext, loc: ZoneLoc, door: Door, force: Boolean) {
        val player = context.player
        val house = houses.houseAt(loc.x, loc.z) ?: return world.message(player, GameLines.NOTHING_INTERESTING)
        // Its owner just opens it: no roll and no XP (exploit review R73A-2: Force, Close, repeat farmed the XP).
        if (house.owner == player.saveKey) return open(player, loc)
        context.delay(PICK_TICKS)
        if (!world.locs.exists(loc)) return
        val skill = if (force) Skill.STRENGTH else Skill.THIEVING
        val (low, high) = if (!force && player.inventory.count(LOCKPICK) > 0) door.lockpick else door.pick
        if (!SuccessRoll.roll(world.random, low, high, player.skills.currentLevel(skill))) {
            return world.message(player, if (force) DungeonLines.FORCE_FAILED else DungeonLines.PICK_FAILED)
        }
        if (world.doors.toggle(loc, OPEN, player.saveKey) == null) return
        player.skills.addTenths(skill, door.xpTenths)
        world.message(player, if (force) DungeonLines.FORCE_DONE else DungeonLines.PICK_DONE)
    }

    /** Challenge-mode on a throne room lever: its owner turns the dungeon's challenge mode on or off. */
    private suspend fun challengeMode(context: ScriptContext, loc: ZoneLoc) {
        val player = context.player
        val house = houses.houseAt(loc.x, loc.z)
        if (house == null || house.owner != player.saveKey) return world.message(player, GameLines.NOTHING_INTERESTING)
        var pick = 0
        world.dialogues.start(context) {
            pick = choice(DungeonLines.CHALLENGE_ON, DungeonLines.CHALLENGE_OFF, title = text(DungeonLines.CHALLENGE_TITLE))
        }
        if (pick == 0 || !houses.stillHere(house, player)) return
        setChallenge(house, pick == 1)
        world.message(player, if (house.challenge) DungeonLines.CHALLENGE_NOW_ON else DungeonLines.CHALLENGE_NOW_OFF)
        logger.info { "${player.username} turned challenge mode ${if (house.challenge) "on" else "off"}" }
    }

    /** A player's steps: in a house's dungeon in challenge mode, a trap stepped onto springs unless dodged. */
    private fun stepped(player: Player, trail: List<Tile>) {
        if (player.level != House.DUNGEON || player.dead || trail.size < 2) return
        val house = houses.houseAt(player.x, player.z) ?: return
        if (!trapsLive(player, house)) return
        for (i in 1 until trail.size) {
            val to = trail[i]
            val trapLoc = world.locs.at(to.x, to.z, House.DUNGEON).firstOrNull { Trap.at(it.id) != null } ?: continue
            spring(player, house, trapLoc, Trap.at(trapLoc.id) ?: continue, trail[i - 1])
            return
        }
    }

    /** [player] onto [trap] at [loc], from [from]: dodged, or its effect. */
    internal fun spring(player: Player, house: Houses.Open, loc: ZoneLoc, trap: Trap, from: Tile) {
        lastTrap[player.saveKey] = world.tick
        if (SuccessRoll.roll(world.random, DODGE_LOW, DODGE_HIGH, player.skills.currentLevel(Skill.AGILITY))) {
            player.skills.addTenths(Skill.AGILITY, trap.dodgeXpTenths)
            return world.message(player, DungeonLines.TRAP_DODGED)
        }
        sprung(player, house, loc, trap, from)
    }

    /** [trap] at [loc] sprung on [player], who came from [from]: shown, and its effect. */
    internal fun sprung(player: Player, house: Houses.Open, loc: ZoneLoc, trap: Trap, from: Tile) {
        if (loc.id == trap.hidden) world.locs.setPermanent(loc.x, loc.z, loc.level, loc.layer, loc.copy(id = trap.loc))
        player.waypoints.clear()
        when (trap) {
            Trap.SPIKE -> {
                world.message(player, DungeonLines.SPIKE_TRAP)
                world.meleeCombat.statusHit(player, 3 + world.random.nextInt(3), HitsplatType.DAMAGE_ME, HitsplatType.DAMAGE_OTHER)
                if (!player.dead) world.teleport(player, from.x, from.z, player.level)
            }
            Trap.MAN -> {
                world.message(player, DungeonLines.MAN_TRAP)
                world.meleeCombat.statusHit(player, 9 + world.random.nextInt(3), HitsplatType.DAMAGE_ME, HitsplatType.DAMAGE_OTHER)
            }
            Trap.TANGLE_VINE -> {
                world.message(player, DungeonLines.TANGLE_VINE)
                if (player.freezeTicks <= 0) {
                    player.freezeTicks = VINE_TICKS
                    player.frozenBy = null
                }
            }
            Trap.MARBLE -> {
                world.message(player, DungeonLines.MARBLE_TRAP)
                val level = player.skills.currentLevel(Skill.AGILITY)
                player.skills.setCurrentLevel(Skill.AGILITY, (level - (level / 20 + 1)).coerceAtLeast(0))
            }
            Trap.TELEPORT -> {
                world.message(player, DungeonLines.TELEPORT_TRAP)
                // Into the oubliette's pit, where there is one (step CON10h).
                val state = world.playerBySaveKey(house.owner)?.house ?: player.house
                (state?.let { world.houseOubliette.pit(house, it) } ?: landing(house, player))?.let { world.teleport(player, it.x, it.z, House.DUNGEON) }
            }
        }
        logger.info { "${player.username} sprang a ${trap.name.lowercase()} trap at ${loc.x}, ${loc.z}" }
    }

    /** A random tile of [house]'s dungeon within [TELEPORT_RANGE] of [player] that can be stood on, if one turns up. */
    private fun landing(house: Houses.Open, player: Player): Tile? {
        val state = world.playerBySaveKey(house.owner)?.house ?: player.house ?: return null
        val instance = house.instance
        repeat(TELEPORT_TRIES) {
            val x = player.x + world.random.nextInt(2 * TELEPORT_RANGE + 1) - TELEPORT_RANGE
            val z = player.z + world.random.nextInt(2 * TELEPORT_RANGE + 1) - TELEPORT_RANGE
            if (!instance.contains(x, z) || (x == player.x && z == player.z)) return@repeat
            if (state.room((x - instance.baseX) shr 3, (z - instance.baseZ) shr 3, House.DUNGEON) == null) return@repeat
            // Only a tile it could walk to: not a room cut off from it (exploit review R73A-3).
            if (world.canStand(x, z, House.DUNGEON) && !world.findRoute(player, x, z).alternative) return Tile(x, z)
        }
        return null
    }

    companion object {
        const val OPEN = 1
        const val PICK_LOCK = 2
        const val FORCE = 3
        const val CHALLENGE_MODE = 2

        /** Oak, steel-plated and marble doors (`poh_dungeon_ldoor_oak` and the rest, and their `_open` forms). */
        val DOORS = listOf(
            Door(13344, 13345, 13350, 13351, 10 to 250, 60 to 250, 100),
            Door(13346, 13347, 13352, 13353, 5 to 125, 55 to 125, 150),
            Door(13348, 13349, 13354, 13355, 2 to 50, 52 to 50, 200),
        )

        /**
         * By the guard's built loc, its monster: skeleton, guard dog, hobgoblin, baby red dragon, huge spider, troll,
         * hellhound; the oubliette's Rocnar (step CON10h: `poh_oub_monster1`, the loc and the NPC, built in its pit); and
         * the treasure room's guardians (step CON10i: demon, kalphite soldier, Tok-Xil, dagannoth, steel dragon, rune dragon).
         */
        val GUARDS = mapOf(13366 to 130, 13367 to 131, 13368 to 132, 13372 to 137, 13370 to 134, 13369 to 133, 2715 to 135, 13373 to 143,
            13378 to 142, 13374 to 138, 13377 to 141, 13376 to 140, 13375 to 139, 31984 to 8027,
        )
        val GUARD_NPCS: Set<Int> = GUARDS.values.toSet()

        /** The throne room's levers: `poh_lever_oak_4`, `_teak_4`, `_mag_4`. */
        val LEVERS = setOf(13674, 13672, 13673)

        const val LOCKPICK = 1523
        const val DODGE_LOW = 30
        const val DODGE_HIGH = 210

        /** GUESSED: a pick or force takes this long. */
        const val PICK_TICKS = 2

        /** GUESSED: the Dungeon page's "about 5 seconds". */
        const val VINE_TICKS = 8

        const val TELEPORT_RANGE = 20

        /** GUESSED: after a trap, the player's next is a while off (exploit review R73A-1). */
        const val TRAP_COOLDOWN = 10L
        private const val TELEPORT_TRIES = 50

        /** The open leaves and hidden traps, which no hotspot builds, for use in a house's instance. */
        val INSTANCE_LOCS: Set<Int> = DOORS.flatMap { listOf(it.leftOpen, it.rightOpen) }.toSet() + Trap.entries.map { it.hidden } + LEVERS

        /** What a built [loc] shows out of building mode: a trap its hidden form. */
        fun hidden(loc: Int): Int = Trap.entries.firstOrNull { it.loc == loc }?.hidden ?: loc
    }
}
