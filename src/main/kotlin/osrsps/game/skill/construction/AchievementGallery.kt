package osrsps.game.skill.construction

import io.github.oshai.kotlinlogging.KotlinLogging
import osrsps.game.GameLines
import osrsps.game.Player
import osrsps.game.Skill
import osrsps.game.World
import osrsps.game.bank.setVarbitIfKnown
import osrsps.game.combat.Spellbook
import osrsps.game.content.arriveDelay
import osrsps.game.content.message
import osrsps.game.dialogue.Lines
import osrsps.game.script.ScriptContext
import osrsps.game.skill.magic.JewelleryDestination
import osrsps.game.skill.magic.TeleportJewellery
import osrsps.game.zone.ZoneLoc

/** The achievement gallery's words (keys only; the words are in data/dialogue.txt). */
object AchievementGalleryLines : Lines("construction_achievement_gallery", "Achievement gallery") {
    val TO_STANDARD = line("to_standard", "Venerate on a house altar, back to the standard spellbook; words guessed until recorded")
    val TO_ANCIENT = line("to_ancient", "Venerate on a house altar, to the Ancient Magicks; words guessed until recorded")
    val TO_LUNAR = line("to_lunar", "Venerate on a house altar, to the Lunar spellbook; words guessed until recorded")
    val TO_ARCEUUS = line("to_arceuus", "Venerate on a house altar, to the Arceuus spellbook; words guessed until recorded")
    val OCCULT_TITLE = line("occult_title", "the title of the occult altar's Venerate menu of spellbooks; words guessed")
    val STANDARD = line("standard", "the occult altar's menu option for the standard spellbook; the loc's own option word")
    val ANCIENT = line("ancient", "the occult altar's menu option for the Ancient Magicks; the loc's own option word")
    val LUNAR = line("lunar", "the occult altar's menu option for the Lunar spellbook; the loc's own option word")
    val ARCEUUS = line("arceuus", "the occult altar's menu option for the Arceuus spellbook; the loc's own option word")
    val BOX_TITLE = line("box_title", "the title of a jewellery box's menu of jewellery; words guessed (live has its own interface)")
    val LAIR_OWNER_ONLY = line("lair_owner_only", "Configure, Jars or a jar used on a boss lair display by anyone but the house's owner (no source)")
    val LAIR_NOT_JAR = line("lair_not_jar", "something other than a boss's jar used on a boss lair display (no source)")
    val LAIR_ALREADY = line("lair_already", "a jar used on a boss lair display that already holds one of its kind (no source)")
    val LAIR_STORED = line("lair_stored", "a jar put in a boss lair display (no source)", "jar")
    val LAIR_NONE = line("lair_none", "Configure or Jars on a boss lair display holding no jars (no source)")
    val LAIR_TAKEN = line("lair_taken", "Jars on a boss lair display: a jar taken back out (no source)", "jar")
    val LAIR_SHOWN = line("lair_shown", "Configure on a boss lair display: the lair chosen now shows (no source)")
    val LAIR_CONFIGURE_TITLE = line("lair_configure_title", "the title of a boss lair display's Configure menu of lairs; words guessed (live has its own interface)")
    val LAIR_JARS_TITLE = line("lair_jars_title", "the title of a boss lair display's Jars menu, to take a jar back; words guessed (live has its own interface)")
    val LAIR_BLANK = line("lair_blank", "Configure's option for showing no lair, the display left bare (no source)")
    val CAPE_OWNER_ONLY = line("cape_owner_only", "a cape used on, or Take on, a cape hanger by anyone but the house's owner (no source)")
    val CAPE_NOT_CAPE = line("cape_not_cape", "something that can't be hung used on a cape hanger (no source)")
    val CAPE_ALREADY = line("cape_already", "a cape used on a cape hanger that already shows one (no source)")
    val CAPE_NEED_HOOD = line("cape_need_hood", "a cape used on a cape hanger without its hood in the pack (the Cape hanger page: both are needed; no source for the words)", "hood")
    val CAPE_HUNG = line("cape_hung", "a cape hung on a cape hanger (no source)", "cape")
    val CAPE_TAKEN = line("cape_taken", "Take on a mounted cape: it comes back (no source)", "cape")
}

