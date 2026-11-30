package osrsps.game.skill.construction

import io.github.oshai.kotlinlogging.KotlinLogging
import osrsps.game.Player
import osrsps.game.Skill
import osrsps.game.World
import osrsps.game.content.Ned
import osrsps.game.content.arriveDelay
import osrsps.game.content.message
import osrsps.game.dialogue.Lines
import osrsps.game.script.ScriptContext
import osrsps.game.skill.magic.JewelleryDestination
import osrsps.game.skill.magic.Landing
import osrsps.game.skill.magic.TeleportJewellery
import osrsps.game.skill.magic.TeleportSpell
import osrsps.game.zone.ZoneLoc

/** The portal nexus room's words (keys only; the words are in data/dialogue.txt). */
object PortalNexusLines : Lines("construction_portal_nexus", "Portal nexus") {
    val AMULET_ONE = line("amulet_one", "building a mounted amulet the house already has on its other amulet space (the Portal nexus page: only one of each; no source for the words)")
    val AMULET_OWNER_ONLY = line("amulet_owner_only", "Configuration on a mounted amulet, or an ancient tablet used on one, by anyone but the house's owner (no source)")
    val CONFIGURE_TITLE = line("configure_title", "the title of a mounted amulet's Configuration menu, the place its first option goes to; words guessed (live has its own interface)")
    val CONFIGURE_NONE = line("configure_none", "Configuration's option for no place on the first option (no source)")
    val CONFIGURED = line("configured", "Configuration on a mounted amulet: its first option now goes to the place picked (no source)", "place")
    val ROOM_AMULET = line("room_amulet", "Remove on a portal nexus room with an amulet still mounted in it (ours: remove the amulet first; no source)")
    val HONOUR_LOCKED = line("honour_locked", "Xeric's Honour picked on a mounted talisman before an ancient tablet was used on the player's own (the Mounted xeric's talisman page; no source for the words)")
    val HONOUR_UNLOCKED = line("honour_unlocked", "an ancient tablet used on the owner's mounted talisman: Xeric's Honour is open (no source)")
    val NEXUS_OWNER_ONLY = line("nexus_owner_only", "Configuration on a portal nexus by anyone but the house's owner (no source)")
    val NEXUS_EMPTY = line("nexus_empty", "Teleport or Teleport Menu on a portal nexus with no teleports added (no source)")
    val NEXUS_MENU_TITLE = line("nexus_menu_title", "the title of a portal nexus's Teleport Menu; words guessed (live has its own interface)")
    val CONFIG_TITLE = line("config_title", "the title of a portal nexus's Configuration menu; words guessed (live has its own interface)")
    val CONFIG_ADD = line("config_add", "Configuration's option to add a teleport (ours; no source)")
    val CONFIG_REMOVE = line("config_remove", "Configuration's option to take a teleport out (ours; no source)")
    val CONFIG_LEFT = line("config_left", "Configuration's option to pick the Teleport option's place (ours; no source)")
    val ADD_TITLE = line("add_title", "the title of the menu of teleports to add; words guessed")
    val REMOVE_TITLE = line("remove_title", "the title of the menu of teleports to take out; words guessed")
    val LEFT_TITLE = line("left_title", "the title of the menu of the Teleport option's place; words guessed")
    val NEXUS_FULL = line("nexus_full", "adding a teleport to a portal nexus with all its slots used (the Portal nexus page: 4, 8 or 41 by tier; no source for the words)", "slots")
    val NEXUS_ALL_ADDED = line("nexus_all_added", "Configuration's add with every teleport there is added already (no source)")
    val NEXUS_LEVEL = line("nexus_level", "adding a teleport without its Magic level, unboosted, {level} (the Portal nexus page; no source for the words)", "level")
    val NEXUS_RUNES = line("nexus_runes", "adding a teleport without 1,000 times its runes in the pack (the Portal nexus page; no source for the words)")
    val NEXUS_ADDED = line("nexus_added", "a teleport added to the portal nexus (no source)", "place")
    val REMOVE_CONFIRM = line("remove_confirm", "the title of the question before a teleport is taken out: the runes are paid again to add it back (the Portal nexus page: a confirmation; no source for the words)", "place")
    val REMOVE_YES = line("remove_yes", "the confirmation's yes (no source)")
    val REMOVE_NO = line("remove_no", "the confirmation's no (no source)")
    val NEXUS_REMOVED = line("nexus_removed", "a teleport taken out of the portal nexus (no source)", "place")
    val LEFT_SET = line("left_set", "the portal nexus's Teleport option now goes to the place picked (no source)", "place")
    val HONOUR_ALREADY = line("honour_already", "an ancient tablet used on a mounted talisman when Xeric's Honour is open already (no source)")
}

