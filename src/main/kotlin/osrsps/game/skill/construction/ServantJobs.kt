package osrsps.game.skill.construction

import io.github.oshai.kotlinlogging.KotlinLogging
import osrsps.game.GameLines
import osrsps.game.InvObj
import osrsps.game.Inventory
import osrsps.game.Player
import osrsps.game.World
import osrsps.game.bank.Bank
import osrsps.game.content.Ned
import osrsps.game.content.arriveDelay
import osrsps.game.content.message
import osrsps.game.dialogue.ChatAnim
import osrsps.game.dialogue.Dialogue
import osrsps.game.dialogue.Line
import osrsps.game.dialogue.Lines
import osrsps.game.npc.Npc
import osrsps.game.script.ScriptContext
import osrsps.game.zone.ZoneLoc

private val logger = KotlinLogging.logger {}

/**
 * The servants' bank trips and wages (step CON9c), from Transcript:Butler and Transcript:Demon butler. The keys shared
 * by every servant; each servant's own lines are [of]. Words in the project's words-con9c-servant-bank.txt.
 */
object ServantJobLines : Lines("construction_servant_jobs", "Transcript:Butler and Transcript:Demon butler") {
    val GO_BANK = line("go_bank", "In the house: the option sending the servant to the bank")
    val GO_SAWMILL = line("go_sawmill", "In the house: the option sending the Cook or a butler to the sawmill (step CON9d)")
    val SAWMILL_OPTION = line("sawmill_option", "Logs used on the servant: the option to take them to the sawmill")
    val CONVERT_TITLE = line("convert_title", "Sawmill: the title of the menu confirming the fee", "fee")
    val TASK_SAWMILL = line("task_sawmill", "The repeat menu: the last task, a sawmill trip (GUESSED words)", "count", "item")
    val SAWMILL_NO_CASH = line("sawmill_no_cash", "Sawmill: without the coins for the fee (GUESSED words)", "fee")
    val TAKE_OPTION = line("take_option", "Go to the bank: the option to take something there")
    val BRING_OPTION = line("bring_option", "Go to the bank: the option to bring something back")
    val ASK_TAKE = line("ask_take", "Taking something: the player's line (Transcript:Demon butler)")
    val ASK_FETCH = line("ask_fetch", "Bringing something: the player's line")
    val MORE = line("more", "The item menu: the option paging on")
    val REPEAT_TITLE = line("repeat_title", "After a bank trip: the title of the menu offering it again")
    val SOMETHING_ELSE = line("something_else", "That menu: the option for another task")
    val TASK_FETCH = line("task_fetch", "That menu: the last task, a fetch (GUESSED words)", "count", "item")
    val TASK_BANK = line("task_bank", "That menu: the last task, a deposit (GUESSED words)", "count", "item")
    val TASK_UNNOTE = line("task_unnote", "That menu: the last task, an un-noting (GUESSED words)", "count", "item")
    val PAY = line("pay", "Wages: the option paying them, which the player then says", "fee")
    val PAY_LATER = line("pay_later", "Wages: the option putting them off, which the player then says")
    val FIRED = line("fired", "Wages: the option firing the servant, which the player then says")
    val YES = line("yes", "An item used on the servant: Yes, take it to the bank")
    val NO = line("no", "An item used on the servant: No, which the player then says")
    val UNNOTE_OPTION = line("unnote_option", "A note used on the servant: the option to un-note it (GUESSED words)")
    val BANK_OPTION = line("bank_option", "A note used on the servant: the option to bank it (Transcript:Butler, logs)")
    val BANK_FULL = line("bank_full", "The bank has no room for what the servant takes (GUESSED words)")
    val BAG_TITLE = line("bag_title", "The money bag's Use: the title, with what it holds (GUESSED words)", "coins")
    val BAG_DEPOSIT = line("bag_deposit", "That menu: putting coins in (GUESSED words)")
    val BAG_WITHDRAW = line("bag_withdraw", "That menu: taking coins out (GUESSED words)")
    val BAG_HUNDREDS = line("bag_hundreds", "The money bag takes coins only in hundreds (GUESSED words)")
    val BAG_FULL = line("bag_full", "The money bag holds its most already (GUESSED words)", "limit")
    val BAG_EMPTY = line("bag_empty", "The money bag is empty (GUESSED words)")
    val BAG_PAID = line("bag_paid", "The money bag paid the servant's fee (GUESSED words)", "fee")
    val NOT_YOURS = line("not_yours", "Someone else's money bag (GUESSED words)")

