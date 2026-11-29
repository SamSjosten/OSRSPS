package osrsps.game.skill

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import osrsps.game.ObjType
import osrsps.game.Player
import osrsps.game.PlayerEffects
import osrsps.game.Skill
import osrsps.game.Stance
import osrsps.game.World
import osrsps.game.combat.HitsplatType
import osrsps.game.content.arriveDelay
import osrsps.game.dialogue.Line
import osrsps.game.dialogue.Lines
import osrsps.game.script.Op
import osrsps.game.script.ScriptContext
import osrsps.game.zone.ZoneLoc
import osrsps.map.Tile
import kotlin.math.abs
import kotlin.math.sign

/** Agility's words, in the dialogue file. */
object AgilityLines : Lines("agility", "Agility") {
    val LEVEL = line("level", "the message when an obstacle with no level line of its own needs a higher Agility level", "level")
    val DRAYNOR_LAPS = line("draynor_laps", "Draynor Village Rooftop Course: the lap count message after each lap", "count")
    val ALKHARID_LAPS = line("alkharid_laps", "Al Kharid Rooftop Course: the lap count message after each lap", "count")
    val ALKHARID_LEVEL = line("alkharid_level", "Al Kharid Rooftop Course: an obstacle clicked below level 20", "level")
    val VARROCK_LAPS = line("varrock_laps", "Varrock Rooftop Course: the lap count message after each lap", "count")
    val VARROCK_LEVEL = line("varrock_level", "Varrock Rooftop Course: an obstacle clicked below level 30", "level")
    val GNOME_LAPS = line("gnome_laps", "Gnome Stronghold Agility Course: the lap count message after each lap", "count")
    val VARROCK_FENCE_LEVEL = line("varrock_fence_level", "Shortcut: the Varrock south fence clicked below level 13", "level")
    val VARROCK_PALACE_TRELLIS_LEVEL = line("varrock_palace_trellis_level", "Shortcut: Varrock Palace garden's trellis clicked below level 35", "level")
    val GRAND_EXCHANGE_TUNNEL_LEVEL = line("grand_exchange_tunnel_level", "Shortcut: the Grand Exchange underwall tunnel clicked below level 21", "level")
    val CHAMPIONS_GUILD_STONE_LEVEL = line("champions_guild_stone_level", "Shortcut: the Champions' Guild stepping stone clicked below level 31", "level")
    val DRAYNOR_TUNNEL_LEVEL = line("draynor_tunnel_level", "Shortcut: the Draynor underwall tunnel clicked below level 42", "level")
    val DRAYNOR_MANOR_FENCE_LEVEL = line("draynor_manor_fence_level", "Shortcut: Draynor Manor's broken fence clicked below level 49", "level")
    val CHAMPIONS_GUILD_SOUTH_STONES_LEVEL = line("champions_guild_south_stones_level", "Shortcut: the Champions' Guild south stepping stones clicked below level 52", "level")
    val RIVER_LUM_RAFT_LEVEL = line("river_lum_raft_level", "Shortcut: the River Lum's broken raft, Jump-to clicked below level 48", "level")
    val LUMBRIDGE_SWAMP_DESERT_STONE_LEVEL = line("lumbridge_swamp_desert_stone_level", "Shortcut: the Lumbridge Swamp stepping stone to the desert clicked below level 66", "level")
    val EDGEVILLE_DUNGEON_PIPE_LEVEL = line("edgeville_dungeon_pipe_level", "Shortcut: the Edgeville Dungeon obstacle pipe to the Varrock Sewers clicked below level 51", "level")
    val EDGEVILLE_DUNGEON_SOUTH_PIPE_LEVEL = line("edgeville_dungeon_south_pipe_level", "Shortcut: the Edgeville Dungeon's south obstacle pipe clicked below level 60", "level")
    val PIPE_STUCK = line("pipe_stuck", "Shortcut: an Edgeville Dungeon obstacle pipe crossed with damage (the Wiki's Obstacle pipe (Edgeville Dungeon) page quotes it)")
    val LUMBRIDGE_CELLAR_HOLE_LEVEL = line("lumbridge_cellar_hole_level", "Shortcut: the Lumbridge Castle cellar's hole clicked below level 13; words unsourced", "level")
    val BRIMHAVEN_ROPESWING_LEVEL = line("brimhaven_ropeswing_level", "Shortcut: a Brimhaven ropeswing to or from Moss Giant Island clicked below level 10 (keys only: the Wiki gives no words)", "level")
    val BRIMHAVEN_DUNGEON_WEST_STONES_LEVEL = line("brimhaven_dungeon_west_stones_level", "Shortcut: Brimhaven Dungeon's western stepping stones, from the north, below level 12 (keys only: the Wiki gives no words)", "level")
    val BRIMHAVEN_DUNGEON_ENTRANCE_PIPE_LEVEL = line("brimhaven_dungeon_entrance_pipe_level", "Shortcut: Brimhaven Dungeon's pipe by the entrance, toward the moss giants, below level 22 (keys only)", "level")
    val BRIMHAVEN_DUNGEON_LOG_LEVEL = line("brimhaven_dungeon_log_level", "Shortcut: Brimhaven Dungeon's log balance, toward the red dragons, below level 30 (keys only)", "level")
    val BRIMHAVEN_DUNGEON_PIPE_LEVEL = line("brimhaven_dungeon_pipe_level", "Shortcut: Brimhaven Dungeon's pipe, from the red dragons to the black demons, below level 34 (keys only)", "level")
    val BRIMHAVEN_DUNGEON_STONES_NORTH_LEVEL = line("brimhaven_dungeon_stones_north_level", "Shortcut: Brimhaven Dungeon's eastern stepping stones, toward the island from the north-west, below level 56 (keys only)", "level")
    val BRIMHAVEN_DUNGEON_STONES_SOUTH_LEVEL = line("brimhaven_dungeon_stones_south_level", "Shortcut: Brimhaven Dungeon's eastern stepping stones, toward the island from the red dragons, below level 56 (keys only)", "level")
    val BRIMHAVEN_DUNGEON_VINE_LEVEL = line("brimhaven_dungeon_vine_level", "Shortcut: Brimhaven Dungeon's vine to the baby green dragons, below level 87 (keys only)", "level")
    val SHILO_STONE_LEVEL = line("shilo_stone_level", "Shortcut: Shilo Village's stepping stone clicked below level 32 (keys only: the Wiki gives no words)", "level")
    val CAIRN_ROCKS_LEVEL = line("cairn_rocks_level", "Shortcut: the rock slide up to Cairn Isle's bridge, below level 15 (keys only: the Wiki gives no words)", "level")
    val CAIRN_ROCKS_FALL = line("cairn_rocks_fall", "Shortcut: the rock slide up to Cairn Isle's bridge, failed (the Wiki's Rock slide (Cairn Isle) page)")
    val BRIMHAVEN_ARENA_HAND_HOLDS_LEVEL = line("brimhaven_arena_hand_holds_level", "Brimhaven Agility Arena: the hand holds clicked below level 20 (keys only: the Wiki gives no words)", "level")
    val WILDERNESS_LAPS = line("wilderness_laps", "Wilderness Agility Course: the lap count message after each lap", "count")
    val WILDERNESS_ROPESWING = line("wilderness_ropeswing", "Wilderness Agility Course: across the ropeswing")
    val WILDERNESS_ROPESWING_FAIL = line("wilderness_ropeswing_fail", "Wilderness Agility Course: a fall from the ropeswing into the pit")
    val WILDERNESS_STONES_START = line("wilderness_stones_start", "Wilderness Agility Course: starting across the stepping stones")
    val WILDERNESS_STONES = line("wilderness_stones", "Wilderness Agility Course: across the stepping stones")
    val WILDERNESS_STONES_FAIL = line("wilderness_stones_fail", "Wilderness Agility Course: a fall from the stepping stones into the lava")
    val WILDERNESS_LOG_START = line("wilderness_log_start", "Wilderness Agility Course: starting across the log balance")
    val WILDERNESS_LOG = line("wilderness_log", "Wilderness Agility Course: across the log balance")
    val WILDERNESS_LOG_FAIL = line("wilderness_log_fail", "Wilderness Agility Course: a fall from the log balance onto the spikes")

