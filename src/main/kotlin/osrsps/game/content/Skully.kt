package osrsps.game.content

import java.util.Locale
import osrsps.game.Player
import osrsps.game.SettingsSide
import osrsps.game.World
import osrsps.game.dialogue.ChatAnim
import osrsps.game.dialogue.Dialogue
import osrsps.game.dialogue.Lines

/** Skully's words (the Wiki's Transcript:Skully). */
object SkullyLines : Lines("skully", "Transcript:Skully") {
    val GREETING = line("greeting", "his greeting: his name and the chest he runs")
    val HOW_ASK = line("how_ask", "the option to ask how the chest works, which the player then says")
    val ACCESS_ASK = line("access_ask", "the option to ask for access to the chest, before buying it, which the player then says")
    val CHANGE_ASK = line("change_ask", "the option to ask to change how the keys work, once bought, which the player then says")
    val CLAIMED_ASK = line("claimed_ask", "the option to ask how much loot has been claimed, which the player then says")
    val WHO_ASK = line("who_ask", "the option to ask who he is, which the player then says")
    val GOODBYE = line("goodbye", "the option to leave, which the player then says")
    val GOODBYE_REPLY = line("goodbye_reply", "his reply to goodbye")

    val HOW_PILE = line("how_pile", "his first line on how it works: the pile of loot on the floor")
    val HOW_NEVER_KILLED = line("how_never_killed", "the player's reply with no player kills in the Wilderness")
    val HOW_PILE_AGAIN = line("how_pile_again", "his reply to that: when they do, the pile on the floor")
    val HOW_YEAH = line("how_yeah", "the player's reply with a player kill in the Wilderness")
    val HOW_ENCHANTMENT = line("how_enchantment", "his line on the enchantment sending the loot to another dimension")
    val HOW_HELP = line("how_help", "the player's question: how that helps")
    val HOW_KEY = line("how_key", "his line on the single key taken to the chest")
    val HOW_SAFE = line("how_safe", "the player's question: whether the loot is safe there")
    val HOW_LOSE = line("how_lose", "his line on losing the key")
    val HOW_CAREFUL = line("how_careful", "his warning about carrying many keys")
    val HOW_TAKE = line("how_take", "the player's question about using other players' keys")
    val HOW_SURE = line("how_sure", "his reply: if they want to think of it that way")
    val HOW_TRACK = line("how_track", "his line on keeping track of the value unlocked")
    val HOW_DESTROY = line("how_destroy", "his line on the chest destroying what isn't wanted")
    val HOW_FOOD = line("how_food", "his line: except the food, which he eats")
    val HOW_IRON_DESTROY = line("how_iron_destroy", "his line to an Ironman: the chest can destroy it all")
    val HOW_IRON_FOOD = line("how_iron_food", "his line to an Ironman: except the food, which he eats")
    val HOW_COST = line("how_cost", "his last line: he can enchant the player too, for a cost")

    val ACCESS_OTHERS = line("access_others", "his reply to asking for access: keys from others are welcome")
    val ACCESS_PRICE = line("access_price", "his line on the enchantment's price, 1 million coins")
    val PAY = line("pay", "the option to pay, which the player then says")
    val NOT_NOW = line("not_now", "the option to decline, which the player then says")
    val HOW_MUCH = line("how_much", "the option to ask how much, which the player then says")
    val PAY_SURE = line("pay_sure", "his question: whether they are sure")
    val PAY_TITLE = line("pay_title", "the confirmation's title")
    val PAY_YES = line("pay_yes", "the confirmation's option to pay")
    val PAY_NO = line("pay_no", "the confirmation's option to change their mind")
    val PAY_POOR = line("pay_poor", "his reply when they haven't the coins on them")
    val PAY_DONE = line("pay_done", "his reply once they've paid: they'll get keys now")
    val PAY_CHANGED = line("pay_changed", "his reply to changing their mind")
    val NOT_NOW_REPLY = line("not_now_reply", "his reply to declining")
    val MILLION = line("million", "his reply to how much: the price")
    val WHY_MUCH = line("why_much", "the player's question: why so much")
    val RUNES = line("runes", "his reply: the runes' delivery costs")
    val PROFIT = line("profit", "his line on his small profit and beers")
    val BEER_ASK = line("beer_ask", "the player's question about the cheap beer")
    val BARMAN = line("barman", "his reply: the barman makes it himself")
    val BEER_GOOD = line("beer_good", "his line on the beer not being bad")
    val ENOUGH_BEER = line("enough_beer", "his line back to the price")

