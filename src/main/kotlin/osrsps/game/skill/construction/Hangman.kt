package osrsps.game.skill.construction

import io.github.oshai.kotlinlogging.KotlinLogging
import osrsps.game.FrameSlot
import osrsps.game.Player
import osrsps.game.World
import osrsps.game.content.arriveDelay
import osrsps.game.content.message
import osrsps.game.dialogue.Lines
import osrsps.game.npc.MoveRestrict
import osrsps.game.npc.Npc
import osrsps.game.npc.NpcSpawn
import osrsps.game.zone.ZoneLoc

private val logger = KotlinLogging.logger {}

object HangmanLines : Lines("construction_hangman", "Hangman game (Player-owned house games room)") {
    /** The Wiki's list of answers, one key an entry in its order (FALADOR and GARGOYLE are listed twice there). */
    val WORDS = (1..WORD_COUNT).map { line("word_$it", "Hangman answer $it of the Hangman page's Possible answers list (the Wiki, read 2026-11-28)") }
    val NO_WORDS = line("no_words", "Activate on the Hangman game when no answer has words in the dialogue file (ours; no source)")
    val WON = line("won", "The word filled in: {name} won (the Hangman page: the winner is whoever fills in the word; no source for the words)", "name")
    val LOST = line("lost", "The figure complete: the guesser loses (the Hangman page; no source for the words)")
    val WRONG = line("wrong", "A wrong guess: a piece is added to the figure (the Hangman page; no source for the words)")
    val NOT_OWNER = line("not_owner", "Banish by a guest (ours; no source)")

    const val WORD_COUNT = 100
}

/**
 * The games room's Hangman game (step CON6i, its first game). Sources: the Hangman page (read 2026-11-28, notes in the
 * project's construction/wiki-games-room-6hi.md), and the cache:
 * - the game is built as `poh_hangman_chest` (13404, Activate); the mannequin is `poh_hangman_armour1` to `_armour9`
 *   (144 to 152, Guess-letter and Banish), and `_armour10` (153, Reset and Banish);
 * - Guess-letter's window is interface 393 (`poh_hangman`, an if1): letters A to Z are components 0 to 25, the GUESS
 *   button 27, the letters typed for it 28, and the word 29;
 * - the rules (the Wiki): guess a letter; a right one fills every blank it matches, a wrong one adds a piece to the
 *   figure, and a complete figure loses. GUESS takes up to five letters in any order: if any is wrong none shows. The
 *   winner is whoever fills in the word. The answers are the Wiki's list, their words in the dialogue file.
 *
 * INFERRED from the cache: the figure has nine pieces, one a stage of the mannequin, so the ninth wrong guess shows
 * `_armour10` and loses. GUESSED: the mannequin stands in the game's place, as an attack stone does (the cache has no
 * open form); a wrong GUESS adds one piece; the guessed letters' buttons are hidden; a win starts a new word; Reset after
 * a loss starts one too; anyone in the house may play and only the owner banishes it; a room or house going takes it
 * away as it does a combat dummy ([Houses] clears `dummies`). The messages have no source.
 */
class Hangman(private val world: World, private val houses: Houses) {
    private class Game(val npc: Npc, var word: String) {
        val guessed = HashSet<Char>()

        /** Single letters guessed wrong: their buttons go too, though they aren't in the word (Codex review on #1077). */
        val tried = HashSet<Char>()
        var wrong = 0
        val viewers = java.util.WeakHashMap<Player, MutableList<Char>?>()
        fun shown(): String = word.map { if (it in guessed) it else '_' }.joinToString("")
        fun solved(): Boolean = word.all { it in guessed }
    }

    private val games = HashMap<Npc, Game>()

    /** Words set with `::hangman` for each player's games, in place of the answers ([osrsps.game.command.registerConstructionCommands]). */
    private val testWords = java.util.WeakHashMap<Player, String>()

    fun setTestWord(player: Player, word: String?) {
        if (word == null) testWords.remove(player) else testWords[player] = word
    }

