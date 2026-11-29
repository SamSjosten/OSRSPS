package osrsps.game.content

import io.github.oshai.kotlinlogging.KotlinLogging
import osrsps.game.InvObj
import osrsps.game.ObjType
import osrsps.game.Player
import osrsps.game.World
import osrsps.game.dialogue.Lines

private val logger = KotlinLogging.logger {}

/** The loot keys' words (the Wiki's Loot key page). */
object LootKeyLines : Lines("loot_key", "Loot key") {
    val LIMIT = line("limit", "a kill that would give a sixth key: the ones past five are deleted (Maximum number of keys)")
}

/**
 * Loot keys, step N2 (the Wiki's Loot key page): a player who bought Skully's enchantment and has it on gets what a
 * PvP kill would drop as a key ([KEY0] to [KEY0] + 4) instead of on the floor. Key i's loot is in the player's
 * [Player.lootKeys] i (inv `deadman_loot_inv0` to 4, 28 slots each), so holding one of each id is the limit of [MAX].
 *
 * From the Wiki: Skully's filters send food, and items worth at least the threshold, to the floor instead; a full
 * backpack drops the key for the killer alone, gone after two minutes; so does a killer in a trade screen, the key
 * where the victim died; a killer dying or dead gets no keys, the loot dropping as usual and the victim's keys
 * destroyed; keys are always lost on death, to the killer on a PvP death even with their keys off, and gone on any
 * other; past five, the extra keys are deleted with a message, the victim's keys counting before the loot's own key.
 *
 * GUESSED: a key on the floor waiting for its killer still counts toward the five (its loot is still its own); the
 * threshold goes by a stack's value (unit price times count) at the death value [osrsps.game.ItemPrices.deathValue];
 * loot past a key's 28 slots goes to the floor; a killer logged out by the respawn gets the loot on the floor and the
 * victim's keys are destroyed; the full-backpack key drops where the victim fell. A safe death, or one that keeps
 * everything (a raid's), keeps the keys too. Not in: the bones that always drop (player bones aren't dropped here),
 * the skull's key count, keys barred from Soul Wars and Castle Wars (neither is built), Check and Destroy (step N3).
 */
object LootKeys {
    const val KEY0 = 26651
    const val MAX = 5
    const val INV0 = 558
    const val CAPACITY = 28

    /** A dropped key's two minutes. */
    const val FLOOR_TICKS = 200

    val KEYS: Set<Int> = (KEY0 until KEY0 + MAX).toSet()

    fun isKey(id: Int): Boolean = id in KEYS

    /**
     * Takes every loot key out of [player]'s backpack, as a death that loses items does, returning each key's loot
     * and emptying it: what goes to a PvP killer, or nothing at all.
     */
    fun takeAll(player: Player): List<List<InvObj>> {
        val loot = ArrayList<List<InvObj>>()
        for ((slot, obj) in player.inventory.contents()) {
            if (!isKey(obj.id)) continue
            player.inventory[slot] = null
            val key = player.lootKeys[obj.id - KEY0]
            val objs = key.contents().map { it.second }
            key.clear()
            // A lost key's loot is no longer the player's to claim (Codex review on #1089).
            player.lootKeysTaken.remove(obj.id - KEY0)
            if (objs.isNotEmpty()) loot += objs
        }
        return loot
    }

    /**
     * Hands a PvP death's [loot] (what would have dropped) and the victim's [keys] to [killer] (a save key), by their
     * loot key settings: keys, the floor, or both. [floor] puts one of the victim's items down for the killer.
     */
    fun handOver(
        world: World,
        victim: Player,
        killer: String,
        loot: List<InvObj>,
        keys: List<List<InvObj>>,
        x: Int,
        z: Int,
        level: Int,
        floor: (InvObj) -> Unit,
    ) {
        val to = world.playerBySaveKey(killer)
        if (to == null || to.dead) {
            for (obj in loot) floor(obj)
            if (keys.isNotEmpty()) logger.info { "${victim.username}'s ${keys.size} loot keys destroyed: $killer is ${if (to == null) "offline" else "dead"}" }
            return
        }
        val toKeys = ArrayList<List<InvObj>>(keys)
        if (Skully.keysOn(world, to)) {
            val (kept, dropped) = loot.partition { inKey(world, to, it) }
            for (obj in dropped) floor(obj)
            if (kept.isNotEmpty()) toKeys += kept
        } else {
            for (obj in loot) floor(obj)
        }
        give(world, to, toKeys, x, z, level, floor)
    }

    /** Whether [obj] goes in [player]'s key rather than on the floor, by Skully's settings: his food setting covers potions too. */
    private fun inKey(world: World, player: Player, obj: InvObj): Boolean {
        val type = world.objTypes[obj.id] ?: ObjType(obj.id)
        if (Skully.foodToFloor(world, player) && (obj.id in world.foods.all || obj.id in world.potions.all)) return false
        if (Skully.valuablesToFloor(world, player) && world.itemPrices.deathValue(type) * obj.count >= Skully.threshold(world, player)) return false
        return true
    }

    /** Whether [player]'s key [index] is in use: in their backpack, or on the floor waiting for them. */
    private fun inUse(world: World, player: Player, index: Int): Boolean =
        player.inventory.count(KEY0 + index) > 0 || world.groundObjs.hasDropped(player, KEY0 + index)

    private fun give(world: World, player: Player, loots: List<List<InvObj>>, x: Int, z: Int, level: Int, floor: (InvObj) -> Unit) {
        val free = (0 until MAX).filterNot { inUse(world, player, it) }.toMutableList()
        var deleted = 0
        for (loot in loots) {
            val index = free.removeFirstOrNull()
            if (index == null) {
                deleted++
                logger.info { "${player.username} is at $MAX loot keys: a key of ${loot.size} items deleted" }
                continue
            }
            val key = player.lootKeys[index]
            key.clear()
            player.lootKeysTaken.remove(index)
            for (obj in loot) {
                val type = world.objTypes[obj.id] ?: ObjType(obj.id)
                val over = obj.count - key.add(type, obj.count)
                if (over > 0) floor(InvObj(obj.id, over))
            }
            val keyType = world.objTypes[KEY0 + index] ?: ObjType(KEY0 + index)
            if (player.trade != null || player.inventory.add(keyType, 1) == 0) {
                world.groundObjs.addPrivate(
                    keyType, 1, x, z, level, player.saveKey, FLOOR_TICKS, FLOOR_TICKS,
                    neverPublic = true, droppedBy = player.saveKey, merge = false,
                )
            }
        }
        if (deleted > 0) player.message(world.textFor(player)[LootKeyLines.LIMIT])
    }

    /** What [player]'s key [index] holds, for tests and commands. */
    fun loot(player: Player, index: Int): List<InvObj> = player.lootKeys[index].contents().map { it.second }
}
