package osrsps.game

import net.rsprot.protocol.api.Session
import net.rsprot.protocol.game.outgoing.info.Infos
import net.rsprot.protocol.game.outgoing.misc.player.MessageGame
import osrsps.game.instance.Instance
import osrsps.game.npc.Npc
import osrsps.game.script.PlayerScripts
import osrsps.game.shop.OpenShop
import osrsps.game.zone.ZoneView
import osrsps.map.Tile

/** A logged-in player. Only touched on the game thread, apart from [droppedSession]. */
class Player(
    val index: Int,
    val username: String,
    var x: Int,
    var z: Int,
    var level: Int,
    varTypes: VarTypes = VarTypes.NONE,
    /** The server's XP rate ([World.xpRate]); 1x for players tests make on their own. */
    xpRate: XpRate = XpRate(),
) {
    lateinit var session: Session<Player>

    /**
     * Where the player connects from: the address a relay's PROXY header named, or the connection's own (see
     * osrsps.net.ProxyProtocol). "none" before a connection is set.
     */
    val address: String get() = if (::session.isInitialized) session.inetAddress else "none"
    lateinit var infos: Infos

    /** 1 = fixed, 2 = resizable, from the client's WindowStatus. */
    var windowMode: Int = 0

    /** The top-level interface the client shows. */
    var frame: GameFrame = GameFrame.RESIZABLE_CLASSIC

    /** Varbit resizable_stone_arrangement: which resizable layout the player last chose. */
    var stoneArrangement: Int
        // Read from and written to the varp itself, so ::varp and ::varbit changes are seen here too.
        get() = (vars[GameFrame.STONE_ARRANGEMENT_VARP] ushr GameFrame.STONE_ARRANGEMENT_BIT) and 1
        set(value) {
            val bit = 1 shl GameFrame.STONE_ARRANGEMENT_BIT
            val varp = vars[GameFrame.STONE_ARRANGEMENT_VARP]
            vars[GameFrame.STONE_ARRANGEMENT_VARP] = if (value == 0) varp and bit.inv() else varp or bit
        }

    /** A layout change waiting for its tick. */
    var pendingFrameMove: FrameMove? = null

    /** Open modal interfaces by where they are open. */
    val modals = LinkedHashMap<FrameSlot, Int>()

    /** The interface open in the frame's floater (the All Settings window), -1 for none. See [Interfaces.openFloater]. */
    var floater: Int = -1
        internal set

    /**
     * The All Settings row (its struct) whose dropdown or keybind options are open, -1 for none. See
     * [AllSettings.click].
     */
    var settingsDropdown: Int = -1
        internal set

    /** Whether the All Settings window's colour picker is open, waiting on a colour. See [AllSettings]. */
    var colourPickerOpen: Boolean = false
        internal set

    /** Whether a number prompt or the colour picker of the All Settings window is waiting on an amount. */
    var settingsInputOpen: Boolean = false
        internal set

    /** Whether this login made the account: there was no save. Not saved; see [World.loadPlayer]. */
    var newAccount: Boolean = false
        internal set

    /** The dialogue (or other modal) open in the chatbox's chatmodal, -1 for none. See [Interfaces.openChatModal]. */
    var chatModal: Int = -1
        internal set

    /** Counts chatbox modals opened, so a continued dialogue can tell whether its script opened the next one. */
    var chatModalOpens: Int = 0
        internal set

    /** Whether any modal is open, in the game frame or the chatbox. */
    val modalOpen: Boolean get() = modals.isNotEmpty() || chatModal >= 0

    /** Set by the logout button; the player is logged out at the end of the tick. */
    var logoutRequested: Boolean = false

    /** Set by an admin disconnect (`::ipban`); logs the player out at the end of the tick even in combat. */
    var logoutForced: Boolean = false

    /** Logged out by the button: removed at the start of the next cycle, with no wait for a reconnect. */
    var loggedOut: Boolean = false

    /** What the save file is named after; see [SaveStore.saveKey]. */
    val saveKey: String = SaveStore.saveKey(username) ?: username

    /** The ISAAC seed the client picked for this connection. A reconnect has to send it back. */
    var loginSeed: IntArray = IntArray(0)

    /**
     * Set from a Netty thread to the session whose connection dropped. Kept as the session rather than a flag so a
     * late drop of a session a reconnect has already replaced is ignored.
     */
    @Volatile
    var droppedSession: Session<Player>? = null

    /**
     * The friends and ignore lists go again when the client next says its map is built (MAP_BUILD_COMPLETE) after a
     * login or reconnect. Seen (VM 215, 2026-11-01, RSProx): FRIENDLIST_LOADED reached the client in the login's first
     * tick, yet its Friends tab stayed on "Loading friends list".
     */
    // Inferred: that the client drops lists that early, and that sending them again after the map build fixes it.
    // Not checked against live, which may send them later in the login instead.
    var listsAfterMapBuild = false

    /** Whether the connection is gone and the player waits in the world for the client to reconnect. */
    val connectionLost: Boolean
        get() {
            val dropped = droppedSession
            return dropped != null && dropped === session
        }

    /** The tick the lost connection was noticed on, or -1 while connected. */
    var connectionLostTick: Long = -1

    /** Interface components (parent to component) closed while the connection was lost; see [Interfaces.resendClosesWhileAway]. */
    val closedWhileAway = LinkedHashSet<Pair<Int, Int>>()

    /** Turning points of the current route, next one first. */
    val waypoints = ArrayDeque<Tile>()

    /**
     * Tiles an obstacle walks the player along, one a tick and next one first, whatever is in the way and even while
     * they are delayed; see [osrsps.game.skill.Agility]. Taken before [waypoints]. Not saved.
     */
    val forcedSteps = ArrayDeque<Tile>()

    /**
     * The tile the player was on before their last step, null since login or a teleport. Someone following them heads
     * here; see [Follows].
     */
    var lastStepFrom: Tile? = null

    /**
     * The tiles the player stood on in this tick's movement: where they started, then each tile stepped onto (two for a
     * run, which can turn between its steps). Empty when they didn't move. Set by [Movement.process].
     */
    val stepTrail = ArrayList<Tile>(3)

    /**
     * The last tick the player took a step on, -1 before their first. A ladder walked to waits a tick when the player
     * arrived on this one; see [osrsps.game.content.arriveDelay].
     */
    var lastMoveTick: Long = -1

    /** Where someone following this player heads this tick, noted before anyone moves. Null until the first tick. */
    var followTile: Tile? = null

    /** Where the player stood when this tick's movement began, for followers to measure from. Null until the first tick. */
    var movementStart: Tile? = null
    var movementStartLevel: Int = level

    /** The player this one was last told to face, so a change is sent once. See [World]'s face updates. */
    var sentFacePlayer: Player? = null

    /**
     * The player [this] last cast a single spellbook spell at, whom they keep facing once the cast's fight is over until
     * they do something else ([osrsps.game.Follow.updateFace]), as after a single cast at an NPC. Not saved.
     */
    var castAtPlayer: Player? = null

    /** What the player is walking to use, a loc, a ground obj or an NPC, if anything. Walking elsewhere or teleporting drops it. */
    var interaction: Interaction? = null

    /** The NPC the client was told this player turns to, or null. */
    var facingNpc: Npc? = null

    val vars = PlayerVars(varTypes)

    /**
     * The run orb, which is varp 173 (option_run), so `::varp 173 1` turns it on too. Setting it either way ends any
     * wait for the energy threshold ([runRanOut]): run turned off by hand stays off.
     */
    var runEnabled: Boolean
        get() = vars[World.VARP_RUN] != 0
        set(value) {
            vars[World.VARP_RUN] = if (value) 1 else 0
            runRanOut = false
        }

    val skills = PlayerSkills(xpRate)

    /** The 28-slot inventory, inv 93. Changes are sent at the end of the cycle. */
    val inventory = Inventory(Inventory.INV, Inventory.INV_CAPACITY)

    /** What the player wears, inv 94, one slot per [WearPos]. Changes are sent at the end of the cycle. */
    val equipment = Inventory(Inventory.WORN, WearPos.COUNT)

    /**
     * The bank, inv 95. Sent only while the bank is open: changes made with it shut wait for the next opening, which
     * sends it all again. See [osrsps.game.bank.Bank].
     */
    val bank = Inventory(Inventory.BANK, Inventory.BANK_CAPACITY)

    /** The shop the player has open, whose stock they are sent; see [osrsps.game.shop.ShopScreen]. Not saved. */
    var openShop: OpenShop? = null

    /** What the player's charged items hold, such as a blowpipe's darts and scales; see [Charges]. */
    val charges = Charges()

    /**
     * Like [charges], but not saved: counts that end with the session, such as the tick a lock-pick try ends
     * ([osrsps.game.content.HamHideout.PICK_DUE]).
     */
    val sessionCharges = Charges()

    /** The player's farming patches and where their farming clock is; see [osrsps.game.skill.farming.Farming]. Saved. */
    val farming = osrsps.game.skill.farming.FarmingState()

    /** The player's house, null until they buy one; see [osrsps.game.skill.construction.Houses]. Saved. */
    var house: osrsps.game.skill.construction.HouseState? = null

    /** The player's Treasure Trails under way, one per tier; see [osrsps.game.trail.TreasureTrails]. Saved. */
    val trails = osrsps.game.trail.TrailProgress()

    /** Grand Exchange offers and buy limits; see [osrsps.game.ge.GrandExchange]. */
    val ge = osrsps.game.ge.GeAccount()

    /** What the client was last sent of [ge]. Not saved. */
    val geSent = osrsps.game.ge.GeSent()
    val geSetup = osrsps.game.ge.GeSetup()

    /** The items in the Grand Exchange guide prices screen, out of the inventory while it is open; see [osrsps.game.ge.PriceChecker]. */
    val priceChecker = Inventory(osrsps.game.ge.PriceChecker.INV, Inventory.INV_CAPACITY)

    /** The Fractured Archive's loot not yet claimed: the vault's chest, and the lobby's Loot Wheelbarrow after. Saved. */
    val archiveChest = Inventory(osrsps.game.raid.ArchiveChestWindow.INV, osrsps.game.raid.ArchiveChestWindow.SLOTS)

    /** The collection log's record: each item logged and its count, in the order first logged; see [osrsps.game.collection.CollectionLog]. Saved. */
    val collectionLog = LinkedHashMap<Int, Int>()

    /** The costume room's storage, item to count: one store across the room's pieces (step CON7e). */
    val costumes = LinkedHashMap<Int, Int>()
    /** What each of the five loot keys holds, by key ([osrsps.game.content.LootKeys]): key i's loot is in inv i. Saved. */
    val lootKeys = List(osrsps.game.content.LootKeys.MAX) { Inventory(osrsps.game.content.LootKeys.INV0 + it, osrsps.game.content.LootKeys.CAPACITY) }

    /** What the looting bag holds, inv `looting_bag` ([osrsps.game.content.LootingBag]). Saved. */
    val lootingBag = Inventory(osrsps.game.content.LootingBag.INV, osrsps.game.content.LootingBag.CAPACITY)

    /**
     * Bounty Hunter's target, timers and skips ([osrsps.game.content.BountyHunterTargets]). Not saved to the file, but
     * kept by the world through a relog while any runs ([World.keepBounty]).
     */
    var bounty = osrsps.game.content.BountyState()

    /** The target name last sent to the overlay in Bounty Hunter's arena, or null to send it again. */
    var bountyOverlayName: String? = null

    /** The loot keys this session has taken loot out of at a Loot Chest, for Skully's claimed count. Not saved. */
    val lootKeysTaken = HashSet<Int>()

    /** Whether the guide prices screen's item search is open, waiting on resume_p_objdialog. */
    var priceCheckSearching = false

    /** The chatbox's public, private and trade filters, as the client last set them. Saved. */
    var chatFilters: ChatFilters = ChatFilters.DEFAULT

    /** The friends list's display names, oldest first; see [osrsps.game.social.FriendLists]. Saved. */
    val friends = ArrayList<String>()

    /** The ignore list's display names, oldest first; see [osrsps.game.social.IgnoreLists]. Saved. */
    val ignores = ArrayList<String>()

    /** The trade this player is in, null when none; see [osrsps.game.trade.Trades]. Not saved. */
    var trade: osrsps.game.trade.Trade? = null

    /** The id of the last trade this player completed; see [osrsps.game.trade.TradeJournal]. Saved. */
    var lastTrade: String? = null

    /** This player's own friends chat channel; see [osrsps.game.social.FriendChats]. Saved. */
    var friendsChat = osrsps.game.social.FriendsChatSettings.DEFAULT

    /** The owner of the friends chat channel this player is in, kept over a logout to join again at login. Saved. */
    var friendsChatOwner: String? = null

    /** Who this player last asked to trade, while the request stands; see [osrsps.game.trade.Trades]. Not saved. */
    var tradeRequestTo: Player? = null

    /** The `::scenario` the player last started, null when they aren't in one. Saved. */
    var scenario: String? = null

    /** What `::reset` puts back: the player before their first `::scenario` since the last reset. Saved. */
    var beforeScenario: PlayerSave? = null

    /** When the account was made, in milliseconds since 1970; Hans counts its age from this. Saved. */
    var createdAt: Long = System.currentTimeMillis()

    /** Game ticks spent logged in, which Hans reports as time played. Paused cycles don't count. Saved. */
    var playedTicks: Long = 0

    /**
     * Dialogue and examine texts show their keys, not the dialogue file's words (`::keys`), so a test script asserts
     * the same thing whether or not the file has words yet. Not saved.
     */
    var showDialogueKeys: Boolean = false

    /** Queues, timers and the current delay; run by [World.scripts]. */
    val scripts = PlayerScripts()

    /** Current hitpoints, which are the Hitpoints skill's current level. */
    var hitpoints: Int
        get() = skills.currentLevel(Skill.HITPOINTS)
        set(value) = skills.setCurrentLevel(Skill.HITPOINTS, value)

    /** Ctrl-click flips walk and run for the route it starts, as far as the setting allows; see [Movement]. */
    var invertRun: Boolean = false

    /** Run went off because energy ran out, so the energy threshold setting may turn it back on; see [Movement]. */
    var runRanOut: Boolean = false

    /** The first tick they may swing again; see [osrsps.game.combat.MeleeCombat]. */
    var nextAttackTick: Long = 0

    /** The first tick they may pickpocket again; see [osrsps.game.skill.Pickpocketing]. Food eaten before it pushes it back. */
    var nextPickpocketTick: Long = 0

    /**
     * NPC type [shieldedFrom] does this player no harm from [shieldedSince] to [shieldedUntil] while they neither move nor
     * attack an NPC, and only until the search's loot:
     * the Rogues' Castle rogues while a chest is searched; see [osrsps.game.skill.ThievingLocks]. -1 for none.
     */
    var shieldedFrom: Int = -1
    var shieldedSince: Long = -1
    var shieldedUntil: Long = -1

    /** The first tick bones used on the Chaos Temple's altar may be offered again; see [osrsps.game.content.ChaosTemple]. */
    var nextAltarOfferTick: Long = 0

    /** When Draynor Manor's vines next whip them, -1 while they aren't in reach; see [osrsps.game.content.ManorHazards]. */
    var vinesDue: Long = -1

    /** The first tick they may eat again, and eat a combo food again; see [osrsps.game.combat.Foods]. Not saved. */
    var foodDelayUntil: Long = 0
    var comboFoodDelayUntil: Long = 0

    /** The first tick they may drink again; see [osrsps.game.combat.Potions]. Not saved. */
    var potionDelayUntil: Long = 0

    /** Ticks to the next poison hit or immunity step, -1 while the poison varp is 0; see [osrsps.game.combat.Poison]. Not saved. */
    var poisonTicks: Int = -1

    /** Ticks left of a block on poison and venom going on, from a strange fruit; see [osrsps.game.combat.Poison.block]. */
    var poisonBlockTicks: Int = 0

    /** The first tick they aren't stunned on; see [osrsps.game.combat.StatusEffects]. Not saved. */
    var stunnedUntil: Long = 0

    /**
     * Ticks left of being weary (an Archive Guardian's mushroom, [osrsps.game.raid.ArchiveGuardian]): they walk, never
     * run, and attack a tick slower; [osrsps.game.Movement] counts it down. Not saved.
     */
    var wearyTicks: Int = 0

    /**
     * Ticks left of being rooted to their tile (Ocellus's Void Vine, [osrsps.game.raid.Ocellus]): they take no steps
     * of a route, whatever asked for it; [osrsps.game.Movement] reads it and the world counts it down. Not saved.
     */
    var rootedTicks: Int = 0

    /**
     * Ticks left of a freeze from another player's spell ([osrsps.game.combat.PvpCombat]): like [rootedTicks] they take
     * no steps. [frozenBy] cast it; it breaks once they are more than 10 tiles apart. Then [freezeImmunityTicks] of
     * immunity follow. Not saved.
     */
    var freezeTicks: Int = 0
    var freezeImmunityTicks: Int = 0
    var frozenBy: Player? = null

    /** Ticks since special attack energy last came back; see [osrsps.game.combat.SpecialAttacks]. Not saved: a login starts it again. */
    var specRegenTicks: Int = 0

    /**
     * No attack starts before this tick, whatever sets the attack delay meanwhile, auto retaliate included: leaving
     * Dinh's bulwark's Block. Not saved.
     */
    var attackLockedUntil: Long = 0

    /** The weapon worn, by obj id (-1 for none), and the tick it was wielded on, for Dinh's bulwark's Block. Not saved. */
    var weaponId: Int = -1
    var weaponSince: Long = 0

    /** The NPC that hit them last, and the tick it did; see [osrsps.game.combat.MeleeCombat]. Not saved. */
    var attackedBy: Npc? = null
    var attackedTick: Long = -1

    /** The player that hit them last, and the tick they did; see [osrsps.game.combat.PvpCombat]. Not saved. */
    var attackedByPlayer: Player? = null
    var attackedByPlayerTick: Long = -1

    /**
     * The player they last fought, attacking or attacked, and the tick until which that keeps others off them in
     * single-way combat: the PJ timer ([osrsps.game.combat.PvpCombat.singleWayRefusal]). Not saved.
     */
    var pjOpponent: Player? = null
    var pjUntil: Long = 0
    /** The PJ timer runs after a kill ([pjOpponent] is who they killed), which holds though the victim logs out. */
    var pjAfterKill = false

    /**
     * Ticks left of a Tele Block on them ([osrsps.game.combat.Teleblock]), and who cast it, by save key. Not saved: a
     * logout ends it, as on live.
     */
    var teleblockTicks: Int = 0
    var teleblockedBy: String? = null

    /** Ticks left of their skull ([osrsps.game.combat.Skulls]). Saved. */
    var skullTicks: Int = 0

    /** The skull head icon last sent for them, -1 for none. */
    var sentSkullIcon: Int = -1

    /**
     * The players they attacked unprovoked, by lower-case name, and the ticks left in which each may hit them back
     * unskulled ([osrsps.game.combat.Skulls]); counted down with their skull, while they are logged in, and saved.
     */
    val attackedFirst = HashMap<String, Int>()

    /** The tick their part of the movement phase last landed other players' hits on them; see [osrsps.game.combat.PvpCombat.land]. */
    var pvpTick: Long = -1

    /**
     * The NPC they last attacked (swung at, fired or cast on, or hit), and the tick they did; see
     * [osrsps.game.combat.MeleeCombat.fightingAnother]. Not saved.
     */
    var attackedNpc: Npc? = null
    var attackedNpcTick: Long = -1

    /**
     * The NPC they last launched an attack on (swung at, fired or cast on, not when it lands), and the tick they did: a
     * fight's start for a boss's kill times (Brutus's scoreboard). Not saved.
     */
    var launchedAtNpc: Npc? = null
    var launchedAtNpcTick: Long = -1

    /**
     * The tick a singles-plus PvP attack last ended their monster fight ([osrsps.game.combat.MeleeCombat.leaveNpcFight]),
     * -1 for never: an attack on the monster launched before it still lands while their PJ timer runs, without starting
     * that fight again. Not saved.
     */
    var npcFightLeftTick: Long = -1

    /** Where their ten minutes towards aggressive monsters' tolerance are counted; see [osrsps.game.combat.Aggression]. Saved. */
    val tolerance = osrsps.game.combat.Tolerance()

    /** `::buttons`: every interface click the server gets from them is echoed to their chat. Not saved. */
    var echoButtons: Boolean = false

    /** `::god`: NPC hits do them no damage. Not saved. */
    var god: Boolean = false

    /** `::sure`: their attacks on NPCs always pass the accuracy roll, which is still drawn. Not saved. */
    var sureHits: Boolean = false

    /** `::sure max`: as [sureHits], and their melee hits deal their max hit, the damage roll still drawn. Not saved. */
    var sureMaxHits: Boolean = false

    /** The tick they died on, -1 while alive: they lie dead, taking no input, until [osrsps.game.combat.Deaths] respawns them. Not saved. */
    var deathTick: Long = -1
    val dead: Boolean get() = deathTick >= 0

    /** Auto retaliate from the combat tab: on unless varp 172 (option_nodef) is 1. */
    val autoRetaliate: Boolean get() = vars[EquipmentTab.VARP_AUTO_RETALIATE_OFF] == 0

    /** 0 to 10,000; 100 units show as 1% on the orb. */
    var runEnergy: Int = Movement.MAX_ENERGY

    /** What they carry in grams ([ItemWeights.total]), worked out at the start of their movement each tick. */
    var weightGrams: Int = 0

    /** How much faster their energy comes back for the graceful pieces they wear ([Graceful]), worked out with [weightGrams]. */
    var restoreBonusPercent: Int = 0

    /** The prayers on at the start of this tick, which are the ones that count this tick; see [osrsps.game.combat.Prayers]. */
    var prayersInEffect: Int = 0

    /** The prayers turned on this tick, which don't drain this tick. */
    var prayersActivated: Int = 0

    /** The prayer drain counter; see [osrsps.game.combat.Prayers.drain]. */
    var prayerDrainCounter: Int = 0

    /** Ticks until the next hitpoint comes back, counted down at each tick's regeneration; see [osrsps.game.combat.MeleeCombat]. Not saved. */
    var hitpointsRegenTicks: Int = osrsps.game.combat.MeleeCombat.REGEN_TICKS

    /** The boost, drain and Rapid Restore cycles; see [osrsps.game.combat.StatRestore]. The boost cycles' segments are saved. */
    val statTimers = osrsps.game.combat.StatTimers()

    /** How many items a death keeps, decided as the player falls; see [osrsps.game.combat.Deaths]. */
    var deathKeptItems: Int = osrsps.game.combat.Deaths.KEPT_ITEMS

    /** Whether the player was skulled as they fell, for a fee charged at the respawn ([osrsps.game.content.BountyHunter.deathFee]). */
    var deathSkulled: Boolean = false

    /**
     * Who killed them, by [saveKey], when their death is a PvP one ([osrsps.game.combat.PvpCombat.killerOf]): their lost
     * items drop for the killer ([osrsps.game.combat.Deaths]). Null for any other death. Not saved.
     */
    var deathKiller: String? = null

    /**
     * The damage each player has dealt them lately, by [saveKey], the latest hitter last, and the tick of the last hit;
     * see [osrsps.game.combat.PvpCombat]. Not saved.
     */
    val pvpDamage = LinkedHashMap<String, Int>()
    var lastPvpHitTick: Long = -1

    /**
     * The tick they last attacked another player or were attacked by one, hit or miss, whichever side they were on; see
     * [osrsps.game.combat.PvpCombat]. What the superior garden's pools go by (Codex review on #1113). Not saved.
     */
    var lastPvpCombatTick: Long = -1

    /** How the player looks under what they wear. Saved, in the header: ::reset and scenarios keep it. */
    var look: PlayerLook = PlayerLook.DEFAULT

    /** The overhead prayer icon in the player's appearance, -1 for none. */
    var overheadIcon: Int = -1

    /** What the client was last told, so changes are sent once. Varps are tracked by [vars]. */
    var sentRunEnabled: Boolean? = null
    var sentRunEnergy: Int = -1
    var sentWeight: Int = Int.MIN_VALUE
    var sentCombatLevel: Int = -1

    /** The stance last put in the player's appearance; null until the first is sent. */
    var sentStance: Stance? = null

    /**
     * A stance that stands in for the weapon's while an obstacle walks the player with its own animation (a log balance,
     * a tightrope); null for the weapon's. See [osrsps.game.skill.Agility]. Not saved.
     */
    var stanceOverride: Stance? = null

    /**
     * Whether the combat tab shows the autocast menu in its place, picked from the defensive (true) or normal (false)
     * spell button; null while it shows the combat tab. See [EquipmentTab.clickCombatTab].
     */
    var autocastMenu: Boolean? = null

    /** Moved by a teleport this tick; the client is told when the tick's movement is sent. */
    var teleported: Boolean = false

    /** Whether the Wilderness overlay is open in the client ([Interfaces.showWildernessOverlay]). */
    var wildernessOverlay: Boolean = false

    /** Whether the client has Attack on other players' menus ([PlayerOps.ATTACK]), given inside the Wilderness. */
    var attackOp: Boolean = false

    /** The text of slot 5 on other players' menus while one is given there (the rat pits' Challenge), else null. */
    var slot5Op: String? = null

    /** Clicks and buttons that arrived while the clock was paused, run at the start of the next tick. */
    val heldActions = ArrayDeque<() -> Unit>()

    /** The zone the client's build area was last centred on. */
    var buildAreaZoneX: Int = x shr 3
    var buildAreaZoneZ: Int = z shr 3

    /** The instance the client's build area was last built for, or null for the world outside. */
    internal var buildAreaInstance: Instance? = null

    /** The zones this client gets updates for. */
    val zoneView = ZoneView()

    /** The animation, spotanims, sounds and jingle waiting to be sent at the end of the cycle. */
    val effects = PlayerEffects()

    /** Plays animation (seq) [id] on the player for everyone who can see them; -1 stops the one playing. */
    fun anim(id: Int, delay: Int = 0) = effects.anim(id, delay)

    /**
     * The skill clock: the tick a gathering action's next roll is due, or earlier when none is set. Not saved. See
     * [osrsps.game.skill.SkillClock].
     */
    var actionDelay: Long = -1

    /** Plays spotanim [id] on the player for everyone who can see them; -1 clears [slot]. [height] is above the ground. */
    fun spotanim(id: Int, height: Int = 0, delay: Int = 0, slot: Int = 0) = effects.spotanim(slot, id, height, delay)

    /** Plays sound effect (synth) [id] to this player alone. Sounds others hear go through [World.zones]. */
    fun sound(id: Int, loops: Int = 1, delay: Int = 0) = effects.sound(id, loops, delay)

    /** Plays jingle [id] to this player alone; the client pauses its music for it. */
    fun jingle(id: Int) = effects.jingle(id)

    /**
     * Shows [text] in the chatbox as a game message, over as many lines as it takes: RSProt drops a MESSAGE_GAME longer
     * than its one-byte size allows, with only a warning in the log (nightly 2026-11-11: `::scenario fishing-cooking`'s
     * 1,100-character reply never arrived).
     */
    fun message(text: String) {
        for (line in messageLines(text)) session.queue(MessageGame(CHATTYPE_GAMEMESSAGE, line))
    }

    companion object {
        private const val CHATTYPE_GAMEMESSAGE = 0

        /**
         * The most characters one game message carries: the packet's 255 bytes less the type, the name flag and the
         * string's terminator, a byte each (the text goes as CP1252, a byte a character).
         */
        const val MAX_MESSAGE = 252

        /** [text] split into lines of at most [MAX_MESSAGE] characters, at the last space before the limit if there is one. */
        fun messageLines(text: String): List<String> {
            if (text.length <= MAX_MESSAGE) return listOf(text)
            // Verified: the packet limit (RSProt sends MESSAGE_GAME with a one-byte size and drops anything longer).
            // Guessed: breaking at the last space and dropping the spaces that start the next line. Live never sends a
            // game message this long, so there is nothing to copy; this only keeps our own long replies (admin commands
            // such as ::scenario) readable.
            val lines = ArrayList<String>()
            var rest = text
            while (rest.length > MAX_MESSAGE) {
                val space = rest.lastIndexOf(' ', MAX_MESSAGE)
                val cut = if (space > 0) space else MAX_MESSAGE
                lines += rest.substring(0, cut)
                rest = rest.substring(cut).trimStart(' ')
            }
            if (rest.isNotEmpty()) lines += rest
            return lines
        }
    }
}

/**
 * The chatbox tabs' filters (SET_CHATFILTERSETTINGS): public, private and trade, each the client's own number for its
 * choice. All 0, on, for a new account (guessed).
 */
data class ChatFilters(val public: Int, val private: Int, val trade: Int) {
    companion object {
        val DEFAULT = ChatFilters(0, 0, 0)
    }
}
