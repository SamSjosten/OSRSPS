package osrsps.game.skill.construction

import io.github.oshai.kotlinlogging.KotlinLogging
import osrsps.game.Player
import osrsps.game.World
import osrsps.game.content.Emotes
import osrsps.game.content.arriveDelay
import osrsps.game.content.message
import osrsps.game.dialogue.Lines
import osrsps.game.npc.MoveRestrict
import osrsps.game.npc.Npc
import osrsps.game.npc.NpcSpawn
import osrsps.game.zone.ZoneLoc
import osrsps.map.CollisionMap
import osrsps.map.LineOfSight

private val logger = KotlinLogging.logger {}

object JesterLines : Lines("construction_jester", "Jester (Player-owned house games room)") {
    val COPIED = line("copied", "A copy of Jacky Jester's emote counted: {count} of ten (ours; no source)", "count")
    val WON = line("won", "Ten copies: {name} won Mimic-The-Jester (the Jester page: the first to copy ten wins; no source for the words)", "name")
    val NOT_OWNER = line("not_owner", "Banish by a guest (ours; no source)")
}

/**
 * The games room's Jester (step CON6i, its second game). Sources: the Jester and Jacky Jester pages (read 2026-11-29,
 * notes in the project's construction/wiki-games-room-6hi.md), and the cache:
 * - the game is built as `poh_mime_jester` (13390, Activate), a box with the jester in it (two models and an
 *   animation); `poh_mime_jester2` (13391, Activate) is the box alone, its first model;
 * - the jester is `poh_mimic` (NPC 155, Jacky Jester, Banish).
 *
 * The rules (the Wiki): activating summons Jacky Jester; anyone within his 7x7 area who can see him plays
 * Mimic-The-Jester; he does default emotes, and the first to copy ten of them wins; after a win he goes back in his box,
 * and Banish sends him back too.
 *
 * INFERRED from the cache: while he is out, the box stands empty (13391). GUESSED: he stands on the free tile beside
 * the box nearest whoever activated it; his emotes are the emote tab's first 22 (Yes to Salute, the ones every
 * account has) at random, one every [EMOTE_TICKS]; a copy counts when the emote tab's same emote
 * is done before his next one, once for each player and emote, and a wrong one costs nothing; the seeing is either way
 * ([LineOfSight.clearEitherWay]); only the owner banishes him; the empty box's Activate does nothing; a room or house
 * going takes him away as it does a combat dummy ([Houses] clears `dummies`). The messages have no source.
 */
class Jester(private val world: World, private val houses: Houses, private val collision: CollisionMap) {
    private class Game(val npc: Npc, val fixed: Int?) {
        /** The emote tab index he did last, and each turn's number, so a timer set for one turn doesn't run the next. */
        var wanted = -1
        var turn = 0
        val copied = HashSet<String>()
        val scores = LinkedHashMap<String, Int>()
    }

    private val games = HashMap<Npc, Game>()

    /** The emote set with `::jester` for each player's jesters, in place of random ones ([osrsps.game.command.registerConstructionCommands]). */
    private val testEmotes = java.util.WeakHashMap<Player, Int>()

    fun setTestEmote(player: Player, emote: Int?) {
        if (emote == null) testEmotes.remove(player) else testEmotes[player] = emote
    }

    fun register() {
        world.handlers.onLoc(GAME, ACTIVATE) { op -> arriveDelay(); activate(player, op.loc ?: return@onLoc) }
        world.handlers.onLoc(EMPTY_BOX, ACTIVATE) { arriveDelay() }
        world.handlers.onNpc(JESTER, BANISH) { op -> arriveDelay(); banish(player, op.npc ?: return@onNpc) }
    }

    private fun activate(player: Player, loc: ZoneLoc) {
        val house = houses.houseAt(loc.x, loc.z) ?: return
        val slot = Houses.slot(loc.x, loc.z, loc.level, loc.layer)
        if (slot in house.dummies || world.locs[loc.x, loc.z, loc.level, loc.layer] != loc) return
        val type = world.npcTypes[JESTER] ?: return
        val (x, z) = beside(loc, player) ?: return
        val npc = world.spawnNpc(NpcSpawn(type, x, z, loc.level, restrict = MoveRestrict.NOMOVE, source = "house jester", respawns = false)) ?: return
        world.locs.setPermanent(loc.x, loc.z, loc.level, loc.layer, loc.copy(id = EMPTY_BOX))
        house.dummies[slot] = CombatRoom.Attached(npc, loc)
        games.keys.removeAll { world.npcs[it.index] !== it }
        val game = Game(npc, testEmotes[player])
        games[npc] = game
        logger.info { "${player.username} started the jester in ${house.owner}'s house" }
        perform(game)
    }

