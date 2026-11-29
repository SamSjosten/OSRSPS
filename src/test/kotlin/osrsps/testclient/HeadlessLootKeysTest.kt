package osrsps.testclient

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir
import osrsps.game.MemorySaveStore
import osrsps.game.NpcType
import osrsps.game.NpcTypes
import osrsps.game.ObjType
import osrsps.game.ObjTypes
import osrsps.game.Player
import osrsps.game.PlayerOps
import osrsps.game.SaveStore
import osrsps.game.World
import osrsps.game.combat.Deaths
import osrsps.game.combat.Food
import osrsps.game.combat.Potions
import osrsps.game.content.LootKeyLines
import osrsps.game.content.LootKeys
import osrsps.game.content.Skully
import osrsps.map.CollisionMap
import osrsps.game.InvObj as GameObj

/**
 * Loot keys, step N2, through two headless clients: a killer with Skully's enchantment on gets the victim's loot as a
 * key, Skully's filters sending food to the floor; a victim's keys go to their killer even one with keys off, and are
 * gone with a death no player made; past five keys the rest are deleted; and a full backpack drops the key for the
 * killer alone.
 */
class HeadlessLootKeysTest {
    private val grave = NpcType(Deaths.GRAVE, "Grave", ops = listOf("Check", null, "Loot", null, null))
    private val coins = ObjType(995, "Coins", cost = 1, stackable = true)
    private val sword = ObjType(1277, "Bronze sword", cost = 26, tradeable = true)
    private val lobster = ObjType(379, "Lobster", cost = 150, tradeable = true)
    private val book = ObjType(757, "Book")
    private val superCombat = ObjType(12695, "Super combat potion(4)", cost = 1, tradeable = true, iops = listOf("Drink", null, null, null, "Drop"), internalName = "4dose2combat")
    private val keys = (0 until LootKeys.MAX).map { ObjType(LootKeys.KEY0 + it, "Loot key") }

    private fun server(dir: Path, saves: MemorySaveStore = MemorySaveStore()) = TestServer(dir) { crcs, millis ->
        val map = CollisionMap().apply {
            markLoaded(3222 shr 6, 3218 shr 6)
            for (sz in (3456 shr 6)..(3967 shr 6)) markLoaded(3090 shr 6, sz)
        }
        val objTypes = ObjTypes.of(coins, sword, lobster, book, superCombat, *keys.toTypedArray())
        World(
            crcs, map, objTypes = objTypes, npcTypes = NpcTypes.of(grave),
            foodList = mapOf(lobster.id to Food(lobster.id, "Lobster", 12)), potionData = Potions.load(objTypes), cycleMillis = millis, saves = saves,
        )
    }

    private fun HeadlessClient.tele(x: Int, z: Int) {
        command("tele $x $z 0")
        await("the teleport to $x, $z") { position?.takeIf { it == Coord(x, z, 0) } }
    }

    private fun HeadlessClient.held(): List<InvObj> = inventory(BACKPACK).filterNotNull()

    /** [victim], skulled and on 1 hitpoint with [items], killed at level 25 by one sure punch from [killer]. */
    private fun TestServer.kill(killer: HeadlessClient, victim: HeadlessClient, victimName: String, items: List<String>, setup: () -> Unit = {}) {
        killer.await("the login rebuild") { killer.position }
        victim.await("the login rebuild") { victim.position }
        killer.commandReply("sure max") { it.startsWith("Your attacks") }
        victim.commandReply("hit 9 me") { it.startsWith("Hit yourself") }
        for (command in items) victim.command("item $command")
        victim.await("the bag filled") { victim.held().takeIf { it.size == items.size } }
        victim.command("varp 172 1")
        setup()
        world.playerNamed(victimName)!!.skullTicks = 500
        killer.tele(3090, LEVEL_25)
        victim.tele(3091, LEVEL_25)
        killer.await("Attack given") { Unit.takeIf { killer.playerOps()[PlayerOps.ATTACK] == PlayerOps.ATTACK_TEXT } }
        killer.await("the victim in view") { killer.otherPlayers().takeIf { it.isNotEmpty() } }
        killer.playerOp(victim.index, PlayerOps.ATTACK)
        victim.await("[combat.dead]") { victim.messages().firstOrNull { it.text == "[combat.dead]" } }
        victim.await("the respawn", timeoutMillis = 10_000) { victim.position?.takeIf { it == Coord(3222, 3218) } }
    }

    private fun TestServer.groundFor(name: String) =
        world.groundObjs.visibleAt(world.playerNamed(name)!!, 3091, LEVEL_25, 0).map { InvObj(it.id, it.count) }.sortedBy { it.id }

    private fun World.keysOn(player: Player, vararg bits: Int) {
        player.vars[customVars.lootKeysVarp] = bits.fold(1 shl Skully.BIT_UNLOCKED) { v, bit -> v or (1 shl bit) }
    }

    @Test
    fun `the loot comes as a key, food to the floor when Skully is told so`(@TempDir dir: Path) {
        val saves = MemorySaveStore()
        server(dir, saves).use { server ->
            server.login("kai").use { killer ->
                server.login("lou").use { victim ->
                    val world = server.world
                    val kai = world.playerNamed("kai")!!
                    server.kill(killer, victim, "lou", listOf("379", "${superCombat.id}", "1277", "995 10")) { world.keysOn(kai, Skully.BIT_FOOD_TO_FLOOR) }
                    killer.await("the key") { killer.held().takeIf { InvObj(LootKeys.KEY0, 1) in it } }
                    assertEquals(setOf(GameObj(sword.id, 1), GameObj(coins.id, 10)), LootKeys.loot(kai, 0).toSet())
                    // Potions too, as his setting says (Codex review on #1086).
                    assertEquals(listOf(InvObj(lobster.id, 1), InvObj(superCombat.id, 1)), server.groundFor("kai"), "the food and potion on the floor")
                    // Saved with the key at once, not at the next autosave (Codex review on #1086).
                    val saved = saves.read(SaveStore.saveKey("kai")!!)!!
                    assertTrue("\"lootKeys\"" in saved && "${LootKeys.KEY0}" in saved, "kai's save holds the key and its loot")
                }
            }
        }
    }

