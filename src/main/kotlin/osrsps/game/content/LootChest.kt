package osrsps.game.content

import java.util.Locale
import net.rsprot.protocol.common.game.outgoing.inv.InventoryObject
import net.rsprot.protocol.game.outgoing.interfaces.IfSetEventsV2
import net.rsprot.protocol.game.outgoing.interfaces.IfSetText
import net.rsprot.protocol.game.outgoing.inv.UpdateInvFull
import net.rsprot.protocol.game.outgoing.misc.player.RunClientScript
import osrsps.game.FrameSlot
import osrsps.game.Inventory
import osrsps.game.ObjType
import osrsps.game.Player
import osrsps.game.Wilderness
import osrsps.game.World
import osrsps.game.bank.Bank
import osrsps.game.bank.BankScreen
import osrsps.game.dialogue.ChatAnim
import osrsps.game.dialogue.Lines
import osrsps.game.script.ScriptContext
import osrsps.game.sendInventory

/** The Loot Chest's and the keys' own words (the Wiki's Loot Chest and Loot key pages). */
object LootChestLines : Lines("loot_chest", "Loot Chest") {
    val NO_KEYS = line("no_keys", "Loot on a chest other than Ferox Enclave's with no loot keys held")
    val SKULLY_NO_KEYS = line("skully_no_keys", "Skully, when the Ferox Enclave chest is looted with no loot keys held (words not on the Wiki)")
    val IRONMAN = line("ironman", "an Ironman taking or banking a key's loot, which they can't (words not on the Wiki)")
    val NO_ROOM = line("no_room", "a take that didn't all fit in the backpack (words not on the Wiki)")
    val CHECK = line("check", "a loot key's Check: what its loot is worth (words not on the Wiki)", "value")
    val DESTROY_WARN = line("destroy_warn", "the loot key's Destroy warning (its infobox's destroy text)")
    val DESTROY_YES = line("destroy_yes", "the option that destroys the key (words not on the Wiki)")
    val DESTROY_NO = line("destroy_no", "the option that keeps it (words not on the Wiki)")
    val TOO_MUCH = line("too_much", "Destroy in the Wilderness on a key worth more than 1,000,000 (the Loot key page)")
}

/**
 * Loot keys, step N3: the Loot Chest (the Wiki's Loot Chest page) and the keys' Check and Destroy.
 *
 * Loot on a chest (`wildy_hub_loot_chest_multi` [CHEST], the Grand Exchange's shifted one [CHEST_GE], the small one
 * [CHEST_SMALL]), or a key used on it, opens `wildy_loot_chest` ([ID]) on the key's tab: five tabs, one per key, over
 * invs `deadman_loot_inv0` to 4 ([LootKeys]), each item with Take, Take-5, Take-10, Take-X, Take-All, Bank-X,
 * Bank-All, Destroy-X, Destroy-All and Examine; Item and Note; Withdraw all to inventory and to bank; and Destroy,
 * which the client asks to confirm. All from the cache's scripts (osrs-dumps, `wildy_loot_*`): the tab is varbit
 * `deadman_loot_tab`, notes `deadman_loot_withdrawnotes`, each tab's value text clientscript `wildy_loot_value_update`.
 * A chest shows open (`wildy_loot_chest_has_loot`) while the player holds a key with loot left in it.
 *
 * From the Wiki: with no keys, Ferox Enclave's chest has Skully say so, or ask the player to talk to him first when
 * the keys aren't bought, and any other chest says so in a message; since August 2025 a key opens the chest without
 * being used up, and goes once its loot is all out; an Ironman can look and destroy but not take; Destroy on a key
 * worth more than 1,000,000 fails in the Wilderness. Skully's tally: loot taken counts as claimed, loot destroyed as
 * destroyed.
 *
 * GUESSED: a key counts as claimed once its loot is all out, if any of it was taken rather than destroyed; only held
 * keys' tabs show, so a key on the floor can't be emptied from a chest; a tab's value text as "123K" or "1.2M"; the
 * occupied-slots text as the count and the capacity as 28; that Take-As-Note notes what has a note; the order of the
 * tabs the chest opens on (the used key's, else the first held key with loot). Not in: the bank PIN, the
 * which-key choice when several are held (the tabs do it), members' items on free worlds.
 */
