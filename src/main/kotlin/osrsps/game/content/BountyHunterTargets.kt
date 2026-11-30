package osrsps.game.content

import net.rsprot.protocol.game.outgoing.interfaces.IfSetText
import osrsps.game.Player
import osrsps.game.Wilderness
import osrsps.game.World
import osrsps.game.bank.setVarbitIfKnown
import osrsps.game.dialogue.Lines

/** Bounty Hunter targets' words (keys only; the words are in data/dialogue.txt). */
object BountyHunterTargetLines : Lines("bounty_hunter_target", "Bounty_Hunter") {
    val ASSIGNED = line("assigned", "a target given (HELD, words not on the Wiki)", "name")
    val LOST = line("lost", "a target gone: left the arena, logged out or died to someone else (HELD, words not on the Wiki)")
    val SKIPPED = line("skipped", "the overlay's skip icon used (HELD, words not on the Wiki)")
    val PENALTY = line("penalty", "a third skulled target skipped in 30 minutes: no targets for 30 minutes (HELD, words not on the Wiki)")
    val PENALTY_LEFT = line("penalty_left", "into the arena with the skipping penalty still on (HELD, words not on the Wiki)", "minutes")
    val NONE = line("none", "the overlay's target name with no target (HELD, words not on the Wiki)")
}

/** One player's Bounty Hunter targets ([BountyHunterTargets]). Not saved: a logout ends the target, the timers and the skips. */
class BountyState {
    /** The target's save key, or null. */
    var target: String? = null

    /** The tick before which no target is given: after a kill or a death in the arena. */
    var cooldownUntil: Long = 0

    /** Whether the player's last fall in the arena was at their target's hands, read at the respawn ([BountyHunterTargets.died]). */
    var diedToTarget: Boolean = false

    /** Whether that target was skulled as the player fell, for their emblem's cap at the respawn (Codex review on #1099). */
    var killerSkulled: Boolean = false

    /**
     * Set by the skipping penalty: the first target kill after it gives half points and no emblem (the Wiki's Bounty
     * Hunter page, Target Skipping & Penalties; [BountyHunterRewards.targetKill]).
     */
    var penaltyKillPending: Boolean = false

    /** The tick before which no target is given for skipping, or 0. */
    var penaltyUntil: Long = 0

    /** The ticks of the skulled targets skipped in the last [BountyHunterTargets.SKIP_WINDOW]. */
    val skips = ArrayDeque<Long>()

    /** The last target skipped, not given again before [skippedUntil]. GUESSED. */
    var skipped: String? = null
    var skippedUntil: Long = 0

    /**
     * Whether a timer is still running at [tick]: what a relog must not wipe (exploit review R71B-2). The owed
     * [penaltyKillPending] is saved with the player instead, so a kept state always runs out (Codex review on #1107).
     */
    fun running(tick: Long): Boolean =
        cooldownUntil > tick || penaltyUntil > tick || skippedUntil > tick ||
            skips.any { tick - it < BountyHunterTargets.SKIP_WINDOW } || victims.values.any { tick - it < BountyHunterRewards.REPEAT_TICKS }

    /** The targets this player killed, by save key, with the tick: one killed again soon pays nothing (R71B-1). */
    val victims = HashMap<String, Long>()

    fun clear() {
        target = null
        cooldownUntil = 0
        penaltyUntil = 0
        penaltyKillPending = false
        skips.clear()
        skipped = null
        skippedUntil = 0
        victims.clear()
    }
}

/**
 * Bounty Hunter, step N7: targets (the Wiki's Bounty Hunter page). Players in the arena ([BountyHunter.inArena]) are
 * paired as each other's target, each within the other's range: from 15 combat levels below to 5, 10 or 15 above, as
 * set with the Emblem Trader ([range], custom varp `bounty_hunter.range`, 5 when unset). A target can be attacked from
 * any combat level apart ([osrsps.game.combat.PvpRules]); everyone else in the arena (a "rogue") only within 5 levels
 * at the arena's level 5. A target leaving the arena, logging out or dying ends the pair. After a target kill, and after
 * dying in the arena, no target comes for a minute ([COOLDOWN]). The overlay's skip icon (`pvp_icons` 90:16) drops the
 * target: two skulled targets skipped in 30 minutes are free, the third blocks targets for 30 minutes ([PENALTY]);
 * unskulled ones are always free.
 *
 * The overlay: `target_transmit`'s `target_exists`, `target_wildernesslevel`, `bh_in_bh` and `bh_in_lobby` varbits, and
 * the target's name on 90:15. GUESSED: pairing every [MATCH_EVERY] ticks, the two in the arena the longest first
 * (online order); the pair ends at once (live's old 2:00 out-of-Wilderness timer belongs to the target worlds); the one
 * skipped isn't given back for a minute; `bh_target_distance` is left at 0, its units unknown. Not built: Teleport to
 * Target, the 6 seconds of rogue immunity on entering, Earning Potential, the Corrupted Warriors' talk.
 */