    /** A line by its key, for agility.json to name one. */
    fun byKey(key: String): Line = lines.firstOrNull { it.key == key } ?: error("No agility line $key")
}

/** A tile on a level, as obstacles name them. */
data class AgilityTile(val x: Int, val z: Int, val level: Int)

/** One part of crossing an obstacle, done in order; see agility.json's `about`. */
sealed interface AgilityMove {
    /** Plays [anim] (-1 for none) and waits [ticks] ticks where the player stands. */
    data class Anim(val anim: Int, val ticks: Int) : AgilityMove

    /** Puts the player straight on [to], another level too (a climb's end): no walking and no wait. */
    data class Teleport(val to: AgilityTile) : AgilityMove

    /**
     * Walks the player along [path] one tile a tick, through whatever is in the way, with [anim] as every walking and
     * standing animation of their stance meanwhile (a log balance's, a tightrope's).
     */
    data class Walk(val path: List<Tile>, val anim: Int, val ticks: Int = 0) : AgilityMove

    /**
     * Slides the player from where they stand to [to] (the client's exact move), starting [startCycles] client cycles
     * (20 ms) after the update and arriving at [endCycles], with [anim]; [ticks] ticks later they stand on [to].
     */
    data class Slide(val to: AgilityTile, val anim: Int, val startCycles: Int, val endCycles: Int, val ticks: Int) : AgilityMove

    /**
     * Gives [tenths] Agility XP partway across, with no wait: the Champions' Guild south stepping stones give theirs on
     * the first and third stone (OSRS Wiki). The obstacle's own XP still comes at the end.
     */
    data class Xp(val tenths: Int) : AgilityMove
}

/**
 * One way across an obstacle: the tile the player starts from, what crossing does, for an obstacle that can be failed
 * what a failure does instead ([fail], empty for one that can't), and where the obstacle is one of several locs, the
 * tiles of the locs this route is for ([at], empty for every loc), and the Agility level this way needs when it isn't the
 * obstacle's ([level]: a shortcut that asks a level only one way, as the Brimhaven Dungeon's, is free back).
 */
class AgilityRoute(
    val from: AgilityTile,
    val moves: List<AgilityMove>,
    val fail: List<AgilityMove>,
    val at: List<AgilityTile> = emptyList(),
    val level: Int? = null,
)

