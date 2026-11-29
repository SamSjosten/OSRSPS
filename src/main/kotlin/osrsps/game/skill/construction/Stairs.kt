package osrsps.game.skill.construction

import io.github.oshai.kotlinlogging.KotlinLogging
import osrsps.game.GameLines
import osrsps.game.Player
import osrsps.game.Skill
import osrsps.game.World
import osrsps.game.content.Ned
import osrsps.game.content.arriveDelay
import osrsps.game.content.message
import osrsps.game.script.ScriptContext
import osrsps.game.zone.ZoneLoc

private val logger = KotlinLogging.logger {}

/**
 * Construction step CON5: a house's upper floor and the hall staircases that reach it, from the Wiki's Player-owned
 * house, Hall (skill trophies), Hall (quest trophies) and Stair Space pages (read 2026-11-26).
 *
 * - A staircase goes on a hall's stair space; in a ground floor hall the player picks "Up" or "Down" first.
 * - Climb-up on a staircase with nothing above, in building mode, asks which room to build at its top: a skill hall or
 *   a quest hall, whichever hall the staircase is in. That room ([RoomType.upstairs]) is built over the hall, turned the
 *   same way, with the same staircase at its top, so the staircase's materials are taken again (the Hall pages: a marble
 *   spiral with a skill hall above "costs 20x Teak plank + 14x Marble block") and its XP given again (GUESSED).
 * - Each end of a staircase is built, and paid for, on its own: twice the materials at once wouldn't fit in a backpack
 *   with a hammer and saw (Codex review on #990). Climb-up where the hall above faces the same way with a bare stair
 *   space, in building mode, builds the top there and climbs (the pages: it "will connect to the room above or below
 *   by default if and only if the room is facing the proper direction"). Upstairs, only the staircase of the hall
 *   below, or any while its stair space is bare, can go in.
 * - Climb-up and Climb-down move the player straight up or down, on their own tile (GUESSED: the pages don't say where
 *   a climb lands); a spiral's Climb goes up from the ground floor and down from upstairs.
 * - Remove-room on a staircase removes its room, as Build on a doorway to it would.
 *
 * Step CON10e, the dungeon (the Dungeon page: its stairs room's staircase connects to a skill or quest hall above): a
 * staircase picked "Down" shows its top in the hall ([DOWN] keeps the way), and Climb-down on it, in building mode with
 * nothing below, asks to build the dungeon's stairs room under the hall, turned the same way, with the same staircase
 * at its foot (paid for again, as a hall at the top is). Climb-up from the stairs room goes up to the hall; where the
 * hall above has a bare stair space, facing the same way, in building mode, it builds the staircase's top there. A
 * spiral's Climb goes down from a hall whose staircase goes down, and up from the dungeon.
 *
 * GUESSED: the prompts' words and layout; a staircase that leads to the other floor can't be removed until the room at
 * its other end is ([ConstructionLines.STAIRS_CONNECTED]), nor a hall whose staircase leads down; removing a room
 * upstairs or in the dungeon puts whoever is in it, or left there with no staircase, on the ground floor on the same
 * tile; no hall is built from the dungeon up. Guests (step CON11) can't climb yet.
 */
class Stairs(private val world: World, private val houses: Houses, private val furniture: Furniture) {
    fun register() {
        for (loc in FOOT) world.handlers.onLoc(loc, 1) { op -> arriveDelay(); up(this, op.loc ?: return@onLoc) }
        for (loc in TOP) world.handlers.onLoc(loc, 1) { op -> arriveDelay(); down(this, op.loc ?: return@onLoc) }
        for (loc in SPIRALS) {
            world.handlers.onLoc(loc, 1) { op ->
                arriveDelay()
                val at = op.loc ?: return@onLoc
                val goesDown = at.level == House.UPPER || at.level == House.GROUND && roomAt(at)?.let(::down) == true
                if (goesDown) down(this, at) else up(this, at)
            }
            world.handlers.onLoc(loc, 2) { op -> arriveDelay(); up(this, op.loc ?: return@onLoc) }
            world.handlers.onLoc(loc, 3) { op -> arriveDelay(); down(this, op.loc ?: return@onLoc) }
        }
        for (loc in FOOT + TOP + SPIRALS) {
            world.handlers.onLoc(loc, REMOVE_ROOM) { op ->
                arriveDelay()
                val at = op.loc ?: return@onLoc
                val (house, room) = houses.buildingRoom(player, at.x, at.z, at.level) ?: return@onLoc world.message(player, GameLines.NOTHING_INTERESTING)
                houses.remove(this, house, player.house ?: return@onLoc, room)
            }
        }
    }

