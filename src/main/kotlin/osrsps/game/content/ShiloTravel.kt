package osrsps.game.content

import osrsps.game.NpcType
import osrsps.game.Player
import osrsps.game.World
import osrsps.game.dialogue.ChatAnim
import osrsps.game.dialogue.Dialogue
import osrsps.game.dialogue.Line
import osrsps.game.dialogue.Lines
import osrsps.game.script.ScriptContext

/** Hajedy's words, the Wiki's Transcript:Hajedy (read 2026-11-19), after Shilo Village. */
object HajedyLines : Lines("hajedy", "Transcript:Hajedy") {
    val OFFER = line("offer", "his offer of a ride to Shilo Village", "coins")
    val YES = line("yes", "option 1, which the player then says")
    val NO = line("no", "option 2, which the player then says")
    val LET_ME_KNOW = line("let_me_know", "option 2: his answer")
    val NOT_ENOUGH = line("not_enough", "option 1 without the fare (and Pay-fare without 200 coins, inferred)")
    val SETS_OFF = line("sets_off", "option 1: the message box as the cart sets off")
    val ARRIVES = line("arrives", "option 1: the message box on arriving in Shilo Village")
    val TIRED = line("tired", "Pay-fare: the game message on arriving")
}

/** Vigroy's words, the Wiki's Transcript:Vigroy (read 2026-11-19). */
object VigroyLines : Lines("vigroy", "Transcript:Vigroy") {
    val OFFER = line("offer", "his offer of a ride to Brimhaven", "coins")
    val YES = line("yes", "option 1, which the player then says")
    val NO = line("no", "option 2, which the player then says")
    val LET_ME_KNOW = line("let_me_know", "option 2: his answer")
    val NOT_ENOUGH = line("not_enough", "option 1 without the fare (and Pay-fare without 200 coins, inferred)")
    val ARRIVES = line("arrives", "option 1: the message box for the ride to Brimhaven")
}

/** Captain Shanks's words, the Wiki's Transcript:Captain Shanks (read 2026-11-19), after Shilo Village. */
object ShanksLines : Lines("captain_shanks", "Transcript:Captain Shanks") {
    val HELLO = line("hello", "his greeting: he sails to Khazard Port and Port Sarim")
    val NO_TICKET = line("no_ticket", "without a ship ticket: he'll sell one", "coins")
    val BUY_TITLE = line("buy_title", "that menu's title", "coins")
    val BUY = line("buy", "its option 1, which the player then says")
    val NOT_NOW = line("not_now", "its option 2, which the player then says")
    val COME_BACK = line("come_back", "its option 2: his answer")
    val BROKE = line("broke", "option 1 without the coins")
    val GOOD_DEAL = line("good_deal", "option 1: the ticket handed over")
    val SAIL_ANYWHERE = line("sail_anywhere", "then: where to?")
    val WHERE = line("where", "with a ticket already: where to?")
    val KHAZARD = line("khazard", "destination option 1, which the player then says")
    val SARIM = line("sarim", "destination option 2, which the player then says")
    val NOWHERE = line("nowhere", "destination option 3, which the player then says")
    val TAKE_TICKET = line("take_ticket", "a destination picked: he takes the ticket")
    val ARRIVE_KHAZARD = line("arrive_khazard", "message box: landed at Port Khazard")
    val ARRIVE_SARIM = line("arrive_sarim", "message box: landed at Port Sarim")
    val CHANGE_MIND = line("change_mind", "nowhere: his answer")
    val RUM_LOST = line("rum_lost", "a trip with Karamjan rum in the backpack (the Wiki's Lady of the Waves page)")
}

/**
 * The Shilo Village cart system and the Lady of the Waves (Karamja step K4.3c), as after the Shilo Village quest (OSRS
 * Wiki: Shilo Village cart system, Hajedy, Vigroy, Lady of the Waves, Captain Shanks and their transcripts, read
 * 2026-11-19):
 *
 * - **Hajedy** (5356) in northern Brimhaven and **Vigroy** (5357) west of Shilo Village's bank drive the cart between
 *   them. Talk-to, or Board on their travel cart (2230, 2265), offers the ride for about 5% of the coins held, between
 *   10 and 200; Pay-fare (on the driver or the cart) always costs 200 and goes at once.
 * - **Captain Shanks** (5364), on the Lady of the Waves' deck south of Cairn Isle, takes a ship ticket (Seravel sells
 *   them) to Port Sarim or Port Khazard, one way, and sells one himself for 20 to 50 coins, a new price each talk. Rum
 *   aboard is lost at dice.
 *
 * Guessed: the fee's rounding (5% rounded down, then held to 10..200); that Board talks as the driver; where each ride
 *   and sailing lands (beside the other cart, on Port Khazard's dock by its trader crew, on Port Sarim's dock below the
 *   Karamja ship's gangplank); that the trip is instant, with no journey screen; the chathead faces. Left out: the
 *   Karamja Diary's free rides (no diary yet) and the clue scroll talk.
 */