/**
 * An obstacle: the loc and its option (by the start of the cache's option text), any other loc types that are the same
 * obstacle ([alsoLocs], as the Gnome Stronghold's two pipes), the Agility level and XP in tenths, where it stands when
 * several locs of the same type are different obstacles ([at], null when there is one), its ways across ([routes]: of
 * those for the loc clicked, the one starting nearest the player is taken), and for one that can fail its success pair ([success], out of 256 as
 * [SuccessRoll]'s) and the damage a failure deals ([damage]).
 */
class Obstacle(
    val key: String,
    val loc: Int,
    val option: String,
    val level: Int,
    val xpTenths: Int,
    val at: AgilityTile?,
    val routes: List<AgilityRoute>,
    val success: Pair<Int, Int>?,
    val damage: IntRange,
    /** What the player is told below [level]; [AgilityLines.LEVEL] for an obstacle with no line of its own. */
    val levelLine: Line = AgilityLines.LEVEL,
    val alsoLocs: List<Int> = emptyList(),
    /** XP in tenths for a failure, as the Champions' Guild stepping stone's 1; 0 for most. */
    val failXpTenths: Int = 0,
    /**
     * Whether a click walks the player to the nearest route's start rather than beside the loc, for a loc that can't be
     * reached from beside it: a stepping stone in a river, jumped onto from the bank. See [osrsps.game.loc.LocInteractions.useFrom].
     */
    val fromStart: Boolean = false,
    /** Whether a failure puts out the player's lights, as a fall into water does (the Wiki's Light sources page). */
    val failDouses: Boolean = false,
    /** The message a failure gives, after its moves; null for none. */
    val failLine: Line? = null,
    /**
     * The hitpoints at or below which the obstacle can't fail, so its damage can't kill: the Edgeville Dungeon pipes' 6,
     * as their Wiki pages say; 0 for most.
     */
    val safeAtHp: Int = 0,
    /** Further tiles that are this obstacle besides [at], for one of several locs that share a type with another obstacle. */
    val alsoAt: List<AgilityTile> = emptyList(),
    /**
     * The percent of the player's current Hitpoints a failure deals on top of [damage], rounded down: the Brimhaven
     * Agility Arena's falls deal HP * 5 / 100 + 2 (Mod Ash, 10 March 2016, on the Wiki's obstacle pages). 0 for most.
     */
    val damageHpPercent: Int = 0,
    /**
     * Whether something other than a success roll decides a crossing ([Agility.rigs] by [key]): the Agility Arena's
     * planks, where the smooth one always holds and the others always break.
     */
    val rigged: Boolean = false,
    /** How many hitsplats of that damage a failure deals, each its own: Cairn Isle's rock slide deals two. */
    val damageHits: Int = 1,
    /**
     * For an obstacle a frozen or bound player can't use at all, even from its start: the most ticks of the freeze or
     * bind that may be left (the Revenant Caves' pillars' 3); -1 for most, which only bar the walk to the start.
     */
    val frozenGraceTicks: Int = -1,
    /**
     * For a failure whose damage goes by the player's hitpoints instead of [damage]: the percentage of their current
     * hitpoints, rounded down, plus 1 (the Wilderness Agility Course's 15 and 20, OSRS Wiki); 0 for none.
     */
    val failHpPercent: Int = 0,
    /** Game messages on starting across (after the walk to the start) and on getting across; null for none. */
    val startLine: Line? = null,
    val successLine: Line? = null,
) {
    /** Whether the loc at [tile] is this obstacle, when its type is several. */
    fun stands(tile: AgilityTile): Boolean = at == tile || tile in alsoAt

    /** Every loc type that is this obstacle. */
    val locs: List<Int> get() = listOf(loc) + alsoLocs

    init {
        require(routes.isNotEmpty()) { "Obstacle $key has no route" }
        require(loc !in alsoLocs && alsoLocs.toSet().size == alsoLocs.size) { "Obstacle $key lists a loc twice" }
        require((success == null && !rigged) == routes.all { it.fail.isEmpty() }) { "Obstacle $key needs both a success pair (or a rig) and fail moves, or neither" }
        require(success == null || !rigged) { "Obstacle $key is rigged, so it rolls no success pair" }
    }
}

/**
 * A course: its [obstacles] in order, the XP for a whole lap on top of theirs ([lapXpTenths], 0 where the last obstacle's
 * XP already holds it, as on the rooftops) and the message with the lap count ([lapLine]). Courses with marks of grace
 * give their Agility [level], the tiles a mark can land on ([markSpots]) and the chance a lap gives one ([markChance],
 * a numerator and denominator); see [Agility.rollMark].
 */
class AgilityCourse(
    val key: String,
    val obstacles: List<Obstacle>,
    val lapXpTenths: Int,
    val lapLine: Line,
    val level: Int = 1,
    val markSpots: List<AgilityTile> = emptyList(),
    val markChance: Pair<Int, Int> = 1 to 3,
) {
    init {
        require(obstacles.size in 1..MAX_OBSTACLES) { "Course $key has ${obstacles.size} obstacles, 1 to $MAX_OBSTACLES" }
        require(markChance.second >= 1 && markChance.first in 0..markChance.second) { "Course $key has a mark chance of $markChance" }
    }

    /** The [Charges] counters: laps done, and which obstacles of this lap are crossed (a bit each). */
    val lapsCounter: String get() = "agility_laps_$key"
    val progressCounter: String get() = "agility_lap_$key"

    companion object {
        /** The progress bits fit in a count. */
        const val MAX_OBSTACLES = 30
    }
}

