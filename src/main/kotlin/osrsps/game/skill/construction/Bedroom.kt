package osrsps.game.skill.construction

import osrsps.game.World
import osrsps.game.content.arriveDelay
import osrsps.game.look.MakeoverPage

/**
 * The bedroom's furniture that does something (step CON9a). Sources: the Bedroom page and each piece's page (read
 * 2026-11-29, notes in the project's construction/wiki-servants.md), and the cache's ops:
 * - the wardrobes (`poh_wardrobe_1` to `_7`, shoe box to gilded wardrobe) have Change-clothes (op 1): the Wiki's Oak
 *   wardrobe page, change shoe colour, hands and sleeves for free;
 * - the dressers (`poh_mirror_2` to `_7`, oak shaving stand up) have Haircut (op 2) and Shave (op 3): the Oak shaving
 *   stand page, the stand opens the hairstyles makeover screen (since 18 April 2023).
 *
 * GUESSED: Change-clothes opens the makeover screen on its sleeves page (its menu reaches the others); Shave opens the
 * facial hair page. Left out: Preen (op 1, every dresser and the plain shaving stand, no source for what it does) and the
 * clocks' Read (the Wiki gives only example phrases, not the rule).
 */
class Bedroom(private val world: World) {
    fun register() {
        for (wardrobe in WARDROBES) world.handlers.onLoc(wardrobe, CHANGE_CLOTHES) { arriveDelay(); world.makeoverScreen.open(player, MakeoverPage.SLEEVES) }
        for (dresser in DRESSERS) {
            world.handlers.onLoc(dresser, HAIRCUT) { arriveDelay(); world.makeoverScreen.open(player, MakeoverPage.HAIR) }
            world.handlers.onLoc(dresser, SHAVE) { arriveDelay(); world.makeoverScreen.open(player, MakeoverPage.FACIAL_HAIR) }
        }
    }

    companion object {
        /** The beds, wooden to gilded 4-poster (`poh_bed_1` to `_7`): two bedrooms with one each house a servant (the Hiring servants page). */
        val BEDS: List<Int> = (13148..13154).toList()
        val WARDROBES: List<Int> = (13155..13161).toList()
        val DRESSERS: List<Int> = (13163..13168).toList()
        const val CHANGE_CLOTHES = 1
        const val HAIRCUT = 2
        const val SHAVE = 3
    }
}
