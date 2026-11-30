package osrsps.game.skill.construction

import io.github.oshai.kotlinlogging.KotlinLogging
import osrsps.game.AllSettings
import osrsps.game.FrameSlot
import osrsps.game.GameLines
import osrsps.game.Player
import osrsps.game.Skill
import osrsps.game.World
import osrsps.game.content.Ned
import osrsps.game.content.arriveDelay
import osrsps.game.content.message
import osrsps.game.dialogue.Chatbox
import osrsps.game.script.ScriptContext
import osrsps.game.zone.ZoneLoc

private val logger = KotlinLogging.logger {}

/**
 * A piece of furniture a hotspot can hold, from the cache's `furniture` table ([osrsps.cache.FurnitureLoader]): its
 * row, its name and icon (`model_obj`) in the creation menu, its materials (obj and count; `any_nails` is any nails)
 * and its Construction level, and any other skill's level it needs (by stat id: the barrels' Cooking). [hidden] rows are
 * left out of the menu, as the table says. [upgradeFrom] (`upgrade_source_relative`) makes it an upgrade: it is built
 * over the piece that many places before it in its hotspot's list, or on an empty hotspot when that is before the first
 * (the client's own check, script5921).
 */
data class FurnitureOption(
    val row: Int,
    val name: String,
    val icon: Int,
    val materials: List<Pair<Int, Int>>,
    val level: Int,
    val hidden: Boolean = false,
    val otherLevels: List<Pair<Int, Int>> = emptyList(),
    val upgradeFrom: Int? = null,
)

/** The cache's furniture by room type id ([RoomType.id]): each hotspot's choices, in the order the room lists them. */
class FurnitureData(val rooms: Map<Int, List<List<FurnitureOption>>>) {
    /** What hotspot [index] of a [roomType] room can hold, in its menu's order (hidden ones included). */
    fun options(roomType: Int, index: Int): List<FurnitureOption> = rooms[roomType]?.getOrNull(index).orEmpty()

    companion object {
        val NONE = FurnitureData(emptyMap())
    }
}

/**
 * What the cache doesn't hold about furniture: which hotspot loc is which of its room's hotspots, and what each piece
 * becomes once built and the XP it gives. Built locs are matched to the furniture rows by the order of their names
 * (`poh_chair1` to `poh_chair7` for the seven chairs, `poh_rugcorner1` to `3` for the three plain rugs; inferred). XP is
 * the Wiki's (Chair space page; the Parlour page for the rest of the parlour).
 */
object FurnitureBuilds {
    /**
     * A hotspot loc type: the room it is in, its place in the room's hotspot list (`poh_parlour_1` is the first), and for
     * a place with more than one loc type (a rug's corners, sides and middle; the bookcase's scroll rack) which it is.
     * [only] is the one type of its room it is in, when its room's types share the rest: a hall's stair space is the
     * staircase's foot in the hall and its top in the hall at the top of a staircase ([RoomType.upstairs]). [also] are
     * the other room types it is in, at the same place with the same pieces (step CON10e: the dungeon rooms share their
     * door, lighting and decoration spaces, and the dungeon stairs room has the skill hall's rug and stair space).
     */
    data class Hotspot(val room: RoomType, val index: Int, val variant: String? = null, val only: RoomType? = null, val also: Set<RoomType> = emptySet()) {
        /** Whether it is one of a [type] room's hotspots. */
        fun isIn(type: RoomType): Boolean = (if (only != null) type == only else type.base == room) || type in also
    }

    /**
     * What a piece of furniture (by its row) builds as, its XP (and any Farming XP: the garden's trees and plants), and
     * on a [Hotspot.variant] what it builds as there.
     */
    data class Build(val loc: Int, val xp: Int, val variants: Map<String, Int> = emptyMap(), val farmingXp: Int = 0) {
        fun locFor(variant: String?): Int = variant?.let { variants[it] } ?: loc
    }

    /** The parlour's three chair spaces (`poh_parlour_1` to `_3`, "Chair space"). */
    const val CHAIR_SPACE_1 = 4515
    const val CHAIR_SPACE_2 = 4516
    const val CHAIR_SPACE_3 = 4517

    private const val MIDDLE = "middle"
    private const val SIDE = "side"
    private const val CORNER = "corner"

    /** The league hall's three pedestal spaces, whose pedestals are each their own loc (CON10o). */
    private const val PEDESTAL_1 = "pedestal_1"
    private const val PEDESTAL_2 = "pedestal_2"
    private const val PEDESTAL_3 = "pedestal_3"
    private const val SCROLLS = "scrolls"
    private const val CROCKERY = "crockery"
    private const val STOOL = "stool"
    private const val BIG = "big"
    private const val SMALL = "small"
    private const val END = "end"
    private const val OUTER = "outer"
    private const val INNER = "inner"
    private const val EDGE = "edge"
    private const val PATH_1 = "path1"
    private const val PATH_2 = "path2"
    private const val PATH_3 = "path3"
    private const val PATH_CORNER = "path_corner"
    private const val POST = "post"
    private const val POST_M = "post_m"
    private const val RIGHT = "right"
    private const val FEATURE = "feature"
    private const val MAT = "mat"
    private const val THRONE = "throne"
    private const val STAIRS = "stairs"
    private const val TOP = "top"
    private const val PIT = "pit"
    private const val OGRE = "ogre"
    private const val DOOR = "door"

    /** The [Hotspot.variant] of a staircase's top ([Stairs.shown] shows it on a ground floor hall's staircase going down). */
    const val STAIRS_TOP = TOP

    /** The dungeon stairs room alone, for the hall hotspots it shares ([Hotspot.also]). */
    private val DUNGEON_STAIRS_ONLY = setOf(RoomType.DUNGEON_STAIRS)

    /** The workshop's five tool spaces (`poh_workshop_3a` to `_3e`), in order. */
    private val TOOL_SPACES = listOf("a", "b", "c", "d", "e")

    /** A [Build.variants] value for a hotspot the piece leaves as it is: still a hotspot, nothing built on it. */
    const val NONE = -1

