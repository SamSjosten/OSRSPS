package osrsps.game.skill.construction

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

private val logger = KotlinLogging.logger {}

/**
 * A room type, as the cache's `poh_room` table (dbtable 111, the 242 cache) has it: its [id] there (`room_type`, what
 * the add-room menu sends), the tile offset of its template from the template area's south-west corner
 * (`source_offset`), the Construction level and coins it takes to build, and which floors it may go on
 * (`floor_restriction`), and its button in the add-room menu. [key] names it in a save. The menu's own list (cs2 `poh_add_room_init`) offers every type but
 * the two halls with stairs, [listed] false, which come with floors (step CON5).
 *
 * The templates are 8 by 8 tile zones from x 1856, z 7040 (map squares 29 to 32, 110 and 111); each house style takes 8
 * zone columns of one level, basic wood zones 232 to 239 on level 0 (the 242 cache: every basic wood door hotspot,
 * `poh_hotspot_doorl_rimmington` 15313, is there). The table's offsets are basic wood's, and they match the rooms found
 * by their hotspots' names (`poh_crude_garden_1` in the garden, `poh_parlour_1` in the parlour, only `poh_grass` in the
 * yard).
 */
enum class RoomType(
    val key: String,
    val id: Int,
    val offsetX: Int,
    val offsetZ: Int,
    val level: Int,
    val cost: Int,
    val floors: RoomFloors = RoomFloors.ABOVE_GROUND,
    val listed: Boolean = true,
    /** Its button in the add-room menu (`button`), whose op the menu's script turns into [id]; -1 for none. */
    val button: Int = -1,
) {
    /** The empty land round a house: grass only, no hotspots. Not a room: nothing builds it, and it isn't in the table. */
    YARD("yard", -1, 8, 0, 1, 0, RoomFloors.GROUND, listed = false),
    PARLOUR("parlour", 1, 0, 56, 1, 1_000, button = 5),
    GARDEN("garden", 2, 0, 8, 1, 1_000, RoomFloors.GROUND, button = 7),
    KITCHEN("kitchen", 3, 16, 56, 5, 5_000, button = 9),
    DINING_ROOM("dining_room", 4, 32, 56, 10, 5_000, button = 11),
    BEDROOM("bedroom", 5, 48, 56, 20, 10_000, button = 13),
    GAMES_ROOM("games_room", 6, 40, 32, 30, 25_000, button = 15),
    SKILL_HALL("skill_hall", 7, 8, 48, 25, 15_000, button = 17),
    SKILL_HALL_STAIRS("skill_hall_stairs", 8, 24, 48, 25, 15_000, listed = false, button = 17),
    QUEST_HALL("quest_hall", 9, 40, 48, 35, 25_000, button = 19),
    QUEST_HALL_STAIRS("quest_hall_stairs", 10, 56, 48, 35, 25_000, listed = false, button = 19),
    CHAPEL("chapel", 11, 16, 40, 45, 50_000, button = 21),
    WORKSHOP("workshop", 12, 0, 40, 15, 10_000, button = 23),
    STUDY("study", 13, 32, 40, 40, 50_000, button = 25),
    PORTAL_CHAMBER("portal_chamber", 14, 8, 32, 50, 100_000, button = 27),
    THRONE_ROOM("throne_room", 15, 48, 40, 60, 150_000, RoomFloors.GROUND, button = 30),
    OUBLIETTE("oubliette", 16, 48, 24, 65, 150_000, RoomFloors.DUNGEON, button = 32),
    DUNGEON_CORRIDOR("dungeon_corridor", 17, 32, 24, 70, 7_500, RoomFloors.DUNGEON, button = 34),
    DUNGEON_JUNCTION("dungeon_junction", 18, 0, 24, 70, 7_500, RoomFloors.DUNGEON, button = 38),
    DUNGEON_STAIRS("dungeon_stairs", 19, 16, 24, 70, 7_500, RoomFloors.DUNGEON, button = 43),
    TREASURE_ROOM("treasure_room", 20, 56, 32, 75, 250_000, RoomFloors.DUNGEON, button = 46),
    FORMAL_GARDEN("formal_garden", 21, 16, 8, 55, 75_000, RoomFloors.GROUND, button = 48),
    COMBAT_ROOM("combat_room", 22, 24, 32, 32, 25_000, button = 50),
    COSTUME_ROOM("costume_room", 23, 48, 8, 42, 50_000, button = 52),
    MENAGERIE_INDOORS("menagerie_indoors", 24, 56, 16, 37, 30_000, button = 54),
    MENAGERIE_OUTDOORS("menagerie_outdoors", 25, 56, 0, 37, 30_000, RoomFloors.GROUND, button = 57),
    SUPERIOR_GARDEN("superior_garden", 26, 40, 0, 65, 75_000, RoomFloors.GROUND, button = 60),
    ACHIEVEMENT_GALLERY("achievement_gallery", 27, 8, 64, 80, 200_000, button = 62),
    PORTAL_NEXUS("portal_nexus", 28, 24, 64, 72, 200_000, button = 28),
    LEAGUE_HALL("league_hall", 29, 40, 64, 27, 15_000, button = 63),
    ;

    /** The template zone's south-west tile, in basic wood. */
    val templateX: Int get() = TEMPLATE_X + offsetX
    val templateZ: Int get() = TEMPLATE_Z + offsetZ

    /**
     * Whether it is out of doors (the table's `has_roof` 0: the three gardens and the outdoor menagerie), so its door
     * hotspots go to nothing out of building mode, as it has no walls.
     */
    val outdoors: Boolean get() = this == GARDEN || this == FORMAL_GARDEN || this == SUPERIOR_GARDEN || this == MENAGERIE_OUTDOORS

    /**
     * The type this room is upstairs (step CON5): a hall's is the hall at the top of a staircase (its stair space the
     * staircase's top, `poh_hall1_1_stairs_top`), every other room's itself.
     */
    val upstairs: RoomType get() = when (this) {
        SKILL_HALL -> SKILL_HALL_STAIRS
        QUEST_HALL -> QUEST_HALL_STAIRS
        else -> this
    }

    /** The type whose hotspots and furniture it has: a hall at the top of a staircase has its hall's (the `poh_room` rows list the same places). */
    val base: RoomType get() = when (this) {
        SKILL_HALL_STAIRS -> SKILL_HALL
        QUEST_HALL_STAIRS -> QUEST_HALL
        // The two menageries are one room with the same spaces, built indoors or out (the Menagerie page).
        MENAGERIE_INDOORS -> MENAGERIE_OUTDOORS
        else -> this
    }

    /** Whether it may be on [floor]: the ground floor's types never upstairs, a hall's top only upstairs, dungeon rooms only below. */
    fun goesOn(floor: Int): Boolean = when {
        floors == RoomFloors.DUNGEON -> floor == House.DUNGEON
        floor == House.DUNGEON -> false
        this == SKILL_HALL_STAIRS || this == QUEST_HALL_STAIRS -> floor == House.UPPER
        floor == House.UPPER -> floors == RoomFloors.ABOVE_GROUND && this != SKILL_HALL && this != QUEST_HALL
        // No floor above the upper one (exploit review round 62, A-4).
        else -> floor == House.GROUND
    }

    companion object {
        /** The template area's south-west tile. */
        const val TEMPLATE_X = 1856
        const val TEMPLATE_Z = 7040

        fun byKey(key: String): RoomType? = entries.firstOrNull { it.key == key }

        fun byId(id: Int): RoomType? = entries.firstOrNull { it.id == id && it != YARD }
    }
}

