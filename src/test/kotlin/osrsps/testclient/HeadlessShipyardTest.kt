package osrsps.testclient

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir
import osrsps.game.NpcType
import osrsps.game.NpcTypes
import osrsps.game.World
import osrsps.game.content.Shipyard
import osrsps.game.loc.LocType
import osrsps.game.loc.LocTypes
import osrsps.game.loc.StaticLocs
import osrsps.game.npc.NpcSpawn
import osrsps.game.zone.ZoneLoc
import osrsps.map.CollisionMap
import osrsps.map.LocCollisionType

/**
 * Karamja step K5 through the headless client: the Shipyard's fence gate walked through both ways, a shipyard worker's
 * talk (one of 15, at random) run to its end, and G.L.O. Caranock telling the player to get out.
 * test-runner/examples/karamja-shipyard.json does the same on the real map.
 */
class HeadlessShipyardTest {
    private val worker = NpcType(Shipyard.WORKER_1, "Shipyard worker", ops = listOf("Talk-to", "Attack", null, null, null), internalName = "shipyardworker1")
    private val caranock = NpcType(Shipyard.CARANOCK, "G.L.O. Caranock", ops = listOf("Talk-to", null, null, null, null), internalName = "mm_caranock")

    private fun server(dir: Path) = TestServer(dir, cycleMillis = 30) { crcs, millis ->
        World(
            crcs, CollisionMap().apply { markLoaded(2945 shr 6, 3041 shr 6) },
            npcTypes = NpcTypes.of(worker, caranock),
            npcSpawns = listOf(
                NpcSpawn(worker, 2947, 3041, wander = 0, source = "test"),
                NpcSpawn(caranock, 2947, 3043, wander = 0, source = "test"),
            ),
            locTypes = LocTypes(Shipyard.GATE.associateWith { LocType(it, "Gate", listOf("Open", null, null, null, null), LocCollisionType(width = 1, length = 1, interactType = 0)) }),
            staticLocs = StaticLocs().apply {
                add(ZoneLoc(Shipyard.GATE[0], 0, 0, 2945, 3041, 0))
                add(ZoneLoc(Shipyard.GATE[1], 0, 0, 2945, 3042, 0))
            },
            cycleMillis = millis,
        )
    }

    private fun HeadlessClient.at(x: Int, z: Int) = await("at $x, $z") { position?.takeIf { it == Coord(x, z, 0) } }

    private fun HeadlessClient.npcIndex(id: Int) = await("NPC $id in view") { npcs().firstOrNull { it.id == id } }.index

    @Test
    fun `the gate lets the player through and the workers talk`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ada").use { client ->
                client.await("the login rebuild") { client.position }
                client.commandReply("keys on") { it == "Dialogue shows keys" }

                client.command("tele 2944 3041 0")
                client.at(2944, 3041)
                client.locOp(Shipyard.GATE[0], 2945, 3041, Shipyard.OPEN)
                client.at(2945, 3041)
                client.locOp(Shipyard.GATE[0], 2945, 3041, Shipyard.OPEN)
                client.at(2944, 3041)
                client.locOp(Shipyard.GATE[0], 2945, 3041, Shipyard.OPEN)
                client.at(2945, 3041)
                // Opened from the tile north of the north leaf, the gate takes no one through (exploit review R69A-1's rule).
                client.command("tele 2945 3043 0")
                client.at(2945, 3043)
                client.locOp(Shipyard.GATE[1], 2945, 3042, Shipyard.OPEN)
                client.awaitTicks(4)
                assertEquals(Coord(2945, 3043, 0), client.position)

                client.npcOp(client.npcIndex(Shipyard.WORKER_1), Shipyard.TALK_TO)
                val first = client.awaitDialogue("the worker's talk") { it is DialogueView.Chat }
                assertTrue((first as DialogueView.Chat).text.startsWith("[shipyard_worker.hello"), first.text)
                // Each continue waits for the next page or for the talk to end; no talk has more than seven pages.
                repeat(10) {
                    if (client.dialogueView == null) return@repeat
                    val before = client.dialogueView
                    client.continueDialogue()
                    client.await("the next page or the end of the talk") { client.dialogueView.let { if (it == null || it !== before) Unit else null } }
                }
                client.await("the talk over") { if (client.dialogueView == null) Unit else null }

                client.npcOp(client.npcIndex(Shipyard.CARANOCK), Shipyard.TALK_TO)
                client.awaitDialogue("get out") { it is DialogueView.Chat && it.text == "[glo_caranock.get_out]" }
                client.continueDialogue()
                client.await("the talk over") { if (client.dialogueView == null) Unit else null }
            }
        }
    }
}