    private val own = HashMap<Pair<Servants.Servant, String>, Line>()

    init {
        for (servant in Servants.Servant.entries) {
            val name = servant.title
            fun add(part: String, where: String, vararg args: String) { own[servant to part] = line("${servant.key}_$part", "$name: $where", *args) }
            add("take_reply", "asked to take something to the bank")
            add("fetch_ask", "asked to fetch something: what they ask")
            add("no_items", "fetching what the bank hasn't got")
            add("returned", "back with what they fetched")
            add("deposited", "back from taking things to the bank")
            add("offer", "an item used on them: asking whether to bank it")
            add("very_good", "agreeing to a task")
            add("request", "wages near: asking for their fee", "fee")
            add("due", "wages due: asking for their fee before going on", "fee")
            add("paid", "paid")
            add("bones", "bones used on them (only the Demon butler won't touch them)")
            if (servant.sawmill) {
                add("sawmill_ask", "Go to the sawmill: asking for the logs")
                add("bank_or_sawmill", "logs used on them: bank or sawmill")
                add("sawmill_fee", "the sawmill's fee for the logs", "fee")
            }
        }
    }

    fun of(servant: Servants.Servant, part: String): Line = own.getValue(servant to part)
}

/**
 * The servants' bank trips, wages and money bag (step CON9c). Sources: the Servant page, its Template:Hiring servants
 * and Template:Servant services, Servant's money bag, and the Butler's and Demon butler's transcripts (read 2026-11-29,
 * notes in the project's construction/wiki-servants.md).
 *
 * From the Wiki:
 * - A servant fetches planks, soft clay, limestone bricks, steel bars, bolts of cloth, gold leaf, marble blocks and
 *   magic housing stones from the bank, takes any item used on them to the bank, and un-notes notes (never bones);
 *   each carries [Servants.Servant.capacity] items a trip, which takes [Servants.Servant.tripTicks].
 * - After a bank trip, Talk-to offers it again ("Repeat last task?").
 * - Their fee is due again after [USES] trips; until it is paid they hold what they carry and do nothing more. What a
 *   fired servant held, or one whose owner leaves, goes to the bank.
 * - The money bag holds up to [BAG_LIMIT] coins in hundreds, every bag in the house the same coins, and pays the fee
 *   itself.
 * - The Demon butler won't touch bones.
 *
 * GUESSED:
 * - a fetch takes the items out of the bank as the servant leaves, and gives what fits as they come back, holding the
 *   rest until there is room;
 * - a deposit banks the items as the servant leaves, and an un-noting takes the notes then;
 * - the servant comes back beside the owner;
 * - the fee is asked for on the trip that makes [USES] and is due before the next trip's goods; a bag pays it then;
 * - the money bag's Use is a Deposit or Withdraw menu and an amount, coins used on it putting them in, and only the
 *   owner's is theirs to use. The bank PIN live asks before a withdrawal is left out until bank PINs lock anything.
 * - the menu words this step had to make up (marked in [ServantJobLines]).
 *
 * Step CON9d, the sawmill (Template:Servant services, Transcript:Butler): the Cook, the Butler and the Demon butler take
 * logs used on them to the sawmill for their planks, at the sawmill's fee each ([osrsps.game.content.LumberYard]),
 * paid as they leave after the fee is said and confirmed; noted logs are un-noted first, as any note. Their Talk-to
 * has Go to the sawmill..., which only asks for the logs. GUESSED: the fee is asked again on Repeat last task, and a
 * player without the coins gets a box saying so.
 * Serving and the bell-pull are [ServantServing] (step CON9e). Left out: a servant holding items following the owner as
 * a pet.
 */