    fun register() {
        world.handlers.onLoc(GAME, ACTIVATE) { op -> arriveDelay(); activate(player, op.loc ?: return@onLoc) }
        for (stage in STAGES) world.handlers.onNpc(stage, GUESS_LETTER) { op -> arriveDelay(); open(player, op.npc ?: return@onNpc) }
        world.handlers.onNpc(LOST_STAGE, RESET) { op -> arriveDelay(); reset(player, op.npc ?: return@onNpc) }
        for (stage in STAGES + LOST_STAGE) world.handlers.onNpc(stage, BANISH) { op -> arriveDelay(); banish(player, op.npc ?: return@onNpc) }
        world.interfaces.onClose(WINDOW) { player -> for (game in games.values) game.viewers.remove(player) }
    }

    /** [player]'s `::hangman` word, or a word from the list whose words the dialogue file has, or null when none has. */
    private fun pickWord(player: Player?): String? {
        player?.let { testWords[it] }?.let { return it }
        val text = world.dialogueText
        val words = HangmanLines.WORDS.filter { text.has(it) }.map { text[it].uppercase().filter { c -> c in 'A'..'Z' } }.filter { it.isNotEmpty() }
        return if (words.isEmpty()) null else words[world.random.nextInt(words.size)]
    }

    private fun activate(player: Player, loc: ZoneLoc) {
        val house = houses.houseAt(loc.x, loc.z) ?: return
        val slot = Houses.slot(loc.x, loc.z, loc.level, loc.layer)
        if (slot in house.dummies || world.locs[loc.x, loc.z, loc.level, loc.layer] != loc) return
        val word = pickWord(player) ?: return world.message(player, HangmanLines.NO_WORDS)
        val type = world.npcTypes[STAGES.first()] ?: return
        val npc = world.spawnNpc(NpcSpawn(type, loc.x, loc.z, loc.level, restrict = MoveRestrict.NOMOVE, source = "house hangman", respawns = false)) ?: return
        world.locs.setPermanent(loc.x, loc.z, loc.level, loc.layer, null)
        house.dummies[slot] = CombatRoom.Attached(npc, loc)
        games.keys.removeAll { world.npcs[it.index] !== it }
        games[npc] = Game(npc, word)
        logger.info { "${player.username} started hangman in ${house.owner}'s house" }
    }

    private fun gameOf(npc: Npc): Game? = games[npc]?.takeIf { world.npcs[npc.index] === npc }

    /** Guess-letter: the window, showing the word as far as it is guessed. */
    private fun open(player: Player, npc: Npc) {
        val game = gameOf(npc) ?: return
        if (game.wrong >= PIECES || game.solved()) return
        world.interfaces.closeModals(player)
        world.interfaces.openModal(player, FrameSlot.MAINMODAL, WINDOW)
        game.viewers[player] = null
        draw(player, game)
    }

    private fun draw(player: Player, game: Game) {
        world.interfaces.setText(player, WINDOW, WORD, game.shown())
        world.interfaces.setText(player, WINDOW, TYPED, game.viewers[player]?.joinToString("") ?: "")
        for (i in 0 until LETTERS) world.interfaces.setHidden(player, WINDOW, i, ('A' + i).let { it in game.guessed || it in game.tried })
    }

    /** A click on the window; false when it isn't this window. */
    fun click(player: Player, interfaceId: Int, component: Int): Boolean {
        if (interfaceId != WINDOW) return false
        if (player.modals[FrameSlot.MAINMODAL] != WINDOW) return true
        val game = games.values.firstOrNull { player in it.viewers } ?: return true
        if (world.npcs[game.npc.index] !== game.npc || game.wrong >= PIECES || game.solved()) return true
        val typing = game.viewers[player]
        when {
            component in 0 until LETTERS -> {
                val letter = 'A' + component
                if (letter in game.guessed || letter in game.tried) return true
                if (typing != null) {
                    if (letter !in typing && typing.size < MULTI_LETTERS) typing += letter
                    draw(player, game)
                    return true
                }
                guess(player, game, listOf(letter))
            }
            component == GUESS_BUTTON && typing == null -> {
                game.viewers[player] = ArrayList()
                draw(player, game)
            }
            component == GUESS_BUTTON -> {
                game.viewers[player] = null
                if (typing!!.isEmpty()) draw(player, game) else guess(player, game, typing)
            }
        }
        return true
    }

