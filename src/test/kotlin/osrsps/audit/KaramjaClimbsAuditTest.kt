package osrsps.audit

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import osrsps.game.content.BarnabyShip
import osrsps.game.content.Destination
import osrsps.game.content.KaramjaShips
import osrsps.game.content.KaramjaVolcano
import osrsps.game.content.MorUlRek
import osrsps.game.content.ShiloGemMine
import osrsps.map.RouteFinder
import osrsps.map.RouteTarget

/**
 * The Karamja climbs teleport only from their own tile (exploit review R50B-1): on the real 242 map each type is placed
 * once, on the tile its handler expects, so no other copy is left to click. Skipped without the cache, as in CI.
 */
class KaramjaClimbsAuditTest {
    @Test
    fun `each Karamja climb is placed once, on its own tile`() {
        val loaded = RealMap.load()
        val expected = KaramjaVolcano.PLACED + MorUlRek.PLACED + KaramjaShips.PLANKS_AT + ShiloGemMine.PLACED
        val found = HashMap<Int, MutableList<Destination>>()
        for (square in loaded.squares) for (level in 0..3) for (zx in 0 until 8) for (zz in 0 until 8) {
            loaded.map.locs.forEachInZone((square.x shl 6) + zx * 8, (square.z shl 6) + zz * 8, level) { loc ->
                if (loc.id in expected) found.getOrPut(loc.id) { mutableListOf() } += Destination(loc.x, loc.z, loc.level)
            }
        }
        for ((id, at) in expected) assertEquals<List<Destination>>(listOf(at), found[id].orEmpty(), "placements of loc $id")
    }

    @Test
    fun `Captain Barnaby's gangplanks stand where their handlers expect`() {
        val loaded = RealMap.load()
        val expected = BarnabyShip.Dock.entries.flatMap { listOf(it.plankOn to it.plankOnAt, it.plankOff to it.plankOffAt) }
        for ((id, at) in expected) {
            val there = loaded.map.locs.at(at.x, at.z, at.level).any { it.id == id }
            assertTrue(there, "gangplank $id at $at")
        }
    }

    /**
     * Every deck and dock a ship or gangplank puts a player on reaches the gangplank that leaves it, by the route finder,
     * as a click from there would (exploit review R54A-1): the landing tiles are guessed, and a wrong one could strand
     * a player on a deck with no way off but a teleport.
     */
    @Test
    fun `every ship's landing tiles reach the gangplank off them`() {
        val map = RealMap.load().map
        val finder = RouteFinder(map.collision)
        val landings = BarnabyShip.Dock.entries.flatMap { listOf(it.deck to (it.plankOff to it.plankOffAt), it.dock to (it.plankOn to it.plankOnAt)) } +
            listOf(
                KaramjaShips.MUSA_POINT.deck to KaramjaShips.SARIM_SHIP_PLANK_OFF, KaramjaShips.MUSA_POINT.dock to KaramjaShips.SARIM_SHIP_PLANK_ON,
                KaramjaShips.PORT_SARIM.deck to KaramjaShips.KARAMJA_SHIP_PLANK_OFF, KaramjaShips.PORT_SARIM.dock to KaramjaShips.KARAMJA_SHIP_PLANK_ON,
            ).map { (from, plank) -> from to (plank to KaramjaShips.PLANKS_AT.getValue(plank)) }
        val problems = ArrayList<String>()
        for ((from, plank) in landings) {
            val (id, at) = plank
            val loc = map.locs.at(at.x, at.z, at.level).firstOrNull { it.id == id }
            if (loc == null) {
                problems += "no gangplank $id at $at"
                continue
            }
            val type = map.locTypes[loc.id]
            val target = RouteTarget.loc(loc.x, loc.z, loc.shape, loc.angle, type?.width ?: 1, type?.length ?: 1, type?.accessBlock ?: 0)
            val path = finder.find(from.level, from.x, from.z, target)
            if (path.alternative) problems += "gangplank $id at $at not reached from $from (stops at ${path.destination})"
        }
        assertEquals(emptyList(), problems)
    }
}
