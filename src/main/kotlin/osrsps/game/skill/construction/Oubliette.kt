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
import osrsps.game.script.ScriptContext
import osrsps.game.skill.SuccessRoll
import osrsps.game.zone.ZoneLoc
import osrsps.map.Tile

private val logger = KotlinLogging.logger {}

/** The oubliette's words (keys only; the words are in data/dialogue.txt). */
object OublietteLines : Lines("construction_oubliette", "Player-owned house oubliette") {
    val CAGE_OUTSIDE = line("cage_outside", "Open, Pick-lock or Force on an oubliette cage's door from outside, by anyone but the owner (the Prison space page: the game stops them; no source for the words)")
    val CAGE_LOCKED = line("cage_locked", "Open on an oubliette cage's door from inside, by anyone but the owner (no source)")
    val PICK_FAILED = line("pick_failed", "Pick-lock on a cage door, failed (no source)")
    val PICK_DONE = line("pick_done", "Pick-lock on a cage door, done (no source)")
    val FORCE_FAILED = line("force_failed", "Force on a cage door, failed (no source)")
    val FORCE_DONE = line("force_done", "Force on a cage door, done (no source)")
    val OWNER_ONLY = line("owner_only", "A throne room trapdoor, or the oubliette's ladder in challenge mode, used by anyone but the owner (the Throne room and Oubliette pages: only the owner may; no source for the words)")
    val NOTHING_BELOW = line("nothing_below", "Go-down on a throne room trapdoor with no oubliette below (no source)")
    val NOTHING_ABOVE = line("nothing_above", "Climb on the oubliette's ladder with no throne room above (no source)")
    val TENTACLE = line("tentacle", "The tentacle pool's creature hits a player in it (no source)")
    val FLAMES = line("flames", "The flame pit burns a player in it (no source)")
}

/**
 * Construction step CON10h (part 1): the oubliette, from the Wiki's Oubliette, Floor space, Prison space, Ladder space,
 * Throne room and each piece's page (Spikes, Tentacle pool, Flame pit, Rocnar, the five cages, the ladders and the
 * throne room trapdoors), read 2026-11-29.
 *
 * - The oubliette's floor is its pit: spikes, a tentacle pool, a flame pit or the Rocnar. In challenge mode, out of
 *   building mode, the tentacle pool's creature hits anyone in it for 0 to 4 and the flame pit burns them for 1 to 3,
 *   so long as a lever is built in the throne room above (the Flame pit page). The Rocnar stands there as its monster
 *   (NPC 143, `poh_oub_monster1`), fighting as the dungeon's guards do ([Dungeon.GUARDS]). Spikes hurt only a player
 *   dropped in from the throne room, which comes with its floor traps (part 2).
 * - The prison is a cage round the pit. Its door opens for the house's owner. Anyone else can't open it from outside
 *   (the Prison space page: "the game will stop you"); from inside they pick its lock (Thieving) or force it
 *   (Strength), for the cage page's XP: oak 10, oak and steel 12.5, steel 17.5, spiked 17.5, bone 20.
 * - A throne room trapdoor opens for the owner only, and Go-down takes them to the oubliette below. The oubliette's
 *   ladder climbs back up to the throne room; in challenge mode only the owner may use it (the Oubliette page).
 *   Building either builds the other, and removing either removes both (the Throne room page).
 * - A dungeon teleport trap sends whoever springs it into the oubliette's pit (the Teleport trap page), into the most
 *   expensive one when there are more ([pit]).
 *
 * GUESSED: the tentacle hits every [TENTACLE_TICKS] and the flames every [FLAME_TICKS]; anyone in the pit is hit, the
 * owner too; picking and forcing roll on the dungeon doors' charts, oak and oak-and-steel cages as an oak door, steel
 * and spiked as a steel-plated one, bone as a marble one, taking [Dungeon.PICK_TICKS]; Go-down and Climb land on the
 * same tile one floor away (the trapdoor space and ladder space share their place in their rooms); the teleport trap's
 * landing is the pit's first middle tile, and among oubliettes with equally priced pits the one built last; building a
 * trapdoor or ladder builds the other end only where both rooms already stand (one built later starts bare); an open
 * cage door or trapdoor shuts as the house is built again.
 * The messages have no source.
 */
class Oubliette(private val world: World, private val houses: Houses) {
    /** A cage: its door's closed and open types, its lock's chart and XP (tenths). */
    class Cage(val door: Int, val open: Int, val pick: Pair<Int, Int>, val xpTenths: Int)

