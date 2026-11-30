package osrsps.testclient

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir
import osrsps.game.GameRandom
import osrsps.game.NpcType
import osrsps.game.NpcTypes
import osrsps.game.ObjType
import osrsps.game.ObjTypes
import osrsps.game.VarTypes
import osrsps.game.Skill
import osrsps.game.VarbitType
import osrsps.game.World
import osrsps.game.content.Church
import osrsps.game.dialogue.Chatbox
import osrsps.game.content.StrongholdLines
import osrsps.game.content.StrongholdOfSecurity
import osrsps.game.loc.LocType
import osrsps.game.loc.LocTypes
import osrsps.game.loc.StaticLocs
import osrsps.game.zone.ZoneLoc
import osrsps.map.CollisionMap
import osrsps.map.LocCollisionType
import osrsps.map.LocShape

/**
 * Edgeville piece step 12 through the headless client and the registered handlers: the entrance down and the ladder
 * back up, the Dead Explorer's notes, a pair of Gates of War with the second one's question (wrong answers keep the
 * player back, the right one lets them through), the Gift of Peace once, and the portal refused and then taken. The
 * locs are placed as the 241 cache has them (types, shapes, angles and options), on open ground. The rl-client script
 * test-runner/examples/stronghold-of-security.json does the same on the real map.
 */
class HeadlessStrongholdOfSecurityTest {
    private fun type(id: Int, name: String, vararg ops: String?) =
        LocType(id, name, ops = ops.toList() + List(5 - ops.size) { null }, collision = LocCollisionType(width = 1, length = 1))

    private val types = LocTypes(
        listOf(
            type(StrongholdOfSecurity.ENTRANCE, "Entrance", "Climb-down"),
            type(StrongholdOfSecurity.LADDER_UP, "Ladder", "Climb-up"),
            type(StrongholdOfSecurity.GATE_OF_WAR_LEFT, "Gate of War", "Open"),
            type(StrongholdOfSecurity.GATE_OF_WAR_RIGHT, "Gate of War", "Open"),
            type(StrongholdOfSecurity.DEAD_EXPLORER, "Dead Explorer", "Search"),
            type(StrongholdOfSecurity.GIFT_OF_PEACE, "Gift of Peace", "Open"),
            type(StrongholdOfSecurity.PORTAL, "Portal", "Use"),
            type(StrongholdOfSecurity.WAR_LADDER_DOWN, "Ladder", "Climb-down"),
            type(StrongholdOfSecurity.FAMINE_LADDER_UP, "Ladder", "Climb-up"),
            type(StrongholdOfSecurity.FAMINE_ROPE, "Rope", "Climb-up"),
            type(StrongholdOfSecurity.RICKETY_DOOR_LEFT, "Rickety door", "Open"),
            type(StrongholdOfSecurity.RICKETY_DOOR_RIGHT, "Rickety door", "Open"),
            type(StrongholdOfSecurity.GRAIN_OF_PLENTY, "Grain of Plenty", "Search"),
            type(StrongholdOfSecurity.FAMINE_PORTAL, "Portal", "Use"),
            type(StrongholdOfSecurity.FAMINE_LADDER_DOWN, "Ladder", "Climb-down"),
            type(StrongholdOfSecurity.PESTILENCE_VINE_UP, "Dripping vine", "Climb-up"),
            type(StrongholdOfSecurity.PESTILENCE_ROPE, "Goo covered vine", "Climb-up"),
            type(StrongholdOfSecurity.OOZING_BARRIER_LEFT, "Oozing barrier", "Open"),
            type(StrongholdOfSecurity.OOZING_BARRIER_RIGHT, "Oozing barrier", "Open"),
            type(StrongholdOfSecurity.BOX_OF_HEALTH, "Box of Health", "Open"),
            type(StrongholdOfSecurity.PESTILENCE_PORTAL, "Portal", "Use"),
            type(StrongholdOfSecurity.PESTILENCE_VINE_DOWN, "Dripping vine", "Climb-down"),
            type(StrongholdOfSecurity.DEATH_LADDER_UP, "Boney ladder", "Climb-up"),
            type(StrongholdOfSecurity.BONE_CHAIN, "Bone Chain", "Climb-up"),
            type(StrongholdOfSecurity.PORTAL_OF_DEATH_LEFT, "Portal of Death", "Open"),
            type(StrongholdOfSecurity.PORTAL_OF_DEATH_RIGHT, "Portal of Death", "Open"),
            type(StrongholdOfSecurity.CRADLE_OF_LIFE, "Cradle of Life", "Search"),
            type(StrongholdOfSecurity.DEATH_PORTAL, "Portal", "Use"),
            type(StrongholdOfSecurity.NOTICE, "Notice", "Read"),
        ).associateBy { it.id },
    )

