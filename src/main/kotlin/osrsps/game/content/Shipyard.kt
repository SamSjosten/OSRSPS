package osrsps.game.content

import osrsps.game.World
import osrsps.game.dialogue.ChatAnim
import osrsps.game.dialogue.Dialogue
import osrsps.game.dialogue.Lines
import osrsps.game.script.ScriptContext

/** The shipyard workers' words, the Wiki's Transcript:Shipyard worker § Standard dialogue (read 2026-11-19). */
object ShipyardWorkerLines : Lines("shipyard_worker", "Transcript:Shipyard worker") {
    val HELLO = line("hello", "the player's greeting in talks 1 to 5 and 7")
    val HELLO_EXCL = line("hello_excl", "the player's greeting in talks 6 and 8 to 15")
    val MANY_SHIPS = line("many_ships", "talk 1: the player")
    val FLEET_START = line("fleet_start", "talk 1: the worker")
    val NO_TIME = line("no_time", "talks 2 and 10: the worker")
    val HELLO_MATEY = line("hello_matey", "talk 3: the worker")
    val HOW_ARE_YOU = line("how_are_you", "talks 3 and 6: the player")
    val TIRED = line("tired", "talk 3: the worker")
    val WORK_HARD = line("work_hard", "talk 3: the player")
    val IMPRESSIVE = line("impressive", "talk 4: the player")
    val NO_OTHER_WAY = line("no_other_way", "talk 4: the worker")
    val NOT_SEEN = line("not_seen", "talk 5: the worker")
    val NEW = line("new", "talk 5: the player")
    val PAY_GOOD = line("pay_good", "talk 5: the worker")
    val TOO_BUSY = line("too_busy", "talk 6: the worker")
    val TOUCHY = line("touchy", "talk 6: the player")
    val HARD_WORK = line("hard_work", "talk 7: the player")
    val KEEP_BUSY = line("keep_busy", "talk 7: the worker")
    val SAILING = line("sailing", "talk 8: the player")
    val WHAT_MEAN = line("what_mean", "talk 8: the worker")
    val KIDDING = line("kidding", "talk 8: the player")
    val LAZY = line("lazy", "talk 9: the worker")
    val SOMETHING_LIKE = line("something_like", "talk 9: the player")
    val SUN_BATHING = line("sun_bathing", "talk 9: the worker")
    val BUILDING = line("building", "talk 11: the player")
    val SERIOUS = line("serious", "talk 11: the worker")
    val OBVIOUSLY = line("obviously", "talk 11: the player")
    val TIRED_OF_THIS = line("tired_of_this", "talk 12: the worker")
    val WHAT = line("what", "talk 12: the player")
    val PENNIES = line("pennies", "talk 12: the worker")
    val WHAT_WANT = line("what_want", "talk 13: the worker")
    val SUPERIOR = line("superior", "talk 13: the player")
    val SORRY = line("sorry", "talk 13: the worker")
    val OUCH = line("ouch", "talk 14: the worker")
    val WHATS_WRONG = line("whats_wrong", "talk 14: the player")
    val CUT_FINGER = line("cut_finger", "talk 14: the worker")
    val BANDAGE = line("bandage", "talk 14: the worker, then")
    val AFRAID_NOT = line("afraid_not", "talk 14: the player")
    val SHIRT = line("shirt", "talk 14: the worker, last")
    val HELP_YOU = line("help_you", "talk 15: the worker")
    val LOOKING_AROUND = line("looking_around", "talk 15: the player")
    val PLENTY_WORK = line("plenty_work", "talk 15: the worker")
    val SORRY_DISTURBED = line("sorry_disturbed", "talk 15: the worker, last")
}

/** G.L.O. Caranock's words, the Wiki's Transcript:G.L.O. Caranock (read 2026-11-19), after Monkey Madness I. */
object CaranockLines : Lines("glo_caranock", "Transcript:G.L.O. Caranock") {
    val GET_OUT = line("get_out", "after Monkey Madness I: all he says")
}

/**
 * The Karamja Shipyard (Karamja step K5), as after The Grand Tree and Monkey Madness I, as every quest is here (OSRS Wiki:
 * Shipyard (Karamja), Shipyard worker, Foreman, G.L.O. Caranock and their transcripts, read 2026-11-19):
 *
 * - The fence gate (2438, 2439 at 2945,3041 and 3042) lets the player through either way: the seal and the password
 *   are only wanted during the quests.
 * - The **shipyard workers** (5457, 5729) say one of their 15 talks at random, and can be fought (npc-combat.json); the
 *   gate guard (1430) talks as they do.
 * - **G.L.O. Caranock** (1460) in his hut only tells the player to get out.
 * - The **foreman** (1429) can be fought.
 *
 * Guessed: that the gate opens for anyone after the quests (the Wiki gives no words for it then) and is passed by a
 *   one-tick walk through, as Shilo Village's are; the gate guard's talk; the chathead faces. Left out: the foreman's
 *   talk (no words after the quest), the charter ships (a network across the whole map) and the gnome glider.
 */
