package osrsps.testclient

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir
import osrsps.game.Inventory
import osrsps.game.NpcType
import osrsps.game.NpcTypes
import osrsps.game.ObjType
import osrsps.game.ObjTypes
import osrsps.game.World
import osrsps.game.content.KaramjaShips
import osrsps.game.content.ShiloPeople
import osrsps.game.content.ShiloTravel
import osrsps.game.loc.LocType
import osrsps.game.loc.LocTypes
import osrsps.game.loc.StaticLocs
import osrsps.game.npc.NpcSpawn
import osrsps.game.zone.ZoneLoc
import osrsps.map.CollisionMap
import osrsps.map.LocCollisionType
import osrsps.map.LocShape

/**
 * Karamja step K4.3c through the headless client: Hajedy's ride to Shilo Village for 5% of the coins held, Vigroy's
 * Pay-fare refused and then taken, the travel cart's Board turned down, and Captain Shanks selling a ticket and sailing
 * to Port Sarim (losing the rum) and taking one to Port Khazard. test-runner/examples/shilo-village-travel.json does the
 * same on the real map.
 */
class HeadlessShiloTravelTest {
    private val driverOps = listOf("Talk-to", null, "Pay-fare", null, null)
    private val hajedy = NpcType(ShiloTravel.HAJEDY, "Hajedy", ops = driverOps, internalName = "brimhavencartdriver")
    private val vigroy = NpcType(ShiloTravel.VIGROY, "Vigroy", ops = driverOps, internalName = "shilocartdriver")
    private val shanks = NpcType(ShiloTravel.SHANKS, "Captain Shanks", ops = listOf("Talk-to", null, null, null, null), internalName = "captain_shanks")

    private fun server(dir: Path) = TestServer(dir, cycleMillis = 30) { crcs, millis ->
        val ids = listOf(COINS, ShiloPeople.SHIP_TICKET) + KaramjaShips.RUM
        val objs = arrayOfNulls<ObjType>(ids.max() + 1)
        for (id in ids) objs[id] = ObjType(id, "Obj $id", stackable = id == COINS)
        World(
            crcs,
            CollisionMap().apply {
                for ((x, z) in listOf(2780 to 3212, 2834 to 2953, 2763 to 2961, 3029 to 3217, 2674 to 3147)) markLoaded(x shr 6, z shr 6)
            },
            objTypes = ObjTypes(objs),
            npcTypes = NpcTypes.of(hajedy, vigroy, shanks),
            npcSpawns = listOf(
                NpcSpawn(hajedy, 2779, 3211, wander = 0, source = "test"),
                NpcSpawn(vigroy, 2834, 2954, wander = 0, source = "test"),
                NpcSpawn(shanks, 2763, 2961, level = 1, wander = 0, source = "test"),
            ),
            locTypes = LocTypes(
                mapOf(
                    ShiloTravel.BRIMHAVEN_CART to LocType(
                        ShiloTravel.BRIMHAVEN_CART, "Travel cart", listOf(null, "Board", "Pay-fare", null, null), LocCollisionType(width = 1, length = 1),
                    ),
                ),
            ),
            staticLocs = StaticLocs().apply { add(ZoneLoc(ShiloTravel.BRIMHAVEN_CART, LocShape.CENTREPIECE_STRAIGHT, 0, CART_X, CART_Z, 0)) },
            cycleMillis = millis,
        )
    }

    private fun HeadlessClient.count(id: Int) = inventory(Inventory.INV).filterNotNull().filter { it.id == id }.sumOf { it.count.toLong() }

    private fun HeadlessClient.give(id: Int, count: Int) {
        val before = count(id)
        command("item $id $count")
        await("$count of $id") { if (count(id) == before + count) Unit else null }
    }

    private fun HeadlessClient.tele(x: Int, z: Int, level: Int = 0) {
        command("tele $x $z $level")
        at(x, z, level)
    }

    private fun HeadlessClient.at(x: Int, z: Int, level: Int = 0) = await("at $x, $z, $level") { position?.takeIf { it == Coord(x, z, level) } }

    private fun HeadlessClient.chat(text: String) =
        awaitDialogue(text) { it is DialogueView.Chat && it.text == text }.also { continueDialogue() }

    private fun HeadlessClient.menu(): DialogueView.Menu = awaitDialogue("a menu") { it is DialogueView.Menu } as DialogueView.Menu

    private fun HeadlessClient.box(key: String) =
        awaitDialogue(key) { it is DialogueView.Message && it.text == "[$key]" }.also { continueDialogue() }

    private fun HeadlessClient.message(text: String) = await(text) { messages().firstOrNull { it.text == text } }

    private fun HeadlessClient.closed() = await("the dialogue to close") { if (dialogueView == null) Unit else null }

    private fun HeadlessClient.npcIndex(id: Int) = await("NPC $id in view") { npcs().firstOrNull { it.id == id } }.index

    @Test
    fun `the carts take a fare of 5 percent or 200, and Captain Shanks sails to Port Sarim and Port Khazard`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ada").use { client ->
                client.await("the login rebuild") { client.position }
                client.commandReply("keys on") { it == "Dialogue shows keys" }

