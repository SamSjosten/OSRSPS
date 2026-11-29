package osrsps.game.skill.construction

import osrsps.game.Player
import osrsps.game.Skill
import osrsps.game.World
import osrsps.game.content.AltarLines
import osrsps.game.content.Bones
import osrsps.game.content.ChaosTemple
import osrsps.game.content.arriveDelay
import osrsps.game.content.message
import osrsps.game.content.prayAt
import osrsps.game.dialogue.Lines
import osrsps.game.script.QueueType
import osrsps.game.script.ScriptContext
import osrsps.game.zone.ZoneLoc

/**
 * The chapel's look by its icon (step CON8). Sources: the Chapel, Icon space, Altar space, Statue space and Window space
 * pages and the statues' and windows' own pages (read 2026-11-29, notes in the project's construction/wiki-chapel.md),
 * and the cache's loc names:
 * - the icon picks the chapel's god: a symbol or icon of Saradomin, Zamorak or Guthix (`poh_icon_1` to `_6`) that god,
 *   the icon of Bob (`_7`) Bob; with no icon it is Saradomin's;
 * - the altar is that god's (`poh_altar_saradomin_1` to `_7`, `_zamorak_`, `_guthix_`), Saradomin's for Bob (the Bob
 *   icon page: the altar isn't re-aligned);
 * - the statues are that god's or Bob's (`poh_statue_monk`, `_angel`, `_saradomin`; `_druid`, `_juna`, `_guthix`;
 *   `_lucien`, `_delrith`, `_zamorak`; `_bob1` to `_3`), small, medium and large;
 * - the decorative and stained-glass windows show that god's or Bob's symbol (`poh_rimmington_window_<god>` and
 *   `_<god>2`); the shuttered window has none.
 *
 * What is built is kept as the god's own locs, so the house shows them as they are; a build or a removal in a chapel
 * turns its altar, statues and windows to the god its icon gives ([retheme]), and the save check knows each by its
 * Saradomin form ([canonical]). Left out: the gnome child and Grid Master icons, which need items of their own.
 */
object Chapel {
    enum class God { SARADOMIN, ZAMORAK, GUTHIX, BOB }

    /** The icon locs (`poh_icon_1` to `_7`) and the god each gives. */
    val ICONS: Map<Int, God> = mapOf(
        13172 to God.SARADOMIN, 13173 to God.ZAMORAK, 13174 to God.GUTHIX,
        13175 to God.SARADOMIN, 13176 to God.ZAMORAK, 13177 to God.GUTHIX,
        13178 to God.BOB,
    )

    /** Each themed piece: its Saradomin form (what [FurnitureBuilds] builds) and its form for each god. */
    private val THEMED: Map<Int, Map<God, Int>> = buildMap {
        // The altars, oak to gilded: Saradomin's, Zamorak's and Guthix's of each tier are three ids in a row.
        for (tier in 0 until 7) {
            val saradomin = 13179 + tier * 3
            put(saradomin, mapOf(God.SARADOMIN to saradomin, God.ZAMORAK to saradomin + 1, God.GUTHIX to saradomin + 2, God.BOB to saradomin))
        }
        // The statues, small, medium and large.
        for (size in 0 until 3) {
            put(13271 + size, mapOf(God.SARADOMIN to 13271 + size, God.GUTHIX to 13274 + size, God.ZAMORAK to 13277 + size, God.BOB to 13280 + size))
        }
        // Rimmington's decorative and stained-glass windows.
        put(13258, mapOf(God.SARADOMIN to 13258, God.GUTHIX to 13256, God.ZAMORAK to 13260, God.BOB to 13254))
        put(13259, mapOf(God.SARADOMIN to 13259, God.GUTHIX to 13257, God.ZAMORAK to 13261, God.BOB to 13255))
    }

    /** Every themed form, by the Saradomin form it is a version of. */
    private val SARADOMIN_FORM: Map<Int, Int> = THEMED.flatMap { (saradomin, forms) -> forms.values.map { it to saradomin } }.toMap()

    /** Every god's altar, oak to gilded. */
    val ALTARS: List<Int> = (13179..13199).toList()

    /** The unlit torches and candlesticks (`poh_torch_1` to `_4`) and incense burners (`_5` to `_7`); each lit form is the id after. */
    val TORCHES: List<Int> = listOf(13200, 13202, 13204, 13206)
    val BURNERS: List<Int> = listOf(13208, 13210, 13212)
    val LAMPS: List<Int> = TORCHES + BURNERS

    /** The lamps' lit forms, shown in the house's instance only. */
    val LIT: Set<Int> = LAMPS.map { it + 1 }.toSet()

    /** [loc] as built: a lit lamp as its unlit form, anything else as it is. */
    fun unlit(loc: Int): Int = if (loc in LIT) loc - 1 else loc