/**
 * Construction step CON10m (the portal nexus room), from the Wiki's Portal nexus, Mounted xeric's talisman, Mounted
 * digsite pendant and Xeric's talisman pages (read 2026-11-30). What is built where is [FurnitureBuilds]: the room's rug,
 * curtains, two amulet spaces and its nexus space, whose marble, gilded and crystalline nexuses are each the upgrade of the
 * one before. One portal nexus room a house ([Houses]).
 *
 * - The mounted Xeric's talisman and digsite pendant, one of each a house ([mountedElsewhere]). Teleport menu (anyone in
 *   the house) picks a place: Xeric's Lookout, Glade, Inferno, Heart and Honour, or the Digsite, Fossil Island and
 *   Lithkren, with no charges. Configuration (the owner) picks the place the first option goes to, which the loc then
 *   shows as its first option ([shown]: `poh_amulet_xeric_lookout` to `_honour`, `poh_amulet_dig_digsite` to `_lithkren`;
 *   the bare `poh_amulet_xeric` and `poh_amulet_digsite` have none). The places' names are the locs' own first options.
 * - Xeric's Honour needs an ancient tablet used on the player's own mounted talisman first (the Mounted xeric's talisman
 *   page), kept in their house save ([HouseState.xericHonour]).
 * - Removed, the talisman comes back inert and the pendant with one charge (the pages: the fangs and medallion don't).
 *
 * The places' tiles are the Wiki's ([XERIC_PLACES], landing on a free tile within one of each, so a blocked one can't
 * leave a player stuck: exploit review R76A-2; the pendant's are the digsite pendant's own). GUESSED: the owner alone
 * configures; the chat menus (live has its own interface); the teleport is the jewellery's own (its animation, no
 * message), and works to Wilderness level 30 as the talisman does; the returned talisman is the inert one; a removed
 * amulet forgets its first option; the messages (no source).
 *
 * Step CON10n: the nexus's own teleports (the Portal nexus page). Configuration (the owner, building mode or not) adds a
 * teleport to a free slot, 4, 8 or 41 by the nexus's tier ([NEXUSES]), for the spell's Magic level, boosts not counting,
 * and 1,000 times its runes from the pack (noted bananas count; no staves, combination runes or pouch), with no XP;
 * takes one out after a question, with nothing refunded; or picks the place Teleport goes to. Teleport and Teleport Menu
 * work for anyone in the house, landing as the spell does ([PortalChamber.landing]). The teleports are kept with the
 * house ([HouseState.nexusTeleports], in slot order) through an upgrade, and forgotten when the nexus or its room is
 * removed. Only this server's standard teleports are offered (the portal chamber's ten): the other spellbooks' places
 * wait on those books. GUESSED: the chat menus in place of live's two interfaces (no drag and drop: slots are in the
 * order added), Teleport going to the first slot until a place is picked, the messages. Left out: Scry mode, the
 * keyboard keys, the diaries' second places (Grand Exchange aside, as the portal chamber has it).
 */
