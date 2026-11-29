package osrsps.game.skill

import java.util.WeakHashMap
import osrsps.game.FrameSlot
import osrsps.game.GameLines
import osrsps.game.Inventory
import osrsps.game.Player
import osrsps.game.Skill
import osrsps.game.World
import osrsps.game.content.VarrockArmour
import osrsps.game.dialogue.Lines
import osrsps.game.script.Op
import osrsps.game.script.OpTarget
import osrsps.game.script.ScriptContext
import osrsps.game.zone.ZoneLoc

/** Smithing's words, in the dialogue file. */
object SmithingLines : Lines("smithing", "Smithing") {
    val SMELT_TITLE = line("smelt_title", "the furnace's Make-X box title over the bars")
    val SMELT_LEVEL = line("smelt_level", "the message when a bar needs a higher level to smelt", "level", "bar")
    val SMELT_NO_ORE = line("smelt_no_ore", "the message when the player hasn't the ore for a bar", "bar")
    val SMELTED = line("smelted", "the message on taking a bar from the furnace", "bar")
    val IMPURE = line("impure", "the message when iron ore fails to become a bar")
    val NO_HAMMER = line("no_hammer", "the message at an anvil with no hammer")
    val NO_BARS = line("no_bars", "the message on Smith at an anvil with no bars")
    val BRONZE_ONLY = line("bronze_only", "the message on using another bar than bronze on Lumbridge's rusted anvil")
    val ANVIL_LEVEL = line("anvil_level", "the message when an anvil item needs a higher level", "level", "item")
    val ANVIL_BARS = line("anvil_bars", "the message when an anvil item needs more bars than held", "bars", "bar", "item")
    val SMITHED = line("smithed", "the message on hammering out an item", "bar", "item")
    val CANNONBALLS = line("cannonballs", "the message on taking cannonballs from the ammo mould", "amount", "item")
    val CANNONBALL_LEVEL = line("cannonball_level", "the message when a bar needs a higher level to make cannonballs", "level", "item")
}

/**
 * A bar: smelted at [level] from [ores] (obj id to how many) for [smeltXpTenths], and worth [smithXpTenths] a bar on the
 * anvil. [anvilType] is varbit smithing_bar_type's value for it (0 for the bars the anvil doesn't take); [key] names
 * the metal in messages, as mining's ore keys do.
 */
class Bar(
    val obj: Int,
    val key: String,
    val level: Int,
    val smeltXpTenths: Int,
    val ores: List<Pair<Int, Int>>,
    val smithXpTenths: Int,
    val anvilType: Int,
)

/**
 * Smelting at a furnace (the chatbox's Make-X box over the bars, as cooking's) and smithing at an anvil (interface
 * smithing, 312, which the client lays out itself from varbit smithing_bar_type and its own enums).
 */
class Smithing(private val world: World) {
    private class Job(val bar: Bar, val item: AnvilItem?, var left: Int, val loc: ZoneLoc) {
        /** Whether the first bar or item's animation was played. */
        var animated = false
    }

    /**
     * Furnaces that charge for each use, by loc type: [FurnaceFee.pay] takes the fee for each bar, cannonball batch,
     * jewellery or molten glass made, [FurnaceFee.refuse] tells the player they can't pay (Shilo Village's,
     * [osrsps.game.content.ShiloFurnace]; the Wiki's Shilo Village page says "each use", R70A-1).
     */
    val fees = HashMap<Int, FurnaceFee>()

    interface FurnaceFee {
        fun canPay(player: Player): Boolean
        fun pay(player: Player): Boolean
        suspend fun refuse(context: ScriptContext)
    }

    /** What each player is smelting or smithing. */
    private val jobs = WeakHashMap<Player, Job>()

    /** The anvil and bar each player has the anvil interface open for. */
    private val anvils = WeakHashMap<Player, Pair<ZoneLoc, Bar>>()

