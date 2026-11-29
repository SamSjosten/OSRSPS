package osrsps.testclient

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir
import osrsps.game.InvObj
import osrsps.game.InventoryTab
import osrsps.game.NpcType
import osrsps.game.NpcTypes
import osrsps.game.ObjType
import osrsps.game.ObjTypes
import osrsps.game.World
import osrsps.game.combat.Deaths
import osrsps.game.combat.Food
import osrsps.game.content.LootingBag
import osrsps.game.content.LootingBagLines
import osrsps.map.CollisionMap

/**
 * The looting bag, Wilderness step N12, through headless clients: Open and Close swap it; Deposit and items used on it
 * store only in the Wilderness and only tradeables; Check shows it; an open bag takes what is picked up; a PvM death
 * puts what it held in the grave, food too, and a PvP one gives it to the killer but the food; the odds are the Wiki's.
 */
class HeadlessLootingBagTest {
    private val grave = NpcType(Deaths.GRAVE, "Grave", ops = listOf("Check", null, "Loot", null, null))
    private val bagIops = listOf("Open", "Check", "Deposit", "Settings", "Destroy")
    private val bag = ObjType(LootingBag.ITEM, "Looting bag", iops = bagIops)
    private val open = ObjType(LootingBag.OPEN, "Looting bag", iops = listOf("Close") + bagIops.drop(1))
    private val rune = ObjType(554, "Fire rune", stackable = true, tradeable = true)
    private val lobster = ObjType(379, "Lobster", cost = 150, tradeable = true)
    private val book = ObjType(757, "Book")
    private val darts = ObjType(811, "Adamant dart", stackable = true, tradeable = true)
    private val blowpipe = ObjType(osrsps.game.combat.Blowpipe.EMPTY, "Toxic blowpipe (empty)", tradeable = true)

    // A stand-in Wilderness boss with group loot, combat 60: a bag 1 in 3 for its top damage dealer.
    private val boss = NpcType(BOSS, "Ice giant", ops = listOf(null, "Attack", null, null, null), combatLevel = 60, internalName = "icegiant", stats = osrsps.game.NpcStats(hitpoints = 100))

    private fun server(dir: Path) = TestServer(dir, cycleMillis = 30) { crcs, millis ->
        val map = CollisionMap().apply {
            markLoaded(3222 shr 6, 3218 shr 6)
            for (sz in (3456 shr 6)..(3967 shr 6)) markLoaded(3090 shr 6, sz)
        }
        World(
            crcs, map, objTypes = ObjTypes.of(bag, open, rune, lobster, book, blowpipe, darts), npcTypes = NpcTypes.of(grave, boss),
            foodList = mapOf(lobster.id to Food(lobster.id, "Lobster", 12)), cycleMillis = millis,
            npcCombat = osrsps.game.combat.NpcCombat.load(NpcTypes.of(grave, boss), osrsps.game.SeqNames.NONE),
        ).also { it.wildernessBosses.register(osrsps.game.content.WildernessBoss("test boss", setOf(BOSS), KILL_COUNT_VARP, group = true)) }
    }

    private fun HeadlessClient.slot(id: Int) = inventory(BACKPACK).indexOfFirst { it?.id == id }

    private fun HeadlessClient.iop(id: Int, iop: Int) = ifButton(InventoryTab.INTERFACE, InventoryTab.ITEMS, listOf(2, 3, 4, 6, 7)[iop - 1], slot(id), id)

    private fun HeadlessClient.use(id: Int, on: Int) = ifButtonT(InventoryTab.INTERFACE, InventoryTab.ITEMS, slot(id), id, InventoryTab.INTERFACE, InventoryTab.ITEMS, slot(on), on)

    private fun HeadlessClient.saw(key: String) = await(key) { messages().firstOrNull { it.text.startsWith("[$key") } }

    private fun HeadlessClient.tele(x: Int, z: Int) {
        command("tele $x $z 0")
        await("at $x, $z") { position?.takeIf { it == Coord(x, z, 0) } }
    }

    private fun HeadlessClient.ready(vararg commands: String) {
        await("the login rebuild") { position }
        commandReply("keys on") { it == "Dialogue shows keys" }
        for (command in commands) command(command)
        await("the items") { Unit.takeIf { inventory(BACKPACK).count { it != null } == commands.size } }
    }

    @Test
    fun `it opens and closes, stores tradeables in the Wilderness alone, and Check shows it`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ada").use { client ->
                client.ready("item ${LootingBag.ITEM}", "item 554 100", "item 757")
                val ada = server.world.playerNamed("ada")!!
                client.iop(LootingBag.ITEM, 1)
                client.await("opened") { Unit.takeIf { client.slot(LootingBag.OPEN) >= 0 } }
                client.iop(LootingBag.OPEN, 1)
                client.await("closed") { Unit.takeIf { client.slot(LootingBag.ITEM) >= 0 } }

