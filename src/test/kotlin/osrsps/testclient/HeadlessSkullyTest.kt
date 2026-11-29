package osrsps.testclient

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir
import osrsps.game.GameRandom
import osrsps.game.NpcType
import osrsps.game.NpcTypes
import osrsps.game.ObjType
import osrsps.game.ObjTypes
import osrsps.game.SettingsSide
import osrsps.game.VarTypes
import osrsps.game.VarbitType
import osrsps.game.World
import osrsps.game.content.Ned
import osrsps.game.content.Skully
import osrsps.game.content.SkullyLines
import osrsps.game.npc.NpcSpawn
import osrsps.map.CollisionMap

/**
 * Loot keys, step N1, through the headless client: Skully in the Ferox Enclave sells the loot key enchantment for
 * 1,000,000 coins, refuses one short of it, and once it's bought his Settings turn the keys off and on, send food and
 * valuables to the floor, and change the valuable threshold; and his tally counts the keys claimed.
 */
class HeadlessSkullyTest {
    private val skully = NpcType(Skully.ID, "Skully", ops = listOf("Talk-to", null, "Value", "Settings", null), internalName = "wildy_hub_refugee1")

    private fun server(dir: Path, ironmanVarbit: Boolean = false) = TestServer(dir, cycleMillis = 30) { crcs, millis ->
        World(
            crcs, CollisionMap().apply { markLoaded(3139 shr 6, 3626 shr 6) }, npcTypes = NpcTypes.of(skully), random = GameRandom(3),
            objTypes = ObjTypes.of(ObjType(Ned.COINS, "Coins", stackable = true)),
            npcSpawns = listOf(NpcSpawn(skully, 3139, 3626, wander = 0, source = "test")), cycleMillis = millis,
            varTypes = if (ironmanVarbit) VarTypes(6_000, mapOf(SettingsSide.VARBIT_IRONMAN to VarbitType(499, 3, 5))) else VarTypes.NONE,
        )
    }

    private fun HeadlessClient.coins(): Long = inventory(BACKPACK).filterNotNull().filter { it.id == Ned.COINS }.sumOf { it.count.toLong() }

    private fun HeadlessClient.chat(what: String, key: String) {
        awaitDialogue(what) { it is DialogueView.Chat && key in it.text }
        continueDialogue()
    }