/** agility.json: every obstacle and course. */
class AgilityData(val obstacles: List<Obstacle>, val courses: List<AgilityCourse> = emptyList()) {
    /** By loc type: those that share one are told apart by [Obstacle.at]. */
    val byLoc: Map<Int, List<Obstacle>> = obstacles.flatMap { obstacle -> obstacle.locs.map { it to obstacle } }.groupBy({ it.first }, { it.second })

    /** The course each course obstacle is on, and where in it. */
    val courseOf: Map<Obstacle, Pair<AgilityCourse, Int>> =
        courses.flatMap { course -> course.obstacles.mapIndexed { index, obstacle -> obstacle to (course to index) } }.toMap()

    init {
        require(obstacles.map { it.key }.toSet().size == obstacles.size) { "An obstacle key is listed twice" }
        for ((loc, list) in byLoc) {
            require(list.size == 1 || list.all { it.at != null }) { "Loc $loc is several obstacles, so each needs \"at\"" }
        }
        require(courses.map { it.key }.toSet().size == courses.size) { "A course key is listed twice" }
        require(courseOf.size == courses.sumOf { it.obstacles.size }) { "An obstacle is on two courses, or twice on one" }
    }

    companion object {
        const val RESOURCE = "/skills/agility.json"

        fun load(): AgilityData {
            val text = AgilityData::class.java.getResource(RESOURCE)?.readText() ?: error("No $RESOURCE in the resources")
            return parse(text)
        }

        fun parse(text: String): AgilityData {
            val root = Json.parseToJsonElement(text).jsonObject
            val obstacles = root.getValue("obstacles").jsonArray.map { obstacle(it.jsonObject) }
            val byKey = obstacles.associateBy { it.key }
            val courses = root["courses"]?.jsonArray.orEmpty().map { it.jsonObject }.map { course ->
                val key = course.getValue("key").jsonPrimitive.content
                AgilityCourse(
                    key,
                    course.getValue("obstacles").jsonArray.map {
                        val name = it.jsonPrimitive.content
                        byKey[name] ?: error("Course $key names obstacle $name, which isn't listed")
                    },
                    course.int("lapXpTenths"),
                    AgilityLines.byKey(course.getValue("lapLine").jsonPrimitive.content),
                    level = course["level"]?.jsonPrimitive?.int ?: 1,
                    markSpots = course["marks"]?.jsonArray.orEmpty().map { tile(it.jsonArray) },
                    markChance = course["markChance"]?.jsonArray?.let { it[0].jsonPrimitive.int to it[1].jsonPrimitive.int } ?: (1 to 3),
                )
            }
            return AgilityData(obstacles, courses)
        }

        private fun obstacle(json: JsonObject): Obstacle {
            val key = json.getValue("key").jsonPrimitive.content
            val success = json["success"]?.jsonArray?.let { it[0].jsonPrimitive.int to it[1].jsonPrimitive.int }
            val damage = json["damage"]?.jsonArray?.let { it[0].jsonPrimitive.int..it[1].jsonPrimitive.int } ?: IntRange.EMPTY
            val routes = json.getValue("routes").jsonArray.map { it.jsonObject }.map { route ->
                AgilityRoute(
                    tile(route.getValue("from").jsonArray),
                    route.getValue("moves").jsonArray.map { move(key, it.jsonObject) },
                    route["fail"]?.jsonArray?.map { move(key, it.jsonObject) } ?: emptyList(),
                    route["at"]?.jsonArray.orEmpty().map { tile(it.jsonArray) },
                    route["level"]?.jsonPrimitive?.int,
                )
            }
            return Obstacle(
                key, json.int("loc"), json.getValue("option").jsonPrimitive.content, json.int("level"), json.int("xpTenths"),
                json["at"]?.jsonArray?.let(::tile), routes, success, damage,
                json["levelLine"]?.jsonPrimitive?.content?.let(AgilityLines::byKey) ?: AgilityLines.LEVEL,
                json["alsoLocs"]?.jsonArray.orEmpty().map { it.jsonPrimitive.int },
                json["failXpTenths"]?.jsonPrimitive?.int ?: 0,
                json["fromStart"]?.jsonPrimitive?.boolean ?: false,
                json["failDouses"]?.jsonPrimitive?.boolean ?: false,
                json["failLine"]?.jsonPrimitive?.content?.let(AgilityLines::byKey),
                json["safeAtHp"]?.jsonPrimitive?.int ?: 0,
                json["alsoAt"]?.jsonArray.orEmpty().map { tile(it.jsonArray) },
                json["damageHpPercent"]?.jsonPrimitive?.int ?: 0,
                json["rigged"]?.jsonPrimitive?.boolean ?: false,
                json["damageHits"]?.jsonPrimitive?.int ?: 1,
                json["frozenGraceTicks"]?.jsonPrimitive?.int ?: -1,
                json["failHpPercent"]?.jsonPrimitive?.int ?: 0,
                json["startLine"]?.jsonPrimitive?.content?.let(AgilityLines::byKey),
                json["successLine"]?.jsonPrimitive?.content?.let(AgilityLines::byKey),
            )
        }

        private fun move(key: String, json: JsonObject): AgilityMove = when (json.getValue("type").jsonPrimitive.content) {
            "anim" -> AgilityMove.Anim(json.int("anim"), json.int("ticks"))
            "teleport" -> AgilityMove.Teleport(tile(json.getValue("to").jsonArray))
            "walk" -> AgilityMove.Walk(
                json.getValue("path").jsonArray.map { it.jsonArray.let { tile -> Tile(tile[0].jsonPrimitive.int, tile[1].jsonPrimitive.int) } },
                json.int("anim"),
                json["ticks"]?.jsonPrimitive?.int ?: 0,
            )
            "slide" -> AgilityMove.Slide(
                tile(json.getValue("to").jsonArray), json.int("anim"), json.int("startCycles"), json.int("endCycles"), json.int("ticks"),
            )
            "xp" -> AgilityMove.Xp(json.int("tenths"))
            else -> error("Obstacle $key has a move of unknown type ${json["type"]}")
        }

        private fun tile(array: JsonArray) = AgilityTile(array[0].jsonPrimitive.int, array[1].jsonPrimitive.int, array[2].jsonPrimitive.int)

        private fun JsonObject.int(name: String) = getValue(name).jsonPrimitive.int
    }
}