    val HOTSPOTS: Map<Int, Hotspot> = mapOf(
        CHAIR_SPACE_1 to Hotspot(RoomType.PARLOUR, 0),
        CHAIR_SPACE_2 to Hotspot(RoomType.PARLOUR, 1),
        CHAIR_SPACE_3 to Hotspot(RoomType.PARLOUR, 2),
        // poh_parlour_4_middle, _side, _corner; poh_parlour_5 and _5_scrolls; poh_parlour_6 (fireplace); _7 (curtains).
        4518 to Hotspot(RoomType.PARLOUR, 3, MIDDLE),
        4519 to Hotspot(RoomType.PARLOUR, 3, SIDE),
        4520 to Hotspot(RoomType.PARLOUR, 3, CORNER),
        4521 to Hotspot(RoomType.PARLOUR, 4),
        4522 to Hotspot(RoomType.PARLOUR, 4, SCROLLS),
        4523 to Hotspot(RoomType.PARLOUR, 5),
        4524 to Hotspot(RoomType.PARLOUR, 6),
        // poh_kitchen_1 (stove), _2 and _2_crockery (shelves), _3 (barrel), _4 (pet bed), _5 (larder), _6 (sink),
        // _7 (table), _8 (spice rack).
        15398 to Hotspot(RoomType.KITCHEN, 0),
        15399 to Hotspot(RoomType.KITCHEN, 1),
        15400 to Hotspot(RoomType.KITCHEN, 1, CROCKERY),
        15401 to Hotspot(RoomType.KITCHEN, 2),
        15402 to Hotspot(RoomType.KITCHEN, 3),
        15403 to Hotspot(RoomType.KITCHEN, 4),
        15404 to Hotspot(RoomType.KITCHEN, 5),
        15405 to Hotspot(RoomType.KITCHEN, 6),
        37620 to Hotspot(RoomType.KITCHEN, 7),
        // poh_dining_room_1 (table), _2 and _3 (seating), _4 (fireplace), _5 (curtains), _6 (decoration), _7 (bell-pull).
        15298 to Hotspot(RoomType.DINING_ROOM, 0),
        15299 to Hotspot(RoomType.DINING_ROOM, 1),
        15300 to Hotspot(RoomType.DINING_ROOM, 2),
        15301 to Hotspot(RoomType.DINING_ROOM, 3),
        15302 to Hotspot(RoomType.DINING_ROOM, 4),
        15303 to Hotspot(RoomType.DINING_ROOM, 5),
        15304 to Hotspot(RoomType.DINING_ROOM, 6),
        // poh_workshop_1 (workbench) and its stool, _2 (clockmaking) and its stool, _3a to _3e (tools), _4 (repair) and
        // its stool, _5 (heraldry).
        15439 to Hotspot(RoomType.WORKSHOP, 0),
        15440 to Hotspot(RoomType.WORKSHOP, 0, STOOL),
        15441 to Hotspot(RoomType.WORKSHOP, 1),
        15442 to Hotspot(RoomType.WORKSHOP, 1, STOOL),
        15443 to Hotspot(RoomType.WORKSHOP, 2, "a"),
        15444 to Hotspot(RoomType.WORKSHOP, 2, "b"),
        15445 to Hotspot(RoomType.WORKSHOP, 2, "c"),
        15446 to Hotspot(RoomType.WORKSHOP, 2, "d"),
        15447 to Hotspot(RoomType.WORKSHOP, 2, "e"),
        15448 to Hotspot(RoomType.WORKSHOP, 3),
        15449 to Hotspot(RoomType.WORKSHOP, 3, STOOL),
        15450 to Hotspot(RoomType.WORKSHOP, 4),
        // poh_crude_garden_1 (centrepiece), _2 (big tree), _3 (tree), _4 and _5 (big plants), _6 and _7 (small plants): the
        // Rimmington style's. Left out: the tip jar space (poh_garden_8), whose jar needs platinum tokens and tipping.
        House.CENTREPIECE_SPACE to Hotspot(RoomType.GARDEN, 0),
        15362 to Hotspot(RoomType.GARDEN, 1, BIG),
        15363 to Hotspot(RoomType.GARDEN, 2),
        15364 to Hotspot(RoomType.GARDEN, 3),
        15365 to Hotspot(RoomType.GARDEN, 4),
        15366 to Hotspot(RoomType.GARDEN, 5),
        15367 to Hotspot(RoomType.GARDEN, 6),
        // poh_posh_garden_1 (centrepiece), _4 (fencing), _5end, _5mid and _5cor (hedging), _2 and _3 (big plants), _6 and _7
        // (small plants): the formal garden's (step CON10a). Left out: its tip jar space, as the garden's.
        15368 to Hotspot(RoomType.FORMAL_GARDEN, 0),
        15369 to Hotspot(RoomType.FORMAL_GARDEN, 1),
        15370 to Hotspot(RoomType.FORMAL_GARDEN, 2, END),
        15371 to Hotspot(RoomType.FORMAL_GARDEN, 2),
        15372 to Hotspot(RoomType.FORMAL_GARDEN, 2, CORNER),
        15373 to Hotspot(RoomType.FORMAL_GARDEN, 3),
        15374 to Hotspot(RoomType.FORMAL_GARDEN, 4),
        15375 to Hotspot(RoomType.FORMAL_GARDEN, 5, SMALL),
        15376 to Hotspot(RoomType.FORMAL_GARDEN, 6, SMALL),
        // poh_superior_garden_hotspot_*: the superior garden's (step CON10b), in its menu's order (teleport, topiary, pool,
        // theme, fence, seating twice). The theme is built on its feature space (_theme_feature, the only theme space
        // with Build) and lays its ground over the other theme spaces by their shape (outer and inner corners, edges,
        // paths and the path's corner), as a rug does. Fence middles and posts. INFERRED: seating a (_a_left and
        // _a_right, one bench's two halves) is the first seating place, b the second.
        29120 to Hotspot(RoomType.SUPERIOR_GARDEN, 0),
        29121 to Hotspot(RoomType.SUPERIOR_GARDEN, 1),
        29122 to Hotspot(RoomType.SUPERIOR_GARDEN, 2),
        29130 to Hotspot(RoomType.SUPERIOR_GARDEN, 3),
        29123 to Hotspot(RoomType.SUPERIOR_GARDEN, 3, OUTER),
        29124 to Hotspot(RoomType.SUPERIOR_GARDEN, 3, INNER),
        29125 to Hotspot(RoomType.SUPERIOR_GARDEN, 3, EDGE),
        29126 to Hotspot(RoomType.SUPERIOR_GARDEN, 3, PATH_1),
        29127 to Hotspot(RoomType.SUPERIOR_GARDEN, 3, PATH_2),
        29128 to Hotspot(RoomType.SUPERIOR_GARDEN, 3, PATH_3),
        29129 to Hotspot(RoomType.SUPERIOR_GARDEN, 3, PATH_CORNER),
        29131 to Hotspot(RoomType.SUPERIOR_GARDEN, 4),
        29132 to Hotspot(RoomType.SUPERIOR_GARDEN, 4, POST),
        29133 to Hotspot(RoomType.SUPERIOR_GARDEN, 4, POST_M),
        29136 to Hotspot(RoomType.SUPERIOR_GARDEN, 5),
        29137 to Hotspot(RoomType.SUPERIOR_GARDEN, 5, RIGHT),
        29138 to Hotspot(RoomType.SUPERIOR_GARDEN, 6),
        29139 to Hotspot(RoomType.SUPERIOR_GARDEN, 6, RIGHT),
        // poh_menagerie_*_hotspot: the menagerie's (step CON10c), both kinds (the indoor one shares the outdoor one's
        // spaces, RoomType.base), by its menu's places: the pet house, an empty place, the habitat (outdoors only: its
        // feature, and its ground's middles, sides and corners all round, as a rug), the scratching post, the arena (its
        // ring and the mat in it), the pet list and the pet feeder.
        // poh_throne_room_1 to _7: the throne room's (step CON10d), its menu's places. The floor space is the basic wood
        // style's (_3_rimmington), the only style houses have here; its benches are the dining room's rows, built as the
        // throne room's own benches.
        15426 to Hotspot(RoomType.THRONE_ROOM, 0),
        15427 to Hotspot(RoomType.THRONE_ROOM, 1),
        15434 to Hotspot(RoomType.THRONE_ROOM, 2),
        15435 to Hotspot(RoomType.THRONE_ROOM, 3),
        15436 to Hotspot(RoomType.THRONE_ROOM, 4, THRONE),
        15437 to Hotspot(RoomType.THRONE_ROOM, 5, THRONE),
        15438 to Hotspot(RoomType.THRONE_ROOM, 6),
        // poh_dungeon_2 to _7: the dungeon rooms' trap, door, lighting and decoration spaces (steps CON10e and CON10f),
        // the same loc types and the same places (the second to seventh of each room's menu) in the corridor and junction,
        // the stairs room with no traps; the treasure room has the first door space (its doors, its menu's fourth place),
        // the lighting and decoration spaces, and the oubliette the decoration space. Each door space is a double door,
        // the left leaf on _4l and _5l (west of the right one facing north, east of it facing south, as the house's own
        // doors lie). The guard spaces (poh_dungeon_1, and the stairs room's _stairs_2 and _stairs_3, its menu's second and third
        // places) take the guards (step CON10g).
        15323 to Hotspot(RoomType.DUNGEON_CORRIDOR, 0, also = setOf(RoomType.DUNGEON_JUNCTION)),
        15336 to Hotspot(RoomType.DUNGEON_STAIRS, 1),
        15337 to Hotspot(RoomType.DUNGEON_STAIRS, 2),
        15324 to Hotspot(RoomType.DUNGEON_CORRIDOR, 1, also = setOf(RoomType.DUNGEON_JUNCTION)),
        15325 to Hotspot(RoomType.DUNGEON_CORRIDOR, 2, also = setOf(RoomType.DUNGEON_JUNCTION)),
        15326 to Hotspot(RoomType.DUNGEON_CORRIDOR, 3, also = setOf(RoomType.DUNGEON_JUNCTION, RoomType.DUNGEON_STAIRS, RoomType.TREASURE_ROOM)),
        15327 to Hotspot(RoomType.DUNGEON_CORRIDOR, 3, RIGHT, also = setOf(RoomType.DUNGEON_JUNCTION, RoomType.DUNGEON_STAIRS, RoomType.TREASURE_ROOM)),
        15328 to Hotspot(RoomType.DUNGEON_CORRIDOR, 4, also = setOf(RoomType.DUNGEON_JUNCTION, RoomType.DUNGEON_STAIRS)),
        15329 to Hotspot(RoomType.DUNGEON_CORRIDOR, 4, RIGHT, also = setOf(RoomType.DUNGEON_JUNCTION, RoomType.DUNGEON_STAIRS)),
        15330 to Hotspot(RoomType.DUNGEON_CORRIDOR, 5, also = setOf(RoomType.DUNGEON_JUNCTION, RoomType.DUNGEON_STAIRS, RoomType.TREASURE_ROOM)),
        15331 to Hotspot(RoomType.DUNGEON_CORRIDOR, 6, also = setOf(RoomType.DUNGEON_JUNCTION, RoomType.DUNGEON_STAIRS, RoomType.OUBLIETTE, RoomType.TREASURE_ROOM)),
        // poh_oubliette_1 to _5: the oubliette's (step CON10h), its menu's first five places. The floor space is its pit: the
        // middle, sides and corners as a rug's (_1, _1_side, _1_corner, under the pit's ground) and its sixteen floor tiles
        // over them (_1_type8, the one the Rocnar stands on _1_type8_ogre). The prison space is the cage round the pit, its
        // door on _2_door. Then the guard, lighting and ladder spaces.
        15347 to Hotspot(RoomType.OUBLIETTE, 0, MIDDLE),
        15348 to Hotspot(RoomType.OUBLIETTE, 0, SIDE),
        15349 to Hotspot(RoomType.OUBLIETTE, 0, CORNER),
        15350 to Hotspot(RoomType.OUBLIETTE, 0, PIT),
        15351 to Hotspot(RoomType.OUBLIETTE, 0, OGRE),
        15352 to Hotspot(RoomType.OUBLIETTE, 1),
        15353 to Hotspot(RoomType.OUBLIETTE, 1, DOOR),
        15354 to Hotspot(RoomType.OUBLIETTE, 2),
        // poh_dungeon_treasure_1 and _2: the treasure room's treasure and monster spaces (step CON10i), its menu's first two places.
        15256 to Hotspot(RoomType.TREASURE_ROOM, 0),
        15257 to Hotspot(RoomType.TREASURE_ROOM, 1),
        15355 to Hotspot(RoomType.OUBLIETTE, 3),
        15356 to Hotspot(RoomType.OUBLIETTE, 4),
        26296 to Hotspot(RoomType.MENAGERIE_OUTDOORS, 0),
        26839 to Hotspot(RoomType.MENAGERIE_OUTDOORS, 2),
        26833 to Hotspot(RoomType.MENAGERIE_OUTDOORS, 2, FEATURE),
        26845 to Hotspot(RoomType.MENAGERIE_OUTDOORS, 2, SIDE),
        26851 to Hotspot(RoomType.MENAGERIE_OUTDOORS, 2, CORNER),
        26857 to Hotspot(RoomType.MENAGERIE_OUTDOORS, 3),
        26861 to Hotspot(RoomType.MENAGERIE_OUTDOORS, 4),
        26865 to Hotspot(RoomType.MENAGERIE_OUTDOORS, 4, MAT),
        26867 to Hotspot(RoomType.MENAGERIE_OUTDOORS, 5),
        26869 to Hotspot(RoomType.MENAGERIE_OUTDOORS, 6),
        // poh_hall1_1_middle, _side, _corner (the rug) and _stairs_up or _stairs_top (the stair space): the skill hall's
        // first place, one rug or one staircase. The quest hall's (poh_hall2_1_*) are the same.
        // The dungeon stairs room has the skill hall's (step CON10e: its template holds poh_hall1_1_*, and its menu's
        // first place lists the same rugs and staircases).
        15377 to Hotspot(RoomType.SKILL_HALL, 0, MIDDLE, also = DUNGEON_STAIRS_ONLY),
        15378 to Hotspot(RoomType.SKILL_HALL, 0, SIDE, also = DUNGEON_STAIRS_ONLY),
        15379 to Hotspot(RoomType.SKILL_HALL, 0, CORNER, also = DUNGEON_STAIRS_ONLY),
        15380 to Hotspot(RoomType.SKILL_HALL, 0, STAIRS, RoomType.SKILL_HALL, DUNGEON_STAIRS_ONLY),
        15381 to Hotspot(RoomType.SKILL_HALL, 0, TOP, RoomType.SKILL_HALL_STAIRS),
        15387 to Hotspot(RoomType.QUEST_HALL, 0, MIDDLE),
        15388 to Hotspot(RoomType.QUEST_HALL, 0, SIDE),
        15389 to Hotspot(RoomType.QUEST_HALL, 0, CORNER),
        15390 to Hotspot(RoomType.QUEST_HALL, 0, STAIRS, RoomType.QUEST_HALL),
        15391 to Hotspot(RoomType.QUEST_HALL, 0, TOP, RoomType.QUEST_HALL_STAIRS),
        // The combat room (step CON6). The combat ring space (poh_gr_1_*): one loc type a tile, named for the rings that
        // put something there, the walls round the ring (_wall_*) and the floor inside it (_floor_*). Then the storage
        // space (poh_combat_room_4), the decoration space (_5) and the combat dummy space (_6).
        15277 to Hotspot(RoomType.COMBAT_ROOM, 0, RING_WALL),
        15278 to Hotspot(RoomType.COMBAT_ROOM, 0, RING_BLUE_CORNER),
        15279 to Hotspot(RoomType.COMBAT_ROOM, 0, RING_CORNER),
        15280 to Hotspot(RoomType.COMBAT_ROOM, 0, RING_EVERY_WALL),
        15281 to Hotspot(RoomType.COMBAT_ROOM, 0, RING_RED_CORNER),
        15282 to Hotspot(RoomType.COMBAT_ROOM, 0, RING_BEAM_CORNER),
        15283 to Hotspot(RoomType.COMBAT_ROOM, 0, PEDESTAL_WALL),
        15284 to Hotspot(RoomType.COMBAT_ROOM, 0, PEDESTAL_BEAM_WALL),
        15285 to Hotspot(RoomType.COMBAT_ROOM, 0, BEAM_WALL),
        15286 to Hotspot(RoomType.COMBAT_ROOM, 0, RING_BEAM_WALL),
        15287 to Hotspot(RoomType.COMBAT_ROOM, 0, RING_PEDESTAL_WALL),
        15288 to Hotspot(RoomType.COMBAT_ROOM, 0, FLOOR_N),
        15289 to Hotspot(RoomType.COMBAT_ROOM, 0, FLOOR_NE),
        15290 to Hotspot(RoomType.COMBAT_ROOM, 0, FLOOR_NW),
        15291 to Hotspot(RoomType.COMBAT_ROOM, 0, FLOOR_SIDE),
        15292 to Hotspot(RoomType.COMBAT_ROOM, 0, FLOOR_MIDDLE),
        15293 to Hotspot(RoomType.COMBAT_ROOM, 0, FLOOR_S),
        15294 to Hotspot(RoomType.COMBAT_ROOM, 0, FLOOR_SW),
        15295 to Hotspot(RoomType.COMBAT_ROOM, 0, FLOOR_SE),
        15296 to Hotspot(RoomType.COMBAT_ROOM, 3),
        15297 to Hotspot(RoomType.COMBAT_ROOM, 4),
        29335 to Hotspot(RoomType.COMBAT_ROOM, 5),
        // The games room (step CON6e): its game space (poh_games_room_2, 2 by 2), prize chest space (_4), stone space
        // (_5), elemental balance space (_6) and ranging game space (_7), the second and fourth to seventh of its places.
        15342 to Hotspot(RoomType.GAMES_ROOM, 1),
        15343 to Hotspot(RoomType.GAMES_ROOM, 3),
        15344 to Hotspot(RoomType.GAMES_ROOM, 4),
        15345 to Hotspot(RoomType.GAMES_ROOM, 5),
        15346 to Hotspot(RoomType.GAMES_ROOM, 6),
        // The costume room (step CON7d): its cape rack, magic wardrobe (1 by 3), toy box, treasure chest, fancy dress box
        // (2 by 2) and armour case spaces (poh_cos_room_*_hotspot), its first, second and fourth to seventh places in the
        // cache's table (each place's pieces say which space it is).
        18810 to Hotspot(RoomType.COSTUME_ROOM, 0),
        18811 to Hotspot(RoomType.COSTUME_ROOM, 1),
        18812 to Hotspot(RoomType.COSTUME_ROOM, 3),
        18813 to Hotspot(RoomType.COSTUME_ROOM, 4),
        18814 to Hotspot(RoomType.COSTUME_ROOM, 5),
        18815 to Hotspot(RoomType.COSTUME_ROOM, 6),
        // The portal chamber (step CON7c): its three portal spaces (poh_teleroom_1 to _3, 2 by 1) and centrepiece space
        // (_7, 2 by 2), its fourth to seventh places in the cache's table (its first three are empty).
        15406 to Hotspot(RoomType.PORTAL_CHAMBER, 3),
        15407 to Hotspot(RoomType.PORTAL_CHAMBER, 4),
        15408 to Hotspot(RoomType.PORTAL_CHAMBER, 5),
        15409 to Hotspot(RoomType.PORTAL_CHAMBER, 6),
        // The study (step CON7a): its lectern space (poh_study_1, 3 by 3), globe space (_2, 3 by 3), crystal ball space
        // (_4), wall chart spaces (_5), telescope space (_6) and bookcase spaces (_7), its first, second and fourth to
        // seventh places.
        // The chapel (step CON8): its icon space (poh_chapel_1), altar space (_2), lamp spaces (_3), window spaces
        // (poh_chapelwindow_hotspot_rimmington, the house's location's), rug (_5_middle, _side, _corner), statue spaces
        // (_6) and musical space (_7).
        15269 to Hotspot(RoomType.CHAPEL, 0),
        15270 to Hotspot(RoomType.CHAPEL, 1),
        15271 to Hotspot(RoomType.CHAPEL, 2),
        13730 to Hotspot(RoomType.CHAPEL, 3),
        15272 to Hotspot(RoomType.CHAPEL, 4, MIDDLE),
        15273 to Hotspot(RoomType.CHAPEL, 4, SIDE),
        15274 to Hotspot(RoomType.CHAPEL, 4, CORNER),
        15275 to Hotspot(RoomType.CHAPEL, 5),
        15276 to Hotspot(RoomType.CHAPEL, 6),
        // poh_bedroom_1_doublebed (bed), _2 (wardrobe), _3 (dresser), _4 (curtains), _5_middle, _side, _corner (rug), _6
        // (fireplace), _7 (clock or money bag).
        15260 to Hotspot(RoomType.BEDROOM, 0),
        15261 to Hotspot(RoomType.BEDROOM, 1),
        15262 to Hotspot(RoomType.BEDROOM, 2),
        15263 to Hotspot(RoomType.BEDROOM, 3),
        15264 to Hotspot(RoomType.BEDROOM, 4, MIDDLE),
        15265 to Hotspot(RoomType.BEDROOM, 4, SIDE),
        15266 to Hotspot(RoomType.BEDROOM, 4, CORNER),
        15267 to Hotspot(RoomType.BEDROOM, 5),
        15268 to Hotspot(RoomType.BEDROOM, 6),
        15420 to Hotspot(RoomType.STUDY, 0),
        15421 to Hotspot(RoomType.STUDY, 1),
        15422 to Hotspot(RoomType.STUDY, 3),
        15423 to Hotspot(RoomType.STUDY, 4),
        15424 to Hotspot(RoomType.STUDY, 5),
        15425 to Hotspot(RoomType.STUDY, 6),
        // The achievement gallery (step CON10j): its altar, adventure log, jewellery box, boss lair, display and quest list
        // spaces (poh_achievement_hotspot_altar, _log, _jewellerybox, _lair, _display, _questlist), its six places in order.
        29140 to Hotspot(RoomType.ACHIEVEMENT_GALLERY, 0),
        29141 to Hotspot(RoomType.ACHIEVEMENT_GALLERY, 1),
        29142 to Hotspot(RoomType.ACHIEVEMENT_GALLERY, 2),
        29143 to Hotspot(RoomType.ACHIEVEMENT_GALLERY, 3),
        29144 to Hotspot(RoomType.ACHIEVEMENT_GALLERY, 4),
        29145 to Hotspot(RoomType.ACHIEVEMENT_GALLERY, 5),
        // The portal nexus room (step CON10m): its nexus space, rug spaces, curtain spaces and two amulet spaces
        // (poh_telenexus_1, _2_middle, _2_side, _2_corner, _3, poh_nexus_4_amulet, _5_amulet), the room's places in order.
        33346 to Hotspot(RoomType.PORTAL_NEXUS, 0),
        33347 to Hotspot(RoomType.PORTAL_NEXUS, 1, MIDDLE),
        33349 to Hotspot(RoomType.PORTAL_NEXUS, 1, SIDE),
        33350 to Hotspot(RoomType.PORTAL_NEXUS, 1, CORNER),
        33351 to Hotspot(RoomType.PORTAL_NEXUS, 2),
        33352 to Hotspot(RoomType.PORTAL_NEXUS, 3),
        33353 to Hotspot(RoomType.PORTAL_NEXUS, 4),
        // The league hall (step CON10o): its three pedestal spaces, each with its own pedestals, its rug spaces, and its
        // trophy case, banner stand, outfit stand, statue and accomplishment scroll spaces (poh_leaguehall_*_hotspot),
        // the room's places in order.
        41024 to Hotspot(RoomType.LEAGUE_HALL, 0, PEDESTAL_1),
        41025 to Hotspot(RoomType.LEAGUE_HALL, 1, PEDESTAL_2),
        41026 to Hotspot(RoomType.LEAGUE_HALL, 2, PEDESTAL_3),
        41031 to Hotspot(RoomType.LEAGUE_HALL, 3, MIDDLE),
        41032 to Hotspot(RoomType.LEAGUE_HALL, 3, SIDE),
        41033 to Hotspot(RoomType.LEAGUE_HALL, 3, CORNER),
        41027 to Hotspot(RoomType.LEAGUE_HALL, 4),
        41028 to Hotspot(RoomType.LEAGUE_HALL, 5),
        41029 to Hotspot(RoomType.LEAGUE_HALL, 6),
        41030 to Hotspot(RoomType.LEAGUE_HALL, 7),
        41034 to Hotspot(RoomType.LEAGUE_HALL, 8),
    )

