package osrsps.game.skill.construction

import io.github.oshai.kotlinlogging.KotlinLogging
import osrsps.game.Player
import osrsps.game.World
import osrsps.game.combat.CombatSpell
import osrsps.game.combat.Element
import osrsps.game.combat.MagicCombat
import osrsps.game.content.arriveDelay
import osrsps.game.content.message
import osrsps.game.dialogue.Lines
import osrsps.game.npc.MoveRestrict
import osrsps.game.npc.Npc
import osrsps.game.npc.NpcSpawn
import osrsps.game.NpcType
import osrsps.game.zone.ZoneLoc

private val logger = KotlinLogging.logger {}

object ElementalBalanceLines : Lines("construction_elemental_balance", "Elemental balance (Player-owned house games room)") {
    val NOT_YOUR_TURN = line("not_your_turn", "A cast on the balance by whoever cast last, before another player has (the Lesser magical balance page: two players take turns; no source for the words)")
    val NOT_ELEMENTAL = line("not_elemental", "A spell that isn't an air, water, earth or fire spell cast on the balance (ours; no source)")
    val WON = line("won", "The sphere turned white: {name} balanced it (the Lesser magical balance page: turn the sphere white; no source for the words)", "name")
    val NOT_OWNER = line("not_owner", "Banish by a guest (ours; no source)")
}

/**
 * The games room's elemental balance (step CON6i, its fourth game). Sources: the Lesser magical balance, Medium balance,
 * Greater magical balance and Games room pages (read 2026-11-29, notes in the project's
 * construction/wiki-games-room-6hi.md), and the cache:
 * - the balances are built as `poh_elemental_orb_1` to `_3` (13395 to 13397, Activate);
 * - the sphere is `poh_elemental_balance_<tier>` (white), with `_red1` to `_red6`, `_blue1` to `_blue6`, `_green1`
 *   to `_green6` and `_cyan1` to `_cyan6` for each tier (Banish).
 *
 * The rules (the Wiki): two players take turns turning the sphere white, balanced across the elements. Air is cyan,
 * water blue, earth green and fire red, each in six shades; air and earth are opposites, as are water and fire, and a
 * spell of one takes the other's colour down. A strike moves it one shade, a bolt two, a blast three, a wave four and a
 * surge five. The colour shown is that of the stronger pair. The three tiers play alike.
 *
 * GUESSED: Activate stands the sphere in the balance's place, as an attack stone does, at a random colour and shade;
 * a pair can't go past six shades either way; at equal pairs water and fire's colour shows; whoever turns it white wins,
 * and it starts again at a random colour; taking turns is that whoever cast last can't cast again before another player
 * has, so two are needed; a spell of no element is refused; the cast pays its runes and gives its base XP
 * ([MagicCombat.spellTarget]); only the owner banishes it; a room or house going takes it away as it does a combat
 * dummy ([Houses] clears `dummies`). The messages have no source.
 */
class ElementalBalance(private val world: World, private val houses: Houses) {
    /** A sphere: its tier, air over earth (negative for earth), water over fire (negative for fire), and who cast last. */
    private class Sphere(val tier: Int) {
        var air = 0
        var water = 0
        var last: String? = null
    }

    private val spheres = HashMap<Npc, Sphere>()

    fun register() {
        for ((tier, game) in GAMES.withIndex()) {
            world.handlers.onLoc(game, ACTIVATE) { op -> arriveDelay(); activate(player, op.loc ?: return@onLoc, tier + 1) }
        }
        for (tier in 1..TIERS) for (id in looks(tier)) world.handlers.onNpc(id, BANISH) { op -> arriveDelay(); banish(player, op.npc ?: return@onNpc) }
        val previous = world.magicCombat.spellTarget
        world.magicCombat.spellTarget = { npc -> spheres[npc]?.let { target(npc, it) } ?: previous(npc) }
    }

    /** Every look of a tier's sphere, white first, as the cache names them. */
    private fun looks(tier: Int): List<Int> = buildList {
        world.npcTypes.find("poh_elemental_balance_$tier")?.let { add(it.id) }
        for (colour in COLOURS) for (shade in 1..SHADES) world.npcTypes.find("poh_elemental_balance_${tier}_$colour$shade")?.let { add(it.id) }
    }

    private fun activate(player: Player, loc: ZoneLoc, tier: Int) {
        val house = houses.houseAt(loc.x, loc.z) ?: return
        val slot = Houses.slot(loc.x, loc.z, loc.level, loc.layer)
        if (slot in house.dummies || world.locs[loc.x, loc.z, loc.level, loc.layer] != loc) return
        val sphere = Sphere(tier)
        scramble(sphere)
        val type = look(sphere) ?: return
        val npc = world.spawnNpc(NpcSpawn(type, loc.x, loc.z, loc.level, restrict = MoveRestrict.NOMOVE, source = "house elemental balance", respawns = false)) ?: return
        world.locs.setPermanent(loc.x, loc.z, loc.level, loc.layer, null)
        house.dummies[slot] = CombatRoom.Attached(npc, loc)
        spheres.keys.removeAll { world.npcs[it.index] !== it }
        spheres[npc] = sphere
        logger.info { "${player.username} started an elemental balance (tier $tier) in ${house.owner}'s house" }
    }

    /** A random colour and shade to start from. */
    private fun scramble(sphere: Sphere) {
        val shade = (1 + world.random.nextInt(SHADES)) * if (world.random.nextInt(2) == 0) 1 else -1
        sphere.air = 0
        sphere.water = 0
        if (world.random.nextInt(2) == 0) sphere.air = shade else sphere.water = shade
    }

