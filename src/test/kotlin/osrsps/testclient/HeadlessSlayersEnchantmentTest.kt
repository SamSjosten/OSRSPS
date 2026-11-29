package osrsps.testclient

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.io.TempDir
import osrsps.game.InventoryTab
import osrsps.game.ObjType
import osrsps.game.ObjTypes
import osrsps.game.World
import osrsps.game.content.SlayersEnchantment
import osrsps.game.content.SlayersEnchantmentLines
import osrsps.map.CollisionMap

/**
 * The Slayer's enchantment, step N11, through the headless client: used on a Slayer's staff it makes the staff (e)
 * with 2,500 charges, and on the staff (e) another 2,500; and the drop's odds follow Mod Ash's formula.
 */
class HeadlessSlayersEnchantmentTest {
    private val types = listOf(
        ObjType(SlayersEnchantment.ENCHANTMENT, "Slayer's enchantment"),
        ObjType(SlayersEnchantment.STAFF, "Slayer's staff"),
        ObjType(SlayersEnchantment.STAFF_E, "Slayer's staff (e)"),
    )

    private fun server(dir: Path) = TestServer(dir, cycleMillis = 30) { crcs, millis ->
        World(crcs, CollisionMap().apply { markLoaded(3222 shr 6, 3218 shr 6) }, objTypes = ObjTypes.of(*types.toTypedArray()), cycleMillis = millis)
    }

    private fun HeadlessClient.slot(id: Int) = inventory(BACKPACK).indexOfFirst { it?.id == id }

    @Test
    fun `the enchantment on a Slayer's staff makes the staff (e) with 2,500 charges, then 2,500 more`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("mo").use { client ->
                client.await("the login rebuild") { client.position }
                client.commandReply("keys on") { it == "Dialogue shows keys" }
                val mo = server.world.playerNamed("mo")!!
                client.command("item ${SlayersEnchantment.STAFF}")
                client.command("item ${SlayersEnchantment.ENCHANTMENT} 2")
                client.await("the staff and enchantments") { Unit.takeIf { client.slot(SlayersEnchantment.STAFF) >= 0 && client.inventory(BACKPACK).count { it?.id == SlayersEnchantment.ENCHANTMENT } == 2 } }

                fun use() {
                    val from = client.slot(SlayersEnchantment.ENCHANTMENT)
                    val staff = maxOf(client.slot(SlayersEnchantment.STAFF), client.slot(SlayersEnchantment.STAFF_E))
                    val staffId = client.inventory(BACKPACK)[staff]!!.id
                    client.ifButtonT(InventoryTab.INTERFACE, InventoryTab.ITEMS, from, SlayersEnchantment.ENCHANTMENT, InventoryTab.INTERFACE, InventoryTab.ITEMS, staff, staffId)
                }
                use()
                client.await("the staff (e)") { Unit.takeIf { client.slot(SlayersEnchantment.STAFF_E) >= 0 } }
                client.await("enchanted") { client.messages().firstOrNull { it.text == "[${SlayersEnchantmentLines.ENCHANTED.key}]" } }
                assertEquals(SlayersEnchantment.CHARGES, mo.charges[SlayersEnchantment.CHARGE_KEY])
                use()
                client.await("the second") { Unit.takeIf { client.slot(SlayersEnchantment.ENCHANTMENT) < 0 } }
                assertEquals(2 * SlayersEnchantment.CHARGES, mo.charges[SlayersEnchantment.CHARGE_KEY])
            }
        }
    }

    @Test
    fun `the enchantment goes on the staff it was used on, not the first in the backpack`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("lu").use { client ->
                client.await("the login rebuild") { client.position }
                client.command("item ${SlayersEnchantment.STAFF_E}")
                client.await("the staff (e)") { Unit.takeIf { client.slot(SlayersEnchantment.STAFF_E) >= 0 } }
                client.command("item ${SlayersEnchantment.STAFF}")
                client.command("item ${SlayersEnchantment.ENCHANTMENT}")
                client.await("the staff and the enchantment") { Unit.takeIf { client.slot(SlayersEnchantment.STAFF) >= 0 && client.slot(SlayersEnchantment.ENCHANTMENT) >= 0 } }
                val staff = client.slot(SlayersEnchantment.STAFF)
                // The staff on the enchantment this time: the other way round.
                client.ifButtonT(InventoryTab.INTERFACE, InventoryTab.ITEMS, staff, SlayersEnchantment.STAFF, InventoryTab.INTERFACE, InventoryTab.ITEMS, client.slot(SlayersEnchantment.ENCHANTMENT), SlayersEnchantment.ENCHANTMENT)
                client.await("the enchantment used") { Unit.takeIf { client.slot(SlayersEnchantment.ENCHANTMENT) < 0 } }
                assertEquals(SlayersEnchantment.STAFF_E, client.inventory(BACKPACK)[staff]?.id, "the staff used is the one enchanted")
                assertEquals(2, client.inventory(BACKPACK).count { it?.id == SlayersEnchantment.STAFF_E })
            }
        }
    }

    @Test
    fun `the odds follow Mod Ash's formula`() {
        assertEquals(320, SlayersEnchantment.chanceDenominator(0))
        assertEquals(240, SlayersEnchantment.chanceDenominator(100))
        assertEquals(80, SlayersEnchantment.chanceDenominator(300))
        assertEquals(80, SlayersEnchantment.chanceDenominator(900))
        assertEquals(232, SlayersEnchantment.chanceDenominator(111), "88.8 floored to 88")
    }

    private companion object {
        const val BACKPACK = 93
    }
}