                client.use(554, LootingBag.ITEM)
                client.saw(LootingBagLines.NOT_HERE.key)
                client.tele(3090, 3700)
                client.use(757, LootingBag.ITEM)
                client.saw(LootingBagLines.UNTRADEABLE.key)
                client.use(554, LootingBag.ITEM)
                client.awaitDialogue("how many") { it is DialogueView.Menu && LootingBagLines.HOW_MANY.key in it.title }
                client.chooseOption(2)
                client.await("five stored") { Unit.takeIf { ada.lootingBag.count(554) == 5L } }
                assertEquals(95, ada.inventory.count(554))

                client.iop(LootingBag.ITEM, 3)
                client.await("the backpack beside") { Unit.takeIf { LootingBag.INTERFACE in client.openInterfaces() } }
                client.ifButton(LootingBag.INTERFACE, LootingBag.ITEMS, 3, client.slot(554), 554)
                client.await("all stored") { Unit.takeIf { ada.lootingBag.count(554) == 100L } }
                assertEquals(0, ada.inventory.count(554))

                client.ifButton(LootingBag.INTERFACE, LootingBag.CLOSE, 1)
                client.await("closed") { Unit.takeIf { LootingBag.INTERFACE !in client.openInterfaces() } }
                client.iop(LootingBag.ITEM, 2)
                client.await("the bag shown") { client.inventory(LootingBag.INV).firstOrNull()?.takeIf { it.id == 554 && it.count == 100 } }
            }
        }
    }

    @Test
    fun `an open bag takes what is picked up in the Wilderness`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("bea").use { client ->
                client.ready("item ${LootingBag.OPEN}")
                client.tele(3090, 3700)
                val world = server.world
                val bea = world.playerNamed("bea")!!
                world.groundObjs.addPublic(lobster, 1, 3090, 3700, 0)
                client.objOp(lobster.id, 3090, 3700, 3)
                client.await("in the bag") { Unit.takeIf { bea.lootingBag.count(lobster.id) == 1L } }
                assertEquals(0, bea.inventory.count(lobster.id))
            }
        }
    }

    @Test
    fun `Destroy asks first, and in the Wilderness what it held goes down for everyone but the food`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("dee").use { client ->
                client.ready("item ${LootingBag.ITEM}")
                client.tele(3090, 3700)
                val world = server.world
                val dee = world.playerNamed("dee")!!
                dee.lootingBag.add(rune, 50)
                dee.lootingBag.add(lobster, 1)
                client.iop(LootingBag.ITEM, 5)
                client.awaitDialogue("the warning") { it is DialogueView.Menu && LootingBagLines.DESTROY_FULL.key in it.title }
                client.chooseOption(2)
                client.awaitTicks(2)
                assertTrue(client.slot(LootingBag.ITEM) >= 0, "kept on No")
                assertEquals(50, dee.lootingBag.count(554))

                client.iop(LootingBag.ITEM, 5)
                client.awaitDialogue("the warning again") { it is DialogueView.Menu && LootingBagLines.DESTROY_FULL.key in it.title }
                client.chooseOption(1)
                client.await("the bag gone") { Unit.takeIf { client.slot(LootingBag.ITEM) < 0 } }
                assertTrue(dee.lootingBag.isEmpty())
                val floor = client.await("the runes down") { world.groundObjs.visibleAt(dee, 3090, 3700, 0).takeIf { it.any { o -> o.id == 554 } } }
                assertTrue(floor.none { it.id == lobster.id }, "the food is gone: $floor")
                // Still hers as they lie, so another's pickup saves her first (Codex review on #1105).
                assertEquals(dee.saveKey, floor.first { it.id == 554 }.droppedBy)
                // For everyone from the start: another player sees them.
                server.login("eli").use { other ->
                    other.await("the login rebuild") { other.position }
                    other.tele(3090, 3701)
                    val eli = world.playerNamed("eli")!!
                    other.await("eli sees the runes") { world.groundObjs.visibleAt(eli, 3090, 3700, 0).firstOrNull { it.id == 554 } }
                }
            }
        }
    }

    @Test
    fun `Destroy outside the Wilderness leaves nothing`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("fio").use { client ->
                client.ready("item ${LootingBag.ITEM}")
                val world = server.world
                val fio = world.playerNamed("fio")!!
                fio.lootingBag.add(rune, 50)
                val at = client.position!!
                client.iop(LootingBag.ITEM, 5)
                client.awaitDialogue("the warning") { it is DialogueView.Menu && LootingBagLines.DESTROY_FULL.key in it.title }
                client.chooseOption(1)
                client.await("the bag gone") { Unit.takeIf { client.slot(LootingBag.ITEM) < 0 } }
                assertTrue(fio.lootingBag.isEmpty())
                client.awaitTicks(2)
                assertTrue(world.groundObjs.visibleAt(fio, at.x, at.z, 0).none { it.id == 554 }, "nothing to pick back up")
            }
        }
    }

    @Test
    fun `a Wilderness boss with group loot drops a bag for its top damage dealer`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("gil").use { client ->
                client.ready()
                client.tele(3090, 3700)
                client.commandReply("god") { it.startsWith("You can") }
                val world = server.world
                val gil = world.playerNamed("gil")!!
                // 1 in 3 a kill: on the seeded world one comes within a few, and none after it while gil owns one.
                var kills = 0
                while (world.groundObjs.visibleAt(gil, 3091, 3700, 0).none { it.id == LootingBag.ITEM }) {
                    check(++kills <= 30) { "no bag in 30 kills" }
                    val index = client.commandReply("wboss test boss") { it.startsWith("Spawned Ice giant") }.substringAfter("#").substringBefore(" ").toInt()
                    client.commandReply("hit 60 $index") { it.startsWith("Hit Ice giant") }
                    client.commandReply("kill $index") { it.startsWith("Killed") }
                    client.await("the loot down") { Unit.takeIf { world.npcs.all.none { it.index == index && it.type.id == BOSS } } }
                    client.awaitTicks(8)
                }
                val bags = world.groundObjs.visibleAt(gil, 3091, 3700, 0).filter { it.id == LootingBag.ITEM }
                assertEquals(1, bags.size)
                assertEquals(gil.saveKey, bags.single().owner, "the top damage dealer's")
            }
        }
    }

    @Test
    fun `a Wilderness PvM death puts what it held in the grave, but not the food`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("cal").use { client ->
                client.ready("item ${LootingBag.ITEM}")
                client.tele(3090, 3700)
                val world = server.world
                val cal = world.playerNamed("cal")!!
                cal.lootingBag.add(rune, 50)
                cal.lootingBag.add(lobster, 1)
                // A blowpipe in the bag takes its darts with it (exploit review R72B-1).
                cal.lootingBag.add(blowpipe, 1)
                cal.charges[osrsps.game.combat.Blowpipe.DART_TYPE] = 811
                cal.charges[osrsps.game.combat.Blowpipe.DARTS] = 100
                client.commandReply("hit 99 me") { it.startsWith("Hit yourself") }
                client.await("the grave") { world.deaths.graveOf(cal) }
                client.await("respawned") { Unit.takeIf { !cal.dead } }
                val held = world.deaths.graveOf(cal)!!.items.contents().map { it.second }
                assertTrue(InvObj(554, 50) in held, "$held")
                assertTrue(InvObj(811, 100) in held, "the bagged blowpipe's darts: $held")
                assertEquals(0, cal.charges[osrsps.game.combat.Blowpipe.DARTS], "not kept")
                // Food, potions and phoenix necklaces are deleted in a Wilderness death (R65X-1), from the bag too.
                assertTrue(held.none { it.id == 379 }, "$held")
                assertTrue(held.none { it.id in LootingBag.BAGS }, "the bag itself is gone")
                assertTrue(cal.lootingBag.isEmpty())
                assertEquals(0, cal.inventory.count(LootingBag.ITEM))
            }
        }
    }

    @Test
    fun `a PvP killer gets what it held but the food`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("dee").use { killer ->
                server.login("eli").use { victim ->
                    killer.ready()
                    victim.ready("item ${LootingBag.ITEM}")
                    killer.tele(3091, 3700)
                    victim.tele(3090, 3700)
                    val world = server.world
                    val dee = world.playerNamed("dee")!!
                    val eli = world.playerNamed("eli")!!
                    eli.lootingBag.add(rune, 50)
                    eli.lootingBag.add(lobster, 1)
                    world.pvpCombat.dealtBy(eli, dee, 5, world.tick)
                    victim.commandReply("hit 99 me") { it.startsWith("Hit yourself") }
                    val loot = killer.await("the loot for dee") {
                        world.groundObjs.visibleAt(dee, 3090, 3700, 0).takeIf { it.any { obj -> obj.id == 554 } }
                    }
                    assertTrue(loot.none { it.id == lobster.id || it.id in LootingBag.BAGS }, "${loot.map { it.id }}")
                    assertTrue(eli.lootingBag.isEmpty())
                }
            }
        }
    }

    @Test
    fun `the odds follow the Wiki`() {
        assertEquals(10, LootingBag.chance(1), "1 in 15")
        assertEquals(30, LootingBag.chance(30))
        assertEquals(50, LootingBag.chance(50), "1 in 3")
        assertEquals(50, LootingBag.chance(300))
    }

    private companion object {
        const val BOSS = 2098
        const val KILL_COUNT_VARP = 5_000
        const val BACKPACK = 93
    }
}