    val CHANGE_INTRO = line("change_intro", "his first line on the settings: turning keys on and off")
    val CHANGE_FOOD = line("change_food", "his line on keeping food and potions out of the keys")
    val CHANGE_VALUABLES = line("change_valuables", "his line on valuables hitting the floor")
    val TURN_OFF = line("turn_off", "the settings option to turn keys off")
    val TURN_ON = line("turn_on", "the settings option to turn keys on")
    val FOOD_TO_FLOOR = line("food_to_floor", "the settings option to drop food to the floor")
    val FOOD_TO_KEY = line("food_to_key", "the settings option to send food to the keys")
    val VALUABLES_TO_FLOOR = line("valuables_to_floor", "the settings option to drop valuables to the floor")
    val VALUABLES_TO_KEY = line("valuables_to_key", "the settings option to send valuables to the keys")
    val THRESHOLD = line("threshold", "the settings option to change the valuable item threshold")
    val TURNED_OFF = line("turned_off", "his reply to turning keys off")
    val TURNED_ON = line("turned_on", "his reply to turning keys on")
    val FOOD_FLOORED = line("food_floored", "his reply to dropping food to the floor")
    val FOOD_KEYED = line("food_keyed", "his reply to sending food to the keys")
    val VALUABLES_FLOORED = line("valuables_floored", "his reply to dropping valuables to the floor")
    val VALUABLES_KEYED = line("valuables_keyed", "his reply to sending valuables to the keys")
    val THRESHOLD_NOW = line("threshold_now", "his line with the threshold now, asking for a new one", "amount")
    val THRESHOLD_SAME = line("threshold_same", "his reply when the same amount is typed")
    val THRESHOLD_SET = line("threshold_set", "his reply with the new threshold", "amount")
    val NOT_BOUGHT = line("not_bought", "his reply to Settings before the keys are bought")

    val CLAIMED_NONE = line("claimed_none", "his tally with no key claimed yet")
    val CLAIMED_ONE = line("claimed_one", "his tally with one key claimed and nothing destroyed", "value")
    val CLAIMED_ONE_ALL = line("claimed_one_all", "his tally with one key claimed and everything destroyed", "value")
    val CLAIMED_ONE_SOME = line("claimed_one_some", "his tally with one key claimed and some destroyed", "value", "destroyed")
    val CLAIMED_MANY = line("claimed_many", "his tally with more keys claimed and nothing destroyed", "count", "value")
    val CLAIMED_MANY_SOME = line("claimed_many_some", "his tally with more keys claimed and some destroyed", "count", "value", "destroyed")
    val CLAIMED_MANY_ALL = line("claimed_many_all", "his tally with more keys claimed and everything destroyed", "count", "value")

    val WHO_1 = line("who_1", "his story: an adventurer, then the Wilderness")
    val WHO_2 = line("who_2", "his story: taking on anyone, a small fortune")
    val WHO_3 = line("who_3", "his story: how he got his name")
    val WHO_HOW = line("who_how", "the player's question: how he ended up like this")
    val WHO_4 = line("who_4", "his story: something higher up the food chain")
    val WHO_5 = line("who_5", "his story: the outpost near the Bone Yard in rubble")
    val WHO_6 = line("who_6", "his story: the spear in his back")
    val WHO_SURVIVED = line("who_survived", "the player's question: whether he survived")
    val WHO_7 = line("who_7", "his story: the ring of life")
    val WHO_8 = line("who_8", "his story: everything lost, the spear still felt")
    val WHO_9 = line("who_9", "his story: Ferox took him in")
    val WHO_WHY = line("who_why", "the player's question: why come back to the Wilderness")
    val WHO_10 = line("who_10", "his story: not a life behind a shop counter")
    val WHO_11 = line("who_11", "his line back to the menu")
}

/**
 * Skully in the Ferox Enclave (the Wiki's Skully and Transcript:Skully, read 2026-11-19): `wildy_hub_refugee1` 10382
 * at 3139,3626, by the Loot Chest. For 1,000,000 coins he puts the loot key enchantment on the player, so a player
 * killed in the Wilderness leaves their loot in a key for them ([LootKeys]); his settings turn the keys off and on,
 * keep food and potions out of the keys, and send anything worth more than a threshold to the floor instead.
 *
 * - **Talk-to**: his transcript's menu, with the access option before the enchantment is bought and the change option
 *   after. An Ironman's how-it-works ends on the chest destroying loot; an Ironman buys the enchantment as
 *   anyone does (the Wiki's Loot key: Ironmen "can unlock and receive loot keys, but they may not retrieve the loot
 *   themselves").
 * - **Value**: his tally of the keys claimed and their worth, as the menu's "How much loot have I claimed?" gives.
 * - **Settings**: the settings menu, or his complaint before the enchantment is bought.
 *
 * INFERRED: Value giving the same tally as the menu's option (the transcript gives it no words of its own).
 * GUESSED: the default valuable threshold [DEFAULT_THRESHOLD], that the threshold menu takes any whole number of coins
 * from 1, every chathead face, and the values capped at [Int.MAX_VALUE].
 */