    // The combat ring space's tiles, by their loc names: poh_gr_1_wall_combat, _bluecorner, _cobat_corner, _everything,
    // _redcorner, _combat_agility_corner, _ranging, _ranging_agility, _agility, _combat_agility, _ranging_combat; and
    // _floor_n, _ne, _nw, _side, _middle, _s, _sw, _se. "Combat" is the three fighting rings, "ranging" the pedestals,
    // "agility" the balance beam.
    private const val RING_WALL = "ring_wall"
    private const val RING_BLUE_CORNER = "ring_blue_corner"
    private const val RING_CORNER = "ring_corner"
    private const val RING_EVERY_WALL = "ring_every_wall"
    private const val RING_RED_CORNER = "ring_red_corner"
    private const val RING_BEAM_CORNER = "ring_beam_corner"
    private const val PEDESTAL_WALL = "pedestal_wall"
    private const val PEDESTAL_BEAM_WALL = "pedestal_beam_wall"
    private const val BEAM_WALL = "beam_wall"
    private const val RING_BEAM_WALL = "ring_beam_wall"
    private const val RING_PEDESTAL_WALL = "ring_pedestal_wall"
    private const val FLOOR_N = "floor_n"
    private const val FLOOR_NE = "floor_ne"
    private const val FLOOR_NW = "floor_nw"
    private const val FLOOR_SIDE = "floor_side"
    private const val FLOOR_MIDDLE = "floor_middle"
    private const val FLOOR_S = "floor_s"
    private const val FLOOR_SW = "floor_sw"
    private const val FLOOR_SE = "floor_se"

    private val RING_WALLS = listOf(RING_WALL, RING_EVERY_WALL, RING_BEAM_WALL, RING_PEDESTAL_WALL)
    private val RING_CORNERS = listOf(RING_CORNER, RING_BLUE_CORNER, RING_RED_CORNER, RING_BEAM_CORNER)
    private val FLOOR_CORNERS = listOf(FLOOR_NW, FLOOR_NE, FLOOR_SW, FLOOR_SE)
    private val FLOOR_SIDES = listOf(FLOOR_N, FLOOR_S, FLOOR_SIDE)
    private val RING_SPACE = RING_WALLS + RING_CORNERS + listOf(PEDESTAL_WALL, PEDESTAL_BEAM_WALL, BEAM_WALL) + FLOOR_CORNERS + FLOOR_SIDES + FLOOR_MIDDLE

    /**
     * One of the combat ring space's pieces: [parts] by tile kind, every other tile of the space bare. The ring's
     * walls, by the hotspots' names: a fighting ring's rope goes on every "combat" wall and corner, a mat on the floor
     * (corners, sides and middle).
     */
    private fun ringSpace(xp: Int, parts: Map<String, Int>) = Build(parts.values.first(), xp, RING_SPACE.associateWith { parts[it] ?: NONE })

    /** A boxing, fencing or combat ring: [rope] on the walls, [corner] on the two plain corners, the mat on the floor. */
    private fun fightingRing(xp: Int, rope: Int, corner: Int, blue: Int, red: Int, matCorner: Int, matSide: Int, matMiddle: Int) = ringSpace(
        xp,
        RING_WALLS.associateWith { rope } + mapOf(RING_CORNER to corner, RING_BEAM_CORNER to corner, RING_BLUE_CORNER to blue, RING_RED_CORNER to red) +
            FLOOR_CORNERS.associateWith { matCorner } + FLOOR_SIDES.associateWith { matSide } + mapOf(FLOOR_MIDDLE to matMiddle),
    )

    /** A rug: its corners, sides and middle; in a hall it leaves the stair space bare. */
    private fun rug(corner: Int, side: Int, middle: Int, xp: Int) =
        Build(middle, xp, mapOf(CORNER to corner, SIDE to side, MIDDLE to middle, STAIRS to NONE, TOP to NONE))

    /**
     * A staircase: [foot] on a hall's stair space, [top] on the stair space of the hall at its top; the rug's spaces
     * round it stay bare (GUESSED: the cache puts both in one place, so a hall has a rug or a staircase).
     */
    private fun staircase(foot: Int, top: Int, xp: Int) = Build(foot, xp, mapOf(CORNER to NONE, SIDE to NONE, MIDDLE to NONE, TOP to top))

    private fun shelves(loc: Int, crockery: Int, xp: Int) = Build(loc, xp, mapOf(CROCKERY to crockery))

    private fun bookcase(loc: Int, scrolls: Int, xp: Int) = Build(loc, xp, mapOf(SCROLLS to scrolls))

    /** A garden tree: on the tree space [loc], on the big tree space [big]; as much Farming XP as Construction (the Garden page). */
    private fun tree(loc: Int, big: Int, xp: Int) = Build(loc, xp, mapOf(BIG to big), farmingXp = xp)

    private fun plant(loc: Int, xp: Int) = Build(loc, xp, farmingXp = xp)

    /** A formal garden hedge: its middle form [end] + 2 on the middle spaces, [end] and [end] + 1 (its corner) on the others. */
    private fun hedge(end: Int, xp: Int) = Build(end + 2, xp, mapOf(END to end, CORNER to end + 1), farmingXp = xp)

    /** A formal garden flower: [big] on a big plant space, [small] on a small one. */
    private fun flower(big: Int, small: Int, xp: Int) = Build(big, xp, mapOf(SMALL to small), farmingXp = xp)

    /**
     * A superior garden theme: [hero] on the feature space, and its ground on the other theme spaces by their shape. One
     * [path] loc on all three path spaces, but the volcanic theme's three (`poh_theme_tzhaar_path_1` to `_3`). [farmingXp]
     * as the theme's page has it: the Zen theme's equals its Construction XP, the others give none (Codex review on #1113).
     */
    private fun theme(hero: Int, outer: Int, inner: Int, edge: Int, path: List<Int>, pathCorner: Int, xp: Int, farmingXp: Int = 0) = Build(
        hero, xp,
        mapOf(OUTER to outer, INNER to inner, EDGE to edge, PATH_1 to path[0], PATH_2 to path[1 % path.size], PATH_3 to path[2 % path.size], PATH_CORNER to pathCorner),
        farmingXp = farmingXp,
    )

    /** Menagerie habitat [k] (0 to 4): its ground on the middle spaces, its feature and its ground's sides and corners. */
    private fun habitat(k: Int, xp: Int) = Build(26840 + k, xp, mapOf(FEATURE to 26834 + k, SIDE to 26846 + k, CORNER to 26852 + k))

    private fun withStool(loc: Int, stool: Int, xp: Int) = Build(loc, xp, mapOf(STOOL to stool))

    /** Tool store [tier]: a rack of tools on each of the first [tier] tool spaces (`poh_tools1` to its own), the rest bare. */
    private fun toolStore(tier: Int) = Build(TOOLS_1 + tier - 1, 120, TOOL_SPACES.withIndex().associate { (i, space) -> space to if (i < tier) TOOLS_1 + i else NONE })

    /** `poh_tools1`; `poh_tools2` to `5` follow it. */
    const val TOOLS_1 = 6786

    /** `poh_stool_1` and `_2`. */
    private const val STOOL_1 = 6806
    private const val STOOL_2 = 6807

