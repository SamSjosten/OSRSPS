package osrsps.game.skill.construction

import io.github.oshai.kotlinlogging.KotlinLogging
import osrsps.game.Player
import osrsps.game.Skill
import osrsps.game.World
import osrsps.game.content.Ned
import osrsps.game.dialogue.ChatAnim
import osrsps.game.dialogue.Dialogue
import osrsps.game.dialogue.Line
import osrsps.game.dialogue.Lines
import osrsps.game.npc.Npc
import osrsps.game.npc.NpcSpawn

private val logger = KotlinLogging.logger {}

/**
 * The servants' lines, from each servant's Wiki transcript (Transcript:Rick, :Maid, :Cook (servant), :Butler, :Demon
 * butler); each servant's keys start with its own [Servants.Servant.key]. Words in the project's words-con9b-servants.txt.
 */
object ServantLines : Lines("construction_servant", "Transcript:Butler (and the other servants' transcripts)") {
    val WHAT_CAN_YOU_DO = line("what_can_you_do", "Any servant at the guild: the option asking what they can do, which the player then says")
    val PREVIOUS_JOBS = line("previous_jobs", "Any servant at the guild: the option asking about their previous jobs, which the player then says")
    val YOURE_HIRED = line("youre_hired", "Any servant at the guild: the option hiring them, which the player then says")
    val OWE_YOU = line("owe_you", "Hiring without the fee in the backpack: the player asking to owe it")
    val ALREADY = line("already", "Hiring with a servant already: the message box")
    val NEED_BEDROOM = line("need_bedroom", "Hiring without two bedrooms with beds: the message box")
    val FIRE = line("fire", "In the house: the option firing the servant (Transcript:Demon butler)")
    val FIRE_TITLE = line("fire_title", "In the house: the title of the menu asking whether to fire the servant (Transcript:Demon butler)")
    val FIRE_YES = line("fire_yes", "That menu: Yes (Transcript:Demon butler)")
    val FIRE_NO = line("fire_no", "That menu: No (Transcript:Demon butler)")
    val YOURE_FIRED = line("youre_fired", "Firing: the player's line (Transcript:Demon butler)")
    val NEVER_MIND = line("never_mind", "In the house: the option leaving the servant's menu (Transcript:Butler, used on logs)")

    /** Each servant's own lines, by [Servants.Servant] and name: greeting, what1.., jobs1.., low_level, no_cash, hired, talk, fired. */
    private val own = HashMap<Pair<Servants.Servant, String>, Line>()

    init {
        for (servant in Servants.Servant.entries) {
            val name = servant.title
            fun add(part: String, where: String, vararg args: String) { own[servant to part] = line("${servant.key}_$part", "$name: $where", *args) }
            add("greeting", "the guild's greeting")
            for (i in 1..servant.whatLines) add("what_$i", "what they can do, line $i")
            for (i in 1..servant.jobLines) add("jobs_$i", "their previous jobs, line $i")
            // Only the Demon butler's says the player's level.
            if (servant == Servants.Servant.DEMON_BUTLER) add("low_level", "hiring below their Construction level", "level")
            else add("low_level", "hiring below their Construction level")
            add("no_cash", "hiring without the fee: their answer")
            add("hired", "hired")
            add("talk", "Talk-to in the house (only the Butler's is on the Wiki)")
            add("fired", "fired in the house (only the Demon butler's is on the Wiki; the Butler's from his wages menu)")
        }
    }

    fun of(servant: Servants.Servant, part: String): Line = own.getValue(servant to part)
}

/** The Chief servant's lines, from the Wiki's Transcript:Chief servant. */
object ChiefServantLines : Lines("construction_chief_servant", "Transcript:Chief servant") {
    val WELCOME = line("welcome", "his greeting")
    val ABOUT = line("about", "With no servant: the option asking about servants, which the player then says")
    val ABOUT_1 = line("about_1", "About servants: line 1")
    val ABOUT_2 = line("about_2", "About servants: line 2")
    val ABOUT_3 = line("about_3", "About servants: line 3")
    val ABOUT_4 = line("about_4", "About servants: line 4")
    val DISMISS = line("dismiss", "With a servant: the option to dismiss them, which the player then says")
    val SURE = line("sure", "Dismissing: his question")
    val DISMISS_YES = line("dismiss_yes", "Dismissing: the option to go ahead, which the player then says")
    val DISMISS_NO = line("dismiss_no", "Dismissing: the option to keep them, which the player then says")
    val DISMISSED = line("dismissed", "Dismissed: his answer")
    val CAN_HIRE = line("can_hire", "The option asking to hire a servant, which the player then says")
    val NO_HOUSE = line("no_house", "Asking to hire, with no house")
    val NO_ROOM = line("no_room", "Asking to hire, without two bedrooms with beds")
    val HAS_ONE = line("has_one", "Asking to hire, with a servant already")
    val CERTAINLY = line("certainly", "Asking to hire, able to")
    val THANKS = line("thanks", "The option thanking him, which the player then says")
}