    private val locs = listOf(
        ZoneLoc(StrongholdOfSecurity.ENTRANCE, LocShape.CENTREPIECE_STRAIGHT, 0, 3081, 3420, 0),
        ZoneLoc(StrongholdOfSecurity.LADDER_UP, LocShape.CENTREPIECE_STRAIGHT, 2, 1859, 5244, 0),
        ZoneLoc(StrongholdOfSecurity.LADDER_UP, LocShape.CENTREPIECE_STRAIGHT, 3, 1913, 5226, 0),
        ZoneLoc(StrongholdOfSecurity.DEAD_EXPLORER, LocShape.CENTREPIECE_STRAIGHT, 0, 1860, 5240, 0),
        ZoneLoc(StrongholdOfSecurity.GIFT_OF_PEACE, LocShape.CENTREPIECE_STRAIGHT, 0, 1907, 5222, 0),
        ZoneLoc(StrongholdOfSecurity.PORTAL, LocShape.CENTREPIECE_STRAIGHT, 0, 1863, 5238, 0),
        // The pair east of the reward room's south: west edges of x 1904 and 1907, rows 5203 and 5204.
        ZoneLoc(StrongholdOfSecurity.GATE_OF_WAR_LEFT, LocShape.WALL_STRAIGHT, 0, 1904, 5203, 0),
        ZoneLoc(StrongholdOfSecurity.GATE_OF_WAR_RIGHT, LocShape.WALL_STRAIGHT, 0, 1904, 5204, 0),
        ZoneLoc(StrongholdOfSecurity.GATE_OF_WAR_LEFT, LocShape.WALL_STRAIGHT, 0, 1907, 5203, 0),
        ZoneLoc(StrongholdOfSecurity.GATE_OF_WAR_RIGHT, LocShape.WALL_STRAIGHT, 0, 1907, 5204, 0),
        // The second floor, the Catacomb of Famine.
        ZoneLoc(StrongholdOfSecurity.WAR_LADDER_DOWN, LocShape.CENTREPIECE_STRAIGHT, 1, 1902, 5222, 0),
        ZoneLoc(StrongholdOfSecurity.FAMINE_LADDER_UP, LocShape.CENTREPIECE_STRAIGHT, 1, 2042, 5246, 0),
        ZoneLoc(StrongholdOfSecurity.FAMINE_ROPE, LocShape.CENTREPIECE_STRAIGHT, 0, 2017, 5210, 0),
        ZoneLoc(StrongholdOfSecurity.GRAIN_OF_PLENTY, LocShape.CENTREPIECE_STRAIGHT, 0, 2021, 5215, 0),
        ZoneLoc(StrongholdOfSecurity.FAMINE_PORTAL, LocShape.CENTREPIECE_STRAIGHT, 1, 2039, 5240, 0),
        // A pair on the west edge of x 1997 and the east edge of x 1999, rows 5215 and 5216.
        ZoneLoc(StrongholdOfSecurity.RICKETY_DOOR_LEFT, LocShape.WALL_STRAIGHT, 0, 1997, 5215, 0),
        ZoneLoc(StrongholdOfSecurity.RICKETY_DOOR_RIGHT, LocShape.WALL_STRAIGHT, 0, 1997, 5216, 0),
        ZoneLoc(StrongholdOfSecurity.RICKETY_DOOR_RIGHT, LocShape.WALL_STRAIGHT, 2, 1999, 5215, 0),
        ZoneLoc(StrongholdOfSecurity.RICKETY_DOOR_LEFT, LocShape.WALL_STRAIGHT, 2, 1999, 5216, 0),
        // The third floor, the Pit of Pestilence.
        ZoneLoc(StrongholdOfSecurity.FAMINE_LADDER_DOWN, LocShape.CENTREPIECE_STRAIGHT, 1, 2026, 5218, 0),
        ZoneLoc(StrongholdOfSecurity.PESTILENCE_VINE_UP, LocShape.CENTREPIECE_STRAIGHT, 0, 2123, 5251, 0),
        ZoneLoc(StrongholdOfSecurity.PESTILENCE_ROPE, LocShape.CENTREPIECE_STRAIGHT, 3, 2150, 5278, 0),
        ZoneLoc(StrongholdOfSecurity.BOX_OF_HEALTH, LocShape.CENTREPIECE_STRAIGHT, 0, 2144, 5280, 0),
        ZoneLoc(StrongholdOfSecurity.PESTILENCE_PORTAL, LocShape.CENTREPIECE_STRAIGHT, 1, 2120, 5258, 0),
        // A pair on the west edges of x 2124 and 2127, rows 5287 and 5288.
        ZoneLoc(StrongholdOfSecurity.OOZING_BARRIER_RIGHT, LocShape.WALL_STRAIGHT, 0, 2124, 5287, 0),
        ZoneLoc(StrongholdOfSecurity.OOZING_BARRIER_LEFT, LocShape.WALL_STRAIGHT, 0, 2124, 5288, 0),
        ZoneLoc(StrongholdOfSecurity.OOZING_BARRIER_RIGHT, LocShape.WALL_STRAIGHT, 0, 2127, 5287, 0),
        ZoneLoc(StrongholdOfSecurity.OOZING_BARRIER_LEFT, LocShape.WALL_STRAIGHT, 0, 2127, 5288, 0),
        // The fourth floor, the Sepulchre of Death.
        ZoneLoc(StrongholdOfSecurity.PESTILENCE_VINE_DOWN, LocShape.CENTREPIECE_STRAIGHT, 0, 2148, 5284, 0),
        ZoneLoc(StrongholdOfSecurity.DEATH_LADDER_UP, LocShape.CENTREPIECE_STRAIGHT, 3, 2358, 5216, 0),
        ZoneLoc(StrongholdOfSecurity.BONE_CHAIN, LocShape.CENTREPIECE_STRAIGHT, 1, 2309, 5240, 0),
        ZoneLoc(StrongholdOfSecurity.BONE_CHAIN, LocShape.CENTREPIECE_STRAIGHT, 0, 2350, 5215, 0),
        ZoneLoc(StrongholdOfSecurity.CRADLE_OF_LIFE, LocShape.CENTREPIECE_STRAIGHT, 0, 2344, 5214, 0),
        ZoneLoc(StrongholdOfSecurity.DEATH_PORTAL, LocShape.CENTREPIECE_STRAIGHT, 3, 2365, 5212, 0),
        ZoneLoc(StrongholdOfSecurity.NOTICE, LocShape.CENTREPIECE_DIAGONAL, 1, 2349, 5211, 0),
        // A pair on the north edges of z 5218 and 5221, columns 2355 and 2356.
        ZoneLoc(StrongholdOfSecurity.PORTAL_OF_DEATH_RIGHT, LocShape.WALL_STRAIGHT, 1, 2355, 5218, 0),
        ZoneLoc(StrongholdOfSecurity.PORTAL_OF_DEATH_LEFT, LocShape.WALL_STRAIGHT, 1, 2356, 5218, 0),
        ZoneLoc(StrongholdOfSecurity.PORTAL_OF_DEATH_RIGHT, LocShape.WALL_STRAIGHT, 1, 2355, 5221, 0),
        ZoneLoc(StrongholdOfSecurity.PORTAL_OF_DEATH_LEFT, LocShape.WALL_STRAIGHT, 1, 2356, 5221, 0),
    )

