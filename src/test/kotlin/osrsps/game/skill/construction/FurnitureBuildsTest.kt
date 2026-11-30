package osrsps.game.skill.construction

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Construction steps CON3 and CON4: the hand table of hotspots and built furniture hangs together. */
class FurnitureBuildsTest {
    @Test
    fun `a rug's three spaces are siblings, built and removed together, each with its own part`() {
        assertEquals(setOf(4518, 4519, 4520), FurnitureBuilds.siblings(4519))
        val brown = FurnitureBuilds.BUILDS.getValue(5524)
        assertEquals(listOf(6759, 6760, 6761), listOf("corner", "side", "middle").map(brown::locFor))
        // A chair space stands alone, and a piece with no variants builds as itself anywhere.
        assertEquals(setOf(FurnitureBuilds.CHAIR_SPACE_1), FurnitureBuilds.siblings(FurnitureBuilds.CHAIR_SPACE_1))
        assertEquals(6752, FurnitureBuilds.BUILDS.getValue(5517).locFor("corner"))
    }

    @Test
    fun `each hotspot's place lists its pieces and each listed place has a hotspot, and built locs never double as hotspots`() {
        // Places keep the cache's numbering, which can skip one (the combat room has nothing at places 1 and 2).
        val places = FurnitureBuilds.HOTSPOTS.values.map { it.room to it.index }.toSet()
        assertEquals(FurnitureBuilds.PLACES.keys, places)
        assertTrue(FurnitureBuilds.BUILT_LOCS.none { it in FurnitureBuilds.HOTSPOTS.keys })
    }

    @Test
    fun `the crested wall decorations have no build until crests exist, and the kitchen's supplies are on built locs`() {
        assertTrue(FurnitureBuilds.NEEDS_CREST.none { it in FurnitureBuilds.BUILDS })
        assertTrue(Kitchen.SUPPLIES.keys.all { it in FurnitureBuilds.BUILT_LOCS })
    }

    @Test
    fun `a tool store racks its first spaces and leaves the rest bare, and the built row reads back from them`() {
        val spaces = listOf(15443, 15444, 15445, 15446, 15447)
        assertEquals(spaces.toSet(), FurnitureBuilds.siblings(15445))
        val second = FurnitureBuilds.BUILDS.getValue(5759)
        assertEquals(listOf(6786, 6787, -1, -1, -1), listOf("a", "b", "c", "d", "e").map(second::locFor))
        assertTrue(FurnitureBuilds.buildsOn(15444, 6787))
        assertTrue(!FurnitureBuilds.buildsOn(15443, 6787))
        assertTrue(!FurnitureBuilds.buildsOn(15445, FurnitureBuilds.NONE))
        val built = mapOf(15443 to 6786, 15444 to 6787)
        assertEquals(5759, FurnitureBuilds.builtRow(built, 15447))
        assertEquals(5758, FurnitureBuilds.builtRow(mapOf(15443 to 6786), 15443))
        assertEquals(null, FurnitureBuilds.builtRow(emptyMap(), 15443))
        // Parts of two stores together are no store.
        assertEquals(null, FurnitureBuilds.builtRow(mapOf(15444 to 6787), 15443))
        assertTrue(FurnitureBuilds.NONE !in FurnitureBuilds.BUILT_LOCS)
        // Any tool space builds any store, its racks on the first spaces; a row from another place never.
        assertTrue(FurnitureBuilds.buildsAt(15447, 5758) && FurnitureBuilds.buildsAt(15443, 5762))
        assertTrue(!FurnitureBuilds.buildsAt(15443, 5749) && FurnitureBuilds.buildsAt(15439, 5749))
    }

    @Test
    fun `a bench and its stool are built together, and every Upgrade op and tool store is on a built loc`() {
        assertEquals(setOf(15439, 15440), FurnitureBuilds.siblings(15439))
        assertEquals(5751, FurnitureBuilds.builtRow(mapOf(15439 to 6793, 15440 to 6806), 15440))
        assertTrue(FurnitureBuilds.UPGRADABLE.all { it in FurnitureBuilds.BUILT_LOCS })
        assertTrue(Workshop.TOOLS.keys.all { it in FurnitureBuilds.BUILT_LOCS })
    }