/**
 * The servants (step CON9b): hiring one at the Servants' Guild in East Ardougne, and having them in the house. Sources:
 * the Servant page, its Hiring servants template, the servants' and the Chief servant's transcripts (read 2026-11-29,
 * notes in the project's construction/wiki-servants.md), and the cache (`poh_servant_dogsbody` 221 Rick,
 * `_waiter_woman` 223 Maid, `_cook_woman` 225 Cook, `_maitre_d_man` 227 Butler, `_demon` 229 Demon butler,
 * `poh_chief_servant` 3095).
 *
 * The Wiki: hiring needs the servant's Construction level, two bedrooms with a bed in each, and no servant already; the
 * fee is paid from the backpack at once. The servant is fired by talking to them in the house or by the Chief servant.
 * Without both beds a hired servant isn't in the house.
 *
 * GUESSED: the servants wander the guild for everyone, the one a player hired too (live hides theirs); in the house
 * the servant appears in the second bedroom with a bed, a few tiles' wander, whenever the house is built
 * or its bedrooms and beds change; anyone's
 * Talk-to on a servant in a house that isn't theirs does nothing; the player says "You're hired!" to the Butler too
 * (his transcript skips it); every chathead expression. For now (until steps CON9c to e add the bank, the sawmill and
 * serving) the house Talk-to offered only firing and leaving it. Left out: greeting and leading guests (step CON11).
 */
class Servants(private val world: World, private val houses: Houses) {
    /**
     * [capacity] items a bank trip and [tripTicks] for one (step CON9c), and whether they go to the sawmill (step CON9d),
     * from the Wiki's Template:Hiring servants.
     */
    enum class Servant(
        val key: String, val title: String, val npc: Int, val level: Int, val fee: Int, val whatLines: Int, val jobLines: Int,
        val capacity: Int, val tripTicks: Int, val sawmill: Boolean,
    ) {
        RICK("rick", "Rick", 221, 20, 500, 1, 1, 6, 100, false),
        MAID("maid", "Maid", 223, 25, 1_000, 1, 3, 10, 50, false),
        COOK("cook", "Cook", 225, 30, 3_000, 1, 3, 16, 28, true),
        BUTLER("butler", "Butler", 227, 40, 5_000, 1, 3, 20, 20, true),
        DEMON_BUTLER("demon_butler", "Demon butler", 229, 50, 10_000, 2, 2, 26, 12, true);

        companion object {
            fun byKey(key: String): Servant? = entries.firstOrNull { it.key == key }
        }
    }

    fun register() {
        for (servant in Servant.entries) {
            world.handlers.onNpc(servant.npc, TALK_TO) { op ->
                val npc = op.npc ?: return@onNpc
                val house = houses.houseAt(npc.x, npc.z)
                if (house == null) {
                    world.dialogues.start(this, npc) { guild(servant) }
                } else if (house.owner == player.saveKey) {
                    world.dialogues.start(this, npc) { inHouse(servant, npc) }
                }
            }
        }
        world.handlers.onNpc(CHIEF, TALK_TO) { op -> world.dialogues.start(this, op.npc) { chief() } }
    }

    /** Whether [state] has two bedrooms with a bed each, to house a servant. */
    fun hasServantRoom(state: HouseState): Boolean = bedrooms(state).size >= 2

    private fun bedrooms(state: HouseState): List<HouseRoom> =
        state.rooms.filter { room -> room.type == RoomType.BEDROOM && room.built.values.any { it in Bedroom.BEDS } }

    private suspend fun Dialogue.guild(servant: Servant) = with(ServantLines) {
        chatNpc(ChatAnim.HAPPY, of(servant, "greeting"))
        when (choice(WHAT_CAN_YOU_DO, PREVIOUS_JOBS, YOURE_HIRED)) {
            1 -> {
                chatPlayer(ChatAnim.QUIZ, WHAT_CAN_YOU_DO)
                for (i in 1..servant.whatLines) chatNpc(ChatAnim.HAPPY, of(servant, "what_$i"))
            }
            2 -> {
                chatPlayer(ChatAnim.QUIZ, PREVIOUS_JOBS)
                for (i in 1..servant.jobLines) chatNpc(ChatAnim.NEUTRAL, of(servant, "jobs_$i"))
            }
            else -> hire(servant)
        }
    }

