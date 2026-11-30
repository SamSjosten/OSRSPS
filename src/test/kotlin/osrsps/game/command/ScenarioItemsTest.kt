package osrsps.game.command

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import osrsps.game.InvObj
import osrsps.game.NpcType
import osrsps.game.NpcTypes
import osrsps.game.ObjType
import osrsps.game.ObjTypes
import osrsps.game.Player
import osrsps.game.Scenario
import osrsps.game.Scenarios
import osrsps.game.VarTypes
import osrsps.game.VarbitType
import osrsps.game.World
import osrsps.game.combat.DeathPlace
import osrsps.game.combat.Deaths
import osrsps.game.skill.EssencePouches
import osrsps.map.CollisionMap

/**
 * Exploit review round 40: what a scenario hands out never comes out real after the way back, whoever starts it (the
 * raid tester starts one for any player). R40C-2, unclaimed raid loot; R40C-3, a grave from before the scenario; R40A-3,
 * essence in a pouch.
 */
class ScenarioItemsTest {
    private val types = ObjTypes.of(
        ObjType(379, "Lobster", internalName = "lobster"),
        ObjType(995, "Coins", stackable = true, internalName = "coins"),
        ObjType(1351, "Bronze axe", internalName = "bronze_axe"),
        ObjType(13392, "Xeric's talisman (inert)", internalName = "xerics_talisman_inert"),
    )
    private val kit = Scenario.parse(
        "kit",
        """{ "position": { "x": 3222, "z": 3218 }, "inventory": [ { "item": "lobster", "count": 6 } ] }""",
    )
    private val small = EssencePouches.POUCHES.first { it.key == "small" }
    private val varTypes = VarTypes(
        5000,
        mapOf(
            small.countVarbit to VarbitType(4000, 0, 5), small.typeVarbit to VarbitType(4000, 6, 8),
            osrsps.game.skill.Slayer.VARBIT_POINTS to VarbitType(4001, 0, 16),
            osrsps.game.content.TaiBwoWannai.FAVOUR_VARBIT to VarbitType(4002, 0, 10),
            osrsps.game.content.MillLaneMill.VARBIT_FLOUR to VarbitType(4003, 0, 5),
            osrsps.game.content.MillLaneMill.VARBIT_SHOW_FLOUR to VarbitType(4003, 6, 6),
            osrsps.game.skill.farming.ToolStore.VARBIT_COMPOST to VarbitType(4004, 0, 7),
            osrsps.game.skill.farming.ToolStore.VARBIT_EXTRA_COMPOST to VarbitType(4004, 8, 15),
            osrsps.game.content.ZaffBarrel.VARBIT_CLAIMED to VarbitType(4005, 0, 0),
        ),
    )
    private val world = World(
        IntArray(0), CollisionMap().apply { markLoaded(50, 50) }, varTypes, objTypes = types,
        npcTypes = NpcTypes.of(NpcType(Deaths.GRAVE, "Grave")), scenarios = Scenarios(listOf(kit)), zaffDay = { DAY },
    )
    private val player = Player(1, "test", 3222, 3218, 0, varTypes)
    private val replies = mutableListOf<String>()
    private val here = DeathPlace(false, 3222, 3218, 0, 3222, 3218, 0)

    private fun run(input: String) = world.commands.execute(player, input, replies::add)

    private fun dieHere() {
        world.deaths.die(player)
        world.deaths.respawn(player, here)
    }

    @Test
    fun `unclaimed raid loot is put away for the scenario and comes back once`() {
        player.archiveChest[0] = InvObj(995, 25_000)
        run("scenario kit")
        assertTrue(player.archiveChest.isEmpty(), "nothing to claim in the scenario")
        run("reset")
        assertEquals(listOf(0 to InvObj(995, 25_000)), player.archiveChest.contents())
    }

    @Test
    fun `a STASH filled before a scenario is empty in it and holds one copy after (R49A-1)`() {
        player.trails.stashes[34_740] = listOf(379)
        player.trails.setCompleted(osrsps.game.trail.TrailTier.EASY, 3)
        run("scenario kit")
        assertTrue(player.trails.stashes.isEmpty(), "nothing to take out of the STASH in the scenario")
        assertEquals(0, player.trails.completed(osrsps.game.trail.TrailTier.EASY))
        run("reset")
        assertEquals(mapOf(34_740 to listOf(379)), player.trails.stashes.toMap())
        assertEquals(3, player.trails.completed(osrsps.game.trail.TrailTier.EASY))
    }