object Skully {
    const val ID = 10382
    const val TALK_TO = 1
    const val VALUE = 3
    const val SETTINGS = 4

    const val PRICE = 1_000_000

    const val BIT_UNLOCKED = 0
    const val BIT_OFF = 1
    const val BIT_FOOD_TO_FLOOR = 2
    const val BIT_VALUABLES_TO_FLOOR = 3

    /** GUESSED: the threshold before the player picks one. */
    const val DEFAULT_THRESHOLD = 100_000

    private fun bit(world: World, player: Player, bit: Int): Boolean = (player.vars[world.customVars.lootKeysVarp] ushr bit) and 1 == 1

    private fun setBit(world: World, player: Player, bit: Int, on: Boolean) {
        val varp = world.customVars.lootKeysVarp
        val now = player.vars[varp]
        player.vars[varp] = if (on) now or (1 shl bit) else now and (1 shl bit).inv()
    }

    fun unlocked(world: World, player: Player): Boolean = bit(world, player, BIT_UNLOCKED)

    /** Whether a kill of [player]'s now puts the loot in a key: bought and not turned off. */
    fun keysOn(world: World, player: Player): Boolean = unlocked(world, player) && !bit(world, player, BIT_OFF)

    fun foodToFloor(world: World, player: Player): Boolean = bit(world, player, BIT_FOOD_TO_FLOOR)

    fun valuablesToFloor(world: World, player: Player): Boolean = bit(world, player, BIT_VALUABLES_TO_FLOOR)

    fun threshold(world: World, player: Player): Int = player.vars[world.customVars.lootKeyThresholdVarp].takeIf { it > 0 } ?: DEFAULT_THRESHOLD

    fun ironman(player: Player): Boolean =
        player.vars.types.varbit(SettingsSide.VARBIT_IRONMAN) != null && player.vars.getVarbit(SettingsSide.VARBIT_IRONMAN) != 0

    /** Pays for the enchantment, when the backpack holds the price: false, and nothing taken, when it doesn't. */
    fun buy(world: World, player: Player): Boolean {
        if (player.inventory.count(Ned.COINS) < PRICE) return false
        Ned.take(player, Ned.COINS, PRICE)
        setBit(world, player, BIT_UNLOCKED, true)
        return true
    }

    internal fun number(n: Long): String = String.format(Locale.ROOT, "%,d", n)

    internal fun setOff(world: World, player: Player, off: Boolean) = setBit(world, player, BIT_OFF, off)

    internal fun setFoodToFloor(world: World, player: Player, on: Boolean) = setBit(world, player, BIT_FOOD_TO_FLOOR, on)

    internal fun setValuablesToFloor(world: World, player: Player, on: Boolean) = setBit(world, player, BIT_VALUABLES_TO_FLOOR, on)
}

fun registerSkully(world: World) {
    with(Skully) {
        world.handlers.onNpc(ID, TALK_TO) { op -> world.dialogues.start(this, op.npc) { talk(world) } }
        world.handlers.onNpc(ID, VALUE) { op -> world.dialogues.start(this, op.npc) { tally(world) } }
        world.handlers.onNpc(ID, SETTINGS) { op ->
            world.dialogues.start(this, op.npc) {
                if (!unlocked(world, player)) chatNpc(ChatAnim.ANGRY, SkullyLines.NOT_BOUGHT) else settings(world)
            }
        }
    }
}

