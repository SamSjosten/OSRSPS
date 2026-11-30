package osrsps.testclient

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir
import osrsps.game.World
import osrsps.game.combat.PvpRules
import osrsps.game.content.BountyHunterTargetLines
import osrsps.game.content.BountyHunterTargets
import osrsps.map.CollisionMap

/**
 * Bounty Hunter, step N7, through headless clients: two players in the arena become each other's targets and may fight
 * from any levels apart; leaving the arena ends the pair; out of range nobody is paired; skipping drops the target,
 * and the third skulled skip in 30 minutes blocks targets for 30 minutes.
 */
class HeadlessBountyHunterTargetsTest {
    private fun server(dir: Path) = TestServer(dir, cycleMillis = 30) { crcs, millis ->
        World(
            crcs,
            CollisionMap().apply {
                markLoaded(3222 shr 6, 3218 shr 6)
                for (sx in (3328 shr 6)..(3519 shr 6)) for (sz in (3968 shr 6)..(4159 shr 6)) markLoaded(sx, sz)
            },
            cycleMillis = millis,
        )
    }

    private fun HeadlessClient.into(x: Int, z: Int, levels: Int) {
        await("the login rebuild") { position }
        commandReply("keys on") { it == "Dialogue shows keys" }
        if (levels > 1) commandReply("setlevel all $levels") { true }
        command("tele $x $z 0")
        await("at $x, $z") { position?.takeIf { it == Coord(x, z, 0) } }
    }

