package osrsps.game.skill.construction

import io.github.oshai.kotlinlogging.KotlinLogging
import osrsps.game.GroundObjs
import osrsps.game.Player
import osrsps.game.World
import osrsps.game.content.arriveDelay
import osrsps.game.content.message
import osrsps.game.dialogue.Lines
import osrsps.game.zone.ZoneLoc

private val logger = KotlinLogging.logger {}

object PrizeChestLines : Lines("construction_prize_chest", "Prize chest (Player-owned house games room)") {
    val DEPOSITED = line("deposited", "Coins put in the prize chest by its owner: {coins} in, {total} held (ours; no source)", "coins", "total")
    val FULL = line("full", "Coins used on a prize chest already at its limit (the Prize chest space page gives the limits; no source for the words)", "limit")
    val OWNER_ONLY = line("owner_only", "Coins used on a prize chest by a guest (ours; no source)")
    val ONLY_COINS = line("only_coins", "Something other than coins used on a prize chest (ours; no source)")
    val NEED_KEY = line("need_key", "Open on a prize chest by a guest with no prize key (the Prize key page: the key opens prize chests; no source for the words)")
    val PRIZE = line("prize", "Open with a prize key: the key is used and the chest's {coins} coins taken (ours; no source)", "coins")
    val EMPTY = line("empty", "Open with a prize key on an empty prize chest: the key is kept (ours; no source)")
    val WITHDRAWN = line("withdrawn", "Open by the owner with no prize key: their {coins} coins taken back (ours; no source)", "coins")
    val KEY = line("key", "A game won in a house whose prize chest holds coins: a prize key given (the Prize key page; no source for the words)")
    val NO_SPACE = line("no_space", "Open on a prize chest with no room for its coins (ours; no source)")
    val NOT_EMPTY = line("not_empty", "Remove on a prize chest that still holds coins (ours; no source)")
}

/**
 * The games room's prize chest (step CON6h). Sources: the Prize chest space, Oak prize chest, Prize key and Games room
 * pages (read 2026-11-29, notes in the project's construction/wiki-games-room-6hi.md), and the cache:
 * - the chests are built closed as `poh_prize_chest_oak_closed`, `_teak_closed` and `_mag_closed` (13385, 13387,
 *   13389, Open), their open forms (`_open`) the ids before (13384, 13386, 13388), which have only Remove;
 * - the key is `poh_prize_key` (7678, not stackable or tradeable).
 *
 * The Wiki: each chest holds coins for the winner, up to 20,000 (oak), 50,000 (teak) or 100,000 (mahogany); a player
 * who wins a game in the house may get a prize key if the game offers prizes, and the key opens a prize chest; the
 * winner draws the prize from it.
 *
 * GUESSED (none of this is on the Wiki): the owner puts coins in by using them on the closed chest, up to its limit,
 * and the coins are kept with the house ([HouseState.prizeCoins], saved); a game "offers prizes" while the chest holds
 * coins, and its winner then gets one key unless they carry one; the games are Hangman, the Jester, the Treasure hunt
 * and the elemental balance; Open with a key uses it up and gives every coin held (an empty chest keeps the key); the
 * owner's Open without a key takes the coins back; a key opens only the chest of the house that gave it, and stays in
 * that house ([HouseOnly]; exploit review R71C-1); the chest shows open for [OPEN_TICKS]; a
 * chest holding coins can't be removed. The messages have no source.
 */
class PrizeChest(private val world: World, private val houses: Houses) {
    fun register() {
        for ((closed, _) in LIMITS) {
            world.handlers.onLoc(closed, OPEN) { op -> arriveDelay(); open(player, op.loc ?: return@onLoc) }
            world.handlers.onObjOnLoc(closed) { op -> arriveDelay(); deposit(player, op.loc ?: return@onObjOnLoc, op.sub, op.obj) }
        }
    }

    /** The house [loc] is in and its owner's state, when the owner is online (their house is open only then). */
    private fun houseOf(loc: ZoneLoc): Pair<Houses.Open, HouseState>? {
        val house = houses.houseAt(loc.x, loc.z) ?: return null
        val state = world.onlinePlayers.firstOrNull { it.saveKey == house.owner }?.house ?: return null
        return house to state
    }

    /** The cell of the room [loc] stands in, in [house]. */
    private fun cellOf(house: Houses.Open, loc: ZoneLoc) =
        Houses.Cell((loc.x - house.instance.baseX) shr 3, (loc.z - house.instance.baseZ) shr 3, loc.level)

    /**
     * Whether the chest at [loc] is the one holding [state]'s coins: they are in one chest, never shared (Codex review on
     * #1090); coins whose room was lost from the save are held by any chest (exploit review R71C-2).
     */
    private fun holds(house: Houses.Open, state: HouseState, loc: ZoneLoc) =
        state.prizeCoins > 0 && (state.prizeRoom == null || state.prizeRoom == cellOf(house, loc))

