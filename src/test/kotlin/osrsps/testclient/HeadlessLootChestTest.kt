package osrsps.testclient

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir
import osrsps.game.GameRandom
import osrsps.game.InventoryTab
import osrsps.game.NpcType
import osrsps.game.NpcTypes
import osrsps.game.ObjType
import osrsps.game.ObjTypes
import osrsps.game.SettingsSide
import osrsps.game.VarTypes
import osrsps.game.VarbitType
import osrsps.game.World
import osrsps.game.content.LootChest
import osrsps.game.content.LootChestLines
import osrsps.game.content.LootKeys
import osrsps.game.content.Skully
import osrsps.game.content.SkullyLines
import osrsps.game.loc.LocType
import osrsps.game.loc.LocTypes
import osrsps.game.loc.StaticLocs
import osrsps.game.npc.NpcSpawn
import osrsps.game.zone.ZoneLoc
import osrsps.map.CollisionMap
import osrsps.map.LocCollisionType
import osrsps.map.LocShape
import osrsps.game.InvObj as GameObj

/**
 * Loot keys, step N3, through the headless client: the Loot Chest's window takes, banks and destroys a key's loot, a
 * key goes once its loot is out and counts as claimed when some of it was taken; an Ironman can't take; with no keys
 * Skully or a message says so; and a key's Check and Destroy, which the Wilderness refuses over a million.
 */
class HeadlessLootChestTest {
    private val skully = NpcType(Skully.ID, "Skully", ops = listOf("Talk-to", null, "Value", "Settings", null))
    private val coins = ObjType(995, "Coins", cost = 1, stackable = true)
    private val sword = ObjType(1277, "Bronze sword", cost = 26, tradeable = true)
    private val lobster = ObjType(379, "Lobster", cost = 150, tradeable = true)
    private val whip = ObjType(4151, "Abyssal whip", cost = 3_000_000, tradeable = true)
    private val keys = (0 until LootKeys.MAX).map { ObjType(LootKeys.KEY0 + it, "Loot key", iops = listOf(null, "Check", null, null, "Destroy")) }

    private fun server(dir: Path) = TestServer(dir, cycleMillis = 30) { crcs, millis ->
        World(
            crcs,
            CollisionMap().apply {
                markLoaded(3138 shr 6, 3626 shr 6)
                markLoaded(3168 shr 6, 3499 shr 6)
                markLoaded(3090 shr 6, 3700 shr 6)
            },
            locTypes = LocTypes(
                listOf(LootChest.CHEST, LootChest.CHEST_GE).associateWith { LocType(it, "Loot Chest", listOf("Loot", null, null, null, null), LocCollisionType(width = 1, length = 1, interactType = 0)) },
            ),
            staticLocs = StaticLocs().apply {
                add(ZoneLoc(LootChest.CHEST, LocShape.CENTREPIECE_STRAIGHT, 0, 3138, 3626, 0))
                add(ZoneLoc(LootChest.CHEST_GE, LocShape.CENTREPIECE_STRAIGHT, 0, 3168, 3499, 0))
            },
            varTypes = VarTypes(
                VARPS,
                mapOf(
                    LootChest.VARBIT_TAB to VarbitType(DEADMAN_LOOT, 0, 2),
                    LootChest.VARBIT_NOTES to VarbitType(DEADMAN_LOOT, 31, 31),
                    LootChest.VARBIT_HAS_LOOT to VarbitType(MILLCHECK, 11, 11),
                    SettingsSide.VARBIT_IRONMAN to VarbitType(IRON, 3, 5),
                ),
            ),
            npcTypes = NpcTypes.of(skully), random = GameRandom(3),
            objTypes = ObjTypes.of(coins, sword, lobster, whip, *keys.toTypedArray()),
            npcSpawns = listOf(NpcSpawn(skully, 3139, 3627, wander = 0, source = "test")), cycleMillis = millis,
        )
    }

    private fun HeadlessClient.held(): List<InvObj> = inventory(BACKPACK).filterNotNull()

    private fun HeadlessClient.ready(x: Int, z: Int) {
        await("the login rebuild") { position }
        commandReply("keys on") { it == "Dialogue shows keys" }
        command("tele $x $z 0")
        await("there") { position?.takeIf { it == Coord(x, z, 0) } }
    }