class ServantJobs(private val world: World, private val houses: Houses, private val servants: Servants) {
    /** What a servant was asked to do on a bank trip: [obj] is the item fetched or banked, or the note un-noted. */
    sealed interface Task {
        val obj: Int
        val count: Int

        data class Fetch(override val obj: Int, override val count: Int) : Task
        data class Deposit(override val obj: Int, override val count: Int) : Task
        data class Unnote(override val obj: Int, override val count: Int) : Task

        /** Logs [obj] taken to the sawmill for their planks, the fee paid as the servant leaves (step CON9d). */
        data class Sawmill(override val obj: Int, override val count: Int) : Task
    }

    /** A servant away on [task] until tick [back]; what they carry is in the house's [HouseState.servantHeld]. */
    private class Trip(val npc: Npc, val servant: Servants.Servant, val task: Task, val back: Long)

    private val trips = HashMap<Player, Trip>()

    /** Each owner's last bank task this visit to the house, offered again ("Repeat last task?"; GUESSED: forgotten on leaving). */
    private val last = HashMap<Player, Task>()

    fun register() {
        for (servant in Servants.Servant.entries) {
            world.handlers.onObjOnNpc(servant.npc) { op ->
                val npc = op.npc ?: return@onObjOnNpc
                if (houses.houseAt(npc.x, npc.z)?.owner != player.saveKey) return@onObjOnNpc
                world.dialogues.start(this, npc) { usedOn(servant, npc, op.sub, op.obj) }
            }
        }
        world.handlers.onLoc(MONEY_BAG, USE) { op ->
            arriveDelay()
            val loc = op.loc ?: return@onLoc
            if (!ownBag(player, loc)) return@onLoc world.message(player, ServantJobLines.NOT_YOURS)
            useBag(this)
        }
        world.handlers.onObjOnLoc(MONEY_BAG, Servants.COINS) { op ->
            arriveDelay()
            val loc = op.loc ?: return@onObjOnLoc
            if (!ownBag(player, loc)) return@onObjOnLoc world.message(player, ServantJobLines.NOT_YOURS)
            putInBag(this)
        }
    }

    private fun ownBag(player: Player, loc: ZoneLoc): Boolean = houses.houseAt(loc.x, loc.z)?.owner == player.saveKey && player.house != null

    /** Is [player]'s servant away on a trip now. */
    fun away(player: Player): Boolean = player in trips

    // ---- Talk-to

    /**
     * Before anything else on a Talk-to: wages due are asked for, and what the servant holds is handed over. Returns
     * false when the conversation goes no further (unpaid, or fired).
     */
    internal suspend fun Dialogue.settle(servant: Servants.Servant, npc: Npc): Boolean {
        val state = player.house ?: return false
        if (state.servantUses >= USES && !wages(servant, due = true)) return false
        if (state.servantHeld.isNotEmpty()) {
            chatNpc(ChatAnim.HAPPY, ServantJobLines.of(servant, "returned"))
            give(player)
            return false
        }
        return true
    }

    /** After a bank trip: "Repeat last task?". Returns true when that menu dealt with the Talk-to. */
    internal suspend fun Dialogue.repeatLast(servant: Servants.Servant, npc: Npc): Boolean {
        val task = last[player] ?: return false
        val name = world.objTypes[task.obj]?.name ?: return false
        val label = when (task) {
            is Task.Fetch -> text(ServantJobLines.TASK_FETCH, "count" to task.count, "item" to name)
            is Task.Deposit -> text(ServantJobLines.TASK_BANK, "count" to task.count, "item" to name)
            is Task.Unnote -> text(ServantJobLines.TASK_UNNOTE, "count" to task.count, "item" to name)
            is Task.Sawmill -> text(ServantJobLines.TASK_SAWMILL, "count" to task.count, "item" to name)
        }
        if (choice(label, text(ServantJobLines.SOMETHING_ELSE), title = text(ServantJobLines.REPEAT_TITLE)) != 1) return false
        val now = when (task) {
            is Task.Fetch -> task
            // Banking or un-noting again needs some of it in the backpack still.
            is Task.Deposit, is Task.Unnote, is Task.Sawmill -> if (player.inventory.count(task.obj) > 0) task else null
        }
        if (now == null) return true
        // The sawmill's fee is asked again (GUESSED).
        if (now is Task.Sawmill && !confirmFee(servant, now)) return true
        send(servant, npc, now)
        return true
    }

