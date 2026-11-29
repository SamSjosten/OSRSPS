package osrsps.testclient

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir
import osrsps.game.ObjType
import osrsps.game.ObjTypes
import osrsps.game.PlayerOps
import osrsps.game.World
import osrsps.game.content.BountyHunterRewards
import osrsps.game.content.BountyHunterTargets
import osrsps.map.CollisionMap
import osrsps.game.InvObj as GameObj

/**
 * Bounty Hunter, step N8, through headless clients: a target kill gives the killer 2 points and a kill, and a first
 * emblem on the floor, while the victim's emblem goes down a tier; an emblem ranks up on a kill, to tier 5 at most
 * unskulled; and the milestones' bonus points.
 */
class HeadlessBountyHunterRewardsTest {
    private val emblems = BountyHunterRewards.EMBLEMS.mapIndexed { i, id -> ObjType(id, "Esoteric emblem (tier ${i + 1})") }

    private fun server(dir: Path) = TestServer(dir) { crcs, millis ->
        World(
            crcs,
            CollisionMap().apply {
                markLoaded(3222 shr 6, 3218 shr 6)
                for (sx in (3328 shr 6)..(3519 shr 6)) for (sz in (3968 shr 6)..(4159 shr 6)) markLoaded(sx, sz)
            },
            objTypes = ObjTypes.of(*emblems.toTypedArray()), cycleMillis = millis,
        )
    }

    private fun HeadlessClient.into(x: Int, z: Int) {
        await("the login rebuild") { position }
        command("tele $x $z 0")
        await("at $x, $z") { position?.takeIf { it == Coord(x, z, 0) } }
    }