    private fun HeadlessClient.giveKey(index: Int) {
        val before = held().size
        command("item ${LootKeys.KEY0 + index}")
        await("key $index") { held().takeIf { it.size == before + 1 } }
    }

    private fun HeadlessClient.message(text: String) = await(text) { messages().firstOrNull { it.text == text } }

    @Test
    fun `the chest takes, banks and destroys a key's loot, and the key goes once it's empty`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("abe").use { client ->
                client.ready(3138, 3625)
                val world = server.world
                val abe = world.playerNamed("abe")!!
                client.giveKey(0)
                client.giveKey(2)
                abe.lootKeys[0][0] = GameObj(sword.id, 1)
                abe.lootKeys[0][1] = GameObj(coins.id, 1_000)
                abe.lootKeys[2][0] = GameObj(lobster.id, 1)
                abe.lootKeys[2][1] = GameObj(sword.id, 1)

                client.locOp(LootChest.CHEST, 3138, 3626, LootChest.LOOT)
                client.await("the window") { Unit.takeIf { LootChest.ID in client.openInterfaces() } }
                client.await("key 0's loot sent") { client.inventory(LootKeys.INV0).filterNotNull().takeIf { it.size == 2 } }
                client.await("the chest open") { Unit.takeIf { abe.vars.getVarbit(LootChest.VARBIT_HAS_LOOT) == 1 } }

                // Take the sword, then Take-All the coins: the key is empty, gone, and claimed; the window turns to key 2.
                client.ifButton(LootChest.ID, LootChest.ITEMS, 1, 0, sword.id)
                client.await("the sword") { client.held().takeIf { InvObj(sword.id, 1) in it } }
                client.ifButton(LootChest.ID, LootChest.ITEMS, 5, 1, coins.id)
                client.await("key 0 gone") { client.held().takeIf { it.none { obj -> obj.id == LootKeys.KEY0 } } }
                assertTrue(client.held().contains(InvObj(coins.id, 1_000)))
                val vars = world.customVars
                assertEquals(1, abe.vars[vars.lootKeysClaimedVarp])
                val prices = world.itemPrices
                assertEquals(prices.deathValue(sword) + 1_000 * prices.deathValue(coins), abe.vars[vars.lootValueClaimedVarp].toLong())
                assertEquals(2, abe.vars.getVarbit(LootChest.VARBIT_TAB))

                // Bank-All the lobster from key 2, then Destroy the rest: destroyed, the key gone, still one claimed.
                client.ifButton(LootChest.ID, LootChest.ITEMS, 7, 2 * LootKeys.CAPACITY, lobster.id)
                client.await("the lobster banked") { Unit.takeIf { abe.bank.count(lobster.id) == 1L } }
                client.ifButton(LootChest.ID, LootChest.DESTROY_CONFIRM, 1)
                client.await("key 2 gone") { client.held().takeIf { it.none { obj -> LootKeys.isKey(obj.id) } } }
                assertTrue(abe.lootKeys.all { it.isEmpty() })
                assertEquals(prices.deathValue(sword), abe.vars[vars.lootValueDestroyedVarp].toLong())
                assertEquals(2, abe.vars[vars.lootKeysClaimedVarp], "some of key 2 was banked, so it counts too")
                assertEquals(0, abe.vars.getVarbit(LootChest.VARBIT_HAS_LOOT))
            }
        }
    }

    @Test
    fun `an amount typed after the key has gone takes nothing`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ash").use { client ->
                client.ready(3138, 3625)
                val world = server.world
                val ash = world.playerNamed("ash")!!
                client.giveKey(0)
                ash.lootKeys[0][0] = GameObj(sword.id, 1)
                client.locOp(LootChest.CHEST, 3138, 3626, LootChest.LOOT)
                client.await("the window") { Unit.takeIf { LootChest.ID in client.openInterfaces() } }
                client.await("key 0's loot sent") { client.inventory(LootKeys.INV0).filterNotNull().takeIf { it.isNotEmpty() } }
                // Take-X, and while the prompt is up the key leaves the backpack (exploit review R71A-2).
                client.ifButton(LootChest.ID, LootChest.ITEMS, 4, 0, sword.id)
                client.awaitTicks(2)
                val gone = java.util.concurrent.CompletableFuture<Unit>()
                world.npcScripts.later(1) {
                    ash.inventory.contents().first { LootKeys.isKey(it.second.id) }.let { ash.inventory.remove(it.first, 1) }
                    gone.complete(Unit)
                }
                gone.get(10, java.util.concurrent.TimeUnit.SECONDS)
                client.resumeCount(1)
                client.awaitTicks(3)
                assertTrue(client.held().none { it.id == sword.id }, "nothing taken: ${client.held()}")
                assertEquals(sword.id, ash.lootKeys[0][0]?.id)
            }
        }
    }

    @Test
    fun `an Ironman can look but not take`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("bea").use { client ->
                client.ready(3138, 3625)
                val bea = server.world.playerNamed("bea")!!
                bea.vars.setVarbit(SettingsSide.VARBIT_IRONMAN, 1)
                client.giveKey(0)
                bea.lootKeys[0][0] = GameObj(sword.id, 1)
                client.locOp(LootChest.CHEST, 3138, 3626, LootChest.LOOT)
                client.await("the window") { Unit.takeIf { LootChest.ID in client.openInterfaces() } }
                client.ifButton(LootChest.ID, LootChest.ITEMS, 5, 0, sword.id)
                client.message("[${LootChestLines.IRONMAN.key}]")
                assertEquals(listOf(GameObj(sword.id, 1)), LootKeys.loot(bea, 0))
                client.ifButton(LootChest.ID, LootChest.WITHDRAW_BANK, 1)
                client.awaitTicks(2)
                assertEquals(0L, bea.bank.count(sword.id))
            }
        }
    }

    @Test
    fun `with no keys Skully says so at Ferox Enclave, and a message anywhere else`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("cal").use { client ->
                client.ready(3138, 3625)
                val world = server.world
                val cal = world.playerNamed("cal")!!
                client.locOp(LootChest.CHEST, 3138, 3626, LootChest.LOOT)
                client.awaitDialogue("not bought") { it is DialogueView.Chat && SkullyLines.NOT_BOUGHT.key in it.text }
                client.continueDialogue()
                client.await("the talk over") { Unit.takeIf { client.dialogueView == null } }
                cal.vars[world.customVars.lootKeysVarp] = 1
                client.locOp(LootChest.CHEST, 3138, 3626, LootChest.LOOT)
                client.awaitDialogue("no keys") { it is DialogueView.Chat && LootChestLines.SKULLY_NO_KEYS.key in it.text }
                client.continueDialogue()
                client.command("tele 3168 3498 0")
                client.await("at the Grand Exchange") { client.position?.takeIf { it == Coord(3168, 3498, 0) } }
                client.locOp(LootChest.CHEST_GE, 3168, 3499, LootChest.LOOT)
                client.message("[${LootChestLines.NO_KEYS.key}]")
            }
        }
    }

    @Test
    fun `a key's Check gives its worth, and Destroy needs a safe place over a million`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("dee").use { client ->
                client.ready(3138, 3625)
                val world = server.world
                val dee = world.playerNamed("dee")!!
                client.giveKey(1)
                dee.lootKeys[1][0] = GameObj(whip.id, 1)
                val worth = world.itemPrices.deathValue(whip)
                assertTrue(worth > LootChest.DESTROY_LIMIT)
                val slot = client.inventory(BACKPACK).indexOfFirst { it?.id == LootKeys.KEY0 + 1 }
                client.ifButton(InventoryTab.INTERFACE, InventoryTab.ITEMS, 3, slot, LootKeys.KEY0 + 1)
                client.message("[${LootChestLines.CHECK.key} value=${Skully.number(worth)}]")

                client.command("tele 3090 3700 0")
                client.await("in the Wilderness") { client.position?.takeIf { it == Coord(3090, 3700, 0) } }
                client.ifButton(InventoryTab.INTERFACE, InventoryTab.ITEMS, 7, slot, LootKeys.KEY0 + 1)
                client.message("[${LootChestLines.TOO_MUCH.key}]")
                assertTrue(LootKeys.isKey(client.inventory(BACKPACK)[slot]!!.id))

                client.command("tele 3138 3625 0")
                client.await("back") { client.position?.takeIf { it == Coord(3138, 3625, 0) } }
                client.ifButton(InventoryTab.INTERFACE, InventoryTab.ITEMS, 7, slot, LootKeys.KEY0 + 1)
                client.awaitDialogue("sure?") { it is DialogueView.Menu && LootChestLines.DESTROY_WARN.key in it.title }
                client.chooseOption(1)
                client.await("the key destroyed") { client.held().takeIf { it.isEmpty() } }
                assertTrue(dee.lootKeys[1].isEmpty())
                assertEquals(worth, dee.vars[world.customVars.lootValueDestroyedVarp].toLong())
            }
        }
    }

    @Test
    fun `a full bank claims nothing, the chest shows held loot at once, and a lost key forgets its claim`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("eve").use { client ->
                client.ready(3138, 3625)
                val world = server.world
                val eve = world.playerNamed("eve")!!
                val vars = world.customVars

                // Loot put in a key with no chest touched: the chests show open within a tick, from the key alone.
                eve.lootKeys[0][0] = GameObj(coins.id, 1_000)
                client.giveKey(0)
                client.await("the chest open without a look") { Unit.takeIf { eve.vars.getVarbit(LootChest.VARBIT_HAS_LOOT) == 1 } }

                // A bank whose coins can't grow: Bank-All moves nothing, so the key isn't claimed when it's destroyed.
                eve.bank.add(coins, Int.MAX_VALUE)
                client.locOp(LootChest.CHEST, 3138, 3626, LootChest.LOOT)
                client.await("the window") { Unit.takeIf { LootChest.ID in client.openInterfaces() } }
                client.ifButton(LootChest.ID, LootChest.WITHDRAW_BANK, 1)
                client.awaitTicks(2)
                assertEquals(listOf(GameObj(coins.id, 1_000)), LootKeys.loot(eve, 0))
                assertTrue(0 !in eve.lootKeysTaken, "nothing went to the bank")
                client.ifButton(LootChest.ID, LootChest.DESTROY_CONFIRM, 1)
                client.await("key 0 gone") { client.held().takeIf { it.none { obj -> LootKeys.isKey(obj.id) } } }
                assertEquals(0, eve.vars[vars.lootKeysClaimedVarp])
                client.await("the chest shut") { Unit.takeIf { eve.vars.getVarbit(LootChest.VARBIT_HAS_LOOT) == 0 } }

                // Some of key 1 taken, then the key lost on death: its claim goes with it, and the chests shut.
                client.giveKey(1)
                eve.lootKeys[1][0] = GameObj(sword.id, 1)
                eve.lootKeys[1][1] = GameObj(lobster.id, 1)
                client.locOp(LootChest.CHEST, 3138, 3626, LootChest.LOOT)
                client.await("key 1's loot sent") { client.inventory(LootKeys.INV0 + 1).filterNotNull().takeIf { it.size == 2 } }
                client.ifButton(LootChest.ID, LootChest.ITEMS, 1, LootKeys.CAPACITY, sword.id)
                client.await("the sword") { client.held().takeIf { InvObj(sword.id, 1) in it } }
                assertTrue(1 in eve.lootKeysTaken)
                val lost = java.util.concurrent.CompletableFuture<Int>()
                world.npcScripts.later(1) { lost.complete(LootKeys.takeAll(eve).size) }
                assertEquals(1, lost.get(10, java.util.concurrent.TimeUnit.SECONDS))
                assertTrue(eve.lootKeysTaken.isEmpty(), "a lost key's claim is forgotten")
                client.await("the chest shut after the loss") { Unit.takeIf { eve.vars.getVarbit(LootChest.VARBIT_HAS_LOOT) == 0 } }
            }
        }
    }

    private companion object {
        const val BACKPACK = 93
        const val VARPS = 2_000
        const val DEADMAN_LOOT = 1299
        const val MILLCHECK = 695
        const val IRON = 1_500
    }
}