    /** The room [loc] stands in, in the house it is in, by its owner's save; null anywhere else. */
    private fun ScriptContext.roomAt(loc: ZoneLoc): HouseRoom? {
        val house = houses.houseAt(loc.x, loc.z) ?: return null
        if (house.owner != player.saveKey) return null
        return player.house?.room((loc.x - house.instance.baseX) shr 3, (loc.z - house.instance.baseZ) shr 3, loc.level)
    }

    /** The owner's house and the room [loc] is built in; null (with a message) for anyone else, or anywhere else. */
    private fun roomOf(context: ScriptContext, loc: ZoneLoc): Triple<Houses.Open, HouseState, HouseRoom>? {
        val player = context.player
        val house = houses.houseAt(loc.x, loc.z)
        val state = player.house
        if (house == null || state == null || house.owner != player.saveKey) {
            world.message(player, GameLines.NOTHING_INTERESTING)
            return null
        }
        val room = state.room((loc.x - house.instance.baseX) shr 3, (loc.z - house.instance.baseZ) shr 3, loc.level) ?: return null
        val space = stairSpace(room.type) ?: return null
        if (shown(room, space, room.built[space] ?: return null) != loc.id) return null
        return Triple(house, state, room)
    }

    /**
     * Climb-up on [loc]: from a ground floor hall up to the hall at its top, or with nothing there, in building mode, the
     * prompt to build one; from the dungeon's stairs room up to the hall above.
     */
    private suspend fun up(context: ScriptContext, loc: ZoneLoc) {
        val player = context.player
        if (loc.level == House.UPPER) return world.message(player, GameLines.NOTHING_INTERESTING)
        val (house, state, room) = roomOf(context, loc) ?: return
        if (loc.level == House.DUNGEON) return upFromDungeon(context, house, state, room, loc)
        if (down(room)) return world.message(player, GameLines.NOTHING_INTERESTING)
        val above = state.room(room.x, room.z, House.UPPER)
        val waiting = otherEnd(state, room)?.takeIf(::bare)
        when {
            connected(state, room) -> climb(player, house, room, loc, House.UPPER)
            house.buildingMode && waiting != null -> connectEnd(context, house, state, room, waiting, loc)
            above != null -> world.message(player, ConstructionLines.STAIRS_BLOCKED)
            !house.buildingMode -> world.message(player, ConstructionLines.STAIRS_NOTHING_ABOVE)
            else -> buildTop(context, house, state, room, loc)
        }
    }

    /** Climb-up on the dungeon's stairs room [room]'s staircase [loc]: up to the hall above it. */
    private fun upFromDungeon(context: ScriptContext, house: Houses.Open, state: HouseState, room: HouseRoom, loc: ZoneLoc) {
        val player = context.player
        val waiting = otherEnd(state, room)?.takeIf(::bare)
        when {
            connected(state, room) -> climb(player, house, room, loc, House.GROUND)
            house.buildingMode && waiting != null -> connectEnd(context, house, state, room, waiting, loc)
            state.room(room.x, room.z, House.GROUND) != null -> world.message(player, ConstructionLines.STAIRS_BLOCKED)
            else -> world.message(player, ConstructionLines.STAIRS_NOTHING_ABOVE)
        }
    }

    /**
     * A climb on [from]'s staircase where [to], the room at its other end, waits for it with a bare stair space: the
     * staircase's other end built there for its materials (a ground floor hall's going down, from the dungeon), and the
     * climb.
     */
    private fun connectEnd(context: ScriptContext, house: Houses.Open, state: HouseState, from: HouseRoom, to: HouseRoom, loc: ZoneLoc) {
        val player = context.player
        if (landing(player, house, from, loc) == null) return
        val row = staircase(from) ?: return
        val build = pay(context, from, row) ?: return
        val space = stairSpace(to.type) ?: return
        furniture.fill(to, space, build)
        setDown(to, to.floor == House.GROUND)
        houses.lay(house, state, to.type, Houses.Cell(to.x, to.z, to.floor), to.rotation)
        climb(player, house, from, loc, to.floor)
        logger.info { "${player.username} built the other end of their staircase at ${to.x}, ${to.z} on floor ${to.floor}" }
    }