    private suspend fun Dialogue.hire(servant: Servant) = with(ServantLines) {
        val state = player.house
        when {
            player.skills.currentLevel(Skill.CONSTRUCTION) < servant.level -> {
                val line = of(servant, "low_level")
                return@with if ("level" in line.args) chatNpc(ChatAnim.LAUGH, line, "level" to player.skills.currentLevel(Skill.CONSTRUCTION)) else chatNpc(ChatAnim.NEUTRAL, line)
            }
            state?.servant != null -> return@with mesbox(ALREADY)
            state == null || !hasServantRoom(state) -> return@with mesbox(NEED_BEDROOM)
            player.inventory.count(COINS) < servant.fee -> {
                chatPlayer(ChatAnim.SAD, OWE_YOU)
                return@with chatNpc(ChatAnim.NEUTRAL, of(servant, "no_cash"))
            }
        }
        chatPlayer(ChatAnim.HAPPY, YOURE_HIRED)
        // Checked again after the line's wait: the coins, the house or a servant may have changed since.
        val now = player.house ?: return@with
        if (now.servant != null || !hasServantRoom(now) || player.inventory.count(COINS) < servant.fee) return@with
        Ned.take(player.inventory, COINS, servant.fee)
        now.servant = servant
        logger.info { "${player.username} hired the ${servant.title} for ${servant.fee} coins" }
        chatNpc(ChatAnim.HAPPY, of(servant, "hired"))
    }

    /**
     * Talk-to on [servant] in the owner's house, or the owner [rang] a bell-pull: wages and anything held first (step
     * CON9c), then their greeting, the last trip again, and their menu (Transcript:Butler).
     */
    internal suspend fun Dialogue.inHouse(servant: Servant, npc: Npc, rang: Boolean = false) = with(ServantLines) {
        val jobs = world.servantJobs
        if (!with(jobs) { settle(servant, npc) }) return@with
        chatNpc(ChatAnim.NEUTRAL, if (rang) ServantServingLines.of(servant, "rang") else of(servant, "talk"))
        if (with(jobs) { repeatLast(servant, npc) }) return@with
        // Only the Cook and the butlers go to the sawmill (step CON9d).
        val options = listOfNotNull(ServantServingLines.SERVE, ServantJobLines.GO_BANK, ServantJobLines.GO_SAWMILL.takeIf { servant.sawmill }, FIRE)
        when (options.getOrNull(choice(*options.toTypedArray()) - 1)) {
            ServantServingLines.SERVE -> with(world.servantServing) { serve(servant) }
            ServantJobLines.GO_BANK -> with(jobs) { bankMenu(servant, npc) }
            ServantJobLines.GO_SAWMILL -> chatNpc(ChatAnim.HAPPY, ServantJobLines.of(servant, "sawmill_ask"))
            FIRE -> {
                if (choice(FIRE_YES, FIRE_NO, title = text(FIRE_TITLE)) != 1) return@with
                firedHere(servant)
            }
            else -> Unit
        }
    }

    /** [Dialogue.player] fires [servant] to their face: the player's line, the servant's answer, and they go. */
    internal suspend fun Dialogue.firedHere(servant: Servant) = with(ServantLines) {
        chatPlayer(ChatAnim.ANGRY, YOURE_FIRED)
        // Fired before the answer's wait, so walking off during it doesn't keep them (Codex review on #1104).
        fire(player)
        chatNpc(ChatAnim.NEUTRAL, of(servant, "fired"))
    }