    @Test
    fun `he sells the enchantment for a million, and his settings change how the keys work`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("abe").use { client ->
                client.await("the login rebuild") { client.position }
                client.command("tele 3139 3624 0")
                client.await("there") { client.position?.takeIf { it == Coord(3139, 3624, 0) } }
                val world = server.world
                val abe = world.playerNamed("abe")!!
                val npc = world.npcs.all.first { it.type.id == Skully.ID }

                // Settings before buying: his complaint.
                client.npcOp(npc.index, Skully.SETTINGS)
                client.chat("not bought", SkullyLines.NOT_BOUGHT.key)
                client.await("the talk over") { Unit.takeIf { client.dialogueView == null } }

                // One coin short: not enough on them.
                client.command("item ${Ned.COINS} ${Skully.PRICE - 1}")
                client.await("the coins") { Unit.takeIf { client.coins() == Skully.PRICE - 1L } }
                buy(client, npc.index)
                client.chat("too poor", SkullyLines.PAY_POOR.key)
                assertFalse(Skully.unlocked(world, abe))
                assertEquals(Skully.PRICE - 1L, client.coins())

                client.command("item ${Ned.COINS} 1")
                client.await("a million") { Unit.takeIf { client.coins() == Skully.PRICE.toLong() } }
                buy(client, npc.index)
                client.chat("done", SkullyLines.PAY_DONE.key)
                assertTrue(Skully.keysOn(world, abe))
                client.await("paid") { Unit.takeIf { client.coins() == 0L } }

                // Settings: off, then the food and valuables to the floor, then a new threshold.
                client.npcOp(npc.index, Skully.SETTINGS)
                client.awaitDialogue("the settings") { it is DialogueView.Menu && it.options.first().contains(SkullyLines.TURN_OFF.key) }
                client.chooseOption(1)
                client.chat("turned off", SkullyLines.TURNED_OFF.key)
                assertFalse(Skully.keysOn(world, abe))

                client.npcOp(npc.index, Skully.SETTINGS)
                client.awaitDialogue("the settings") { it is DialogueView.Menu && it.options.first().contains(SkullyLines.TURN_ON.key) }
                client.chooseOption(2)
                client.chat("food floored", SkullyLines.FOOD_FLOORED.key)
                assertTrue(Skully.foodToFloor(world, abe))

                client.npcOp(npc.index, Skully.SETTINGS)
                client.awaitDialogue("the settings") { it is DialogueView.Menu && it.options[2].contains(SkullyLines.VALUABLES_TO_FLOOR.key) }
                client.chooseOption(3)
                client.chat("valuables floored", SkullyLines.VALUABLES_FLOORED.key)
                assertTrue(Skully.valuablesToFloor(world, abe))

                client.npcOp(npc.index, Skully.SETTINGS)
                client.awaitDialogue("the settings") { it is DialogueView.Menu && it.options[3].contains(SkullyLines.THRESHOLD.key) }
                client.chooseOption(4)
                client.chat("the threshold now", SkullyLines.THRESHOLD_NOW.key)
                client.awaitTicks(1)
                client.resumeCount(250_000)
                client.chat("the threshold set", SkullyLines.THRESHOLD_SET.key)
                assertEquals(250_000, Skully.threshold(world, abe))

                // Turned on again, and the tally with two keys claimed and some destroyed.
                client.npcOp(npc.index, Skully.SETTINGS)
                client.awaitDialogue("the settings") { it is DialogueView.Menu }
                client.chooseOption(1)
                client.chat("turned on", SkullyLines.TURNED_ON.key)
                assertTrue(Skully.keysOn(world, abe))
                abe.vars[world.customVars.lootKeysClaimedVarp] = 2
                abe.vars[world.customVars.lootValueClaimedVarp] = 300_000
                abe.vars[world.customVars.lootValueDestroyedVarp] = 1_000
                client.npcOp(npc.index, Skully.VALUE)
                client.awaitDialogue("the tally") { it is DialogueView.Chat && SkullyLines.CLAIMED_MANY_SOME.key in it.text }
            }
        }
    }

    @Test
    fun `an Ironman buys the enchantment too`(@TempDir dir: Path) {
        // The Wiki's Loot key, Ironman Mode: Ironmen "can unlock and receive loot keys, but they may not retrieve the
        // loot themselves" (Codex review on #1082).
        server(dir, ironmanVarbit = true).use { server ->
            server.login("ida").use { client ->
                client.await("the login rebuild") { client.position }
                client.command("tele 3139 3624 0")
                client.await("there") { client.position?.takeIf { it == Coord(3139, 3624, 0) } }
                val world = server.world
                val ida = world.playerNamed("ida")!!
                ida.vars.setVarbit(SettingsSide.VARBIT_IRONMAN, 1)
                assertTrue(Skully.ironman(ida))
                val npc = world.npcs.all.first { it.type.id == Skully.ID }
                client.command("item ${Ned.COINS} ${Skully.PRICE}")
                client.await("a million") { Unit.takeIf { client.coins() == Skully.PRICE.toLong() } }
                buy(client, npc.index)
                client.chat("done", SkullyLines.PAY_DONE.key)
                assertTrue(Skully.keysOn(world, ida))
                client.await("paid") { Unit.takeIf { client.coins() == 0L } }
            }
        }
    }

    /** Talk-to, the access option, Pay and Yes. */
    private fun buy(client: HeadlessClient, index: Int) {
        client.npcOp(index, Skully.TALK_TO)
        client.chat("his greeting", SkullyLines.GREETING.key)
        client.awaitDialogue("his menu") { it is DialogueView.Menu && SkullyLines.ACCESS_ASK.key in it.options[1] }
        client.chooseOption(2)
        client.chat("the ask", SkullyLines.ACCESS_ASK.key)
        client.chat("others' keys", SkullyLines.ACCESS_OTHERS.key)
        client.chat("the price", SkullyLines.ACCESS_PRICE.key)
        client.awaitDialogue("pay or not") { it is DialogueView.Menu }
        client.chooseOption(1)
        client.chat("pay", SkullyLines.PAY.key)
        client.chat("sure?", SkullyLines.PAY_SURE.key)
        client.awaitDialogue("the confirmation") { it is DialogueView.Menu && SkullyLines.PAY_TITLE.key in it.title }
        client.chooseOption(1)
    }

    private companion object {
        const val BACKPACK = 93
    }
}