/**
 * Construction step CON10j (the achievement gallery), from the Wiki's Achievement gallery, Ancient altar, Lunar altar,
 * Dark altar (Construction), Occult altar, Basic, Fancy and Ornate jewellery box and Jewellery box space pages (read
 * 2026-11-30). What is built where is [FurnitureBuilds].
 *
 * - The ancient, lunar and dark altars ([ALTARS]), Venerate: to their own spellbook, or back to the standard one from
 *   it. Anyone in the house may (the post-quest world: Desert Treasure I and Lunar Diplomacy count as done). No prayer is
 *   drained, unlike the Ancient Pyramid's (the Ancient altar page).
 * - The occult altar ([OCCULT], a multiloc on the viewer's own spellbook varbit, 4070): its second to fourth options are
 *   the three books the viewer isn't on, in the order the cache's forms show them (`poh_altar_occult_standard` to
 *   `_arceuus`: standard, ancient, lunar, arceuus, less the one open). It is built by Upgrade on any of the three altars,
 *   from the other two's signets, runes and sceptre ([occultMaterials]; the Occult altar page's three recipes); the
 *   cache's row is hidden and lists the ancient altar's case.
 * - The jewellery boxes ([BOXES]): Teleport Menu, then the jewellery, then the place, with no charge used: the basic box
 *   holds the ring of dueling and games necklace, the fancy one adds the combat bracelet and skills necklace, the ornate
 *   one the ring of wealth and amulet of glory (the Jewellery box space page). The box remembers the last place in
 *   varbit [VARBIT_PREVIOUS] (1 to 27, in that order of the jewellery and each one's places: the cache's multiloc forms,
 *   `poh_jewellery_box_*_duel_arena` to `_kharid`), which its third option teleports to again. Each jewellery's places
 *   are its own ([osrsps.game.skill.magic.JewelleryTeleports]), so the teleport lands as the jewellery's does.
 *
 * GUESSED: Venerate plays the praying animation ([PRAY_ANIM]) and says which book is open (the words wait on a
 * recording); the occult altar's Venerate offers the three other books in a chat menu; the box's two chat menus (live
 * has its own interface, `poh_jewellery_box`), and the teleport as the jewellery's own with no message.
 * Left out: the adventure log's and quest list's Read (no quests here).
 *
 * Step CON10k: the boss lair display (the Boss lair display page). A boss's jar used on it is stored in the house
 * ([HouseState.lairJars]), one of each kind; Configure picks which stored jar's lair it shows ([HouseState.lairShown]),
 * or none; Jars takes a stored jar back. The house's owner only; a house with two galleries shows the same lair in both. GUESSED: the two chat menus (live has its own
 * interface), all messages (no source), the first jar stored shows at once, no kill count is checked (holding the jar
 * stands for the kill: the jars drop from their boss only), and no Bank PIN is asked before Jars (the page: "protected
 * by a Bank PIN"; this server has none to ask). Jars stay stored when the display is removed, and show again when one is
 * built.
 *
 * Step CON10l: the cape hanger and the mounted emblem and coins (the Cape hanger and Mounted emblem pages). A cape that
 * hangs ([CAPES]: the prestige capes, skillcapes, quest point, music and diary capes, and max capes) used on the bare
 * hanger hangs there with its hood, which it needs (the page: "both the hood and the skillcape"); the hanger shows it
 * ([HouseState.capeHanger]), an untrimmed skillcape as trimmed once the owner has two 99s. Take gives both back. Anyone
 * may Admire a mounted cape, emblem or coins (the praying animation, the pages say). GUESSED: the owner only hangs and
 * takes; a hanger showing a cape refuses another until it is taken; Take needs room for both; the messages (no source);
 * the cape stays hung when the hanger is removed, and shows again on a new one; a house with two galleries shows its one cape on both hangers. Left out: the capes' perks (Teleport,
 * Search, Spellbook, Perks, Commune, Rename Boat), which do nothing yet.
 */
