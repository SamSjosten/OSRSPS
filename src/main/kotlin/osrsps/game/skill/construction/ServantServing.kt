package osrsps.game.skill.construction

import io.github.oshai.kotlinlogging.KotlinLogging
import osrsps.game.Player
import osrsps.game.Skill
import osrsps.game.World
import osrsps.game.content.arriveDelay
import osrsps.game.content.message
import osrsps.game.dialogue.ChatAnim
import osrsps.game.dialogue.Dialogue
import osrsps.game.dialogue.Line
import osrsps.game.dialogue.Lines

private val logger = KotlinLogging.logger {}

/**
 * The servants' serving and the bell-pull (step CON9e), from Transcript:Butler and Transcript:Demon butler; each
 * servant's own lines are [of]. Words in the project's words-con9e-serving.txt.
 */
object ServantServingLines : Lines("construction_servant_serving", "Transcript:Butler and Transcript:Demon butler") {
    val SERVE = line("serve", "In the house: the option to serve something")
    val TEA = line("tea", "Serve: tea")
    val DINNER = line("dinner", "Serve: dinner")
    val DRINKS = line("drinks", "Serve: drinks")
    val SERVE_DRINKS = line("serve_drinks", "Serve drinks: the player's line")
    val YES_PLEASE = line("yes_please", "Tea: the option taking milk, which the player then says")
    val NO_THANKS = line("no_thanks", "Tea: the option without milk, which the player then says")
    val DONT_WANT = line("dont_want", "Tea: the option refusing it")
    val NO_ROOM = line("no_room", "Tea with a full backpack (GUESSED words)")
    val DRINK_TEA = line("drink_tea", "Drink on a house cup of tea (GUESSED words)")
    val EMPTY_TEA = line("empty_tea", "Empty on a house cup of tea (GUESSED words)")

    private val own = HashMap<Pair<Servants.Servant, String>, Line>()

    init {
        for (servant in Servants.Servant.entries) {
            val name = servant.title
            fun add(part: String, where: String) { own[servant to part] = line("${servant.key}_$part", "$name: $where") }
            add("rang", "called by the bell-pull")
            add("tea_ready", "asked for tea: it will be ready shortly")
            add("tea_served", "the tea: milk?")
            add("no_kitchen", "asked for tea without kitchen shelves")
            add("dinner", "asked for dinner, before looking for the table")
            add("no_table", "asked for dinner without a dining table")
            add("no_barrel", "asked for drinks without an ale barrel")
        }
    }

    fun of(servant: Servants.Servant, part: String): Line = own.getValue(servant to part)
}

/**
 * The servants' serving and the bell-pull (step CON9e). Sources: the Servant page's Template:Servant services, the Bell
 * pull space and Cup of tea (Player-owned house) pages, and the Butler's and Demon butler's transcripts (read
 * 2026-11-29, notes in the project's construction/wiki-servants.md), and the cache (poh_bellpull_1 to 3, 13307 to
 * 13309, Ring; poh_claycup_tea 7730, poh_chinacup_tea 7733, poh_giltchinacup_tea 7736, each with a milky form one id on).
 *
 * From the Wiki:
 * - Ring on any bell-pull calls the owner's servant at once.
 * - Tea is poured into the cup the kitchen's shelves hold: clay for wooden shelves 1 and 2 and oak shelves 1 (+1
 *   Construction), porcelain for wooden shelves 3, oak shelves 2 and teak shelves 1 (+2), trimmed porcelain for teak
 *   shelves 2 (+3); milk only changes its look. It can't leave the house.
 * - Dinner needs a dining table, and drinks an ale barrel (the Butler's refusals).
 *
 * GUESSED: the servant comes to stand beside the ringer; tea takes [TEA_TICKS] to make, is free and isn't one of the
 * eight paid trips; drinking it leaves its empty cup and boosts Construction from the base level as a potion does;
 * a ring with the servant away on a trip does nothing.
 * Left out: dinner and drinks with the table or barrel built (their transcripts are missing, and the barrels' drinks
 * aren't built: [Kitchen]), the House Options' Call Servant (step CON11), and greeting guests (CON11).
 */
class ServantServing(private val world: World, private val houses: Houses, private val servants: Servants) {
    fun register() {
        for (pull in BELL_PULLS) {
            world.handlers.onLoc(pull, RING) { op ->
                arriveDelay()
                val loc = op.loc ?: return@onLoc
                val house = houses.houseAt(loc.x, loc.z) ?: return@onLoc
                if (house.owner != player.saveKey) return@onLoc
                val servant = player.house?.servant ?: return@onLoc
                if (world.servantJobs.away(player)) return@onLoc
                val npc = world.npcs.all.firstOrNull { it.type.id == servant.npc && houses.houseAt(it.x, it.z) === house } ?: return@onLoc
                if (npc.level == player.level) world.servantJobs.beside(player)?.let { (x, z) -> world.npcs.teleport(npc, x, z) }
                logger.info { "${player.username} rang for the ${servant.title}" }
                world.dialogues.start(this, npc) { with(servants) { inHouse(servant, npc, rang = true) } }
            }
        }
        for ((tea, cup) in TEAS) {
            world.handlers.onObj(tea, DRINK) { op ->
                if (player.inventory[op.sub]?.id != tea) return@onObj
                player.inventory[op.sub] = osrsps.game.InvObj(cup, 1)
                boost(player, BOOSTS.getValue(tea))
                world.message(player, ServantServingLines.DRINK_TEA)
            }
            world.handlers.onObj(tea, EMPTY) { op ->
                if (player.inventory[op.sub]?.id != tea) return@onObj
                player.inventory[op.sub] = osrsps.game.InvObj(cup, 1)
                world.message(player, ServantServingLines.EMPTY_TEA)
            }
        }
    }