    @Test
    fun `a target kill gives points and a first emblem, and the victim's emblem goes down a tier`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("kai").use { killer ->
                server.login("lou").use { victim ->
                    val world = server.world
                    killer.into(3420, 4092)
                    victim.into(3421, 4092)
                    killer.commandReply("sure max") { it.startsWith("Your attacks") }
                    victim.commandReply("hit 9 me") { it.startsWith("Hit yourself") }
                    victim.command("item ${BountyHunterRewards.EMBLEMS[2]}")
                    victim.await("the emblem") { victim.inventory(BACKPACK).filterNotNull().takeIf { it.isNotEmpty() } }
                    val kai = world.playerNamed("kai")!!
                    val lou = world.playerNamed("lou")!!
                    killer.await("paired") { Unit.takeIf { BountyHunterTargets.target(world, kai) == lou } }
                    killer.await("Attack given") { Unit.takeIf { killer.playerOps()[PlayerOps.ATTACK] == PlayerOps.ATTACK_TEXT } }
                    killer.await("the victim in view") { killer.otherPlayers().takeIf { it.isNotEmpty() } }
                    killer.playerOp(victim.index, PlayerOps.ATTACK)
                    victim.await("[combat.dead]") { victim.messages().firstOrNull { it.text == "[combat.dead]" } }
                    killer.await("the points", timeoutMillis = 10_000) { Unit.takeIf { BountyHunterRewards.points(kai) == 2 } }
                    assertEquals(1, kai.vars[BountyHunterRewards.VARP_KILLS])
                    killer.await("the first emblem on the floor") {
                        world.groundObjs.visibleAt(kai, 3421, 4092, 0).firstOrNull { it.id == BountyHunterRewards.EMBLEMS[0] }
                    }
                    val all = lou.inventory.contents().map { it.second } + world.groundObjs.visibleAt(kai, 3421, 4092, 0).map { GameObj(it.id, it.count) } +
                        (world.deaths.graveOf(lou)?.items?.contents().orEmpty().map { it.second })
                    assertTrue(all.any { it.id == BountyHunterRewards.EMBLEMS[1] }, "tier 3 down to tier 2: $all")
                    assertTrue(all.none { it.id == BountyHunterRewards.EMBLEMS[2] })
                }
            }
        }
    }

    @Test
    fun `a kill ranks the killer's emblem up, to tier 5 at most unskulled`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("max").use { killer ->
                server.login("ned").use { victim ->
                    val world = server.world
                    killer.into(3420, 4092)
                    victim.into(3421, 4092)
                    val max = world.playerNamed("max")!!
                    val ned = world.playerNamed("ned")!!
                    killer.command("item ${BountyHunterRewards.EMBLEMS[4]}")
                    killer.await("tier 5") { killer.inventory(BACKPACK).filterNotNull().takeIf { it.isNotEmpty() } }
                    BountyHunterRewards.targetKill(world, max, ned, 3421, 4092, 0)
                    assertEquals(5, BountyHunterRewards.bestEmblem(max)!!.second, "unskulled: no further")
                    max.skullTicks = 500
                    max.bounty.victims.clear() // not a repeat here: the repeat rule has its own check below
                    BountyHunterRewards.targetKill(world, max, ned, 3421, 4092, 0)
                    assertEquals(6, BountyHunterRewards.bestEmblem(max)!!.second)
                    assertEquals(4, BountyHunterRewards.points(max))

                    // Skulled as the target fell, though the skull has gone by the respawn: still ranked up (Codex review on #1099).
                    max.skullTicks = 0
                    max.bounty.victims.clear() // not a repeat here: the repeat rule has its own check below
                    BountyHunterRewards.targetKill(world, max, ned, 3421, 4092, 0, skulled = true)
                    assertEquals(7, BountyHunterRewards.bestEmblem(max)!!.second)

                    // The first kill after the skipping penalty: half points, no emblem, and only that one kill.
                    max.bounty.penaltyKillPending = true
                    max.bounty.victims.clear() // not a repeat here: the repeat rule has its own check below
                    BountyHunterRewards.targetKill(world, max, ned, 3421, 4092, 0, skulled = true)
                    assertEquals(7, BountyHunterRewards.bestEmblem(max)!!.second, "no emblem after the penalty")
                    assertEquals(6 + 1, BountyHunterRewards.points(max), "half of 2")
                    max.bounty.victims.clear() // not a repeat here: the repeat rule has its own check below
                    BountyHunterRewards.targetKill(world, max, ned, 3421, 4092, 0, skulled = true)
                    assertEquals(8, BountyHunterRewards.bestEmblem(max)!!.second)
                    assertEquals(7 + 2, BountyHunterRewards.points(max))

                    // Ned again straight away: nothing (exploit review R71B-1).
                    BountyHunterRewards.targetKill(world, max, ned, 3421, 4092, 0, skulled = true)
                    assertEquals(8, BountyHunterRewards.bestEmblem(max)!!.second, "no emblem for a repeat")
                    assertEquals(9, BountyHunterRewards.points(max), "no points for a repeat")

                    // A kill past the window is dropped when the next is kept (Codex review on #1107).
                    max.bounty.victims["old"] = world.tick - BountyHunterRewards.REPEAT_TICKS
                    max.bounty.victims.remove("ned")
                    BountyHunterRewards.targetKill(world, max, ned, 3421, 4092, 0, skulled = true)
                    assertEquals(setOf("ned"), max.bounty.victims.keys, "the old kill dropped")
                }
            }
        }
    }

    @Test
    fun `players on one host aren't paired, loopback aside`() {
        assertTrue(osrsps.game.content.BountyHunterTargets.sameHost("203.0.113.5", "203.0.113.5"))
        assertFalse(osrsps.game.content.BountyHunterTargets.sameHost("203.0.113.5", "203.0.113.6"))
        assertFalse(osrsps.game.content.BountyHunterTargets.sameHost("127.0.0.1", "127.0.0.1"))
        assertFalse(osrsps.game.content.BountyHunterTargets.sameHost("none", "none"))
    }

    @Test
    fun `the milestones' bonus points`() {
        assertEquals(0, BountyHunterRewards.bonus(9))
        assertEquals(3, BountyHunterRewards.bonus(10))
        assertEquals(5, BountyHunterRewards.bonus(50))
        assertEquals(10, BountyHunterRewards.bonus(100))
        assertEquals(3, BountyHunterRewards.bonus(110))
        assertEquals(25, BountyHunterRewards.bonus(500))
        assertEquals(listOf(2, 4, 7, 11, 16, 22, 29, 37, 46, 56), (1..10).map(BountyHunterRewards::value))
    }

    private companion object {
        const val BACKPACK = 93
    }
}