class PortalNexus(private val world: World, private val houses: Houses) {
    fun register() {
        for (loc in XERIC_SHOWN + DIGSITE_SHOWN) {
            world.handlers.onLoc(loc, TELEPORT_MENU) { op -> arriveDelay(); teleportMenu(this, op.loc ?: return@onLoc) }
            world.handlers.onLoc(loc, CONFIGURE) { op -> arriveDelay(); configure(this, op.loc ?: return@onLoc) }
        }
        for (loc in XERIC_SHOWN.drop(1) + DIGSITE_SHOWN.drop(1)) {
            world.handlers.onLoc(loc, FIRST) { op -> arriveDelay(); first(this, op.loc ?: return@onLoc) }
        }
        for (nexus in NEXUSES.keys) {
            world.handlers.onLoc(nexus, NEXUS_TELEPORT) { op -> arriveDelay(); nexusTeleport(this, op.loc ?: return@onLoc) }
            world.handlers.onLoc(nexus, NEXUS_MENU) { op -> arriveDelay(); nexusMenu(this, op.loc ?: return@onLoc) }
            world.handlers.onLoc(nexus, NEXUS_CONFIGURE) { op -> arriveDelay(); nexusConfigure(this, op.loc ?: return@onLoc) }
        }
        for (loc in XERIC_SHOWN) world.handlers.onObjOnLoc(loc, ANCIENT_TABLET) { op -> arriveDelay(); tablet(player, op.loc ?: return@onObjOnLoc, op.sub) }
    }

    /** The places of mounted amulet [built] (its bare loc), as a jewellery's for its teleport. */
    private fun jewellery(built: Int): TeleportJewellery? = when (built) {
        XERIC -> xerics
        DIGSITE -> world.jewelleryTeleports.data.jewellery.firstOrNull { it.key == DIGSITE_KEY }?.let { pendant ->
            TeleportJewellery(MOUNTED_DIGSITE_KEY, pendant.kind, pendant.wilderness, emptyList(), -1, true, pendant.destinations)
        }
        else -> null
    }

    /** The talisman's places, each named as its configured loc's first option. */
    private val xerics: TeleportJewellery by lazy {
        val destinations = XERIC_PLACES.mapIndexed { i, (x, z) ->
            JewelleryDestination(placeName(XERIC_SHOWN[i + 1]), Landing(0, listOf(intArrayOf(x - 1, z - 1, x + 1, z + 1))))
        }
        TeleportJewellery(MOUNTED_XERIC_KEY, "amulet", XERIC_WILDERNESS, emptyList(), -1, true, destinations)
    }

    /** The first option of configured amulet loc [loc], the place's name. */
    private fun placeName(loc: Int): String = world.locs.types[loc]?.ops?.getOrNull(0) ?: "?"

    /** Teleport menu on a mounted amulet [loc]: its places, then the teleport. */
    private suspend fun teleportMenu(context: ScriptContext, loc: ZoneLoc) {
        if (!stands(loc)) return
        val built = built(loc.id)
        val jewellery = jewellery(built) ?: return
        val pick = with(world.jewelleryTeleports) { context.pick(jewellery.destinations) } ?: return
        teleport(context, loc, built, jewellery.destinations.indexOf(pick))
    }

    /** The first option on a configured amulet [loc]: its place. */
    private suspend fun first(context: ScriptContext, loc: ZoneLoc) {
        if (!stands(loc)) return
        val built = built(loc.id)
        val index = shownList(built).indexOf(loc.id) - 1
        if (index >= 0) teleport(context, loc, built, index)
    }

    /** Teleports [context]'s player from mounted amulet [loc] (built as [built]) to its place [index]. */
    private suspend fun teleport(context: ScriptContext, loc: ZoneLoc, built: Int, index: Int) {
        val player = context.player
        // The menu waited: the amulet must still be there.
        if (!stands(loc) || built(loc.id) != built) return
        val jewellery = jewellery(built) ?: return
        val destination = jewellery.destinations.getOrNull(index) ?: return
        if (built == XERIC && index == HONOUR && player.house?.xericHonour != true) return world.message(player, PortalNexusLines.HONOUR_LOCKED)
        logger.info { "${player.username} teleported from a mounted amulet to ${destination.name}" }
        world.jewelleryTeleports.fromBox(context, jewellery, destination)
    }