class AchievementGallery(private val world: World, private val houses: Houses) {
    fun register() {
        for (display in DISPLAYS) {
            world.handlers.onLoc(display, CONFIGURE) { op -> arriveDelay(); configure(this, op.loc ?: return@onLoc) }
            world.handlers.onLoc(display, JARS) { op -> arriveDelay(); jars(this, op.loc ?: return@onLoc) }
            world.handlers.onObjOnLoc(display) { op -> arriveDelay(); putJar(player, op.loc ?: return@onObjOnLoc, op.sub, op.obj) }
        }
        for (hanger in HANGERS) world.handlers.onObjOnLoc(hanger) { op -> arriveDelay(); hang(player, op.loc ?: return@onObjOnLoc, op.obj) }
        for (mounted in MOUNTED_CAPES) {
            world.handlers.onLoc(mounted, TAKE) { op -> arriveDelay(); takeCape(player, op.loc ?: return@onLoc) }
        }
        // Anyone may admire a mounted cape, emblem or coins (the Cape hanger and Mounted emblem pages).
        for (admired in MOUNTED_CAPES + MOUNTED_PIECES) world.handlers.onLoc(admired, ADMIRE) { op -> arriveDelay(); if (stands(op.loc ?: return@onLoc)) player.anim(PRAY_ANIM) }
        for ((altar, book) in ALTARS) world.handlers.onLoc(altar, VENERATE) { op -> arriveDelay(); venerate(player, op.loc ?: return@onLoc, book) }
        world.handlers.onLoc(OCCULT, VENERATE) { op -> arriveDelay(); occultMenu(this, op.loc ?: return@onLoc) }
        for (option in 2..4) {
            world.handlers.onLoc(OCCULT, option) { op -> arriveDelay(); occult(player, op.loc ?: return@onLoc, option) }
        }
        for (box in BOXES.keys) {
            world.handlers.onLoc(box, TELEPORT_MENU) { op -> arriveDelay(); teleportMenu(this, op.loc ?: return@onLoc) }
            world.handlers.onLoc(box, PREVIOUS) { op -> arriveDelay(); previous(this, op.loc ?: return@onLoc) }
        }
    }

    /** [player]'s own house's save, where [loc] stands in it; else a message and null (the display is its owner's only). */
    private fun ownDisplay(player: Player, loc: ZoneLoc): HouseState? = ownHouse(player, loc, AchievementGalleryLines.LAIR_OWNER_ONLY)

    /** The jar names, as the cache has them. */
    private fun jarName(jar: Int): String = world.objTypes[jar]?.name ?: "?"

    /** A jar used on a boss lair display: stored, and shown if the display shows none. */
    private fun putJar(player: Player, loc: ZoneLoc, slot: Int, obj: Int) {
        if (!stands(loc)) return
        val state = ownDisplay(player, loc) ?: return
        if (obj !in LAIRS) return world.message(player, AchievementGalleryLines.LAIR_NOT_JAR)
        if (obj in state.lairJars) return world.message(player, AchievementGalleryLines.LAIR_ALREADY)
        if (player.inventory[slot]?.id != obj || player.inventory.remove(slot, 1) != 1) return
        state.lairJars += obj
        if (state.lairShown == 0) show(loc, state, obj)
        world.message(player, AchievementGalleryLines.LAIR_STORED, "jar" to jarName(obj))
        logger.info { "${player.username} put a ${jarName(obj)} in their boss lair display" }
    }

    /** Configure on a boss lair display: which stored jar's lair it shows, or none. */
    private suspend fun configure(context: ScriptContext, loc: ZoneLoc) {
        val player = context.player
        if (!stands(loc)) return
        val state = ownDisplay(player, loc) ?: return
        if (state.lairJars.isEmpty()) return world.message(player, AchievementGalleryLines.LAIR_NONE)
        val jars = state.lairJars.toList()
        val text = world.textFor(player)
        val names = jars.map(::jarName) + text[AchievementGalleryLines.LAIR_BLANK]
        val pick = with(world.jewelleryTeleports) { context.pickIndex(names, text[AchievementGalleryLines.LAIR_CONFIGURE_TITLE], nowhere = false) } ?: return
        // The menu waited: the display must still be there, and a jar picked still in it.
        if (!stands(loc) || player.house !== state) return
        val jar = jars.getOrNull(pick)?.takeIf { it in state.lairJars } ?: if (pick == jars.size) 0 else return
        show(loc, state, jar)
        world.message(player, AchievementGalleryLines.LAIR_SHOWN)
    }

