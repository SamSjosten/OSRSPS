package osrsps.game.skill.construction

import io.github.oshai.kotlinlogging.KotlinLogging
import osrsps.game.Inventory
import osrsps.game.Player
import osrsps.game.World
import osrsps.game.content.arriveDelay
import osrsps.game.content.message
import osrsps.game.dialogue.Lines
import osrsps.game.zone.ZoneLoc

private val logger = KotlinLogging.logger {}

/** The treasure room's words (keys only; the words are in data/dialogue.txt). */
object TreasureRoomLines : Lines("construction_treasure_room", "Player-owned house treasure room") {
    val DEPOSITED = line("deposited", "Coins put in the treasure chest by its owner: {coins} in, {total} held (no source)", "coins", "total")
    val FULL = line("full", "Coins used on a treasure chest already at its limit (the Treasure room page gives the limits; no source for the words)", "limit")
    val TOO_SOON = line("too_soon", "Coins used on a treasure chest within five minutes of the last (the Treasure room page: owners wait five minutes between adding treasure; no source for the words)")
    val OWNER_ONLY = line("owner_only", "Coins used on a treasure chest by anyone but its owner (no source)")
    val ONLY_COINS = line("only_coins", "Something other than coins used on a treasure chest (no source)")
    val GUARDED = line("guarded", "Open on a treasure chest while the room's guardian lives (the Treasure room page: it opens once the guardian is killed; no source for the words)")
    val EMPTY = line("empty", "Search on an open treasure chest that holds nothing (no source)")
    val WON = line("won", "Search on an open treasure chest: its {coins} coins taken (the Treasure room page's change of 30 August 2023: the message says who won and how much; no source for the words)", "coins")
    val NO_SPACE = line("no_space", "Search on a treasure chest with no room for its coins (no source)")
    val NOT_EMPTY = line("not_empty", "Remove on the last treasure chest, or on a treasure room, while the treasure holds coins (no source)")
}

/**
 * Construction step CON10i: the treasure room, from the Wiki's Treasure room, Treasure space, Monster space, the
 * chests' and the guardians' pages (read 2026-11-29).
 *
 * - Its monster space takes a guardian: a demon, kalphite soldier, Tok-Xil, dagannoth, steel dragon or rune dragon
 *   (`poh_demon` and the rest, the locs and NPCs). Out of building mode each stands as its monster, as the dungeon's
 *   guards do ([Dungeon.GUARDS]), and fights in challenge mode; their numbers are in npc-combat.json.
 * - Its treasure space takes a chest: a wooden crate, oak, teak, mahogany or magic chest
 *   (`poh_treasure_woodencrate`, `_oak_chest` and the rest), holding up to 10,000, 20,000, 50,000, 75,000 or 100,000
 *   coins. The owner adds coins by using them on a closed chest, waiting five minutes between additions. Two chests
 *   "act as one; adding coins to one fills them both, and opening either one gives access to the full treasure".
 * - A chest opens once the room's guardian has been killed (into its `_open` form, Search), and Search takes the
 *   treasure.
 *
 * The coins are kept with the treasure room they went into, under its treasure space's id negated (as a portal space
 * keeps its place), so they are saved with the house; the treasure is every room's together, up to the best chest's
 * limit.
 *
 * GUESSED: the owner opens their own chest whatever the guardian; with no guardian built anyone may open it; a guardian
 * counts as killed while none of the room's stands alive (one killed stays dead until the house is built again, as the
 * dungeon's guards); the five minutes are counted by game ticks and forgotten at a restart; Search takes every coin,
 * or none if they don't fit; the chest shuts again after [OPEN_TICKS]; the last chest, and a treasure room, holding
 * coins can't be removed. Left out: the Tok-Xil's melee in reach, the dragons' and the rune dragon's other attacks
 * (see npc-combat.json). The messages have no source.
 */
class TreasureRoom(private val world: World, private val houses: Houses) {
    /** By owner, the tick they last added treasure. */
    private val lastAdded = HashMap<String, Long>()

    fun register() {
        for (chest in LIMITS.keys) {
            world.handlers.onLoc(chest, OPEN) { op -> arriveDelay(); open(player, op.loc ?: return@onLoc) }
            world.handlers.onObjOnLoc(chest) { op -> arriveDelay(); deposit(player, op.loc ?: return@onObjOnLoc, op.sub, op.obj) }
            world.handlers.onLoc(chest + 1, SEARCH) { op -> arriveDelay(); search(player, op.loc ?: return@onLoc) }
        }
    }

    /** The house [loc] is in and its owner's state, when the owner is online (their house is open only then). */
    private fun houseOf(loc: ZoneLoc): Pair<Houses.Open, HouseState>? {
        val house = houses.houseAt(loc.x, loc.z) ?: return null
        val state = world.playerBySaveKey(house.owner)?.house ?: return null
        return house to state
    }

    /** The treasure held, every treasure room's together. */
    fun held(state: HouseState): Int = state.rooms.filter { it.type == RoomType.TREASURE_ROOM }.sumOf { it.built[-TREASURE_SPACE] ?: 0 }

    /** The most the treasure holds: the best chest built in any treasure room. */
    private fun limit(state: HouseState): Int =
        state.rooms.filter { it.type == RoomType.TREASURE_ROOM }.mapNotNull { LIMITS[it.built[TREASURE_SPACE]] }.maxOrNull() ?: 0