private suspend fun Dialogue.talk(world: World): Unit = with(SkullyLines) {
    chatNpc(ChatAnim.NEUTRAL, GREETING)
    while (true) {
        val bought = Skully.unlocked(world, player)
        when (choice(HOW_ASK, if (bought) CHANGE_ASK else ACCESS_ASK, CLAIMED_ASK, WHO_ASK, GOODBYE)) {
            1 -> return howItWorks(world)
            2 -> if (bought) {
                chatPlayer(ChatAnim.NEUTRAL, CHANGE_ASK)
                chatNpc(ChatAnim.NEUTRAL, CHANGE_INTRO)
                chatNpc(ChatAnim.NEUTRAL, CHANGE_FOOD)
                chatNpc(ChatAnim.NEUTRAL, CHANGE_VALUABLES)
                return settings(world)
            } else {
                chatPlayer(ChatAnim.NEUTRAL, ACCESS_ASK)
                if (!access(world)) return
            }
            3 -> {
                chatPlayer(ChatAnim.NEUTRAL, CLAIMED_ASK)
                return tally(world)
            }
            4 -> {
                chatPlayer(ChatAnim.NEUTRAL, WHO_ASK)
                whoAreYou()
            }
            else -> {
                chatPlayer(ChatAnim.NEUTRAL, GOODBYE)
                return chatNpc(ChatAnim.NEUTRAL, GOODBYE_REPLY)
            }
        }
    }
}

private suspend fun Dialogue.howItWorks(world: World) = with(SkullyLines) {
    chatPlayer(ChatAnim.NEUTRAL, HOW_ASK)
    chatNpc(ChatAnim.NEUTRAL, HOW_PILE)
    val iron = Skully.ironman(player)
    if (!iron && player.vars[world.customVars.wildernessKillsVarp] == 0) {
        chatPlayer(ChatAnim.NEUTRAL, HOW_NEVER_KILLED)
        chatNpc(ChatAnim.NEUTRAL, HOW_PILE_AGAIN)
    } else {
        chatPlayer(ChatAnim.NEUTRAL, HOW_YEAH)
    }
    chatNpc(ChatAnim.HAPPY, HOW_ENCHANTMENT)
    chatPlayer(ChatAnim.NEUTRAL, HOW_HELP)
    chatNpc(ChatAnim.HAPPY, HOW_KEY)
    chatPlayer(ChatAnim.NEUTRAL, HOW_SAFE)
    chatNpc(ChatAnim.NEUTRAL, HOW_LOSE)
    chatNpc(ChatAnim.NEUTRAL, HOW_CAREFUL)
    chatPlayer(ChatAnim.NEUTRAL, HOW_TAKE)
    chatNpc(ChatAnim.NEUTRAL, HOW_SURE)
    if (iron) {
        chatNpc(ChatAnim.NEUTRAL, HOW_IRON_DESTROY)
        chatNpc(ChatAnim.HAPPY, HOW_IRON_FOOD)
    } else {
        chatNpc(ChatAnim.NEUTRAL, HOW_TRACK)
        chatNpc(ChatAnim.NEUTRAL, HOW_DESTROY)
        chatNpc(ChatAnim.HAPPY, HOW_FOOD)
    }
    chatNpc(ChatAnim.NEUTRAL, HOW_COST)
}

/** The access option's talk: false when it ends the conversation, true when the menu comes back. */
private suspend fun Dialogue.access(world: World): Boolean {
    with(SkullyLines) {
    chatNpc(ChatAnim.NEUTRAL, ACCESS_OTHERS)
    chatNpc(ChatAnim.NEUTRAL, ACCESS_PRICE)
    // An Ironman buys it too: the Wiki's Loot key, Ironman Mode: "can unlock and receive loot keys, but they may not
    // retrieve the loot themselves" (Codex review on #1082); the Ironman transcript's access option is "Same as above".
    while (true) {
        when (choice(PAY, NOT_NOW, HOW_MUCH)) {
            1 -> {
                chatPlayer(ChatAnim.NEUTRAL, PAY)
                chatNpc(ChatAnim.NEUTRAL, PAY_SURE)
                if (choice(PAY_YES, PAY_NO, title = text(PAY_TITLE)) != 1) {
                    chatNpc(ChatAnim.NEUTRAL, PAY_CHANGED)
                    return false
                }
                if (!Skully.buy(world, player)) chatNpc(ChatAnim.NEUTRAL, PAY_POOR) else chatNpc(ChatAnim.HAPPY, PAY_DONE)
                return false
            }
            2 -> {
                chatPlayer(ChatAnim.NEUTRAL, NOT_NOW)
                chatNpc(ChatAnim.NEUTRAL, NOT_NOW_REPLY)
                return true
            }
            else -> {
                chatPlayer(ChatAnim.SHOCKED, HOW_MUCH)
                chatNpc(ChatAnim.NEUTRAL, MILLION)
                chatPlayer(ChatAnim.SHOCKED, WHY_MUCH)
                chatNpc(ChatAnim.NEUTRAL, RUNES)
                chatNpc(ChatAnim.NEUTRAL, PROFIT)
                chatPlayer(ChatAnim.NEUTRAL, BEER_ASK)
                chatNpc(ChatAnim.NEUTRAL, BARMAN)
                chatNpc(ChatAnim.NEUTRAL, BEER_GOOD)
                chatNpc(ChatAnim.NEUTRAL, ENOUGH_BEER)
            }
        }
    }
    }
}