/**
 * Agility obstacles: the option on an obstacle's loc walks the player to where it starts, checks the level, then plays
 * its moves while the player is delayed (clicks do nothing until it ends, see [osrsps.game.script.ScriptRunner]) and
 * gives the XP when they are across. One that can fail rolls its success pair against the current Agility level
 * first; a failure plays the fail moves instead (a fall) and deals a hit of its damage, with no XP.
 *
 * Sources: the OSRS Wiki's Agility page (read 2026-11-02) for XP coming on completing an obstacle, nothing for a
 * failure, and some obstacles failing with damage while others can't; each course's page gives the levels, XP and
 * damage, which agility.json holds with the courses. Inferred: the player walks to the obstacle's start by themselves
 * once they click it and can't be turned back on the way, as on live; the level is checked on arrival. Guessed: the
 * level message is a game message, not a box; the fail chance (the Wiki gives none, so each pair is guessed in the data
 * file); the hit coming after the fail moves; and when the real tile moves on a slide (see [slide]).
 */
class Agility(private val world: World, val data: AgilityData) {
    /** The clock's minute now, which the marks' timer counts in; tests move it. */
    var nowMinutes: () -> Long = { System.currentTimeMillis() / 60_000 }

    /**
     * What decides a rigged obstacle's crossing, by its key: true for across, false for a failure. Content that owns
     * the obstacle sets it; a rigged obstacle with none set always holds.
     */
    val rigs = HashMap<String, (Player, ZoneLoc) -> Boolean>()

    /** Called when a player's lap of a course counts, after its XP and message: the Wilderness course's dispenser hooks in. */
    var onLap: (osrsps.game.Player, AgilityCourse) -> Unit = { _, _ -> }

    fun register() {
        for ((locId, obstacles) in data.byLoc) {
            world.handlers.onLoc(locId, option(locId, obstacles.first().option)) { op -> cross(op, obstacles) }
            if (obstacles.none { it.fromStart }) continue
            world.useLocFrom(locId) { player, loc ->
                val obstacle = obstacleAt(obstacles, loc)?.takeIf { it.fromStart } ?: return@useLocFrom emptyList()
                routesFor(obstacle, loc, player.level).map { Tile(it.from.x, it.from.z) }
            }
        }
    }

    /** The loc's option that starts with [name] (Climb, Walk-on, Jump), 1 to 5; 1 when the cache doesn't say (tests). */
    private fun option(locId: Int, name: String): Int {
        val ops = world.locs.types[locId]?.ops ?: return 1
        val index = ops.indexOfFirst { it != null && it.startsWith(name, ignoreCase = true) }
        return if (index >= 0) index + 1 else 1
    }