    fun register() {
        for (cage in CAGES) {
            world.doors.register(cage.door, cage.open)
            world.handlers.onLoc(cage.door, OPEN) { op -> arriveDelay(); open(player, op.loc ?: return@onLoc) }
            world.handlers.onLoc(cage.door, PICK_LOCK) { op -> arriveDelay(); unlock(this, op.loc ?: return@onLoc, cage, force = false) }
            world.handlers.onLoc(cage.door, FORCE) { op -> arriveDelay(); unlock(this, op.loc ?: return@onLoc, cage, force = true) }
        }
        for ((shut, open) in TRAPDOORS) {
            world.handlers.onLoc(shut, OPEN) { op -> arriveDelay(); trapdoor(player, op.loc ?: return@onLoc, open) }
            world.handlers.onLoc(open, GO_DOWN) { op -> arriveDelay(); goDown(player, op.loc ?: return@onLoc) }
            world.handlers.onLoc(open, CLOSE) { op -> arriveDelay(); trapdoor(player, op.loc ?: return@onLoc, shut) }
            for (loc in listOf(shut, open)) world.handlers.onLoc(loc, REMOVE_ROOM) { op -> arriveDelay(); removeRoom(this, op.loc ?: return@onLoc) }
        }
        for (ladder in LADDERS) {
            world.handlers.onLoc(ladder, CLIMB) { op -> arriveDelay(); climb(player, op.loc ?: return@onLoc) }
            world.handlers.onLoc(ladder, REMOVE_ROOM) { op -> arriveDelay(); removeRoom(this, op.loc ?: return@onLoc) }
        }
        world.tickHooks += { tick -> for (player in world.onlinePlayers) inPit(player, tick) }
    }

    /** Whether [player] stands in an oubliette's pit, inside its cage: on one of its floor spaces. */
    internal fun inside(house: Houses.Open, player: Player): Boolean =
        (0..3).any { layer -> house.hotspots[Houses.slot(player.x, player.z, player.level, layer)]?.id in FLOOR_SPACES }

    /** Open on a cage door: its owner opens it; anyone else is stopped outside, and finds it locked inside. */
    private fun open(player: Player, loc: ZoneLoc) {
        val house = houses.houseAt(loc.x, loc.z) ?: return world.message(player, GameLines.NOTHING_INTERESTING)
        if (house.owner != player.saveKey) return world.message(player, if (inside(house, player)) OublietteLines.CAGE_LOCKED else OublietteLines.CAGE_OUTSIDE)
        world.doors.toggle(loc, OPEN, player.saveKey)
    }

    /** Pick-lock or Force on [cage]'s door [loc], from inside: the roll, then the door open with the skill's XP, or a message. */
    private suspend fun unlock(context: ScriptContext, loc: ZoneLoc, cage: Cage, force: Boolean) {
        val player = context.player
        val house = houses.houseAt(loc.x, loc.z) ?: return world.message(player, GameLines.NOTHING_INTERESTING)
        // Its owner just opens it, inside or out: no roll and no XP (as the dungeon's doors, exploit review R73A-2).
        if (house.owner == player.saveKey) return open(player, loc)
        if (!inside(house, player)) return world.message(player, OublietteLines.CAGE_OUTSIDE)
        context.delay(Dungeon.PICK_TICKS)
        if (!world.locs.exists(loc)) return
        val skill = if (force) Skill.STRENGTH else Skill.THIEVING
        val (low, high) = cage.pick
        if (!SuccessRoll.roll(world.random, low, high, player.skills.currentLevel(skill))) {
            return world.message(player, if (force) OublietteLines.FORCE_FAILED else OublietteLines.PICK_FAILED)
        }
        if (world.doors.toggle(loc, OPEN, player.saveKey) == null) return
        player.skills.addTenths(skill, cage.xpTenths)
        world.message(player, if (force) OublietteLines.FORCE_DONE else OublietteLines.PICK_DONE)
        logger.info { "${player.username} ${if (force) "forced" else "picked"} a cage door at ${loc.x}, ${loc.z}" }
    }

    /** Open or Close on a throne room trapdoor: for its owner, out of building mode, it shows as [to]. */
    private fun trapdoor(player: Player, loc: ZoneLoc, to: Int) {
        val house = houses.houseAt(loc.x, loc.z) ?: return world.message(player, GameLines.NOTHING_INTERESTING)
        if (house.owner != player.saveKey) return world.message(player, OublietteLines.OWNER_ONLY)
        if (!world.locs.exists(loc)) return
        world.locs.setPermanent(loc.x, loc.z, loc.level, loc.layer, loc.copy(id = to))
    }

    /** Go-down on an open trapdoor: its owner down to the oubliette below, on the same tile. */
    private fun goDown(player: Player, loc: ZoneLoc) {
        val house = houses.houseAt(loc.x, loc.z) ?: return world.message(player, GameLines.NOTHING_INTERESTING)
        if (house.owner != player.saveKey) return world.message(player, OublietteLines.OWNER_ONLY)
        val state = player.house ?: return
        val (cellX, cellZ) = cell(house, loc)
        if (state.room(cellX, cellZ, House.DUNGEON)?.type != RoomType.OUBLIETTE) return world.message(player, OublietteLines.NOTHING_BELOW)
        world.teleport(player, loc.x, loc.z, House.DUNGEON)
    }