    fun register() {
        for (furnace in FURNACES) {
            val option = optionOf(furnace, "Smelt")
            world.handlers.onLoc(furnace, option) { op ->
                if (op.repeat) work(op) else chooseBar(op.loc ?: return@onLoc, option)
            }
            for (ore in BARS.flatMap { bar -> bar.ores.map { it.first } }.toSet()) {
                world.handlers.onObjOnLoc(furnace, ore) { op -> chooseBar(op.loc ?: return@onObjOnLoc, option) }
            }
        }
        for (anvil in ANVILS) {
            val option = optionOf(anvil, "Smith")
            world.handlers.onLoc(anvil, option) { op ->
                if (op.repeat) work(op) else openAnvil(op.loc ?: return@onLoc, null)
            }
            for (bar in BARS.filter { it.anvilType > 0 }) {
                world.handlers.onObjOnLoc(anvil, bar.obj) { op -> openAnvil(op.loc ?: return@onObjOnLoc, bar) }
            }
        }
        Cannonballs.register(world)
        for ((component, quantity) in QUANTITY_BUTTONS) {
            world.handlers.onButton(INTERFACE, component) { setQuantity(quantity) }
        }
        for (component in AnvilItems.BY_BAR.values.flatten().map { it.component }.toSet()) {
            world.handlers.onButton(INTERFACE, component) { op -> smith(op.componentId) }
        }
        // The anvil's scripts set %smithing_listening (varc 989), which keypress_permit then uses to hold the keyboard for
        // any main window after it; smithing_close is what clears it, so it runs whenever the anvil closes (inferred, as
        // for the clan hall's piano: the runner's Enter stalls with varc 989 at 1 came in scripts after smithing-lumbridge
        // and diary-varrock-elite, nightly 26-27 Nov). A client whose own close already ran it loses nothing.
        world.interfaces.onClose(INTERFACE) { world.interfaces.runClientScript(it, SCRIPT_SMITHING_CLOSE, emptyList()) }
    }

    /** The loc's option called [name], 1 to 5; 1 when the cache doesn't say (tests). */
    private fun optionOf(locId: Int, name: String): Int {
        OPTIONS[locId]?.let { return it }
        val ops = world.locs.types[locId]?.ops ?: return 1
        val index = ops.indexOfFirst { it == name }
        return if (index >= 0) index + 1 else 1
    }

    // Smelting.

    /** Smelt, or ore used on a furnace: the bar and how many, from the Make-X box. */
    private suspend fun ScriptContext.chooseBar(loc: ZoneLoc, option: Int) {
        val fee = fees[loc.id]
        if (fee != null && !fee.canPay(player)) return fee.refuse(this)
        var picked = 0 to 1
        // Guessed: every free-to-play bar shows, whatever the player holds, and the box suggests All.
        world.dialogues.start(this) { picked = makeX(SmithingLines.SMELT_TITLE, BARS.map { it.obj }, MAX_QUANTITY) }
        val bar = BARS[picked.first]
        val text = world.textFor(player)
        if (player.skills.currentLevel(Skill.SMITHING) < bar.level) {
            player.message(text[SmithingLines.SMELT_LEVEL, "level" to bar.level, "bar" to bar.key])
            return
        }
        if (!hasOres(player, bar)) {
            player.message(text[SmithingLines.SMELT_NO_ORE, "bar" to bar.key])
            return
        }
        if (!world.locs.exists(loc)) return
        world.interfaces.closeChatModal(player)
        val job = Job(bar, null, picked.second, loc)
        jobs[player] = job
        // The Wiki's Bronze bar: "Make-X is 4, then 5. A single bar is 6." The 5-tick clock gives 4 then 5.
        if (picked.second == 1) {
            player.actionDelay = tick + SINGLE_BAR_TICKS
            player.anim(FURNACE_ANIM)
            job.animated = true
        }
        // As cooking's: the first tick runs with the interactions, so a due bar can't be taken twice on one tick.
        world.repeatOp(player, Op(OpTarget.LOC, loc.id, option, loc = loc, repeat = true))
    }

    private fun hasOres(player: Player, bar: Bar): Boolean = bar.ores.all { (ore, count) -> player.inventory.count(ore) >= count }

    private fun ScriptContext.smeltOne(bar: Bar, furnace: ZoneLoc) {
        val type = world.objTypes[bar.obj] ?: error("No obj type ${bar.obj} for a bar")
        if (!smeltFrom(bar, type)) return
        player.message(world.textFor(player)[SmithingLines.SMELTED, "bar" to bar.key])
        // Varrock armour's second bar at the Edgeville furnace, from the ores for it ([VarrockArmour]): smelted as the
        // first, so a second iron bar spends a ring of forging use, or may be impure without one (guessed).
        if (hasOres(player, bar) && VarrockArmour.doubleBar(player, world.random, bar.level, furnace.x, furnace.z)) {
            smeltFrom(bar, type)
        }
    }