    private val gate = NpcType(StrongholdOfSecurity.GATE_OF_WAR_NPC, "Gate of War", ops = listOf("talk", null, null, null, null))
    private val famineDoor = NpcType(StrongholdOfSecurity.FAMINE_DOOR_NPC, "Rickety door", ops = listOf("talk", null, null, null, null))
    private val pestDoor = NpcType(StrongholdOfSecurity.PESTILENCE_DOOR_NPC, "Oozing barrier", ops = listOf("talk", null, null, null, null))
    private val deathDoor = NpcType(StrongholdOfSecurity.DEATH_DOOR_NPC, "Portal of Death", ops = listOf("talk", null, null, null, null))

    private fun server(dir: Path) = TestServer(dir) { crcs, millis ->
        val map = CollisionMap().apply {
            markLoaded(3081 shr 6, 3420 shr 6)
            markLoaded(1859 shr 6, 5244 shr 6)
            markLoaded(2021 shr 6, 5215 shr 6)
            markLoaded(2144 shr 6, 5280 shr 6)
            markLoaded(2344 shr 6, 5214 shr 6)
        }
        World(
            crcs, map, random = GameRandom(12), locTypes = types, staticLocs = StaticLocs().apply { locs.forEach(::add) },
            objTypes = ObjTypes.of(
                ObjType(StrongholdOfSecurity.COINS, "Coins", stackable = true), ObjType(StrongholdOfSecurity.NOTES, "Stronghold notes"),
                ObjType(StrongholdOfSecurity.FANCY_BOOTS, "Fancy boots"), ObjType(StrongholdOfSecurity.FIGHTING_BOOTS, "Fighting boots"),
            ),
            npcTypes = NpcTypes.of(gate, famineDoor, pestDoor, deathDoor),
            varTypes = VarTypes(
                VARP_COUNT,
                mapOf(
                    StrongholdOfSecurity.VARBIT_FLAP to VarbitType(VARP_SOS_EMOTE, 0, 0),
                    StrongholdOfSecurity.VARBIT_SLAP_HEAD to VarbitType(VARP_SOS_EMOTE, 1, 1),
                    StrongholdOfSecurity.VARBIT_IDEA to VarbitType(VARP_SOS_EMOTE, 2, 2),
                    StrongholdOfSecurity.VARBIT_STAMP to VarbitType(VARP_SOS_EMOTE, 3, 3),
                ),
            ),
            scenarios = osrsps.game.Scenarios(listOf(osrsps.game.Scenario.parse("gift", """{ "position": { "x": 1907, "z": 5223 } }"""))),
            cycleMillis = millis,
        )
    }

    private fun HeadlessClient.tele(x: Int, z: Int, level: Int) {
        command("tele $x $z $level")
        await("the teleport to $x, $z, $level") { position?.takeIf { it == Coord(x, z, level) } }
    }