object LootChest {
    const val ID = 742
    const val TABS = 4
    const val ITEMS = 5
    const val WITHDRAW_ITEM = 16
    const val WITHDRAW_NOTE = 21
    const val WITHDRAW_INV = 27
    const val OCCUPIED = 30
    const val CAPACITY_TEXT = 32
    const val WITHDRAW_BANK = 34
    const val DESTROY = 12
    const val DESTROY_CONFIRM = 43
    const val DESTROY_CANCEL = 44

    const val CHEST = 43486
    const val CHEST_GE = 43470
    const val CHEST_SMALL = 44783
    val CHESTS = listOf(CHEST, CHEST_GE, CHEST_SMALL)
    const val LOOT = 1

    /** varbits deadman_loot_tab, deadman_loot_withdrawnotes and wildy_loot_chest_has_loot. */
    const val VARBIT_TAB = 4842
    const val VARBIT_NOTES = 4843
    const val VARBIT_HAS_LOOT = 13651

    const val VALUE_UPDATE_SCRIPT = 8013

    /** The loot key's ops: Check and Destroy. */
    const val CHECK = 2
    const val DESTROY_OP = 5

    /** Above this, a key can't be destroyed in the Wilderness. */
    const val DESTROY_LIMIT = 1_000_000L

    private const val ITEM_OPS = 10
    private const val EXAMINE_OP = 10

    fun register(world: World) {
        for (chest in CHESTS) {
            world.handlers.onLoc(chest, LOOT) { op -> loot(world, this, op.loc?.let { it.x to it.z }) }
            for (key in LootKeys.KEYS) world.handlers.onObjOnLoc(chest, key) { open(world, player, key - LootKeys.KEY0) }
        }
        for (key in LootKeys.KEYS) {
            world.handlers.onObj(key, CHECK) { check(world, player, key - LootKeys.KEY0) }
            world.handlers.onObj(key, DESTROY_OP) { op -> destroyKey(world, this, key - LootKeys.KEY0, op.sub) }
        }
        world.handlers.onButton(ID, ITEMS) { op -> clickItem(world, this, op.sub, op.option) }
        world.handlers.onButton(ID, TABS) { op -> if (op.sub in 0 until LootKeys.MAX && held(player, op.sub)) setVarbit(world, player, VARBIT_TAB, op.sub) }
        world.handlers.onButton(ID, WITHDRAW_ITEM) { setVarbit(world, player, VARBIT_NOTES, 0) }
        world.handlers.onButton(ID, WITHDRAW_NOTE) { setVarbit(world, player, VARBIT_NOTES, 1) }
        world.handlers.onButton(ID, WITHDRAW_INV) { takeAll(world, player) }
        world.handlers.onButton(ID, WITHDRAW_BANK) { bankAll(world, player) }
        world.handlers.onButton(ID, DESTROY_CONFIRM) { destroyAll(world, player) }
    }

    fun isOpen(player: Player): Boolean = player.modals[FrameSlot.MAINMODAL] == ID

    private fun held(player: Player, index: Int): Boolean = player.inventory.count(LootKeys.KEY0 + index) > 0

    private fun varbit(player: Player, id: Int): Int = if (player.vars.types.varbit(id) != null) player.vars.getVarbit(id) else 0

    private fun tab(player: Player): Int = varbit(player, VARBIT_TAB).coerceIn(0, LootKeys.MAX - 1)

    private fun setVarbit(world: World, player: Player, id: Int, value: Int) {
        if (player.vars.types.varbit(id) != null) world.interfaces.setVarbitNow(player, id, value)
    }

    private fun value(world: World, inv: Inventory): Long =
        inv.contents().sumOf { (_, obj) -> world.itemPrices.deathValue(world.objTypes[obj.id] ?: ObjType(obj.id)) * obj.count }