    /** Jars on a boss lair display: a stored jar taken back, the display left bare if it showed that one. */
    private suspend fun jars(context: ScriptContext, loc: ZoneLoc) {
        val player = context.player
        if (!stands(loc)) return
        val state = ownDisplay(player, loc) ?: return
        if (state.lairJars.isEmpty()) return world.message(player, AchievementGalleryLines.LAIR_NONE)
        val jars = state.lairJars.toList()
        val title = world.textFor(player)[AchievementGalleryLines.LAIR_JARS_TITLE]
        val pick = with(world.jewelleryTeleports) { context.pickIndex(jars.map(::jarName), title, nowhere = false) } ?: return
        if (!stands(loc) || player.house !== state) return
        val jar = jars.getOrNull(pick)?.takeIf { it in state.lairJars } ?: return
        val type = world.objTypes[jar] ?: return
        // Into the pack first: with no room the jar stays in the display.
        if (player.inventory.add(type, 1) != 1) return world.message(player, GameLines.NO_SPACE)
        state.lairJars.remove(jar)
        if (state.lairShown == jar) show(loc, state, 0)
        world.message(player, AchievementGalleryLines.LAIR_TAKEN, "jar" to jarName(jar))
        logger.info { "${player.username} took a ${jarName(jar)} from their boss lair display" }
    }

    /** A cape used on a cape hanger: hung, with its hood when it has one, if the hanger shows none. */
    private fun hang(player: Player, loc: ZoneLoc, obj: Int) {
        if (!stands(loc)) return
        val state = ownHouse(player, loc, AchievementGalleryLines.CAPE_OWNER_ONLY) ?: return
        val cape = CAPES[obj] ?: return world.message(player, AchievementGalleryLines.CAPE_NOT_CAPE)
        if (state.capeHanger.isNotEmpty()) return world.message(player, AchievementGalleryLines.CAPE_ALREADY)
        val capeSlot = player.inventory.contents().firstOrNull { it.second.id == obj }?.first ?: return
        val hoodSlot = cape.hood?.let { hood ->
            player.inventory.contents().firstOrNull { it.second.id == hood }?.first
                ?: return world.message(player, AchievementGalleryLines.CAPE_NEED_HOOD, "hood" to (world.objTypes[hood]?.name ?: "?"))
        }
        if (player.inventory.remove(capeSlot, 1) != 1) return
        if (hoodSlot != null && player.inventory.remove(hoodSlot, 1) != 1) {
            // The hood was found a moment ago, so this shouldn't happen; if it does, the cape goes back rather than being lost.
            world.objTypes[obj]?.let { player.inventory.add(it, 1) }
            return
        }
        state.capeHanger += listOfNotNull(obj, cape.hood)
        redrawAll(loc, state, CAPE_HANGER)
        world.message(player, AchievementGalleryLines.CAPE_HUNG, "cape" to (world.objTypes[obj]?.name ?: "?"))
        logger.info { "${player.username} hung a ${world.objTypes[obj]?.name} on their cape hanger" }
    }

    /** Take on a mounted cape: the cape and its hood back, the hanger bare again; with no room for both, nothing moves. */
    private fun takeCape(player: Player, loc: ZoneLoc) {
        if (!stands(loc)) return
        val state = ownHouse(player, loc, AchievementGalleryLines.CAPE_OWNER_ONLY) ?: return
        val hung = state.capeHanger.toList()
        if (hung.isEmpty()) return
        val types = hung.map { world.objTypes[it] ?: return }
        if (player.inventory.freeSlots < types.size) return world.message(player, GameLines.NO_SPACE)
        for (type in types) player.inventory.add(type, 1)
        state.capeHanger.clear()
        redrawAll(loc, state, CAPE_HANGER)
        world.message(player, AchievementGalleryLines.CAPE_TAKEN, "cape" to (types.first().name ?: "?"))
        logger.info { "${player.username} took a ${types.first().name} from their cape hanger" }
    }

