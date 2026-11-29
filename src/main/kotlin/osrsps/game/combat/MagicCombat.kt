package osrsps.game.combat

import io.github.oshai.kotlinlogging.KotlinLogging
import osrsps.game.FountainOfRune
import osrsps.game.GameRandom
import osrsps.game.Interaction
import osrsps.game.Movement
import osrsps.game.ObjTypes
import osrsps.game.Player
import osrsps.game.Skill
import osrsps.game.Weapons
import osrsps.game.WearPos
import osrsps.game.dialogue.DialogueText
import osrsps.game.dialogue.Line
import osrsps.game.npc.Npc
import osrsps.game.npc.Npcs
import osrsps.game.zone.Projectile
import osrsps.map.CollisionMap
import osrsps.map.LineOfSight
import osrsps.map.RouteTarget
import osrsps.map.Tile

private val logger = KotlinLogging.logger {}

/**
 * A player casting on [npc]: they walk until it is in range and in sight, then cast [spell] once, or, with [spell] null,
 * the spell they autocast, again and again. See [MagicCombat].
 */
class MagicInteraction internal constructor(val npc: Npc, spell: CombatSpell?, private val owner: MagicCombat) : Interaction {
    /** The spell picked in the spellbook for one cast; null while autocasting. */
    var spell: CombatSpell? = spell
        internal set

    /** Whether the player has cast on the NPC yet; until then the fight can still be refused on arrival. */
    internal var cast = false

    /** Where the NPC stood when the player's route to it was last made; null once they have stood in range. */
    internal var routedTo: Tile? = null

    /** Whether the player could cast on the NPC from where they stood when last tried. */
    internal var inRange = false

    override fun tryInteract(player: Player) = owner.tryInteract(player, this)

    override fun unreachable(player: Player) = owner.unreachable(player)

    override fun holding(player: Player) = inRange
}

/**
 * Combat spells cast on NPCs ([Spells] lists them), from the spellbook the player has open ([Spellbook]): a spell picked in the spellbook and
 * clicked on an NPC becomes a [MagicInteraction]. The player walks until the NPC is within [RANGE] and in line of sight,
 * stops, waits for their attack delay if a swing or shot is still on it, and casts once. A player autocasting
 * ([Autocast], picked on the combat tab) fights with magic instead: Attack, or auto retaliate, makes a fight ([fight])
 * that casts the picked spell every [SPEED] ticks until the NPC dies or the player can't cast it any more. Single-way
 * combat works as for melee ([MeleeCombat.foughtByAnother], [MeleeCombat.underAttackByAnother]).
 *
 * From the OSRS Wiki:
 * - A spell needs its Magic level, boosts counting, and its runes, taken as it is cast; an elemental staff stands in
 *   for its runes ([Spells.runesFrom]).
 * - Accuracy and damage are the magic formulas ([Combat.magicMatchup]); a spell that misses splashes: no damage, the
 *   splash graphic on the target, and the base XP only (Splashing). Combat spells take [SPEED] ticks (Magic).
 * - XP is the spell's base XP and 2 a point of damage to Magic, and 1.33 a point to Hitpoints (Magic, Combat); a
 *   defensive autocast gives 1.33 a point to Magic and 1 to Defence instead of the 2 (Autocast).
 * - The hit lands [HitDelay.MAGIC] ticks after the cast, a tick later on an NPC ([HitDelay.ON_NPC]).
 * - Bind, Snare and Entangle hold the target for their ticks when they hit, not when they splash, and can't be cast
 *   on a target that is held or in the 5 ticks of immunity after ([Npcs.freeze]; Freeze, Snare). A splash of one gives
 *   less base XP than a hit ([CombatSpell.splashXpTenths]).
 * - The Ancient Magicks ice spells freeze what they hit for their ticks (Ice Rush to Ice Barrage); a target already
 *   frozen or immune takes the hit and no freeze. Burst and Barrage spells hit the NPCs with any tile in the 3x3
 *   around their target's south-west tile too, up to nine in all, in multi-way combat ([MultiCombat]), each with its
 *   own accuracy roll (Ancient Magicks, Ice Barrage).
 *
 * Inferred as for ranged: that the XP is given as the spell is cast, for the damage rolled (capped at what the NPC has
 * left after the hits already on their way). Guessed: that an area spell gives its base XP once, for its target, and
 * the damage XP for every NPC it hits; that the others need to stand in multi-way combat too; and the order they are
 * picked in when more than nine could be (by NPC index).
 *
 * Guessed and marked below: the messages for too low a level and too few runes, which rune they name when several are
 * short, the graphics' heights, the projectile's start, heights and arc, which animation counts as cast with a staff,
 * that the player keeps facing the NPC after the cast, what a splash shows besides its graphic, and that a spell cast
 * from the spellbook while autocasting is followed by the autocast spell (from memory of live).
 */