    /** [letters] guessed at once: all in the word show; any wrong adds one piece and none show. */
    private fun guess(player: Player, game: Game, letters: List<Char>) {
        if (letters.all { it in game.word }) {
            game.guessed += letters
        } else {
            game.wrong++
            // A single wrong letter is used up; a wrong GUESS shows nothing, so none of its letters is.
            if (letters.size == 1) game.tried += letters
            world.message(player, HangmanLines.WRONG)
            world.npcTypes[STAGES.getOrNull(game.wrong) ?: LOST_STAGE]?.let { world.npcs.transform(game.npc, it, Int.MAX_VALUE) }
        }
        when {
            game.solved() -> {
                for (viewer in game.viewers.keys.toList()) {
                    world.message(viewer, HangmanLines.WON, "name" to player.username)
                    world.interfaces.closeModals(viewer)
                }
                logger.info { "${player.username} won hangman" }
                world.prizeChest.won(player, game.npc.x, game.npc.z)
                newWord(game, player)
            }
            game.wrong >= PIECES -> {
                world.message(player, HangmanLines.LOST)
                for (viewer in game.viewers.keys.toList()) world.interfaces.closeModals(viewer)
                game.viewers.clear()
            }
            else -> for (viewer in game.viewers.keys) draw(viewer, game)
        }
    }

    private fun newWord(game: Game, player: Player?) {
        game.viewers.clear()
        game.word = pickWord(player) ?: game.word
        game.guessed.clear()
        game.tried.clear()
        game.wrong = 0
        world.npcTypes[STAGES.first()]?.let { world.npcs.transform(game.npc, it, Int.MAX_VALUE) }
    }

    /** Reset on the finished figure: a new word. */
    private fun reset(player: Player, npc: Npc) {
        val game = gameOf(npc) ?: return
        if (game.wrong >= PIECES) newWord(game, player)
    }

    /** Banish: the mannequin goes and the game's loc is back (the owner's only). */
    private fun banish(player: Player, npc: Npc) {
        val house = houses.houseAt(npc.x, npc.z) ?: return
        if (house.owner != player.saveKey) return world.message(player, HangmanLines.NOT_OWNER)
        val (slot, attached) = house.dummies.entries.firstOrNull { it.value.npc === npc }?.toPair() ?: return
        games.remove(npc)?.viewers?.keys?.toList()?.forEach { world.interfaces.closeModals(it) }
        house.dummies.remove(slot)
        world.removeNpc(npc)
        val loc = attached.loc
        world.locs.setPermanent(loc.x, loc.z, loc.level, loc.layer, loc)
    }

    /** The word [npc]'s game is on, for tests. */
    internal fun wordOf(npc: Npc): String? = games[npc]?.word

    companion object {
        /** The built game (poh_hangman_chest) and its Activate. */
        const val GAME = 13404
        const val ACTIVATE = 1

        /** The mannequin's stages with nothing to nine pieces short of whole (poh_hangman_armour1 to _armour9), and whole (_armour10). */
        val STAGES = (144..152).toList()
        const val LOST_STAGE = 153
        const val GUESS_LETTER = 1
        const val RESET = 1
        const val BANISH = 3

        /** Wrong guesses that complete the figure: the stages after the first. */
        const val PIECES = 9

        const val WINDOW = 393
        const val LETTERS = 26
        const val GUESS_BUTTON = 27
        const val TYPED = 28
        const val WORD = 29
        const val MULTI_LETTERS = 5

        val CACHE_NAMES: Map<Int, Pair<String, Map<Int, String>>> = mapOf(
            WINDOW to ("poh_hangman" to mapOf(0 to "poh_hangman_letter1", GUESS_BUTTON to "poh_hangman_guessbutton", TYPED to "poh_hangman_guessbox", WORD to "poh_hangman_wordbox")),
        )
    }
}
