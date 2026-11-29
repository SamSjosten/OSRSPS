package osrsps.game.content

import osrsps.game.World

/**
 * Shilo Village's underground gem mine (Karamja step K4.3d), open as after the Medium Karamja Diary, as diary-gated places
 * are here (OSRS Wiki: Shilo Village mine, Gem rocks and Bank deposit chest, read 2026-11-19):
 *
 * - The ladder hole (multiloc 23586, shown as 23585 by atjun_med_reward, which [osrsps.game.Quests.AFTER_QUESTS] sets)
 *   in the surface mine at 2825,2998 climbs down to the 48 gem rocks below; their ladder (23584 at 2838,9388) climbs
 *   back up. The gem rocks are Mining's (11380, 11381).
 * - The bank deposit chest (10530 at 2842,9382) is a deposit box ([registerBanking]).
 *
 * Guessed: the tiles the ladders land on (beside each ladder, on the open side); the animations (the reach for a ladder
 * either way, as [climbLadder] uses). Left out: the Karamja gloves 3 teleport (no diary rewards yet).
 */
object ShiloGemMine {
    const val LADDER_DOWN = 23586
    const val LADDER_UP = 23584
    const val CLIMB = 1
    const val DEPOSIT_CHEST = 10530

    /** atjun_med_reward: the Medium Karamja Diary's reward, which shows the ladder hole. */
    const val VARBIT_MEDIUM_REWARD = 3598

    /** Where each ladder stands: a click on any other copy does nothing (exploit review R70, hardening). */
    val PLACED = mapOf(LADDER_DOWN to Destination(2825, 2998, 0), LADDER_UP to Destination(2838, 9388, 0))

    val BELOW = Destination(2838, 9387, 0)
    val ABOVE = Destination(2825, 2997, 0)
}

fun registerShiloGemMine(world: World) {
    for ((ladder, to) in listOf(ShiloGemMine.LADDER_DOWN to ShiloGemMine.BELOW, ShiloGemMine.LADDER_UP to ShiloGemMine.ABOVE)) {
        val at = ShiloGemMine.PLACED.getValue(ladder)
        world.handlers.onLoc(ladder, ShiloGemMine.CLIMB) { op ->
            val loc = op.loc!!
            arriveDelay()
            if (loc.x != at.x || loc.z != at.z || loc.level != at.level) return@onLoc world.message(player, osrsps.game.GameLines.NOTHING_INTERESTING)
            player.anim(Climbing.ANIM_REACH_FOR_LADDER)
            delay(1)
            world.teleport(player, to.x, to.z, to.level)
        }
    }
}