    /** Go to the bank...: take something there, or bring something back. */
    internal suspend fun Dialogue.bankMenu(servant: Servants.Servant, npc: Npc) = with(ServantJobLines) {
        when (choice(TAKE_OPTION, BRING_OPTION)) {
            1 -> {
                chatPlayer(ChatAnim.QUIZ, ASK_TAKE)
                chatNpc(ChatAnim.HAPPY, of(servant, "take_reply"))
            }
            2 -> {
                chatPlayer(ChatAnim.QUIZ, ASK_FETCH)
                chatNpc(ChatAnim.HAPPY, of(servant, "fetch_ask"))
                val obj = pickFetch() ?: return@with
                val count = context.countDialog()
                if (count <= 0) return@with
                send(servant, npc, Task.Fetch(obj, count))
            }
        }
    }

    /** The fetch menu, four items a page then More...: the item picked, or null for none. */
    private suspend fun Dialogue.pickFetch(): Int? {
        var page = 0
        while (true) {
            val items = FETCH_PAGES[page]
            val pick = choice(*(items.map { (_, line) -> line } + ServantJobLines.MORE).toTypedArray())
            if (pick in 1..items.size) return items[pick - 1].first
            if (pick == 0) return null
            page = (page + 1) % FETCH_PAGES.size
        }
    }

    /** An item used on the servant in its owner's house: banked, or a note un-noted. */
    private suspend fun Dialogue.usedOn(servant: Servants.Servant, npc: Npc, slot: Int, obj: Int) = with(ServantJobLines) {
        if (trips[player] != null) return@with
        if (!settle(servant, npc)) return@with
        val type = world.objTypes[obj] ?: return@with
        if (obj == Servants.COINS) return@with
        // House-only supplies stay in the house, not in the bank (Codex review on #1106).
        if (obj in HouseOnly.OBJS) return@with world.message(player, GameLines.NOTHING_INTERESTING)
        // Every bone the cache files as bones, not only those with burial XP built (Codex review on #1106).
        val bones = type.category == BONES_CATEGORY || (type.isCert && world.objTypes[type.certlink]?.category == BONES_CATEGORY)
        if (bones && servant == Servants.Servant.DEMON_BUTLER) return@with chatNpc(ChatAnim.NEUTRAL, of(servant, "bones"))
        // Logs to the Cook or a butler: the sawmill or the bank (Transcript:Butler; step CON9d).
        if (servant.sawmill && LOGS.containsKey(obj)) {
            chatNpc(ChatAnim.QUIZ, of(servant, "bank_or_sawmill"))
            when (choice(SAWMILL_OPTION, BANK_OPTION, ServantLines.NEVER_MIND)) {
                1 -> {
                    val count = context.countDialog()
                    if (count <= 0 || player.inventory[slot]?.id != obj) return@with
                    val task = Task.Sawmill(obj, minOf(count.toLong(), servant.capacity.toLong(), player.inventory.count(obj)).toInt())
                    if (confirmFee(servant, task)) send(servant, npc, task)
                    return@with
                }
                2 -> {
                    val count = context.countDialog()
                    if (count <= 0 || player.inventory[slot]?.id != obj) return@with
                    return@with send(servant, npc, Task.Deposit(obj, count))
                }
                else -> return@with chatPlayer(ChatAnim.NEUTRAL, ServantLines.NEVER_MIND)
            }
        }
        // A note may be un-noted, never bones' (the Wiki's Servant page).
        val unnote = type.isCert && !bones && when (choice(UNNOTE_OPTION, BANK_OPTION, title = text(of(servant, "offer")))) {
            1 -> true
            2 -> false
            else -> return@with
        }
        if (!unnote) {
            if (!type.isCert) {
                chatNpc(ChatAnim.QUIZ, of(servant, "offer"))
                if (choice(YES, NO) != 1) return@with chatPlayer(ChatAnim.NEUTRAL, NO)
            }
        }
        val count = context.countDialog()
        if (count <= 0) return@with
        if (player.inventory[slot]?.id != obj) return@with
        send(servant, npc, if (unnote) Task.Unnote(obj, count) else Task.Deposit(obj, count))
    }

