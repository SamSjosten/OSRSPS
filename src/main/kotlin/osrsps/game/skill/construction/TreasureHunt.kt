package osrsps.game.skill.construction

import io.github.oshai.kotlinlogging.KotlinLogging
import osrsps.game.Player
import osrsps.game.World
import osrsps.game.content.arriveDelay
import osrsps.game.content.message
import osrsps.game.dialogue.Lines
import osrsps.game.npc.MoveRestrict
import osrsps.game.npc.NpcSpawn
import osrsps.game.zone.ZoneLoc

private val logger = KotlinLogging.logger {}

object TreasureHuntLines : Lines("construction_treasure_hunt", "Treasure hunt (Player-owned house games room)") {
    val STONE = line("stone", "The treasure fairy gives each player in the games room a treasure stone (the Treasure hunt page; no source for the words)")
    val NO_SPACE = line("no_space", "No room in the inventory for the treasure stone (ours; no source)")
    val WARMER = line("warmer", "Feel: nearer the fairy than where the stone was last felt (the Treasure hunt page: warmer; no source for the words)")
    val COLDER = line("colder", "Feel: further from the fairy than where the stone was last felt (the Treasure hunt page: colder; no source for the words)")
    val SAME = line("same", "Feel: as far from the fairy as where the stone was last felt (ours; no source)")
    val HOT = line("hot", "Feel: close to the fairy (the Treasure hunt page: hot; no source for the words)")
    val FOUND = line("found", "The stone felt on the fairy's tile: {name} found her (the Treasure hunt page: the first to find her wins; no source for the words)", "name")
    val NO_HUNT = line("no_hunt", "Feel with no treasure hunt on (ours; no source)")
}

/**
 * The games room's Treasure hunt (step CON6i, its third game). Sources: the Treasure hunt and Treasure fairy pages (read
 * 2026-11-29, notes in the project's construction/wiki-games-room-6hi.md), and the cache:
 * - the game is built as `poh_fairy_house` (13379, Activate); `poh_fairy_house_open` (13380, Activate) is its other
 *   form;
 * - the fairy is `poh_treasure_hunt_fairy` (NPC 154, no options), the stone `poh_treasure_hunt_stone` (7677, Feel).
 *
 * The rules (the Wiki): activating summons the treasure fairy, who gives each player in the games room a treasure stone
 * and hides somewhere in the house. Feeling the stone compares where it is felt with where it was felt last: warmer or
 * colder, and hot when close. She appears when the stone is felt on her exact tile, and the first to find her wins.
 *
 * GUESSED: the house shows its open form (13380) while a hunt is on, and Activate on it gives a stone to a player
 * without one (one who came in late, or had no room), as the hunt doesn't start unless someone got one; she hides on a
 * tile a player could stand on in one of the owner's rooms on the game's floor; a stone is first "felt" where it was
 * given; the distance is in tiles either way (the larger of the two), and hot is [HOT_DISTANCE] or nearer; a stone
 * already carried isn't given again; she shows for [SHOWN_TICKS] once found, the stones are taken back from everyone
 * given one, and the house closes; a room or house going ends the hunt, as does her tile going (the room she hides in
 * removed). The messages have no source.
 */
class TreasureHunt(private val world: World, private val houses: Houses) {
    private class Hunt(val house: Houses.Open, val game: ZoneLoc, val x: Int, val z: Int) {
        /** By player, where their stone was felt last. */
        val last = HashMap<String, Pair<Int, Int>>()

        /** Who has had their one stone this hunt: given, or carried already (R70B-1; a full pack isn't, Codex review on #1126). */
        val issued = HashSet<String>()
    }

    private val hunts = HashMap<Houses.Open, Hunt>()

    /** Players whose next hunt hides the fairy where they stand, set with `::treasurehunt here` ([osrsps.game.command.registerConstructionCommands]). */
    private val testHere = java.util.Collections.newSetFromMap(java.util.WeakHashMap<Player, Boolean>())