    /**
     * The level, tools and materials for staircase [row] in [hall]'s place, taken, with its XP given; null (with a
     * message) when the player lacks any.
     */
    private fun pay(context: ScriptContext, hall: HouseRoom, row: Int): FurnitureBuilds.Build? {
        val player = context.player
        val piece = furniture.data.options(hall.type.base.id, 0).firstOrNull { it.row == row }
        val build = FurnitureBuilds.BUILDS[row]
        if (piece == null || build == null) {
            world.message(player, GameLines.NOTHING_INTERESTING)
            return null
        }
        val lacks = when {
            player.skills.currentLevel(Skill.CONSTRUCTION) < piece.level -> {
                world.message(player, ConstructionLines.FURNITURE_LEVEL, "level" to piece.level)
                true
            }
            !furniture.hasTools(player) -> {
                world.message(player, ConstructionLines.FURNITURE_TOOLS)
                true
            }
            else -> false
        }
        if (lacks) return null
        val nails = furniture.nailsFor(player, piece) ?: run {
            world.message(player, ConstructionLines.FURNITURE_MATERIALS)
            return null
        }
        for ((obj, count) in piece.materials) if (obj != Furniture.ANY_NAILS) Ned.take(player.inventory, obj, count)
        for ((kind, count) in nails) Ned.take(player.inventory, kind, count)
        player.skills.addTenths(Skill.CONSTRUCTION, build.xp * 10)
        return build
    }

    /**
     * Climb-down on [loc]: from upstairs down to the hall at its foot; from a ground floor hall whose staircase goes down,
     * to the dungeon's stairs room, or with nothing there, in building mode, the prompt to build it.
     */
    private suspend fun down(context: ScriptContext, loc: ZoneLoc) {
        val player = context.player
        if (loc.level == House.DUNGEON) return world.message(player, GameLines.NOTHING_INTERESTING)
        val (house, state, room) = roomOf(context, loc) ?: return
        if (loc.level == House.UPPER) {
            if (!connected(state, room)) return world.message(player, ConstructionLines.STAIRS_BLOCKED)
            return climb(player, house, room, loc, House.GROUND)
        }
        if (!down(room)) return world.message(player, GameLines.NOTHING_INTERESTING)
        val waiting = otherEnd(state, room)?.takeIf(::bare)
        when {
            connected(state, room) -> climb(player, house, room, loc, House.DUNGEON)
            house.buildingMode && waiting != null -> connectEnd(context, house, state, room, waiting, loc)
            state.room(room.x, room.z, House.DUNGEON) != null -> world.message(player, ConstructionLines.STAIRS_BLOCKED)
            !house.buildingMode -> world.message(player, ConstructionLines.STAIRS_NOTHING_BELOW)
            else -> buildBottom(context, house, state, room, loc)
        }
    }

    /**
     * The prompt for the dungeon's stairs room at the foot of [hall]'s staircase going down, then that room built under
     * the hall, turned the same way, with the staircase's foot, and the climb (step CON10e).
     */
    private suspend fun buildBottom(context: ScriptContext, house: Houses.Open, state: HouseState, hall: HouseRoom, loc: ZoneLoc) {
        val player = context.player
        val row = staircase(hall) ?: return
        var pick = 0
        world.dialogues.start(context) {
            pick = choice(ConstructionLines.STAIRS_BOTTOM_DUNGEON, ConstructionLines.STAIRS_TOP_CANCEL, title = text(ConstructionLines.STAIRS_BOTTOM_TITLE))
        }
        if (pick != 1) return
        val type = RoomType.DUNGEON_STAIRS
        // Checked after the prompt's wait: the hall, its staircase down and the empty cell below must all still be there.
        if (landing(player, house, hall, loc) == null || state.room(hall.x, hall.z) !== hall || staircase(hall) != row || !down(hall) || state.room(hall.x, hall.z, House.DUNGEON) != null) return
        val level = player.skills.baseLevel(Skill.CONSTRUCTION)
        if (state.rooms.size >= House.maxRooms(level)) return world.message(player, ConstructionLines.ROOM_LIMIT, "max" to House.maxRooms(level))
        if (player.skills.currentLevel(Skill.CONSTRUCTION) < type.level) return world.message(player, ConstructionLines.ROOM_LEVEL, "level" to type.level)
        if (player.inventory.count(EstateAgent.COINS) < type.cost) return world.message(player, ConstructionLines.ROOM_COINS, "cost" to type.cost)
        val build = pay(context, hall, row) ?: return
        Ned.take(player.inventory, EstateAgent.COINS, type.cost)
        val bottom = HouseRoom(type, hall.x, hall.z, House.DUNGEON, hall.rotation)
        furniture.fill(bottom, stairSpace(type) ?: return, build)
        state.rooms += bottom
        houses.lay(house, state, type, Houses.Cell(bottom.x, bottom.z, bottom.floor), bottom.rotation)
        climb(player, house, hall, loc, House.DUNGEON)
        logger.info { "${player.username} built a ${type.key} at ${bottom.x}, ${bottom.z} in the dungeon, under their staircase, for ${type.cost} coins" }
    }

