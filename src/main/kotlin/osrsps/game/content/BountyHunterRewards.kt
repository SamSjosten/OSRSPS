package osrsps.game.content

import osrsps.game.InvObj
import osrsps.game.Player
import osrsps.game.World
import osrsps.game.combat.Deaths
import osrsps.game.dialogue.Lines

/** Bounty Hunter points' and emblems' words (keys only; the words are in data/dialogue.txt). */
object BountyHunterRewardLines : Lines("bounty_hunter_reward", "Bounty_Hunter") {
    val POINTS = line("points", "a target kill's points (HELD, words not on the Wiki)", "points", "total")
    val EMBLEM_UP = line("emblem_up", "a target kill ranking up the killer's emblem (HELD, words not on the Wiki)", "tier")
    val EMBLEM_DOWN = line("emblem_down", "a death in the arena ranking an emblem down, or taking a tier 1 (HELD, words not on the Wiki)")
    val REPEAT = line("repeat", "a target killed again within 30 minutes, paying nothing (HELD, words not on the Wiki; exploit review R71B-1)")
    val EMBLEM_DROP = line("emblem_drop", "a first emblem dropping on a target kill (HELD, words not on the Wiki)")
}

/**
 * Bounty Hunter, step N8: points and esoteric emblems (the Wiki's Bounty Hunter and Esoteric emblem pages).
 *
 * - A target kill ([BountyHunterTargets.died]) gives the killer 2 points, kept in varp `bh_2023_points` ([VARP_POINTS]),
 *   and counts in `bh_2023_target_kill` ([VARP_KILLS]); every 10th, 50th, 100th and 500th kill gives 3, 5, 10 or 25
 *   more ([bonus]).
 * - It also ranks the killer's emblem up a tier, to tier 5 at most unless skulled; a killer owning none gets a tier 1,
 *   dropped where the target fell for the killer alone (not for an Ironman, who buys theirs). A death in the arena
 *   ranks the dead player's emblem down a tier, a tier 1 going altogether.
 * - [value] is what each tier trades for at the Emblem Trader (step N9).
 *
 * GUESSED: a kill on a 50th (or 100th, 500th) gives that milestone's bonus alone, not the 10th's too; "your emblem" is
 * the best one in the backpack; "owning" one means one in the backpack or the bank; the dropped emblem's timers are a
 * PvP death's loot's.
 */
object BountyHunterRewards {
    const val VARP_POINTS = 3814
    const val VARP_KILLS = 3815

    /** Esoteric emblems, tier 1 to 10. */
    val EMBLEMS = (0 until 10).map { 27997 + 2 * it }
    private val VALUES = listOf(2, 4, 7, 11, 16, 22, 29, 37, 46, 56)

    const val KILL_POINTS = 2

    /**
     * How long a killed target pays nothing to the same killer: 30 minutes. GUESSED, against a main and an alt farming
     * each other through the coffer (exploit review round 71, R71B-1).
     */
    const val REPEAT_TICKS = 3_000L
    const val UNSKULLED_MAX_TIER = 5

    fun tier(obj: Int): Int = EMBLEMS.indexOf(obj) + 1

    fun value(tier: Int): Int = VALUES[tier - 1]

    /** The milestone bonus for a player's [kills]th target kill. */
    fun bonus(kills: Int): Int = when {
        kills % 500 == 0 -> 25
        kills % 100 == 0 -> 10
        kills % 50 == 0 -> 5
        kills % 10 == 0 -> 3
        else -> 0
    }

    fun points(player: Player): Int = player.vars[VARP_POINTS].coerceAtLeast(0)

    fun setPoints(player: Player, points: Int) {
        if (VARP_POINTS < player.vars.types.varpCount) player.vars[VARP_POINTS] = points.coerceAtLeast(0)
    }

    /**
     * [killer] killed their target [victim], who fell at [x], [z], [level]; [skulled] is the killer's skull as the victim
     * fell. The first kill after the skipping penalty gives half points and no emblem (the Wiki's Bounty Hunter page,
     * Target Skipping & Penalties; GUESSED: a milestone bonus is halved with the rest, rounded down). The same target again
     * within [REPEAT_TICKS] pays nothing (R71B-1).
     */
    fun targetKill(world: World, killer: Player, victim: Player, x: Int, z: Int, level: Int, skulled: Boolean = killer.skullTicks > 0) {
        val last = killer.bounty.victims[victim.saveKey]
        if (last != null && world.tick - last < REPEAT_TICKS) return world.message(killer, BountyHunterRewardLines.REPEAT)
        // Only the repeat window is kept: older kills are dropped, so the map stays small (Codex review on #1107).
        killer.bounty.victims.values.removeIf { world.tick - it >= REPEAT_TICKS }
        killer.bounty.victims[victim.saveKey] = world.tick
        val penalised = killer.bounty.penaltyKillPending
        killer.bounty.penaltyKillPending = false
        if (VARP_KILLS < killer.vars.types.varpCount) {
            val kills = killer.vars[VARP_KILLS] + 1
            killer.vars[VARP_KILLS] = kills
            val full = KILL_POINTS + bonus(kills)
            val gained = if (penalised) full / 2 else full
            setPoints(killer, points(killer) + gained)
            world.message(killer, BountyHunterRewardLines.POINTS, "points" to gained, "total" to points(killer))
        }
        if (penalised) return
        val best = bestEmblem(killer)
        when {
            best != null -> {
                val (slot, tier) = best
                val cap = if (skulled) EMBLEMS.size else UNSKULLED_MAX_TIER
                if (tier < cap) {
                    killer.inventory[slot] = InvObj(EMBLEMS[tier], 1)
                    world.message(killer, BountyHunterRewardLines.EMBLEM_UP, "tier" to tier + 1)
                }
            }
            !owns(killer) && !Skully.ironman(killer) -> {
                val type = world.objTypes[EMBLEMS[0]] ?: return
                world.groundObjs.addPrivate(
                    type, 1, x, z, level, killer.saveKey, Deaths.PVP_LOOT_PRIVATE_TICKS, Deaths.PVP_LOOT_DESPAWN_TICKS,
                    droppedBy = victim.saveKey,
                )
                world.message(killer, BountyHunterRewardLines.EMBLEM_DROP)
            }
        }
    }

    /** [player] died in the arena: their best emblem down a tier, or gone at tier 1. */
    fun died(world: World, player: Player) {
        val (slot, tier) = bestEmblem(player) ?: return
        player.inventory[slot] = if (tier == 1) null else InvObj(EMBLEMS[tier - 2], 1)
        world.message(player, BountyHunterRewardLines.EMBLEM_DOWN)
    }

    /** The backpack slot and tier of [player]'s best emblem, or null. */
    fun bestEmblem(player: Player): Pair<Int, Int>? =
        player.inventory.contents().map { (slot, obj) -> slot to tier(obj.id) }.filter { it.second > 0 }.maxByOrNull { it.second }

    private fun owns(player: Player): Boolean = EMBLEMS.any { player.inventory.count(it) > 0 || player.bank.count(it) > 0 }
}
