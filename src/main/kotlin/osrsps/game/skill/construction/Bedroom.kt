package osrsps.game.skill.construction

import osrsps.game.World
import osrsps.game.content.arriveDelay
import osrsps.game.look.MakeoverPage

/**
 * The bedroom's furniture that does something (step CON9a). Sources: the Bedroom page, the Makeover and Wardrobe space
 * pages and each piece's page (read 2026-11-29, notes in the project's construction/wiki-servants.md), and the cache's
 * ops:
 * - the wardrobes (`poh_wardrobe_1` to `_7`, shoe box to gilded wardrobe) have Change-clothes (op 1), and each tier
 *   offers more ([WARDROBE_PAGES], from the pieces' pages): the shoe box shoes; oak drawers shoes and hands (the
 *   Makeover page: wristwear from oak drawers up); the oak wardrobe and teak drawers sleeves too; the teak wardrobe the
 *   torso too; the mahogany and gilded wardrobes legs too;
 * - the dressers (`poh_mirror_2` to `_7`, oak shaving stand up) have Haircut (op 2) and Shave (op 3): the Oak shaving
 *   stand page, the stand opens the hairstyles makeover screen (since 18 April 2023).
 *
 * Each opens the makeover screen with its burger menu held to the piece's own pages (no body types).
 *
 * GUESSED: a wardrobe opens on its shoes page, and its pages offer every style and colour of the screen (the Makeover
 * page says the house's choices are random and the gilded wardrobe's narrower than Thessalia's, with no list of
 * which); the mahogany wardrobe's legs (its page is unclear: "An exception would be the legs"); Shave opens the facial
 * hair page. Left out: Preen (op 1, every dresser and the plain shaving stand, no source for what it does) and the
 * clocks' Read (the Wiki gives only example phrases, not the rule).
 */
class Bedroom(private val world: World) {
    fun register() {
        for ((wardrobe, pages) in WARDROBE_PAGES) {
            world.handlers.onLoc(wardrobe, CHANGE_CLOTHES) { arriveDelay(); world.makeoverScreen.open(player, MakeoverPage.SHOES, pages = pages) }
        }
        for (dresser in DRESSERS) {
            world.handlers.onLoc(dresser, HAIRCUT) { arriveDelay(); world.makeoverScreen.open(player, MakeoverPage.HAIR, pages = DRESSER_PAGES) }
            world.handlers.onLoc(dresser, SHAVE) { arriveDelay(); world.makeoverScreen.open(player, MakeoverPage.FACIAL_HAIR, pages = DRESSER_PAGES) }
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

        /** A dresser's pages. */
        val DRESSER_PAGES: Set<MakeoverPage> = setOf(MakeoverPage.HAIR, MakeoverPage.FACIAL_HAIR)

        /**
         * Each wardrobe's pages, shoe box to gilded wardrobe: shoes; and hands; and sleeves (oak wardrobe, teak drawers);
         * and torso (teak wardrobe); and legs (mahogany and gilded wardrobes).
         */
        val WARDROBE_PAGES: Map<Int, Set<MakeoverPage>> = run {
            val shoes = setOf(MakeoverPage.SHOES)
            val hands = shoes + MakeoverPage.WRISTWEAR
            val sleeves = hands + MakeoverPage.SLEEVES
            val torso = sleeves + MakeoverPage.TORSOS
            val legs = torso + MakeoverPage.BOTTOMS
            WARDROBES.zip(listOf(shoes, hands, sleeves, sleeves, torso, legs, legs)).toMap()
        }
    }
}
