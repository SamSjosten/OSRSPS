package osrsps.game.content

import osrsps.game.InvObj
import osrsps.game.Player
import osrsps.game.Wilderness
import osrsps.game.World
import osrsps.game.dialogue.Lines
import osrsps.game.npc.Npc
import osrsps.game.skill.SlayerMaster

/** The Slayer's enchantment's words (keys only; the words are in data/dialogue.txt). */
object SlayersEnchantmentLines : Lines("slayers_enchantment", "Slayer's enchantment") {
    val ENCHANTED = line("enchanted", "the enchantment used on a Slayer's staff (HELD, words not on the Wiki)")
}

/**
 * The Slayer's enchantment (Wilderness slayer step N11; the Wiki's Slayer's enchantment page, read 19 Nov 2026).
 *
 * - **The drop**: a monster killed in the Wilderness on a Krystilia task drops one for the player credited with
 *   1 in 320 - floor(min(300, hitpoints) x 8/10) (Mod Ash), a Wilderness boss 1 in [BOSS_CHANCE]. It drops with the
 *   monster's loot, as a Larran's key does ([LarransKeys.credited]).
 * - **The staff**: used on a Slayer's staff, either way round, it makes a Slayer's staff (e) with [CHARGES] charges,
 *   kept as the player's `slayers_staff_e` charges ([osrsps.game.Charges]).
 *
 * GUESSED: "bosses" as the Wilderness bosses ([WildernessBosses]); the enchantment used on a staff (e) adds another
 * 2,500; the messages. Not built: Magic Dart (not in the game yet), so the staff's charges aren't spent and it doesn't
 * turn back.
 */
object SlayersEnchantment {
    const val ENCHANTMENT = 21257
    const val STAFF = 4170
    const val STAFF_E = 21255
    const val CHARGES = 2_500
    const val CHARGE_KEY = "slayers_staff_e"
    const val BOSS_CHANCE = 30

    fun chanceDenominator(hitpoints: Int): Int = 320 - minOf(300, hitpoints) * 8 / 10

    fun rolls(world: World, player: Player, npc: Npc): Boolean {
        if (world.slayer.master(player) != SlayerMaster.KRYSTILIA) return false
        if (!Wilderness.inside(npc.x, npc.z)) return false
        val boss = world.wildernessBosses.all.any { npc.type.id in it.types }
        return world.random.chance(1, if (boss) BOSS_CHANCE else chanceDenominator(npc.maxHitpoints))
    }

    /**
     * The enchantment in [enchantmentSlot] on the staff in [staffSlot], the two the player used together (Codex review on
     * #1103): the staff (e) and its charges.
     */
    fun enchant(world: World, player: Player, enchantmentSlot: Int, staffSlot: Int) {
        if (player.inventory[enchantmentSlot]?.id != ENCHANTMENT) return
        val staff = player.inventory[staffSlot]?.id ?: return
        if (staff != STAFF && staff != STAFF_E) return
        player.inventory.remove(enchantmentSlot, 1)
        player.inventory[staffSlot] = InvObj(STAFF_E, 1)
        player.charges[CHARGE_KEY] = player.charges[CHARGE_KEY] + CHARGES
        world.message(player, SlayersEnchantmentLines.ENCHANTED)
    }

    fun register(world: World) {
        for (staff in listOf(STAFF, STAFF_E)) {
            world.handlers.onObjOnObj(ENCHANTMENT, staff) { op ->
                if (op.obj == ENCHANTMENT) enchant(world, player, op.objSlot, op.sub) else enchant(world, player, op.sub, op.objSlot)
            }
        }
    }
}