    /** What [player]'s key [index] is worth. */
    fun valueOf(world: World, player: Player, index: Int): Long = value(world, player.lootKeys[index])

    private suspend fun loot(world: World, context: ScriptContext, at: Pair<Int, Int>?) {
        val player = context.player
        val first = (0 until LootKeys.MAX).firstOrNull { held(player, it) && !player.lootKeys[it].isEmpty() }
            ?: (0 until LootKeys.MAX).firstOrNull { held(player, it) }
        if (first != null) return open(world, player, first)
        val skully = at?.let { (x, z) -> world.npcs.all.firstOrNull { it.type.id == Skully.ID && maxOf(kotlin.math.abs(it.x - x), kotlin.math.abs(it.z - z)) <= SKULLY_RANGE } }
        if (skully == null) return player.message(world.textFor(player)[LootChestLines.NO_KEYS])
        world.dialogues.start(context, skully) {
            if (Skully.unlocked(world, player)) chatNpc(ChatAnim.NEUTRAL, LootChestLines.SKULLY_NO_KEYS) else chatNpc(ChatAnim.ANGRY, SkullyLines.NOT_BOUGHT)
        }
    }

    /** Opens the chest's window on key [index], which [player] must hold. */
    fun open(world: World, player: Player, index: Int) {
        if (!held(player, index)) return
        world.interfaces.closeModals(player)
        setVarbit(world, player, VARBIT_TAB, index)
        world.interfaces.openModal(player, FrameSlot.MAINMODAL, ID)
        val send = { message: net.rsprot.protocol.message.OutgoingGameMessage -> player.session.queue(message) }
        send(IfSetEventsV2(ID, ITEMS, 0, LootKeys.MAX * LootKeys.CAPACITY - 1, 0, BankScreen.opMask(1..ITEM_OPS)))
        send(IfSetEventsV2(ID, TABS, 0, LootKeys.MAX - 1, 0, BankScreen.opMask(1..1)))
        for (component in listOf(WITHDRAW_ITEM, WITHDRAW_NOTE, WITHDRAW_INV, WITHDRAW_BANK, DESTROY, DESTROY_CONFIRM, DESTROY_CANCEL)) {
            send(IfSetEventsV2(ID, component, -1, -1, 0, BankScreen.opMask(1..1)))
        }
        for (key in player.lootKeys) key.resendAll()
        refresh(world, player)
    }

    /**
     * Shows the chests open while [player] holds a key with loot left in it, sending the varbit only when that changed.
     * Run every tick (World), so a key got, picked up, dropped or lost on death shows at once (Codex review on #1089).
     */
    fun sync(world: World, player: Player) {
        if (player.vars.types.varbit(VARBIT_HAS_LOOT) == null) return
        val loot = if ((0 until LootKeys.MAX).any { held(player, it) && !player.lootKeys[it].isEmpty() }) 1 else 0
        if (player.vars.getVarbit(VARBIT_HAS_LOOT) != loot) world.interfaces.setVarbitNow(player, VARBIT_HAS_LOOT, loot)
    }

    /** Sends the held keys' loot (an empty inv for the rest), their values and the open tab's slot count. */
    private fun refresh(world: World, player: Player) {
        sync(world, player)
        if (!isOpen(player)) return
        val send = { message: net.rsprot.protocol.message.OutgoingGameMessage -> player.session.queue(message) }
        for ((index, key) in player.lootKeys.withIndex()) {
            if (held(player, index)) {
                sendInventory(player, key, { _, message -> send(message) })
                send(RunClientScript(VALUE_UPDATE_SCRIPT, listOf(index, short(value(world, key)))))
            } else {
                send(UpdateInvFull(key.type, 0) { InventoryObject.NULL })
                key.resendAll()
                send(RunClientScript(VALUE_UPDATE_SCRIPT, listOf(index, "")))
            }
        }
        val open = player.lootKeys[tab(player)]
        send(IfSetText(ID, OCCUPIED, (open.capacity - open.freeSlots).toString()))
        send(IfSetText(ID, CAPACITY_TEXT, open.capacity.toString()))
    }

