package osrsps.game.content

import osrsps.game.Inventory
import osrsps.game.Player
import osrsps.game.World
import osrsps.game.dialogue.ChatAnim
import osrsps.game.dialogue.Dialogue
import osrsps.game.dialogue.Lines
import osrsps.game.shop.OmnishopOwner

/** The Emblem Trader's words in Daimon's Crater (the Wiki's Transcript:Emblem Trader, "Within Daimon's Crater"). */
object BountyHunterTraderLines : Lines("bounty_hunter_trader", "Transcript:Emblem Trader") {
    val GREETING = line("greeting", "his greeting in the crater")
    val PLACE_ASK = line("place_ask", "the option asking what the crater is, which the player then says")
    val PLACE_1 = line("place_1", "his answer, first line")
    val PLACE_2 = line("place_2", "his answer, second line")
    val PLACE_3 = line("place_3", "his answer, third line")
    val PLAY_ASK = line("play_ask", "the option, after another one, asking how to play, which the player then says")
    val PLAY_1 = line("play_1", "his answer, first line")
    val PLAY_2 = line("play_2", "his answer, second line")
    val PLAY_EASY = line("play_easy", "the player's reply")
    val PLAY_3 = line("play_3", "his last line, about the Corrupted Warrior")
    val RANGE_ASK = line("range_ask", "the option asking what level targets come, which the player then says")
    val RANGE_NOW = line("range_now", "his answer with the player's range", "levels")
    val RANGE_TITLE = line("range_title", "the range menu's title", "levels")
    val RANGE_OPTION = line("range_option", "a range menu option", "levels")
    val RANGE_SET = line("range_set", "his reply to a range picked", "levels")
    val COFFER_OPTION = line("coffer_option", "the option to manage the coffer, which the player then says")
    val TRADE = line("trade", "the option opening the Bounty Hunter Store")
    val COLOURS_ASK = line("colours_ask", "the option asking about the skull colours, which the player then says")
    val COLOURS = line("colours", "his answer")
    val MORE = line("more", "the menu's way to the rest of its options (GUESSED page, HELD words)")
    val SELL_TITLE = line("sell_title", "the menu offering to sell every esoteric emblem (HELD, the Wiki has only the archaic one's)")
    val SELL_YES = line("sell_yes", "its Yes (HELD)")
    val SELL_NO = line("sell_no", "its No (HELD)")
    val SOLD = line("sold", "the box with the points the emblems sold for (HELD, the Wiki has only the archaic one's)", "points")
    val POINTS_FULL = line("points_full", "the box when the emblems' points wouldn't fit in the player's total (GUESSED, words not on the Wiki)")
}

/**
 * Bounty Hunter, step N9: the Emblem Trader in Daimon's Crater's fort (`bh_emblem_trader` 12113; the Wiki's
 * Transcript:Emblem Trader and Bounty Hunter Store pages).
 *
 * - **Talk-to**: his greeting and menu: what the crater is (then how to play), the target range ([BountyHunterTargets.range],
 *   5, 10 or 15 levels above), the coffer ([coffer]), the Bounty Hunter Store, a PK skull or a longer one (as his form
 *   outside, [EmblemTrader]), and the skull colours.
 * - **Rewards** opens the Bounty Hunter Store, omnishop `bh_shop_data` ([SHOP]), paid in the points of
 *   [BountyHunterRewards.VARP_POINTS]. **Coffer** is step N5's; **Skull** his skull menu.
 * - Esoteric emblems trade in for [BountyHunterRewards.value] points each: on Talk-to while the player has some, in
 *   the backpack or the bank, and when one is used on him.
 *
 * GUESSED: his menu's six options shown four and "more" a page (the chat menu here holds five); the emblems sold as
 * the Deadman Mode transcript sells archaic ones, all at once, before the greeting; Rewards straight to the store.
 */
object BountyHunterTrader {
    const val SHOP = 589
    const val TALK_TO = 1
    const val REWARDS = 3
    const val SKULL = 5

    private val NO_STOCK = Inventory(0, 1)

    private val OWNER = object : OmnishopOwner {
        override fun balance(player: Player) = BountyHunterRewards.points(player)

        override fun setBalance(player: Player, value: Int) = BountyHunterRewards.setPoints(player, value)

        override fun stock(player: Player): Inventory = NO_STOCK
    }

    fun openStore(world: World, player: Player) {
        val shop = world.omnishops[SHOP] ?: return
        world.omnishopScreen.open(player, shop, OWNER)
    }

    /** What [player]'s esoteric emblems, in the backpack and the bank, are worth. */
    fun emblemsValue(player: Player): Long = BountyHunterRewards.EMBLEMS.withIndex().sumOf { (i, id) ->
        (player.inventory.count(id) + player.bank.count(id)) * BountyHunterRewards.value(i + 1)
    }