    @Test
    fun `the house's stores and the costume room are empty in a scenario and hold one copy after (R73B-2)`() {
        val house = osrsps.game.skill.construction.HouseState(prizeCoins = 100_000, moneyBag = 3_000_000, prizeRoom = osrsps.game.skill.construction.Houses.Cell(1, 2, 1))
        house.servantHeld += InvObj(379, 20)
        // A treasure room's chest keeps its coins with the room (CON10i).
        house.rooms += osrsps.game.skill.construction.HouseRoom(osrsps.game.skill.construction.RoomType.TREASURE_ROOM, 1, 1, osrsps.game.skill.construction.House.DUNGEON, built = hashMapOf(osrsps.game.skill.construction.TreasureRoom.TREASURE_SPACE to 13291))
        house.treasure = 40_000
        player.house = house
        player.costumes[1351] = 1
        run("scenario kit")
        val inScenario = player.house!!
        assertEquals(listOf(0, 0), listOf(inScenario.moneyBag, inScenario.prizeCoins))
        assertEquals(null, inScenario.prizeRoom)
        assertTrue(inScenario.servantHeld.isEmpty() && player.costumes.isEmpty(), "nothing to take out in the scenario")
        assertEquals(0, world.treasureRoom.held(inScenario), "the treasure chest empty in the scenario")
        assertEquals(1, inScenario.rooms.count { it.type == osrsps.game.skill.construction.RoomType.TREASURE_ROOM }, "the room stays")
        run("reset")
        val after = player.house!!
        assertEquals(listOf(3_000_000, 100_000), listOf(after.moneyBag, after.prizeCoins))
        assertEquals(osrsps.game.skill.construction.Houses.Cell(1, 2, 1), after.prizeRoom)
        assertEquals(40_000, world.treasureRoom.held(after))
        // What the servant carried went to the bank before the snapshot, so it is there once and the servant holds nothing.
        assertTrue(after.servantHeld.isEmpty())
        assertEquals(20L, player.bank.count(379))
        assertEquals(mapOf(1351 to 1), player.costumes.toMap())
    }

    @Test
    fun `a mounted amulet taken down in a scenario gives nothing back, and does outside one (R76A-1)`() {
        val nexus = osrsps.game.skill.construction.PortalNexus
        player.house = osrsps.game.skill.construction.HouseState(xericLeft = 2)
        run("scenario kit")
        world.portalNexus.removed(player, player.house!!, nexus.XERIC)
        assertEquals(0L, player.inventory.count(nexus.XERIC_TALISMAN_INERT), "nothing back in the scenario")
        assertTrue(world.zones.objsAt(player.x, player.z, player.level).none { it.id == nexus.XERIC_TALISMAN_INERT }, "nor on the floor")
        run("reset")
        assertEquals(2, player.house!!.xericLeft, "the amulet's setting back with the house")
        world.portalNexus.removed(player, player.house!!, nexus.XERIC)
        assertEquals(1L, player.inventory.count(nexus.XERIC_TALISMAN_INERT), "the talisman back outside a scenario")
    }

    @Test
    fun `the boss lair display and the cape hanger are empty in a scenario and hold one copy after (R75A-1)`() {
        val house = osrsps.game.skill.construction.HouseState(lairShown = 12007)
        house.lairJars += 12007
        house.capeHanger += 6570
        player.house = house
        run("scenario kit")
        val inScenario = player.house!!
        assertTrue(inScenario.lairJars.isEmpty() && inScenario.capeHanger.isEmpty(), "no jar or cape to take in the scenario")
        assertEquals(0, inScenario.lairShown)
        // Were one taken out here, it would go with the scenario's items on reset; the display and hanger come back as before.
        run("reset")
        val after = player.house!!
        assertEquals(listOf(12007), after.lairJars.toList())
        assertEquals(12007, after.lairShown)
        assertEquals(listOf(6570), after.capeHanger.toList())
        assertEquals(0L, player.bank.count(12007) + player.inventory.count(12007).toLong())
        assertEquals(0L, player.bank.count(6570) + player.inventory.count(6570).toLong())
    }

    @Test
    fun `a scenario death leaves the grave from before it as it was`() {
        for (slot in 0 until 6) player.inventory[slot] = InvObj(1351, 1)
        dieHere()
        val grave = assertNotNull(world.deaths.graveOf(player), "a grave for the real death")
        val real = grave.items.contents().map { it.second.id to it.second.count }
        assertTrue(real.isNotEmpty() && real.all { it.first == 1351 })
        run("scenario kit")
        dieHere()
        assertEquals(real, world.deaths.graveOf(player)!!.items.contents().map { it.second.id to it.second.count }, "no lobster in it")
        run("reset")
        assertEquals(real, world.deaths.graveOf(player)!!.items.contents().map { it.second.id to it.second.count })
    }

    @Test
    fun `a scenario death with no grave from before still raises the scenario's, which goes with it`() {
        run("scenario kit")
        dieHere()
        assertTrue(world.deaths.graveOf(player)!!.scenario)
        run("reset")
        assertEquals(null, world.deaths.graveOf(player))
    }

    @Test
    fun `essence in a pouch is put away for the scenario and comes back once`() {
        player.vars.setVarbit(small.countVarbit, 3)
        player.vars.setVarbit(small.typeVarbit, 2)
        run("scenario kit")
        assertEquals(0 to 0, player.vars.getVarbit(small.countVarbit) to player.vars.getVarbit(small.typeVarbit))
        player.vars.setVarbit(small.countVarbit, 1)
        run("reset")
        assertEquals(3 to 2, player.vars.getVarbit(small.countVarbit) to player.vars.getVarbit(small.typeVarbit))
    }