    /** The altars' Prayer XP multipliers with no burner lit, in percent, oak to gilded (the Chapel page). */
    private val MULTIPLIERS = listOf(100, 110, 125, 150, 175, 200, 250)

    /** Altar [altar]'s multiplier in percent with [lit] incense burners lit: 50 more for each (the Chapel page). */
    fun multiplier(altar: Int, lit: Int): Int = MULTIPLIERS[(canonical(altar) - 13179) / 3] + 50 * lit.coerceIn(0, 2)

    /** A burner's burn in ticks at Firemaking [level] with [roll] (0 to level-1): 200 + level + roll (Construction/Lamp duration). */
    fun burnTicks(level: Int, roll: Int): Int = 200 + level + roll

    /** Every god's form of the themed pieces, for the house's instance handlers. */
    val THEMED_LOCS: Set<Int> = SARADOMIN_FORM.keys

    /** [loc] as [FurnitureBuilds] builds it: a god's altar, statue or window as Saradomin's, anything else as it is. */
    fun canonical(loc: Int): Int = SARADOMIN_FORM[loc] ?: loc

    /** The god [room]'s icon gives, Saradomin's with none. */
    fun god(room: HouseRoom): God = room.built.values.firstNotNullOfOrNull { ICONS[it] } ?: God.SARADOMIN

    /** Turns [room]'s altar, statues and windows to its icon's god; the hotspots whose loc changed. */
    fun retheme(room: HouseRoom): List<Int> {
        if (room.type != RoomType.CHAPEL) return emptyList()
        val god = god(room)
        val changed = ArrayList<Int>()
        for ((hotspot, loc) in room.built.entries.toList()) {
            val forms = THEMED[canonical(loc)] ?: continue
            val wanted = forms.getValue(god)
            if (wanted != loc) {
                room.built[hotspot] = wanted
                changed += hotspot
            }
        }
        return changed
    }
}

object ChapelLines : Lines("construction_chapel", "Chapel (Player-owned house)") {
    val PLEASED = line("pleased", "Bones offered on a chapel altar with not both incense burners lit (the Gilded altar page's words)")
    val VERY_PLEASED = line("very_pleased", "Bones offered on a chapel altar with both incense burners lit (the Gilded altar page's words)")
    val NEED_TINDERBOX = line("need_tinderbox", "Light on a chapel torch, candlestick or burner with no tinderbox (ours; no source)")
    val NEED_MARRENTILL = line("need_marrentill", "Light on an incense burner with no clean marrentill (the Lamp space page: one marrentill a burner; no source for the words)")
    val TORCH_LEVEL = line("torch_level", "Light on a torch or candlestick below 30 Firemaking (the torches' pages: 30 Firemaking to light; no source for the words)", "level")
    val LIT = line("lit", "A chapel torch, candlestick or burner lit (ours; no source)")
}

/**
 * The chapel's altar and lamps (step CON8b). Sources: the Chapel, Gilded altar, Lamp space and incense burner pages
 * (read 2026-11-29, notes in the project's construction/wiki-chapel.md), and the cache:
 * - every god's altar has Pray (op 1); the torches and candlesticks (`poh_torch_1` to `_4`) and the incense burners
 *   (`_5` to `_7`) have Light (op 1), their lit forms (`_lit`, the id after) only Remove, the burners' Re-light too.
 *
 * The Wiki: bones used on the altar are offered for their burying XP times the altar's multiplier, oak 100% up to
 * gilded 250%, and 50% more for each lit incense burner; with both lit the gods are "very" pleased, else pleased. A
 * burner is lit with a tinderbox and a clean marrentill and burns for 200 + the Firemaking level + a random 0 to level-1
 * ticks (Construction/Lamp duration). Torches and candlesticks need 30 Firemaking to light and do nothing more. Pray
 * recharges prayer points as other altars do.
 *
 * As the chaos altar ([osrsps.game.content.ChaosTemple]): an offering every [ChaosTemple.OFFER_TICKS] (GUESSED there)
 * while the player holds that bone and stays beside the altar, the first from the top left of the pack, with
 * `human_bone_sacrifice`; the XP rounded down to a tenth. GUESSED: the pleased message after each offering; one burner
 * lit only lights itself (a lamp build fills both lamp spaces); Re-light takes another marrentill and starts the burn
 * again; lighting gives no Firemaking XP and a torch takes nothing but the tinderbox; lit lamps aren't saved and a torch
 * stays lit while the house is loaded; anyone in the house may offer and light. Left out: the musical pieces' Play (no
 * source for what it does), and the gnome child and Grid Master forms.
 */
