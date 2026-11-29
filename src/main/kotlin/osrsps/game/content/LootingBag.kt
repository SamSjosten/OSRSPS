package osrsps.game.content

import net.rsprot.protocol.game.outgoing.interfaces.IfSetEventsV2
import net.rsprot.protocol.game.outgoing.interfaces.IfSetText
import net.rsprot.protocol.game.outgoing.misc.player.RunClientScript
import osrsps.game.FrameSlot
import osrsps.game.InvObj
import osrsps.game.Inventory
import osrsps.game.ObjType
import osrsps.game.Player
import osrsps.game.Wilderness
import osrsps.game.World
import osrsps.game.bank.BankScreen
import osrsps.game.dialogue.Lines
import osrsps.game.npc.Npc
import osrsps.game.script.Handlers
import osrsps.game.script.ScriptContext
import osrsps.game.sendInventory

/** The looting bag's words (keys only; the words are in data/dialogue.txt). */
object LootingBagLines : Lines("looting_bag", "Looting bag") {
    val CHECK_TITLE = line("check_title", "the bag's title on Check (HELD)")
    val DEPOSIT_TITLE = line("deposit_title", "the bag's title on Deposit (HELD)")
    val VALUE = line("value", "the value under the bag's items (HELD)", "value")
    val NOT_HERE = line("not_here", "storing outside the Wilderness and Ferox Enclave (HELD)")
    val UNTRADEABLE = line("untradeable", "storing an item that can't be traded (HELD)")
    val BAGCEPTION = line("bagception", "storing the bag in itself (the Wiki's Trivia)")
    val FULL = line("full", "storing in a full bag (HELD)")
    val HOW_MANY = line("how_many", "the title asking how many to store, on an item used on the bag (HELD)")
    val ONE = line("one", "its One (HELD)")
    val FIVE = line("five", "its Five (HELD)")
    val ALL = line("all", "its All (HELD)")
    val SETTINGS = line("settings", "Settings' title, how many an item used on the bag stores (HELD)")
    val ASK = line("ask", "Settings' Ask each time (HELD)")
    val DESTROY_EMPTY = line("destroy_empty", "Destroy's warning with the bag empty (the Wiki's infobox)")
    val DESTROY_FULL = line("destroy_full", "Destroy's warning with things in the bag (the Wiki's infobox)")
    val DESTROY_YES = line("destroy_yes", "Destroy's Yes (HELD)")
    val DESTROY_NO = line("destroy_no", "Destroy's No (HELD)")
}

/**
 * The looting bag, Wilderness step N12 (the Wiki's Looting bag page, read 19 Nov 2026): 28 stacks of tradeable items,
 * stored only in the Wilderness or the Ferox Enclave. Its contents are [Player.lootingBag], inv `looting_bag` (516).
 *
 * - **Drop**: any monster killed in the Wilderness, but aviansies, abyssal demons and black chinchompas, drops one for
 *   its killer at 1 in 15 to combat level 10, 1 in 3 from 50, and level in 150 between ([chance]), unless they own one
 *   already ([RevenantDrops.ownsBag]: backpack, bank, floor or grave, open or closed).
 * - **Open / Close** swap [ITEM] and [OPEN]; an open bag takes what its owner picks up in the Wilderness, tradeable and
 *   fitting, before the backpack does.
 * - **Check** shows the bag, `wilderness_lootingbag` (81) beside the game screen, through clientscript 495 in mode 0;
 *   **Deposit** shows the backpack there in mode 1, with Store-1, Store-5, Store-All and Store-X.
 * - An item used on the bag stores one, five or all, asked or as **Settings** say (custom varp `looting_bag.store`).
 * - **Destroy**: in the Wilderness, what the bag held but food and potions drops for everyone; outside it, it's gone.
 * - **Death**: the bag goes with any death that loses items; a PvP killer gets what it held but food and potions,
 *   any other death puts it in the grave ([osrsps.game.combat.Deaths]), food, potions and phoenix necklaces deleted as
 *   with the rest of a Wilderness death's (R65X-1).
 *
 * GUESSED: the messages and titles (HELD); the side-modal slot; food as the eat list and potions as the drink list,
 * unnoted. Not built: viewing it at a bank, the PvP worlds' areas, the Last Man Standing note, Slayer masters' stock.
 */