    /** The sawmill's fee for [task]'s logs: said, then confirmed. Returns true to go. */
    private suspend fun Dialogue.confirmFee(servant: Servants.Servant, task: Task.Sawmill): Boolean = with(ServantJobLines) {
        val count = minOf(task.count.toLong(), servant.capacity.toLong(), player.inventory.count(task.obj)).toInt()
        if (count <= 0) return@with false
        val fee = count * LOGS.getValue(task.obj).fee
        chatNpc(ChatAnim.NEUTRAL, of(servant, "sawmill_fee"), "fee" to coins(fee))
        choice(YES, NO, title = text(CONVERT_TITLE, "fee" to coins(fee))) == 1
    }

    // ---- Trips

    /** [servant] sets off on [task]: what it takes goes now, and they are gone for their trip time. */
    private suspend fun Dialogue.send(servant: Servants.Servant, npc: Npc, task: Task) {
        val player = player
        val state = player.house ?: return
        if (trips[player] != null || state.servant != servant) return
        val bank = player.bank
        val tabs = world.bankScreen.tabs(player)
        val held = state.servantHeld
        var count = 0
        when (task) {
            is Task.Fetch -> {
                val have = bank.count(task.obj)
                if (have <= 0) return chatNpc(ChatAnim.SAD, ServantJobLines.of(servant, "no_items"))
                chatNpc(ChatAnim.HAPPY, ServantJobLines.of(servant, "very_good"))
                count = world.bank.take(bank, tabs, task.obj, minOf(task.count.toLong(), servant.capacity.toLong(), have).toInt())
                if (count > 0) held += InvObj(task.obj, count)
            }
            is Task.Deposit -> {
                val slot = player.inventory.contents().firstOrNull { it.second.id == task.obj }?.first ?: return
                chatNpc(ChatAnim.HAPPY, ServantJobLines.of(servant, "very_good"))
                count = when (val result = world.bank.deposit(bank, tabs, player.inventory, slot, minOf(task.count, servant.capacity))) {
                    is Bank.Deposit.Done -> result.count
                    is Bank.Deposit.Partly -> result.count
                    else -> 0
                }
                if (count == 0) return mesbox(ServantJobLines.BANK_FULL)
            }
            is Task.Unnote -> {
                val type = world.objTypes[task.obj] ?: return
                val item = type.certlink.takeIf { type.isCert } ?: return
                count = minOf(task.count.toLong(), servant.capacity.toLong(), player.inventory.count(task.obj)).toInt()
                if (count <= 0) return
                chatNpc(ChatAnim.HAPPY, ServantJobLines.of(servant, "very_good"))
                if (player.inventory.count(task.obj) < count) return
                Ned.take(player.inventory, task.obj, count)
                held += InvObj(item, count)
            }
            is Task.Sawmill -> {
                val plank = LOGS[task.obj] ?: return
                count = minOf(task.count.toLong(), servant.capacity.toLong(), player.inventory.count(task.obj)).toInt()
                if (count <= 0) return
                val fee = count * plank.fee
                if (player.inventory.count(Servants.COINS) < fee) return mesbox(ServantJobLines.SAWMILL_NO_CASH, "fee" to coins(fee))
                chatNpc(ChatAnim.HAPPY, ServantJobLines.of(servant, "very_good"))
                if (player.inventory.count(task.obj) < count || player.inventory.count(Servants.COINS) < fee) return
                Ned.take(player.inventory, task.obj, count)
                Ned.take(player.inventory, Servants.COINS, fee)
                held += InvObj(plank.plank, count)
            }
        }
        if (count <= 0) return
        last[player] = task
        trips[player] = Trip(npc, servant, task, world.tick + servant.tripTicks)
        world.hide(npc)
        logger.info { "${player.username}'s ${servant.title} went to the bank: $task, $count taken" }
    }