/** The floors a room type may go on: the table's `floor_restriction`, none (any floor above ground), 1 or 2. */
enum class RoomFloors {
    ABOVE_GROUND,
    DUNGEON,
    GROUND,
}

/**
 * One room of a house: its type, its cell [x], [z] in the house's grid of rooms and its [floor] ([House.GROUND] for
 * the ground floor), turned [rotation] quarters clockwise,
 * and what is built on its hotspots: by hotspot loc type, the loc type built there.
 */
class HouseRoom(
    val type: RoomType,
    val x: Int,
    val z: Int,
    val floor: Int = House.GROUND,
    val rotation: Int = 0,
    val built: MutableMap<Int, Int> = HashMap(),
) {
    init {
        require(x in 0 until House.GRID && z in 0 until House.GRID) { "Room cell $x, $z is outside the house's grid" }
        require(floor in 0 until House.FLOORS) { "Room floor $floor is out of range" }
        require(rotation in 0..3) { "Room rotation $rotation is out of range" }
    }

    fun copy(): HouseRoom = HouseRoom(type, x, z, floor, rotation, HashMap(built))
}

/**
 * A player's house, once they have bought one from an estate agent: where its portal is and its rooms. Null on a
 * player who hasn't bought one. Saved.
 */
class HouseState(
    val location: HouseLocation = HouseLocation.RIMMINGTON,
    val rooms: MutableList<HouseRoom> = ArrayList(),
    /** The coins the owner has put in a games room's prize chest for its games' winners ([PrizeChest]). */
    var prizeCoins: Int = 0,
    /** The games room whose chest holds [prizeCoins], while it holds any: one chest holds them, never shared (Codex review on #1090). */
    var prizeRoom: Houses.Cell? = null,
    /** The servant hired from the Servants' Guild, or null for none ([Servants]). */
    var servant: Servants.Servant? = null,
    /** The servant's paid trips since their fee was last paid, up to [ServantJobs.USES] ([ServantJobs]). */
    var servantUses: Int = 0,
    /** The coins in the servant's money bag, shared by every bag in the house ([ServantJobs]). */
    var moneyBag: Int = 0,
    /**
     * What the servant carries for the owner: fetched or un-noted on a trip, or back and not yet handed over or banked.
     * Saved, so nothing carried is lost to a restart or a full bank (Codex review on #1106).
     */
    val servantHeld: MutableList<osrsps.game.InvObj> = ArrayList(),
    /**
     * The coins in the treasure rooms' chests, which all share one treasure ([TreasureRoom]). Kept here, not among a
     * room's furniture, so no furniture scan reads an amount as a loc (Codex review on #1125).
     */
    var treasure: Int = 0,
    /** The bosses' jars put in the boss lair display, one of each kind, in the order put in ([AchievementGallery]). */
    val lairJars: MutableList<Int> = ArrayList(),
    /** The jar (one of [lairJars]) whose lair the display shows, 0 for none ([AchievementGallery]). */
    var lairShown: Int = 0,
    /** The cape hung on the cape hanger and its hood, if it needs one; empty for none ([AchievementGallery]). */
    val capeHanger: MutableList<Int> = ArrayList(),
    /** The place the mounted Xeric's talisman's first option goes to, 1 to 5, or 0 for none ([PortalNexus]). */
    var xericLeft: Int = 0,
    /** The place the mounted digsite pendant's first option goes to, 1 to 3, or 0 for none ([PortalNexus]). */
    var digsiteLeft: Int = 0,
    /** Whether an ancient tablet has opened Xeric's Honour on the owner's mounted talisman ([PortalNexus]). */
    var xericHonour: Boolean = false,
    /** The teleports added to the portal nexus, by spell obj, in slot order ([PortalNexus]). */
    val nexusTeleports: MutableList<Int> = ArrayList(),
    /** The teleport (one of [nexusTeleports]) the nexus's Teleport option goes to, 0 for the first ([PortalNexus]). */
    var nexusLeft: Int = 0,
) {
    fun room(x: Int, z: Int, floor: Int = House.GROUND): HouseRoom? = rooms.firstOrNull { it.x == x && it.z == z && it.floor == floor }

    /**
     * Empties every store the house holds items or coins in, keeping its rooms and settings: a scenario starts with
     * this, as its snapshot holds a copy of the house and anything taken out during it would come back full on its
     * reset (exploit reviews R73B-2 and R75A-1). A new store field must be emptied here; HouseStateTest fails on a
     * field it doesn't know as a store or as kept. Furniture that gives an item back when removed is a store too, though
     * it lives in [rooms]: its refund must give nothing in a scenario, as [PortalNexus.removed] does (R76A-1).
     */
    fun emptyStores() {
        moneyBag = 0
        prizeCoins = 0
        prizeRoom = null
        servantHeld.clear()
        treasure = 0
        lairJars.clear()
        lairShown = 0
        capeHanger.clear()
    }

    fun copy(): HouseState = HouseState(location, rooms.mapTo(ArrayList()) { it.copy() }, prizeCoins, prizeRoom, servant, servantUses, moneyBag, ArrayList(servantHeld), treasure, ArrayList(lairJars), lairShown, ArrayList(capeHanger), xericLeft, digsiteLeft, xericHonour, ArrayList(nexusTeleports), nexusLeft)

    companion object {
        /**
         * The house an estate agent sells: a garden with its exit portal and a parlour (the Wiki's Construction page:
         * "The house starts off with only a parlour and garden"). GUESSED: where they are in the grid, the garden in
         * the middle of the 3 by 3 a level 1 builder has and the parlour north of it, its south door on the garden;
         * the house viewer on live would show it.
         */
        fun starter(): HouseState = HouseState(
            HouseLocation.RIMMINGTON,
            arrayListOf(
                HouseRoom(RoomType.GARDEN, House.STARTER_X, House.STARTER_Z, built = hashMapOf(House.CENTREPIECE_SPACE to House.EXIT_PORTAL)),
                HouseRoom(RoomType.PARLOUR, House.STARTER_X, House.STARTER_Z + 1),
            ),
        )
    }
}