object LootingBag {
    const val ITEM = 11941
    const val OPEN = 22586
    val BAGS = setOf(ITEM, OPEN)
    const val INV = 516
    const val CAPACITY = 28

    const val INTERFACE = 81
    const val CLOSE = 2
    const val ITEMS = 5
    const val TOTAL = 6
    const val SETUP_SCRIPT = 495
    const val PRICES_SCRIPT = 1235
    const val CHECK_MODE = 0
    const val DEPOSIT_MODE = 1

    const val OPEN_OP = 1
    const val CHECK_OP = 2
    const val DEPOSIT_OP = 3
    const val SETTINGS_OP = 4
    const val DESTROY_OP = 5

    /** The store-by-default choices of Settings, the varp's 1 to 3. */
    val STORE_COUNTS = listOf(1, 5, Int.MAX_VALUE)

    /** The chance of a bag from a monster of combat [level], out of 150. */
    fun chance(level: Int): Int = level.coerceIn(10, 50)

    private val EXCLUDED = listOf("aviansie", "abyssal demon", "black chinchompa")

    /** Where items may go in: the Wilderness, Ferox Enclave included. */
    fun canStore(player: Player): Boolean = Wilderness.inside(player.x, player.z) || Wilderness.inFerox(player.x, player.z)

    /** The bag for [npc]'s drop, killed by [killer] in the Wilderness, or nothing. */
    fun drops(world: World, npc: Npc, killer: Player?): List<osrsps.game.combat.Drop> {
        // A revenant's bag comes from its own table (RevenantDrops), with the same check.
        if (killer == null || !Wilderness.inside(npc.x, npc.z) || npc.type.id in Revenants.IDS) return emptyList()
        if (RevenantDrops.ownsBag(world, killer)) return emptyList()
        val name = npc.type.name.lowercase()
        if (EXCLUDED.any { it in name }) return emptyList()
        if (!world.random.chance(chance(npc.type.combatLevel), 150)) return emptyList()
        val type = world.objTypes[ITEM] ?: return emptyList()
        return listOf(osrsps.game.combat.Drop(type, 1))
    }

    /** The bag a take of [count] [type] goes into instead of the backpack: an open one, in the Wilderness, with room. */
    fun takeInto(world: World, player: Player, type: ObjType, count: Int): Inventory? {
        if (player.inventory.count(OPEN) <= 0 || !canStore(player) || !storable(type) || type.id in BAGS) return null
        val bag = player.lootingBag
        val fits = if (type.stackable) {
            val have = bag.count(type.id)
            if (have > 0) have + count <= Inventory.MAX_STACK else bag.freeSlots > 0
        } else {
            bag.freeSlots >= count
        }
        return bag.takeIf { fits }
    }

    private fun storable(type: ObjType) =
        type.tradeable || type.id == osrsps.game.ge.GrandExchange.COINS || type.id == osrsps.game.ge.GrandExchange.PLATINUM_TOKEN

    fun isOpen(player: Player): Boolean = player.modals[FrameSlot.SIDEMODAL] == INTERFACE

    /** Whether the bag shows the backpack (Deposit) rather than itself (Check). */
    private val depositing = java.util.WeakHashMap<Player, Boolean>()

