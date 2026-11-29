package osrsps.game.content

import java.util.Locale
import net.rsprot.protocol.game.outgoing.interfaces.IfSetText
import net.rsprot.protocol.game.outgoing.misc.player.RunClientScript
import osrsps.game.FrameSlot
import osrsps.game.Player
import osrsps.game.World
import osrsps.game.bank.setVarbitIfKnown
import osrsps.game.dialogue.Lines

/** The Wilderness Statistics board's words. */
object WildernessStatisticsLines : Lines("wilderness_statistics", "Wilderness Statistics") {
    val TITLE = line("title", "the board's title when Read: its name, the infobox's (INFERRED)")
    val HEADERS = line("headers", "the left column's heading over the players' names (GUESSED, words not on the Wiki)")
    val STATS = line("stats", "the right column's heading over each player's kills, deaths and ratio (GUESSED, words not on the Wiki)")
    val ROW = line("row", "one player's kills, deaths and K/D ratio on the board (GUESSED, words not on the Wiki)", "kills", "deaths", "ratio")
}

/**
 * Loot keys and the Wilderness, step N4: the Wilderness Statistics board north of Edgeville bank (loc
 * `wilderness_killdeathratio_board`, [BOARD], at 3095,3500; the Wiki's Wilderness Statistics page).
 *
 * - Read shows the kill death ratios of the player and the other players near the bank on `cba_plaque` ([PLAQUE]),
 *   filled by clientscript `killdeathratio_init` ([INIT_SCRIPT]) with its two columns (osrs-dumps). GUESSED: the
 *   columns as names and "kills / deaths (ratio)", the reader first and then the others by kills; "near" as within
 *   [NEAR] tiles; the headings' and rows' words.
 * - Toggle K/D flips varbit `kd_toggle` ([VARBIT_TOGGLE]), which turns the Wilderness overlay's K/D text on and off;
 *   the overlay itself (client script `kdr_update`, from `pvp_icons_layout_init`) reads `kdr_transmit_kills` and
 *   `kdr_transmit_deaths`, which the server keeps equal to the player's Wilderness kills and deaths ([sync]).
 * - Kills and deaths count anywhere in the Wilderness (the Wiki's 2 March 2017 change); they are counted in
 *   [osrsps.game.World]'s killerOf (loot keys step N1).
 */
object WildernessStatistics {
    const val BOARD = 26756
    const val READ = 1
    const val TOGGLE = 2

    const val PLAQUE = 380
    const val PLAQUE_TITLE = 1
    const val INIT_SCRIPT = 498

    const val VARBIT_TOGGLE = 4143
    const val VARBIT_KDR_DEATHS = 8375
    const val VARBIT_KDR_KILLS = 8376

    /** Players this close to the board are on it. GUESSED. */
    const val NEAR = 15

    fun register(world: World) {
        world.handlers.onLoc(BOARD, READ) { op -> read(world, player, op.loc?.x ?: player.x, op.loc?.z ?: player.z) }
        world.handlers.onLoc(BOARD, TOGGLE) { toggle(player) }
    }

    fun toggle(player: Player) {
        if (player.vars.types.varbit(VARBIT_TOGGLE) == null) return
        player.vars.setVarbit(VARBIT_TOGGLE, 1 - player.vars.getVarbit(VARBIT_TOGGLE))
    }

    /** Keeps the overlay's kills and deaths varbits equal to [player]'s; sent only when they change. */
    fun sync(world: World, player: Player) {
        set(player, VARBIT_KDR_KILLS, kills(world, player))
        set(player, VARBIT_KDR_DEATHS, deaths(world, player))
    }

    /**
     * At most what the varbit holds: past it setVarbit would throw every tick (exploit review R71A-1). A full-width
     * varbit's mask is -1 and holds any count (Codex review on #1108).
     */
    private fun set(player: Player, varbit: Int, value: Int) {
        val type = player.vars.types.varbit(varbit) ?: return
        player.vars.setVarbitIfKnown(varbit, if (type.mask == -1) value else minOf(value, type.mask))
    }

    fun kills(world: World, player: Player): Int = player.vars[world.customVars.wildernessKillsVarp].coerceAtLeast(0)

    fun deaths(world: World, player: Player): Int = player.vars[world.customVars.wildernessDeathsVarp].coerceAtLeast(0)

    /** The ratio as the overlay shows it, to one place, rounded down; kills alone with no deaths. */
    fun ratio(kills: Int, deaths: Int): String =
        if (deaths == 0) "$kills.0" else String.format(Locale.ROOT, "%d.%d", kills / deaths, (kills.toLong() * 10 / deaths % 10))

    /** The board's rows: [player] first, then the others within [NEAR] tiles of ([x], [z]), most kills first. */
    fun rows(world: World, player: Player, x: Int, z: Int): List<Player> {
        val others = world.onlinePlayers.filter {
            it !== player && it.level == player.level && maxOf(kotlin.math.abs(it.x - x), kotlin.math.abs(it.z - z)) <= NEAR
        }.sortedWith(compareByDescending<Player> { kills(world, it) }.thenBy { it.username })
        return listOf(player) + others
    }

    private fun read(world: World, player: Player, x: Int, z: Int) {
        val text = world.textFor(player)
        val rows = rows(world, player, x, z)
        val names = (listOf(text[WildernessStatisticsLines.HEADERS]) + rows.map { it.username }).joinToString("<br>")
        val stats = (listOf(text[WildernessStatisticsLines.STATS]) + rows.map {
            val kills = kills(world, it)
            val deaths = deaths(world, it)
            text[WildernessStatisticsLines.ROW, "kills" to kills, "deaths" to deaths, "ratio" to ratio(kills, deaths)]
        }).joinToString("<br>")
        world.interfaces.closeModals(player)
        world.interfaces.openModal(player, FrameSlot.MAINMODAL, PLAQUE)
        player.session.queue(IfSetText(PLAQUE, PLAQUE_TITLE, text[WildernessStatisticsLines.TITLE]))
        player.session.queue(RunClientScript(INIT_SCRIPT, listOf(names, stats)))
    }
}