    /** [player]'s own house's save where [loc] stands, else [refusal] said and null. */
    private fun ownHouse(player: Player, loc: ZoneLoc, refusal: osrsps.game.dialogue.Line): HouseState? {
        val house = houses.houseAt(loc.x, loc.z) ?: return null
        if (house.owner != player.saveKey) return null.also { world.message(player, refusal) }
        return player.house
    }

    /** The display [loc] in its owner's house [state] shows [jar]'s lair (0: bare), redrawn now. */
    private fun show(loc: ZoneLoc, state: HouseState, jar: Int) {
        state.lairShown = jar
        redrawAll(loc, state, BLANK_DISPLAY)
    }

    /**
     * Draws again every [built] piece in the house where [loc] stands, whose owner's save is [state]: what it shows is the
     * house's, so a house with two galleries shows the same in both (Codex review on #1130).
     */
    private fun redrawAll(loc: ZoneLoc, state: HouseState, built: Int) {
        val house = houses.houseAt(loc.x, loc.z) ?: return
        for (room in state.rooms) {
            for ((hotspot, piece) in room.built.entries.toList()) if (piece == built) world.furniture.redraw(house, room, hotspot)
        }
    }

    /** Whether [loc] still stands in a house. */
    private fun stands(loc: ZoneLoc): Boolean = houses.houseAt(loc.x, loc.z) != null && world.locs.exists(loc)

    /** Venerate on altar [loc] of [book]: that book, or the standard one from it. */
    private fun venerate(player: Player, loc: ZoneLoc, book: Int) {
        if (!stands(loc)) return
        switch(player, if (Spellbook.of(player) == book) Spellbook.STANDARD else book)
    }

    /** The occult altar's [option] (2 to 4): the book it shows there for [player]. */
    private fun occult(player: Player, loc: ZoneLoc, option: Int) {
        if (!stands(loc)) return
        switch(player, others(player).getOrNull(option - 2) ?: return)
    }

    /** Venerate on the occult altar: a menu of the three books [player] isn't on. */
    private suspend fun occultMenu(context: ScriptContext, loc: ZoneLoc) {
        if (!stands(loc)) return
        val player = context.player
        val books = others(player)
        var pick = 0
        world.dialogues.start(context) {
            pick = choice(*books.map { BOOK_LINES.getValue(it) }.toTypedArray(), title = text(AchievementGalleryLines.OCCULT_TITLE))
        }
        world.interfaces.closeChatModal(player)
        val book = books.getOrNull(pick - 1) ?: return
        // The menu waited: the altar must still be there, and the book still not open.
        if (!stands(loc) || Spellbook.of(player) == book) return
        switch(player, book)
    }

    /** The books other than [player]'s, as the occult altar's forms order them. */
    private fun others(player: Player): List<Int> = BOOKS - Spellbook.of(player)

    private fun switch(player: Player, book: Int) {
        player.anim(PRAY_ANIM)
        Spellbook.set(player, book)
        world.message(player, SWITCH_LINES.getValue(book))
    }

    /** The jewellery the box [loc] holds, in its menu's order. */
    private fun jewelleryIn(loc: Int): List<TeleportJewellery> {
        val keys = JEWELLERY.take(BOXES[loc] ?: return emptyList())
        return keys.mapNotNull { key -> world.jewelleryTeleports.data.jewellery.firstOrNull { it.key == key } }
    }

    /** Every place of the jewellery a box can hold, by [VARBIT_PREVIOUS]'s value from 1. */
    private fun allPlaces(): List<Pair<TeleportJewellery, JewelleryDestination>> =
        JEWELLERY.mapNotNull { key -> world.jewelleryTeleports.data.jewellery.firstOrNull { it.key == key } }.flatMap { j -> j.destinations.map { j to it } }