    /** Configuration on a mounted amulet [loc]: the owner picks the place its first option goes to, or none. */
    private suspend fun configure(context: ScriptContext, loc: ZoneLoc) {
        val player = context.player
        if (!stands(loc)) return
        val house = houses.houseAt(loc.x, loc.z) ?: return
        if (house.owner != player.saveKey) return world.message(player, PortalNexusLines.AMULET_OWNER_ONLY)
        val built = built(loc.id)
        val jewellery = jewellery(built) ?: return
        val text = world.textFor(player)
        val names = jewellery.destinations.map { it.name } + text[PortalNexusLines.CONFIGURE_NONE]
        val pick = with(world.jewelleryTeleports) { context.pickIndex(names, text[PortalNexusLines.CONFIGURE_TITLE], nowhere = false) } ?: return
        val state = player.house ?: return
        if (!stands(loc) || built(loc.id) != built || houses.houseAt(loc.x, loc.z) !== house) return
        val left = if (pick < jewellery.destinations.size) pick + 1 else 0
        if (built == XERIC) state.xericLeft = left else state.digsiteLeft = left
        redrawAll(house, state, built)
        world.message(player, PortalNexusLines.CONFIGURED, "place" to names[pick])
    }

    /** An ancient tablet used on a mounted talisman [loc]: the owner's opens Xeric's Honour for them. */
    private fun tablet(player: Player, loc: ZoneLoc, slot: Int) {
        if (!stands(loc)) return
        val house = houses.houseAt(loc.x, loc.z) ?: return
        if (house.owner != player.saveKey) return world.message(player, PortalNexusLines.AMULET_OWNER_ONLY)
        val state = player.house ?: return
        if (state.xericHonour) return world.message(player, PortalNexusLines.HONOUR_ALREADY)
        if (player.inventory[slot]?.id != ANCIENT_TABLET || player.inventory.remove(slot, 1) != 1) return
        state.xericHonour = true
        world.message(player, PortalNexusLines.HONOUR_UNLOCKED)
        logger.info { "${player.username} opened Xeric's Honour on their mounted talisman" }
    }

    /** The owner's save of the house where nexus [loc] stands, and the teleports that nexus holds. */
    private fun nexusOf(loc: ZoneLoc): Pair<HouseState, List<TeleportSpell>>? {
        val house = houses.houseAt(loc.x, loc.z) ?: return null
        val state = world.playerBySaveKey(house.owner)?.house ?: return null
        return state to state.nexusTeleports.mapNotNull { obj -> world.teleports.data.spells.firstOrNull { it.obj == obj } }
    }

    /** Teleport on a portal nexus [loc]: to the place its owner picked, or the first one added (anyone in the house). */
    private suspend fun nexusTeleport(context: ScriptContext, loc: ZoneLoc) {
        if (!stands(loc)) return
        val (state, spells) = nexusOf(loc) ?: return
        if (spells.isEmpty()) return world.message(context.player, PortalNexusLines.NEXUS_EMPTY)
        nexusGo(context, loc, spells.firstOrNull { it.obj == state.nexusLeft } ?: spells.first())
    }

    /** Teleport Menu on a portal nexus [loc]: its places, in slot order, then the teleport (anyone in the house). */
    private suspend fun nexusMenu(context: ScriptContext, loc: ZoneLoc) {
        if (!stands(loc)) return
        val (_, spells) = nexusOf(loc) ?: return
        if (spells.isEmpty()) return world.message(context.player, PortalNexusLines.NEXUS_EMPTY)
        val title = world.textFor(context.player)[PortalNexusLines.NEXUS_MENU_TITLE]
        val pick = with(world.jewelleryTeleports) { context.pickIndex(spells.map { it.name }, title, nowhere = false) } ?: return
        nexusGo(context, loc, spells[pick])
    }

    /** Teleports [context]'s player from nexus [loc] to [spell]'s place, if the nexus still stands and still holds it. */
    private suspend fun nexusGo(context: ScriptContext, loc: ZoneLoc, spell: TeleportSpell) {
        val player = context.player
        if (!stands(loc) || nexusOf(loc)?.first?.nexusTeleports?.contains(spell.obj) != true) return
        if (!world.teleports.allowedHere(player)) return
        logger.info { "${player.username} teleported from a portal nexus to ${spell.name}" }
        world.teleports.start(context)
        world.teleports.land(context, PortalChamber.landing(player, spell))
    }