    private fun HeadlessClient.awaitAt(x: Int, z: Int, level: Int) =
        assertEquals(Coord(x, z, level), await("$x, $z, $level") { position?.takeIf { it == Coord(x, z, level) } })

    private fun HeadlessClient.seen(text: String) = await(text) { messages().firstOrNull { it.text == text } }

    private fun HeadlessClient.message(line: String) =
        awaitDialogue("the box $line") { it is DialogueView.Message && it.text == "[$line]" }

    @Test
    fun `the entrance climbs down to the first floor and its ladders climb back up beside it`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("alice").use { client ->
                client.await("the login rebuild") { client.position }
                client.tele(3081, 3421, 0)
                client.locOp(StrongholdOfSecurity.ENTRANCE, 3081, 3420, StrongholdOfSecurity.CLIMB_DOWN)
                client.awaitAt(StrongholdOfSecurity.LANDING.x, StrongholdOfSecurity.LANDING.z, 0)
                assertEquals(0, client.messages().count { it.text.startsWith("[diary.task_done") }, "the first floor isn't the diary's second level")
                client.locOp(StrongholdOfSecurity.LADDER_UP, 1859, 5244, StrongholdOfSecurity.CLIMB_UP)
                client.awaitAt(Church.STRONGHOLD.x, Church.STRONGHOLD.z, 0)
                client.tele(1913, 5225, 0)
                client.locOp(StrongholdOfSecurity.LADDER_UP, 1913, 5226, StrongholdOfSecurity.CLIMB_UP)
                client.awaitAt(Church.STRONGHOLD.x, Church.STRONGHOLD.z, 0)
            }
        }
    }

    @Test
    fun `the Dead Explorer gives the notes once while they are carried`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("alice").use { client ->
                client.await("the login rebuild") { client.position }
                client.tele(1860, 5241, 0)
                client.locOp(StrongholdOfSecurity.DEAD_EXPLORER, 1860, 5240, StrongholdOfSecurity.SEARCH)
                client.seen("[${StrongholdLines.EXPLORER_FIND.key}]")
                client.await("the notes") { client.inventory(BACKPACK).firstOrNull { it?.id == StrongholdOfSecurity.NOTES } }
                client.locOp(StrongholdOfSecurity.DEAD_EXPLORER, 1860, 5240, StrongholdOfSecurity.SEARCH)
                client.seen("[${StrongholdLines.EXPLORER_NOTHING.key}]")
                assertEquals(1, client.inventory(BACKPACK).count { it?.id == StrongholdOfSecurity.NOTES })
            }
        }
    }

    @Test
    fun `the second gate of a pair asks, a wrong answer keeps the player back, the right one lets them through`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("alice").use { client ->
                client.await("the login rebuild") { client.position }
                // The first gate of the pair, from the room into the passage: never asks.
                client.tele(1903, 5203, 0)
                client.locOp(StrongholdOfSecurity.GATE_OF_WAR_LEFT, 1904, 5203, StrongholdOfSecurity.OPEN)
                client.awaitAt(1904, 5203, 0)
                client.tele(1903, 5204, 0)
                client.locOp(StrongholdOfSecurity.GATE_OF_WAR_RIGHT, 1904, 5204, StrongholdOfSecurity.OPEN)
                client.awaitAt(1904, 5204, 0)

                // The second gate, from the passage: it may let the player straight through, or ask.
                var wrong = false
                var right = false
                var straight = false
                repeat(40) {
                    if (wrong && right && straight) return@repeat
                    client.tele(1906, 5203, 0)
                    client.locOp(StrongholdOfSecurity.GATE_OF_WAR_LEFT, 1907, 5203, StrongholdOfSecurity.OPEN)
                    val asked = client.await("through or asked") {
                        if (client.position == Coord(1907, 5203, 0)) false
                        else (client.dialogueView as? DialogueView.Chat)?.takeIf { it.name == "Gate of War" }?.let { true }
                    }
                    if (!asked) {
                        straight = true
                        return@repeat
                    }
                    val chat = client.dialogueView as DialogueView.Chat
                    val number = QUESTION.matchEntire(chat.text)!!.groupValues[1].toInt()
                    val question = StrongholdLines.QUESTIONS[number - 1]
                    client.continueDialogue()
                    val menu = client.awaitDialogue("the answers") { it is DialogueView.Menu } as DialogueView.Menu
                    assertEquals(question.options.map { "[${it.key}]" }, menu.options)
                    val pick = if (!wrong) (1..question.options.size).first { it != question.right } else question.right
                    client.chooseOption(pick)
                    client.awaitDialogue("the reply") { it is DialogueView.Chat && it.text == "[${question.replies[pick - 1].key}]" }
                    client.continueDialogue()
                    if (pick == question.right) {
                        client.awaitAt(1907, 5203, 0)
                        right = true
                    } else {
                        client.await("the box closed") { Unit.takeIf { client.dialogueView == null } }
                        assertEquals(Coord(1906, 5203, 0), client.position)
                        wrong = true
                    }
                }
                assertTrue(wrong && right && straight, "wrong $wrong, right $right, straight $straight")
            }
        }
    }

    @Test
    fun `the Gift of Peace pays once, then the portal takes the player to it and the gates stop asking`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("alice").use { client ->
                client.await("the login rebuild") { client.position }
                // Combat level 3 and nothing claimed: the portal refuses.
                client.tele(1863, 5239, 0)
                client.locOp(StrongholdOfSecurity.PORTAL, 1863, 5238, StrongholdOfSecurity.USE)
                client.message(StrongholdLines.PORTAL_REFUSE.key)
                client.continueDialogue()

                client.tele(1907, 5223, 0)
                client.locOp(StrongholdOfSecurity.GIFT_OF_PEACE, 1907, 5222, StrongholdOfSecurity.OPEN)
                client.message(StrongholdLines.GIFT_OPEN.key)
                client.continueDialogue()
                client.message(StrongholdLines.GIFT_REWARD.key)
                client.continueDialogue()
                assertEquals(StrongholdOfSecurity.GIFT_COINS, client.await("the coins") {
                    client.inventory(BACKPACK).firstOrNull { it?.id == StrongholdOfSecurity.COINS }?.count
                })
                assertEquals(1, client.await("the Flap emote") { client.varp(VARP_SOS_EMOTE).takeIf { it != 0 } })
                client.locOp(StrongholdOfSecurity.GIFT_OF_PEACE, 1907, 5222, StrongholdOfSecurity.OPEN)
                client.message(StrongholdLines.GIFT_CLAIMED.key)
                client.continueDialogue()
                assertEquals(StrongholdOfSecurity.GIFT_COINS, client.inventory(BACKPACK).firstOrNull { it?.id == StrongholdOfSecurity.COINS }?.count)

                client.tele(1863, 5239, 0)
                client.locOp(StrongholdOfSecurity.PORTAL, 1863, 5238, StrongholdOfSecurity.USE)
                client.awaitAt(StrongholdOfSecurity.PORTAL_LANDING.x, StrongholdOfSecurity.PORTAL_LANDING.z, 0)

                repeat(6) {
                    client.tele(1906, 5203, 0)
                    client.locOp(StrongholdOfSecurity.GATE_OF_WAR_LEFT, 1907, 5203, StrongholdOfSecurity.OPEN)
                    client.awaitAt(1907, 5203, 0)
                }
            }
        }
    }

    @Test
    fun `the Gift of Peace pays no coins in a scenario, whose reset marks it unclaimed again (R75B-4)`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("alice").use { client ->
                client.await("the login rebuild") { client.position }
                client.commandReply("scenario gift") { it.startsWith("Started") }
                client.awaitAt(1907, 5223, 0)
                client.locOp(StrongholdOfSecurity.GIFT_OF_PEACE, 1907, 5222, StrongholdOfSecurity.OPEN)
                client.message(StrongholdLines.GIFT_OPEN.key)
                client.continueDialogue()
                client.message(StrongholdLines.GIFT_REWARD.key)
                client.continueDialogue()
                assertEquals(1, client.await("the Flap emote") { client.varp(VARP_SOS_EMOTE).takeIf { it != 0 } })
                assertTrue(client.inventory(BACKPACK).none { it?.id == StrongholdOfSecurity.COINS }, "no coins in the scenario")
            }
        }
    }

    @Test
    fun `the ladder down reaches the Catacomb of Famine, whose ladder, rope, doors, Grain of Plenty and portal work`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("alice").use { client ->
                client.await("the login rebuild") { client.position }
                client.tele(1903, 5222, 0)
                client.locOp(StrongholdOfSecurity.WAR_LADDER_DOWN, 1902, 5222, StrongholdOfSecurity.CLIMB_DOWN)
                client.awaitAt(StrongholdOfSecurity.FAMINE_LANDING.x, StrongholdOfSecurity.FAMINE_LANDING.z, 0)
                // The second level is the Varrock easy diary's task.
                client.await("the diary task") { Unit.takeIf { client.messages().count { it.text.startsWith("[diary.task_done") } == 1 } }
                client.locOp(StrongholdOfSecurity.FAMINE_LADDER_UP, 2042, 5246, StrongholdOfSecurity.CLIMB_UP)
                client.awaitAt(StrongholdOfSecurity.WAR_LADDER_DOWN_LANDING.x, StrongholdOfSecurity.WAR_LADDER_DOWN_LANDING.z, 0)
                client.tele(2017, 5211, 0)
                client.locOp(StrongholdOfSecurity.FAMINE_ROPE, 2017, 5210, StrongholdOfSecurity.CLIMB_UP)
                client.awaitAt(StrongholdOfSecurity.FAMINE_LANDING.x, StrongholdOfSecurity.FAMINE_LANDING.z, 0)

                // Combat level 3 and the grain not searched: the portal refuses.
                client.tele(2040, 5240, 0)
                client.locOp(StrongholdOfSecurity.FAMINE_PORTAL, 2039, 5240, StrongholdOfSecurity.USE)
                client.message(StrongholdLines.PORTAL_REFUSE.key)
                client.continueDialogue()

                // The first door of the pair never asks; the second (from the passage, an east edge) may.
                client.tele(1996, 5215, 0)
                client.locOp(StrongholdOfSecurity.RICKETY_DOOR_LEFT, 1997, 5215, StrongholdOfSecurity.OPEN)
                client.awaitAt(1997, 5215, 0)
                var asked = false
                repeat(20) {
                    if (asked) return@repeat
                    client.tele(1999, 5215, 0)
                    client.locOp(StrongholdOfSecurity.RICKETY_DOOR_RIGHT, 1999, 5215, StrongholdOfSecurity.OPEN)
                    asked = client.await("through or asked") {
                        if (client.position == Coord(2000, 5215, 0)) false
                        else (client.dialogueView as? DialogueView.Chat)?.takeIf { it.name == "Rickety door" }?.let { true }
                    }
                }
                assertTrue(asked, "the rickety door asked")
                client.tele(2021, 5216, 0)
                client.locOp(StrongholdOfSecurity.GRAIN_OF_PLENTY, 2021, 5215, StrongholdOfSecurity.SEARCH)
                client.message(StrongholdLines.GRAIN_OPEN.key)
                client.continueDialogue()
                client.message(StrongholdLines.GRAIN_REWARD.key)
                client.continueDialogue()
                assertEquals(StrongholdOfSecurity.GRAIN_COINS, client.await("the coins") {
                    client.inventory(BACKPACK).firstOrNull { it?.id == StrongholdOfSecurity.COINS }?.count
                })
                assertEquals(2, client.await("the Slap Head emote") { client.varp(VARP_SOS_EMOTE).takeIf { it != 0 } })
                client.locOp(StrongholdOfSecurity.GRAIN_OF_PLENTY, 2021, 5215, StrongholdOfSecurity.SEARCH)
                client.message(StrongholdLines.GRAIN_CLAIMED.key)
                client.continueDialogue()

                client.tele(2040, 5240, 0)
                client.locOp(StrongholdOfSecurity.FAMINE_PORTAL, 2039, 5240, StrongholdOfSecurity.USE)
                client.seen("[${StrongholdLines.PORTAL_ENTER.key}]")
                client.awaitAt(StrongholdOfSecurity.FAMINE_PORTAL_LANDING.x, StrongholdOfSecurity.FAMINE_PORTAL_LANDING.z, 0)
                // The grain searched, the floor's doors stop asking.
                repeat(6) {
                    client.tele(1999, 5216, 0)
                    client.locOp(StrongholdOfSecurity.RICKETY_DOOR_LEFT, 1999, 5216, StrongholdOfSecurity.OPEN)
                    client.awaitAt(2000, 5216, 0)
                }
            }
        }
    }

    @Test
    fun `the second gate opened from beside it along its wall still asks (R12B-2)`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("alice").use { client ->
                client.await("the login rebuild") { client.position }
                // One tile north of the right leaf (1904,5204), on the passage side: the player crosses in the leaf's
                // row, where the pair's other door is, so the door may ask as from the leaf's own row.
                var asked = false
                repeat(20) {
                    if (asked) return@repeat
                    client.tele(1904, 5205, 0)
                    client.locOp(StrongholdOfSecurity.GATE_OF_WAR_RIGHT, 1904, 5204, StrongholdOfSecurity.OPEN)
                    asked = client.await("through or asked") {
                        if (client.position == Coord(1903, 5204, 0)) false
                        else (client.dialogueView as? DialogueView.Chat)?.takeIf { it.name == "Gate of War" }?.let { true }
                    }
                }
                assertTrue(asked, "the gate asked from beside it")
            }
        }
    }

    @Test
    fun `the Catacomb's ladder down reaches the Pit of Pestilence, whose vine, rope, barriers, Box of Health and portal work`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("alice").use { client ->
                client.await("the login rebuild") { client.position }
                client.tele(2026, 5217, 0)
                client.locOp(StrongholdOfSecurity.FAMINE_LADDER_DOWN, 2026, 5218, StrongholdOfSecurity.CLIMB_DOWN)
                client.awaitAt(StrongholdOfSecurity.PESTILENCE_LANDING.x, StrongholdOfSecurity.PESTILENCE_LANDING.z, 0)
                client.locOp(StrongholdOfSecurity.PESTILENCE_VINE_UP, 2123, 5251, StrongholdOfSecurity.CLIMB_UP)
                client.awaitAt(StrongholdOfSecurity.FAMINE_LADDER_DOWN_LANDING.x, StrongholdOfSecurity.FAMINE_LADDER_DOWN_LANDING.z, 0)
                client.tele(2150, 5279, 0)
                client.locOp(StrongholdOfSecurity.PESTILENCE_ROPE, 2150, 5278, StrongholdOfSecurity.CLIMB_UP)
                client.awaitAt(StrongholdOfSecurity.PESTILENCE_LANDING.x, StrongholdOfSecurity.PESTILENCE_LANDING.z, 0)

                // Combat level 3 and the box not opened: the portal refuses.
                client.tele(2121, 5258, 0)
                client.locOp(StrongholdOfSecurity.PESTILENCE_PORTAL, 2120, 5258, StrongholdOfSecurity.USE)
                client.message(StrongholdLines.PORTAL_REFUSE.key)
                client.continueDialogue()

                // The pair's first barrier never asks; the second, from the passage, may.
                client.tele(2123, 5288, 0)
                client.locOp(StrongholdOfSecurity.OOZING_BARRIER_LEFT, 2124, 5288, StrongholdOfSecurity.OPEN)
                client.awaitAt(2124, 5288, 0)
                var asked = false
                repeat(20) {
                    if (asked) return@repeat
                    client.tele(2126, 5288, 0)
                    client.locOp(StrongholdOfSecurity.OOZING_BARRIER_LEFT, 2127, 5288, StrongholdOfSecurity.OPEN)
                    asked = client.await("through or asked") {
                        if (client.position == Coord(2127, 5288, 0)) false
                        else (client.dialogueView as? DialogueView.Chat)?.takeIf { it.name == "Oozing barrier" }?.let { true }
                    }
                }
                assertTrue(asked, "the oozing barrier asked")

                // A lowered stat comes back with the box; a boosted one stays.
                client.command("boost strength 0")
                client.await("Strength lowered") { client.stat(Skill.STRENGTH.id)?.takeIf { it.level == 0 } }
                client.command("boost attack 5")
                client.await("Attack boosted") { client.stat(Skill.ATTACK.id)?.takeIf { it.level == 5 } }
                client.tele(2145, 5280, 0)
                client.locOp(StrongholdOfSecurity.BOX_OF_HEALTH, 2144, 5280, StrongholdOfSecurity.OPEN)
                client.message(StrongholdLines.BOX_OPEN.key)
                client.continueDialogue()
                client.message(StrongholdLines.BOX_REWARD.key)
                client.continueDialogue()
                assertEquals(StrongholdOfSecurity.BOX_COINS, client.await("the coins") {
                    client.inventory(BACKPACK).firstOrNull { it?.id == StrongholdOfSecurity.COINS }?.count
                })
                assertEquals(4, client.await("the Idea emote") { client.varp(VARP_SOS_EMOTE).takeIf { it != 0 } })
                assertEquals(1, client.stat(Skill.STRENGTH.id)?.level)
                assertEquals(5, client.stat(Skill.ATTACK.id)?.level)
                client.locOp(StrongholdOfSecurity.BOX_OF_HEALTH, 2144, 5280, StrongholdOfSecurity.OPEN)
                client.message(StrongholdLines.BOX_CLAIMED.key)
                client.continueDialogue()

                client.tele(2121, 5258, 0)
                client.locOp(StrongholdOfSecurity.PESTILENCE_PORTAL, 2120, 5258, StrongholdOfSecurity.USE)
                client.seen("[${StrongholdLines.PORTAL_ENTER.key}]")
                client.awaitAt(StrongholdOfSecurity.PESTILENCE_PORTAL_LANDING.x, StrongholdOfSecurity.PESTILENCE_PORTAL_LANDING.z, 0)
                repeat(6) {
                    client.tele(2126, 5288, 0)
                    client.locOp(StrongholdOfSecurity.OOZING_BARRIER_LEFT, 2127, 5288, StrongholdOfSecurity.OPEN)
                    client.awaitAt(2127, 5288, 0)
                }
            }
        }
    }

    /** An item box, whose text the headless client doesn't read. */
    private fun HeadlessClient.objbox(what: String) {
        awaitDialogue(what) { it is DialogueView.Other && it.interfaceId == Chatbox.OBJECTBOX }
        resumePause(Chatbox.OBJECTBOX, Chatbox.OBJECTBOX_UNIVERSE, 0)
    }

    private fun HeadlessClient.pickBoots(option: Int) {
        val texts = listOf(StrongholdLines.CRADLE_FANCY, StrongholdLines.CRADLE_FIGHTING).map { "[${it.key}]" }
        awaitDialogue("the boots $texts") { it is DialogueView.Menu && it.options == texts }
        chooseOption(option)
        objbox("the boots given")
    }

    @Test
    fun `the Pit's vine down reaches the Sepulchre of Death, whose ladder, chains, portals, Cradle of Life, boots and portal work`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("alice").use { client ->
                client.await("the login rebuild") { client.position }
                client.tele(2148, 5283, 0)
                client.locOp(StrongholdOfSecurity.PESTILENCE_VINE_DOWN, 2148, 5284, StrongholdOfSecurity.CLIMB_DOWN)
                client.awaitAt(StrongholdOfSecurity.DEATH_LANDING.x, StrongholdOfSecurity.DEATH_LANDING.z, 0)
                client.locOp(StrongholdOfSecurity.DEATH_LADDER_UP, 2358, 5216, StrongholdOfSecurity.CLIMB_UP)
                client.awaitAt(StrongholdOfSecurity.PESTILENCE_VINE_DOWN_LANDING.x, StrongholdOfSecurity.PESTILENCE_VINE_DOWN_LANDING.z, 0)
                for ((x, z) in listOf(2310 to 5240, 2351 to 5215)) {
                    client.tele(x, z, 0)
                    client.locOp(StrongholdOfSecurity.BONE_CHAIN, x - 1, z, StrongholdOfSecurity.CLIMB_UP)
                    client.awaitAt(StrongholdOfSecurity.DEATH_LANDING.x, StrongholdOfSecurity.DEATH_LANDING.z, 0)
                }

                // The portal takes no combat level: refused until the Cradle is searched, even at 126.
                for (skill in listOf("attack", "strength", "defence", "hitpoints", "prayer", "magic", "ranged")) client.command("setlevel $skill 99")
                client.tele(2364, 5212, 0)
                client.locOp(StrongholdOfSecurity.DEATH_PORTAL, 2365, 5212, StrongholdOfSecurity.USE)
                client.message(StrongholdLines.PORTAL_REFUSE.key)
                client.continueDialogue()

                // The pair's first portal of death never asks; the second, from the passage, may.
                client.tele(2355, 5218, 0)
                client.locOp(StrongholdOfSecurity.PORTAL_OF_DEATH_RIGHT, 2355, 5218, StrongholdOfSecurity.OPEN)
                client.awaitAt(2355, 5219, 0)
                var asked = false
                repeat(20) {
                    if (asked) return@repeat
                    client.tele(2355, 5221, 0)
                    client.locOp(StrongholdOfSecurity.PORTAL_OF_DEATH_RIGHT, 2355, 5221, StrongholdOfSecurity.OPEN)
                    asked = client.await("through or asked") {
                        if (client.position == Coord(2355, 5222, 0)) false
                        else (client.dialogueView as? DialogueView.Chat)?.takeIf { it.name == "Portal of Death" }?.let { true }
                    }
                }
                assertTrue(asked, "the portal of death asked")

                client.tele(2349, 5212, 0)
                client.locOp(StrongholdOfSecurity.NOTICE, 2349, 5211, StrongholdOfSecurity.READ)
                client.message(StrongholdLines.NOTICE_READ.key)
                client.continueDialogue()

                // The Cradle: the Stamp emote, hitpoints back, no coins, and a pair of boots each time it is searched.
                client.command("boost hitpoints 50")
                client.await("Hitpoints lowered") { client.stat(Skill.HITPOINTS.id)?.takeIf { it.level == 50 } }
                client.tele(2345, 5214, 0)
                client.locOp(StrongholdOfSecurity.CRADLE_OF_LIFE, 2344, 5214, StrongholdOfSecurity.SEARCH)
                client.message(StrongholdLines.CRADLE_OPEN.key)
                client.continueDialogue()
                client.message(StrongholdLines.CRADLE_REWARD.key)
                client.continueDialogue()
                client.pickBoots(1)
                assertEquals(8, client.await("the Stamp emote") { client.varp(VARP_SOS_EMOTE).takeIf { it != 0 } })
                assertEquals(99, client.stat(Skill.HITPOINTS.id)?.level)
                client.await("the fancy boots") { client.inventory(BACKPACK).firstOrNull { it?.id == StrongholdOfSecurity.FANCY_BOOTS } }
                assertTrue(client.inventory(BACKPACK).none { it?.id == StrongholdOfSecurity.COINS }, "no coins from the Cradle")
                client.locOp(StrongholdOfSecurity.CRADLE_OF_LIFE, 2344, 5214, StrongholdOfSecurity.SEARCH)
                client.message(StrongholdLines.CRADLE_AGAIN.key)
                client.continueDialogue()
                client.pickBoots(2)
                client.await("the fighting boots") { client.inventory(BACKPACK).firstOrNull { it?.id == StrongholdOfSecurity.FIGHTING_BOOTS } }

                client.tele(2364, 5212, 0)
                client.locOp(StrongholdOfSecurity.DEATH_PORTAL, 2365, 5212, StrongholdOfSecurity.USE)
                client.seen("[${StrongholdLines.PORTAL_ENTER.key}]")
                client.awaitAt(StrongholdOfSecurity.DEATH_PORTAL_LANDING.x, StrongholdOfSecurity.DEATH_PORTAL_LANDING.z, 0)
                repeat(6) {
                    client.tele(2355, 5221, 0)
                    client.locOp(StrongholdOfSecurity.PORTAL_OF_DEATH_RIGHT, 2355, 5221, StrongholdOfSecurity.OPEN)
                    client.awaitAt(2355, 5222, 0)
                }
            }
        }
    }

    private companion object {
        const val BACKPACK = 93
        const val VARP_COUNT = 6_000
        const val VARP_SOS_EMOTE = 802
        val QUESTION = Regex("\\[stronghold_of_security\\.q(\\d+)]")
    }
}