class ChapelRoom(private val world: World, private val houses: Houses) {
    fun register() {
        for (altar in Chapel.ALTARS) {
            world.handlers.onLoc(altar, PRAY) { prayAt(world) }
            world.handlers.onObjOnLoc(altar) { op -> offerOn(op.loc ?: return@onObjOnLoc, op.obj) }
        }
        for (lamp in Chapel.LAMPS) world.handlers.onLoc(lamp, LIGHT) { op -> arriveDelay(); light(player, op.loc ?: return@onLoc, lamp) }
        for (burner in Chapel.BURNERS) world.handlers.onLoc(burner + 1, RELIGHT) { op -> arriveDelay(); light(player, op.loc ?: return@onLoc, burner) }
    }

    private suspend fun ScriptContext.offerOn(altar: ZoneLoc, bone: Int) {
        if (Bones.XP_TENTHS[bone] == null) return world.message(player, AltarLines.WRATH)
        val fromMovement = player.lastMoveTick != tick
        arriveDelay()
        val wait = (player.nextAltarOfferTick - tick).toInt()
        if (wait > 0) queue(QUEUE, QueueType.WEAK, delay = if (fromMovement) wait - 1 else wait) { offer(altar, bone) }
        else offer(altar, bone, fromMovement)
    }

    /** One offering of [bone] on [altar], then the next queued, until the player moves away or runs out. */
    private fun ScriptContext.offer(altar: ZoneLoc, bone: Int, fromMovement: Boolean = false) {
        val base = Bones.XP_TENTHS[bone] ?: return
        if (!world.locs.exists(altar)) return
        val type = world.locs.types[altar.id]
        if (!ChaosTemple.besideAltar(altar, type?.width ?: 1, type?.length ?: 1, player.x, player.z, player.level)) return
        val slot = player.inventory.contents().firstOrNull { (_, obj) -> obj.id == bone }?.first ?: return
        val lit = litBurners(altar)
        player.anim(ChaosTemple.ANIM_OFFER)
        player.nextAltarOfferTick = tick + ChaosTemple.OFFER_TICKS
        player.inventory.remove(slot, 1)
        player.skills.addTenths(Skill.PRAYER, base * Chapel.multiplier(altar.id, lit) / 100)
        world.message(player, if (lit >= 2) ChapelLines.VERY_PLEASED else ChapelLines.PLEASED)
        if (player.inventory.count(bone) == 0L) return
        val delay = if (fromMovement) ChaosTemple.OFFER_TICKS - 1 else ChaosTemple.OFFER_TICKS
        queue(QUEUE, QueueType.WEAK, delay = delay) { offer(altar, bone) }
    }

    /** How many lit incense burners stand in [altar]'s room. */
    internal fun litBurners(altar: ZoneLoc): Int {
        val house = houses.houseAt(altar.x, altar.z) ?: return 0
        return house.hotspots.values.count { spot ->
            spot.id in LAMP_SPACES && spot.level == altar.level && spot.x shr 3 == altar.x shr 3 && spot.z shr 3 == altar.z shr 3 &&
                world.locs[spot.x, spot.z, spot.level, spot.layer]?.id?.let { it - 1 in Chapel.BURNERS } == true
        }
    }

    /** Light (or Re-light) on lamp [loc], whose unlit form is [unlit]. */
    private fun light(player: Player, loc: ZoneLoc, unlit: Int) {
        if (houses.houseAt(loc.x, loc.z) == null || !world.locs.exists(loc)) return
        if (player.inventory.count(TINDERBOX) == 0L) return world.message(player, ChapelLines.NEED_TINDERBOX)
        val burner = unlit in Chapel.BURNERS
        val level = player.skills.currentLevel(Skill.FIREMAKING)
        if (!burner && level < TORCH_LEVEL) return world.message(player, ChapelLines.TORCH_LEVEL, "level" to TORCH_LEVEL)
        if (burner) {
            val slot = player.inventory.contents().firstOrNull { it.second.id == MARRENTILL }?.first ?: return world.message(player, ChapelLines.NEED_MARRENTILL)
            player.inventory.remove(slot, 1)
            // A re-light starts the burn again from the unlit burner the house shows underneath.
            if (loc.id != unlit) world.locs.restore(loc.x, loc.z, loc.level, loc.layer)
            val shown = world.locs[loc.x, loc.z, loc.level, loc.layer] ?: return
            world.locs.replace(shown, unlit + 1, revertAfter = Chapel.burnTicks(level, world.random.nextInt(level.coerceAtLeast(1))))
        } else {
            world.locs.replace(loc, unlit + 1)
        }
        player.anim(LIGHT_ANIM)
        world.message(player, ChapelLines.LIT)
    }

    companion object {
        const val PRAY = 1
        const val LIGHT = 1
        const val RELIGHT = 1
        const val TINDERBOX = 590
        const val MARRENTILL = 251
        const val TORCH_LEVEL = 30
        const val QUEUE = "poh_altar_offer"

        /** The lamp spaces (`poh_chapel_3`, two to a chapel). */
        val LAMP_SPACES = setOf(15271)

        /** `human_firemaking` (733), the tinderbox's; GUESSED for a lamp. */
        const val LIGHT_ANIM = 733
    }
}