    private suspend fun Dialogue.chief() = with(ChiefServantLines) {
        chatNpc(ChatAnim.HAPPY, WELCOME)
        val hired = player.house?.servant != null
        when (choice(if (hired) DISMISS else ABOUT, CAN_HIRE, THANKS)) {
            1 -> if (hired) {
                chatPlayer(ChatAnim.NEUTRAL, DISMISS)
                chatNpc(ChatAnim.SAD, SURE)
                if (choice(DISMISS_YES, DISMISS_NO) == 1) {
                    chatPlayer(ChatAnim.NEUTRAL, DISMISS_YES)
                    fire(player)
                    chatNpc(ChatAnim.NEUTRAL, DISMISSED)
                } else {
                    chatPlayer(ChatAnim.NEUTRAL, DISMISS_NO)
                }
            } else {
                chatPlayer(ChatAnim.QUIZ, ABOUT)
                for (line in listOf(ABOUT_1, ABOUT_2, ABOUT_3, ABOUT_4)) chatNpc(ChatAnim.HAPPY, line)
            }
            2 -> {
                chatPlayer(ChatAnim.QUIZ, CAN_HIRE)
                val state = player.house
                chatNpc(
                    ChatAnim.NEUTRAL,
                    when {
                        state == null -> NO_HOUSE
                        !hasServantRoom(state) -> NO_ROOM
                        state.servant != null -> HAS_ONE
                        else -> CERTAINLY
                    },
                )
            }
            else -> chatPlayer(ChatAnim.HAPPY, THANKS)
        }
    }

    /** [player]'s servant goes: no longer hired, and out of any house of theirs that's open. */
    fun fire(player: Player) {
        val state = player.house ?: return
        val servant = state.servant ?: return
        state.servant = null
        state.servantUses = 0
        // Whatever they were carrying goes to the bank (the Wiki's Servant page), a trip under way ending here.
        world.servantJobs.dismissed(player)
        for (npc in world.npcs.all.toList()) {
            if (npc.type.id == servant.npc && houses.houseAt(npc.x, npc.z)?.owner == player.saveKey) world.removeNpc(npc)
        }
        logger.info { "${player.username} fired the ${servant.title}" }
    }

    /**
     * The servant in [house] of [state] where it belongs now: in the second bedroom with a bed while hired and housed,
     * and nowhere otherwise. Called when the house is built and whenever its rooms or furniture change, so removing a
     * bed or a bedroom sends the servant away and building one back brings them (Codex review on #1104).
     */
    fun settle(house: Houses.Open, state: HouseState) {
        val servant = state.servant
        val room = if (servant == null) null else bedrooms(state).getOrNull(1)
        val here = world.npcs.all.filter { npc -> npc.type.id in NPCS && houses.houseAt(npc.x, npc.z) === house }
        var kept = false
        for (npc in here) {
            // A servant away on a bank trip stays as they are, so building while they're gone keeps the trip (Codex
            // review on #1106); they're settled again by the next change after.
            val ours = !kept && servant != null && npc.type.id == servant.npc
            val stays = ours && (world.servantJobs.travelling(npc) || (room != null && inRoom(house, room, npc)))
            if (stays) kept = true else world.removeNpc(npc)
        }
        if (servant != null && room != null && !kept) arrive(house, servant, room)
    }

    private fun inRoom(house: Houses.Open, room: HouseRoom, npc: Npc): Boolean {
        val baseX = house.instance.baseX + (room.x shl 3)
        val baseZ = house.instance.baseZ + (room.z shl 3)
        return npc.level == room.floor && npc.x in baseX until baseX + 8 && npc.z in baseZ until baseZ + 8
    }

    /** [servant] stands in [room] of [house]. */
    private fun arrive(house: Houses.Open, servant: Servant, room: HouseRoom) {
        val type = world.npcTypes[servant.npc] ?: return
        val baseX = house.instance.baseX + (room.x shl 3)
        val baseZ = house.instance.baseZ + (room.z shl 3)
        val tile = SPOTS.map { (dx, dz) -> baseX + dx to baseZ + dz }.firstOrNull { (x, z) -> world.canStand(x, z, room.floor) } ?: return logger.info { "${house.owner}'s ${servant.title} has nowhere to stand" }
        val npc = world.spawnNpc(NpcSpawn(type, tile.first, tile.second, room.floor, wander = WANDER, source = "house servant", respawns = false))
        logger.info { "${house.owner}'s ${servant.title} is in the house at ${tile.first}, ${tile.second} (${npc != null})" }
    }

    companion object {
        const val TALK_TO = 1
        const val CHIEF = 3095
        const val COINS = 995

        /** Every servant's NPC. */
        private val NPCS: Set<Int> = Servant.entries.map { it.npc }.toSet()

        /** How far the servant wanders in the house (GUESSED). */
        const val WANDER = 2

        /** Tiles of the bedroom tried in turn for the servant, from its middle out (GUESSED). */
        private val SPOTS = listOf(3 to 3, 4 to 4, 3 to 4, 4 to 3, 2 to 2, 5 to 5, 2 to 5, 5 to 2)
    }
}
