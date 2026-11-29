package osrsps.testclient

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir
import osrsps.game.InventoryTab
import osrsps.game.NpcType
import osrsps.game.NpcTypes
import osrsps.game.ObjType
import osrsps.game.ObjTypes
import osrsps.game.World
import osrsps.game.content.BountyHunter
import osrsps.game.content.BountyHunterRewards
import osrsps.game.content.BountyHunterTargets
import osrsps.game.content.BountyHunterTrader
import osrsps.game.content.BountyHunterTraderLines
import osrsps.game.npc.NpcSpawn
import osrsps.game.shop.OmnishopCurrency
import osrsps.game.shop.OmnishopScreen
import osrsps.game.shop.OmnishopStock
import osrsps.game.shop.OmnishopType
import osrsps.game.shop.Omnishops
import osrsps.map.CollisionMap
import osrsps.game.InvObj as GameObj

/**
 * Bounty Hunter, step N9, through the headless client: the crater's Emblem Trader sets the target range, opens the
 * Bounty Hunter Store on Rewards, and buys every esoteric emblem, backpack and bank, for its points.
 */
class HeadlessBountyHunterTraderTest {
    private val trader = NpcType(BountyHunter.EMBLEM_TRADER, "Emblem Trader", ops = listOf("Talk-to", null, "Rewards", "Coffer", "Skull"))
    private val emblems = BountyHunterRewards.EMBLEMS.mapIndexed { i, id -> ObjType(id, "Esoteric emblem (tier ${i + 1})") }
    private val shop = OmnishopType(
        BountyHunterTrader.SHOP, "Bounty Hunter Store", -1, OmnishopCurrency(2466, -1, "BH Point", "BH Points"),
        listOf(OmnishopStock(1, emblems[0].id, 2)), listOf(1, 5, 10, 50),
    )

    private fun server(dir: Path) = TestServer(dir, cycleMillis = 30) { crcs, millis ->
        World(
            crcs, CollisionMap().apply { markLoaded(3419 shr 6, 4065 shr 6) },
            npcTypes = NpcTypes.of(trader), objTypes = ObjTypes.of(*emblems.toTypedArray()),
            npcSpawns = listOf(NpcSpawn(trader, 3419, 4065, wander = 0, source = "test")),
            omnishops = Omnishops(mapOf(shop.row to shop)), cycleMillis = millis,
        )
    }

    private fun HeadlessClient.ready() {
        await("the login rebuild") { position }
        commandReply("keys on") { it == "Dialogue shows keys" }
        command("tele 3421 4065 0")
        await("there") { position?.takeIf { it == Coord(3421, 4065, 0) } }
    }

    private fun HeadlessClient.chat(key: String) {
        awaitDialogue(key) { it is DialogueView.Chat && key in it.text }
        continueDialogue()
    }

    @Test
    fun `he sets the target range and opens the store`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ida").use { client ->
                client.ready()
                val world = server.world
                val ida = world.playerNamed("ida")!!
                val npc = world.npcs.all.first { it.type.id == BountyHunter.EMBLEM_TRADER }
                client.npcOp(npc.index, BountyHunterTrader.TALK_TO)
                client.chat(BountyHunterTraderLines.GREETING.key)
                client.awaitDialogue("the menu") { it is DialogueView.Menu && it.options.any { o -> BountyHunterTraderLines.RANGE_ASK.key in o } }
                client.chooseOption(2)
                client.chat(BountyHunterTraderLines.RANGE_ASK.key)
                client.chat("${BountyHunterTraderLines.RANGE_NOW.key} levels=5")
                client.awaitDialogue("the range menu") { it is DialogueView.Menu && BountyHunterTraderLines.RANGE_TITLE.key in it.title }
                client.chooseOption(2)
                client.chat("${BountyHunterTraderLines.RANGE_SET.key} levels=10")
                assertEquals(10, BountyHunterTargets.range(world, ida))

                client.npcOp(npc.index, BountyHunterTrader.REWARDS)
                client.await("the store") { Unit.takeIf { OmnishopScreen.MAIN in client.openInterfaces() } }
            }
        }
    }

    @Test
    fun `he buys every esoteric emblem, backpack and bank, for its points`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("jon").use { client ->
                client.ready()
                val world = server.world
                val jon = world.playerNamed("jon")!!
                client.command("item ${BountyHunterRewards.EMBLEMS[2]}")
                client.await("tier 3") { client.inventory(BACKPACK).filterNotNull().takeIf { it.isNotEmpty() } }
                jon.bank[0] = GameObj(BountyHunterRewards.EMBLEMS[9], 1)
                val npc = world.npcs.all.first { it.type.id == BountyHunter.EMBLEM_TRADER }
                val slot = client.inventory(BACKPACK).indexOfFirst { it?.id == BountyHunterRewards.EMBLEMS[2] }
                client.npcTarget(npc.index, InventoryTab.INTERFACE, InventoryTab.ITEMS, slot, BountyHunterRewards.EMBLEMS[2])
                client.awaitDialogue("sell?") { it is DialogueView.Menu && BountyHunterTraderLines.SELL_TITLE.key in it.title }
                client.chooseOption(1)
                client.await("sold") { Unit.takeIf { BountyHunterRewards.points(jon) == 7 + 56 } }
                assertTrue(jon.inventory.contents().none { it.second.id in BountyHunterRewards.EMBLEMS })
                assertEquals(0L, jon.bank.count(BountyHunterRewards.EMBLEMS[9]))

                // A sale that would pass the points' limit takes nothing and keeps the balance (Codex review on #1101).
                jon.bank[1] = GameObj(BountyHunterRewards.EMBLEMS[9], 1)
                BountyHunterRewards.setPoints(jon, Int.MAX_VALUE - 10)
                client.npcOp(npc.index, BountyHunterTrader.TALK_TO)
                client.awaitDialogue("sell again?") { it is DialogueView.Menu && BountyHunterTraderLines.SELL_TITLE.key in it.title }
                client.chooseOption(1)
                client.awaitTicks(3)
                assertEquals(Int.MAX_VALUE - 10, BountyHunterRewards.points(jon))
                assertEquals(1L, jon.bank.count(BountyHunterRewards.EMBLEMS[9]))
            }
        }
    }

    private companion object {
        const val BACKPACK = 93
    }
}