    /** Each tick: servants whose trip is over come back to their owners. */
    fun process() {
        if (trips.isEmpty()) return
        for ((player, trip) in trips.toList()) {
            if (world.tick < trip.back || player.scripts.delayed) continue
            trips.remove(player)
            val npc = trip.npc
            // The trip counts now, whether or not the player stays for the dialogue (Codex review on #1106).
            count(player, trip)
            if (world.npcs[npc.index] !== npc) {
                bankAll(player)
                continue
            }
            // A bed or bedroom removed while they were away: they don't come back into service, and what they carry
            // goes to the bank (Codex review on #1106).
            val state = player.house
            val house = houses.houseAt(npc.x, npc.z)
            if (state == null || house == null || !servants.hasServantRoom(state)) {
                if (house != null && state != null) servants.settle(house, state) else world.removeNpc(npc)
                bankAll(player)
                continue
            }
            world.show(npc)
            summon(player, npc)
            world.scripts.start(player) { world.dialogues.start(this, npc) { back(trip) } }
        }
    }

    /** [trip] towards the next fee: a trip only starts with the fee paid, so this is at most the trip that makes it due. */
    private fun count(player: Player, trip: Trip) {
        player.house?.takeIf { it.servant == trip.servant }?.let { it.servantUses = minOf(USES, it.servantUses + 1) }
    }

    /** Whether [npc] is a servant away on a bank trip now (kept where it is when the house's rooms change). */
    fun travelling(npc: Npc): Boolean = trips.values.any { it.npc === npc }

    /**
     * Brings [npc] to stand beside [player], on their floor whichever floor its bedroom is on, and keeps it there,
     * facing them, while they talk (Codex review on #1111).
     */
    internal fun summon(player: Player, npc: Npc) {
        beside(player)?.let { (x, z) -> world.npcs.teleport(npc, x, z, player.level) }
        world.npcs.engage(npc, player, world.tick)
    }

