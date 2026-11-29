package osrsps.game.content

import java.util.Locale
import osrsps.game.Player
import osrsps.game.Wilderness
import osrsps.game.World
import osrsps.game.dialogue.ChatAnim
import osrsps.game.dialogue.Dialogue
import osrsps.game.dialogue.Lines
import osrsps.map.Tile

/** Bounty Hunter's words (keys only; the words are in data/dialogue.txt). */
object BountyHunterLines : Lines("bounty_hunter", "Bounty_Hunter") {
    val PORTAL_LEVEL = line("portal_level", "Enter on the Ferox portal under combat level 32 (HELD, words not on the Wiki)")
    val COFFER_LOW = line("coffer_low", "Enter on an arena entrance with less in the coffer than the minimum (HELD, words not on the Wiki)", "minimum")
    val EXIT_COMBAT = line("exit_combat", "an arena exit or the fort's portal tried in combat or Tele Blocked (HELD, words not on the Wiki)")
    val NO_TELEPORT = line("no_teleport", "any teleport tried in Daimon's Crater (HELD, words not on the Wiki)")
    val COFFER_ASK = line("coffer_ask", "the Emblem Trader's question on Coffer (Wiki transcript)")
    val COFFER_TITLE = line("coffer_title", "the coffer's choice title (Wiki transcript)", "coins")
    val DEPOSIT = line("deposit", "the coffer's first option (Wiki transcript)")
    val WITHDRAW = line("withdraw", "the coffer's second option (Wiki transcript)")
    val COFFER_FULL = line("coffer_full", "a deposit past the coffer's 2,000,000 coins (HELD, words not on the Wiki)")
    val NO_COINS = line("no_coins", "Deposit with no coins in the backpack (HELD, words not on the Wiki)")
    val NO_PROTECT = line("no_protect", "a protection prayer turned on in the arena (HELD, words not on the Wiki)")
    val COFFER_EMPTY = line("coffer_empty", "Withdraw from an empty coffer (HELD, words not on the Wiki)")
}

/**
 * Bounty Hunter, step N5: getting into Daimon's Crater and its arena (the Wiki's Bounty Hunter, Bounty Hunter portal,
 * Coffer and Daimon's Crater pages; locs and tiles from the 242 cache's map).
 *
 * - The Ferox Enclave portal ([PORTAL], Enter) takes a player of combat level 32 or more to the crater's fort; this
 *   server is a Bounty Hunter world, so the "Bounty Hunter world" refusal never shows. The fort's portal ([EXIT_PORTAL])
 *   goes back. Not built: the 12 hours of play time the Wiki also asks for, and the first-entry rules talk.
 * - The coffer ([COFFER], Use, and the Emblem Trader's Coffer) holds up to [COFFER_MAX] coins, kept in a custom varp.
 *   The arena's four entrances ([ENTRANCE], Enter) let a player in only with at least [minimum] in it, to a random
 *   spawn tile of [SPAWNS] ("you will spawn somewhere in the arena"); its exits ([EXIT]) put them back in the fort.
 * - In the crater no teleport works ([osrsps.game.combat.Teleblock.refusal]).
 * - Step N6, the arena's rules (the Wiki's Bounty Hunter page): protection prayers can't be turned on there and go off on
 *   the way in ([osrsps.game.combat.Prayers]); no ice or bind spell holds a player there
 *   ([osrsps.game.combat.PvpCombat]); and a death there costs the coffer [deathFee] ([payDeathFee]). Phoenix
 *   necklaces aren't in the game yet. GUESSED: the fort counts as outside the arena for all three.
 *
 * GUESSED: the arrival tiles; the spawn tiles (open arena tiles picked from the 242 map, spread around it); the coffer
 * loc's Use goes straight to the choice; the amounts asked with the count box; Deposit tops the coffer up to its limit
 * and says so past it. Targets, emblems and the Emblem Trader's talk and store are steps N7 to N9.
 */