    /** Configuration on a portal nexus [loc]: the owner adds a teleport, takes one out, or picks the Teleport option's place. */
    private suspend fun nexusConfigure(context: ScriptContext, loc: ZoneLoc) {
        val player = context.player
        if (!stands(loc)) return
        val house = houses.houseAt(loc.x, loc.z) ?: return
        if (house.owner != player.saveKey) return world.message(player, PortalNexusLines.NEXUS_OWNER_ONLY)
        var pick = 0
        world.dialogues.start(context) {
            pick = choice(PortalNexusLines.CONFIG_ADD, PortalNexusLines.CONFIG_REMOVE, PortalNexusLines.CONFIG_LEFT, title = text(PortalNexusLines.CONFIG_TITLE))
        }
        world.interfaces.closeChatModal(player)
        when (pick) {
            1 -> addTeleport(context, loc, house)
            2 -> removeTeleport(context, loc, house)
            3 -> pickLeft(context, loc, house)
        }
    }

    /** Whether nexus [loc] still stands in [house], [player]'s own, with [player] in it. */
    private fun stillOwn(loc: ZoneLoc, house: Houses.Open, player: Player): Boolean =
        stands(loc) && houses.houseAt(loc.x, loc.z) === house && house.owner == player.saveKey && houses.stillHere(house, player)

    /** Adds a teleport to nexus [loc]: a free slot, the Magic level unboosted, and 1,000 times the runes from the pack. */
    private suspend fun addTeleport(context: ScriptContext, loc: ZoneLoc, house: Houses.Open) {
        val player = context.player
        val state = player.house ?: return
        val slots = NEXUSES[loc.id] ?: return
        if (state.nexusTeleports.size >= slots) return world.message(player, PortalNexusLines.NEXUS_FULL, "slots" to slots)
        val choices = world.teleports.data.spells.filter { it.obj in PortalDestinations.LOCS && it.obj !in state.nexusTeleports }.sortedBy { it.level }
        if (choices.isEmpty()) return world.message(player, PortalNexusLines.NEXUS_ALL_ADDED)
        val title = world.textFor(player)[PortalNexusLines.ADD_TITLE]
        val pick = with(world.jewelleryTeleports) { context.pickIndex(choices.map { it.name }, title, nowhere = false) } ?: return
        val spell = choices[pick]
        // The menus waited: the nexus, its slots and the house must all still be as they were.
        if (!stillOwn(loc, house, player) || player.house !== state || spell.obj in state.nexusTeleports) return
        val now = NEXUSES[world.locs.at(loc.x, loc.z, loc.level).firstOrNull { it.id in NEXUSES }?.id ?: return] ?: return
        if (state.nexusTeleports.size >= now) return world.message(player, PortalNexusLines.NEXUS_FULL, "slots" to now)
        // Temporary boosts don't count (the Portal nexus page).
        if (player.skills.baseLevel(Skill.MAGIC) < spell.level) return world.message(player, PortalNexusLines.NEXUS_LEVEL, "level" to spell.level)
        // Runes from the pack only, no staves, combination runes or pouch; noted bananas count (the page).
        val costs = (spell.runes + listOfNotNull(spell.extra)).map { cost -> forms(cost.rune) to cost.count.toLong() * RUNE_TIMES }
        if (costs.any { (ids, count) -> ids.sumOf { player.inventory.count(it) } < count }) return world.message(player, PortalNexusLines.NEXUS_RUNES)
        for ((ids, count) in costs) {
            var left = count
            for (id in ids) {
                val take = minOf(left, player.inventory.count(id))
                if (take > 0) Ned.take(player.inventory, id, take.toInt())
                left -= take
            }
        }
        state.nexusTeleports += spell.obj
        world.message(player, PortalNexusLines.NEXUS_ADDED, "place" to spell.name)
        logger.info { "${player.username} added ${spell.name} to their portal nexus" }
    }