    /** Teleport Menu on box [loc]: the jewellery, then its place. */
    private suspend fun teleportMenu(context: ScriptContext, loc: ZoneLoc) {
        if (!stands(loc)) return
        val player = context.player
        val held = jewelleryIn(loc.id)
        if (held.isEmpty()) return
        // The ornate box holds six, past one menu: they page with More, as the skills necklace's places do (Codex review on #1127).
        val names = held.map { j -> world.jewelleryTeleports.itemName(j.forms.first(), j.titleCase).replaceFirstChar { it.uppercase() } }
        val title = world.textFor(player)[AchievementGalleryLines.BOX_TITLE]
        val pick = with(world.jewelleryTeleports) { context.pickIndex(names, title, nowhere = false) } ?: return
        val jewellery = held[pick]
        val destination = with(world.jewelleryTeleports) { context.pick(jewellery.destinations) } ?: return
        // The menus waited: the box must still be there.
        if (!stands(loc) || jewellery !in jewelleryIn(loc.id)) return
        teleport(context, jewellery, destination)
    }

    /** The third option on box [loc]: the place it remembers, if this box holds its jewellery. */
    private suspend fun previous(context: ScriptContext, loc: ZoneLoc) {
        if (!stands(loc)) return
        val player = context.player
        if (player.vars.types.varbit(VARBIT_PREVIOUS) == null) return
        val (jewellery, destination) = allPlaces().getOrNull(player.vars.getVarbit(VARBIT_PREVIOUS) - 1) ?: return
        if (jewellery !in jewelleryIn(loc.id)) return
        teleport(context, jewellery, destination)
    }

    private suspend fun teleport(context: ScriptContext, jewellery: TeleportJewellery, destination: JewelleryDestination) {
        val index = allPlaces().indexOfFirst { it.first === jewellery && it.second === destination }
        if (index >= 0) context.player.vars.setVarbitIfKnown(VARBIT_PREVIOUS, index + 1)
        logger.info { "${context.player.username} teleported from a jewellery box to ${destination.name}" }
        world.jewelleryTeleports.fromBox(context, jewellery, destination)
    }