private suspend fun Dialogue.settings(world: World) = with(SkullyLines) {
    val on = Skully.keysOn(world, player)
    val food = Skully.foodToFloor(world, player)
    val valuables = Skully.valuablesToFloor(world, player)
    when (choice(if (on) TURN_OFF else TURN_ON, if (food) FOOD_TO_KEY else FOOD_TO_FLOOR, if (valuables) VALUABLES_TO_KEY else VALUABLES_TO_FLOOR, THRESHOLD)) {
        1 -> {
            Skully.setOff(world, player, on)
            chatNpc(ChatAnim.NEUTRAL, if (on) TURNED_OFF else TURNED_ON)
        }
        2 -> {
            Skully.setFoodToFloor(world, player, !food)
            chatNpc(ChatAnim.NEUTRAL, if (food) FOOD_KEYED else FOOD_FLOORED)
        }
        3 -> {
            Skully.setValuablesToFloor(world, player, !valuables)
            chatNpc(ChatAnim.NEUTRAL, if (valuables) VALUABLES_KEYED else VALUABLES_FLOORED)
        }
        4 -> {
            val now = Skully.threshold(world, player)
            chatNpc(ChatAnim.NEUTRAL, THRESHOLD_NOW, "amount" to Skully.number(now.toLong()))
            val typed = context.countDialog()
            if (typed <= 0) return
            if (typed == now) return chatNpc(ChatAnim.ANGRY, THRESHOLD_SAME)
            player.vars[world.customVars.lootKeyThresholdVarp] = typed
            chatNpc(ChatAnim.NEUTRAL, THRESHOLD_SET, "amount" to Skully.number(typed.toLong()))
        }
    }
}

private suspend fun Dialogue.tally(world: World) = with(SkullyLines) {
    val vars = world.customVars
    val keys = player.vars[vars.lootKeysClaimedVarp]
    val value = player.vars[vars.lootValueClaimedVarp].toLong()
    val destroyed = player.vars[vars.lootValueDestroyedVarp].toLong()
    val v = Skully.number(value)
    val d = Skully.number(destroyed)
    when {
        keys <= 0 -> chatNpc(ChatAnim.NEUTRAL, CLAIMED_NONE)
        keys == 1 && destroyed <= 0 -> chatNpc(ChatAnim.NEUTRAL, CLAIMED_ONE, "value" to v)
        keys == 1 && destroyed >= value -> chatNpc(ChatAnim.NEUTRAL, CLAIMED_ONE_ALL, "value" to v)
        keys == 1 -> chatNpc(ChatAnim.NEUTRAL, CLAIMED_ONE_SOME, "value" to v, "destroyed" to d)
        destroyed <= 0 -> chatNpc(ChatAnim.NEUTRAL, CLAIMED_MANY, "count" to keys, "value" to v)
        destroyed >= value -> chatNpc(ChatAnim.NEUTRAL, CLAIMED_MANY_ALL, "count" to keys, "value" to v)
        else -> chatNpc(ChatAnim.NEUTRAL, CLAIMED_MANY_SOME, "count" to keys, "value" to v, "destroyed" to d)
    }
}

private suspend fun Dialogue.whoAreYou() = with(SkullyLines) {
    chatNpc(ChatAnim.NEUTRAL, WHO_1)
    chatNpc(ChatAnim.NEUTRAL, WHO_2)
    chatNpc(ChatAnim.HAPPY, WHO_3)
    chatPlayer(ChatAnim.NEUTRAL, WHO_HOW)
    chatNpc(ChatAnim.SAD, WHO_4)
    chatNpc(ChatAnim.SAD, WHO_5)
    chatNpc(ChatAnim.SAD, WHO_6)
    chatPlayer(ChatAnim.SHOCKED, WHO_SURVIVED)
    chatNpc(ChatAnim.HAPPY, WHO_7)
    chatNpc(ChatAnim.SAD, WHO_8)
    chatNpc(ChatAnim.NEUTRAL, WHO_9)
    chatPlayer(ChatAnim.NEUTRAL, WHO_WHY)
    chatNpc(ChatAnim.LAUGH, WHO_10)
    chatNpc(ChatAnim.NEUTRAL, WHO_11)
}