    private suspend fun ScriptContext.cross(op: Op, obstacles: List<Obstacle>) {
        val loc = op.loc ?: return
        val obstacle = obstacleAt(obstacles, loc) ?: return
        arriveDelay()
        val route = routeFor(obstacle, loc) ?: return
        val level = route.level ?: obstacle.level
        if (player.skills.currentLevel(Skill.AGILITY) < level) {
            player.message(world.textFor(player)[obstacle.levelLine, "level" to level])
            return
        }
        // Frozen or bound past its grace, no use of it even from its start (Codex review on #1012).
        if (obstacle.frozenGraceTicks >= 0 && maxOf(player.freezeTicks, player.rootedTicks) > obstacle.frozenGraceTicks) {
            player.message(world.textFor(player)[osrsps.game.combat.PvpLines.MAGICAL_FORCE])
            return
        }
        // Frozen or bound, no walk to the obstacle's start: the walk there is a forced one, which a freeze doesn't stop
        // (exploit review round 35, R35A-6). From its start tile it goes ahead, as the Wiki's Freeze page has forced
        // movement through an adjacent object (a ladder, a cave entrance) unaffected.
        if ((player.freezeTicks > 0 || player.rootedTicks > 0) && (player.x != route.from.x || player.z != route.from.z)) {
            player.message(world.textFor(player)[osrsps.game.combat.PvpLines.MAGICAL_FORCE])
            return
        }
        if (!walkTo(route.from)) return
        // Again once there: a freeze landing in the movement phase of the walk's last step (PvP hits land just before
        // movement) finds the walk already done, so the check in it never sees it (Codex review on #1072).
        if (obstacle.frozenGraceTicks >= 0 && maxOf(player.freezeTicks, player.rootedTicks) > obstacle.frozenGraceTicks) {
            player.message(world.textFor(player)[osrsps.game.combat.PvpLines.MAGICAL_FORCE])
            return
        }
        val success = when {
            obstacle.rigged -> rigs[obstacle.key]?.invoke(player, loc) ?: true
            player.hitpoints <= obstacle.safeAtHp -> true
            else -> obstacle.success?.let { (low, high) ->
                SuccessRoll.roll(world.random, low, high, player.skills.currentLevel(Skill.AGILITY))
            } ?: true
        }
        obstacle.startLine?.let { player.message(world.textFor(player)[it]) }
        // A teleport partway (::tele, say) ends the obstacle there: the rest isn't played from the new tile, nor
        // the player pulled back to its end.
        val moves = if (success) route.moves else route.fail
        for ((i, move) in moves.withIndex()) {
            // Only an animation that ends the crossing waits for the walk's last step (nothing after it to overtake
            // it): one followed by another animation or a teleport, as a fall's, plays at once (Codex review on #1032).
            val settle = i > 0 && moves[i - 1] is AgilityMove.Walk && moves.drop(i + 1).all { it is AgilityMove.Xp }
            if (!play(move, settle)) return
        }
        if (success) obstacle.successLine?.let { player.message(world.textFor(player)[it]) }
        world.diaries.obstacle(player, obstacle.key, success)
        if (success) {
            // Most shortcuts give no XP, and no XP drop either.
            if (obstacle.xpTenths > 0) player.skills.addTenths(Skill.AGILITY, obstacle.xpTenths)
            crossed(obstacle)
        } else {
            if (obstacle.failXpTenths > 0) player.skills.addTenths(Skill.AGILITY, obstacle.failXpTenths)
            if (obstacle.failDouses) LightSources.extinguish(player)
            obstacle.failLine?.let { player.message(world.textFor(player)[it]) }
            if (obstacle.failHpPercent > 0) {
                world.meleeCombat.statusHit(player, player.skills.currentLevel(Skill.HITPOINTS) * obstacle.failHpPercent / 100 + 1, HitsplatType.DAMAGE_ME, HitsplatType.DAMAGE_OTHER)
                return
            }
            if (obstacle.damage.isEmpty()) return
            val hitpoints = player.skills.currentLevel(Skill.HITPOINTS)
            repeat(obstacle.damageHits) {
                var damage = world.random.between(obstacle.damage.first, obstacle.damage.last) + hitpoints * obstacle.damageHpPercent / 100
                // A safe obstacle can't kill, even when the player lost hitpoints (to poison, say) during the crossing.
                if (obstacle.safeAtHp > 0) damage = minOf(damage, player.hitpoints - 1)
                if (damage <= 0) return
                val x = player.x
                val z = player.z
                world.meleeCombat.statusHit(player, damage, HitsplatType.DAMAGE_ME, HitsplatType.DAMAGE_OTHER)
                // Dead, or a ring of life took them away: no more hits.
                if (player.dead || player.x != x || player.z != z) return
            }
        }
    }

    /**
     * Marks [obstacle] crossed on its course's lap. The first obstacle starts a new lap; the last one ends it, and with
     * every obstacle crossed since the start the lap counts: the lap count goes up and is shown, and the lap XP comes.
     * Inferred: a lap needs every obstacle in it, as the Gnome Stronghold's lap bonus does (OSRS Wiki); on a rooftop
     * there is no other way round. Guessed: the progress is kept across a logout.
     */
    private fun ScriptContext.crossed(obstacle: Obstacle) {
        val (course, index) = data.courseOf[obstacle] ?: return
        val progress = if (index == 0) 1 else player.charges[course.progressCounter] or (1 shl index)
        if (index < course.obstacles.lastIndex) {
            player.charges[course.progressCounter] = progress
            return
        }
        player.charges[course.progressCounter] = 0
        if (progress != (1 shl course.obstacles.size) - 1) return
        val laps = (player.charges[course.lapsCounter].toLong() + 1).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        player.charges[course.lapsCounter] = laps
        if (course.lapXpTenths > 0) player.skills.addTenths(Skill.AGILITY, course.lapXpTenths)
        player.message(world.textFor(player)[course.lapLine, "count" to laps])
        world.diaries.lap(player, course.lapLine)
        onLap(player, course)
        rollMark(course)
    }

