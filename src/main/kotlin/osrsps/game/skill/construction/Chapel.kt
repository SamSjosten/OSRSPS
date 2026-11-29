package osrsps.game.skill.construction

/**
 * The chapel's look by its icon (step CON8). Sources: the Chapel, Icon space, Altar space, Statue space and Window space
 * pages and the statues' and windows' own pages (read 2026-11-29, notes in the project's construction/wiki-chapel.md),
 * and the cache's loc names:
 * - the icon picks the chapel's god: a symbol or icon of Saradomin, Zamorak or Guthix (`poh_icon_1` to `_6`) that god,
 *   the icon of Bob (`_7`) Bob; with no icon it is Saradomin's;
 * - the altar is that god's (`poh_altar_saradomin_1` to `_7`, `_zamorak_`, `_guthix_`), Saradomin's for Bob (the Bob
 *   icon page: the altar isn't re-aligned);
 * - the statues are that god's or Bob's (`poh_statue_monk`, `_angel`, `_saradomin`; `_druid`, `_juna`, `_guthix`;
 *   `_lucien`, `_delrith`, `_zamorak`; `_bob1` to `_3`), small, medium and large;
 * - the decorative and stained-glass windows show that god's or Bob's symbol (`poh_rimmington_window_<god>` and
 *   `_<god>2`); the shuttered window has none.
 *
 * What is built is kept as the god's own locs, so the house shows them as they are; a build or a removal in a chapel
 * turns its altar, statues and windows to the god its icon gives ([retheme]), and the save check knows each by its
 * Saradomin form ([canonical]). Left out: the gnome child and Grid Master icons, which need items of their own.
 */
object Chapel {
    enum class God { SARADOMIN, ZAMORAK, GUTHIX, BOB }

    /** The icon locs (`poh_icon_1` to `_7`) and the god each gives. */
    val ICONS: Map<Int, God> = mapOf(
        13172 to God.SARADOMIN, 13173 to God.ZAMORAK, 13174 to God.GUTHIX,
        13175 to God.SARADOMIN, 13176 to God.ZAMORAK, 13177 to God.GUTHIX,
        13178 to God.BOB,
    )

    /** Each themed piece: its Saradomin form (what [FurnitureBuilds] builds) and its form for each god. */
    private val THEMED: Map<Int, Map<God, Int>> = buildMap {
        // The altars, oak to gilded: Saradomin's, Zamorak's and Guthix's of each tier are three ids in a row.
        for (tier in 0 until 7) {
            val saradomin = 13179 + tier * 3
            put(saradomin, mapOf(God.SARADOMIN to saradomin, God.ZAMORAK to saradomin + 1, God.GUTHIX to saradomin + 2, God.BOB to saradomin))
        }
        // The statues, small, medium and large.
        for (size in 0 until 3) {
            put(13271 + size, mapOf(God.SARADOMIN to 13271 + size, God.GUTHIX to 13274 + size, God.ZAMORAK to 13277 + size, God.BOB to 13280 + size))
        }
        // Rimmington's decorative and stained-glass windows.
        put(13258, mapOf(God.SARADOMIN to 13258, God.GUTHIX to 13256, God.ZAMORAK to 13260, God.BOB to 13254))
        put(13259, mapOf(God.SARADOMIN to 13259, God.GUTHIX to 13257, God.ZAMORAK to 13261, God.BOB to 13255))
    }

    /** Every themed form, by the Saradomin form it is a version of. */
    private val SARADOMIN_FORM: Map<Int, Int> = THEMED.flatMap { (saradomin, forms) -> forms.values.map { it to saradomin } }.toMap()

    /** Every god's form of the themed pieces, for the house's instance handlers. */
    val THEMED_LOCS: Set<Int> = SARADOMIN_FORM.keys

    /** [loc] as [FurnitureBuilds] builds it: a god's altar, statue or window as Saradomin's, anything else as it is. */
    fun canonical(loc: Int): Int = SARADOMIN_FORM[loc] ?: loc

    /** The god [room]'s icon gives, Saradomin's with none. */
    fun god(room: HouseRoom): God = room.built.values.firstNotNullOfOrNull { ICONS[it] } ?: God.SARADOMIN

    /** Turns [room]'s altar, statues and windows to its icon's god; the hotspots whose loc changed. */
    fun retheme(room: HouseRoom): List<Int> {
        if (room.type != RoomType.CHAPEL) return emptyList()
        val god = god(room)
        val changed = ArrayList<Int>()
        for ((hotspot, loc) in room.built.entries.toList()) {
            val forms = THEMED[canonical(loc)] ?: continue
            val wanted = forms.getValue(god)
            if (wanted != loc) {
                room.built[hotspot] = wanted
                changed += hotspot
            }
        }
        return changed
    }
}