object ShiloTravel {
    const val HAJEDY = 5356
    const val VIGROY = 5357
    const val SHANKS = 5364
    const val TALK_TO = 1
    const val PAY_FARE = 3

    const val BRIMHAVEN_CART = 2230
    const val SHILO_CART = 2265
    const val BOARD = 2
    const val CART_PAY_FARE = 3

    const val MIN_FARE = 10
    const val MAX_FARE = 200
    const val FARE_PERCENT = 5

    const val MIN_TICKET = 20
    const val MAX_TICKET = 50

    /** Where a ride lands: beside the other end's cart (guessed). */
    val TO_SHILO = Destination(2834, 2953, 0)
    val TO_BRIMHAVEN = Destination(2780, 3212, 0)

    /** Where the Lady of the Waves lands (guessed). */
    val PORT_KHAZARD = Destination(2674, 3147, 0)
    val PORT_SARIM = KaramjaShips.PORT_SARIM.dock

    /** About 5% of the coins held, from 10 to 200 (the Wiki's Hajedy). */
    fun fare(coins: Long): Int = (coins * FARE_PERCENT / 100).coerceIn(MIN_FARE.toLong(), MAX_FARE.toLong()).toInt()

    private fun coins(player: Player) = player.inventory.count(Ned.COINS)

    /** The driver says [line]: the one talked to, or, from the cart's Board, one of the driver's type. */
    private suspend fun Dialogue.driver(type: NpcType?, anim: ChatAnim, line: Line, vararg values: Pair<String, Any>) {
        val talkingTo = npc
        when {
            talkingTo != null -> chatNpc(talkingTo, anim, text(line, *values))
            type != null -> chatNpc(type, type.name, anim, text(line, *values))
        }
    }

    /** Hajedy's offer; true once the ride is paid for. */
    internal suspend fun Dialogue.hajedy(type: NpcType?): Boolean = with(HajedyLines) {
        val fare = fare(coins(player))
        driver(type, ChatAnim.NEUTRAL, OFFER, "coins" to fare)
        if (choice(YES, NO) != 1) {
            chatPlayer(ChatAnim.NEUTRAL, NO)
            driver(type, ChatAnim.NEUTRAL, LET_ME_KNOW)
            return@with false
        }
        chatPlayer(ChatAnim.HAPPY, YES)
        if (coins(player) < fare) {
            driver(type, ChatAnim.SAD, NOT_ENOUGH)
            return@with false
        }
        mesbox(SETS_OFF)
        // Paid only after the message, with nothing left to wait on before the ride: walking off at the message costs nothing.
        if (!AlKharidTraders.pay(player, fare)) {
            driver(type, ChatAnim.SAD, NOT_ENOUGH)
            return@with false
        }
        true
    }

    /** Vigroy's offer; true once the ride is paid for. */
    internal suspend fun Dialogue.vigroy(type: NpcType?): Boolean = with(VigroyLines) {
        val fare = fare(coins(player))
        driver(type, ChatAnim.NEUTRAL, OFFER, "coins" to fare)
        if (choice(YES, NO) != 1) {
            chatPlayer(ChatAnim.NEUTRAL, NO)
            driver(type, ChatAnim.NEUTRAL, LET_ME_KNOW)
            return@with false
        }
        chatPlayer(ChatAnim.HAPPY, YES)
        if (!AlKharidTraders.pay(player, fare)) {
            driver(type, ChatAnim.SAD, NOT_ENOUGH)
            return@with false
        }
        true
    }