    private fun deposit(player: Player, loc: ZoneLoc, slot: Int, obj: Int) {
        val (house, state) = houseOf(loc) ?: return
        if (house.owner != player.saveKey) return world.message(player, TreasureRoomLines.OWNER_ONLY)
        if (obj != COINS) return world.message(player, TreasureRoomLines.ONLY_COINS)
        val last = lastAdded[player.saveKey]
        if (last != null && world.tick - last < WAIT_TICKS) return world.message(player, TreasureRoomLines.TOO_SOON)
        val room = state.room((loc.x - house.instance.baseX) shr 3, (loc.z - house.instance.baseZ) shr 3, loc.level) ?: return
        if (room.type != RoomType.TREASURE_ROOM) return
        val limit = limit(state)
        val heldNow = held(state)
        val carried = player.inventory[slot]?.takeIf { it.id == COINS }?.count ?: return
        val coins = minOf(carried, limit - heldNow)
        if (coins <= 0) return world.message(player, TreasureRoomLines.FULL, "limit" to limit)
        player.inventory.remove(slot, coins)
        // Into the room already holding treasure, so it stays in one place; else this one.
        val keeper = state.rooms.firstOrNull { it.type == RoomType.TREASURE_ROOM && (it.built[-TREASURE_SPACE] ?: 0) > 0 } ?: room
        keeper.built[-TREASURE_SPACE] = (keeper.built[-TREASURE_SPACE] ?: 0) + coins
        lastAdded[player.saveKey] = world.tick
        world.message(player, TreasureRoomLines.DEPOSITED, "coins" to coins, "total" to heldNow + coins)
        logger.info { "${player.username} put $coins coins in their treasure (${heldNow + coins} held)" }
    }

    /** Open on a closed chest: once the room's guardian is dead (or for the owner), it shows open. */
    private fun open(player: Player, loc: ZoneLoc) {
        val (house, _) = houseOf(loc) ?: return
        if (house.owner != player.saveKey && guarded(house, loc)) return world.message(player, TreasureRoomLines.GUARDED)
        world.locs.replace(loc, loc.id + 1, revertAfter = OPEN_TICKS)
    }

    /** Search on an open chest: the whole treasure, if it fits. */
    private fun search(player: Player, loc: ZoneLoc) {
        val (house, state) = houseOf(loc) ?: return
        if (house.owner != player.saveKey && guarded(house, loc)) return world.message(player, TreasureRoomLines.GUARDED)
        val coins = held(state)
        if (coins <= 0) return world.message(player, TreasureRoomLines.EMPTY)
        val type = world.objTypes[COINS] ?: return
        val stack = player.inventory.count(COINS)
        if ((stack == 0L && player.inventory.contents().size >= Inventory.INV_CAPACITY) || stack.toLong() + coins > Int.MAX_VALUE) {
            return world.message(player, TreasureRoomLines.NO_SPACE)
        }
        player.inventory.add(type, coins)
        for (room in state.rooms) if (room.type == RoomType.TREASURE_ROOM) room.built.remove(-TREASURE_SPACE)
        world.message(player, TreasureRoomLines.WON, "coins" to coins)
        logger.info { "${player.username} took $coins coins from ${house.owner}'s treasure" }
    }

    /** Whether the guardian of the treasure room [loc] is in stands alive. */
    private fun guarded(house: Houses.Open, loc: ZoneLoc): Boolean {
        val baseX = house.instance.baseX + (((loc.x - house.instance.baseX) shr 3) shl 3)
        val baseZ = house.instance.baseZ + (((loc.z - house.instance.baseZ) shr 3) shl 3)
        return world.npcs.all.any { it.type.id in GUARDIANS && !it.dead && it.level == loc.level && it.x - baseX in 0..7 && it.z - baseZ in 0..7 }
    }

    /** Whether removing [loc] from [room] would leave treasure with no chest: the last chest while coins are held. */
    fun lastChestHolding(owner: Player, loc: Int, room: HouseRoom): Boolean {
        if (loc !in LIMITS) return false
        val state = owner.house ?: return false
        if (held(state) <= 0) return false
        return state.rooms.none { it !== room && it.type == RoomType.TREASURE_ROOM && it.built[TREASURE_SPACE] in LIMITS }
    }

    /** Whether [room] keeps treasure, or is the last with a chest while there is some: it can't be removed. */
    fun holdsRoom(state: HouseState, room: HouseRoom): Boolean {
        if (room.type != RoomType.TREASURE_ROOM || held(state) <= 0) return false
        if ((room.built[-TREASURE_SPACE] ?: 0) > 0) return true
        return room.built[TREASURE_SPACE] in LIMITS && state.rooms.none { it !== room && it.type == RoomType.TREASURE_ROOM && it.built[TREASURE_SPACE] in LIMITS }
    }

    companion object {
        const val OPEN = 1
        const val SEARCH = 1
        const val COINS = 995

        /** The treasure space (`poh_dungeon_treasure_1`). */
        const val TREASURE_SPACE = 15256

        /** The closed chests (`poh_treasure_woodencrate`, `_oak_chest`, `_teak_chest`, `_mag_chest`, `_magic_chest`) and their limits; each opens into the id after. */
        val LIMITS = mapOf(13283 to 10_000, 13285 to 20_000, 13287 to 50_000, 13289 to 75_000, 13291 to 100_000)

        /** The most any treasure holds. */
        val MAX: Int = LIMITS.values.max()

        /** The guardians' NPCs: demon, kalphite soldier, Tok-Xil, dagannoth, steel dragon, rune dragon. */
        val GUARDIANS: Set<Int> = setOf(142, 138, 141, 140, 139, 8027)

        /** The Treasure room page: five minutes between additions. */
        const val WAIT_TICKS = 500L

        /** GUESSED: how long a chest stays open. */
        const val OPEN_TICKS = 50

        /** The open chests, which no hotspot builds, for use in a house's instance. */
        val INSTANCE_LOCS: Set<Int> = LIMITS.keys.map { it + 1 }.toSet()
    }
}