    /** By `furniture` row. */
    val BUILDS: Map<Int, Build> = mapOf(
        // Crude wooden chair, wooden chair, rocking chair, oak chair, oak, teak and mahogany armchairs.
        5517 to Build(6752, 58),
        5518 to Build(6753, 87),
        5519 to Build(6754, 87),
        5520 to Build(6755, 120),
        5521 to Build(6756, 180),
        5522 to Build(6757, 180),
        5523 to Build(6758, 280),
        // Brown rug, rug, opulent rug (poh_rug*1 to 3).
        5524 to rug(6759, 6760, 6761, 30),
        5525 to rug(6762, 6763, 6764, 60),
        5526 to rug(6765, 6766, 6767, 360),
        // Left out (exploit review R52B-2): the Deadman rug (5527, poh_deadman_rug*, 54114-54116) and the Raging Echoes
        // rug (5528, poh_league5_rug*, 56076-56078) and curtains (5538, 56079), which live unlocks in Deadman and Leagues.
        // Wooden, oak and mahogany bookcases, each a scroll rack on the scroll space (poh_bookcase_scrolls1 to 3).
        5529 to bookcase(6768, 6771, 115),
        5530 to bookcase(6769, 6772, 180),
        5531 to bookcase(6770, 6773, 420),
        // Clay, stone and marble fireplaces (poh_fireplace_1 to 3, unlit).
        5532 to Build(6780, 30),
        5533 to Build(6782, 40),
        5534 to Build(6784, 500),
        // Torn curtains, curtains, opulent curtains (poh_curtains_1 to 3).
        5535 to Build(6774, 132),
        5536 to Build(6775, 225),
        5537 to Build(6776, 315),
        // The kitchen (the Kitchen page's XP). Stoves: firepit, with hook, with pot, small and large ovens, steel and
        // fancy ranges (poh_stove_1 to 7, without their kettle or pot).
        5539 to Build(13528, 40),
        5540 to Build(13529, 60),
        5541 to Build(13531, 80),
        5542 to Build(13533, 80),
        5543 to Build(13536, 100),
        5544 to Build(13539, 120),
        5545 to Build(13542, 160),
        // Wooden shelves 1 to 3, oak 1 and 2, teak 1 and 2 (poh_kitchen_shelves_1 to 7, each with its crockery).
        5546 to shelves(13545, 13552, 87),
        5547 to shelves(13546, 13553, 147),
        5548 to shelves(13547, 13554, 147),
        5549 to shelves(13548, 13555, 240),
        5550 to shelves(13549, 13556, 240),
        5551 to shelves(13550, 13557, 330),
        5552 to shelves(13551, 13558, 930),
        // Beer, cider, Asgarnian ale, Greenman's ale, Dragon bitter and Chef's Delight barrels (poh_barrel_1 to 6).
        5553 to Build(13568, 87),
        5554 to Build(13569, 91),
        5555 to Build(13570, 184),
        5556 to Build(13571, 184),
        5557 to Build(13572, 224),
        5558 to Build(13573, 224),
        // Cat blanket, cat basket, cushioned basket (poh_pet_1 to 3).
        5559 to Build(13574, 15),
        5560 to Build(13575, 58),
        5561 to Build(13576, 58),
        // Wooden, oak and teak larders (poh_larder_1 to 3).
        5562 to Build(13565, 228),
        5563 to Build(13566, 480),
        5564 to Build(13567, 750),
        // Pump and drain, pump and tub, sink (poh_sink_1 to 3) and the gold sink (poh_sink_4).
        5565 to Build(13559, 100),
        5566 to Build(13561, 200),
        5567 to Build(13563, 300),
        5568 to Build(26458, 11144),
        // Wooden, oak and teak kitchen tables (poh_kitchentable_1 to 3).
        5569 to Build(13577, 87),
        5570 to Build(13578, 180),
        5571 to Build(13579, 270),
        // The spice rack (poh_kitchen_rack_1).
        5572 to Build(37621, 374),
        // The dining room (the Dining room page's XP; its fireplace and curtains are the parlour's rows). Wood, oak, carved
        // oak, teak, carved teak, mahogany and opulent tables (poh_diningtable_1 to 7).
        5573 to Build(13293, 115),
        5574 to Build(13294, 240),
        5575 to Build(13295, 360),
        5576 to Build(13296, 360),
        5577 to Build(13297, 600),
        5578 to Build(13298, 840),
        5579 to Build(13299, 3100),
        // Wooden, oak, carved oak, teak, carved teak, mahogany and gilded benches (poh_diningchairs_1 to 7).
        5580 to Build(13300, 115),
        5581 to Build(13301, 240),
        5582 to Build(13302, 240),
        5583 to Build(13303, 360),
        // In the throne room, its own (poh_throneroom_bench_1 to 3, step CON10d; the Throne room page: the same rows).
        5584 to Build(13304, 360, mapOf(THRONE to 13694)),
        5585 to Build(13305, 560, mapOf(THRONE to 13695)),
        5586 to Build(13306, 1760, mapOf(THRONE to 13696)),
        // Rope bell-pull, bell-pull, posh bell-pull (poh_bellpull_1 to 3).
        5590 to Build(13307, 64),
        5591 to Build(13308, 120),
        5592 to Build(13309, 420),
        // The Greenman carving (poh_greenman_wall_decoration); 0 XP, as the page has it.
        6027 to Build(57012, 0),
        // The workshop (the Workshop page's XP). Wooden, oak and steel framed workbenches and the benches with a vice and a
        // lathe (poh_workbench_1 to 5); crafting tables 1 to 4 (poh_clockmaking_1 to 4, the clockmaker's bench); tool
        // stores 1 to 5; the repair bench, whetstone and armour stand (poh_repair_1 to 3); the pluming stand, shield easel
        // and banner easel (poh_repair_4 to 6). GUESSED: which stool goes with which bench (the first for the workbench
        // and the repair bench, the second for the clockmaker's).
        5749 to withStool(6791, STOOL_1, 143),
        5750 to withStool(6792, STOOL_1, 300),
        5751 to withStool(6793, STOOL_1, 440),
        5752 to withStool(6794, STOOL_1, 140),
        5753 to withStool(6795, STOOL_1, 140),
        5754 to withStool(6796, STOOL_2, 240),
        5755 to withStool(6797, STOOL_2, 1),
        5756 to withStool(6798, STOOL_2, 2),
        5757 to withStool(6799, STOOL_2, 120),
        5758 to toolStore(1),
        5759 to toolStore(2),
        5760 to toolStore(3),
        5761 to toolStore(4),
        5762 to toolStore(5),
        5763 to withStool(6800, STOOL_1, 120),
        5764 to withStool(6801, STOOL_1, 260),
        5765 to withStool(6802, STOOL_1, 500),
        5766 to Build(6803, 120),
        5767 to Build(6804, 240),
        5768 to Build(6805, 510),
        // The garden (the Garden page's XP). The exit portal, decorative rock, pond and imp statue (poh_exit_portal,
        // poh_crude_garden_centrepiece2 to 4). Left out: the dungeon entrance (5878, with the dungeon), the Greenman
        // statue (6028, a loc per rotation), the Annihilation portal (9654, a Leagues unlock), and the event pumpkin and
        // beehives (6023 to 6025) and the tip jar (5899).
        5874 to Build(House.EXIT_PORTAL, 100),
        5875 to Build(4526, 100),
        5876 to Build(4527, 100),
        5877 to Build(4528, 150),
        // Dead, nice, oak, willow, maple, yew and magic trees (poh_small_tree1_5 to 7_5, and poh_big_tree1_4 to 7_4).
        5880 to tree(4538, 4531, 31),
        5881 to tree(4539, 4532, 44),
        5882 to tree(4540, 4533, 70),
        5883 to tree(4541, 4534, 100),
        5884 to tree(5126, 4535, 122),
        5885 to tree(5121, 4536, 141),
        5886 to tree(5127, 4537, 223),
        // The plants, from bagged plants 1 to 3 (poh_plantbig1a to 2c, poh_plantbsmall1a to 2c).
        5887 to plant(5128, 31), 5888 to plant(5129, 70), 5889 to plant(5130, 100),
        5890 to plant(5131, 31), 5891 to plant(5132, 70), 5892 to plant(5133, 100),
        5893 to plant(5134, 31), 5894 to plant(5135, 70), 5895 to plant(5136, 100),
        5896 to plant(5137, 31), 5897 to plant(5138, 70), 5898 to plant(5139, 100),
        // The formal garden (step CON10a; the Formal garden page's XP and each piece's page's loc id). The gazebo and the
        // small, large and posh fountains (poh_posh_garden_centrepiece2 to 5); the exit portal is the garden's row.
        // Left out, as in the garden: the dungeon entrance, the Greenman statue, the Annihilation portal, the pumpkin and
        // beehives.
        5900 to Build(6748, 1_200),
        5901 to Build(6749, 500),
        5902 to Build(6750, 1_000),
        5903 to Build(6751, 1_500),
        // Boundary stones, wooden fence, stone wall, iron railings, picket fence, garden fence, marble wall (poh_fencing1 to 7).
        5904 to Build(5152, 100),
        5905 to Build(5153, 280),
        5906 to Build(5154, 200),
        5907 to Build(5155, 220),
        5908 to Build(5631, 640),
        5909 to Build(5632, 940),
        5910 to Build(5907, 4_000),
        // Thorny, nice, small box, topiary, fancy, tall fancy and tall box hedges (poh_hedgemiddle1 to 7, with _end and
        // _corner forms): planted, as much Farming XP as Construction (the page's note) but topiary's 141 each.
        5911 to hedge(6727, 70),
        5912 to hedge(6730, 100),
        5913 to hedge(6733, 122),
        5914 to hedge(6736, 141),
        5915 to hedge(6739, 158),
        5916 to hedge(6742, 223),
        5917 to hedge(6745, 316),
        // Sunflower, marigolds and roses (poh_flowera1 to 3), rosemary, daffodils and bluebells (poh_flowerb1 to 3): big on
        // the big plant spaces, small on the small ones. INFERRED from the cache: daffodils are poh_flowerb2_big 5141 and
        // _small 5144 (the Daffodils page lists them the other way round).
        5918 to flower(5146, 5149, 70), 5919 to flower(5147, 5150, 100), 5920 to flower(5148, 5151, 122),
        5921 to flower(5140, 5143, 70), 5922 to flower(5141, 5144, 100), 5923 to flower(5142, 5145, 122),
        // The superior garden (step CON10b; the Superior garden page's XP, each piece's page's loc id). The spirit tree,
        // fairy ring, spirit tree & fairy ring and obelisk (poh_spirit_tree, poh_fairy_ring, poh_spirit_ring,
        // poh_wilderness_obelisk); the trees give as much Farming XP (the page). Left out: the Raging Echoes trees
        // (hidden rows, a League's scrolls).
        5970 to Build(29227, 350, farmingXp = 350),
        5971 to Build(29228, 535),
        5972 to Build(29229, 885, farmingXp = 885),
        5973 to Build(31554, 3_000),
        5976 to Build(29230, 141, farmingXp = 141),
        // The pools (poh_pool_restoration to _regeneration), each the upgrade of the one before.
        5977 to Build(29237, 706),
        5978 to Build(29238, 850),
        5979 to Build(29239, 900),
        5980 to Build(29240, 1_950),
        5981 to Build(29241, 3_107),
        // The Zen, Otherworldly (poh_theme_zanaris_*) and Volcanic (poh_theme_tzhaar_*) themes. INFERRED: the volcanic
        // theme, with no _path_corner, has its fourth path (_path_4, 29257) on the path's corner space.
        5982 to theme(29247, 29246, 29245, 29244, listOf(29242), 29243, 474, farmingXp = 474),
        5983 to theme(29253, 29252, 29251, 29250, listOf(29248), 29249, 316),
        5984 to theme(29261, 29260, 29259, 29258, listOf(29254, 29255, 29256), 29257, 4_464),
        // Redwood and obsidian fences, middles and posts (poh_redwood_fence_*, poh_obsidian_fence_*); the marble wall is the
        // formal garden's row, one loc on every fence space.
        5985 to Build(29262, 240, mapOf(POST to 29263, POST_M to 29264)),
        5986 to Build(29267, 2_741, mapOf(POST to 29268, POST_M to 29269)),
        // Teak, gnome, marble and obsidian benches, left and right halves (poh_garden_bench_*_left and _right).
        5987 to Build(29270, 540, mapOf(RIGHT to 29271)),
        5988 to Build(29272, 840, mapOf(RIGHT to 29273)),
        5989 to Build(29274, 3_000, mapOf(RIGHT to 29275)),
        5990 to Build(29276, 2_331, mapOf(RIGHT to 29277)),
        // The throne room (step CON10d; the Throne room page's XP and each piece's page's loc id). Oak to demonic thrones
        // (poh_throne_1 to 7), on both throne spaces (the page). The skeleton throne's page gives 7,003.5 XP, the room's
        // 7,003; a Build holds whole XP.
        5808 to Build(13665, 800),
        5809 to Build(13666, 1_450),
        5810 to Build(13667, 2_200),
        5811 to Build(13668, 2_600),
        5812 to Build(13669, 7_003),
        5813 to Build(13670, 15_000),
        5814 to Build(13671, 25_000),
        // The floor decoration (the basic wood style's, poh_floordecor_rimmington) and the steel cage on each floor tile.
        // The trapdoor (step CON10h) is kept as the pitfall the Trapdoor page gives it (deserttreasure_pitfall, its
        // opening), shown as the floor decoration until the lever opens it ([Stairs.shown]); the lesser and greater
        // magic cages (poh_magic_cage_lesser, _greater) are one 2 by 2 loc over the four floor spaces, which share one
        // hotspot type, put down on the first of them ([Houses] furnish).
        5815 to Build(13689, 700),
        5816 to Build(13681, 1_100),
        5817 to Build(6521, 770),
        5818 to Build(13682, 2_700),
        5819 to Build(13683, 4_700),
        // Oak, teak and mahogany levers (poh_lever_oak_4, _teak_4, _mag_4) and trapdoors (poh_trapdoor_oak_7 to _mag_7).
        // Pull, Challenge-mode, Open and Go-down need the dungeon below (step CON10e).
        5824 to Build(13674, 300),
        5825 to Build(13672, 450),
        5826 to Build(13673, 700),
        5827 to Build(13675, 300),
        5828 to Build(13676, 450),
        5829 to Build(13677, 700),
        // The menagerie (step CON10c; the Menagerie page's XP, the cache's names for the locs). The pet feeder works
        // (Houses.feederFor); left out: storing pets in the pet house (View: only cats follow players here yet), the pet
        // list's Read, pets fighting in the arena, cats at the scratching post, and the cactus's Touch. Pet houses, oak to
        // nature (poh_menagerie_pethouse_1 to _6), each the upgrade of the one before.
        5949 to Build(26297, 240),
        5950 to Build(26298, 360),
        5951 to Build(26299, 560),
        5952 to Build(26830, 1_560),
        5953 to Build(26831, 160),
        5954 to Build(26832, 158),
        // Grassland, forest, desert, polar and volcanic habitats: the feature (poh_menagerie_habitat_feature_1 to _5) and
        // the ground's middles, sides and corners (_ground_middle_1 to _5, _side_, _corner_).
        5965 to habitat(0, 37),
        5966 to habitat(1, 51),
        5967 to habitat(2, 181),
        5968 to habitat(3, 271),
        5969 to habitat(4, 46),
        // Oak, teak and mahogany scratching posts (poh_menagerie_scratchingpost_1 to _3).
        5955 to Build(26858, 124),
        5956 to Build(26859, 204),
        5957 to Build(26860, 304),
        // Simple, advanced and glorious arenas (poh_menagerie_combatring_1 to _3), each with the one mat in it.
        5958 to Build(26862, 139, mapOf(MAT to 26866)),
        5959 to Build(26863, 199, mapOf(MAT to 26866)),
        5960 to Build(26864, 299, mapOf(MAT to 26866)),
        5961 to Build(26868, 198),
        // Oak, teak and mahogany feeders (poh_menagerie_petfeeder_1 to _3).
        5962 to Build(26870, 182),
        5963 to Build(26871, 272),
        5964 to Build(26872, 862),
        // The staircases, by the order of their locs' names (inferred): oak, teak and marble are poh_stairs_3 to 5 and
        // their poh_stairstop_3 to 5; the limestone and marble spirals are poh_spiralstairs and _2, the same loc at the
        // top. XP is the Stair Space page's.
        5644 to staircase(13497, 13498, 680),
        5647 to staircase(13499, 13500, 980),
        5650 to staircase(13503, 13503, 1040),
        5651 to staircase(13501, 13502, 3200),
        5654 to staircase(13505, 13505, 4400),
        // The dungeon's lighting and decoration (step CON10e; the Dungeon page's XP, each piece's page's loc id): candles,
        // torches and skull torches (poh_dungeon_candle, _torch, _skulltorch), and decorative blood, the decorative pipe and
        // the hanging skeleton (poh_dungeon_walldecor_blood, _pipe, _skeleton). The skeleton's page gives 246 XP, the
        // Dungeon page's table 3; INFERRED the piece's page, as 3 is far below the pieces either side of it.
        // The dungeon's traps (step CON10f; the Dungeon page's XP, each trap's page's loc id): spike, man, tangle vine,
        // marble and teleport traps (poh_trap_1 to _5), on both tiles of a trap space; out of building mode they show
        // their _hidden forms (Dungeon). Oak, steel-plated and marble doors (poh_dungeon_ldoor_oak and _rdoor_oak, _steel,
        // _marble), each leaf on its side.
        // The dungeon's guards (step CON10g; the Guard space page's XP, the cache's poh_skeleton to poh_hellhound): out of
        // building mode each stands as its monster ([Dungeon.GUARDS]).
        5839 to Build(13366, 223),
        5840 to Build(13367, 273),
        5841 to Build(13368, 316),
        5842 to Build(13372, 387),
        5843 to Build(13370, 447),
        5844 to Build(13369, 1_000),
        5845 to Build(2715, 2_236),
        5855 to Build(13356, 223),
        5856 to Build(13357, 273),
        5857 to Build(13358, 316),
        5858 to Build(13359, 387),
        5859 to Build(13360, 447),
        5860 to Build(13344, 600, mapOf(RIGHT to 13345)),
        5861 to Build(13346, 800, mapOf(RIGHT to 13347)),
        5862 to Build(13348, 2_000, mapOf(RIGHT to 13349)),
        // The oubliette (step CON10h; the Oubliette page's XP, each piece's page's loc ids). Its pit: spikes and the
        // tentacle pool's slimy water on the middle, sides and corners (poh_oubliette_spikes_mid, _side, _corner;
        // poh_oubliette_pool_*); the flame pit's fire on each of the sixteen floor tiles (poh_oubliette_floor_fire); the
        // Rocnar (poh_oub_monster1, 2 by 2) on its one tile. Which part goes on which hotspot is INFERRED from their names
        // and shapes (ground decorations on the rug's spaces, objects on the floor tiles); the pit's invisible floors
        // (poh_oubliette_invisible_floor_*) have no Remove, so the rug's spaces go bare under the fire and the Rocnar.
        5830 to Build(13334, 623, mapOf(SIDE to 13335, CORNER to 13336, PIT to NONE, OGRE to NONE)),
        5831 to Build(13331, 326, mapOf(SIDE to 13332, CORNER to 13333, PIT to NONE, OGRE to NONE)),
        5832 to Build(13337, 357, mapOf(MIDDLE to NONE, SIDE to NONE, CORNER to NONE)),
        5833 to Build(13373, 387, mapOf(MIDDLE to NONE, SIDE to NONE, CORNER to NONE, PIT to NONE)),
        // Oak, oak and steel, steel, spiked and bone cages (poh_cage_dungeon_oak to _bones), the door on its own space.
        5834 to Build(13313, 640, mapOf(DOOR to 13314)),
        5835 to Build(13316, 800, mapOf(DOOR to 13317)),
        5836 to Build(13319, 400, mapOf(DOOR to 13320)),
        5837 to Build(13322, 500, mapOf(DOOR to 13323)),
        5838 to Build(13325, 603, mapOf(DOOR to 13326)),
        // The treasure room (step CON10i; the Treasure room page's XP, the cache's names): the wooden crate and oak, teak,
        // mahogany and magic chests (poh_treasure_woodencrate, _oak_chest, _teak_chest, _mag_chest, _magic_chest), and the
        // guardians, demon to rune dragon (poh_demon, poh_kalphite_soldier, poh_tok_xil, poh_dagganoth, poh_steel_dragon,
        // poh_rune_dragon), which stand as their monsters out of building mode ([Dungeon.GUARDS]). The magic chest's page gives
        // 1,000 XP, the room's table 1,500; INFERRED the table's, as the page's equals the mahogany chest's below it.
        5863 to Build(13283, 143),
        5864 to Build(13285, 340),
        5865 to Build(13287, 530),
        5866 to Build(13289, 1_000),
        5867 to Build(13291, 1_500),
        5868 to Build(13378, 707),
        5869 to Build(13374, 866),
        5871 to Build(13377, 2_236),
        5870 to Build(13376, 2_738),
        5872 to Build(13375, 3_162),
        5873 to Build(31984, 5_000),
        // Oak, teak and mahogany ladders (poh_dungeon_ladder_oak, _teak, _mag).
        5849 to Build(13328, 300),
        5850 to Build(13329, 450),
        5851 to Build(13330, 700),
        5846 to Build(13342, 243),
        5847 to Build(13341, 244),
        5848 to Build(13343, 246),
        5852 to Build(13312, 4),
        5853 to Build(13311, 120),
        5854 to Build(13310, 246),
        // The combat room (the Combat room page's XP). The rings, built over the whole combat ring space; which part goes
        // on which tile is INFERRED from the hotspots' and the parts' names (poh_boxing_ringwall_white, _corner, _red,
        // _blue and poh_boxing_ring_mat_*; poh_fencing_ringwall and _ring_mat_*; poh_combat_ringwall and _mat_*): the
        // rope on the 6 by 6 ring's edge, the red and blue corners on the corner hotspots named for them, the mat on the
        // 4 by 4 floor inside.
        5633 to fightingRing(420, 13129, 13130, 13132, 13131, 13126, 13128, 13127),
        5634 to fightingRing(570, 13133, 13133, 13133, 13133, 13135, 13134, 13136),
        5635 to fightingRing(630, 13137, 13137, 13137, 13137, 13138, 13139, 13140),
        // Ranging pedestals: a ranging spot (poh_magic_circle_mat) on the north-west and south-east floor corners, each
        // walled in by the "ranging" walls' magic barriers (poh_magic_circle_wall). INFERRED likewise.
        5636 to ringSpace(720, listOf(RING_EVERY_WALL, PEDESTAL_WALL, PEDESTAL_BEAM_WALL, RING_PEDESTAL_WALL).associateWith { 13145 } + mapOf(FLOOR_NW to 13147, FLOOR_SE to 13147)),
        // The balance beam: its left end, middle and right end (poh_balancebeam_endl, _middle, _endr) along the north row
        // of the floor, railed in by the "agility" walls (poh_agility_rail). INFERRED likewise.
        BALANCE_BEAM to ringSpace(
            1000,
            mapOf(FLOOR_NW to 13143, FLOOR_N to 13142, FLOOR_NE to 13144) +
                listOf(RING_EVERY_WALL, PEDESTAL_BEAM_WALL, BEAM_WALL, RING_BEAM_WALL, RING_BEAM_CORNER).associateWith { 13141 },
        ),
        // Glove rack, weapons rack, extra weapons rack (poh_weapons_rack_gloves, _gloves+woodenstuff, +pugels).
        5638 to Build(13381, 120),
        5639 to Build(13382, 180),
        5640 to Build(13383, 440),
        // Combat dummy, undead and ornate undead (poh_combat_dummy, _undeadslayer, poh_combat_dummy_upgraded_1_undead),
        // each over the one before (the Undead and Ornate undead combat dummy pages: 660, 220 and 300 XP).
        5641 to Build(29336, 660),
        5642 to Build(29337, 220),
        5643 to Build(9355, 300),
        // The games room (the pieces' Wiki pages' XP). The game space: Jacky Jester (poh_mime_jester), the Treasure Hunt
        // Fairy House (poh_fairy_house) and the Hangman game (poh_hangman_chest).
        5618 to Build(13390, 360),
        5619 to Build(13379, 800),
        5620 to Build(13404, 1200),
        // The oak, teak and mahogany prize chests, shut (poh_prize_chest_oak_closed, _teak_, _mag_).
        5621 to Build(13385, 240),
        5622 to Build(13387, 660),
        5623 to Build(13389, 860),
        // The clay, limestone and marble attack stones (poh_tbt_clay_new, _limestone_new, _marble_new: the clay one's
        // recolour is the Clay attack stone's menu icon's; the Wiki's infoboxes have 13392 and 13393 the other way).
        5624 to Build(13393, 100),
        5625 to Build(13392, 200),
        5626 to Build(13394, 2000),
        // The elemental balances 1 to 3 (poh_elemental_orb_1 to _3).
        5627 to Build(13395, 176),
        5628 to Build(13396, 252),
        5629 to Build(13397, 356),
        // Hoop and stick, dartboard, archery target: the first of each pair (poh_stick+hoop1, poh_dartboard1,
        // poh_archery_target1). INFERRED: the stick alone is the one built, as the menu icon's model is the stick's
        // alone, and "Stick and hoop" (poh_stick+hoop2) is a hoop landed on it; the Dartboard page has the second
        // dartboard "darted".
        5630 to Build(13398, 120),
        5631 to Build(13400, 290),
        5632 to Build(13402, 600),
        // The costume room (the pieces' Wiki pages' XP; poh_cos_room_*, closed). Armour cases: oak, teak, mahogany.
        5946 to Build(18778, 180),
        5947 to Build(18780, 270),
        5948 to Build(18782, 420),
        // Cape racks: oak, teak, mahogany, gilded, marble, magical.
        5924 to Build(18766, 240),
        5925 to Build(18767, 360),
        5926 to Build(18768, 560),
        5927 to Build(18769, 860),
        5928 to Build(18770, 500),
        5929 to Build(18771, 1000),
        // Fancy dress boxes (the cache's "costume box"): oak, teak, mahogany.
        5943 to Build(18772, 120),
        5944 to Build(18774, 180),
        5945 to Build(18776, 280),
        // Magic wardrobes: oak, carved oak, teak, carved teak, mahogany, gilded, marble.
        5930 to Build(18784, 240),
        5931 to Build(18786, 360),
        5932 to Build(18788, 360),
        5933 to Build(18790, 540),
        5934 to Build(18792, 560),
        5935 to Build(18794, 860),
        5936 to Build(18796, 500),
        // Toy boxes and treasure chests: oak, teak, mahogany.
        5937 to Build(18798, 120),
        5938 to Build(18800, 180),
        5939 to Build(18802, 280),
        5940 to Build(18804, 120),
        5941 to Build(18806, 180),
        5942 to Build(18808, 280),
        // The portal chamber (the pieces' Wiki pages' XP): teak, mahogany and marble portal frames (poh_portal_teak_empty,
        // _mag_empty, _marble_empty), then the teleport focus, greater teleport focus and scrying pool.
        5794 to Build(13636, 270),
        5795 to Build(13637, 420),
        5796 to Build(13638, 1500),
        5798 to Build(13640, 40),
        5799 to Build(13641, 500),
        5800 to Build(13639, 2000),
        // The chapel (the pieces' Wiki pages' XP; altars, statues and windows as Saradomin's, [Chapel] turning them to the
        // icon's god). Symbols and icons of Saradomin, Zamorak and Guthix, the icon of Bob (poh_icon_1 to _7).
        5718 to Build(13172, 120),
        5719 to Build(13173, 120),
        5720 to Build(13174, 120),
        5721 to Build(13175, 960),
        5722 to Build(13176, 960),
        5723 to Build(13177, 960),
        5724 to Build(13178, 1160),
        // Oak, teak, cloth-covered, mahogany, limestone, marble and gilded altars (poh_altar_saradomin_1 to _7).
        5726 to Build(13179, 240),
        5727 to Build(13182, 360),
        5728 to Build(13185, 390),
        5729 to Build(13188, 590),
        5730 to Build(13191, 910),
        5731 to Build(13194, 1030),
        5732 to Build(13197, 2230),
        // Steel torches, wooden torches, steel and gold candlesticks (poh_torch_2, _1, _3, _4), and the incense burners:
        // oak, mahogany and marble (_5 to _7).
        5733 to Build(13202, 40),
        5734 to Build(13200, 58),
        5735 to Build(13204, 124),
        5736 to Build(13206, 46),
        5737 to Build(13208, 280),
        5738 to Build(13210, 600),
        5739 to Build(13212, 1600),
        // Shuttered, decorative and stained-glass windows (Rimmington's; the Wiki gives 228, 4 and 5 XP).
        5740 to Build(13253, 228),
        5741 to Build(13258, 4),
        5742 to Build(13259, 5),
        // Small, medium and large statues (poh_statue_monk, _angel, _saradomin).
        5743 to Build(13271, 40),
        5744 to Build(13272, 500),
        5745 to Build(13273, 1500),
        // Windchimes, bells and organ (poh_musical_thing_1 to _3).
        5746 to Build(13214, 323),
        5747 to Build(13215, 480),
        5748 to Build(13216, 680),
        // The bedroom (the pieces' Wiki pages' XP). Beds: wooden, oak, large oak, teak, large teak, 4-poster and gilded
        // 4-poster (poh_bed_1 to _7).
        5593 to Build(13148, 117),
        5594 to Build(13149, 210),
        5595 to Build(13150, 330),
        5596 to Build(13151, 300),
        5597 to Build(13152, 480),
        5598 to Build(13153, 450),
        5599 to Build(13154, 1330),
        // Shoe box, oak drawers, oak wardrobe, teak drawers, teak wardrobe, mahogany and gilded wardrobes (poh_wardrobe_1 to _7).
        5600 to Build(13155, 58),
        5601 to Build(13156, 120),
        5602 to Build(13157, 180),
        5603 to Build(13158, 180),
        5604 to Build(13159, 270),
        5605 to Build(13160, 420),
        5606 to Build(13161, 720),
        // Shaving stand, oak shaving stand, oak, teak, fancy teak, mahogany and gilded dressers (poh_mirror_1 to _7).
        5607 to Build(13162, 30),
        5608 to Build(13163, 61),
        5609 to Build(13164, 121),
        5610 to Build(13165, 181),
        5611 to Build(13166, 182),
        5612 to Build(13167, 281),
        5613 to Build(13168, 582),
        // Oak, teak and gilded clocks (poh_clock_1 to _3), and the servant's money bag (poh_servant_moneybag).
        5614 to Build(13169, 142),
        5615 to Build(13170, 202),
        5616 to Build(13171, 602),
        5617 to Build(28859, 595),
        // The study (the pieces' Wiki pages' XP). Lecterns: oak, eagle, demon, teak eagle, teak demon, mahogany eagle,
        // mahogany demon (poh_lectern_1 to _7) and marble (_8).
        5769 to Build(13642, 60),
        5770 to Build(13643, 120),
        5771 to Build(13644, 120),
        5772 to Build(13645, 180),
        5773 to Build(13646, 180),
        5774 to Build(13647, 580),
        5775 to Build(13648, 580),
        5776 to Build(37349, 1800),
        // Globe, ornamental, lunar and celestial globes, armillary sphere, small and large orrery (poh_globe_1 to _7).
        5777 to Build(13649, 180),
        5778 to Build(13650, 270),
        5779 to Build(13651, 570),
        5780 to Build(13652, 570),
        5781 to Build(13653, 960),
        5782 to Build(13654, 1320),
        5783 to Build(13655, 1420),
        // Crystal ball, elemental sphere, crystal of power (poh_crystalball_1 to _3).
        5784 to Build(13659, 280),
        5785 to Build(13660, 580),
        5786 to Build(13661, 890),
        // Alchemical, astronomical and infernal charts (poh_wallchart_1 to _3) and the S.T.A.S.H. chart (_4).
        5787 to Build(13662, 30),
        5788 to Build(13663, 45),
        5789 to Build(13664, 60),
        5790 to Build(41434, 16),
        // Oak, teak and mahogany telescopes (poh_telescope_1 to _3).
        5791 to Build(13656, 121),
        5792 to Build(13657, 181),
        5793 to Build(13658, 281),
        // The achievement gallery (step CON10j; the Achievement gallery page's XP, each piece's page's loc id). The ancient,
        // lunar and dark altars (poh_altar_ancient, _lunar, _dark) and the occult altar (poh_altar_occult, a multiloc on
        // the viewer's spellbook), built over any of the three ([AchievementGallery.OCCULT_ROW]).
        5991 to Build(29147, 1_490),
        5992 to Build(29148, 1_957),
        5993 to Build(29149, 3_888),
        5994 to Build(AchievementGallery.OCCULT, 3_445),
        // Mahogany, gilded and marble adventure logs (poh_adventure_log_1 to _3).
        5997 to Build(29151, 504),
        5998 to Build(29152, 1_100),
        5999 to Build(29153, 1_160),
        // Basic, fancy and ornate jewellery boxes (poh_jewellery_box_1 to _3, multilocs on the previous destination), each
        // the upgrade of the one before.
        6000 to Build(29154, 605),
        6001 to Build(29155, 1_350),
        6002 to Build(29156, 2_680),
        // The boss lair display, empty (poh_display_blank).
        6003 to Build(29157, 1_483),
        // Mounted emblem, mounted coins, cape hanger (poh_mounted_emblem, _coins, poh_mounted_capestand_blank).
        6004 to Build(29164, 5_300),
        6005 to Build(29165, 800),
        6006 to Build(29166, 800),
        // The quest list (poh_quest_list).
        6007 to Build(29226, 310),
        // The portal nexus room (step CON10m; the Portal nexus page's XP). Marble, gilded and crystalline portal nexuses
        // (poh_nexus_portal_1 to _3), each the upgrade of the one before.
        5802 to Build(33408, 2_000),
        5803 to Build(33409, 2_600),
        5804 to Build(33410, 2_600),
        // Left out: the Raging Echoes portal nexus (5805), a Leagues unlock, as the room's other Raging Echoes pieces.
        // The mounted Xeric's talisman and digsite pendant, bare (poh_amulet_xeric, poh_amulet_digsite; [PortalNexus.shown]).
        5806 to Build(PortalNexus.XERIC, 500),
        5807 to Build(PortalNexus.DIGSITE, 800),
        // The league hall (step CON10o; the League hall page's XP). Trophy and ornate trophy pedestals, each pedestal space
        // its own (poh_leaguehall_pedestal_1_simple to _3_decorative, empty).
        6008 to Build(41035, 86, mapOf(PEDESTAL_1 to 41035, PEDESTAL_2 to 41065, PEDESTAL_3 to 41095)),
        6009 to Build(41050, 2_106, mapOf(PEDESTAL_1 to 41050, PEDESTAL_2 to 41080, PEDESTAL_3 to 41110)),
        // Its rug and opulent rug (poh_leaguehall_rug_corner_1, _side_1, _middle_1, and the _2s).
        6010 to rug(41129, 41127, 41125, 60),
        6011 to rug(41130, 41128, 41126, 360),
        // Oak and mahogany trophy cases, banner stand and ornate banner stand, oak and mahogany outfit stands, league
        // statue and ornate league statue, and the accomplishment scroll, all empty (poh_leaguehall_trophycase_oak, ...).
        6013 to Build(41155, 360),
        6014 to Build(41157, 1_440),
        6015 to Build(41159, 40),
        6016 to Build(41162, 1_300),
        6017 to Build(41165, 240),
        6018 to Build(41172, 860),
        6019 to Build(41179, 120),
        6020 to Build(41180, 3_600),
        6022 to Build(41182, 310),
        // Left out: the Trailblazer rug (6012) and globe (6021) and the Raging Echoes rug (5528), from Leagues rewards.
    )