    /**
     * [player] up or down to [level] from [room]'s staircase [loc]: on their own tile when they are still in the house, on
     * the staircase's floor and in its room; else beside the staircase, on its west (the stair space is always at 3,3 to
     * 4,4 of its room, however turned, so that tile is in the room too). Nobody climbs who has left (exploit review round
     * 62, A-1 and A-2).
     */
    private fun climb(player: Player, house: Houses.Open, room: HouseRoom, loc: ZoneLoc, level: Int) {
        val (x, z) = landing(player, house, room, loc) ?: return
        val (tx, tz) = standable(world, house, x, z, level)
        world.teleport(player, tx, tz, level)
    }

    /** Where [climb] puts [player], or null when they are no longer beside [loc] in [house]. */
    private fun landing(player: Player, house: Houses.Open, room: HouseRoom, loc: ZoneLoc): Pair<Int, Int>? {
        if (!houses.stillHere(house, player) || player.level != loc.level) return null
        val inRoom = (player.x - house.instance.baseX) shr 3 == room.x && (player.z - house.instance.baseZ) shr 3 == room.z
        // GUESSED: one who has stepped out of the room lands just west of the staircase, still in its room (no live source;
        // a safeguard so a delayed climb can't carry them anywhere else).
        return if (inRoom) player.x to player.z else loc.x - 1 to loc.z
    }

    /** The prompt for the room at the top of [hall]'s staircase, then that room built with the staircase's top, and the climb. */
    private suspend fun buildTop(context: ScriptContext, house: Houses.Open, state: HouseState, hall: HouseRoom, loc: ZoneLoc) {
        val player = context.player
        val row = staircase(hall) ?: return
        var pick = 0
        world.dialogues.start(context) {
            pick = choice(
                ConstructionLines.STAIRS_TOP_SKILL_HALL, ConstructionLines.STAIRS_TOP_QUEST_HALL, ConstructionLines.STAIRS_TOP_CANCEL,
                title = text(ConstructionLines.STAIRS_TOP_TITLE),
            )
        }
        val type = when (pick) {
            1 -> RoomType.SKILL_HALL_STAIRS
            2 -> RoomType.QUEST_HALL_STAIRS
            else -> return
        }
        // Checked after the prompt's wait: the hall, its staircase and the empty cell above must all still be there.
        if (landing(player, house, hall, loc) == null || state.room(hall.x, hall.z) !== hall || staircase(hall) != row || state.room(hall.x, hall.z, House.UPPER) != null) return
        val level = player.skills.baseLevel(Skill.CONSTRUCTION)
        if (state.rooms.size >= House.maxRooms(level)) return world.message(player, ConstructionLines.ROOM_LIMIT, "max" to House.maxRooms(level))
        if (player.skills.currentLevel(Skill.CONSTRUCTION) < type.level) return world.message(player, ConstructionLines.ROOM_LEVEL, "level" to type.level)
        if (player.inventory.count(EstateAgent.COINS) < type.cost) return world.message(player, ConstructionLines.ROOM_COINS, "cost" to type.cost)
        val build = pay(context, hall, row) ?: return
        Ned.take(player.inventory, EstateAgent.COINS, type.cost)
        val top = HouseRoom(type, hall.x, hall.z, House.UPPER, hall.rotation)
        furniture.fill(top, stairSpace(type) ?: return, build)
        state.rooms += top
        houses.lay(house, state, type, Houses.Cell(top.x, top.z, top.floor), top.rotation)
        climb(player, house, hall, loc, House.UPPER)
        logger.info { "${player.username} built a ${type.key} at ${top.x}, ${top.z} upstairs, over their staircase, for ${type.cost} coins" }
    }