object BountyHunter {
    const val PORTAL = 47346
    const val EXIT_PORTAL = 47347
    const val ENTER = 1
    const val COFFER = 47461
    const val USE = 1
    const val ENTRANCE = 47340
    const val EXIT = 47344
    const val LEAVE = 1

    /** bh_emblem_trader: Talk-to 1, Rewards 3, Coffer 4, Skull 5. */
    const val EMBLEM_TRADER = 12113
    const val TRADER_COFFER = 4

    const val MIN_COMBAT = 32
    const val COFFER_MAX = 2_000_000
    const val COINS = 995
    const val SKULLED_FEE = 10_000

    /** Where the Ferox portal lands, south of the fort's portal. GUESSED. */
    val FORT = Tile(3423, 4060)

    /** Where the fort's portal lands, beside the Ferox portal. GUESSED. */
    val FEROX = Tile(3140, 3619)

    /** Each exit's tile, and the fort tile inside it. */
    val EXITS = mapOf(
        Tile(3413, 4063) to Tile(3417, 4063),
        Tile(3423, 4053) to Tile(3423, 4057),
        Tile(3423, 4074) to Tile(3423, 4069),
        Tile(3434, 4063) to Tile(3430, 4063),
    )

    /** Open tiles around the arena a player may enter on. GUESSED. */
    val SPAWNS = listOf(
        Tile(3372, 4044), Tile(3396, 4020), Tile(3444, 4020), Tile(3468, 4044), Tile(3468, 4080),
        Tile(3444, 4104), Tile(3408, 4104), Tile(3384, 4080), Tile(3420, 4092),
    )

    /** The coffer's minimum for [combat], from the Wiki's table; 0 under [MIN_COMBAT]. */
    fun minimum(combat: Int): Int = when {
        combat < MIN_COMBAT -> 0
        combat <= 60 -> 30_000
        combat <= 88 -> 50_000
        combat <= 110 -> 100_000
        else -> 150_000
    }

    fun coffer(world: World, player: Player): Int = player.vars[world.customVars.bountyCofferVarp].coerceAtLeast(0)

    fun setCoffer(world: World, player: Player, coins: Int) {
        player.vars[world.customVars.bountyCofferVarp] = coins.coerceIn(0, COFFER_MAX)
    }

    /** Moves up to [wanted] coins from the backpack into the coffer, short of its limit; how many went. */
    fun deposit(world: World, player: Player, wanted: Int): Int {
        val held = player.inventory.count(COINS).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val moved = minOf(wanted, held, COFFER_MAX - coffer(world, player))
        if (moved <= 0) return 0
        Ned.take(player, COINS, moved)
        setCoffer(world, player, coffer(world, player) + moved)
        return moved
    }

    /** Moves up to [wanted] coins from the coffer into the backpack, as many as it takes; how many went. */
    fun withdraw(world: World, player: Player, wanted: Int): Int {
        val type = world.objTypes[COINS] ?: return 0
        val moved = minOf(wanted, coffer(world, player))
        if (moved <= 0) return 0
        val added = player.inventory.add(type, moved)
        setCoffer(world, player, coffer(world, player) - added)
        return added
    }

    /** Whether [player] is in the arena: the crater outside its fort, where players fight at level 5. */
    fun inArena(player: Player): Boolean = Wilderness.inCrater(player.x, player.z) && !Wilderness.inCraterFort(player.x, player.z)

    /** The coffer's fee for a death in the arena: the minimum, or [SKULLED_FEE] when skulled as the player fell. */
    fun deathFee(player: Player): Int = if (player.deathSkulled) SKULLED_FEE else minimum(player.skills.combatLevel)

    /**
     * Takes [deathFee] from the coffer of [player], who died in the arena losing items (step N6, the Wiki's Bounty Hunter
     * page). GUESSED: a coffer short of it is emptied; the coins go to nobody.
     */
    fun payDeathFee(world: World, player: Player) {
        if (!inArena(player)) return
        setCoffer(world, player, coffer(world, player) - deathFee(player))
    }

