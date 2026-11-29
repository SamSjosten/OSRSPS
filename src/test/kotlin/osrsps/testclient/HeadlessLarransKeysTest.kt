package osrsps.testclient

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir
import osrsps.game.GameRandom
import osrsps.game.NpcStats
import osrsps.game.NpcType
import osrsps.game.NpcTypes
import osrsps.game.ObjType
import osrsps.game.ObjTypes
import osrsps.game.SeqNames
import osrsps.game.VarTypes
import osrsps.game.VarbitType
import osrsps.game.World
import osrsps.game.combat.NpcCombat
import osrsps.game.content.LarransKeyLines
import osrsps.game.content.LarransKeys
import osrsps.game.content.SlayersEnchantment
import osrsps.game.loc.LocType
import osrsps.game.loc.LocTypes
import osrsps.game.loc.StaticLocs
import osrsps.game.npc.NpcSpawn
import osrsps.game.skill.Slayer
import osrsps.game.skill.SlayerData
import osrsps.game.skill.SlayerMasterTask
import osrsps.game.skill.SlayerTask
import osrsps.game.zone.ZoneLoc
import osrsps.map.CollisionMap
import osrsps.map.LocCollisionType
import osrsps.map.LocShape

/**
 * Larran's keys, step N10, through the headless client: a key rolled on a Krystilia task kill drops with the monster's
 * loot; Krystilia's alone, and only in the Wilderness; the chests take a key for a roll of their table; and the odds
 * follow Mod Ash's formula.
 */
class HeadlessLarransKeysTest {
    private val cow = NpcType(2790, "Cow", size = 2, ops = listOf(null, "Attack", null, null, null), combatLevel = 2, internalName = "cow", params = mapOf(Slayer.PARAM_CATEGORY to 6), stats = NpcStats(hitpoints = 8))
    private val cows = SlayerTask(6219, 6, "cows", "Cows")
    private val items = (LarransKeys.SMALL + LarransKeys.BIG).map { it.item }.toSet() + LarransKeys.FISH.map { it.item } + LarransKeys.DAGONHAI
    // The 242 cache's cave crawler superior, naming the cave crawlers task (37) in param 50: its kill always gives a key.
    private val chasm = NpcType(7389, "Chasm Crawler", size = 3, ops = cow.ops, combatLevel = 68, internalName = "superior_cave_crawler", params = mapOf(Slayer.PARAM_CATEGORY to 37), stats = NpcStats(hitpoints = 60))
    private val crawlers = SlayerTask(6226, 37, "cave crawlers", "Cave crawlers")
    private val data = SlayerData(listOf(cows, crawlers), listOf(SlayerMasterTask(7, cows, 8, 40, 80), SlayerMasterTask(7, crawlers, 8, 40, 80)))

    /** A collection log page holding every chest reward, its ids made up. */
    private val catalog = osrsps.game.collection.CollectionLogCatalog(
        listOf(osrsps.game.collection.CollectionLogCatalog.Tab(0, 471, listOf(osrsps.game.collection.CollectionLogCatalog.Page(1, 0, 0, items.toList(), completedVarbit = null)))),
    )
    private val key = ObjType(LarransKeys.KEY, "Larran's key", stackable = true)

    private fun server(dir: Path, groupLoot: Boolean = false) = TestServer(dir, cycleMillis = 30) { crcs, millis ->
        val types = NpcTypes.of(cow, chasm)
        World(
            crcs, CollisionMap().apply { markLoaded(3090 shr 6, 3700 shr 6); markLoaded(3281 shr 6, 3659 shr 6) }, random = GameRandom(5),
            varTypes = VarTypes(6_000, mapOf(Slayer.VARBIT_MASTER to VarbitType(661, 2, 5), Slayer.VARBIT_POINTS to VarbitType(661, 6, 22), Slayer.VARBIT_STREAK to VarbitType(1077, 0, 13))),
            objTypes = ObjTypes.of(key, ObjType(SlayersEnchantment.ENCHANTMENT, "Slayer's enchantment"), *items.map { ObjType(it, "Item $it", stackable = true) }.toTypedArray()),
            locTypes = LocTypes(mapOf(LarransKeys.SMALL_CHEST to LocType(LarransKeys.SMALL_CHEST, "Larran's small chest", listOf("Unlock", "Check", null, null, null), LocCollisionType(width = 1, length = 1, interactType = 0)))),
            staticLocs = StaticLocs().apply { add(ZoneLoc(LarransKeys.SMALL_CHEST, LocShape.CENTREPIECE_STRAIGHT, 0, 3281, 3659, 0)) },
            npcTypes = types, npcSpawns = listOf(NpcSpawn(cow, 3092, 3700, wander = 0, source = "test")),
            npcCombat = NpcCombat.load(types, SeqNames.NONE), slayerData = data, cycleMillis = millis, collectionLogCatalog = catalog,
        ).also {
            // The cow as a Wilderness boss with group loot, which puts down its own drops.
            if (groupLoot) it.wildernessBosses.register(osrsps.game.content.WildernessBoss("test boss", setOf(cow.id), KILL_COUNT_VARP, group = true))
        }
    }