    internal fun beside(player: Player): Pair<Int, Int>? =
        listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1, 1 to 1, -1 to -1, 1 to -1, -1 to 1)
            .map { (dx, dz) -> player.x + dx to player.z + dz }
            .firstOrNull { (x, z) -> world.canStand(x, z, player.level) && houses.houseAt(x, z) != null }

    /** Back from [trip] (already counted): the goods, then the fee asked for if this trip made it due. */
    private suspend fun Dialogue.back(trip: Trip) {
        val state = player.house ?: return
        val servant = trip.servant
        if (state.servant != servant) return
        chatNpc(ChatAnim.HAPPY, ServantJobLines.of(servant, if (trip.task is Task.Deposit) "deposited" else "returned"))
        give(player)
        if (state.servantUses >= USES) wages(servant, due = false)
    }

    /**
     * The fee asked for: paid from the money bag if it holds enough, otherwise asked of the player (a request, or due
     * before anything more). Returns true when it is paid.
     */
    private suspend fun Dialogue.wages(servant: Servants.Servant, due: Boolean): Boolean = with(ServantJobLines) {
        val state = player.house ?: return@with false
        if (state.moneyBag >= servant.fee) {
            state.moneyBag -= servant.fee
            state.servantUses = 0
            world.message(player, BAG_PAID, "fee" to coins(servant.fee))
            logger.info { "${player.username}'s money bag paid the ${servant.title}'s ${servant.fee} (${state.moneyBag} left)" }
            return@with true
        }
        chatNpc(ChatAnim.NEUTRAL, of(servant, if (due) "due" else "request"), "fee" to coins(servant.fee))
        val canPay = player.inventory.count(Servants.COINS) >= servant.fee
        val pay = text(PAY, "fee" to coins(servant.fee))
        val pick = if (canPay) choice(pay, text(PAY_LATER), text(FIRED)) else choice(PAY_LATER, FIRED) + 1
        when (pick) {
            1 -> {
                chatPlayer(ChatAnim.NEUTRAL, pay)
                if (player.inventory.count(Servants.COINS) < servant.fee || player.house?.servant != servant) return@with false
                Ned.take(player.inventory, Servants.COINS, servant.fee)
                state.servantUses = 0
                logger.info { "${player.username} paid the ${servant.title} ${servant.fee}" }
                chatNpc(ChatAnim.HAPPY, of(servant, "paid"))
                true
            }
            2 -> {
                chatPlayer(ChatAnim.NEUTRAL, PAY_LATER)
                false
            }
            3 -> {
                chatPlayer(ChatAnim.ANGRY, FIRED)
                // Fired before the answer's wait, as in the house's own Fire (Codex review on #1104).
                servants.fire(player)
                chatNpc(ChatAnim.NEUTRAL, ServantLines.of(servant, "fired"))
                false
            }
            else -> false
        }
    }

    /** What the servant holds for [player], into their backpack as far as it fits; the rest is kept for later. */
    private fun give(player: Player) {
        val held = player.house?.servantHeld ?: return
        val iterator = held.listIterator()
        while (iterator.hasNext()) {
            val obj = iterator.next()
            val type = world.objTypes[obj.id] ?: continue
            val added = player.inventory.add(type, obj.count)
            if (added >= obj.count) iterator.remove() else iterator.set(obj.copy(count = obj.count - added))
        }
    }

    /**
     * What the servant carries for [player] goes into their bank, as far as it has room. Whatever doesn't fit stays
     * carried, and saved with the house, to be handed over or banked next time (Codex review on #1106).
     */
    private fun bankAll(player: Player) {
        val held = player.house?.servantHeld ?: return
        if (held.isEmpty()) return
        val tabs = world.bankScreen.tabs(player)
        val iterator = held.listIterator()
        while (iterator.hasNext()) {
            val obj = iterator.next()
            val type = world.objTypes[obj.id] ?: continue
            val carrier = Inventory(CARRIER, if (type.stackable) 1 else obj.count)
            if (carrier.add(type, obj.count) <= 0) continue
            val banked = when (val result = world.bank.deposit(player.bank, tabs, carrier, 0, obj.count)) {
                is Bank.Deposit.Done -> result.count
                is Bank.Deposit.Partly -> result.count
                else -> 0
            }
            if (banked >= obj.count) iterator.remove() else iterator.set(obj.copy(count = obj.count - banked))
        }
        if (held.isNotEmpty()) logger.warn { "${player.username}'s bank had no room for what their servant carries: $held (kept)" }
    }

    /** [player]'s servant is fired: a trip ends, and what they carried goes to the bank. */
    fun dismissed(player: Player) {
        trips.remove(player)
        bankAll(player)
        last.remove(player)
    }

    /** [player] has left their house or logged out: a trip ends there, and what the servant carried goes to the bank. */
    fun leftHouse(player: Player) {
        trips.remove(player)?.let { trip ->
            // Its banking or un-noting is done already, so the trip counts (Codex review on #1106).
            count(player, trip)
            if (world.npcs[trip.npc.index] === trip.npc) world.show(trip.npc)
        }
        bankAll(player)
        last.remove(player)
    }

    // ---- The money bag

    private suspend fun useBag(context: ScriptContext) {
        val player = context.player
        var pick = 0
        world.dialogues.start(context) {
            val state = player.house ?: return@start
            pick = choice(ServantJobLines.BAG_DEPOSIT, ServantJobLines.BAG_WITHDRAW, title = text(ServantJobLines.BAG_TITLE, "coins" to coins(state.moneyBag)))
        }
        when (pick) {
            1 -> putInBag(context)
            2 -> takeFromBag(context)
        }
    }

    private suspend fun putInBag(context: ScriptContext) {
        val player = context.player
        val state = player.house ?: return
        if (state.moneyBag >= BAG_LIMIT) return world.message(player, ServantJobLines.BAG_FULL, "limit" to coins(BAG_LIMIT))
        val asked = context.countDialog()
        val now = player.house ?: return
        val coins = minOf(asked.toLong(), player.inventory.count(Servants.COINS), (BAG_LIMIT - now.moneyBag).toLong()).toInt() / BAG_STEP * BAG_STEP
        if (coins <= 0) return world.message(player, ServantJobLines.BAG_HUNDREDS)
        Ned.take(player.inventory, Servants.COINS, coins)
        now.moneyBag += coins
        logger.info { "${player.username} put $coins coins in the servant's money bag (${now.moneyBag} held)" }
    }

    private suspend fun takeFromBag(context: ScriptContext) {
        val player = context.player
        val state = player.house ?: return
        if (state.moneyBag <= 0) return world.message(player, ServantJobLines.BAG_EMPTY)
        val asked = context.countDialog()
        val now = player.house ?: return
        val type = world.objTypes[Servants.COINS] ?: return
        val held = player.inventory.count(Servants.COINS)
        val room = if (held > 0 || player.inventory.freeSlots > 0) Inventory.MAX_STACK - held else 0L
        val coins = minOf(asked.toLong(), now.moneyBag.toLong(), room).toInt() / BAG_STEP * BAG_STEP
        if (coins <= 0) return world.message(player, ServantJobLines.BAG_HUNDREDS)
        val added = player.inventory.add(type, coins)
        now.moneyBag -= added
        logger.info { "${player.username} took $added coins from the servant's money bag (${now.moneyBag} held)" }
    }

    private fun coins(amount: Int): String = "%,d".format(amount)

    companion object {
        /** Trips a fee pays for (the Wiki: "every eight trips"). */
        const val USES = 8

        /** The money bag: its loc, the most it holds, and the step coins go in and out by (the Wiki). */
        const val MONEY_BAG = 28859
        const val BAG_LIMIT = 3_000_000
        const val BAG_STEP = 100
        const val USE = 1

        /** An inv type id for the one-slot carrier that banks what a servant held; never sent to a client. */
        private const val CARRIER = -1

        /** The cache's item category of bones (category 6: every bone, babydragon and superior dragon bones too). */
        const val BONES_CATEGORY = 6
        /** By log, the sawmill's plank and fee for it (the Wiki's Sawmill page, as [osrsps.game.content.LumberYard]). */
        private val LOGS: Map<Int, osrsps.game.content.LumberYard.Plank> by lazy { osrsps.game.content.LumberYard.PLANKS.associateBy { it.log } }

        /** The fetch menu's pages: items with their option, as Transcript:Butler lists them. */
        private val FETCH_PAGES: List<List<Pair<Int, Line>>> by lazy {
            val items = listOf(
                960 to "plank", 8778 to "oak_plank", 8780 to "teak_plank", 8782 to "mahogany_plank",
                1761 to "soft_clay", 3420 to "limestone_brick", 2353 to "steel_bar", 8790 to "cloth",
                8784 to "gold_leaf", 8786 to "marble_block", 8788 to "magic_stone",
            ).map { (id, key) -> id to ServantFetchLines.option(key) }
            items.chunked(4)
        }
    }
}

/** The fetch menu's items (Transcript:Butler). */
object ServantFetchLines : Lines("construction_servant_fetch", "Transcript:Butler") {
    private val options = listOf("plank", "oak_plank", "teak_plank", "mahogany_plank", "soft_clay", "limestone_brick", "steel_bar", "cloth", "gold_leaf", "marble_block", "magic_stone")
        .associateWith { line(it, "The fetch menu: the option for this item") }

    fun option(key: String): Line = options.getValue(key)
}