object BountyHunterTargets {
    const val OVERLAY = 90
    const val TARGET_NAME = 15
    const val TARGET_SKIP = 16

    const val VARBIT_LEVEL = 9493
    const val VARBIT_EXISTS = 9495
    const val VARBIT_IN_BH = 14887
    const val VARBIT_IN_LOBBY = 14888

    const val MATCH_EVERY = 5
    const val BELOW = 15
    const val DEFAULT_RANGE = 5
    val RANGES = listOf(5, 10, 15)

    /** A minute. */
    const val COOLDOWN = 100L

    /** 30 minutes. */
    const val SKIP_WINDOW = 3_000L
    const val PENALTY = 3_000L
    const val FREE_SKIPS = 2

    fun register(world: World) {
        world.handlers.onButton(OVERLAY, TARGET_SKIP) { skip(world, player) }
    }

    /** How many levels above [player] a target may be: 5, 10 or 15. */
    fun range(world: World, player: Player): Int = player.vars[world.customVars.bountyRangeVarp].takeIf { it in RANGES } ?: DEFAULT_RANGE

    fun setRange(world: World, player: Player, levels: Int) {
        require(levels in RANGES) { "range $levels" }
        player.vars[world.customVars.bountyRangeVarp] = levels
    }

    fun target(world: World, player: Player): Player? = player.bounty.target?.let(world::playerBySaveKey)

    /** Whether [b]'s combat level is in [a]'s range. */
    fun inRange(world: World, a: Player, b: Player): Boolean {
        val own = a.skills.combatLevel
        return b.skills.combatLevel in own - BELOW..own + range(world, a)
    }

    /** Whether [attacker] and [target] are each other's Bounty Hunter target, so any combat levels apart may fight. */
    fun paired(attacker: Player, target: Player): Boolean =
        attacker.bounty.target == target.saveKey && target.bounty.target == attacker.saveKey

    /** Every tick: ends the pairs that broke, keeps the overlay right, and every [MATCH_EVERY] ticks pairs up the rest. */
    fun process(world: World) {
        val players = world.onlinePlayers
        for (player in players) {
            val target = target(world, player)
            // A dead target is kept until the respawn takes them out, so the kill counts as a target kill (died).
            if (player.bounty.target != null && (target == null || !BountyHunter.inArena(player) || !BountyHunter.inArena(target) || target.bounty.target != player.saveKey)) {
                lose(world, player)
            }
            overlay(world, player)
        }
        if (world.tick % MATCH_EVERY != 0L) return
        val waiting = players.filter { it.bounty.target == null && live(it) && ready(world, it) }.toMutableList()
        while (waiting.isNotEmpty()) {
            val a = waiting.removeAt(0)
            val b = waiting.firstOrNull {
                !skipped(world, a, it) && !skipped(world, it, a) && inRange(world, a, it) && inRange(world, it, a) && !sameHost(a.address, it.address) &&
                    // A player in a ::scenario is paired only with another: their deaths cost nothing real (R73B-3).
                    (a.scenario == null) == (it.scenario == null)
            } ?: continue
            waiting.remove(b)
            assign(world, a, b)
            assign(world, b, a)
        }
    }

    private fun skipped(world: World, player: Player, other: Player) =
        player.bounty.skipped == other.saveKey && world.tick < player.bounty.skippedUntil

    /**
     * Whether two connections are from the same host, so not paired: a main and an alt farming each other (exploit review
     * round 71, R71B-1). INFERRED: live doesn't pair players on one IP. Loopback is left out, for the headless tests and
     * a client on the server's own machine.
     */
    fun sameHost(a: String, b: String): Boolean {
        if (a != b || a == "none") return false
        return runCatching { !java.net.InetAddress.getByName(a).isLoopbackAddress }.getOrDefault(true)
    }

    private fun live(player: Player) = !player.dead && BountyHunter.inArena(player)

    private fun ready(world: World, player: Player) = world.tick >= player.bounty.cooldownUntil && world.tick >= player.bounty.penaltyUntil