    /**
     * The furniture rows each place in a room offers, as the cache's `poh_hotspot` table lists them, so a save can be
     * checked without the cache: a piece is only ever built on its own place.
     */
    val PLACES: Map<Pair<RoomType, Int>, Iterable<Int>> = mapOf(
        (RoomType.PARLOUR to 0) to 5517..5523,
        (RoomType.PARLOUR to 1) to 5517..5523,
        (RoomType.PARLOUR to 2) to 5517..5523,
        (RoomType.PARLOUR to 3) to 5524..5528,
        (RoomType.PARLOUR to 4) to 5529..5531,
        (RoomType.PARLOUR to 5) to 5532..5534,
        (RoomType.PARLOUR to 6) to 5535..5538,
        (RoomType.KITCHEN to 0) to 5539..5545,
        (RoomType.KITCHEN to 1) to 5546..5552,
        (RoomType.KITCHEN to 2) to 5553..5558,
        (RoomType.KITCHEN to 3) to 5559..5561,
        (RoomType.KITCHEN to 4) to 5562..5564,
        (RoomType.KITCHEN to 5) to 5565..5568,
        (RoomType.KITCHEN to 6) to 5569..5571,
        (RoomType.KITCHEN to 7) to 5572..5572,
        (RoomType.DINING_ROOM to 0) to 5573..5579,
        (RoomType.DINING_ROOM to 1) to 5580..5586,
        (RoomType.DINING_ROOM to 2) to 5580..5586,
        (RoomType.DINING_ROOM to 3) to 5532..5534,
        (RoomType.DINING_ROOM to 4) to 5535..5538,
        (RoomType.DINING_ROOM to 5) to listOf(5587, 5588, 5589, 6027),
        (RoomType.DINING_ROOM to 6) to 5590..5592,
        (RoomType.WORKSHOP to 0) to 5749..5753,
        (RoomType.WORKSHOP to 1) to 5754..5757,
        (RoomType.WORKSHOP to 2) to 5758..5762,
        (RoomType.WORKSHOP to 3) to 5763..5765,
        (RoomType.WORKSHOP to 4) to 5766..5768,
        (RoomType.GARDEN to 0) to listOf(5874, 5875, 5876, 5877, 5878, 5879, 6028, 9654),
        (RoomType.GARDEN to 1) to 5880..5886,
        (RoomType.GARDEN to 2) to 5880..5886,
        (RoomType.GARDEN to 3) to listOf(5887, 5888, 5889, 6023, 6024, 6025, 6028),
        (RoomType.GARDEN to 4) to listOf(5890, 5891, 5892, 6023, 6024, 6025, 6028),
        (RoomType.GARDEN to 5) to 5893..5895,
        (RoomType.GARDEN to 6) to 5896..5898,
        (RoomType.FORMAL_GARDEN to 0) to listOf(5874, 5900, 5878, 5901, 5902, 5903, 5879, 6028, 9654),
        (RoomType.FORMAL_GARDEN to 1) to 5904..5910,
        (RoomType.FORMAL_GARDEN to 2) to 5911..5917,
        (RoomType.FORMAL_GARDEN to 3) to listOf(5918, 5919, 5920, 6023, 6024, 6025),
        (RoomType.FORMAL_GARDEN to 4) to listOf(5921, 5922, 5923, 6023, 6024, 6025),
        (RoomType.FORMAL_GARDEN to 5) to 5918..5920,
        (RoomType.FORMAL_GARDEN to 6) to 5921..5923,
        (RoomType.SUPERIOR_GARDEN to 0) to 5970..5973,
        (RoomType.SUPERIOR_GARDEN to 1) to listOf(5976),
        (RoomType.SUPERIOR_GARDEN to 2) to 5977..5981,
        (RoomType.SUPERIOR_GARDEN to 3) to 5982..5984,
        (RoomType.SUPERIOR_GARDEN to 4) to listOf(5985, 5910, 5986),
        (RoomType.SUPERIOR_GARDEN to 5) to 5987..5990,
        (RoomType.SUPERIOR_GARDEN to 6) to 5987..5990,
        (RoomType.THRONE_ROOM to 0) to 5808..5814,
        (RoomType.THRONE_ROOM to 1) to 5815..5819,
        (RoomType.THRONE_ROOM to 2) to listOf(5587, 5588, 5589, 5820, 5821, 5822, 6027),
        (RoomType.THRONE_ROOM to 3) to 5824..5826,
        (RoomType.THRONE_ROOM to 4) to 5584..5586,
        (RoomType.THRONE_ROOM to 5) to 5584..5586,
        (RoomType.THRONE_ROOM to 6) to 5827..5829,
        (RoomType.MENAGERIE_OUTDOORS to 0) to 5949..5954,
        (RoomType.MENAGERIE_OUTDOORS to 2) to 5965..5969,
        (RoomType.MENAGERIE_OUTDOORS to 3) to 5955..5957,
        (RoomType.MENAGERIE_OUTDOORS to 4) to 5958..5960,
        (RoomType.MENAGERIE_OUTDOORS to 5) to listOf(5961),
        (RoomType.MENAGERIE_OUTDOORS to 6) to 5962..5964,
        (RoomType.DUNGEON_CORRIDOR to 0) to 5839..5845,
        (RoomType.DUNGEON_STAIRS to 1) to 5839..5845,
        (RoomType.DUNGEON_STAIRS to 2) to 5839..5845,
        (RoomType.DUNGEON_CORRIDOR to 1) to 5855..5859,
        (RoomType.DUNGEON_CORRIDOR to 2) to 5855..5859,
        (RoomType.DUNGEON_CORRIDOR to 3) to 5860..5862,
        (RoomType.DUNGEON_CORRIDOR to 4) to 5860..5862,
        (RoomType.DUNGEON_CORRIDOR to 5) to 5846..5848,
        (RoomType.DUNGEON_CORRIDOR to 6) to 5852..5854,
        (RoomType.OUBLIETTE to 0) to 5830..5833,
        (RoomType.TREASURE_ROOM to 0) to 5863..5867,
        (RoomType.TREASURE_ROOM to 1) to listOf(5868, 5869, 5871, 5870, 5872, 5873),
        (RoomType.OUBLIETTE to 1) to 5834..5838,
        (RoomType.OUBLIETTE to 2) to 5839..5845,
        (RoomType.OUBLIETTE to 3) to 5846..5848,
        (RoomType.OUBLIETTE to 4) to 5849..5851,
        (RoomType.SKILL_HALL to 0) to listOf(5525, 5526, 5644, 5647, 5650, 5651, 5654, 5527, 5528),
        (RoomType.QUEST_HALL to 0) to listOf(5525, 5526, 5644, 5647, 5650, 5651, 5654, 5527, 5528),
        (RoomType.COMBAT_ROOM to 0) to 5633..5637,
        (RoomType.COMBAT_ROOM to 3) to 5638..5640,
        (RoomType.COMBAT_ROOM to 4) to listOf(5587, 5588, 5589, 6027),
        (RoomType.COMBAT_ROOM to 5) to 5641..5643,
        (RoomType.GAMES_ROOM to 1) to 5618..5620,
        (RoomType.GAMES_ROOM to 3) to 5621..5623,
        (RoomType.GAMES_ROOM to 4) to 5624..5626,
        (RoomType.GAMES_ROOM to 5) to 5627..5629,
        (RoomType.GAMES_ROOM to 6) to 5630..5632,
        (RoomType.COSTUME_ROOM to 0) to 5924..5929,
        (RoomType.COSTUME_ROOM to 1) to 5930..5936,
        (RoomType.COSTUME_ROOM to 3) to 5937..5939,
        (RoomType.COSTUME_ROOM to 4) to 5940..5942,
        (RoomType.COSTUME_ROOM to 5) to 5943..5945,
        (RoomType.COSTUME_ROOM to 6) to 5946..5948,
        (RoomType.PORTAL_CHAMBER to 3) to 5794..5796,
        (RoomType.PORTAL_CHAMBER to 4) to 5794..5796,
        (RoomType.PORTAL_CHAMBER to 5) to 5794..5796,
        (RoomType.PORTAL_CHAMBER to 6) to 5798..5800,
        (RoomType.CHAPEL to 0) to 5718..5724,
        (RoomType.CHAPEL to 1) to 5726..5732,
        (RoomType.CHAPEL to 2) to 5733..5739,
        (RoomType.CHAPEL to 3) to 5740..5742,
        (RoomType.CHAPEL to 4) to 5524..5528,
        (RoomType.CHAPEL to 5) to 5743..5745,
        (RoomType.CHAPEL to 6) to 5746..5748,
        (RoomType.BEDROOM to 0) to 5593..5599,
        (RoomType.BEDROOM to 1) to 5600..5606,
        (RoomType.BEDROOM to 2) to 5607..5613,
        (RoomType.BEDROOM to 3) to 5535..5538,
        (RoomType.BEDROOM to 4) to 5524..5528,
        (RoomType.BEDROOM to 5) to 5532..5534,
        (RoomType.BEDROOM to 6) to 5614..5617,
        (RoomType.STUDY to 0) to 5769..5776,
        (RoomType.STUDY to 1) to 5777..5783,
        (RoomType.STUDY to 3) to 5784..5786,
        (RoomType.STUDY to 4) to 5787..5790,
        (RoomType.STUDY to 5) to 5791..5793,
        (RoomType.STUDY to 6) to 5529..5531,
        (RoomType.ACHIEVEMENT_GALLERY to 0) to 5991..5994,
        (RoomType.ACHIEVEMENT_GALLERY to 1) to 5997..5999,
        (RoomType.ACHIEVEMENT_GALLERY to 2) to 6000..6002,
        (RoomType.ACHIEVEMENT_GALLERY to 3) to listOf(6003),
        (RoomType.ACHIEVEMENT_GALLERY to 4) to 6004..6006,
        (RoomType.ACHIEVEMENT_GALLERY to 5) to listOf(6007),
        (RoomType.PORTAL_NEXUS to 0) to 5802..5804,
        (RoomType.PORTAL_NEXUS to 1) to 5524..5528,
        (RoomType.PORTAL_NEXUS to 2) to 5535..5538,
        (RoomType.PORTAL_NEXUS to 3) to 5806..5807,
        (RoomType.PORTAL_NEXUS to 4) to 5806..5807,
        (RoomType.LEAGUE_HALL to 0) to 6008..6009,
        (RoomType.LEAGUE_HALL to 1) to 6008..6009,
        (RoomType.LEAGUE_HALL to 2) to 6008..6009,
        (RoomType.LEAGUE_HALL to 3) to listOf(6010, 6011, 6012, 5528),
        (RoomType.LEAGUE_HALL to 4) to 6013..6014,
        (RoomType.LEAGUE_HALL to 5) to 6015..6016,
        (RoomType.LEAGUE_HALL to 6) to 6017..6018,
        (RoomType.LEAGUE_HALL to 7) to 6019..6021,
        (RoomType.LEAGUE_HALL to 8) to listOf(6022),
    )

