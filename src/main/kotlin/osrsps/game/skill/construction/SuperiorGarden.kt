package osrsps.game.skill.construction

import osrsps.game.Movement
import osrsps.game.Player
import osrsps.game.Skill
import osrsps.game.World
import osrsps.game.combat.SpecialAttacks
import osrsps.game.content.WildernessObeliskLines
import osrsps.game.content.WildernessObelisks
import osrsps.game.content.arriveDelay
import osrsps.game.content.message
import osrsps.game.dialogue.Lines
import osrsps.game.zone.ZoneLoc

/** The superior garden's words (keys only; the words are in data/dialogue.txt). */
object SuperiorGardenLines : Lines("construction_superior_garden", "Superior garden") {
    val POOL_COMBAT = line("pool_combat", "Drink on a pool soon after PvP combat (the pools' pages quote it)")
}

/**
 * The superior garden's furniture that does something (step CON10b); what is built where is [FurnitureBuilds].
 *
 * - The pools (`poh_pool_restoration` 29237 to `_regeneration` 29241), Drink: the pool of restoration fills special attack
 *   energy; revitalisation adds run energy; rejuvenation, prayer points; the fancy pool, every lowered stat; the ornate
 *   pool, Hitpoints too, and cures poison and venom. None works soon after PvP combat ([SuperiorGardenLines.POOL_COMBAT]).
 *   (The Superior garden page's table and each pool's page.)
 * - The obelisk (`poh_wilderness_obelisk` 31554), Activate: straight to one of the six Wilderness obelisks at random, on
 *   its own, with no wait (the Obelisk (Construction) page). Its Teleport to destination and Set destination need the hard
 *   Wilderness Diary, which isn't built, so they do nothing yet.
 * - The spirit tree and fairy ring are the networks' own ([osrsps.game.content.SpiritTrees],
 *   [osrsps.game.content.FairyRings]).
 *
 * GUESSED: "soon after" PvP combat is [PVP_TICKS]; drinking has no animation or message; the obelisk lands in its
 * destination's centre and says what the Wilderness's say on arrival. No Tele Block reaches a house (it ends outside the
 * Wilderness: [osrsps.game.combat.Teleblock.countDown]), so the obelisk doesn't check for one.
 * Left out: the obelisk's warning screen (the page shows one, but not which interface), the topiary bush's Clip (it
 * needs boss kill counts the house can't read yet), sitting on the benches, disease and bleed (not in the game), the
 * surge potion cooldown, and the goblin decorations.
 */
class SuperiorGarden(private val world: World, private val houses: Houses) {
    fun register() {
        for ((pool, tier) in POOLS) world.handlers.onLoc(pool, DRINK) { op -> arriveDelay(); drink(player, op.loc ?: return@onLoc, tier) }
        world.handlers.onLoc(OBELISK, ACTIVATE) { op -> arriveDelay(); activate(player, op.loc ?: return@onLoc) }
    }

    private fun drink(player: Player, loc: ZoneLoc, tier: Int) {
        if (houses.houseAt(loc.x, loc.z) == null || !world.locs.exists(loc)) return
        if (player.lastPvpCombatTick >= 0 && world.tick - player.lastPvpCombatTick < PVP_TICKS) return world.message(player, SuperiorGardenLines.POOL_COMBAT)
        world.specialAttacks.setEnergy(player, SpecialAttacks.FULL)
        if (tier >= REVITALISATION) player.runEnergy = Movement.MAX_ENERGY
        if (tier >= REJUVENATION) {
            raise(player, Skill.PRAYER)
            // The fractional drain starts afresh, as at an altar (the Wiki's Prayer drain mechanics; Codex review on #1113).
            player.prayerDrainCounter = 0
        }
        if (tier >= FANCY) for (skill in Skill.entries) if (skill != Skill.HITPOINTS) raise(player, skill)
        if (tier >= ORNATE) {
            raise(player, Skill.HITPOINTS)
            world.poison.cureVenom(player, 0)
        }
    }

    /** [skill] back up to its level if it is below it; a boost stays. */
    private fun raise(player: Player, skill: Skill) {
        val base = player.skills.baseLevel(skill)
        if (player.skills.currentLevel(skill) < base) player.skills.setCurrentLevel(skill, base)
    }

    private fun activate(player: Player, loc: ZoneLoc) {
        if (houses.houseAt(loc.x, loc.z) == null || !world.locs.exists(loc)) return
        val to = WildernessObelisks.ALL[world.random.nextInt(WildernessObelisks.ALL.size)]
        world.teleport(player, to.x, to.z, 0)
        world.message(player, WildernessObeliskLines.TELEPORTED)
    }

    companion object {
        const val DRINK = 1
        const val ACTIVATE = 1
        const val OBELISK = 31554

        const val RESTORATION = 1
        const val REVITALISATION = 2
        const val REJUVENATION = 3
        const val FANCY = 4
        const val ORNATE = 5

        /** The pools by loc, with their tier. */
        val POOLS: Map<Int, Int> = (29237..29241).associateWith { it - 29236 }

        /** GUESSED: how long after PvP combat, attacking or attacked, hit or miss, the pools refuse (ten seconds). */
        const val PVP_TICKS = 17
    }
}
