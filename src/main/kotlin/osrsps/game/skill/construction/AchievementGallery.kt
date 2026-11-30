package osrsps.game.skill.construction

import io.github.oshai.kotlinlogging.KotlinLogging
import osrsps.game.Player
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
 * Left out for now: the adventure log's and quest list's Read (no quests here), the boss lair display's Configure and
 * Jars, the cape hanger's capes and the mounted pieces' Admire (step CON10k).
 */
class AchievementGallery(private val world: World, private val houses: Houses) {
    fun register() {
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
