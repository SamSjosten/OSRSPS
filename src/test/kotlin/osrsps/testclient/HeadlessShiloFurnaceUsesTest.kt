package osrsps.testclient

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.io.TempDir
import osrsps.game.FrameSlot
import osrsps.game.GameRandom
import osrsps.game.InventoryTab
import osrsps.game.NpcType
import osrsps.game.NpcTypes
import osrsps.game.ObjType
import osrsps.game.ObjTypes
import osrsps.game.World
import osrsps.game.content.ShiloPeople
import osrsps.game.dialogue.Chatbox
import osrsps.game.loc.LocType
import osrsps.game.loc.LocTypes
import osrsps.game.loc.StaticLocs
import osrsps.game.npc.NpcSpawn
import osrsps.game.skill.Cannonballs
import osrsps.game.skill.Smithing
import osrsps.game.zone.ZoneLoc
import osrsps.map.CollisionMap
import osrsps.map.LocCollisionType
import osrsps.map.LocShape

/**
 * Exploit review R70A-1 through the headless client: Shilo Village's furnace charges its 20 coins for every use, not only
 * smelting. With no coins, a steel bar and ammo mould, a bucket of sand and a gold bar are each refused with Yohnus's fee
 * line (and the jewellery interface stays shut); with 40 coins, three steel bars cast only two batches of cannonballs.
 * The Wiki's Shilo Village page says Yohnus "charges 20 coins for each use"; its Furnace and Yohnus pages say "each
 * smelt", and name no other use. Charging cannonballs, jewellery and glass too is INFERRED from "each use".
 */
class HeadlessShiloFurnaceUsesTest {
    private val yohnus = NpcType(ShiloPeople.YOHNUS, "Yohnus", ops = listOf("Talk to", null, "Coffer", null, null), internalName = "npc_yohnus")

    private fun server(dir: Path) = TestServer(dir, cycleMillis = 30) { crcs, millis ->
        val ids = listOf(COINS, STEEL_BAR, STEEL_CANNONBALL, Cannonballs.AMMO_MOULD, SODA_ASH, BUCKET_OF_SAND, BUCKET, MOLTEN_GLASS, GOLD_BAR, RING_MOULD)
        val objs = arrayOfNulls<ObjType>(ids.max() + 1)
        for (id in ids) objs[id] = ObjType(id, "Obj $id", stackable = id == COINS || id == STEEL_CANNONBALL)
        World(
            crcs, CollisionMap().apply { markLoaded(3222 shr 6, 3218 shr 6) }, objTypes = ObjTypes(objs), random = GameRandom(5),
            npcTypes = NpcTypes.of(yohnus),
            npcSpawns = listOf(NpcSpawn(yohnus, 3222, 3222, wander = 0, source = "test")),
            locTypes = LocTypes(
                mapOf(Smithing.SHILO_FURNACE to LocType(Smithing.SHILO_FURNACE, "Furnace", listOf(null, "Smelt", "Coffer", null, null), LocCollisionType(width = 1, length = 1))),
            ),
            staticLocs = StaticLocs().apply { add(ZoneLoc(Smithing.SHILO_FURNACE, LocShape.CENTREPIECE_STRAIGHT, 0, FURNACE_X, FURNACE_Z, 0)) },
            cycleMillis = millis,
        )
    }

    private fun HeadlessClient.count(id: Int) = inventory(BACKPACK).filter { it?.id == id }.sumOf { it!!.count.toLong() }

    private fun HeadlessClient.slotOf(id: Int) =
        await("item $id in the backpack") { inventory(BACKPACK).indexOfFirst { it?.id == id }.takeIf { it >= 0 } }

    private fun HeadlessClient.give(id: Int, count: Int = 1) {
        val before = count(id)
        command("item $id $count")
        await("$count of $id") { if (count(id) == before + count) Unit else null }
    }

    private fun HeadlessClient.useOnFurnace(obj: Int) =
        locTarget(Smithing.SHILO_FURNACE, FURNACE_X, FURNACE_Z, InventoryTab.INTERFACE, InventoryTab.ITEMS, slotOf(obj), obj)

    private fun HeadlessClient.refused() {
        awaitDialogue("yohnus.fee") { it is DialogueView.Chat && it.text == "[yohnus.fee]" }
        continueDialogue()
        await("the dialogue to close") { if (dialogueView == null) Unit else null }
    }

    @Test
    fun `cannonballs, molten glass and jewellery cost 20 coins a use at Shilo Village's furnace`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ada").use { client ->
                client.await("the login rebuild") { client.position }
                client.commandReply("keys on") { it == "Dialogue shows keys" }
                client.command("setlevel smithing 35")
                client.await("level 35") { client.stat(SMITHING)?.takeIf { it.level == 35 } }

                // No coins: every other use of the furnace is refused, as smelting is.
                client.give(Cannonballs.AMMO_MOULD)
                client.give(STEEL_BAR, 3)
                client.useOnFurnace(STEEL_BAR)
                client.refused()
                client.give(SODA_ASH)
                client.give(BUCKET_OF_SAND)
                client.useOnFurnace(BUCKET_OF_SAND)
                client.refused()
                client.give(GOLD_BAR)
                client.give(RING_MOULD)
                client.useOnFurnace(GOLD_BAR)
                client.refused()
                assertNull(server.world.onlinePlayers.single().modals[FrameSlot.MAINMODAL], "no jewellery interface")
                assertEquals(3L, client.count(STEEL_BAR))
                assertEquals(0L, client.count(MOLTEN_GLASS))

                // 40 coins: three bars asked for, two cast, and the third left when the fee can't be paid.
                client.give(COINS, 40)
                client.useOnFurnace(STEEL_BAR)
                client.await("the Make-X box") { client.clientScripts().firstOrNull { it.id == Chatbox.SKILLMULTI_SETUP_SCRIPT } }
                client.resumePause(Chatbox.SKILLMULTI, Chatbox.SKILLMULTI_FIRST_ITEM, 3)
                client.await("two casts", timeoutMillis = 20_000) { if (client.count(STEEL_CANNONBALL) == 8L) Unit else null }
                client.await("the coins spent") { if (client.count(COINS) == 0L) Unit else null }
                // A third cast would come 10 ticks after the second.
                val tick = server.world.tick
                client.await("12 more ticks", timeoutMillis = 20_000) { if (server.world.tick >= tick + 12) Unit else null }
                assertEquals(8L, client.count(STEEL_CANNONBALL))
                assertEquals(1L, client.count(STEEL_BAR))
            }
        }
    }

    private companion object {
        const val FURNACE_X = 3220
        const val FURNACE_Z = 3218
        const val COINS = 995
        const val STEEL_BAR = 2353
        const val STEEL_CANNONBALL = 2
        const val SODA_ASH = 1781
        const val BUCKET_OF_SAND = 1783
        const val BUCKET = 1925
        const val MOLTEN_GLASS = 1775
        const val GOLD_BAR = 2357
        const val RING_MOULD = 1592
        const val BACKPACK = 93
        const val SMITHING = 13
    }
}