    /**
     * A lap done: a chance at a mark of grace, by the OSRS Wiki's Mark of Grace page (read 2026-11-02). Once three
     * minutes of the clock have gone since the player's last mark (counted in whole minutes, from the minute it came, and
     * kept across a logout), each lap has the course's chance, 2/6 on most courses, cut to a fifth when their unboosted
     * Agility is 20 or more over the course's level. A mark lands on one of the course's spots, for this player alone,
     * and goes after ten minutes; one landing on a mark already there stacks and the stack's ten minutes start again.
     *
     * Inferred: the spot is picked at random, as the Wiki gives the spots but no order; a failed roll leaves the timer
     * alone, as the Wiki times it from the last mark. Not built: the Wiki's marks staying on the ground with their
     * timer paused while the player is logged out (ours keep counting down), and the Achievement Diary rerolls.
     */
    internal fun ScriptContext.rollMark(course: AgilityCourse) {
        if (course.markSpots.isEmpty()) return
        val now = nowMinutes()
        if (!markDue(player.charges[MARK_MINUTE], now)) return
        val (numerator, denominator) = markOdds(course, player.skills.baseLevel(Skill.AGILITY))
        if (!world.random.chance(numerator, denominator)) return
        val spot = world.random.pick(course.markSpots)
        val mark = world.objTypes[MARK_OF_GRACE] ?: ObjType(MARK_OF_GRACE, "Mark of grace", stackable = true)
        val obj = world.groundObjs.addPrivate(
            mark, 1, spot.x, spot.z, spot.level, player.saveKey,
            privateTicks = MARK_TICKS, despawnTicks = MARK_TICKS, neverPublic = true,
        )
        obj.ticksUntilDespawn = MARK_TICKS
        // The Rooftop Agility page of the collection log. Inferred: logged as the mark lands, as a drop is.
        world.collectionLog.add(player, MARK_OF_GRACE, 1)
        player.charges[MARK_MINUTE] = now.coerceIn(1, Int.MAX_VALUE.toLong()).toInt()
    }

    /** The obstacle [loc] is: the only one of its type, or the one standing on its tile. */
    private fun obstacleAt(obstacles: List<Obstacle>, loc: ZoneLoc): Obstacle? =
        obstacles.singleOrNull()?.takeIf { it.at == null } ?: obstacles.firstOrNull { it.stands(AgilityTile(loc.x, loc.z, loc.level)) }

    /**
     * The way across from where the player is: of the routes on their level, those that name the loc clicked (one net or
     * pipe of several), or if none does those that name no loc, then the one starting nearest the player (a fence's
     * side).
     */
    private fun ScriptContext.routeFor(obstacle: Obstacle, loc: ZoneLoc): AgilityRoute? =
        routesFor(obstacle, loc, player.level).minByOrNull { distance(it.from) }

    /** The routes across [obstacle] from [level] for the [loc] clicked; see [routeFor]. */
    private fun routesFor(obstacle: Obstacle, loc: ZoneLoc, level: Int): List<AgilityRoute> {
        val here = obstacle.routes.filter { it.from.level == level }
        val clicked = AgilityTile(loc.x, loc.z, loc.level)
        val named = here.filter { clicked in it.at }
        return named.ifEmpty { here.filter { it.at.isEmpty() } }
    }

    private fun ScriptContext.distance(tile: AgilityTile) = maxOf(abs(tile.x - player.x), abs(tile.z - player.z))

    /**
     * Walks the player to [tile] along the route finder's path, delayed so a click can't turn them back. False, and
     * they stay put, when there is no way there; false where they are when a freeze or bind stops the walk.
     */
    private suspend fun ScriptContext.walkTo(tile: AgilityTile): Boolean {
        if (player.x == tile.x && player.z == tile.z) return true
        val route = world.findRoute(player, tile.x, tile.z)
        if (route.alternative || route.destination != Tile(tile.x, tile.z)) return false
        val steps = steps(Tile(player.x, player.z), route.waypoints)
        player.waypoints.clear()
        player.forcedSteps.clear()
        player.forcedSteps.addAll(steps)
        while (player.forcedSteps.isNotEmpty()) {
            // A freeze or bind landing on the way stops it there, short of the obstacle (exploit review R68A-3).
            if (player.freezeTicks > 0 || player.rootedTicks > 0) {
                player.forcedSteps.clear()
                player.message(world.textFor(player)[osrsps.game.combat.PvpLines.MAGICAL_FORCE])
                return false
            }
            delay(1)
        }
        return true
    }

    /**
     * Hands [steps] to the movement phase and waits until they are walked. A loop rather than a count of ticks: a script
     * started in the movement phase (an obstacle clicked from beside it) sets them after that tick's step.
     */
    private suspend fun ScriptContext.forcedWalk(steps: List<Tile>) {
        player.waypoints.clear()
        player.forcedSteps.clear()
        player.forcedSteps.addAll(steps)
        while (player.forcedSteps.isNotEmpty()) delay(1)
    }

    /** Plays [move]; false when something else teleported the player meanwhile. */
    private suspend fun ScriptContext.play(move: AgilityMove, settle: Boolean = false): Boolean {
        val start = Triple(player.x, player.z, player.level)
        when (move) {
            is AgilityMove.Anim -> {
                // Straight after a walk the client is still drawing its last step, and a sequence with no movement
                // precedence holds the player still until it ends (the hand holds' climb-off, 1121, has a last frame
                // of 20000 cycles): drawn a tile short on 217, 27 Nov. When it ends the crossing ([settle]), its start
                // waits until the step is drawn.
                player.anim(move.anim, if (settle && move.anim >= 0) WALK_END_DELAY else 0)
                if (move.ticks > 0) delay(move.ticks)
                return here() == start
            }
            is AgilityMove.Teleport -> world.teleport(player, move.to.x, move.to.z, move.to.level)
            is AgilityMove.Walk -> {
                val end = steps(Tile(start.first, start.second), move.path).lastOrNull() ?: return true
                walk(move)
                return here() == Triple(end.x, end.z, start.third)
            }
            is AgilityMove.Slide -> {
                slide(move, start)
                return here() == Triple(move.to.x, move.to.z, move.to.level)
            }
            is AgilityMove.Xp -> player.skills.addTenths(Skill.AGILITY, move.tenths)
        }
        return true
    }