    /** The balance beam's row ([CombatRoom.offBeam]). */
    const val BALANCE_BEAM = 5637

    /** The menagerie's pet feeder space and its three feeders (step CON10c). */
    const val PET_FEEDER_SPACE = 26869
    val PET_FEEDERS: Set<Int> = setOf(26870, 26871, 26872)

    /** The staircases' rows (the Stair Space page). */
    val STAIRCASES: Set<Int> = setOf(5644, 5647, 5650, 5651, 5654)

    /**
     * The bagged trees and plants, planted with a watering can with water in it (the Garden page's footnotes; Codex on
     * #979), the formal garden's hedges and flowers (its page's footnote), and the superior garden's spirit tree, fairy
     * ring, spirit tree & fairy ring, topiary bush and themes (its page's footnotes), and the menagerie's grassland, forest
     * and desert habitats (its page's footnote; they need the hammer and saw too).
     */
    val NEEDS_WATERING_CAN: Set<Int> = (5880..5898).toSet() + (5911..5923) + (5970..5972) + 5976 + (5982..5984) + (5965..5967)

    /**
     * The gardens' trees, plants, hedges and flowers, planted without a hammer and saw (the Garden and Formal garden pages:
     * those are for the rest), and the superior garden's natural teleports and topiary bush (its page: no saw; the
     * Topiary bush page's tools). GUESSED: its themes, with no tools given, need the hammer and saw as the rest do.
     */
    val PLANTED: Set<Int> = (5880..5898).toSet() + (5911..5923) + (5970..5972) + 5976