    @Test
    fun `a garden tree builds as the big tree on the big tree space, and the trees and plants give Farming XP too`() {
        val magic = FurnitureBuilds.BUILDS.getValue(5886)
        assertEquals(listOf(5127, 4537), listOf(null, "big").map(magic::locFor))
        assertTrue(FurnitureBuilds.buildsOn(15362, 4537) && FurnitureBuilds.buildsOn(15363, 5127))
        assertEquals(223, magic.farmingXp)
        // The superior garden's fairy ring (row 5971) is planted but gives Construction XP alone (the Superior garden page).
        assertTrue((FurnitureBuilds.PLANTED - 5971).all { FurnitureBuilds.BUILDS.getValue(it).farmingXp > 0 })
        assertEquals(0, FurnitureBuilds.BUILDS.getValue(5971).farmingXp)
        assertTrue(FurnitureBuilds.buildsOn(House.CENTREPIECE_SPACE, House.EXIT_PORTAL))
    }

    @Test
    fun `a hall's stair space is a staircase's foot or its top, and a rug leaves it bare`() {
        assertEquals(setOf(15377, 15378, 15379, 15380), FurnitureBuilds.siblings(15377, RoomType.SKILL_HALL))
        assertEquals(setOf(15377, 15378, 15379, 15381), FurnitureBuilds.siblings(15377, RoomType.SKILL_HALL_STAIRS))
        assertEquals(setOf(15387, 15388, 15389, 15391), FurnitureBuilds.siblings(15391))
        val oak = FurnitureBuilds.BUILDS.getValue(5644)
        assertEquals(listOf(13497, 13498, FurnitureBuilds.NONE), listOf("stairs", "top", "middle").map(oak::locFor))
        assertTrue(FurnitureBuilds.buildsAt(15377, 5644, RoomType.SKILL_HALL) && FurnitureBuilds.buildsAt(15391, 5654))
        assertEquals(5644, FurnitureBuilds.builtRow(mapOf(15380 to 13497), 15380, RoomType.SKILL_HALL))
        assertEquals(5644, FurnitureBuilds.builtRow(mapOf(15381 to 13498), 15377, RoomType.SKILL_HALL_STAIRS))
        // The rug: its corners, sides and middle, the stair space bare.
        assertEquals(5525, FurnitureBuilds.builtRow(mapOf(15377 to 6764, 15378 to 6763, 15379 to 6762), 15380, RoomType.SKILL_HALL))
        assertTrue(!FurnitureBuilds.buildsOn(15380, 6764))
        assertTrue(FurnitureBuilds.STAIRCASES.all { it in FurnitureBuilds.PLACES.getValue(RoomType.QUEST_HALL to 0) })
    }

    @Test
    fun `each combat ring space piece reads back as itself, and the racks, ropes and barriers are built locs`() {
        val space = (15277..15295).toSet()
        assertEquals(space, FurnitureBuilds.siblings(15292))
        for (row in 5633..5637) {
            val build = FurnitureBuilds.BUILDS.getValue(row)
            val built = space.associateWith { build.locFor(FurnitureBuilds.HOTSPOTS.getValue(it).variant) }.filterValues { it != FurnitureBuilds.NONE }
            assertEquals(row, FurnitureBuilds.builtRow(built, 15277), "row $row")
            assertTrue(FurnitureBuilds.buildsAt(15292, row), "row $row")
        }
        // The pedestals leave the middle bare; the beam leaves the pedestals' walls bare but for the one it shares.
        assertEquals(FurnitureBuilds.NONE, FurnitureBuilds.BUILDS.getValue(5636).locFor("floor_middle"))
        assertEquals(FurnitureBuilds.NONE, FurnitureBuilds.BUILDS.getValue(5637).locFor("pedestal_wall"))
        assertTrue(CombatRoom.RACKS.keys.all { it in FurnitureBuilds.BUILT_LOCS })
        assertTrue((CombatRoom.ROPES + 13145).all { it in FurnitureBuilds.BUILT_LOCS })
        assertTrue(29336 in FurnitureBuilds.UPGRADABLE && 29337 in FurnitureBuilds.UPGRADABLE)
    }