                // Hajedy, with 1,000 coins: 50 for the ride.
                client.tele(2780, 3212)
                client.give(COINS, 1_000)
                // Closing the dialogue at the setting-off message costs nothing and goes nowhere.
                client.npcOp(client.npcIndex(ShiloTravel.HAJEDY), ShiloTravel.TALK_TO)
                client.chat("[hajedy.offer coins=50]")
                client.menu()
                client.chooseOption(1)
                client.chat("[hajedy.yes]")
                client.awaitDialogue("hajedy.sets_off") { it is DialogueView.Message && it.text == "[hajedy.sets_off]" }
                client.closeModal()
                client.closed()
                client.awaitTicks(2)
                assertEquals(1_000L, client.count(COINS))
                client.npcOp(client.npcIndex(ShiloTravel.HAJEDY), ShiloTravel.TALK_TO)
                client.chat("[hajedy.offer coins=50]")
                client.menu()
                client.chooseOption(1)
                client.chat("[hajedy.yes]")
                client.box("hajedy.sets_off")
                client.at(ShiloTravel.TO_SHILO.x, ShiloTravel.TO_SHILO.z)
                client.box("hajedy.arrives")
                client.closed()
                assertEquals(950L, client.count(COINS))

                // Vigroy's Pay-fare: 200 with too few, refused; with enough, straight to Brimhaven.
                client.command("empty")
                client.await("no coins") { if (client.count(COINS) == 0L) Unit else null }
                client.give(COINS, 150)
                client.npcOp(client.npcIndex(ShiloTravel.VIGROY), ShiloTravel.PAY_FARE)
                client.chat("[vigroy.not_enough]")
                client.closed()
                client.give(COINS, 60)
                client.npcOp(client.npcIndex(ShiloTravel.VIGROY), ShiloTravel.PAY_FARE)
                client.at(ShiloTravel.TO_BRIMHAVEN.x, ShiloTravel.TO_BRIMHAVEN.z)
                client.message("[hajedy.tired]")
                assertEquals(10L, client.count(COINS))

                // The cart's Board talks as Hajedy: turned down, with the 10-coin floor.
                client.locOp(ShiloTravel.BRIMHAVEN_CART, CART_X, CART_Z, ShiloTravel.BOARD)
                client.chat("[hajedy.offer coins=10]")
                client.menu()
                client.chooseOption(2)
                client.chat("[hajedy.no]")
                client.chat("[hajedy.let_me_know]")
                client.closed()
                assertEquals(ShiloTravel.TO_BRIMHAVEN.x, client.position!!.x)

                // Captain Shanks: a ticket bought for 20 to 50 coins, then Port Sarim, losing the rum.
                client.give(COINS, 90)
                client.give(KaramjaShips.RUM[0], 1)
                client.tele(2763, 2960, 1)
                client.npcOp(client.npcIndex(ShiloTravel.SHANKS), ShiloTravel.TALK_TO)
                client.chat("[captain_shanks.hello]")
                val offer = client.awaitDialogue("the ticket offer") { it is DialogueView.Chat && it.text.startsWith("[captain_shanks.no_ticket") }
                val price = Regex("coins=(\\d+)").find((offer as DialogueView.Chat).text)!!.groupValues[1].toInt()
                assertTrue(price in ShiloTravel.MIN_TICKET..ShiloTravel.MAX_TICKET, "price $price")
                client.continueDialogue()
                assertEquals("[captain_shanks.buy_title coins=$price]", client.menu().title)
                client.chooseOption(1)
                client.chat("[captain_shanks.buy]")
                client.chat("[captain_shanks.good_deal]")
                client.chat("[captain_shanks.sail_anywhere]")
                client.menu()
                client.chooseOption(2)
                client.chat("[captain_shanks.sarim]")
                client.chat("[captain_shanks.take_ticket]")
                client.at(ShiloTravel.PORT_SARIM.x, ShiloTravel.PORT_SARIM.z)
                client.box("captain_shanks.arrive_sarim")
                client.closed()
                client.message("[captain_shanks.rum_lost]")
                assertEquals(100L - price, client.count(COINS))
                assertEquals(0L, client.count(ShiloPeople.SHIP_TICKET))
                assertEquals(0L, client.count(KaramjaShips.RUM[0]))

                // With a ticket from Seravel: straight to where to, and Port Khazard.
                client.give(ShiloPeople.SHIP_TICKET, 1)
                client.tele(2763, 2960, 1)
                client.npcOp(client.npcIndex(ShiloTravel.SHANKS), ShiloTravel.TALK_TO)
                client.chat("[captain_shanks.hello]")
                client.chat("[captain_shanks.where]")
                client.menu()
                client.chooseOption(1)
                client.chat("[captain_shanks.khazard]")
                client.chat("[captain_shanks.take_ticket]")
                client.at(ShiloTravel.PORT_KHAZARD.x, ShiloTravel.PORT_KHAZARD.z)
                client.box("captain_shanks.arrive_khazard")
                client.closed()
                assertEquals(0L, client.count(ShiloPeople.SHIP_TICKET))
                assertEquals(100L - price, client.count(COINS))
            }
        }
    }

    private companion object {
        const val COINS = 995
        const val CART_X = 2781
        const val CART_Z = 3212
    }
}