    fun register(world: World) {
        for (bag in BAGS) {
            world.handlers.onObj(bag, OPEN_OP) { op -> toggle(player, op.sub, bag) }
            world.handlers.onObj(bag, CHECK_OP) { show(world, player, deposit = false) }
            world.handlers.onObj(bag, DEPOSIT_OP) {
                if (!canStore(player)) return@onObj world.message(player, LootingBagLines.NOT_HERE)
                show(world, player, deposit = true)
            }
            world.handlers.onObj(bag, SETTINGS_OP) { settings(world) }
            world.handlers.onObj(bag, DESTROY_OP) { op -> destroy(world, op.sub, bag) }
            world.handlers.onObjOnObj(bag, Handlers.ANY_OBJ) { op ->
                val (id, slot) = if (op.id == bag) op.obj to op.objSlot else op.id to op.sub
                if (id in BAGS) return@onObjOnObj world.message(player, LootingBagLines.BAGCEPTION)
                useOn(world, id, slot)
            }
        }
        world.handlers.onButton(INTERFACE, CLOSE) { world.interfaces.closeModals(player) }
        world.handlers.onButton(INTERFACE, ITEMS) { op -> click(world, this, op.sub, op.option) }
        world.interfaces.onClose(INTERFACE) { depositing.remove(it) }
    }

    private fun toggle(player: Player, slot: Int, bag: Int) {
        if (player.inventory[slot]?.id != bag) return
        player.inventory[slot] = InvObj(if (bag == ITEM) OPEN else ITEM, 1)
    }

    /** Opens the bag beside the game screen: the backpack to store from on Deposit, the bag's own items on Check. */
    fun show(world: World, player: Player, deposit: Boolean) {
        world.interfaces.closeModals(player)
        world.interfaces.openModal(player, FrameSlot.SIDEMODAL, INTERFACE)
        depositing[player] = deposit
        val words = world.textFor(player)
        val title = words[if (deposit) LootingBagLines.DEPOSIT_TITLE else LootingBagLines.CHECK_TITLE]
        player.lootingBag.resendAll()
        sendInventory(player, player.lootingBag) { p, message -> p.session.queue(message) }
        val ops = if (deposit) BankScreen.opMask(1..4) or BankScreen.opMask(9..9) else BankScreen.opMask(10..10)
        player.session.queue(IfSetEventsV2(INTERFACE, ITEMS, 0, CAPACITY - 1, 0, ops))
        player.session.queue(RunClientScript(SETUP_SCRIPT, listOf(if (deposit) DEPOSIT_MODE else CHECK_MODE, title)))
        prices(world, player)
    }

    /** Sends the bag's while it is open. Run at the end of every cycle. */
    fun flush(world: World, player: Player) {
        if (!isOpen(player)) return
        sendInventory(player, player.lootingBag) { p, message -> p.session.queue(message) }
    }

    /** Each slot's guide price (-1 for an item that can't be traded) and the value under them. */
    private fun prices(world: World, player: Player) {
        val shown = if (depositing[player] == true) player.inventory else player.lootingBag
        val prices = (0 until CAPACITY).map { slot -> shown[slot]?.let { price(world, it.id) ?: -1L } ?: 0L }
        player.session.queue(RunClientScript(PRICES_SCRIPT, listOf<Any>(if (shown === player.inventory) Inventory.INV else INV) + prices))
        val total = player.lootingBag.contents().sumOf { (_, obj) -> (price(world, obj.id) ?: 0L) * obj.count }
        player.session.queue(IfSetText(INTERFACE, TOTAL, world.textFor(player)[LootingBagLines.VALUE, "value" to Skully.number(total)]))
    }

    private fun price(world: World, id: Int): Long? = world.grandExchange.guidePrice(world.grandExchange.offerItem(id))

    private suspend fun click(world: World, context: ScriptContext, slot: Int, op: Int) {
        val player = context.player
        if (!isOpen(player) || slot !in 0 until CAPACITY) return
        val deposit = depositing[player] == true
        val obj = (if (deposit) player.inventory else player.lootingBag)[slot] ?: return
        val type = world.objTypes[obj.id] ?: return
        when {
            op == 9 || op == 10 -> world.inventoryTab.examine(player, type, obj.count)
            !deposit -> return
            op in 1..3 -> store(world, player, obj.id, listOf(1, 5, Int.MAX_VALUE)[op - 1])
            op == 4 -> {
                val count = context.countDialog()
                if (count > 0 && isOpen(player)) store(world, player, obj.id, count)
            }
        }
    }