    /**
     * The tile he comes out onto: of those around the box a player could stand on, the nearest [player], so players can
     * reach him to Banish him (the box itself blocks) and whoever let him out can see him.
     */
    private fun beside(loc: ZoneLoc, player: Player): Pair<Int, Int>? {
        val tiles = (0 until BOX_SIZE).map { loc.x + it to loc.z - 1 } + (0 until BOX_SIZE).map { loc.x - 1 to loc.z + it } +
            (0 until BOX_SIZE).map { loc.x + BOX_SIZE to loc.z + it } + (0 until BOX_SIZE).map { loc.x + it to loc.z + BOX_SIZE }
        return tiles.filter { (x, z) -> world.canStand(x, z, loc.level) && !(x == player.x && z == player.z) }
            .minByOrNull { (x, z) -> maxOf(kotlin.math.abs(x - player.x), kotlin.math.abs(z - player.z)) }
    }

    private fun alive(game: Game) = games[game.npc] === game && world.npcs[game.npc.index] === game.npc

    /** He does an emote, and another [EMOTE_TICKS] later while he is out. */
    private fun perform(game: Game) {
        if (!alive(game)) return
        val turn = ++game.turn
        game.wanted = game.fixed ?: EMOTES[world.random.nextInt(EMOTES.size)]
        game.copied.clear()
        Emotes.EMOTES[game.wanted]?.let { game.npc.effects.anim(it.anim) }
        world.npcScripts.later(EMOTE_TICKS) { if (game.turn == turn) perform(game) }
    }

    /** Whether [player] is in [game]'s 7x7 area and can see him. */
    private fun watching(player: Player, game: Game): Boolean {
        val npc = game.npc
        if (player.level != npc.level || kotlin.math.abs(player.x - npc.x) > AREA || kotlin.math.abs(player.z - npc.z) > AREA) return false
        return npc.covers(player.x, player.z) || LineOfSight.clearEitherWay(collision, npc.level, npc.x, npc.z, 1, player.x, player.z)
    }

    /** [player] did emote [index] from the emote tab: a copy for each jester they are watching that did it last. */
    fun emoted(player: Player, index: Int) {
        if (games.isEmpty()) return
        for (game in games.values.toList()) {
            if (!alive(game) || game.wanted != index || player.saveKey in game.copied || !watching(player, game)) continue
            game.copied += player.saveKey
            val score = (game.scores[player.saveKey] ?: 0) + 1
            game.scores[player.saveKey] = score
            world.message(player, JesterLines.COPIED, "count" to score)
            if (score >= COPIES) won(game, player)
        }
    }

    /** Ten copies: everyone who played is told, and he goes back in his box. */
    private fun won(game: Game, winner: Player) {
        for (player in world.onlinePlayers) if (player.saveKey in game.scores) world.message(player, JesterLines.WON, "name" to winner.username)
        logger.info { "${winner.username} won the jester: ${game.scores}" }
        world.prizeChest.won(winner, game.npc.x, game.npc.z)
        back(game.npc)
    }

    /** Banish: he goes back in his box (the owner's only). */
    private fun banish(player: Player, npc: Npc) {
        val house = houses.houseAt(npc.x, npc.z) ?: return
        if (house.owner != player.saveKey) return world.message(player, JesterLines.NOT_OWNER)
        back(npc)
    }

    private fun back(npc: Npc) {
        games.remove(npc)
        val house = houses.houseAt(npc.x, npc.z)
        val entry = house?.dummies?.entries?.firstOrNull { it.value.npc === npc }?.toPair()
        world.removeNpc(npc)
        if (house == null || entry == null) return
        val (slot, attached) = entry
        house.dummies.remove(slot)
        val loc = attached.loc
        world.locs.setPermanent(loc.x, loc.z, loc.level, loc.layer, loc)
    }

    /** The emote [npc] did last (an emote tab index), or -1, for tests. */
    internal fun wantedOf(npc: Npc): Int = games[npc]?.wanted ?: -1

    /** How many emotes [npc] has done since he came out, for tests. */
    internal fun turnOf(npc: Npc): Int = games[npc]?.turn ?: 0

    companion object {
        /** The built game (poh_mime_jester), its empty box (poh_mime_jester2), and Activate on both. */
        const val GAME = 13390
        const val EMPTY_BOX = 13391
        const val ACTIVATE = 1

        /** The box covers 2x2 tiles (the cache). */
        const val BOX_SIZE = 2

        /** Jacky Jester (poh_mimic) and his Banish. */
        const val JESTER = 155
        const val BANISH = 1

        const val COPIES = 10
        const val AREA = 3
        const val EMOTE_TICKS = 6

        /** The emote tab's emotes every account has: Yes (0) to Salute (21). */
        val EMOTES = (0..21).toList()

        val INSTANCE_LOCS = setOf(EMPTY_BOX)
    }
}