    @Test
    fun `Slayer points and stored logs are put away for the scenario and come back once (R73B-2)`() {
        val player = Player(2, "logs", 3222, 3218, 0, world.varTypes)
        val logs = world.customVars.logStorageVarp
        val magic = world.customVars.logStorageMagicVarp
        player.vars.setVarbit(osrsps.game.skill.Slayer.VARBIT_POINTS, 400)
        player.vars[logs] = 1234
        player.vars[magic] = 56
        world.commands.execute(player, "scenario kit", replies::add)
        assertEquals(0, player.vars.getVarbit(osrsps.game.skill.Slayer.VARBIT_POINTS), "no points to spend in the scenario")
        assertEquals(0 to 0, player.vars[logs] to player.vars[magic], "no logs to fly on in the scenario")
        player.vars.setVarbit(osrsps.game.skill.Slayer.VARBIT_POINTS, 5)
        world.commands.execute(player, "reset", replies::add)
        assertEquals(400, player.vars.getVarbit(osrsps.game.skill.Slayer.VARBIT_POINTS))
        assertEquals(1234 to 56, player.vars[logs] to player.vars[magic])
    }

    @Test
    fun `the tool leprechaun's compost, Tai Bwo Wannai favour and the flour bin are put away for the scenario (R74B-1, R74B-3, R74B-4)`() {
        val compost = osrsps.game.skill.farming.ToolStore.Tool.COMPOST
        osrsps.game.skill.farming.ToolStore.setStored(player, compost, 900)
        player.vars.setVarbit(osrsps.game.content.TaiBwoWannai.FAVOUR_VARBIT, 1000)
        player.vars.setVarbit(osrsps.game.content.MillLaneMill.VARBIT_FLOUR, 30)
        player.vars.setVarbit(osrsps.game.content.MillLaneMill.VARBIT_SHOW_FLOUR, 1)
        run("scenario kit")
        assertEquals(0, osrsps.game.skill.farming.ToolStore.stored(player, compost).first, "no compost to take out in the scenario")
        assertEquals(0, player.vars.getVarbit(osrsps.game.content.TaiBwoWannai.FAVOUR_VARBIT), "no favour to claim sticks with")
        assertEquals(0, player.vars.getVarbit(osrsps.game.content.MillLaneMill.VARBIT_FLOUR), "no flour in the bin")
        assertEquals(0, player.vars.getVarbit(osrsps.game.content.MillLaneMill.VARBIT_SHOW_FLOUR), "nor shown in it")
        run("reset")
        assertEquals(900, osrsps.game.skill.farming.ToolStore.stored(player, compost).first)
        assertEquals(1000, player.vars.getVarbit(osrsps.game.content.TaiBwoWannai.FAVOUR_VARBIT))
        assertEquals(30, player.vars.getVarbit(osrsps.game.content.MillLaneMill.VARBIT_FLOUR))
        assertEquals(1, player.vars.getVarbit(osrsps.game.content.MillLaneMill.VARBIT_SHOW_FLOUR))
    }

    @Test
    fun `Zaff's day and the explorer's ring's uses run on through a scenario and its reset (R75B-2)`() {
        val zaff = osrsps.game.content.ZaffBarrel.DAY
        val ring = osrsps.game.content.ExplorersRing.TELEPORTS_USED
        player.charges[zaff] = 20_000
        player.charges[ring] = 2
        run("scenario kit")
        assertEquals(20_000 to 2, player.charges[zaff] to player.charges[ring], "the day's buy already made")
        // A buy made in the scenario stays made after it.
        player.charges[zaff] = 20_001
        player.charges[ring] = 3
        run("reset")
        assertEquals(20_001 to 3, player.charges[zaff] to player.charges[ring])
    }

    @Test
    fun `Zaff's barrel shows a day's buy made in a scenario as made after its reset`() {
        val today = DAY.toInt()
        val claimed = osrsps.game.content.ZaffBarrel.VARBIT_CLAIMED
        run("scenario kit")
        // The buy, as the barrel makes it: the day and the empty barrel.
        player.charges[osrsps.game.content.ZaffBarrel.DAY] = today
        player.vars.setVarbit(claimed, 1)
        run("reset")
        assertEquals(1, player.vars.getVarbit(claimed), "the barrel empty, as the day's buy is made")
    }

    @Test
    fun `resetting the Varrock diary takes the day's buy back, so a script can buy again the same day`() {
        val claimed = osrsps.game.content.ZaffBarrel.VARBIT_CLAIMED
        player.charges[osrsps.game.content.ZaffBarrel.DAY] = DAY.toInt()
        player.vars.setVarbit(claimed, 1)
        run("diary reset varrock")
        assertEquals(0 to 0, player.charges[osrsps.game.content.ZaffBarrel.DAY] to player.vars.getVarbit(claimed))
    }

    private companion object {
        const val DAY = 20_400L
    }
}