    private fun deposit(player: Player, loc: ZoneLoc, slot: Int, obj: Int) {
        val (house, state) = houseOf(loc) ?: return
        if (house.owner != player.saveKey) return world.message(player, PrizeChestLines.OWNER_ONLY)
        if (obj != COINS) return world.message(player, PrizeChestLines.ONLY_COINS)
        val limit = LIMITS[loc.id] ?: return
        // Another games room's chest holds the coins: this one counts as full.
        if (state.prizeCoins > 0 && !holds(house, state, loc)) return world.message(player, PrizeChestLines.FULL, "limit" to limit)
        val held = player.inventory[slot]?.takeIf { it.id == COINS }?.count ?: return
        val coins = minOf(held, limit - state.prizeCoins)
        if (coins <= 0) return world.message(player, PrizeChestLines.FULL, "limit" to limit)
        player.inventory.remove(slot, coins)
        state.prizeCoins += coins
        state.prizeRoom = cellOf(house, loc)
        world.message(player, PrizeChestLines.DEPOSITED, "coins" to coins, "total" to state.prizeCoins)
        logger.info { "${player.username} put $coins coins in their prize chest (${state.prizeCoins} held)" }
    }

    /** Whose house's chest each player's prize key opens, by save key: the house that gave it (exploit review R71C-1). */
    private val issued = HashMap<String, String>()

    private fun open(player: Player, loc: ZoneLoc) {
        val (house, state) = houseOf(loc) ?: return
        // Only a key this house gave opens its chest (exploit review R71C-1).
        val keySlot = player.inventory.contents().firstOrNull { it.second.id == KEY }?.first?.takeIf { issued[player.saveKey] == house.owner }
        val owner = house.owner == player.saveKey
        if (keySlot == null && !owner) return world.message(player, PrizeChestLines.NEED_KEY)
        val coins = state.prizeCoins
        if (coins <= 0 || !holds(house, state, loc)) return world.message(player, PrizeChestLines.EMPTY)
        val type = world.objTypes[COINS] ?: return
        // The coins only go if they all fit, the key's slot counting as free: nothing is lost to a full pack or stack.
        val stack = player.inventory.count(COINS)
        val room = stack > 0 || keySlot != null || player.inventory.contents().size < osrsps.game.Inventory.INV_CAPACITY
        if (!room || stack + coins > Int.MAX_VALUE) return world.message(player, PrizeChestLines.NO_SPACE)
        if (keySlot != null) {
            player.inventory.remove(keySlot, 1)
            issued.remove(player.saveKey)
        }
        player.inventory.add(type, coins)
        state.prizeCoins = 0
        state.prizeRoom = null
        world.locs.replace(loc, loc.id - 1, revertAfter = OPEN_TICKS)
        world.message(player, if (keySlot != null) PrizeChestLines.PRIZE else PrizeChestLines.WITHDRAWN, "coins" to coins)
        logger.info { "${player.username} took $coins coins from ${house.owner}'s prize chest${if (keySlot != null) " with a prize key" else ""}" }
    }

    /** [winner] won a game in the house at [x], [z]: a prize key if its chest holds coins and they carry none. */
    fun won(winner: Player, x: Int, z: Int) {
        val house = houses.houseAt(x, z) ?: return
        val state = world.onlinePlayers.firstOrNull { it.saveKey == house.owner }?.house ?: return
        // Coins whose room was lost are any chest's, so a game offers prizes while the house has one (Codex review on #1126).
        val rooms = state.prizeRoom?.let { listOfNotNull(state.room(it.x, it.z, it.floor)) } ?: state.rooms
        if (state.prizeCoins <= 0 || rooms.none { room -> room.built.values.any { it in LIMITS } }) return
        // One key at a time, wherever it is kept (exploit review R71C-1).
        if (winner.inventory.count(KEY) > 0 || winner.bank.count(KEY) > 0) return
        issued[winner.saveKey] = house.owner
        val key = world.objTypes[KEY] ?: return
        // A full pack: the key goes on the ground at their feet, theirs alone, so the prize isn't lost (Codex review on #1090).
        if (winner.inventory.add(key, 1) <= 0) {
            world.groundObjs.addPrivate(key, 1, winner.x, winner.z, winner.level, winner.saveKey, GroundObjs.DROP_PRIVATE_TICKS, GroundObjs.DROP_DESPAWN_TICKS)
        }
        world.message(winner, PrizeChestLines.KEY)
    }

    /** Whether [owner]'s chest [loc] in [room] holds coins: such a chest, and its room, can't be removed. */
    fun holdsAny(owner: Player, loc: Int, room: HouseRoom): Boolean = loc in LIMITS && holdsRoom(owner, room)

    /** Whether [room] of [owner]'s house holds their prize chest's coins. */
    fun holdsRoom(owner: Player, room: HouseRoom): Boolean {
        val state = owner.house ?: return false
        if (state.prizeCoins <= 0) return false
        // Coins whose room was lost: every games room with a chest holds them (exploit review R71C-2).
        return state.prizeRoom == Houses.Cell(room.x, room.z, room.floor) || (state.prizeRoom == null && room.built.values.any { it in LIMITS })
    }

    companion object {
        /** The closed chests (poh_prize_chest_oak_closed, _teak_closed, _mag_closed) and the coins each holds (the Prize chest space page). */
        val LIMITS = mapOf(13385 to 20_000, 13387 to 50_000, 13389 to 100_000)
        const val OPEN = 1
        const val KEY = 7678
        const val COINS = 995
        const val OPEN_TICKS = 3

        /** The open forms, shown for [OPEN_TICKS] after a prize is taken. */
        val INSTANCE_LOCS = LIMITS.keys.map { it - 1 }.toSet()
    }
}
