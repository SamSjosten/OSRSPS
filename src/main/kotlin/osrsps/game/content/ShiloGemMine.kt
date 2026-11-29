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

    val BELOW = Destination(2838, 9387, 0)
    val ABOVE = Destination(2825, 2997, 0)
}

fun registerShiloGemMine(world: World) {
    for ((ladder, to) in listOf(ShiloGemMine.LADDER_DOWN to ShiloGemMine.BELOW, ShiloGemMine.LADDER_UP to ShiloGemMine.ABOVE)) {
        world.handlers.onLoc(ladder, ShiloGemMine.CLIMB) {
            arriveDelay()
            player.anim(Climbing.ANIM_REACH_FOR_LADDER)
            delay(1)
            world.teleport(player, to.x, to.z, to.level)
        }
    }
}