    @Test
    fun `a scenario and its reset keep the Bounty Hunter timers`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("gus").use { g ->
                g.await("the login rebuild") { g.position }
                val world = server.world
                val gus = world.playerNamed("gus")!!
                val scenario = osrsps.game.Scenario.parse("bare", """{ "position": { "x": 3222, "z": 3218 } }""")
                val done = java.util.concurrent.CompletableFuture<Pair<Long, Long>>()
                var inScenario = -1 to -1
                var afterReset = -1 to -1
                world.npcScripts.later(1) {
                    gus.bounty.victims["vic"] = world.tick
                    gus.bounty.cooldownUntil = world.tick + 500
                    gus.bounty.penaltyUntil = world.tick + 3_000
                    gus.vars[world.customVars.bountyCofferVarp] = 40_000
                    gus.vars[osrsps.game.content.BountyHunterRewards.VARP_POINTS] = 77
                    osrsps.game.command.startScenario(world, gus, scenario)
                    // The coffer and points start empty in the scenario, so nothing taken from them comes back twice
                    // (exploit review R73B-2).
                    inScenario = gus.vars[world.customVars.bountyCofferVarp] to gus.vars[osrsps.game.content.BountyHunterRewards.VARP_POINTS]
                    // A skip penalty taken in the scenario keeps its half-points kill through the reset (R73B-4).
                    gus.bounty.penaltyKillPending = true
                    osrsps.game.command.resetScenario(world, gus)
                    afterReset = gus.vars[world.customVars.bountyCofferVarp] to gus.vars[osrsps.game.content.BountyHunterRewards.VARP_POINTS]
                    done.complete(gus.bounty.cooldownUntil to gus.bounty.penaltyUntil)
                }
                val (cooldown, penalty) = done.get(10, java.util.concurrent.TimeUnit.SECONDS)
                assertTrue(cooldown > world.tick, "the cooldown kept (exploit review R72C-1)")
                assertTrue(penalty > world.tick, "the skip penalty kept")
                assertTrue("vic" in gus.bounty.victims, "the repeat-victim window kept")
                assertEquals(0 to 0, inScenario, "an empty coffer and no points in the scenario")
                assertEquals(40_000 to 77, afterReset, "the real ones back at the reset")
                assertTrue(gus.bounty.penaltyKillPending, "the half-points kill still owed")
            }
        }
    }

    @Test
    fun `a player in a scenario isn't paired with one who isn't`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("hal").use { a ->
                server.login("ivy").use { b ->
                    val world = server.world
                    a.into(3420, 4092, 1)
                    val hal = world.playerNamed("hal")!!
                    val scenario = osrsps.game.Scenario.parse("arena", """{ "position": { "x": 3420, "z": 4092 } }""")
                    val started = java.util.concurrent.CompletableFuture<Unit>()
                    world.npcScripts.later(1) { osrsps.game.command.startScenario(world, hal, scenario); started.complete(Unit) }
                    started.get(10, java.util.concurrent.TimeUnit.SECONDS)
                    b.into(3421, 4092, 1)
                    a.awaitTicks(3 * BountyHunterTargets.MATCH_EVERY)
                    assertNull(BountyHunterTargets.target(world, hal), "no real target for a scenario's player (exploit review R73B-3)")
                }
            }
        }
    }

    private fun HeadlessClient.saw(key: String, times: Int = 1) =
        await("$key x$times") { Unit.takeIf { messages().count { it.text.startsWith("[$key") } >= times } }

    @Test
    fun `two in the arena are paired, may fight from any levels apart, and leaving ends it`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ann").use { a ->
                server.login("ben").use { b ->
                    val world = server.world
                    a.into(3420, 4092, 1)
                    val ann = world.playerNamed("ann")!!
                    BountyHunterTargets.setRange(world, ann, 15)
                    b.into(3421, 4092, 10)
                    val ben = world.playerNamed("ben")!!
                    val apart = ben.skills.combatLevel - ann.skills.combatLevel
                    assertTrue(apart in 6..15, "$apart levels apart: past the arena's 5, inside ann's 15")

                    a.saw(BountyHunterTargetLines.ASSIGNED.key)
                    b.saw(BountyHunterTargetLines.ASSIGNED.key)
                    assertEquals(ben, BountyHunterTargets.target(world, ann))
                    assertEquals(ann, BountyHunterTargets.target(world, ben))
                    assertTrue(a.messages().any { it.text == "[${BountyHunterTargetLines.ASSIGNED.key} name=ben]" })
                    assertEquals(emptyList(), PvpRules.refusal(ann, ben), "a target, so the levels don't matter")

                    b.command("tele 3222 3218 0")
                    a.saw(BountyHunterTargetLines.LOST.key)
                    assertNull(BountyHunterTargets.target(world, ann))
                    assertNull(BountyHunterTargets.target(world, ben))
                    assertTrue(PvpRules.refusal(ann, ben).isNotEmpty())
                }
            }
        }
    }

    @Test
    fun `a target kill holds both off targets from the fall, and a skip's exclusion outlasts another target`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("gus").use { a ->
                server.login("hal").use { b ->
                    server.login("ivy").use { c ->
                        val world = server.world
                        a.into(3420, 4092, 1)
                        b.into(3421, 4092, 1)
                        val gus = world.playerNamed("gus")!!
                        val hal = world.playerNamed("hal")!!
                        a.saw(BountyHunterTargetLines.ASSIGNED.key)

                        // gus skips hal, then ivy comes in and is paired with gus: hal stays skipped for the minute.
                        a.ifButton(BountyHunterTargets.OVERLAY, BountyHunterTargets.TARGET_SKIP, 1)
                        a.saw(BountyHunterTargetLines.SKIPPED.key)
                        c.into(3422, 4092, 1)
                        val ivy = world.playerNamed("ivy")!!
                        a.await("gus paired with ivy") { Unit.takeIf { BountyHunterTargets.target(world, gus) == ivy } }
                        assertEquals("hal", gus.bounty.skipped, "the skip outlasts another target")

                        // ivy kills gus: from the fall, neither gets a target for a minute.
                        val fell = java.util.concurrent.CompletableFuture<Long>()
                        world.npcScripts.later(1) {
                            world.pvpCombat.dealtBy(gus, ivy, 10, world.tick)
                            gus.hitpoints = 0
                            world.deaths.die(gus)
                            fell.complete(world.tick)
                        }
                        val at = fell.get(10, java.util.concurrent.TimeUnit.SECONDS)
                        assertTrue(gus.dead)
                        assertTrue(ivy.bounty.cooldownUntil >= at + BountyHunterTargets.COOLDOWN, "the killer waits from the fall")
                        assertTrue(gus.bounty.diedToTarget)
                        c.awaitTicks(3 * BountyHunterTargets.MATCH_EVERY)
                        assertNull(BountyHunterTargets.target(world, ivy), "no new target for the killer: hal is free but ivy waits")
                        assertNull(BountyHunterTargets.target(world, hal))
                    }
                }
            }
        }
    }

    @Test
    fun `out of range nobody is paired`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("cat").use { a ->
                server.login("dan").use { b ->
                    a.into(3420, 4092, 1)
                    b.into(3421, 4092, 40)
                    a.awaitTicks(3 * BountyHunterTargets.MATCH_EVERY)
                    assertNull(BountyHunterTargets.target(server.world, server.world.playerNamed("cat")!!))
                }
            }
        }
    }

    @Test
    fun `skipping drops the target, and the third skulled skip in 30 minutes blocks targets`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("eve").use { a ->
                server.login("fay").use { b ->
                    val world = server.world
                    a.into(3420, 4092, 1)
                    b.into(3421, 4092, 1)
                    val eve = world.playerNamed("eve")!!
                    val fay = world.playerNamed("fay")!!
                    for (skip in 1..3) {
                        a.saw(BountyHunterTargetLines.ASSIGNED.key, skip)
                        fay.skullTicks = 500
                        eve.bounty.skippedUntil = 0
                        a.ifButton(BountyHunterTargets.OVERLAY, BountyHunterTargets.TARGET_SKIP, 1)
                        b.saw(BountyHunterTargetLines.LOST.key, skip)
                        if (skip < 3) {
                            a.saw(BountyHunterTargetLines.SKIPPED.key, skip)
                            a.await("free to pair again") { Unit.takeIf { eve.bounty.skipped == "fay" } }
                            eve.bounty.skippedUntil = 0
                        }
                    }
                    a.saw(BountyHunterTargetLines.PENALTY.key)
                    assertTrue(eve.bounty.penaltyUntil - world.tick in 2_900..BountyHunterTargets.PENALTY)
                    a.awaitTicks(3 * BountyHunterTargets.MATCH_EVERY)
                    assertNull(BountyHunterTargets.target(world, eve), "blocked from targets")
                    val until = eve.bounty.penaltyUntil

                    // A relog keeps the penalty and the half-points kill (exploit review R71B-2).
                    a.ifButton(World.LOGOUT_TAB, World.LOGOUT_BUTTON, 1)
                    a.await("the logout") { a.packets().firstOrNull { it.prot.name == "LOGOUT" } }
                    b.await("eve gone") { Unit.takeIf { world.playerNamed("eve") == null } }
                    server.login("eve").use { again ->
                        val back = again.await("eve again") { world.playerNamed("eve") }
                        assertTrue(back !== eve)
                        assertEquals(until, back.bounty.penaltyUntil, "the penalty kept")
                        assertTrue(back.bounty.penaltyKillPending, "the half-points kill kept")
                        assertNull(back.bounty.target)
                        // Once every timer has run out nothing is kept in memory, but the save still owes the kill
                        // (Codex review on #1107).
                        back.bounty.penaltyUntil = 0
                        back.bounty.skips.clear()
                        back.bounty.skippedUntil = 0
                        back.bounty.cooldownUntil = 0
                        back.bounty.victims.clear()
                        again.ifButton(World.LOGOUT_TAB, World.LOGOUT_BUTTON, 1)
                        again.await("the logout") { again.packets().firstOrNull { it.prot.name == "LOGOUT" } }
                        b.await("eve gone again") { Unit.takeIf { world.playerNamed("eve") == null } }
                        assertNull(world.keptBounty["eve"], "nothing kept once the timers ran out")
                    }
                    server.login("eve").use { third ->
                        val back = third.await("eve a third time") { world.playerNamed("eve") }
                        assertTrue(back.bounty.penaltyKillPending, "the half-points kill still owed, from the save")
                        assertEquals(0L, back.bounty.penaltyUntil)
                    }
                }
            }
        }
    }
}