    @Test
    fun `the achievement gallery's pieces build on their places, have examines, and the occult altar takes the other two altars' materials`() {
        for ((space, rows) in listOf(29140 to 5991..5994, 29141 to 5997..5999, 29142 to 6000..6002, 29143 to 6003..6003, 29144 to 6004..6006, 29145 to 6007..6007)) {
            for (row in rows) assertTrue(FurnitureBuilds.buildsAt(space, row, RoomType.ACHIEVEMENT_GALLERY), "row $row")
        }
        // Every built piece shows an examine: the multilocs by the forms the client sends.
        val shown = listOf(29147, 29148, 29149, 29151, 29152, 29153, 29157, 29164, 29165, 29166, 29226) + (31858..31861) + (37492..37546) + listOf(50710, 50711, 50712, 29150, 29154, 29155, 29156)
        for (id in shown) assertTrue(osrsps.game.content.Examines.loc(id) != null, "loc $id")
        // Over the ancient altar, the lunar and dark altars' signets and runes; over the dark one, the ancient and lunar ones'.
        assertEquals(listOf(20613 to 1, 9075 to 10_000, 20615 to 1, 565 to 5_000, 566 to 5_000), AchievementGallery.occultMaterials(5991))
        assertEquals(listOf(20611 to 1, 26945 to 1, 20613 to 1, 9075 to 10_000), AchievementGallery.occultMaterials(5993))
        assertTrue(AchievementGallery.ALTARS.keys.all { it in FurnitureBuilds.UPGRADABLE } && 29154 in FurnitureBuilds.UPGRADABLE && 29156 !in FurnitureBuilds.UPGRADABLE)
    }

    @Test
    fun `the portal nexus room's pieces build on their places, have examines, and its amulets show their first option`() {
        for ((space, rows) in listOf(33346 to 5802..5804, 33347 to 5524..5526, 33351 to 5535..5537, 33352 to 5806..5807, 33353 to 5806..5807)) {
            for (row in rows) assertTrue(FurnitureBuilds.buildsAt(space, row, RoomType.PORTAL_NEXUS), "row $row")
        }
        for (id in (33408..33420)) assertTrue(osrsps.game.content.Examines.loc(id) != null, "loc $id")
        assertTrue(33408 in FurnitureBuilds.UPGRADABLE && 33409 in FurnitureBuilds.UPGRADABLE && 33410 !in FurnitureBuilds.UPGRADABLE)
        assertTrue((33411..33420).all { it in FurnitureBuilds.BUILT_LOCS })
        val state = HouseState(xericLeft = 3, digsiteLeft = 2)
        assertEquals(33413, PortalNexus.shown(state, PortalNexus.XERIC))
        assertEquals(33417, PortalNexus.shown(state, PortalNexus.DIGSITE))
        assertEquals(PortalNexus.XERIC, PortalNexus.shown(HouseState(), PortalNexus.XERIC))
        assertEquals(PortalNexus.XERIC, AchievementGallery.built(33413))
        assertEquals(PortalNexus.DIGSITE, AchievementGallery.built(33418))
    }

    @Test
    fun `the league hall's pieces build on their places, each pedestal space its own pedestal, and have examines`() {
        for ((space, rows) in listOf(41024 to 6008..6009, 41025 to 6008..6009, 41026 to 6008..6009, 41031 to 6010..6011, 41027 to 6013..6014,
            41028 to 6015..6016, 41029 to 6017..6018, 41030 to 6019..6020, 41034 to 6022..6022)) {
            for (row in rows) assertTrue(FurnitureBuilds.buildsAt(space, row, RoomType.LEAGUE_HALL), "row $row on $space")
        }
        assertTrue(!FurnitureBuilds.buildsAt(41031, 6012, RoomType.LEAGUE_HALL) && !FurnitureBuilds.buildsAt(41030, 6021, RoomType.LEAGUE_HALL), "the Leagues rewards are left out")
        assertEquals(mapOf(41024 to 41035, 41025 to 41065, 41026 to 41095).values.toList(), listOf(41024, 41025, 41026).map { FurnitureBuilds.BUILDS.getValue(6008).locFor(FurnitureBuilds.HOTSPOTS.getValue(it).variant) })
        val built = listOf(41035, 41050, 41065, 41080, 41095, 41110, 41155, 41157, 41159, 41162, 41165, 41172, 41179, 41180, 41182) + (41125..41130)
        for (id in built) assertTrue(osrsps.game.content.Examines.loc(id) != null && id in FurnitureBuilds.BUILT_LOCS, "loc $id")
    }
}