    /** Takes a teleport out of nexus [loc], after a question: its runes are paid again to add it back. */
    private suspend fun removeTeleport(context: ScriptContext, loc: ZoneLoc, house: Houses.Open) {
        val player = context.player
        val state = player.house ?: return
        val spells = state.nexusTeleports.mapNotNull { obj -> world.teleports.data.spells.firstOrNull { it.obj == obj } }
        if (spells.isEmpty()) return world.message(player, PortalNexusLines.NEXUS_EMPTY)
        val title = world.textFor(player)[PortalNexusLines.REMOVE_TITLE]
        val pick = with(world.jewelleryTeleports) { context.pickIndex(spells.map { it.name }, title, nowhere = false) } ?: return
        val spell = spells[pick]
        var sure = 0
        world.dialogues.start(context) {
            sure = choice(PortalNexusLines.REMOVE_YES, PortalNexusLines.REMOVE_NO, title = text(PortalNexusLines.REMOVE_CONFIRM, "place" to spell.name))
        }
        world.interfaces.closeChatModal(player)
        if (sure != 1 || !stillOwn(loc, house, player) || player.house !== state || !state.nexusTeleports.remove(spell.obj)) return
        if (state.nexusLeft == spell.obj) state.nexusLeft = 0
        world.message(player, PortalNexusLines.NEXUS_REMOVED, "place" to spell.name)
        logger.info { "${player.username} took ${spell.name} out of their portal nexus" }
    }

    /** Picks the place nexus [loc]'s Teleport option goes to. */
    private suspend fun pickLeft(context: ScriptContext, loc: ZoneLoc, house: Houses.Open) {
        val player = context.player
        val state = player.house ?: return
        val spells = state.nexusTeleports.mapNotNull { obj -> world.teleports.data.spells.firstOrNull { it.obj == obj } }
        if (spells.isEmpty()) return world.message(player, PortalNexusLines.NEXUS_EMPTY)
        val title = world.textFor(player)[PortalNexusLines.LEFT_TITLE]
        val pick = with(world.jewelleryTeleports) { context.pickIndex(spells.map { it.name }, title, nowhere = false) } ?: return
        val spell = spells[pick]
        if (!stillOwn(loc, house, player) || player.house !== state || spell.obj !in state.nexusTeleports) return
        state.nexusLeft = spell.obj
        world.message(player, PortalNexusLines.LEFT_SET, "place" to spell.name)
    }

    /** [item] and, when it has one, its noted form, unnoted first. */
    private fun forms(item: Int): List<Int> = listOfNotNull(item, world.objTypes[item]?.certlink?.takeIf { it >= 0 })

    /**
     * What [player] gets back for removing [built] from their house [state]: the talisman inert, the pendant at one charge.
     * A removed nexus forgets its teleports (the Portal nexus page: paid again when it is rebuilt).
     */
    fun removed(player: Player, state: HouseState, built: Int?) {
        if (built in NEXUSES) {
            state.nexusTeleports.clear()
            state.nexusLeft = 0
            return
        }
        val back = when (built) {
            XERIC -> XERIC_TALISMAN_INERT.also { state.xericLeft = 0 }
            DIGSITE -> DIGSITE_PENDANT_1.also { state.digsiteLeft = 0 }
            else -> return
        }
        // Nothing back in a scenario: its reset puts the house back with the amulet mounted, so one given here would be a
        // second copy (exploit review R76A-1).
        if (player.scenario != null) return
        world.objTypes[back]?.let { world.groundObjs.give(player, it, 1) }
    }

    /** Whether [room] has an amulet mounted: such a room stays until it is taken down (exploit review R76A-3). */
    fun holdsAmulet(room: HouseRoom): Boolean = room.built.values.any { it == XERIC || it == DIGSITE }

    /** [room], a portal nexus room, gone from [state] with all in it: its teleports and amulets' first options are forgotten, nothing comes back. */
    fun roomRemoved(state: HouseState, room: HouseRoom) {
        if (room.type != RoomType.PORTAL_NEXUS) return
        if (room.built.values.any { it in NEXUSES }) {
            state.nexusTeleports.clear()
            state.nexusLeft = 0
        }
        if (XERIC in room.built.values) state.xericLeft = 0
        if (DIGSITE in room.built.values) state.digsiteLeft = 0
    }

    /** Draws again every [built] amulet in [house], whose owner's save is [state]. */
    private fun redrawAll(house: Houses.Open, state: HouseState, built: Int) {
        for (room in state.rooms) {
            for ((hotspot, piece) in room.built.entries.toList()) if (piece == built) world.furniture.redraw(house, room, hotspot)
        }
    }

    /** Whether [loc] still stands in a house. */
    private fun stands(loc: ZoneLoc): Boolean = houses.houseAt(loc.x, loc.z) != null && world.locs.exists(loc)

