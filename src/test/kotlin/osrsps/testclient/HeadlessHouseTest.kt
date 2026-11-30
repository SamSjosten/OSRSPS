package osrsps.testclient

import osrsps.game.AllSettings
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.math.abs
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir
import osrsps.game.InvObj
import osrsps.game.Inventory
import osrsps.game.PlayerOps
import osrsps.game.InventoryTab
import osrsps.game.NpcType
import osrsps.game.NpcTypes
import osrsps.game.ObjType
import osrsps.game.ObjTypes
import osrsps.game.PlayerSave
import osrsps.game.Skill
import osrsps.map.Tile
import osrsps.game.look.MakeoverCatalog
import osrsps.game.look.MakeoverPage
import osrsps.game.look.MakeoverScreen
import osrsps.game.skill.construction.Bedroom
import osrsps.game.skill.construction.Chapel
import osrsps.game.skill.construction.ConstructionLines
import osrsps.game.skill.construction.ServantJobs
import osrsps.game.skill.construction.ServantServing
import osrsps.game.skill.construction.Servants
import osrsps.game.skill.construction.ChapelRoom
import osrsps.game.skill.construction.GamesRoom
import osrsps.game.skill.construction.Hangman
import osrsps.game.skill.construction.Jester
import osrsps.game.skill.construction.TreasureHunt
import osrsps.game.skill.construction.ElementalBalance
import osrsps.game.skill.construction.PrizeChest
import osrsps.game.skill.construction.SuperiorGarden
import osrsps.game.skill.construction.SuperiorGardenLines
import osrsps.game.combat.Spells
import osrsps.game.content.CatLines
import osrsps.game.content.Cats
import osrsps.game.content.CustomVars
import osrsps.game.content.Emotes
import osrsps.game.combat.PvpInteraction
import osrsps.game.VarTypes
import osrsps.game.VarbitType
import osrsps.game.WearPos
import osrsps.game.World
import osrsps.game.dialogue.Chatbox
import osrsps.game.loc.LocType
import osrsps.game.loc.LocTypes
import osrsps.game.loc.StaticLocs
import osrsps.game.combat.SlayerHelm
import osrsps.game.npc.Npc
import osrsps.game.npc.NpcSpawn
import osrsps.game.skill.Cooking
import osrsps.game.skill.construction.CombatRoom
import osrsps.game.skill.construction.CostumeData
import osrsps.game.skill.construction.CostumeList
import osrsps.game.skill.construction.AchievementGallery
import osrsps.game.skill.construction.PortalNexus
import osrsps.game.skill.construction.HouseSaves
import osrsps.game.skill.construction.CostumeRoom
import osrsps.game.skill.construction.CostumeSet
import osrsps.game.skill.construction.Dungeon
import osrsps.game.skill.construction.Oubliette
import osrsps.game.skill.construction.TreasureRoom
import osrsps.game.skill.construction.EstateAgent
import osrsps.game.skill.construction.Furniture
import osrsps.game.skill.construction.FurnitureBuilds
import osrsps.game.skill.construction.FurnitureData
import osrsps.game.skill.construction.FurnitureOption
import osrsps.game.skill.construction.House
import osrsps.game.skill.construction.Kitchen
import osrsps.game.skill.construction.Houses
import osrsps.game.skill.construction.HouseRoom
import osrsps.game.skill.construction.RoomType
import osrsps.game.skill.construction.Stairs
import osrsps.game.skill.construction.Study
import osrsps.game.skill.construction.PortalChamber
import osrsps.game.skill.construction.PortalDestinations
import osrsps.game.skill.magic.TeleportObjs
import osrsps.game.zone.ZoneLoc
import osrsps.map.CollisionMap
import osrsps.map.LocCollisionType
import osrsps.map.LocShape

/**
 * Construction steps CON1 and CON2 through the headless client: the estate agent sells the starter house, the
 * Rimmington portal takes its owner in with building mode off (walls, doors, the exit portal, no hotspots) or on (the
 * hotspots, the exit portal on its own), the exit portal and a logout put them back outside, and the house is in the
 * save; in building mode a door hotspot adds a room, turned to fit, and removes it. The house's room templates here are
 * the cache's own zones (garden 232,881, parlour 232,887, kitchen 234,887, yard 233,880), with the door hotspots the 242
 * cache places in them. The rl-client scripts test-runner/examples/construction-house.json and construction-rooms.json
 * do the same on the real map.
 */
class HeadlessHouseTest {
    /** The skeleton guard (poh_skeleton), with the Wiki's levels. */
    private val treasureDemon = NpcType(TREASURE_DEMON_NPC, "Demon", ops = listOf(null, "Attack", null, null, null), stats = osrsps.game.NpcStats(attack = 68, defence = 71, strength = 70, hitpoints = 79), combatLevel = 82, internalName = "poh_demon")
    private val skeletonGuard = NpcType(SKELETON_GUARD_NPC, "Skeleton", ops = listOf(null, "Attack", null, null, null), stats = osrsps.game.NpcStats(attack = 15, defence = 17, strength = 18, hitpoints = 29), combatLevel = 22, internalName = "poh_skeleton")
    private val agent = NpcType(EstateAgent.ID, "Estate agent", ops = listOf("Talk-to", null, "Relocate", "Redecorate", null), internalName = "poh_estate_agent")
    private val dummyNpc = NpcType(DUMMY_NPC, "<col=00ffff>Combat dummy</col>", ops = listOf(null, "Attack", "Detach", "Upgrade", "Remove"), internalName = "poh_combat_dummy_npc")
    private val undeadDummyNpc = NpcType(UNDEAD_DUMMY_NPC, "<col=00ffff>Undead Combat dummy</col>", ops = listOf(null, "Attack", "Detach", "Upgrade", "Remove"), internalName = "poh_combat_dummy_undeadslayer_npc")
    /** The clay combat stone's 64 looks, poh_tbt_clay_000 to _333, with the Wiki's 40 hitpoints. */
    private val clayStones = (0..63).map { i ->
        NpcType(CLAY_STONE_NPC + i, "Clay attack stone", ops = listOf(null, GamesRoom.HIT, null, null, null), stats = osrsps.game.NpcStats(hitpoints = 40), internalName = "poh_tbt_clay_${i / 16}${i / 4 % 4}${i % 4}")
    }
    /** The Hangman game's mannequin, its ten stages (poh_hangman_armour1 to _armour10). */
    private val hangmen = (Hangman.STAGES + Hangman.LOST_STAGE).map { id ->
        NpcType(id, "Hangman game", ops = listOf(if (id == Hangman.LOST_STAGE) "Reset" else "Guess-letter", null, "Banish", null, null), internalName = "poh_hangman_armour${id - 143}")
    }
    /** The lesser elemental balance's sphere in each look, as the cache numbers them (green6 is 3401). */
    private val spheres = (listOf("" to 3370) + listOf("red", "blue", "green", "cyan").flatMapIndexed { c, colour ->
        (1..6).map { shade -> "_$colour$shade" to listOf(3371, 3377, 3383, 3402)[c] + shade - 1 }
    }.map { (look, id) -> look to if (look == "_green6") 3401 else id }).map { (look, id) ->
        NpcType(id, "Elemental balance", ops = listOf(null, "Banish", null, null, null), internalName = "poh_elemental_balance_1$look")
    }
    private val cook = NpcType(Servants.Servant.COOK.npc, "Cook", ops = listOf("Talk-to", null, null, null, null), internalName = "poh_servant_cook_woman")
    /** A kitten, as HeadlessCatsTest has it, for the menagerie's feeder. */
    private val kitten = NpcType(KITTEN_NPC, "Kitten", ops = listOf("Pick-up", null, "Talk-to", "Chase", "Interact"), internalName = "kittenpet1")
    private val rick = NpcType(Servants.Servant.RICK.npc, "Rick", ops = listOf("Talk-to", null, null, null, null), internalName = "poh_servant_dogsbody")
    private val demonButler = NpcType(Servants.Servant.DEMON_BUTLER.npc, "Demon butler", ops = listOf("Talk-to", null, null, null, null), internalName = "poh_servant_demon")
    private val treasureFairy = NpcType(TreasureHunt.FAIRY, "Treasure fairy", internalName = "poh_treasure_hunt_fairy")
    private val jackyJester = NpcType(Jester.JESTER, "Jacky Jester", ops = listOf("Banish", null, null, null, null), internalName = "poh_mimic")
    private val ornateDummyNpc = NpcType(ORNATE_DUMMY_NPC, "<col=00ffff>Ornate undead combat dummy</col>", ops = listOf(null, "Attack", "Detach", "Swap", "Remove"), internalName = "poh_combat_dummy_upgraded_undeadslayer_npc")

    private fun hotspot(id: Int, name: String, width: Int = 1) =
        LocType(id, name, ops = listOf(null, null, null, null, House.BUILD_OP), collision = LocCollisionType(width = width, length = width, interactType = 0))

    private fun built(id: Int, name: String) =
        LocType(id, name, ops = listOf(null, null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1, interactType = 0))

    private fun door(id: Int, op: String) = LocType(id, "Door", ops = listOf(op, null, null, null, null), collision = LocCollisionType(width = 1, length = 1))

    private val types = listOf(
        LocType(House.RIMMINGTON_PORTAL, "Portal", ops = listOf("Enter", "Home", "Build mode", "Friend's house", null), collision = LocCollisionType(width = 5, length = 2)),
        LocType(House.EXIT_PORTAL, "Portal", ops = listOf("Enter", "Lock", "Remove board advert", null, "Remove"), collision = LocCollisionType(width = 2, length = 2)),
        hotspot(House.CENTREPIECE_SPACE, "Centrepiece space", 2),
        hotspot(House.DOOR_HOTSPOT_LEFT, "Door hotspot"),
        hotspot(House.DOOR_HOTSPOT_RIGHT, "Door hotspot"),
        hotspot(CHAIR_SPACE, "Chair space"),
        hotspot(RUG_MIDDLE_SPACE, "Rug space"), hotspot(RUG_SIDE_SPACE, "Rug space"), hotspot(RUG_CORNER_SPACE, "Rug space"),
        LocType(WOODEN_LARDER, "Larder", ops = listOf("Search", null, null, null, "Remove"), collision = LocCollisionType(width = 2, length = 1)),
        LocType(BROWN_RUG_CORNER, "Rug", ops = listOf(null, null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1, interactType = 0)),
        LocType(BROWN_RUG_SIDE, "Rug", ops = listOf(null, null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1, interactType = 0)),
        LocType(BROWN_RUG_MIDDLE, "Rug", ops = listOf(null, null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1, interactType = 0)),
        hotspot(BOOKCASE_SPACE, "Bookcase space"), hotspot(SCROLL_SPACE, "Bookcase space"),
        hotspot(FIREPLACE_SPACE, "Fireplace space"), hotspot(CURTAIN_SPACE, "Curtain space"),
        built(WOODEN_BOOKCASE, "Wooden bookcase"), built(WOODEN_SCROLLS, "Wooden bookcase"),
        built(CLAY_FIREPLACE, "Clay fireplace"), built(TORN_CURTAINS, "Torn curtains"),
        hotspot(TABLE_SPACE, "Table space"), hotspot(DECORATION_SPACE, "Decoration space"),
        hotspot(FORMAL_CENTREPIECE, "Centrepiece space"), hotspot(HEDGE_END_SPACE, "Hedging"), hotspot(SMALL_FLOWER_SPACE, "Small plant"),
        built(GAZEBO, "Gazebo"), built(THORNY_HEDGE_END, "Thorny hedge"), built(SMALL_SUNFLOWER, "Sunflower"),
        hotspot(POOL_SPACE, "Pool space", 2), hotspot(THEME_FEATURE_SPACE, "Theme space", 2),
        // The achievement gallery's altar and jewellery box spaces, and what is built there (CON10j): the placed multilocs
        // carry no options of their own, as in the cache.
        hotspot(GALLERY_ALTAR_SPACE, "Altar space"), hotspot(GALLERY_BOX_SPACE, "Jewellery box space"),
        // Its boss lair space and the bare display, and two of the lairs it shows (CON10k), one tile each here.
        hotspot(GALLERY_LAIR_SPACE, "Boss lair space"), hotspot(GALLERY_DISPLAY_SPACE, "Display space"),
        // The cape hanger and three capes it shows (CON10l).
        LocType(AchievementGallery.CAPE_HANGER, "Cape hanger", ops = listOf(null, null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(MOUNTED_FIRE_CAPE, "Mounted Fire Cape", ops = listOf("Admire", null, null, "Take", null), collision = LocCollisionType(width = 1, length = 1)),
        LocType(MOUNTED_ATTACK_CAPE, "Mounted Attack Cape", ops = listOf("Admire", null, null, "Take", null), collision = LocCollisionType(width = 1, length = 1)),
        LocType(MOUNTED_ATTACK_CAPE + 1, "Mounted Attack Cape (t)", ops = listOf("Admire", null, null, "Take", null), collision = LocCollisionType(width = 1, length = 1)),
        // The portal nexus room's nexus and amulet spaces, its nexuses and its mounted amulets, bare and configured (CON10m).
        // The league hall's second pedestal space and its trophy case space, and what is built there (CON10o).
        hotspot(LEAGUE_PEDESTAL_SPACE, "Pedestal space", 2), hotspot(TROPHY_CASE_SPACE, "Trophy case space", 2),
        LocType(41065, "Trophy pedestal", ops = listOf(null, "Inspect", null, null, "Remove"), collision = LocCollisionType(width = 2, length = 2)),
        LocType(41155, "Oak trophy case", ops = listOf(null, "Open", null, null, "Remove"), collision = LocCollisionType(width = 2, length = 2)),
        hotspot(NEXUS_SPACE, "Portal Nexus space", 2), hotspot(AMULET_SPACE_A, "Amulet space"), hotspot(AMULET_SPACE_B, "Amulet space"),
        LocType(33408, "Portal Nexus", ops = listOf("Teleport", "Teleport Menu", "Configuration", "Upgrade", "Remove"), collision = LocCollisionType(width = 2, length = 2)),
        LocType(33409, "Portal Nexus", ops = listOf("Teleport", "Teleport Menu", "Configuration", "Upgrade", "Remove"), collision = LocCollisionType(width = 2, length = 2)),
        LocType(PortalNexus.XERIC, "Xeric's Talisman", ops = listOf(null, "Teleport menu", "Configuration", null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(PortalNexus.DIGSITE, "Digsite Pendant", ops = listOf(null, "Teleport menu", "Configuration", null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        *listOf("Look out", "Glade", "Inferno", "Heart", "Honour").mapIndexed { i, place ->
            LocType(33411 + i, "Xeric's Talisman", ops = listOf(place, "Teleport menu", "Configuration", null, "Remove"), collision = LocCollisionType(width = 1, length = 1))
        }.toTypedArray(),
        *listOf("Digsite", "Fossil Island", "Lithkren").mapIndexed { i, place ->
            LocType(33416 + i, "Digsite Pendant", ops = listOf(place, "Teleport menu", "Configuration", null, "Remove"), collision = LocCollisionType(width = 1, length = 1))
        }.toTypedArray(),
        LocType(AchievementGallery.BLANK_DISPLAY, "Boss lair display", ops = listOf("Configure", "Jars", null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(KRAKEN_DISPLAY, "Kraken display", ops = listOf("Configure", "Jars", null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(KQ_DISPLAY, "Kalphite Queen display", ops = listOf("Configure", "Jars", null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(ANCIENT_ALTAR, "Ancient Altar", ops = listOf("Venerate", null, null, "Upgrade", "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(AchievementGallery.OCCULT, "null", collision = LocCollisionType(width = 1, length = 1), multiloc = true),
        LocType(BASIC_BOX, "null", collision = LocCollisionType(width = 1, length = 1), multiloc = true),
        LocType(BASIC_BOX + 1, "null", collision = LocCollisionType(width = 1, length = 1), multiloc = true),
        hotspot(THRONE_SPACE, "Throne space"), hotspot(THRONE_SEATING_SPACE, "Seating space"), hotspot(THRONE_FLOOR_SPACE, "Floor space"),
        LocType(OAK_THRONE, "Throne", ops = listOf("Sit-on", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(THRONE_TEAK_BENCH, "Teak bench", ops = listOf("Sit-on", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        built(FLOOR_DECORATION, "Floor decoration"),
        hotspot(PET_HOUSE_SPACE, "Pet house space"), hotspot(HABITAT_FEATURE_SPACE, "Habitat space"), hotspot(HABITAT_MIDDLE_SPACE, "Habitat space"),
        hotspot(HABITAT_SIDE_SPACE, "Habitat space"), hotspot(HABITAT_CORNER_SPACE, "Habitat space"), hotspot(FurnitureBuilds.PET_FEEDER_SPACE, "Pet feeder space"),
        hotspot(ARENA_SPACE, "Arena space"), hotspot(SCRATCHING_POST_SPACE, "Scratching post space"), hotspot(PET_LIST_SPACE, "Pet list space"),
        built(OAK_SCRATCHING_POST, "Oak scratching post"), built(PET_LIST, "Pet list"), hotspot(ARENA_MAT_SPACE, "Arena space"), built(SIMPLE_ARENA, "Simple arena"), built(ARENA_MAT, "Arena"),
        LocType(OAK_PET_HOUSE, "Oak house", ops = listOf("View", null, null, "Upgrade", "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(OAK_PET_HOUSE + 1, "Teak house", ops = listOf("View", null, null, "Upgrade", "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        built(GRASSLAND, "Grassland"), built(GRASSLAND + 6, "Grassland"), built(GRASSLAND + 12, "Grassland"), built(STUMP, "Tree stump"), built(OAK_FEEDER, "Oak feeder"),
        LocType(THEME_EDGE_SPACE, "Theme space", collision = LocCollisionType(width = 1, length = 1, interactType = 0)),
        LocType(THEME_OUTER_SPACE, "Theme space", collision = LocCollisionType(width = 1, length = 1, interactType = 0)),
        LocType(THEME_PATH_CORNER_SPACE, "Theme space", collision = LocCollisionType(width = 1, length = 1, interactType = 0)),
        LocType(RESTORATION_POOL, "Pool of Restoration", ops = listOf("Drink", null, null, "Upgrade", "Remove"), collision = LocCollisionType(width = 2, length = 2)),
        LocType(RESTORATION_POOL + 2, "Pool of Rejuvenation", ops = listOf("Drink", null, null, "Upgrade", "Remove"), collision = LocCollisionType(width = 2, length = 2)),
        LocType(SuperiorGarden.OBELISK, "Obelisk", ops = listOf("Activate", "Teleport to destination", "Set destination", null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(osrsps.game.content.SpiritTrees.HOUSE_TREE, "Spirit tree", ops = listOf("Travel", null, "Last-destination", null, "Remove"), collision = LocCollisionType(width = 2, length = 2)),
        LocType(osrsps.game.content.FairyRings.HOUSE_RING, "Fairy ring", ops = listOf("Zanaris", "Configure", "Last-destination", null, "Remove"), collision = LocCollisionType(width = 2, length = 2)),
        LocType(RESTORATION_POOL + 1, "Pool of Revitalisation", ops = listOf("Drink", null, null, "Upgrade", "Remove"), collision = LocCollisionType(width = 2, length = 2)),
        LocType(ZEN_THEME, "Zen theme", ops = listOf(null, null, null, null, "Remove"), collision = LocCollisionType(width = 2, length = 2)),
        LocType(ZEN_THEME - 3, "Zen garden", collision = LocCollisionType(width = 1, length = 1, interactType = 0)),
        LocType(ZEN_THEME - 1, "Zen garden", collision = LocCollisionType(width = 1, length = 1, interactType = 0)),
        LocType(ZEN_THEME - 4, "Zen garden", collision = LocCollisionType(width = 1, length = 1, interactType = 0)),
        built(WOOD_TABLE, "Table"), built(GREENMAN, "Greenman carving"),
        hotspot(STOVE_SPACE, "Stove space"), hotspot(SHELF_SPACE, "Shelf space"), hotspot(CROCKERY_SPACE, "Shelf space"), hotspot(SINK_SPACE, "Sink space"),
        built(FIREPIT, "Firepit"), built(PUMP, "Pump and drain"),
        LocType(WOODEN_SHELVES, "Shelves", ops = listOf("Search", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1, interactType = 0)),
        LocType(WOODEN_CROCKERY, "Shelves", ops = listOf("Search", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1, interactType = 0)),
        LocType(LARDER_SPACE, "Larder space", ops = listOf(null, null, null, null, House.BUILD_OP), collision = LocCollisionType(width = 2, length = 1, interactType = 0)),
        LocType(House.WALL, "null", collision = LocCollisionType(width = 1, length = 1)),
        LocType(CRUDE_CHAIR, "Chair", ops = listOf("Sit-on", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        hotspot(WORKBENCH_SPACE, "Workbench space"), hotspot(WORKBENCH_STOOL_SPACE, "Nothing"),
        hotspot(TOOL_SPACE_A, "Tool space"), hotspot(TOOL_SPACE_B, "Tool space"), hotspot(TOOL_SPACE_C, "Tool space"),
        built(WOODEN_WORKBENCH, "Workbench"), built(STOOL, "Stool"),
        LocType(TOOLS_1, "Tools", ops = listOf("Search", null, null, "Upgrade", "Remove"), collision = LocCollisionType(width = 1, length = 1, interactType = 0)),
        LocType(TOOLS_2, "Tools", ops = listOf("Search", null, null, "Upgrade", "Remove"), collision = LocCollisionType(width = 1, length = 1, interactType = 0)),
        hotspot(TREE_SPACE, "Tree space"), hotspot(SMALL_PLANT_SPACE, "Small Plant space 1"),
        built(DEAD_TREE, "Dead Tree"), built(PLANT, "Plant"),
        hotspot(STAIR_SPACE, "Stair Space", 2), hotspot(STAIR_TOP_SPACE, "Stair Space", 2),
        hotspot(House.DUNGEON_DOOR_HOTSPOT, "Door hotspot"), hotspot(DUNGEON_LIGHTING_SPACE, "Lighting space"), built(DUNGEON_CANDLES, "Candles"),
        LocType(House.DUNGEON_WALL, "", collision = LocCollisionType(width = 1, length = 1)),
        hotspot(GUARD_SPACE, "Guard space", 2), LocType(SKELETON_GUARD, "Bones", ops = listOf(null, null, null, null, "Remove"), collision = LocCollisionType(width = 2, length = 2, interactType = 0)),
        hotspot(DUNGEON_TRAP_SPACE, "Trap space"), hotspot(DUNGEON_DOOR_SPACE, "Door space"), hotspot(DUNGEON_DOOR_SPACE + 1, "Door space"), hotspot(LEVER_SPACE, "Lever space"),
        LocType(OAK_LEVER, "Lever", ops = listOf("Pull", "Challenge-mode", null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        built(SPIKE_TRAP, "Spike trap"), built(SPIKE_TRAP + 5, "Spike hidden"),
        hotspot(Oubliette.PIT_MIDDLE, "Floor space"), hotspot(PIT_FLOOR_SPACE, "Floor space"), hotspot(CAGE_DOOR_SPACE, "Prison space"), hotspot(LADDER_SPACE, "Ladder space"), hotspot(TRAPDOOR_SPACE, "Trapdoor space"),
        built(FLAME_PIT, "Fire"), door(OAK_CAGE_DOOR + 1, "Close"),
        hotspot(PIT_MIDDLE_SPACE, "Floor space mid"), built(OUBLIETTE_SPIKES, "Spikes"),
        built(Oubliette.LESSER_CAGE, "Lesser magic cage"), built(Oubliette.GREATER_CAGE, "Greater magic cage"),
        hotspot(TREASURE_SPACE, "Treasure space"), hotspot(MONSTER_SPACE, "Monster space", 2),
        LocType(OAK_CHEST, "Oak chest", ops = listOf("Open", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(OAK_CHEST + 1, "Oak chest", ops = listOf("Search", null, null, null, null), collision = LocCollisionType(width = 1, length = 1)),
        LocType(TREASURE_DEMON, "Demon", ops = listOf(null, null, null, null, "Remove"), collision = LocCollisionType(width = 2, length = 2, interactType = 0)),
        LocType(FLOOR_PITFALL, "Pitfall", collision = LocCollisionType(width = 1, length = 1, interactType = 0)),
        LocType(THRONE_STEEL_CAGE, "Steel cage", ops = listOf(null, null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1, interactType = 0)),
        LocType(OAK_CAGE_DOOR, "Door", ops = listOf("Open", "Pick-lock", "Force", null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(OAK_TRAPDOOR, "Oak trapdoor", ops = listOf("Open", null, null, "Remove-room", "Remove"), collision = LocCollisionType(width = 1, length = 1, interactType = 0)),
        LocType(OAK_TRAPDOOR + 3, "Oak trapdoor", ops = listOf("Go-down", "Close", null, "Remove-room", "Remove"), collision = LocCollisionType(width = 1, length = 1, interactType = 0)),
        LocType(OAK_LADDER, "Ladder", ops = listOf("Climb", null, null, "Remove-room", "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(OAK_DUNGEON_DOOR, "Door", ops = listOf("Open", "Pick-lock", "Force", null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(OAK_DUNGEON_DOOR + 1, "Door", ops = listOf("Open", "Pick-lock", "Force", null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        door(OAK_DUNGEON_DOOR + 6, "Close"), door(OAK_DUNGEON_DOOR + 7, "Close"),
        LocType(OAK_STAIRS, "Staircase", ops = listOf("Climb-up", null, null, "Remove-room", "Remove"), collision = LocCollisionType(width = 2, length = 2)),
        LocType(OAK_STAIRS_TOP, "Staircase", ops = listOf("Climb-down", null, null, "Remove-room", "Remove"), collision = LocCollisionType(width = 2, length = 2)),
        door(House.DOOR_LEFT, "Open"), door(House.DOOR_RIGHT, "Open"), door(House.DOOR_LEFT_OPEN, "Close"), door(House.DOOR_RIGHT_OPEN, "Close"),
        hotspot(RING_WALL_SPACE, "Combat ring space"), hotspot(RING_FLOOR_SPACE, "Combat ring space"), hotspot(STORAGE_SPACE, "Storage space"),
        LocType(BOXING_ROPE, "Boxing ring", ops = listOf("Climb-over", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        built(BOXING_MAT, "Boxing mat"),
        hotspot(RING_CORNER_SPACE, "Combat ring space"), hotspot(PEDESTAL_WALL_SPACE, "Combat ring space"),
        LocType(BOXING_CORNER, "Boxing ring", ops = listOf("Climb-over", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(BARRIER, "Magic barrier", ops = listOf("Walk-through", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        hotspot(DUMMY_SPACE, "Combat dummy space"),
        LocType(COMBAT_DUMMY, "Combat dummy", ops = listOf("Attach", null, null, "Upgrade", "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        hotspot(FLOOR_NW_SPACE, "Combat ring space"), hotspot(FLOOR_N_SPACE, "Combat ring space"), hotspot(FLOOR_NE_SPACE, "Combat ring space"),
        LocType(BEAM_MIDDLE, "Balance beam", ops = listOf("Stand-on", null, null, "Get-down", "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(BEAM_LEFT, "Balance beam", ops = listOf("Stand-on", null, null, "Get-down", "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(BEAM_RIGHT, "Balance beam", ops = listOf("Stand-on", null, null, "Get-down", "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(GLOVE_RACK, "Glove Rack", ops = listOf("Search", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1, interactType = 0)),
        LocType(GamesRoom.Stone.CLAY.loc, "Clay attack stone", ops = listOf("Set-up", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(GamesRoom.DARTBOARD, "Dartboard", ops = listOf("Throw-at", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(GamesRoom.ARCHERY_TARGET, "Archery target", ops = listOf("Shoot-at", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(GamesRoom.HOOP_AND_STICK, "Hoop and stick", ops = listOf("Hoop", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(ELEMENTAL_SPHERE, "Elemental sphere", ops = listOf(null, null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(MAHOGANY_TELESCOPE, "Telescope", ops = listOf("Observe", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(TEAK_EAGLE_LECTERN, "Lectern", ops = listOf("Study", "Create-last", null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(PortalChamber.FOCI.first(), "Teleportation focus", ops = listOf("Direct-portal", null, null, null, "Remove"), collision = LocCollisionType(width = 2, length = 2)),
        LocType(PortalDestinations.FRAMES.first(), "Portal frame", ops = listOf(null, null, null, null, "Remove"), collision = LocCollisionType(width = 2, length = 1)),
        LocType(TEAK_LUMBRIDGE_PORTAL, "Lumbridge Portal", ops = listOf("Enter", null, null, null, "Remove"), collision = LocCollisionType(width = 2, length = 1)),
        hotspot(CHEST_SPACE, "Treasure chest space"),
        hotspot(ICON_SPACE, "Icon space"),
        hotspot(ALTAR_SPACE, "Altar space"),
        hotspot(STATUE_SPACE, "Statue space"),
        hotspot(WINDOW_SPACE, "Window space"),
        hotspot(LAMP_SPACE, "Lamp space"),
        hotspot(BED_SPACE, "Bed space"),
        LocType(Bedroom.WARDROBES.first(), "Shoe box", ops = listOf("Change-clothes", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(Bedroom.DRESSERS.first(), "Shaving stand", ops = listOf("Preen", "Haircut", "Shave", null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        hotspot(WARDROBE_SPACE, "Wardrobe space"),
        hotspot(DRESSER_SPACE, "Dresser space"),
        built(OAK_BED, "Bed"),
        LocType(OAK_BURNER, "Incense burner", ops = listOf("Light", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(OAK_BURNER + 1, "Incense burner", ops = listOf("Re-light", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(WOODEN_TORCHES, "Torch", ops = listOf("Light", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(WOODEN_TORCHES + 1, "Torch", ops = listOf(null, null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        built(ZAMORAK_SYMBOL, "Zamorak symbol"),
        LocType(OAK_ALTAR, "Altar", ops = listOf("Pray", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(OAK_ALTAR + 1, "Altar", ops = listOf("Pray", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        built(SMALL_STATUE, "Small statue"),
        built(SMALL_STATUE + 6, "Small statue"),
        built(DECORATIVE_WINDOW, "Decorative window"),
        built(ZAMORAK_WINDOW, "Decorative window"),
        LocType(OAK_TREASURE_CHEST, "Treasure chest", ops = listOf("Open", null, null, "Upgrade", "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(TEAK_TREASURE_CHEST, "Treasure chest", ops = listOf("Open", null, null, "Upgrade", "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(OAK_TREASURE_CHEST + 1, "Treasure chest", ops = listOf("Search", "Close", null, null, null), collision = LocCollisionType(width = 1, length = 1)),
        LocType(Hangman.GAME, "Hangman game", ops = listOf("Activate", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(ServantServing.BELL_PULLS[0], "Rope bell-pull", ops = listOf("Ring"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(ServantJobs.MONEY_BAG, "Servant's money bag", ops = listOf("Use", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(OAK_PRIZE_CHEST, "Oak prize chest", ops = listOf("Open", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(OAK_PRIZE_CHEST - 1, "Oak prize chest", ops = listOf(null, null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(ElementalBalance.GAMES.first(), "Elemental balance", ops = listOf("Activate", null, null, null, "Remove"), collision = LocCollisionType(width = 1, length = 1)),
        LocType(TreasureHunt.GAME, "Treasure Hunt Fairy House", ops = listOf("Activate", null, null, null, "Remove"), collision = LocCollisionType(width = 2, length = 2)),
        LocType(TreasureHunt.OPEN, "Treasure Hunt Fairy House", ops = listOf("Activate", null, null, null, "Remove"), collision = LocCollisionType(width = 2, length = 2)),
        LocType(Jester.GAME, "Jacky Jester", ops = listOf("Activate", null, null, null, "Remove"), collision = LocCollisionType(width = 2, length = 2)),
        LocType(Jester.EMPTY_BOX, "Jacky Jester", ops = listOf("Activate", null, null, null, null), collision = LocCollisionType(width = 2, length = 2)),
    ).associateBy { it.id }

    /** The four door hotspot pairs of a template zone at [x], [z] on the sides [sides] (0 west, 1 north, 2 east, 3 south), as the cache places them. */
    private fun doors(x: Int, z: Int, sides: List<Int>): List<ZoneLoc> = sides.flatMap { side ->
        when (side) {
            0 -> listOf(ZoneLoc(House.DOOR_HOTSPOT_LEFT, LocShape.WALL_STRAIGHT, 0, x, z + 4, 0), ZoneLoc(House.DOOR_HOTSPOT_RIGHT, LocShape.WALL_STRAIGHT, 0, x, z + 3, 0))
            1 -> listOf(ZoneLoc(House.DOOR_HOTSPOT_LEFT, LocShape.WALL_STRAIGHT, 1, x + 4, z + 7, 0), ZoneLoc(House.DOOR_HOTSPOT_RIGHT, LocShape.WALL_STRAIGHT, 1, x + 3, z + 7, 0))
            2 -> listOf(ZoneLoc(House.DOOR_HOTSPOT_LEFT, LocShape.WALL_STRAIGHT, 2, x + 7, z + 3, 0), ZoneLoc(House.DOOR_HOTSPOT_RIGHT, LocShape.WALL_STRAIGHT, 2, x + 7, z + 4, 0))
            else -> listOf(ZoneLoc(House.DOOR_HOTSPOT_LEFT, LocShape.WALL_STRAIGHT, 3, x + 3, z, 0), ZoneLoc(House.DOOR_HOTSPOT_RIGHT, LocShape.WALL_STRAIGHT, 3, x + 4, z, 0))
        }
    }

    /** [doors]' places with the dungeon's one door hotspot (step CON10e). */
    private fun dungeonDoors(x: Int, z: Int, sides: List<Int>): List<ZoneLoc> = doors(x, z, sides).map { it.copy(id = House.DUNGEON_DOOR_HOTSPOT) }

    private fun server(dir: Path) = TestServer(dir) { crcs, millis ->
        val objs = arrayOfNulls<ObjType>(Furniture.ANY_NAILS + 1)
        // The teleport spells and their tablets, for the lecterns.
        for (type in osrsps.game.skill.magic.TeleportObjs.all) objs[type.id] = type
        // The banana with its noted form, for Ape Atoll's portal.
        objs[TeleportObjs.BANANA] = ObjType(TeleportObjs.BANANA, "Banana", certlink = NOTED_BANANA)
        objs[NOTED_BANANA] = ObjType(NOTED_BANANA, "Banana", stackable = true, certlink = TeleportObjs.BANANA, certtemplate = 799)
        objs[EstateAgent.COINS] = ObjType(EstateAgent.COINS, "Coins", stackable = true)
        // The ranging games' weapons (CON6g), with the Wiki's ranged numbers from the resources.
        objs[BRONZE_DART] = ObjType(BRONZE_DART, "Bronze dart", stackable = true, iops = listOf(null, "Wield", null, null, "Drop"), wearpos1 = WearPos.WEAPON, internalName = "bronze_dart")
        objs[SHORTBOW] = ObjType(SHORTBOW, "Shortbow", iops = listOf(null, "Wield", null, null, "Drop"), wearpos1 = WearPos.WEAPON, params = mapOf(4 to 8, 14 to 4), internalName = "shortbow", category = 64)
        objs[BRONZE_ARROW] = ObjType(BRONZE_ARROW, "Bronze arrow", stackable = true, iops = listOf(null, "Wield", null, null, "Drop"), wearpos1 = WearPos.AMMO, params = mapOf(12 to 7), internalName = "bronze_arrow")
        for (id in listOf(AIR_STAFF, FIRE_STAFF, AIR_BATTLESTAFF, FIRE_BATTLESTAFF, MYSTIC_AIR_STAFF)) objs[id] = ObjType(id, "Staff", iops = listOf(null, "Wield", null, null, "Drop"), wearpos1 = WearPos.WEAPON)
        objs[FIRE_RUNE] = ObjType(FIRE_RUNE, "Fire rune", stackable = true)
        objs[AIR_RUNE] = ObjType(AIR_RUNE, "Air rune", stackable = true)
        objs[MIND_RUNE] = ObjType(MIND_RUNE, "Mind rune", stackable = true)
        // As HeadlessMagicTest's: Fire Strike's obj as the cache has it, for the elemental balance.
        objs[FIRE_STRIKE_OBJ] = ObjType(
            FIRE_STRIKE_OBJ, "Fire Strike", internalName = "13_fire_strike",
            params = mapOf(601 to "Fire Strike", 604 to 13, 596 to (218 shl 16 or FIRE_STRIKE), 365 to MIND_RUNE, 366 to 1, 367 to FIRE_RUNE, 368 to 3, 369 to AIR_RUNE, 370 to 2, 1935 to 8),
        )
        objs[PrizeChest.KEY] = ObjType(PrizeChest.KEY, "Prize key", internalName = "poh_prize_key")
        objs[TreasureHunt.STONE] = ObjType(TreasureHunt.STONE, "Treasure stone", iops = listOf("Feel", null, null, null, "Drop"), internalName = "poh_treasure_hunt_stone")
        objs[PLANK] = ObjType(PLANK, "Plank")
        objs[Study.SOFT_CLAY] = ObjType(Study.SOFT_CLAY, "Soft clay")
        objs[BOLT_OF_CLOTH] = ObjType(BOLT_OF_CLOTH, "Bolt of cloth")
        // The gallery's materials (CON10j), and the rings of dueling and games necklaces the jewellery file needs, with
        // their worn options as the cache has them.
        for ((id, name) in listOf(LIMESTONE_BRICK to "Limestone brick", MAGIC_STONE to "Magic stone", ANCIENT_SIGNET to "Ancient signet", LUNAR_SIGNET to "Lunar signet",
            ARCEUUS_SIGNET to "Arceuus signet", PHARAOHS_SCEPTRE to "Pharaoh's sceptre", PHARAOHS_SCEPTRE_CHARGED to "Pharaoh's sceptre")) objs[id] = ObjType(id, name)
        objs[JAR_OF_DIRT] = ObjType(JAR_OF_DIRT, "Jar of Dirt")
        for ((id, name) in listOf(FIRE_CAPE to "Fire cape", ATTACK_CAPE to "Attack cape", ATTACK_CAPE + 2 to "Attack hood")) objs[id] = ObjType(id, name)
        objs[JAR_OF_SAND] = ObjType(JAR_OF_SAND, "Jar of Sand")
        objs[ROPE] = ObjType(ROPE, "Rope")
        objs[RED_DYE] = ObjType(RED_DYE, "Red dye")
        // The portal nexus room's materials, the ancient tablet, and the digsite pendants the jewellery file needs (CON10m).
        for ((id, name) in listOf(MARBLE_BLOCK to "Marble block", XERIC_INERT to "Xeric's talisman (inert)", CURATORS_MEDALLION to "Curator's medallion",
            PortalNexus.ANCIENT_TABLET to "Ancient tablet")) objs[id] = ObjType(id, name)
        for ((id, name) in listOf(GOLD_LEAF to "Gold leaf", LIZARDMAN_FANG to "Lizardman fang")) objs[id] = ObjType(id, name, stackable = id == LIZARDMAN_FANG)
        for (charges in 1..5) {
            val id = PortalNexus.DIGSITE_PENDANT_1 + charges - 1
            val worn = listOf("Digsite", "Fossil Island", "Lithkren Dungeon").withIndex().associate { (i, place) -> osrsps.game.EquipmentTab.PARAM_WORN_OP1 + i to place as Any }
            objs[id] = ObjType(id, "Digsite pendant ($charges)", params = worn, internalName = "necklace_of_digsite_$charges")
        }
        for ((id, name) in listOf(ASTRAL_RUNE to "Astral rune", BLOOD_RUNE to "Blood rune", SOUL_RUNE to "Soul rune")) objs[id] = ObjType(id, name, stackable = true)
        for ((first, name, key, places) in listOf(
            listOf(DUELING_8, "Ring of dueling", "ring_of_dueling", listOf("Emir's Arena", "Castle Wars", "Ferox Enclave", "Fortis Colosseum")),
            listOf(GAMES_8, "Games necklace", "necklace_of_minigames", listOf("Burthorpe", "Barbarian Outpost", "Corporeal Beast", "Tears of Guthix", "Wintertodt Camp")),
        )) {
            @Suppress("UNCHECKED_CAST")
            val worn = (places as List<String>).withIndex().associate { (i, place) -> osrsps.game.EquipmentTab.PARAM_WORN_OP1 + i to place as Any }
            for (charges in 8 downTo 1) {
                val id = first as Int + (8 - charges) * 2
                objs[id] = ObjType(id, "$name($charges)", params = worn, internalName = "${key}_$charges")
            }
        }
        objs[LIT_CANDLE] = ObjType(LIT_CANDLE, "Lit candle")
        objs[SOFT_CLAY] = ObjType(SOFT_CLAY, "Soft clay")
        objs[TEA_LEAVES] = ObjType(TEA_LEAVES, "Tea leaves")
        objs[MILK] = ObjType(MILK, "Bucket of milk")
        objs[STEEL_NAILS] = ObjType(STEEL_NAILS, "Steel nails", stackable = true)
        objs[BRONZE_NAILS] = ObjType(BRONZE_NAILS, "Bronze nails", stackable = true)
        objs[Furniture.ANY_NAILS] = ObjType(Furniture.ANY_NAILS, "Nails")
        objs[HAMMER] = ObjType(HAMMER, "Hammer")
        objs[SAW] = ObjType(SAW, "Saw")
        objs[EstateAgent.GUIDE_BOOK] = ObjType(EstateAgent.GUIDE_BOOK, "Construction guide")
        objs[STEEL_BAR] = ObjType(STEEL_BAR, "Steel bar")
        objs[OAK_PLANK] = ObjType(OAK_PLANK, "Oak plank")
        objs[TEAK_PLANK] = ObjType(TEAK_PLANK, "Teak plank")
        objs[GREENMAN_ITEM] = ObjType(GREENMAN_ITEM, "Greenman carving")
        objs[KETTLE] = ObjType(KETTLE, "Kettle")
        objs[CLAY_TEAPOT] = ObjType(CLAY_TEAPOT, "Teapot")
        objs[CLAY_CUP] = ObjType(CLAY_CUP, "Empty cup")
        objs[BUCKET] = ObjType(BUCKET, "Bucket")
        objs[BUCKET_OF_WATER] = ObjType(BUCKET_OF_WATER, "Bucket of water")
        objs[CHISEL] = ObjType(CHISEL, "Chisel")
        objs[BAGGED_DEAD_TREE] = ObjType(BAGGED_DEAD_TREE, "Bagged dead tree")
        objs[BAGGED_PLANT_1] = ObjType(BAGGED_PLANT_1, "Bagged plant 1")
        objs[WATERING_CAN_8] = ObjType(WATERING_CAN_8, "Watering can(8)")
        objs[KITTEN_OBJ] = ObjType(KITTEN_OBJ, "Pet kitten")
        objs[Dungeon.LOCKPICK] = ObjType(Dungeon.LOCKPICK, "Lockpick")
        objs[osrsps.game.content.LumbridgeSwamp.DRAMEN_STAFF] = ObjType(osrsps.game.content.LumbridgeSwamp.DRAMEN_STAFF, "Dramen staff", iops = listOf(null, "Wield", null, null, "Drop"), wearpos1 = WearPos.WEAPON, internalName = "dramen_staff")
        objs[KNIFE] = ObjType(KNIFE, "Knife")
        objs[BONES] = ObjType(BONES, "Bones", iops = listOf("Bury", null, null, null, "Drop"), certlink = NOTED_BONES, category = ServantJobs.BONES_CATEGORY)
        objs[NOTED_BONES] = ObjType(NOTED_BONES, "Bones", stackable = true, certlink = BONES, certtemplate = 799)
        objs[TINDERBOX] = ObjType(TINDERBOX, "Tinderbox")
        objs[OAK_LOGS] = ObjType(OAK_LOGS, "Oak logs")
        objs[MAHOGANY_PLANK] = ObjType(MAHOGANY_PLANK, "Mahogany plank")
        objs[BAGGED_THORNY_HEDGE] = ObjType(BAGGED_THORNY_HEDGE, "Thorny hedge (bagged)")
        objs[BAGGED_SUNFLOWER] = ObjType(BAGGED_SUNFLOWER, "Bagged sunflower")
        objs[PORCELAIN_TEA] = ObjType(PORCELAIN_TEA, "Cup of tea", iops = listOf("Drink", null, "Empty", null, "Drop"))
        objs[PORCELAIN_TEA + 1] = ObjType(PORCELAIN_TEA + 1, "Cup of tea", iops = listOf("Drink", null, "Empty", null, "Drop"))
        objs[PORCELAIN_CUP] = ObjType(PORCELAIN_CUP, "Porcelain cup")
        objs[MARRENTILL] = ObjType(MARRENTILL, "Marrentill")
        objs[SLAYER_HELMET] = ObjType(SLAYER_HELMET, "Slayer helmet", wearpos1 = WearPos.HEAD)
        objs[SLAYER_HELMET_I] = ObjType(SLAYER_HELMET_I, "Slayer helmet (i)", wearpos1 = WearPos.HEAD)
        for (gloves in listOf(CombatRoom.RED_GLOVES, CombatRoom.BLUE_GLOVES)) {
            objs[gloves] = ObjType(gloves, "Boxing gloves", iops = listOf(null, "Wear", null, null, "Drop"), wearpos1 = WearPos.WEAPON, wearpos2 = WearPos.SHIELD, wearpos3 = WearPos.HANDS)
        }
        objs[CombatRoom.PUGEL] = ObjType(CombatRoom.PUGEL, "Pugel", wearpos1 = WearPos.WEAPON, wearpos2 = WearPos.SHIELD, internalName = "poh_pugel")
        objs[WOODEN_SHIELD] = ObjType(WOODEN_SHIELD, "Wooden shield", wearpos1 = WearPos.SHIELD)
        for (id in listOf(Cooking.SHRIMPS.raw, Cooking.SHRIMPS.cooked, Cooking.SHRIMPS.burnt)) objs[id] = ObjType(id, "Shrimps")
        val garden = RoomType.GARDEN
        val parlour = RoomType.PARLOUR
        val kitchen = RoomType.KITCHEN
        val dining = RoomType.DINING_ROOM
        val workshop = RoomType.WORKSHOP
        val hall = RoomType.SKILL_HALL
        val hallTop = RoomType.SKILL_HALL_STAIRS
        val combat = RoomType.COMBAT_ROOM
        val costume = RoomType.COSTUME_ROOM
        val formal = RoomType.FORMAL_GARDEN
        val superior = RoomType.SUPERIOR_GARDEN
        val menagerie = RoomType.MENAGERIE_OUTDOORS
        val indoors = RoomType.MENAGERIE_INDOORS
        val throneRoom = RoomType.THRONE_ROOM
        val chapel = RoomType.CHAPEL
        val bedroom = RoomType.BEDROOM
        val npcTypes = NpcTypes.of(agent, dummyNpc, undeadDummyNpc, ornateDummyNpc, *clayStones.toTypedArray(), *hangmen.toTypedArray(), jackyJester, treasureFairy, NpcType(osrsps.game.content.SpiritTrees.SMALL_HEAD, "Spirit tree"), rick, kitten, demonButler, cook, *spheres.toTypedArray(), skeletonGuard, treasureDemon)
        World(
            crcs,
            CollisionMap().apply {
                markLoaded(garden.templateX shr 6, garden.templateZ shr 6)
                markLoaded(PORTAL_X shr 6, PORTAL_Z shr 6)
                markLoaded(AGENT_X shr 6, AGENT_Z shr 6)
                // Where the superior garden's teleports go.
                markLoaded(ZANARIS_RING.x shr 6, ZANARIS_RING.z shr 6)
                osrsps.game.content.SpiritTreeSpot.GRAND_EXCHANGE.landing!!.let { markLoaded(it.x shr 6, it.z shr 6) }
                for (o in osrsps.game.content.WildernessObelisks.ALL) markLoaded(o.x shr 6, o.z shr 6)
                // The achievement gallery's template, a map square north of the others.
                markLoaded(RoomType.ACHIEVEMENT_GALLERY.templateX shr 6, RoomType.ACHIEVEMENT_GALLERY.templateZ shr 6)
                // Where the jewellery box's Castle Wars teleport lands.
                markLoaded(2440 shr 6, 3090 shr 6)
                // Where the mounted amulets' Xeric's Glade and Digsite go (CON10m).
                markLoaded(1752 shr 6, 3566 shr 6)
                markLoaded(3341 shr 6, 3445 shr 6)
            },
            objTypes = ObjTypes(objs),
            rangedWeapons = osrsps.game.combat.RangedWeapons.load(ObjTypes(objs), osrsps.game.SeqNames.NONE, osrsps.game.SpotanimNames.NONE),
            spells = osrsps.game.combat.Spells.load(ObjTypes(objs), osrsps.game.SeqNames.NONE, osrsps.game.SpotanimNames.NONE),
            npcTypes = npcTypes,
            // Zanaris's code, as HeadlessFairyRingsTest's (the log's line a stand-in).
            fairyRingCodes = osrsps.game.content.FairyRingCodes(listOf(osrsps.game.content.FairyRingCode(321, 57, osrsps.game.content.FairyRings.ZANARIS_CODE, ZANARIS_RING, description = "<br>bks line", textComponent = 60, faveIconComponent = 61))),
            // The combat stones' entry from the resources (the dummies' too), so Hit fights them as live.
            npcCombat = osrsps.game.combat.NpcCombat.load(npcTypes, osrsps.game.SeqNames.NONE),
            // Rick stands beside the estate agent as if at the Servants' Guild (outside any house is all hiring needs).
            npcSpawns = listOf(NpcSpawn(agent, AGENT_X, AGENT_Z, source = "test"), NpcSpawn(rick, AGENT_X + 2, AGENT_Z + 2, source = "test")),
            locTypes = LocTypes(types),
            staticLocs = StaticLocs().apply {
                add(ZoneLoc(House.RIMMINGTON_PORTAL, LocShape.CENTREPIECE_STRAIGHT, 1, PORTAL_X, PORTAL_Z, 0))
                add(ZoneLoc(House.CENTREPIECE_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, garden.templateX + 3, garden.templateZ + 3, 0))
                doors(garden.templateX, garden.templateZ, listOf(0, 1, 2, 3)).forEach(::add)
                // A tree space and a small plant space, one tile each (the cache's tree space is 2 by 2).
                add(ZoneLoc(TREE_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, garden.templateX + 6, garden.templateZ + 6, 0))
                add(ZoneLoc(SMALL_PLANT_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, garden.templateX + 1, garden.templateZ + 6, 0))
                add(ZoneLoc(CHAIR_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, parlour.templateX + 2, parlour.templateZ + 4, 0))
                // A small rug: a corner, a side and the middle, one tile each (the cache's rug is bigger).
                add(ZoneLoc(RUG_CORNER_SPACE, LocShape.GROUND_DECOR, 0, parlour.templateX + 1, parlour.templateZ + 1, 0))
                add(ZoneLoc(RUG_SIDE_SPACE, LocShape.GROUND_DECOR, 0, parlour.templateX + 2, parlour.templateZ + 1, 0))
                add(ZoneLoc(RUG_MIDDLE_SPACE, LocShape.GROUND_DECOR, 0, parlour.templateX + 2, parlour.templateZ + 2, 0))
                // A bookcase with its scroll rack beside it, a fireplace, and curtains on two windows of the north wall.
                add(ZoneLoc(BOOKCASE_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, parlour.templateX + 6, parlour.templateZ + 2, 0))
                add(ZoneLoc(SCROLL_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, parlour.templateX + 6, parlour.templateZ + 3, 0))
                add(ZoneLoc(FIREPLACE_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, parlour.templateX + 4, parlour.templateZ + 6, 0))
                add(ZoneLoc(CURTAIN_SPACE, LocShape.WALL_STRAIGHT, 1, parlour.templateX + 2, parlour.templateZ + 7, 0))
                add(ZoneLoc(CURTAIN_SPACE, LocShape.WALL_STRAIGHT, 1, parlour.templateX + 5, parlour.templateZ + 7, 0))
                doors(parlour.templateX, parlour.templateZ, listOf(0, 2, 3)).forEach(::add)
                // The kitchen's doors are west and south; a 2 by 1 space in its north-west shows how a turned room moves its locs.
                doors(kitchen.templateX, kitchen.templateZ, listOf(0, 3)).forEach(::add)
                // A dining room's table space and wall decoration space, one tile each.
                add(ZoneLoc(TABLE_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, dining.templateX + 3, dining.templateZ + 3, 0))
                add(ZoneLoc(DECORATION_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, dining.templateX + 1, dining.templateZ + 6, 0))
                add(ZoneLoc(LARDER_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, kitchen.templateX + 1, kitchen.templateZ + 6, 0))
                // A stove space, shelves with their crockery above them, and a sink space, one tile each.
                add(ZoneLoc(STOVE_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, kitchen.templateX + 4, kitchen.templateZ + 4, 0))
                add(ZoneLoc(SHELF_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, kitchen.templateX + 6, kitchen.templateZ + 6, 0))
                add(ZoneLoc(CROCKERY_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, kitchen.templateX + 6, kitchen.templateZ + 5, 0))
                add(ZoneLoc(SINK_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, kitchen.templateX + 6, kitchen.templateZ + 2, 0))
                // A workshop's workbench space with its stool beside it, and three tool spaces along its west wall.
                add(ZoneLoc(WORKBENCH_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, workshop.templateX + 3, workshop.templateZ + 3, 0))
                add(ZoneLoc(WORKBENCH_STOOL_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, workshop.templateX + 3, workshop.templateZ + 2, 0))
                for ((i, space) in listOf(TOOL_SPACE_A, TOOL_SPACE_B, TOOL_SPACE_C).withIndex()) {
                    add(ZoneLoc(space, LocShape.CENTREPIECE_STRAIGHT, 0, workshop.templateX + 1, workshop.templateZ + 2 + i, 0))
                }
                // A skill hall's stair space, 2 by 2 at 3,3 as the cache has it, and the same hall at a staircase's top.
                add(ZoneLoc(STAIR_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, hall.templateX + 3, hall.templateZ + 3, 0))
                add(ZoneLoc(STAIR_TOP_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, hallTop.templateX + 3, hallTop.templateZ + 3, 0))
                doors(hall.templateX, hall.templateZ, listOf(0, 1, 2, 3)).forEach(::add)
                // The dungeon's stairs room, with its stair space, doorways all round and a lighting space at 1,2, and a
                // corridor with doorways north and south, where the cache has them.
                val dungeonStairs = RoomType.DUNGEON_STAIRS
                add(ZoneLoc(STAIR_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, dungeonStairs.templateX + 3, dungeonStairs.templateZ + 3, 0))
                add(ZoneLoc(DUNGEON_LIGHTING_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, dungeonStairs.templateX + 1, dungeonStairs.templateZ + 2, 0))
                dungeonDoors(dungeonStairs.templateX, dungeonStairs.templateZ, listOf(0, 1, 2, 3)).forEach(::add)
                dungeonDoors(RoomType.DUNGEON_CORRIDOR.templateX, RoomType.DUNGEON_CORRIDOR.templateZ, listOf(1, 3)).forEach(::add)
                // The corridor's second trap space at 3,2 and its door spaces across it at 3,6 and 4,6, and a throne room's lever space.
                val corridorRoom = RoomType.DUNGEON_CORRIDOR
                add(ZoneLoc(DUNGEON_TRAP_SPACE, LocShape.GROUND_DECOR, 0, corridorRoom.templateX + 3, corridorRoom.templateZ + 2, 0))
                add(ZoneLoc(GUARD_SPACE, LocShape.CENTREPIECE_STRAIGHT, 2, corridorRoom.templateX + 3, corridorRoom.templateZ + 3, 0))
                add(ZoneLoc(DUNGEON_DOOR_SPACE, LocShape.WALL_STRAIGHT, 1, corridorRoom.templateX + 3, corridorRoom.templateZ + 6, 0))
                add(ZoneLoc(DUNGEON_DOOR_SPACE + 1, LocShape.WALL_STRAIGHT, 1, corridorRoom.templateX + 4, corridorRoom.templateZ + 6, 0))
                add(ZoneLoc(LEVER_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, RoomType.THRONE_ROOM.templateX + 5, RoomType.THRONE_ROOM.templateZ + 5, 0))
                // The throne room's trapdoor space at 1,6, and the oubliette's ladder space under it, a pit floor tile at 3,3
                // and its cage door at 3,5, where the cache has them.
                add(ZoneLoc(TRAPDOOR_SPACE, LocShape.GROUND_DECOR, 0, RoomType.THRONE_ROOM.templateX + 1, RoomType.THRONE_ROOM.templateZ + 6, 0))
                val oubliette = RoomType.OUBLIETTE
                add(ZoneLoc(LADDER_SPACE, LocShape.CENTREPIECE_STRAIGHT, 2, oubliette.templateX + 1, oubliette.templateZ + 6, 0))
                add(ZoneLoc(PIT_FLOOR_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, oubliette.templateX + 3, oubliette.templateZ + 3, 0))
                // One of the pit's middle tiles, where a teleport trap lands (made up: the cache has four).
                add(ZoneLoc(Oubliette.PIT_MIDDLE, LocShape.GROUND_DECOR, 0, oubliette.templateX + 4, oubliette.templateZ + 3, 0))
                add(ZoneLoc(CAGE_DOOR_SPACE, LocShape.WALL_STRAIGHT, 1, oubliette.templateX + 3, oubliette.templateZ + 5, 0))
                // The throne room's other three floor spaces, to 4,4 (3,3 is below), and the pit's middle at 3,4 under them.
                for (fx in 3..4) for (fz in 3..4) if (fx != 3 || fz != 3) add(ZoneLoc(THRONE_FLOOR_SPACE, LocShape.GROUND_DECOR, 0, RoomType.THRONE_ROOM.templateX + fx, RoomType.THRONE_ROOM.templateZ + fz, 0))
                add(ZoneLoc(PIT_MIDDLE_SPACE, LocShape.GROUND_DECOR, 0, oubliette.templateX + 3, oubliette.templateZ + 4, 0))
                // The treasure room's treasure space at 2,6 and its monster space, 2 by 2 at 3,3, where the cache has them.
                add(ZoneLoc(TREASURE_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, RoomType.TREASURE_ROOM.templateX + 2, RoomType.TREASURE_ROOM.templateZ + 6, 0))
                add(ZoneLoc(MONSTER_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, RoomType.TREASURE_ROOM.templateX + 3, RoomType.TREASURE_ROOM.templateZ + 3, 0))
                // A formal garden's centrepiece, a hedge's end and a small plant, where the cache has them.
                add(ZoneLoc(FORMAL_CENTREPIECE, LocShape.CENTREPIECE_STRAIGHT, 0, formal.templateX + 3, formal.templateZ + 3, 0))
                add(ZoneLoc(HEDGE_END_SPACE, LocShape.CENTREPIECE_STRAIGHT, 3, formal.templateX, formal.templateZ + 2, 0))
                add(ZoneLoc(SMALL_FLOWER_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, formal.templateX + 1, formal.templateZ + 5, 0))
                // A superior garden's pool and theme feature spaces, 2 by 2 where the cache has them, and three of the theme
                // spaces the theme lays its ground on (an outer corner, an edge and the path's corner).
                add(ZoneLoc(POOL_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, superior.templateX + 6, superior.templateZ, 0))
                add(ZoneLoc(THEME_FEATURE_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, superior.templateX + 6, superior.templateZ + 6, 0))
                add(ZoneLoc(THEME_OUTER_SPACE, LocShape.GROUND_DECOR, 2, superior.templateX, superior.templateZ, 0))
                add(ZoneLoc(THEME_EDGE_SPACE, LocShape.GROUND_DECOR, 3, superior.templateX, superior.templateZ + 2, 0))
                add(ZoneLoc(THEME_PATH_CORNER_SPACE, LocShape.GROUND_DECOR, 0, superior.templateX + 1, superior.templateZ + 1, 0))
                // A throne room's two throne spaces, a seating space and a floor space, where the cache has them.
                add(ZoneLoc(THRONE_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, throneRoom.templateX + 3, throneRoom.templateZ + 6, 0))
                add(ZoneLoc(THRONE_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, throneRoom.templateX + 4, throneRoom.templateZ + 6, 0))
                add(ZoneLoc(THRONE_SEATING_SPACE, LocShape.CENTREPIECE_STRAIGHT, 3, throneRoom.templateX, throneRoom.templateZ, 0))
                add(ZoneLoc(THRONE_FLOOR_SPACE, LocShape.GROUND_DECOR, 3, throneRoom.templateX + 3, throneRoom.templateZ + 3, 0))
                // An outdoor menagerie's pet house, habitat (its feature, a middle, a side and a corner) and feeder spaces.
                add(ZoneLoc(PET_HOUSE_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, menagerie.templateX + 4, menagerie.templateZ + 4, 0))
                add(ZoneLoc(HABITAT_FEATURE_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, menagerie.templateX + 4, menagerie.templateZ + 1, 0))
                add(ZoneLoc(HABITAT_MIDDLE_SPACE, LocShape.GROUND_DECOR, 0, menagerie.templateX + 1, menagerie.templateZ + 1, 0))
                add(ZoneLoc(HABITAT_SIDE_SPACE, LocShape.GROUND_DECOR, 3, menagerie.templateX, menagerie.templateZ + 1, 0))
                add(ZoneLoc(HABITAT_CORNER_SPACE, LocShape.GROUND_DECOR, 3, menagerie.templateX, menagerie.templateZ, 0))
                add(ZoneLoc(FurnitureBuilds.PET_FEEDER_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, menagerie.templateX, menagerie.templateZ + 6, 0))
                // The arena's space and its mat's, apart (made up).
                add(ZoneLoc(ARENA_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, menagerie.templateX + 6, menagerie.templateZ + 6, 0))
                add(ZoneLoc(ARENA_MAT_SPACE, LocShape.GROUND_DECOR, 0, menagerie.templateX + 6, menagerie.templateZ + 3, 0))
                // The scratching post's and pet list's spaces (made up).
                add(ZoneLoc(SCRATCHING_POST_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, menagerie.templateX + 2, menagerie.templateZ + 6, 0))
                add(ZoneLoc(PET_LIST_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, menagerie.templateX + 6, menagerie.templateZ, 0))
                // Both menageries' doors all round, and the indoor one's pet house space where the outdoor one has it.
                doors(menagerie.templateX, menagerie.templateZ, listOf(0, 1, 2, 3)).forEach(::add)
                doors(indoors.templateX, indoors.templateZ, listOf(0, 1, 2, 3)).forEach(::add)
                add(ZoneLoc(PET_HOUSE_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, indoors.templateX + 4, indoors.templateZ + 4, 0))
                // A costume room's treasure chest space, one tile.
                add(ZoneLoc(CHEST_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, costume.templateX + 4, costume.templateZ + 4, 0))
                // A chapel's icon, altar and statue spaces, one tile each in a row.
                add(ZoneLoc(ICON_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, chapel.templateX + 3, chapel.templateZ + 5, 0))
                add(ZoneLoc(ALTAR_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, chapel.templateX + 3, chapel.templateZ + 3, 0))
                add(ZoneLoc(STATUE_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, chapel.templateX + 5, chapel.templateZ + 3, 0))
                // Two window spaces in the north wall, which one build fills.
                add(ZoneLoc(WINDOW_SPACE, LocShape.WALL_STRAIGHT, 1, chapel.templateX + 2, chapel.templateZ + 7, 0))
                add(ZoneLoc(WINDOW_SPACE, LocShape.WALL_STRAIGHT, 1, chapel.templateX + 5, chapel.templateZ + 7, 0))
                // A bedroom's bed space, one tile.
                add(ZoneLoc(BED_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, bedroom.templateX + 3, bedroom.templateZ + 3, 0))
                add(ZoneLoc(WARDROBE_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, bedroom.templateX + 5, bedroom.templateZ + 3, 0))
                add(ZoneLoc(DRESSER_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, bedroom.templateX + 3, bedroom.templateZ + 5, 0))
                // An achievement gallery's altar and jewellery box spaces, one tile each (made up).
                add(ZoneLoc(GALLERY_ALTAR_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, RoomType.ACHIEVEMENT_GALLERY.templateX + 3, RoomType.ACHIEVEMENT_GALLERY.templateZ + 5, 0))
                add(ZoneLoc(GALLERY_BOX_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, RoomType.ACHIEVEMENT_GALLERY.templateX + 5, RoomType.ACHIEVEMENT_GALLERY.templateZ + 3, 0))
                add(ZoneLoc(GALLERY_LAIR_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, RoomType.ACHIEVEMENT_GALLERY.templateX + 2, RoomType.ACHIEVEMENT_GALLERY.templateZ + 2, 0))
                add(ZoneLoc(GALLERY_DISPLAY_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, RoomType.ACHIEVEMENT_GALLERY.templateX + 5, RoomType.ACHIEVEMENT_GALLERY.templateZ + 5, 0))
                doors(RoomType.ACHIEVEMENT_GALLERY.templateX, RoomType.ACHIEVEMENT_GALLERY.templateZ, listOf(0, 1, 2, 3)).forEach(::add)
                // The portal nexus room's nexus space where the cache has it, and its two amulet spaces, one tile each (made up).
                add(ZoneLoc(NEXUS_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, RoomType.PORTAL_NEXUS.templateX + 3, RoomType.PORTAL_NEXUS.templateZ + 3, 0))
                add(ZoneLoc(AMULET_SPACE_A, LocShape.CENTREPIECE_STRAIGHT, 0, RoomType.PORTAL_NEXUS.templateX + 1, RoomType.PORTAL_NEXUS.templateZ + 1, 0))
                add(ZoneLoc(AMULET_SPACE_B, LocShape.CENTREPIECE_STRAIGHT, 0, RoomType.PORTAL_NEXUS.templateX + 6, RoomType.PORTAL_NEXUS.templateZ + 1, 0))
                doors(RoomType.PORTAL_NEXUS.templateX, RoomType.PORTAL_NEXUS.templateZ, listOf(0, 1, 2, 3)).forEach(::add)
                // The league hall's second pedestal space and its trophy case space where the cache has them.
                add(ZoneLoc(LEAGUE_PEDESTAL_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, RoomType.LEAGUE_HALL.templateX + 3, RoomType.LEAGUE_HALL.templateZ + 6, 0))
                add(ZoneLoc(TROPHY_CASE_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, RoomType.LEAGUE_HALL.templateX + 6, RoomType.LEAGUE_HALL.templateZ + 0, 0))
                doors(RoomType.LEAGUE_HALL.templateX, RoomType.LEAGUE_HALL.templateZ, listOf(0, 2, 3)).forEach(::add)
                // Its two lamp spaces, either side of the altar a row up.
                add(ZoneLoc(LAMP_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, chapel.templateX + 2, chapel.templateZ + 4, 0))
                add(ZoneLoc(LAMP_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, chapel.templateX + 4, chapel.templateZ + 4, 0))
                doors(hallTop.templateX, hallTop.templateZ, listOf(0, 1, 2, 3)).forEach(::add)
                // A combat room's ring cut down to one rope, on the east side of 2,3, and the mat's middle inside it at 3,3
                // (the cache's is 6 by 6 round a 4 by 4 mat), and its storage space.
                add(ZoneLoc(RING_WALL_SPACE, LocShape.WALL_STRAIGHT, 2, combat.templateX + 2, combat.templateZ + 3, 0))
                add(ZoneLoc(RING_FLOOR_SPACE, LocShape.GROUND_DECOR, 0, combat.templateX + 3, combat.templateZ + 3, 0))
                // A corner post at the north-east corner of 2,1 (across to 3,2), and a pedestal's wall on the west side of 5,5.
                add(ZoneLoc(RING_CORNER_SPACE, LocShape.WALL_SQUARE_CORNER, 1, combat.templateX + 2, combat.templateZ + 1, 0))
                add(ZoneLoc(PEDESTAL_WALL_SPACE, LocShape.WALL_STRAIGHT, 0, combat.templateX + 5, combat.templateZ + 5, 0))
                add(ZoneLoc(STORAGE_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, combat.templateX + 5, combat.templateZ + 6, 0))
                // The beam's row of floor along 2..5, 5, as the cache has it.
                add(ZoneLoc(FLOOR_NW_SPACE, LocShape.GROUND_DECOR, 1, combat.templateX + 2, combat.templateZ + 5, 0))
                add(ZoneLoc(FLOOR_N_SPACE, LocShape.GROUND_DECOR, 1, combat.templateX + 3, combat.templateZ + 5, 0))
                add(ZoneLoc(FLOOR_N_SPACE, LocShape.GROUND_DECOR, 1, combat.templateX + 4, combat.templateZ + 5, 0))
                add(ZoneLoc(FLOOR_NE_SPACE, LocShape.GROUND_DECOR, 2, combat.templateX + 5, combat.templateZ + 5, 0))
                add(ZoneLoc(DUMMY_SPACE, LocShape.CENTREPIECE_STRAIGHT, 0, combat.templateX + 2, combat.templateZ + 6, 0))
                doors(combat.templateX, combat.templateZ, listOf(0, 2, 3)).forEach(::add)
            },
            // Building mode's varbit, on a varp of its own here (the cache's layout doesn't matter to the server).
            // makeover_interface_type is bits 0-4 of makeover_temp (3787) in the 242 cache.
            varTypes = VarTypes(
                4_000,
                mapOf(
                    House.BUILDING_MODE_VARBIT to VarbitType(2_000, 0, 0), MakeoverScreen.VARBIT_INTERFACE_TYPE to VarbitType(MAKEOVER_TEMP, 0, 4),
                    // The jewellery boxes' previous place, as the 242 cache has it.
                    AchievementGallery.VARBIT_PREVIOUS to VarbitType(403, 6, 12),
                ),
            ),
            // One style a page, enough for the bedroom's wardrobe and dresser to open theirs.
            makeoverCatalog = MakeoverCatalog(MakeoverPage.entries.associateWith { MakeoverCatalog.Page(listOf(MakeoverCatalog.Style(0, 45)), 1) }),
            cycleMillis = millis,
            furnitureData = FurnitureData(
                mapOf(
                    RoomType.PARLOUR.id to List(3) { chairs } + listOf(rugs, bookcases, fireplaces, curtains),
                    RoomType.KITCHEN.id to listOf(stoves, shelves, emptyList(), emptyList(), larders, sinks),
                    RoomType.DINING_ROOM.id to listOf(tables, emptyList(), emptyList(), emptyList(), emptyList(), decorations),
                    RoomType.WORKSHOP.id to listOf(workbenches, emptyList(), toolStores),
                    RoomType.GARDEN.id to listOf(emptyList(), emptyList(), trees, emptyList(), emptyList(), smallPlants),
                    RoomType.SKILL_HALL.id to listOf(staircases),
                    RoomType.DUNGEON_STAIRS.id to listOf(staircases),
                    RoomType.DUNGEON_CORRIDOR.id to List(5) { emptyList<FurnitureOption>() } + listOf(dungeonLighting),
                    RoomType.COMBAT_ROOM.id to listOf(rings, emptyList(), emptyList(), racks),
                    RoomType.COSTUME_ROOM.id to List(4) { emptyList<FurnitureOption>() } + listOf(treasureChests),
                    RoomType.CHAPEL.id to listOf(icons, altars, emptyList(), windows, emptyList(), statues),
                    RoomType.BEDROOM.id to listOf(beds),
                    RoomType.FORMAL_GARDEN.id to listOf(gazebos, emptyList(), hedges, emptyList(), emptyList(), sunflowers),
                    RoomType.SUPERIOR_GARDEN.id to listOf(emptyList(), emptyList(), pools, themes),
                    RoomType.THRONE_ROOM.id to listOf(thrones, floors, emptyList(), emptyList(), throneBenches, emptyList(), trapdoors),
                    RoomType.OUBLIETTE.id to List(4) { emptyList<FurnitureOption>() } + listOf(ladders),
                    RoomType.MENAGERIE_OUTDOORS.id to listOf(petHouses, emptyList(), habitats, scratchingPosts, arenas, petLists, feeders),
                    RoomType.ACHIEVEMENT_GALLERY.id to listOf(galleryAltars, emptyList(), jewelleryBoxes),
                    RoomType.PORTAL_NEXUS.id to listOf(nexuses, emptyList(), emptyList(), mountedAmulets, mountedAmulets),
                    RoomType.LEAGUE_HALL.id to listOf(emptyList(), pedestals, emptyList(), emptyList(), trophyCases),
                ),
            ),
            // The treasure chest's first three lists, a set of one item each (the cache's hold reward sets).
            costumeData = CostumeData(
                listOf(TEAK_PLANK, HAMMER, OAK_PLANK).mapIndexed { i, plank ->
                    val id = CostumeRoom.TREASURE_LISTS[i]
                    id to CostumeList(id, listOf(CostumeSet(plank, listOf(listOf(plank)))))
                }.toMap(),
            ),
        )
    }

    /** The throne room's oak trapdoor and the oubliette's oak ladder (rows 5827 and 5849), as the cache has them. */
    private val trapdoors = listOf(FurnitureOption(5827, "Oak trapdoor", 8000, listOf(OAK_PLANK to 5), level = 68))
    private val ladders = listOf(FurnitureOption(5849, "Oak ladder", 8001, listOf(OAK_PLANK to 5), level = 68))

    /** The chair spaces' first two choices, as the cache's furniture table has them (rows 5517 and 5518). */
    private val chairs = listOf(
        FurnitureOption(CRUDE_CHAIR_ROW, "Crude wooden chair", 8309, listOf(PLANK to 2, Furniture.ANY_NAILS to 2), level = 1),
        FurnitureOption(WOODEN_CHAIR_ROW, "Wooden chair", 8310, listOf(PLANK to 3, Furniture.ANY_NAILS to 3), level = 8),
    )

    /** The costume room's treasure chests (rows 5940 to 5942), as the cache has them: each upgrades the one before. */
    private val treasureChests = listOf(
        FurnitureOption(OAK_TREASURE_CHEST_ROW, "Oak treasure chest", 8402, listOf(OAK_PLANK to 2), level = 48, upgradeFrom = 1),
        FurnitureOption(OAK_TREASURE_CHEST_ROW + 1, "Teak treasure chest", 8403, listOf(TEAK_PLANK to 2), level = 66, upgradeFrom = 1),
        FurnitureOption(OAK_TREASURE_CHEST_ROW + 2, "Mahogany treasure chest", 8404, listOf(MAHOGANY_PLANK to 2), level = 84, upgradeFrom = 1),
    )

    /** The chapel's Zamorak symbol (row 5719), oak altar (row 5726) and small statue (row 5743), with the Wiki's levels and one plank each. */
    private val icons = listOf(FurnitureOption(ZAMORAK_SYMBOL_ROW, "Zamorak symbol", 8058, listOf(OAK_PLANK to 1), level = 48))
    private val altars = listOf(FurnitureOption(OAK_ALTAR_ROW, "Oak altar", 8062, listOf(OAK_PLANK to 1), level = 45))
    private val windows = listOf(FurnitureOption(DECORATIVE_WINDOW_ROW, "Decorative window", 8077, listOf(OAK_PLANK to 1), level = 49))
    private val statues = listOf(FurnitureOption(SMALL_STATUE_ROW, "Small statue", 8082, listOf(OAK_PLANK to 1), level = 49))

    /** The bed space's oak bed (row 5594), with the Wiki's level and one plank. */
    private val beds = listOf(FurnitureOption(OAK_BED_ROW, "Oak bed", 8032, listOf(OAK_PLANK to 1), level = 30))

    /** The larder space's first choice (row 5562). */
    private val larders = listOf(FurnitureOption(WOODEN_LARDER_ROW, "Wooden larder", 8233, listOf(PLANK to 8, Furniture.ANY_NAILS to 8), level = 9))

    /** The kitchen's stove, shelf and sink places' first choices (rows 5539, 5546 and 5565), as the cache has them. */
    private val stoves = listOf(FurnitureOption(FIREPIT_ROW, "Firepit", 8216, listOf(STEEL_BAR to 1, SOFT_CLAY to 2), level = 5))
    private val shelves = listOf(FurnitureOption(WOODEN_SHELVES_ROW, "Wooden shelves 1", 8223, listOf(PLANK to 3, Furniture.ANY_NAILS to 3), level = 6))
    private val sinks = listOf(FurnitureOption(PUMP_ROW, "Pump and drain", 8230, listOf(STEEL_BAR to 5), level = 7))

    /** The dining room's table and wall decoration places' choices (rows 5573, 5587 and 6027), as the cache has them. */
    private val tables = listOf(FurnitureOption(WOOD_TABLE_ROW, "Wood dining table", 8115, listOf(PLANK to 4, Furniture.ANY_NAILS to 4), level = 10))
    private val decorations = listOf(
        FurnitureOption(OAK_DECORATION_ROW, "Oak decoration", 8102, listOf(OAK_PLANK to 2), level = 16),
        FurnitureOption(GREENMAN_ROW, "Greenman carving", 31030, listOf(GREENMAN_ITEM to 1), level = 1),
    )

    /** The workbench space's first choice and the tool stores (rows 5749 and 5758 to 5762), as the cache has them: each store upgrades the one before. */
    private val workbenches = listOf(FurnitureOption(WOODEN_WORKBENCH_ROW, "Wooden workbench", 8375, listOf(PLANK to 5, Furniture.ANY_NAILS to 5), level = 17))
    private val toolStores = (1..5).map { tier ->
        FurnitureOption(TOOL_STORE_1_ROW + tier - 1, "Tool store $tier", 8383 + tier, listOf(OAK_PLANK to 2), level = listOf(15, 25, 35, 44, 55)[tier - 1], upgradeFrom = 1)
    }

    /** The tree space's and first small plant space's first choices (rows 5880 and 5893), as the cache has them. */
    private val gazebos = listOf(FurnitureOption(5900, "Gazebo", 8192, listOf(MAHOGANY_PLANK to 8, STEEL_BAR to 4), level = 65))
    private val hedges = listOf(FurnitureOption(5911, "Thorny hedge", 8203, listOf(BAGGED_THORNY_HEDGE to 1), level = 56))
    private val sunflowers = listOf(FurnitureOption(5918, "Sunflower", 8213, listOf(BAGGED_SUNFLOWER to 1), level = 66))
    /** The superior garden's first two pools, the second an upgrade of the first, and its Zen theme (materials made up). */
    /** The gallery's ancient altar and hidden occult altar, and its basic box (rows 5991, 5994 and 6000), as the cache has them. */
    private val galleryAltars = listOf(
        FurnitureOption(5991, "Ancient altar", 20617, listOf(LIMESTONE_BRICK to 10, MAGIC_STONE to 1, ANCIENT_SIGNET to 1, PHARAOHS_SCEPTRE to 1), level = 80),
        FurnitureOption(5994, "Occult altar", 20620, listOf(LUNAR_SIGNET to 1, ASTRAL_RUNE to 10_000, ARCEUUS_SIGNET to 1, BLOOD_RUNE to 5_000, SOUL_RUNE to 5_000), level = 90, hidden = true),
    )
    /** The marble and gilded portal nexuses and the two mounted amulets, as the cache has them (rows 5802, 5803, 5806, 5807). */
    private val nexuses = listOf(
        FurnitureOption(5802, "Marble portal nexus", 22705, listOf(MARBLE_BLOCK to 4), level = 72, upgradeFrom = 1),
        FurnitureOption(5803, "Gilded portal nexus", 22706, listOf(MARBLE_BLOCK to 4, GOLD_LEAF to 2), level = 82, upgradeFrom = 1),
    )
    /** The league hall's trophy pedestal and oak trophy case, as the cache has them (rows 6008 and 6013). */
    private val pedestals = listOf(FurnitureOption(6008, "Trophy pedestal", 25351, listOf(LIMESTONE_BRICK to 4, ROPE to 1, RED_DYE to 1), level = 27))
    private val trophyCases = listOf(FurnitureOption(6013, "Oak trophy case", 25353, listOf(OAK_PLANK to 6), level = 36))
    private val mountedAmulets = listOf(
        FurnitureOption(5806, "Mounted Xeric's talisman", 22708, listOf(MAHOGANY_PLANK to 1, GOLD_LEAF to 1, LIZARDMAN_FANG to 5000, XERIC_INERT to 1), level = 72),
        FurnitureOption(5807, "Mounted Digsite pendant", 22709, listOf(MAHOGANY_PLANK to 1, GOLD_LEAF to 1, CURATORS_MEDALLION to 1), level = 82),
    )
    private val jewelleryBoxes = listOf(FurnitureOption(6000, "Basic jewellery box", 20626, listOf(BOLT_OF_CLOTH to 1, STEEL_BAR to 1, GAMES_8 to 3, DUELING_8 to 3), level = 81))

    private val pools = listOf(
        FurnitureOption(5977, "Restoration pool", 20639, listOf(OAK_PLANK to 2), level = 65),
        FurnitureOption(5978, "Revitalisation pool", 20640, listOf(TEAK_PLANK to 2), level = 70, upgradeFrom = 1),
    )
    /** The throne room's oak throne, floor decoration and carved teak bench (the dining room's row; materials made up). */
    private val thrones = listOf(FurnitureOption(5808, "Oak throne", 8357, listOf(OAK_PLANK to 1), level = 60))
    private val floors = listOf(FurnitureOption(5815, "Floor decoration", 8370, listOf(MAHOGANY_PLANK to 1), level = 61))
    private val throneBenches = listOf(FurnitureOption(5584, "Carved teak bench", 8112, listOf(TEAK_PLANK to 1), level = 44))

    /** The menagerie's first two pet houses (each an upgrade, as the cache has them), grassland habitat and oak feeder (materials made up). */
    private val petHouses = listOf(
        FurnitureOption(5949, "Oak house", 12704, listOf(OAK_PLANK to 1), level = 37, upgradeFrom = 1),
        FurnitureOption(5950, "Teak house", 12705, listOf(TEAK_PLANK to 1), level = 48, upgradeFrom = 1),
    )
    private val habitats = listOf(FurnitureOption(5965, "Grassland habitat", 12710, listOf(MAHOGANY_PLANK to 1), level = 37))
    private val scratchingPosts = listOf(FurnitureOption(5955, "Oak scratching post", 12713, listOf(OAK_PLANK to 1), level = 37))
    private val petLists = listOf(FurnitureOption(5961, "Pet list", 12715, listOf(OAK_PLANK to 1), level = 37))
    private val arenas = listOf(FurnitureOption(5958, "Simple arena", 12714, listOf(OAK_PLANK to 1), level = 37))
    private val feeders = listOf(FurnitureOption(5962, "Oak feeder", 12722, listOf(OAK_PLANK to 1), level = 37))
    private val themes = listOf(FurnitureOption(5982, "Zen theme", 20644, listOf(MAHOGANY_PLANK to 2), level = 65))
    private val trees = listOf(FurnitureOption(DEAD_TREE_ROW, "Tree", 8173, listOf(BAGGED_DEAD_TREE to 1), level = 5))
    private val smallPlants = listOf(FurnitureOption(PLANT_ROW, "Plant", 8180, listOf(BAGGED_PLANT_1 to 1), level = 1))

    /**
     * The skill hall's stair space's first staircase (row 5644) at the Stair Space page's level; half its materials (10 oak
     * planks and 4 steel bars), so twice them fit in a backpack.
     */
    /** The dungeon's lighting space's first choice (row 5846), with the Dungeon page's materials. */
    private val dungeonLighting = listOf(FurnitureOption(5846, "Candles", 8128, listOf(OAK_PLANK to 4, LIT_CANDLE to 4), level = 72))

    private val staircases = listOf(FurnitureOption(OAK_STAIRCASE_ROW, "Oak staircase", 8249, listOf(OAK_PLANK to 5, STEEL_BAR to 2), level = 27))

    /** The rug space's first choice (row 5524). */
    private val rings = listOf(
        FurnitureOption(BOXING_RING_ROW, "Boxing ring", 8023, listOf(OAK_PLANK to 6, BOLT_OF_CLOTH to 4), level = 32),
        // The balance beam (row 5637) at its level, with half its steel bars and none of its teak.
        FurnitureOption(FurnitureBuilds.BALANCE_BEAM, "Balance beam", 8027, listOf(STEEL_BAR to 2), level = 81),
    )
    private val racks = listOf(FurnitureOption(GLOVE_RACK_ROW, "Glove rack", 8028, listOf(OAK_PLANK to 2), level = 34))
    private val rugs = listOf(FurnitureOption(BROWN_RUG_ROW, "Brown rug", 8316, listOf(BOLT_OF_CLOTH to 2), level = 2))

    /** The other parlour places' first choices (rows 5529, 5532 and 5535), with the Wiki's materials and levels. */
    private val bookcases = listOf(FurnitureOption(WOODEN_BOOKCASE_ROW, "Wooden bookcase", 8319, listOf(PLANK to 4, Furniture.ANY_NAILS to 4), level = 4))
    private val fireplaces = listOf(FurnitureOption(CLAY_FIREPLACE_ROW, "Clay fireplace", 8325, listOf(SOFT_CLAY to 3), level = 3))
    private val curtains = listOf(FurnitureOption(TORN_CURTAINS_ROW, "Torn curtains", 8322, listOf(PLANK to 3, BOLT_OF_CLOTH to 3, Furniture.ANY_NAILS to 3), level = 2))

    private fun HeadlessClient.ready() = await("the login rebuild") { position }

    private fun HeadlessClient.tele(x: Int, z: Int) {
        command("tele $x $z 0")
        await("the teleport to $x, $z") { position?.takeIf { it == Coord(x, z, 0) } }
    }

    private fun HeadlessClient.chats(vararg keys: String) {
        for (key in keys) {
            awaitDialogue(key) { it is DialogueView.Chat && it.text == "[$key]" }
            continueDialogue()
        }
    }

    /** A chat line whose words take values: keys mode shows them after the key. */
    private fun HeadlessClient.chatWith(shown: String) {
        awaitDialogue(shown) { it is DialogueView.Chat && it.text == "[$shown]" }
        continueDialogue()
    }

    private fun HeadlessClient.menu(vararg keys: String) {
        val menu = awaitDialogue("the menu") { it is DialogueView.Menu } as DialogueView.Menu
        assertEquals(keys.map { "[$it]" }, menu.options)
    }

    private fun HeadlessClient.awaitClosed() = await("the dialogue to close") { if (dialogueView == null) Unit else null }

    private fun HeadlessClient.count(id: Int) = inventory(Inventory.INV).filterNotNull().filter { it.id == id }.sumOf { it.count }

    private fun HeadlessClient.slotOf(id: Int) = inventory(Inventory.INV).indexOfFirst { it?.id == id }

    private fun HeadlessClient.buyHouse() {
        tele(AGENT_X + 1, AGENT_Z)
        command("item ${EstateAgent.COINS} ${EstateAgent.HOUSE_PRICE}")
        await("the coins") { if (count(EstateAgent.COINS) == EstateAgent.HOUSE_PRICE) Unit else null }
        val npc = await("the estate agent") { npcs().firstOrNull { it.id == EstateAgent.ID } }
        npcOp(npc.index, EstateAgent.TALK_TO)
        chats("estate_agent.greeting")
        menu("estate_agent.how_get", "estate_agent.about")
        chooseOption(1)
        chats("estate_agent.how_get", "estate_agent.how_get_reply", "estate_agent.want_buy")
        menu("estate_agent.yes_please", "estate_agent.no_thanks")
        chooseOption(1)
        chats("estate_agent.yes_please")
        // The guide comes with the sale, before the closing lines that could be walked away from.
        await("the guide book") { if (count(EstateAgent.GUIDE_BOOK) == 1) Unit else null }
        chats("estate_agent.sold", "estate_agent.sold_book")
        awaitClosed()
    }

    /** Uses the portal's [op] from outside it, and waits to be in the house; returns where the player landed. */
    private fun HeadlessClient.goIn(op: Int): Coord {
        tele(OUTSIDE.x, OUTSIDE.z)
        locOp(House.RIMMINGTON_PORTAL, PORTAL_X, PORTAL_Z, op)
        return await("the house") { position?.takeIf { it.x >= 6400 && it.level == House.GROUND } }
    }

    private fun HeadlessClient.shown(id: Int, x: Int, z: Int, level: Int = House.GROUND) = locChanges().any { it.id == id && it.coord == Coord(x, z, level) }

    @Test
    fun `the estate agent sells the starter house, and the portal takes its owner in and out of it`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("alice").use { client ->
                client.ready()
                // No house yet: the portal says so.
                client.tele(OUTSIDE.x, OUTSIDE.z)
                client.locOp(House.RIMMINGTON_PORTAL, PORTAL_X, PORTAL_Z, House.HOME)
                client.await("the refusal") { client.messages().firstOrNull { it.text == "[construction.no_house]" } }

                client.buyHouse()
                assertEquals(0, client.count(EstateAgent.COINS))
                val house = assertNotNull(server.world.playerNamed("alice")!!.house)
                assertEquals(listOf(RoomType.GARDEN, RoomType.PARLOUR), house.rooms.map { it.type })

                val at = client.goIn(House.HOME)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val gardenX = instance.baseX + (House.STARTER_X shl 3)
                val gardenZ = instance.baseZ + (House.STARTER_Z shl 3)
                assertEquals(Coord(gardenX + House.ARRIVE_DX, gardenZ + House.ARRIVE_DZ, House.GROUND), at)
                // The client draws each cell from its template, the ground floor on level 1.
                val zones = client.await("the region rebuild") { client.regionZones() }
                assertEquals(CopiedZone(232, 881, 0, 0), zones[Triple(gardenX shr 3, gardenZ shr 3, House.GROUND)])
                assertEquals(CopiedZone(232, 887, 0, 0), zones[Triple(gardenX shr 3, (gardenZ shr 3) + 1, House.GROUND)])
                assertEquals(CopiedZone(233, 880, 0, 0), zones[Triple((gardenX shr 3) - 2, (gardenZ shr 3) - 2, House.GROUND)])
                // A level 1 builder's yard is 5 by 5 cells: none past it.
                assertNull(zones[Triple((gardenX shr 3) + 3, gardenZ shr 3, House.GROUND)])

                // Building mode off: the exit portal on the centrepiece, the garden's door hotspots and the chair space
                // gone, the parlour's south door onto the garden a door, its west and east sides walls.
                val parlourZ = gardenZ + 8
                // Each cell's locs come in their own zone update, so wait for all of them, not just the garden's (a CI
                // run once saw the parlour's arrive after the portal's).
                // Its right leaf is on the left hotspot's tile: the double door's leaves go clockwise along the wall.
                val expected = listOf(
                    Triple(House.EXIT_PORTAL, gardenX + 3, gardenZ + 3) to "the exit portal",
                    Triple(-1, gardenX + 3, gardenZ + 7) to "the garden's north door hotspot goes",
                    Triple(-1, gardenX + 2, parlourZ + 4) to "the chair space goes",
                    Triple(House.DOOR_RIGHT, gardenX + 3, parlourZ) to "the parlour's south door",
                    Triple(House.DOOR_LEFT, gardenX + 4, parlourZ) to "the parlour's south door",
                    Triple(House.WALL, gardenX, parlourZ + 4) to "the parlour's west wall",
                    Triple(House.WALL, gardenX + 7, parlourZ + 3) to "the parlour's east wall",
                )
                client.await("the house's own locs: ${expected.map { it.second }}") {
                    if (expected.all { (loc, _) -> client.shown(loc.first, loc.second, loc.third) }) Unit else null
                }

                // The parlour's door opens as a double door, the house's own.
                client.locOp(House.DOOR_LEFT, gardenX + 4, parlourZ, 1)
                client.await("both leaves open") {
                    if (client.locChanges().any { it.id == House.DOOR_LEFT_OPEN } && client.locChanges().any { it.id == House.DOOR_RIGHT_OPEN }) Unit else null
                }

                // A death here is a safe one, outside the portal she came in by.
                val alice = server.world.playerNamed("alice")!!
                val death = assertNotNull(server.world.houses.deathPlace(alice))
                assertEquals(listOf(true, true, OUTSIDE.x, OUTSIDE.z, 0), listOf(death.safe, death.keepItems, death.toX, death.toZ, death.toLevel))

                // Poisoned in the house, the exit portal puts her outside the Rimmington portal cured, and the house
                // ends once she has gone.
                client.command("poison 6")
                client.await("poisoned") { if (server.world.poison.value(alice) > 0) Unit else null }
                client.locOp(House.EXIT_PORTAL, gardenX + 3, gardenZ + 3, House.EXIT_ENTER)
                client.await("outside") { client.position?.takeIf { it == Coord(OUTSIDE.x, OUTSIDE.z, 0) } }
                client.await("cured") { if (server.world.poison.value(alice) == 0) Unit else null }
                assertNull(server.world.houses.deathPlace(alice), "outside, an ordinary death")
                client.await("the house ended") { if (server.world.instances.all.isEmpty()) Unit else null }

                // Building mode: the hotspots stay, what is built shows on them.
                val built = client.goIn(House.BUILD_MODE)
                val buildBase = assertNotNull(server.world.instances.at(built.x, built.z))
                val bx = buildBase.baseX + (House.STARTER_X shl 3)
                val bz = buildBase.baseZ + (House.STARTER_Z shl 3)
                client.await("the exit portal") { if (client.shown(House.EXIT_PORTAL, bx + 3, bz + 3)) Unit else null }
                assertTrue(client.locChanges().none { it.coord.level == House.GROUND && it.id != House.EXIT_PORTAL }, "only the exit portal changes: ${client.locChanges()}")

                // A save from inside is outside the portal, house and all, and reads back the same.
                val save = server.world.snapshot(server.world.playerNamed("alice")!!)
                assertEquals(Coord(OUTSIDE.x, OUTSIDE.z, 0), Coord(save.x, save.z, save.level))
                val read = assertNotNull(PlayerSave.fromJson(save.toJson("alice")).house)
                assertEquals(listOf("garden 2,2 {${House.CENTREPIECE_SPACE}=${House.EXIT_PORTAL}}", "parlour 2,3 {}"), read.rooms.map { "${it.type.key} ${it.x},${it.z} ${it.built}" })
            }
        }
    }

    @Test
    fun `Enter offers the menu, and a second house is never sold`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("bob").use { client ->
                client.ready()
                client.buyHouse()
                client.tele(OUTSIDE.x, OUTSIDE.z)
                client.locOp(House.RIMMINGTON_PORTAL, PORTAL_X, PORTAL_Z, House.ENTER)
                client.menu("construction.enter_house", "construction.enter_building", "construction.enter_friend", "construction.enter_nothing")
                client.chooseOption(2)
                client.await("the house") { client.position?.takeIf { it.x >= 6400 && it.level == House.GROUND } }
                assertEquals(1, server.world.instances.all.size)

                // Owning one, the agent offers the guide book, houses and his cape, and gives no second book.
                client.tele(AGENT_X + 1, AGENT_Z)
                val npc = client.await("the estate agent") { client.npcs().firstOrNull { it.id == EstateAgent.ID } }
                client.npcOp(npc.index, EstateAgent.TALK_TO)
                client.chats("estate_agent.greeting")
                client.menu("estate_agent.guide", "estate_agent.about", "estate_agent.cape")
                client.chooseOption(1)
                client.chats("estate_agent.guide", "estate_agent.guide_has")
                client.awaitClosed()
                assertEquals(1, client.count(EstateAgent.GUIDE_BOOK))
            }
        }
    }

    @Test
    fun `building mode adds a room through a door hotspot, turned to fit, and removes it again`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("carol").use { client ->
                client.ready()
                client.buyHouse()
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                // The parlour, north of the garden, and its east door hotspot; the kitchen goes in the cell past it.
                val px = instance.baseX + (House.STARTER_X shl 3)
                val pz = instance.baseZ + ((House.STARTER_Z + 1) shl 3)
                val kx = px + 8
                val kitchenZone = Triple(kx shr 3, pz shr 3, House.GROUND)
                val player = server.world.playerNamed("carol")!!

                // Level 1: the menu opens, but the kitchen wants level 5.
                client.locOp(House.DOOR_HOTSPOT_LEFT, px + 7, pz + 3, House.BUILD)
                client.await("the add-room menu") { if (House.ADD_ROOM in client.openInterfaces()) Unit else null }
                client.resumePause(House.ADD_ROOM, House.ADD_ROOM_LIST, RoomType.KITCHEN.id)
                client.await("the level refusal") { client.messages().firstOrNull { it.text == "[construction.room_level level=5]" } }
                assertEquals(2, player.house!!.rooms.size)

                // Level 5 with 5,000 coins: the kitchen's ghost, first turned as it is, its west door on the parlour.
                client.command("setlevel construction 5")
                client.command("item ${EstateAgent.COINS} ${RoomType.KITCHEN.cost}")
                client.await("the coins") { if (client.count(EstateAgent.COINS) == RoomType.KITCHEN.cost) Unit else null }
                client.locOp(House.DOOR_HOTSPOT_LEFT, px + 7, pz + 3, House.BUILD)
                client.await("the add-room menu") { if (House.ADD_ROOM in client.openInterfaces()) Unit else null }
                client.resumePause(House.ADD_ROOM, House.ADD_ROOM_LIST, RoomType.KITCHEN.id)
                client.menu("construction.rotate_clockwise", "construction.rotate_anticlockwise", "construction.build_room", "construction.cancel_room")
                client.await("the ghost") { client.regionZones()?.get(kitchenZone)?.takeIf { it == CopiedZone(234, 887, 0, 0) } }

                // Turned clockwise: its doors west and north still have one on the parlour. The larder space turns too,
                // from 1,6 to 6,5, a quarter round.
                client.chooseOption(1)
                client.await("the turned ghost") { client.regionZones()?.get(kitchenZone)?.takeIf { it == CopiedZone(234, 887, 0, 1) } }
                client.menu("construction.rotate_clockwise", "construction.rotate_anticlockwise", "construction.build_room", "construction.cancel_room")
                val larder = server.world.locs.at(kx + 6, pz + 5, House.GROUND).firstOrNull { it.id == LARDER_SPACE }
                assertEquals(1, assertNotNull(larder, "the larder space at 6,5").angle)
                // A third turn would put its doors east and north: none on the parlour, so clockwise again comes back.
                client.chooseOption(1)
                client.await("back as it is") { client.regionZones()?.get(kitchenZone)?.takeIf { it == CopiedZone(234, 887, 0, 0) } }
                client.menu("construction.rotate_clockwise", "construction.rotate_anticlockwise", "construction.build_room", "construction.cancel_room")
                client.chooseOption(2)
                client.await("turned again") { client.regionZones()?.get(kitchenZone)?.takeIf { it == CopiedZone(234, 887, 0, 1) } }
                client.menu("construction.rotate_clockwise", "construction.rotate_anticlockwise", "construction.build_room", "construction.cancel_room")

                // Built: the coins go, and the house has a kitchen turned once.
                client.chooseOption(3)
                client.awaitClosed()
                client.await("the coins gone") { if (client.count(EstateAgent.COINS) == 0) Unit else null }
                val kitchen = assertNotNull(player.house!!.room(3, 3))
                assertEquals(RoomType.KITCHEN to 1, kitchen.type to kitchen.rotation)

                // Out of building mode it is drawn turned, and the parlour's east doorway is a door onto it.
                assertEquals(1, player.vars.getVarbit(House.BUILDING_MODE_VARBIT))
                client.locOp(House.EXIT_PORTAL, px + 3, pz - 8 + 3, House.EXIT_ENTER)
                client.await("outside") { client.position?.takeIf { it == Coord(OUTSIDE.x, OUTSIDE.z, 0) } }
                // Leaving turns building mode's varbit off again (exploit review R43B-2).
                client.await("building mode off") { if (player.vars.getVarbit(House.BUILDING_MODE_VARBIT) == 0) Unit else null }
                val home = client.goIn(House.HOME)
                val again = assertNotNull(server.world.instances.at(home.x, home.z))
                val hx = again.baseX + (House.STARTER_X shl 3)
                val hz = again.baseZ + ((House.STARTER_Z + 1) shl 3)
                client.await("the kitchen drawn") { client.regionZones()?.get(Triple((hx shr 3) + 1, hz shr 3, House.GROUND))?.takeIf { it == CopiedZone(234, 887, 0, 1) } }
                client.await("the parlour's east door") { if (client.shown(House.DOOR_RIGHT, hx + 7, hz + 3)) Unit else null }

                // In building mode again, Build on that doorway offers to remove the kitchen; yes puts the yard back.
                client.locOp(House.EXIT_PORTAL, hx + 3, hz - 8 + 3, House.EXIT_ENTER)
                client.await("outside") { client.position?.takeIf { it == Coord(OUTSIDE.x, OUTSIDE.z, 0) } }
                val back = client.goIn(House.BUILD_MODE)
                val third = assertNotNull(server.world.instances.at(back.x, back.z))
                val rx = third.baseX + (House.STARTER_X shl 3)
                val rz = third.baseZ + ((House.STARTER_Z + 1) shl 3)
                client.locOp(House.DOOR_HOTSPOT_LEFT, rx + 7, rz + 3, House.BUILD)
                client.menu("construction.remove_yes", "construction.remove_no")
                client.chooseOption(1)
                client.await("the yard back") { client.regionZones()?.get(Triple((rx shr 3) + 1, rz shr 3, House.GROUND))?.takeIf { it == CopiedZone(233, 880, 0, 0) } }
                assertNull(player.house!!.room(3, 3))
                // The garden with the exit portal can't go.
                client.locOp(House.DOOR_HOTSPOT_LEFT, rx + 3, rz, House.BUILD)
                client.await("the refusal") { client.messages().firstOrNull { it.text == "[construction.remove_portal]" } }
                assertEquals(2, player.house!!.rooms.size)
            }
        }
    }

    @Test
    fun `building mode builds a chair on its space from the creation menu, and removes it`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("dave").use { client ->
                client.ready()
                client.buyHouse()
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val cx = instance.baseX + (House.STARTER_X shl 3) + 2
                val cz = instance.baseZ + ((House.STARTER_Z + 1) shl 3) + 4
                val player = server.world.playerNamed("dave")!!
                fun menuOpen() = client.await("the creation menu") { if (Furniture.MENU in client.openInterfaces()) Unit else null }

                // No hammer or saw: the menu opens, both choices crossed out, and building is refused.
                client.locOp(CHAIR_SPACE, cx, cz, House.BUILD)
                menuOpen()
                client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                client.await("the tools refusal") { client.messages().firstOrNull { it.text == "[construction.furniture_tools]" } }
                // The menu's layout script took the chat's keys (script1406's chatdefault_stopinput); its closing gives them back.
                client.await("chatdefault_restoreinput") {
                    client.clientScripts().count { it.id == AllSettings.CHATDEFAULT_RESTOREINPUT_SCRIPT }.takeIf { it == 1 }
                }

                // With the tools and materials: each slot is drawn by the client's own script, the wooden chair crossed out
                // (level 8), and the list laid out for two.
                for (obj in listOf(HAMMER, SAW)) client.command("item $obj 1")
                client.command("item $PLANK 2")
                client.command("item $STEEL_NAILS 2")
                client.command("item $BRONZE_NAILS 3")
                client.await("the materials") { if (client.count(BRONZE_NAILS) == 3) Unit else null }
                client.locOp(CHAIR_SPACE, cx, cz, House.BUILD)
                menuOpen()
                val scripts = client.await("the menu's slots") { client.clientScripts().filter { it.id == Furniture.ENTRY_SCRIPT }.takeIf { it.size >= 4 } }
                assertEquals(listOf<Any>(1, CRUDE_CHAIR_ROW, 1, "2 x Plank|2 x Nails", 1), scripts[2].args)
                assertEquals(listOf<Any>(2, WOODEN_CHAIR_ROW, 8, "3 x Plank|3 x Nails", 0), scripts[3].args)
                assertEquals(listOf<Any>(2, 0), client.clientScripts().last { it.id == Furniture.LAYOUT_SCRIPT }.args)
                client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 2)
                client.await("the level refusal") { client.messages().firstOrNull { it.text == "[construction.furniture_level level=8]" } }

                // The crude wooden chair: the planks go, and the steel nails before the bronze; 58 XP; built and saved.
                client.locOp(CHAIR_SPACE, cx, cz, House.BUILD)
                menuOpen()
                client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                client.await("the chair") { if (client.shown(CRUDE_CHAIR, cx, cz)) Unit else null }
                assertEquals(listOf(0, 0, 3), listOf(client.count(PLANK), client.count(STEEL_NAILS), client.count(BRONZE_NAILS)))
                client.await("the XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == 58 } }
                assertEquals(CRUDE_CHAIR, player.house!!.room(House.STARTER_X, House.STARTER_Z + 1)!!.built[CHAIR_SPACE])

                // Out of building mode the chair is there; in it again, Remove asks, and yes puts the space back.
                client.locOp(House.EXIT_PORTAL, at.x, at.z + 1, House.EXIT_ENTER)
                client.await("outside") { client.position?.takeIf { it == Coord(OUTSIDE.x, OUTSIDE.z, 0) } }
                val home = client.goIn(House.HOME)
                val homeInstance = assertNotNull(server.world.instances.at(home.x, home.z))
                val hx = homeInstance.baseX + (House.STARTER_X shl 3) + 2
                val hz = homeInstance.baseZ + ((House.STARTER_Z + 1) shl 3) + 4
                client.await("the chair at home") { if (client.shown(CRUDE_CHAIR, hx, hz)) Unit else null }
                client.locOp(House.EXIT_PORTAL, home.x, home.z + 1, House.EXIT_ENTER)
                client.await("outside again") { client.position?.takeIf { it == Coord(OUTSIDE.x, OUTSIDE.z, 0) } }
                val back = client.goIn(House.BUILD_MODE)
                val third = assertNotNull(server.world.instances.at(back.x, back.z))
                val rx = third.baseX + (House.STARTER_X shl 3) + 2
                val rz = third.baseZ + ((House.STARTER_Z + 1) shl 3) + 4
                client.locOp(CRUDE_CHAIR, rx, rz, Furniture.REMOVE)
                client.menu("construction.remove_furniture_yes", "construction.remove_furniture_no")
                client.chooseOption(1)
                client.await("the space back") { if (client.shown(CHAIR_SPACE, rx, rz)) Unit else null }
                assertNull(player.house!!.room(House.STARTER_X, House.STARTER_Z + 1)!!.built[CHAIR_SPACE])

                // The three bronze nails left over and one steel make the next chair's two: the steel first, then one bronze,
                // as the menu counts every kind together (Codex review on #869).
                client.command("item $PLANK 2")
                client.command("item $STEEL_NAILS 1")
                client.await("more materials") { if (client.count(STEEL_NAILS) == 1 && client.count(PLANK) == 2) Unit else null }
                client.locOp(CHAIR_SPACE, rx, rz, House.BUILD)
                client.await("the creation menu again") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                client.await("the second chair") { if (client.shown(CRUDE_CHAIR, rx, rz)) Unit else null }
                assertEquals(listOf(0, 0, 2), listOf(client.count(PLANK), client.count(STEEL_NAILS), client.count(BRONZE_NAILS)))
            }
        }
    }

    @Test
    fun `a rug is built on every rug space at once, each tile its own part, and mixed nails make up a chair`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("erin").use { client ->
                client.ready()
                client.buyHouse()
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val px = instance.baseX + (House.STARTER_X shl 3)
                val pz = instance.baseZ + ((House.STARTER_Z + 1) shl 3)
                val player = server.world.playerNamed("erin")!!
                client.command("setlevel construction 2")
                for (obj in listOf(HAMMER, SAW)) client.command("item $obj 1")
                client.command("item $BOLT_OF_CLOTH 2")
                client.await("the cloth") { if (client.count(BOLT_OF_CLOTH) == 2) Unit else null }
                val xp = client.await("level 2") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 2 } }.xp

                // Build on the side tile: the corner, the side and the middle each become their part of the brown rug.
                client.locOp(RUG_SIDE_SPACE, px + 2, pz + 1, House.BUILD)
                client.await("the creation menu") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                val parts = listOf(Triple(BROWN_RUG_CORNER, px + 1, pz + 1), Triple(BROWN_RUG_SIDE, px + 2, pz + 1), Triple(BROWN_RUG_MIDDLE, px + 2, pz + 2))
                client.await("the rug") { if (parts.all { (id, x, z) -> client.shown(id, x, z) }) Unit else null }
                client.await("the XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 30 } }
                val room = player.house!!.room(House.STARTER_X, House.STARTER_Z + 1)!!
                assertEquals(mapOf(RUG_CORNER_SPACE to BROWN_RUG_CORNER, RUG_SIDE_SPACE to BROWN_RUG_SIDE, RUG_MIDDLE_SPACE to BROWN_RUG_MIDDLE), room.built)
                assertEquals(0, client.count(BOLT_OF_CLOTH))

                // Remove on the middle takes the whole rug up.
                client.locOp(BROWN_RUG_MIDDLE, px + 2, pz + 2, Furniture.REMOVE)
                client.menu("construction.remove_furniture_yes", "construction.remove_furniture_no")
                client.chooseOption(1)
                val spaces = listOf(Triple(RUG_CORNER_SPACE, px + 1, pz + 1), Triple(RUG_SIDE_SPACE, px + 2, pz + 1), Triple(RUG_MIDDLE_SPACE, px + 2, pz + 2))
                client.await("the spaces back") { if (spaces.all { (id, x, z) -> client.shown(id, x, z) }) Unit else null }
                assertEquals(emptyMap(), room.built)

                // One steel nail and one bronze make the crude chair's two, the steel taken first.
                client.command("item $PLANK 2")
                client.command("item $STEEL_NAILS 1")
                client.command("item $BRONZE_NAILS 1")
                client.await("the materials") { if (client.count(BRONZE_NAILS) == 1 && client.count(PLANK) == 2) Unit else null }
                client.locOp(CHAIR_SPACE, px + 2, pz + 4, House.BUILD)
                client.await("the creation menu again") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                client.await("the chair") { if (client.shown(CRUDE_CHAIR, px + 2, pz + 4)) Unit else null }
                assertEquals(listOf(0, 0, 0), listOf(client.count(PLANK), client.count(STEEL_NAILS), client.count(BRONZE_NAILS)))
            }
        }
    }

    @Test
    fun `a bookcase builds with its scroll rack, a fireplace on its own, and curtains on every window at once`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("finn").use { client ->
                client.ready()
                client.buyHouse()
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val px = instance.baseX + (House.STARTER_X shl 3)
                val pz = instance.baseZ + ((House.STARTER_Z + 1) shl 3)
                val room = server.world.playerNamed("finn")!!.house!!.room(House.STARTER_X, House.STARTER_Z + 1)!!
                client.command("setlevel construction 4")
                for (obj in listOf(HAMMER, SAW)) client.command("item $obj 1")
                client.command("item $PLANK 7")
                client.command("item $STEEL_NAILS 7")
                client.command("item $BOLT_OF_CLOTH 3")
                client.command("item $SOFT_CLAY 3")
                client.await("the materials") { if (client.count(SOFT_CLAY) == 3 && client.count(BOLT_OF_CLOTH) == 3) Unit else null }
                var xp = client.await("level 4") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 4 } }.xp

                fun build(space: Int, x: Int, z: Int, gain: Int, vararg shown: Triple<Int, Int, Int>) {
                    client.locOp(space, x, z, House.BUILD)
                    client.await("the creation menu") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                    client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                    client.await("$space built") { if (shown.all { (id, sx, sz) -> client.shown(id, sx, sz) }) Unit else null }
                    xp += gain
                    client.await("the XP for $space") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp } }
                }

                // The bookcase and, on the space beside it, its scroll rack.
                build(BOOKCASE_SPACE, px + 6, pz + 2, 115, Triple(WOODEN_BOOKCASE, px + 6, pz + 2), Triple(WOODEN_SCROLLS, px + 6, pz + 3))
                assertEquals(mapOf(BOOKCASE_SPACE to WOODEN_BOOKCASE, SCROLL_SPACE to WOODEN_SCROLLS), room.built)
                build(FIREPLACE_SPACE, px + 4, pz + 6, 30, Triple(CLAY_FIREPLACE, px + 4, pz + 6))
                // One build hangs curtains on both windows.
                build(CURTAIN_SPACE, px + 2, pz + 7, 132, Triple(TORN_CURTAINS, px + 2, pz + 7), Triple(TORN_CURTAINS, px + 5, pz + 7))
                assertEquals(TORN_CURTAINS, room.built[CURTAIN_SPACE])
                assertEquals(listOf(0, 0, 0, 0), listOf(client.count(PLANK), client.count(STEEL_NAILS), client.count(BOLT_OF_CLOTH), client.count(SOFT_CLAY)))

                // Remove on the scroll rack takes the bookcase down too; Remove on the far window takes both curtains.
                client.locOp(WOODEN_SCROLLS, px + 6, pz + 3, Furniture.REMOVE)
                client.menu("construction.remove_furniture_yes", "construction.remove_furniture_no")
                client.chooseOption(1)
                client.await("the bookcase spaces back") { if (client.shown(BOOKCASE_SPACE, px + 6, pz + 2) && client.shown(SCROLL_SPACE, px + 6, pz + 3)) Unit else null }
                client.locOp(TORN_CURTAINS, px + 5, pz + 7, Furniture.REMOVE)
                client.menu("construction.remove_furniture_yes", "construction.remove_furniture_no")
                client.chooseOption(1)
                client.await("the curtain spaces back") { if (client.shown(CURTAIN_SPACE, px + 2, pz + 7) && client.shown(CURTAIN_SPACE, px + 5, pz + 7)) Unit else null }
                assertEquals(mapOf(FIREPLACE_SPACE to CLAY_FIREPLACE), room.built)
            }
        }
    }

    @Test
    fun `a wooden larder is built in the kitchen, and Search gives its tea leaves and milk without end`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("finn").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("finn")!!
                // A kitchen east of the parlour, as building mode would add it (the rooms test builds one that way).
                player.house!!.rooms += HouseRoom(RoomType.KITCHEN, House.STARTER_X + 1, House.STARTER_Z + 1)
                client.command("setlevel construction 9")
                for (obj in listOf(HAMMER, SAW)) client.command("item $obj 1")
                client.command("item $PLANK 8")
                client.command("item $STEEL_NAILS 8")
                client.await("the materials") { if (client.count(STEEL_NAILS) == 8 && client.count(PLANK) == 8) Unit else null }
                val xp = client.await("level 9") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 9 } }.xp
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val lx = instance.baseX + ((House.STARTER_X + 1) shl 3) + 1
                val lz = instance.baseZ + ((House.STARTER_Z + 1) shl 3) + 6

                client.locOp(LARDER_SPACE, lx, lz, House.BUILD)
                client.await("the creation menu") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                client.await("the larder") { if (client.shown(WOODEN_LARDER, lx, lz)) Unit else null }
                client.await("the XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 228 } }

                // Search: the Make-X box of its supplies; two tea leaves, then a bucket of milk.
                client.locOp(WOODEN_LARDER, lx, lz, Kitchen.SEARCH)
                client.await("the supplies box") { if (Chatbox.SKILLMULTI in client.openInterfaces()) Unit else null }
                client.resumePause(Chatbox.SKILLMULTI, Chatbox.SKILLMULTI_FIRST_ITEM, 2)
                client.await("the tea leaves") { if (client.count(TEA_LEAVES) == 2) Unit else null }
                client.locOp(WOODEN_LARDER, lx, lz, Kitchen.SEARCH)
                client.await("the supplies box again") { if (Chatbox.SKILLMULTI in client.openInterfaces()) Unit else null }
                client.resumePause(Chatbox.SKILLMULTI, Chatbox.SKILLMULTI_FIRST_ITEM + 1, 1)
                client.await("the milk") { if (client.count(MILK) == 1) Unit else null }
                assertEquals(2, client.count(TEA_LEAVES))
            }
        }
    }

    @Test
    fun `a firepit cooks, a pump fills a bucket, shelves give a kettle, and the house's own supplies stay in the house`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("gwen").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("gwen")!!
                player.house!!.rooms += HouseRoom(RoomType.KITCHEN, House.STARTER_X + 1, House.STARTER_Z + 1)
                client.command("setlevel construction 9")
                for (obj in listOf(HAMMER, SAW)) client.command("item $obj 1")
                client.command("item $STEEL_BAR 6")
                client.command("item $SOFT_CLAY 2")
                client.command("item $PLANK 3")
                client.command("item $STEEL_NAILS 3")
                client.await("the materials") { if (client.count(STEEL_NAILS) == 3 && client.count(STEEL_BAR) == 6) Unit else null }
                val xp = client.await("level 9") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 9 } }.xp
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val kx = instance.baseX + ((House.STARTER_X + 1) shl 3)
                val kz = instance.baseZ + ((House.STARTER_Z + 1) shl 3)

                fun build(space: Int, x: Int, z: Int, built: Int) {
                    client.locOp(space, x, z, House.BUILD)
                    client.await("the creation menu on $space") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                    client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                    client.await("$built on $space") { if (client.shown(built, x, z)) Unit else null }
                }
                build(STOVE_SPACE, kx + 4, kz + 4, FIREPIT)
                build(SHELF_SPACE, kx + 6, kz + 6, WOODEN_SHELVES)
                assertTrue(client.shown(WOODEN_CROCKERY, kx + 6, kz + 5), "the crockery goes up with the shelves")
                build(SINK_SPACE, kx + 6, kz + 2, PUMP)
                client.await("the XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 40 + 87 + 100 } }

                // The firepit cooks as a fire: one raw shrimp, cooked or burnt.
                val raw = Cooking.SHRIMPS.raw
                client.command("item $raw 1")
                client.await("the raw shrimp") { if (client.count(raw) == 1) Unit else null }
                client.locTarget(FIREPIT, kx + 4, kz + 4, InventoryTab.INTERFACE, InventoryTab.ITEMS, client.slotOf(raw), raw)
                val box = client.await("the Make-X box or the shrimp cooked") {
                    when {
                        Chatbox.SKILLMULTI in client.openInterfaces() -> true
                        client.count(raw) == 0 -> false
                        else -> null
                    }
                }
                if (box) client.resumePause(Chatbox.SKILLMULTI, Chatbox.SKILLMULTI_FIRST_ITEM, 1)
                client.await("the shrimp off the firepit") {
                    if (client.count(raw) == 0 && client.count(Cooking.SHRIMPS.cooked) + client.count(Cooking.SHRIMPS.burnt) == 1) Unit else null
                }

                // The pump fills a bucket.
                client.command("item $BUCKET 1")
                client.await("the bucket") { if (client.count(BUCKET) == 1) Unit else null }
                client.locTarget(PUMP, kx + 6, kz + 2, InventoryTab.INTERFACE, InventoryTab.ITEMS, client.slotOf(BUCKET), BUCKET)
                client.await("the bucket of water") { if (client.count(BUCKET_OF_WATER) == 1) Unit else null }

                // The shelves' Search: their crockery in the Make-X box, the kettle first.
                client.locOp(WOODEN_SHELVES, kx + 6, kz + 6, Kitchen.SEARCH)
                client.await("the supplies box") { if (Chatbox.SKILLMULTI in client.openInterfaces()) Unit else null }
                client.resumePause(Chatbox.SKILLMULTI, Chatbox.SKILLMULTI_FIRST_ITEM, 1)
                client.await("the kettle") { if (client.count(KETTLE) == 1) Unit else null }

                // Leaving takes the kettle and tea leaves; milk and the bucket of water go along.
                client.command("item $TEA_LEAVES 2")
                client.command("item $MILK 1")
                client.await("the tea leaves and milk") { if (client.count(TEA_LEAVES) == 2 && client.count(MILK) == 1) Unit else null }
                // A save from inside (a shutdown, an autosave) leaves them behind too, and takes nothing from the player.
                val saved = server.world.snapshot(player).inventory.values.map { it.id }
                assertTrue(KETTLE !in saved && TEA_LEAVES !in saved && MILK in saved, "saved: $saved")
                assertEquals(listOf(1, 2), listOf(client.count(KETTLE), client.count(TEA_LEAVES)))
                client.tele(OUTSIDE.x, OUTSIDE.z)
                client.await("the house's supplies gone") { if (client.count(KETTLE) == 0 && client.count(TEA_LEAVES) == 0) Unit else null }
                assertEquals(listOf(1, 1), listOf(client.count(MILK), client.count(BUCKET_OF_WATER)))
            }
        }
    }

    @Test
    fun `a dining table builds and is saved, a crested decoration is refused for its crest, and the Greenman carving builds`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("hana").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("hana")!!
                player.house!!.rooms += HouseRoom(RoomType.DINING_ROOM, House.STARTER_X + 1, House.STARTER_Z + 1)
                client.command("setlevel construction 16")
                for (obj in listOf(HAMMER, SAW)) client.command("item $obj 1")
                client.command("item $PLANK 4")
                client.command("item $STEEL_NAILS 4")
                client.command("item $OAK_PLANK 2")
                client.command("item $GREENMAN_ITEM 1")
                client.await("the materials") { if (client.count(GREENMAN_ITEM) == 1 && client.count(OAK_PLANK) == 2 && client.count(STEEL_NAILS) == 4) Unit else null }
                val xp = client.await("level 16") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 16 } }.xp
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val dx = instance.baseX + ((House.STARTER_X + 1) shl 3)
                val dz = instance.baseZ + ((House.STARTER_Z + 1) shl 3)
                fun menu(space: Int, x: Int, z: Int, slot: Int) {
                    client.locOp(space, x, z, House.BUILD)
                    client.await("the creation menu on $space") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                    client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, slot)
                }

                menu(TABLE_SPACE, dx + 3, dz + 3, 1)
                client.await("the table") { if (client.shown(WOOD_TABLE, dx + 3, dz + 3)) Unit else null }
                client.await("the table's XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 115 } }

                // The oak decoration needs a family crest: refused, its oak planks kept.
                menu(DECORATION_SPACE, dx + 1, dz + 6, 1)
                client.await("the crest refusal") { client.messages().firstOrNull { it.text == "[construction.furniture_crest]" } }
                assertEquals(2, client.count(OAK_PLANK))
                assertTrue(!client.shown(GREENMAN, dx + 1, dz + 6))

                // The Greenman carving goes up on the same space, for no XP.
                menu(DECORATION_SPACE, dx + 1, dz + 6, 2)
                client.await("the carving") { if (client.shown(GREENMAN, dx + 1, dz + 6)) Unit else null }
                client.await("the carving used") { if (client.count(GREENMAN_ITEM) == 0) Unit else null }
                assertEquals(xp + 115, client.stat(Skill.CONSTRUCTION.id)!!.xp)

                // Both are saved with the dining room and read back.
                val read = assertNotNull(PlayerSave.fromJson(server.world.snapshot(player).toJson("hana")).house)
                val room = read.rooms.single { it.type == RoomType.DINING_ROOM }
                assertEquals(mapOf(TABLE_SPACE to WOOD_TABLE, DECORATION_SPACE to GREENMAN), room.built)
            }
        }
    }

    @Test
    fun `a tool store is built, Searched and upgraded over the one before it, and a workbench builds with its stool`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ivan").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("ivan")!!
                player.house!!.rooms += HouseRoom(RoomType.WORKSHOP, House.STARTER_X + 1, House.STARTER_Z + 1)
                client.command("setlevel construction 25")
                for (obj in listOf(HAMMER, SAW)) client.command("item $obj 1")
                client.command("item $OAK_PLANK 4")
                client.command("item $PLANK 5")
                client.command("item $STEEL_NAILS 5")
                client.await("the materials") { if (client.count(OAK_PLANK) == 4 && client.count(STEEL_NAILS) == 5) Unit else null }
                val xp = client.await("level 25") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 25 } }.xp
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val wx = instance.baseX + ((House.STARTER_X + 1) shl 3)
                val wz = instance.baseZ + ((House.STARTER_Z + 1) shl 3)
                fun menu(id: Int, x: Int, z: Int, op: Int, slot: Int, offered: List<Int>) {
                    val before = client.clientScripts().size
                    client.locOp(id, x, z, op)
                    client.await("the creation menu on $id") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                    val shown = client.await("its slots") { client.clientScripts().drop(before).filter { it.id == Furniture.ENTRY_SCRIPT }.map { it.args[1] }.takeIf { it.size >= offered.size } }
                    assertEquals(offered, shown)
                    client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, slot)
                }

                // An empty tool space offers only the first store: the others upgrade it. Built from the second space, it racks
                // the first and leaves the second bare (Codex review on #968).
                menu(TOOL_SPACE_B, wx + 1, wz + 3, House.BUILD, 1, listOf(TOOL_STORE_1_ROW))
                client.await("the first rack") { if (client.shown(TOOLS_1, wx + 1, wz + 2)) Unit else null }
                client.await("its XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 120 } }
                assertTrue(!client.shown(TOOLS_2, wx + 1, wz + 3))

                // Search: the Make-X box of its tools; a chisel.
                client.locOp(TOOLS_1, wx + 1, wz + 2, Kitchen.SEARCH)
                client.await("the tools box") { if (Chatbox.SKILLMULTI in client.openInterfaces()) Unit else null }
                client.resumePause(Chatbox.SKILLMULTI, Chatbox.SKILLMULTI_FIRST_ITEM + 2, 1)
                client.await("the chisel") { if (client.count(CHISEL) == 1) Unit else null }

                // Upgrade on the rack offers the second store, which racks the second space too.
                menu(TOOLS_1, wx + 1, wz + 2, Furniture.UPGRADE, 1, listOf(TOOL_STORE_1_ROW + 1))
                client.await("the second rack") { if (client.shown(TOOLS_2, wx + 1, wz + 3)) Unit else null }
                client.await("its XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 240 } }
                assertEquals(0, client.count(OAK_PLANK))
                client.locOp(TOOLS_2, wx + 1, wz + 3, Kitchen.SEARCH)
                client.await("the second box") { if (Chatbox.SKILLMULTI in client.openInterfaces()) Unit else null }
                client.resumePause(Chatbox.SKILLMULTI, Chatbox.SKILLMULTI_FIRST_ITEM + 1, 1)
                client.await("the knife") { if (client.count(KNIFE) == 1) Unit else null }

                // The bare third space offers the third store, over the second.
                menu(TOOL_SPACE_C, wx + 1, wz + 4, House.BUILD, 1, listOf(TOOL_STORE_1_ROW + 2))
                client.await("the refusal for the level") { client.messages().firstOrNull { it.text == "[construction.furniture_level level=35]" } }

                // The workbench and its stool go up together.
                menu(WORKBENCH_SPACE, wx + 3, wz + 3, House.BUILD, 1, listOf(WOODEN_WORKBENCH_ROW))
                client.await("the workbench") { if (client.shown(WOODEN_WORKBENCH, wx + 3, wz + 3)) Unit else null }
                client.await("the stool") { if (client.shown(STOOL, wx + 3, wz + 2)) Unit else null }

                val read = assertNotNull(PlayerSave.fromJson(server.world.snapshot(player).toJson("ivan")).house)
                val room = read.rooms.single { it.type == RoomType.WORKSHOP }
                assertEquals(mapOf(TOOL_SPACE_A to TOOLS_1, TOOL_SPACE_B to TOOLS_2, WORKBENCH_SPACE to WOODEN_WORKBENCH, WORKBENCH_STOOL_SPACE to STOOL), room.built)
            }
        }
    }

    @Test
    fun `a costume room's treasure chest is built on its space, upgraded to the teak one over it, and the top one has no Upgrade`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("una").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("una")!!
                player.house!!.rooms += HouseRoom(RoomType.COSTUME_ROOM, House.STARTER_X + 1, House.STARTER_Z + 1)
                client.command("setlevel construction 66")
                for (obj in listOf(HAMMER, SAW)) client.command("item $obj 1")
                client.command("item $OAK_PLANK 2")
                client.command("item $TEAK_PLANK 2")
                client.await("the planks") { if (client.count(OAK_PLANK) == 2 && client.count(TEAK_PLANK) == 2) Unit else null }
                val xp = client.await("level 66") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 66 } }.xp
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val cx = instance.baseX + ((House.STARTER_X + 1) shl 3) + 4
                val cz = instance.baseZ + ((House.STARTER_Z + 1) shl 3) + 4
                fun menu(id: Int, op: Int, offered: List<Int>) {
                    val before = client.clientScripts().size
                    client.locOp(id, cx, cz, op)
                    client.await("the creation menu on $id") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                    val shown = client.await("its slots") { client.clientScripts().drop(before).filter { it.id == Furniture.ENTRY_SCRIPT }.map { it.args[1] }.takeIf { it.size >= offered.size } }
                    assertEquals(offered, shown)
                    client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                }

                // The empty space offers only the oak chest: the others upgrade it.
                menu(CHEST_SPACE, House.BUILD, listOf(OAK_TREASURE_CHEST_ROW))
                client.await("the oak chest") { if (client.shown(OAK_TREASURE_CHEST, cx, cz)) Unit else null }
                client.await("its XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 120 } }

                // Upgrade offers the teak chest, built over it for its own XP.
                menu(OAK_TREASURE_CHEST, Furniture.UPGRADE, listOf(OAK_TREASURE_CHEST_ROW + 1))
                client.await("the teak chest") { if (client.shown(TEAK_TREASURE_CHEST, cx, cz)) Unit else null }
                client.await("its XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 300 } }
                assertEquals(0, client.count(OAK_PLANK) + client.count(TEAK_PLANK))
                assertEquals(mapOf(CHEST_SPACE to TEAK_TREASURE_CHEST), player.house!!.rooms.single { it.type == RoomType.COSTUME_ROOM }.built)

                // The mahogany chest is the top one: nothing upgrades it, so it has no Upgrade handler.
                assertTrue(18808 !in FurnitureBuilds.UPGRADABLE && TEAK_TREASURE_CHEST in FurnitureBuilds.UPGRADABLE)
            }
        }
    }

    @Test
    fun `a costume room's treasure chest opens, stores its tiers' sets for the owner, takes them back, and holds the chest while full`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("vera").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("vera")!!
                server.onTick {
                    player.house!!.rooms += HouseRoom(RoomType.COSTUME_ROOM, House.STARTER_X + 1, House.STARTER_Z + 1).also { it.built[CHEST_SPACE] = OAK_TREASURE_CHEST }
                }
                for (plank in listOf(TEAK_PLANK, HAMMER, OAK_PLANK)) client.command("item $plank 1")
                client.await("the planks") { if (client.count(TEAK_PLANK) + client.count(HAMMER) + client.count(OAK_PLANK) == 3) Unit else null }
                val at = client.goIn(House.HOME)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val cx = instance.baseX + ((House.STARTER_X + 1) shl 3) + 4
                val cz = instance.baseZ + ((House.STARTER_Z + 1) shl 3) + 4
                fun slot(id: Int) = server.onTick { player.inventory.contents().first { it.second.id == id }.first }
                fun shownList(before: Int) = client.await("the window's list") {
                    client.clientScripts().drop(before).lastOrNull { it.id == CostumeRoom.INIT_SCRIPT }?.args
                }
                fun stored() = client.inventory(CostumeRoom.STORE_INV + HeadlessClient.OTHER_INV).filterNotNull().map { it.id }

                // Open swaps in the open chest; Search shows the window on the beginner list, with the owner's ops.
                client.locOp(OAK_TREASURE_CHEST, cx, cz, CostumeRoom.OPEN)
                client.await("the open chest") { if (client.shown(OAK_TREASURE_CHEST + 1, cx, cz)) Unit else null }
                var before = client.clientScripts().size
                client.locOp(OAK_TREASURE_CHEST + 1, cx, cz, CostumeRoom.SEARCH)
                client.await("the window") { if (CostumeRoom.MAIN in client.openInterfaces()) Unit else null }
                assertEquals(listOf<Any>(CostumeRoom.TREASURE_LISTS[0], 1, 1), shownList(before))

                // The beginner set stores from the inventory; the easy set isn't on this list.
                client.ifButton(CostumeRoom.SIDE, CostumeRoom.SIDE_ITEMS, 1, slot(TEAK_PLANK), TEAK_PLANK)
                client.await("the teak plank stored") { if (stored() == listOf(TEAK_PLANK) && client.count(TEAK_PLANK) == 0) Unit else null }
                client.ifButton(CostumeRoom.SIDE, CostumeRoom.SIDE_ITEMS, 1, slot(HAMMER), HAMMER)
                client.await("the refusal") { client.messages().firstOrNull { it.text == "[construction_costume.cant_store]" } }
                assertEquals(1, client.count(HAMMER))

                // Tiers: the oak chest shows easy, and stores its set there; medium is beyond it.
                before = client.clientScripts().size
                client.ifButton(CostumeRoom.MAIN, CostumeRoom.TIERS, 3)
                assertEquals(listOf<Any>(CostumeRoom.TREASURE_LISTS[1], 1, 1), shownList(before))
                client.ifButton(CostumeRoom.SIDE, CostumeRoom.SIDE_ITEMS, 1, slot(HAMMER), HAMMER)
                client.await("the hammer stored") { if (stored().toSet() == setOf(TEAK_PLANK, HAMMER)) Unit else null }
                before = client.clientScripts().size
                client.ifButton(CostumeRoom.MAIN, CostumeRoom.TIERS, 4)
                client.ifButton(CostumeRoom.MAIN, CostumeRoom.TIERS, 3)
                assertEquals(listOf<Any>(CostumeRoom.TREASURE_LISTS[1], 1, 1), shownList(before))
                assertEquals(1, client.clientScripts().drop(before).count { it.id == CostumeRoom.INIT_SCRIPT })

                // Take puts one back; a chest still holding something can't be removed.
                client.ifButton(CostumeRoom.MAIN, CostumeRoom.ITEMS, 1, 1, HAMMER)
                client.await("the hammer back") { if (client.count(HAMMER) == 1 && stored() == listOf(TEAK_PLANK)) Unit else null }
                assertEquals(mapOf(TEAK_PLANK to 1), server.onTick { player.costumes.toMap() })
                assertTrue(server.onTick { server.world.costumeRoom.holdsAny(player, OAK_TREASURE_CHEST) })

                // Set on the beginner row (its sub is the set's index times 44) takes the whole set back.
                before = client.clientScripts().size
                client.ifButton(CostumeRoom.MAIN, CostumeRoom.TIERS, 2)
                shownList(before)
                client.ifButton(CostumeRoom.MAIN, CostumeRoom.ITEMS, 1, 0)
                client.await("the teak plank back") { if (client.count(TEAK_PLANK) == 1 && stored().isEmpty()) Unit else null }
                assertTrue(!server.onTick { server.world.costumeRoom.holdsAny(player, OAK_TREASURE_CHEST) })

                // Remove-room keeps a costume room whose storage holds anything, as removing its piece does (exploit review
                // R70B-2): Build on the parlour's east doorway, onto the costume room, refuses.
                server.onTick { player.costumes[TEAK_PLANK] = 1 }
                val build = client.goIn(House.BUILD_MODE)
                val home = assertNotNull(server.world.instances.at(build.x, build.z))
                val px = home.baseX + (House.STARTER_X shl 3)
                val pz = home.baseZ + ((House.STARTER_Z + 1) shl 3)
                client.locOp(House.DOOR_HOTSPOT_LEFT, px + 7, pz + 3, House.BUILD)
                client.await("the costume room kept") { client.messages().firstOrNull { it.text == "[construction_costume.not_empty]" } }
                assertNotNull(player.house!!.room(House.STARTER_X + 1, House.STARTER_Z + 1))
            }
        }
    }

    @Test
    fun `the hangman game's mannequin takes single letters and guesses of up to five, adds a piece for each wrong one, and goes when banished`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("wren").use { client ->
                client.ready()
                client.buyHouse()
                val wren = server.world.playerNamed("wren")!!
                val at = client.goIn(House.HOME)
                // The game beside her in the garden, built there as far as the house knows (the games room's game space
                // isn't in this fixture).
                val game = ZoneLoc(Hangman.GAME, LocShape.CENTREPIECE_STRAIGHT, 0, at.x + 1, at.z, House.GROUND)
                server.onTick {
                    wren.house!!.room(House.STARTER_X, House.STARTER_Z)!!.built[-1] = Hangman.GAME
                    server.world.locs.add(game)
                }
                client.await("the game") { if (client.shown(Hangman.GAME, at.x + 1, at.z)) Unit else null }

                // With no answer's words in the dialogue file, there is nothing to play.
                client.locOp(Hangman.GAME, at.x + 1, at.z, Hangman.ACTIVATE)
                client.await("the refusal") { client.messages().firstOrNull { it.text == "[construction_hangman.no_words]" } }
                server.onTick { server.world.dialogueText = osrsps.game.dialogue.DialogueText(mapOf("construction_hangman.word_100" to "ZAMORAK")) }

                client.locOp(Hangman.GAME, at.x + 1, at.z, Hangman.ACTIVATE)
                val npc = client.await("the mannequin") { client.npcs().firstOrNull { it.id == Hangman.STAGES.first() } }
                assertEquals("ZAMORAK", server.onTick { server.world.hangman.wordOf(server.world.npcs[npc.index]!!) })
                client.npcOp(npc.index, Hangman.GUESS_LETTER)
                client.await("the window") { if (Hangman.WINDOW in client.openInterfaces()) Unit else null }
                client.await("the blanks") { client.text(Hangman.WINDOW, Hangman.WORD)?.takeIf { it == "_______" } }

                // A right letter fills every blank it matches, and its button goes.
                client.ifButton(Hangman.WINDOW, 0, 1)
                client.await("the A's") { client.text(Hangman.WINDOW, Hangman.WORD)?.takeIf { it == "_A___A_" } }
                // The hide can come a packet after the text: waited for, not read at once (it failed once on CI, #1114).
                client.await("the A button hidden") { if (client.hidden(Hangman.WINDOW, 0) == true) Unit else null }

                // A wrong one adds a piece: the next stage of the mannequin.
                client.ifButton(Hangman.WINDOW, 1, 1)
                client.await("the wrong guess") { client.messages().firstOrNull { it.text == "[construction_hangman.wrong]" } }
                client.await("the first piece") { client.npcs().firstOrNull { it.index == npc.index && it.id == Hangman.STAGES[1] } }
                // Its button goes too, and clicking it again adds nothing (Codex review on #1077).
                client.await("B's button gone") { if (client.hidden(Hangman.WINDOW, 1) == true) Unit else null }
                client.ifButton(Hangman.WINDOW, 1, 1)

                // GUESS takes letters in any order: all right shows them all; one wrong shows none and adds a piece.
                client.ifButton(Hangman.WINDOW, Hangman.GUESS_BUTTON, 1)
                client.ifButton(Hangman.WINDOW, 'M' - 'A', 1)
                client.ifButton(Hangman.WINDOW, 'Z' - 'A', 1)
                client.await("the typed letters") { client.text(Hangman.WINDOW, Hangman.TYPED)?.takeIf { it == "MZ" } }
                client.ifButton(Hangman.WINDOW, Hangman.GUESS_BUTTON, 1)
                client.await("Z and M") { client.text(Hangman.WINDOW, Hangman.WORD)?.takeIf { it == "ZAM__A_" } }
                client.ifButton(Hangman.WINDOW, Hangman.GUESS_BUTTON, 1)
                client.ifButton(Hangman.WINDOW, 'O' - 'A', 1)
                client.ifButton(Hangman.WINDOW, 'X' - 'A', 1)
                client.ifButton(Hangman.WINDOW, Hangman.GUESS_BUTTON, 1)
                client.await("the second piece") { client.npcs().firstOrNull { it.index == npc.index && it.id == Hangman.STAGES[2] } }
                assertEquals("ZAM__A_", client.text(Hangman.WINDOW, Hangman.WORD))

                // Filling in the word wins, and a new word starts on a bare mannequin.
                client.ifButton(Hangman.WINDOW, Hangman.GUESS_BUTTON, 1)
                for (letter in "KOR") client.ifButton(Hangman.WINDOW, letter - 'A', 1)
                client.ifButton(Hangman.WINDOW, Hangman.GUESS_BUTTON, 1)
                client.await("the win") { client.messages().firstOrNull { it.text == "[construction_hangman.won name=wren]" } }
                client.await("the window shut") { if (Hangman.WINDOW !in client.openInterfaces()) Unit else null }
                client.await("a bare mannequin") { client.npcs().firstOrNull { it.index == npc.index && it.id == Hangman.STAGES.first() } }

                // Banish: the mannequin goes and the game is back.
                client.npcOp(npc.index, Hangman.BANISH)
                client.await("the game back") { if (client.npcs().none { it.index == npc.index } && server.onTick { server.world.locs.exists(game) }) Unit else null }
            }
        }
    }

    @Test
    fun `the jester comes out of his box, counts each copy of his emotes once, and goes back after ten or when banished`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("wren").use { client ->
                client.ready()
                client.buyHouse()
                val wren = server.world.playerNamed("wren")!!
                val at = client.goIn(House.HOME)
                // The game beside her in the garden, built there as far as the house knows.
                val game = ZoneLoc(Jester.GAME, LocShape.CENTREPIECE_STRAIGHT, 0, at.x + 1, at.z, House.GROUND)
                server.onTick {
                    wren.house!!.room(House.STARTER_X, House.STARTER_Z)!!.built[-1] = Jester.GAME
                    server.world.locs.add(game)
                }
                client.await("the game") { if (client.shown(Jester.GAME, at.x + 1, at.z)) Unit else null }

                client.locOp(Jester.GAME, at.x + 1, at.z, Jester.ACTIVATE)
                val jester = client.await("the jester") { client.npcs().firstOrNull { it.id == Jester.JESTER } }
                client.await("the empty box") { if (client.shown(Jester.EMPTY_BOX, at.x + 1, at.z)) Unit else null }
                fun npc() = server.world.npcs[jester.index]!!
                fun emote(index: Int) = client.ifButton(Emotes.INTERFACE, Emotes.CONTENTS, 1, sub = index)

                // A wrong emote counts for nothing; the right one counts once, however often it is done.
                var (turn, wanted) = server.onTick { server.world.jester.turnOf(npc()) to server.world.jester.wantedOf(npc()) }
                emote((wanted + 1) % Jester.EMOTES.size)
                emote(wanted)
                emote(wanted)
                client.await("the first copy") { client.messages().firstOrNull { it.text == "[construction_jester.copied count=1]" } }
                for (count in 2..Jester.COPIES) {
                    val (next, emote) = client.await("his next emote") {
                        server.onTick { server.world.jester.turnOf(npc()) to server.world.jester.wantedOf(npc()) }.takeIf { it.first > turn }
                    }
                    turn = next
                    emote(emote)
                    client.await("copy $count") { client.messages().firstOrNull { it.text == "[construction_jester.copied count=$count]" } }
                }
                assertEquals(1, client.messages().count { it.text == "[construction_jester.copied count=1]" })
                assertEquals(0, client.messages().count { it.text == "[construction_jester.copied count=11]" })

                // Ten copies win, and he goes back in his box.
                client.await("the win") { client.messages().firstOrNull { it.text == "[construction_jester.won name=wren]" } }
                client.await("the game back") { if (client.npcs().none { it.index == jester.index } && server.onTick { server.world.locs.exists(game) }) Unit else null }

                // Banish sends him back too.
                client.locOp(Jester.GAME, at.x + 1, at.z, Jester.ACTIVATE)
                val again = client.await("the jester again") { client.npcs().firstOrNull { it.id == Jester.JESTER } }
                client.npcOp(again.index, Jester.BANISH)
                client.await("banished") { if (client.npcs().none { it.index == again.index } && server.onTick { server.world.locs.exists(game) }) Unit else null }
            }
        }
    }

    @Test
    fun `the treasure fairy gives a stone and hides, the stone says hot or warmer or colder, and feeling it on her tile finds her`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("wren").use { client ->
                client.ready()
                client.buyHouse()
                val wren = server.world.playerNamed("wren")!!
                val at = client.goIn(House.HOME)
                val game = ZoneLoc(TreasureHunt.GAME, LocShape.CENTREPIECE_STRAIGHT, 0, at.x + 1, at.z, House.GROUND)
                server.onTick {
                    wren.house!!.room(House.STARTER_X, House.STARTER_Z)!!.built[-1] = TreasureHunt.GAME
                    server.world.locs.add(game)
                }
                client.await("the game") { if (client.shown(TreasureHunt.GAME, at.x + 1, at.z)) Unit else null }
                fun feel() = client.ifButton(InventoryTab.INTERFACE, InventoryTab.ITEMS, 2, client.slotOf(TreasureHunt.STONE), TreasureHunt.STONE)

                client.locOp(TreasureHunt.GAME, at.x + 1, at.z, TreasureHunt.ACTIVATE)
                client.await("the stone") { if (client.count(TreasureHunt.STONE) == 1) Unit else null }
                client.await("the open house") { if (client.shown(TreasureHunt.OPEN, at.x + 1, at.z)) Unit else null }
                val (fx, fz) = server.onTick { server.world.treasureHunt.fairyAt(wren) }!!
                assertTrue(server.onTick { server.world.canStand(fx, fz, House.GROUND) && server.world.houses.houseAt(fx, fz) != null })

                // Felt where it was given: no nearer or further, unless she is close. She may hide on the player's own tile
                // (the pick is random), so they step off it first (Codex review on #1084).
                if (server.onTick { wren.x == fx && wren.z == fz }) {
                    val (sx, sz) = server.onTick { listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).map { (dx, dz) -> fx + dx to fz + dz }.first { (x, z) -> server.world.canStand(x, z, House.GROUND) } }
                    client.walk(sx, sz)
                    client.await("off her tile") { if (server.onTick { wren.x == sx && wren.z == sz }) Unit else null }
                }
                val (px, pz) = server.onTick { wren.x to wren.z }
                fun distance(x: Int, z: Int) = maxOf(kotlin.math.abs(x - fx), kotlin.math.abs(z - fz))
                feel()
                val first = if (distance(px, pz) <= TreasureHunt.HOT_DISTANCE) "hot" else "same"
                client.await("the first feel") { client.messages().firstOrNull { it.text == "[construction_treasure_hunt.$first]" } }

                // On her tile: she shows, the finder is told, and the stone goes back with the house closing.
                client.walk(fx, fz)
                client.await("her tile") { if (server.onTick { wren.x == fx && wren.z == fz }) Unit else null }
                feel()
                client.await("found") { client.messages().firstOrNull { it.text == "[construction_treasure_hunt.found name=wren]" } }
                client.await("the fairy") { client.npcs().firstOrNull { it.id == TreasureHunt.FAIRY } }
                client.await("the stone taken") { if (client.count(TreasureHunt.STONE) == 0) Unit else null }
                client.await("the house closed") { if (server.onTick { server.world.locs.exists(game) }) Unit else null }

                // With no hunt on, the stone says so; the hunt can start again.
                server.onTick { wren.inventory.add(server.world.objTypes[TreasureHunt.STONE]!!, 1) }
                client.await("a stone") { if (client.count(TreasureHunt.STONE) == 1) Unit else null }
                feel()
                client.await("no hunt") { client.messages().firstOrNull { it.text == "[construction_treasure_hunt.no_hunt]" } }

                // A full backpack and no stone: no hunt, and the game stays shut. With room, it starts.
                server.onTick {
                    wren.inventory.clear()
                    repeat(28) { wren.inventory.add(server.world.objTypes[OAK_PLANK]!!, 1) }
                }
                client.walk(at.x, at.z)
                client.await("back by the game") { if (server.onTick { wren.x == at.x && wren.z == at.z && wren.inventory.count(OAK_PLANK) == 28L }) Unit else null }
                client.locOp(TreasureHunt.GAME, at.x + 1, at.z, TreasureHunt.ACTIVATE)
                client.await("no room") { client.messages().firstOrNull { it.text == "[construction_treasure_hunt.no_space]" } }
                assertTrue(server.onTick { server.world.locs.exists(game) && server.world.treasureHunt.fairyAt(wren) == null })
                server.onTick { wren.inventory.remove(0) }
                client.locOp(TreasureHunt.GAME, at.x + 1, at.z, TreasureHunt.ACTIVATE)
                client.await("a stone at last") { if (client.count(TreasureHunt.STONE) == 1) Unit else null }
                client.await("the house open again") { if (client.shown(TreasureHunt.OPEN, at.x + 1, at.z)) Unit else null }

                // One stone a hunt: one dropped isn't given again (exploit review R70B-1), and it stays in the house.
                assertTrue(TreasureHunt.STONE in osrsps.game.skill.construction.HouseOnly.OBJS)
                server.onTick { wren.inventory.remove((0 until 28).first { wren.inventory[it]?.id == TreasureHunt.STONE }) }
                client.await("the stone gone") { if (client.count(TreasureHunt.STONE) == 0) Unit else null }
                client.locOp(TreasureHunt.OPEN, at.x + 1, at.z, TreasureHunt.ACTIVATE)
                client.awaitTicks(5)
                assertEquals(0, client.count(TreasureHunt.STONE))

                // A guest who joins with a full pack gets no stone, and can join again once there's room (Codex review on #1126).
                server.login("rook").use { other ->
                    other.ready()
                    val rook = server.world.playerNamed("rook")!!
                    server.onTick {
                        server.world.teleport(rook, at.x, at.z, House.GROUND)
                        repeat(28) { rook.inventory.add(server.world.objTypes[OAK_PLANK]!!, 1) }
                    }
                    other.await("in the house, full") { if (server.onTick { rook.x == at.x && rook.inventory.count(OAK_PLANK) == 28L }) Unit else null }
                    other.locOp(TreasureHunt.OPEN, at.x + 1, at.z, TreasureHunt.ACTIVATE)
                    other.await("no room") { other.messages().firstOrNull { it.text == "[construction_treasure_hunt.no_space]" } }
                    server.onTick { rook.inventory.remove(0) }
                    other.locOp(TreasureHunt.OPEN, at.x + 1, at.z, TreasureHunt.ACTIVATE)
                    other.await("the guest's stone") { if (server.onTick { rook.inventory.count(TreasureHunt.STONE) } == 1L) Unit else null }
                }
            }
        }
    }

    @Test
    fun `the elemental balance's sphere takes spells in turn, each moving its colour, and whoever turns it white wins`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("wren").use { client ->
                client.ready()
                client.buyHouse()
                val wren = server.world.playerNamed("wren")!!
                val at = client.goIn(House.HOME)
                val game = ZoneLoc(ElementalBalance.GAMES.first(), LocShape.CENTREPIECE_STRAIGHT, 0, at.x + 1, at.z, House.GROUND)
                server.onTick {
                    wren.house!!.room(House.STARTER_X, House.STARTER_Z)!!.built[-1] = game.id
                    server.world.locs.add(game)
                }
                client.await("the game") { if (client.shown(game.id, at.x + 1, at.z)) Unit else null }
                client.commandReply("setlevel magic 13") { it.contains("Magic") }
                client.command("item $FIRE_RUNE 100")
                client.command("item $AIR_RUNE 100")
                client.command("item $MIND_RUNE 100")
                client.await("the runes") { if (client.count(MIND_RUNE) == 100) Unit else null }

                client.locOp(game.id, at.x + 1, at.z, ElementalBalance.ACTIVATE)
                val sphere = client.await("the sphere") { client.npcs().firstOrNull { it.id in spheres.map { s -> s.id } } }
                fun npc() = server.world.npcs[sphere.index]!!
                assertTrue(server.onTick { server.world.elementalBalance.stateOf(npc()) }!!.let { (air, water) -> (air == 0) != (water == 0) && maxOf(kotlin.math.abs(air), kotlin.math.abs(water)) in 1..ElementalBalance.SHADES })

                // Blue at its second shade: Fire Strike takes it down one, paying its runes.
                server.onTick { server.world.elementalBalance.setState(npc(), 0, 2) }
                client.await("blue 2") { client.npcs().firstOrNull { it.index == sphere.index && it.id == 3378 } }
                client.npcTarget(sphere.index, Spells.SPELLBOOK, FIRE_STRIKE)
                // Her turn is taken as the spell is released, before it lands: one cast from further away can land after a
                // nearer one cast later (Codex review on #1087).
                client.await("her turn taken in flight") {
                    server.onTick { server.world.elementalBalance.lastOf(npc()) to server.world.elementalBalance.stateOf(npc()) }
                        .takeIf { (last, state) -> last == "wren" && state == (0 to 2) }
                }
                client.await("blue 1") { client.npcs().firstOrNull { it.index == sphere.index && it.id == 3377 } }
                assertEquals(99, client.count(MIND_RUNE))

                // Not twice in a row: another player casts between.
                client.npcTarget(sphere.index, Spells.SPELLBOOK, FIRE_STRIKE)
                client.await("not her turn") { client.messages().firstOrNull { it.text == "[construction_elemental_balance.not_your_turn]" } }
                assertEquals(99, client.count(MIND_RUNE))
                assertEquals(0 to 1, server.onTick { server.world.elementalBalance.stateOf(npc()) })

                // White wins, and it starts again at a colour.
                server.onTick { server.world.elementalBalance.setState(npc(), 0, 1) }
                client.npcTarget(sphere.index, Spells.SPELLBOOK, FIRE_STRIKE)
                client.await("the win") { client.messages().firstOrNull { it.text == "[construction_elemental_balance.won name=wren]" } }
                assertTrue(server.onTick { server.world.elementalBalance.stateOf(npc()) } != (0 to 0))

                // Banish: the sphere goes and the balance is back.
                client.npcOp(sphere.index, ElementalBalance.BANISH)
                client.await("the game back") { if (client.npcs().none { it.index == sphere.index } && server.onTick { server.world.locs.exists(game) }) Unit else null }
            }
        }
    }

    @Test
    fun `the owner's coins go in the prize chest up to its limit, and a game's winner gets a key that takes them`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("wren").use { client ->
                client.ready()
                client.buyHouse()
                val wren = server.world.playerNamed("wren")!!
                val at = client.goIn(House.HOME)
                val chest = ZoneLoc(OAK_PRIZE_CHEST, LocShape.CENTREPIECE_STRAIGHT, 0, at.x + 1, at.z, House.GROUND)
                server.onTick {
                    wren.house!!.room(House.STARTER_X, House.STARTER_Z)!!.built[-1] = OAK_PRIZE_CHEST
                    server.world.locs.add(chest)
                }
                client.await("the chest") { if (client.shown(OAK_PRIZE_CHEST, at.x + 1, at.z)) Unit else null }
                client.command("item ${EstateAgent.COINS} 25000")
                client.await("the coins") { if (client.count(EstateAgent.COINS) >= 25_000) Unit else null }
                val before = client.count(EstateAgent.COINS)

                // Coins used on it go in up to the oak chest's 20,000, and are kept with the house.
                client.locTarget(OAK_PRIZE_CHEST, at.x + 1, at.z, InventoryTab.INTERFACE, InventoryTab.ITEMS, client.slotOf(EstateAgent.COINS), EstateAgent.COINS)
                client.await("deposited") { client.messages().firstOrNull { it.text == "[construction_prize_chest.deposited coins=20000 total=20000]" } }
                client.await("the coins gone") { if (client.count(EstateAgent.COINS) == before - 20_000) Unit else null }
                assertEquals(20_000, server.onTick { osrsps.game.skill.construction.HouseSaves.fromJson(osrsps.game.skill.construction.HouseSaves.toJson(wren.house!!)).prizeCoins })
                client.locTarget(OAK_PRIZE_CHEST, at.x + 1, at.z, InventoryTab.INTERFACE, InventoryTab.ITEMS, client.slotOf(EstateAgent.COINS), EstateAgent.COINS)
                client.await("full") { client.messages().firstOrNull { it.text == "[construction_prize_chest.full limit=20000]" } }

                // A game won in the house gives its winner a key, one at a time.
                server.onTick { server.world.prizeChest.won(wren, at.x, at.z) }
                client.await("the key") { if (client.count(PrizeChest.KEY) == 1) Unit else null }
                server.onTick { server.world.prizeChest.won(wren, at.x, at.z) }
                assertEquals(1, client.count(PrizeChest.KEY))

                // Open with the key: the key goes, every coin comes out, and the chest shows open.
                client.locOp(OAK_PRIZE_CHEST, at.x + 1, at.z, PrizeChest.OPEN)
                client.await("the prize") { client.messages().firstOrNull { it.text == "[construction_prize_chest.prize coins=20000]" } }
                client.await("the key used and the coins back") { if (client.count(PrizeChest.KEY) == 0 && client.count(EstateAgent.COINS) == before) Unit else null }
                client.await("open") { if (client.shown(OAK_PRIZE_CHEST - 1, at.x + 1, at.z)) Unit else null }
                client.await("closed again") { if (client.shown(OAK_PRIZE_CHEST, at.x + 1, at.z)) Unit else null }

                // An empty chest gives no key; the owner's Open without one takes the coins back.
                server.onTick { server.world.prizeChest.won(wren, at.x, at.z) }
                client.command("item ${EstateAgent.COINS} 1")
                client.await("one more coin") { if (client.count(EstateAgent.COINS) == before + 1) Unit else null }
                assertEquals(0, client.count(PrizeChest.KEY))
                client.locTarget(OAK_PRIZE_CHEST, at.x + 1, at.z, InventoryTab.INTERFACE, InventoryTab.ITEMS, client.slotOf(EstateAgent.COINS), EstateAgent.COINS)
                client.await("all in") { client.messages().firstOrNull { it.text == "[construction_prize_chest.deposited coins=20000 total=20000]" && client.count(EstateAgent.COINS) == before - 19_999 } }
                client.locOp(OAK_PRIZE_CHEST, at.x + 1, at.z, PrizeChest.OPEN)
                client.await("withdrawn") { client.messages().firstOrNull { it.text == "[construction_prize_chest.withdrawn coins=20000]" } }
                // The message can reach the client a packet before the backpack does (flaky on CI, #1104).
                client.await("the coins back") { if (client.count(EstateAgent.COINS) == before + 1) Unit else null }

                // The coins are this chest's: kept with its room, which can't go while they're in it, and saved with it
                // (Codex review on #1090).
                client.await("shut after the withdrawal") { if (server.onTick { server.world.locs.exists(chest) }) Unit else null }
                client.locTarget(OAK_PRIZE_CHEST, at.x + 1, at.z, InventoryTab.INTERFACE, InventoryTab.ITEMS, client.slotOf(EstateAgent.COINS), EstateAgent.COINS)
                client.await("in again") { if (server.onTick { wren.house!!.prizeCoins } == 20_000) Unit else null }
                val room = server.onTick { wren.house!!.room(House.STARTER_X, House.STARTER_Z)!! }
                assertTrue(server.onTick { server.world.prizeChest.holdsRoom(wren, room) })
                assertEquals(osrsps.game.skill.construction.Houses.Cell(House.STARTER_X, House.STARTER_Z, House.GROUND), server.onTick { osrsps.game.skill.construction.HouseSaves.fromJson(osrsps.game.skill.construction.HouseSaves.toJson(wren.house!!)).prizeRoom })

                // A winner with a full pack: the key goes down at their feet, theirs alone (Codex review on #1090).
                server.onTick { repeat(28) { wren.inventory.add(server.world.objTypes[OAK_PLANK]!!, 1) } }
                client.await("a full pack") { if (server.onTick { wren.inventory.contents().size } == 28) Unit else null }
                server.onTick { server.world.prizeChest.won(wren, at.x, at.z) }
                client.await("the key on the ground") { client.messages().firstOrNull { it.text == "[construction_prize_chest.key]" } }
                assertTrue(server.onTick { server.world.zones.objsAt(wren.x, wren.z, wren.level).any { it.id == PrizeChest.KEY && it.owner == wren.saveKey } })

                // A guest's key opens the chest only when this house gave it, and one kept in the bank counts as held
                // (exploit review R71C-1).
                server.login("rook").use { other ->
                    other.ready()
                    val rook = server.world.playerNamed("rook")!!
                    server.onTick {
                        server.world.teleport(rook, at.x, at.z, House.GROUND)
                        rook.inventory.add(server.world.objTypes[PrizeChest.KEY]!!, 1)
                    }
                    other.await("in the house with a key from elsewhere") { other.position?.takeIf { it == Coord(at.x, at.z, House.GROUND) && other.count(PrizeChest.KEY) == 1 } }
                    other.locOp(OAK_PRIZE_CHEST, at.x + 1, at.z, PrizeChest.OPEN)
                    other.await("refused") { other.messages().firstOrNull { it.text == "[construction_prize_chest.need_key]" } }
                    assertEquals(20_000, server.onTick { wren.house!!.prizeCoins })
                    // That key held, a game won here gives no other; this house's own key opens the chest.
                    server.onTick { server.world.prizeChest.won(rook, at.x, at.z) }
                    assertEquals(1, server.onTick { rook.inventory.count(PrizeChest.KEY) })
                    server.onTick {
                        rook.inventory.remove(rook.inventory.contents().first { it.second.id == PrizeChest.KEY }.first, 1)
                        rook.bank.add(server.world.objTypes[PrizeChest.KEY]!!, 1)
                        server.world.prizeChest.won(rook, at.x, at.z)
                    }
                    assertEquals(0, server.onTick { rook.inventory.count(PrizeChest.KEY) }, "one in the bank counts")
                    server.onTick {
                        rook.bank.clear()
                        server.world.prizeChest.won(rook, at.x, at.z)
                    }
                    other.await("this house's key") { if (other.count(PrizeChest.KEY) == 1) Unit else null }
                    other.locOp(OAK_PRIZE_CHEST, at.x + 1, at.z, PrizeChest.OPEN)
                    other.await("the prize") { other.messages().firstOrNull { it.text == "[construction_prize_chest.prize coins=20000]" } }

                    // Coins whose room was lost from the save still make a game offer prizes, and any chest pays them
                    // (Codex review on #1126).
                    client.await("the chest shut") { if (server.onTick { server.world.locs.exists(chest) }) Unit else null }
                    server.onTick {
                        wren.house!!.prizeCoins = 5_000
                        wren.house!!.prizeRoom = null
                        server.world.prizeChest.won(rook, at.x, at.z)
                    }
                    assertEquals(1, server.onTick { rook.inventory.count(PrizeChest.KEY) })
                    other.locOp(OAK_PRIZE_CHEST, at.x + 1, at.z, PrizeChest.OPEN)
                    other.await("the recovered prize") { other.messages().firstOrNull { it.text == "[construction_prize_chest.prize coins=5000]" } }
                }
            }
        }
    }

    @Test
    fun `a chapel's altar, statue and windows are built as Saradomin's, turn to Zamorak's with his symbol, and back when it goes`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("vic").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("vic")!!
                player.house!!.rooms += HouseRoom(RoomType.CHAPEL, House.STARTER_X + 1, House.STARTER_Z + 1)
                client.command("setlevel construction 49")
                for (obj in listOf(HAMMER, SAW)) client.command("item $obj 1")
                client.command("item $OAK_PLANK 4")
                client.await("the planks") { if (client.count(OAK_PLANK) == 4) Unit else null }
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + ((House.STARTER_X + 1) shl 3)
                val rz = instance.baseZ + ((House.STARTER_Z + 1) shl 3)
                fun build(space: Int, x: Int, z: Int) {
                    client.locOp(space, x, z, House.BUILD)
                    client.await("the creation menu on $space") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                    client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                }
                val room = player.house!!.rooms.single { it.type == RoomType.CHAPEL }

                // With no icon the chapel is Saradomin's: the altar and the statue are built as his.
                build(ALTAR_SPACE, rx + 3, rz + 3)
                client.await("Saradomin's altar") { if (client.shown(OAK_ALTAR, rx + 3, rz + 3)) Unit else null }
                build(STATUE_SPACE, rx + 5, rz + 3)
                client.await("Saradomin's statue") { if (client.shown(SMALL_STATUE, rx + 5, rz + 3)) Unit else null }
                // One build fills both window spaces with Saradomin's decorative window.
                build(WINDOW_SPACE, rx + 2, rz + 7)
                client.await("Saradomin's windows") { if (client.shown(DECORATIVE_WINDOW, rx + 2, rz + 7) && client.shown(DECORATIVE_WINDOW, rx + 5, rz + 7)) Unit else null }

                // Zamorak's symbol turns all three to his: the altar the id after (poh_altar_zamorak_1), the statue Lucien's.
                build(ICON_SPACE, rx + 3, rz + 5)
                client.await("Zamorak's altar") { if (client.shown(OAK_ALTAR + 1, rx + 3, rz + 3)) Unit else null }
                client.await("Zamorak's statue") { if (client.shown(SMALL_STATUE + 6, rx + 5, rz + 3)) Unit else null }
                client.await("Zamorak's windows") { if (client.shown(ZAMORAK_WINDOW, rx + 2, rz + 7) && client.shown(ZAMORAK_WINDOW, rx + 5, rz + 7)) Unit else null }
                assertEquals(mapOf(ICON_SPACE to ZAMORAK_SYMBOL, ALTAR_SPACE to OAK_ALTAR + 1, STATUE_SPACE to SMALL_STATUE + 6, WINDOW_SPACE to ZAMORAK_WINDOW), room.built.toMap())
                // The save check knows the god's forms as the rows that built them.
                assertEquals(OAK_ALTAR_ROW, FurnitureBuilds.builtRow(room.built, ALTAR_SPACE, RoomType.CHAPEL))
                assertEquals(SMALL_STATUE_ROW, FurnitureBuilds.builtRow(room.built, STATUE_SPACE, RoomType.CHAPEL))
                assertEquals(DECORATIVE_WINDOW_ROW, FurnitureBuilds.builtRow(room.built, WINDOW_SPACE, RoomType.CHAPEL))

                // Removing the symbol turns the altar and the statue back to Saradomin's.
                client.locOp(ZAMORAK_SYMBOL, rx + 3, rz + 5, Furniture.REMOVE)
                client.menu("construction.remove_furniture_yes", "construction.remove_furniture_no")
                client.chooseOption(1)
                client.await("the icon space back") { if (client.shown(ICON_SPACE, rx + 3, rz + 5)) Unit else null }
                client.await("Saradomin's altar again") { if (client.shown(OAK_ALTAR, rx + 3, rz + 3)) Unit else null }
                client.await("Saradomin's statue again") { if (client.shown(SMALL_STATUE, rx + 5, rz + 3)) Unit else null }
                client.await("Saradomin's windows again") { if (client.shown(DECORATIVE_WINDOW, rx + 2, rz + 7) && client.shown(DECORATIVE_WINDOW, rx + 5, rz + 7)) Unit else null }
                assertEquals(mapOf(ALTAR_SPACE to OAK_ALTAR, STATUE_SPACE to SMALL_STATUE, WINDOW_SPACE to DECORATIVE_WINDOW), room.built.toMap())

                // Removing a window takes both down.
                client.locOp(DECORATIVE_WINDOW, rx + 5, rz + 7, Furniture.REMOVE)
                client.menu("construction.remove_furniture_yes", "construction.remove_furniture_no")
                client.chooseOption(1)
                client.await("the window spaces back") { if (client.shown(WINDOW_SPACE, rx + 2, rz + 7) && client.shown(WINDOW_SPACE, rx + 5, rz + 7)) Unit else null }
                assertEquals(mapOf(ALTAR_SPACE to OAK_ALTAR, STATUE_SPACE to SMALL_STATUE), room.built.toMap())
            }
        }
    }

    @Test
    fun `incense burners are lit with a tinderbox and marrentill, and bones offered on the altar give their XP times its multiplier, more with each lit`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("wes").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("wes")!!
                player.house!!.rooms += HouseRoom(RoomType.CHAPEL, House.STARTER_X + 1, House.STARTER_Z + 1).also { it.built[ALTAR_SPACE] = OAK_ALTAR; it.built[LAMP_SPACE] = OAK_BURNER }
                client.command("item $TINDERBOX 1")
                client.command("item $MARRENTILL 1")
                client.command("item $BONES 3")
                client.await("the items") { if (client.count(BONES) == 3 && client.count(MARRENTILL) == 1) Unit else null }
                val prayer = client.await("Prayer") { client.stat(Skill.PRAYER.id) }.xp
                val at = client.goIn(House.HOME)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + ((House.STARTER_X + 1) shl 3)
                val rz = instance.baseZ + ((House.STARTER_Z + 1) shl 3)
                client.await("the burners") { if (client.shown(OAK_BURNER, rx + 2, rz + 4) && client.shown(OAK_BURNER, rx + 4, rz + 4)) Unit else null }

                // One burner lit takes the marrentill; the second, with none left, is refused.
                client.locOp(OAK_BURNER, rx + 2, rz + 4, ChapelRoom.LIGHT)
                client.await("lit") { if (client.shown(OAK_BURNER + 1, rx + 2, rz + 4)) Unit else null }
                client.await("the marrentill used") { if (client.count(MARRENTILL) == 0) Unit else null }
                client.locOp(OAK_BURNER, rx + 4, rz + 4, ChapelRoom.LIGHT)
                client.await("no marrentill") { client.messages().firstOrNull { it.text == "[construction_chapel.need_marrentill]" } }
                client.command("item $MARRENTILL 1")
                client.await("another") { if (client.count(MARRENTILL) == 1) Unit else null }
                client.locOp(OAK_BURNER, rx + 4, rz + 4, ChapelRoom.LIGHT)
                client.await("both lit") { if (client.shown(OAK_BURNER + 1, rx + 4, rz + 4)) Unit else null }

                // Bones on the oak altar with both lit: 4,5 XP times 200% each, all three offered one after another.
                val altar = ZoneLoc(OAK_ALTAR, LocShape.CENTREPIECE_STRAIGHT, 0, rx + 3, rz + 3, House.GROUND)
                assertEquals(2, server.onTick { server.world.chapel.litBurners(altar) })
                client.locTarget(OAK_ALTAR, rx + 3, rz + 3, InventoryTab.INTERFACE, InventoryTab.ITEMS, client.slotOf(BONES), BONES)
                client.await("very pleased") { client.messages().firstOrNull { it.text == "[construction_chapel.very_pleased]" } }
                client.await("every bone offered") { if (client.count(BONES) == 0) Unit else null }
                client.await("the XP") { client.stat(Skill.PRAYER.id)?.takeIf { it.xp == prayer + 27 } }

                // Pray recharges prayer points, as other altars do.
                client.locOp(OAK_ALTAR, rx + 3, rz + 3, ChapelRoom.PRAY)
                client.await("prayed") { client.messages().firstOrNull { it.text == "[altar.full]" } }

                // The multipliers and the burn, from the Wiki: gilded 250% and 50 more a burner; 200 + level + roll ticks.
                assertEquals(350, Chapel.multiplier(13198, 2))
                assertEquals(100, Chapel.multiplier(OAK_ALTAR, 0))
                assertEquals(150, Chapel.multiplier(OAK_ALTAR + 1, 1))
                assertEquals(301, Chapel.burnTicks(60, 41))
            }
        }
    }

    @Test
    fun `a torch needs a tinderbox and 30 Firemaking to light, and no marrentill`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("tor").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("tor")!!
                player.house!!.rooms += HouseRoom(RoomType.CHAPEL, House.STARTER_X + 1, House.STARTER_Z + 1).also { it.built[LAMP_SPACE] = WOODEN_TORCHES }
                client.command("setlevel firemaking 29")
                client.await("level 29") { client.stat(Skill.FIREMAKING.id)?.takeIf { it.level == 29 } }
                val at = client.goIn(House.HOME)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + ((House.STARTER_X + 1) shl 3)
                val rz = instance.baseZ + ((House.STARTER_Z + 1) shl 3)
                client.await("the torches") { if (client.shown(WOODEN_TORCHES, rx + 2, rz + 4) && client.shown(WOODEN_TORCHES, rx + 4, rz + 4)) Unit else null }

                // No tinderbox: refused.
                client.locOp(WOODEN_TORCHES, rx + 2, rz + 4, ChapelRoom.LIGHT)
                client.await("no tinderbox") { client.messages().firstOrNull { it.text == "[construction_chapel.need_tinderbox]" } }
                // A tinderbox but 29 Firemaking: refused, and the torch stays unlit.
                client.command("item $TINDERBOX 1")
                client.await("the tinderbox") { if (client.count(TINDERBOX) == 1) Unit else null }
                client.locOp(WOODEN_TORCHES, rx + 2, rz + 4, ChapelRoom.LIGHT)
                client.await("too low") { client.messages().firstOrNull { it.text == "[construction_chapel.torch_level level=30]" } }
                assertTrue(client.shown(WOODEN_TORCHES, rx + 2, rz + 4))

                // At 30, with a tinderbox and no marrentill, it lights; the other torch stays as it was.
                client.command("setlevel firemaking 30")
                client.await("level 30") { client.stat(Skill.FIREMAKING.id)?.takeIf { it.level == 30 } }
                assertEquals(0, client.count(MARRENTILL))
                client.locOp(WOODEN_TORCHES, rx + 2, rz + 4, ChapelRoom.LIGHT)
                client.await("lit") { if (client.shown(WOODEN_TORCHES + 1, rx + 2, rz + 4)) Unit else null }
                client.await("the lit message") { client.messages().firstOrNull { it.text == "[construction_chapel.lit]" } }
                assertTrue(client.shown(WOODEN_TORCHES, rx + 4, rz + 4))
                assertEquals(1, client.count(TINDERBOX))
                // The save keeps the unlit torch.
                assertEquals(WOODEN_TORCHES, player.house!!.rooms.single { it.type == RoomType.CHAPEL }.built[LAMP_SPACE])
            }
        }
    }

    @Test
    fun `a bedroom's bed is built on its space, saved, and counts toward a servant's room`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("xan").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("xan")!!
                player.house!!.rooms += HouseRoom(RoomType.BEDROOM, House.STARTER_X + 1, House.STARTER_Z + 1)
                client.command("setlevel construction 30")
                for (obj in listOf(HAMMER, SAW)) client.command("item $obj 1")
                client.command("item $OAK_PLANK 1")
                client.await("the plank") { if (client.count(OAK_PLANK) == 1) Unit else null }
                val xp = client.await("level 30") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 30 } }.xp
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val bx = instance.baseX + ((House.STARTER_X + 1) shl 3) + 3
                val bz = instance.baseZ + ((House.STARTER_Z + 1) shl 3) + 3
                client.locOp(BED_SPACE, bx, bz, House.BUILD)
                client.await("the creation menu") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                client.await("the oak bed") { if (client.shown(OAK_BED, bx, bz)) Unit else null }
                client.await("its XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 210 } }
                val room = player.house!!.rooms.single { it.type == RoomType.BEDROOM }
                assertEquals(mapOf(BED_SPACE to OAK_BED), room.built.toMap())
                assertEquals(OAK_BED_ROW, FurnitureBuilds.builtRow(room.built, BED_SPACE, RoomType.BEDROOM))
                assertEquals(room.built, server.onTick { osrsps.game.skill.construction.HouseSaves.fromJson(osrsps.game.skill.construction.HouseSaves.toJson(player.house!!)) }.rooms.single { it.type == RoomType.BEDROOM }.built)
                assertTrue(OAK_BED in Bedroom.BEDS)
            }
        }
    }

    @Test
    fun `a bedroom's dresser opens only the makeover screen's hair pages, and a shoe box only its shoes page`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("yul").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("yul")!!
                player.house!!.rooms += HouseRoom(RoomType.BEDROOM, House.STARTER_X + 1, House.STARTER_Z + 1).also {
                    it.built[WARDROBE_SPACE] = Bedroom.WARDROBES.first()
                    it.built[DRESSER_SPACE] = Bedroom.DRESSERS.first()
                }
                val at = client.goIn(House.HOME)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + ((House.STARTER_X + 1) shl 3)
                val rz = instance.baseZ + ((House.STARTER_Z + 1) shl 3)
                client.await("the shoe box and stand") { if (client.shown(Bedroom.WARDROBES.first(), rx + 5, rz + 3) && client.shown(Bedroom.DRESSERS.first(), rx + 3, rz + 5)) Unit else null }
                fun page(op: Int, loc: Int, x: Int, z: Int, page: MakeoverPage) {
                    client.locOp(loc, x, z, op)
                    client.await("the ${page.name} page") { if (MakeoverScreen.INTERFACE in client.openInterfaces() && client.varp(MAKEOVER_TEMP) and 0x1F == page.type) Unit else null }
                }
                fun burger(page: Int) = client.ifButton(MakeoverScreen.INTERFACE, MakeoverScreen.BURGER_MENU_FRAME, 1, MakeoverScreen.menuChild(page))
                fun showing(page: MakeoverPage) = MakeoverScreen.INTERFACE in client.openInterfaces() && client.varp(MAKEOVER_TEMP) and 0x1F == page.type

                // The dresser: Haircut and Shave, and its menu reaches only those two pages, never body types.
                page(Bedroom.HAIRCUT, Bedroom.DRESSERS.first(), rx + 3, rz + 5, MakeoverPage.HAIR)
                burger(MakeoverPage.FACIAL_HAIR.type)
                client.await("facial hair from the menu") { if (showing(MakeoverPage.FACIAL_HAIR)) Unit else null }
                burger(MakeoverScreen.BODY_TYPES_TYPE)
                burger(MakeoverPage.TORSOS.type)
                client.awaitTicks(3)
                assertTrue(showing(MakeoverPage.FACIAL_HAIR), "the dresser offers no body types or torsos")
                page(Bedroom.SHAVE, Bedroom.DRESSERS.first(), rx + 3, rz + 5, MakeoverPage.FACIAL_HAIR)

                // The shoe box: its shoes page only; the menu won't reach sleeves or wristwear.
                page(Bedroom.CHANGE_CLOTHES, Bedroom.WARDROBES.first(), rx + 5, rz + 3, MakeoverPage.SHOES)
                burger(MakeoverPage.SLEEVES.type)
                burger(MakeoverPage.WRISTWEAR.type)
                client.awaitTicks(3)
                assertTrue(showing(MakeoverPage.SHOES), "the shoe box offers shoes only")

                // The tiers, from the pieces' pages: oak drawers add hands, the oak wardrobe sleeves, the gilded wardrobe torso and legs.
                assertEquals(setOf(MakeoverPage.SHOES, MakeoverPage.WRISTWEAR), Bedroom.WARDROBE_PAGES.getValue(13156))
                assertEquals(setOf(MakeoverPage.SHOES, MakeoverPage.WRISTWEAR, MakeoverPage.SLEEVES), Bedroom.WARDROBE_PAGES.getValue(13157))
                assertEquals(MakeoverPage.entries.toSet() - MakeoverPage.HAIR - MakeoverPage.FACIAL_HAIR, Bedroom.WARDROBE_PAGES.getValue(13161))
            }
        }
    }

    @Test
    fun `Rick is hired at the guild once the house has two bedrooms with beds, stands in the second, and is fired there`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("yul").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("yul")!!
                client.command("setlevel construction 20")
                client.command("item ${Servants.COINS} 500")
                client.await("the fee") { if (client.count(Servants.COINS) == 500) Unit else null }
                fun talk() {
                    val npc = client.await("Rick") { client.npcs().firstOrNull { it.id == Servants.Servant.RICK.npc } }
                    client.npcOp(npc.index, Servants.TALK_TO)
                    client.chats("construction_servant.rick_greeting")
                    client.menu("construction_servant.what_can_you_do", "construction_servant.previous_jobs", "construction_servant.youre_hired")
                    client.chooseOption(3)
                }

                // One bedroom with a bed isn't enough.
                server.onTick { player.house!!.rooms += HouseRoom(RoomType.BEDROOM, House.STARTER_X + 1, House.STARTER_Z).also { it.built[BED_SPACE] = OAK_BED } }
                talk()
                client.awaitDialogue("the bedroom box") { it is DialogueView.Message && it.text == "[construction_servant.need_bedroom]" }
                client.continueDialogue()
                client.awaitClosed()

                // With a second, the fee goes and Rick is hired.
                server.onTick { player.house!!.rooms += HouseRoom(RoomType.BEDROOM, House.STARTER_X + 1, House.STARTER_Z + 1).also { it.built[BED_SPACE] = OAK_BED } }
                talk()
                client.chats("construction_servant.youre_hired", "construction_servant.rick_hired")
                client.awaitClosed()
                assertEquals(0, client.count(Servants.COINS))
                assertEquals(Servants.Servant.RICK, player.house!!.servant)
                assertEquals("rick", osrsps.game.skill.construction.HouseSaves.toJson(player.house!!)["servant"].toString().trim('"'))

                // A second hire is refused.
                talk()
                client.awaitDialogue("the already box") { it is DialogueView.Message && it.text == "[construction_servant.already]" }
                client.continueDialogue()
                client.awaitClosed()

                // In the house he stands in the second bedroom; Talk-to there fires him, and he goes.
                val at = client.goIn(House.HOME)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val baseX = instance.baseX + ((House.STARTER_X + 1) shl 3)
                val baseZ = instance.baseZ + ((House.STARTER_Z + 1) shl 3)
                fun rickHome() = client.npcs().firstOrNull { it.id == Servants.Servant.RICK.npc && it.coord.x in baseX..baseX + 7 && it.coord.z in baseZ..baseZ + 7 }
                client.await("Rick at home") { rickHome() }

                // Without the second bedroom's bed he goes; with it back he returns (Codex review on #1104).
                val house = assertNotNull(server.world.houses.houseAt(at.x, at.z))
                val second = player.house!!.room(House.STARTER_X + 1, House.STARTER_Z + 1)!!
                server.onTick { second.built.remove(BED_SPACE); server.world.servants.settle(house, player.house!!) }
                client.await("Rick gone without the bed") { if (client.npcs().none { it.id == Servants.Servant.RICK.npc }) Unit else null }
                server.onTick { second.built[BED_SPACE] = OAK_BED; server.world.servants.settle(house, player.house!!) }
                val servant = client.await("Rick back with the bed") { rickHome() }
                client.npcOp(servant.index, Servants.TALK_TO)
                client.chats("construction_servant.rick_talk")
                client.menu("construction_servant_serving.serve", "construction_servant_jobs.go_bank", "construction_servant.fire")
                client.chooseOption(3)
                client.menu("construction_servant.fire_yes", "construction_servant.fire_no")
                client.chooseOption(1)
                client.chats("construction_servant.youre_fired")
                // Fired as his answer shows, so walking off during it can't keep him (Codex review on #1104).
                client.awaitDialogue("his answer") { it is DialogueView.Chat && it.text == "[construction_servant.rick_fired]" }
                assertNull(player.house!!.servant)
                client.continueDialogue()
                client.awaitClosed()
                client.await("Rick gone") { if (client.npcs().none { it.id == Servants.Servant.RICK.npc && it.coord.x >= 6400 }) Unit else null }
            }
        }
    }

    @Test
    fun `Rick fetches planks from the bank after his trip, asks for his fee after eight trips, banks what he is given, and the money bag pays him`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("yul").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("yul")!!
                client.command("item ${Servants.COINS} 500")
                client.await("the coins") { if (client.count(Servants.COINS) == 500) Unit else null }
                // Hired already, on his seventh trip, with ten oak planks in the bank.
                server.onTick {
                    val house = player.house!!
                    house.rooms += HouseRoom(RoomType.BEDROOM, House.STARTER_X + 1, House.STARTER_Z).also { it.built[BED_SPACE] = OAK_BED }
                    house.rooms += HouseRoom(RoomType.BEDROOM, House.STARTER_X + 1, House.STARTER_Z + 1).also { it.built[BED_SPACE] = OAK_BED }
                    house.servant = Servants.Servant.RICK
                    house.servantUses = ServantJobs.USES - 1
                    player.bank[0] = osrsps.game.InvObj(OAK_PLANK, 10)
                }
                val at = client.goIn(House.HOME)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                fun rick() = client.await("Rick") { client.npcs().firstOrNull { it.id == Servants.Servant.RICK.npc && it.coord.x >= instance.baseX } }
                fun bankOaks() = server.onTick { player.bank.count(OAK_PLANK) }
                // The amount prompt answered once it is up, not after a guessed wait (Codex review on #1106).
                fun prompts() = client.clientScripts().count { it.id == osrsps.game.script.ScriptContext.MESLAYER_MODE7 }
                fun amount(before: Int, count: Int) {
                    client.await("the amount prompt") { if (prompts() > before) Unit else null }
                    client.resumeCount(count)
                }

                // Bring something from the bank: oak planks, as many as he carries (six of the ten).
                client.npcOp(rick().index, Servants.TALK_TO)
                client.chats("construction_servant.rick_talk")
                client.menu("construction_servant_serving.serve", "construction_servant_jobs.go_bank", "construction_servant.fire")
                client.chooseOption(2)
                client.menu("construction_servant_jobs.take_option", "construction_servant_jobs.bring_option")
                client.chooseOption(2)
                client.chats("construction_servant_jobs.ask_fetch", "construction_servant_jobs.rick_fetch_ask")
                client.menu(
                    "construction_servant_fetch.plank", "construction_servant_fetch.oak_plank", "construction_servant_fetch.teak_plank",
                    "construction_servant_fetch.mahogany_plank", "construction_servant_jobs.more",
                )
                val fetchPrompts = prompts()
                client.chooseOption(2)
                amount(fetchPrompts, 10)
                client.chats("construction_servant_jobs.rick_very_good")
                client.awaitClosed()
                assertEquals(4L, bankOaks())
                assertTrue(server.onTick { server.world.servantJobs.away(player) })
                // What he carries is saved with the house while he's away, so a restart can't lose it (Codex review on #1106).
                val away = server.onTick { osrsps.game.skill.construction.HouseSaves.fromJson(osrsps.game.skill.construction.HouseSaves.toJson(player.house!!)) }
                assertEquals(listOf(osrsps.game.InvObj(OAK_PLANK, 6)), away.servantHeld)
                // Building while he's away leaves him on his trip (Codex review on #1106).
                server.onTick { server.world.servants.settle(server.world.houses.houseAt(at.x, at.z)!!, player.house!!) }
                assertTrue(server.onTick { server.world.servantJobs.away(player) })

                // Back after his trip with the six; that is his eighth, so he asks for his fee, and it's put off.
                client.awaitDialogue("Rick back", timeoutMillis = 20_000) { it is DialogueView.Chat && it.text == "[construction_servant_jobs.rick_returned]" }
                // Counted as he comes back, so walking off from his line doesn't skip it (Codex review on #1106).
                assertEquals(ServantJobs.USES, player.house!!.servantUses)
                client.continueDialogue()
                client.await("the planks") { if (client.count(OAK_PLANK) == 6) Unit else null }
                client.chatWith("construction_servant_jobs.rick_request fee=500")
                client.menu("construction_servant_jobs.pay fee=500", "construction_servant_jobs.pay_later", "construction_servant_jobs.fired")
                client.chooseOption(2)
                client.chats("construction_servant_jobs.pay_later")
                client.awaitClosed()
                assertEquals(ServantJobs.USES, player.house!!.servantUses)

                // Talk-to now asks first; paid, the count starts again, and the last task is offered.
                client.npcOp(rick().index, Servants.TALK_TO)
                client.chatWith("construction_servant_jobs.rick_due fee=500")
                client.menu("construction_servant_jobs.pay fee=500", "construction_servant_jobs.pay_later", "construction_servant_jobs.fired")
                client.chooseOption(1)
                client.chatWith("construction_servant_jobs.pay fee=500")
                client.chats("construction_servant_jobs.rick_paid", "construction_servant.rick_talk")
                assertEquals(0, client.count(Servants.COINS))
                assertEquals(0, player.house!!.servantUses)
                client.menu("construction_servant_jobs.task_fetch count=10 item=Oak plank", "construction_servant_jobs.something_else")
                client.chooseOption(2)
                client.menu("construction_servant_serving.serve", "construction_servant_jobs.go_bank", "construction_servant.fire")
                client.chooseOption(2)
                client.menu("construction_servant_jobs.take_option", "construction_servant_jobs.bring_option")
                client.chooseOption(1)
                client.chats("construction_servant_jobs.ask_take", "construction_servant_jobs.rick_take_reply")
                client.awaitClosed()

                // Three planks used on him go to the bank at once.
                client.npcTarget(rick().index, InventoryTab.INTERFACE, InventoryTab.ITEMS, client.slotOf(OAK_PLANK), OAK_PLANK)
                client.chats("construction_servant_jobs.rick_offer")
                client.menu("construction_servant_jobs.yes", "construction_servant_jobs.no")
                val bankPrompts = prompts()
                client.chooseOption(1)
                amount(bankPrompts, 3)
                client.chats("construction_servant_jobs.rick_very_good")
                client.awaitClosed()
                assertEquals(3, client.count(OAK_PLANK))
                assertEquals(7L, bankOaks())

                // On his eighth trip the money bag pays him itself.
                server.onTick {
                    player.house!!.servantUses = ServantJobs.USES - 1
                    player.house!!.moneyBag = 500
                }
                client.awaitDialogue("Rick back again", timeoutMillis = 20_000) { it is DialogueView.Chat && it.text == "[construction_servant_jobs.rick_deposited]" }
                client.continueDialogue()
                client.awaitClosed()
                assertEquals(0, player.house!!.servantUses)
                assertEquals(0, player.house!!.moneyBag)
                val saved = osrsps.game.skill.construction.HouseSaves.toJson(player.house!!)
                assertNull(saved["moneyBag"])
            }
        }
    }

    @Test
    fun `a servant un-notes notes up to what they carry, banks noted bones instead, and the Demon butler won't take bones`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("yul").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("yul")!!
                server.onTick {
                    val house = player.house!!
                    house.rooms += HouseRoom(RoomType.BEDROOM, House.STARTER_X + 1, House.STARTER_Z).also { it.built[BED_SPACE] = OAK_BED }
                    house.rooms += HouseRoom(RoomType.BEDROOM, House.STARTER_X + 1, House.STARTER_Z + 1).also { it.built[BED_SPACE] = OAK_BED }
                    house.servant = Servants.Servant.RICK
                }
                client.command("item $NOTED_BANANA 10")
                client.command("item $NOTED_BONES 2")
                client.command("item $BONES 1")
                client.await("the items") { if (client.count(NOTED_BANANA) == 10 && client.count(NOTED_BONES) == 2 && client.count(BONES) == 1) Unit else null }
                val at = client.goIn(House.HOME)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                fun servant(id: Int) = client.await("the servant") { client.npcs().firstOrNull { it.id == id && it.coord.x >= instance.baseX } }
                fun prompts() = client.clientScripts().count { it.id == osrsps.game.script.ScriptContext.MESLAYER_MODE7 }
                fun amount(before: Int, count: Int) {
                    client.await("the amount prompt") { if (prompts() > before) Unit else null }
                    client.resumeCount(count)
                }

                // Noted bananas used on Rick: un-noted, six of the ten (what he carries a trip).
                client.npcTarget(servant(Servants.Servant.RICK.npc).index, InventoryTab.INTERFACE, InventoryTab.ITEMS, client.slotOf(NOTED_BANANA), NOTED_BANANA)
                client.menu("construction_servant_jobs.unnote_option", "construction_servant_jobs.bank_option")
                var before = prompts()
                client.chooseOption(1)
                amount(before, 10)
                client.chats("construction_servant_jobs.rick_very_good")
                client.awaitClosed()
                assertEquals(4, client.count(NOTED_BANANA))
                client.awaitDialogue("Rick back", timeoutMillis = 20_000) { it is DialogueView.Chat && it.text == "[construction_servant_jobs.rick_returned]" }
                client.continueDialogue()
                client.await("six bananas") { if (client.count(TeleportObjs.BANANA) == 6) Unit else null }
                client.awaitClosed()

                // Noted bones aren't offered un-noting: they go to the bank.
                // Counted before the use: noted bones go straight to the amount prompt (Codex review on #1106).
                before = prompts()
                client.npcTarget(servant(Servants.Servant.RICK.npc).index, InventoryTab.INTERFACE, InventoryTab.ITEMS, client.slotOf(NOTED_BONES), NOTED_BONES)
                amount(before, 2)
                client.chats("construction_servant_jobs.rick_very_good")
                client.awaitClosed()
                assertEquals(0, client.count(NOTED_BONES))
                assertEquals(2L, server.onTick { player.bank.count(BONES) + player.bank.count(NOTED_BONES) })
                client.awaitDialogue("Rick back", timeoutMillis = 20_000) { it is DialogueView.Chat && it.text == "[construction_servant_jobs.rick_deposited]" }
                client.continueDialogue()
                client.awaitClosed()

                // The Demon butler won't touch bones.
                server.onTick {
                    player.house!!.servant = Servants.Servant.DEMON_BUTLER
                    server.world.servants.settle(server.world.houses.houseAt(at.x, at.z)!!, player.house!!)
                }
                client.npcTarget(servant(Servants.Servant.DEMON_BUTLER.npc).index, InventoryTab.INTERFACE, InventoryTab.ITEMS, client.slotOf(BONES), BONES)
                client.chats("construction_servant_jobs.demon_butler_bones")
                client.awaitClosed()
                assertEquals(1, client.count(BONES))
            }
        }
    }

    @Test
    fun `the servant's money bag takes coins in hundreds by its Use and by coins used on it, and gives them back`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("yul").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("yul")!!
                val at = client.goIn(House.HOME)
                val bag = ZoneLoc(ServantJobs.MONEY_BAG, LocShape.CENTREPIECE_STRAIGHT, 0, at.x + 1, at.z, House.GROUND)
                server.onTick {
                    player.house!!.room(House.STARTER_X, House.STARTER_Z)!!.built[-1] = bag.id
                    server.world.locs.add(bag)
                }
                client.await("the bag") { if (client.shown(bag.id, bag.x, bag.z)) Unit else null }
                client.command("item ${Servants.COINS} 1000")
                client.await("the coins") { if (client.count(Servants.COINS) == 1000) Unit else null }
                fun prompts() = client.clientScripts().count { it.id == osrsps.game.script.ScriptContext.MESLAYER_MODE7 }
                fun amount(before: Int, count: Int) {
                    client.await("the amount prompt") { if (prompts() > before) Unit else null }
                    client.resumeCount(count)
                }

                // Use, Deposit: 250 asked, 200 go in (hundreds only).
                client.locOp(bag.id, bag.x, bag.z, ServantJobs.USE)
                client.menu("construction_servant_jobs.bag_deposit", "construction_servant_jobs.bag_withdraw")
                var before = prompts()
                client.chooseOption(1)
                amount(before, 250)
                client.await("200 in") { if (client.count(Servants.COINS) == 800) Unit else null }
                assertEquals(200, player.house!!.moneyBag)

                // Coins used on it: 300 more.
                before = prompts()
                client.locTarget(bag.id, bag.x, bag.z, InventoryTab.INTERFACE, InventoryTab.ITEMS, client.slotOf(Servants.COINS), Servants.COINS)
                amount(before, 300)
                client.await("500 in") { if (client.count(Servants.COINS) == 500) Unit else null }
                assertEquals(500, player.house!!.moneyBag)
                assertEquals(500, osrsps.game.skill.construction.HouseSaves.toJson(player.house!!)["moneyBag"].toString().toInt())

                // Use, Withdraw: 100 back.
                client.locOp(bag.id, bag.x, bag.z, ServantJobs.USE)
                client.menu("construction_servant_jobs.bag_deposit", "construction_servant_jobs.bag_withdraw")
                before = prompts()
                client.chooseOption(2)
                amount(before, 100)
                client.await("100 back") { if (client.count(Servants.COINS) == 600) Unit else null }
                assertEquals(400, player.house!!.moneyBag)
            }
        }
    }

    @Test
    fun `the Cook takes logs used on her to the sawmill for its fee and comes back with the planks, and her Talk-to has Go to the sawmill`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("yul").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("yul")!!
                client.command("item ${Servants.COINS} 1250")
                client.command("item $OAK_LOGS 5")
                client.await("the logs") { if (client.count(OAK_LOGS) == 5 && client.count(Servants.COINS) == 1250) Unit else null }
                server.onTick {
                    val house = player.house!!
                    house.rooms += HouseRoom(RoomType.BEDROOM, House.STARTER_X + 1, House.STARTER_Z).also { it.built[BED_SPACE] = OAK_BED }
                    house.rooms += HouseRoom(RoomType.BEDROOM, House.STARTER_X + 1, House.STARTER_Z + 1).also { it.built[BED_SPACE] = OAK_BED }
                    house.servant = Servants.Servant.COOK
                }
                val at = client.goIn(House.HOME)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                fun cook() = client.await("the Cook") { client.npcs().firstOrNull { it.id == Servants.Servant.COOK.npc && it.coord.x >= instance.baseX } }

                // Five oak logs: 250 coins each at the sawmill.
                client.npcTarget(cook().index, InventoryTab.INTERFACE, InventoryTab.ITEMS, client.slotOf(OAK_LOGS), OAK_LOGS)
                client.chats("construction_servant_jobs.cook_bank_or_sawmill")
                client.menu("construction_servant_jobs.sawmill_option", "construction_servant_jobs.bank_option", "construction_servant.never_mind")
                val before = client.clientScripts().count { it.id == osrsps.game.script.ScriptContext.MESLAYER_MODE7 }
                client.chooseOption(1)
                client.await("the amount prompt") { if (client.clientScripts().count { it.id == osrsps.game.script.ScriptContext.MESLAYER_MODE7 } > before) Unit else null }
                client.resumeCount(5)
                client.chatWith("construction_servant_jobs.cook_sawmill_fee fee=1,250")
                client.menu("construction_servant_jobs.yes", "construction_servant_jobs.no")
                client.chooseOption(1)
                client.chats("construction_servant_jobs.cook_very_good")
                client.awaitClosed()
                assertEquals(0, client.count(OAK_LOGS))
                assertEquals(0, client.count(Servants.COINS))

                // Back after her 28 ticks with five oak planks.
                client.awaitDialogue("the Cook back", timeoutMillis = 10_000) { it is DialogueView.Chat && it.text == "[construction_servant_jobs.cook_returned]" }
                client.continueDialogue()
                client.await("the planks") { if (client.count(OAK_PLANK) == 5) Unit else null }
                client.awaitClosed()

                client.npcOp(cook().index, Servants.TALK_TO)
                client.chats("construction_servant.cook_talk")
                client.menu("construction_servant_jobs.task_sawmill count=5 item=Oak logs", "construction_servant_jobs.something_else")
                client.chooseOption(2)
                client.menu("construction_servant_serving.serve", "construction_servant_jobs.go_bank", "construction_servant_jobs.go_sawmill", "construction_servant.fire")
                client.chooseOption(3)
                client.chats("construction_servant_jobs.cook_sawmill_ask")
                client.awaitClosed()
            }
        }
    }

    @Test
    fun `Rick serves tea in the cup the kitchen's shelves hold, which boosts Construction and stays in the house, and dinner and drinks need a table and a barrel`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("yul").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("yul")!!
                client.command("setlevel construction 40")
                server.onTick {
                    val house = player.house!!
                    house.rooms += HouseRoom(RoomType.BEDROOM, House.STARTER_X + 1, House.STARTER_Z).also { it.built[BED_SPACE] = OAK_BED }
                    house.rooms += HouseRoom(RoomType.BEDROOM, House.STARTER_X + 1, House.STARTER_Z + 1).also { it.built[BED_SPACE] = OAK_BED }
                    house.servant = Servants.Servant.RICK
                }
                val at = client.goIn(House.HOME)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                fun rick() = client.await("Rick") { client.npcs().firstOrNull { it.id == Servants.Servant.RICK.npc && it.coord.x >= instance.baseX } }
                fun serve(option: Int) {
                    client.npcOp(rick().index, Servants.TALK_TO)
                    client.chats("construction_servant.rick_talk")
                    client.menu("construction_servant_serving.serve", "construction_servant_jobs.go_bank", "construction_servant.fire")
                    client.chooseOption(1)
                    client.menu("construction_servant_serving.tea", "construction_servant_serving.dinner", "construction_servant_serving.drinks")
                    client.chooseOption(option)
                }

                // No kitchen shelves, no tea; no table, no dinner; no barrel, no drinks.
                serve(1)
                client.chats("construction_servant_serving.rick_no_kitchen")
                client.awaitClosed()
                serve(2)
                client.chats("construction_servant_serving.rick_dinner", "construction_servant_serving.rick_no_table")
                client.awaitClosed()
                serve(3)
                client.chats("construction_servant_serving.serve_drinks", "construction_servant_serving.rick_no_barrel")
                client.awaitClosed()

                // Teak shelves 1 hold porcelain cups: milky porcelain tea.
                server.onTick { player.house!!.rooms += HouseRoom(RoomType.KITCHEN, House.STARTER_X - 1, House.STARTER_Z).also { it.built[SHELF_SPACE] = TEAK_SHELVES_1 } }
                serve(1)
                client.chats("construction_servant_serving.rick_tea_ready", "construction_servant_serving.rick_tea_served")
                client.menu("construction_servant_serving.yes_please", "construction_servant_serving.no_thanks", "construction_servant_serving.dont_want")
                client.chooseOption(1)
                client.chats("construction_servant_serving.yes_please")
                client.awaitClosed()
                client.await("the tea") { if (client.count(PORCELAIN_TEA + 1) == 1) Unit else null }
                assertEquals(0, player.house!!.servantUses)

                // Drinking it leaves the cup and boosts Construction by 2.
                client.ifButton(InventoryTab.INTERFACE, InventoryTab.ITEMS, 2, client.slotOf(PORCELAIN_TEA + 1), PORCELAIN_TEA + 1)
                client.await("the cup") { if (client.count(PORCELAIN_CUP) == 1) Unit else null }
                assertEquals(42, server.onTick { player.skills.currentLevel(osrsps.game.Skill.CONSTRUCTION) })

                // Another cup, plain, goes as he leaves the house.
                serve(1)
                client.chats("construction_servant_serving.rick_tea_ready", "construction_servant_serving.rick_tea_served")
                client.menu("construction_servant_serving.yes_please", "construction_servant_serving.no_thanks", "construction_servant_serving.dont_want")
                client.chooseOption(2)
                client.chats("construction_servant_serving.no_thanks")
                client.awaitClosed()
                client.await("the plain tea") { if (client.count(PORCELAIN_TEA) == 1) Unit else null }
                client.command("tele $AGENT_X $AGENT_Z 0")
                client.await("the tea gone") { if (client.count(PORCELAIN_TEA) == 0 && client.count(PORCELAIN_CUP) == 0) Unit else null }
            }
        }
    }

    @Test
    fun `a bell-pull brings Rick down from an upstairs bedroom to stand beside the ringer, and he stays while they talk`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("yul").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("yul")!!
                server.onTick {
                    val house = player.house!!
                    house.rooms += HouseRoom(RoomType.BEDROOM, House.STARTER_X + 1, House.STARTER_Z).also { it.built[BED_SPACE] = OAK_BED }
                    // The second bedroom, Rick's, is upstairs.
                    house.rooms += HouseRoom(RoomType.BEDROOM, House.STARTER_X + 1, House.STARTER_Z, floor = House.GROUND + 1).also { it.built[BED_SPACE] = OAK_BED }
                    house.servant = Servants.Servant.RICK
                }
                val at = client.goIn(House.HOME)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                // The house's Rick, not the guild's.
                fun rick() = server.onTick { server.world.npcs.all.first { it.type.id == Servants.Servant.RICK.npc && it.x >= instance.baseX } }
                assertEquals(House.GROUND + 1, rick().level)
                // The bell-pull beside the owner, built there as far as the house knows (Codex review on #1111).
                val pull = ZoneLoc(ServantServing.BELL_PULLS[0], LocShape.CENTREPIECE_STRAIGHT, 0, at.x + 1, at.z, House.GROUND)
                server.onTick {
                    player.house!!.room(House.STARTER_X, House.STARTER_Z)!!.built[-1] = pull.id
                    server.world.locs.add(pull)
                }
                client.await("the bell-pull") { if (client.shown(pull.id, pull.x, pull.z)) Unit else null }

                client.locOp(pull.id, pull.x, pull.z, ServantServing.RING)
                client.chats("construction_servant_serving.rick_rang")
                val npc = rick()
                assertEquals(House.GROUND, npc.level)
                assertTrue(maxOf(abs(npc.x - player.x), abs(npc.z - player.z)) == 1, "Rick at ${npc.x}, ${npc.z}, the owner at ${player.x}, ${player.z}")
                assertTrue(server.onTick { npc.engagedWith === player })
                client.menu("construction_servant_serving.serve", "construction_servant_jobs.go_bank", "construction_servant.fire")
                client.chooseOption(1)
                client.menu("construction_servant_serving.tea", "construction_servant_serving.dinner", "construction_servant_serving.drinks")
                client.chooseOption(2)
                client.chats("construction_servant_serving.rick_dinner", "construction_servant_serving.rick_no_table")
                client.awaitClosed()
                // Still beside the owner: he didn't wander back upstairs mid-talk.
                assertEquals(House.GROUND, rick().level)
            }
        }
    }

    @Test
    fun `a tree or plant needs a watering can but no hammer or saw, gives Farming XP too, and the only exit portal stays`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("jade").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("jade")!!
                client.command("setlevel construction 5")
                client.command("item $BAGGED_DEAD_TREE 1")
                client.command("item $BAGGED_PLANT_1 1")
                client.await("the bags") { if (client.count(BAGGED_DEAD_TREE) == 1 && client.count(BAGGED_PLANT_1) == 1) Unit else null }
                val xp = client.await("level 5") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 5 } }.xp
                val farming = client.await("Farming") { client.stat(Skill.FARMING.id) }.xp
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val gx = instance.baseX + (House.STARTER_X shl 3)
                val gz = instance.baseZ + (House.STARTER_Z shl 3)
                fun menu(space: Int, x: Int, z: Int) {
                    client.locOp(space, x, z, House.BUILD)
                    client.await("the creation menu on $space") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                    client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                }

                // A tree needs a watering can: refused, its bag kept.
                menu(TREE_SPACE, gx + 6, gz + 6)
                client.await("the tree refusal") { client.messages().firstOrNull { it.text == "[construction.furniture_watering_can]" } }
                assertEquals(1, client.count(BAGGED_DEAD_TREE))
                client.command("item $WATERING_CAN_8 1")
                client.await("the can") { if (client.count(WATERING_CAN_8) == 1) Unit else null }

                // No hammer or saw: with the can, a tree goes in all the same, for as much Farming XP as Construction.
                menu(TREE_SPACE, gx + 6, gz + 6)
                client.await("the tree") { if (client.shown(DEAD_TREE, gx + 6, gz + 6)) Unit else null }
                client.await("its XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 31 } }
                client.await("its Farming XP") { client.stat(Skill.FARMING.id)?.takeIf { it.xp == farming + 31 } }

                // A plant goes in with the same can, its water not used.
                menu(SMALL_PLANT_SPACE, gx + 1, gz + 6)
                client.await("the plant") { if (client.shown(PLANT, gx + 1, gz + 6)) Unit else null }
                assertEquals(1, client.count(WATERING_CAN_8))

                // The house's only exit portal can't be removed.
                val portal = assertNotNull(server.world.locs.at(gx + 3, gz + 3, House.GROUND).firstOrNull { it.id == House.EXIT_PORTAL })
                client.locOp(House.EXIT_PORTAL, portal.x, portal.z, Furniture.REMOVE)
                client.await("the portal refusal") { client.messages().firstOrNull { it.text == "[construction.remove_only_portal]" } }
                assertEquals(House.EXIT_PORTAL, player.house!!.rooms.first { it.type == RoomType.GARDEN }.built[House.CENTREPIECE_SPACE])
            }
        }
    }

    @Test
    fun `a formal garden takes a gazebo, a hedge's end form on its end space and a small sunflower, the plants with a watering can and Farming XP`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("jade").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("jade")!!
                val fx = House.STARTER_X + 1
                val fz = House.STARTER_Z
                server.onTick { player.house!!.rooms += HouseRoom(RoomType.FORMAL_GARDEN, fx, fz) }
                client.command("setlevel construction 66")
                for ((obj, count) in listOf(MAHOGANY_PLANK to 8, STEEL_BAR to 4, HAMMER to 1, SAW to 1, BAGGED_THORNY_HEDGE to 1, BAGGED_SUNFLOWER to 1, WATERING_CAN_8 to 1)) client.command("item $obj $count")
                client.await("the materials") { if (client.count(BAGGED_SUNFLOWER) == 1 && client.count(WATERING_CAN_8) == 1) Unit else null }
                val xp = client.await("level 66") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 66 } }.xp
                val farming = client.await("Farming") { client.stat(Skill.FARMING.id) }.xp
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + (fx shl 3)
                val rz = instance.baseZ + (fz shl 3)
                fun build(space: Int, x: Int, z: Int) {
                    client.locOp(space, x, z, House.BUILD)
                    client.await("the creation menu on $space") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                    client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                }

                build(FORMAL_CENTREPIECE, rx + 3, rz + 3)
                client.await("the gazebo") { if (client.shown(GAZEBO, rx + 3, rz + 3)) Unit else null }
                client.await("its XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 1_200 } }
                assertEquals(0, client.count(MAHOGANY_PLANK))

                // The hedge's end space takes its end form; Farming XP as much as Construction.
                build(HEDGE_END_SPACE, rx, rz + 2)
                client.await("the hedge") { if (client.shown(THORNY_HEDGE_END, rx, rz + 2)) Unit else null }
                client.await("the hedge's Farming XP") { client.stat(Skill.FARMING.id)?.takeIf { it.xp == farming + 70 } }

                // A small plant space takes the sunflower's small form.
                build(SMALL_FLOWER_SPACE, rx + 1, rz + 5)
                client.await("the sunflower") { if (client.shown(SMALL_SUNFLOWER, rx + 1, rz + 5)) Unit else null }
                client.await("all the XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 1_200 + 70 + 70 } }
                val room = player.house!!.rooms.first { it.type == RoomType.FORMAL_GARDEN }
                // One hedge goes all round, as a rug does: its middle and corner forms on their spaces too.
                assertEquals(
                    mapOf(FORMAL_CENTREPIECE to GAZEBO, HEDGE_END_SPACE to THORNY_HEDGE_END, HEDGE_END_SPACE + 1 to THORNY_HEDGE_END + 2, HEDGE_END_SPACE + 2 to THORNY_HEDGE_END + 1, SMALL_FLOWER_SPACE to SMALL_SUNFLOWER),
                    room.built.toMap(),
                )
                // The save takes them back.
                val back = osrsps.game.skill.construction.HouseSaves.fromJson(osrsps.game.skill.construction.HouseSaves.toJson(player.house!!))
                assertEquals(room.built.toMap(), back.rooms.first { it.type == RoomType.FORMAL_GARDEN }.built.toMap())
            }
        }
    }

    @Test
    fun `an achievement gallery's altars switch spellbooks, the occult altar upgrades any of them, and a jewellery box teleports free and again to its last place`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("gale").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("gale")!!
                val gx = House.STARTER_X + 1
                val gz = House.STARTER_Z
                server.onTick { player.house!!.rooms += HouseRoom(RoomType.ACHIEVEMENT_GALLERY, gx, gz) }
                client.command("setlevel construction 99")
                fun give(vararg items: Pair<Int, Int>) {
                    server.onTick { for ((obj, count) in items) player.inventory.add(server.world.objTypes[obj]!!, count) }
                    client.await("the materials") { if (items.all { (obj, count) -> client.count(obj) >= count }) Unit else null }
                }
                // The sceptre may have charges (the Ancient altar page).
                give(HAMMER to 1, SAW to 1, LIMESTONE_BRICK to 10, MAGIC_STONE to 1, ANCIENT_SIGNET to 1, PHARAOHS_SCEPTRE_CHARGED to 1)
                val xp = client.await("level 99") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 99 } }.xp
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + (gx shl 3)
                val rz = instance.baseZ + (gz shl 3)
                fun pick(loc: Int, x: Int, z: Int, op: Int) {
                    client.locOp(loc, x, z, op)
                    client.await("the creation menu on $loc") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                    client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                }
                fun book() = server.onTick { osrsps.game.combat.Spellbook.of(player) }

                // The ancient altar: Venerate to the Ancient Magicks, and back.
                pick(GALLERY_ALTAR_SPACE, rx + 3, rz + 5, House.BUILD)
                client.await("the ancient altar") { if (client.shown(ANCIENT_ALTAR, rx + 3, rz + 5)) Unit else null }
                client.await("its XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 1490 } }
                assertEquals(0L, server.onTick { player.inventory.count(PHARAOHS_SCEPTRE_CHARGED) })
                client.locOp(ANCIENT_ALTAR, rx + 3, rz + 5, AchievementGallery.VENERATE)
                client.await("the Ancient Magicks") { Unit.takeIf { book() == osrsps.game.combat.Spellbook.ANCIENT } }
                client.await("its message") { client.messages().firstOrNull { it.text == "[construction_achievement_gallery.to_ancient]" } }
                client.locOp(ANCIENT_ALTAR, rx + 3, rz + 5, AchievementGallery.VENERATE)
                client.await("the standard book") { Unit.takeIf { book() == osrsps.game.combat.Spellbook.STANDARD } }

                // Upgrade: the occult altar, from the lunar and dark altars' materials.
                give(LUNAR_SIGNET to 1, ASTRAL_RUNE to 10_000, ARCEUUS_SIGNET to 1, BLOOD_RUNE to 5_000, SOUL_RUNE to 5_000)
                pick(ANCIENT_ALTAR, rx + 3, rz + 5, Furniture.UPGRADE)
                client.await("the occult altar") { if (client.shown(AchievementGallery.OCCULT, rx + 3, rz + 5)) Unit else null }
                client.await("its XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 1490 + 3445 } }
                assertEquals(0L, server.onTick { player.inventory.count(ASTRAL_RUNE) + player.inventory.count(SOUL_RUNE) + player.inventory.count(LUNAR_SIGNET) })
                // Its options are the three other books: on the standard book, the second is Ancient; on Ancient, the
                // fourth is Arceuus; Venerate offers the three in a menu.
                client.locOp(AchievementGallery.OCCULT, rx + 3, rz + 5, 2)
                client.await("Ancient") { Unit.takeIf { book() == osrsps.game.combat.Spellbook.ANCIENT } }
                client.locOp(AchievementGallery.OCCULT, rx + 3, rz + 5, 4)
                client.await("Arceuus") { Unit.takeIf { book() == osrsps.game.combat.Spellbook.ARCEUUS } }
                client.locOp(AchievementGallery.OCCULT, rx + 3, rz + 5, AchievementGallery.VENERATE)
                client.menu("construction_achievement_gallery.standard", "construction_achievement_gallery.ancient", "construction_achievement_gallery.lunar")
                client.chooseOption(3)
                client.await("Lunar") { Unit.takeIf { book() == osrsps.game.combat.Spellbook.LUNAR } }

                // A basic jewellery box: the ring of dueling's Castle Wars, with no ring.
                give(BOLT_OF_CLOTH to 1, STEEL_BAR to 1, GAMES_8 to 3, DUELING_8 to 3)
                pick(GALLERY_BOX_SPACE, rx + 5, rz + 3, House.BUILD)
                client.await("the basic box") { if (client.shown(BASIC_BOX, rx + 5, rz + 3)) Unit else null }
                client.await("its XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 1490 + 3445 + 605 } }
                client.locOp(BASIC_BOX, rx + 5, rz + 3, AchievementGallery.TELEPORT_MENU)
                val jewellery = client.awaitDialogue("the jewellery") { it is DialogueView.Menu } as DialogueView.Menu
                assertEquals(listOf("Ring of dueling", "Games necklace"), jewellery.options)
                client.chooseOption(1)
                val places = client.awaitDialogue("the ring's places") { it is DialogueView.Menu && (it as DialogueView.Menu).options.first() == "Emir's Arena" } as DialogueView.Menu
                assertEquals(listOf("Emir's Arena", "Castle Wars", "Ferox Enclave", "Fortis Colosseum", "[jewellery_teleport.nowhere]"), places.options)
                client.chooseOption(2)
                client.await("Castle Wars") { Unit.takeIf { player.x == 2440 && player.z == 3090 } }
                assertEquals(2, server.onTick { player.vars.getVarbit(AchievementGallery.VARBIT_PREVIOUS) })

                // Home again, the box's third option goes there again.
                val home = client.goIn(House.HOME)
                val again = assertNotNull(server.world.instances.at(home.x, home.z))
                val bx = again.baseX + (gx shl 3) + 5
                val bz = again.baseZ + (gz shl 3) + 3
                client.await("the box at home") { if (client.shown(BASIC_BOX, bx, bz)) Unit else null }
                client.locOp(BASIC_BOX, bx, bz, AchievementGallery.PREVIOUS)
                client.await("Castle Wars again") { Unit.takeIf { player.x == 2440 && player.z == 3090 } }
            }
        }
    }

    @Test
    fun `a boss lair display stores its owner's jars, shows the one configured, gives a jar back, and keeps them when removed`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("kira").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("kira")!!
                val gx = House.STARTER_X + 1
                val gz = House.STARTER_Z
                server.onTick {
                    player.house!!.rooms += HouseRoom(RoomType.ACHIEVEMENT_GALLERY, gx, gz, built = hashMapOf(GALLERY_LAIR_SPACE to AchievementGallery.BLANK_DISPLAY))
                    // A second gallery with its own display, which shows the same lair (Codex review on #1130).
                    player.house!!.rooms += HouseRoom(RoomType.ACHIEVEMENT_GALLERY, gx - 2, gz, built = hashMapOf(GALLERY_LAIR_SPACE to AchievementGallery.BLANK_DISPLAY))
                    for (obj in listOf(JAR_OF_DIRT, JAR_OF_SAND, HAMMER)) player.inventory.add(server.world.objTypes[obj]!!, 1)
                }
                client.await("the jars") { if (client.count(JAR_OF_DIRT) == 1 && client.count(JAR_OF_SAND) == 1 && client.count(HAMMER) == 1) Unit else null }
                val at = client.goIn(House.HOME)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val dx = instance.baseX + (gx shl 3) + 2
                val dz = instance.baseZ + (gz shl 3) + 2
                client.await("the bare display") { if (client.shown(AchievementGallery.BLANK_DISPLAY, dx, dz)) Unit else null }
                fun use(obj: Int, on: Int) = client.locTarget(on, dx, dz, InventoryTab.INTERFACE, InventoryTab.ITEMS, client.slotOf(obj), obj)
                val state = server.onTick { player.house!! }

                // Configure with nothing stored, and something that isn't a jar: nothing goes in.
                client.locOp(AchievementGallery.BLANK_DISPLAY, dx, dz, AchievementGallery.CONFIGURE)
                client.await("no jars") { client.messages().firstOrNull { it.text == "[construction_achievement_gallery.lair_none]" } }
                use(HAMMER, AchievementGallery.BLANK_DISPLAY)
                client.await("not a jar") { client.messages().firstOrNull { it.text == "[construction_achievement_gallery.lair_not_jar]" } }
                assertEquals(1, client.count(HAMMER))

                // The jar of dirt goes in, and the bare display shows the Kraken's lair at once; the jar of sand goes in too.
                use(JAR_OF_DIRT, AchievementGallery.BLANK_DISPLAY)
                client.await("stored") { client.messages().firstOrNull { it.text == "[construction_achievement_gallery.lair_stored jar=Jar of Dirt]" } }
                client.await("the Kraken") { if (client.shown(KRAKEN_DISPLAY, dx, dz)) Unit else null }
                assertEquals(0, client.count(JAR_OF_DIRT))
                use(JAR_OF_SAND, KRAKEN_DISPLAY)
                client.await("stored too") { client.messages().firstOrNull { it.text == "[construction_achievement_gallery.lair_stored jar=Jar of Sand]" } }
                assertEquals(listOf(JAR_OF_DIRT, JAR_OF_SAND) to JAR_OF_DIRT, server.onTick { state.lairJars.toList() to state.lairShown })

                // Configure: the stored jars and the bare display; the sand shows the Kalphite Queen's lair.
                client.locOp(KRAKEN_DISPLAY, dx, dz, AchievementGallery.CONFIGURE)
                val menu = client.awaitDialogue("the lairs") { it is DialogueView.Menu } as DialogueView.Menu
                assertEquals(listOf("Jar of Dirt", "Jar of Sand", "[construction_achievement_gallery.lair_blank]"), menu.options)
                client.chooseOption(2)
                client.await("the Kalphite Queen") { if (client.shown(KQ_DISPLAY, dx, dz)) Unit else null }
                client.await("in the other gallery too") { if (client.shown(KQ_DISPLAY, dx - 16, dz)) Unit else null }

                // A guest can't work it.
                server.login("lars").use { guest ->
                    guest.ready()
                    val visitor = server.world.playerNamed("lars")!!
                    server.onTick { server.world.teleport(visitor, dx + 1, dz, House.GROUND) }
                    guest.await("in the house") { guest.position?.takeIf { it == Coord(dx + 1, dz, House.GROUND) } }
                    guest.locOp(KQ_DISPLAY, dx, dz, AchievementGallery.JARS)
                    guest.await("not theirs") { guest.messages().firstOrNull { it.text == "[construction_achievement_gallery.lair_owner_only]" } }
                }

                // Jars: the sand back out, the display bare again, the dirt still in it, and both kept with the house.
                client.locOp(KQ_DISPLAY, dx, dz, AchievementGallery.JARS)
                val jars = client.awaitDialogue("the jars") { it is DialogueView.Menu } as DialogueView.Menu
                assertEquals(listOf("Jar of Dirt", "Jar of Sand"), jars.options)
                client.chooseOption(2)
                client.await("the sand back") { if (client.count(JAR_OF_SAND) == 1) Unit else null }
                client.await("bare again") { if (client.shown(AchievementGallery.BLANK_DISPLAY, dx, dz)) Unit else null }
                client.await("both bare") { if (server.world.locs.at(dx - 16, dz, House.GROUND).any { it.id == AchievementGallery.BLANK_DISPLAY }) Unit else null }
                assertEquals(listOf(JAR_OF_DIRT) to 0, server.onTick { state.lairJars.toList() to state.lairShown })
                val saved = server.onTick { HouseSaves.fromJson(HouseSaves.toJson(state.also { it.lairShown = JAR_OF_DIRT })) }
                assertEquals(listOf(JAR_OF_DIRT) to JAR_OF_DIRT, saved.lairJars.toList() to saved.lairShown)
                assertEquals(listOf(JAR_OF_DIRT) to JAR_OF_DIRT, server.onTick { state.copy().let { it.lairJars.toList() to it.lairShown } })

                // In building mode the display shows its lair, and Remove on it takes the display away, the jar kept.
                val build = client.goIn(House.BUILD_MODE)
                val again = assertNotNull(server.world.instances.at(build.x, build.z))
                val bx = again.baseX + (gx shl 3) + 2
                val bz = again.baseZ + (gz shl 3) + 2
                client.await("the Kraken in building mode") { if (client.shown(KRAKEN_DISPLAY, bx, bz)) Unit else null }
                client.locOp(KRAKEN_DISPLAY, bx, bz, Furniture.REMOVE)
                client.menu("construction.remove_furniture_yes", "construction.remove_furniture_no")
                client.chooseOption(1)
                client.await("the space back") { if (client.shown(GALLERY_LAIR_SPACE, bx, bz)) Unit else null }
                assertEquals(listOf(JAR_OF_DIRT), server.onTick { player.house!!.lairJars.toList() })
            }
        }
    }

    @Test
    fun `a cape hanger shows its owner's cape, with its hood, trimmed after a second 99, gives it back on Take, and anyone admires it`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("cora").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("cora")!!
                val gx = House.STARTER_X + 1
                val gz = House.STARTER_Z
                server.onTick {
                    player.house!!.rooms += HouseRoom(RoomType.ACHIEVEMENT_GALLERY, gx, gz, built = hashMapOf(GALLERY_DISPLAY_SPACE to AchievementGallery.CAPE_HANGER))
                    for (obj in listOf(FIRE_CAPE, ATTACK_CAPE, JAR_OF_DIRT)) player.inventory.add(server.world.objTypes[obj]!!, 1)
                }
                client.await("the capes") { if (client.count(FIRE_CAPE) == 1 && client.count(ATTACK_CAPE) == 1) Unit else null }
                val at = client.goIn(House.HOME)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val hx = instance.baseX + (gx shl 3) + 5
                val hz = instance.baseZ + (gz shl 3) + 5
                client.await("the bare hanger") { if (client.shown(AchievementGallery.CAPE_HANGER, hx, hz)) Unit else null }
                fun use(obj: Int, on: Int) = client.locTarget(on, hx, hz, InventoryTab.INTERFACE, InventoryTab.ITEMS, client.slotOf(obj), obj)
                val state = server.onTick { player.house!! }

                // Not a cape; then the fire cape hangs, and the hanger takes no second one.
                use(JAR_OF_DIRT, AchievementGallery.CAPE_HANGER)
                client.await("not a cape") { client.messages().firstOrNull { it.text == "[construction_achievement_gallery.cape_not_cape]" } }
                use(FIRE_CAPE, AchievementGallery.CAPE_HANGER)
                client.await("hung") { client.messages().firstOrNull { it.text == "[construction_achievement_gallery.cape_hung cape=Fire cape]" } }
                client.await("the fire cape shown") { if (client.shown(MOUNTED_FIRE_CAPE, hx, hz)) Unit else null }
                assertEquals(0, client.count(FIRE_CAPE))
                use(ATTACK_CAPE, MOUNTED_FIRE_CAPE)
                client.await("one at a time") { client.messages().firstOrNull { it.text == "[construction_achievement_gallery.cape_already]" } }

                // A guest admires it, but can't take it.
                server.login("dex").use { guest ->
                    guest.ready()
                    val visitor = server.world.playerNamed("dex")!!
                    server.onTick { server.world.teleport(visitor, hx, hz - 1, House.GROUND) }
                    guest.await("in the house") { guest.position?.takeIf { it == Coord(hx, hz - 1, House.GROUND) } }
                    val from = guest.actorEvents().size
                    guest.locOp(MOUNTED_FIRE_CAPE, hx, hz, AchievementGallery.ADMIRE)
                    // The praying animation plays (Codex review on #1131).
                    guest.await("the praying animation") {
                        guest.actorEvents(from).firstOrNull { !it.npc && it.index == guest.index && it.kind == ActorEventKind.ANIMATION && it.id == AchievementGallery.PRAY_ANIM }
                    }
                    assertTrue(guest.messages().none { it.text == "[game.nothing_interesting]" }, "Admire works for a guest")
                    guest.locOp(MOUNTED_FIRE_CAPE, hx, hz, AchievementGallery.TAKE)
                    guest.await("not theirs") { guest.messages().firstOrNull { it.text == "[construction_achievement_gallery.cape_owner_only]" } }
                }

                // Take: the fire cape back, the hanger bare.
                client.locOp(MOUNTED_FIRE_CAPE, hx, hz, AchievementGallery.TAKE)
                client.await("the fire cape back") { if (client.count(FIRE_CAPE) == 1) Unit else null }
                client.await("bare again") { if (client.shown(AchievementGallery.CAPE_HANGER, hx, hz)) Unit else null }

                // A skillcape needs its hood; with it, both hang, untrimmed while the owner has one 99 at most.
                use(ATTACK_CAPE, AchievementGallery.CAPE_HANGER)
                client.await("the hood wanted") { client.messages().firstOrNull { it.text == "[construction_achievement_gallery.cape_need_hood hood=Attack hood]" } }
                assertEquals(1, client.count(ATTACK_CAPE))
                server.onTick { player.inventory.add(server.world.objTypes[ATTACK_CAPE + 2]!!, 1) }
                client.await("the hood") { if (client.count(ATTACK_CAPE + 2) == 1) Unit else null }
                use(ATTACK_CAPE, AchievementGallery.CAPE_HANGER)
                client.await("the attack cape shown") { if (client.shown(MOUNTED_ATTACK_CAPE, hx, hz)) Unit else null }
                assertEquals(0, client.count(ATTACK_CAPE) + client.count(ATTACK_CAPE + 2))
                assertEquals(listOf(ATTACK_CAPE, ATTACK_CAPE + 2), server.onTick { state.capeHanger.toList() })
                val saved = server.onTick { HouseSaves.fromJson(HouseSaves.toJson(state)) }
                assertEquals(listOf(ATTACK_CAPE, ATTACK_CAPE + 2), saved.capeHanger.toList())

                // Two 99s: the house shows it trimmed.
                client.command("setlevel attack 99")
                client.command("setlevel strength 99")
                client.await("two 99s") { Unit.takeIf { server.onTick { player.skills.baseLevel(Skill.STRENGTH) } == 99 } }
                val again = client.goIn(House.HOME)
                val second = assertNotNull(server.world.instances.at(again.x, again.z))
                val tx = second.baseX + (gx shl 3) + 5
                val tz = second.baseZ + (gz shl 3) + 5
                client.await("trimmed") { if (client.shown(MOUNTED_ATTACK_CAPE + 1, tx, tz)) Unit else null }
                client.locOp(MOUNTED_ATTACK_CAPE + 1, tx, tz, AchievementGallery.TAKE)
                client.await("cape and hood back") { if (client.count(ATTACK_CAPE) == 1 && client.count(ATTACK_CAPE + 2) == 1) Unit else null }
                assertTrue(server.onTick { state.capeHanger.isEmpty() })
            }
        }
    }

    @Test
    fun `a portal nexus room builds and upgrades its nexus, mounts one of each amulet, and the amulets teleport, configure and come back`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ines").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("ines")!!
                // East of the parlour, so its east doorway can try to remove it.
                val gx = House.STARTER_X + 1
                val gz = House.STARTER_Z + 1
                server.onTick {
                    player.house!!.rooms += HouseRoom(RoomType.PORTAL_NEXUS, gx, gz)
                    for ((obj, count) in listOf(HAMMER to 1, SAW to 1, MARBLE_BLOCK to 8, GOLD_LEAF to 4, MAHOGANY_PLANK to 2, LIZARDMAN_FANG to 10_000, XERIC_INERT to 2, CURATORS_MEDALLION to 1)) {
                        player.inventory.add(server.world.objTypes[obj]!!, count)
                    }
                }
                client.command("setlevel construction 92")
                val xp = client.await("level 92") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 92 } }.xp
                client.await("the materials") { if (client.count(CURATORS_MEDALLION) == 1 && client.count(MARBLE_BLOCK) == 8) Unit else null }
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + (gx shl 3)
                val rz = instance.baseZ + (gz shl 3)
                fun pick(loc: Int, x: Int, z: Int, op: Int, option: Int = 1) {
                    client.locOp(loc, x, z, op)
                    client.await("the creation menu on $loc") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                    client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, option)
                }

                // The marble nexus, then Upgrade to the gilded one.
                pick(NEXUS_SPACE, rx + 3, rz + 3, House.BUILD)
                client.await("the marble nexus") { if (client.shown(33408, rx + 3, rz + 3)) Unit else null }
                client.await("its XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 2000 } }
                pick(33408, rx + 3, rz + 3, Furniture.UPGRADE)
                client.await("the gilded nexus") { if (client.shown(33409, rx + 3, rz + 3)) Unit else null }
                client.await("its XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 2000 + 2600 } }

                // The talisman on one amulet space; a second talisman is refused on the other, which takes the pendant.
                pick(AMULET_SPACE_A, rx + 1, rz + 1, House.BUILD, 1)
                client.await("the talisman") { if (client.shown(PortalNexus.XERIC, rx + 1, rz + 1)) Unit else null }
                assertEquals(5_000L, server.onTick { player.inventory.count(LIZARDMAN_FANG) })
                pick(AMULET_SPACE_B, rx + 6, rz + 1, House.BUILD, 1)
                client.await("one of each") { client.messages().firstOrNull { it.text == "[construction_portal_nexus.amulet_one]" } }
                assertEquals(1L, server.onTick { player.inventory.count(XERIC_INERT) })
                pick(AMULET_SPACE_B, rx + 6, rz + 1, House.BUILD, 2)
                client.await("the pendant") { if (client.shown(PortalNexus.DIGSITE, rx + 6, rz + 1)) Unit else null }
                client.await("their XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 2000 + 2600 + 500 + 800 } }

                // Configuration: the talisman's first option goes to Xeric's Glade, and it shows so.
                client.locOp(PortalNexus.XERIC, rx + 1, rz + 1, PortalNexus.CONFIGURE)
                val places = client.awaitDialogue("the places") { it is DialogueView.Menu } as DialogueView.Menu
                assertEquals(listOf("Look out", "Glade", "Inferno", "Heart", "[jewellery_teleport.more]"), places.options)
                client.chooseOption(2)
                client.await("configured") { client.messages().firstOrNull { it.text == "[construction_portal_nexus.configured place=Glade]" } }
                client.await("the Glade talisman") { if (client.shown(33412, rx + 1, rz + 1)) Unit else null }
                assertEquals(2, server.onTick { player.house!!.xericLeft })

                // Xeric's Honour waits on an ancient tablet.
                client.locOp(33412, rx + 1, rz + 1, PortalNexus.TELEPORT_MENU)
                val all = client.awaitDialogue("the five places") { it is DialogueView.Menu && (it as DialogueView.Menu).options.size == 5 } as DialogueView.Menu
                assertEquals("Honour", all.options.last())
                client.chooseOption(5)
                client.await("locked") { client.messages().firstOrNull { it.text == "[construction_portal_nexus.honour_locked]" } }
                server.onTick { player.inventory.add(server.world.objTypes[PortalNexus.ANCIENT_TABLET]!!, 1) }
                client.await("the tablet") { if (client.count(PortalNexus.ANCIENT_TABLET) == 1) Unit else null }
                client.locTarget(33412, rx + 1, rz + 1, InventoryTab.INTERFACE, InventoryTab.ITEMS, client.slotOf(PortalNexus.ANCIENT_TABLET), PortalNexus.ANCIENT_TABLET)
                client.await("unlocked") { client.messages().firstOrNull { it.text == "[construction_portal_nexus.honour_unlocked]" } }
                assertTrue(server.onTick { player.house!!.xericHonour })
                assertEquals(0, client.count(PortalNexus.ANCIENT_TABLET))

                // Remove the pendant: a digsite pendant (1) back, the space bare.
                client.locOp(PortalNexus.DIGSITE, rx + 6, rz + 1, Furniture.REMOVE)
                client.menu("construction.remove_furniture_yes", "construction.remove_furniture_no")
                client.chooseOption(1)
                client.await("the space back") { if (client.shown(AMULET_SPACE_B, rx + 6, rz + 1)) Unit else null }
                client.await("the pendant back") { if (client.count(PortalNexus.DIGSITE_PENDANT_1) == 1) Unit else null }

                // Remove-room keeps the room while the talisman is mounted, so it can't go with it (exploit review R76A-3).
                client.locOp(House.DOOR_HOTSPOT_LEFT, instance.baseX + (House.STARTER_X shl 3) + 7, rz + 3, House.BUILD)
                client.await("the room kept") { client.messages().firstOrNull { it.text == "[construction_portal_nexus.room_amulet]" } }
                assertEquals(RoomType.PORTAL_NEXUS, server.onTick { player.house!!.room(gx, gz)?.type })

                // The talisman's first option: to Xeric's Glade, on a free tile within one of the Wiki's (R76A-2).
                client.locOp(33412, rx + 1, rz + 1, PortalNexus.FIRST)
                client.await("Xeric's Glade") { Unit.takeIf { kotlin.math.abs(player.x - 1752) <= 1 && kotlin.math.abs(player.z - 3566) <= 1 && player.level == 0 } }
            }
        }
    }

    @Test
    fun `a portal nexus takes teleports for their unboosted level and 1,000 times the runes, teleports anyone, and forgets them when removed`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("nell").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("nell")!!
                val gx = House.STARTER_X + 1
                val gz = House.STARTER_Z
                server.onTick { player.house!!.rooms += HouseRoom(RoomType.PORTAL_NEXUS, gx, gz, built = hashMapOf(NEXUS_SPACE to 33408)) }
                client.commandReply("setlevel magic 31") { true }
                val at = client.goIn(House.HOME)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val nx = instance.baseX + (gx shl 3) + 3
                val nz = instance.baseZ + (gz shl 3) + 3
                client.await("the marble nexus") { if (client.shown(33408, nx, nz)) Unit else null }
                fun configure(option: Int) {
                    client.locOp(33408, nx, nz, PortalNexus.NEXUS_CONFIGURE)
                    client.menu("construction_portal_nexus.config_add", "construction_portal_nexus.config_remove", "construction_portal_nexus.config_left")
                    client.chooseOption(option)
                }
                fun add(place: String) {
                    configure(1)
                    var picked = false
                    repeat(3) {
                        if (picked) return@repeat
                        val shown = client.awaitDialogue("a page of places") { it is DialogueView.Menu } as DialogueView.Menu
                        val i = shown.options.indexOf(place)
                        if (i >= 0) { picked = true; client.chooseOption(i + 1) } else client.chooseOption(shown.options.size)
                    }
                    assertTrue(picked, "$place is offered")
                }

                // Nothing added yet.
                client.locOp(33408, nx, nz, PortalNexus.NEXUS_TELEPORT)
                client.await("empty") { client.messages().firstOrNull { it.text == "[construction_portal_nexus.nexus_empty]" } }

                // Falador needs 37 Magic, unboosted; Lumbridge needs 1,000 times its runes.
                add("Falador Teleport")
                client.await("the level") { client.messages().firstOrNull { it.text == "[construction_portal_nexus.nexus_level level=37]" } }
                add("Lumbridge Teleport")
                client.await("the runes") { client.messages().firstOrNull { it.text == "[construction_portal_nexus.nexus_runes]" } }
                server.onTick {
                    player.inventory.add(server.world.objTypes[TeleportObjs.LAW]!!, 2_000)
                    player.inventory.add(server.world.objTypes[TeleportObjs.AIR]!!, 6_000)
                    player.inventory.add(server.world.objTypes[TeleportObjs.EARTH]!!, 1_000)
                    player.inventory.add(server.world.objTypes[TeleportObjs.FIRE]!!, 1_000)
                }
                client.await("the runes") { Unit.takeIf { client.count(TeleportObjs.FIRE) == 1_000 } }
                val xp = server.onTick { player.skills.xp(Skill.MAGIC) }
                add("Lumbridge Teleport")
                client.await("added") { client.messages().firstOrNull { it.text == "[construction_portal_nexus.nexus_added place=Lumbridge Teleport]" } }
                add("Varrock Teleport")
                client.await("Varrock added") { client.messages().firstOrNull { it.text == "[construction_portal_nexus.nexus_added place=Varrock Teleport]" } }
                client.await("the runes used") { if (client.count(TeleportObjs.LAW) + client.count(TeleportObjs.AIR) + client.count(TeleportObjs.EARTH) + client.count(TeleportObjs.FIRE) == 0) Unit else null }
                assertEquals(xp, server.onTick { player.skills.xp(Skill.MAGIC) }, "no XP for adding a teleport")
                assertEquals(listOf(TeleportObjs.LUMBRIDGE, TeleportObjs.VARROCK), server.onTick { player.house!!.nexusTeleports.toList() })

                // The Teleport option picked as Varrock; Lumbridge taken out after the question, Varrock kept.
                configure(3)
                client.awaitDialogue("the places") { it is DialogueView.Menu && (it as DialogueView.Menu).options == listOf("Lumbridge Teleport", "Varrock Teleport") }
                client.chooseOption(2)
                client.await("left set") { client.messages().firstOrNull { it.text == "[construction_portal_nexus.left_set place=Varrock Teleport]" } }
                configure(2)
                client.awaitDialogue("the places") { it is DialogueView.Menu && (it as DialogueView.Menu).options.size == 2 }
                client.chooseOption(1)
                client.menu("construction_portal_nexus.remove_yes", "construction_portal_nexus.remove_no")
                client.chooseOption(1)
                client.await("removed") { client.messages().firstOrNull { it.text == "[construction_portal_nexus.nexus_removed place=Lumbridge Teleport]" } }
                assertEquals(listOf(TeleportObjs.VARROCK) to TeleportObjs.VARROCK, server.onTick { player.house!!.nexusTeleports.toList() to player.house!!.nexusLeft })

                // A guest can't configure it, but its Teleport Menu takes them.
                server.onTick { player.house!!.nexusTeleports.add(0, TeleportObjs.LUMBRIDGE) }
                server.login("otto").use { guest ->
                    guest.ready()
                    val visitor = server.world.playerNamed("otto")!!
                    server.onTick { server.world.teleport(visitor, nx - 1, nz, House.GROUND) }
                    guest.await("in the house") { guest.position?.takeIf { it == Coord(nx - 1, nz, House.GROUND) } }
                    guest.locOp(33408, nx, nz, PortalNexus.NEXUS_CONFIGURE)
                    guest.await("not theirs") { guest.messages().firstOrNull { it.text == "[construction_portal_nexus.nexus_owner_only]" } }
                    guest.locOp(33408, nx, nz, PortalNexus.NEXUS_MENU)
                    guest.awaitDialogue("the places") { it is DialogueView.Menu && (it as DialogueView.Menu).options == listOf("Lumbridge Teleport", "Varrock Teleport") }
                    guest.chooseOption(1)
                    guest.await("Lumbridge") { Unit.takeIf { visitor.x in 3219..3223 && visitor.z in 3216..3220 } }
                }

                // Removed in building mode, the nexus forgets its teleports.
                val build = client.goIn(House.BUILD_MODE)
                val again = assertNotNull(server.world.instances.at(build.x, build.z))
                val bx = again.baseX + (gx shl 3) + 3
                val bz = again.baseZ + (gz shl 3) + 3
                client.await("the nexus in building mode") { if (client.shown(33408, bx, bz)) Unit else null }
                client.locOp(33408, bx, bz, Furniture.REMOVE)
                client.menu("construction.remove_furniture_yes", "construction.remove_furniture_no")
                client.chooseOption(1)
                client.await("the space back") { if (client.shown(NEXUS_SPACE, bx, bz)) Unit else null }
                assertEquals(emptyList<Int>() to 0, server.onTick { player.house!!.nexusTeleports.toList() to player.house!!.nexusLeft })
            }
        }
    }

    @Test
    fun `a league hall's pedestal space builds its own pedestal, its trophy case builds, and a pedestal is removed`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("lars").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("lars")!!
                val gx = House.STARTER_X + 1
                val gz = House.STARTER_Z
                server.onTick {
                    // Its west door meets the garden's east one.
                    player.house!!.rooms += HouseRoom(RoomType.LEAGUE_HALL, gx, gz)
                    for ((obj, count) in listOf(HAMMER to 1, SAW to 1, LIMESTONE_BRICK to 4, ROPE to 1, RED_DYE to 1, OAK_PLANK to 6)) player.inventory.add(server.world.objTypes[obj]!!, count)
                }
                client.command("setlevel construction 36")
                val xp = client.await("level 36") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 36 } }.xp
                client.await("the materials") { if (client.count(OAK_PLANK) == 6 && client.count(RED_DYE) == 1) Unit else null }
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + (gx shl 3)
                val rz = instance.baseZ + (gz shl 3)
                fun pick(loc: Int, x: Int, z: Int) {
                    client.locOp(loc, x, z, House.BUILD)
                    client.await("the creation menu on $loc") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                    client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                }

                // The second pedestal space's own trophy pedestal (poh_leaguehall_pedestal_2_simple).
                pick(LEAGUE_PEDESTAL_SPACE, rx + 3, rz + 6)
                client.await("the second pedestal") { if (client.shown(41065, rx + 3, rz + 6)) Unit else null }
                client.await("its XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 86 } }
                pick(TROPHY_CASE_SPACE, rx + 6, rz)
                client.await("the oak trophy case") { if (client.shown(41155, rx + 6, rz)) Unit else null }
                client.await("its XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 86 + 360 } }
                assertEquals(41065, server.onTick { player.house!!.room(gx, gz)!!.built[LEAGUE_PEDESTAL_SPACE] })
                val saved = server.onTick { HouseSaves.fromJson(HouseSaves.toJson(player.house!!)) }
                assertEquals(41065, saved.room(gx, gz)!!.built[LEAGUE_PEDESTAL_SPACE])

                client.locOp(41065, rx + 3, rz + 6, Furniture.REMOVE)
                client.menu("construction.remove_furniture_yes", "construction.remove_furniture_no")
                client.chooseOption(1)
                client.await("the space back") { if (client.shown(LEAGUE_PEDESTAL_SPACE, rx + 3, rz + 6)) Unit else null }
            }
        }
    }

    @Test
    fun `a superior garden's pool is built, upgraded and drunk from, and its theme lays its ground over the theme spaces`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("lena").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("lena")!!
                val gx = House.STARTER_X + 1
                val gz = House.STARTER_Z
                server.onTick { player.house!!.rooms += HouseRoom(RoomType.SUPERIOR_GARDEN, gx, gz) }
                client.command("setlevel construction 70")
                for ((obj, count) in listOf(OAK_PLANK to 2, TEAK_PLANK to 2, MAHOGANY_PLANK to 2, HAMMER to 1, SAW to 1, WATERING_CAN_8 to 1)) client.command("item $obj $count")
                client.await("the materials") { if (client.count(MAHOGANY_PLANK) == 2 && client.count(WATERING_CAN_8) == 1) Unit else null }
                val xp = client.await("level 70") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 70 } }.xp
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + (gx shl 3)
                val rz = instance.baseZ + (gz shl 3)
                fun pick(loc: Int, x: Int, z: Int, op: Int) {
                    client.locOp(loc, x, z, op)
                    client.await("the creation menu on $loc") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                    client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                }

                pick(POOL_SPACE, rx + 6, rz, House.BUILD)
                client.await("the restoration pool") { if (client.shown(RESTORATION_POOL, rx + 6, rz)) Unit else null }
                // Upgrade offers the revitalisation pool, which takes its place.
                pick(RESTORATION_POOL, rx + 6, rz, Furniture.UPGRADE)
                client.await("the revitalisation pool") { if (client.shown(RESTORATION_POOL + 1, rx + 6, rz)) Unit else null }
                client.await("both pools' XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 706 + 850 } }

                // Drink fills special attack and run energy.
                server.onTick {
                    server.world.specialAttacks.setEnergy(player, 0)
                    player.runEnergy = 0
                }
                client.locOp(RESTORATION_POOL + 1, rx + 6, rz, SuperiorGarden.DRINK)
                client.await("the drink") { if (server.world.specialAttacks.energy(player) == 1000 && player.runEnergy == osrsps.game.Movement.MAX_ENERGY) Unit else null }

                // The Zen theme: its tree on the feature space, its sand and grass over the rest.
                val farming = client.await("Farming") { client.stat(Skill.FARMING.id) }.xp
                pick(THEME_FEATURE_SPACE, rx + 6, rz + 6, House.BUILD)
                client.await("the Zen theme") { if (client.shown(ZEN_THEME, rx + 6, rz + 6)) Unit else null }
                client.await("the theme's XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 706 + 850 + 474 } }
                // As much Farming XP (the Zen theme's page).
                client.await("the theme's Farming XP") { client.stat(Skill.FARMING.id)?.takeIf { it.xp == farming + 474 } }
                val room = player.house!!.rooms.first { it.type == RoomType.SUPERIOR_GARDEN }
                // Every theme space takes its shape's piece: outer corner, inner corner, edge, the three paths, the path's corner.
                assertEquals(
                    mapOf(
                        POOL_SPACE to RESTORATION_POOL + 1, THEME_FEATURE_SPACE to ZEN_THEME, THEME_OUTER_SPACE to ZEN_THEME - 1, THEME_OUTER_SPACE + 1 to ZEN_THEME - 2,
                        THEME_EDGE_SPACE to ZEN_THEME - 3, THEME_EDGE_SPACE + 1 to ZEN_THEME - 5, THEME_EDGE_SPACE + 2 to ZEN_THEME - 5, THEME_EDGE_SPACE + 3 to ZEN_THEME - 5,
                        THEME_PATH_CORNER_SPACE to ZEN_THEME - 4,
                    ),
                    room.built.toMap(),
                )
                assertNotNull(server.world.locs.find(ZEN_THEME - 3, rx, rz + 2, at.level), "the grass on the edge space")
                assertNotNull(server.world.locs.find(ZEN_THEME - 4, rx + 1, rz + 1, at.level), "the sand on the path's corner")
                val back = osrsps.game.skill.construction.HouseSaves.fromJson(osrsps.game.skill.construction.HouseSaves.toJson(player.house!!))
                assertEquals(room.built.toMap(), back.rooms.first { it.type == RoomType.SUPERIOR_GARDEN }.built.toMap())
            }
        }
    }

    @Test
    fun `a superior garden's obelisk, spirit tree and fairy ring travel, and its pools refuse after PvP combat on either side and reset the prayer drain`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("mira").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("mira")!!
                val gx = House.STARTER_X + 1
                val gz = House.STARTER_Z
                server.onTick { player.house!!.rooms += HouseRoom(RoomType.SUPERIOR_GARDEN, gx, gz) }
                val at = client.goIn(House.HOME)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + (gx shl 3)
                val rz = instance.baseZ + (gz shl 3)
                // The garden's pieces, built there as far as the house knows (Codex review on #1113).
                val pool = ZoneLoc(RESTORATION_POOL + 2, LocShape.CENTREPIECE_STRAIGHT, 0, rx + 6, rz, at.level)
                val obelisk = ZoneLoc(SuperiorGarden.OBELISK, LocShape.CENTREPIECE_STRAIGHT, 0, rx + 1, rz + 1, at.level)
                val tree = ZoneLoc(osrsps.game.content.SpiritTrees.HOUSE_TREE, LocShape.CENTREPIECE_STRAIGHT, 0, rx + 3, rz + 5, at.level)
                val ring = ZoneLoc(osrsps.game.content.FairyRings.HOUSE_RING, LocShape.CENTREPIECE_STRAIGHT, 0, rx + 3, rz + 2, at.level)
                server.onTick {
                    val room = player.house!!.room(gx, gz)!!
                    for ((i, loc) in listOf(pool, obelisk, tree, ring).withIndex()) {
                        room.built[-1 - i] = loc.id
                        server.world.locs.add(loc)
                    }
                }
                client.await("the pieces") { if (listOf(pool, obelisk, tree, ring).all { client.shown(it.id, it.x, it.z) }) Unit else null }
                fun home() {
                    client.goIn(House.HOME)
                    server.onTick { for (loc in listOf(pool, obelisk, tree, ring)) if (!server.world.locs.exists(loc)) server.world.locs.add(loc) }
                    client.await("the pieces back") { if (listOf(pool, obelisk, tree, ring).all { client.shown(it.id, it.x, it.z) }) Unit else null }
                }

                // The pools refuse soon after PvP combat, the attacker's as much as the one attacked.
                server.onTick {
                    server.world.specialAttacks.setEnergy(player, 0)
                    player.lastPvpCombatTick = server.world.tick
                }
                client.locOp(pool.id, pool.x, pool.z, SuperiorGarden.DRINK)
                client.await("the refusal") { client.messages().firstOrNull { it.text == "[${SuperiorGardenLines.POOL_COMBAT.key}]" } }
                assertEquals(0, server.onTick { server.world.specialAttacks.energy(player) })
                // Later, rejuvenation restores prayer and starts the fractional drain afresh.
                server.onTick {
                    player.lastPvpCombatTick = -1
                    player.skills.setCurrentLevel(Skill.PRAYER, 0)
                    player.prayerDrainCounter = 50
                }
                client.locOp(pool.id, pool.x, pool.z, SuperiorGarden.DRINK)
                client.await("the drink") { if (server.onTick { server.world.specialAttacks.energy(player) } == 1000) Unit else null }
                assertEquals(0, server.onTick { player.prayerDrainCounter })
                assertEquals(server.onTick { player.skills.baseLevel(Skill.PRAYER) }, server.onTick { player.skills.currentLevel(Skill.PRAYER) })

                // The obelisk: one of the six Wilderness obelisks. (No Tele Block reaches a house: it ends outside the
                // Wilderness, so the handler's check has nothing to test here.)
                client.locOp(obelisk.id, obelisk.x, obelisk.z, SuperiorGarden.ACTIVATE)
                client.await("a Wilderness obelisk") { osrsps.game.content.WildernessObelisks.ALL.firstOrNull { it.x == player.x && it.z == player.z } }
                client.await("the arrival message") { client.messages().firstOrNull { it.text == "[${osrsps.game.content.WildernessObeliskLines.TELEPORTED.key}]" } }

                // The spirit tree: Your house is where it is; the Grand Exchange is a trip.
                home()
                client.locOp(tree.id, tree.x, tree.z, osrsps.game.content.SpiritTrees.TRAVEL)
                client.await("the travel menu") { if (osrsps.game.content.SpiritTrees.MENU in client.openInterfaces()) Unit else null }
                client.resumePause(osrsps.game.content.SpiritTrees.MENU, osrsps.game.content.SpiritTrees.MENU_ENTRIES, osrsps.game.content.SpiritTreeSpot.YOUR_HOUSE.ordinal)
                client.chats("spirit_tree.already_here")
                client.awaitClosed()
                client.locOp(tree.id, tree.x, tree.z, osrsps.game.content.SpiritTrees.TRAVEL)
                client.await("the travel menu again") { if (osrsps.game.content.SpiritTrees.MENU in client.openInterfaces()) Unit else null }
                client.resumePause(osrsps.game.content.SpiritTrees.MENU, osrsps.game.content.SpiritTrees.MENU_ENTRIES, osrsps.game.content.SpiritTreeSpot.GRAND_EXCHANGE.ordinal)
                client.awaitDialogue("the bark box") { it is DialogueView.Message && it.text == "[${osrsps.game.content.SpiritTreeLines.BARK.key}]" }
                client.continueDialogue()
                val ge = osrsps.game.content.SpiritTreeSpot.GRAND_EXCHANGE.landing!!
                client.await("at the Grand Exchange", timeoutMillis = 10_000) { if (player.x == ge.x && player.z == ge.z) Unit else null }

                // The fairy ring: Zanaris with a staff.
                client.command("item ${osrsps.game.content.LumbridgeSwamp.DRAMEN_STAFF}")
                val slot = client.await("the staff") { client.slotOf(osrsps.game.content.LumbridgeSwamp.DRAMEN_STAFF).takeIf { it >= 0 } }
                client.ifButton(InventoryTab.INTERFACE, InventoryTab.ITEMS, 3, slot, osrsps.game.content.LumbridgeSwamp.DRAMEN_STAFF)
                client.await("the staff worn") { if (server.onTick { player.equipment[WearPos.WEAPON]?.id } == osrsps.game.content.LumbridgeSwamp.DRAMEN_STAFF) Unit else null }
                home()
                client.locOp(ring.id, ring.x, ring.z, osrsps.game.content.FairyRings.ZANARIS)
                val zanaris = ZANARIS_RING
                client.await("in Zanaris", timeoutMillis = 10_000) { if (player.x == zanaris.x && player.z == zanaris.z) Unit else null }
            }
        }
    }



    @Test
    fun `a throne room's throne goes on both throne spaces, its bench is its own, and its floor takes the floor decoration`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("rhea").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("rhea")!!
                val tx = House.STARTER_X + 1
                val tz = House.STARTER_Z
                server.onTick { player.house!!.rooms += HouseRoom(RoomType.THRONE_ROOM, tx, tz) }
                client.command("setlevel construction 61")
                for ((obj, count) in listOf(OAK_PLANK to 1, TEAK_PLANK to 1, MAHOGANY_PLANK to 1, HAMMER to 1, SAW to 1)) client.command("item $obj $count")
                client.await("the materials") { if (client.count(MAHOGANY_PLANK) == 1 && client.count(SAW) == 1) Unit else null }
                val xp = client.await("level 61") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 61 } }.xp
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + (tx shl 3)
                val rz = instance.baseZ + (tz shl 3)
                fun build(loc: Int, x: Int, z: Int) {
                    client.locOp(loc, x, z, House.BUILD)
                    client.await("the creation menu on $loc") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                    client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                }

                build(THRONE_SPACE, rx + 3, rz + 6)
                client.await("both thrones") { if (client.shown(OAK_THRONE, rx + 3, rz + 6) && client.shown(OAK_THRONE, rx + 4, rz + 6)) Unit else null }
                build(THRONE_SEATING_SPACE, rx, rz)
                client.await("the throne room's bench") { if (client.shown(THRONE_TEAK_BENCH, rx, rz)) Unit else null }
                build(THRONE_FLOOR_SPACE, rx + 3, rz + 3)
                client.await("the floor decoration") { if (client.shown(FLOOR_DECORATION, rx + 3, rz + 3)) Unit else null }
                client.await("all the XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 800 + 360 + 700 } }
                val room = player.house!!.rooms.first { it.type == RoomType.THRONE_ROOM }
                assertEquals(mapOf(THRONE_SPACE to OAK_THRONE, THRONE_SEATING_SPACE to THRONE_TEAK_BENCH, THRONE_FLOOR_SPACE to FLOOR_DECORATION), room.built.toMap())
                assertEquals(5584, FurnitureBuilds.builtRow(room.built, THRONE_SEATING_SPACE, RoomType.THRONE_ROOM))
                val saves = osrsps.game.skill.construction.HouseSaves
                assertEquals(room.built.toMap(), saves.fromJson(saves.toJson(player.house!!)).rooms.first { it.type == RoomType.THRONE_ROOM }.built.toMap())
            }
        }
    }


    @Test
    fun `a menagerie's pet house is built and upgraded, its habitat covers the ground all round with a stump, and its feeder counts for the house`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("mira").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("mira")!!
                val mx = House.STARTER_X + 1
                val mz = House.STARTER_Z
                server.onTick { player.house!!.rooms += HouseRoom(RoomType.MENAGERIE_OUTDOORS, mx, mz) }
                client.command("setlevel construction 48")
                for ((obj, count) in listOf(OAK_PLANK to 2, TEAK_PLANK to 1, MAHOGANY_PLANK to 1, HAMMER to 1, SAW to 1, WATERING_CAN_8 to 1)) client.command("item $obj $count")
                client.await("the materials") { if (client.count(MAHOGANY_PLANK) == 1 && client.count(WATERING_CAN_8) == 1) Unit else null }
                val xp = client.await("level 48") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 48 } }.xp
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + (mx shl 3)
                val rz = instance.baseZ + (mz shl 3)
                fun pick(loc: Int, x: Int, z: Int, op: Int) {
                    client.locOp(loc, x, z, op)
                    client.await("the creation menu on $loc") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                    client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                }

                pick(PET_HOUSE_SPACE, rx + 4, rz + 4, House.BUILD)
                client.await("the oak house") { if (client.shown(OAK_PET_HOUSE, rx + 4, rz + 4)) Unit else null }
                pick(OAK_PET_HOUSE, rx + 4, rz + 4, Furniture.UPGRADE)
                client.await("the teak house") { if (client.shown(OAK_PET_HOUSE + 1, rx + 4, rz + 4)) Unit else null }
                client.await("both houses' XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 240 + 360 } }

                pick(HABITAT_MIDDLE_SPACE, rx + 1, rz + 1, House.BUILD)
                client.await("the grassland") { if (client.shown(GRASSLAND, rx + 1, rz + 1)) Unit else null }
                assertNotNull(server.world.locs.find(STUMP, rx + 4, rz + 1, at.level), "the stump on the feature space")
                assertNotNull(server.world.locs.find(GRASSLAND + 12, rx, rz, at.level), "the grass's corner")

                assertTrue(!server.world.houses.feederFor(player))
                pick(FurnitureBuilds.PET_FEEDER_SPACE, rx, rz + 6, House.BUILD)
                client.await("the feeder") { if (client.shown(OAK_FEEDER, rx, rz + 6)) Unit else null }
                client.await("all the XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 240 + 360 + 37 + 182 } }
                assertTrue(server.world.houses.feederFor(player))
                val room = player.house!!.rooms.first { it.type == RoomType.MENAGERIE_OUTDOORS }
                assertEquals(
                    mapOf(
                        PET_HOUSE_SPACE to OAK_PET_HOUSE + 1, HABITAT_MIDDLE_SPACE to GRASSLAND, HABITAT_FEATURE_SPACE to STUMP, HABITAT_SIDE_SPACE to GRASSLAND + 6,
                        HABITAT_CORNER_SPACE to GRASSLAND + 12, FurnitureBuilds.PET_FEEDER_SPACE to OAK_FEEDER,
                    ),
                    room.built.toMap(),
                )
                // An indoor menagerie takes the same pieces, as its save does.
                val saves = osrsps.game.skill.construction.HouseSaves
                val copy = saves.fromJson(saves.toJson(player.house!!))
                copy.rooms.removeAll { it.type == RoomType.MENAGERIE_OUTDOORS }
                copy.rooms += HouseRoom(RoomType.MENAGERIE_INDOORS, mx, mz).also { it.built[PET_HOUSE_SPACE] = OAK_PET_HOUSE + 1 }
                assertEquals(mapOf(PET_HOUSE_SPACE to OAK_PET_HOUSE + 1), saves.fromJson(saves.toJson(copy)).rooms.first { it.type == RoomType.MENAGERIE_INDOORS }.built.toMap())

                // The simple arena: its ring and the mat in it, one build and one removal (Codex review on #1114).
                client.command("item $OAK_PLANK 1")
                client.await("the plank") { if (client.count(OAK_PLANK) == 1) Unit else null }
                val before = client.stat(Skill.CONSTRUCTION.id)!!.xp
                pick(ARENA_SPACE, rx + 6, rz + 6, House.BUILD)
                client.await("the ring") { if (client.shown(SIMPLE_ARENA, rx + 6, rz + 6)) Unit else null }
                client.await("the mat") { if (client.shown(ARENA_MAT, rx + 6, rz + 3)) Unit else null }
                client.await("the arena's XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == before + 139 } }
                assertEquals(0, client.count(OAK_PLANK))
                assertEquals(SIMPLE_ARENA to ARENA_MAT, room.built[ARENA_SPACE] to room.built[ARENA_MAT_SPACE])
                client.locOp(SIMPLE_ARENA, rx + 6, rz + 6, Furniture.REMOVE)
                client.menu("construction.remove_furniture_yes", "construction.remove_furniture_no")
                client.chooseOption(1)
                client.await("both spaces back") { if (client.shown(ARENA_SPACE, rx + 6, rz + 6) && client.shown(ARENA_MAT_SPACE, rx + 6, rz + 3)) Unit else null }
                assertTrue(ARENA_SPACE !in room.built && ARENA_MAT_SPACE !in room.built, "both gone from the save")

                // The oak scratching post and the pet list: built for their XP and saved, then removed (Codex review on #1114).
                fun buildAndRemove(space: Int, piece: Int, px: Int, pz: Int, gain: Int) {
                    client.command("item $OAK_PLANK 1")
                    client.await("the plank for $piece") { if (client.count(OAK_PLANK) == 1) Unit else null }
                    val was = client.stat(Skill.CONSTRUCTION.id)!!.xp
                    pick(space, px, pz, House.BUILD)
                    client.await("$piece built") { if (client.shown(piece, px, pz)) Unit else null }
                    client.await("$piece's XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == was + gain } }
                    assertEquals(0, client.count(OAK_PLANK))
                    assertEquals(piece, room.built[space])
                    client.locOp(piece, px, pz, Furniture.REMOVE)
                    client.menu("construction.remove_furniture_yes", "construction.remove_furniture_no")
                    client.chooseOption(1)
                    client.await("$space back") { if (client.shown(space, px, pz)) Unit else null }
                    assertTrue(space !in room.built, "$piece gone from the save")
                }
                buildAndRemove(SCRATCHING_POST_SPACE, OAK_SCRATCHING_POST, rx + 2, rz + 6, 124)
                buildAndRemove(PET_LIST_SPACE, PET_LIST, rx + 6, rz, 198)

                // A kitten following here, two ticks off both warnings: the feeder feeds and fusses it at them, with no
                // warning given (Codex review on #1114).
                val cats = server.world.cats
                client.command("item $KITTEN_OBJ 1")
                val kittenSlot = client.await("the kitten") { client.slotOf(KITTEN_OBJ).takeIf { it >= 0 } }
                client.ifButton(InventoryTab.INTERFACE, InventoryTab.ITEMS, DROP_BUTTON_OP, kittenSlot, KITTEN_OBJ)
                client.await("the kitten out") { cats.follower(player) }
                fun nearlyNeedy() = client.command("varp ${CustomVars.CAT_CARE} ${(1 shl 30) or (Cats.HUNGRY_AT + 2) or ((Cats.ATTENTION_AT + 2) shl 12)}")
                nearlyNeedy()
                client.await("fed and fussed") { if (cats.hungerLeft(player) > Cats.HUNGER_TICKS - 10 && cats.attentionLeft(player) > Cats.WOOL_TICKS - 10) Unit else null }
                assertTrue(client.messages().none { it.text.contains("[${CatLines.HUNGRY.key}]") || it.text.contains("[${CatLines.ATTENTION.key}]") }, "no warning")

                // Out of the house it warns, and its care runs on down.
                client.command("tele $AGENT_X $AGENT_Z 0")
                client.await("out of the house") { if (server.world.houses.houseAt(player.x, player.z) == null && player.x == AGENT_X) Unit else null }
                nearlyNeedy()
                client.await("the hunger warning") { client.messages().firstOrNull { it.text.contains("[${CatLines.HUNGRY.key}]") } }
                client.await("the attention warning") { client.messages().firstOrNull { it.text.contains("[${CatLines.ATTENTION.key}]") } }
                assertTrue(cats.hungerLeft(player) <= Cats.HUNGRY_AT && cats.attentionLeft(player) <= Cats.ATTENTION_AT, "not fed")
            }
        }
    }


    @Test
    fun `the other menagerie built on a doorway moves the one there is, with its pet house, for nothing, in a full house`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("nell").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("nell")!!
                // The indoor menagerie north of the parlour, its teak pet house built; no coins at all. Level 37's 26 rooms
                // all built (parlours east, three of them upstairs), and the menagerie as far north as the house's five
                // cells go: a move south of the garden fits only once it has left (Codex review on #1114).
                val mx = House.STARTER_X
                val mz = House.STARTER_Z + 4
                server.onTick {
                    val rooms = player.house!!.rooms
                    rooms += HouseRoom(RoomType.MENAGERIE_INDOORS, mx, mz).also { it.built[PET_HOUSE_SPACE] = OAK_PET_HOUSE + 1 }
                    for (x in House.STARTER_X + 1..House.STARTER_X + 4) for (z in House.STARTER_Z - 1..House.STARTER_Z + 3) rooms += HouseRoom(RoomType.PARLOUR, x, z)
                    for (x in House.STARTER_X + 1..House.STARTER_X + 3) rooms += HouseRoom(RoomType.PARLOUR, x, House.STARTER_Z - 1, House.UPPER)
                }
                assertEquals(House.maxRooms(37), server.onTick { player.house!!.rooms.size })
                client.command("setlevel construction 37")
                client.await("level 37") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 37 } }
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val gx = instance.baseX + (House.STARTER_X shl 3)
                val gz = instance.baseZ + (House.STARTER_Z shl 3)
                fun pickOutdoors(doorX: Int, doorZ: Int) {
                    client.locOp(House.DOOR_HOTSPOT_LEFT, doorX, doorZ, House.BUILD)
                    client.await("the add-room menu") { if (House.ADD_ROOM in client.openInterfaces()) Unit else null }
                    client.resumePause(House.ADD_ROOM, House.ADD_ROOM_LIST, RoomType.MENAGERIE_OUTDOORS.id)
                }

                // Not through the menagerie's own doorway: the moved room would join nothing.
                pickOutdoors(gx + 7, gz + (4 shl 3) + 3)
                client.await("the refusal") { client.messages().firstOrNull { it.text == "[${ConstructionLines.ROOM_ONE_MENAGERIE.key}]" } }

                // South of the garden: built, the indoor one goes back to yard and the outdoor one has its pet house.
                pickOutdoors(gx + 3, gz)
                client.menu("construction.rotate_clockwise", "construction.rotate_anticlockwise", "construction.build_room", "construction.cancel_room")
                client.chooseOption(3)
                client.await("the moved menagerie") { player.house!!.rooms.firstOrNull { it.type == RoomType.MENAGERIE_OUTDOORS } }
                val rooms = player.house!!.rooms
                assertTrue(rooms.none { it.type == RoomType.MENAGERIE_INDOORS }, "the indoor one gone")
                assertNull(player.house!!.room(mx, mz), "yard where it was")
                val moved = rooms.single { it.type == RoomType.MENAGERIE_OUTDOORS }
                assertEquals(House.STARTER_X to House.STARTER_Z - 1, moved.x to moved.z)
                assertEquals(mapOf(PET_HOUSE_SPACE to OAK_PET_HOUSE + 1), moved.built.toMap())
                assertEquals(0, client.count(EstateAgent.COINS))
                client.await("its pet house shown") { if (client.shown(OAK_PET_HOUSE + 1, gx + 4, gz - 8 + 4)) Unit else null }
            }
        }
    }


    @Test
    fun `a staircase goes up from a hall, builds a hall at its top, and the upper floor keeps to the Wiki's rules`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("kira").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("kira")!!
                val hx = House.STARTER_X + 1
                val hz = House.STARTER_Z
                player.house!!.rooms += HouseRoom(RoomType.SKILL_HALL, hx, hz)
                client.command("setlevel construction 40")
                for (obj in listOf(HAMMER, SAW)) client.command("item $obj 1")
                client.command("item $OAK_PLANK 10")
                client.command("item $STEEL_BAR 4")
                client.command("item ${EstateAgent.COINS} 15000")
                client.await("the materials") { if (client.count(OAK_PLANK) == 10 && client.count(STEEL_BAR) == 4 && client.count(EstateAgent.COINS) == 15000) Unit else null }
                val xp = client.await("level 40") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 40 } }.xp
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val sx = instance.baseX + (hx shl 3) + 3
                val sz = instance.baseZ + (hz shl 3) + 3
                fun build() {
                    client.locOp(STAIR_SPACE, sx, sz, House.BUILD)
                    client.await("the creation menu") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                    client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                    client.menu("construction.stairs_up", "construction.stairs_down")
                }

                // Up builds the staircase's foot.
                build()
                client.chooseOption(1)
                client.await("the staircase") { if (client.shown(OAK_STAIRS, sx, sz)) Unit else null }
                client.await("its XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 680 } }
                assertEquals(5, client.count(OAK_PLANK))

                // Climb-up with nothing above: the top room's prompt; a skill hall goes up with the staircase's top, for the
                // hall's coins and the staircase's materials again, and the player with it.
                client.locOp(OAK_STAIRS, sx, sz, 1)
                client.menu("construction.stairs_top_skill_hall", "construction.stairs_top_quest_hall", "construction.stairs_top_cancel")
                client.chooseOption(1)
                client.await("upstairs") { client.position?.takeIf { it.level == House.UPPER } }
                val top = assertNotNull(player.house!!.room(hx, hz, House.UPPER))
                assertEquals(RoomType.SKILL_HALL_STAIRS, top.type)
                assertEquals(mapOf(STAIR_TOP_SPACE to OAK_STAIRS_TOP), top.built)
                client.await("the top's XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 1360 } }
                assertEquals(0, client.count(OAK_PLANK))
                assertEquals(0, client.count(EstateAgent.COINS))
                assertEquals(OAK_STAIRS_TOP, server.world.locs.at(sx, sz, House.UPPER).firstOrNull { it.id == OAK_STAIRS_TOP }?.id)

                // A staircase to the other floor stays; a room upstairs needs one under it.
                client.locOp(OAK_STAIRS_TOP, sx, sz, Furniture.REMOVE)
                client.await("the top's refusal") { client.messages().firstOrNull { it.text == "[construction.stairs_connected]" } }
                client.locOp(House.DOOR_HOTSPOT_LEFT, instance.baseX + (hx shl 3) + 7, instance.baseZ + (hz shl 3) + 3, House.BUILD)
                client.await("the refusal for no support") { client.messages().firstOrNull { it.text == "[construction.room_no_support]" } }

                // Down again; the hall under the room upstairs can't be removed, nor its staircase.
                client.locOp(OAK_STAIRS_TOP, sx, sz, 1)
                client.await("downstairs") { client.position?.takeIf { it.level == House.GROUND } }
                client.locOp(OAK_STAIRS, sx, sz, Stairs.REMOVE_ROOM)
                client.await("the hall's refusal") { client.messages().firstOrNull { it.text == "[construction.remove_supporting]" } }
                client.locOp(OAK_STAIRS, sx, sz, Furniture.REMOVE)
                client.await("the foot's refusal") { client.messages().count { it.text == "[construction.stairs_connected]" }.takeIf { it == 2 } }

                // Both floors are saved.
                val read = assertNotNull(PlayerSave.fromJson(server.world.snapshot(player).toJson("kira")).house)
                assertEquals(RoomType.SKILL_HALL_STAIRS, read.room(hx, hz, House.UPPER)?.type)
                assertEquals(mapOf(STAIR_SPACE to OAK_STAIRS), assertNotNull(read.room(hx, hz)).built.toMap())

                // Up, and Remove-room on the top: the room goes and the player with it to the floor below.
                client.locOp(OAK_STAIRS, sx, sz, 1)
                client.await("upstairs again") { client.position?.takeIf { it.level == House.UPPER } }

                // A parlour's ghost upstairs, over a room below, walked into and left: the next Build takes it away and
                // whoever stands in it goes to the floor below.
                player.house!!.rooms += HouseRoom(RoomType.PARLOUR, hx + 1, hz)
                client.command("item ${EstateAgent.COINS} ${RoomType.PARLOUR.cost}")
                client.await("the parlour's coins") { if (client.count(EstateAgent.COINS) == RoomType.PARLOUR.cost) Unit else null }
                val doorX = instance.baseX + (hx shl 3) + 7
                val doorZ = instance.baseZ + (hz shl 3) + 3
                client.locOp(House.DOOR_HOTSPOT_LEFT, doorX, doorZ, House.BUILD)
                client.await("the add-room menu upstairs") { if (House.ADD_ROOM in client.openInterfaces()) Unit else null }
                client.resumePause(House.ADD_ROOM, House.ADD_ROOM_LIST, RoomType.PARLOUR.id)
                client.menu("construction.rotate_clockwise", "construction.rotate_anticlockwise", "construction.build_room", "construction.cancel_room")
                assertEquals(Houses.Cell(hx + 1, hz, House.UPPER), server.world.houses.houseAt(doorX, doorZ)?.ghost)
                client.command("tele ${doorX + 4} $doorZ ${House.UPPER}")
                client.await("in the ghost") { client.position?.takeIf { it.x == doorX + 4 && it.level == House.UPPER } }
                client.locOp(House.DOOR_HOTSPOT_LEFT, doorX, doorZ, House.BUILD)
                client.await("down from the ghost") { client.position?.takeIf { it.level == House.GROUND } }
                assertNull(player.house!!.room(hx + 1, hz, House.UPPER))
                client.locOp(OAK_STAIRS, sx, sz, 1)
                client.await("upstairs a third time") { client.position?.takeIf { it.level == House.UPPER } }
                client.locOp(OAK_STAIRS_TOP, sx, sz, Stairs.REMOVE_ROOM)
                client.menu("construction.remove_yes", "construction.remove_no")
                client.chooseOption(1)
                client.await("back down") { client.position?.takeIf { it.level == House.GROUND } }
                assertNull(player.house!!.room(hx, hz, House.UPPER))
            }
        }
    }

    @Test
    fun `a staircase goes down from a hall to the dungeon's stairs room, the dungeon's rooms go on through its doorways, and its doorways are open or walled`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("mira").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("mira")!!
                val hx = House.STARTER_X + 1
                val hz = House.STARTER_Z
                player.house!!.rooms += HouseRoom(RoomType.SKILL_HALL, hx, hz)
                client.command("setlevel construction 72")
                for (obj in listOf(HAMMER, SAW)) client.command("item $obj 1")
                // One staircase's materials at a time: two and the candles wouldn't fit in the backpack.
                fun give(vararg items: Pair<Int, Int>) {
                    val want = items.map { (obj, count) -> obj to client.count(obj) + count }
                    for ((obj, count) in items) client.command("item $obj $count")
                    client.await("the materials") { if (want.all { (obj, count) -> client.count(obj) == count }) Unit else null }
                }
                give(OAK_PLANK to 10, STEEL_BAR to 4, EstateAgent.COINS to 15_000)
                val xp = client.await("level 72") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 72 } }.xp
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + (hx shl 3)
                val rz = instance.baseZ + (hz shl 3)
                val sx = rx + 3
                val sz = rz + 3

                // Down: the staircase shows its top in the hall, and is saved as its foot with its way.
                client.locOp(STAIR_SPACE, sx, sz, House.BUILD)
                client.await("the creation menu") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                client.menu("construction.stairs_up", "construction.stairs_down")
                client.chooseOption(2)
                client.await("the staircase's top") { if (client.shown(OAK_STAIRS_TOP, sx, sz)) Unit else null }
                client.await("its XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 680 } }
                val hall = player.house!!.room(hx, hz)!!
                assertEquals(mapOf(STAIR_SPACE to OAK_STAIRS, Stairs.DOWN to Stairs.DOWN_VALUE), hall.built.toMap())
                give(OAK_PLANK to 10, STEEL_BAR to 4)

                // Climb-down with nothing below: the prompt; the stairs room goes under the hall with the staircase's foot,
                // for its coins and the staircase's materials again, and the player with it.
                client.locOp(OAK_STAIRS_TOP, sx, sz, 1)
                client.menu("construction.stairs_bottom_dungeon", "construction.stairs_top_cancel")
                client.chooseOption(1)
                client.await("the dungeon") { client.position?.takeIf { it.level == House.DUNGEON } }
                val bottom = assertNotNull(player.house!!.room(hx, hz, House.DUNGEON))
                assertEquals(RoomType.DUNGEON_STAIRS, bottom.type)
                assertEquals(mapOf(STAIR_SPACE to OAK_STAIRS), bottom.built.toMap())
                client.await("the foot's XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 1_360 } }
                assertEquals(7_500, client.count(EstateAgent.COINS))
                assertEquals(OAK_STAIRS, server.world.locs.at(sx, sz, House.DUNGEON).firstOrNull { it.id == OAK_STAIRS }?.id)

                // A corridor through the stairs room's east doorway, turned to put a door on it.
                client.locOp(House.DUNGEON_DOOR_HOTSPOT, rx + 7, rz + 3, House.BUILD)
                client.await("the add-room menu") { if (House.ADD_ROOM in client.openInterfaces()) Unit else null }
                client.resumePause(House.ADD_ROOM, House.ADD_ROOM_LIST, RoomType.DUNGEON_CORRIDOR.id)
                client.menu("construction.rotate_clockwise", "construction.rotate_anticlockwise", "construction.build_room", "construction.cancel_room")
                client.chooseOption(3)
                val corridor = client.await("the corridor") { player.house!!.room(hx + 1, hz, House.DUNGEON) }
                assertEquals(RoomType.DUNGEON_CORRIDOR, corridor.type)
                assertEquals(0, client.count(EstateAgent.COINS))

                // Candles on the stairs room's lighting space.
                give(OAK_PLANK to 4, LIT_CANDLE to 4)
                client.locOp(DUNGEON_LIGHTING_SPACE, rx + 1, rz + 2, House.BUILD)
                client.await("the lighting menu") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                client.await("the candles") { if (client.shown(DUNGEON_CANDLES, rx + 1, rz + 2, House.DUNGEON)) Unit else null }
                client.await("their XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 1_360 + 243 } }
                // The candles come down while the staircase leads here; only the staircase stays (Codex review on #1117).
                client.locOp(DUNGEON_CANDLES, rx + 1, rz + 2, Furniture.REMOVE)
                client.menu("construction.remove_furniture_yes", "construction.remove_furniture_no")
                client.chooseOption(1)
                client.await("the candles gone") { if (server.onTick { player.house!!.room(hx, hz, House.DUNGEON)!!.built[DUNGEON_LIGHTING_SPACE] } == null) Unit else null }
                assertTrue(client.messages().none { it.text == "[construction.stairs_connected]" })
                give(OAK_PLANK to 4, LIT_CANDLE to 4)
                client.locOp(DUNGEON_LIGHTING_SPACE, rx + 1, rz + 2, House.BUILD)
                client.await("the lighting menu again") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                client.await("the candles again") { if (server.onTick { player.house!!.room(hx, hz, House.DUNGEON)!!.built[DUNGEON_LIGHTING_SPACE] } == DUNGEON_CANDLES) Unit else null }

                // Up again; the hall stays while its staircase leads down.
                client.locOp(OAK_STAIRS, sx, sz, 1)
                client.await("back up") { client.position?.takeIf { it.level == House.GROUND } }
                client.locOp(OAK_STAIRS_TOP, sx, sz, Stairs.REMOVE_ROOM)
                client.await("the hall's refusal") { client.messages().firstOrNull { it.text == "[construction.stairs_connected]" } }

                // The save keeps the dungeon and the staircase's way.
                val read = assertNotNull(PlayerSave.fromJson(server.world.snapshot(player).toJson("mira")).house)
                assertEquals(RoomType.DUNGEON_STAIRS, read.room(hx, hz, House.DUNGEON)?.type)
                assertEquals(Stairs.DOWN_VALUE, read.room(hx, hz)?.built?.get(Stairs.DOWN))
                assertEquals(DUNGEON_CANDLES, read.room(hx, hz, House.DUNGEON)?.built?.get(DUNGEON_LIGHTING_SPACE))

                // Out of building mode: the doorway to the corridor is open, the stairs room's north one and the corridor's
                // far end walled, and the climb down still goes.
                client.tele(OUTSIDE.x, OUTSIDE.z)
                client.locOp(House.RIMMINGTON_PORTAL, PORTAL_X, PORTAL_Z, House.ENTER)
                client.menu("construction.enter_house", "construction.enter_building", "construction.enter_friend", "construction.enter_nothing")
                client.chooseOption(1)
                val inside = client.await("the house") { client.position?.takeIf { it.x >= 6400 && it.level == House.GROUND } }
                val home = assertNotNull(server.world.instances.at(inside.x, inside.z))
                val bx = home.baseX + (hx shl 3)
                val bz = home.baseZ + (hz shl 3)
                fun idsAt(x: Int, z: Int) = server.world.locs.at(x, z, House.DUNGEON).map { it.id }
                assertTrue(House.DUNGEON_WALL !in idsAt(bx + 7, bz + 3) && House.DUNGEON_DOOR_HOTSPOT !in idsAt(bx + 7, bz + 3), "the doorway to the corridor is open")
                assertTrue(House.DUNGEON_WALL in idsAt(bx + 3, bz + 7), "the stairs room's north doorway is walled")
                assertTrue(House.DUNGEON_WALL in idsAt(bx + 15, bz + 3), "the corridor's far end is walled")
                client.locOp(OAK_STAIRS_TOP, bx + 3, bz + 3, 1)
                client.await("down out of building mode") { client.position?.takeIf { it.level == House.DUNGEON } }
            }
        }
    }

    @Test
    fun `a dungeon's trap hides out of building mode and springs in challenge mode, set by a throne room lever, and its owner opens its door`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("tove").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("tove")!!
                val hx = House.STARTER_X + 1
                val hz = House.STARTER_Z
                server.onTick {
                    player.house!!.rooms += HouseRoom(RoomType.THRONE_ROOM, hx, hz, built = hashMapOf(LEVER_SPACE to OAK_LEVER))
                    player.house!!.rooms += HouseRoom(
                        RoomType.DUNGEON_CORRIDOR, hx, hz, House.DUNGEON,
                        built = hashMapOf(DUNGEON_TRAP_SPACE to SPIKE_TRAP, DUNGEON_DOOR_SPACE to OAK_DUNGEON_DOOR, DUNGEON_DOOR_SPACE + 1 to OAK_DUNGEON_DOOR + 1),
                    )
                }
                client.await("the rooms") { if (player.house!!.room(hx, hz, House.DUNGEON) != null) Unit else null }
                client.tele(OUTSIDE.x, OUTSIDE.z)
                client.locOp(House.RIMMINGTON_PORTAL, PORTAL_X, PORTAL_Z, House.ENTER)
                client.menu("construction.enter_house", "construction.enter_building", "construction.enter_friend", "construction.enter_nothing")
                client.chooseOption(1)
                val at = client.await("the house") { client.position?.takeIf { it.x >= 6400 && it.level == House.GROUND } }
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + (hx shl 3)
                val rz = instance.baseZ + (hz shl 3)
                fun idsAt(x: Int, z: Int) = server.world.locs.at(x, z, House.DUNGEON).map { it.id }

                // Out of building mode the trap shows its hidden form; the doors are shut.
                assertEquals(listOf(SPIKE_TRAP + 5), idsAt(rx + 3, rz + 2).filter { it == SPIKE_TRAP || it == SPIKE_TRAP + 5 })
                assertTrue(OAK_DUNGEON_DOOR in idsAt(rx + 3, rz + 6) && OAK_DUNGEON_DOOR + 1 in idsAt(rx + 4, rz + 6), "both leaves shut")

                // The lever's Challenge-mode turns it on.
                client.locOp(OAK_LEVER, rx + 5, rz + 5, Dungeon.CHALLENGE_MODE)
                client.menu("construction_dungeon.challenge_on", "construction_dungeon.challenge_off")
                client.chooseOption(1)
                client.await("challenge mode") { client.messages().firstOrNull { it.text == "[construction_dungeon.challenge_now_on]" } }
                assertTrue(server.world.houses.houseAt(rx, rz)!!.challenge)

                // Over the trap, its owner: it never springs on them (exploit review R73A-1); guests' traps are below.
                client.command("tele ${rx + 3} ${rz + 1} 0")
                client.await("the dungeon") { client.position?.takeIf { it == Coord(rx + 3, rz + 1, House.DUNGEON) } }
                client.walk(rx + 3, rz + 4)
                client.await("past the trap") { client.position?.takeIf { it == Coord(rx + 3, rz + 4, House.DUNGEON) } }
                client.awaitTicks(2)
                assertTrue(client.messages().none { it.text == "[construction_dungeon.spike_trap]" || it.text == "[construction_dungeon.trap_dodged]" }, "no trap for the owner")
                assertTrue(server.onTick { server.world.stepStops.none { it(player) } })

                // Its owner opens the door: both leaves swing open together.
                client.command("tele ${rx + 3} ${rz + 5} 0")
                client.await("by the door") { client.position?.takeIf { it == Coord(rx + 3, rz + 5, House.DUNGEON) } }
                client.locOp(OAK_DUNGEON_DOOR, rx + 3, rz + 6, Dungeon.OPEN)
                client.await("the door open") {
                    val near = (rx + 1..rx + 6).flatMap { x -> (rz + 4..rz + 7).flatMap { z -> idsAt(x, z) } }
                    if (OAK_DUNGEON_DOOR + 6 in near && OAK_DUNGEON_DOOR + 7 in near) Unit else null
                }
            }
        }
    }

    @Test
    fun `a guest picks or forces a dungeon door and meets its trap, its owner neither, and every trap's effect lands`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("tyra").use { owner ->
                owner.ready()
                owner.buyHouse()
                val player = server.world.playerNamed("tyra")!!
                val hx = House.STARTER_X + 1
                val hz = House.STARTER_Z
                server.onTick {
                    player.house!!.rooms += HouseRoom(RoomType.THRONE_ROOM, hx, hz, built = hashMapOf(LEVER_SPACE to OAK_LEVER))
                    player.house!!.rooms += HouseRoom(
                        RoomType.DUNGEON_CORRIDOR, hx, hz, House.DUNGEON,
                        built = hashMapOf(DUNGEON_TRAP_SPACE to SPIKE_TRAP, DUNGEON_DOOR_SPACE to OAK_DUNGEON_DOOR, DUNGEON_DOOR_SPACE + 1 to OAK_DUNGEON_DOOR + 1),
                    )
                }
                owner.await("the rooms") { if (player.house!!.room(hx, hz, House.DUNGEON) != null) Unit else null }
                owner.tele(OUTSIDE.x, OUTSIDE.z)
                owner.locOp(House.RIMMINGTON_PORTAL, PORTAL_X, PORTAL_Z, House.ENTER)
                owner.menu("construction.enter_house", "construction.enter_building", "construction.enter_friend", "construction.enter_nothing")
                owner.chooseOption(1)
                val at = owner.await("the house") { owner.position?.takeIf { it.x >= 6400 && it.level == House.GROUND } }
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + (hx shl 3)
                val rz = instance.baseZ + (hz shl 3)
                fun idsAt(x: Int, z: Int) = server.world.locs.at(x, z, House.DUNGEON).map { it.id }
                val house = assertNotNull(server.world.houses.houseAt(rx, rz))

                server.login("ulla").use { guest ->
                    guest.ready()
                    val visitor = server.world.playerNamed("ulla")!!
                    guest.command("setlevel strength 99")
                    guest.command("setlevel thieving 99")
                    guest.command("item ${Dungeon.LOCKPICK} 1")
                    guest.await("the lockpick") { if (guest.count(Dungeon.LOCKPICK) == 1) Unit else null }
                    guest.command("tele ${rx + 3} ${rz + 5} 0")
                    guest.await("by the door") { guest.position?.takeIf { it == Coord(rx + 3, rz + 5, House.DUNGEON) } }

                    // Open: locked to anyone but the owner.
                    guest.locOp(OAK_DUNGEON_DOOR, rx + 3, rz + 6, Dungeon.OPEN)
                    guest.await("locked") { guest.messages().firstOrNull { it.text == "[construction_dungeon.door_locked]" } }
                    assertTrue(OAK_DUNGEON_DOOR in idsAt(rx + 3, rz + 6), "still shut")

                    // Pick-lock, with a lockpick, until it gives: the door open and 10 Thieving XP.
                    val thieving = server.onTick { visitor.skills.xp(Skill.THIEVING) }
                    for (attempt in 1..20) {
                        val seen = guest.messages().size
                        guest.locOp(OAK_DUNGEON_DOOR, rx + 3, rz + 6, Dungeon.PICK_LOCK)
                        val said = guest.await("the pick") {
                            guest.messages().drop(seen).firstOrNull { it.text == "[construction_dungeon.pick_done]" || it.text == "[construction_dungeon.pick_failed]" }
                        }
                        if (said.text == "[construction_dungeon.pick_done]") break
                    }
                    guest.await("the door picked") { if (OAK_DUNGEON_DOOR !in idsAt(rx + 3, rz + 6)) Unit else null }
                    assertEquals(thieving + 10, server.onTick { visitor.skills.xp(Skill.THIEVING) })

                    // A guest can't Close it again to pick it once more: only the owner shuts it (exploit review R74A-2).
                    val picked = server.onTick {
                        (rx + 1..rx + 6).flatMap { x -> (rz + 4..rz + 7).flatMap { z -> server.world.locs.at(x, z, House.DUNGEON) } }.first { it.id == OAK_DUNGEON_DOOR + 6 }
                    }
                    guest.locOp(picked.id, picked.x, picked.z, 1)
                    guest.await("not theirs to shut") { guest.messages().firstOrNull { it.text == "[game.nothing_interesting]" } }
                    guest.awaitTicks(2)
                    assertTrue(OAK_DUNGEON_DOOR !in idsAt(rx + 3, rz + 6), "still open")

                    // Shut again, then Force until it gives: 10 Strength XP.
                    server.onTick {
                        val leaf = (rx + 1..rx + 6).flatMap { x -> (rz + 4..rz + 7).flatMap { z -> server.world.locs.at(x, z, House.DUNGEON) } }.first { it.id == OAK_DUNGEON_DOOR + 6 }
                        server.world.doors.toggle(leaf, 1)
                    }
                    guest.await("shut again") { if (OAK_DUNGEON_DOOR in idsAt(rx + 3, rz + 6)) Unit else null }
                    val strength = server.onTick { visitor.skills.xp(Skill.STRENGTH) }
                    for (attempt in 1..20) {
                        val seen = guest.messages().size
                        guest.locOp(OAK_DUNGEON_DOOR, rx + 3, rz + 6, Dungeon.FORCE)
                        val said = guest.await("the force") {
                            guest.messages().drop(seen).firstOrNull { it.text == "[construction_dungeon.force_done]" || it.text == "[construction_dungeon.force_failed]" }
                        }
                        if (said.text == "[construction_dungeon.force_done]") break
                    }
                    guest.await("the door forced") { if (OAK_DUNGEON_DOOR !in idsAt(rx + 3, rz + 6)) Unit else null }
                    assertEquals(strength + 10, server.onTick { visitor.skills.xp(Skill.STRENGTH) })

                    // The trap, for a guest: a trap tile stops a run only in challenge mode.
                    guest.command("setlevel hitpoints 99")
                    guest.command("tele ${rx + 3} ${rz + 2} 0")
                    guest.await("on the trap") { guest.position?.takeIf { it == Coord(rx + 3, rz + 2, House.DUNGEON) } }
                    assertTrue(server.onTick { server.world.stepStops.none { it(visitor) } }, "no stop out of challenge mode")
                    server.onTick { house.challenge = true }
                    assertTrue(server.onTick { server.world.stepStops.any { it(visitor) } }, "a run stops on a live trap")
                    // Stepped onto, it springs or is dodged; straight back over it, nothing (the cooldown, R73A-1).
                    guest.command("tele ${rx + 3} ${rz + 1} 0")
                    guest.await("before the trap") { guest.position?.takeIf { it == Coord(rx + 3, rz + 1, House.DUNGEON) } }
                    guest.walk(rx + 3, rz + 3)
                    val outcome = guest.await("the trap") {
                        guest.messages().firstOrNull { it.text == "[construction_dungeon.spike_trap]" || it.text == "[construction_dungeon.trap_dodged]" }
                    }
                    if (outcome.text == "[construction_dungeon.spike_trap]") {
                        guest.await("the trap shown") { if (SPIKE_TRAP in idsAt(rx + 3, rz + 2)) Unit else null }
                    }
                    val sprung = guest.messages().count { it.text == "[construction_dungeon.spike_trap]" || it.text == "[construction_dungeon.trap_dodged]" }
                    guest.command("tele ${rx + 3} ${rz + 3} 0")
                    guest.await("past it") { guest.position?.takeIf { it == Coord(rx + 3, rz + 3, House.DUNGEON) } }
                    guest.walk(rx + 3, rz + 1)
                    guest.await("back over it") { guest.position?.takeIf { it == Coord(rx + 3, rz + 1, House.DUNGEON) } }
                    assertEquals(sprung, guest.messages().count { it.text == "[construction_dungeon.spike_trap]" || it.text == "[construction_dungeon.trap_dodged]" }, "no second trap so soon")
                    server.onTick { house.challenge = false }
                }

                // Its owner's Force just opens the door: no roll, no XP (exploit review R73A-2).
                server.onTick {
                    val leaf = (rx + 1..rx + 6).flatMap { x -> (rz + 4..rz + 7).flatMap { z -> server.world.locs.at(x, z, House.DUNGEON) } }.first { it.id == OAK_DUNGEON_DOOR + 6 }
                    server.world.doors.toggle(leaf, 1)
                }
                owner.await("shut for the owner") { if (OAK_DUNGEON_DOOR in idsAt(rx + 3, rz + 6)) Unit else null }
                owner.command("tele ${rx + 3} ${rz + 5} 0")
                owner.await("the owner by the door") { owner.position?.takeIf { it == Coord(rx + 3, rz + 5, House.DUNGEON) } }
                val ownerStrength = server.onTick { player.skills.xp(Skill.STRENGTH) }
                owner.locOp(OAK_DUNGEON_DOOR, rx + 3, rz + 6, Dungeon.FORCE)
                owner.await("opened for its owner") { if (OAK_DUNGEON_DOOR !in idsAt(rx + 3, rz + 6)) Unit else null }
                assertEquals(ownerStrength, server.onTick { player.skills.xp(Skill.STRENGTH) })

                // A climb or a stranding onto a tile taken up (the lever) lands on the nearest free one (exploit review R73A-4).
                val (fx, fz) = server.onTick {
                    assertTrue(!server.world.canStand(rx + 5, rz + 5, House.GROUND), "the lever takes up its tile")
                    Stairs.standable(server.world, house, rx + 5, rz + 5, House.GROUND)
                }
                assertTrue(server.onTick { server.world.canStand(fx, fz, House.GROUND) } && maxOf(kotlin.math.abs(fx - rx - 5), kotlin.math.abs(fz - rz - 5)) == 1)

                // Each trap's effect, sprung on the owner (the dodge roll left out).
                owner.command("setlevel hitpoints 99")
                owner.command("setlevel agility 99")
                owner.command("tele ${rx + 3} ${rz + 2} 0")
                owner.await("on the trap") { owner.position?.takeIf { it == Coord(rx + 3, rz + 2, House.DUNGEON) } }
                owner.await("full health") { Unit.takeIf { player.hitpoints == 99 } }
                val trapLoc = server.onTick { server.world.locs.at(rx + 3, rz + 2, House.DUNGEON).first { Dungeon.Trap.at(it.id) != null } }
                val from = Tile(rx + 3, rz + 1)
                val dungeon = server.world.houseDungeon

                // Not a stop for its owner, even in challenge mode.
                server.onTick { house.challenge = true }
                assertTrue(server.onTick { server.world.stepStops.none { it(player) } }, "no trap stop for the owner")

                val spike = server.onTick { val hp = player.hitpoints; dungeon.sprung(player, house, trapLoc, Dungeon.Trap.SPIKE, from); hp - player.hitpoints }
                assertTrue(spike in 3..5, "a spike trap hurts 3 to 5, not $spike")
                owner.await("thrown back") { owner.position?.takeIf { it == Coord(from.x, from.z, House.DUNGEON) } }
                owner.await("the trap shown") { if (SPIKE_TRAP in idsAt(rx + 3, rz + 2)) Unit else null }

                val man = server.onTick { val hp = player.hitpoints; dungeon.sprung(player, house, trapLoc, Dungeon.Trap.MAN, from); hp - player.hitpoints }
                assertTrue(man in 9..11, "a man trap hurts 9 to 11, not $man")

                assertEquals(Dungeon.VINE_TICKS, server.onTick { player.freezeTicks = 0; dungeon.sprung(player, house, trapLoc, Dungeon.Trap.TANGLE_VINE, from); player.freezeTicks })
                server.onTick { player.freezeTicks = 0 }

                assertEquals(99 - 5, server.onTick { dungeon.sprung(player, house, trapLoc, Dungeon.Trap.MARBLE, from); player.skills.currentLevel(Skill.AGILITY) })

                // A teleport trap: a tile of the dungeon within twenty (tried a few times, its landing being random).
                val start = server.onTick { Tile(player.x, player.z) }
                val landed = (1..10).firstNotNullOfOrNull {
                    server.onTick { dungeon.sprung(player, house, trapLoc, Dungeon.Trap.TELEPORT, from); Tile(player.x, player.z).takeIf { it != start } }
                }
                assertNotNull(landed, "a teleport trap moves its victim")
                assertEquals(House.DUNGEON, server.onTick { player.level })
                assertTrue(kotlin.math.abs(landed.x - start.x) <= Dungeon.TELEPORT_RANGE && kotlin.math.abs(landed.z - start.z) <= Dungeon.TELEPORT_RANGE)
                assertNotNull(player.house!!.room((landed.x - instance.baseX) shr 3, (landed.z - instance.baseZ) shr 3, House.DUNGEON), "inside the dungeon")
                owner.await("the trap messages") {
                    val texts = owner.messages().map { it.text }
                    Unit.takeIf { listOf("spike_trap", "man_trap", "tangle_vine", "marble_trap", "teleport_trap").all { "[construction_dungeon.$it]" in texts } }
                }
            }
        }
    }

    @Test
    fun `a dungeon guard stands as its monster out of building mode, can't be fought out of challenge mode, and attacks in it for no XP`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("brea").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("brea")!!
                val hx = House.STARTER_X + 1
                val hz = House.STARTER_Z
                server.onTick {
                    player.house!!.rooms += HouseRoom(RoomType.DUNGEON_CORRIDOR, hx, hz, House.DUNGEON, built = hashMapOf(GUARD_SPACE to SKELETON_GUARD))
                }
                client.await("the room") { if (player.house!!.room(hx, hz, House.DUNGEON) != null) Unit else null }
                client.tele(OUTSIDE.x, OUTSIDE.z)
                client.locOp(House.RIMMINGTON_PORTAL, PORTAL_X, PORTAL_Z, House.ENTER)
                client.menu("construction.enter_house", "construction.enter_building", "construction.enter_friend", "construction.enter_nothing")
                client.chooseOption(1)
                val at = client.await("the house") { client.position?.takeIf { it.x >= 6400 && it.level == House.GROUND } }
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + (hx shl 3)
                val rz = instance.baseZ + (hz shl 3)

                // The skeleton stands on its space, which shows nothing.
                val guard = assertNotNull(server.onTick { server.world.npcs.all.firstOrNull { it.type.id == SKELETON_GUARD_NPC } })
                assertEquals(Triple(rx + 3, rz + 3, House.DUNGEON), Triple(guard.x, guard.z, guard.level))
                assertTrue(server.onTick { server.world.locs.at(rx + 3, rz + 3, House.DUNGEON).none { it.id == SKELETON_GUARD || it.id == GUARD_SPACE } })
                assertTrue(!server.world.combat.paysXp(guard), "no XP for a guard")

                // Out of challenge mode: it leaves the player be, and can't be attacked.
                client.command("tele ${rx + 3} ${rz + 1} 0")
                client.await("the dungeon") { client.position?.takeIf { it == Coord(rx + 3, rz + 1, House.DUNGEON) } }
                client.npcOp(guard.index, 2)
                client.await("the refusal") { client.messages().firstOrNull { it.text == "[game.cant_reach]" } }
                client.awaitTicks(3)
                assertNull(server.onTick { guard.target })

                // In challenge mode it comes for them.
                server.onTick { server.world.houses.houseAt(rx, rz)!!.challenge = true }
                client.await("the guard's attack") { if (server.onTick { guard.target } === player) Unit else null }

                // Turned off mid-fight, the guard drops it there and then (Codex review on #1119); the player stays put.
                server.onTick { server.world.houseDungeon.setChallenge(server.world.houses.houseAt(rx, rz)!!, false) }
                assertNull(server.onTick { guard.target }, "the guard gives up its fight")
                client.awaitTicks(3)
                assertNull(server.onTick { guard.target }, "and doesn't take it up again")
            }
        }
    }

    @Test
    fun `a throne room trapdoor leads its owner down to the oubliette and its ladder back up, the flame pit burns in challenge mode, and the owner opens the cage`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("orla").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("orla")!!
                val hx = House.STARTER_X + 1
                val hz = House.STARTER_Z
                server.onTick {
                    player.house!!.rooms += HouseRoom(RoomType.THRONE_ROOM, hx, hz, built = hashMapOf(LEVER_SPACE to OAK_LEVER, TRAPDOOR_SPACE to OAK_TRAPDOOR))
                    player.house!!.rooms += HouseRoom(
                        RoomType.OUBLIETTE, hx, hz, House.DUNGEON,
                        built = hashMapOf(PIT_FLOOR_SPACE to FLAME_PIT, CAGE_DOOR_SPACE to OAK_CAGE_DOOR, LADDER_SPACE to OAK_LADDER),
                    )
                }
                client.await("the rooms") { if (player.house!!.room(hx, hz, House.DUNGEON) != null) Unit else null }
                client.tele(OUTSIDE.x, OUTSIDE.z)
                client.locOp(House.RIMMINGTON_PORTAL, PORTAL_X, PORTAL_Z, House.ENTER)
                client.menu("construction.enter_house", "construction.enter_building", "construction.enter_friend", "construction.enter_nothing")
                client.chooseOption(1)
                val at = client.await("the house") { client.position?.takeIf { it.x >= 6400 && it.level == House.GROUND } }
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + (hx shl 3)
                val rz = instance.baseZ + (hz shl 3)

                // The trapdoor opens, and Go-down lands by the ladder below: on the nearest free tile, the ladder standing on its
                // own (exploit review R74A-1).
                client.command("tele ${rx + 2} ${rz + 6} 1")
                client.await("the throne room") { client.position?.takeIf { it == Coord(rx + 2, rz + 6, House.GROUND) } }
                client.locOp(OAK_TRAPDOOR, rx + 1, rz + 6, Oubliette.OPEN)
                client.await("the trapdoor open") { if (server.world.locs.at(rx + 1, rz + 6, House.GROUND).any { it.id == OAK_TRAPDOOR + 3 }) Unit else null }
                client.locOp(OAK_TRAPDOOR + 3, rx + 1, rz + 6, Oubliette.GO_DOWN)
                val below = client.await("the oubliette") { client.position?.takeIf { it.level == House.DUNGEON } }
                assertEquals(1, maxOf(kotlin.math.abs(below.x - (rx + 1)), kotlin.math.abs(below.z - (rz + 6))), "beside the ladder, not on it: $below")
                assertTrue(server.onTick { server.world.canStand(below.x, below.z, House.DUNGEON) })

                // The ladder climbs back up.
                client.locOp(OAK_LADDER, rx + 1, rz + 6, Oubliette.CLIMB)
                client.await("back up") { client.position?.takeIf { it == Coord(rx + 1, rz + 6, House.GROUND) } }

                // Go-down lands by the ladder below, wherever it is in its room, and Climb by the trapdoor above: not the same
                // tile one floor away, which a differently turned room can put in a wall or the pit (exploit review R74A-1).
                server.onTick {
                    val house = server.world.houses.houseAt(rx, rz)!!
                    val ladder = house.hotspots.entries.first { it.value.id == LADDER_SPACE && it.value.level == House.DUNGEON }
                    house.hotspots.remove(ladder.key)
                    val moved = ladder.value.copy(x = rx + 2)
                    house.hotspots[Houses.slot(moved.x, moved.z, moved.level, moved.layer)] = moved
                }
                client.command("tele ${rx + 2} ${rz + 6} 1")
                client.await("beside the trapdoor") { client.position?.takeIf { it == Coord(rx + 2, rz + 6, House.GROUND) } }
                client.locOp(OAK_TRAPDOOR + 3, rx + 1, rz + 6, Oubliette.GO_DOWN)
                client.await("by the ladder's space") { client.position?.takeIf { it == Coord(rx + 2, rz + 6, House.DUNGEON) } }
                client.locOp(OAK_LADDER, rx + 1, rz + 6, Oubliette.CLIMB)
                client.await("by the trapdoor") { client.position?.takeIf { it == Coord(rx + 1, rz + 6, House.GROUND) } }

                // In challenge mode, with the lever above, the flame pit burns whoever stands in it.
                server.onTick { server.world.houses.houseAt(rx, rz)!!.challenge = true }
                client.command("tele ${rx + 3} ${rz + 3} 0")
                client.await("the pit") { client.position?.takeIf { it == Coord(rx + 3, rz + 3, House.DUNGEON) } }
                assertTrue(server.onTick { server.world.houseOubliette.inside(server.world.houses.houseAt(rx, rz)!!, player) })
                client.await("the flames") { client.messages().firstOrNull { it.text == "[construction_oubliette.flames]" } }

                // Its owner's Force on the cage door, from inside, just opens it: no roll and no XP (as R73A-2's doors).
                client.command("tele ${rx + 3} ${rz + 4} 0")
                client.await("by the door") { client.position?.takeIf { it == Coord(rx + 3, rz + 4, House.DUNGEON) } }
                val strength = server.onTick { player.skills.xp(osrsps.game.Skill.STRENGTH) }
                client.locOp(OAK_CAGE_DOOR, rx + 3, rz + 5, Oubliette.FORCE)
                client.await("the door open") {
                    val near = (rx + 2..rx + 4).flatMap { x -> (rz + 4..rz + 6).flatMap { z -> server.world.locs.at(x, z, House.DUNGEON).map { it.id } } }
                    if (OAK_CAGE_DOOR + 1 in near) Unit else null
                }
                assertEquals(strength, server.onTick { player.skills.xp(osrsps.game.Skill.STRENGTH) })

                // Its owner shuts it again (the Close only the owner has, exploit review R74A-2).
                val open = server.onTick {
                    (rx + 2..rx + 4).flatMap { x -> (rz + 4..rz + 6).flatMap { z -> server.world.locs.at(x, z, House.DUNGEON) } }.first { it.id == OAK_CAGE_DOOR + 1 }
                }
                client.locOp(open.id, open.x, open.z, 1)
                client.await("the door shut") { if (server.world.locs.at(rx + 3, rz + 5, House.DUNGEON).any { it.id == OAK_CAGE_DOOR }) Unit else null }
            }
        }
    }

    @Test
    fun `a trapdoor builds its ladder below and goes with it, and a teleport trap picks the most expensive oubliette`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("runa").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("runa")!!
                val hx = House.STARTER_X + 1
                val hz = House.STARTER_Z
                server.onTick {
                    player.house!!.rooms += HouseRoom(RoomType.THRONE_ROOM, hx, hz)
                    player.house!!.rooms += HouseRoom(RoomType.OUBLIETTE, hx, hz, House.DUNGEON)
                }
                client.await("the rooms") { if (player.house!!.room(hx, hz, House.DUNGEON) != null) Unit else null }
                client.command("setlevel construction 70")
                for (obj in listOf(HAMMER, SAW)) client.command("item $obj 1")
                client.command("item $OAK_PLANK 5")
                client.await("the planks") { if (client.count(OAK_PLANK) == 5) Unit else null }
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + (hx shl 3)
                val rz = instance.baseZ + (hz shl 3)
                val throne = player.house!!.room(hx, hz)!!
                val oubliette = player.house!!.room(hx, hz, House.DUNGEON)!!

                // The trapdoor, for its five planks, puts the ladder below too (the Throne room page).
                client.locOp(TRAPDOOR_SPACE, rx + 1, rz + 6, House.BUILD)
                client.await("the creation menu") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                client.await("the trapdoor") { if (throne.built[TRAPDOOR_SPACE] == OAK_TRAPDOOR) Unit else null }
                assertEquals(OAK_LADDER, server.onTick { oubliette.built[LADDER_SPACE] })
                assertEquals(0, client.count(OAK_PLANK))
                client.await("the ladder shown") { if (server.world.locs.at(rx + 1, rz + 6, House.DUNGEON).any { it.id == OAK_LADDER }) Unit else null }

                // Removing the ladder takes the trapdoor with it.
                client.command("tele ${rx + 1} ${rz + 5} 0")
                client.await("in the oubliette") { client.position?.takeIf { it == Coord(rx + 1, rz + 5, House.DUNGEON) } }
                client.locOp(OAK_LADDER, rx + 1, rz + 6, Furniture.REMOVE)
                client.menu("construction.remove_furniture_yes", "construction.remove_furniture_no")
                client.chooseOption(1)
                client.await("both gone") { if (LADDER_SPACE !in oubliette.built && TRAPDOOR_SPACE !in throne.built) Unit else null }
                client.await("the trapdoor space back") { if (server.world.locs.at(rx + 1, rz + 6, House.GROUND).any { it.id == TRAPDOOR_SPACE }) Unit else null }

                // Two oubliettes: the earlier one's Rocnar costs more than the later one's spikes, so its pit is the landing.
                val house = assertNotNull(server.world.houses.houseAt(rx, rz))
                val (rocnar, spikes) = server.onTick {
                    server.world.furniture.fill(oubliette, Oubliette.PIT_MIDDLE, FurnitureBuilds.BUILDS.getValue(5833))
                    val later = HouseRoom(RoomType.OUBLIETTE, hx + 1, hz, House.DUNGEON)
                    server.world.furniture.fill(later, Oubliette.PIT_MIDDLE, FurnitureBuilds.BUILDS.getValue(5830))
                    val state = player.house!!.copy().also { it.rooms += later }
                    val one = server.world.houseOubliette.pit(house, state)
                    oubliette.built.clear()
                    server.world.furniture.fill(oubliette, Oubliette.PIT_MIDDLE, FurnitureBuilds.BUILDS.getValue(5830))
                    val state2 = player.house!!.copy().also { it.rooms += later }
                    one to server.world.houseOubliette.pit(house, state2)
                }
                assertEquals(Tile(rx + 3, rz + 4), rocnar, "the Rocnar's oubliette, built first, on its first middle tile")
                // Equal pits: the one built last, whose middle tile the house doesn't show yet, so no landing there.
                assertNull(spikes)
            }
        }
    }

    @Test
    fun `a throne room lever drops whoever stands on its trapdoor onto the oubliette's spikes, and its steel cage holds them until the next pull`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("vala").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("vala")!!
                val hx = House.STARTER_X + 1
                val hz = House.STARTER_Z
                server.onTick {
                    player.house!!.rooms += HouseRoom(RoomType.THRONE_ROOM, hx, hz, built = hashMapOf(LEVER_SPACE to OAK_LEVER, THRONE_FLOOR_SPACE to FLOOR_PITFALL))
                    player.house!!.rooms += HouseRoom(RoomType.OUBLIETTE, hx, hz, House.DUNGEON, built = hashMapOf(PIT_MIDDLE_SPACE to OUBLIETTE_SPIKES))
                }
                client.await("the rooms") { if (player.house!!.room(hx, hz, House.DUNGEON) != null) Unit else null }
                client.tele(OUTSIDE.x, OUTSIDE.z)
                client.locOp(House.RIMMINGTON_PORTAL, PORTAL_X, PORTAL_Z, House.ENTER)
                client.menu("construction.enter_house", "construction.enter_building", "construction.enter_friend", "construction.enter_nothing")
                client.chooseOption(1)
                val at = client.await("the house") { client.position?.takeIf { it.x >= 6400 && it.level == House.GROUND } }
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + (hx shl 3)
                val rz = instance.baseZ + (hz shl 3)
                fun idsAt(x: Int, z: Int, level: Int = House.GROUND) = server.world.locs.at(x, z, level).map { it.id }

                // Out of building mode the trapdoor shows as the floor decoration.
                assertTrue(FLOOR_DECORATION in idsAt(rx + 3, rz + 4) && FLOOR_PITFALL !in idsAt(rx + 3, rz + 4))
                client.command("tele ${rx + 5} ${rz + 4} 1")
                client.await("by the lever") { client.position?.takeIf { it == Coord(rx + 5, rz + 4, House.GROUND) } }

                server.login("rook").use { other ->
                    other.ready()
                    val victim = server.world.playerNamed("rook")!!
                    server.onTick { server.world.teleport(victim, rx + 3, rz + 4, House.GROUND) }
                    other.await("on the trapdoor") { other.position?.takeIf { it == Coord(rx + 3, rz + 4, House.GROUND) } }

                    // The Pull opens the floor, and the one on it falls onto the spikes below.
                    client.locOp(OAK_LEVER, rx + 5, rz + 5, Oubliette.PULL)
                    other.await("the fall") { other.position?.takeIf { it == Coord(rx + 3, rz + 4, House.DUNGEON) } }
                    other.await("the spikes") { other.messages().firstOrNull { it.text == "[construction_oubliette.spikes]" } }
                    client.await("the floor shut again") { if (FLOOR_DECORATION in idsAt(rx + 3, rz + 4)) Unit else null }

                    // A steel cage holds them, and the next Pull lets them go.
                    server.onTick {
                        player.house!!.room(hx, hz)!!.built[THRONE_FLOOR_SPACE] = THRONE_STEEL_CAGE
                        server.world.teleport(victim, rx + 4, rz + 3, House.GROUND)
                    }
                    other.await("on the cage's floor") { other.position?.takeIf { it == Coord(rx + 4, rz + 3, House.GROUND) } }
                    client.locOp(OAK_LEVER, rx + 5, rz + 5, Oubliette.PULL)
                    other.await("caught") { other.messages().firstOrNull { it.text == "[construction_oubliette.caught]" } }
                    assertTrue(server.onTick { server.world.houseOubliette.holds(victim) })
                    other.walk(rx + 4, rz + 1)
                    other.awaitTicks(3)
                    assertEquals(Coord(rx + 4, rz + 3, House.GROUND), other.position, "held where they stand")
                    client.locOp(OAK_LEVER, rx + 5, rz + 5, Oubliette.PULL)
                    other.await("let go") { other.messages().firstOrNull { it.text == "[construction_oubliette.released]" } }

                    // The owner on a floor space isn't caught by their own lever (exploit review R74A-4): a floor space put
                    // under them where they pull, and nobody else on one.
                    val floor = server.onTick {
                        val house = server.world.houses.houseAt(rx, rz)!!
                        val spot = house.hotspots.values.first { it.id == THRONE_FLOOR_SPACE && it.level == House.GROUND }.copy(x = rx + 5, z = rz + 4)
                        Houses.slot(spot.x, spot.z, spot.level, spot.layer).also { house.hotspots[it] = spot }
                    }
                    server.onTick { server.world.teleport(victim, rx + 4, rz + 1, House.GROUND) }
                    other.await("off the floor") { other.position?.takeIf { it == Coord(rx + 4, rz + 1, House.GROUND) } }
                    val said = client.messages().size
                    client.locOp(OAK_LEVER, rx + 5, rz + 5, Oubliette.PULL)
                    client.await("nothing happens") { client.messages().drop(said).firstOrNull { it.text == "[construction_oubliette.nothing_happens]" } }
                    assertTrue(!server.onTick { server.world.houseOubliette.holds(player) }, "the owner isn't held")
                    server.onTick { server.world.houses.houseAt(rx, rz)!!.hotspots.remove(floor) }
                    assertTrue(!server.onTick { server.world.houseOubliette.holds(victim) })
                    // Free at once, and with no spell-freeze left behind (Codex review on #1124).
                    assertEquals(0, server.onTick { victim.freezeTicks })
                    other.walk(rx + 4, rz + 1)
                    other.await("walked off") { other.position?.takeIf { it == Coord(rx + 4, rz + 1, House.GROUND) } }
                }
            }
        }
    }

    @Test
    fun `a magic cage is one loc over the floor, and the next pull lets go, drops into the oubliette or expels from the house`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("vala").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("vala")!!
                val hx = House.STARTER_X + 1
                val hz = House.STARTER_Z
                server.onTick {
                    player.house!!.rooms += HouseRoom(RoomType.THRONE_ROOM, hx, hz, built = hashMapOf(LEVER_SPACE to OAK_LEVER, THRONE_FLOOR_SPACE to Oubliette.GREATER_CAGE))
                    player.house!!.rooms += HouseRoom(RoomType.OUBLIETTE, hx, hz, House.DUNGEON, built = hashMapOf(PIT_MIDDLE_SPACE to OUBLIETTE_SPIKES))
                }
                client.await("the rooms") { if (player.house!!.room(hx, hz, House.DUNGEON) != null) Unit else null }
                client.tele(OUTSIDE.x, OUTSIDE.z)
                client.locOp(House.RIMMINGTON_PORTAL, PORTAL_X, PORTAL_Z, House.ENTER)
                client.menu("construction.enter_house", "construction.enter_building", "construction.enter_friend", "construction.enter_nothing")
                client.chooseOption(1)
                val at = client.await("the house") { client.position?.takeIf { it.x >= 6400 && it.level == House.GROUND } }
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + (hx shl 3)
                val rz = instance.baseZ + (hz shl 3)
                fun idsAt(x: Int, z: Int, level: Int = House.GROUND) = server.world.locs.at(x, z, level).map { it.id }
                val floor = listOf(rx + 3 to rz + 3, rx + 3 to rz + 4, rx + 4 to rz + 3, rx + 4 to rz + 4)
                fun cages() = server.onTick { floor.map { (x, z) -> idsAt(x, z).count { it in Oubliette.MAGIC_CAGES } } }

                // One loc, on the south-west floor space, as the house is furnished and as the cage is built in place
                // (Codex review on #1124).
                assertEquals(listOf(1, 0, 0, 0), cages())
                server.onTick {
                    val house = assertNotNull(server.world.houses.houseAt(rx, rz))
                    val room = player.house!!.room(hx, hz)!!
                    room.built[THRONE_FLOOR_SPACE] = Oubliette.LESSER_CAGE
                    server.world.furniture.redraw(house, room, THRONE_FLOOR_SPACE)
                }
                assertEquals(listOf(1, 0, 0, 0), cages())
                assertTrue(server.onTick { Oubliette.LESSER_CAGE in idsAt(rx + 3, rz + 3) })
                client.command("tele ${rx + 5} ${rz + 4} 1")
                client.await("by the lever") { client.position?.takeIf { it == Coord(rx + 5, rz + 4, House.GROUND) } }

                server.login("rook").use { other ->
                    other.ready()
                    val victim = server.world.playerNamed("rook")!!
                    fun stand(x: Int, z: Int) {
                        server.onTick { server.world.teleport(victim, x, z, House.GROUND) }
                        other.await("on the floor") { other.position?.takeIf { it == Coord(x, z, House.GROUND) } }
                    }
                    fun pull() = client.locOp(OAK_LEVER, rx + 5, rz + 5, Oubliette.PULL)
                    var seen = 0
                    fun awaitMessage(text: String) = other.await(text) { other.messages().drop(seen).firstOrNull { it.text == text } }.also { seen = other.messages().size }

                    // The lesser circle: caught, and rooted at once; the next Pull asks, and Release lets them go.
                    stand(rx + 4, rz + 4)
                    pull()
                    awaitMessage("[construction_oubliette.caught]")
                    assertTrue(server.onTick { server.world.houseOubliette.holds(victim) && victim.rootedTicks > 0 })
                    pull()
                    client.menu("construction_oubliette.cage_release", "construction_oubliette.cage_drop", "construction_oubliette.cage_nothing")
                    client.chooseOption(1)
                    awaitMessage("[construction_oubliette.released]")
                    assertEquals(Coord(rx + 4, rz + 4, House.GROUND), other.position)

                    // Caught again, and Drop into oubliette: down onto the same tile below.
                    pull()
                    awaitMessage("[construction_oubliette.caught]")
                    pull()
                    client.menu("construction_oubliette.cage_release", "construction_oubliette.cage_drop", "construction_oubliette.cage_nothing")
                    client.chooseOption(2)
                    other.await("dropped") { other.position?.takeIf { it == Coord(rx + 4, rz + 4, House.DUNGEON) } }
                    assertTrue(!server.onTick { server.world.houseOubliette.holds(victim) })

                    // The greater circle adds Expel from house: out by the house's exit.
                    server.onTick {
                        val house = assertNotNull(server.world.houses.houseAt(rx, rz))
                        val room = player.house!!.room(hx, hz)!!
                        room.built[THRONE_FLOOR_SPACE] = Oubliette.GREATER_CAGE
                        server.world.furniture.redraw(house, room, THRONE_FLOOR_SPACE)
                    }
                    stand(rx + 3, rz + 4)
                    pull()
                    awaitMessage("[construction_oubliette.caught]")
                    pull()
                    client.menu("construction_oubliette.cage_release", "construction_oubliette.cage_drop", "construction_oubliette.cage_expel", "construction_oubliette.cage_nothing")
                    client.chooseOption(3)
                    other.await("expelled") { other.position?.takeIf { it.x < 6400 && it.level == 0 } }
                    assertTrue(!server.onTick { server.world.houseOubliette.holds(victim) })
                }
            }
        }
    }

    @Test
    fun `the treasure takes its owner's coins up to the chest's limit five minutes apart, and opens once the guardian is dead`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ines").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("ines")!!
                val hx = House.STARTER_X + 1
                val hz = House.STARTER_Z
                server.onTick {
                    player.house!!.rooms += HouseRoom(RoomType.TREASURE_ROOM, hx, hz, House.DUNGEON, built = hashMapOf(TREASURE_SPACE to OAK_CHEST, MONSTER_SPACE to TREASURE_DEMON))
                }
                client.await("the room") { if (player.house!!.room(hx, hz, House.DUNGEON) != null) Unit else null }
                client.tele(OUTSIDE.x, OUTSIDE.z)
                client.locOp(House.RIMMINGTON_PORTAL, PORTAL_X, PORTAL_Z, House.ENTER)
                client.menu("construction.enter_house", "construction.enter_building", "construction.enter_friend", "construction.enter_nothing")
                client.chooseOption(1)
                val at = client.await("the house") { client.position?.takeIf { it.x >= 6400 && it.level == House.GROUND } }
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val rx = instance.baseX + (hx shl 3)
                val rz = instance.baseZ + (hz shl 3)

                // The demon stands as its monster.
                val demon = assertNotNull(server.onTick { server.world.npcs.all.firstOrNull { it.type.id == TREASURE_DEMON_NPC } })
                assertEquals(Triple(rx + 3, rz + 3, House.DUNGEON), Triple(demon.x, demon.z, demon.level))
                client.command("tele ${rx + 2} ${rz + 5} 0")
                client.await("by the chest") { client.position?.takeIf { it == Coord(rx + 2, rz + 5, House.DUNGEON) } }
                client.command("item ${EstateAgent.COINS} 25000")
                client.await("the coins") { if (client.count(EstateAgent.COINS) >= 25_000) Unit else null }
                val before = client.count(EstateAgent.COINS)

                // Coins go in up to the oak chest's 20,000, kept with the room; more must wait five minutes.
                client.locTarget(OAK_CHEST, rx + 2, rz + 6, InventoryTab.INTERFACE, InventoryTab.ITEMS, client.slotOf(EstateAgent.COINS), EstateAgent.COINS)
                client.await("deposited") { client.messages().firstOrNull { it.text == "[construction_treasure_room.deposited coins=20000 total=20000]" } }
                assertEquals(before - 20_000, client.count(EstateAgent.COINS))
                val saved = server.onTick { osrsps.game.skill.construction.HouseSaves.fromJson(osrsps.game.skill.construction.HouseSaves.toJson(player.house!!)) }
                assertEquals(20_000, server.world.treasureRoom.held(saved))
                client.locTarget(OAK_CHEST, rx + 2, rz + 6, InventoryTab.INTERFACE, InventoryTab.ITEMS, client.slotOf(EstateAgent.COINS), EstateAgent.COINS)
                client.await("too soon") { client.messages().firstOrNull { it.text == "[construction_treasure_room.too_soon]" } }

                // The amount is the house's, never among a room's furniture, where a scan would read it as a loc (Codex review on #1125).
                assertTrue(server.onTick { player.house!!.rooms.none { it.built.containsValue(20_000) } })

                server.login("rook").use { other ->
                    other.ready()
                    val guest = server.world.playerNamed("rook")!!
                    server.onTick { server.world.teleport(guest, rx + 2, rz + 5, House.DUNGEON) }
                    other.await("by the chest") { other.position?.takeIf { it == Coord(rx + 2, rz + 5, House.DUNGEON) } }
                    var seen = 0
                    fun awaitMessage(text: String) = other.await(text) { other.messages().drop(seen).firstOrNull { it.text == text } }.also { seen = other.messages().size }

                    // While the demon lives a guest can neither open the chest nor search it once the owner has.
                    other.locOp(OAK_CHEST, rx + 2, rz + 6, TreasureRoom.OPEN)
                    awaitMessage("[construction_treasure_room.guarded]")
                    client.locOp(OAK_CHEST, rx + 2, rz + 6, TreasureRoom.OPEN)
                    client.await("the chest open") { if (server.world.locs.at(rx + 2, rz + 6, House.DUNGEON).any { it.id == OAK_CHEST + 1 }) Unit else null }
                    // Lured out of the room, it still guards its chest (Codex review on #1125).
                    server.onTick { demon.x = rx - 2 }
                    other.locOp(OAK_CHEST + 1, rx + 2, rz + 6, TreasureRoom.SEARCH)
                    awaitMessage("[construction_treasure_room.guarded]")
                    assertEquals(20_000, server.onTick { server.world.treasureRoom.held(player.house!!) })

                    // With the demon dead, the guest's Search takes the treasure.
                    server.onTick { server.world.meleeCombat.statusHit(demon, 79, osrsps.game.combat.HitsplatType.DAMAGE_OTHER) }
                    client.await("the demon dead") { if (server.onTick { server.world.npcs.all.none { it.type.id == TREASURE_DEMON_NPC && !it.dead } }) Unit else null }
                    other.locOp(OAK_CHEST + 1, rx + 2, rz + 6, TreasureRoom.SEARCH)
                    awaitMessage("[construction_treasure_room.won coins=20000]")
                    other.await("the coins") { if (other.count(EstateAgent.COINS) == 20_000) Unit else null }
                }
                assertEquals(0, server.onTick { server.world.treasureRoom.held(player.house!!) })
            }
        }
    }

    @Test
    fun `a boxing ring is built over its whole space, its rope climbed both ways, and the rack's gloves stay in the house`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("lena").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("lena")!!
                player.house!!.rooms += HouseRoom(RoomType.COMBAT_ROOM, House.STARTER_X + 1, House.STARTER_Z + 1)
                client.command("setlevel construction 34")
                for (obj in listOf(HAMMER, SAW)) client.command("item $obj 1")
                client.command("item $OAK_PLANK 8")
                client.command("item $BOLT_OF_CLOTH 4")
                client.await("the materials") { if (client.count(OAK_PLANK) == 8 && client.count(BOLT_OF_CLOTH) == 4) Unit else null }
                val xp = client.await("level 34") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 34 } }.xp
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val cx = instance.baseX + ((House.STARTER_X + 1) shl 3)
                val cz = instance.baseZ + ((House.STARTER_Z + 1) shl 3)
                fun build(id: Int, x: Int, z: Int) {
                    client.locOp(id, x, z, House.BUILD)
                    client.await("the creation menu on $id") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                    client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 1)
                }

                // Built from the rope's space, the ring puts its rope there and its mat on the floor inside.
                build(RING_WALL_SPACE, cx + 2, cz + 3)
                client.await("the rope") { if (client.shown(BOXING_ROPE, cx + 2, cz + 3)) Unit else null }
                client.await("the mat") { if (client.shown(BOXING_MAT, cx + 3, cz + 3)) Unit else null }
                client.await("its XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 420 } }
                build(STORAGE_SPACE, cx + 5, cz + 6)
                client.await("the glove rack") { if (client.shown(GLOVE_RACK, cx + 5, cz + 6)) Unit else null }
                client.await("its XP") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.xp == xp + 540 } }
                assertEquals(listOf(0, 0), listOf(client.count(OAK_PLANK), client.count(BOLT_OF_CLOTH)))
                val room = player.house!!.room(House.STARTER_X + 1, House.STARTER_Z + 1)!!
                // Every tile kind of the ring space takes its part, the pedestals' and the beam's own walls none.
                assertEquals(listOf(BOXING_ROPE, BOXING_MAT, GLOVE_RACK), listOf(RING_WALL_SPACE, RING_FLOOR_SPACE, STORAGE_SPACE).map { room.built[it] })
                assertEquals(BOXING_BLUE_CORNER, room.built[RING_BLUE_CORNER_SPACE])
                assertTrue(PEDESTAL_WALL_SPACE !in room.built)

                // The rack's Search: the red gloves, worn.
                client.locOp(GLOVE_RACK, cx + 5, cz + 6, Kitchen.SEARCH)
                client.await("the rack's box") { if (Chatbox.SKILLMULTI in client.openInterfaces()) Unit else null }
                client.resumePause(Chatbox.SKILLMULTI, Chatbox.SKILLMULTI_FIRST_ITEM, 1)
                val slot = client.await("the red gloves") { client.inventory(Inventory.INV).indexOfFirst { it?.id == CombatRoom.RED_GLOVES }.takeIf { it >= 0 } }
                client.ifButton(InventoryTab.INTERFACE, InventoryTab.ITEMS, WEAR_OP, slot, CombatRoom.RED_GLOVES)
                client.await("the gloves worn") { client.inventory(Inventory.WORN).getOrNull(WearPos.WEAPON)?.takeIf { it.id == CombatRoom.RED_GLOVES } }

                // Over the rope into the ring and back out, from whichever side.
                client.command("tele ${cx + 2} ${cz + 3} ${House.GROUND}")
                client.await("beside the rope") { client.position?.takeIf { it == Coord(cx + 2, cz + 3, House.GROUND) } }
                client.locOp(BOXING_ROPE, cx + 2, cz + 3, CombatRoom.CROSS)
                client.await("in the ring") { client.position?.takeIf { it == Coord(cx + 3, cz + 3, House.GROUND) } }
                client.locOp(BOXING_ROPE, cx + 2, cz + 3, CombatRoom.CROSS)
                client.await("out of the ring") { client.position?.takeIf { it == Coord(cx + 2, cz + 3, House.GROUND) } }
                // A corner post too, from its own tile and back from the diagonal one (Codex review on #991).
                client.await("the corner post") { if (client.shown(BOXING_CORNER, cx + 2, cz + 1)) Unit else null }
                client.command("tele ${cx + 2} ${cz + 1} ${House.GROUND}")
                client.await("at the corner") { client.position?.takeIf { it == Coord(cx + 2, cz + 1, House.GROUND) } }
                client.locOp(BOXING_CORNER, cx + 2, cz + 1, CombatRoom.CROSS)
                client.await("in at the corner") { client.position?.takeIf { it == Coord(cx + 3, cz + 2, House.GROUND) } }
                client.locOp(BOXING_CORNER, cx + 2, cz + 1, CombatRoom.CROSS)
                client.await("out at the corner") { client.position?.takeIf { it == Coord(cx + 2, cz + 1, House.GROUND) } }
                // And stays out: a walk round to the post's own tile would climb straight back in.
                client.awaitTicks(CombatRoom.CROSS_TICKS + 3)
                assertEquals(Coord(cx + 2, cz + 1, House.GROUND), client.position)

                // A save from inside leaves the worn gloves behind; leaving takes them.
                assertTrue(server.world.snapshot(player).equipment.values.none { it.id == CombatRoom.RED_GLOVES })
                client.tele(OUTSIDE.x, OUTSIDE.z)
                client.await("the gloves gone") { if (client.inventory(Inventory.WORN).none { it?.id == CombatRoom.RED_GLOVES }) Unit else null }
            }
        }
    }

    @Test
    fun `the ranging pedestals' magic barrier is walked through both ways`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("mira").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("mira")!!
                // A combat room with the ranging pedestals already in it: its barriers on the "ranging" walls.
                val room = HouseRoom(RoomType.COMBAT_ROOM, House.STARTER_X + 1, House.STARTER_Z + 1)
                val pedestals = FurnitureBuilds.BUILDS.getValue(PEDESTALS_ROW)
                for (id in FurnitureBuilds.siblings(PEDESTAL_WALL_SPACE)) {
                    val loc = pedestals.locFor(FurnitureBuilds.HOTSPOTS.getValue(id).variant)
                    if (loc != FurnitureBuilds.NONE) room.built[id] = loc
                }
                player.house!!.rooms += room
                val at = client.goIn(House.HOME)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val cx = instance.baseX + ((House.STARTER_X + 1) shl 3)
                val cz = instance.baseZ + ((House.STARTER_Z + 1) shl 3)
                client.await("the barrier") { if (client.shown(BARRIER, cx + 5, cz + 5)) Unit else null }
                client.command("tele ${cx + 4} ${cz + 5} ${House.GROUND}")
                client.await("beside the barrier") { client.position?.takeIf { it == Coord(cx + 4, cz + 5, House.GROUND) } }
                client.locOp(BARRIER, cx + 5, cz + 5, CombatRoom.CROSS)
                client.await("through it") { client.position?.takeIf { it == Coord(cx + 5, cz + 5, House.GROUND) } }
                client.locOp(BARRIER, cx + 5, cz + 5, CombatRoom.CROSS)
                client.await("back through it") { client.position?.takeIf { it == Coord(cx + 4, cz + 5, House.GROUND) } }
            }
        }
    }

    @Test
    fun `a combat dummy is attached and detached, Remove waits for Detach, and removing its room takes it away`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("nell").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("nell")!!
                // A combat room east of the parlour with a combat dummy already in it.
                val room = HouseRoom(RoomType.COMBAT_ROOM, House.STARTER_X + 1, House.STARTER_Z + 1)
                room.built[DUMMY_SPACE] = COMBAT_DUMMY
                player.house!!.rooms += room
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val house = assertNotNull(server.world.houses.houseAt(at.x, at.z))
                val cx = instance.baseX + ((House.STARTER_X + 1) shl 3)
                val cz = instance.baseZ + ((House.STARTER_Z + 1) shl 3)
                val px = cx - 8
                fun dummy() = server.world.npcs.all.firstOrNull { it.type.id == DUMMY_NPC && it.x == cx + 2 && it.z == cz + 6 }
                client.await("the dummy") { if (client.shown(COMBAT_DUMMY, cx + 2, cz + 6)) Unit else null }

                // Attach: the loc gives way to the dummy NPC on its tile.
                client.locOp(COMBAT_DUMMY, cx + 2, cz + 6, CombatRoom.ATTACH)
                val npc = client.await("the dummy attached") { dummy() }
                client.await("the loc gone") { if (!client.shown(COMBAT_DUMMY, cx + 2, cz + 6)) Unit else null }
                assertTrue(server.world.combat.dummy(npc))
                assertEquals(1, house.dummies.size)

                // Remove on it waits for Detach; Detach puts the loc back.
                client.npcOp(npc.index, CombatRoom.NPC_REMOVE)
                client.await("detach first") { client.messages().firstOrNull { it.text == "[construction.dummy_detach_first]" } }
                assertEquals(COMBAT_DUMMY, player.house!!.room(House.STARTER_X + 1, House.STARTER_Z + 1)!!.built[DUMMY_SPACE])
                client.npcOp(npc.index, CombatRoom.DETACH)
                client.await("the loc back") { if (client.shown(COMBAT_DUMMY, cx + 2, cz + 6)) Unit else null }
                assertNull(dummy())
                assertTrue(house.dummies.isEmpty())

                // Attached again, then the room removed: the dummy goes with it.
                client.locOp(COMBAT_DUMMY, cx + 2, cz + 6, CombatRoom.ATTACH)
                client.await("attached again") { dummy() }
                client.command("tele ${px + 6} ${cz + 3} ${House.GROUND}")
                client.await("beside the parlour's east door") { client.position?.takeIf { it == Coord(px + 6, cz + 3, House.GROUND) } }
                client.locOp(House.DOOR_HOTSPOT_LEFT, px + 7, cz + 3, House.BUILD)
                client.menu("construction.remove_yes", "construction.remove_no")
                client.chooseOption(1)
                client.await("the room gone") { if (player.house!!.room(House.STARTER_X + 1, House.STARTER_Z + 1) == null) Unit else null }
                assertNull(dummy())
                assertTrue(house.dummies.isEmpty())
            }
        }
    }

    @Test
    fun `the undead combat dummies count as any Slayer task for a Slayer helmet, and the plain one doesn't`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("rue").use { client ->
                client.ready()
                val player = server.world.playerNamed("rue")!!
                val slayer = server.world.slayer
                fun npc(type: NpcType) = Npc(0, NpcSpawn(type, 0, 0, source = "test", respawns = false))
                // No task at all.
                assertNull(slayer.task(player))
                assertEquals(SlayerHelm.NONE, slayer.helm(player, npc(undeadDummyNpc)), "no helmet, no bonus")
                player.equipment[WearPos.HEAD] = InvObj(SLAYER_HELMET, 1)
                assertEquals(SlayerHelm.MELEE, slayer.helm(player, npc(undeadDummyNpc)))
                assertEquals(SlayerHelm.MELEE, slayer.helm(player, npc(ornateDummyNpc)))
                assertEquals(SlayerHelm.NONE, slayer.helm(player, npc(dummyNpc)))
                player.equipment[WearPos.HEAD] = InvObj(SLAYER_HELMET_I, 1)
                assertEquals(SlayerHelm.IMBUED, slayer.helm(player, npc(undeadDummyNpc)))
                assertEquals(SlayerHelm.IMBUED, slayer.helm(player, npc(ornateDummyNpc)))
                assertEquals(SlayerHelm.NONE, slayer.helm(player, npc(dummyNpc)))
            }
        }
    }

    @Test
    fun `an attack stone is set up, never fights back, chips as it goes down, pays 2,5 percent XP and none for Hitpoints, and the most damage wins`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ola").use { a ->
                server.login("pia").use { b ->
                a.ready()
                b.ready()
                a.buyHouse()
                val ola = server.world.playerNamed("ola")!!
                val pia = server.world.playerNamed("pia")!!
                val at = a.goIn(House.HOME)
                // A clay attack stone beside her in the garden, built there as far as the house knows (the games room's
                // stone space isn't in this fixture).
                val clay = GamesRoom.Stone.CLAY.loc
                server.onTick {
                    ola.house!!.room(House.STARTER_X, House.STARTER_Z)!!.built[-1] = clay
                    server.world.locs.add(ZoneLoc(clay, LocShape.CENTREPIECE_STRAIGHT, 0, at.x + 1, at.z, House.GROUND))
                }
                a.await("the stone") { if (a.shown(clay, at.x + 1, at.z)) Unit else null }
                for (c in listOf(a, b)) {
                    c.commandReply("setlevel attack 99") { true }
                    c.commandReply("setlevel strength 99") { true }
                }
                a.commandReply("sure max") { it.startsWith("Your attacks") }
                server.onTick {
                    pia.sureHits = true
                    pia.sureMaxHits = true
                }
                // pia is brought in on the stone's other side (guests come with step CON11).
                b.command("tele ${at.x + 2} ${at.z} ${House.GROUND}")
                b.await("pia in the garden") { b.position?.takeIf { it == Coord(at.x + 2, at.z, House.GROUND) } }

                // Set-up: the loc gives way to the combat stone, 40 hitpoints, on its tile.
                a.locOp(clay, at.x + 1, at.z, GamesRoom.SET_UP)
                val stone = a.await("the combat stone") { server.world.npcs.all.firstOrNull { it.spawn.type.id == CLAY_STONE_NPC && it.x == at.x + 1 && it.z == at.z } }
                assertEquals(40, stone.maxHitpoints)
                a.await("the loc gone") { if (!a.shown(clay, at.x + 1, at.z)) Unit else null }

                // Both hit it until it breaks: it never hits back, it chips on the way, and the XP is 2.5% with none for
                // Hitpoints. ola's fight doesn't lock pia out (Codex review on #1051).
                val hp = ola.hitpoints
                val hpXp = ola.skills.xp(Skill.HITPOINTS)
                val piaHpXp = pia.skills.xp(Skill.HITPOINTS)
                val combatXp = listOf(Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE).sumOf { ola.skills.xp(it) + pia.skills.xp(it) }
                var chipped = false
                a.npcOp(stone.index, 2)
                a.await("ola's first hit") { Unit.takeIf { stone.hitpoints < 40 } }
                b.await("the stone in view") { b.npcs().takeIf { n -> n.any { it.index == stone.index } } }
                b.npcOp(stone.index, 2)
                a.await("the win", timeoutMillis = 60_000) {
                    if ((stone.transformedTo?.id ?: CLAY_STONE_NPC) != CLAY_STONE_NPC) chipped = true
                    a.messages().firstOrNull { it.text.startsWith("[construction.stone_winner") }
                }
                // Everyone who hit it is told: pia landed hits on it too.
                b.await("pia told") { b.messages().firstOrNull { it.text.startsWith("[construction.stone_winner") } }
                assertTrue(chipped, "a chip came off")
                assertEquals(hp, ola.hitpoints)
                assertEquals(hpXp, ola.skills.xp(Skill.HITPOINTS))
                assertEquals(piaHpXp, pia.skills.xp(Skill.HITPOINTS))
                // 2.5% of the 40 damage dealt is 1 XP, shared between them here, not 2.5% of the usual 160 (Codex review on #1051).
                val gained = listOf(Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE).sumOf { ola.skills.xp(it) + pia.skills.xp(it) } - combatXp
                assertTrue(gained in 0..1, "combat XP $gained")
                // The stone is back on its place.
                a.await("the stone back") { if (a.shown(clay, at.x + 1, at.z)) Unit else null }

                // Set up again and killed with no damage kept (::kill): it still comes back (R68B-1).
                a.locOp(clay, at.x + 1, at.z, GamesRoom.SET_UP)
                val again = a.await("the stone again") { server.world.npcs.all.firstOrNull { it.spawn.type.id == CLAY_STONE_NPC && it.x == at.x + 1 && it.z == at.z && !it.dead } }
                a.commandReply("kill ${again.index}") { true }
                a.await("back after ::kill", timeoutMillis = 20_000) { if (a.shown(clay, at.x + 1, at.z)) Unit else null }
                }
            }
        }
    }

    @Test
    fun `the dartboard takes ten darts and the archery target ten arrows, used up, for 7,5 and 10 Ranged XP a hit`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ola").use { a ->
                a.ready()
                a.buyHouse()
                val ola = server.world.playerNamed("ola")!!
                val at = a.goIn(House.HOME)
                // The dartboard and archery target beside her in the garden (the games room's space isn't in this fixture).
                server.onTick {
                    server.world.locs.add(ZoneLoc(GamesRoom.DARTBOARD, LocShape.CENTREPIECE_STRAIGHT, 0, at.x + 1, at.z, House.GROUND))
                    server.world.locs.add(ZoneLoc(GamesRoom.ARCHERY_TARGET, LocShape.CENTREPIECE_STRAIGHT, 0, at.x - 1, at.z, House.GROUND))
                }
                a.commandReply("setlevel ranged 99") { true }

                // Nothing wielded: the dartboard refuses.
                a.locOp(GamesRoom.DARTBOARD, at.x + 1, at.z, GamesRoom.RANGING_OP)
                a.await("the weapon refusal") { a.messages().firstOrNull { it.text == "[construction.dartboard_weapon]" } }

                // Twelve darts: ten thrown and used up, 7.5 XP a hit, then the score.
                server.onTick { ola.equipment[WearPos.WEAPON] = InvObj(BRONZE_DART, 12) }
                var before = ola.skills.xp(Skill.RANGED)
                a.locOp(GamesRoom.DARTBOARD, at.x + 1, at.z, GamesRoom.RANGING_OP)
                a.await("the darts' score", timeoutMillis = 60_000) { a.messages().firstOrNull { it.text.startsWith("[construction.ranging_score") } }
                assertEquals(2, ola.equipment[WearPos.WEAPON]?.count)
                assertTrue(ola.skills.xp(Skill.RANGED) - before in 7..75, "darts XP")

                // A bow without arrows: refused; with fifteen, ten shot and used up, 10 XP a hit.
                server.onTick { ola.equipment[WearPos.WEAPON] = InvObj(SHORTBOW, 1) }
                a.locOp(GamesRoom.ARCHERY_TARGET, at.x - 1, at.z, GamesRoom.RANGING_OP)
                a.await("the ammo refusal") { a.messages().firstOrNull { it.text == "[construction.archery_ammo]" } }
                server.onTick { ola.equipment[WearPos.AMMO] = InvObj(BRONZE_ARROW, 15) }
                before = ola.skills.xp(Skill.RANGED)
                val scores = a.messages().count { it.text.startsWith("[construction.ranging_score") }
                a.locOp(GamesRoom.ARCHERY_TARGET, at.x - 1, at.z, GamesRoom.RANGING_OP)
                a.await("the arrows' score", timeoutMillis = 60_000) { Unit.takeIf { a.messages().count { it.text.startsWith("[construction.ranging_score") } > scores } }
                assertEquals(5, ola.equipment[WearPos.AMMO]?.count)
                val gained = ola.skills.xp(Skill.RANGED) - before
                assertTrue(gained in 10..100 && gained % 10 == 0, "archery XP $gained")
            }
        }
    }

    @Test
    fun `the elemental sphere changes a staff or battlestaff for runes but not a mystic staff, and a telescope is looked through`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ola").use { a ->
                a.ready()
                a.buyHouse()
                val ola = server.world.playerNamed("ola")!!
                val at = a.goIn(House.HOME)
                // An elemental sphere and a mahogany telescope beside her in the garden (the study isn't in this fixture).
                server.onTick {
                    server.world.locs.add(ZoneLoc(ELEMENTAL_SPHERE, LocShape.CENTREPIECE_STRAIGHT, 0, at.x + 1, at.z, House.GROUND))
                    server.world.locs.add(ZoneLoc(MAHOGANY_TELESCOPE, LocShape.CENTREPIECE_STRAIGHT, 0, at.x - 1, at.z, House.GROUND))
                    ola.inventory.add(server.world.objTypes[AIR_STAFF]!!, 1)
                    ola.inventory.add(server.world.objTypes[AIR_BATTLESTAFF]!!, 1)
                    ola.inventory.add(server.world.objTypes[MYSTIC_AIR_STAFF]!!, 1)
                }
                a.await("the staves") { a.slotOf(MYSTIC_AIR_STAFF).takeIf { it >= 0 } }

                // A mystic staff is beyond the elemental sphere.
                a.locTarget(ELEMENTAL_SPHERE, at.x + 1, at.z, InventoryTab.INTERFACE, InventoryTab.ITEMS, a.slotOf(MYSTIC_AIR_STAFF), MYSTIC_AIR_STAFF)
                a.await("the staff refusal") { a.messages().firstOrNull { it.text == "[construction.crystal_ball_staff]" } }

                // A staff is changed free: the menu offers the other three elements, fire last.
                a.locTarget(ELEMENTAL_SPHERE, at.x + 1, at.z, InventoryTab.INTERFACE, InventoryTab.ITEMS, a.slotOf(AIR_STAFF), AIR_STAFF)
                a.menu("construction.crystal_ball_water", "construction.crystal_ball_earth", "construction.crystal_ball_fire")
                a.chooseOption(3)
                a.await("the fire staff") { Unit.takeIf { a.count(FIRE_STAFF) == 1 && a.count(AIR_STAFF) == 0 } }

                // A battlestaff needs 100 runes of the new element: refused without, changed with them taken.
                a.locTarget(ELEMENTAL_SPHERE, at.x + 1, at.z, InventoryTab.INTERFACE, InventoryTab.ITEMS, a.slotOf(AIR_BATTLESTAFF), AIR_BATTLESTAFF)
                a.menu("construction.crystal_ball_water", "construction.crystal_ball_earth", "construction.crystal_ball_fire")
                a.chooseOption(3)
                a.await("the runes refusal") { a.messages().firstOrNull { it.text.startsWith("[construction.crystal_ball_runes") } }
                assertEquals(1, a.count(AIR_BATTLESTAFF))
                server.onTick { ola.inventory.add(server.world.objTypes[FIRE_RUNE]!!, 150) }
                a.await("the runes") { Unit.takeIf { a.count(FIRE_RUNE) == 150 } }
                a.locTarget(ELEMENTAL_SPHERE, at.x + 1, at.z, InventoryTab.INTERFACE, InventoryTab.ITEMS, a.slotOf(AIR_BATTLESTAFF), AIR_BATTLESTAFF)
                a.menu("construction.crystal_ball_water", "construction.crystal_ball_earth", "construction.crystal_ball_fire")
                a.chooseOption(3)
                a.await("the fire battlestaff") { Unit.takeIf { a.count(FIRE_BATTLESTAFF) == 1 && a.count(AIR_BATTLESTAFF) == 0 } }
                assertEquals(50, a.count(FIRE_RUNE))

                // Observe on the telescope shows what it sees in a message box.
                a.locOp(MAHOGANY_TELESCOPE, at.x - 1, at.z, Study.OBSERVE)
                a.awaitDialogue("the telescope's view") { it is DialogueView.Message }
            }
        }
    }

    @Test
    fun `a teak eagle lectern makes the teleport tablets it has, from soft clay and the spell's runes, for the spell's XP, and Create-last makes them again`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ola").use { a ->
                a.ready()
                a.buyHouse()
                val ola = server.world.playerNamed("ola")!!
                val at = a.goIn(House.HOME)
                // A teak eagle lectern beside her in the garden (the study isn't in this fixture).
                server.onTick { server.world.locs.add(ZoneLoc(TEAK_EAGLE_LECTERN, LocShape.CENTREPIECE_STRAIGHT, 0, at.x + 1, at.z, House.GROUND)) }
                a.commandReply("setlevel magic 40") { true }

                // Study: the Make-X box shows Varrock, Lumbridge, Falador and Camelot, Kourend Castle and Ardougne.
                a.locOp(TEAK_EAGLE_LECTERN, at.x + 1, at.z, Study.STUDY)
                val box = a.await("the Make-X box") { a.clientScripts().lastOrNull { it.id == Chatbox.SKILLMULTI_SETUP_SCRIPT } }
                val shown = listOf(TeleportObjs.VARROCK_TABLET, TeleportObjs.LUMBRIDGE_TABLET, TeleportObjs.FALADOR_TABLET, TeleportObjs.CAMELOT_TABLET, TeleportObjs.KOUREND_TABLET, TeleportObjs.ARDOUGNE_TABLET)
                for (id in shown) assertTrue(id in box.args, "the box shows $id: ${box.args}")
                assertTrue(TeleportObjs.WATCHTOWER_TABLET !in box.args, "no Watchtower tablet on a teak eagle lectern")
                // Without soft clay: refused.
                a.resumePause(Chatbox.SKILLMULTI, Chatbox.SKILLMULTI_FIRST_ITEM, 1)
                a.await("the clay refusal") { a.messages().firstOrNull { it.text == "[construction.lectern_clay]" } }

                // Three clay and the runes for two Varrock tablets: two made, 35 XP each, then the runes run out.
                server.onTick {
                    ola.inventory.add(server.world.objTypes[Study.SOFT_CLAY]!!, 3)
                    ola.inventory.add(server.world.objTypes[TeleportObjs.LAW]!!, 2)
                    ola.inventory.add(server.world.objTypes[TeleportObjs.AIR]!!, 6)
                    ola.inventory.add(server.world.objTypes[TeleportObjs.FIRE]!!, 2)
                }
                a.await("the clay") { Unit.takeIf { a.count(Study.SOFT_CLAY) == 3 } }
                val before = ola.skills.xp(Skill.MAGIC)
                val boxes = a.clientScripts().count { it.id == Chatbox.SKILLMULTI_SETUP_SCRIPT }
                a.locOp(TEAK_EAGLE_LECTERN, at.x + 1, at.z, Study.STUDY)
                a.await("the Make-X box again") { Unit.takeIf { a.clientScripts().count { it.id == Chatbox.SKILLMULTI_SETUP_SCRIPT } > boxes } }
                a.resumePause(Chatbox.SKILLMULTI, Chatbox.SKILLMULTI_FIRST_ITEM, 3)
                a.await("the runes refusal", timeoutMillis = 30_000) { a.messages().firstOrNull { it.text == "[construction.lectern_runes]" } }
                assertEquals(2, a.count(TeleportObjs.VARROCK_TABLET))
                assertEquals(1, a.count(Study.SOFT_CLAY))
                assertEquals(0, a.count(TeleportObjs.LAW))
                assertEquals(70, ola.skills.xp(Skill.MAGIC) - before)

                // Create-last: Varrock again.
                server.onTick {
                    ola.inventory.add(server.world.objTypes[TeleportObjs.AIR]!!, 3)
                    ola.inventory.add(server.world.objTypes[TeleportObjs.LAW]!!, 1)
                    ola.inventory.add(server.world.objTypes[TeleportObjs.FIRE]!!, 1)
                }
                a.await("the law rune") { Unit.takeIf { a.count(TeleportObjs.LAW) == 1 } }
                val clayRefusals = a.messages().count { it.text == "[construction.lectern_clay]" }
                a.locOp(TEAK_EAGLE_LECTERN, at.x + 1, at.z, Study.CREATE_LAST)
                // One made (3 asked for last time), then the clay runs out.
                a.await("the clay running out", timeoutMillis = 30_000) { Unit.takeIf { a.messages().count { it.text == "[construction.lectern_clay]" } > clayRefusals } }
                assertEquals(3, a.count(TeleportObjs.VARROCK_TABLET))
                assertEquals(0, a.count(Study.SOFT_CLAY))

                // Camelot needs Magic 45.
                server.onTick { ola.inventory.add(server.world.objTypes[Study.SOFT_CLAY]!!, 1) }
                val boxes2 = a.clientScripts().count { it.id == Chatbox.SKILLMULTI_SETUP_SCRIPT }
                a.locOp(TEAK_EAGLE_LECTERN, at.x + 1, at.z, Study.STUDY)
                a.await("the Make-X box a third time") { Unit.takeIf { a.clientScripts().count { it.id == Chatbox.SKILLMULTI_SETUP_SCRIPT } > boxes2 } }
                a.resumePause(Chatbox.SKILLMULTI, Chatbox.SKILLMULTI_FIRST_ITEM + 3, 1)
                a.await("the level refusal") { a.messages().firstOrNull { it.text.startsWith("[construction.lectern_level") } }

                // Walking off stops a batch (Codex review on #1057): runes and clay for three, one made, then a step away.
                server.onTick {
                    ola.inventory.add(server.world.objTypes[Study.SOFT_CLAY]!!, 2)
                    ola.inventory.add(server.world.objTypes[TeleportObjs.LAW]!!, 3)
                    ola.inventory.add(server.world.objTypes[TeleportObjs.AIR]!!, 9)
                    ola.inventory.add(server.world.objTypes[TeleportObjs.FIRE]!!, 3)
                }
                a.await("the runes for three") { Unit.takeIf { a.count(TeleportObjs.LAW) == 3 && a.count(Study.SOFT_CLAY) == 3 } }
                val boxes3 = a.clientScripts().count { it.id == Chatbox.SKILLMULTI_SETUP_SCRIPT }
                a.locOp(TEAK_EAGLE_LECTERN, at.x + 1, at.z, Study.STUDY)
                a.await("the Make-X box a fourth time") { Unit.takeIf { a.clientScripts().count { it.id == Chatbox.SKILLMULTI_SETUP_SCRIPT } > boxes3 } }
                a.resumePause(Chatbox.SKILLMULTI, Chatbox.SKILLMULTI_FIRST_ITEM, 3)
                a.await("the first of three") { Unit.takeIf { a.count(TeleportObjs.VARROCK_TABLET) == 4 } }
                a.walk(ola.x, ola.z - 1)
                val stepped = server.world.tick
                a.await("three tablets' time", timeoutMillis = 30_000) { Unit.takeIf { server.world.tick >= stepped + 3 * Study.TABLET_TICKS } }
                assertEquals(4, a.count(TeleportObjs.VARROCK_TABLET))
                assertEquals(2, a.count(Study.SOFT_CLAY))

                // Create-last clicked again and again can't beat the 4 ticks (Codex review on #1057). She steps back first.
                a.walk(at.x, at.z)
                a.await("back beside it") { Unit.takeIf { ola.x == at.x && ola.z == at.z } }
                a.locOp(TEAK_EAGLE_LECTERN, at.x + 1, at.z, Study.CREATE_LAST)
                a.await("the fifth") { Unit.takeIf { a.count(TeleportObjs.VARROCK_TABLET) == 5 } }
                val fifth = server.world.tick
                while (server.world.tick < fifth + Study.TABLET_TICKS - 1) {
                    val tick = server.world.tick
                    a.locOp(TEAK_EAGLE_LECTERN, at.x + 1, at.z, Study.CREATE_LAST)
                    a.await("a tick on") { Unit.takeIf { server.world.tick > tick } }
                    if (server.world.tick < fifth + Study.TABLET_TICKS) assertEquals(5, a.count(TeleportObjs.VARROCK_TABLET), "no tablet before 4 ticks")
                }
                a.await("the sixth, in its time", timeoutMillis = 30_000) { Unit.takeIf { a.count(TeleportObjs.VARROCK_TABLET) == 6 } }
                assertTrue(server.world.tick >= fifth + Study.TABLET_TICKS)

                // A full stack of the tablet: nothing taken (Codex review on #1057).
                server.onTick {
                    ola.inventory.add(server.world.objTypes[TeleportObjs.VARROCK_TABLET]!!, Int.MAX_VALUE - 6)
                    ola.inventory.add(server.world.objTypes[Study.SOFT_CLAY]!!, 1)
                    ola.inventory.add(server.world.objTypes[TeleportObjs.LAW]!!, 1)
                    ola.inventory.add(server.world.objTypes[TeleportObjs.AIR]!!, 3)
                    ola.inventory.add(server.world.objTypes[TeleportObjs.FIRE]!!, 1)
                }
                a.await("the full stack") { Unit.takeIf { a.count(TeleportObjs.VARROCK_TABLET) == Int.MAX_VALUE } }
                val clay = a.count(Study.SOFT_CLAY)
                val laws = a.count(TeleportObjs.LAW)
                val noSpace = a.messages().count { it.text == "[make.no_space]" }
                a.locOp(TEAK_EAGLE_LECTERN, at.x + 1, at.z, Study.CREATE_LAST)
                a.await("the no-space message", timeoutMillis = 30_000) { Unit.takeIf { a.messages().count { it.text == "[make.no_space]" } > noSpace } }
                assertEquals(clay, a.count(Study.SOFT_CLAY))
                assertEquals(laws, a.count(TeleportObjs.LAW))
            }
        }
    }

    @Test
    fun `the teleport focus directs a portal for 100 times the spell's runes and 5 times its XP, and the portal is entered to the place`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ola").use { a ->
                a.ready()
                a.buyHouse()
                val ola = server.world.playerNamed("ola")!!
                val at = a.goIn(House.HOME)
                // A portal chamber east of the garden with a teak frame on portal 1, and its focus laid by hand (the
                // chamber's template isn't in this fixture).
                val house = server.world.houses.houseAt(at.x, at.z)!!
                val chamber = HouseRoom(RoomType.PORTAL_CHAMBER, House.STARTER_X + 1, House.STARTER_Z)
                val fx = house.instance.baseX + (chamber.x shl 3) + 3
                val fz = house.instance.baseZ + (chamber.z shl 3) + 3
                server.onTick {
                    chamber.built[PortalChamber.PORTAL_SPACES[0]] = PortalDestinations.FRAMES[0]
                    ola.house!!.rooms += chamber
                    server.world.locs.add(ZoneLoc(PortalChamber.FOCI.first(), LocShape.CENTREPIECE_STRAIGHT, 0, fx, fz, House.GROUND))
                    server.world.teleport(ola, fx - 1, fz, House.GROUND)
                }
                a.await("beside the focus") { Unit.takeIf { ola.x == fx - 1 } }
                a.commandReply("setlevel magic 31") { true }

                // Portal 2 has no frame: refused.
                a.locOp(PortalChamber.FOCI.first(), fx, fz, PortalChamber.DIRECT)
                a.menu("construction.portal_1", "construction.portal_2", "construction.portal_3")
                a.chooseOption(2)
                a.await("the frame refusal") { a.messages().firstOrNull { it.text == "[construction.portal_no_frame]" } }

                // Portal 1 to Lumbridge (the second place, after Varrock): refused without the runes, then directed.
                a.locOp(PortalChamber.FOCI.first(), fx, fz, PortalChamber.DIRECT)
                a.menu("construction.portal_1", "construction.portal_2", "construction.portal_3")
                a.chooseOption(1)
                a.awaitDialogue("the places") { it is DialogueView.Menu && (it as DialogueView.Menu).options.size == 5 }
                a.chooseOption(2)
                a.await("the runes refusal") { a.messages().firstOrNull { it.text == "[construction.portal_runes]" } }
                server.onTick {
                    ola.inventory.add(server.world.objTypes[TeleportObjs.LAW]!!, 100)
                    ola.inventory.add(server.world.objTypes[TeleportObjs.AIR]!!, 300)
                    ola.inventory.add(server.world.objTypes[TeleportObjs.EARTH]!!, 100)
                }
                a.await("the runes") { Unit.takeIf { a.count(TeleportObjs.EARTH) == 100 } }
                val before = ola.skills.xp(Skill.MAGIC)
                a.locOp(PortalChamber.FOCI.first(), fx, fz, PortalChamber.DIRECT)
                a.menu("construction.portal_1", "construction.portal_2", "construction.portal_3")
                a.chooseOption(1)
                a.awaitDialogue("the places again") { it is DialogueView.Menu && (it as DialogueView.Menu).options.size == 5 }
                a.chooseOption(2)
                a.await("the portal directed") { a.messages().firstOrNull { it.text == "[construction.portal_directed]" } }
                assertEquals(TEAK_LUMBRIDGE_PORTAL, chamber.built[PortalChamber.PORTAL_SPACES[0]])
                // The inventory update can land a packet after the message.
                a.await("the runes used") { if (a.count(TeleportObjs.LAW) + a.count(TeleportObjs.AIR) + a.count(TeleportObjs.EARTH) == 0) Unit else null }
                assertEquals(205, ola.skills.xp(Skill.MAGIC) - before)

                // A removed frame keeps the place: a frame built again shows it.
                server.onTick {
                    chamber.built[PortalChamber.PORTAL_SPACES[0]] = PortalDestinations.FRAMES[2]
                    PortalDestinations.apply(chamber, PortalChamber.PORTAL_SPACES[0])
                }
                a.await("the marble portal") { Unit.takeIf { chamber.built[PortalChamber.PORTAL_SPACES[0]] == MARBLE_LUMBRIDGE_PORTAL } }

                // Ape Atoll takes 100 bananas, which only fit noted: 80 noted and the 20 unnoted are all taken (Codex review on #1059).
                a.commandReply("setlevel magic 64") { true }
                server.onTick {
                    ola.inventory.add(server.world.objTypes[TeleportObjs.LAW]!!, 200)
                    ola.inventory.add(server.world.objTypes[TeleportObjs.WATER]!!, 200)
                    ola.inventory.add(server.world.objTypes[TeleportObjs.FIRE]!!, 200)
                    ola.inventory.add(server.world.objTypes[NOTED_BANANA]!!, 80)
                    repeat(20) { ola.inventory.add(server.world.objTypes[TeleportObjs.BANANA]!!, 1) }
                }
                a.await("the bananas") { Unit.takeIf { a.count(NOTED_BANANA) == 80 && a.count(TeleportObjs.BANANA) == 20 } }
                a.locOp(PortalChamber.FOCI.first(), fx, fz, PortalChamber.DIRECT)
                a.menu("construction.portal_1", "construction.portal_2", "construction.portal_3")
                a.chooseOption(1)
                // Page on with More until Ape Atoll shows.
                var ape = -1
                repeat(4) {
                    if (ape >= 0) return@repeat
                    val shown = a.awaitDialogue("a page of places") { it is DialogueView.Menu } as DialogueView.Menu
                    val at = shown.options.indexOfFirst { "Ape Atoll" in it }
                    if (at >= 0) { ape = at; a.chooseOption(at + 1) } else a.chooseOption(shown.options.size)
                }
                assertTrue(ape >= 0, "Ape Atoll is offered")
                a.await("Ape Atoll directed") { Unit.takeIf { chamber.built[-PortalChamber.PORTAL_SPACES[0]] == TeleportObjs.APE_ATOLL } }
                assertEquals(0, a.count(NOTED_BANANA) + a.count(TeleportObjs.BANANA))

                // Enter on the directed portal: to Lumbridge.
                server.onTick { server.world.locs.add(ZoneLoc(TEAK_LUMBRIDGE_PORTAL, LocShape.CENTREPIECE_STRAIGHT, 0, fx - 3, fz, House.GROUND)) }
                a.locOp(TEAK_LUMBRIDGE_PORTAL, fx - 3, fz, PortalChamber.ENTER)
                a.await("Lumbridge") { Unit.takeIf { ola.x in 3219..3223 && ola.z in 3216..3220 } }
            }
        }
    }

    @Test
    fun `the hoop and stick takes ten throws, each landing worth 2,5 Ranged XP, and tells the score`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ola").use { a ->
                a.ready()
                a.buyHouse()
                val ola = server.world.playerNamed("ola")!!
                val at = a.goIn(House.HOME)
                // A hoop and stick beside her in the garden (the games room's ranging game space isn't in this fixture).
                server.onTick { server.world.locs.add(ZoneLoc(GamesRoom.HOOP_AND_STICK, LocShape.CENTREPIECE_STRAIGHT, 0, at.x + 1, at.z, House.GROUND)) }
                a.commandReply("setlevel ranged 99") { true }
                val before = ola.skills.xp(Skill.RANGED)
                val animsBefore = a.animationTicks().size
                a.locOp(GamesRoom.HOOP_AND_STICK, at.x + 1, at.z, GamesRoom.HOOP)
                a.await("the score", timeoutMillis = 30_000) { a.messages().firstOrNull { it.text.startsWith("[construction.hoop_score") } }
                // Ten throws, each with its animation.
                assertEquals(GamesRoom.THROWS, a.animationTicks().size - animsBefore)
                // 2.5 XP a landing, at most ten; at level 99 almost all land (241 in 256 each).
                val gained = ola.skills.xp(Skill.RANGED) - before
                assertTrue(gained in 1..GamesRoom.THROWS * GamesRoom.LAND_XP_TENTHS / 10, "Ranged XP $gained")

                // Walking off stops a game (R68B-2): one throw, a step away, and no more throws and no score.
                val scores = a.messages().count { it.text.startsWith("[construction.hoop_score") }
                val anims = a.animationTicks().size
                a.locOp(GamesRoom.HOOP_AND_STICK, at.x + 1, at.z, GamesRoom.HOOP)
                a.await("the first throw") { Unit.takeIf { a.animationTicks().size > anims } }
                a.walk(at.x - 1, at.z)
                val stepped = server.world.tick
                a.await("four throws' time", timeoutMillis = 30_000) { Unit.takeIf { server.world.tick >= stepped + 4 * GamesRoom.THROW_TICKS } }
                assertTrue(a.animationTicks().size - anims <= 2, "the game stopped")
                assertEquals(scores, a.messages().count { it.text.startsWith("[construction.hoop_score") })
            }
        }
    }

    @Test
    fun `two players box in the boxing ring, with no skull, nothing worn but gloves, both inside the ropes, and a death stays in the room`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ola").use { a ->
                server.login("pia").use { b ->
                    a.ready()
                    b.ready()
                    a.buyHouse()
                    val ola = server.world.playerNamed("ola")!!
                    val pia = server.world.playerNamed("pia")!!
                    // A combat room east of the parlour with a boxing ring in it.
                    val room = HouseRoom(RoomType.COMBAT_ROOM, House.STARTER_X + 1, House.STARTER_Z + 1)
                    val ring = FurnitureBuilds.BUILDS.getValue(BOXING_RING_ROW)
                    for (id in FurnitureBuilds.siblings(RING_FLOOR_SPACE)) {
                        val loc = ring.locFor(FurnitureBuilds.HOTSPOTS.getValue(id).variant)
                        if (loc != FurnitureBuilds.NONE) room.built[id] = loc
                    }
                    ola.house!!.rooms += room
                    val at = a.goIn(House.HOME)
                    val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                    val cx = instance.baseX + ((House.STARTER_X + 1) shl 3)
                    val cz = instance.baseZ + ((House.STARTER_Z + 1) shl 3)
                    a.await("the mat") { if (a.shown(BOXING_MAT, cx + 3, cz + 3)) Unit else null }
                    for (c in listOf(a, b)) c.commandReply("setlevel strength 99") { true }
                    a.commandReply("sure max") { it.startsWith("Your attacks") }
                    // Both inside the ropes (pia is brought in: guests come with step CON11).
                    a.command("tele ${cx + 3} ${cz + 4} ${House.GROUND}")
                    b.command("tele ${cx + 4} ${cz + 4} ${House.GROUND}")
                    b.await("pia in the ring") { b.position?.takeIf { it == Coord(cx + 4, cz + 4, House.GROUND) } }
                    a.await("Attack given") { Unit.takeIf { a.playerOps()[PlayerOps.ATTACK] == PlayerOps.ATTACK_TEXT } }
                    a.await("pia in view") { a.otherPlayers().takeIf { it.isNotEmpty() } }

                    // Bare fists: the punch lands, and nobody is skulled.
                    val before = pia.hitpoints
                    val xpBefore = Skill.entries.sumOf { ola.skills.xp(it) }
                    a.playerOp(b.index, PlayerOps.ATTACK)
                    a.await("the punch") { Unit.takeIf { pia.hitpoints < before } }
                    assertEquals(0, ola.skullTicks)
                    // No XP and no kill credit in a ring (exploit review R65A-1, R65A-2); the PJ timer runs inside.
                    assertEquals(xpBefore, Skill.entries.sumOf { ola.skills.xp(it) })
                    assertTrue(pia.pvpDamage.isEmpty())
                    assertTrue(ola.pjUntil > 0)

                    // A hat is armour: refused.
                    ola.equipment[WearPos.HEAD] = InvObj(PLANK, 1)
                    a.playerOp(b.index, PlayerOps.ATTACK)
                    a.await("the kit refusal") { a.messages().firstOrNull { it.text == "[construction.arena_kit]" } }
                    ola.equipment.remove(WearPos.HEAD, 1)

                    // Nor may she wear one: armour on the one attacked is refused too (Codex review on #1017).
                    pia.equipment[WearPos.HEAD] = InvObj(PLANK, 1)
                    a.playerOp(b.index, PlayerOps.ATTACK)
                    a.await("the target's kit refusal") { a.messages().firstOrNull { it.text == "[construction.arena_target_kit]" } }
                    pia.equipment.remove(WearPos.HEAD, 1)

                    // A punch on its way when its target leaves the ring lands as nothing (exploit review R65A-1): on
                    // the game thread, pia punches ola, and ola is taken out of the ring before it lands.
                    val caughtAt = server.onTick {
                        ola.vars[osrsps.game.EquipmentTab.VARP_AUTO_RETALIATE_OFF] = 1
                        ola.hitpoints = 99
                        pia.sureHits = true
                        pia.sureMaxHits = true
                        pia.nextAttackTick = 0
                        val pvp = server.world.pvpCombat
                        pvp.tryInteract(pia, PvpInteraction(ola, null, pvp))
                        assertTrue(pvp.incoming(ola), "a punch on its way")
                        server.world.teleport(ola, cx + 1, cz + 3, House.GROUND)
                        ola.hitpoints
                    }
                    a.await("ola out of the ring") { a.position?.takeIf { it == Coord(cx + 1, cz + 3, House.GROUND) } }
                    repeat(3) { server.onTick { } }
                    assertEquals(caughtAt, ola.hitpoints)
                    assertTrue(server.onTick { !server.world.pvpCombat.incoming(ola) })
                    a.command("tele ${cx + 3} ${cz + 4} ${House.GROUND}")
                    a.await("ola back in") { a.position?.takeIf { it == Coord(cx + 3, cz + 4, House.GROUND) } }

                    // pia outside the ropes: no Attack for her, and ola's attack is refused.
                    b.command("tele ${cx + 1} ${cz + 3} ${House.GROUND}")
                    b.await("Attack taken away") { Unit.takeIf { b.playerOps()[PlayerOps.ATTACK] == null } }
                    a.playerOp(b.index, PlayerOps.ATTACK)
                    a.await("the ring refusal") { a.messages().firstOrNull { it.text == "[construction.arena_not_same]" } }

                    // Back in at 1 hitpoint: the next punch kills her, and she comes back in the room with her things.
                    b.command("tele ${cx + 4} ${cz + 4} ${House.GROUND}")
                    b.await("pia back in") { b.position?.takeIf { it == Coord(cx + 4, cz + 4, House.GROUND) } }
                    pia.inventory[20] = InvObj(PLANK, 1)
                    pia.hitpoints = 1
                    a.playerOp(b.index, PlayerOps.ATTACK)
                    b.await("back in the room") { b.position?.takeIf { it == Coord(cx + 1, cz + 3, House.GROUND) } }
                    assertEquals(1, pia.inventory.count(PLANK))
                    assertEquals(0, ola.skullTicks)

                    // Out of the house, the ring's PJ timer goes with her (exploit review R65A-3).
                    assertTrue(ola.pjUntil > 0)
                    a.tele(OUTSIDE.x, OUTSIDE.z)
                    a.await("ola's timer gone") { Unit.takeIf { ola.pjUntil == 0L && ola.pjOpponent == null } }
                }
            }
        }
    }

    @Test
    fun `two players on the balance beam with a pugel each, a landed hit knocks the other off with no damage, and Get-down`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("ola").use { a ->
                server.login("pia").use { b ->
                    a.ready()
                    b.ready()
                    a.buyHouse()
                    val ola = server.world.playerNamed("ola")!!
                    val pia = server.world.playerNamed("pia")!!
                    // A combat room east of the parlour with the balance beam in it.
                    val room = HouseRoom(RoomType.COMBAT_ROOM, House.STARTER_X + 1, House.STARTER_Z + 1)
                    val beam = FurnitureBuilds.BUILDS.getValue(FurnitureBuilds.BALANCE_BEAM)
                    for (id in FurnitureBuilds.siblings(FLOOR_NW_SPACE)) {
                        val loc = beam.locFor(FurnitureBuilds.HOTSPOTS.getValue(id).variant)
                        if (loc != FurnitureBuilds.NONE) room.built[id] = loc
                    }
                    ola.house!!.rooms += room
                    val at = a.goIn(House.HOME)
                    val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                    val cx = instance.baseX + ((House.STARTER_X + 1) shl 3)
                    val cz = instance.baseZ + ((House.STARTER_Z + 1) shl 3)
                    a.await("the beam") { if (a.shown(BEAM_LEFT, cx + 2, cz + 5) && a.shown(BEAM_MIDDLE, cx + 3, cz + 5)) Unit else null }
                    a.command("tele ${cx + 2} ${cz + 4} ${House.GROUND}")
                    b.command("tele ${cx + 3} ${cz + 4} ${House.GROUND}")
                    b.await("pia beside the beam") { b.position?.takeIf { it == Coord(cx + 3, cz + 4, House.GROUND) } }

                    // No pugel: refused.
                    a.locOp(BEAM_LEFT, cx + 2, cz + 5, CombatRoom.STAND_ON)
                    a.await("the pugel refusal") { a.messages().firstOrNull { it.text == "[construction.beam_pugel]" } }
                    ola.inventory[20] = InvObj(CombatRoom.PUGEL, 1)
                    pia.inventory[20] = InvObj(CombatRoom.PUGEL, 1)
                    // A shield in hand: refused.
                    ola.equipment[WearPos.SHIELD] = InvObj(WOODEN_SHIELD, 1)
                    a.locOp(BEAM_LEFT, cx + 2, cz + 5, CombatRoom.STAND_ON)
                    a.await("the hands refusal") { a.messages().firstOrNull { it.text == "[construction.beam_hands]" } }
                    ola.equipment.remove(WearPos.SHIELD, 1)

                    // Up: a second pugel wielded, the first still carried.
                    a.locOp(BEAM_LEFT, cx + 2, cz + 5, CombatRoom.STAND_ON)
                    a.await("ola on the beam") { a.position?.takeIf { it == Coord(cx + 2, cz + 5, House.GROUND) } }
                    a.await("the pugel wielded") { a.inventory(Inventory.WORN).getOrNull(WearPos.WEAPON)?.takeIf { it.id == CombatRoom.PUGEL } }
                    assertEquals(1, a.count(CombatRoom.PUGEL))
                    // Her part of the beam is taken.
                    b.locOp(BEAM_LEFT, cx + 2, cz + 5, CombatRoom.STAND_ON)
                    b.await("the taken refusal") { b.messages().firstOrNull { it.text == "[construction.beam_taken]" } }
                    b.locOp(BEAM_MIDDLE, cx + 3, cz + 5, CombatRoom.STAND_ON)
                    b.await("pia on the beam") { b.position?.takeIf { it == Coord(cx + 3, cz + 5, House.GROUND) } }
                    a.await("Attack given") { Unit.takeIf { a.playerOps()[PlayerOps.ATTACK] == PlayerOps.ATTACK_TEXT } }
                    a.await("pia in view") { a.otherPlayers().takeIf { it.isNotEmpty() } }

                    // ola's landed bash knocks pia off: no damage, her worn pugel gone, the carried one kept, no skull.
                    for (c in listOf(a, b)) c.commandReply("setlevel strength 99") { true }
                    a.commandReply("sure max") { it.startsWith("Your attacks") }
                    val before = pia.hitpoints
                    a.playerOp(b.index, PlayerOps.ATTACK)
                    b.await("pia knocked off") { b.position?.takeIf { it == Coord(cx + 1, cz + 3, House.GROUND) } }
                    assertEquals(before, pia.hitpoints)
                    // Still a hit by ola: the logout lock holds (Codex review on #1018).
                    assertSame(ola, pia.attackedByPlayer)
                    assertTrue(pia.attackedByPlayerTick >= 0)
                    assertNull(pia.equipment[WearPos.WEAPON])
                    assertEquals(1L, pia.inventory.count(CombatRoom.PUGEL))
                    assertEquals(0, ola.skullTicks)
                    // And ola stops going for her.
                    a.awaitTicks(3)
                    assertNull(ola.interaction)

                    // Its pugel taken off into the pack on the beam still goes back at Get-down (Codex review on #1018).
                    ola.equipment[WearPos.WEAPON] = null
                    ola.inventory.add(server.world.objTypes[CombatRoom.PUGEL]!!, 1)
                    assertEquals(2L, ola.inventory.count(CombatRoom.PUGEL))

                    // Get-down: off the beam, the pugel it gave taken back.
                    a.locOp(BEAM_LEFT, cx + 2, cz + 5, CombatRoom.GET_DOWN)
                    a.await("ola down") { a.position?.takeIf { it == Coord(cx + 1, cz + 3, House.GROUND) } }
                    assertNull(ola.equipment[WearPos.WEAPON])
                    assertEquals(1L, ola.inventory.count(CombatRoom.PUGEL))

                    // A death on the beam takes the pugel it gave back too (Codex review on #1018).
                    a.locOp(BEAM_LEFT, cx + 2, cz + 5, CombatRoom.STAND_ON)
                    a.await("ola on to die") { a.position?.takeIf { it == Coord(cx + 2, cz + 5, House.GROUND) } }
                    a.commandReply("hit 99 me") { it.startsWith("Hit yourself") }
                    a.await("ola back in the room") { a.position?.takeIf { it == Coord(cx + 1, cz + 3, House.GROUND) && !ola.dead } }
                    assertNull(ola.equipment[WearPos.WEAPON])
                    assertEquals(1L, ola.inventory.count(CombatRoom.PUGEL))

                    // ola back on, then out of the house without Get-down: nothing is kept for her (Codex review on #1018).
                    assertEquals(0, server.world.combatRoom.tracked())
                    a.locOp(BEAM_LEFT, cx + 2, cz + 5, CombatRoom.STAND_ON)
                    a.await("ola on again") { a.position?.takeIf { it == Coord(cx + 2, cz + 5, House.GROUND) } }
                    assertEquals(1, server.world.combatRoom.tracked())
                    a.tele(OUTSIDE.x, OUTSIDE.z)
                    a.await("out of the house") { if (server.world.combatRoom.tracked() == 0) Unit else null }
                }
            }
        }
    }

    @Test
    fun `building the balance beam moves whoever stands on its row off it`(@TempDir dir: Path) {
        server(dir).use { server ->
            server.login("rae").use { client ->
                client.ready()
                client.buyHouse()
                val player = server.world.playerNamed("rae")!!
                player.house!!.rooms += HouseRoom(RoomType.COMBAT_ROOM, House.STARTER_X + 1, House.STARTER_Z + 1)
                client.command("setlevel construction 81")
                for (obj in listOf(HAMMER, SAW)) client.command("item $obj 1")
                client.command("item $STEEL_BAR 2")
                client.await("the bars") { if (client.count(STEEL_BAR) == 2) Unit else null }
                client.await("level 81") { client.stat(Skill.CONSTRUCTION.id)?.takeIf { it.level == 81 } }
                val at = client.goIn(House.BUILD_MODE)
                val instance = assertNotNull(server.world.instances.at(at.x, at.z))
                val cx = instance.baseX + ((House.STARTER_X + 1) shl 3)
                val cz = instance.baseZ + ((House.STARTER_Z + 1) shl 3)
                // Built from the beam's own row, beside its left end.
                client.command("tele ${cx + 3} ${cz + 5} ${House.GROUND}")
                client.await("on the row") { client.position?.takeIf { it == Coord(cx + 3, cz + 5, House.GROUND) } }
                client.locOp(FLOOR_NW_SPACE, cx + 2, cz + 5, House.BUILD)
                client.await("the creation menu") { if (Furniture.MENU in client.openInterfaces()) Unit else null }
                client.resumePause(Furniture.MENU, Furniture.MENU_CONTENTS, 2)
                client.await("the beam") { if (client.shown(BEAM_LEFT, cx + 2, cz + 5) && client.shown(BEAM_MIDDLE, cx + 3, cz + 5)) Unit else null }
                client.await("moved off it") { client.position?.takeIf { it == Coord(cx + 1, cz + 3, House.GROUND) } }
                assertNull(player.equipment[WearPos.WEAPON])

                // Back on it with a pugel, then the beam removed: off it first, the pugel it gave taken back (Codex review on #1018).
                client.command("item ${CombatRoom.PUGEL} 1")
                client.await("the pugel") { if (client.count(CombatRoom.PUGEL) == 1) Unit else null }
                client.locOp(BEAM_LEFT, cx + 2, cz + 5, CombatRoom.STAND_ON)
                client.await("on the beam") { client.position?.takeIf { it == Coord(cx + 2, cz + 5, House.GROUND) } }
                assertEquals(CombatRoom.PUGEL, player.equipment[WearPos.WEAPON]?.id)
                client.locOp(BEAM_LEFT, cx + 2, cz + 5, Furniture.REMOVE)
                client.menu("construction.remove_furniture_yes", "construction.remove_furniture_no")
                client.chooseOption(1)
                client.await("off the removed beam") { client.position?.takeIf { it == Coord(cx + 1, cz + 3, House.GROUND) } }
                assertNull(player.equipment[WearPos.WEAPON])
                assertEquals(1L, player.inventory.count(CombatRoom.PUGEL))

            }
        }
    }

    /** Runs [block] on the game thread, at the next tick. */
    private fun <T> TestServer.onTick(block: () -> T): T {
        val result = java.util.concurrent.CompletableFuture<T>()
        world.npcScripts.later(1) { result.complete(block()) }
        return result.get(10, java.util.concurrent.TimeUnit.SECONDS)
    }

    private companion object {
        const val GALLERY_ALTAR_SPACE = 29140
        const val GALLERY_BOX_SPACE = 29142
        const val GALLERY_LAIR_SPACE = 29143
        const val NEXUS_SPACE = 33346
        const val LEAGUE_PEDESTAL_SPACE = 41025
        const val ROPE = 954
        const val RED_DYE = 1763
        const val TROPHY_CASE_SPACE = 41027
        const val AMULET_SPACE_A = 33352
        const val AMULET_SPACE_B = 33353
        const val MARBLE_BLOCK = 8786
        const val GOLD_LEAF = 8784
        const val LIZARDMAN_FANG = 13391
        const val XERIC_INERT = 13392
        const val CURATORS_MEDALLION = 22710
        const val GALLERY_DISPLAY_SPACE = 29144
        const val MOUNTED_FIRE_CAPE = 29169
        const val MOUNTED_ATTACK_CAPE = 29182
        const val FIRE_CAPE = 6570
        const val ATTACK_CAPE = 9747
        const val KRAKEN_DISPLAY = 29158
        const val KQ_DISPLAY = 29160
        const val JAR_OF_DIRT = 12007
        const val JAR_OF_SAND = 12885
        const val ANCIENT_ALTAR = 29147
        const val BASIC_BOX = 29154
        const val LIMESTONE_BRICK = 3420
        const val MAGIC_STONE = 8788
        const val ANCIENT_SIGNET = 20611
        const val LUNAR_SIGNET = 20613
        const val ARCEUUS_SIGNET = 20615
        const val PHARAOHS_SCEPTRE = 26945
        const val PHARAOHS_SCEPTRE_CHARGED = 26948
        const val ASTRAL_RUNE = 9075
        const val BLOOD_RUNE = 565
        const val SOUL_RUNE = 566
        const val DUELING_8 = 2552
        const val GAMES_8 = 3853
        const val FLOOR_NW_SPACE = 15290
        const val FLOOR_N_SPACE = 15288
        const val FLOOR_NE_SPACE = 15289
        const val BEAM_MIDDLE = 13142
        const val BEAM_LEFT = 13143
        const val BEAM_RIGHT = 13144
        const val WOODEN_SHIELD = 7676
        const val DUMMY_SPACE = 29335
        const val COMBAT_DUMMY = 29336
        const val DUMMY_NPC = 2668
        const val CLAY_STONE_NPC = 20_000
        const val BRONZE_DART = 806
        const val SHORTBOW = 841
        const val BRONZE_ARROW = 882
        const val AIR_STAFF = 1381
        const val FIRE_STAFF = 1387
        const val AIR_BATTLESTAFF = 1397
        const val FIRE_BATTLESTAFF = 1393
        const val MYSTIC_AIR_STAFF = 1405
        const val FIRE_RUNE = 554
        const val AIR_RUNE = 556
        const val OAK_PRIZE_CHEST = 13385
        const val MIND_RUNE = 558
        const val FIRE_STRIKE_OBJ = 3279
        const val FIRE_STRIKE = 19
        const val ELEMENTAL_SPHERE = 13660
        const val MAHOGANY_TELESCOPE = 13658
        const val TEAK_EAGLE_LECTERN = 13645
        const val TEAK_LUMBRIDGE_PORTAL = 13616
        const val MARBLE_LUMBRIDGE_PORTAL = 13630
        const val UNDEAD_DUMMY_NPC = 7413
        const val ORNATE_DUMMY_NPC = 10507
        const val SLAYER_HELMET = 11864
        const val SLAYER_HELMET_I = 11865
        const val STAIR_SPACE = 15380
        const val STAIR_TOP_SPACE = 15381
        const val OAK_STAIRCASE_ROW = 5644
        const val OAK_STAIRS = 13497
        const val OAK_STAIRS_TOP = 13498
        const val DUNGEON_LIGHTING_SPACE = 15330
        const val DUNGEON_CANDLES = 13342
        const val DUNGEON_TRAP_SPACE = 15325
        const val GUARD_SPACE = 15323
        const val SKELETON_GUARD = 13366
        const val SKELETON_GUARD_NPC = 130
        const val DUNGEON_DOOR_SPACE = 15326
        const val LEVER_SPACE = 15435
        const val OAK_LEVER = 13674
        const val SPIKE_TRAP = 13356
        const val PIT_FLOOR_SPACE = 15350
        const val CAGE_DOOR_SPACE = 15353
        const val LADDER_SPACE = 15356
        const val TRAPDOOR_SPACE = 15438
        const val FLAME_PIT = 13337
        const val OAK_CAGE_DOOR = 13314
        const val OAK_TRAPDOOR = 13675
        const val OAK_LADDER = 13328
        const val PIT_MIDDLE_SPACE = 15347
        const val TREASURE_SPACE = 15256
        const val MONSTER_SPACE = 15257
        const val OAK_CHEST = 13285
        const val TREASURE_DEMON = 13378
        const val TREASURE_DEMON_NPC = 142
        const val FLOOR_PITFALL = 6521
        const val THRONE_STEEL_CAGE = 13681
        const val OUBLIETTE_SPIKES = 13334
        const val OAK_DUNGEON_DOOR = 13344
        const val LIT_CANDLE = 33
        const val TREE_SPACE = 15363
        const val SMALL_PLANT_SPACE = 15366
        const val DEAD_TREE_ROW = 5880
        const val PLANT_ROW = 5893
        const val DEAD_TREE = 4538
        const val PLANT = 5134
        const val BAGGED_DEAD_TREE = 8417
        const val BAGGED_PLANT_1 = 8431
        const val WATERING_CAN_8 = 5340
        const val WORKBENCH_SPACE = 15439
        const val WORKBENCH_STOOL_SPACE = 15440
        const val TOOL_SPACE_A = 15443
        const val TOOL_SPACE_B = 15444
        const val TOOL_SPACE_C = 15445
        const val WOODEN_WORKBENCH_ROW = 5749
        const val TOOL_STORE_1_ROW = 5758
        const val WOODEN_WORKBENCH = 6791
        const val STOOL = 6806
        const val TOOLS_1 = 6786
        const val TOOLS_2 = 6787
        const val CHISEL = 1755
        const val KNIFE = 946
        const val CHAIR_SPACE = 4515
        const val CRUDE_CHAIR = 6752
        const val CRUDE_CHAIR_ROW = 5517
        const val WOODEN_CHAIR_ROW = 5518
        const val PLANK = 960
        const val BOLT_OF_CLOTH = 8790
        const val WOODEN_LARDER_ROW = 5562
        const val WOODEN_LARDER = 13565
        const val TEA_LEAVES = 7738
        const val MILK = 1927
        const val RUG_MIDDLE_SPACE = 4518
        const val RUG_SIDE_SPACE = 4519
        const val RUG_CORNER_SPACE = 4520
        const val BROWN_RUG_ROW = 5524
        const val BROWN_RUG_CORNER = 6759
        const val BROWN_RUG_SIDE = 6760
        const val BROWN_RUG_MIDDLE = 6761
        const val BOOKCASE_SPACE = 4521
        const val SCROLL_SPACE = 4522
        const val FIREPLACE_SPACE = 4523
        const val CURTAIN_SPACE = 4524
        const val WOODEN_BOOKCASE_ROW = 5529
        const val CLAY_FIREPLACE_ROW = 5532
        const val TORN_CURTAINS_ROW = 5535
        const val WOODEN_BOOKCASE = 6768
        const val WOODEN_SCROLLS = 6771
        const val CLAY_FIREPLACE = 6780
        const val TORN_CURTAINS = 6774
        const val SOFT_CLAY = 1761
        const val STEEL_NAILS = 1539
        const val BRONZE_NAILS = 4819
        const val HAMMER = 2347
        const val SAW = 8794

        const val TABLE_SPACE = 15298
        const val DECORATION_SPACE = 15303
        const val WOOD_TABLE_ROW = 5573
        const val OAK_DECORATION_ROW = 5587
        const val GREENMAN_ROW = 6027
        const val WOOD_TABLE = 13293
        const val GREENMAN = 57012
        const val OAK_PLANK = 8778
        const val NOTED_BANANA = 1964
        const val TEAK_PLANK = 8780
        const val MAHOGANY_PLANK = 8782
        const val CHEST_SPACE = 18813
        const val ICON_SPACE = 15269
        const val ALTAR_SPACE = 15270
        const val STATUE_SPACE = 15275
        const val LAMP_SPACE = 15271
        const val BED_SPACE = 15260
        const val WARDROBE_SPACE = 15261
        const val DRESSER_SPACE = 15262
        const val OAK_LOGS = 1521
        const val MAKEOVER_TEMP = 3787
        const val FORMAL_CENTREPIECE = 15368
        const val POOL_SPACE = 29122
        const val PET_HOUSE_SPACE = 26296
        const val THRONE_SPACE = 15426
        const val THRONE_SEATING_SPACE = 15436
        const val THRONE_FLOOR_SPACE = 15427
        const val OAK_THRONE = 13665
        const val THRONE_TEAK_BENCH = 13694
        const val FLOOR_DECORATION = 13689
        const val HABITAT_FEATURE_SPACE = 26833
        const val HABITAT_MIDDLE_SPACE = 26839
        const val HABITAT_SIDE_SPACE = 26845
        const val HABITAT_CORNER_SPACE = 26851
        const val OAK_PET_HOUSE = 26297
        const val GRASSLAND = 26840
        const val STUMP = 26834
        const val OAK_FEEDER = 26870
        const val ARENA_SPACE = 26861
        const val SCRATCHING_POST_SPACE = 26857
        const val OAK_SCRATCHING_POST = 26858
        const val PET_LIST_SPACE = 26867
        const val PET_LIST = 26868
        const val ARENA_MAT_SPACE = 26865
        const val SIMPLE_ARENA = 26862
        const val ARENA_MAT = 26866
        const val THEME_FEATURE_SPACE = 29130
        const val THEME_OUTER_SPACE = 29123
        const val THEME_EDGE_SPACE = 29125
        const val THEME_PATH_CORNER_SPACE = 29129
        const val RESTORATION_POOL = 29237
        /** Zanaris's ring, BKS's landing. */
        val ZANARIS_RING = osrsps.game.content.Destination(2412, 4434, 0)
        const val ZEN_THEME = 29247
        const val HEDGE_END_SPACE = 15370
        const val SMALL_FLOWER_SPACE = 15375
        const val GAZEBO = 6748
        const val THORNY_HEDGE_END = 6727
        const val SMALL_SUNFLOWER = 5149
        const val BAGGED_THORNY_HEDGE = 8437
        const val BAGGED_SUNFLOWER = 8457
        const val PORCELAIN_TEA = 7733
        const val PORCELAIN_CUP = 7732
        const val TEAK_SHELVES_1 = 13550
        const val OAK_BED_ROW = 5594
        const val OAK_BED = 13149
        const val OAK_BURNER = 13208
        const val WOODEN_TORCHES = 13200
        const val BONES = 526
        const val NOTED_BONES = 527
        const val TINDERBOX = 590
        const val MARRENTILL = 251
        const val ZAMORAK_SYMBOL_ROW = 5719
        const val ZAMORAK_SYMBOL = 13173
        const val OAK_ALTAR_ROW = 5726
        const val OAK_ALTAR = 13179
        const val SMALL_STATUE_ROW = 5743
        const val SMALL_STATUE = 13271
        const val WINDOW_SPACE = 13730
        const val DECORATIVE_WINDOW_ROW = 5741
        const val DECORATIVE_WINDOW = 13258
        const val ZAMORAK_WINDOW = 13260
        const val OAK_TREASURE_CHEST_ROW = 5940
        const val OAK_TREASURE_CHEST = 18804
        const val TEAK_TREASURE_CHEST = 18806
        const val GREENMAN_ITEM = 31024
        const val STOVE_SPACE = 15398
        const val SHELF_SPACE = 15399
        const val CROCKERY_SPACE = 15400
        const val SINK_SPACE = 15404
        const val FIREPIT_ROW = 5539
        const val WOODEN_SHELVES_ROW = 5546
        const val PUMP_ROW = 5565
        const val FIREPIT = 13528
        const val WOODEN_SHELVES = 13545
        const val WOODEN_CROCKERY = 13552
        const val PUMP = 13559
        const val WEAR_OP = 3
        const val RING_WALL_SPACE = 15277
        const val RING_FLOOR_SPACE = 15292
        const val RING_BLUE_CORNER_SPACE = 15278
        const val PEDESTAL_WALL_SPACE = 15283
        const val BOXING_BLUE_CORNER = 13132
        const val RING_CORNER_SPACE = 15279
        const val BOXING_CORNER = 13130
        const val BARRIER = 13145
        const val STORAGE_SPACE = 15296
        const val BOXING_RING_ROW = 5633
        const val PEDESTALS_ROW = 5636
        const val GLOVE_RACK_ROW = 5638
        const val BOXING_ROPE = 13129
        const val BOXING_MAT = 13127
        const val GLOVE_RACK = 13381
        const val STEEL_BAR = 2353
        const val KETTLE = 7688
        const val CLAY_TEAPOT = 7702
        const val CLAY_CUP = 7728
        const val BUCKET = 1925
        const val BUCKET_OF_WATER = 1929

        /** The kitchen's `poh_larder` space; its size here is the test's own. */
        const val LARDER_SPACE = 15403
        const val PORTAL_X = 2951
        const val PORTAL_Z = 3222
        val OUTSIDE = House.RIMMINGTON_OUTSIDE
        const val AGENT_X = 3240
        const val KITTEN_OBJ = 1555
        const val KITTEN_NPC = 5591
        const val DROP_BUTTON_OP = 7
        const val AGENT_Z = 3476
    }
}