    /** The NPC type showing [sphere]: white when balanced, else the stronger pair's colour at its shade. */
    private fun look(sphere: Sphere): NpcType? {
        val name = when {
            sphere.air == 0 && sphere.water == 0 -> "poh_elemental_balance_${sphere.tier}"
            kotlin.math.abs(sphere.air) > kotlin.math.abs(sphere.water) ->
                "poh_elemental_balance_${sphere.tier}_${if (sphere.air > 0) "cyan" else "green"}${kotlin.math.abs(sphere.air)}"
            else -> "poh_elemental_balance_${sphere.tier}_${if (sphere.water > 0) "blue" else "red"}${kotlin.math.abs(sphere.water)}"
        }
        return world.npcTypes.find(name)
    }

    private fun target(npc: Npc, sphere: Sphere) = object : MagicCombat.SpellTarget {
        override fun refuses(player: Player, spell: CombatSpell): Boolean {
            if (spell.element == null || step(spell) == 0) return true.also { world.message(player, ElementalBalanceLines.NOT_ELEMENTAL) }
            if (sphere.last == player.saveKey) return true.also { world.message(player, ElementalBalanceLines.NOT_YOUR_TURN) }
            return false
        }

        // The turn is taken when the spell is released, not when it lands: casts from different distances can land out
        // of order (Codex review on #1087).
        override fun released(player: Player, spell: CombatSpell) {
            sphere.last = player.saveKey
        }

        override fun landed(player: Player, spell: CombatSpell) = cast(npc, sphere, player, spell)
    }

    /** How far [spell] moves the colour: its kind's shades (strike 1 to surge 5), 0 for any other spell. */
    private fun step(spell: CombatSpell): Int = STEPS.entries.firstOrNull { spell.name.endsWith(" ${it.key}") }?.value ?: 0

    private fun cast(npc: Npc, sphere: Sphere, player: Player, spell: CombatSpell) {
        if (spheres[npc] !== sphere || world.npcs[npc.index] !== npc) return
        val step = step(spell)
        when (spell.element) {
            Element.AIR -> sphere.air = (sphere.air + step).coerceAtMost(SHADES)
            Element.EARTH -> sphere.air = (sphere.air - step).coerceAtLeast(-SHADES)
            Element.WATER -> sphere.water = (sphere.water + step).coerceAtMost(SHADES)
            Element.FIRE -> sphere.water = (sphere.water - step).coerceAtLeast(-SHADES)
            null -> return
        }
        if (sphere.air == 0 && sphere.water == 0) {
            for (other in world.onlinePlayers) if (houses.houseAt(other.x, other.z) === houses.houseAt(npc.x, npc.z)) world.message(other, ElementalBalanceLines.WON, "name" to player.username)
            logger.info { "${player.username} balanced an elemental balance (tier ${sphere.tier})" }
            world.prizeChest.won(player, npc.x, npc.z)
            scramble(sphere)
            sphere.last = null
        }
        look(sphere)?.let { world.npcs.transform(npc, it, Int.MAX_VALUE) }
    }

    /** Banish: the sphere goes and the balance is back (the owner's only). */
    private fun banish(player: Player, npc: Npc) {
        val house = houses.houseAt(npc.x, npc.z) ?: return
        if (house.owner != player.saveKey) return world.message(player, ElementalBalanceLines.NOT_OWNER)
        val (slot, attached) = house.dummies.entries.firstOrNull { it.value.npc === npc }?.toPair() ?: return
        spheres.remove(npc)
        house.dummies.remove(slot)
        world.removeNpc(npc)
        val loc = attached.loc
        world.locs.setPermanent(loc.x, loc.z, loc.level, loc.layer, loc)
    }

    /** [npc]'s air over earth and water over fire, for tests; null for no sphere. */
    internal fun stateOf(npc: Npc): Pair<Int, Int>? = spheres[npc]?.let { it.air to it.water }

    /** Who cast last at [npc]'s sphere, for tests. */
    internal fun lastOf(npc: Npc): String? = spheres[npc]?.last

    /**
     * Sets the colour of each sphere in [player]'s house to [air] over earth and [water] over fire (each -6 to 6), with no
     * one's cast last, for `::balance` ([osrsps.game.command.registerConstructionCommands]); how many it set.
     */
    fun setStates(player: Player, air: Int, water: Int): Int {
        val house = houses.houseAt(player.x, player.z) ?: return 0
        val here = spheres.keys.filter { world.npcs[it.index] === it && houses.houseAt(it.x, it.z) === house }
        for (npc in here) setState(npc, air, water)
        return here.size
    }

    /** Sets [npc]'s colour, with no one's cast last, for tests. */
    internal fun setState(npc: Npc, air: Int, water: Int) {
        val sphere = spheres[npc] ?: return
        sphere.air = air
        sphere.water = water
        sphere.last = null
        look(sphere)?.let { world.npcs.transform(npc, it, Int.MAX_VALUE) }
    }

    companion object {
        /** The built balances, lesser to greater (poh_elemental_orb_1 to _3), and their Activate. */
        val GAMES = listOf(13395, 13396, 13397)
        const val ACTIVATE = 1
        const val TIERS = 3

        /** The sphere's Banish. */
        const val BANISH = 2

        const val SHADES = 6
        val COLOURS = listOf("red", "blue", "green", "cyan")
        val STEPS = mapOf("Strike" to 1, "Bolt" to 2, "Blast" to 3, "Wave" to 4, "Surge" to 5)
    }
}