    private fun short(value: Long): String = when {
        value >= 10_000_000 -> "${value / 1_000_000}M"
        value >= 1_000_000 -> String.format(Locale.ROOT, "%.1fM", value / 1_000_000.0)
        value >= 100_000 -> "${value / 1_000}K"
        else -> String.format(Locale.ROOT, "%,d", value)
    }

    private suspend fun clickItem(world: World, context: ScriptContext, sub: Int, op: Int) {
        val player = context.player
        if (!isOpen(player)) return
        val index = sub / LootKeys.CAPACITY
        val slot = sub % LootKeys.CAPACITY
        if (index !in 0 until LootKeys.MAX || index != tab(player) || !held(player, index)) return
        val key = player.lootKeys[index]
        val obj = key[slot] ?: return
        // After an amount prompt: still open on this key, held, and the same item there (exploit review R71A-2).
        fun still() = isOpen(player) && index == tab(player) && held(player, index) && key[slot]?.id == obj.id
        when (op) {
            EXAMINE_OP -> world.objTypes[obj.id]?.let { world.inventoryTab.examine(player, it, obj.count) }
            1 -> take(world, player, index, slot, 1)
            2 -> take(world, player, index, slot, 5)
            3 -> take(world, player, index, slot, 10)
            4 -> context.countDialog().takeIf { it > 0 && still() }?.let { take(world, player, index, slot, it) }
            5 -> take(world, player, index, slot, Int.MAX_VALUE)
            6 -> context.countDialog().takeIf { it > 0 && still() }?.let { bank(world, player, index, slot, it) }
            7 -> bank(world, player, index, slot, Int.MAX_VALUE)
            8 -> context.countDialog().takeIf { it > 0 && still() }?.let { destroy(world, player, index, slot, it) }
            9 -> destroy(world, player, index, slot, Int.MAX_VALUE)
        }
    }

    private fun ironman(world: World, player: Player): Boolean {
        if (!Skully.ironman(player)) return false
        player.message(world.textFor(player)[LootChestLines.IRONMAN])
        return true
    }

    /** Up to [count] of [slot]'s item into the backpack, as a note when Note is on and it has one. Returns whether all went. */
    private fun take(world: World, player: Player, index: Int, slot: Int, count: Int, quiet: Boolean = false): Boolean {
        if (ironman(world, player)) return false
        val key = player.lootKeys[index]
        val obj = key[slot] ?: return true
        val item = world.objTypes[obj.id] ?: return true
        val noted = varbit(player, VARBIT_NOTES) == 1 && !item.stackable
        val type = if (noted) world.objTypes[item.certlink]?.takeIf { it.isCert && it.certlink == item.id } ?: item else item
        val wanted = minOf(count, obj.count)
        val before = value(world, key)
        val taken = player.inventory.add(type, wanted)
        if (taken > 0) {
            key.remove(slot, taken)
            claimed(world, player, index, before - value(world, key), moved = true)
        }
        if (taken < wanted && !quiet) player.message(world.textFor(player)[LootChestLines.NO_ROOM])
        emptied(world, player, index)
        return taken == wanted
    }

    private fun bank(world: World, player: Player, index: Int, slot: Int, count: Int) {
        if (ironman(world, player)) return
        val key = player.lootKeys[index]
        val before = value(world, key)
        val items = count(key)
        val result = world.bank.deposit(player.bank, world.bankScreen.tabs(player), key, slot, count)
        if (result is Bank.Deposit.Partly || result == Bank.Deposit.BankFull || result == Bank.Deposit.FullStack) {
            player.message(world.textFor(player)[osrsps.game.bank.BankLines.BANK_FULL])
        }
        claimed(world, player, index, before - value(world, key), moved = count(key) < items)
        emptied(world, player, index)
    }