    /** Takes [bar]'s ores and gives the bar with its XP; false when iron came out impure, the ore lost. */
    private fun ScriptContext.smeltFrom(bar: Bar, type: osrsps.game.ObjType): Boolean {
        for ((ore, count) in bar.ores) removeObj(player, ore, count)
        // The Wiki's Iron bar: half of all iron ore is too impure at a furnace, whatever the level, but none with a ring of
        // forging worn, which spends a use on each (Ring of forging).
        val forged = bar === IRON && world.jewelleryEffects.use(player, world.jewelleryEffects.forging)
        if (bar === IRON && !forged && !world.random.chance(1, 2)) {
            player.message(world.textFor(player)[SmithingLines.IMPURE])
            return false
        }
        player.inventory.add(type, 1)
        player.skills.addTenths(Skill.SMITHING, bar.smeltXpTenths)
        return true
    }

    // Smithing.

    /** Smith, or a bar used on an anvil: the anvil interface for [used], else for the best bar held. */
    private fun ScriptContext.openAnvil(loc: ZoneLoc, used: Bar?) {
        val text = world.textFor(player)
        // The Wiki's Anvil: the rusted anvil "can only be used to smith bronze items".
        val allowed = if (loc.id == RUSTED_ANVIL) listOf(BRONZE) else BARS.filter { it.anvilType > 0 }
        val bar = used ?: anvilBar(player, allowed)
        if (bar == null || bar !in allowed) {
            // Guessed: the rusted anvil's refusal of other bars has a message of its own.
            val heldOther = BARS.any { it.anvilType > 0 && player.inventory.count(it.obj) > 0 }
            player.message(text[if (bar != null || heldOther) SmithingLines.BRONZE_ONLY else SmithingLines.NO_BARS])
            return
        }
        if (player.inventory.count(HAMMER) < 1) {
            player.message(text[SmithingLines.NO_HAMMER])
            return
        }
        world.interfaces.setVarbitNow(player, VARBIT_BAR_TYPE, bar.anvilType)
        world.interfaces.sendVarpNow(player, VARP_QUANTITY)
        world.interfaces.openModal(player, FrameSlot.MAINMODAL, INTERFACE)
        anvils[player] = loc to bar
    }

    /**
     * Guessed: Smith opens the anvil for the best bar held that the player's level smiths something from, else the
     * lowest bar held.
     */
    private fun anvilBar(player: Player, allowed: List<Bar>): Bar? {
        val held = allowed.filter { player.inventory.count(it.obj) > 0 }
        val level = player.skills.currentLevel(Skill.SMITHING)
        return held.lastOrNull { bar -> AnvilItems.BY_BAR.getValue(bar.obj).any { it.level <= level } } ?: held.firstOrNull()
    }

    /** A quantity button on the anvil: the client has already shown it picked; X asks for the number. */
    private suspend fun ScriptContext.setQuantity(quantity: Int) {
        if (player.modals[FrameSlot.MAINMODAL] != INTERFACE || quantity == QUANTITY_SOME) return
        player.vars[VARP_QUANTITY] = if (quantity == QUANTITY_X) countDialog().coerceIn(0, MAX_QUANTITY) else quantity
    }

    /** An item clicked on the anvil. */
    private fun ScriptContext.smith(component: Int) {
        if (player.modals[FrameSlot.MAINMODAL] != INTERFACE) return
        val (loc, bar) = anvils[player] ?: return
        val item = AnvilItems.BY_BAR.getValue(bar.obj).firstOrNull { it.component == component } ?: return
        val text = world.textFor(player)
        val name = itemName(item)
        if (player.skills.currentLevel(Skill.SMITHING) < item.level) {
            player.message(text[SmithingLines.ANVIL_LEVEL, "level" to item.level, "item" to name])
            return
        }
        if (player.inventory.count(bar.obj) < item.bars) {
            player.message(text[SmithingLines.ANVIL_BARS, "bars" to item.bars, "bar" to bar.key, "item" to name])
            return
        }
        if (!fits(player, item)) {
            // Guessed: the words for no room.
            player.message(text[GameLines.NO_SPACE])
            return
        }
        // Guessed: a quantity of 0 (X cancelled) smiths one.
        val quantity = player.vars[VARP_QUANTITY].takeIf { it > 0 } ?: 1
        world.interfaces.closeModals(player)
        anvils.remove(player)
        if (!world.locs.exists(loc)) return
        // The last item made shows highlighted next time, and the space bar makes it again (smithing_item).
        if (player.vars.types.varbit(VARBIT_LAST_BAR) != null) {
            player.vars.setVarbit(VARBIT_LAST_BAR, bar.anvilType)
            player.vars.setVarbit(VARBIT_LAST_ITEM, component - FIRST_ITEM_COMPONENT + 1)
        }
        jobs[player] = Job(bar, item, quantity, loc)
        world.repeatOp(player, Op(OpTarget.LOC, loc.id, optionOf(loc.id, "Smith"), loc = loc, repeat = true))
    }