    /** Watering cans with water, (1) to (8) (`watering_can_1` to `_8`), and Gricoller's can. */
    val WATERING_CANS: List<Int> = (5333..5340).toList() + 13353

    /** Whether [loc] is what one of the pieces [hotspot]'s place offers builds as on that hotspot. */
    fun buildsOn(hotspot: Int, built: Int): Boolean {
        if (built == NONE) return false
        // A directed portal is its frame (step CON7c); a god's altar, statue or window is Saradomin's (CON8).
        val loc = Chapel.canonical(PortalDestinations.frame(built))
        val spot = HOTSPOTS[hotspot] ?: return false
        val rows = PLACES[spot.room to spot.index] ?: return false
        return rows.any { row -> BUILDS[row]?.locFor(spot.variant) == loc }
    }

    /**
     * Whether furniture [row] is one [hotspot]'s place offers and builds on it: every part it puts on the place's
     * hotspots is one [buildsOn] accepts there, and it puts one on at least one of them.
     */
    fun buildsAt(hotspot: Int, row: Int, type: RoomType? = null): Boolean {
        val spot = HOTSPOTS[hotspot] ?: return false
        if (PLACES[spot.room to spot.index]?.contains(row) != true) return false
        val build = BUILDS[row] ?: return false
        val parts = siblings(hotspot, type).map { it to build.locFor(HOTSPOTS.getValue(it).variant) }.filter { it.second != NONE }
        return parts.isNotEmpty() && parts.all { (id, loc) -> buildsOn(id, loc) }
    }

    /**
     * The furniture row built at [hotspot]'s place, from what [built] (a room's, by hotspot) holds on it and its siblings:
     * the one row whose every part matches, or null when nothing is built there (or what is doesn't match one row).
     */
    fun builtRow(built: Map<Int, Int>, hotspot: Int, type: RoomType? = null): Int? {
        val spot = HOTSPOTS[hotspot] ?: return null
        val ids = siblings(hotspot, type)
        if (ids.none { it in built }) return null
        return PLACES[spot.room to spot.index]?.firstOrNull { row ->
            val build = BUILDS[row] ?: return@firstOrNull false
            ids.all { id -> Chapel.canonical(PortalDestinations.frame(built[id] ?: NONE)) == build.locFor(HOTSPOTS.getValue(id).variant) }
        }
    }

    /**
     * Built locs with Upgrade as their op 4: `poh_tools1` to `4`, the steel framed bench and the bench with a vice,
     * crafting tables 1 to 3, the combat dummy and undead combat dummy, the costume room's armour cases, cape racks,
     * fancy dress boxes, magic wardrobes and treasure chests short of the top one (step CON7d; the toy boxes have none),
     * the achievement gallery's three altars and its basic and fancy jewellery boxes (CON10j), and the marble and gilded
     * portal nexuses (CON10m).
     * Each opens the creation menu with what builds over it.
     */
    val UPGRADABLE: Set<Int> = setOf(6786, 6787, 6788, 6789, 6793, 6794, 6796, 6797, 6798, 29336, 29337) + (29237..29240) + setOf(26297, 26298, 26299, 26830, 26831) +
        setOf(18778, 18780, 18766, 18767, 18768, 18769, 18770, 18772, 18774, 18784, 18786, 18788, 18790, 18792, 18794, 18804, 18806) +
        AchievementGallery.ALTARS.keys + setOf(29154, 29155) + PortalNexus.UPGRADABLE

    /**
     * The oak, teak and gilded wall decorations and the throne room's round, square and kite shields: each shows the
     * player's family crest (poh_decor_oak_arrav, poh_round_shield_arrav and the rest), which Sir Renitee gives; until
     * crests exist they can't be built ([ConstructionLines.FURNITURE_CREST]).
     */
    val NEEDS_CREST: Set<Int> = setOf(5587, 5588, 5589, 5820, 5821, 5822, 5823)

    /**
     * The hotspot loc types at the same place in a [type] room as [hotspot] (itself included): built and removed
     * together. Without a [type], the room [hotspot] is only in, else its own room's.
     */
    fun siblings(hotspot: Int, type: RoomType? = null): Set<Int> {
        val spot = HOTSPOTS[hotspot] ?: return setOf(hotspot)
        val room = type ?: spot.only ?: spot.room
        return HOTSPOTS.filterValues { it.room == spot.room && it.index == spot.index && it.isIn(room) }.keys
    }

    /** Every built loc type, each with Remove as its op 5. */
    val BUILT_LOCS: Set<Int> get() = BUILDS.values.flatMapTo(HashSet()) { it.variants.values + it.loc } + PortalDestinations.DIRECTED + Chapel.THEMED_LOCS + Chapel.LIT + AchievementGallery.SHOWN_LOCS + PortalNexus.SHOWN_LOCS - NONE

    /** Hotspots and what is built on them: the house's locs that need handlers in its instance. */
    val INSTANCE_LOCS: Set<Int> get() = HOTSPOTS.keys + BUILT_LOCS
}

/**
 * Construction step CON3: building furniture on a hotspot, and removing it, in one's own house in building mode (the
 * Wiki's Construction and Chair space pages).
 *
 * Build on a hotspot opens the furniture creation menu (`poh_furniture_creation`, interface 458): each choice the
 * hotspot's row lists (not hidden) gets a slot, its icon, level and materials drawn by the client's own script
 * (`poh_furniture_creation_entry`, 1404), and the list laid out by 1406; Build on a slot (or its key) resumes the
 * menu's contents (458:2) with the slot. The player needs the level (a boost counts), a hammer and a saw, and the
 * materials, which are used up; nails are any nails, the best first (the Wiki's Nails page). Building plays
 * `human_poh_build`, gives the piece's XP and puts it on the hotspot, saved with the house. Remove on built furniture
 * asks yes or no and takes it away, giving nothing back.
 *
 * Step CON4 (the parlour): a place in a room can hold several hotspot loc types (a rug's corners, sides and middle; the
 * bookcase and its scroll rack) and several tiles (curtains on each window): one build fills them all, each with its own
 * part, and one Remove clears them all ([FurnitureBuilds.siblings]). Left out for now: lighting a fireplace (the Wiki
 * gives no Firemaking XP for it) and the bookcase's Search (its book list).
 *
 * Step CON4 (the workshop): a piece whose row has `upgrade_source_relative` builds over the piece before it, by its
 * Upgrade op ([FurnitureBuilds.UPGRADABLE]); a tool store racks its first spaces ([FurnitureBuilds.NONE] leaves the rest
 * bare). The garden: trees and plants go in without a hammer and saw and give as much Farming XP as Construction, a
 * bagged tree or plant needs a watering can with water, and the house's only exit portal can't be removed (the Garden and Exit
 * portal pages). GUESSED: the can's water isn't used; planting plays the build animation.
 *
 * Step CON6a (the combat room): a ring is built over the whole combat ring space, one hotspot loc type a tile, each
 * taking the ring's part for it or going bare ([FurnitureBuilds.NONE]); which part goes where is INFERRED from the locs'
 * names. The combat dummy upgrades as the tool stores do. Its racks and ropes are [CombatRoom]'s.
 *
 * GUESSED: the materials text's layout (count and name, the obj types' names from the cache); the build taking 2
 * ticks; the remove prompt; removing with the same animation; the messages (held, no source yet). Left out: nail
 * bending (the Wiki says nails bend, more often with worse nails and lower levels, but gives no odds); the crystal
 * saw's +3 boost; flatpacks (with the workshop).
 */
class Furniture(private val world: World, private val houses: Houses, internal val data: FurnitureData) {
    fun register() {
        for (hotspot in FurnitureBuilds.HOTSPOTS.keys) {
            world.handlers.onLoc(hotspot, House.BUILD) { op ->
                arriveDelay()
                build(this, op.loc ?: return@onLoc)
            }
        }
        for (loc in FurnitureBuilds.BUILT_LOCS) {
            world.handlers.onLoc(loc, REMOVE) { op ->
                arriveDelay()
                remove(this, op.loc ?: return@onLoc)
            }
        }
        for (loc in FurnitureBuilds.UPGRADABLE) {
            world.handlers.onLoc(loc, UPGRADE) { op ->
                arriveDelay()
                upgrade(this, op.loc ?: return@onLoc)
            }
        }
        // The menu's init (script1406) takes the chat's keys away (chatdefault_stopinput) and nothing in the client gives
        // them back, so the server does when it closes, as for the canoe map. Without it the chat ignores every key after
        // a build (nightly 2026-11-23: construction-furniture stuck at its next command).
        world.interfaces.onClose(MENU) { player -> world.interfaces.runClientScript(player, AllSettings.CHATDEFAULT_RESTOREINPUT_SCRIPT, emptyList()) }
    }

    /**
     * The choices on [hotspot] the menu shows, by slot from 1, with [built] (a furniture row) at its place: with nothing
     * there, every piece that isn't an upgrade (or upgrades an empty space); over a piece, the pieces that upgrade it.
     */
    fun menu(hotspot: Int, built: Int? = null): List<FurnitureOption> {
        val (room, index) = FurnitureBuilds.HOTSPOTS[hotspot] ?: return emptyList()
        val all = data.options(room.id, index)
        // The occult altar, a hidden row, is the upgrade of each of the three altars, from the other two's materials (CON10j).
        if (built in AchievementGallery.ALTAR_ROWS) return listOfNotNull(all.firstOrNull { it.row == AchievementGallery.OCCULT_ROW }?.copy(materials = AchievementGallery.occultMaterials(built!!)))
        val at = if (built == null) -1 else all.indexOfFirst { it.row == built }.takeIf { it >= 0 } ?: return emptyList()
        return all.filterIndexed { i, piece ->
            !piece.hidden && if (piece.upgradeFrom == null) built == null else i - piece.upgradeFrom == at
        }
    }

    /** Build on hotspot [hotspot]: the creation menu, then the picked piece built if the player can. */
    private suspend fun build(context: ScriptContext, hotspot: ZoneLoc) = place(context, hotspot, hotspot)

    /**
     * Upgrade on built furniture [loc]: the creation menu with what builds over it, then the picked piece built in its
     * place, as a build on its hotspot (the Wiki's Workshop page: each higher piece needs the one before it, which it
     * replaces).
     */
    private suspend fun upgrade(context: ScriptContext, loc: ZoneLoc) {
        val house = houses.houseAt(loc.x, loc.z) ?: return world.message(context.player, GameLines.NOTHING_INTERESTING)
        val hotspot = house.hotspots[Houses.slot(loc.x, loc.z, loc.level, loc.layer)] ?: return
        place(context, hotspot, loc)
    }

    /**
     * Builds on [hotspot]'s place, shown on its tile as [shown] (the hotspot itself, or what is built there): the menu of
     * what can go there now, then the picked piece built over whatever is. A tool space left bare beside a tool store
     * offers the store's upgrades, as its rack's Upgrade does (GUESSED).
     */
    private suspend fun place(context: ScriptContext, hotspot: ZoneLoc, shown: ZoneLoc) {
        val player = context.player
        val (house, room) = houses.buildingRoom(player, hotspot.x, hotspot.z, hotspot.level) ?: return world.message(player, GameLines.NOTHING_INTERESTING)
        val state = player.house ?: return
        // Only a hotspot of the room it stands in: what is built is saved, and a save checks the two match (R50B note).
        val spot = FurnitureBuilds.HOTSPOTS[hotspot.id]
        if (spot == null || !spot.isIn(room.type)) return world.message(player, GameLines.NOTHING_INTERESTING)
        if ((room.built[hotspot.id] ?: hotspot.id) != shown.id) return
        val current = FurnitureBuilds.builtRow(room.built, hotspot.id, room.type)
        if (current == null && hotspot.id in room.built) return
        val options = menu(hotspot.id, current)
        if (options.isEmpty()) return world.message(player, GameLines.NOTHING_INTERESTING)
        openMenu(player, options)
        val slot = context.pauseButton(MENU, MENU_CONTENTS, 1..options.size)
        world.interfaces.closeModals(player)
        val piece = options.getOrNull(slot - 1) ?: return
        if (piece.row in FurnitureBuilds.NEEDS_CREST) return world.message(player, ConstructionLines.FURNITURE_CREST)
        val build = FurnitureBuilds.BUILDS[piece.row] ?: return world.message(player, GameLines.NOTHING_INTERESTING)
        // Only a piece the save check knows for this place (R52B-1): what is built must always load again. Checked across
        // the place, as a tool store leaves bare the spaces past its own (Codex review on #968).
        if (!FurnitureBuilds.buildsAt(hotspot.id, piece.row, room.type)) return world.message(player, GameLines.NOTHING_INTERESTING)
        // One of each mounted amulet a house (the Portal nexus page, step CON10m).
        if (PortalNexus.mountedElsewhere(state, build.loc, room, hotspot.id)) return world.message(player, PortalNexusLines.AMULET_ONE)
        // Step CON5: a staircase asks which way it goes; upstairs it must be the one of the hall below.
        val staircase = piece.row in FurnitureBuilds.STAIRCASES
        // Step CON10e: a ground floor hall's staircase may go down.
        val down = if (staircase) Stairs.prepare(world, context, state, room, piece.row) ?: return else false
        if (!placeStands(house, room, hotspot, shown, current, player)) return
        if (player.skills.currentLevel(Skill.CONSTRUCTION) < piece.level) return world.message(player, ConstructionLines.FURNITURE_LEVEL, "level" to piece.level)
        lacking(player, piece)?.let { (skill, level) -> return world.message(player, ConstructionLines.FURNITURE_SKILL_LEVEL, "skill" to skill.displayName, "level" to level) }
        if (piece.row !in FurnitureBuilds.PLANTED && !hasTools(player)) return world.message(player, ConstructionLines.FURNITURE_TOOLS)
        // GUESSED: the can's water isn't used up (the page says only that one with a dose is needed).
        if (piece.row in FurnitureBuilds.NEEDS_WATERING_CAN && FurnitureBuilds.WATERING_CANS.none { player.inventory.count(it) > 0 }) {
            return world.message(player, ConstructionLines.FURNITURE_WATERING_CAN)
        }
        val nails = nailsFor(player, piece) ?: return world.message(player, ConstructionLines.FURNITURE_MATERIALS)
        player.anim(BUILD_ANIM)
        context.delay(BUILD_TICKS)
        // Checked again after the wait: the materials may have gone, or the room or hotspot with them, or the hall below.
        if (!placeStands(house, room, hotspot, shown, current, player)) return
        if (staircase && !Stairs.fits(state, room, piece.row, down)) return
        if (PortalNexus.mountedElsewhere(state, build.loc, room, hotspot.id)) return
        if (nailsFor(player, piece) != nails) return world.message(player, ConstructionLines.FURNITURE_MATERIALS)
        for ((obj, count) in piece.materials) if (obj != ANY_NAILS) takeAny(player, obj, count)
        for ((kind, count) in nails) Ned.take(player.inventory, kind, count)
        player.skills.addTenths(Skill.CONSTRUCTION, build.xp * 10)
        if (build.farmingXp > 0) player.skills.addTenths(Skill.FARMING, build.farmingXp * 10)
        // Every hotspot of the same place in the room takes the piece: each rug tile its corner, side or middle, every
        // window its curtains.
        fill(room, hotspot.id, build)
        // A rug over the stair space's place takes its way too.
        if (Stairs.stairSpace(room.type) in FurnitureBuilds.siblings(hotspot.id, room.type)) Stairs.setDown(room, staircase && down)
        redraw(house, room, hotspot.id)
        // A trapdoor builds its ladder below, and a ladder its trapdoor above (step CON10h).
        world.houseOubliette.linkBuilt(house, state, room, hotspot.id)
        // A chapel's altar, statues and windows follow its icon (CON8).
        for (themed in Chapel.retheme(room)) redraw(house, room, themed)
        // The balance beam's rails would fence in anyone on its row (round 63, R63A-1).
        if (piece.row == FurnitureBuilds.BALANCE_BEAM) world.combatRoom.offBeam(house, room)
        // A bed may house the servant now (Codex review on #1104).
        world.servants.settle(house, state)
        logger.info { "${player.username} built ${piece.name} on hotspot ${hotspot.id} for ${build.xp} XP" }
    }