class MagicCombat(
    private val npcs: Npcs,
    private val collision: CollisionMap,
    private val movement: Movement,
    private val combat: Combat,
    private val objTypes: ObjTypes,
    private val spells: Spells,
    private val melee: MeleeCombat,
    private val random: GameRandom,
    private val currentTick: () -> Long,
    /** Fires a projectile for everyone near it. */
    private val projectile: (Projectile) -> Unit = {},
    /** What the player is told and shown; tests swap these for recorders. */
    private val message: (Player, String) -> Unit = Player::message,
    private val face: (Player, Npc) -> Unit = { _, _ -> },
    private val stopFacing: (Player) -> Unit = {},
    private val multi: MultiCombat = MultiCombat(),
    private val poweredStaves: PoweredStaves = PoweredStaves(objTypes),
    /** Each player's words for the game messages ([CombatLines]). */
    private val words: (Player) -> DialogueText = { DialogueText.NONE },
) {
    /** A spell on its way to [npc], landing on [landTick] for [damage] if [hit], or splashing. */
    /** [from]: where the player stood when they cast it, for the NPC's retreat ([MeleeCombat.hit]). */
    private class Cast(val player: Player, val npc: Npc, val spell: CombatSpell, val hit: Boolean, val damage: Int, val landTick: Long, val maxHit: Int, val from: Tile)

    private val inFlight = ArrayList<Cast>()

    /**
     * NPCs a spell is cast on without a fight, as the games room's elemental balance is ([osrsps.game.skill.construction.ElementalBalance]):
     * for such an NPC, what takes spells there, else null. The cast walks into range, pays and flies as one on a monster
     * does, and rolls nothing.
     */
    var spellTarget: (Npc) -> SpellTarget? = { null }

    /** What takes spells on an NPC that isn't fought ([spellTarget]). */
    interface SpellTarget {
        /** Whether [player] may not cast [spell] there now; true once they have been told why. */
        fun refuses(player: Player, spell: CombatSpell): Boolean

        /** [spell], cast by [player], is on its way: paid for and released, landing later. */
        fun released(player: Player, spell: CombatSpell) {}

        /** [spell], cast by [player], has landed. */
        fun landed(player: Player, spell: CombatSpell)
    }

    /** Spells on their way to a [spellTarget] NPC: the tick each lands, and what it does there. */
    private val targetFlights = ArrayList<Pair<Long, () -> Unit>>()

    /**
     * Told of every spell that lands on an NPC, as it lands: the caster, the NPC, the spell, and whether it hit (false for
     * a splash). A boss fight listens: the Dagon'hai's channels, stopped by a spell of their element (raid step 23).
     */
    val landings = ArrayList<(Player, Npc, CombatSpell, Boolean) -> Unit>()

    /**
     * The player cast the spell at [component] of the magic tab on [npc]. Nothing happens for a spell that isn't a
     * combat spell here, one of a book they don't have open (the client shows only that book's) or an NPC that can't be
     * fought; single-way combat refuses it as an Attack would.
     */
    fun cast(player: Player, npc: Npc, component: Int) {
        val spell = spells.spell(component)
        if (spell == null) {
            logger.info { "${player.username} cast spellbook component $component on $npc, which isn't a combat spell here" }
            return
        }
        if (spell.spellbook != Spellbook.of(player)) {
            logger.info { "${player.username} cast ${spell.name} on $npc from spellbook ${Spellbook.of(player)}, not its ${spell.spellbook}" }
            return
        }
        if (spellTarget(npc) != null && !spell.teleblock && spell.staff == null) {
            player.interaction = MagicInteraction(npc, spell, this)
            return
        }
        if (combat.npcCombat[npc.type] == null) {
            logger.info { "${player.username} cast ${spell.name} on $npc, which can't be fought" }
            return
        }
        // Inferred: the client doesn't offer Tele Block on NPCs (its obj's param 603 is false, true for the spells that
        // can be cast on them), so only a forged packet gets here.
        if (spell.teleblock) {
            logger.info { "${player.username} cast ${spell.name} on $npc, which only players can be" }
            return
        }
        val barred = combat.barred(player, npc, type = AttackType.MAGIC)
        if (barred != null) {
            if (!combat.tellBarred(player, npc, barred)) message(player, words(player)[barred])
            return
        }
        if (melee.underAttackByAnother(player, npc)) {
            message(player, words(player)[CombatLines.ALREADY_UNDER_ATTACK])
            return
        }
        if (melee.foughtByAnother(player, npc)) {
            message(player, words(player)[CombatLines.SOMEONE_ELSE])
            return
        }
        // The cast starts in the movement phase, as a ranged fight does.
        player.interaction = MagicInteraction(npc, spell, this)
    }

    /**
     * A fight with [npc] for a player autocasting ([Combat.style] is magic), or null when they aren't or their spell
     * isn't one here; see [MeleeCombat.fight].
     */
    fun fight(player: Player, npc: Npc): MagicInteraction? {
        if (combat.style(player).type != AttackType.MAGIC) return null
        fightSpell(player) ?: return null
        return MagicInteraction(npc, null, this)
    }

    /** The spell a fight casts: the autocast spell, else a wielded powered staff's own; null for neither. */
    fun fightSpell(player: Player): CombatSpell? = autocastSpell(player) ?: poweredSpell(player)

    /**
     * The built-in spell of the powered staff [player] fights with, or null: no base XP and no runes (the staff's
     * charges pay), its max hit from the visible (boosted) Magic level (OSRS Wiki, Powered staff, Tumeken's shadow).
     */
    internal fun poweredSpell(player: Player): CombatSpell? {
        if (combat.style(player).type != AttackType.MAGIC) return null
        val staff = poweredStaves.wielded(player) ?: return null
        return CombatSpell(
            obj = -1, name = objTypes[staff.charged]?.name ?: "staff", component = -1, level = 0,
            maxHit = staff.maxHit(player.skills.currentLevel(Skill.MAGIC)), runes = emptyList(), xpTenths = staff.xpTenths,
            // No XP for a splash: the bone staff's was taken away on live (OSRS Wiki, Bone staff, changes).
            splashXpTenths = 0,
            anim = staff.anim, staffAnim = staff.anim, casting = staff.casting, travel = staff.travel, impact = staff.impact,
            spellbook = Spellbook.of(player), staff = staff,
        )
    }

    /** How far [spell] reaches: a powered staff's spell its own range (8 tiles for Tumeken's shadow), 2 more on longrange. */
    private fun range(player: Player, spell: CombatSpell): Int {
        val staff = spell.staff ?: return RANGE
        return if (combat.style(player).stance == AttackStance.LONGRANGE) staff.range + POWERED_LONGRANGE_BONUS else staff.range
    }

    /** The spell the player autocasts, or null when they don't. */
    private fun autocastSpell(player: Player): CombatSpell? {
        if (combat.style(player).type != AttackType.MAGIC) return null
        // A powered staff keeps the spell picked with another staff, but casts its own.
        if (!Autocast.active(player, combat.weaponCategory(player))) return null
        return spells.autocast(Autocast.key(player))?.takeIf { it.spellbook == Spellbook.of(player) }
    }

    internal fun unreachable(player: Player) = stopFacing(player)

    internal fun tryInteract(player: Player, interaction: MagicInteraction): Boolean {
        val npc = interaction.npc
        if (npcs[npc.index] !== npc || npc.level != player.level || npc.outOfPlay) {
            stopFacing(player)
            return true
        }
        spellTarget(npc)?.let { target -> return castAtTarget(player, interaction, target) }
        // Checked at every attack, not just the first: a boosted Slayer level can drop back mid-fight, and a player can
        // leave where the NPC is fought.
        val barred = combat.barred(player, npc, type = AttackType.MAGIC)
        if (barred != null) {
            if (!combat.tellBarred(player, npc, barred)) message(player, words(player)[barred])
            stopFacing(player)
            return true
        }
        val spell = interaction.spell ?: fightSpell(player)
        if (spell == null) {
            // Autocast went off on the way (a style picked, the staff taken off): carry on with whatever fights now.
            val next = melee.fight(player, npc)
            if (next == null) {
                message(player, MeleeCombat.MELEE_ONLY)
                stopFacing(player)
            }
            player.interaction = next
            return true
        }
        val size = npc.type.size
        if (!LineOfSight.inRange(collision, player.level, player.x, player.z, 1, npc.x, npc.z, size, size, range(player, spell))) {
            interaction.inRange = false
            val at = Tile(npc.x, npc.z)
            if (interaction.routedTo != at) {
                interaction.routedTo = at
                movement.request(player, RouteTarget.entity(npc.x, npc.z, size), player.invertRun)
            }
            return false
        }
        interaction.inRange = true
        interaction.routedTo = null
        player.waypoints.clear()
        if (melee.foughtByAnother(player, npc)) {
            message(player, words(player)[CombatLines.SOMEONE_ELSE])
            stopFacing(player)
            return true
        }
        // Another NPC may have caught them on the way; once the fight is on, a newcomer's hits don't stop it.
        if (!interaction.cast && melee.underAttackByAnother(player, npc)) {
            message(player, words(player)[CombatLines.ALREADY_UNDER_ATTACK])
            stopFacing(player)
            return true
        }
        val tick = currentTick()
        if (tick < player.nextAttackTick) return false
        val fighting = interaction.spell == null
        // Defensive autocast and a powered staff's longrange split the damage XP with Defence (guessed for the staff:
        // the Wiki gives its styles' skills, not the split).
        val defensive = if (spell.staff != null) combat.style(player).stance == AttackStance.LONGRANGE else fighting && Autocast.defensive(player)
        val speed = if (fighting) combat.attackSpeed(player) else SPEED + combat.wearyDelay(player)
        // At the Fountain of Rune the cast is free and trains nothing ([FountainOfRune]).
        if (!player.skills.withoutXpIf(FountainOfRune.covers(player)) { release(player, npc, spell, tick, defensive, speed) }) {
            stopFacing(player)
            return true
        }
        interaction.cast = true
        // A spell from the book is cast once; then the autocast spell or a powered staff's, if any, carries the fight
        // on. Guessed: the player keeps facing the NPC after a single cast, as live's face-entity stays until they do
        // something else; and that a powered staff takes over after a spellbook cast, as autocast does.
        interaction.spell = null
        return fightSpell(player) == null
    }

    /**
     * A spellbook spell on a [spellTarget] NPC: walked into range as on a monster, then cast once (the runes, the casting
     * animation and the projectile, and the spell's base XP) unless [target] refuses it, and [target] takes it when it
     * lands. No fight: no roll, no hitsplat, and no autocast after it. Guessed: the base XP, as a cast on a monster gives it whatever it hits.
     */
    private fun castAtTarget(player: Player, interaction: MagicInteraction, target: SpellTarget): Boolean {
        val npc = interaction.npc
        val spell = interaction.spell
        if (spell == null) {
            stopFacing(player)
            return true
        }
        val size = npc.type.size
        if (!LineOfSight.inRange(collision, player.level, player.x, player.z, 1, npc.x, npc.z, size, size, RANGE)) {
            interaction.inRange = false
            val at = Tile(npc.x, npc.z)
            if (interaction.routedTo != at) {
                interaction.routedTo = at
                movement.request(player, RouteTarget.entity(npc.x, npc.z, size), player.invertRun)
            }
            return false
        }
        interaction.inRange = true
        interaction.routedTo = null
        player.waypoints.clear()
        val tick = currentTick()
        if (tick < player.nextAttackTick) return false
        interaction.spell = null
        if (target.refuses(player, spell) || !ready(player, spell, "$npc", null) || !pay(player, spell, tick, SPEED)) {
            stopFacing(player)
            return true
        }
        face(player, npc)
        val distance = LineOfSight.distance(player.x, player.z, 1, npc.x, npc.z, size, size)
        val landTick = tick + HitDelay.MAGIC.ticks(distance) + HitDelay.ON_NPC
        if (spell.travel >= 0) projectile(flight(player, npc.x, npc.z, npc.index + 1, spell.travel, landTick - tick))
        player.skills.addTenths(Skill.MAGIC, spell.xpTenths)
        target.released(player, spell)
        targetFlights += landTick to {
            if (npcs[npc.index] === npc && !npc.outOfPlay) {
                if (spell.impact >= 0) npc.effects.spotanim(0, spell.impact, IMPACT_HEIGHT)
                target.landed(player, spell)
            }
        }
        return true
    }

    /**
     * Casts [spell] on [npc] on [tick], with defensive autocast's XP when [defensive], the next cast [speed] ticks on;
     * false when the player can't, and has been told why.
     */
    private fun release(player: Player, npc: Npc, spell: CombatSpell, tick: Long, defensive: Boolean, speed: Int): Boolean {
        val held = when {
            !spell.holds -> null
            npc.freezeTicks > 0 -> CombatLines.ALREADY_HELD
            npc.freezeImmunityTicks > 0 -> CombatLines.IMMUNE
            else -> null
        }
        if (!ready(player, spell, "$npc", held)) return false
        val matchup = combat.magicMatchup(player, npc, spell) ?: return false
        if (!pay(player, spell, tick, speed)) return false
        // The weapon's own spell only: a spellbook cast keeps its speed (exploit review R52C-1).
        if (spell.staff != null && combat.noCooldown(player, npc)) player.nextAttackTick = tick + 1
        face(player, npc)
        val size = npc.type.size
        val distance = LineOfSight.distance(player.x, player.z, 1, npc.x, npc.z, size, size)
        val landTick = tick + HitDelay.MAGIC.ticks(distance) + HitDelay.ON_NPC
        if (spell.travel >= 0) projectile(flight(player, npc.x, npc.z, npc.index + 1, spell.travel, landTick - tick))
        melee.attackMade(player, npc, tick)
        val hit = roll(player, npc, spell, matchup, landTick, defensive)
        // A spell's own XP is the usual XP: none on an NPC paying by the damage alone (Combat.damageXpPermille).
        if (combat.paysXp(npc) && combat.damageXpPermille(npc) == null) player.skills.addTenths(Skill.MAGIC, if (hit) spell.xpTenths else spell.splashXpTenths)
        if (spell.area && multi.at(npc.level, npc.x, npc.z)) {
            for (other in around(npc)) {
                if (combat.barred(player, other, type = AttackType.MAGIC) != null) continue
                val otherMatchup = combat.magicMatchup(player, other, spell) ?: continue
                roll(player, other, spell, otherMatchup, landTick, defensive)
            }
        }
        return true
    }

    /**
     * Whether [player] can cast [spell] now on [target] (named for the log): the book still open, not on Dinh's bulwark's
     * Block, the Magic level, the runes, and for a holding spell a target neither [held] already nor immune. Told why
     * not.
     */
    private fun ready(player: Player, spell: CombatSpell, target: String, held: Line?): Boolean {
        // The book can change between the click and the cast (::spellbook on the way to the NPC).
        if (spell.staff == null && spell.spellbook != Spellbook.of(player)) {
            logger.info { "${player.username} was to cast ${spell.name} on $target, but has spellbook ${Spellbook.of(player)} open now" }
            return false
        }
        // Dinh's bulwark's Block can't attack, a spell from the book included; checked at the cast, as Block may be picked on the way.
        if (combat.bulwarkBlock(player)) {
            message(player, words(player)[CombatLines.BULWARK_BLOCK])
            return false
        }
        if (player.skills.currentLevel(Skill.MAGIC) < spell.level) {
            message(player, words(player)[CombatLines.MAGIC_LEVEL])
            return false
        }
        val short = FountainOfRune.runesToPay(player, spell.runes, spells.runesFrom(player.equipment[WearPos.WEAPON]?.id))
            .firstOrNull { player.inventory.count(it.rune) < it.count }
        if (short != null) {
            message(player, notEnough(player, short.rune))
            return false
        }
        if (held != null) {
            message(player, words(player)[held])
            return false
        }
        return true
    }

    /**
     * [player] casts [spell]: a powered staff's charge or the runes are taken, the next attack [speed] ticks on, and the
     * casting animation and graphic. False when the staff's charges ran out, and they have been told.
     */
    private fun pay(player: Player, spell: CombatSpell, tick: Long, speed: Int): Boolean {
        if (spell.staff != null && !poweredStaves.use(player, spell.staff) { message(player, it) }) return false
        for (cost in FountainOfRune.runesToPay(player, spell.runes, spells.runesFrom(player.equipment[WearPos.WEAPON]?.id))) take(player, cost)
        player.nextAttackTick = tick + speed
        val anim = if (combat.weaponCategory(player) == Weapons.STAFF) spell.staffAnim else spell.anim
        if (anim >= 0) player.effects.anim(anim, 0)
        if (spell.casting >= 0) player.effects.spotanim(0, spell.casting, CASTING_HEIGHT, 0)
        return true
    }

    /**
     * [player] casts [spell] on [target], another player ([PvpCombat]), on [tick], the next attack [speed] ticks on: as on
     * an NPC, held spells refused on a frozen or immune target and Tele Block on one Tele Blocked already, and the projectile landing [extra] ticks after the
     * spell's own delay. Returns the delay, or null when they can't cast it and have been told why.
     */
    internal fun castAt(player: Player, target: Player, spell: CombatSpell, tick: Long, speed: Int, extra: Int): Int? {
        val held = when {
            spell.teleblock && target.teleblockTicks > 0 -> PvpLines.TELEBLOCK_ALREADY
            !spell.holds -> null
            target.freezeTicks > 0 -> CombatLines.ALREADY_HELD
            target.freezeImmunityTicks > 0 -> CombatLines.IMMUNE
            else -> null
        }
        if (!ready(player, spell, target.username, held)) return null
        if (!pay(player, spell, tick, speed)) return null
        val delay = HitDelay.MAGIC.ticks(LineOfSight.distance(player.x, player.z, 1, target.x, target.z, 1, 1))
        if (spell.travel >= 0) projectile(flight(player, target.x, target.z, -(target.index + 1), spell.travel, (delay + extra).toLong()))
        return delay
    }

    /** [spell], cast by another player, lands on [target]: its impact graphic if it [hit], else the splash graphic. */
    internal fun landedOn(target: Player, spell: CombatSpell, hit: Boolean) {
        val graphic = if (hit) spell.impact else spells.splash
        if (graphic >= 0) target.effects.spotanim(0, graphic, IMPACT_HEIGHT, 0)
    }

    /**
     * The spell [player] casts on another player from the magic tab's [component]: a combat spell of the book they have
     * open, else null (logged).
     */
    internal fun bookSpell(player: Player, component: Int): CombatSpell? {
        val spell = spells.spell(component)
        if (spell == null || spell.spellbook != Spellbook.of(player)) {
            logger.info { "${player.username} cast spellbook component $component on a player: ${spell?.name ?: "not a combat spell here"}" }
            return null
        }
        return spell
    }

    /** The spell an autocasting [player] fights another player with, or null: no powered staff's, as those can't attack players. */
    internal fun pvpFightSpell(player: Player): CombatSpell? = autocastSpell(player)

    /** How far [spell] reaches for [player]; see [range]. */
    internal fun reach(player: Player, spell: CombatSpell): Int = range(player, spell)

    /**
     * Rolls [spell] on [npc] and sends it on its way to land on [landTick], with the XP for its damage (the base XP is
     * the caller's); whether it hits.
     */
    private fun roll(player: Player, npc: Npc, spell: CombatSpell, matchup: MagicMatchup, landTick: Long, defensive: Boolean): Boolean {
        // Accuracy first, then damage, as for melee and ranged.
        val sure = combat.sureHit(player, npc, AttackType.MAGIC)
        val hit = CombatMath.rollHits(random, matchup.attackRoll, matchup.defenceRoll) || player.sureHits || sure == SureHit.MAX
        val rolled = combat.rolledOn(player, npc, AttackType.MAGIC, if (hit) CombatMath.rollDamage(random, matchup.maxHit).let { if (sure != SureHit.ROLLED) matchup.maxHit else it } else 0)
        val damage = minOf(melee.armoured(npc, rolled, magic = true, player, AttackType.MAGIC), (npc.hitpoints - combat.floor(npc, player, AttackType.MAGIC) - npc.incoming).coerceAtLeast(0))
        npc.incoming += damage
        val bonus = combat.npcCombat[npc.type]?.xpBonusTenths ?: 0
        if (!combat.paysXp(npc) || combat.damageXp(player, npc, if (defensive) listOf(Skill.MAGIC, Skill.DEFENCE) else listOf(Skill.MAGIC), damage)) {
            // None for a combat dummy (Combat.dummy), and only the damage's for an attack stone (Combat.damageXpPermille).
        } else {
            if (defensive) {
                player.skills.addTenths(Skill.MAGIC, CombatMath.withXpBonus(CombatMath.defensiveSpellMagicXpTenths(damage), bonus))
                player.skills.addTenths(Skill.DEFENCE, CombatMath.withXpBonus(CombatMath.defensiveSpellDefenceXpTenths(damage), bonus))
            } else {
                player.skills.addTenths(Skill.MAGIC, CombatMath.withXpBonus(CombatMath.spellDamageXpTenths(damage), bonus))
            }
            player.skills.addTenths(Skill.HITPOINTS, CombatMath.withXpBonus(CombatMath.hitpointsXpTenths(damage), bonus))
        }
        inFlight += Cast(player, npc, spell, hit, damage, landTick, matchup.maxHit, Tile(player.x, player.z))
        return hit
    }

    /**
     * The other NPCs an area spell on [target] hits: those that can be fought, alive, in multi-way combat, with any
     * tile in the 3x3 around [target]'s south-west tile (OSRS Wiki, Ancient Magicks), eight at most, lowest index first.
     */
    private fun around(target: Npc): List<Npc> =
        npcs.near(target.x, target.z, target.level, AREA_REACH).asSequence()
            .filter { it !== target && !it.outOfPlay && combat.npcCombat[it.type] != null && multi.at(it.level, it.x, it.z) }
            .filter { other ->
                val size = other.type.size
                other.x <= target.x + 1 && other.x + size - 1 >= target.x - 1 && other.z <= target.z + 1 && other.z + size - 1 >= target.z - 1
            }
            .sortedBy { it.index }
            .take(AREA_TARGETS - 1)
            .toList()

    /** Takes [cost] from the inventory, from the first stacks of the rune on. */
    private fun take(player: Player, cost: RuneCost) {
        var left = cost.count
        for ((slot, obj) in player.inventory.contents()) {
            if (left == 0) break
            if (obj.id == cost.rune) left -= player.inventory.remove(slot, left)
        }
    }

    /** Guessed wording, from memory: "You do not have enough Fire Runes to cast this spell." */
    private fun notEnough(player: Player, rune: Int): String {
        val name = objTypes[rune]?.name ?: "rune"
        val plural = name.split(' ').joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } } + "s"
        return words(player)[CombatLines.NOT_ENOUGH_RUNES, "runes" to plural]
    }

    /**
     * The NPC phase's part: spells whose time has come land. One that hit shows its impact graphic and its hitsplat (see
     * [MeleeCombat.hit]); one that missed shows the splash graphic and puts the NPC in combat ([MeleeCombat.splashed]).
     * A spell whose NPC died or went in the meantime does nothing.
     */
    fun process() {
        val tick = currentTick()
        if (targetFlights.isNotEmpty()) {
            val landing = targetFlights.filter { it.first <= tick }
            targetFlights.removeAll(landing)
            for ((_, land) in landing) land()
        }
        val iterator = inFlight.iterator()
        while (iterator.hasNext()) {
            val cast = iterator.next()
            if (tick < cast.landTick) continue
            iterator.remove()
            val npc = cast.npc
            npc.incoming -= cast.damage
            // Guessed for a hidden NPC: a spell on its way when it went from sight does nothing, as for one that died.
            if (npcs[npc.index] !== npc || npc.outOfPlay) continue
            if (cast.hit) {
                if (cast.spell.impact >= 0) npc.effects.spotanim(0, cast.spell.impact, IMPACT_HEIGHT)
                // Guessed: Bind, which can't do damage, shows no hitsplat, as a splash shows none.
                if (cast.spell.maxHit == 0) melee.splashed(npc, cast.player, tick, cast.from) else melee.hit(npc, cast.player, cast.damage, tick, cast.maxHit, cast.from, finisher = combat.finishes(npc, cast.player, AttackType.MAGIC))
                if (cast.spell.freezeTicks > 0 && !npc.outOfPlay && combat.npcCombat[npc.type]?.freezeImmune != true) npcs.freeze(npc, cast.spell.freezeTicks)
            } else {
                if (spells.splash >= 0) npc.effects.spotanim(0, spells.splash, IMPACT_HEIGHT)
                melee.splashed(npc, cast.player, tick, cast.from)
            }
            for (listener in landings) listener(cast.player, npc, cast.spell, cast.hit)
        }
    }

    /** Spells cast and not landed yet, for tests and commands. */
    val castsInFlight: Int get() = inFlight.size

    /**
     * The projectile a spell flies as, landing as its hit does: [ticks] after it was cast, in client cycles. Guessed
     * heights, start, arc and offset: the arrows' heights, leaving a little later as the casting animation is longer.
     */
    private fun flight(player: Player, toX: Int, toZ: Int, targetIndex: Int, id: Int, ticks: Long): Projectile = Projectile(
        id = id,
        fromX = player.x,
        fromZ = player.z,
        level = player.level,
        toX = toX,
        toZ = toZ,
        startHeight = PROJECTILE_START_HEIGHT,
        endHeight = PROJECTILE_END_HEIGHT,
        startTime = PROJECTILE_START,
        endTime = maxOf(PROJECTILE_START + 1, (ticks * CYCLES_PER_TICK).toInt()),
        angle = PROJECTILE_ANGLE,
        progress = PROJECTILE_PROGRESS,
        sourceIndex = -(player.index + 1),
        targetIndex = targetIndex,
    )

    companion object {
        /** Spells reach 10 tiles (OSRS Wiki, Attack range). */
        const val RANGE = 10

        /** Burst and Barrage spells hit up to 9 targets (OSRS Wiki, Ice Barrage). */
        const val AREA_TARGETS = 9

        /** How far from the target's south-west tile [near][Npcs.near] looks for a big NPC overlapping the 3x3. */
        private const val AREA_REACH = 6

        /** Combat spells from the spellbook take 5 ticks, 3 seconds (OSRS Wiki, Magic). */
        const val SPEED = 5

        /** nightmare_staff_harmonised: standard spells autocast with it every [HARMONISED_SPEED] ticks. */
        const val HARMONISED_STAFF = 24423
        const val HARMONISED_SPEED = 4

        /** A powered staff's spell reaches 2 tiles more on longrange (OSRS Wiki, Tumeken's shadow: 8 and 10; Zorya's tome: 7 and 9). */
        const val POWERED_LONGRANGE_BONUS = 2

        /** Guessed: about the hands, as the ranged launch graphics are. */
        const val CASTING_HEIGHT = 92

        /** Guessed: about the middle of a man-sized NPC. */
        const val IMPACT_HEIGHT = 124

        private const val CYCLES_PER_TICK = 30
        private const val PROJECTILE_START = 51
        private const val PROJECTILE_START_HEIGHT = 172
        private const val PROJECTILE_END_HEIGHT = 124
        private const val PROJECTILE_ANGLE = 16
        private const val PROJECTILE_PROGRESS = 64
    }
}