    companion object {
        /** A staircase's foot (Climb-up): `poh_stairs_3` to `5`. */
        val FOOT = setOf(13497, 13499, 13501)

        /** A staircase's top (Climb-down): `poh_stairstop_3` to `5`. */
        val TOP = setOf(13498, 13500, 13502)

        /** The spiral staircases (Climb, Climb-up, Climb-down), the same loc at the foot and the top. */
        val SPIRALS = setOf(13503, 13505)

        /** Every staircase's op 4. */
        const val REMOVE_ROOM = 4

        /**
         * Under this key a ground floor hall's built map keeps [DOWN_VALUE] while its staircase goes down to the dungeon
         * (step CON10e): the staircase is saved as its foot either way, as a spiral is the same loc at both ends.
         */
        const val DOWN = -1
        const val DOWN_VALUE = 1

        /**
         * [type]'s stair space: `poh_hall1_1_stairs_up` and `_top`, `poh_hall2_1_stairs_up` and `_top`, and the dungeon
         * stairs room's, the skill hall's `_stairs_up`; null for any other room.
         */
        fun stairSpace(type: RoomType): Int? = when (type) {
            RoomType.SKILL_HALL, RoomType.DUNGEON_STAIRS -> 15380
            RoomType.SKILL_HALL_STAIRS -> 15381
            RoomType.QUEST_HALL -> 15390
            RoomType.QUEST_HALL_STAIRS -> 15391
            else -> null
        }

        /** Whether [room]'s staircase goes down to the dungeon. */
        fun down(room: HouseRoom): Boolean = room.built[DOWN] == DOWN_VALUE

        /** Marks [room]'s staircase as going down, on the ground floor, or not. */
        fun setDown(room: HouseRoom, down: Boolean) {
            if (down && room.floor == House.GROUND) room.built[DOWN] = DOWN_VALUE else room.built.remove(DOWN)
        }

        /** What [hotspot] in [room] shows with [built] on it: a staircase going down shows its top. */
        fun shown(room: HouseRoom, hotspot: Int, built: Int): Int {
            // A throne room's trapdoor shows as its floor decoration (step CON10h).
            if (built == Oubliette.FLOOR_TRAPDOOR) return Oubliette.FLOOR_DECORATION
            if (hotspot != stairSpace(room.type) || !down(room)) return built
            return staircase(room)?.let { FurnitureBuilds.BUILDS[it]?.locFor(FurnitureBuilds.STAIRS_TOP) } ?: built
        }

        /** The loc kept in [room]'s built map on [hotspot] for [loc] shown there: [shown] the other way. */
        fun stored(room: HouseRoom, hotspot: Int, loc: Int): Int {
            val built = room.built[hotspot] ?: return loc
            return if (loc == shown(room, hotspot, built)) built else loc
        }

        /** The staircase (its furniture row) built in [room], if any. */
        fun staircase(room: HouseRoom): Int? {
            val space = stairSpace(room.type) ?: return null
            return FurnitureBuilds.builtRow(room.built, space, room.type)?.takeIf { it in FurnitureBuilds.STAIRCASES }
        }

        private fun isHall(type: RoomType) = type == RoomType.SKILL_HALL || type == RoomType.QUEST_HALL

        /**
         * The room at the other end of [room]'s stair space, in the same cell and turned the same way: over a ground
         * floor hall, the hall at the top of a staircase upstairs, or below it the dungeon's stairs room when its
         * staircase goes down; from upstairs, the hall below unless its staircase goes down; from the dungeon, the hall
         * above when its staircase goes down or its stair space is bare. Null when there is none.
         */
        fun otherEnd(state: HouseState, room: HouseRoom): HouseRoom? {
            if (stairSpace(room.type) == null) return null
            val (floor, fits) = when (room.floor) {
                House.UPPER -> House.GROUND to { other: HouseRoom -> isHall(other.type) && !down(other) }
                House.DUNGEON -> House.GROUND to { other: HouseRoom -> isHall(other.type) && (down(other) || bare(other)) }
                else -> if (down(room)) {
                    House.DUNGEON to { other: HouseRoom -> other.type == RoomType.DUNGEON_STAIRS }
                } else {
                    House.UPPER to { other: HouseRoom -> other.type == RoomType.SKILL_HALL_STAIRS || other.type == RoomType.QUEST_HALL_STAIRS }
                }
            }
            val other = state.room(room.x, room.z, floor) ?: return null
            return other.takeIf { fits(it) && it.rotation == room.rotation }
        }

        /** Whether [room]'s staircase leads to the other floor: the room at its other end has the same staircase. */
        fun connected(state: HouseState, room: HouseRoom): Boolean {
            val row = staircase(room) ?: return false
            val other = otherEnd(state, room) ?: return false
            return staircase(other) == row
        }

        /** Whether nothing is built at [room]'s stair space's place. */
        fun bare(room: HouseRoom): Boolean {
            val space = stairSpace(room.type) ?: return false
            return FurnitureBuilds.siblings(space, room.type).none { it in room.built }
        }

        /**
         * Whether staircase [row] can go in [room], going [down] from a ground floor hall: up from the ground floor
         * anywhere; down where the dungeon's stairs room below, if any, is bare or holds [row]; upstairs over a hall whose
         * place is bare or holds [row]; in the dungeon under a hall whose staircase goes down with [row], or is bare, or
         * under none (GUESSED: the staircase waits for one).
         */
        fun fits(state: HouseState, room: HouseRoom, row: Int, down: Boolean = false): Boolean = when (room.floor) {
            House.UPPER -> otherEnd(state, room)?.let { bare(it) || staircase(it) == row } == true
            House.DUNGEON -> otherEnd(state, room)?.let { bare(it) || staircase(it) == row } ?: true
            else -> !down || state.room(room.x, room.z, House.DUNGEON)?.takeIf { it.type == RoomType.DUNGEON_STAIRS && it.rotation == room.rotation }
                ?.let { bare(it) || staircase(it) == row } ?: true
        }

        /**
         * Before staircase [row] goes in [room]: on the ground floor, the prompt for its way; elsewhere, the check that it
         * is the staircase at the other end ([fits]). Whether it goes down, or null (with a message, but for a prompt left)
         * where it can't go in.
         */
        suspend fun prepare(world: World, context: ScriptContext, state: HouseState, room: HouseRoom, row: Int): Boolean? {
            val player = context.player
            var down = false
            if (room.floor == House.GROUND) {
                var pick = 0
                world.dialogues.start(context) {
                    pick = choice(ConstructionLines.STAIRS_UP, ConstructionLines.STAIRS_DOWN, title = text(ConstructionLines.STAIRS_TITLE))
                }
                down = when (pick) {
                    1 -> false
                    2 -> true
                    else -> return null
                }
            }
            if (fits(state, room, row, down)) return down
            world.message(player, ConstructionLines.STAIRS_NO_MATCH)
            return null
        }

        /**
         * After a room upstairs or in the dungeon at [cell] goes: whoever stood in it, and everyone on that floor once no
         * staircase leads from it, goes to the ground floor on the same tile, or the nearest one there they can stand on (GUESSED).
         */
        fun strand(world: World, house: Houses.Open, state: HouseState, cell: Houses.Cell) {
            val way = state.rooms.any { it.floor == cell.floor && connected(state, it) }
            val instance = house.instance
            for (player in world.onlinePlayers) {
                if (player.level != cell.floor || !instance.contains(player.x, player.z)) continue
                val inCell = (player.x - instance.baseX) shr 3 == cell.x && (player.z - instance.baseZ) shr 3 == cell.z
                if (!inCell && way) continue
                val (x, z) = standable(world, house, player.x, player.z, House.GROUND)
                world.teleport(player, x, z, House.GROUND)
            }
        }

        /**
         * [x], [z] on [level] if a player can stand there, else the nearest tile of [house] there that one can (exploit review
         * R73A-4: a climb or a stranding kept the tile, furniture or no room under it). GUESSED: nearest by rings out to a
         * room's width; none found, the tile as it was.
         */
        fun standable(world: World, house: Houses.Open, x: Int, z: Int, level: Int): Pair<Int, Int> {
            if (world.canStand(x, z, level)) return x to z
            for (r in 1..8) for (dx in -r..r) for (dz in -r..r) {
                if (maxOf(kotlin.math.abs(dx), kotlin.math.abs(dz)) != r) continue
                val tx = x + dx
                val tz = z + dz
                if (house.instance.contains(tx, tz) && world.canStand(tx, tz, level)) return tx to tz
            }
            return x to z
        }
    }
}