/**
 * Where a house's portal is, with the value `poh_house_location` (varbit 2187) holds for it: 0 is no house (cs2 proc
 * 3809 refuses a player who owns no house at 0). GUESSED: Rimmington's 1, as it is first in the estate agent's list.
 */
enum class HouseLocation(val key: String, val varbitValue: Int, val portal: Int) {
    RIMMINGTON("rimmington", 1, House.RIMMINGTON_PORTAL),
    ;

    companion object {
        fun byKey(key: String): HouseLocation? = entries.firstOrNull { it.key == key }
    }
}

/** A house in a save. */
object HouseSaves {
    /** The formal garden's centrepiece space (`poh_posh_garden_1`). */
    const val FORMAL_CENTREPIECE = 15368

    fun toJson(house: HouseState): JsonObject = buildJsonObject {
        put("location", house.location.key)
        val prizeRoom = house.prizeRoom
        // Coins whose room was lost still save, so they are never dropped (exploit review R71C-2).
        if (house.prizeCoins > 0) {
            put("prizeCoins", house.prizeCoins)
            if (prizeRoom != null) putJsonObject("prizeRoom") {
                put("x", prizeRoom.x)
                put("z", prizeRoom.z)
                put("floor", prizeRoom.floor)
            }
        }
        house.servant?.let { put("servant", it.key) }
        if (house.servantUses > 0) put("servantUses", house.servantUses)
        if (house.moneyBag > 0) put("moneyBag", house.moneyBag)
        if (house.treasure > 0) put("treasure", house.treasure)
        if (house.lairJars.isNotEmpty()) putJsonArray("lairJars") { for (jar in house.lairJars) add(jar) }
        if (house.lairShown != 0) put("lairShown", house.lairShown)
        if (house.capeHanger.isNotEmpty()) putJsonArray("capeHanger") { for (obj in house.capeHanger) add(obj) }
        if (house.xericLeft != 0) put("xericLeft", house.xericLeft)
        if (house.digsiteLeft != 0) put("digsiteLeft", house.digsiteLeft)
        if (house.xericHonour) put("xericHonour", true)
        if (house.nexusTeleports.isNotEmpty()) putJsonArray("nexusTeleports") { for (obj in house.nexusTeleports) add(obj) }
        if (house.nexusLeft != 0) put("nexusLeft", house.nexusLeft)
        if (house.servantHeld.isNotEmpty()) {
            putJsonArray("servantHeld") {
                for (obj in house.servantHeld) addJsonObject {
                    put("id", obj.id)
                    put("count", obj.count)
                }
            }
        }
        putJsonArray("rooms") {
            for (room in house.rooms) {
                addJsonObject {
                    put("type", room.type.key)
                    put("x", room.x)
                    put("z", room.z)
                    if (room.floor != House.GROUND) put("floor", room.floor)
                    if (room.rotation != 0) put("rotation", room.rotation)
                    if (room.built.isNotEmpty()) putJsonObject("built") {
                        for ((hotspot, loc) in room.built.toSortedMap()) put(hotspot.toString(), loc)
                    }
                }
            }
        }
    }