    fun setTestHere(player: Player, here: Boolean) {
        if (here) testHere += player else testHere -= player
    }

    fun register() {
        world.handlers.onLoc(GAME, ACTIVATE) { op -> arriveDelay(); activate(player, op.loc ?: return@onLoc) }
        world.handlers.onLoc(OPEN, ACTIVATE) { op -> arriveDelay(); join(player, op.loc ?: return@onLoc) }
        world.handlers.onObj(STONE, FEEL) { feel(player) }
    }

    private fun activate(player: Player, loc: ZoneLoc) {
        // Hunts whose houses have gone are let go here, as nothing else visits them again (Codex review on #1084).
        hunts.keys.removeAll { open -> world.instances.all.none { it === open.instance } }
        val house = houses.houseAt(loc.x, loc.z) ?: return
        if (world.locs[loc.x, loc.z, loc.level, loc.layer] != loc || current(house) != null) return
        val (x, z) = (if (player in testHere) player.x to player.z else hidingPlace(house, loc)) ?: return
        val hunt = Hunt(house, loc, x, z)
        val cellX = loc.x shr 3
        val cellZ = loc.z shr 3
        for (other in world.onlinePlayers) {
            if (other.level != loc.level || other.x shr 3 != cellX || other.z shr 3 != cellZ || houses.houseAt(other.x, other.z) !== house) continue
            give(hunt, other)
        }
        // Nobody holds a stone (no room for one): no hunt, and the game stays shut (Codex review on #1084).
        if (hunt.last.keys.none { key -> world.onlinePlayers.any { it.saveKey == key && it.inventory.count(STONE) > 0 } }) return
        world.locs.setPermanent(loc.x, loc.z, loc.level, loc.layer, loc.copy(id = OPEN))
        hunts[house] = hunt
        logger.info { "${player.username} started a treasure hunt in ${house.owner}'s house (fairy at $x, $z)" }
    }

    /** Puts [player] in [hunt], felt first where they stand, with a stone unless they carry one. */
    private fun give(hunt: Hunt, player: Player) {
        hunt.last[player.saveKey] = player.x to player.z
        if (player.inventory.count(STONE) > 0) {
            hunt.issued += player.saveKey
            return
        }
        val stone = world.objTypes[STONE] ?: return
        if (player.inventory.add(stone, 1) <= 0) return world.message(player, TreasureHuntLines.NO_SPACE)
        hunt.issued += player.saveKey
        world.message(player, TreasureHuntLines.STONE)
    }

    /** Activate on the open house: a stone for a player in the house without one. */
    private fun join(player: Player, loc: ZoneLoc) {
        val house = houses.houseAt(loc.x, loc.z) ?: return
        val hunt = current(house) ?: return
        if (hunt.game.x != loc.x || hunt.game.z != loc.z || hunt.game.level != loc.level || player.inventory.count(STONE) > 0) return
        // One stone a hunt: a dropped stone isn't given again (exploit review R70B-1); one never given, for a full pack, still is.
        if (player.saveKey in hunt.issued) return
        give(hunt, player)
    }

    /**
     * [house]'s hunt, if one is on, its game still stands and her tile can still be stood on; a hunt whose tile went
     * with its room ends, the game shut and the stones taken back (Codex review on #1084).
     */
    private fun current(house: Houses.Open): Hunt? {
        val hunt = hunts[house] ?: return null
        val game = hunt.game
        val open = world.locs[game.x, game.z, game.level, game.layer]
        if (houses.houseAt(game.x, game.z) === house && open?.id == OPEN) {
            if (world.canStand(hunt.x, hunt.z, game.level) && houses.houseAt(hunt.x, hunt.z) === house) return hunt
            end(hunt)
            return null
        }
        hunts.remove(house)
        return null
    }

