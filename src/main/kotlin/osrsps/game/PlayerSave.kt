package osrsps.game

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import osrsps.game.combat.SpecialAttacks
import osrsps.game.combat.StatRestore
import osrsps.game.combat.Tolerance
import osrsps.game.skill.farming.FarmingSaves
import osrsps.game.skill.farming.FarmingState
import osrsps.game.skill.construction.HouseSaves
import osrsps.game.skill.construction.HouseState
import osrsps.game.trail.TrailProgress
import osrsps.game.trail.TrailSaves
import osrsps.game.social.FriendChats
import osrsps.game.social.FriendLists
import osrsps.game.ge.BuyLimitUse
import osrsps.game.ge.GeAccount
import osrsps.game.ge.GeOffer
import osrsps.game.ge.GeTrade
import osrsps.game.ge.OfferType
import osrsps.game.social.FriendsChatSettings
import osrsps.game.social.IgnoreLists
import osrsps.game.trade.TradeJournal
import osrsps.game.trade.offeredBy
import osrsps.map.Tile

private val logger = KotlinLogging.logger {}

/**
 * What a player keeps between sessions. Scripts, open interfaces and the route being walked are not kept: they are
 * gone after a logout on live too, apart from some timers (poison, farming) that come with the content that has them.
 */
class PlayerSave(
    val x: Int,
    val z: Int,
    val level: Int,
    val runEnergy: Int,
    /** Varps that aren't 0, by id, and the special attack energy ([SpecialAttacks.VARP_ENERGY]) whatever it is. */
    val varps: Map<Int, Int>,
    val skills: Map<Skill, SkillSave>,
    /** The inventory's filled slots, by slot. */
    val inventory: Map<Int, InvObj> = emptyMap(),
    /** What is worn, by [WearPos]. */
    val equipment: Map<Int, InvObj> = emptyMap(),
    /** The `::scenario` the player last started, null when they are not in one. */
    val scenario: String? = null,
    /** The player as they were before their first `::scenario`, which `::reset` puts back; kept over a logout. */
    val beforeScenario: PlayerSave? = null,
    /** When the account was made, in ms since 1970; null in saves written before it was kept. */
    val createdAt: Long? = null,
    /** Game ticks spent logged in. */
    val playedTicks: Long = 0,
    /** What charged items hold, by name; see [Charges]. */
    val charges: Map<String, Int> = emptyMap(),
    /** The bank's filled slots, by slot. */
    val bank: Map<Int, InvObj> = emptyMap(),
    /** The combat and other skills' boost cycles' segments; see [osrsps.game.combat.StatRestore.segment]. */
    val boostSegments: BoostSegments = BoostSegments(0, 0),
    /** The chatbox's filters. Like the boost segments, part of the header rather than the state ::reset puts back. */
    val chatFilters: ChatFilters = ChatFilters.DEFAULT,
    /** The friends list, oldest first. Part of the header too: ::reset doesn't touch it. */
    val friends: List<String> = emptyList(),
    /** Grand Exchange offers, by slot. */
    val geOffers: Map<Int, GeOffer> = emptyMap(),
    /** What the Grand Exchange buy limits have counted, by item. */
    val geLimits: List<BuyLimitUse> = emptyList(),
    /** The ignore list, oldest first, in the header like the friends list. */
    val ignores: List<String> = emptyList(),
    /** The Grand Exchange's trade history, newest first. */
    val geHistory: List<GeTrade> = emptyList(),
    /** Where aggressive monsters' tolerance is counted and how far it has got ([Tolerance]); part of the header. */
    val tolerance: ToleranceSave = ToleranceSave(null, null, 0),
    /** The last trade the player completed, which a leftover trade journal is checked against; see [TradeJournal]. */
    val lastTrade: String? = null,
    /** The player's own friends chat channel, in the header too. */
    val friendsChat: FriendsChatSettings = FriendsChatSettings.DEFAULT,
    /** Whose friends chat channel the player was in, to join again at login. */
    val friendsChatOwner: String? = null,
    /** Run went off because energy ran out, so the energy threshold setting may still turn it back on; see [Movement]. */
    val runRanOut: Boolean = false,
    /** A Bounty Hunter skip penalty's half-points kill still owed ([osrsps.game.content.BountyState.penaltyKillPending]; R71B-2, Codex review on #1107). */
    val bountyPenaltyKill: Boolean = false,
    /** Ticks left of the player's skull ([osrsps.game.combat.Skulls]), counted while logged in only; 0 for none. */
    val skullTicks: Int = 0,
    /** The players they attacked unprovoked and the ticks each may still hit back unskulled ([Player.attackedFirst]). */
    val attackedFirst: Map<String, Int> = emptyMap(),
    /** What the Grand Exchange's bot market has bought from the player against the buy limits, by item. */
    val geSellLimits: List<BuyLimitUse> = emptyList(),
    /**
     * Varps of our own that aren't 0, by name ([VarTypes.namedVarps]): their ids follow the cache the server loaded,
     * so a save names them and the server loading it gives each the id it has now.
     */
    val customVars: Map<String, Int> = emptyMap(),
    /** The Fractured Archive's loot not yet claimed, by slot ([osrsps.game.raid.ArchiveChestWindow]). */
    val archiveChest: Map<Int, InvObj> = emptyMap(),
    val lootingBag: Map<Int, InvObj> = emptyMap(),
    /** The farming patches and clock ([osrsps.game.skill.farming.FarmingState]), a copy of the player's. */
    val farming: FarmingState = FarmingState(),
    /** The player's house ([osrsps.game.skill.construction.HouseState]), a copy of theirs; null until they buy one. */
    val house: HouseState? = null,
    /** The player's trails under way ([osrsps.game.trail.TrailProgress]), a copy of theirs. */
    val trails: TrailProgress = TrailProgress(),
    /** The collection log's record, item to count, in the order first logged ([Player.collectionLog]). */
    val collectionLog: Map<Int, Int> = emptyMap(),
    /** The costume room's storage, item to count ([Player.costumes]). */
    val costumes: Map<Int, Int> = emptyMap(),
    /** How the player looks ([Player.look]); in the header, as ::reset doesn't change it. */
    val look: PlayerLook = PlayerLook.DEFAULT,
    /** What each loot key holds, by key and slot ([osrsps.game.content.LootKeys]); keys holding nothing are left out. */
    val lootKeys: Map<Int, Map<Int, InvObj>> = emptyMap(),
) {
    class BoostSegments(val combat: Int, val other: Int)

    class ToleranceSave(val older: Tile?, val newer: Tile?, val ticks: Int)

    class SkillSave(val tenths: Int, val currentLevel: Int)

    /**
     * Gives [player] this save's state. The player must be new: varps the save doesn't name are left as they are.
     * [inTick]: whether the login is in a tick's input rather than on a paused cycle, for the stat cycles (see
     * [osrsps.game.combat.BoostCycle.restart]).
     */
    fun applyTo(player: Player, inTick: Boolean = true) {
        player.x = x
        player.z = z
        player.level = level
        player.buildAreaZoneX = x shr 3
        player.buildAreaZoneZ = z shr 3
        player.scenario = scenario
        player.beforeScenario = beforeScenario
        // A save from before account ages were kept counts the account as made now.
        if (createdAt != null) player.createdAt = createdAt
        player.playedTicks = playedTicks
        StatRestore.resume(player.statTimers.combatBoost, boostSegments.combat, inTick)
        StatRestore.resume(player.statTimers.skillBoost, boostSegments.other, inTick)
        player.statTimers.hitpoints.restart(inTick)
        player.chatFilters = chatFilters
        player.friends.addAll(friends)
        player.ignores.addAll(ignores)
        player.tolerance.restore(tolerance.older, tolerance.newer, tolerance.ticks)
        player.lastTrade = lastTrade
        player.friendsChat = friendsChat
        player.friendsChatOwner = friendsChatOwner
        player.look = look
        applyState(player)
    }

    /**
     * Puts a player who is already in the world back to this save's state, apart from where they stand: the caller
     * teleports them, so the client is told. Varps the save doesn't name go to 0 and every slot is emptied first, so
     * nothing from before survives. The scenario fields are left to the caller too.
     */
    fun restoreTo(player: Player) {
        player.vars.forEachNonZero { varp, _ -> if (!holds(player.vars.types, varp)) player.vars[varp] = 0 }
        for (skill in Skill.entries) {
            if (skill !in skills) {
                // A save names every skill; one written by a server with fewer skills leaves the new ones as new.
                player.skills.setLevel(skill, PlayerSkills.newLevel(skill))
            }
        }
        player.inventory.clear()
        // A save counts the items in the guide prices screen as in the inventory, so they go from the screen.
        player.priceChecker.clear()
        player.equipment.clear()
        player.bank.clear()
        player.archiveChest.clear()
        player.collectionLog.clear()
        player.costumes.clear()
        player.lootingBag.clear()
        for (key in player.lootKeys) key.clear()
        player.charges.clear()
        player.sessionCharges.clear()
        player.ge.clear()
        applyState(player)
    }

    /** Whether this save has a value for [varp]: under its name for one of ours, by id for one of the cache's. */
    private fun holds(types: VarTypes, varp: Int): Boolean {
        val name = types.varpName(varp)
        return if (name != null) name in customVars else varp in varps
    }

    private fun applyState(player: Player) {
        player.runEnergy = runEnergy
        player.runRanOut = runRanOut
        player.bounty.penaltyKillPending = bountyPenaltyKill
        player.skullTicks = skullTicks
        // Saves from before exploit review 36 key these by the lowercased name ("some player"); now by save key
        // ("some_player"), as pvpDamage is. A key already a save key (with % escapes) is kept as it is.
        for ((name, ticks) in attackedFirst) {
            val key = if ('%' in name) name else SaveStore.saveKey(name) ?: name
            player.attackedFirst[key] = maxOf(ticks, player.attackedFirst[key] ?: 0)
        }
        val types = player.vars.types
        for ((varp, value) in varps) {
            if (varp >= types.cacheVarpCount) {
                // A revision can drop varps; losing one beats refusing the login. A varp past the cache's own is one of
                // ours under the id an earlier cache gave it, which would land on another var now: ours go by name.
                logger.warn { "Dropping saved varp $varp of ${player.username}: the cache has ${types.cacheVarpCount}" }
                continue
            }
            player.vars[varp] = value
        }
        for ((name, value) in customVars) {
            val varp = types.namedVarps[name]
            if (varp == null) {
                logger.warn { "Dropping saved var '$name' of ${player.username}: this server has no var of that name" }
                continue
            }
            player.vars[varp] = value
        }
        if (SpecialAttacks.VARP_ENERGY !in varps) player.vars[SpecialAttacks.VARP_ENERGY] = SpecialAttacks.FULL
        for ((skill, save) in skills) {
            player.skills.setTenths(skill, save.tenths)
            player.skills.setCurrentLevel(skill, save.currentLevel)
        }
        // Item ids aren't checked against the cache: live doesn't remove items between revisions.
        for ((slot, obj) in inventory) player.inventory[slot] = obj
        // Not checked against levels either: a save is what the player had, even if something has changed since.
        for ((slot, obj) in equipment) player.equipment[slot] = obj
        for ((slot, obj) in bank) player.bank[slot] = obj
        for ((slot, obj) in archiveChest) player.archiveChest[slot] = obj
        player.collectionLog.putAll(collectionLog)
        player.costumes.putAll(costumes)
        for ((slot, obj) in lootingBag) player.lootingBag[slot] = obj
        for ((key, objs) in lootKeys) for ((slot, obj) in objs) player.lootKeys[key][slot] = obj
        // Pick timers older saves kept, now in Player.sessionCharges, are left behind.
        for ((name, count) in charges) if (name !in NO_LONGER_SAVED) player.charges[name] = count
        for ((slot, offer) in geOffers) player.ge[slot] = offer
        for (use in geLimits) player.ge.limits[use.item] = use
        for (use in geSellLimits) player.ge.sellLimits[use.item] = use
        player.ge.history.addAll(geHistory)
        player.farming.replaceWith(farming)
        player.house = house?.copy()
        player.trails.replaceWith(trails)
    }

    fun toJson(username: String): String {
        val json = buildJsonObject {
            put("version", VERSION)
            // For whoever opens the file; the file name is what finds it.
            put("username", username)
            // Not part of the state ::reset puts back: time played and account age go on through scenarios.
            if (createdAt != null) put("createdAt", createdAt)
            put("playedTicks", playedTicks)
            // Not part of ::reset's state either: the cycles run on through scenarios as they do through logouts.
            putJsonObject("boostSegments") {
                put("combat", boostSegments.combat)
                put("other", boostSegments.other)
            }
            // And the chat filters, which are the client's settings rather than the account's state.
            if (chatFilters != ChatFilters.DEFAULT) {
                putJsonObject("chatFilters") {
                    put("public", chatFilters.public)
                    put("private", chatFilters.private)
                    put("trade", chatFilters.trade)
                }
            }
            if (friends.isNotEmpty()) putJsonArray("friends") { for (name in friends) add(name) }
            if (ignores.isNotEmpty()) putJsonArray("ignores") { for (name in ignores) add(name) }
            // And tolerance, which goes on by where the player stands, scenario or not.
            if (tolerance.newer != null) {
                putJsonObject("tolerance") {
                    putJsonArray("areas") {
                        for (center in listOfNotNull(tolerance.older, tolerance.newer)) {
                            addJsonObject {
                                put("x", center.x)
                                put("z", center.z)
                            }
                        }
                    }
                    put("ticks", tolerance.ticks)
                }
            }
            if (lastTrade != null) put("lastTrade", lastTrade)
            if (friendsChat != FriendsChatSettings.DEFAULT) {
                putJsonObject("friendsChat") {
                    if (friendsChat.name != null) put("name", friendsChat.name)
                    put("enter", friendsChat.enter)
                    put("talk", friendsChat.talk)
                    put("kick", friendsChat.kick)
                    if (friendsChat.ranks.isNotEmpty()) putJsonObject("ranks") { for ((key, rank) in friendsChat.ranks) put(key, rank) }
                }
            }
            if (friendsChatOwner != null) put("friendsChatOwner", friendsChatOwner)
            // The look too, which is the player's rather than a scenario's.
            if (look != PlayerLook.DEFAULT) {
                putJsonObject("look") {
                    put("bodyType", look.bodyType)
                    putJsonArray("kits") { for (kit in look.kits) add(kit) }
                    putJsonArray("colours") { for (colour in look.colours) add(colour) }
                    put("pronoun", look.pronoun)
                }
            }
            putState()
            if (scenario != null) put("scenario", scenario)
            if (beforeScenario != null) putJsonObject("beforeScenario") { with(beforeScenario) { putState() } }
        }
        return format.encodeToString(JsonObject.serializer(), json) + "\n"
    }

    /** Everything but the header and the scenario fields, which a [beforeScenario] doesn't have. */
    private fun JsonObjectBuilder.putState() {
        putJsonObject("position") {
            put("x", x)
            put("z", z)
            put("level", level)
        }
        put("runEnergy", runEnergy)
        if (runRanOut) put("runRanOut", true)
        if (bountyPenaltyKill) put("bountyPenaltyKill", true)
        if (skullTicks > 0) put("skullTicks", skullTicks)
        if (attackedFirst.isNotEmpty()) putJsonObject("attackedFirst") { for ((name, ticks) in attackedFirst) put(name, ticks) }
        putJsonObject("skills") {
            for ((skill, save) in skills) {
                putJsonObject(skill.name.lowercase()) {
                    put("xpTenths", save.tenths)
                    put("currentLevel", save.currentLevel)
                }
            }
        }
        putJsonObject("varps") {
            for ((varp, value) in varps.toSortedMap()) put(varp.toString(), value)
        }
        if (customVars.isNotEmpty()) {
            putJsonObject("customVars") {
                for ((name, value) in customVars.toSortedMap()) put(name, value)
            }
        }
        putJsonArray("inventory") { putObjs(inventory) }
        putJsonArray("equipment") { putObjs(equipment) }
        if (bank.isNotEmpty()) putJsonArray("bank") { putObjs(bank) }
        if (archiveChest.isNotEmpty()) putJsonArray("archiveChest") { putObjs(archiveChest) }
        if (collectionLog.isNotEmpty()) putJsonObject("collectionLog") { for ((item, count) in collectionLog) put(item.toString(), count) }
        if (costumes.isNotEmpty()) putJsonObject("costumes") { for ((item, count) in costumes) put(item.toString(), count) }
        if (lootingBag.isNotEmpty()) putJsonArray("lootingBag") { putObjs(lootingBag) }
        if (lootKeys.isNotEmpty()) putJsonObject("lootKeys") { for ((key, objs) in lootKeys.toSortedMap()) putJsonArray(key.toString()) { putObjs(objs) } }
        if (charges.isNotEmpty()) putJsonObject("charges") { for ((name, count) in charges) put(name, count) }
        if (!farming.isUntouched) put("farming", FarmingSaves.toJson(farming))
        house?.let { put("house", HouseSaves.toJson(it)) }
        if (!trails.isEmpty) put("trails", TrailSaves.toJson(trails))
        if (geOffers.isNotEmpty()) {
            putJsonArray("geOffers") {
                for ((slot, offer) in geOffers.toSortedMap()) {
                    addJsonObject {
                        put("slot", slot)
                        put("type", offer.type.name.lowercase())
                        put("item", offer.item)
                        put("quantity", offer.quantity)
                        put("price", offer.price)
                        put("completed", offer.completed)
                        put("exchanged", offer.exchanged)
                        if (offer.aborted) put("aborted", true)
                        put("collectItems", offer.collectItems)
                        put("collectCoins", offer.collectCoins)
                        if (offer.taxPaid > 0) put("taxPaid", offer.taxPaid)
                    }
                }
            }
        }
        if (geLimits.isNotEmpty()) {
            putJsonArray("geLimits") {
                for (use in geLimits) {
                    addJsonObject {
                        put("item", use.item)
                        put("windowStart", use.windowStart)
                        put("bought", use.bought)
                    }
                }
            }
        }
        if (geSellLimits.isNotEmpty()) {
            putJsonArray("geSellLimits") {
                for (use in geSellLimits) {
                    addJsonObject {
                        put("item", use.item)
                        put("windowStart", use.windowStart)
                        put("bought", use.bought)
                    }
                }
            }
        }
        if (geHistory.isNotEmpty()) {
            putJsonArray("geHistory") {
                for (trade in geHistory) {
                    addJsonObject {
                        put("type", trade.type.name.lowercase())
                        put("item", trade.item)
                        put("count", trade.count)
                        put("coins", trade.coins)
                        if (trade.tax > 0) put("tax", trade.tax)
                    }
                }
            }
        }
    }

    companion object {
        /** Raised when the format changes in a way older saves can't be read as. */
        const val VERSION = 1

        /** The packets carry each filter in a byte. */
        const val MAX_CHAT_FILTER = 255

        /** [Player.charges] names older saves hold that now live in [Player.sessionCharges]: dropped on loading. */
        val NO_LONGER_SAVED = setOf(
            osrsps.game.content.HamHideout.PICK_DUE,
            osrsps.game.content.HamHideout.CELL_FAILS,
            osrsps.game.content.HamStorerooms.PICK_DUE,
        )

        private val format = Json { prettyPrint = true }

        /** [player]'s state, with [inventory] as what they hold (by default their inventory as it is), plus anything they have on offer in a trade. */
        fun of(
            player: Player,
            inventory: Map<Int, InvObj> = player.inventory.contents().toMap(),
            bank: Map<Int, InvObj> = player.bank.contents().toMap(),
            /** Where they are saved, by default where they stand. */
            x: Int = player.x,
            z: Int = player.z,
            level: Int = player.level,
            /** What becomes of the inventory once anything on offer is back in it, as saved. */
            held: (Map<Int, InvObj>) -> Map<Int, InvObj> = { it },
            /** What is worn, as saved. */
            equipment: Map<Int, InvObj> = player.equipment.contents().toMap(),
        ): PlayerSave {
            val varps = LinkedHashMap<Int, Int>()
            val customVars = LinkedHashMap<String, Int>()
            player.vars.forEachNonZero { varp, value ->
                val name = player.vars.types.varpName(varp)
                if (name != null) customVars[name] = value else varps[varp] = value
            }
            // Kept at 0 too, so a save without it is one from before special attacks, whose energy starts full.
            varps[SpecialAttacks.VARP_ENERGY] = player.vars[SpecialAttacks.VARP_ENERGY]
            val skills = Skill.entries.associateWith { SkillSave(player.skills.tenths(it), player.skills.currentLevel(it)) }
            return PlayerSave(
                x, z, level, player.runEnergy, varps, skills, held(withOffer(player, inventory)), equipment,
                player.scenario, player.beforeScenario, player.createdAt, player.playedTicks, player.charges.contents(),
                bank,
                BoostSegments(StatRestore.segment(player.statTimers.combatBoost), StatRestore.segment(player.statTimers.skillBoost)),
                player.chatFilters,
                player.friends.toList(),
                player.ge.contents().toMap(), player.ge.limits.values.toList(),
                player.ignores.toList(),
                player.ge.history.toList(),
                player.tolerance.let { ToleranceSave(it.older, it.newer, it.ticks) },
                player.lastTrade,
                player.friendsChat,
                player.friendsChatOwner,
                runRanOut = player.runRanOut,
                bountyPenaltyKill = player.bounty.penaltyKillPending,
                skullTicks = player.skullTicks,
                attackedFirst = player.attackedFirst.toMap(),
                geSellLimits = player.ge.sellLimits.values.toList(),
                customVars = customVars,
                archiveChest = player.archiveChest.contents().toMap(),
                lootingBag = player.lootingBag.contents().toMap(),
                lootKeys = player.lootKeys.withIndex().filter { !it.value.isEmpty() }.associate { (key, inv) -> key to inv.contents().toMap() },
                farming = FarmingState().apply { replaceWith(player.farming) },
                house = player.house?.copy(),
                trails = player.trails.copy(),
                collectionLog = LinkedHashMap(player.collectionLog),
                costumes = LinkedHashMap(player.costumes),
                look = player.look,
            )
        }

        /**
         * [player]'s inventory with anything they have offered in a trade put back in it, as a decline would: a save made
         * mid-trade (an autosave, a crash) must not lose the offer, and the offer is only ever in one place. Nothing else
         * can change the inventory while trading (see [osrsps.game.trade.Trades.interrupt]), so it fits; whatever somehow
         * doesn't is logged and left out rather than written twice.
         */
        private fun withOffer(player: Player, inventory: Map<Int, InvObj>): Map<Int, InvObj> {
            val offered = offeredBy(player)
            if (offered.isEmpty()) return inventory
            val copy = Inventory(player.inventory.type, player.inventory.capacity)
            for ((slot, obj) in inventory) copy[slot] = obj
            for ((obj, stackable) in offered) {
                val added = copy.add(ObjType(obj.id, stackable = stackable), obj.count)
                if (added < obj.count) logger.error { "Saving ${player.username} mid-trade: no room for ${obj.count - added} of offered ${obj.id}" }
            }
            return copy.contents().toMap()
        }

        /** Reads a save written by [toJson]. Throws [IllegalArgumentException] if it can't be used as it is. */
        fun fromJson(text: String): PlayerSave {
            val root = try {
                Json.parseToJsonElement(text).jsonObject
            } catch (e: Exception) {
                throw IllegalArgumentException("Not a JSON object: ${e.message}", e)
            }
            try {
                val version = root.int("version")
                require(version in 1..VERSION) { "Save version $version is newer than this server's $VERSION" }
                // Optional: saves written before scenarios existed have neither.
                val scenario = root["scenario"]?.jsonPrimitive?.contentOrNull
                val beforeScenario = root["beforeScenario"]?.jsonObject?.let { readState(it, null, null) }
                // Optional too: saves written before Hans could tell your age have neither.
                val createdAt = root["createdAt"]?.jsonPrimitive?.long
                val playedTicks = root["playedTicks"]?.jsonPrimitive?.long ?: 0
                require(playedTicks >= 0) { "Played ticks $playedTicks is negative" }
                // Optional too: saves from before boosts wore off start both cycles at their first segment.
                val segments = root["boostSegments"]?.jsonObject
                val boostSegments = BoostSegments(segments?.int("combat") ?: 0, segments?.int("other") ?: 0)
                for (segment in listOf(boostSegments.combat, boostSegments.other)) {
                    require(segment in 0 until StatRestore.CYCLE_TICKS / StatRestore.SEGMENT_TICKS) { "Boost segment $segment is out of range" }
                }
                // Optional: saves from before the filters were kept, and saves with every filter on, have none.
                val chatFilters = root["chatFilters"]?.jsonObject?.let { filters ->
                    val (public, private, trade) = listOf("public", "private", "trade").map { name ->
                        filters.int(name).also { require(it in 0..MAX_CHAT_FILTER) { "Chat filter $name $it is out of range" } }
                    }
                    ChatFilters(public, private, trade)
                } ?: ChatFilters.DEFAULT
                // Optional: saves from before the friends list, and saves with an empty one, have none.
                val friends = root["friends"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content }
                require(friends.size <= FriendLists.MAX_FRIENDS) { "${friends.size} friends is more than ${FriendLists.MAX_FRIENDS}" }
                val ignores = root["ignores"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content }
                require(ignores.size <= IgnoreLists.MAX_IGNORES) { "${ignores.size} ignored names is more than ${IgnoreLists.MAX_IGNORES}" }
                // Optional: saves from before aggression have none, and start counting at the login tile.
                val tolerance = root["tolerance"]?.jsonObject?.let { entry ->
                    val areas = entry.getValue("areas").jsonArray.map {
                        val area = it.jsonObject
                        Tile(area.int("x"), area.int("z")).also { tile -> require(tile.x in 0..MAX_COORD && tile.z in 0..MAX_COORD) { "No such tile ${tile.x}, ${tile.z}" } }
                    }
                    require(areas.size in 1..2) { "${areas.size} tolerance areas" }
                    val ticks = entry.int("ticks")
                    require(ticks >= 0) { "Tolerance ticks $ticks is negative" }
                    ToleranceSave(areas.getOrNull(areas.size - 2), areas.last(), ticks)
                } ?: ToleranceSave(null, null, 0)
                val state = readState(root, scenario, beforeScenario)
                return PlayerSave(
                    state.x, state.z, state.level, state.runEnergy, state.varps, state.skills, state.inventory, state.equipment,
                    scenario, beforeScenario, createdAt, playedTicks, state.charges, state.bank, boostSegments, chatFilters,
                    friends,
                    state.geOffers, state.geLimits,
                    ignores,
                    state.geHistory,
                    tolerance,
                    root["lastTrade"]?.jsonPrimitive?.contentOrNull,
                    readFriendsChat(root), root["friendsChatOwner"]?.jsonPrimitive?.contentOrNull,
                    runRanOut = state.runRanOut,
                    bountyPenaltyKill = state.bountyPenaltyKill,
                    skullTicks = state.skullTicks,
                    attackedFirst = state.attackedFirst,
                    geSellLimits = state.geSellLimits,
                    customVars = state.customVars,
                    archiveChest = state.archiveChest,
                    lootingBag = state.lootingBag,
                    lootKeys = state.lootKeys,
                    farming = state.farming,
                    house = state.house,
                    trails = state.trails,
                    collectionLog = state.collectionLog,
                    costumes = state.costumes,
                    look = readLook(root),
                )
            } catch (e: IllegalArgumentException) {
                throw e
            } catch (e: Exception) {
                // A missing key or a value of the wrong type.
                throw IllegalArgumentException(e.message, e)
            }
        }

        private fun readLimits(root: JsonObject, key: String): List<BuyLimitUse> = root[key]?.jsonArray.orEmpty().map {
            val entry = it.jsonObject
            BuyLimitUse(entry.int("item"), entry.long("windowStart"), entry.int("bought"))
        }

        private fun readState(root: JsonObject, scenario: String?, beforeScenario: PlayerSave?): PlayerSave {
            val position = root.getValue("position").jsonObject
            val x = position.int("x")
            val z = position.int("z")
            val level = position.int("level")
            require(x in 0..MAX_COORD && z in 0..MAX_COORD && level in 0..3) { "No such tile $x, $z, $level" }
            val runEnergy = root.int("runEnergy")
            require(runEnergy in 0..Movement.MAX_ENERGY) { "Run energy $runEnergy is out of range" }
            val skills = LinkedHashMap<Skill, SkillSave>()
            for ((name, value) in root.getValue("skills").jsonObject) {
                val skill = Skill.entries.firstOrNull { it.name.lowercase() == name } ?: throw IllegalArgumentException("No skill '$name'")
                val entry = value.jsonObject
                val tenths = entry.int("xpTenths")
                val currentLevel = entry.int("currentLevel")
                require(tenths in 0..Experience.MAX_TENTHS) { "$name XP $tenths is out of range" }
                require(currentLevel in 0..PlayerSkills.MAX_CURRENT_LEVEL) { "$name level $currentLevel is out of range" }
                skills[skill] = SkillSave(tenths, currentLevel)
            }
            val varps = LinkedHashMap<Int, Int>()
            for ((id, value) in root.getValue("varps").jsonObject) {
                val varp = id.toIntOrNull() ?: throw IllegalArgumentException("Varp id '$id' is not a number")
                require(varp >= 0) { "Varp id $varp is negative" }
                varps[varp] = value.jsonPrimitive.int
            }
            // Optional: saves from before vars of our own, and saves with every one of them at 0, have none.
            val customVars = LinkedHashMap<String, Int>()
            for ((name, value) in root["customVars"]?.jsonObject.orEmpty()) {
                require(name.isNotBlank()) { "A custom var has no name" }
                customVars[name] = value.jsonPrimitive.int
            }
            // Optional: saves written before the inventory or equipment existed have none.
            val inventory = root.objs("inventory", "Inventory", Inventory.INV_CAPACITY)
            val equipment = root.objs("equipment", "Equipment", WearPos.COUNT)
            // Optional: saves from before the bank, and saves with an empty one, have none.
            val bank = root.objs("bank", "Bank", Inventory.BANK_CAPACITY)
            // Optional: saves from before charged items have none.
            val charges = LinkedHashMap<String, Int>()
            for ((name, value) in root["charges"]?.jsonObject.orEmpty()) {
                val count = value.jsonPrimitive.int
                require(count >= 0) { "Charge $name is negative" }
                charges[name] = count
            }
            // Optional: saves from before the Grand Exchange, and saves with no offers, have none.
            val geOffers = LinkedHashMap<Int, GeOffer>()
            for (element in root["geOffers"]?.jsonArray.orEmpty()) {
                val entry = element.jsonObject
                val slot = entry.int("slot")
                require(slot in 0 until GeAccount.SLOTS) { "Grand Exchange slot $slot is out of range" }
                require(slot !in geOffers) { "Grand Exchange slot $slot is saved twice" }
                val type = offerType(entry)
                // GeOffer's own checks throw IllegalArgumentException for values out of range.
                geOffers[slot] = GeOffer(
                    type, entry.int("item"), entry.int("quantity"), entry.long("price"), entry.int("completed"), entry.long("exchanged"),
                    entry["aborted"]?.jsonPrimitive?.boolean ?: false, entry.int("collectItems"), entry.long("collectCoins"),
                    entry["taxPaid"]?.jsonPrimitive?.long ?: 0,
                )
            }
            val geHistory = root["geHistory"]?.jsonArray.orEmpty().map {
                val entry = it.jsonObject
                GeTrade(offerType(entry), entry.int("item"), entry.int("count"), entry.long("coins"), entry["tax"]?.jsonPrimitive?.long ?: 0)
            }
            val geLimits = readLimits(root, "geLimits")
            // Optional: saves from before the sell limits have none.
            val geSellLimits = readLimits(root, "geSellLimits")
            return PlayerSave(
                x, z, level, runEnergy, varps, skills, inventory, equipment, scenario, beforeScenario, charges = charges, bank = bank,
                geOffers = geOffers, geLimits = geLimits, geHistory = geHistory, geSellLimits = geSellLimits,
                // Optional: saves from before the energy threshold setting, and saves with run not waiting on it, have none.
                runRanOut = root["runRanOut"]?.jsonPrimitive?.boolean ?: false,
                // Optional: saves without a Bounty Hunter penalty kill owed have none.
                bountyPenaltyKill = root["bountyPenaltyKill"]?.jsonPrimitive?.boolean ?: false,
                // Optional: saves from before skulls, and saves of players without one, have none.
                skullTicks = (root["skullTicks"]?.jsonPrimitive?.int ?: 0).coerceIn(0, osrsps.game.combat.Skulls.TICKS),
                // Optional, as skullTicks.
                attackedFirst = root["attackedFirst"]?.jsonObject?.mapValues { (_, v) ->
                    v.jsonPrimitive.int.coerceIn(0, osrsps.game.combat.Skulls.TICKS)
                }?.filterValues { it > 0 }.orEmpty(),
                customVars = customVars,
                // Optional: saves from before the Archive's loot, and saves with none waiting, have none.
                archiveChest = root.objs("archiveChest", "Archive chest", osrsps.game.raid.ArchiveChestWindow.SLOTS),
                lootingBag = root.objs("lootingBag", "Looting bag", osrsps.game.content.LootingBag.CAPACITY),
                // Optional: saves from before loot keys, and saves of players holding none, have none.
                lootKeys = root["lootKeys"]?.jsonObject.orEmpty().entries.associate { (name, _) ->
                    val key = name.toIntOrNull()?.takeIf { it in 0 until osrsps.game.content.LootKeys.MAX } ?: throw IllegalArgumentException("No loot key '$name'")
                    key to root.getValue("lootKeys").jsonObject.objs(name, "Loot key $key", osrsps.game.content.LootKeys.CAPACITY)
                },
                // Optional: saves from before Farming, and saves of players who never farmed, have none.
                farming = root["farming"]?.jsonObject?.let(FarmingSaves::fromJson) ?: FarmingState(),
                // Optional: saves from before Construction, and saves of players without a house, have none.
                house = root["house"]?.jsonObject?.let(HouseSaves::fromJson),
                // Optional: saves from before Treasure Trails, and saves with no trail under way, have none.
                trails = root["trails"]?.jsonObject?.let(TrailSaves::fromJson) ?: TrailProgress(),
                // Optional: saves from before the collection log, and saves of players who logged nothing, have none.
                collectionLog = readCollectionLog(root),
                // Optional: saves from before the costume room's storage, and saves of players who stored nothing, have none.
                costumes = readItemCounts(root, "costumes", "Costume room"),
            )
        }

        /** Optional: saves from before looks were kept, and saves with the default look, have none. */
        private fun readLook(root: JsonObject): PlayerLook {
            val look = root["look"]?.jsonObject ?: return PlayerLook.DEFAULT
            return PlayerLook(
                look.int("bodyType"),
                look.getValue("kits").jsonArray.map { it.jsonPrimitive.int },
                look.getValue("colours").jsonArray.map { it.jsonPrimitive.int },
                look.int("pronoun"),
            )
        }

        private fun readCollectionLog(root: JsonObject): Map<Int, Int> {
            val log = LinkedHashMap<Int, Int>()
            for ((key, value) in root["collectionLog"]?.jsonObject.orEmpty()) {
                val item = requireNotNull(key.toIntOrNull()) { "Collection log item $key isn't a number" }
                val count = value.jsonPrimitive.int
                require(item >= 0 && count > 0) { "Collection log item $item has count $count" }
                log[item] = count
            }
            return log
        }

        private fun readItemCounts(root: JsonObject, key: String, what: String): Map<Int, Int> {
            val counts = LinkedHashMap<Int, Int>()
            for ((id, value) in root[key]?.jsonObject.orEmpty()) {
                val item = requireNotNull(id.toIntOrNull()) { "$what item $id isn't a number" }
                val count = value.jsonPrimitive.int
                require(item >= 0 && count > 0) { "$what item $item has count $count" }
                counts[item] = count
            }
            return counts
        }

        /** Optional: saves from before friends chat, and saves of players who never set theirs up, have none. */
        private fun readFriendsChat(root: JsonObject): FriendsChatSettings {
            val fc = root["friendsChat"]?.jsonObject ?: return FriendsChatSettings.DEFAULT
            val settingRanks = FriendChats.RANK_ANYONE..FriendChats.RANK_OWNER
            val (enter, talk, kick) = listOf("enter", "talk", "kick").map { name ->
                fc.int(name).also { require(it in settingRanks) { "Friends chat $name rank $it is out of range" } }
            }
            val name = fc["name"]?.jsonPrimitive?.contentOrNull
            require(name == null || name.length <= FriendLists.MAX_NAME_LENGTH) { "Friends chat name '$name' is too long" }
            val ranks = LinkedHashMap<String, Int>()
            for ((key, value) in fc["ranks"]?.jsonObject.orEmpty()) {
                val rank = value.jsonPrimitive.int
                require(rank in FriendChats.RANK_RECRUIT..FriendChats.RANK_GENERAL) { "Friends chat rank $rank for $key is out of range" }
                ranks[key] = rank
            }
            require(ranks.size <= FriendChats.MAX_RANKS) { "${ranks.size} friends chat ranks is more than ${FriendChats.MAX_RANKS}" }
            return FriendsChatSettings(name, enter, talk, kick, ranks)
        }

        /** The last trade a save records, or null if it records none or [text] isn't a save. */
        fun lastTradeIn(text: String): String? = try {
            Json.parseToJsonElement(text).jsonObject["lastTrade"]?.jsonPrimitive?.contentOrNull
        } catch (_: Exception) {
            null
        }

        /** The username a save was written for, or null if [text] isn't a save that names one. */
        fun usernameIn(text: String): String? = try {
            Json.parseToJsonElement(text).jsonObject["username"]?.jsonPrimitive?.contentOrNull
        } catch (_: Exception) {
            null
        }

        private fun JsonObject.int(key: String): Int = getValue(key).jsonPrimitive.int

        private fun JsonObject.long(key: String): Long = getValue(key).jsonPrimitive.long

        private fun offerType(entry: JsonObject): OfferType {
            val name = entry.getValue("type").jsonPrimitive.content
            return OfferType.entries.firstOrNull { it.name.lowercase() == name } ?: throw IllegalArgumentException("No offer type '$name'")
        }

        private fun JsonArrayBuilder.putObjs(objs: Map<Int, InvObj>) {
            for ((slot, obj) in objs.toSortedMap()) {
                addJsonObject {
                    put("slot", slot)
                    put("id", obj.id)
                    put("count", obj.count)
                }
            }
        }

        /** The {slot, id, count} entries under [key], none if it is missing. */
        private fun JsonObject.objs(key: String, what: String, capacity: Int): Map<Int, InvObj> {
            val objs = LinkedHashMap<Int, InvObj>()
            for (element in this[key]?.jsonArray.orEmpty()) {
                val entry = element.jsonObject
                val slot = entry.int("slot")
                require(slot in 0 until capacity) { "$what slot $slot is out of range" }
                require(slot !in objs) { "$what slot $slot is saved twice" }
                objs[slot] = InvObj(entry.int("id"), entry.int("count"))
            }
            return objs
        }

        private const val MAX_COORD = 16383
    }
}