    private fun ScriptContext.here() = Triple(player.x, player.z, player.level)

    private suspend fun ScriptContext.walk(move: AgilityMove.Walk) {
        // The move before may have started a sequence the client holds the player still for until it ends (the
        // hand holds' grab, 1117, has a last frame of 20000 cycles and no movement precedence), so the steps would
        // never show: it's stopped, and the stance below animates the walk.
        player.anim(-1)
        player.stanceOverride = Stance(move.anim, move.anim, move.anim, move.anim, move.anim, move.anim, move.anim)
        try {
            val steps = steps(Tile(player.x, player.z), move.path)
            if (move.ticks <= steps.size) forcedWalk(steps) else pacedWalk(steps, move.ticks)
        } finally {
            // The stance goes back even if the walk is cut short (a logout).
            player.stanceOverride = null
        }
    }

    /**
     * Walks [steps] spread evenly over [ticks] ticks, for an obstacle slower than a tile a tick (the Brimhaven arena's
     * monkey bars: 7 tiles in 13): each step is handed over once the walk's share of the ticks so far is due. A player
     * no longer on the last step's tile (a teleport mid-walk) is walked no further, or each step left would drag them a
     * tile through walls toward the obstacle (exploit review R65A-4).
     */
    private suspend fun ScriptContext.pacedWalk(steps: List<Tile>, ticks: Int) {
        val start = world.tick
        var at = Tile(player.x, player.z)
        val level = player.level
        for ((i, step) in steps.withIndex()) {
            val due = start + ticks.toLong() * i / steps.size
            while (world.tick < due) delay(1)
            if (player.x != at.x || player.z != at.z || player.level != level) return
            forcedWalk(listOf(step))
            at = step
        }
        while (world.tick < start + ticks) delay(1)
    }

    /**
     * The client's exact move from where the player stands to [move]'s tile. Guessed: the player's real tile changes
     * when the slide's ticks are up, so the client keeps showing them where the slide ends until then; RSProt notes the
     * client goes back to the real tile once the move is over.
     */
    private suspend fun ScriptContext.slide(move: AgilityMove.Slide, start: Triple<Int, Int, Int>) {
        val angle = angle(move.to.x - player.x, move.to.z - player.z)
        player.effects.exactMove(PlayerEffects.ExactMove(player.x, player.z, move.to.x, move.to.z, move.startCycles, move.endCycles, angle))
        player.anim(move.anim)
        delay(move.ticks)
        // A teleport during the slide (::tele, say) wins: the player isn't pulled back to the slide's end.
        if (here() == start) world.teleport(player, move.to.x, move.to.z, move.to.level)
    }

    companion object {
        /**
         * The tiles from [start] through each of [waypoints] in turn, one step at a time (straight or diagonal), not
         * counting [start].
         */
        /** The mark of grace (`grace`). */
        const val MARK_OF_GRACE = 11849

        /** Ten minutes of ticks, a mark's time on the ground. */
        const val MARK_TICKS = 1_000

        /** The minutes between marks, and the [osrsps.game.Charges] counter holding the minute of the last one. */
        const val MARK_TIMER_MINUTES = 3
        const val MARK_MINUTE = "agility_mark_minute"

        /**
         * The client cycles an animation straight after a walk waits: a step at walking speed takes 32 to draw, and a
         * few more cover a client a little behind. GUESSED.
         */
        const val WALK_END_DELAY = 40

        /** 20 levels over a course cut its chance of a mark to a fifth. */
        const val OVER_LEVEL = 20
        const val OVER_LEVEL_DIVISOR = 5

        /** A lap's chance of a mark on [course] for a player whose unboosted Agility is [baseLevel]. */
        fun markOdds(course: AgilityCourse, baseLevel: Int): Pair<Int, Int> {
            val (numerator, denominator) = course.markChance
            return if (baseLevel >= course.level + OVER_LEVEL) numerator to denominator * OVER_LEVEL_DIVISOR else numerator to denominator
        }

        /** Whether a mark last seen at [lastMinute] (0 for never) lets another come at [nowMinute]. */
        fun markDue(lastMinute: Int, nowMinute: Long): Boolean = lastMinute == 0 || nowMinute >= lastMinute + MARK_TIMER_MINUTES

        fun steps(start: Tile, waypoints: List<Tile>): List<Tile> {
            val steps = ArrayList<Tile>()
            var x = start.x
            var z = start.z
            for (waypoint in waypoints) {
                while (x != waypoint.x || z != waypoint.z) {
                    x += (waypoint.x - x).sign
                    z += (waypoint.z - z).sign
                    steps += Tile(x, z)
                }
            }
            return steps
        }

        /**
         * The client's angle for facing along [dx], [dz]: 0 south, 512 west, 1024 north, 1536 east, the diagonals between.
         * A slide that goes nowhere faces south.
         */
        fun angle(dx: Int, dz: Int): Int = when {
            dx == 0 && dz == 0 -> 0
            else -> {
                // atan2 with south as 0 and west as a quarter turn, in 2048ths of a turn.
                val turns = Math.atan2(-dx.toDouble(), -dz.toDouble()) / (2 * Math.PI)
                Math.floorMod(Math.round(turns * 2048).toInt(), 2048)
            }
        }
    }
}