    /** Puts [build] on [hotspot]'s place in [room]: each of its hotspots there takes its part, or goes bare. */
    internal fun fill(room: HouseRoom, hotspot: Int, build: FurnitureBuilds.Build) {
        for (id in FurnitureBuilds.siblings(hotspot, room.type)) {
            val loc = build.locFor(FurnitureBuilds.HOTSPOTS.getValue(id).variant)
            if (loc == FurnitureBuilds.NONE) room.built.remove(id) else room.built[id] = loc
            // A portal frame shows the place its space keeps (step CON7c).
            PortalDestinations.apply(room, id)
        }
    }

    /** Whether [player] is still in [house] and [hotspot]'s place in [room] still holds [current], [shown] on its tile. */
    private fun placeStands(house: Houses.Open, room: HouseRoom, hotspot: ZoneLoc, shown: ZoneLoc, current: Int?, player: Player): Boolean =
        houses.stillHere(house, player) && world.locs[shown.x, shown.z, shown.level, shown.layer] == shown &&
            player.house?.room(room.x, room.z, room.floor) === room &&
            (room.built[hotspot.id] ?: hotspot.id) == shown.id && FurnitureBuilds.builtRow(room.built, hotspot.id, room.type) == current

    /** Remove on built furniture [loc]: a prompt, then its hotspot back. */
    private suspend fun remove(context: ScriptContext, loc: ZoneLoc) {
        val player = context.player
        val (house, room) = houses.buildingRoom(player, loc.x, loc.z, loc.level) ?: return world.message(player, GameLines.NOTHING_INTERESTING)
        val hotspot = house.hotspots[Houses.slot(loc.x, loc.z, loc.level, loc.layer)] ?: return
        // A lit lamp is removed as the lamp built there (CON8b).
        if (room.built[hotspot.id] != Stairs.stored(room, hotspot.id, AchievementGallery.built(Chapel.unlit(loc.id)))) return
        // A house needs an exit portal: the last one stays (the Exit portal page).
        if (loc.id == House.EXIT_PORTAL && portals(player) <= 1) return world.message(player, ConstructionLines.REMOVE_ONLY_PORTAL)
        // A staircase to the other floor stays while the room at its top does (step CON5; GUESSED), so nobody is left upstairs;
        // the room's other furniture goes as ever (Codex review on #1117).
        val stairs = Stairs.stairSpace(room.type) in FurnitureBuilds.siblings(hotspot.id, room.type)
        if (stairs && connects(player, room)) return world.message(player, ConstructionLines.STAIRS_CONNECTED)
        // Costume room storage is removed only when empty (the Costume room page).
        if (world.costumeRoom.holdsAny(player, loc.id)) return world.message(player, CostumeLines.NOT_EMPTY)
        // GUESSED: a prize chest holding coins stays too, so they aren't lost (CON6h).
        if (world.prizeChest.holdsAny(player, loc.id, room)) return world.message(player, PrizeChestLines.NOT_EMPTY)
        // GUESSED: and the last treasure chest while the treasure holds coins (CON10i).
        if (world.treasureRoom.lastChestHolding(player, loc.id, room)) return world.message(player, TreasureRoomLines.NOT_EMPTY)
        var pick = 0
        world.dialogues.start(context) {
            pick = choice(ConstructionLines.REMOVE_FURNITURE_YES, ConstructionLines.REMOVE_FURNITURE_NO, title = text(ConstructionLines.REMOVE_FURNITURE_TITLE))
        }
        if (pick != 1 || !houses.stillHere(house, player) || room.built[hotspot.id] != Stairs.stored(room, hotspot.id, AchievementGallery.built(Chapel.unlit(loc.id))) || !world.locs.exists(loc)) return
        if (loc.id == House.EXIT_PORTAL && portals(player) <= 1) return
        // The stores again: something may have gone in while the question was open (exploit review R71C-2).
        if (world.costumeRoom.holdsAny(player, loc.id) || world.prizeChest.holdsAny(player, loc.id, room)) return
        if (world.treasureRoom.lastChestHolding(player, loc.id, room)) return
        if (stairs && connects(player, room)) return
        player.anim(BUILD_ANIM)
        // Anyone on the balance beam comes off it first (Codex review on #1018).
        if (loc.id in CombatRoom.BEAMS) world.combatRoom.offBeam(house, room)
        val removed = room.built[hotspot.id]
        for (id in FurnitureBuilds.siblings(hotspot.id, room.type)) room.built.remove(id)
        // A mounted amulet comes back (step CON10m).
        player.house?.let { world.portalNexus.removed(player, it, removed) }
        // A staircase down goes with its way (step CON10e).
        if (stairs) Stairs.setDown(room, false)
        redraw(house, room, hotspot.id)
        // A trapdoor's ladder goes with it, and a ladder's trapdoor (step CON10h).
        player.house?.let { world.houseOubliette.linkRemoved(house, it, room, hotspot.id) }
        for (themed in Chapel.retheme(room)) redraw(house, room, themed)
        // Without the bed the servant goes, or moves to the bedroom now second (Codex review on #1104).
        player.house?.let { world.servants.settle(house, it) }
        logger.info { "${player.username} removed furniture ${loc.id} from hotspot ${hotspot.id}" }
    }

    /** Whether [room]'s staircase in [player]'s house leads to the other floor. */
    private fun connects(player: Player, room: HouseRoom): Boolean = player.house?.let { Stairs.connected(it, room) } == true

    /** How many exit portals [player]'s house has. */
    private fun portals(player: Player): Int = player.house?.rooms?.sumOf { room -> room.built.values.count { it == House.EXIT_PORTAL } } ?: 0

    /** Shows what is built now on every tile of [room] holding [hotspot] or one of its siblings, or the hotspot itself. */
    internal fun redraw(house: Houses.Open, room: HouseRoom, hotspot: Int) {
        val ids = FurnitureBuilds.siblings(hotspot, room.type)
        val baseX = house.instance.baseX + (room.x shl 3)
        val baseZ = house.instance.baseZ + (room.z shl 3)
        // In the order [Houses] furnish meets them, so a magic cage, one 2 by 2 loc over the throne room's four floor spaces,
        // goes on the same first one (Codex review on #1124).
        var circle = false
        val spots = house.hotspots.values.filter { it.id in ids && it.level == room.floor && it.x - baseX in 0..7 && it.z - baseZ in 0..7 }
        for (spot in spots.sortedWith(compareBy({ it.x }, { it.z }))) {
            val built = room.built[spot.id]
            val shows = when {
                built != null && built in Oubliette.MAGIC_CAGES -> if (circle) null else spot.copy(id = built).also { circle = true }
                built != null -> spot.copy(id = world.playerBySaveKey(house.owner).let { owner -> AchievementGallery.shown(owner?.house, owner, Stairs.shown(room, spot.id, built)) })
                else -> spot
            }
            world.locs.setPermanent(spot.x, spot.z, spot.level, spot.layer, shows)
        }
    }

    /** Opens the creation menu with [options] in its slots, from 1, as the client's own scripts draw them. */
    private fun openMenu(player: Player, options: List<FurnitureOption>) {
        world.interfaces.openModal(player, FrameSlot.MAINMODAL, MENU)
        world.interfaces.setEvents(player, MENU, MENU_CONTENTS, 1, MAX_SLOTS, Chatbox.EVENT_PAUSE_BUTTON)
        val level = player.skills.currentLevel(Skill.CONSTRUCTION)
        options.forEachIndexed { i, piece ->
            val can = level >= piece.level && lacking(player, piece) == null && piece.materials.all { (obj, count) -> have(player, obj) >= count }
            world.interfaces.runClientScript(player, ENTRY_SCRIPT, listOf(i + 1, piece.row, piece.level, materialsText(piece), if (can) 1 else 0))
        }
        world.interfaces.runClientScript(player, LAYOUT_SCRIPT, listOf(options.size, 0))
    }

    /** The menu's materials text: one "count x name" a line, the first half on the slot's upper line. GUESSED layout. */
    private fun materialsText(piece: FurnitureOption): String {
        val lines = piece.materials.map { (obj, count) -> "$count x ${world.objTypes[obj]?.name ?: "?"}" }
        val half = (lines.size + 1) / 2
        return lines.take(half).joinToString("<br>") + "|" + lines.drop(half).joinToString("<br>")
    }

    /** The first other skill [piece] needs that [player] is below (a boost counts), with its level; null when none. */
    private fun lacking(player: Player, piece: FurnitureOption): Pair<Skill, Int>? {
        for ((stat, level) in piece.otherLevels) {
            val skill = Skill.entries.firstOrNull { it.id == stat } ?: continue
            if (player.skills.currentLevel(skill) < level) return skill to level
        }
        return null
    }

    /** How many of material [obj] [player] has: for [ANY_NAILS], every kind of nails together. */
    private fun have(player: Player, obj: Int): Long =
        if (obj == ANY_NAILS) NAILS.sumOf { player.inventory.count(it) } else forms(obj).sumOf { player.inventory.count(it) }

    /** The objs that stand for material [obj]: itself, and the other forms [ALTERNATIVES] takes for it. */
    private fun forms(obj: Int): List<Int> = ALTERNATIVES[obj] ?: listOf(obj)

    /** Takes [count] of material [obj], from its forms in [ALTERNATIVES]' order. */
    private fun takeAny(player: Player, obj: Int, count: Int) {
        var left = count.toLong()
        for (form in forms(obj)) {
            val take = minOf(left, player.inventory.count(form))
            if (take > 0) Ned.take(player.inventory, form, take.toInt())
            left -= take
        }
    }

    /**
     * Whether [player] has [piece]'s materials, and which nails it takes: null when they lack any, else the nails by kind
     * and count (empty when it needs none). Nails are taken best kind first (the Wiki's Nails page: "the higher tier ones
     * are used first"), across kinds when no one kind has enough, as the menu counts every kind together (Codex review
     * on #869).
     */
    internal fun nailsFor(player: Player, piece: FurnitureOption): Map<Int, Int>? {
        val nails = LinkedHashMap<Int, Int>()
        for ((obj, count) in piece.materials) {
            if (obj == ANY_NAILS) {
                var left = count.toLong()
                for (kind in NAILS) {
                    if (left == 0L) break
                    val take = minOf(left, player.inventory.count(kind))
                    if (take > 0) nails[kind] = (nails[kind] ?: 0) + take.toInt()
                    left -= take
                }
                if (left > 0) return null
            } else if (have(player, obj) < count) {
                return null
            }
        }
        return nails
    }

    /** A hammer and a saw, carried or worn (the Wiki's Construction page: the Imcando hammer and Amy's saw can be worn). */
    internal fun hasTools(player: Player): Boolean = HAMMERS.any { carries(player, it) } && SAWS.any { carries(player, it) }

    private fun carries(player: Player, obj: Int) = player.inventory.count(obj) > 0 || player.equipment.count(obj) > 0

    companion object {
        /** `poh_furniture_creation`: its contents, whose slots resume with the slot from 1, and how many there can be. */
        const val MENU = 458
        const val MENU_CONTENTS = 2
        const val MAX_SLOTS = 31

        /** The slot's component: `poh_furniture_creation:01` (458:4) is slot 1 (enum 1461). */
        const val FIRST_SLOT_COMPONENT = 4

        /** `poh_furniture_creation_entry` (a slot) and script 1406 (the list's layout). */
        const val ENTRY_SCRIPT = 1404
        const val LAYOUT_SCRIPT = 1406

        /** Built furniture's op 5, and an upgradable piece's op 4. */
        const val REMOVE = 5
        const val UPGRADE = 4

        const val BUILD_ANIM = 3676
        const val BUILD_TICKS = 2

        /** `any_nails`, the material standing for any kind of nails. */
        const val ANY_NAILS = 32923

        /**
         * Materials that other forms stand in for (step CON10j), taken in this order: Pharaoh's sceptre with any charges
         * (the Ancient altar page), and an amulet of glory with more than four (the Ornate jewellery box page).
         */
        val ALTERNATIVES: Map<Int, List<Int>> = mapOf(
            26945 to listOf(26945, 26948, 26950),
            1712 to listOf(1712, 11976, 11978),
        )

        /** Nails, best first: dragon, rune, adamant, mithril, black, steel, iron, bronze. */
        val NAILS = listOf(31406, 4824, 4823, 4822, 4821, 1539, 4820, 4819)

        /** `hammer`, `imcando_hammer` and its off-hand form. */
        val HAMMERS = listOf(2347, 25644, 29775)

        /** `poh_saw`, the crystal saw (`eyeglo_crystal_saw`) and Amy's saw (`wearable_saw`). */
        val SAWS = listOf(8794, 9625, 24880)
    }
}