    @Test
    fun `a victim's keys go to a killer with keys off, the rest of the loot to the floor`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("max").use { killer ->
                server.login("ned").use { victim ->
                    val world = server.world
                    val ned = world.playerNamed("ned")!!
                    server.kill(killer, victim, "ned", listOf("${LootKeys.KEY0 + 2}", "1277")) {
                        ned.lootKeys[2][0] = GameObj(coins.id, 5_000)
                    }
                    killer.await("ned's key") { killer.held().takeIf { InvObj(LootKeys.KEY0, 1) in it } }
                    assertEquals(listOf(GameObj(coins.id, 5_000)), LootKeys.loot(world.playerNamed("max")!!, 0), "in max's first free key")
                    assertTrue(ned.lootKeys.all { it.isEmpty() }, "ned's keys are emptied")
                    assertTrue(victim.held().none { LootKeys.isKey(it.id) }, "and gone from his backpack")
                    assertEquals(listOf(InvObj(sword.id, 1)), server.groundFor("max"))
                }
            }
        }
    }

    @Test
    fun `past five keys the rest are deleted`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("oli").use { killer ->
                server.login("pam").use { victim ->
                    val world = server.world
                    val oli = world.playerNamed("oli")!!
                    killer.await("the login rebuild") { killer.position }
                    for (key in LootKeys.KEYS) killer.command("item $key")
                    killer.await("five keys") { killer.held().takeIf { it.size == LootKeys.MAX } }
                    server.kill(killer, victim, "pam", listOf("1277")) { world.keysOn(oli) }
                    killer.await("[loot_key.limit]") { killer.messages().firstOrNull { it.text == "[${LootKeyLines.LIMIT.key}]" } }
                    assertEquals(LootKeys.MAX, killer.held().size)
                    assertEquals(emptyList(), server.groundFor("oli"), "the deleted key's loot is gone")
                }
            }
        }
    }

    @Test
    fun `a full backpack drops the key for the killer alone`(@TempDir dir: Path) {
        val saves = MemorySaveStore()
        server(dir, saves).use { server ->
            server.login("quin").use { killer ->
                server.login("rex").use { victim ->
                    val world = server.world
                    killer.await("the login rebuild") { killer.position }
                    killer.command("item 757 28")
                    killer.await("a full backpack") { killer.held().takeIf { it.size == 28 } }
                    server.kill(killer, victim, "rex", listOf("1277")) { world.keysOn(world.playerNamed("quin")!!) }
                    killer.await("the key on the floor") { server.groundFor("quin").takeIf { InvObj(LootKeys.KEY0, 1) in it } }
                    assertEquals(emptyList(), server.groundFor("rex"))
                    val key = world.groundObjs.visibleAt(world.playerNamed("quin")!!, 3091, LEVEL_25, 0).single { it.id == LootKeys.KEY0 }
                    assertTrue(key.ticksUntilDespawn in 190..LootKeys.FLOOR_TICKS, "two minutes: ${key.ticksUntilDespawn}")
                    assertEquals(listOf(GameObj(sword.id, 1)), LootKeys.loot(world.playerNamed("quin")!!, 0))
                    // Picked up with room made, the key is saved at once (Codex review on #1086).
                    val quin = world.playerNamed("quin")!!
                    val taken = java.util.concurrent.CompletableFuture<Boolean>()
                    world.npcScripts.later(1) {
                        quin.inventory.remove(quin.inventory.contents().first { it.second.id == book.id }.first)
                        taken.complete(world.groundObjs.take(quin, key))
                    }
                    assertTrue(taken.get(10, java.util.concurrent.TimeUnit.SECONDS), "the key taken")
                    val saved = saves.read(SaveStore.saveKey("quin")!!)!!
                    assertTrue("${LootKeys.KEY0}" in saved, "quin's save holds the key")
                }
            }
        }
    }

    @Test
    fun `a death no player made takes the keys and their loot`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("sid").use { client ->
                client.await("the login rebuild") { client.position }
                val sid = server.world.playerNamed("sid")!!
                client.command("item ${LootKeys.KEY0}")
                client.await("the key") { client.held().takeIf { it.isNotEmpty() } }
                sid.lootKeys[0][0] = GameObj(coins.id, 100)
                client.commandReply("hit 99 me") { it.startsWith("Hit yourself") }
                client.await("[combat.dead]") { client.messages().firstOrNull { it.text == "[combat.dead]" } }
                client.await("the respawn", timeoutMillis = 10_000) { Unit.takeIf { !sid.dead && sid.deathTick < 0 } }
                assertTrue(sid.inventory.count(LootKeys.KEY0) == 0L, "the key is gone, not kept")
                assertTrue(sid.lootKeys[0].isEmpty())
                assertTrue(server.world.deaths.graveOf(sid)?.items?.contents().orEmpty().none { it.second.id == coins.id || LootKeys.isKey(it.second.id) })
            }
        }
    }

    private companion object {
        const val LEVEL_25 = 3520 + 24 * 8
        const val BACKPACK = 93
    }
}