    /** Captain Shanks: where the player sails to, or null. */
    internal suspend fun Dialogue.shanks(price: Int, ticket: () -> Unit): Destination? = with(ShanksLines) {
        chatNpc(ChatAnim.HAPPY, HELLO)
        if (player.inventory.count(ShiloPeople.SHIP_TICKET) > 0) {
            chatNpc(ChatAnim.QUIZ, WHERE)
        } else {
            chatNpc(ChatAnim.NEUTRAL, NO_TICKET, "coins" to price)
            if (choice(BUY, NOT_NOW, title = text(BUY_TITLE, "coins" to price)) != 1) {
                chatPlayer(ChatAnim.NEUTRAL, NOT_NOW)
                chatNpc(ChatAnim.NEUTRAL, COME_BACK)
                return@with null
            }
            chatPlayer(ChatAnim.HAPPY, BUY)
            if (!AlKharidTraders.pay(player, price)) {
                chatNpc(ChatAnim.SAD, BROKE)
                return@with null
            }
            ticket()
            chatNpc(ChatAnim.HAPPY, GOOD_DEAL)
            chatNpc(ChatAnim.QUIZ, SAIL_ANYWHERE)
        }
        val pick = choice(KHAZARD, SARIM, NOWHERE)
        when (pick) {
            1 -> chatPlayer(ChatAnim.NEUTRAL, KHAZARD)
            2 -> chatPlayer(ChatAnim.NEUTRAL, SARIM)
            else -> {
                chatPlayer(ChatAnim.NEUTRAL, NOWHERE)
                chatNpc(ChatAnim.NEUTRAL, CHANGE_MIND)
                return@with null
            }
        }
        chatNpc(ChatAnim.HAPPY, TAKE_TICKET)
        if (player.inventory.count(ShiloPeople.SHIP_TICKET) <= 0) return@with null
        Ned.take(player, ShiloPeople.SHIP_TICKET, 1)
        if (pick == 1) PORT_KHAZARD else PORT_SARIM
    }

    internal fun ScriptContext.ride(world: World, to: Destination) {
        world.teleport(player, to.x, to.z, to.level)
    }

    /** Pay-fare: 200 coins and away, or the driver's refusal. */
    internal suspend fun ScriptContext.payFare(world: World, toShilo: Boolean) {
        if (!AlKharidTraders.pay(player, MAX_FARE)) {
            val driver = world.npcTypes[if (toShilo) HAJEDY else VIGROY] ?: return
            world.dialogues.start(this) {
                chatNpc(driver, driver.name, ChatAnim.SAD, if (toShilo) HajedyLines.NOT_ENOUGH else VigroyLines.NOT_ENOUGH)
            }
            return
        }
        ride(world, if (toShilo) TO_SHILO else TO_BRIMHAVEN)
        world.message(player, HajedyLines.TIRED)
    }

    internal suspend fun ScriptContext.cartTalk(world: World, toShilo: Boolean, npc: osrsps.game.npc.Npc?) {
        var go = false
        if (toShilo) {
            world.dialogues.start(this, npc) { go = hajedy(world.npcTypes[HAJEDY]) }
            if (!go) return
            ride(world, TO_SHILO)
            world.dialogues.start(this) { mesbox(HajedyLines.ARRIVES) }
        } else {
            world.dialogues.start(this, npc) { go = vigroy(world.npcTypes[VIGROY]) }
            if (!go) return
            ride(world, TO_BRIMHAVEN)
            world.dialogues.start(this) { mesbox(VigroyLines.ARRIVES) }
        }
    }

    internal suspend fun ScriptContext.sail(world: World, npc: osrsps.game.npc.Npc?) {
        val price = world.random.between(MIN_TICKET, MAX_TICKET)
        var to: Destination? = null
        world.dialogues.start(this, npc) {
            to = shanks(price) { world.objTypes[ShiloPeople.SHIP_TICKET]?.let { world.groundObjs.give(player, it, 1) } }
        }
        val port = to ?: return
        val rum = KaramjaShips.hasRum(player)
        if (rum) for (id in KaramjaShips.RUM) Ned.take(player, id, Int.MAX_VALUE)
        ride(world, port)
        world.dialogues.start(this) { mesbox(if (port == PORT_KHAZARD) ShanksLines.ARRIVE_KHAZARD else ShanksLines.ARRIVE_SARIM) }
        if (rum) world.message(player, ShanksLines.RUM_LOST)
    }
}

fun registerShiloTravel(world: World) {
    with(ShiloTravel) {
        world.handlers.onNpc(HAJEDY, TALK_TO) { op -> cartTalk(world, toShilo = true, op.npc) }
        world.handlers.onNpc(VIGROY, TALK_TO) { op -> cartTalk(world, toShilo = false, op.npc) }
        world.handlers.onNpc(HAJEDY, PAY_FARE) { payFare(world, toShilo = true) }
        world.handlers.onNpc(VIGROY, PAY_FARE) { payFare(world, toShilo = false) }
        world.handlers.onLoc(BRIMHAVEN_CART, BOARD) { cartTalk(world, toShilo = true, null) }
        world.handlers.onLoc(SHILO_CART, BOARD) { cartTalk(world, toShilo = false, null) }
        world.handlers.onLoc(BRIMHAVEN_CART, CART_PAY_FARE) { payFare(world, toShilo = true) }
        world.handlers.onLoc(SHILO_CART, CART_PAY_FARE) { payFare(world, toShilo = false) }
        world.handlers.onNpc(SHANKS, TALK_TO) { op -> sail(world, op.npc) }
    }
}