    private fun destroy(world: World, player: Player, index: Int, slot: Int, count: Int) {
        val key = player.lootKeys[index]
        val before = value(world, key)
        key.remove(slot, count)
        destroyed(world, player, before - value(world, key))
        emptied(world, player, index)
    }

    private fun takeAll(world: World, player: Player) {
        val index = tab(player)
        if (!isOpen(player) || !held(player, index)) return
        var all = true
        for ((slot, _) in player.lootKeys[index].contents()) {
            all = take(world, player, index, slot, Int.MAX_VALUE, quiet = true) && all
            if (Skully.ironman(player)) return
        }
        if (!all) player.message(world.textFor(player)[LootChestLines.NO_ROOM])
    }

    private fun bankAll(world: World, player: Player) {
        val index = tab(player)
        if (!isOpen(player) || !held(player, index) || ironman(world, player)) return
        val key = player.lootKeys[index]
        val before = value(world, key)
        val items = count(key)
        world.bankScreen.depositAll(player, key)
        claimed(world, player, index, before - value(world, key), moved = count(key) < items)
        emptied(world, player, index)
    }

    private fun destroyAll(world: World, player: Player) {
        val index = tab(player)
        if (!isOpen(player) || !held(player, index)) return
        val key = player.lootKeys[index]
        destroyed(world, player, value(world, key))
        key.clear()
        emptied(world, player, index)
    }

    private fun add(player: Player, varp: Int, value: Long) {
        if (value > 0) player.vars[varp] = (player.vars[varp].toLong() + value).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    private fun count(inv: Inventory): Long = inv.contents().sumOf { it.second.count.toLong() }

    /** Loot out of key [index] into the backpack or bank: claimed only if any of it [moved] (Codex review on #1089). */
    private fun claimed(world: World, player: Player, index: Int, value: Long, moved: Boolean) {
        if (!moved) return
        player.lootKeysTaken += index
        add(player, world.customVars.lootValueClaimedVarp, value)
    }

    private fun destroyed(world: World, player: Player, value: Long) = add(player, world.customVars.lootValueDestroyedVarp, value)

    /** A key whose loot is all out goes from the backpack, a claimed key if any was taken; then the window is sent again. */
    private fun emptied(world: World, player: Player, index: Int) {
        if (player.lootKeys[index].isEmpty()) {
            val taken = player.lootKeysTaken.remove(index)
            removeKey(player, index)
            if (taken) add(player, world.customVars.lootKeysClaimedVarp, 1)
            if (isOpen(player)) {
                val next = (0 until LootKeys.MAX).firstOrNull { held(player, it) && !player.lootKeys[it].isEmpty() }
                if (next != null) setVarbit(world, player, VARBIT_TAB, next)
            }
        }
        refresh(world, player)
    }

    private fun removeKey(player: Player, index: Int) {
        val slot = player.inventory.contents().firstOrNull { it.second.id == LootKeys.KEY0 + index }?.first ?: return
        player.inventory[slot] = null
    }

    private fun check(world: World, player: Player, index: Int) {
        player.message(world.textFor(player)[LootChestLines.CHECK, "value" to Skully.number(valueOf(world, player, index))])
    }

    private suspend fun destroyKey(world: World, context: ScriptContext, index: Int, slot: Int) {
        val player = context.player
        val worth = valueOf(world, player, index)
        if (worth > DESTROY_LIMIT && Wilderness.pvpLevel(player.x, player.z) > 0) return player.message(world.textFor(player)[LootChestLines.TOO_MUCH])
        world.dialogues.start(context) {
            val yes = choice(LootChestLines.DESTROY_YES, LootChestLines.DESTROY_NO, title = text(LootChestLines.DESTROY_WARN)) == 1
            if (!yes || player.inventory[slot]?.id != LootKeys.KEY0 + index) return@start
            player.inventory[slot] = null
            destroyed(world, player, valueOf(world, player, index))
            player.lootKeys[index].clear()
            player.lootKeysTaken.remove(index)
            refresh(world, player)
        }
    }

    private const val SKULLY_RANGE = 6
}
