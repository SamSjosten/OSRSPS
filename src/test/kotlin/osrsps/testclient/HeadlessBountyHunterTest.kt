package osrsps.testclient

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir
import osrsps.game.GameRandom
import osrsps.game.NpcType
import osrsps.game.NpcTypes
import osrsps.game.ObjType
import osrsps.game.ObjTypes
import osrsps.game.World
import osrsps.game.content.BountyHunter
import osrsps.game.content.BountyHunterLines
import osrsps.game.loc.LocType
import osrsps.game.loc.LocTypes
import osrsps.game.loc.StaticLocs
import osrsps.game.npc.NpcSpawn
import osrsps.game.script.ScriptContext
import osrsps.game.zone.ZoneLoc
import osrsps.map.CollisionMap
import osrsps.map.LocCollisionType
import osrsps.map.LocShape

/**
 * Bounty Hunter, step N5, through the headless client: the Ferox portal wants combat level 32 and takes a player to the
 * crater's fort and back; the coffer takes and gives coins, from its loc or the Emblem Trader, up to its 2,000,000; an
 * arena entrance wants the coffer's minimum and puts the player on one of the arena's spawn tiles, and an exit back in
 * the fort.
 */
class HeadlessBountyHunterTest {
    private val trader = NpcType(BountyHunter.EMBLEM_TRADER, "Emblem Trader", ops = listOf("Talk-to", null, "Rewards", "Coffer", "Skull"))
    private val coins = ObjType(BountyHunter.COINS, "Coins", cost = 1, stackable = true)

    private fun loc(id: Int, x: Int, z: Int) = ZoneLoc(id, LocShape.CENTREPIECE_STRAIGHT, 0, x, z, 0)

    private fun server(dir: Path) = TestServer(dir, cycleMillis = 30) { crcs, millis ->
        val names = mapOf(
            BountyHunter.PORTAL to "Enter", BountyHunter.EXIT_PORTAL to "Enter", BountyHunter.COFFER to "Use",
            BountyHunter.ENTRANCE to "Enter", BountyHunter.EXIT to "Exit",
        )
        World(
            crcs,
            CollisionMap().apply {
                markLoaded(3140 shr 6, 3621 shr 6)
                for (sx in (3328 shr 6)..(3519 shr 6)) for (sz in (3968 shr 6)..(4159 shr 6)) markLoaded(sx, sz)
            },
            locTypes = LocTypes(names.mapValues { (id, op) -> LocType(id, "Portal", listOf(op, null, null, null, null), LocCollisionType(width = 1, length = 1, interactType = 0)) }),
            staticLocs = StaticLocs().apply {
                add(loc(BountyHunter.PORTAL, 3140, 3621))
                add(loc(BountyHunter.EXIT_PORTAL, 3423, 4063))
                add(loc(BountyHunter.COFFER, 3421, 4070))
                add(loc(BountyHunter.ENTRANCE, 3416, 4063))
                add(loc(BountyHunter.EXIT, 3413, 4063))
            },
            npcTypes = NpcTypes.of(trader), random = GameRandom(5),
            objTypes = ObjTypes.of(coins),
            npcSpawns = listOf(NpcSpawn(trader, 3419, 4065, wander = 0, source = "test")), cycleMillis = millis,
        )
    }

    private fun HeadlessClient.ready(x: Int, z: Int) {
        await("the login rebuild") { position }
        commandReply("keys on") { it == "Dialogue shows keys" }
        tele(x, z)
    }

    private fun HeadlessClient.tele(x: Int, z: Int) {
        command("tele $x $z 0")
        await("at $x, $z") { position?.takeIf { it == Coord(x, z, 0) } }
    }

    private fun HeadlessClient.message(text: String) = await(text) { messages().firstOrNull { it.text == text } }

    private fun HeadlessClient.coins(): Long = inventory(BACKPACK).filterNotNull().filter { it.id == coins.id }.sumOf { it.count.toLong() }

    private fun HeadlessClient.amount(count: Int) {
        await("the amount prompt") { clientScripts().lastOrNull { it.id == ScriptContext.MESLAYER_MODE7 } }
        resumeCount(count)
    }

