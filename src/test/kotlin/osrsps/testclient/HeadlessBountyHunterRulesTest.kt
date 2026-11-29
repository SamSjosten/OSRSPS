package osrsps.testclient

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.io.TempDir
import osrsps.game.GameRandom
import osrsps.game.ObjType
import osrsps.game.ObjTypes
import osrsps.game.World
import osrsps.game.combat.Prayers
import osrsps.game.content.BountyHunter
import osrsps.game.content.BountyHunterLines
import osrsps.game.loc.LocType
import osrsps.game.loc.LocTypes
import osrsps.game.loc.StaticLocs
import osrsps.game.zone.ZoneLoc
import osrsps.map.CollisionMap
import osrsps.map.LocCollisionType
import osrsps.map.LocShape

/**
 * Bounty Hunter, step N6, through the headless client: protection prayers go off on the way into the arena and can't
 * be turned on there, though they can in the fort; and a death in the arena costs the coffer its minimum, or 10,000
 * coins when skulled.
 */
class HeadlessBountyHunterRulesTest {
    // Shaped like the cache's prayer obj for Protect from Melee, as HeadlessPrayerTest has it.
    private val protectFromMelee = ObjType(
        20817, "Null", internalName = "placeholder_xmas16_marionette_blue",
        params = mapOf(630 to 14, 1751 to (Prayers.PRAYERBOOK shl 16 or PROTECT_FROM_MELEE), 1752 to "Protect from Melee", 1753 to 43, 1755 to 2676),
    )

    private fun server(dir: Path) = TestServer(dir) { crcs, millis ->
        val objs = arrayOfNulls<ObjType>(20830)
        objs[protectFromMelee.id] = protectFromMelee
        val objTypes = ObjTypes(objs)
        World(
            crcs,
            CollisionMap().apply {
                markLoaded(3222 shr 6, 3218 shr 6)
                for (sx in (3328 shr 6)..(3519 shr 6)) for (sz in (3968 shr 6)..(4159 shr 6)) markLoaded(sx, sz)
            },
            locTypes = LocTypes(mapOf(BountyHunter.ENTRANCE to LocType(BountyHunter.ENTRANCE, "Arena", listOf("Enter", null, null, null, null), LocCollisionType(width = 1, length = 1, interactType = 0)))),
            staticLocs = StaticLocs().apply { add(ZoneLoc(BountyHunter.ENTRANCE, LocShape.CENTREPIECE_STRAIGHT, 0, 3416, 4063, 0)) },
            random = GameRandom(3), objTypes = objTypes, prayerList = Prayers.load(objTypes), cycleMillis = millis,
        )
    }

    private fun HeadlessClient.ready(x: Int, z: Int) {
        await("the login rebuild") { position }
        commandReply("keys on") { it == "Dialogue shows keys" }
        commandReply("setlevel all 43") { true }
        command("tele $x $z 0")
        await("at $x, $z") { position?.takeIf { it == Coord(x, z, 0) } }
    }

    @Test
    fun `protection prayers go off into the arena and won't come on there, though they will in the fort`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ada").use { client ->
                client.ready(3417, 4063)
                val world = server.world
                val ada = world.playerNamed("ada")!!
                client.ifButton(Prayers.PRAYERBOOK, PROTECT_FROM_MELEE, 1)
                client.await("on in the fort") { Unit.takeIf { client.varp(Prayers.VARP_PRAYERS) == 1 shl 14 } }

                BountyHunter.setCoffer(world, ada, BountyHunter.minimum(ada.skills.combatLevel))
                client.locOp(BountyHunter.ENTRANCE, 3416, 4063, BountyHunter.ENTER)
                client.await("in the arena") { Unit.takeIf { BountyHunter.inArena(ada) } }
                client.await("off on the way in") { Unit.takeIf { client.varp(Prayers.VARP_PRAYERS) == 0 } }

                client.ifButton(Prayers.PRAYERBOOK, PROTECT_FROM_MELEE, 1)
                client.await("refused") { client.messages().firstOrNull { it.text == "[${BountyHunterLines.NO_PROTECT.key}]" } }
                client.awaitTicks(2)
                assertEquals(0, client.varp(Prayers.VARP_PRAYERS))
            }
        }
    }

    @Test
    fun `a death in the arena costs the coffer its minimum, or 10,000 when skulled, and one in the fort nothing`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("bo").use { client ->
                client.ready(3420, 4092)
                val world = server.world
                val bo = world.playerNamed("bo")!!
                val min = BountyHunter.minimum(bo.skills.combatLevel)
                assertEquals(30_000, min)

                var deaths = 0
                fun die(expected: Int, skulled: Boolean) {
                    deaths++
                    BountyHunter.setCoffer(world, bo, 40_000)
                    if (skulled) bo.skullTicks = 500
                    client.commandReply("hit 99 me") { it.startsWith("Hit yourself") }
                    client.await("[combat.dead] $deaths") { Unit.takeIf { client.messages().count { it.text == "[combat.dead]" } == deaths } }
                    // The skull running out while the player lies there: they fell skulled, so it's still 10,000 (Codex review on #1096).
                    if (skulled) bo.skullTicks = 0
                    client.await("the respawn", timeoutMillis = 10_000) { Unit.takeIf { !bo.dead && bo.deathTick < 0 } }
                    assertEquals(expected, BountyHunter.coffer(world, bo))
                }

                die(40_000 - min, skulled = false)
                client.command("tele 3420 4092 0")
                client.await("back in the arena") { Unit.takeIf { bo.x == 3420 && bo.z == 4092 } }
                die(40_000 - BountyHunter.SKULLED_FEE, skulled = true)
                client.command("tele 3420 4065 0")
                client.await("in the fort") { Unit.takeIf { bo.x == 3420 && bo.z == 4065 } }
                die(40_000, skulled = false)
            }
        }
    }

    private companion object {
        const val PROTECT_FROM_MELEE = 23
    }
}