    companion object {
        private val logger = KotlinLogging.logger {}

        const val VENERATE = 1

        /** Configure and Jars on a boss lair display. */
        const val CONFIGURE = 1
        const val JARS = 2

        /** The bare boss lair display (`poh_display_blank`), the one built. */
        const val BLANK_DISPLAY = 29157

        /**
         * Each boss's jar and the display it shows (the Boss lair display page's list; `poh_display_*`): Kraken, Kalphite
         * Queen, Zulrah, Cerberus, Abyssal Sire, Skotizo, Grotesque Guardians, Vorkath, Alchemical Hydra, Sarachnis, The
         * Nightmare, Corporeal Beast, Thermonuclear Smoke Devil, Araxxor, Shellbane Gryphon and Mad Angel.
         */
        val LAIRS: Map<Int, Int> = linkedMapOf(
            12007 to 29158, 12885 to 29160, 12936 to 29159, 13245 to 29161, 13277 to 29162, 19701 to 29163, 21745 to 31689,
            22106 to 31978, 23064 to 34653, 23525 to 34833, 24495 to 37629, 25521 to 41017, 25524 to 41018, 29786 to 54269,
            32921 to 60619, 34030 to 62392,
        )

        /** The bare display and every lair it can show. */
        val DISPLAYS: Set<Int> = setOf(BLANK_DISPLAY) + LAIRS.values

        /** Every loc a built bare display or hanger may show as. */
        val SHOWN_LOCS: Set<Int> get() = DISPLAYS + HANGERS

        /**
         * What built [loc] shows in a house whose save is [state] and whose owner is [owner]: the bare boss lair display as
         * the lair chosen, the bare cape hanger as the cape hung on it; else [loc] itself.
         */
        fun shown(state: HouseState?, owner: Player?, loc: Int): Int = when (loc) {
            BLANK_DISPLAY -> state?.lairShown?.let { LAIRS[it] } ?: loc
            CAPE_HANGER -> state?.capeHanger?.firstOrNull()?.let { CAPES[it] }?.let { cape ->
                // The Cape hanger page: an untrimmed skillcape shows trimmed once its owner has a second 99 (GUESSED: any
                // two skills at level 99, counted as the house is drawn).
                if (cape.trimmed != null && owner != null && Skill.entries.count { owner.skills.baseLevel(it) >= 99 } >= 2) cape.trimmed else cape.loc
            } ?: loc
            // The portal nexus room's mounted amulets as configured (step CON10m).
            else -> PortalNexus.shown(state, loc)
        }

        /** The built loc behind a shown [loc]: the bare display for any lair, the bare hanger for any cape, a mounted amulet's bare loc for its configured ones, else [loc] itself. */
        fun built(loc: Int): Int = when (loc) {
            in DISPLAYS -> BLANK_DISPLAY
            in HANGERS -> CAPE_HANGER
            else -> PortalNexus.built(loc)
        }

        /** Admire on a mounted cape, emblem or coins; Take on a mounted cape. */
        const val ADMIRE = 1
        const val TAKE = 4

        /** The bare cape hanger (`poh_mounted_capestand_blank`), the one built. */
        const val CAPE_HANGER = 29166

        /** The mounted emblem and coins (`poh_mounted_emblem`, `_coins`). */
        val MOUNTED_PIECES = setOf(29164, 29165)

        /** A cape that hangs: the loc it shows as, the hood it needs (the Cape hanger page), and the trimmed loc an untrimmed skillcape turns into. */
        class Cape(val loc: Int, val hood: Int? = null, val trimmed: Int? = null)

        /**
         * Each cape that hangs, by item (the Cape hanger page; the `poh_mounted_*` locs): the fire, infernal, champion's,
         * mythical and Xeric's capes; every skillcape, untrimmed and trimmed, with its hood; the quest point, music and
         * achievement diary capes with theirs; and the max capes with their hoods (the imbued ancient one as the imbued
         * Zamorak one, the page's bug).
         */
        val CAPES: Map<Int, Cape> = buildMap {
            put(6570, Cape(29169))
            put(21295, Cape(26713))
            put(21439, Cape(30403))
            put(22114, Cape(31983))
            for ((i, loc) in (32537..32541).withIndex()) put(22388 + 2 * i, Cape(loc))
            // Skillcapes: the untrimmed item, then trimmed, then hood, and the two mounted locs.
            for ((item, loc) in listOf(
                9747 to 29182, 9750 to 29220, 9753 to 29190, 9756 to 29212, 9759 to 29210, 9762 to 29206, 9765 to 29214,
                9768 to 29202, 9771 to 29180, 9774 to 29200, 9777 to 29222, 9780 to 29188, 9783 to 29198, 9786 to 29216,
                9789 to 29184, 9792 to 29208, 9795 to 29218, 9798 to 29196, 9801 to 29186, 9804 to 29194, 9807 to 29224,
                9810 to 29192, 9948 to 29204,
            )) {
                put(item, Cape(loc, hood = item + 2, trimmed = loc + 1))
                put(item + 1, Cape(loc + 1, hood = item + 2))
            }
            put(31288, Cape(58664, hood = 31292, trimmed = 58665))
            put(31290, Cape(58665, hood = 31292))
            put(9813, Cape(29178, hood = 9814))
            put(13068, Cape(29179, hood = 9814))
            put(13221, Cape(29176, hood = 13223))
            put(13222, Cape(29177, hood = 13223))
            put(19476, Cape(29167, hood = 13070))
            put(13069, Cape(29168, hood = 13070))
            for ((cape, hood, loc) in listOf(
                Triple(13280, 13281, 29170), Triple(13329, 13330, 29171), Triple(13331, 13332, 29172), Triple(13333, 13334, 29173),
                Triple(13335, 13336, 29174), Triple(13337, 13338, 29175), Triple(20760, 20764, 29625), Triple(21285, 21282, 26714),
                Triple(21776, 21778, 31979), Triple(21780, 21782, 31980), Triple(21784, 21786, 31981), Triple(21898, 21900, 31982),
                Triple(24855, 24857, 39621), Triple(27363, 27366, 46226), Triple(28902, 28904, 50706), Triple(34625, 34627, 31980),
            )) put(cape, Cape(loc, hood = hood))
        }

        /** Every mounted cape's loc. */
        val MOUNTED_CAPES: Set<Int> = CAPES.values.flatMapTo(HashSet()) { listOfNotNull(it.loc, it.trimmed) }

        /** The bare hanger and every cape it shows. */
        val HANGERS: Set<Int> = setOf(CAPE_HANGER) + MOUNTED_CAPES

        /** The ancient, lunar and dark altars (poh_altar_ancient, _lunar, _dark), with their book. */
        val ALTARS: Map<Int, Int> = mapOf(29147 to Spellbook.ANCIENT, 29148 to Spellbook.LUNAR, 29149 to Spellbook.ARCEUUS)

        /** `poh_altar_occult`, the multiloc the house places. */
        const val OCCULT = 29150

        /** The books in the order the occult altar's forms list them. */
        val BOOKS = listOf(Spellbook.STANDARD, Spellbook.ANCIENT, Spellbook.LUNAR, Spellbook.ARCEUUS)

        private val BOOK_LINES = mapOf(
            Spellbook.STANDARD to AchievementGalleryLines.STANDARD,
            Spellbook.ANCIENT to AchievementGalleryLines.ANCIENT,
            Spellbook.LUNAR to AchievementGalleryLines.LUNAR,
            Spellbook.ARCEUUS to AchievementGalleryLines.ARCEUUS,
        )

        private val SWITCH_LINES = mapOf(
            Spellbook.STANDARD to AchievementGalleryLines.TO_STANDARD,
            Spellbook.ANCIENT to AchievementGalleryLines.TO_ANCIENT,
            Spellbook.LUNAR to AchievementGalleryLines.TO_LUNAR,
            Spellbook.ARCEUUS to AchievementGalleryLines.TO_ARCEUUS,
        )

        /** The praying animation (as the church's altars). */
        const val PRAY_ANIM = 645

        /** The ancient, lunar and dark altars' furniture rows, and the occult altar's. */
        val ALTAR_ROWS = listOf(5991, 5992, 5993)
        const val OCCULT_ROW = 5994

        private const val ANCIENT_SIGNET = 20611
        private const val LUNAR_SIGNET = 20613
        private const val ARCEUUS_SIGNET = 20615
        private const val PHARAOHS_SCEPTRE = 26945
        private const val ASTRAL_RUNE = 9075
        private const val BLOOD_RUNE = 565
        private const val SOUL_RUNE = 566

        /** What each altar adds to the occult altar when it is one of the other two (its row's materials, less the bricks and stone). */
        private val ALTAR_PARTS: Map<Int, List<Pair<Int, Int>>> = mapOf(
            5991 to listOf(ANCIENT_SIGNET to 1, PHARAOHS_SCEPTRE to 1),
            5992 to listOf(LUNAR_SIGNET to 1, ASTRAL_RUNE to 10_000),
            5993 to listOf(ARCEUUS_SIGNET to 1, BLOOD_RUNE to 5_000, SOUL_RUNE to 5_000),
        )

        /** The occult altar's materials over altar row [built]: the other two altars' (the Occult altar page). */
        fun occultMaterials(built: Int): List<Pair<Int, Int>> = ALTAR_ROWS.filter { it != built }.flatMap { ALTAR_PARTS.getValue(it) }

        /** Teleport Menu (op 2) and the previous place (op 3) on a box. */
        const val TELEPORT_MENU = 2
        const val PREVIOUS = 3

        /** The basic, fancy and ornate boxes (poh_jewellery_box_1 to _3), with how many of [JEWELLERY] each holds. */
        val BOXES: Map<Int, Int> = mapOf(29154 to 2, 29155 to 4, 29156 to 6)

        /** The jewellery a box can hold, by `jewellery-teleports.json` key, in the order of [VARBIT_PREVIOUS]'s places. */
        val JEWELLERY = listOf("dueling", "games", "combat", "skills", "wealth", "glory")

        /** The boxes' multiloc varbit: the last place teleported to, 0 for none. */
        const val VARBIT_PREVIOUS = 2308
    }
}