    @Test
    fun `the Ferox portal wants combat level 32, and takes a player to the fort and back`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("abe").use { client ->
                client.ready(3140, 3620)
                client.locOp(BountyHunter.PORTAL, 3140, 3621, BountyHunter.ENTER)
                client.message("[${BountyHunterLines.PORTAL_LEVEL.key}]")
                assertEquals(Coord(3140, 3620, 0), client.position)

                client.command("setlevel all 40")
                client.await("combat 32") { Unit.takeIf { server.world.playerNamed("abe")!!.skills.combatLevel >= BountyHunter.MIN_COMBAT } }
                client.locOp(BountyHunter.PORTAL, 3140, 3621, BountyHunter.ENTER)
                client.await("in the fort") { client.position?.takeIf { it == Coord(BountyHunter.FORT.x, BountyHunter.FORT.z, 0) } }

                client.locOp(BountyHunter.EXIT_PORTAL, 3423, 4063, BountyHunter.ENTER)
                client.await("back at Ferox") { client.position?.takeIf { it == Coord(BountyHunter.FEROX.x, BountyHunter.FEROX.z, 0) } }
            }
        }
    }

    @Test
    fun `the coffer takes and gives coins, from its loc or the Emblem Trader, up to two million`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("bea").use { client ->
                client.ready(3421, 4069)
                val world = server.world
                val bea = world.playerNamed("bea")!!
                client.command("item ${coins.id} 50000")
                client.await("the coins") { Unit.takeIf { client.coins() == 50_000L } }

                client.locOp(BountyHunter.COFFER, 3421, 4070, BountyHunter.USE)
                client.awaitDialogue("the coffer") { it is DialogueView.Menu && BountyHunterLines.COFFER_TITLE.key in it.title }
                client.chooseOption(1)
                client.amount(40_000)
                client.await("deposited") { Unit.takeIf { BountyHunter.coffer(world, bea) == 40_000 } }
                assertEquals(10_000L, client.coins())

                val npc = world.npcs.all.first { it.type.id == BountyHunter.EMBLEM_TRADER }
                client.npcOp(npc.index, BountyHunter.TRADER_COFFER)
                client.awaitDialogue("the trader's question") { it is DialogueView.Chat && BountyHunterLines.COFFER_ASK.key in it.text }
                client.continueDialogue()
                client.awaitDialogue("the coffer") { it is DialogueView.Menu && BountyHunterLines.COFFER_TITLE.key in it.title }
                client.chooseOption(2)
                client.amount(5_000)
                client.await("withdrawn") { Unit.takeIf { client.coins() == 15_000L } }
                assertEquals(35_000, BountyHunter.coffer(world, bea))

                // Near the limit: only what fits goes in, and the rest stays in the backpack.
                BountyHunter.setCoffer(world, bea, BountyHunter.COFFER_MAX - 1_000)
                client.locOp(BountyHunter.COFFER, 3421, 4070, BountyHunter.USE)
                client.awaitDialogue("the coffer") { it is DialogueView.Menu && BountyHunterLines.COFFER_TITLE.key in it.title }
                client.chooseOption(1)
                client.amount(15_000)
                client.message("[${BountyHunterLines.COFFER_FULL.key}]")
                assertEquals(BountyHunter.COFFER_MAX, BountyHunter.coffer(world, bea))
                assertEquals(14_000L, client.coins())
            }
        }
    }

    @Test
    fun `an arena entrance wants the coffer's minimum, and puts the player somewhere in the arena`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("cal").use { client ->
                client.ready(3417, 4063)
                val world = server.world
                val cal = world.playerNamed("cal")!!
                client.command("setlevel all 40")
                client.await("combat 32") { Unit.takeIf { cal.skills.combatLevel >= BountyHunter.MIN_COMBAT } }
                val min = BountyHunter.minimum(cal.skills.combatLevel)
                assertEquals(30_000, min)

                BountyHunter.setCoffer(world, cal, min - 1)
                client.locOp(BountyHunter.ENTRANCE, 3416, 4063, BountyHunter.ENTER)
                client.message("[${BountyHunterLines.COFFER_LOW.key} minimum=30,000]")
                assertEquals(Coord(3417, 4063, 0), client.position)

                BountyHunter.setCoffer(world, cal, min)
                client.locOp(BountyHunter.ENTRANCE, 3416, 4063, BountyHunter.ENTER)
                val spawn = client.await("in the arena") {
                    client.position?.takeIf { p -> BountyHunter.SPAWNS.any { it.x == p.x && it.z == p.z } }
                }
                assertTrue(spawn.level == 0)

                client.tele(3412, 4063)
                // Tele Blocked, then hit by a player: the exit holds them (exploit review R71B-3).
                fun held(set: () -> Unit) {
                    val done = java.util.concurrent.CompletableFuture<Unit>()
                    world.npcScripts.later(1) { set(); done.complete(Unit) }
                    done.get(10, java.util.concurrent.TimeUnit.SECONDS)
                    val text = "[${BountyHunterLines.EXIT_COMBAT.key}]"
                    val before = client.messages().count { it.text == text }
                    client.locOp(BountyHunter.EXIT, 3413, 4063, BountyHunter.LEAVE)
                    client.await("held back") { Unit.takeIf { client.messages().count { it.text == text } > before } }
                    assertEquals(Coord(3412, 4063, 0), client.position)
                }
                held { cal.teleblockTicks = 100 }
                held { cal.teleblockTicks = 0; cal.attackedByPlayerTick = world.tick }
                val clear = java.util.concurrent.CompletableFuture<Unit>()
                world.npcScripts.later(1) { cal.attackedByPlayerTick = -1; clear.complete(Unit) }
                clear.get(10, java.util.concurrent.TimeUnit.SECONDS)
                client.locOp(BountyHunter.EXIT, 3413, 4063, BountyHunter.LEAVE)
                client.await("back in the fort") { client.position?.takeIf { it == Coord(3417, 4063, 0) } }
            }
        }
    }

    @Test
    fun `the coffer's minimum follows the Wiki's table`() {
        assertEquals(0, BountyHunter.minimum(31))
        assertEquals(30_000, BountyHunter.minimum(32))
        assertEquals(30_000, BountyHunter.minimum(60))
        assertEquals(50_000, BountyHunter.minimum(61))
        assertEquals(50_000, BountyHunter.minimum(88))
        assertEquals(100_000, BountyHunter.minimum(89))
        assertEquals(100_000, BountyHunter.minimum(110))
        assertEquals(150_000, BountyHunter.minimum(111))
        assertEquals(150_000, BountyHunter.minimum(126))
    }

    private companion object {
        const val BACKPACK = 93
    }
}