    internal fun number(n: Int): String = String.format(Locale.ROOT, "%,d", n)
}

/** The coffer's choice and count box, from the loc or the Emblem Trader. */
internal suspend fun Dialogue.coffer(world: World) = with(BountyHunterLines) {
    val now = BountyHunter.coffer(world, player)
    when (choice(DEPOSIT, WITHDRAW, title = text(COFFER_TITLE, "coins" to BountyHunter.number(now)))) {
        1 -> {
            if (player.inventory.count(BountyHunter.COINS) <= 0) return world.message(player, NO_COINS)
            if (now >= BountyHunter.COFFER_MAX) return world.message(player, COFFER_FULL)
            val wanted = context.countDialog()
            if (wanted <= 0) return
            val room = BountyHunter.COFFER_MAX - now
            BountyHunter.deposit(world, player, wanted)
            if (wanted > room && player.inventory.count(BountyHunter.COINS) > 0) world.message(player, COFFER_FULL)
        }
        2 -> {
            if (now <= 0) return world.message(player, COFFER_EMPTY)
            val wanted = context.countDialog()
            if (wanted <= 0) return
            if (BountyHunter.withdraw(world, player, wanted) <= 0) world.message(player, LootChestLines.NO_ROOM)
        }
    }
}

/**
 * Whether [player] is kept from the arena's exits and the fort's portal: in combat or Tele Blocked, so a losing target
 * can't walk out of a fight or a Tele Block to the fort or Ferox (exploit review round 71, R71B-3). GUESSED: live's
 * rule; the Ferox barrier keeps out the Tele Blocked the same way.
 */
internal fun heldBack(world: World, player: osrsps.game.Player): Boolean = player.teleblockTicks > 0 || world.inCombat(player)

fun registerBountyHunter(world: World) {
    with(BountyHunter) {
        world.handlers.onLoc(PORTAL, ENTER) {
            if (player.skills.combatLevel < MIN_COMBAT) return@onLoc world.message(player, BountyHunterLines.PORTAL_LEVEL)
            arriveDelay()
            world.teleport(player, FORT.x, FORT.z, 0)
        }
        world.handlers.onLoc(EXIT_PORTAL, ENTER) {
            arriveDelay()
            if (heldBack(world, player)) return@onLoc world.message(player, BountyHunterLines.EXIT_COMBAT)
            world.teleport(player, FEROX.x, FEROX.z, 0)
        }
        world.handlers.onLoc(COFFER, USE) { world.dialogues.start(this) { coffer(world) } }
        world.handlers.onNpc(EMBLEM_TRADER, TRADER_COFFER) { op ->
            world.dialogues.start(this, op.npc) {
                chatNpc(ChatAnim.NEUTRAL, BountyHunterLines.COFFER_ASK)
                coffer(world)
            }
        }
        world.handlers.onLoc(ENTRANCE, ENTER) {
            val min = minimum(player.skills.combatLevel)
            if (coffer(world, player) < min) {
                return@onLoc world.message(player, BountyHunterLines.COFFER_LOW, "minimum" to number(min))
            }
            arriveDelay()
            val spawn = SPAWNS[world.random.nextInt(SPAWNS.size)]
            world.teleport(player, spawn.x, spawn.z, 0)
            world.prayers.deactivateProtection(player)
            BountyHunterTargets.enter(world, player)
        }
        world.handlers.onLoc(EXIT, LEAVE) { op ->
            val loc = op.loc ?: return@onLoc
            val to = EXITS[Tile(loc.x, loc.z)] ?: return@onLoc
            arriveDelay()
            if (heldBack(world, player)) return@onLoc world.message(player, BountyHunterLines.EXIT_COMBAT)
            world.teleport(player, to.x, to.z, 0)
        }
    }
}