    private fun itemName(item: AnvilItem): String = world.objTypes[item.obj]?.name?.lowercase() ?: "item"

    private fun ScriptContext.smithOne(bar: Bar, item: AnvilItem) {
        removeObj(player, bar.obj, item.bars)
        player.inventory.add(world.objTypes[item.obj] ?: error("No obj type ${item.obj} on the anvil"), item.count)
        player.skills.addTenths(Skill.SMITHING, bar.smithXpTenths * item.bars)
        world.diaries.made(player, item.obj, item.count)
        player.message(world.textFor(player)[SmithingLines.SMITHED, "bar" to bar.key, "item" to itemName(item)])
    }

    // Both.

    /** One tick of smelting or smithing: the animation as each starts, a bar or item every [CYCLE] ticks, then the re-run. */
    private fun ScriptContext.work(op: Op) {
        val loc = op.loc ?: return
        val job = jobs[player]
        if (job == null || job.loc != loc) return finish()
        // A level-up box opened since the last tick ends it, as for the other skills.
        if (player.modalOpen) return finish()
        if (job.left <= 0 || !canDoOne(job)) return finish()
        val anim = if (job.item == null) FURNACE_ANIM else ANVIL_ANIM
        val step = SkillClock.step(player, tick, CYCLE)
        // The clock is shared, so one still running from the last skill skips STARTED: the first one animates anyway
        // (found 30 Oct 2026, as Draynor found for cooking).
        if (step == ClockStep.STARTED || !job.animated) {
            player.anim(anim)
            job.animated = true
        }
        when (step) {
            ClockStep.STARTED, ClockStep.WAITING -> {}
            ClockStep.DUE -> {
                // Paid as each bar is made (Shilo Village's: 20 coins a smelt, the Wiki's Yohnus).
                if (job.item == null && fees[loc.id]?.pay(player) == false) return finish()
                if (job.item == null) smeltOne(job.bar, job.loc) else smithOne(job.bar, job.item)
                job.left--
                // The next one's animation comes with the clock starting again next tick.
                if (job.left <= 0 || !canDoOne(job)) return finish(stopAnim = false)
            }
        }
        world.repeatOp(player, op)
    }

    private fun ScriptContext.canDoOne(job: Job): Boolean {
        // Guessed: a boost wearing off below the level stops the job without a word.
        val level = player.skills.currentLevel(Skill.SMITHING)
        val item = job.item ?: return level >= job.bar.level && hasOres(player, job.bar)
        return level >= item.level && player.inventory.count(job.bar.obj) >= item.bars && player.inventory.count(HAMMER) > 0 &&
            fits(player, item)
    }

    /**
     * Whether [item]'s output goes into the inventory once its bars are taken. Bars don't stack, so taking them always
     * frees a slot: only a stack that would pass [Inventory.MAX_STACK] stops it.
     */
    private fun fits(player: Player, item: AnvilItem): Boolean {
        val type = world.objTypes[item.obj] ?: return false
        return !type.stackable || player.inventory.count(item.obj) + item.count <= Inventory.MAX_STACK
    }

    private fun ScriptContext.finish(stopAnim: Boolean = true) {
        jobs.remove(player)
        if (stopAnim) player.anim(-1)
    }

    private fun removeObj(player: Player, id: Int, count: Int) {
        var left = count
        for ((slot, obj) in player.inventory.contents()) {
            if (left <= 0) break
            if (obj.id != id) continue
            left -= player.inventory.remove(slot, left)
        }
    }