    private fun assign(world: World, player: Player, target: Player) {
        // A skip's exclusion stays until it runs out, even with another target between (Codex review on #1098).
        player.bounty.target = target.saveKey
        overlay(world, player)
        world.message(player, BountyHunterTargetLines.ASSIGNED, "name" to target.username)
    }

    private fun lose(world: World, player: Player) {
        player.bounty.target = null
        overlay(world, player)
        world.message(player, BountyHunterTargetLines.LOST)
    }

    /** The overlay's varbits and name, each sent only when it changes. */
    private fun overlay(world: World, player: Player) {
        val target = target(world, player)
        val inCrater = Wilderness.inCrater(player.x, player.z)
        player.vars.setVarbitIfKnown(VARBIT_IN_BH, if (BountyHunter.inArena(player)) 1 else 0)
        player.vars.setVarbitIfKnown(VARBIT_IN_LOBBY, if (inCrater && Wilderness.inCraterFort(player.x, player.z)) 1 else 0)
        player.vars.setVarbitIfKnown(VARBIT_EXISTS, if (target != null) 1 else 0)
        player.vars.setVarbitIfKnown(VARBIT_LEVEL, target?.let { Wilderness.level(it.x, it.z).coerceIn(0, 31) } ?: 0)
        if (!BountyHunter.inArena(player)) {
            player.bountyOverlayName = null
            return
        }
        val name = target?.username ?: world.textFor(player)[BountyHunterTargetLines.NONE]
        if (player.bountyOverlayName != name) {
            player.bountyOverlayName = name
            player.session.queue(IfSetText(OVERLAY, TARGET_NAME, name))
        }
    }

    /** The overlay's skip icon: drops the target, counting a skulled one towards the penalty. */
    fun skip(world: World, player: Player) {
        val target = target(world, player) ?: return
        val state = player.bounty
        state.target = null
        state.skipped = target.saveKey
        state.skippedUntil = world.tick + COOLDOWN
        target.bounty.target = null
        if (target.skullTicks > 0) {
            while (state.skips.isNotEmpty() && world.tick - state.skips.first() >= SKIP_WINDOW) state.skips.removeFirst()
            state.skips.addLast(world.tick)
            if (state.skips.size > FREE_SKIPS) {
                state.skips.clear()
                state.penaltyUntil = world.tick + PENALTY
                state.penaltyKillPending = true
                world.message(player, BountyHunterTargetLines.PENALTY)
            }
        }
        if (state.penaltyUntil <= world.tick) world.message(player, BountyHunterTargetLines.SKIPPED)
        overlay(world, player)
        overlay(world, target)
        world.message(target, BountyHunterTargetLines.LOST)
    }

    /**
     * [victim] fell in the arena, killed by [killer] (a save key) or nobody: no target for either for [COOLDOWN], from
     * now. Run as they fall, before [process] ends the pair, so a target kill is seen as one (Codex review on #1098).
     */
    fun fell(world: World, victim: Player, killer: String?) {
        victim.bounty.diedToTarget = false
        if (!BountyHunter.inArena(victim)) return
        val wasTarget = killer != null && victim.bounty.target == killer
        victim.bounty.diedToTarget = wasTarget
        victim.bounty.killerSkulled = false
        victim.bounty.cooldownUntil = world.tick + COOLDOWN
        if (wasTarget) {
            world.playerBySaveKey(killer!!)?.let {
                it.bounty.cooldownUntil = world.tick + COOLDOWN
                victim.bounty.killerSkulled = it.skullTicks > 0
            }
        }
    }

    /**
     * At [victim]'s respawn after a death that lost items, where they fell: any death there ranks their emblem down,
     * and a target kill ([fell]) gives the killer their points and emblem ([BountyHunterRewards]). Returns whether it
     * was a target kill.
     */
    fun died(world: World, victim: Player, killer: String?): Boolean {
        if (!BountyHunter.inArena(victim)) return false
        val wasTarget = killer != null && victim.bounty.diedToTarget
        BountyHunterRewards.died(world, victim)
        if (wasTarget) world.playerBySaveKey(killer!!)?.let { BountyHunterRewards.targetKill(world, it, victim, victim.x, victim.z, victim.level, victim.bounty.killerSkulled) }
        return wasTarget
    }

    /** On entering the arena with the skipping penalty on: how long is left, in minutes, rounded up. */
    fun enter(world: World, player: Player) {
        val left = player.bounty.penaltyUntil - world.tick
        if (left > 0) world.message(player, BountyHunterTargetLines.PENALTY_LEFT, "minutes" to (left + 99) / 100)
    }
}