    /** An item used on the bag: how many by Settings, or asked. */
    private suspend fun ScriptContext.useOn(world: World, id: Int, slot: Int) {
        if (player.inventory[slot]?.id != id) return
        if (!canStore(player)) return world.message(player, LootingBagLines.NOT_HERE)
        val type = world.objTypes[id] ?: return
        if (!storable(type)) return world.message(player, LootingBagLines.UNTRADEABLE)
        val setting = player.vars[world.customVars.lootingBagStoreVarp]
        if (setting in 1..STORE_COUNTS.size) return store(world, player, id, STORE_COUNTS[setting - 1])
        world.dialogues.start(this) {
            val picked = choice(LootingBagLines.ONE, LootingBagLines.FIVE, LootingBagLines.ALL, title = text(LootingBagLines.HOW_MANY))
            store(world, player, id, STORE_COUNTS[picked - 1])
        }
    }

    /** Moves up to [count] of [id] from the backpack into the bag, as many as there are and fit. */
    fun store(world: World, player: Player, id: Int, count: Int) {
        if (!canStore(player)) return world.message(player, LootingBagLines.NOT_HERE)
        if (id in BAGS) return world.message(player, LootingBagLines.BAGCEPTION)
        val type = world.objTypes[id] ?: return
        if (!storable(type)) return world.message(player, LootingBagLines.UNTRADEABLE)
        var left = minOf(count.toLong(), player.inventory.count(id)).toInt()
        var stored = 0
        while (left > 0) {
            val slot = player.inventory.contents().firstOrNull { it.second.id == id }?.first ?: break
            val added = player.lootingBag.add(type, minOf(left, player.inventory[slot]!!.count))
            if (added <= 0) break
            player.inventory.remove(slot, added)
            left -= added
            stored += added
        }
        if (stored == 0 && count > 0) world.message(player, LootingBagLines.FULL)
        if (isOpen(player)) prices(world, player)
    }

    private suspend fun ScriptContext.settings(world: World) {
        world.dialogues.start(this) {
            val picked = choice(LootingBagLines.ASK, LootingBagLines.ONE, LootingBagLines.FIVE, LootingBagLines.ALL, title = text(LootingBagLines.SETTINGS))
            player.vars[world.customVars.lootingBagStoreVarp] = picked - 1
        }
    }

    private suspend fun ScriptContext.destroy(world: World, slot: Int, bag: Int) {
        val empty = player.lootingBag.isEmpty()
        world.dialogues.start(this) {
            val warning = text(if (empty) LootingBagLines.DESTROY_EMPTY else LootingBagLines.DESTROY_FULL)
            if (choice(LootingBagLines.DESTROY_YES, LootingBagLines.DESTROY_NO, title = warning) != 1) return@start
            if (player.inventory[slot]?.id != bag) return@start
            player.inventory[slot] = null
            val held = empty(world, player, keepFoodAndPotions = false)
            if (Wilderness.inside(player.x, player.z)) {
                for (obj in held) {
                    val type = world.objTypes[obj.id] ?: continue
                    // Still theirs as it lies, so a pickup by another saves them first (Codex review on #1105).
                    world.groundObjs.addPublic(type, obj.count, player.x, player.z, player.level, osrsps.game.GroundObjs.DROP_DESPAWN_TICKS, droppedBy = player.saveKey)
                }
            }
        }
    }

    /**
     * Empties [player]'s bag, returning what it held: but food and potions, which are gone, unless [keepFoodAndPotions]
     * (a PvM death's grave keeps them).
     */
    fun empty(world: World, player: Player, keepFoodAndPotions: Boolean): List<InvObj> {
        val held = player.lootingBag.contents().map { it.second }
        player.lootingBag.clear()
        return if (keepFoodAndPotions) held else held.filterNot { it.id in world.foods.all || it.id in world.potions.all }
    }
}