    @Test
    fun `a rolled key drops with the monster, on Krystilia's task in the Wilderness alone`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ken").use { client ->
                client.await("the login rebuild") { client.position }
                client.command("tele 3090 3700 0")
                client.await("there") { client.position?.takeIf { it == Coord(3090, 3700, 0) } }
                val world = server.world
                val ken = world.playerNamed("ken")!!
                val npc = world.npcs.all.first { it.type.id == cow.id }

                client.commandReply("slayer task cows 5 vannaka") { it.startsWith("Task") }
                assertFalse(LarransKeys.rolls(world, ken, npc, superior = true), "not Krystilia's task")
                client.commandReply("slayer task cows 5 krystilia") { it.startsWith("Task") }
                assertTrue(LarransKeys.rolls(world, ken, npc, superior = true), "a superior always drops one")

                // Earned through Slayer's kill credit: a superior on a Krystilia task in the Wilderness always gives one.
                client.commandReply("slayer task cave crawlers 5 krystilia") { it.startsWith("Task") }
                val index = client.commandReply("slayer superior") { it.startsWith("Put out") }.substringAfter("#").substringBefore(".").toInt()
                val superior = world.npcs.all.first { it.index == index }
                client.commandReply("kill $index") { it.startsWith("Killed") }
                client.await("the key on the floor") {
                    world.groundObjs.visibleAt(ken, superior.x, superior.z, 0).firstOrNull { it.id == LarransKeys.KEY }
                }
            }
        }
    }

    @Test
    fun `a key rolled on a boss with group loot still drops`(@TempDir dir: Path) {
        server(dir, groupLoot = true).use { server ->
            server.login("ken").use { client ->
                client.await("the login rebuild") { client.position }
                client.command("tele 3090 3700 0")
                client.await("there") { client.position?.takeIf { it == Coord(3090, 3700, 0) } }
                val world = server.world
                val ken = world.playerNamed("ken")!!
                val npc = world.npcs.all.first { it.type.id == cow.id }
                client.commandReply("slayer task cows 5 krystilia") { it.startsWith("Task") }
                // The roll stood in for, as no cow is a superior: this is about the boss's own loot skipping the key.
                LarransKeys.credited(world, ken, npc, superior = true)
                client.commandReply("kill cow") { it.startsWith("Killed") }
                client.await("the key on the floor") {
                    world.groundObjs.visibleAt(ken, npc.x, npc.z, 0).firstOrNull { it.id == LarransKeys.KEY }
                }
            }
        }
    }

    /** A seed whose first draw passes a 1 in [denominator] roll, and fails a 1 in [fails] one if given. */
    private fun luckySeed(denominator: Int, fails: Int? = null): Long = generateSequence(0L) { it + 1 }.first {
        GameRandom(it).chance(1, denominator) && (fails == null || !GameRandom(it).chance(1, fails))
    }

    /** On the game thread: the world's dice set to pass a 1 in [denominator] roll next, then Slayer's credit for [npc]. */
    private fun creditWithLuck(world: World, player: osrsps.game.Player, npc: osrsps.game.npc.Npc, denominator: Int, fails: Int? = null): Boolean {
        val done = java.util.concurrent.CompletableFuture<Boolean>()
        world.npcScripts.later(1) {
            world.random.reseed(luckySeed(denominator, fails))
            val rolls = SlayersEnchantment.rolls(world, player, npc)
            world.random.reseed(luckySeed(denominator, fails))
            // A superior's key takes no roll, so the enchantment's is the first draw.
            LarransKeys.credited(world, player, npc, superior = true)
            done.complete(rolls)
        }
        return done.get(10, java.util.concurrent.TimeUnit.SECONDS)
    }

    @Test
    fun `a Slayer's enchantment drops with the monster on Krystilia's task in the Wilderness alone`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ena").use { client ->
                client.await("the login rebuild") { client.position }
                val world = server.world
                val ena = world.playerNamed("ena")!!
                val npc = world.npcs.all.first { it.type.id == cow.id }
                val odds = SlayersEnchantment.chanceDenominator(npc.maxHitpoints)
                client.command("tele 3090 3700 0")
                client.await("there") { client.position?.takeIf { it == Coord(3090, 3700, 0) } }
                client.commandReply("slayer task cows 5 vannaka") { it.startsWith("Task") }
                assertFalse(creditWithLuck(world, ena, npc, odds), "not Krystilia's task")
                client.commandReply("slayer task cows 5 krystilia") { it.startsWith("Task") }
                assertTrue(creditWithLuck(world, ena, npc, odds), "Krystilia's, in the Wilderness")
                client.commandReply("kill cow") { it.startsWith("Killed") }
                client.await("the enchantment on the floor") {
                    world.groundObjs.visibleAt(ena, npc.x, npc.z, 0).firstOrNull { it.id == SlayersEnchantment.ENCHANTMENT }
                }
            }
        }
    }

    @Test
    fun `a Wilderness boss with group loot drops a Slayer's enchantment at 1 in 30`(@TempDir dir: Path) {
        server(dir, groupLoot = true).use { server ->
            server.login("bo").use { client ->
                client.await("the login rebuild") { client.position }
                val world = server.world
                val bo = world.playerNamed("bo")!!
                val npc = world.npcs.all.first { it.type.id == cow.id }
                client.command("tele 3090 3700 0")
                client.await("there") { client.position?.takeIf { it == Coord(3090, 3700, 0) } }
                client.commandReply("slayer task cows 5 krystilia") { it.startsWith("Task") }
                // The boss's 1 in 30, not the cow's own odds: a seed lucky at 30 but not at the cow's.
                val odds = SlayersEnchantment.chanceDenominator(npc.maxHitpoints)
                assertTrue(creditWithLuck(world, bo, npc, SlayersEnchantment.BOSS_CHANCE, fails = odds))
                client.commandReply("kill cow") { it.startsWith("Killed") }
                client.await("the enchantment on the floor") {
                    world.groundObjs.visibleAt(bo, npc.x, npc.z, 0).firstOrNull { it.id == SlayersEnchantment.ENCHANTMENT }
                }
            }
        }
    }

    @Test
    fun `the small chest takes a key for one roll of its table`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("lia").use { client ->
                client.await("the login rebuild") { client.position }
                client.commandReply("keys on") { it == "Dialogue shows keys" }
                client.command("tele 3281 3658 0")
                client.await("there") { client.position?.takeIf { it == Coord(3281, 3658, 0) } }
                client.locOp(LarransKeys.SMALL_CHEST, 3281, 3659, LarransKeys.UNLOCK)
                client.await("no key") { client.messages().firstOrNull { it.text == "[${LarransKeyLines.NO_KEY.key}]" } }

                client.command("item ${LarransKeys.KEY} 2")
                client.await("the keys") { client.inventory(BACKPACK).filterNotNull().takeIf { it.any { o -> o.id == LarransKeys.KEY } } }
                client.locOp(LarransKeys.SMALL_CHEST, 3281, 3659, LarransKeys.UNLOCK)
                client.await("opened") { client.messages().firstOrNull { it.text == "[${LarransKeyLines.OPENED.key}]" } }
                val held = client.await("a key used and the loot in") {
                    client.inventory(BACKPACK).filterNotNull().takeIf { it.firstOrNull { o -> o.id == LarransKeys.KEY }?.count == 1 && it.size == 2 }
                }
                val loot = held.filter { it.id != LarransKeys.KEY }
                assertEquals(1, loot.size, "one roll: $loot")
                assertTrue(loot.single().id in (LarransKeys.SMALL.map { it.item } + LarransKeys.FISH.map { it.item }))
                val lia = server.world.playerNamed("lia")!!
                assertEquals(loot.single().count, server.world.collectionLog.count(lia, loot.single().id), "the reward in the collection log")
            }
        }
    }

    @Test
    fun `the odds follow Mod Ash's formula`() {
        assertEquals(1972, LarransKeys.chanceDenominator(1))
        assertEquals(100, LarransKeys.chanceDenominator(80))
        assertEquals(100, LarransKeys.chanceDenominator(81))
        assertEquals(50, LarransKeys.chanceDenominator(350))
        assertEquals(50, LarransKeys.chanceDenominator(900))
        assertEquals(57, LarransKeys.SMALL.sumOf { it.weight })
        assertEquals(57, LarransKeys.BIG.sumOf { it.weight })
    }

    @Test
    fun `fish come at the chests' own Fishing levels, not the levels that catch them`() {
        val names = { level: Int, big: Boolean -> LarransKeys.fishFor(level, big).map { it.name } }
        assertEquals(listOf("Raw tuna", "Raw lobster", "Raw swordfish", "Raw monkfish"), names(1, false))
        assertEquals(listOf("Raw tuna", "Raw lobster", "Raw swordfish", "Raw monkfish", "Raw shark", "Raw sea turtle"), names(17, true))
        assertFalse("Raw shark" in names(30, false), "the small chest's sharks from 31")
        assertTrue("Raw manta ray" in names(33, false) && "Raw manta ray" in names(33, true))
        assertFalse("Raw manta ray" in names(32, true))
    }

    @Test
    fun `a Dagon'hai piece on the pre-roll is the big chest's whole reward`() {
        var hits = 0
        for (seed in 0L until 3_000L) {
            val out = LarransKeys.roll(GameRandom(seed), 99, LarransKeys.BIG, big = true) { it }
            if (out.any { it.id in LarransKeys.DAGONHAI }) {
                hits++
                assertEquals(1, out.size, "seed $seed: $out")
            } else {
                assertEquals(1, out.size, "seed $seed: one roll of the table")
            }
        }
        assertTrue(hits > 0, "some seed hits a piece")
    }

    private companion object {
        const val BACKPACK = 93
        const val KILL_COUNT_VARP = 5_000
    }
}
