package osrsps.game.skill.construction

import io.github.oshai.kotlinlogging.KotlinLogging
import osrsps.game.Player
import osrsps.game.World
import osrsps.game.content.arriveDelay
import osrsps.game.content.message
import osrsps.game.dialogue.Lines
import osrsps.game.script.ScriptContext
import osrsps.game.skill.magic.JewelleryDestination
import osrsps.game.skill.magic.Landing
import osrsps.game.skill.magic.TeleportJewellery
import osrsps.game.zone.ZoneLoc

/** The portal nexus room's words (keys only; the words are in data/dialogue.txt). */
object PortalNexusLines : Lines("construction_portal_nexus", "Portal nexus") {
    val AMULET_ONE = line("amulet_one", "building a mounted amulet the house already has on its other amulet space (the Portal nexus page: only one of each; no source for the words)")
    val AMULET_OWNER_ONLY = line("amulet_owner_only", "Configuration on a mounted amulet, or an ancient tablet used on one, by anyone but the house's owner (no source)")
    val CONFIGURE_TITLE = line("configure_title", "the title of a mounted amulet's Configuration menu, the place its first option goes to; words guessed (live has its own interface)")
    val CONFIGURE_NONE = line("configure_none", "Configuration's option for no place on the first option (no source)")
    val CONFIGURED = line("configured", "Configuration on a mounted amulet: its first option now goes to the place picked (no source)", "place")
    val HONOUR_LOCKED = line("honour_locked", "Xeric's Honour picked on a mounted talisman before an ancient tablet was used on the player's own (the Mounted xeric's talisman page; no source for the words)")
    val HONOUR_UNLOCKED = line("honour_unlocked", "an ancient tablet used on the owner's mounted talisman: Xeric's Honour is open (no source)")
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
 * The places' tiles are the Wiki's ([XERIC_PLACES]; the pendant's are the digsite pendant's own). GUESSED: the owner alone
 * configures; the chat menus (live has its own interface); the teleport is the jewellery's own (its animation, no
 * message), and works to Wilderness level 30 as the talisman does; the returned talisman is the inert one; a removed
 * amulet forgets its first option; the messages (no source). Left out: the nexus's own teleports (next step).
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
            JewelleryDestination(placeName(XERIC_SHOWN[i + 1]), Landing(0, listOf(intArrayOf(x, z, x, z))))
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

    /** What [player] gets back for removing [built] from their house [state]: the talisman inert, the pendant at one charge. */
    fun removed(player: Player, state: HouseState, built: Int?) {
        val back = when (built) {
            XERIC -> XERIC_TALISMAN_INERT.also { state.xericLeft = 0 }
            DIGSITE -> DIGSITE_PENDANT_1.also { state.digsiteLeft = 0 }
            else -> return
        }
        world.objTypes[back]?.let { world.groundObjs.give(player, it, 1) }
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
