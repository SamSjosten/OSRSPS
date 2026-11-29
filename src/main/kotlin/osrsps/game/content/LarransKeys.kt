package osrsps.game.content

import osrsps.game.InvObj
import osrsps.game.Player
import osrsps.game.Skill
import osrsps.game.World
import osrsps.game.combat.Drop
import osrsps.game.dialogue.Lines
import osrsps.game.npc.Npc
import osrsps.game.skill.SlayerMaster

/** Larran's keys' and chests' words (keys only; the words are in data/dialogue.txt). */
object LarransKeyLines : Lines("larrans_key", "Larran's key") {
    val NO_KEY = line("no_key", "Unlock on a chest without a key (HELD, words not on the Wiki)")
    val CHECK = line("check", "Check on a chest (HELD, words not on the Wiki)")
    val OPENED = line("opened", "a chest opened (HELD, words not on the Wiki)")
}

/**
 * Larran's keys (Wilderness slayer step N10; the Wiki's Larran's key, Larran's small chest and Larran's big chest pages,
 * read 19 Nov 2026).
 *
 * - **The drop**: a monster killed in the Wilderness on a Krystilia task drops one for the player credited with the kill
 *   ([chanceDenominator]): 1 in 100 + floor(3/10 x (80 - level)^2) up to combat level 80, 1 in floor(-5/27 x level) + 115
 *   to 350, 1 in 50 past it (Mod Ash). A Slayer monster (Slayer level 2 or more) is 20% likelier, and one in the
 *   Wilderness Slayer Cave 15% more; Krystilia's superiors always drop one.
 * - **The chests**: Unlock with a key on the small chest north-east of the Chaos Temple or the big one on the ship west
 *   of the Pirates' Hideout takes the key and gives one roll of the chest's table ([SMALL], [BIG]): 57 in 60 the main
 *   table, 3 in 60 raw fish by Fishing level ([FISH]); the big chest first rolls each Dagon'hai piece at 1 in 256, one hit being the whole reward. Noted
 *   lines come noted; what the backpack can't take goes under the player.
 * - The key is always lost on death ([osrsps.game.combat.Deaths]' always-lost items).
 *
 * GUESSED: the fish, which the Wiki gives only as a level-dependent cascade (each fish the player's Fishing level can
 * catch is equally likely, tuna when none); the small chest's manta ray quantity (the big chest's, less 30%); the key
 * dropped on the floor with the monster's drop; the "both bonuses" multiplying; Check's and Unlock's messages. Not
 * built: the big chest's announcement to the area, the muddy chest's keys, the fish table's shark lures.
 */
object LarransKeys {
    const val KEY = 23490

    /** The map's multilocs, `slayer_larran_small_chest` and `slayer_larran_big_chest`, closed as their var's 0. */
    const val SMALL_CHEST = 34831
    const val BIG_CHEST = 34832
    const val UNLOCK = 1
    const val CHECK = 2

    /** A line of a chest's table: [item] from [min] to [max], noted when [noted]. */
    class Line(val item: Int, val name: String, val weight: Int, val min: Int, val max: Int = min, val noted: Boolean = false)

    val SMALL = listOf(
        Line(1617, "Uncut diamond", 5, 15, 25, noted = true),
        Line(1619, "Uncut ruby", 5, 20, 30, noted = true),
        Line(453, "Coal", 5, 282, 480, noted = true),
        Line(995, "Coins", 3, 40_534, 114_792),
        Line(444, "Gold ore", 4, 81, 179, noted = true),
        Line(11237, "Dragon arrowtips", 4, 41, 182),
        Line(440, "Iron ore", 3, 300, 449, noted = true),
        Line(1163, "Rune full helm", 3, 1, 3, noted = true),
        Line(1127, "Rune platebody", 3, 1, 2, noted = true),
        Line(1079, "Rune platelegs", 3, 1, 2, noted = true),
        Line(451, "Runite ore", 2, 5, 10, noted = true),
        Line(2353, "Steel bar", 2, 253, 450, noted = true),
        Line(1513, "Magic logs", 2, 80, 120, noted = true),
        Line(11232, "Dragon dart tip", 2, 31, 149),
        Line(5289, "Palm tree seed", 1, 1, 3),
        Line(5316, "Magic seed", 1, 1, 2),
        Line(22869, "Celastrus seed", 1, 1, 3),
        Line(22877, "Dragonfruit tree seed", 1, 1, 3),
        Line(22871, "Redwood tree seed", 1, 1),
        Line(5304, "Torstol seed", 1, 2, 4),
        Line(5300, "Snapdragon seed", 1, 2, 4),
        Line(5295, "Ranarr seed", 1, 2, 4),
        Line(7936, "Pure essence", 3, 3_041, 5_989, noted = true),
    )