    private fun boost(player: Player, amount: Int) {
        val skills = player.skills
        val base = skills.baseLevel(Skill.CONSTRUCTION)
        val current = skills.currentLevel(Skill.CONSTRUCTION)
        val boosted = minOf(base + amount, current + amount)
        if (boosted > current) skills.setCurrentLevel(Skill.CONSTRUCTION, boosted)
    }

    /** Serve...: tea, dinner or drinks. */
    internal suspend fun Dialogue.serve(servant: Servants.Servant) = with(ServantServingLines) {
        val state = player.house ?: return@with
        when (choice(TEA, DINNER, DRINKS)) {
            1 -> tea(servant, state)
            2 -> {
                chatNpc(ChatAnim.HAPPY, of(servant, "dinner"))
                if (state.rooms.none { room -> room.built.values.any { it in DINING_TABLES } }) chatNpc(ChatAnim.SAD, of(servant, "no_table"))
            }
            3 -> {
                chatPlayer(ChatAnim.HAPPY, SERVE_DRINKS)
                if (state.rooms.none { room -> room.built.values.any { it in BARRELS } }) chatNpc(ChatAnim.SAD, of(servant, "no_barrel"))
            }
        }
    }

    private suspend fun Dialogue.tea(servant: Servants.Servant, state: HouseState) = with(ServantServingLines) {
        val tier = teaTier(state) ?: return@with chatNpc(ChatAnim.SAD, of(servant, "no_kitchen"))
        chatNpc(ChatAnim.HAPPY, of(servant, "tea_ready"))
        delay(TEA_TICKS)
        chatNpc(ChatAnim.HAPPY, of(servant, "tea_served"))
        val milky = when (choice(YES_PLEASE, NO_THANKS, DONT_WANT)) {
            1 -> true.also { chatPlayer(ChatAnim.HAPPY, YES_PLEASE) }
            2 -> false.also { chatPlayer(ChatAnim.NEUTRAL, NO_THANKS) }
            else -> return@with
        }
        // Still in the house: the tea can't leave it.
        if (houses.houseAt(player.x, player.z)?.owner != player.saveKey) return@with
        val id = TEA_IDS[tier] + if (milky) 1 else 0
        val type = world.objTypes[id] ?: return@with
        if (player.inventory.add(type, 1) <= 0) return@with mesbox(NO_ROOM)
    }

    /** The best cup [state]'s kitchen shelves hold: 0 clay, 1 porcelain, 2 trimmed porcelain; null for no shelves. */
    private fun teaTier(state: HouseState): Int? =
        state.rooms.filter { it.type == RoomType.KITCHEN }.flatMap { it.built.values }
            .mapNotNull { loc -> SHELF_TIERS[loc] ?: SHELF_TIERS[loc - CROCKERY_OFFSET] }.maxOrNull()

    companion object {
        const val RING = 1
        const val DRINK = 1
        const val EMPTY = 3

        /** How long tea takes (GUESSED). */
        const val TEA_TICKS = 3

        /** poh_bellpull_1 to 3. */
        val BELL_PULLS = listOf(13307, 13308, 13309)

        /** The teas: clay, porcelain and trimmed porcelain (each milky one id on). */
        private val TEA_IDS = listOf(7730, 7733, 7736)

        /** Each tea, plain and milky, with the empty cup it leaves (poh_claycup_empty 7728, poh_chinacup_empty 7732, poh_giltchinacup_empty 7735). */
        val TEAS: Map<Int, Int> = mapOf(7730 to 7728, 7731 to 7728, 7733 to 7732, 7734 to 7732, 7736 to 7735, 7737 to 7735)
        private val BOOSTS: Map<Int, Int> = mapOf(7730 to 1, 7731 to 1, 7733 to 2, 7734 to 2, 7736 to 3, 7737 to 3)

        /** The shelves (poh_kitchen_shelves_1 to 7: wooden 1 to 3, oak 1 and 2, teak 1 and 2) by tier; their crockery forms are 7 ids on. */
        private val SHELF_TIERS: Map<Int, Int> = mapOf(13545 to 0, 13546 to 0, 13547 to 1, 13548 to 0, 13549 to 1, 13550 to 1, 13551 to 2)
        private const val CROCKERY_OFFSET = 7

        /** poh_diningtable_1 to 7 and poh_barrel_1 to 6. */
        private val DINING_TABLES = 13293..13299
        private val BARRELS = 13568..13573
    }
}