    /**
     * Throws [IllegalArgumentException] for a house no server would have saved: an unknown room, two rooms in a cell, no
     * rooms, a room on a floor its type can't go on, a room upstairs with none below it,
     * something built that this server doesn't build on that hotspot, or no exit portal (exploit review R43B-1). Each step that builds something new adds it to [builds].
     */
    fun fromJson(json: JsonObject): HouseState {
        val locationKey = json["location"]?.jsonPrimitive?.content ?: throw IllegalArgumentException("House has no location")
        val location = HouseLocation.byKey(locationKey) ?: throw IllegalArgumentException("Unknown house location $locationKey")
        val rooms = ArrayList<HouseRoom>()
        for (element in json["rooms"]?.jsonArray.orEmpty()) {
            val entry = element.jsonObject
            val typeKey = entry["type"]?.jsonPrimitive?.content ?: throw IllegalArgumentException("House room has no type")
            val type = RoomType.byKey(typeKey)?.takeIf { it != RoomType.YARD } ?: throw IllegalArgumentException("Unknown room type $typeKey")
            val built = HashMap<Int, Int>()
            for ((hotspot, loc) in entry["built"]?.jsonObject.orEmpty()) {
                built[hotspot.toIntOrNull() ?: throw IllegalArgumentException("Bad hotspot $hotspot")] = loc.jsonPrimitive.int
            }
            val room = HouseRoom(
                type, entry.int("x"), entry.int("z"), entry["floor"]?.jsonPrimitive?.int ?: House.GROUND,
                entry["rotation"]?.jsonPrimitive?.int ?: 0, built,
            )
            require(rooms.none { it.x == room.x && it.z == room.z && it.floor == room.floor }) { "Two rooms in cell ${room.x}, ${room.z}" }
            // Upstairs since step CON5, the dungeon since CON10e.
            require(type.goesOn(room.floor)) { "A ${type.key} on floor ${room.floor}" }
            // A piece this server doesn't build there is dropped, not the whole house (R52B-1): a table changed since the
            // save mustn't lock its owner out. The exit portal is checked below either way.
            built.entries.removeIf { (hotspot, loc) ->
                (!builds(type, hotspot, loc)).also { if (it) logger.warn { "Dropped $loc built on $hotspot in a ${type.key}" } }
            }
            rooms += room
        }
        require(rooms.isNotEmpty()) { "A house with no rooms" }
        require(rooms.all { it.floor != House.UPPER || rooms.any { below -> below.floor == House.GROUND && below.x == it.x && below.z == it.z } }) {
            "A room upstairs with nothing below it"
        }
        require(rooms.size <= House.MAX_ROOMS) { "A house of ${rooms.size} rooms" }
        val portals = rooms.sumOf { room -> room.built.values.count { it == House.EXIT_PORTAL } }
        require(portals >= 1) { "A house with no exit portal" }
        // Never more than the biggest chest holds (GUESSED cap; the chest's own limit is checked as coins go in).
        val prizeCoins = json["prizeCoins"]?.jsonPrimitive?.int ?: 0
        require(prizeCoins in 0..PrizeChest.LIMITS.values.max()) { "A prize chest holding $prizeCoins coins" }
        // Prize coins whose room is missing keep their coins with no room, which any prize chest of the house then holds,
        // rather than failing the whole load ([PrizeChest]; exploit review R71C-2).
        val prizeRoom = json["prizeRoom"]?.jsonObject?.let { Houses.Cell(it.int("x"), it.int("z"), it.int("floor")) }
            ?.takeIf { cell -> rooms.any { Houses.Cell(it.x, it.z, it.floor) == cell } }
        if (prizeCoins > 0 && prizeRoom == null) logger.warn { "Prize coins ($prizeCoins) with no room to hold them: any prize chest holds them" }
        val servant = json["servant"]?.jsonPrimitive?.content?.let { key -> requireNotNull(Servants.Servant.byKey(key)) { "A servant $key" } }
        val servantUses = json["servantUses"]?.jsonPrimitive?.int ?: 0
        require(servantUses in 0..ServantJobs.USES) { "A servant with $servantUses trips unpaid" }
        val moneyBag = json["moneyBag"]?.jsonPrimitive?.int ?: 0
        require(moneyBag in 0..ServantJobs.BAG_LIMIT && moneyBag % ServantJobs.BAG_STEP == 0) { "A money bag holding $moneyBag coins" }
        val treasure = json["treasure"]?.jsonPrimitive?.int ?: 0
        require(treasure in 0..TreasureRoom.MAX) { "A treasure of $treasure coins" }
        // What the servant carries is kept whoever the servant is (or none, after a firing with a full bank); a bad
        // entry is dropped, not the house.
        val servantHeld = ArrayList<osrsps.game.InvObj>()
        for (element in json["servantHeld"]?.jsonArray.orEmpty()) {
            val entry = element.jsonObject
            val id = entry["id"]?.jsonPrimitive?.int ?: -1
            val count = entry["count"]?.jsonPrimitive?.int ?: 0
            if (id >= 0 && count > 0) servantHeld += osrsps.game.InvObj(id, count) else logger.warn { "Dropped a servant's held $count x $id" }
        }
        // Jars: a boss's jar, once each; one this server doesn't know is dropped, not the house (logged).
        val lairJars = ArrayList<Int>()
        for (element in json["lairJars"]?.jsonArray.orEmpty()) {
            val jar = element.jsonPrimitive.intOrNull
            if (jar != null && jar in AchievementGallery.LAIRS && jar !in lairJars) lairJars += jar else logger.warn { "Dropped a boss lair jar $element" }
        }
        val lairShown = json["lairShown"]?.jsonPrimitive?.int?.takeIf { it in lairJars } ?: 0
        // The nexus's teleports: each a portal's place (the server's teleports), once, at most the crystalline nexus's 41;
        // anything else is dropped, not the house (logged).
        val nexusTeleports = ArrayList<Int>()
        for (element in json["nexusTeleports"]?.jsonArray.orEmpty()) {
            val spell = element.jsonPrimitive.intOrNull
            if (spell != null && spell in PortalDestinations.LOCS && spell !in nexusTeleports && nexusTeleports.size < PortalNexus.NEXUSES.values.max()) nexusTeleports += spell
            else logger.warn { "Dropped a portal nexus teleport $element" }
        }
        val nexusLeft = json["nexusLeft"]?.jsonPrimitive?.intOrNull?.takeIf { it in nexusTeleports } ?: 0
        return HouseState(
            location, rooms, prizeCoins, if (prizeCoins > 0) prizeRoom else null, servant, if (servant == null) 0 else servantUses, moneyBag, servantHeld, treasure,
            lairJars, lairShown, capeHanger(json),
            // A first option out of range is dropped, not the house.
            (json["xericLeft"]?.jsonPrimitive?.intOrNull ?: 0).takeIf { it in PortalNexus.XERIC_SHOWN.indices } ?: 0,
            (json["digsiteLeft"]?.jsonPrimitive?.intOrNull ?: 0).takeIf { it in PortalNexus.DIGSITE_SHOWN.indices } ?: 0,
            json["xericHonour"]?.jsonPrimitive?.booleanOrNull ?: false,
            nexusTeleports, nexusLeft,
        )
    }