    val BIG = listOf(
        Line(1617, "Uncut diamond", 5, 35, 45, noted = true),
        Line(1619, "Uncut ruby", 5, 35, 45, noted = true),
        Line(453, "Coal", 5, 450, 650, noted = true),
        Line(444, "Gold ore", 4, 150, 250, noted = true),
        Line(11237, "Dragon arrowtips", 4, 100, 250),
        Line(995, "Coins", 3, 75_000, 175_000),
        Line(440, "Iron ore", 3, 500, 650, noted = true),
        Line(1163, "Rune full helm", 3, 3, 5, noted = true),
        Line(1127, "Rune platebody", 3, 2, 3, noted = true),
        Line(1079, "Rune platelegs", 3, 2, 3, noted = true),
        Line(7936, "Pure essence", 3, 4_500, 7_500, noted = true),
        Line(451, "Runite ore", 2, 15, 20, noted = true),
        Line(2353, "Steel bar", 2, 350, 550, noted = true),
        Line(1513, "Magic logs", 2, 180, 220, noted = true),
        Line(11232, "Dragon dart tip", 2, 80, 200),
        Line(5289, "Palm tree seed", 1, 3, 5),
        Line(5316, "Magic seed", 1, 3, 4),
        Line(22869, "Celastrus seed", 1, 3, 5),
        Line(22877, "Dragonfruit tree seed", 1, 3, 5),
        Line(22871, "Redwood tree seed", 1, 1),
        Line(5304, "Torstol seed", 1, 4, 6),
        Line(5300, "Snapdragon seed", 1, 4, 6),
        Line(5295, "Ranarr seed", 1, 4, 6),
    )

    /** The main table's share and the fish's, out of [SLOTS]. */
    const val SLOTS = 60
    const val FISH_SLOTS = 3

    /**
     * Raw fish by the lowest Fishing level each can come at from the small and the big chest (the Wiki's fish chance
     * charts, read 2026-11-29: tuna to monkfish from 1, shark from 31 small and 17 big, sea turtle from 17, manta ray from
     * 33), with the small and the big chest's quantities. GUESSED: an even pick of those the level allows, the Wiki's
     * curves being estimates.
     */
    class Fish(val item: Int, val name: String, val smallLevel: Int, val bigLevel: Int, val small: IntRange, val big: IntRange)

    val FISH = listOf(
        Fish(359, "Raw tuna", 1, 1, 112..307, 150..525),
        Fish(377, "Raw lobster", 1, 1, 163..342, 150..525),
        Fish(371, "Raw swordfish", 1, 1, 113..264, 150..450),
        Fish(7944, "Raw monkfish", 1, 1, 162..297, 150..450),
        Fish(383, "Raw shark", 31, 17, 126..250, 120..375),
        Fish(395, "Raw sea turtle", 17, 17, 81..177, 120..300),
        Fish(389, "Raw manta ray", 33, 33, 84..168, 120..240),
    )

    /** The fish a player of Fishing [level] can get from the small or the [big] chest. */
    fun fishFor(level: Int, big: Boolean): List<Fish> = FISH.filter { (if (big) it.bigLevel else it.smallLevel) <= level }

    /** Dagon'hai hat, robe top and robe bottom: each 1 in 256 before the big chest's table. */
    val DAGONHAI = listOf(24288, 24291, 24294)
    const val DAGONHAI_CHANCE = 256

    /** The 1 in N of a key from a monster of combat [level], before the bonuses. */
    fun chanceDenominator(level: Int): Int = when {
        level <= 80 -> 100 + 3 * (80 - level) * (80 - level) / 10
        level <= 350 -> Math.floorDiv(-5 * level, 27) + 115
        else -> 50
    }

    /** Whether [player], credited with [npc] on a Krystilia task, gets a key. */
    fun rolls(world: World, player: Player, npc: Npc, superior: Boolean): Boolean {
        if (world.slayer.master(player) != SlayerMaster.KRYSTILIA) return false
        if (!osrsps.game.Wilderness.inside(npc.x, npc.z)) return false
        if (superior) return true
        var numerator = 1_000
        if ((world.combat.npcCombat[npc.type]?.slayerLevel ?: 0) >= 2) numerator = numerator * 120 / 100
        if (WildernessSlayerCave.inCave(npc.x, npc.z)) numerator = numerator * 115 / 100
        return world.random.chance(numerator, chanceDenominator(maxOf(1, npc.type.combatLevel)) * 1_000)
    }

