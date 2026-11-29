package osrsps.testclient

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.io.TempDir
import osrsps.game.ObjType
import osrsps.game.ObjTypes
import osrsps.game.VarTypes
import osrsps.game.VarbitType
import osrsps.game.World
import osrsps.game.bank.DepositBox
import osrsps.game.content.ShiloGemMine
import osrsps.game.loc.LocType
import osrsps.game.loc.LocTypes
import osrsps.game.loc.StaticLocs
import osrsps.game.zone.ZoneLoc
import osrsps.map.CollisionMap
import osrsps.map.LocCollisionType
import osrsps.map.LocShape

/**
 * Karamja step K4.3d through the headless client: the Medium Karamja Diary's reward set at login, the Shilo Village
 * mine's ladder down and back up, and the bank deposit chest below opening the deposit box. test-runner/examples/
 * shilo-gem-mine.json does the same on the real map.
 */
class HeadlessShiloGemMineTest {
    private fun type(id: Int, name: String, option: String) =
        LocType(id, name, listOf(option, null, null, null, null), LocCollisionType(width = 1, length = 1, interactType = 0))

    private fun server(dir: Path) = TestServer(dir, cycleMillis = 30) { crcs, millis ->
        World(
            crcs, CollisionMap().apply { markLoaded(2825 shr 6, 2998 shr 6); markLoaded(2838 shr 6, 9388 shr 6) },
            objTypes = ObjTypes.of(ObjType(COINS, "Coins", stackable = true)),
            locTypes = LocTypes(
                mapOf(
                    ShiloGemMine.LADDER_DOWN to type(ShiloGemMine.LADDER_DOWN, "Ladder", "Climb-down"),
                    ShiloGemMine.LADDER_UP to type(ShiloGemMine.LADDER_UP, "Ladder", "Climb-up"),
                    ShiloGemMine.DEPOSIT_CHEST to type(ShiloGemMine.DEPOSIT_CHEST, "Bank Deposit Chest", "Deposit"),
                ),
            ),
            staticLocs = StaticLocs().apply {
                add(ZoneLoc(ShiloGemMine.LADDER_DOWN, LocShape.CENTREPIECE_STRAIGHT, 0, 2825, 2998, 0))
                add(ZoneLoc(ShiloGemMine.LADDER_UP, LocShape.CENTREPIECE_STRAIGHT, 0, 2838, 9388, 0))
                add(ZoneLoc(ShiloGemMine.DEPOSIT_CHEST, LocShape.CENTREPIECE_STRAIGHT, 0, 2838, 9385, 0))
                // A copy of the ladder hole off its tile (exploit review R70 hardening).
                add(ZoneLoc(ShiloGemMine.LADDER_DOWN, LocShape.CENTREPIECE_STRAIGHT, 0, COPY_X, 2998, 0))
            },
            varTypes = VARS, cycleMillis = millis,
        )
    }

    private fun HeadlessClient.at(x: Int, z: Int) = await("at $x, $z") { position?.takeIf { it == Coord(x, z, 0) } }

    @Test
    fun `the ladder hole takes the player down to the deposit chest and back up`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ada").use { client ->
                client.await("the login rebuild") { client.position }
                assertEquals(1, server.world.onlinePlayers.single().vars.getVarbit(ShiloGemMine.VARBIT_MEDIUM_REWARD), "the diary counted done")

                client.command("tele 2825 2997 0")
                client.at(2825, 2997)
                client.locOp(ShiloGemMine.LADDER_DOWN, 2825, 2998, ShiloGemMine.CLIMB)
                client.at(ShiloGemMine.BELOW.x, ShiloGemMine.BELOW.z)

                client.locOp(ShiloGemMine.DEPOSIT_CHEST, 2838, 9385, 1)
                client.await("the deposit box") { if (DepositBox.INTERFACE in client.openInterfaces()) Unit else null }

                client.locOp(ShiloGemMine.LADDER_UP, 2838, 9388, ShiloGemMine.CLIMB)
                client.at(ShiloGemMine.ABOVE.x, ShiloGemMine.ABOVE.z)
            }
        }
    }

    @Test
    fun `a copy of the ladder hole off its tile goes nowhere`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("bea").use { client ->
                client.await("the login rebuild") { client.position }
                client.commandReply("keys on") { it == "Dialogue shows keys" }
                client.command("tele $COPY_X 2997 0")
                client.at(COPY_X, 2997)
                client.locOp(ShiloGemMine.LADDER_DOWN, COPY_X, 2998, ShiloGemMine.CLIMB)
                client.await("the refusal") { client.messages().firstOrNull { it.text == "[game.nothing_interesting]" } }
                assertEquals(Coord(COPY_X, 2997, 0), client.position)
            }
        }
    }

    private companion object {
        const val COINS = 995
        const val COPY_X = 2830

        val VARS = VarTypes(
            6_000,
            mapOf(
                ShiloGemMine.VARBIT_MEDIUM_REWARD to VarbitType(5_200, 29, 29),
                DepositBox.VARBIT_MODE to VarbitType(5_000, 0, 2), DepositBox.VARBIT_NO_QUANTITY_CHECK to VarbitType(5_001, 0, 0),
            ),
        )
    }
}