    /**
     * The cape hanger's cape and hood from [json]: a cape that hangs, then its hood if it needs one. Anything else is
     * dropped, not the house (logged).
     */
    private fun capeHanger(json: JsonObject): MutableList<Int> {
        val saved = json["capeHanger"]?.jsonArray?.mapNotNull { it.jsonPrimitive.intOrNull } ?: return ArrayList()
        val cape = saved.firstOrNull()?.let { AchievementGallery.CAPES[it] }
        if (cape == null || saved.drop(1) != listOfNotNull(cape.hood)) {
            if (saved.isNotEmpty()) logger.warn { "Dropped a cape hanger's $saved" }
            return ArrayList()
        }
        return saved.toMutableList()
    }

    /** Whether this server builds [loc] on [hotspot] in a [type] room: the garden's exit portal, or CON3's furniture. */
    private fun builds(type: RoomType, hotspot: Int, loc: Int): Boolean {
        // The formal garden's centrepiece takes it too (step CON10a).
        if (loc == House.EXIT_PORTAL) return type == RoomType.GARDEN && hotspot == House.CENTREPIECE_SPACE || type == RoomType.FORMAL_GARDEN && hotspot == FORMAL_CENTREPIECE

        // A portal space's kept place, under the space's id negated (step CON7c).
        // A ground floor hall's staircase that goes down to the dungeon (step CON10e).
        if (hotspot == Stairs.DOWN) return (type == RoomType.SKILL_HALL || type == RoomType.QUEST_HALL) && loc == Stairs.DOWN_VALUE
        if (hotspot < 0) return type == RoomType.PORTAL_CHAMBER && PortalDestinations.remembers(-hotspot, loc)
        val spot = FurnitureBuilds.HOTSPOTS[hotspot] ?: return false
        if (!spot.isIn(type)) return false
        return FurnitureBuilds.buildsOn(hotspot, loc)
    }

    private fun JsonObject.int(key: String): Int = this[key]?.jsonPrimitive?.int ?: throw IllegalArgumentException("House room has no $key")
}