    /**
     * Takes every esoteric emblem from [player]'s backpack and bank for their points; how many points, or -1 with
     * nothing taken when the total would pass what the points varp holds (Codex review on #1101).
     */
    fun sell(world: World, player: Player): Int {
        val worth = emblemsValue(player)
        if (worth <= 0) return 0
        if (BountyHunterRewards.points(player) + worth > Int.MAX_VALUE) return -1
        val points = worth.toInt()
        for (id in BountyHunterRewards.EMBLEMS) {
            for ((slot, obj) in player.inventory.contents()) if (obj.id == id) player.inventory[slot] = null
            val banked = player.bank.count(id).toInt()
            if (banked > 0) world.bank.take(player.bank, world.bankScreen.tabs(player), id, banked)
        }
        BountyHunterRewards.setPoints(player, BountyHunterRewards.points(player) + points)
        return points
    }

    fun register(world: World) {
        world.handlers.onNpc(BountyHunter.EMBLEM_TRADER, TALK_TO) { op -> world.dialogues.start(this, op.npc) { talk(world) } }
        world.handlers.onNpc(BountyHunter.EMBLEM_TRADER, REWARDS) { openStore(world, player) }
        world.handlers.onNpc(BountyHunter.EMBLEM_TRADER, SKULL) { op ->
            world.dialogues.start(this, op.npc) { if (player.skullTicks > 0) extend(player) else skull(player) }
        }
        for (id in BountyHunterRewards.EMBLEMS) {
            world.handlers.onObjOnNpc(BountyHunter.EMBLEM_TRADER, id) { op -> world.dialogues.start(this, op.npc) { offer(world) } }
        }
    }
}

/** The sale of every emblem, if wanted; true when the player said no or had none, so the talk goes on. */
private suspend fun Dialogue.offer(world: World): Boolean = with(BountyHunterTraderLines) {
    if (BountyHunterTrader.emblemsValue(player) <= 0) return true
    if (choice(SELL_YES, SELL_NO, title = text(SELL_TITLE)) != 1) return true
    val points = BountyHunterTrader.sell(world, player)
    if (points < 0) objbox(BountyHunterRewards.EMBLEMS[0], text(POINTS_FULL))
    if (points > 0) objbox(BountyHunterRewards.EMBLEMS[0], text(SOLD, "points" to points))
    return false
}

private suspend fun Dialogue.talk(world: World): Unit = with(BountyHunterTraderLines) {
    if (!offer(world)) return
    chatNpc(ChatAnim.NEUTRAL, GREETING)
    var asked = false
    while (true) {
        val skulled = player.skullTicks > 0
        val skullAsk = if (skulled) EmblemTraderLines.EXTEND_ASK else EmblemTraderLines.SKULL_ASK
        val first = if (asked) PLAY_ASK else PLACE_ASK
        when (choice(first, RANGE_ASK, COFFER_OPTION, TRADE, MORE)) {
            1 -> if (asked) play() else {
                place()
                asked = true
            }
            2 -> return range(world)
            3 -> {
                chatPlayer(ChatAnim.NEUTRAL, COFFER_OPTION)
                chatNpc(ChatAnim.NEUTRAL, BountyHunterLines.COFFER_ASK)
                return coffer(world)
            }
            4 -> return BountyHunterTrader.openStore(world, player)
            else -> when (choice(skullAsk, COLOURS_ASK)) {
                1 -> return if (skulled) {
                    extend(player)
                } else {
                    chatPlayer(ChatAnim.NEUTRAL, EmblemTraderLines.SKULL_ASK)
                    skull(player)
                }
                else -> {
                    chatPlayer(ChatAnim.NEUTRAL, COLOURS_ASK)
                    chatNpc(ChatAnim.NEUTRAL, COLOURS)
                    asked = true
                }
            }
        }
    }
}

private suspend fun Dialogue.place() = with(BountyHunterTraderLines) {
    chatPlayer(ChatAnim.NEUTRAL, PLACE_ASK)
    chatNpc(ChatAnim.NEUTRAL, PLACE_1)
    chatNpc(ChatAnim.NEUTRAL, PLACE_2)
    chatNpc(ChatAnim.NEUTRAL, PLACE_3)
}

private suspend fun Dialogue.play() = with(BountyHunterTraderLines) {
    chatPlayer(ChatAnim.NEUTRAL, PLAY_ASK)
    chatNpc(ChatAnim.NEUTRAL, PLAY_1)
    chatNpc(ChatAnim.NEUTRAL, PLAY_2)
    chatPlayer(ChatAnim.NEUTRAL, PLAY_EASY)
    chatNpc(ChatAnim.NEUTRAL, PLAY_3)
}

private suspend fun Dialogue.range(world: World) = with(BountyHunterTraderLines) {
    chatPlayer(ChatAnim.NEUTRAL, RANGE_ASK)
    val now = BountyHunterTargets.range(world, player)
    chatNpc(ChatAnim.NEUTRAL, RANGE_NOW, "levels" to now)
    val options = BountyHunterTargets.RANGES.map { text(RANGE_OPTION, "levels" to it) }
    val picked = BountyHunterTargets.RANGES[choice(*options.toTypedArray(), title = text(RANGE_TITLE, "levels" to now)) - 1]
    BountyHunterTargets.setRange(world, player, picked)
    chatNpc(ChatAnim.NEUTRAL, RANGE_SET, "levels" to picked)
}