    companion object {
        private val logger = KotlinLogging.logger {}

        /** A configured amulet's first option, Teleport menu and Configuration. */
        const val FIRST = 1
        const val TELEPORT_MENU = 2
        const val CONFIGURE = 3

        /** The bare mounted Xeric's talisman and digsite pendant (`poh_amulet_xeric`, `poh_amulet_digsite`), the ones built. */
        const val XERIC = 33419
        const val DIGSITE = 33420

        /** Each amulet's locs: bare, then configured to each place in turn (`poh_amulet_xeric_lookout` to `_honour`, `poh_amulet_dig_digsite` to `_lithkren`). */
        val XERIC_SHOWN = listOf(XERIC, 33411, 33412, 33413, 33414, 33415)
        val DIGSITE_SHOWN = listOf(DIGSITE, 33416, 33417, 33418)

        /** Every mounted amulet loc. */
        val SHOWN_LOCS: Set<Int> = (XERIC_SHOWN + DIGSITE_SHOWN).toSet()

        /** The marble and gilded nexuses (`poh_nexus_portal_1`, `_2`), each with Upgrade. */
        val UPGRADABLE = setOf(33408, 33409)

        /** The marble, gilded and crystalline nexuses, and the teleports each holds (the Portal nexus page). */
        val NEXUSES = mapOf(33408 to 4, 33409 to 8, 33410 to 41)

        /** A nexus's Teleport, Teleport Menu and Configuration. */
        const val NEXUS_TELEPORT = 1
        const val NEXUS_MENU = 2
        const val NEXUS_CONFIGURE = 3

        /** Adding a teleport takes 1,000 times its runes (the Portal nexus page). */
        const val RUNE_TIMES = 1_000

        /**
         * Xeric's Lookout, Glade, Inferno, Heart and Honour: the Xeric's talisman page's tiles (x, z), in the talisman's
         * order. Honour ([HONOUR]) needs an ancient tablet first.
         */
        val XERIC_PLACES = listOf(1579 to 3530, 1752 to 3566, 1504 to 3815, 1644 to 3673, 1254 to 3560)
        const val HONOUR = 4

        /** The talisman's deepest Wilderness level (the Xeric's talisman page: up to level 30). */
        const val XERIC_WILDERNESS = 30

        /** `raids_spellunlock_tablet`, the ancient tablet. */
        const val ANCIENT_TABLET = 21046

        /** What a removed amulet gives back: `xeric_talisman_empty` and `necklace_of_digsite_1`. */
        const val XERIC_TALISMAN_INERT = 13392
        const val DIGSITE_PENDANT_1 = 11190

        private const val DIGSITE_KEY = "digsite"
        private const val MOUNTED_DIGSITE_KEY = "mounted_digsite"
        private const val MOUNTED_XERIC_KEY = "mounted_xeric"

        private fun shownList(built: Int): List<Int> = if (built == XERIC) XERIC_SHOWN else DIGSITE_SHOWN

        /** What built [loc] shows in a house whose save is [state]: a mounted amulet with its first option's place; else [loc]. */
        fun shown(state: HouseState?, loc: Int): Int = when (loc) {
            XERIC -> XERIC_SHOWN.getOrNull(state?.xericLeft ?: 0) ?: loc
            DIGSITE -> DIGSITE_SHOWN.getOrNull(state?.digsiteLeft ?: 0) ?: loc
            else -> loc
        }

        /** The built loc behind a shown [loc]: an amulet's bare loc for any of its configured ones, else [loc]. */
        fun built(loc: Int): Int = when (loc) {
            in XERIC_SHOWN -> XERIC
            in DIGSITE_SHOWN -> DIGSITE
            else -> loc
        }

        /** Whether the house [state] has amulet [loc] built on a place other than [hotspot] of [room] (one of each a house). */
        fun mountedElsewhere(state: HouseState, loc: Int, room: HouseRoom, hotspot: Int): Boolean {
            if (loc != XERIC && loc != DIGSITE) return false
            return state.rooms.any { other -> other.built.any { (spot, piece) -> piece == loc && !(other === room && spot == hotspot) } }
        }
    }
}