object Shipyard {
    const val WORKER_1 = 5457
    const val WORKER_2 = 5729
    const val GATE_GUARD = 1430
    const val CARANOCK = 1460
    const val TALK_TO = 1

    val GATE = listOf(2438, 2439)
    const val OPEN = 1

    /** The gate's line: x 2945 is inside, 2944 outside. */
    const val GATE_EAST_X = 2945

    const val TALKS = 15

    /** One of the workers' 15 talks; [talk] is 0 to 14. */
    internal suspend fun Dialogue.worker(talk: Int) = with(ShipyardWorkerLines) {
        val n = ChatAnim.NEUTRAL
        chatPlayer(n, if (talk in listOf(0, 1, 2, 3, 4, 6)) HELLO else HELLO_EXCL)
        when (talk) {
            0 -> { chatPlayer(ChatAnim.HAPPY, MANY_SHIPS); chatNpc(ChatAnim.HAPPY, FLEET_START) }
            1, 9 -> chatNpc(ChatAnim.ANGRY, NO_TIME)
            2 -> { chatNpc(ChatAnim.HAPPY, HELLO_MATEY); chatPlayer(n, HOW_ARE_YOU); chatNpc(ChatAnim.SAD, TIRED); chatPlayer(n, WORK_HARD) }
            3 -> { chatPlayer(n, IMPRESSIVE); chatNpc(n, NO_OTHER_WAY) }
            4 -> { chatNpc(ChatAnim.QUIZ, NOT_SEEN); chatPlayer(ChatAnim.HAPPY, NEW); chatNpc(n, PAY_GOOD) }
            5 -> { chatPlayer(n, HOW_ARE_YOU); chatNpc(ChatAnim.ANGRY, TOO_BUSY); chatPlayer(n, TOUCHY) }
            6 -> { chatPlayer(n, HARD_WORK); chatNpc(n, KEEP_BUSY) }
            7 -> { chatPlayer(ChatAnim.QUIZ, SAILING); chatNpc(ChatAnim.QUIZ, WHAT_MEAN); chatPlayer(ChatAnim.HAPPY, KIDDING) }
            8 -> { chatNpc(ChatAnim.QUIZ, LAZY); chatPlayer(n, SOMETHING_LIKE); chatNpc(ChatAnim.HAPPY, SUN_BATHING) }
            10 -> { chatPlayer(ChatAnim.QUIZ, BUILDING); chatNpc(ChatAnim.QUIZ, SERIOUS); chatPlayer(ChatAnim.HAPPY, OBVIOUSLY) }
            11 -> { chatNpc(ChatAnim.ANGRY, TIRED_OF_THIS); chatPlayer(ChatAnim.QUIZ, WHAT); chatNpc(ChatAnim.ANGRY, PENNIES) }
            12 -> { chatNpc(ChatAnim.ANGRY, WHAT_WANT); chatPlayer(n, SUPERIOR); chatNpc(ChatAnim.SAD, SORRY) }
            13 -> {
                chatNpc(ChatAnim.SAD, OUCH); chatPlayer(ChatAnim.QUIZ, WHATS_WRONG); chatNpc(ChatAnim.SAD, CUT_FINGER)
                chatNpc(ChatAnim.QUIZ, BANDAGE); chatPlayer(ChatAnim.SAD, AFRAID_NOT); chatNpc(n, SHIRT)
            }
            else -> { chatNpc(ChatAnim.QUIZ, HELP_YOU); chatPlayer(n, LOOKING_AROUND); chatNpc(n, PLENTY_WORK); chatNpc(n, SORRY_DISTURBED) }
        }
    }

    /** Through the gate from the leaf's own tile either side ([ShiloVillage.passGate]'s rule, exploit review R69A-1). */
    internal suspend fun ScriptContext.passGate(world: World, gateZ: Int) = with(ShiloVillage) { passGate(world, GATE_EAST_X, gateZ) }
}

fun registerShipyard(world: World) {
    with(Shipyard) {
        for (id in listOf(WORKER_1, WORKER_2, GATE_GUARD)) {
            world.handlers.onNpc(id, TALK_TO) { op ->
                val talk = world.random.nextInt(TALKS)
                world.dialogues.start(this, op.npc) { worker(talk) }
            }
        }
        world.handlers.onNpc(CARANOCK, TALK_TO) { op -> world.dialogues.start(this, op.npc) { chatNpc(ChatAnim.ANGRY, CaranockLines.GET_OUT) } }
        for (gate in GATE) world.handlers.onLoc(gate, OPEN) { op -> passGate(world, op.loc!!.z) }
    }
}
