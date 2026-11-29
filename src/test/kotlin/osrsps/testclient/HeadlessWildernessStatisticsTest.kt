package osrsps.testclient

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.io.TempDir
import osrsps.game.VarTypes
import osrsps.game.VarbitType
import osrsps.game.World
import osrsps.game.content.WildernessStatistics
import osrsps.game.content.WildernessStatisticsLines
import osrsps.game.loc.LocType
import osrsps.game.loc.LocTypes
import osrsps.game.loc.StaticLocs
import osrsps.game.zone.ZoneLoc
import osrsps.map.CollisionMap
import osrsps.map.LocCollisionType
import osrsps.map.LocShape

/**
 * Wilderness step N4 through two headless clients: the Wilderness Statistics board's Read lists the reader and the
 * players near it with their kills, deaths and ratio, and Toggle K/D turns the overlay's text on and off, which reads
 * the kills and deaths the server keeps in its varbits.
 */
class HeadlessWildernessStatisticsTest {
    private fun server(dir: Path) = TestServer(dir, cycleMillis = 30) { crcs, millis ->
        World(
            crcs,
            CollisionMap().apply { markLoaded(3095 shr 6, 3500 shr 6) },
            locTypes = LocTypes(
                mapOf(
                    WildernessStatistics.BOARD to LocType(
                        WildernessStatistics.BOARD, "Wilderness Statistics", listOf("Read", "Toggle K/D", null, null, null),
                        LocCollisionType(width = 1, length = 1, interactType = 0),
                    ),
                ),
            ),
            staticLocs = StaticLocs().apply { add(ZoneLoc(WildernessStatistics.BOARD, LocShape.CENTREPIECE_STRAIGHT, 0, 3095, 3500, 0)) },
            varTypes = VarTypes(
                2_000,
                mapOf(
                    WildernessStatistics.VARBIT_TOGGLE to VarbitType(STATISTICS, 0, 0),
                    WildernessStatistics.VARBIT_KDR_DEATHS to VarbitType(DEATHS, 0, 30),
                    WildernessStatistics.VARBIT_KDR_KILLS to VarbitType(KILLS, 0, 30),
                ),
            ),
            cycleMillis = millis,
        )
    }

    private fun HeadlessClient.ready(x: Int, z: Int) {
        await("the login rebuild") { position }
        commandReply("keys on") { it == "Dialogue shows keys" }
        command("tele $x $z 0")
        await("there") { position?.takeIf { it == Coord(x, z, 0) } }
    }

    @Test
    fun `Read lists the reader first and those near by kills, and Toggle K-D flips the overlay`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("abe").use { abe ->
                server.login("bea").use { bea ->
                    abe.ready(3095, 3499)
                    bea.ready(3097, 3499)
                    val world = server.world
                    val vars = world.customVars
                    val a = world.playerNamed("abe")!!
                    val b = world.playerNamed("bea")!!
                    a.vars[vars.wildernessKillsVarp] = 7
                    a.vars[vars.wildernessDeathsVarp] = 2
                    b.vars[vars.wildernessKillsVarp] = 12

                    abe.locOp(WildernessStatistics.BOARD, 3095, 3500, WildernessStatistics.READ)
                    abe.await("the plaque") { Unit.takeIf { WildernessStatistics.PLAQUE in abe.openInterfaces() } }
                    val init = abe.await("its columns") { abe.clientScripts().lastOrNull { it.id == WildernessStatistics.INIT_SCRIPT } }
                    assertEquals("[${WildernessStatisticsLines.HEADERS.key}]<br>abe<br>bea", init.args[0])
                    assertEquals(
                        "[${WildernessStatisticsLines.STATS.key}]<br>[${WildernessStatisticsLines.ROW.key} kills=7 deaths=2 ratio=3.5]" +
                            "<br>[${WildernessStatisticsLines.ROW.key} kills=12 deaths=0 ratio=12.0]",
                        init.args[1],
                    )
                    assertEquals(7, a.vars.getVarbit(WildernessStatistics.VARBIT_KDR_KILLS), "the overlay's kills kept in step")
                    assertEquals(2, a.vars.getVarbit(WildernessStatistics.VARBIT_KDR_DEATHS))

                    abe.closeModal()
                    abe.locOp(WildernessStatistics.BOARD, 3095, 3500, WildernessStatistics.TOGGLE)
                    abe.await("K/D on") { Unit.takeIf { a.vars.getVarbit(WildernessStatistics.VARBIT_TOGGLE) == 1 } }
                    abe.locOp(WildernessStatistics.BOARD, 3095, 3500, WildernessStatistics.TOGGLE)
                    abe.await("K/D off") { Unit.takeIf { a.vars.getVarbit(WildernessStatistics.VARBIT_TOGGLE) == 0 } }
                }
            }
        }
    }

    private companion object {
        const val STATISTICS = 1_105
        const val DEATHS = 718
        const val KILLS = 1_320
    }
}