    /** Keys and enchantments rolled at the kill, waiting for the monster's drop: by save key, the item. */
    private val pending = java.util.WeakHashMap<Npc, MutableList<Pair<String, Int>>>()

    /**
     * [player] was credited with [npc] on their task (Slayer's kill credit), before it counts off: a Larran's key, and
     * a Slayer's enchantment ([SlayersEnchantment.rolls], step N11).
     */
    fun credited(world: World, player: Player, npc: Npc, superior: Boolean) {
        if (rolls(world, player, npc, superior)) pending.getOrPut(npc) { ArrayList() } += player.saveKey to KEY
        if (SlayersEnchantment.rolls(world, player, npc)) pending.getOrPut(npc) { ArrayList() } += player.saveKey to SlayersEnchantment.ENCHANTMENT
    }

    /**
     * The keys for [npc]'s drop: the killer's with the rest of the drop, another credited player's for them alone. With
     * no [killer] (a boss that puts down its own loot) every key goes down apart.
     */
    fun drops(world: World, npc: Npc, killer: Player?): List<Drop> {
        val rolled = pending.remove(npc) ?: return emptyList()
        val out = ArrayList<Drop>()
        for ((key, item) in rolled) {
            val type = world.objTypes[item] ?: continue
            if (key == killer?.saveKey) {
                out += Drop(type, 1)
            } else {
                world.groundObjs.addPrivate(
                    type, 1, npc.x, npc.z, npc.level, key, osrsps.game.GroundObjs.DROP_PRIVATE_TICKS, osrsps.game.GroundObjs.LOOT_DESPAWN_TICKS,
                )
            }
        }
        return out
    }

    /** One roll of [table] for [player]: what it gives, noted where it says. */
    fun roll(world: World, player: Player, table: List<Line>, big: Boolean): List<InvObj> =
        roll(world.random, player.skills.baseLevel(Skill.FISHING), table, big) { noted(world, it) }

    /**
     * One roll of [table] at Fishing [level], [noted] giving an item's note. A Dagon'hai piece hit on the big chest's
     * pre-roll is the whole reward, as a drop table's pre-roll is (INFERRED: the Wiki lists them as its pre-roll and says
     * no more; Codex review on #1102).
     */
    fun roll(random: osrsps.game.GameRandom, level: Int, table: List<Line>, big: Boolean, noted: (Int) -> Int): List<InvObj> {
        if (big) for (piece in DAGONHAI) if (random.chance(1, DAGONHAI_CHANCE)) return listOf(InvObj(piece, 1))
        var pick = random.nextInt(SLOTS)
        if (pick < FISH_SLOTS) {
            val fish = random.pick(fishFor(level, big))
            val range = if (big) fish.big else fish.small
            return listOf(InvObj(noted(fish.item), random.between(range.first, range.last)))
        }
        pick -= FISH_SLOTS
        for (line in table) {
            if (pick < line.weight) return listOf(InvObj(if (line.noted) noted(line.item) else line.item, random.between(line.min, line.max)))
            pick -= line.weight
        }
        return emptyList()
    }

    private fun noted(world: World, item: Int): Int = world.objTypes[item]?.certlink?.takeIf { it >= 0 } ?: item

    fun register(world: World) {
        for (chest in listOf(SMALL_CHEST, BIG_CHEST)) {
            world.handlers.onLoc(chest, UNLOCK) { open(world, player, chest == BIG_CHEST) }
            world.handlers.onLoc(chest, CHECK) { world.message(player, LarransKeyLines.CHECK) }
            world.handlers.onObjOnLoc(chest, KEY) { open(world, player, chest == BIG_CHEST) }
        }
    }

    private suspend fun osrsps.game.script.ScriptContext.open(world: World, player: Player, big: Boolean) {
        if (player.inventory.count(KEY) <= 0) return world.message(player, LarransKeyLines.NO_KEY)
        arriveDelay()
        if (player.inventory.count(KEY) <= 0) return
        Ned.take(player, KEY, 1)
        for (obj in roll(world, player, if (big) BIG else SMALL, big)) {
            val type = world.objTypes[obj.id] ?: continue
            // Content records its rewards as it gives them: a Dagon'hai piece goes in the collection log (Codex review on #1102).
            world.lootDropped(player, type, obj.count)
            val over = obj.count - player.inventory.add(type, obj.count)
            if (over > 0) world.groundObjs.addPrivate(
                type, over, player.x, player.z, player.level, player.saveKey,
                osrsps.game.GroundObjs.DROP_PRIVATE_TICKS, osrsps.game.GroundObjs.DROP_DESPAWN_TICKS,
            )
        }
        world.message(player, LarransKeyLines.OPENED)
    }
}