    /** Climb on the oubliette's ladder: up to the throne room above, on the same tile; in challenge mode, its owner only. */
    private fun climb(player: Player, loc: ZoneLoc) {
        val house = houses.houseAt(loc.x, loc.z) ?: return world.message(player, GameLines.NOTHING_INTERESTING)
        if (house.challenge && house.owner != player.saveKey) return world.message(player, OublietteLines.OWNER_ONLY)
        val state = world.playerBySaveKey(house.owner)?.house ?: return
        val (cellX, cellZ) = cell(house, loc)
        if (state.room(cellX, cellZ, House.GROUND)?.type != RoomType.THRONE_ROOM) return world.message(player, OublietteLines.NOTHING_ABOVE)
        world.teleport(player, loc.x, loc.z, House.GROUND)
    }

    /** Remove-room on a trapdoor or ladder: its room removed, as Build on a doorway to it would. */
    private suspend fun removeRoom(context: ScriptContext, loc: ZoneLoc) {
        val player = context.player
        val (house, room) = houses.buildingRoom(player, loc.x, loc.z, loc.level) ?: return world.message(player, GameLines.NOTHING_INTERESTING)
        houses.remove(context, house, player.house ?: return, room)
    }

    /** Each tick, [player] in a pit in challenge mode: the tentacle's or the flames' hit, when one is due. */
    private fun inPit(player: Player, tick: Long) {
        if (player.level != House.DUNGEON || player.dead) return
        val tentacle = tick % TENTACLE_TICKS == 0L
        val flames = tick % FLAME_TICKS == 0L
        if (!tentacle && !flames) return
        val house = houses.houseAt(player.x, player.z) ?: return
        if (!house.challenge || house.buildingMode) return
        val here = world.locs.at(player.x, player.z, House.DUNGEON)
        if (tentacle && here.any { it.id in POOL }) {
            val damage = world.random.nextInt(TENTACLE_MAX + 1)
            world.message(player, OublietteLines.TENTACLE)
            world.meleeCombat.statusHit(player, damage, if (damage == 0) HitsplatType.BLOCK_ME else HitsplatType.DAMAGE_ME, if (damage == 0) HitsplatType.BLOCK_OTHER else HitsplatType.DAMAGE_OTHER)
        } else if (flames && here.any { it.id == FLAME_PIT } && leverAbove(house, player)) {
            world.message(player, OublietteLines.FLAMES)
            world.meleeCombat.statusHit(player, 1 + world.random.nextInt(FLAME_MAX), HitsplatType.DAMAGE_ME, HitsplatType.DAMAGE_OTHER)
        }
    }

    /** Whether the throne room above [player]'s oubliette has a lever built (the Flame pit page: the pit needs one). */
    private fun leverAbove(house: Houses.Open, player: Player): Boolean {
        val state = world.playerBySaveKey(house.owner)?.house ?: return false
        val (cellX, cellZ) = cell(house, player.x, player.z)
        val above = state.room(cellX, cellZ, House.GROUND) ?: return false
        return above.type == RoomType.THRONE_ROOM && above.built[LEVER_SPACE] != null
    }

    /**
     * Where a teleport trap in [house] (whose owner's save is [state]) sends its victim: the pit of the most expensive
     * oubliette (by its pit, the Teleport trap page), the one built last among equals, on its first middle tile; null
     * with no oubliette (Codex review on #1123).
     */
    internal fun pit(house: Houses.Open, state: HouseState): Tile? {
        val room = state.rooms.withIndex()
            .filter { (_, it) -> it.type == RoomType.OUBLIETTE && it.floor == House.DUNGEON }
            .maxWithOrNull(compareBy({ (_, it) -> PIT_ROWS.indexOf(FurnitureBuilds.builtRow(it.built, PIT_MIDDLE, RoomType.OUBLIETTE)) }, { it.index }))
            ?.value ?: return null
        val baseX = house.instance.baseX + (room.x shl 3)
        val baseZ = house.instance.baseZ + (room.z shl 3)
        return house.hotspots.values.filter { it.id == PIT_MIDDLE && it.level == House.DUNGEON && it.x - baseX in 0..7 && it.z - baseZ in 0..7 }
            .minWithOrNull(compareBy({ it.x }, { it.z }))?.let { Tile(it.x, it.z) }
    }

    /**
     * A trapdoor or ladder built on [hotspot] in [room]: its pair goes on the other end too, free, where the throne room and
     * oubliette are one above the other (the Throne room page: building one builds the other; Codex review on #1123).
     */
    internal fun linkBuilt(house: Houses.Open, state: HouseState, room: HouseRoom, hotspot: Int) {
        val pair = room.built[hotspot]?.let { LINKED[it] } ?: return
        val (other, space) = linked(state, room, hotspot) ?: return
        other.built[space] = pair
        world.furniture.redraw(house, other, space)
    }