    /** Ends [hunt]: the stones taken from everyone in it, and its game shut if it still stands open. */
    private fun end(hunt: Hunt) {
        hunts.remove(hunt.house)
        for (player in world.onlinePlayers) {
            if (player.saveKey !in hunt.last) continue
            for ((slot, obj) in player.inventory.contents()) if (obj.id == STONE) player.inventory.remove(slot)
        }
        val game = hunt.game
        if (houses.houseAt(game.x, game.z) === hunt.house && world.locs[game.x, game.z, game.level, game.layer]?.id == OPEN) {
            world.locs.setPermanent(game.x, game.z, game.level, game.layer, game)
        }
    }

    /** A tile in one of the owner's rooms on the game's floor that a player could stand on. */
    private fun hidingPlace(house: Houses.Open, game: ZoneLoc): Pair<Int, Int>? {
        val state = world.onlinePlayers.firstOrNull { it.saveKey == house.owner }?.house ?: return null
        val rooms = state.rooms.filter { it.floor == game.level }
        if (rooms.isEmpty()) return null
        val instance = house.instance
        repeat(TRIES) {
            val room = rooms[world.random.nextInt(rooms.size)]
            val x = instance.baseX + (room.x shl 3) + world.random.nextInt(8)
            val z = instance.baseZ + (room.z shl 3) + world.random.nextInt(8)
            if (world.canStand(x, z, game.level) && houses.houseAt(x, z) === house) return x to z
        }
        return null
    }

    /** Feel: warmer, colder or hot against where it was felt last, or the fairy found on her tile. */
    private fun feel(player: Player) {
        val house = houses.houseAt(player.x, player.z)
        val hunt = house?.let(::current)
        if (hunt == null || player.level != hunt.game.level) return world.message(player, TreasureHuntLines.NO_HUNT)
        if (player.x == hunt.x && player.z == hunt.z) return found(hunt, player)
        val now = distance(player.x, player.z, hunt)
        val before = hunt.last[player.saveKey]?.let { (x, z) -> distance(x, z, hunt) }
        hunt.last[player.saveKey] = player.x to player.z
        world.message(player, when {
            now <= HOT_DISTANCE -> TreasureHuntLines.HOT
            before == null || now == before -> TreasureHuntLines.SAME
            now < before -> TreasureHuntLines.WARMER
            else -> TreasureHuntLines.COLDER
        })
    }

    private fun distance(x: Int, z: Int, hunt: Hunt) = maxOf(kotlin.math.abs(x - hunt.x), kotlin.math.abs(z - hunt.z))

    /** Found: she shows on her tile, everyone given a stone is told and loses it, and the house closes. */
    private fun found(hunt: Hunt, finder: Player) {
        world.npcTypes[FAIRY]?.let { type ->
            val fairy = world.spawnNpc(NpcSpawn(type, hunt.x, hunt.z, hunt.game.level, restrict = MoveRestrict.NOMOVE, source = "house treasure fairy", respawns = false))
            if (fairy != null) world.npcScripts.later(SHOWN_TICKS) { world.removeNpc(fairy) }
        }
        for (player in world.onlinePlayers) {
            if (player.saveKey in hunt.last) world.message(player, TreasureHuntLines.FOUND, "name" to finder.username)
        }
        end(hunt)
        logger.info { "${finder.username} found the treasure fairy in ${hunt.house.owner}'s house" }
        world.prizeChest.won(finder, hunt.x, hunt.z)
    }

    /** Where [player]'s house's fairy hides, for tests. */
    internal fun fairyAt(player: Player): Pair<Int, Int>? = houses.houseAt(player.x, player.z)?.let(::current)?.let { it.x to it.z }

    companion object {
        /** The built game (poh_fairy_house), its open form (poh_fairy_house_open), and Activate on both. */
        const val GAME = 13379
        const val OPEN = 13380
        const val ACTIVATE = 1

        /** The treasure fairy (poh_treasure_hunt_fairy) and the treasure stone (poh_treasure_hunt_stone) with its Feel. */
        const val FAIRY = 154
        const val STONE = 7677
        const val FEEL = 1

        const val HOT_DISTANCE = 2
        const val SHOWN_TICKS = 10
        private const val TRIES = 64

        val INSTANCE_LOCS = setOf(OPEN)
    }
}