    companion object {
        /** Every interface and component id above with its gameval name in the rev 242 cache, for [osrsps.cache.GameFrameCheck]. */
        val CACHE_NAMES: Map<Int, Pair<String, Map<Int, String>>>
            get() = mapOf(
                INTERFACE to ("smithing" to mapOf(3 to "make_1", 4 to "make_5", 5 to "make_10", 6 to "make_x", 7 to "make_all", 8 to "make_some")),
            )

        /** Interface smithing, the anvil. */
        const val INTERFACE = 312

        /** smithing_close: sets %smithing_listening (varc 989) back to 0. */
        const val SCRIPT_SMITHING_CLOSE = 6123

        /** Its item buttons start at dagger, 9; enum 1101 numbers them from 1 for varbit smithing_item_lasttype. */
        const val FIRST_ITEM_COMPONENT = 9

        /** The quantity buttons make_1, make_5, make_10, make_x, make_all and make_some (the X amount). */
        const val QUANTITY_X = 0
        const val QUANTITY_SOME = -1
        val QUANTITY_BUTTONS = mapOf(3 to 1, 4 to 5, 5 to 10, 6 to QUANTITY_X, 7 to MAX_QUANTITY, 8 to QUANTITY_SOME)

        /** All, as the client's skillmain buttons have it. */
        const val MAX_QUANTITY = 28

        /** Varbit smithing_bar_type (varp 210 smithbars), varp makexcrafting, varbits smithing_bar_lasttype and smithing_item_lasttype. */
        const val VARBIT_BAR_TYPE = 3216
        const val VARP_QUANTITY = 2224
        const val VARBIT_LAST_BAR = 13894
        const val VARBIT_LAST_ITEM = 13895

        /** The Wiki: 5 ticks an item on the anvil; smelting 4, then 5 (the clock's first roll comes a tick early). */
        const val CYCLE = 5
        const val SINGLE_BAR_TICKS = 6

        /** human_furnace, human_smithing. */
        const val FURNACE_ANIM = 899
        const val ANVIL_ANIM = 898

        const val HAMMER = 2347

        /**
         * Furnaces by gameval name: fai_falador_furnace (Lumbridge's and Al Kharid's, Smelt is op2), furnace and
         * varrock_diary_furnace (Edgeville's), and tzhaar_lava_forge (Mor Ul Rek's lava forges, 11978: the Wiki's Lava
         * forge page calls it a furnace; Smelt is its op2). Anvils: the rusted anvil north of Lumbridge Castle and the plain anvil.
         */
        const val FURNACE = 24009
        val FURNACES = setOf(FURNACE, 2030, 16469, LAVA_FORGE, SHILO_FURNACE)

        /**
         * Shilo Village's furnace (`zqfurnace`, 29662): a multiloc on the Shilo Village quest's var, shown as
         * `zqfurnace_lit` (30158, Smelt op2, Coffer op3) once the quest is done. The map's type has no options of its own.
         */
        const val SHILO_FURNACE = 29662

        /** Smelt's option where the map's type doesn't name it. */
        private val OPTIONS = mapOf(SHILO_FURNACE to 2)
        const val LAVA_FORGE = 11978
        const val RUSTED_ANVIL = 39620
        const val ANVIL = 2097
        val ANVILS = setOf(RUSTED_ANVIL, ANVIL)

        /** Ores by gameval name: copper 436, tin 438, iron 440, silver 442, gold 444, mithril 447, adamantite 449, runite 451, coal 453. */
        val BRONZE = Bar(2349, "bronze", 1, 62, listOf(436 to 1, 438 to 1), 125, 1)
        val IRON = Bar(2351, "iron", 15, 125, listOf(440 to 1), 250, 2)
        val SILVER = Bar(2355, "silver", 20, 137, listOf(442 to 1), 0, 0)
        val STEEL = Bar(2353, "steel", 30, 175, listOf(440 to 1, 453 to 2), 375, 3)
        val GOLD = Bar(2357, "gold", 40, 225, listOf(444 to 1), 0, 0)
        val MITHRIL = Bar(2359, "mithril", 50, 300, listOf(447 to 1, 453 to 4), 500, 4)
        val ADAMANTITE = Bar(2361, "adamantite", 70, 375, listOf(449 to 1, 453 to 6), 625, 5)
        val RUNITE = Bar(2363, "runite", 85, 500, listOf(451 to 1, 453 to 8), 750, 6)

        /** Levels and XP from the Wiki's Smelting and Smithing pages, in the furnace box's order. */
        val BARS = listOf(BRONZE, IRON, SILVER, STEEL, GOLD, MITHRIL, ADAMANTITE, RUNITE)
    }
}