    /** A trapdoor or ladder removed from [hotspot] in [room]: its pair at the other end goes too (the Throne room page). */
    internal fun linkRemoved(house: Houses.Open, state: HouseState, room: HouseRoom, hotspot: Int) {
        val (other, space) = linked(state, room, hotspot) ?: return
        if (other.built.remove(space) != null) world.furniture.redraw(house, other, space)
    }

    /** The room at the other end of [room]'s trapdoor or ladder space [hotspot], and that end's space. */
    private fun linked(state: HouseState, room: HouseRoom, hotspot: Int): Pair<HouseRoom, Int>? = when {
        hotspot == TRAPDOOR_SPACE && room.type == RoomType.THRONE_ROOM && room.floor == House.GROUND ->
            state.room(room.x, room.z, House.DUNGEON)?.takeIf { it.type == RoomType.OUBLIETTE }?.let { it to LADDER_SPACE }
        hotspot == LADDER_SPACE && room.type == RoomType.OUBLIETTE ->
            state.room(room.x, room.z, House.GROUND)?.takeIf { it.type == RoomType.THRONE_ROOM }?.let { it to TRAPDOOR_SPACE }
        else -> null
    }

    private fun cell(house: Houses.Open, loc: ZoneLoc): Pair<Int, Int> = cell(house, loc.x, loc.z)

    private fun cell(house: Houses.Open, x: Int, z: Int): Pair<Int, Int> = ((x - house.instance.baseX) shr 3) to ((z - house.instance.baseZ) shr 3)

    companion object {
        const val OPEN = 1
        const val PICK_LOCK = 2
        const val FORCE = 3
        const val GO_DOWN = 1
        const val CLOSE = 2
        const val CLIMB = 1
        const val REMOVE_ROOM = 4

        /** The pit's floor spaces: `poh_oubliette_1` (its middle), `_1_side`, `_1_corner`, `_1_type8`, `_1_type8_ogre`. */
        const val PIT_MIDDLE = 15347

        /** The pits, cheapest first (the cache's prices: 50,000, 100,000, 125,000 and 150,000 coins). */
        val PIT_ROWS = listOf(5830, 5831, 5832, 5833)

        /** The throne room's trapdoor space and the oubliette's ladder space, one above the other. */
        const val TRAPDOOR_SPACE = 15438
        const val LADDER_SPACE = 15356

        /** Each trapdoor and the ladder built with it, both ways: oak, teak and mahogany. */
        val LINKED: Map<Int, Int> = listOf(13675 to 13328, 13676 to 13329, 13677 to 13330).flatMap { (a, b) -> listOf(a to b, b to a) }.toMap()
        val FLOOR_SPACES: Set<Int> = (15347..15351).toSet()

        /** The throne room's lever space (`poh_throne_room_4`). */
        const val LEVER_SPACE = 15435

        /** The tentacle pool's slimy water (`poh_oubliette_pool_mid`, `_side`, `_corner`) and the flame pit's fire. */
        val POOL: Set<Int> = setOf(13331, 13332, 13333)
        const val FLAME_PIT = 13337

        /** The Tentacle pool page: "0-4 hitpoints damage"; the Flame pit page: "constant 1-3s". */
        const val TENTACLE_MAX = 4
        const val FLAME_MAX = 3

        /** GUESSED: how often each hits. */
        const val TENTACLE_TICKS = 4L
        const val FLAME_TICKS = 2L

        /**
         * Oak, oak and steel, steel, spiked and bone cages (`poh_cage_dungeon_*_door` and `_open`): the charts are the
         * dungeon doors' (GUESSED), the XP each cage page's.
         */
        val CAGES = listOf(
            Cage(13314, 13315, 10 to 250, 100),
            Cage(13317, 13318, 10 to 250, 125),
            Cage(13320, 13321, 5 to 125, 175),
            Cage(13323, 13324, 5 to 125, 175),
            Cage(13326, 13327, 2 to 50, 200),
        )

        /** The throne room's oak, teak and mahogany trapdoors (`poh_trapdoor_*_7`), shut to open. */
        val TRAPDOORS = mapOf(13675 to 13678, 13676 to 13679, 13677 to 13680)

        /** The oubliette's oak, teak and mahogany ladders (`poh_dungeon_ladder_*`). */
        val LADDERS = setOf(13328, 13329, 13330)

        /** The open cage doors and trapdoors, which no hotspot builds, for use in a house's instance. */
        val INSTANCE_LOCS: Set<Int> = CAGES.map { it.open }.toSet() + TRAPDOORS.values
    }
}
