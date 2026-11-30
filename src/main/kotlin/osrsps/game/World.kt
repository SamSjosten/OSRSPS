package osrsps.game

import io.github.oshai.kotlinlogging.KotlinLogging
import net.rsprot.protocol.api.GameConnectionHandler
import net.rsprot.protocol.api.NetworkService
import net.rsprot.protocol.api.login.GameLoginResponseHandler
import net.rsprot.protocol.common.client.OldSchoolClientType
import net.rsprot.protocol.game.incoming.messaging.MessagePublic
import net.rsprot.protocol.game.outgoing.info.util.isEmpty
import net.rsprot.protocol.game.outgoing.info.util.onFailure
import net.rsprot.protocol.game.outgoing.info.util.onSuccess
import net.rsprot.protocol.game.outgoing.info.util.safeReleaseOrThrow
import net.rsprot.protocol.game.outgoing.logout.Logout
import net.rsprot.protocol.game.outgoing.map.RebuildLoginV2
import net.rsprot.protocol.game.outgoing.map.RebuildNormalV2
import net.rsprot.protocol.game.outgoing.map.RebuildRegionV2
import net.rsprot.protocol.game.outgoing.misc.client.ServerTickEnd
import net.rsprot.protocol.game.outgoing.misc.player.ChatFilterSettings
import net.rsprot.protocol.game.outgoing.misc.player.ChatFilterSettingsPrivateChat
import net.rsprot.protocol.game.outgoing.misc.player.MessageGame
import net.rsprot.protocol.game.outgoing.misc.player.SetMapFlagV2
import net.rsprot.protocol.game.outgoing.misc.player.SetPlayerOp
import net.rsprot.protocol.game.outgoing.misc.player.UpdateRunEnergy
import net.rsprot.protocol.game.outgoing.misc.player.UpdateRunWeight
import net.rsprot.protocol.game.outgoing.misc.player.UpdateStatV2
import net.rsprot.protocol.game.outgoing.sound.MidiJingle
import net.rsprot.protocol.game.outgoing.sound.SynthSound
import net.rsprot.protocol.game.outgoing.varp.VarpLarge
import net.rsprot.protocol.game.outgoing.varp.VarpSmall
import net.rsprot.protocol.loginprot.incoming.util.AuthenticationType
import net.rsprot.protocol.loginprot.incoming.util.LoginBlock
import net.rsprot.crypto.xtea.XteaKey
import net.rsprot.protocol.loginprot.outgoing.LoginResponse
import net.rsprot.protocol.loginprot.outgoing.util.AuthenticatorResponse
import net.rsprot.protocol.channel.hostAddress
import osrsps.game.command.Admins
import osrsps.game.command.CommandRegistry
import osrsps.game.command.registerCombatCommands
import osrsps.game.command.registerDiaryCommands
import osrsps.game.command.registerLookCommands
import osrsps.game.command.registerDevCommands
import osrsps.game.command.registerEffectCommands
import osrsps.game.command.registerGroundObjCommands
import osrsps.game.command.registerInstanceCommands
import osrsps.game.command.registerTzHaarCommands
import osrsps.game.command.registerCollectionLogCommands
import osrsps.game.command.registerPartyCommands
import osrsps.game.command.registerRaidCommands
import osrsps.game.command.registerIpCommands
import osrsps.game.command.registerGrandExchangeCommands
import osrsps.game.command.registerItemCommands
import osrsps.game.command.registerLocCommands
import osrsps.game.command.registerNpcCommands
import osrsps.game.command.registerScenarioCommands
import osrsps.game.command.registerScriptCommands
import osrsps.game.command.registerSeedCommands
import osrsps.game.command.registerShootingStarCommands
import osrsps.game.command.registerSkillCommands
import osrsps.game.command.registerSocialCommands
import osrsps.game.command.registerLodestoneCommands
import osrsps.game.command.registerTaiBwoCommands
import osrsps.game.command.registerWildernessCommands
import osrsps.game.command.registerConstructionCommands
import osrsps.game.command.registerRandomEventCommands
import osrsps.game.content.registerXpLamp
import osrsps.game.command.registerFarmingCommands
import osrsps.game.command.registerSlayerCommands
import osrsps.game.command.registerTrailCommands
import osrsps.game.command.registerXpRateCommands
import osrsps.game.command.registerTickCommands
import osrsps.game.command.registerVarCommands
import osrsps.game.command.registerZoneCommands
import osrsps.game.bank.Bank
import osrsps.game.bank.BankPinSettings
import osrsps.game.bank.BankScreen
import osrsps.game.bank.DepositBox
import osrsps.game.bank.getVarbitIfKnown
import osrsps.game.bank.setVarbitIfKnown
import osrsps.game.shop.OmnishopScreen
import osrsps.game.shop.Omnishops
import osrsps.game.shop.ShopScreen
import osrsps.game.shop.ShopTypes
import osrsps.game.combat.Aggression
import osrsps.game.combat.AttackStyles
import osrsps.game.combat.Combat
import osrsps.game.combat.DeathPlace
import osrsps.game.combat.Deaths
import osrsps.game.combat.DinhsBulwark
import osrsps.game.combat.MagicCombat
import osrsps.game.combat.MeleeCombat
import osrsps.game.combat.MultiCombat
import osrsps.game.combat.PoweredStaves
import osrsps.game.combat.Prayer
import osrsps.game.combat.Food
import osrsps.game.combat.Foods
import osrsps.game.combat.Poison
import osrsps.game.combat.StatusEffects
import osrsps.game.combat.Potions
import osrsps.game.combat.Prayers
import osrsps.game.combat.PvpCombat
import osrsps.game.combat.Skulls
import osrsps.game.combat.NpcCombat
import osrsps.game.combat.NpcDrains
import osrsps.game.combat.LootNotifications
import osrsps.game.combat.NpcDrops
import osrsps.game.combat.AvaDevices
import osrsps.game.combat.RangedCombat
import osrsps.game.combat.RangedWeapons
import osrsps.game.combat.SpecialAttacks
import osrsps.game.combat.Spells
import osrsps.game.combat.StatRestore
import osrsps.game.combat.Teleblock
import osrsps.game.content.DialogueLines
import osrsps.game.content.Diaries
import osrsps.game.content.Examines
import osrsps.game.content.ExplorersRing
import osrsps.game.content.ZaffBarrel
import osrsps.game.content.ResourceArea
import osrsps.game.content.CustomVars
import osrsps.game.content.HomeTeleport
import osrsps.game.content.Kudos
import osrsps.game.content.LodestoneNetwork
import osrsps.game.content.message
import osrsps.game.content.registerAdventurersCamp
import osrsps.game.content.registerBarfyBill
import osrsps.game.content.registerCandleSeller
import osrsps.game.content.registerChurch
import osrsps.game.content.registerEssenceMine
import osrsps.game.content.registerFatherUrhney
import osrsps.game.content.registerHamHideout
import osrsps.game.content.registerHamStorerooms
import osrsps.game.content.registerFarmsRoads
import osrsps.game.content.registerLumberYard
import osrsps.game.content.EdgevilleRespawn
import osrsps.game.content.registerGertrudesCat
import osrsps.game.content.registerClanCup
import osrsps.game.content.PollBooths
import osrsps.game.content.registerPollBooths
import osrsps.game.content.registerClanHub
import osrsps.game.content.registerBarbarianAnvil
import osrsps.game.content.registerMisthalinOptionPack
import osrsps.game.content.registerRaidTester
import osrsps.game.content.registerTolnasRift
import osrsps.game.content.registerDigsite
import osrsps.game.content.registerDigsiteDigs
import osrsps.game.content.registerExamCentre
import osrsps.game.content.registerDigsiteCamp
import osrsps.game.content.registerSourhogCave
import osrsps.game.content.registerChampionsChallenge
import osrsps.game.content.registerTearsOfGuthix
import osrsps.game.content.registerCats
import osrsps.game.content.Cats
import osrsps.game.content.RatPits
import osrsps.game.content.KillerwattPlane
import osrsps.game.content.registerKillerwattPlane
import osrsps.game.content.registerPostQuestLeftovers
import osrsps.game.content.registerRatPits
import osrsps.game.content.registerMisthalinSweep
import osrsps.game.content.registerMisthalinTownGaps
import osrsps.game.content.registerPaterdomus
import osrsps.game.content.registerSilvarea
import osrsps.game.content.registerLumbridgeSwamp
import osrsps.game.content.registerLumbridgeSwampCaves
import osrsps.game.content.SwampCavesHazards
import osrsps.game.content.SwampCaveGoblins
import osrsps.game.content.WallBeasts
import osrsps.game.content.registerRockslugs
import osrsps.game.content.registerSwampCaveGoblins
import osrsps.game.content.registerSwampTutors
import osrsps.game.content.registerHans
import osrsps.game.content.registerArchiveLobby
import osrsps.game.content.registerBanking
import osrsps.game.content.registerShops
import osrsps.game.content.SlayerMasters
import osrsps.game.content.SlayerRewards
import osrsps.game.content.Ducks
import osrsps.game.content.registerCrops
import osrsps.game.content.registerFredsFarm
import osrsps.game.content.registerGroatsFarm
import osrsps.game.content.registerMillLaneMill
import osrsps.game.content.registerLumbridgeTown
import osrsps.game.content.registerAlKharid
import osrsps.game.content.registerVarrock
import osrsps.game.content.registerDiaries
import osrsps.game.content.registerAntiqueLamps
import osrsps.game.content.registerDraynorVillage
import osrsps.game.content.WildernessDitch
import osrsps.game.content.registerEdgeville
import osrsps.game.content.registerWildernessDitch
import osrsps.game.content.registerEdgevilleDungeon
import osrsps.game.content.registerLavaMaze
import osrsps.game.content.registerChaosTemple
import osrsps.game.content.registerResourceArea
import osrsps.game.content.registerMageArenaBank
import osrsps.game.content.registerCrazyArchaeologist
import osrsps.game.content.registerChaosFanatic
import osrsps.game.content.registerScorpia
import osrsps.game.content.registerChaosElemental
import osrsps.game.content.registerArtio
import osrsps.game.content.registerCalvarion
import osrsps.game.content.registerSpindel
import osrsps.game.content.registerVenenatis
import osrsps.game.content.registerCorporealBeast
import osrsps.game.content.registerEscapeCaves
import osrsps.game.content.registerCallisto
import osrsps.game.content.RevenantCaves
import osrsps.game.content.SinglesPlus
import osrsps.game.content.registerRevenantCaves
import osrsps.game.content.registerRevenants
import osrsps.game.content.registerEmblemTrader
import osrsps.game.content.LootChest
import osrsps.game.content.WildernessStatistics
import osrsps.game.content.LootKeys
import osrsps.game.content.registerSkully
import osrsps.game.content.registerMaledictus
import osrsps.game.content.registerDeepWildernessDungeon
import osrsps.game.content.registerWildernessGodWars
import osrsps.game.content.registerWildernessAgility
import osrsps.game.content.registerWildernessSlayerCave
import osrsps.game.content.registerVetion
import osrsps.game.content.registerKingBlackDragon
import osrsps.game.tzhaar.FightCaves
import osrsps.game.content.MemberGates
import osrsps.game.content.BountyHunter
import osrsps.game.content.BountyHunterTargets
import osrsps.game.content.BountyHunterTrader
import osrsps.game.content.LarransKeys
import osrsps.game.content.LootingBag
import osrsps.game.content.SlayersEnchantment
import osrsps.game.content.registerBountyHunter
import osrsps.game.content.registerFeroxEnclave
import osrsps.game.content.registerKaramjaShips
import osrsps.game.content.registerKaramjaVolcano
import osrsps.game.content.registerMorUlRek
import osrsps.game.content.registerMorUlRekInner
import osrsps.game.content.registerBarnabyShip
import osrsps.game.content.registerBrimhavenTown
import osrsps.game.content.registerBrimhavenDungeon
import osrsps.game.content.registerBrimhavenAgilityArena
import osrsps.game.content.registerCairnIsle
import osrsps.game.content.registerTaiBwoWannai
import osrsps.game.content.registerShiloVillage
import osrsps.game.content.registerShiloPeople
import osrsps.game.content.registerShiloGemMine
import osrsps.game.content.registerShipyard
import osrsps.game.content.registerShiloTravel
import osrsps.game.content.AgilityArena
import osrsps.game.content.BrimhavenAgilityArena
import osrsps.game.content.registerInfernalEels
import osrsps.game.content.registerTzHaarShops
import osrsps.game.content.RunePacks
import osrsps.game.content.registerMusaPoint
import osrsps.game.content.registerWildernessObelisks
import osrsps.game.content.registerWildernessLevers
import osrsps.game.content.WildernessObelisks
import osrsps.game.content.registerSkullSceptre
import osrsps.game.content.registerTwiggy
import osrsps.game.content.registerStrongholdOfSecurity
import osrsps.game.content.registerBarbarianVillage
import osrsps.game.content.registerCooksGuild
import osrsps.game.content.registerEdgevilleMonastery
import osrsps.game.content.registerEdgevillePeople
import osrsps.game.content.registerEdgevilleShops
import osrsps.game.content.registerHaystacks
import osrsps.game.content.registerLodestones
import osrsps.game.content.registerAxeLogs
import osrsps.game.content.registerDraynorMarket
import osrsps.game.content.registerMartinTheMasterGardener
import osrsps.game.content.registerNed
import osrsps.game.content.registerAggie
import osrsps.game.content.registerDraynorJail
import osrsps.game.content.registerDraynorSewers
import osrsps.game.content.registerDraynorManor
import osrsps.game.content.registerDraynorManorPeople
import osrsps.game.content.registerDraynorManorGrounds
import osrsps.game.content.ManorHazards
import osrsps.game.content.registerWaterAndDummies
import osrsps.game.content.registerWiseOldMan
import osrsps.game.content.registerWizardsTower
import osrsps.game.content.registerWizardsTowerPeople
import osrsps.game.content.registerJalarast
import osrsps.game.content.registerRick
import osrsps.game.content.registerBones
import osrsps.game.content.ChampionsChallenge
import osrsps.game.content.GiantLairs
import osrsps.game.content.KingBlackDragon
import osrsps.game.content.WildernessLairFee
import osrsps.game.content.registerGiantBones
import osrsps.game.content.registerBryophyta
import osrsps.game.content.registerEmotes
import osrsps.game.content.registerObor
import osrsps.game.content.registerRoguesDen
import osrsps.game.content.registerRottenPotato
import osrsps.game.content.registerCombatTutors
import osrsps.game.content.registerLumbridgeCastle
import osrsps.game.dialogue.ChatFont
import osrsps.game.dialogue.Chatbox
import osrsps.game.dialogue.DialogueFile
import osrsps.game.dialogue.DialogueText
import osrsps.game.dialogue.Dialogues
import osrsps.game.ge.GrandExchange
import osrsps.game.ge.GrandExchangeScreen
import osrsps.game.ge.PriceChecker
import osrsps.game.instance.Instance
import osrsps.game.instance.Instances
import osrsps.game.loc.Doors
import osrsps.game.loc.Gates
import osrsps.game.loc.LocInteractions
import osrsps.game.loc.LocTypes
import osrsps.game.loc.Locs
import osrsps.game.loc.StaticLocs
import osrsps.game.npc.Npc
import osrsps.game.npc.NpcEffects
import osrsps.game.npc.NpcInteractions
import osrsps.game.npc.NpcScripts
import osrsps.game.npc.NpcSpawn
import osrsps.game.npc.Npcs
import osrsps.game.encounter.EncounterDef
import osrsps.game.encounter.Encounters
import osrsps.game.raid.ArchiveChestWindow
import osrsps.game.raid.ArchiveRaids
import osrsps.game.raid.Parties
import osrsps.game.raid.PartyScaling
import osrsps.game.script.Handlers
import osrsps.game.script.Op
import osrsps.game.script.OpTarget
import osrsps.game.skill.BirdNests
import osrsps.game.skill.Canoes
import osrsps.game.skill.Firemaking
import osrsps.game.skill.LightSources
import osrsps.game.skill.LevelUps
import osrsps.game.skill.Making
import osrsps.game.skill.Cooking
import osrsps.game.skill.Crafting
import osrsps.game.skill.CraftingData
import osrsps.game.skill.Fishing
import osrsps.game.skill.Fletching
import osrsps.game.skill.FletchingData
import osrsps.game.skill.Herblore
import osrsps.game.skill.HerbloreData
import osrsps.game.skill.Mining
import osrsps.game.skill.ShootingStars
import osrsps.game.skill.Pickpocketing
import osrsps.game.skill.Agility
import osrsps.game.skill.AgilityData
import osrsps.game.skill.Slayer
import osrsps.game.skill.SlayerData
import osrsps.game.skill.Thieving
import osrsps.game.skill.ThievingLocks
import osrsps.game.skill.SkillUnlocks
import osrsps.game.skill.Smithing
import osrsps.game.skill.Woodcutting
import osrsps.game.skill.WoodcuttingData
import osrsps.game.skill.magic.BoltEnchant
import osrsps.game.skill.magic.BoltEnchantData
import osrsps.game.skill.magic.TeleportData
import osrsps.game.skill.magic.Teleports
import osrsps.game.script.ScriptRunner
import osrsps.game.social.ClanFoundingRule
import osrsps.game.social.ClanLines
import osrsps.game.social.ClanStore
import osrsps.game.social.Clans
import osrsps.game.social.FriendChats
import osrsps.game.social.FriendsChatLines
import osrsps.game.social.FriendLists
import osrsps.game.social.IgnoreLists
import osrsps.game.social.PrivateMessages
import osrsps.game.social.Reports
import osrsps.game.trade.TradeJournal
import osrsps.game.trade.Trades
import osrsps.game.zone.ZoneKey
import osrsps.game.zone.ZoneLoc
import osrsps.game.zone.Zones
import osrsps.map.CollisionFlag
import osrsps.map.CollisionMap
import osrsps.map.Route
import osrsps.map.RouteTarget
import osrsps.map.Tile
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

private val logger = KotlinLogging.logger {}

/**
 * The game world: a single thread that runs a 600 ms cycle. Each cycle is a game tick in the [TickPhase] order unless
 * [clock] is paused. Logins arrive from RSProt's login threads and are completed at the start of the next cycle.
 */
class World(
    private val js5Crcs: IntArray,
    private val collision: CollisionMap,
    varTypes: VarTypes = VarTypes.NONE,
    /** Our own varps and varbits, with ids right after [varTypes]' (the cache's); see [CustomVars]. */
    val customVars: CustomVars = CustomVars.after(varTypes),
    /** Interface ids in the cache, or null when unknown (tests). */
    private val interfaceIds: Set<Int>? = null,
    /** Every random roll in the game comes from here; see [GameRandom]. */
    val random: GameRandom = GameRandom(),
    /** Set complete for every player at login. */
    val quests: Quests = Quests.NONE,
    /** Where players are saved on logout and every [AUTOSAVE_CYCLES]. */
    private val saves: SaveStore = MemorySaveStore(),
    /** Whose name is whose; see [Accounts]. The default, kept in memory with a cheap hash, is for tests. */
    private val accounts: Accounts = Accounts(MemorySaveStore(), iterations = 1_000),
    val objTypes: ObjTypes = ObjTypes.NONE,
    val npcTypes: NpcTypes = NpcTypes.NONE,
    /** The NPCs put in the world when it starts. */
    private val npcSpawns: List<NpcSpawn> = emptyList(),
    /** The animation, spotanim, sound and jingle ids the dev commands accept. */
    val effectIds: EffectIds = EffectIds.UNKNOWN,
    locTypes: LocTypes = LocTypes.NONE,
    /** The locs the cache's maps place. */
    staticLocs: StaticLocs = StaticLocs(),
    /** What `::scenario` can start. */
    val scenarios: Scenarios = Scenarios.NONE,
    /** The dialogue font's widths, for counting a dialogue's lines; see [ChatFont]. */
    chatFont: ChatFont = ChatFont.APPROXIMATE,
    /** The journal scroll's font (p12_full), for wrapping the diaries' task lines as the client draws them. */
    scrollFont: ChatFont = ChatFont.APPROXIMATE,
    /** The dialogue file, read at start and again by `::dialogue`; null for none, so every line shows its key. */
    private val dialogueFile: Path? = null,
    /** Where reports are appended (data/reports.jsonl); null keeps them in memory (tests). */
    private val reportsFile: Path? = null,
    /** The time reports are stamped and rate-limited by; tests move it. */
    private val reportsClock: () -> java.time.Instant = java.time.Instant::now,
    /** Where clans and the clan founding rule are kept (data/); null keeps them in memory (tests). */
    clansDir: Path? = null,
    /** The time clans are founded by (one a day per founder); tests move it. */
    clansClock: () -> java.time.Instant = java.time.Instant::now,
    /** The real time crops grow by, ms since 1970 ([osrsps.game.skill.farming.FarmingClock]); tests move it. */
    farmingClock: () -> Long = System::currentTimeMillis,
    /** The real time random events fall due by, ms since 1970 ([osrsps.game.content.randomevents.RandomEvents]); tests move it. */
    randomEventClock: () -> Long = System::currentTimeMillis,
    /** The UTC day Zaff's barrel sells a day's staves by ([ZaffBarrel]); tests fix it. */
    zaffDay: () -> Long = { java.time.LocalDate.now(java.time.ZoneOffset.UTC).toEpochDay() },
    /** Whether crops fall ill on their own; tests of other farming turn it off and make crops ill with `::farmdisease`. */
    farmingDiseases: Boolean = true,
    /** Who may run the commands that change the world for everyone. */
    val admins: Admins = Admins.EVERYONE,
    /** The combat tab's attack styles by weapon category, from the cache; tests get unarmed only. */
    attackStyles: AttackStyles = AttackStyles.DEFAULT,
    /** What each NPC fights with; an NPC with none can't be attacked. */
    npcCombat: NpcCombat = NpcCombat.NONE,
    /** What each NPC drops when it dies; see [NpcDrops]. */
    val npcDrops: NpcDrops = NpcDrops.NONE,
    /** Raid NPCs' hitpoints by party size; see [PartyScaling]. */
    val partyScaling: PartyScaling = PartyScaling.NONE,
    /** The boss fights content has written, for [Encounters] and `::raid`. */
    encounterDefs: List<EncounterDef> = emptyList(),
    /** The bows, crossbows and ammunition [RangedCombat] fires; tests that shoot pass their own. */
    val rangedWeapons: RangedWeapons = RangedWeapons.NONE,
    /** The combat spells [MagicCombat] casts; tests that cast pass their own. */
    val spells: Spells = Spells.NONE,
    /** The prayer book's prayers ([Prayers]); tests that pray pass their own. */
    prayerList: List<Prayer> = emptyList(),
    /** What can be eaten, by obj type id ([Foods]); tests that eat pass their own. */
    foodList: Map<Int, Food> = emptyMap(),
    /** What can be drunk ([Potions]); tests that drink pass their own. */
    potionData: Potions.Data = Potions.Data.NONE,
    /** The shops and their stock; tests that shop pass their own. */
    val shopTypes: ShopTypes = ShopTypes.NONE,
    /** The cache's omnishops (the shared reward-shop interface); tests that use one pass their own. */
    val omnishops: Omnishops = Omnishops.NONE,
    /** The cache's Grand Exchange item sets; tests that use them pass their own. */
    val itemSets: osrsps.game.ge.ItemSets = osrsps.game.ge.ItemSets.NONE,
    /** The cache's collection log tabs, pages and items; tests that log items pass their own. */
    collectionLogCatalog: osrsps.game.collection.CollectionLogCatalog = osrsps.game.collection.CollectionLogCatalog.NONE,
    /** The levels whose level-up plays a skill's unlock jingle; see [LevelUps]. */
    skillUnlocks: SkillUnlocks = SkillUnlocks.NONE,
    /** The levels needed to wear items; tests that check levels pass their own. */
    wearRequirements: WearRequirements = WearRequirements.NONE,
    /** The Grand Exchange price snapshot at start; see [ItemPrices]. */
    itemPrices: ItemPrices = ItemPrices.NONE,
    /** Where `::itemprices` reads the snapshot again and writes a new one; null for none (tests). */
    private val itemPricesFile: Path? = null,
    /** Locks a name after repeated wrong passwords; see [LoginGuard]. */
    private val loginGuard: LoginGuard = LoginGuard(),
    /** Addresses that may not log in; see [IpBans]. */
    val ipBans: IpBans = IpBans(),
    /** The server-wide XP multiplier every player's XP drops are multiplied by; see [XpRate]. */
    val xpRate: XpRate = XpRate(),
    /** The All Settings window's settings, from the cache; tests that click them pass their own. */
    settings: SettingsCatalog = SettingsCatalog.NONE,
    /** Each weapon's special attack cost, by obj id, from the cache's enum 906 ([SpecialAttacks]); tests that spec pass their own. */
    specialAttackCosts: Map<Int, Int> = emptyMap(),
    /** The Agility obstacles ([Agility]); tests that cross their own pass them. */
    agilityData: AgilityData = AgilityData.load(),
    /** Slayer's tasks, masters and rewards, from the cache ([osrsps.cache.SlayerLoader]); tests that slay pass their own. */
    slayerData: SlayerData = SlayerData.NONE,
    /** The fairy ring codes, from the cache's `fairyring` table ([osrsps.cache.FairyRingLoader]); tests that travel pass their own. */
    fairyRingCodes: osrsps.game.content.FairyRingCodes = osrsps.game.content.FairyRingCodes.NONE,
    /** Treasure Trails' steps, from the cache's clue helper tables ([osrsps.cache.TrailLoader]); tests that dig pass their own. */
    trailData: osrsps.game.trail.TrailData = osrsps.game.trail.TrailData.NONE,
    /** What reward caskets give, from trail-rewards.json. */
    val trailRewards: osrsps.game.trail.TrailRewards = osrsps.game.trail.TrailRewards.NONE,
    /** Whether shooting stars land on their own ([ShootingStars]); tests land theirs with `::star land`. */
    starCycle: Boolean = false,
    /** Construction's furniture, from the cache ([osrsps.cache.FurnitureLoader]); tests that build pass their own. */
    furnitureData: osrsps.game.skill.construction.FurnitureData = osrsps.game.skill.construction.FurnitureData.NONE,
    costumeData: osrsps.game.skill.construction.CostumeData = osrsps.game.skill.construction.CostumeData.NONE,
    /** Real time between cycles. Only tests shorten it; the game itself always runs at [TICK_MILLIS]. */
    private val cycleMillis: Long = TICK_MILLIS,
    /** The cache's identity kits, which ::look and the makeover screens check kits against. */
    val idkTypes: IdkTypes = IdkTypes.NONE,
    /** The makeover screen's pages, from the cache; tests that open it pass their own. */
    val makeoverCatalog: osrsps.game.look.MakeoverCatalog = osrsps.game.look.MakeoverCatalog.NONE,
) : GameConnectionHandler<Player> {
    /**
     * The cache's varps and varbits plus our own ([customVars]), which the client gets through the cache overlay and
     * a save keeps by name.
     */
    val varTypes: VarTypes = varTypes.with(customVars.varbits, customVars.varpNames)

    lateinit var network: NetworkService<Player>

    private val movement = Movement(collision)
    internal val interfaces = Interfaces()

    // Before commands: the tick commands keep hold of it.
    val clock = TickClock()

    /** Content handlers for clicks, by what was clicked and which option. */
    val handlers = Handlers()

    /** Locs, ground objs, graphics, projectiles and sounds, sent to the players near them. */
    val zones = Zones()

    /** Every loc in the world now; changing one updates collision and the zones. */
    val locs = Locs(locTypes, staticLocs, collision, zones) { tick }

    val doors = Doors(locs)

    /** Private copies of parts of the map; see [Instances]. */
    val instances = Instances(collision, staticLocs, locTypes)

    /** Raid parties; see [Parties]. */
    val parties = Parties()

    /** The Fractured Archive's runs; see [ArchiveRaids]. */
    val archiveRaids = ArchiveRaids(this)

    /** The TzHaar Fight Cave; see [FightCaves]. */
    val fightCaves = FightCaves(this)
    val inferno = osrsps.game.tzhaar.Inferno(this)

    /** Boss fights in progress; see [Encounters]. */
    val encounters = Encounters(this, encounterDefs)

    /** Fence gates, both leaves at once; see [Gates]. */
    val gates = Gates(locs)

    /** The six Wilderness obelisks' lit stones and the teleports they have going ([WildernessObelisks]). */
    val obelisks = WildernessObelisks(this)

    val npcs = Npcs(collision, random)

    /**
     * Where an NPC of a type puts its drop, when not on its south-west tile: Brutus's on his tile nearest the killer
     * (killer null when there is none).
     */
    val dropTiles = HashMap<Int, (Npc, Player?) -> osrsps.map.Tile>()

    /** What NPCs do on their own: timers, per-tick actions and deaths that content gives them; see [NpcScripts]. */
    val npcScripts = NpcScripts(npcs) { tick }

    /** The giant bosses' lairs ([GiantLairs]): Obor's. */
    val giantLairs = GiantLairs(this)

    /** Scurrius's lairs, public and private ([osrsps.game.content.ScurriusLairs]). */
    val scurriusLairs = osrsps.game.content.ScurriusLairs(this)

    /** Scurrius's MVP and non-MVP loot and kill count; see [osrsps.game.content.ScurriusLoot]. */
    val scurriusLoot = osrsps.game.content.ScurriusLoot(this)

    /** Brutus's fields, one a player ([osrsps.game.content.BrutusPens]). */
    val brutusPens = osrsps.game.content.BrutusPens(this)
    /** The Champions' Challenge in the Champions' Guild's basement ([ChampionsChallenge]). */
    val championsChallenge = ChampionsChallenge(this)
    val tearsOfGuthix = osrsps.game.content.TearsOfGuthix(this)

    /** Brutus's records across the server, his scoreboard's global column. */
    val brutusRecords = osrsps.game.content.BrutusRecords(clansDir?.resolve(osrsps.game.content.BrutusRecords.FILE_NAME))

    /** Demonic Brutus's, the scoreboard's Read (Demonic). */
    val brutusDemonicRecords = osrsps.game.content.BrutusRecords(clansDir?.resolve(osrsps.game.content.BrutusRecords.DEMONIC_FILE_NAME))
    /** Pet cats out following their players; see [Cats]. */
    val cats = Cats(this, collision)

    /** Varrock's rat pits under the manhole east of the city; see [RatPits]. */
    val ratPits = RatPits(this, collision)

    /** The Killerwatt plane through Professor Oddenstein's portal; see [KillerwattPlane]. */
    val killerwattPlane = KillerwattPlane(this)

    /** The Wilderness bosses' shared rules: group loot, kill counts, `::wboss`; see [WildernessBosses]. */
    val wildernessBosses = osrsps.game.content.WildernessBosses(this)
    val escapeCaves = osrsps.game.content.EscapeCaves()

    val scripts = ScriptRunner(handlers, interfaces::closeModals) { tick }

    /** Items on the ground: drops, takes, their timers and item spawns. */
    val groundObjs = GroundObjs(
        zones, objTypes, scripts, collision, { findPlayer(it) != null }, { players.count { it != null } },
        // Both sides of a hand-over are saved at once, so a crash can't give the item back to one and leave it with
        // the other. The one who let it go first: a crash between the two writes then loses the item rather than
        // doubling it. Live's saves are its own business; this is ours.
        handedOver = { taker, owner ->
            findPlayer(owner)?.let(::save)
            save(taker)
        },
        words = ::textFor,
        dropsStayPrivate = { archiveRaids.isDown(it) },
        takeInto = { player, type, count -> LootingBag.takeInto(this, player, type, count) },
        // A raid member's supplies picked up, their own or another's: the allowance first, so the saves have it (R26A-1).
        taken = { taker, owner, obj ->
            archiveRaids.supplies.pickedUp(taker, owner, findPlayer(owner), obj.id, obj.count)
            // A loot key left on the floor for its killer is "dropped" by them, so no hand-over saves them: saved here,
            // so a crash can't leave the key's loot with no key to open it (Codex review on #1086).
            if (LootKeys.isKey(obj.id) && owner == taker.saveKey) save(taker)
        },
    )

    val equipment = Equipment(objTypes, wearRequirements)
    private val itemWeights = ItemWeights(objTypes)

    /** What [player] carries in grams now, from their backpack and worn items, rather than at the last tick's update. */
    fun weightNow(player: Player): Int = itemWeights.total(player)
    private val graceful = Graceful(objTypes)

    /** Melee combat with NPCs; see [Combat]. */
    val combat = Combat(
        equipment, attackStyles, npcCombat, rangedWeapons, prayerBoosts = { prayers.boosts(it) },
        slayerHelm = { player, npc -> slayer.helm(player, npc) },
        notYours = { player, npc -> slayer.superiors.barred(player, npc) },
        ownSuperior = { player, npc -> slayer.superiors.owns(player, npc) },
    )

    /** The prayer book; see [Prayers]. */
    val prayers = Prayers(
        prayerList, equipment, setOverhead = { player, icon -> player.infos.playerInfo.avatar.extendedInfo.setOverheadIcon(icon) }, words = ::textFor,
    )

    /** The Grand Exchange prices now; `::itemprices` reads the file again. */
    @Volatile
    var itemPrices: ItemPrices = itemPrices
        private set

    /** The drop item warning setting; see [DropWarnings]. */
    private val dropWarnings = DropWarnings(objTypes, scripts, { dialogues }) { player, slot ->
        val id = player.inventory[slot]?.id
        if (groundObjs.drop(player, slot) != null && id != null) {
            essencePouches.dropped(player, id)
            arceuusRunecraft.dropped(player, id)
        }
    }

    internal val inventoryTab: InventoryTab = InventoryTab(
        objTypes, scripts, interfaces::closeModals,
        wear = { player, slot -> equipmentTab.wear(player, slot) },
        onDrop = dropWarnings::drop,
        price = { this.itemPrices.price(it) },
        desc = { player, type -> if (type.isCert) textFor(player)[Examines.NOTE] else type.desc ?: "" },
        words = ::textFor,
    )

    /** The bank's rules and the bank interface; see [BankScreen]. */
    // The Gravedigger's coffins can't be banked: the graveyard's mausoleum is a deposit box (Codex review on #890). Nor
    // can loot keys (the Wiki's Loot key page).
    val bank = Bank(objTypes, notBankable = osrsps.game.content.randomevents.Gravedigger.COFFINS.toSet() + LootKeys.KEYS)

    val bankScreen = BankScreen(
        bank, objTypes, scripts, interfaces::openModal,
        examine = { player, id, count -> objTypes[id]?.let { inventoryTab.examine(player, it, count) } },
        bonuses = equipment::bonuses,
        wear = { player, slot -> equipmentTab.wear(player, slot) },
        remove = { player, wearpos -> equipmentTab.remove(player, wearpos) },
        words = ::textFor,
        keptOn = { player, id -> equipment.keptOn(player, id) },
    )

    /** Bank deposit boxes; see [DepositBox]. */
    val depositBox = DepositBox(
        bankScreen, interfaces::openModal,
        examine = { player, id, count -> objTypes[id]?.let { inventoryTab.examine(player, it, count) } },
    )

    /** The bankers' PIN settings screen; see [BankPinSettings]. */
    val bankPinSettings = BankPinSettings(interfaces::openModal)

    private val settingsSide = SettingsSide()
    private val allSettings = AllSettings(
        settings, interfaces, scripts, words = ::textFor,
        pronounsPicked = { player, pronoun ->
            if (pronoun != player.look.pronoun) setLook(player, player.look.copy(pronoun = pronoun))
            makeoverScreen.pronounPicked(player, pronoun)
        },
    )
    private val worldMap = WorldMapScreen(interfaces)

    /** Grand Exchange offers; see [GrandExchange]. */
    val grandExchange = GrandExchange(objTypes, { this.itemPrices }, { tick }, taxExempt = GrandExchange.taxExempt(objTypes)).also { it.npcSells(shopTypes) }

    /** The Grand Exchange's offers screen; see [GrandExchangeScreen]. */
    val grandExchangeScreen = GrandExchangeScreen(
        grandExchange, interfaces::openModal, scripts,
        examine = { player, id, count -> objTypes[id]?.let { inventoryTab.examine(player, it, count) } },
        words = ::textFor,
        toBank = ::bankItems,
        closeModals = interfaces::closeModals,
    )

    /** The Grand Exchange guide prices screen; see [PriceChecker]. */
    val priceChecker = PriceChecker(
        grandExchange, objTypes, interfaces::openModal, interfaces::closeModals, scripts,
        examine = { player, id, count -> objTypes[id]?.let { inventoryTab.examine(player, it, count) } },
        words = ::textFor,
        drop = { player, type, count -> dropUnder(player, type, count) },
    )

    /** The Grand Exchange experts' price lists; see [osrsps.game.ge.PriceGuides]. */
    val priceGuides = osrsps.game.ge.PriceGuides(
        osrsps.game.ge.PriceGuides.load(objTypes), grandExchange::guidePrice, interfaces::openModal, interfaces::closeModals,
        words = ::textFor,
    )

    /** The Grand Exchange clerks' item sets window; see [ItemSetsScreen]. */
    val itemSetsScreen = osrsps.game.ge.ItemSetsScreen(
        itemSets, objTypes, interfaces::openModal, interfaces::closeModals,
        toggleFilter = { player ->
            if (player.vars.types.varbit(osrsps.game.ge.ItemSetsScreen.FILTER_VARBIT) != null) {
                val now = player.vars.getVarbit(osrsps.game.ge.ItemSetsScreen.FILTER_VARBIT)
                interfaces.setVarbitNow(player, osrsps.game.ge.ItemSetsScreen.FILTER_VARBIT, 1 - now)
            }
        },
        examine = { player, id, count -> objTypes[id]?.let { inventoryTab.examine(player, it, count) } },
        words = ::textFor,
    )

    /** The window over a player's unclaimed loot of The Fractured Archive: the vault's chests and the lobby's Loot Wheelbarrow. */
    val archiveChestWindow = ArchiveChestWindow(
        objTypes, interfaces::openModal, interfaces::closeModals, interfaces::setVarbitNow, bankScreen, scripts, { dialogues },
        examine = { player, id, count -> objTypes[id]?.let { inventoryTab.examine(player, it, count) } },
        words = ::textFor,
    )

    /** Puts [count] of [id] into [player]'s bank as a deposit would, a note as its item; returns how many went in. */
    internal fun bankItems(player: Player, id: Int, count: Int): Int {
        val from = Inventory(-1, 1)
        from[0] = InvObj(id, count)
        return when (val deposit = bank.deposit(player.bank, bankScreen.tabs(player), from, 0, count)) {
            is Bank.Deposit.Done -> deposit.count
            is Bank.Deposit.Partly -> deposit.count
            else -> 0
        }
    }

    /** Shops and their shared stock; see [ShopScreen]. */
    val shopScreen = ShopScreen(
        shopTypes, objTypes, interfaces::openModal, examine = inventoryTab::examine, words = ::textFor,
        logged = { player, type -> collectionLog.add(player, type.id, 1) },
        opened = { player, type -> diaries.shopOpened(player, type.key) },
    )

    /** The omnishop interface's shops, as the Quartermaster's Alliance Supplies; see [OmnishopScreen]. */
    val omnishopScreen = OmnishopScreen(
        objTypes, interfaces::openModal, interfaces::closeModals,
        setVarpNow = { player, id, value ->
            player.vars[id] = value
            interfaces.sendVarpNow(player, id)
        },
        examine = { player, id, count -> objTypes[id]?.let { inventoryTab.examine(player, it, count) } },
        words = ::textFor,
    )

    private val equipmentTab = EquipmentTab(equipment, objTypes, scripts, inventoryTab, interfaces::openModal, spells = spells, words = ::textFor, worn = { player, obj -> diaries.worn(player, obj) })

    private val interactions = Interactions(words = ::textFor)

    private val follows = Follows(movement, { players[it.index] === it })

    private val locInteractions = LocInteractions(
        locs, collision, movement, handlers, scripts, doors, gates, words = ::textFor, inInstance = { x, z -> instances.at(x, z) != null },
        forInstances = { it, x, z ->
            it in ArchiveRaids.INSTANCE_LOCS || it in GiantLairs.INSTANCE_LOCS || it in KingBlackDragon.INSTANCE_LOCS ||
                it in osrsps.game.skill.construction.House.INSTANCE_LOCS || it in FightCaves.INSTANCE_LOCS ||
                it in osrsps.game.content.Scurrius.INSTANCE_LOCS ||
                it in osrsps.game.content.Brutus.INSTANCE_LOCS ||
                it in osrsps.game.tzhaar.Inferno.INSTANCE_LOCS ||
                it in osrsps.game.skill.construction.FurnitureBuilds.INSTANCE_LOCS ||
                it in osrsps.game.skill.construction.CostumeRoom.INSTANCE_LOCS ||
                it in osrsps.game.skill.construction.Jester.INSTANCE_LOCS ||
                it in osrsps.game.skill.construction.Dungeon.INSTANCE_LOCS ||
                it in osrsps.game.skill.construction.Oubliette.INSTANCE_LOCS ||
                it in osrsps.game.skill.construction.TreasureRoom.INSTANCE_LOCS ||
                it in osrsps.game.skill.construction.TreasureHunt.INSTANCE_LOCS ||
                it in osrsps.game.skill.construction.PrizeChest.INSTANCE_LOCS ||
                it in osrsps.game.content.randomevents.FreakyForester.INSTANCE_LOCS ||
                it in osrsps.game.content.randomevents.DrillDemon.INSTANCE_LOCS ||
                it in osrsps.game.content.randomevents.Gravedigger.INSTANCE_LOCS ||
                it in osrsps.game.content.randomevents.EvilBob.INSTANCE_LOCS ||
                it in osrsps.game.content.randomevents.PrisonPete.INSTANCE_LOCS ||
                it in osrsps.game.content.randomevents.EvilTwin.INSTANCE_LOCS ||
                it in osrsps.game.content.randomevents.Maze.INSTANCE_LOCS ||
                it in osrsps.game.content.randomevents.Pinball.INSTANCE_LOCS ||
                it in osrsps.game.content.randomevents.SurpriseExam.INSTANCE_LOCS ||
                // The clan hall's are common locs (a Varrock bank booth, a deposit box, an oven): only in a clan's hall
                // (exploit review R55C-3).
                ((it in osrsps.game.content.ClanHall.INSTANCE_LOCS || it == PollBooths.CLAN_HALL_BOOTH) && clanHall.clanAt(x, z) != null)
        },
    )

    /** Lets loc type [id] be used from the tiles [tiles] gives, as a stepping stone from the bank; see [LocInteractions.useFrom]. */
    fun useLocFrom(id: Int, tiles: (Player, ZoneLoc) -> List<Tile>) = locInteractions.useFrom(id, tiles)

    val npcInteractions: NpcInteractions = NpcInteractions(
        npcs, npcTypes, collision, movement, handlers, scripts, { tick },
        attack = { player, npc -> meleeCombat.attack(player, npc) },
        attackFromAfar = { player, npc -> meleeCombat.attackFromAfar(player, npc) },
        words = ::textFor,
    )

    /** Where combat is multi-way; see [MultiCombat]. */
    val multiCombat = MultiCombat.load()

    /** Players fighting NPCs; see [MeleeCombat]. */
    val meleeCombat: MeleeCombat = MeleeCombat(
        npcs, collision, movement, combat, random, { tick }, removeNpc = ::removeNpc, spawnNpc = { spawnNpc(it) },
        players = { players.asSequence().filterNotNull() },
        face = { player, npc -> npcInteractions.face(player, npc) }, stopFacing = { npcInteractions.stopFacing(it) },
        onDeath = { deaths.die(it) },
        loot = ::dropLoot,
        ranged = { player, npc -> magicCombat.fight(player, npc) ?: rangedCombat.fight(player, npc) },
        multi = multiCombat, sameFight = { a, b -> encounters.sameFight(a, b) }, protects = prayers::protects,
        // A shot from an instance lands only in it: its copy of the map may already be gone, so an NPC on a dynamic tile
        // needs the player in an instance holding its tile.
        shotLands = { npc, player ->
            !instances.inDynamicArea(npc.x, npc.z) || instances.at(player.x, player.z)?.contains(npc.x, npc.z) == true
        },
        hasPrayer = prayers::has, prayersOff = prayers::deactivateAll,
        words = ::textFor,
        npcDied = { npcScripts.died(it) },
        npcKilled = { npc, killer ->
            slayer.killed(npc, killer)
            killer?.let { diaries.killed(it, npc) }
            championsChallenge.killed(npc, killer)
        },
        poisonNpc = { npc, severity -> poison.poison(npc, severity) }, envenomNpc = { poison.envenom(it) },
        poisonPlayer = { player, severity -> poison.poison(player, severity) },
        special = { specialAttacks.use(it, combat.weapon(it)) },
        specialLanded = { npc, dealt, special -> specialAttacks.landed(npc, dealt, special) },
        projectile = zones::projectile,
        npcDamaged = { npc, player, dealt ->
            archiveRaids.damaged(npc, player, dealt)
            slayer.damaged(npc, player, dealt)
            wildernessBosses.damaged(npc, player, dealt)
            scurriusLoot.damaged(npc, player, dealt)
            osrsps.game.content.Bryophyta.damaged(this, npc, player)
            osrsps.game.content.CorporealBeast.damaged(this, npc, dealt)
            osrsps.game.content.EvilChicken.damaged(this, npc, player)
            gamesRoom.damaged(npc, player, dealt)
        },
        hurtAlive = { jewelleryEffects.hurt(it) },
        dropPvpHits = { pvpCombat.dropIncoming(it) },
    )

    /** Aggressive NPCs going for players, and players' tolerance; see [Aggression]. */
    val aggression = Aggression(npcs, collision, { combat.npcCombat[it.type] }, meleeCombat, random, { tick }, players = { players.asSequence().filterNotNull().filter { !it.loggedOut } })

    /** Players shooting NPCs with bows and crossbows; see [RangedCombat]. */
    val rangedCombat: RangedCombat = RangedCombat(
        npcs, collision, movement, combat, objTypes, rangedWeapons, meleeCombat, random, { tick },
        projectile = zones::projectile, dropAmmo = ::dropAmmo,
        face = { player, npc -> npcInteractions.face(player, npc) }, stopFacing = { npcInteractions.stopFacing(it) },
        multi = multiCombat, words = ::textFor, recovery = AvaDevices::recovery,
    )

    /** Tumeken's shadow and the powered staves to come; see [PoweredStaves]. */
    val poweredStaves = PoweredStaves(objTypes, words = ::textFor)

    /** Players casting combat spells on NPCs; see [MagicCombat]. */
    val magicCombat: MagicCombat = MagicCombat(
        npcs, collision, movement, combat, objTypes, spells, meleeCombat, random, { tick },
        projectile = zones::projectile,
        face = { player, npc -> npcInteractions.face(player, npc) }, stopFacing = { npcInteractions.stopFacing(it) },
        multi = multiCombat, poweredStaves = poweredStaves, words = ::textFor,
    )

    /** Players fighting players in the Wilderness; see [PvpCombat]. */
    val pvpCombat = PvpCombat(
        collision, movement, combat, meleeCombat, rangedCombat, magicCombat, random, { tick },
        inWorld = { players[it.index] === it && !it.loggedOut }, words = ::textFor, protects = prayers::protects,
        multi = multiCombat, players = { players.asSequence().filterNotNull() }, singlesPlus = SinglesPlus::at,
    )

    /** Home Teleport; see [HomeTeleport]. Its target is a seam the lodestone network takes ([registerLodestones]). */
    val homeTeleport = HomeTeleport(
        currentTick = { tick }, nowMinutes = { System.currentTimeMillis() / 60_000 }, inCombat = { inCombat(it) },
        teleport = { player, to -> teleport(player, to.x, to.z, to.level) },
        message = { player, line, values -> message(player, line, *values) },
    )

    /** Player death and gravestones; see [Deaths]. */
    val deaths: Deaths = Deaths(
        objTypes, graveType = npcTypes[Deaths.GRAVE], currentTick = { tick },
        players = { players.asSequence().filterNotNull() }, findPlayer = ::findPlayer,
        spawnNpc = ::spawnNpc, removeNpc = ::removeNpc,
        teleportToSpawn = { teleport(it, SPAWN_X, SPAWN_Z, SPAWN_LEVEL) },
        openModal = { player, id -> interfaces.openModal(player, FrameSlot.MAINMODAL, id) },
        closeModals = interfaces::closeModals, setVarbitNow = interfaces::setVarbitNow, cancelScripts = scripts::clearAll,
        prayersOff = prayers::deactivateAll, protectItem = { prayers.has(it, Prayers.PROTECT_ITEM) },
        examine = inventoryTab::examine, value = { this.itemPrices.deathValue(it) },
        words = ::textFor, cure = {
            poison.clear(it)
            statusEffects.clear(it)
            it.wearyTicks = 0
            specialAttacks.refill(it)
        },
        placeOf = ::deathPlace,
        fell = {
            archiveRaids.fell(it)
            BountyHunterTargets.fell(this, it, it.deathKiller)
            brutusPens.runOf(it)?.let { run ->
                osrsps.game.content.BrutusScoreboard.died(this, it, run.demonic)
                if (run.demonic) osrsps.game.content.DemonicBrutus.killedPlayer(this, run)
            }
        },
        // And a death on the balance beam takes back the pugel it gave (Codex review on #1018).
        takePlaceItems = { randomEvents.areas.takePlaceItems(it); combatRoom.dying(it) },
        teleport = { player, x, z, level -> teleport(player, x, z, level) },
        drop = { player, type, count -> dropUnder(player, type, count) },
        setVarpNow = { player, varp, value ->
            if (varp < player.vars.types.varpCount) {
                player.vars[varp] = value
                interfaces.sendVarpNow(player, varp)
            }
        },
        takeFromBank = { player, id, count -> bank.take(player.bank, bankScreen.tabs(player), id, count) },
        supply = { id -> id in foods.all || id in potions.all || id == objTypes.find("jewl_necklace_of_phoenix")?.id },
        // The killer credited gets their PJ timer, though a monster's hit finished the victim.
        // Their Wilderness kills and deaths count here too (the Wilderness Statistics board, Skully): a killer offline by
        // now gets no kill, as their save isn't open to change (GUESSED).
        killerOf = { victim ->
            pvpCombat.killerOf(victim)?.also { key ->
                pvpCombat.credited(victim, key)
                victim.vars[customVars.wildernessDeathsVarp] = victim.vars[customVars.wildernessDeathsVarp] + 1
                playerBySaveKey(key)?.let { it.vars[customVars.wildernessKillsVarp] = it.vars[customVars.wildernessKillsVarp] + 1 }
            }
        },
        forfeit = { WildernessLairFee.forfeit(it) + RevenantCaves.forfeit(it) },
        diedUnkilled = RevenantCaves::lose,
        alwaysLost = setOf(LarransKeys.KEY) + LootingBag.BAGS,
        destroyedOnDeath = LootingBag.BAGS,
        emptyBag = { player, pvp -> LootingBag.empty(this, player, keepFoodAndPotions = !pvp) },
        diedLosing = {
            BountyHunterTargets.died(this, it, it.deathKiller)
            BountyHunter.payDeathFee(this, it)
        },
        // The victim's, seen by the killer alone at first: a pickup is a hand-over, which saves the victim with the
        // taker. Never merged into a stack already there, so the loot keeps its own timers.
        dropForKiller = { victim, killer, type, count, x, z, level ->
            groundObjs.addPrivate(
                type, count, x, z, level, killer, Deaths.PVP_LOOT_PRIVATE_TICKS, Deaths.PVP_LOOT_DESPAWN_TICKS,
                neverPublic = false, droppedBy = victim.saveKey, merge = false,
            )
        },
        // Saved with the lost items out, before they go down for the killer (see dropForKiller).
        saveNow = ::save,
        takeLootKeys = LootKeys::takeAll,
        handOver = { victim, killer, loot, keys, x, z, level ->
            LootKeys.handOver(this, victim, killer, loot, keys, x, z, level) { obj ->
                groundObjs.addPrivate(
                    objTypes[obj.id] ?: ObjType(obj.id), obj.count, x, z, level, killer, Deaths.PVP_LOOT_PRIVATE_TICKS,
                    Deaths.PVP_LOOT_DESPAWN_TICKS, neverPublic = false, droppedBy = victim.saveKey, merge = false,
                )
            }
            // A key goes straight to the killer, with no pickup to save them (the floor's hand-over does): saved now,
            // after the victim (saveNow, above), so a crash can't lose the loot from both (Codex review on #1086).
            playerBySaveKey(killer)?.let(::save)
        },
    )

    /**
     * Where a player dying here comes back and their grave goes: a raid's say ([ArchiveRaids.deathPlace]); in any other
     * instance the grave goes to its exit, since nobody could get back in to it (exploit review round 9, INST-1), and
     * they come back at the spawn, except a private King Black Dragon lair's, whose grave goes in the open lair
     * ([KingBlackDragon.graveTile]); elsewhere, Edgeville for a player who bought
     * Krystilia's respawn there ([EdgevilleRespawn]), else null: the spawn, and the grave where they fell.
     */
    private fun deathPlace(player: Player): DeathPlace? {
        archiveRaids.deathPlace(player)?.let { return it }
        fightCaves.deathPlace(player)?.let { return it }
        houses.deathPlace(player)?.let { return it }
        scurriusLairs.deathPlace(player)?.let { return it }
        inferno.deathPlace(player)?.let { return it }
        championsChallenge.deathPlace(player)?.let { return it }
        val instance = instances.at(player.x, player.z) ?: return EdgevilleRespawn.deathPlace(this, player)
        KingBlackDragon.graveTile(this, player.x, player.z)?.let { return DeathPlace(keepItems = false, it.x, it.z, 0, SPAWN_X, SPAWN_Z, SPAWN_LEVEL) }
        return DeathPlace(keepItems = false, instance.exitX, instance.exitZ, instance.exitLevel, SPAWN_X, SPAWN_Z, SPAWN_LEVEL)
    }

    /** The words of every dialogue line now; see [loadDialogue]. Set directly only by tests (Hangman's answers). */
    var dialogueText: DialogueText = DialogueText.NONE
        internal set

    /** The words [player] sees: none, so every line shows its key, while they have `::keys` on. */
    fun textFor(player: Player): DialogueText = if (player.showDialogueKeys) DialogueText.NONE else dialogueText

    /** The friends lists; see [FriendLists]. */
    val friendLists = FriendLists({ onlinePlayers }, ::accountName) { player, line -> player.message(textFor(player)[line]) }

    /** The ignore lists; see [IgnoreLists]. */
    val ignoreLists = IgnoreLists(::accountName) { player, line -> player.message(textFor(player)[line]) }

    /** Trading between players; see [Trades]. */
    val trades = Trades(
        collision, movement, { players[it.index] === it }, ignoreLists, ::textFor, interfaces::openModal, interfaces::closeModals,
        objTypes = objTypes,
        price = { itemPrices.price(it) },
        startScript = { player, script -> if (!player.scripts.delayed) scripts.start(player, script) },
        examine = { player, type, count -> inventoryTab.examine(player, type, count) },
        overflow = { player, obj -> objTypes[obj.id]?.let { groundObjs.give(player, it, obj.count) } },
        setVarbit = { player, id, value -> player.vars.setVarbitIfKnown(id, value) },
        varbit = { player, id -> player.vars.getVarbitIfKnown(id) },
        commit = { a, b, swap, undo ->
            // Supplies a raid member brought in, traded to another, go with their allowance, in the swap itself so the
            // trade's saves have it, and back if it is undone (Codex review on #636).
            val start = archiveRaids.supplies.beforeTrade(a, b)
            commitTrade(a, b, { swap(); archiveRaids.supplies.traded(a, b, start) }) {
                archiveRaids.supplies.untraded(a, b, start)
                undo()
            }
        },
        refuses = { archiveRaids.isDown(it) },
    )

    /** Report abuse; see [Reports]. */
    val reports = Reports(
        reportsFile,
        { player ->
            interfaces.closeModals(player)
            // Inferred: clamped, as the screen is the chatbox's own size.
            interfaces.openChatModal(player, Reports.INTERFACE, 0)
        },
        interfaces::runClientScript,
        interfaces::closeChatModal,
        { player, line -> player.message(textFor(player)[line]) },
        reportsClock,
    )

    /** Clans; see [Clans]. */
    val clans = Clans(
        ClanStore(clansDir?.resolve(ClanStore.FILE_NAME)),
        ClanFoundingRule(clansDir?.resolve(ClanFoundingRule.FILE_NAME)),
        { player, message -> player.session.queue(message) },
        { player, id, value -> player.vars.setVarbitIfKnown(id, value) },
        interfaces::openClansTab,
        interfaces::setEvents,
        interfaces::runClientScript,
        ::textFor,
        ignoreLists,
        { player -> players.getOrNull(player.index) === player },
        { privateMessages.nextCounter() },
        openModal = { player, id -> interfaces.openModal(player, FrameSlot.MAINMODAL, id) },
        closeModals = interfaces::closeModals,
        confirm = { player, title, yes ->
            scripts.start(player) {
                dialogues.start(this) { if (choice(ClanLines.CONFIRM_YES, ClanLines.CONFIRM_NO, title = title) == 1) yes() }
            }
        },
        playerByKey = { key -> findPlayer(key) },
        pickRank = { player, list, picked ->
            interfaces.openInside(player, list.parent, list.component, Clans.POPUPOVERLAY)
            interfaces.runClientScript(
                player, Clans.SCRIPT_RANK_POPUP,
                listOf(list.title, list.current, list.min, list.max, if (list.nobody) 1 else 0, Clans.component(list.parent, list.component)),
            )
            scripts.start(player) {
                // clan_rankpopup sends the rank clicked plus one (0 for Guest); closing it sends the current one's. The
                // current rank is taken as no change: else closing a list someone else's change made stale would undo it.
                val answer = waitForCount()
                if (list.parent in player.modals.values) interfaces.closeInside(player, list.parent, list.component)
                if (answer >= 0 && answer - 1 != list.current) picked(answer - 1)
            }
        },
        pickOption = { player, title, options, picked ->
            scripts.start(player) {
                dialogues.start(this) { picked(choice(*options.toTypedArray(), title = title) - 1) }
            }
        },
        askAmount = { player, prompt, typed -> scripts.start(player) { typed(countDialog(prompt)) } },
        recolour = osrsps.game.content.ClanHub::recolour,
        hallAccessChanged = { clanId -> clanHall.recheck(clanId) },
        weapon = { player -> player.equipment[WearPos.WEAPON]?.id ?: -1 },
        acceptsAid = { player -> player.vars.getVarbitIfKnown(SettingsSide.VARBIT_ACCEPT_AID) == 1 },
        inCombat = { player -> inCombat(player) },
        ask = { player, title, answer ->
            scripts.start(player) {
                dialogues.start(this) { answer(choice(ClanLines.CONFIRM_YES, ClanLines.CONFIRM_NO, title = title) == 1) }
            }
        },
        pickMotif = { player, current, picked ->
            // clan_outfit draws from clan_editing_0, so it goes first, sent now rather than with the tick's varps.
            if (Clans.VARP_EDITING_MOTIF < player.vars.types.varpCount) {
                player.vars[Clans.VARP_EDITING_MOTIF] = current
                interfaces.sendVarpNow(player, Clans.VARP_EDITING_MOTIF)
            }
            interfaces.openInside(player, Clans.INFO, Clans.INFO_POPUP, Clans.OUTFIT)
            interfaces.runClientScript(player, Clans.SCRIPT_OUTFIT, listOf(Clans.component(Clans.INFO, Clans.INFO_POPUP)))
            scripts.start(player) {
                // Save sends clan_editing_0 as it stands (script4432); Cancel sends 0 (script4208).
                val answer = waitForCount()
                if (Clans.INFO in player.modals.values) interfaces.closeInside(player, Clans.INFO, Clans.INFO_POPUP)
                if (answer != 0 && answer != current) picked(answer)
            }
        },
        now = clansClock,
    )

    /** Private messages; see [PrivateMessages]. */
    val friendChats = FriendChats(
        { onlinePlayers }, { tick }, ::channelOwner, ignoreLists, ::textFor, { privateMessages.nextCounter() },
    )

    val privateMessages = PrivateMessages(
        friendLists, ignoreLists, { onlinePlayers }, { player, line -> player.message(textFor(player)[line]) }, ::sendChatFilters,
        PrivateMessages.counterStart(java.time.Instant.now()),
    )

    /** Bird nests that fall from trees. */
    val birdNests = BirdNests(this, collision)

    /** The ducks' quacks, the ducklings following them, and the land ducks running off; see [Ducks]. */
    val ducks = Ducks(npcs, npcScripts, collision, random, { tick }, { dialogueText }, { onlinePlayers }) { npc, id ->
        zones.soundArea(npc.x, npc.z, npc.level, id)
    }

    val woodcutting = Woodcutting(this, WoodcuttingData.load(), birdNests)

    /**
     * Called after a player moves in the movement phase, with the tiles they stood on this tick ([Player.stepTrail]:
     * the start, then each tile stepped onto), for what a tile does when walked onto (the Agility Arena's floor traps).
     * Not when a teleport after the walk moved them off its last tile.
     */
    val stepHooks = ArrayList<(Player, List<Tile>) -> Unit>()

    /** Tiles a running player stops on after one step; see [Movement.stopChecks]. */
    val stepStops: MutableList<(Player) -> Boolean> get() = movement.stopChecks

    /** Called for each player as they log in, after the quests are marked done: content that sets vars at login (Tai Bwo Wannai's villagers). */
    val loginHooks = ArrayList<(Player) -> Unit>()

    /** Called at the start of each tick with its number, for content that counts down on its own clock (Tai Bwo Wannai's trading sticks). */
    val tickHooks = ArrayList<(Long) -> Unit>()

    /** The Brimhaven Agility Arena's arrowed dispenser and fees (Karamja step K3.4). */
    val agilityArena = AgilityArena(this)
    val farming = osrsps.game.skill.farming.Farming(this, farmingClock, farmingDiseases)

    /** The River Lum's canoe stations; see [Canoes]. */
    val canoes = Canoes(this, woodcutting.data)

    /** The fairy rings; see [osrsps.game.content.FairyRings]. */
    val fairyRings = osrsps.game.content.FairyRings(this, fairyRingCodes)

    /** The spirit trees; see [osrsps.game.content.SpiritTrees]. */
    val spiritTrees = osrsps.game.content.SpiritTrees(this)

    /** The balloon transport system; see [osrsps.game.content.Balloons]. */
    val balloons = osrsps.game.content.Balloons(this)

    /** The balloon log storage; see [osrsps.game.content.LogStorage]. */
    val logStorage = osrsps.game.content.LogStorage(this)

    /** Runecraft's ruins, talismans, tiaras and altars; see [osrsps.game.skill.Runecraft]. */
    val runecraft = osrsps.game.skill.Runecraft(this)

    /** Craft-rune at the altars and binding tiaras; see [osrsps.game.skill.RuneCrafting]. */
    val runeCrafting = osrsps.game.skill.RuneCrafting(this)

    /** Combination runes and the binding necklace; see [osrsps.game.skill.CombinationRunes]. */
    val combinationRunes = osrsps.game.skill.CombinationRunes(this)

    /** Essence pouches; see [osrsps.game.skill.EssencePouches]. */
    val essencePouches = osrsps.game.skill.EssencePouches(this)

    /** Arceuus's dense runestone and Blood and Soul Altars; see [osrsps.game.skill.ArceuusRunecraft]. */
    val arceuusRunecraft = osrsps.game.skill.ArceuusRunecraft(this)

    /** The Ourania Altar and its cave's ladders and crack; see [osrsps.game.skill.Ourania]. */
    val ourania = osrsps.game.skill.Ourania(this)

    /** Player-owned houses: the estate agent, the house portals and each house's instance; see [osrsps.game.skill.construction.Houses]. */
    val houses = osrsps.game.skill.construction.Houses(this)

    /** Furniture built in houses; see [osrsps.game.skill.construction.Furniture]. */
    val furniture = osrsps.game.skill.construction.Furniture(this, houses, furnitureData)
    val kitchen = osrsps.game.skill.construction.Kitchen(this, houses)
    val workshop = osrsps.game.skill.construction.Workshop(this, houses)
    /** The combat room's racks and ropes; see [osrsps.game.skill.construction.CombatRoom]. */
    val combatRoom = osrsps.game.skill.construction.CombatRoom(this, houses)
    val gamesRoom = osrsps.game.skill.construction.GamesRoom(this, houses)
    val hangman = osrsps.game.skill.construction.Hangman(this, houses)
    val jester = osrsps.game.skill.construction.Jester(this, houses, collision)
    val treasureHunt = osrsps.game.skill.construction.TreasureHunt(this, houses)
    val elementalBalance = osrsps.game.skill.construction.ElementalBalance(this, houses)
    val prizeChest = osrsps.game.skill.construction.PrizeChest(this, houses)
    val superiorGarden = osrsps.game.skill.construction.SuperiorGarden(this, houses)
    val achievementGallery = osrsps.game.skill.construction.AchievementGallery(this, houses)
    val portalNexus = osrsps.game.skill.construction.PortalNexus(this, houses)
    val houseDungeon = osrsps.game.skill.construction.Dungeon(this, houses)
    val houseOubliette = osrsps.game.skill.construction.Oubliette(this, houses)
    val treasureRoom = osrsps.game.skill.construction.TreasureRoom(this, houses)
    val chapel = osrsps.game.skill.construction.ChapelRoom(this, houses)
    val bedroom = osrsps.game.skill.construction.Bedroom(this)
    val servants = osrsps.game.skill.construction.Servants(this, houses)
    val servantJobs = osrsps.game.skill.construction.ServantJobs(this, houses, servants)
    val servantServing = osrsps.game.skill.construction.ServantServing(this, houses, servants)
    val study = osrsps.game.skill.construction.Study(this, houses)
    val portalChamber = osrsps.game.skill.construction.PortalChamber(this, houses)
    val costumeRoom = osrsps.game.skill.construction.CostumeRoom(this, houses, costumeData)
    /** A house's upper floor and its staircases; see [osrsps.game.skill.construction.Stairs]. */
    val stairs = osrsps.game.skill.construction.Stairs(this, houses, furniture)
    /** The clan hall portal and each clan's hall; see [osrsps.game.content.ClanHall]. */
    val clanHall = osrsps.game.content.ClanHall(this)
    val clanCoffer = osrsps.game.content.ClanCoffer(this)
    val clanParty = osrsps.game.content.ClanParty(this)
    val clanHallFurniture = osrsps.game.content.ClanHallFurniture(this)
    val clanHallPeople = osrsps.game.content.ClanHallPeople(this)

    val firemaking = Firemaking(this, collision)

    val hunter = osrsps.game.skill.hunter.Hunter(this, collision)

    val mining = Mining(this)

    /** Shooting stars: the one star on the world, its landings and mining it; see [ShootingStars]. */
    val shootingStars = ShootingStars(this, running = starCycle)
    val thieving = Thieving(this, collision)
    val manorHazards = ManorHazards(this)
    val swampCavesHazards = SwampCavesHazards(this)
    val caveGoblins = SwampCaveGoblins(this)
    val wallBeasts = WallBeasts(this)
    val pickpocketing = Pickpocketing(this)
    val agility = Agility(this, agilityData)

    /** Slayer tasks: kills, XP and the enchanted gem; see [Slayer]. */
    val slayer = Slayer(this, slayerData)

    /** Treasure Trails: scroll boxes, clue scrolls and their steps; see [osrsps.game.trail.TreasureTrails]. */
    val trails = osrsps.game.trail.TreasureTrails(this, trailData)

    /** Random events: when each player's is due, and the event NPCs out. */
    val randomEvents = osrsps.game.content.randomevents.RandomEvents(this, randomEventClock)

    /** The Slayer masters' Talk-to and Assignment; see [SlayerMasters]. */
    val slayerMasters = SlayerMasters(this)

    /** The Slayer rewards screen (Slayer step 4). */
    val slayerRewards = SlayerRewards(this)

    val fishing = Fishing(this)

    val cooking = Cooking(this)
    val smithing = Smithing(this)

    /** The Make-X loop the artisan skills share. */
    val making = Making(this)
    val fletching = Fletching(this, FletchingData.load())
    val crafting = Crafting(this, CraftingData.load())
    val herblore = Herblore(this, HerbloreData.load())
    val decanting = osrsps.game.skill.Decanting(this)

    /** The standard spellbook's teleports to places and their tablets; see [Teleports]. */
    val teleports = Teleports(this, TeleportData.load(objTypes))

    /** Enchant Crossbow Bolt; see [BoltEnchant]. */
    val boltEnchant = BoltEnchant(this, BoltEnchantData.load(objTypes))

    /** What the spells cast on inventory items share; see [osrsps.game.skill.magic.ItemSpells]. */
    val itemSpells = osrsps.game.skill.magic.ItemSpells(this)

    /** Low and High Level Alchemy; see [osrsps.game.skill.magic.Alchemy]. */
    val alchemy = osrsps.game.skill.magic.Alchemy(this, osrsps.game.skill.magic.Alchemy.load(objTypes))

    /** Lvl-1 to Lvl-7 Enchant; see [osrsps.game.skill.magic.JewelleryEnchant]. */
    val jewelleryEnchant = osrsps.game.skill.magic.JewelleryEnchant(this, osrsps.game.skill.magic.JewelleryEnchantData.load(objTypes))

    /** Superheat Item; see [osrsps.game.skill.magic.Superheat]. */
    val superheat = osrsps.game.skill.magic.Superheat(this, osrsps.game.skill.magic.Superheat.load(objTypes))

    /** Bones to Bananas and Bones to Peaches; see [osrsps.game.skill.magic.BonesToFruit]. */
    val bonesToFruit = osrsps.game.skill.magic.BonesToFruit(this, osrsps.game.skill.magic.BonesToFruit.load(objTypes))

    /** Telekinetic Grab; see [osrsps.game.skill.magic.TelekineticGrab]. */
    val telekineticGrab = osrsps.game.skill.magic.TelekineticGrab(this, osrsps.game.skill.magic.TelekineticGrab.load(objTypes), collision, movement)

    /** The amulet of glory, ring of dueling and the rest of the teleport jewellery; see [osrsps.game.skill.magic.JewelleryTeleports]. */
    val jewelleryTeleports = osrsps.game.skill.magic.JewelleryTeleports(this, osrsps.game.skill.magic.JewelleryTeleportData.load(objTypes))

    /** The phoenix necklace, necklace of faith and ring of life; see [osrsps.game.skill.magic.JewelleryEffects]. */
    val jewelleryEffects = osrsps.game.skill.magic.JewelleryEffects(this)

    /** Boosted and drained stats going back; see [StatRestore]. */
    private val statRestore = StatRestore(prayers::has, potionData.divineHolds)

    private val levelUps = LevelUps(interfaces, scripts, skillUnlocks, words = ::textFor)

    val foods = Foods(foodList, words = ::textFor, hit = { player, damage -> meleeCombat.statusHit(player, damage, Poison.POISON_HITSPLAT) })

    /** Poison and venom on players; see [Poison]. */
    val poison = Poison(
        hit = { player, damage, hitsplat -> meleeCombat.statusHit(player, damage, hitsplat) }, words = ::textFor,
        hitNpc = { npc, damage, hitsplat -> meleeCombat.statusHit(npc, damage, hitsplat) }, npcCombat = { combat.npcCombat[it.type] },
    )

    val potions = Potions(potionData, words = ::textFor, poison = poison)

    /** Monsters' drained stats; see [NpcDrains]. */
    val npcDrains = NpcDrains { combat.npcCombat[it.type] }

    /** The special attack bar and the specials that are in; see [SpecialAttacks]. */
    val specialAttacks = SpecialAttacks(specialAttackCosts, npcDrains, words = ::textFor)

    /** Stuns on players; see [StatusEffects]. */
    val statusEffects = StatusEffects(
        currentTick = { tick },
        stop = { player ->
            player.waypoints.clear()
            player.interaction = null
            npcInteractions.leave(player)
            player.session.queue(SetMapFlagV2.RESET)
        },
        hit = { player, npc, damage -> meleeCombat.hitPlayer(player, npc, damage, tick) },
    )

    /** Chat dialogues for content scripts. */
    val dialogues = Dialogues(interfaces, scripts, chatFont, npcInteractions::shownType, words = { dialogueText })

    /** The lodestone network; see [LodestoneNetwork]. Its map is a modal of our own, [LodestoneMap]. */
    /** The achievement diaries; see [Diaries]. */
    val diaries = Diaries(this, scrollFont)
    internal val zaffBarrel = ZaffBarrel(this, zaffDay)

    val lodestones = LodestoneNetwork(
        customVars,
        homeTeleport,
        interfaces,
        message = { player, line, values -> message(player, line, *values) },
        words = { player, line, values -> textFor(player).get(line, *values) },
    )

    val commands = CommandRegistry(admins::isAdmin).apply {
        registerDevCommands(this@World)
        registerTickCommands(this@World)
        registerVarCommands(customVars)
        registerSkillCommands { phase != null }
        registerXpRateCommands(this@World)
        registerLodestoneCommands(this@World)
        registerTaiBwoCommands()
        registerWildernessCommands(this@World)
        registerConstructionCommands(this@World)
        registerFarmingCommands(this@World)
        registerSlayerCommands(this@World)
        registerDiaryCommands(this@World)
        registerTrailCommands(this@World)
        registerSeedCommands(this@World)
        registerShootingStarCommands(this@World)
        registerScriptCommands(this@World)
        registerZoneCommands(this@World, collision)
        registerInstanceCommands(this@World)
        registerTzHaarCommands(this@World)
        registerCollectionLogCommands(this@World)
        registerPartyCommands(this@World)
        registerRaidCommands(this@World)
        registerEffectCommands(this@World)
        registerItemCommands(this@World)
        registerGrandExchangeCommands(this@World)
        registerGroundObjCommands(this@World)
        registerLocCommands(this@World)
        registerNpcCommands(this@World)
        registerScenarioCommands(this@World)
        registerCombatCommands(this@World)
        registerIpCommands(this@World)
        registerSocialCommands(this@World)
        registerRandomEventCommands(this@World)
        registerLookCommands(this@World)
    }

    /**
     * Drops content adds to a kill beside its table's, as the Wilderness God Wars Dungeon's ecumenical key. Declared
     * before the init that registers content: set later, its empty start would wipe what registration added (Codex
     * review on #1042).
     */
    var extraDrops: (Npc, Player?) -> List<osrsps.game.combat.Drop> = { _, _ -> emptyList() }

    init {
        replayTradeJournal()
        deaths.register(handlers)
        rangedCombat.blowpipe.register(handlers, Player::message)
        poweredStaves.register(handlers, Player::message)
        registerHans(this)
        registerLumbridgeCastle(this)
        registerCombatTutors(this)
        registerBones(this)
        registerRottenPotato(this)
        registerXpLamp(this)
        osrsps.game.content.randomevents.registerRandomEvents(this)
        foods.register(this)
        potions.register(this)
        registerBanking(this)
        interfaces.onClose(BankScreen.MAIN, bankScreen::closed)
        registerShops(this)
        registerLumbridgeTown(this)
        registerDraynorVillage(this)
        registerAxeLogs(this)
        registerDraynorMarket(this)
        registerMartinTheMasterGardener(this)
        registerNed(this)
        registerAggie(this)
        registerDraynorJail(this)
        registerDraynorSewers(this)
        registerDraynorManorGrounds(this)
        registerDraynorManor(this)
        registerDraynorManorPeople(this)
        registerWiseOldMan(this)
        registerWizardsTower(this)
        registerEssenceMine(this)
        registerWizardsTowerPeople(this)
        registerJalarast(this)
        registerRick(this)
        registerFredsFarm(this)
        registerGroatsFarm(this)
        registerWaterAndDummies(this)
        registerMillLaneMill(this)
        registerBarfyBill(this)
        registerFatherUrhney(this)
        osrsps.game.collection.TheCollector.register(this)
        registerAdventurersCamp(this)
        registerCandleSeller(this)
        registerSwampTutors(this)
        registerLumbridgeSwamp(this)
        registerLumbridgeSwampCaves(this)
        registerSwampCaveGoblins(this)
        registerRockslugs(this)
        registerHamHideout(this)
        registerHamStorerooms(this)
        registerFarmsRoads(this)
        registerLumberYard(this)
        registerGertrudesCat(this)
        registerClanHub(this)
        registerClanCup(this)
        registerPollBooths(this)
        registerTolnasRift(this)
        registerSilvarea(this)
        registerPaterdomus(this)
        registerDigsite(this)
        registerDigsiteDigs(this)
        osrsps.game.trail.registerTreasureTrails(this)
        registerExamCentre(this)
        registerDigsiteCamp(this)
        registerSourhogCave(this)
        registerChampionsChallenge(this, championsChallenge)
        registerTearsOfGuthix(this, tearsOfGuthix)
        registerCats(this, cats)
        registerRatPits(this, ratPits)
        registerKillerwattPlane(this, killerwattPlane)
        registerPostQuestLeftovers(this)
        registerMisthalinSweep(this)
        registerMisthalinTownGaps(this)
        ThievingLocks.register(this)
        registerChurch(this)
        registerAlKharid(this)
        registerEdgeville(this)
        registerWildernessDitch(this)
        registerEdgevilleShops(this)
        registerEdgevillePeople(this)
        registerEdgevilleMonastery(this)
        registerBarbarianVillage(this)
        registerCooksGuild(this)
        registerEdgevilleDungeon(this)
        MemberGates.register(this)
        registerLavaMaze(this)
        registerChaosTemple(this)
        registerResourceArea(this)
        registerMageArenaBank(this)
        registerCrazyArchaeologist(this)
        registerChaosFanatic(this)
        registerScorpia(this)
        osrsps.game.content.VolcanicForge.register(this)
        registerChaosElemental(this)
        registerKingBlackDragon(this)
        registerArtio(this)
        registerCalvarion(this)
        registerSpindel(this)
        registerVenenatis(this)
        registerCorporealBeast(this)
        registerRevenantCaves(this)
        registerRevenants(this)
        registerEmblemTrader(this)
        registerSkully(this)
        LootChest.register(this)
        WildernessStatistics.register(this)
        registerMaledictus(this)
        registerDeepWildernessDungeon(this)
        registerWildernessSlayerCave(this)
        registerWildernessGodWars(this)
        registerWildernessAgility(this)
        registerEscapeCaves(this)
        registerCallisto(this)
        registerVetion(this)
        FountainOfRune.register(this)
        registerFeroxEnclave(this)
        registerBountyHunter(this)
        BountyHunterTargets.register(this)
        BountyHunterTrader.register(this)
        LarransKeys.register(this)
        SlayersEnchantment.register(this)
        LootingBag.register(this)
        registerWildernessObelisks(this)
        registerWildernessLevers(this)
        registerStrongholdOfSecurity(this)
        registerSkullSceptre(this)
        registerTwiggy(this)
        ExplorersRing(this).register()
        zaffBarrel.register()
        registerHaystacks(this)
        registerLodestones(this)
        registerKaramjaShips(this)
        registerMusaPoint(this)
        registerKaramjaVolcano(this)
        registerMorUlRek(this)
        registerTzHaarShops(this)
        RunePacks.register(this)
        registerMorUlRekInner(this)
        registerInfernalEels(this)
        registerBarnabyShip(this)
        registerBrimhavenTown(this)
        registerBrimhavenDungeon(this)
        registerBrimhavenAgilityArena(this)
        registerCairnIsle(this)
        registerTaiBwoWannai(this)
        registerShiloVillage(this)
        registerShiloPeople(this)
        registerShiloTravel(this)
        registerShiloGemMine(this)
        registerShipyard(this)
        registerVarrock(this)
        registerDiaries(this)
        registerAntiqueLamps(this)
        registerArchiveLobby(this)
        registerRaidTester(this)
        archiveRaids.register()
        // After the raid, which sets the multi-way check for instances rather than adding to it.
        fightCaves.register()
        inferno.register()
        // After the raid, which sets the combat's shut-out rule afresh; the lairs add theirs to it.
        registerObor(this, giantLairs)
        registerBryophyta(this, giantLairs)
        osrsps.game.content.registerScurrius(this, scurriusLairs)
        osrsps.game.content.registerBrutus(this, brutusPens)
        osrsps.game.content.registerDemonicBrutus(this, brutusPens)
        osrsps.game.content.registerBrutusFight(this)
        osrsps.game.content.registerBrutusScoreboard(this)
        osrsps.game.content.registerCowbellAmulet(this)
        osrsps.game.content.registerBrutusUniques(this)
        osrsps.game.content.registerScurriusFight(this)
        osrsps.game.content.registerRatBoneWeapons(this)
        npcScripts.onDeath(osrsps.game.content.ScurriusLoot.TYPES) { scurriusLoot.died(it) }
        registerEmotes(this)
        registerGiantBones(this)
        registerRoguesDen(this)
        osrsps.game.content.registerDusuri(this)
        registerCrops(this)
        registerMisthalinOptionPack(this)
        registerBarbarianAnvil(this)
        ducks.register()
        homeTeleport.register(handlers)
        interfaces.onClose(ShopScreen.MAIN, shopScreen::closed)
        interfaces.onClose(OmnishopScreen.MAIN, omnishopScreen::closed)
        interfaces.onClose(GrandExchangeScreen.MAIN, grandExchangeScreen::closed)
        interfaces.onClose(Trades.MAIN, trades::mainClosed)
        interfaces.onClose(PriceChecker.MAIN, priceChecker::closed)
        interfaces.onClose(Trades.CONFIRM, trades::decline)
        woodcutting.register()
        farming.register()
        canoes.register()
        fairyRings.register()
        spiritTrees.register()
        balloons.register()
        logStorage.register()
        birdNests.register()
        firemaking.register()
        hunter.register()
        LightSources.register(this)
        mining.register()
        shootingStars.register()
        thieving.register()
        pickpocketing.register()
        agility.register()
        slayer.register()
        slayerMasters.register()
        slayerRewards.register()
        fishing.register()
        cooking.register()
        smithing.register()
        fletching.register()
        crafting.register()
        herblore.register()
        decanting.register()
        teleports.register()
        boltEnchant.register()
        alchemy.register()
        superheat.register()
        bonesToFruit.register()
        jewelleryEnchant.register()
        jewelleryTeleports.register()
        jewelleryEffects.register()
        runecraft.register()
        runeCrafting.register()
        combinationRunes.register()
        essencePouches.register()
        arceuusRunecraft.register()
        ourania.register()
        houses.register()
        furniture.register()
        kitchen.register()
        workshop.register()
        combatRoom.register()
        gamesRoom.register()
        hangman.register()
        jester.register()
        treasureHunt.register()
        elementalBalance.register()
        prizeChest.register()
        superiorGarden.register()
        achievementGallery.register()
        portalNexus.register()
        houseDungeon.register()
        houseOubliette.register()
        treasureRoom.register()
        chapel.register()
        bedroom.register()
        servants.register()
        servantJobs.register()
        servantServing.register()
        study.register()
        portalChamber.register()
        costumeRoom.register()
        stairs.register()
        clanHall.register()
        clanCoffer.register()
        clanParty.register()
        clanHallFurniture.register()
        clanHallPeople.register()
        osrsps.game.skill.construction.EstateAgent.register(this, houses)
        loadDialogue()
    }

    /** Reads the Grand Exchange price file again, for a hand edit; says what it read. */
    fun loadItemPrices(): String {
        val file = itemPricesFile ?: return "No price file"
        if (!file.exists()) return "No ${file.fileName} yet: ::itemprices refresh downloads one"
        itemPrices = ItemPrices.parse(file.readText())
        return "Read ${itemPrices.size} Grand Exchange prices (${itemPrices.snapshot ?: "no snapshot date"})"
    }

    /**
     * Downloads a new Grand Exchange snapshot from the Wiki on a thread of its own, so the tick doesn't wait on the
     * network, and writes it to the file; `::itemprices` then reads it. The outcome goes to the server log.
     */
    fun refreshItemPrices(): String {
        val file = itemPricesFile ?: return "No price file"
        Thread({
            try {
                val prices = ItemPrices.refresh(file)
                logger.info { "Downloaded ${prices.size} Grand Exchange prices (${prices.snapshot}) into $file" }
            } catch (e: Exception) {
                logger.warn(e) { "Could not download the Grand Exchange prices" }
            }
        }, "item-prices").apply { isDaemon = true }.start()
        return "Downloading the Wiki's Grand Exchange prices; run ::itemprices in a few seconds to read them"
    }

    /**
     * Reads the dialogue file again, so new words show from the next line said. Returns what was read and what was
     * wrong with it, which is logged too.
     */
    fun loadDialogue(): List<String> {
        val file = dialogueFile ?: return listOf("No dialogue file: every line shows its key").onEach { logger.info { it } }
        val loaded = DialogueFile.load(file, DialogueLines.ALL)
        dialogueText = loaded.text
        logger.info { loaded.summary }
        loaded.problems.forEach { logger.warn { "${file.fileName}: $it" } }
        return listOf(loaded.summary) + loaded.problems
    }

    /** The phase of the tick being run, or null between ticks and on paused cycles. */
    var phase: TickPhase? = null
        private set

    /** Who to tell when the last tick of a ::step has run. */
    private var stepper: Player? = null

    private val pendingLogins = ConcurrentLinkedQueue<PendingLogin>()
    private val players = arrayOfNulls<Player>(MAX_PLAYERS)

    /**
     * Slots emptied in the last [SLOT_HOLD_CYCLES] cycles, by the cycle they were emptied on. A login takes one only when
     * no other slot is free, so a click on a player who just left, even one that arrives late, can't land on someone new
     * in their slot. How long live holds a slot isn't known.
     */
    private val freedSlots = HashMap<Int, Long>()
    private val executor = Executors.newSingleThreadScheduledExecutor { Thread(it, "game") }

    /**
     * Checks login passwords, off the game thread as a hash takes tens of milliseconds. One thread, so two first logins
     * as one name can't both claim it.
     */
    private val authExecutor = Executors.newSingleThreadExecutor { Thread(it, "login-auth").apply { isDaemon = true } }

    /** Logins queued for or in a password check, held to [MAX_AUTH_WAITING] so a flood can't queue hashes without end. */
    private val authWaiting = AtomicInteger()
    var tick: Long = 0
        private set

    /** Cycles run, paused ones included, for saving every few minutes of real time. */
    private var cycles: Long = 0

    /** Whether [start] has run and [stop] hasn't begun; read off the game thread by [isUp]. */
    @Volatile
    private var running = false

    /**
     * This run of the world, as the second it was made: a saved tick ([tick] starts again from 0 on a restart) goes with
     * it to say which run it counts in, as a coop's wait does ([osrsps.game.content.MisthalinSweep.COOP_RUN]).
     */
    val run: Int = (System.currentTimeMillis() / 1000).toInt()

    /** When the last cycle ended, or when the world started, in epoch millis; read off the game thread by [isUp]. */
    @Volatile
    private var lastCycleMillis = 0L

    /**
     * How many players are in the world, dropped connections waiting for a reconnect included, as the last cycle left
     * it; for /status.json, off the game thread.
     */
    @Volatile
    var playerCount = 0
        private set

    /** A login or, with [reconnectSeed], a reconnect: the ISAAC seed the client says its last connection used. */
    private class PendingLogin(
        val responseHandler: GameLoginResponseHandler<Player>,
        val block: LoginBlock<*>,
        val reconnectSeed: IntArray? = null,
    )

    override fun onLogin(responseHandler: GameLoginResponseHandler<Player>, block: LoginBlock<AuthenticationType>) {
        // A copy for the check below, so the login block's own copy can be wiped now.
        val password = (block.authentication as? AuthenticationType.PasswordAuthentication)?.password?.asCharArray()
        block.authentication.clear()
        val address = responseHandler.address
        if (isEmailAddress(block.username)) {
            password?.fill('\u0000')
            refuseEmailAddress(responseHandler, "login")
            return
        }
        if (!Accounts.validName(block.username)) {
            password?.fill('\u0000')
            refuseBadName(responseHandler, "login")
            return
        }
        if (ipBans.isBanned(address)) {
            logger.info { "Rejecting ${block.username} from $address: that address is banned" }
            responseHandler.writeFailedResponse(LoginResponse.IPBlocked)
            password?.fill('\u0000')
            return
        }
        // RSProt's per-address limit; without it one host could queue logins without bound.
        if (!responseHandler.validateNewConnection()) {
            logger.info { "Rejecting ${block.username} from $address: too many connections from one address" }
            responseHandler.writeFailedResponse(LoginResponse.IPLimit)
            password?.fill('\u0000')
            return
        }
        if (!block.crc.validate(js5Crcs)) {
            logger.info { "Rejecting ${block.username}: client cache CRCs do not match ours" }
            responseHandler.writeFailedResponse(LoginResponse.OutOfDateReload)
            password?.fill('\u0000')
            return
        }
        if (password == null) {
            // A Jagex launcher token: only Jagex can check one, and our accounts have passwords.
            logger.info { "Rejecting ${block.username}: logged in with a token, not a password" }
            responseHandler.writeFailedResponse(LoginResponse.InvalidUsernameOrPassword)
            return
        }
        // The relay puts every internet player behind one address, so the address limit above can't stop a flood.
        if (authWaiting.incrementAndGet() > MAX_AUTH_WAITING) {
            authWaiting.decrementAndGet()
            logger.info { "Rejecting ${block.username}: $MAX_AUTH_WAITING logins are already waiting on a password check" }
            responseHandler.writeFailedResponse(LoginResponse.TooManyAttempts)
            password.fill('\u0000')
            return
        }
        authExecutor.execute {
            try {
                checkPassword(responseHandler, block, password)
            } finally {
                authWaiting.decrementAndGet()
            }
        }
    }

    /**
     * Whether a login's name has an "@", as an email address does: likely the friend's real game login, typed where
     * the launcher asks for a made-up name. Refused before the name is logged, hashed or saved anywhere.
     */
    private fun isEmailAddress(username: String): Boolean = '@' in username

    /** Not logged, as the name could hold anything, line breaks included. */
    private fun refuseBadName(responseHandler: GameLoginResponseHandler<Player>, what: String) {
        logger.info { "Rejecting a $what from ${responseHandler.address}: its name breaks the name rules (not logged)" }
        responseHandler.writeFailedResponse(LoginResponse.InvalidUsernameOrPassword)
    }

    private fun refuseEmailAddress(responseHandler: GameLoginResponseHandler<Player>, what: String) {
        logger.info { "Rejecting a $what from ${responseHandler.address}: its name is an email address (not logged)" }
        responseHandler.writeFailedResponse(LoginResponse.InvalidUsernameOrPassword)
    }

    /** On the login-auth thread: queues the login if [password] is right for its name, or claims the name for it. */
    private fun checkPassword(responseHandler: GameLoginResponseHandler<Player>, block: LoginBlock<AuthenticationType>, password: CharArray) {
        val key = SaveStore.saveKey(block.username)
        // Checked before hashing, so guesses at a locked name cost nothing. The client says to wait a few minutes.
        val address = responseHandler.address
        if (key != null && loginGuard.locked(key, address)) {
            password.fill('\u0000')
            logger.info { "Rejecting ${block.username} from $address: locked there after ${LoginGuard.MAX_WRONG} wrong passwords" }
            responseHandler.writeFailedResponse(LoginResponse.TooManyAttempts)
            return
        }
        val check = try {
            accounts.check(block.username, password, mayClaim = key == null || !admins.lists(key))
        } catch (e: Exception) {
            logger.error(e) { "Rejecting ${block.username}: their account can't be read or written" }
            responseHandler.writeFailedResponse(LoginResponse.ConnectFail)
            return
        } finally {
            password.fill('\u0000')
        }
        when (check) {
            Accounts.Check.WRONG_PASSWORD -> {
                loginGuard.wrongPassword(key!!, address)
                logger.info { "Rejecting ${block.username} from ${responseHandler.address}: wrong password" }
                responseHandler.writeFailedResponse(LoginResponse.InvalidUsernameOrPassword)
                return
            }
            Accounts.Check.CLAIMED -> {
                // Strikes against a name whose file was deleted for a reset don't carry over to its new password.
                loginGuard.forget(key!!)
                logger.info { "${block.username} claimed their name" }
            }
            Accounts.Check.NOT_CLAIMABLE -> {
                logger.info { "Rejecting ${block.username}: an admin's name nobody has claimed yet; claim it before listing it in OSRSPS_ADMINS" }
                responseHandler.writeFailedResponse(LoginResponse.InvalidUsernameOrPassword)
                return
            }
            Accounts.Check.MATCHED -> loginGuard.rightPassword(key!!, address)
            Accounts.Check.NO_SUCH_NAME -> {}
        }
        pendingLogins.add(PendingLogin(responseHandler, block))
    }

    override fun onReconnect(responseHandler: GameLoginResponseHandler<Player>, block: LoginBlock<XteaKey>) {
        val address = responseHandler.address
        if (isEmailAddress(block.username)) {
            refuseEmailAddress(responseHandler, "reconnect")
            return
        }
        if (!Accounts.validName(block.username)) {
            refuseBadName(responseHandler, "reconnect")
            return
        }
        if (ipBans.isBanned(address)) {
            logger.info { "Rejecting a reconnect for ${block.username} from $address: that address is banned" }
            responseHandler.writeFailedResponse(LoginResponse.IPBlocked)
            return
        }
        // The same per-address limit as a login, so reconnects can't queue without bound either. The old connection may
        // still count against it until it times out, which the limit of 10 leaves room for.
        if (!responseHandler.validateNewConnection()) {
            logger.info { "Rejecting a reconnect for ${block.username} from $address: too many connections from one address" }
            responseHandler.writeFailedResponse(LoginResponse.IPLimit)
            return
        }
        if (!block.crc.validate(js5Crcs)) {
            logger.info { "Rejecting a reconnect for ${block.username}: client cache CRCs do not match ours" }
            responseHandler.writeFailedResponse(LoginResponse.OutOfDateReload)
            return
        }
        pendingLogins.add(PendingLogin(responseHandler, block, block.authentication.key.copyOf()))
    }

    fun start() {
        lastCycleMillis = System.currentTimeMillis()
        running = true
        executor.execute {
            network.setCommunicationThread(Thread.currentThread(), true)
            // On the game thread: RSProt hands out NPC avatars only there.
            spawnNpcs()
        }
        executor.scheduleAtFixedRate(::safeCycle, cycleMillis, cycleMillis, TimeUnit.MILLISECONDS)
    }

    /** Stops the cycle and saves everyone still in the world. */
    fun stop() {
        running = false
        authExecutor.shutdownNow()
        executor.shutdown()
        if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
            // A cycle stuck waiting (a save on a slow disk) may still give way to an interrupt.
            logger.warn { "The game thread didn't stop in 5 s; interrupting it" }
            executor.shutdownNow()
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                // Saving now would race the game thread for the players and the save files; the last autosave stands.
                logger.error { "The game thread didn't stop in 10 s; not saving on shutdown. ${players.count { it != null }} players and ${unwritten.size} unwritten saves go back to their last save" }
                return
            }
        }
        // Once the executor has stopped this thread is the only one touching the players. Nobody is saved dead: a
        // death the stop cut short finishes now, grave and all (the grave is lost with the restart).
        for (player in players) {
            if (player?.dead != true) continue
            deaths.respawn(player)
            // A Fight Cave death is paid and its run ended before the save, as a leaver's is (remove); TokKul that won't
            // fit goes to the bank, as a ground drop wouldn't outlast the stop. The Inferno's the same.
            fightCaves.leaving(player)
            inferno.leaving(player)
        }
        saveAll()
    }

    private fun safeCycle() {
        try {
            if (clock.advance()) tick() else pausedCycle()
        } catch (e: Throwable) {
            logger.error(e) { "Tick $tick failed" }
        } finally {
            phase = null
        }
        cycles++
        // Guessed interval: the task asks for "every few minutes"; live's own autosave interval isn't known.
        if (cycles % AUTOSAVE_CYCLES == 0L) saveAll()
        playerCount = players.count { it != null }
        lastCycleMillis = System.currentTimeMillis()
    }

    /**
     * Whether the game is running, for /status.json: started, not stopping, and a cycle has ended within
     * [STALL_MILLIS] of [now], so a stuck game thread shows as down even though the HTTP port still answers.
     */
    fun isUp(now: Long = System.currentTimeMillis()): Boolean = running && now - lastCycleMillis < STALL_MILLIS

    /** Whether a login now would be let in as far as the world can tell: it is up, with a slot free. */
    val acceptingLogins: Boolean get() = isUp() && playerCount < MAX_PLAYERS - 1

    private fun tick() {
        tick++
        phase = TickPhase.WORLD
        for (player in players) {
            if (player == null) continue
            prayers.startTick(player)
            // At the tick's start: before an encounter (NPC phase) wearies anyone, so ten ticks of it are ten movement
            // phases, and before both of the movement phase's combat checks, so they see the same value.
            if (player.wearyTicks > 0) player.wearyTicks--
            if (player.rootedTicks > 0) player.rootedTicks--
            pvpCombat.countDown(player)
        }
        endEmptyInstances()
        groundObjs.process()
        agilityArena.process(tick)
        for (hook in tickHooks) hook(tick)
        archiveRaids.settleDepartures()
        houses.settleDepartures()
        phase = TickPhase.INPUT
        readInput(ticking = true)
        phase = TickPhase.NPCS
        npcs.countDownFreezes()
        wallBeasts.keepFighting()
        npcs.countDownTransforms()
        npcInteractions.releaseNpcs()
        // Shots and spells land before NPCs fight, as melee hits from the last tick are already in; a shot NPC strikes from the next.
        rangedCombat.process()
        magicCombat.process()
        // Guessed place: an NPC that finds a player this tick chases them in the fighting just below.
        aggression.process()
        meleeCombat.process()
        for (npc in npcs.all) {
            poison.process(npc)
            npcDrains.process(npc)
        }
        deaths.process()
        npcScripts.process()
        encounters.process()
        archiveRaids.process()
        fightCaves.process()
        houses.process()
        servantJobs.process()
        inferno.process()
        thieving.process()
        slayer.superiors.process()
        randomEvents.processNpcs()
        // Before NPCs move, so a creature a trap lures this tick takes its first step this tick.
        hunter.process()
        npcs.process()
        // After NPCs move, so a creature that steps onto a trap is rolled for the tick it arrives.
        hunter.arrivals()
        fishing.process()
        shootingStars.process(tick)
        shopScreen.restock(tick)
        phase = TickPhase.SCRIPTS
        for (player in players) {
            if (player == null) continue
            player.playedTicks++
            statRestore.process(player)
            poison.process(player)
            specialAttacks.process(player)
            prayers.drain(player)
            levelUps.process(player)
            scripts.process(player)
            // Outside a player's own scripts, so a failure here would otherwise skip the rest of the tick for everyone.
            perPlayer(player, "Grand Exchange") { grandExchange.process(player) }
            perPlayer(player, "Clans") { clans.process(player) }
            perPlayer(player, "farming") { farming.process(player) }
            perPlayer(player, "random events") { randomEvents.process(player) }
            perPlayer(player, "White Tree") { osrsps.game.content.PalaceGarden.process(this, player) }
            perPlayer(player, "loot chest") { LootChest.sync(this, player) }
        }
        trails.process()
        phase = TickPhase.MOVEMENT
        // Guessed place in the tick: before anyone walks, so a door that closes itself blocks this tick's steps.
        locs.process()
        obelisks.process()
        firemaking.process()
        follows.startMovement(players.filterNotNull())
        for (player in players) {
            if (player == null || player.loggedOut) continue
            perPlayer(player, "movement") { movePhase(player) }
            // After the step, so the vines see the tile the player walked onto this tick.
            perPlayer(player, "manor hazards") { manorHazards.process(player) }
            perPlayer(player, "swamp caves") { swampCavesHazards.process(player) }
            perPlayer(player, "wall beasts") { wallBeasts.process(player) }
            perPlayer(player, "diaries") { diaries.moved(player) }
        }
        // After everyone's step and overlay, so a target who walked out is lost this tick, and the name goes to an open overlay.
        BountyHunterTargets.process(this)
        phase = TickPhase.UPDATES
        if (clock.paused && clock.stepsLeft == 0) finishStepping()
        sendUpdates(tickEnd = true)
    }

    /** One player's part of the movement phase. */
    private fun movePhase(player: Player) {
        // Other players' hits whose tick has come; see PvpCombat.land.
        pvpCombat.land(player)
        interfaces.processFrameMove(player, tick)
        sendWeight(player)
        // Before the interactions, so a loc or NPC used this tick can still turn the player after a follow ends;
        // after them for a follow that ended in them.
        sendFace(player)
        // A stunned player neither walks nor uses anything; the stun ended their route and interaction already. The
        // standing still is still a move, so run energy comes back as it does while delayed.
        if (statusEffects.isStunned(player, tick)) {
            player.waypoints.clear()
            move(player)
        } else {
            follows.process(player, move = { move(player) }) { interactions.process(player) { move(player) } }
        }
        sendFace(player)
        // A loc or obj used after the player's step (a ladder on arrival) can teleport them once move() has run.
        if (player.teleported) {
            finishTeleport(player)
            rebuildIfNeeded(player)
        }
        player.infos.updateRootCoord(player.level, player.x, player.z)
        sendMultiIndicator(player)
        sendWilderness(player)
        sendSkull(player)
    }

    /** Shows or hides [player]'s skull head icon ([Skulls]) when it changes. */
    private fun sendSkull(player: Player) {
        val icon = Skulls.icon(player)
        if (icon == player.sentSkullIcon) return
        player.sentSkullIcon = icon
        player.infos.playerInfo.avatar.extendedInfo.setSkullIcon(icon)
    }

    /**
     * Opens or closes the Wilderness overlay and sets varbit inside_wilderness for where [player] now stands, each tick
     * as [sendMultiIndicator] does; both only go out when they change. The varbit is the one RuneLite reads as
     * `Varbits.IN_WILDERNESS`. Inferred: live changes both on the step that crosses the edge.
     */
    private fun sendWilderness(player: Player) {
        val inside = Wilderness.inside(player.x, player.z)
        WildernessLairFee.update(player)
        escapeCaves.tick(this, player)
        interfaces.showWildernessOverlay(player, inside)
        player.vars.setVarbitIfKnown(VARBIT_INSIDE_WILDERNESS, if (inside) 1 else 0)
        // The overlay's K/D text (the Wilderness Statistics board's Toggle K/D) reads these.
        WildernessStatistics.sync(this, player)
        // Ferox Enclave: the overlay's level reads "Level: --" (client script pvp_icons_wildernesslevel).
        player.vars.setVarbitIfKnown(VARBIT_WILDY_HUB_BUFFER, if (inside && player.level == 0 && Wilderness.inFerox(player.x, player.z)) 1 else 0)
        // A house's fighting ring offers Attack too (Construction CON6c).
        val attack = inside || pvpCombat.inArena(player)
        if (player.attackOp != attack) {
            player.attackOp = attack
            player.session.queue(SetPlayerOp(PlayerOps.ATTACK, false, PlayerOps.ATTACK_TEXT.takeIf { attack }))
        }
    }

    /**
     * Shows or hides the client's multi-way icon for where [player] now stands. Every tick, so a step, a teleport or an
     * admin's `::multi` all show at once; the varbit is only sent when it changes. Inferred: live sets it as the player
     * enters or leaves the area.
     */
    private fun sendMultiIndicator(player: Player) {
        val multi = if (multiCombat.at(player.level, player.x, player.z)) 1 else 0
        player.vars.setVarbitIfKnown(MultiCombat.VARBIT_INDICATOR, multi)
        player.vars.setVarbitIfKnown(SinglesPlus.VARBIT_INDICATOR, if (multi == 0 && SinglesPlus.at(player.level, player.x, player.z)) 1 else 0)
    }

    /**
     * Runs [part] of a tick for one [player], so a failure costs only them: once the shared protocol state has moved on,
     * whatever failed for one player would otherwise stop the rest of the tick for everyone after them, every tick (the
     * exploit review found two ways to cause that). The player is kicked, as their state can't be trusted.
     */
    private inline fun perPlayer(player: Player, part: String, action: () -> Unit) {
        try {
            action()
        } catch (e: Exception) {
            logger.error(e) { "The $part of tick $tick failed for ${player.username}; kicking them" }
            kick(player)
        }
    }

    /** Drops [player]'s connection and removes them at the start of the next cycle, as a logout does. */
    private fun kick(player: Player) {
        player.loggedOut = true
        // The save that follows would keep a place the map can't hold, and a save like that refuses to load.
        if (player.level !in 0 until LEVELS || player.x !in 0 until MAP_SIZE || player.z !in 0 until MAP_SIZE) {
            logger.warn { "${player.username} was at ${player.x}, ${player.z}, ${player.level}; saving them at the spawn" }
            player.x = SPAWN_X
            player.z = SPAWN_Z
            player.level = SPAWN_LEVEL
        }
        try {
            player.session.requestClose()
        } catch (e: Exception) {
            logger.error(e) { "Couldn't close ${player.username}'s connection" }
        }
    }

    /**
     * A cycle while paused: no game time passes, but logins, commands and the connection carry on. Clicks and buttons
     * are held for the next tick.
     */
    private fun pausedCycle() {
        readInput(ticking = false)
        // Inferred, not measured: the client shows "Connection lost" after about 15 s with nothing from the server, so a
        // frozen world still sends its unchanged player info every cycle. This also flushes command replies.
        sendUpdates(tickEnd = false)
    }

    private fun readInput(ticking: Boolean) {
        // Leavers go first, so their save is written before a login on the same name reads it.
        for (player in players) {
            if (player != null && (player.loggedOut || (player.connectionLost && lingerOver(player)))) {
                try {
                    remove(player)
                } catch (e: Exception) {
                    logger.error(e) { "Removing ${player.username} failed" }
                }
            }
        }
        acceptLogins()
        for (player in players) {
            if (player == null) continue
            if (ticking) runHeldActions(player)
            player.session.processIncomingPackets(player)
        }
        freedSlots.values.removeIf { cycles - it >= SLOT_HOLD_CYCLES }
    }

    /** Sends every player this cycle's updates. [tickEnd] says whether the cycle was a game tick. */
    private fun sendUpdates(tickEnd: Boolean) {
        // Here rather than in the movement loop so a ::varp or ::setlevel typed while paused shows without waiting for a
        // step.
        for (player in players) {
            if (player == null) continue
            perPlayer(player, "updates") {
                if (player.equipment.hasChanges) {
                    val weapon = combat.weapon(player)
                    if ((weapon?.id ?: -1) != player.weaponId) {
                        player.weaponId = weapon?.id ?: -1
                        player.weaponSince = tick
                    }
                    specialAttacks.weaponChanged(player, weapon)
                    runecraft.wornChanged(player)
                }
                equipmentTab.updateVars(player)
                bankScreen.updateVars(player)
                depositBox.updateVars(player)
                if (tickEnd) trades.tickDelay(player)
                sendVars(player)
                sendStats(player)
                sendEffects(player)
                inventoryTab.flush(player)
                equipmentTab.flush(player)
                bankScreen.flush(player)
                shopScreen.flush(player)
                omnishopScreen.flush(player)
                grandExchangeScreen.flush(player)
                priceChecker.flush(player)
                archiveChestWindow.flush(player)
                LootingBag.flush(this, player)
                trades.flush(player)
            }
        }
        for (player in players) if (player != null) trades.flushed(player)
        for (npc in npcs.all) sendNpcEffects(npc)
        network.infoProtocols.update()
        try {
            for (player in players) {
                if (player != null) perPlayer(player, "info") { sendInfo(player, tickEnd) }
            }
        } finally {
            // Even after a failure, so a graphic is never sent twice and the shared buffers are always freed.
            zones.endCycle()
        }
    }

    /** Pauses the clock once the current tick, if any, has finished. Returns the number of queued steps it dropped. */
    fun pause(): Int {
        stepper = null
        return clock.pause()
    }

    fun resume() {
        stepper = null
        clock.resume()
    }

    /** Runs [ticks] more ticks while paused and tells [player] when they're done. */
    fun step(player: Player, ticks: Int) {
        clock.step(ticks)
        stepper = player
    }

    private fun finishStepping() {
        val player = stepper ?: return
        stepper = null
        if (players[player.index] === player) player.message("Paused after tick $tick")
    }

    /**
     * Runs a game action from a client packet now during a tick's input phase. On a paused cycle the action is held
     * and runs at the start of the next tick's input, before that tick's packets, as if the packet had arrived then.
     */
    private fun act(player: Player, action: () -> Unit) {
        if (phase == TickPhase.INPUT) {
            guarded(player, action)
            return
        }
        if (player.heldActions.size >= MAX_HELD_ACTIONS) {
            logger.info { "Dropping a held action for ${player.username}: $MAX_HELD_ACTIONS already waiting" }
            return
        }
        player.heldActions.addLast(action)
    }

    /**
     * Whether [player]'s click on the map, an NPC, a loc, an obj on the ground or a player is dropped: while delayed
     * (inferred: a delayed player can't walk away, as on an agility obstacle) or stunned ([StatusEffects]). A stunned
     * player's map flag is put back down, as the click goes nowhere (guessed).
     */
    private fun held(player: Player): Boolean {
        if (player.scripts.delayed) return true
        if (!statusEffects.isStunned(player, tick)) return false
        player.session.queue(SetMapFlagV2.RESET)
        return true
    }

    /**
     * Input that goes through while the player is dead: side panel lists the client has already changed for itself,
     * which dropping would leave out of step with the server.
     */
    private class WhileDead(val action: () -> Unit) : () -> Unit {
        override fun invoke() = action()
    }

    /** [act] for input that still counts while dead; see [WhileDead]. */
    private fun actWhileDead(player: Player, action: () -> Unit) = act(player, WhileDead(action))

    /** A dead player's clicks, buttons and chat do nothing until they respawn; see [Deaths]. */
    private fun guarded(player: Player, action: () -> Unit) {
        if (player.dead && action !is WhileDead) {
            logger.debug { "Dropping input from ${player.username}: dead" }
            return
        }
        action()
    }

    internal fun runHeldActions(player: Player) {
        while (true) {
            val action = player.heldActions.removeFirstOrNull() ?: return
            // One bad click shouldn't cost everyone the tick.
            try {
                guarded(player, action)
            } catch (e: Exception) {
                logger.error(e) { "A held action for ${player.username} failed" }
            }
        }
    }

    /**
     * Whether a player whose connection dropped has waited long enough for a reconnect. The wait is counted in ticks,
     * so a paused world keeps them until it runs again.
     */
    private fun lingerOver(player: Player): Boolean {
        if (player.connectionLostTick < 0) {
            player.connectionLostTick = tick
            logger.info { "${player.username} lost their connection; keeping them for $LINGER_TICKS ticks for a reconnect" }
            // Guessed: their trade ends now, everything given back, rather than holding the partner on the screen for
            // a minute, and their standing request goes with it. Not checked against a live disconnect mid-trade.
            trades.leave(player)
        }
        // Not while a player is fighting them: pulling the cable mustn't take them out of a PvP fight, or a PvP death
        // (exploit review R35A-4). Guessed: live keeps a disconnected player in combat in the world until it is over.
        // A monster's fight doesn't hold them, as before: a boss fight whose starter's client went is called off.
        return tick - player.connectionLostTick >= LINGER_TICKS && !inPvpCombat(player)
    }

    private fun acceptLogins() {
        while (true) {
            val login = pendingLogins.poll() ?: return
            val seed = login.reconnectSeed
            if (seed != null) reconnect(login, seed) else login(login)
        }
    }

    private fun login(login: PendingLogin) {
        val username = login.block.username
        if (refusedForBan(login)) return
        val key = SaveStore.saveKey(username)
        if (key == null) {
            logger.info { "Rejecting '$username': not a name a save can be kept under" }
            login.responseHandler.writeFailedResponse(LoginResponse.InvalidUsernameOrPassword)
            return
        }
        // Live refuses a login while the account is still in the world, a dropped connection waiting for a
        // reconnect included, with "Your account is already logged in". Two players on one save would also overwrite
        // each other's progress.
        if (findPlayer(key) != null) {
            logger.info { "Rejecting $username: already in the world" }
            login.responseHandler.writeFailedResponse(LoginResponse.Duplicate)
            return
        }
        val index = (1 until MAX_PLAYERS).firstOrNull { players[it] == null && it !in freedSlots }
            ?: (1 until MAX_PLAYERS).firstOrNull { players[it] == null }
        if (index == null) {
            login.responseHandler.writeFailedResponse(LoginResponse.ServerFull)
            return
        }
        val player = try {
            loadPlayer(index, username)
        } catch (e: Exception) {
            // Refused rather than started afresh, which would overwrite the save on logout.
            logger.error(e) { "Rejecting $username: their save can't be read" }
            login.responseHandler.writeFailedResponse(LoginResponse.InvalidSave)
            return
        }
        val ok = LoginResponse.Ok(AuthenticatorResponse.NoAuthenticator, 2, false, index, true, index.toLong(), index.toLong(), index.toLong())
        player.loginSeed = login.block.seed.copyOf()
        player.session = login.responseHandler.writeSuccessfulResponse(ok, login.block)
        watchConnection(player)
        player.frame = GameFrame.forLogin(login.block.resizable, player.stoneArrangement)
        players[index] = player
        enterWorld(player)
        logger.info { "${player.username} logged in from ${player.address} as player $index at ${player.x}, ${player.z}, ${player.level}" }
    }

    /**
     * Builds the player logging in as [username] from their save, or a new player in Lumbridge if they have none.
     * Throws if the save can't be read.
     */
    internal fun loadPlayer(index: Int, username: String): Player {
        val player = Player(index, username, SPAWN_X, SPAWN_Z, SPAWN_LEVEL, varTypes, xpRate)
        // A save that couldn't be written is newer than the file, which would hand back what the player had before.
        val text = unwritten[player.saveKey] ?: saves.read(player.saveKey) ?: return player.also {
            it.newAccount = true
            specialAttacks.refill(it)
        }
        PlayerSave.fromJson(text).applyTo(player, inTick = phase != null)
        // A canoe lasts until logout: a save without one (a restart's or an autosave before a crash) still has it
        // (Codex review on #659).
        canoes.forget(player)
        // A logout ends a Tele Block, but the save holds its varbit's backing varp: cleared, or RuneLite would show a timer
        // for a block the server no longer has (Codex review on #720).
        player.vars.setVarbitIfKnown(Teleblock.VARBIT, 0)
        // A pitfall shows by the player's own varbits; none stands after a logout.
        hunter.pitfalls.forget(player)
        // Nor a trail's footprints, which are the player's varbits too.
        hunter.tracking.forget(player)
        // A save from inside an instance, from before saves moved players to its exit, lands where no map is now.
        if (instances.inDynamicArea(player.x, player.z) && instances.at(player.x, player.z) == null) {
            player.x = SPAWN_X
            player.z = SPAWN_Z
            player.level = SPAWN_LEVEL
            player.buildAreaZoneX = SPAWN_X shr 3
            player.buildAreaZoneZ = SPAWN_Z shr 3
        }
        // Logging out inside the Wilderness Resource Area puts the player outside its gate, to pay again (the Wiki).
        ResourceArea.loginPlace(player.x, player.z, player.level)?.let { tile ->
            player.x = tile.x
            player.z = tile.z
            player.buildAreaZoneX = tile.x shr 3
            player.buildAreaZoneZ = tile.z shr 3
        }
        // An autosave can catch a player lying dead (0 hitpoints, their items still on them); a crash before their
        // respawn would strand them at 0, so they come back whole. The death itself is lost, which the autosave is for.
        if (player.hitpoints <= 0) player.hitpoints = player.skills.baseLevel(Skill.HITPOINTS)
        return player
    }

    /**
     * Saves that couldn't be written, by save key: kept to write again at each autosave, and loaded in place of the
     * file meanwhile. Without them a player whose last save failed would come back with what the file had, items they
     * had since dropped for someone else included.
     */
    private val unwritten = HashMap<String, String>()

    /** [player]'s state as a save has it, the items in the guide prices screen counted as in the inventory. */
    fun snapshot(player: Player): PlayerSave {
        var inventory = player.inventory.contents().toMap()
        var checked = player.priceChecker.contents().toMap()
        // In a raid run, or out of one and not yet settled: without its supplies, the checker's too before any overflow to
        // the bank (R26A-1). Not by where they stand, as one sent out mid-tick is settled only at the next tick's start.
        archiveRaids.supplies.saved(player, inventory, checked).let { (i, c) -> inventory = i; checked = c }
        val (saved, bank) = priceChecker.saved(player, inventory, checked)
        return saveOf(player, saved, bank)
    }

    /**
     * [player]'s save with [inventory] and [bank]. Nobody is saved in an instance, which won't be there when they log in:
     * they are saved at its exit (the spawn if it has gone).
     */
    private fun saveOf(
        player: Player,
        inventory: Map<Int, InvObj> = player.inventory.contents().toMap(),
        bank: Map<Int, InvObj> = player.bank.contents().toMap(),
    ): PlayerSave {
        // Without what a raid run would take back, a trade's offer back in first (R26A-1): in a run, saved at its exit,
        // or out of one before the next tick settles them.
        val held = { inventory: Map<Int, InvObj> -> archiveRaids.supplies.saved(player, inventory).first }
        // Logging out in the Brimhaven Agility Arena puts the player back in its entrance hut.
        BrimhavenAgilityArena.savedAt(player)?.let { return PlayerSave.of(player, inventory, bank, x = it.x, z = it.z, level = it.level, held = held) }
        if (!instances.inDynamicArea(player.x, player.z)) return PlayerSave.of(player, inventory, bank, held = held)
        val instance = instances.at(player.x, player.z)
        // A house keeps its kitchen's own supplies: saved inside, at the portal outside, they stay behind (Codex on #906).
        val inHouse = houses.houseAt(player.x, player.z) != null
        val leaving = if (!inHouse) inventory else inventory.filterValues { it.id !in osrsps.game.skill.construction.HouseOnly.OBJS }
        // Its combat room's practice kit stays too when worn (step CON6a).
        val worn = player.equipment.contents().toMap().let { if (!inHouse) it else it.filterValues { obj -> obj.id !in osrsps.game.skill.construction.HouseOnly.OBJS } }
        // A random event's place sends them back by the way back's own rule (R51 C-4).
        val (x, z, level) = randomEvents.areas.awayOf(player)?.let { randomEvents.areas.backOf(it) }
            ?: Triple(instance?.exitX ?: SPAWN_X, instance?.exitZ ?: SPAWN_Z, instance?.exitLevel ?: SPAWN_LEVEL)
        return PlayerSave.of(
            // A random event's place keeps its own items: a player saved there leaves without them.
            player, randomEvents.areas.withoutPlaceItems(player, leaving), bank, equipment = worn,
            x = x, z = z, level = level,
            held = held,
        )
    }

    /** Writes [player]'s save. Returns false, after logging why, if it couldn't be written; see [unwritten]. */
    internal fun save(player: Player): Boolean {
        val text = try {
            snapshot(player).toJson(player.username)
        } catch (e: Exception) {
            logger.error(e) { "Couldn't save ${player.username}" }
            return false
        }
        return write(player.saveKey, text)
    }

    private fun write(key: String, text: String): Boolean = try {
        saves.write(key, text)
        unwritten.remove(key)
        true
    } catch (e: Exception) {
        unwritten[key] = text
        logger.error(e) { "Couldn't write the save for $key; keeping it in memory to write again" }
        journalLater(key, text)
        false
    }

    /**
     * A save that couldn't be written for a player an unfinished trade journal names goes into the journal in place of
     * the trade's, so a crash replays where they are now: replaying the trade's save would bring back items they have
     * handed on since, to someone whose save did land (exploit review round 5, SOC-1). The newer save still records the
     * trade, so the replay and [journalResolved] treat it as the trade's.
     */
    private fun journalLater(key: String, text: String) {
        try {
            val journal = TradeJournal.fromJson(saves.readJournal() ?: return)
            if (key !in journal.saves) return
            saves.writeJournal(TradeJournal(journal.id, journal.saves + (key to text)).toJson())
        } catch (e: Exception) {
            logger.error(e) { "Couldn't put $key's newer save into the trade journal" }
        }
    }

    /**
     * The id of a trade between [a] and [b], from their saves as they stand before it: a SHA-256 of both save keys and
     * both saves. No clock and no randomness, so a seeded run replays it exactly, and no two trades share one: each
     * save names the player's last trade, so after a trade neither player can stand as they did before it. Ids are
     * only ever compared for equality; see [TradeJournal].
     */
    private fun tradeId(a: Player, b: Player): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        for (player in listOf(a, b)) {
            digest.update(player.saveKey.toByteArray())
            digest.update(0)
            digest.update(PlayerSave.of(player).toJson(player.username).toByteArray())
            digest.update(0)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Completes a trade: [apply] swaps the offers between [a] and [b] in memory, and then both new saves go out through
     * the [TradeJournal] so they land together. Runs on the game thread inside the click that completed it. Fails
     * closed: when an earlier trade's journal is still unresolved, or this one's can't be written, [undo] puts the swap
     * back and this returns false, so no trade is ever saved one file at a time.
     */
    internal fun commitTrade(a: Player, b: Player, apply: () -> Unit, undo: () -> Unit = {}): Boolean {
        if (!journalResolved()) {
            logger.error { "Trade between ${a.username} and ${b.username} refused: an earlier trade's journal is unresolved" }
            return false
        }
        val id = try {
            tradeId(a, b)
        } catch (e: Exception) {
            logger.error(e) { "Couldn't make the saves for a trade between ${a.username} and ${b.username}; refusing it" }
            return false
        }
        val lastA = a.lastTrade
        val lastB = b.lastTrade
        apply()
        a.lastTrade = id
        b.lastTrade = id
        val texts = try {
            val texts = mapOf(a.saveKey to saveOf(a).toJson(a.username), b.saveKey to saveOf(b).toJson(b.username))
            saves.writeJournal(TradeJournal(id, texts).toJson())
            texts
        } catch (e: Exception) {
            logger.error(e) { "Couldn't journal trade $id between ${a.username} and ${b.username}; undoing it" }
            undo()
            a.lastTrade = lastA
            b.lastTrade = lastB
            return false
        }
        var written = true
        for ((key, text) in texts) written = write(key, text) && written
        if (written) {
            try {
                saves.clearJournal()
            } catch (e: Exception) {
                // Left behind, it is resolved before the next trade or skipped at the next start: both saves record it.
                logger.error(e) { "Couldn't clear the journal for trade $id" }
            }
        }
        // A save that failed is kept in memory and the journal stays: the next trade or the next start finishes it.
        logger.info { "Trade $id between ${a.username} and ${b.username} saved" }
        return true
    }

    /**
     * Whether no earlier trade's journal is left unfinished, so a new one can be written over it. A journal stays when
     * one of its saves couldn't be written; this writes such a save again (from memory) and clears the journal once
     * every save it names records that trade. A journal that can't be read or finished stops trades.
     */
    private fun journalResolved(): Boolean {
        try {
            val text = saves.readJournal() ?: return true
            val journal = try {
                TradeJournal.fromJson(text)
            } catch (e: IllegalArgumentException) {
                logger.error(e) { "The trade journal can't be read; no trades until it is looked at" }
                return false
            }
            for (key in journal.saves.keys) {
                unwritten[key]?.let { write(key, it) }
                val last = saves.read(key)?.let(PlayerSave::lastTradeIn)
                if (last != journal.id) return false
            }
            saves.clearJournal()
            return true
        } catch (e: Exception) {
            logger.error(e) { "Couldn't finish the last trade's journal" }
            return false
        }
    }

    /**
     * A journal left by a crash mid-trade: writes its saves, except over a save that already records that trade (one
     * written since, by the trade or an autosave after it; no other trade can come after an unfinished journal, see
     * [journalResolved]). A journal that can't be read or replayed stops the server starting, rather than letting both
     * players in with the trade on one side only. See [TradeJournal].
     */
    private fun replayTradeJournal() {
        val text = try {
            saves.readJournal()
        } catch (e: Exception) {
            throw IllegalStateException("Couldn't read the trade journal; fix or remove it before starting", e)
        } ?: return
        val journal = try {
            TradeJournal.fromJson(text)
        } catch (e: IllegalArgumentException) {
            throw IllegalStateException("The trade journal can't be read; fix or remove it before starting", e)
        }
        for ((key, save) in journal.saves) {
            val current = saves.read(key)
            if (current?.let(PlayerSave::lastTradeIn) == journal.id) continue
            saves.write(key, save)
            logger.warn { "Trade ${journal.id}: wrote $key's save from the journal" }
        }
        saves.clearJournal()
    }

    /** Saves that are still only in memory, for tests. */
    internal val unwrittenSaves: Set<String> get() = unwritten.keys

    private fun saveAll() {
        var count = 0
        for (player in players) {
            if (player != null && save(player)) count++
        }
        // Those who left while the saves couldn't be written.
        for ((key, text) in unwritten.toList()) {
            if (findPlayer(key) == null && write(key, text)) count++
        }
        if (count > 0) logger.info { "Saved $count player${if (count == 1) "" else "s"}" }
        clans.flush()
        brutusRecords.flush()
        brutusDemonicRecords.flush()
        if (unwritten.isNotEmpty()) logger.error { "${unwritten.size} save${if (unwritten.size == 1) " is" else "s are"} still only in memory: ${unwritten.keys.sorted()}" }
    }

    /**
     * Checked again as a login is accepted, on the game thread: an `::ipban` typed while the login waited on its password
     * check would otherwise let it in, as the ban only logs out players already in the world.
     */
    private fun refusedForBan(login: PendingLogin): Boolean {
        val address = login.responseHandler.address
        if (!ipBans.isBanned(address)) return false
        logger.info { "Rejecting ${login.block.username} from $address: that address is banned" }
        login.responseHandler.writeFailedResponse(LoginResponse.IPBlocked)
        return true
    }

    private fun findPlayer(saveKey: String): Player? = players.firstOrNull { it?.saveKey == saveKey }

    /** The player in the world under [name], matched the way save names are, or null. */
    fun playerNamed(name: String): Player? = SaveStore.saveKey(name)?.let(::findPlayer)

    /** The player in the world whose save key is [saveKey], or null: for things a player owns, such as Hunter traps. */
    fun playerBySaveKey(saveKey: String): Player? = findPlayer(saveKey)

    /** Everyone in the world, a dropped connection waiting for a reconnect included. */
    val onlinePlayers: List<Player> get() = players.filterNotNull()

    /**
     * Puts a reconnecting client back on its player, who is still in the world. The client proves it is the same one
     * by sending back the ISAAC seed of the connection it lost.
     */
    private fun reconnect(login: PendingLogin, seed: IntArray) {
        val username = login.block.username
        if (refusedForBan(login)) return
        val player = reconnectTarget(username, seed)
        if (player == null) {
            // Inferred: with nobody to reconnect to, live sends the client back to the login screen.
            logger.info { "Refusing a reconnect for $username: no such player waiting, or the seed doesn't match" }
            login.responseHandler.writeFailedResponse(LoginResponse.ConnectFail)
            return
        }
        val old = player.session
        val infos = player.infos
        // RSProt needs all three reset before it writes the reconnect response's player info block.
        infos.playerInfo.onReconnect()
        infos.npcInfo.onReconnect()
        infos.worldEntityInfo.onReconnect()
        player.session = login.responseHandler.writeSuccessfulResponse(LoginResponse.ReconnectOk(infos.playerInfo), login.block, old)
        // Whatever the old connection still had queued can't arrive. Closing it also drops its disconnection hook;
        // if it is still open (a pulled cable the server hasn't noticed yet), RSProt's idle timeout ends it.
        old.clear()
        old.requestClose()
        player.loginSeed = login.block.seed.copyOf()
        player.connectionLostTick = -1
        watchConnection(player)
        // Guessed: a trade still open (the drop wasn't noticed before the client came back) ends, rather than carrying
        // on with screens and offers the client may have missed.
        trades.leave(player)
        resync(player)
        logger.info { "${player.username} reconnected from ${player.address} as player ${player.index}" }
    }

    /** The player a reconnect as [username] with [seed] goes back to, or null if there is none. */
    internal fun reconnectTarget(username: String, seed: IntArray): Player? {
        val key = SaveStore.saveKey(username) ?: return null
        val player = findPlayer(key) ?: return null
        if (player.loggedOut || !player.loginSeed.contentEquals(seed)) return null
        return player
    }

    /** Marks the player's connection lost when its session drops. See [Player.droppedSession]. */
    private fun watchConnection(player: Player) {
        val session = player.session
        session.setDisconnectionHook { player.droppedSession = session }
    }

    /**
     * After a reconnect, sends again what the client may have missed: anything queued for the old connection after
     * it really died never arrived. Every varp the client may hold, every stat, the inventory and the run state go
     * again, and the map is rebuilt around the player. Inferred, not checked against a live reconnect: the client is taken to keep
     * its interfaces over a reconnect, so they aren't reopened; only what was closed while it was away is closed again.
     */
    internal fun resync(player: Player) {
        player.vars.resendAll()
        player.skills.resendAll()
        player.inventory.resendAll()
        player.equipment.resendAll()
        player.geSent.resendAll()
        // The Fractured Archive's chest window stays open over a reconnect: its loot goes again with the next flush.
        player.archiveChest.resendAll()
        // So does an open omnishop's stock.
        omnishopScreen.resync(player)
        player.sentRunEnabled = null
        player.sentRunEnergy = -1
        player.sentWeight = Int.MIN_VALUE
        player.sentCombatLevel = -1
        // The Bounty Hunter target name may have gone with the old connection (Codex review on #1098).
        player.bountyOverlayName = null
        sendRunState(player)
        sendWeight(player)
        ignoreLists.sendAll(player)
        friendLists.sendAll(player)
        player.listsAfterMapBuild = true
        friendChats.resend(player)
        // A toggle's SET_PLAYER_OP may have been lost with the old connection.
        // Challenge in the Rat Pits too (exploit review 64, R64A-3).
        PlayerOps.send(player.vars, player.session::queue, slot5 = player.slot5Op)
        // That cleared Attack: the next movement phase gives it back if the player is inside the Wilderness.
        player.attackOp = false
        clans.resync(player)
        rebuild(player)
        interfaces.resendClosesWhileAway(player)
        interfaces.resendWildernessOverlay(player)
        interfaces.closeEmptyModalSlots(player)
    }

    private fun enterWorld(player: Player) {
        val infos = network.infoProtocols.alloc(player.index, OldSchoolClientType.DESKTOP)
        player.infos = infos
        infos.updateRootCoord(player.level, player.x, player.z)
        infos.updateRootBuildAreaCenteredOnPlayer(player.x, player.z)
        val session = player.session
        session.queue(RebuildLoginV2(player.x shr 3, player.z shr 3, -1, infos.playerInfo))

        val appearance = infos.playerInfo.avatar.extendedInfo
        appearance.setName(player.username)
        // The saved look. Worn items and the stance go with the first flush.
        sendLook(player)
        syncPronounSetting(player)
        sendRunState(player)
        PlayerOps.send(player.vars, player.session::queue)
        player.attackOp = false
        allowChat(player)
        // Guessed: live sends the saved filters at login; a new account's are all on.
        sendChatFilters(player)
        ignoreLists.sendAll(player)
        friendLists.login(player)
        player.listsAfterMapBuild = true
        quests.completeAll(player.vars)
        Kudos.login(player)
        diaries.login(player)
        zaffBarrel.login(player)
        lodestones.login(player)
        fightCaves.login(player)
        collectionLog.login(player)
        // Bounty Hunter's timers and penalty from before a relog, its target gone (exploit review R71B-2).
        keptBounty.remove(player.saveKey)?.let { kept ->
            // The save holds the owed penalty kill too ([PlayerSave.bountyPenaltyKill]): either one keeps it owed.
            val owed = player.bounty.penaltyKillPending || kept.penaltyKillPending
            player.bounty = kept.apply { target = null; penaltyKillPending = owed }
        }
        inferno.login(player)
        tearsOfGuthix.login(player)
        cats.login(player)
        ratPits.login(player)
        prayers.login(player)
        cooking.wine.login(player)
        randomEvents.login(player)
        for (hook in loginHooks) hook(player)
        if (player.newAccount) allSettings.newAccount(player)
        player.message(textFor(player)[GameLines.WELCOME])

        // The settings go before the interfaces that read them as they load (the side panel, the orbs), rather than
        // with the end-of-tick flush. Inferred from those onload scripts, not seen on live.
        sendVars(player)
        interfaces.openGameFrame(player)
        inventoryTab.open(player)
        friendChats.rejoin(player)
        clans.login(player)
        if (player.newAccount) {
            // Tutorial Island's end on live: resizable mode and the default zoom, and the frame to match. Nobody here
            // does the tutorial, so a new account gets them at its first login.
            interfaces.runClientScript(player, AllSettings.TUT2_DEFAULT_SETTINGS_SCRIPT, emptyList())
            interfaces.requestFrame(player, GameFrame.RESIZABLE_CLASSIC, tick)
            // Where Tutorial Island starts on live: the Character Creator, for the look the new account will have.
            designScreen.open(player)
        }
    }

    /** Gives [player] [look] and shows it to everyone who can see them, the player included, with the next flush. */
    fun setLook(player: Player, look: PlayerLook) {
        player.look = look
        sendLook(player)
        syncPronounSetting(player)
    }

    /** The All Settings window's Pronouns shows the look's pronoun (settings_transmit_pronouns). */
    private fun syncPronounSetting(player: Player) {
        if (varTypes.varbit(AllSettings.VARBIT_PRONOUNS) == null) return
        if (player.vars.getVarbit(AllSettings.VARBIT_PRONOUNS) != player.look.pronoun) player.vars.setVarbit(AllSettings.VARBIT_PRONOUNS, player.look.pronoun)
    }

    /**
     * Puts [look] (the player's own by default) in [player]'s appearance block without keeping it, as a makeover's
     * preview does; RSProt sends it only when something in it changed.
     */
    fun sendLook(player: Player, look: PlayerLook = player.look) {
        val appearance = player.infos.playerInfo.avatar.extendedInfo
        appearance.setBodyType(look.bodyType)
        appearance.setPronoun(look.pronoun)
        look.kits.forEachIndexed { part, kit -> appearance.setIdentKit(part, kit) }
        look.colours.forEachIndexed { part, colour -> appearance.setColour(part, colour) }
    }

    /**
     * Tells the client the account has a display name. Without it the chatbox refuses all typing, `::` commands
     * included, with "You must set a name before you can chat". Inferred from the varbit's name and that message.
     */
    internal fun allowChat(player: Player) {
        if (varTypes.varbit(VARBIT_HAS_DISPLAYNAME) == null) {
            logger.warn { "No varbit $VARBIT_HAS_DISPLAYNAME in the cache; the client will not let ${player.username} chat" }
            return
        }
        player.vars.setVarbit(VARBIT_HAS_DISPLAYNAME, 1)
    }

    /** A click on the game view or minimap. [keyCombination] is 1 with ctrl held, 2 with ctrl and shift. */
    fun onMoveClick(player: Player, x: Int, z: Int, keyCombination: Int) = act(player) {
        trades.interrupt(player)
        // Inferred: a delayed player can't walk away, as on an agility obstacle.
        if (held(player)) return@act
        scripts.interrupt(player)
        player.interaction = null
        npcInteractions.leave(player)
        if (keyCombination == 2 && admins.isAdmin(player)) {
            // Ctrl+shift-click is a J-Mod teleport on live; here it is a testing tool for admins, with ::tele's map check.
            if (hasMap(x, z)) teleport(player, x, z, player.level) else player.message("No map at $x, $z")
            return@act
        }
        // Inferred: for anyone else the client's ctrl+shift click is an ordinary walk, as on live.
        val route = movement.request(player, x, z, invertRun = keyCombination == 1)
        // Guessed: with no route the client's flag would stay up forever, so clear it.
        if (route.waypoints.isEmpty()) player.session.queue(SetMapFlagV2.RESET)
    }

    /**
     * A click on option [option] (1 to 5) of obj [id] on the ground. The player walks there and the option runs once
     * they reach it; see [GroundObjs]. [ctrl] flips walk and run, as on a move click.
     */
    fun onGroundObjOp(player: Player, id: Int, x: Int, z: Int, option: Int, ctrl: Boolean) = act(player) {
        trades.interrupt(player)
        // Delayed players can't walk off, as for a move click.
        if (held(player)) return@act
        val interaction = groundObjs.click(player, id, x, z, option)
        if (interaction == null) {
            follows.clickedElsewhere(player)
            return@act
        }
        npcInteractions.leave(player)
        scripts.interrupt(player)
        player.interaction = interaction
        val route = movement.request(player, interaction.target, invertRun = ctrl)
        // Guessed, as for a walk: with no route to walk the client's flag would stay up.
        if (route.waypoints.isEmpty()) player.session.queue(SetMapFlagV2.RESET)
    }

    /**
     * A click on option [option] (1 to 8) of the player at [index]. Only Follow does anything yet; see [PlayerOps]. [ctrl]
     * flips walk and run for the walk to them.
     */
    fun onPlayerOp(player: Player, index: Int, option: Int, ctrl: Boolean) {
        // Looked up as the packet is read, and checked again when it runs, so a click held while paused can't land on
        // someone who took the slot meanwhile.
        val clicked = players.getOrNull(index)
        act(player) { playerOp(player, clicked, option, ctrl) }
    }

    /** [clicked] is who held the slot when the packet was read, null if nobody did. */
    private fun playerOp(player: Player, clicked: Player?, option: Int, ctrl: Boolean) {
        // Inferred, as for a walk: a delayed player's clicks do nothing.
        if (held(player)) return
        trades.interrupt(player)
        if (option == Clans.PLAYER_OP_RECRUIT) {
            // The clan creation invitation's "Form clan" sends option 1 on its sender (client script chat_op_core);
            // nothing else here uses option 1 (Attack, in PvP areas, isn't built).
            val target = clicked?.takeIf { players[it.index] === it && it !== player } ?: return
            clans.inviteOrAccept(player, target)
            return
        }
        if (option == RatPits.CHALLENGE_OP && ratPits.inArea(player.x, player.z, player.level)) {
            // The rat pits' "Challenge", set while the player is down there.
            val target = clicked?.takeIf { players[it.index] === it && it !== player } ?: return
            ratPits.challenge(player, target)
            return
        }
        if (option == PlayerOps.ATTACK && player.attackOp) {
            attackPlayer(player, clicked, ctrl)
            return
        }
        if (option != PlayerOps.FOLLOW && option != PlayerOps.TRADE && option != PlayerOps.REPORT || !PlayerOps.shown(player.vars, option)) {
            logger.info { "${player.username} sent op $option on player ${clicked?.username}, which has no such option" }
            return
        }
        // Any of the options replaces what the player was doing, a follow included. Guessed for Trade with and Report,
        // and for a player who has left: they stop the player where they stand.
        scripts.interrupt(player)
        player.interaction = null
        npcInteractions.leave(player)
        player.waypoints.clear()
        // The client was behind: they left.
        val target = clicked?.takeIf { players[it.index] === it }
        if (target == null) {
            player.session.queue(SetMapFlagV2.RESET)
            return
        }
        when (option) {
            PlayerOps.FOLLOW -> follows.click(player, target, ctrl)
            PlayerOps.TRADE -> {
                interfaces.closeModals(player)
                trades.click(player, target, ctrl)
            }
            else -> {
                // Guessed, as for a walk with nowhere to go: the client's flag would otherwise stay up.
                player.session.queue(SetMapFlagV2.RESET)
                reports.open(player, target.username)
            }
        }
    }

    /**
     * Attack on [clicked] (Wilderness step W1.2): refused with [osrsps.game.combat.PvpRules]' lines when either player
     * is outside the Wilderness's fighting ground or out of range; otherwise a fight with them in their style
     * ([PvpCombat], steps W1.3 and W1.4). [ctrl] flips walk and run for the walk up to them, as for an NPC.
     */
    private fun attackPlayer(player: Player, clicked: Player?, ctrl: Boolean) {
        scripts.interrupt(player)
        player.interaction = null
        npcInteractions.leave(player)
        player.waypoints.clear()
        val target = clicked?.takeIf { players[it.index] === it && it !== player }
        if (target == null) {
            player.session.queue(SetMapFlagV2.RESET)
            return
        }
        player.invertRun = ctrl
        val refusal = pvpCombat.attack(player, target)
        if (refusal.isNotEmpty()) {
            // Guessed, as for a walk with nowhere to go: the client's flag would otherwise stay up.
            player.session.queue(SetMapFlagV2.RESET)
            for (line in refusal) message(player, line)
        }
    }

    /**
     * A combat spell from the magic tab's [component] cast on [target] (Wilderness step W1.4): refused as Attack is
     * ([attackPlayer]), otherwise a fight with them that casts it once ([PvpCombat.cast]).
     */
    private fun castOnPlayer(player: Player, target: Player, component: Int, ctrl: Boolean) {
        scripts.interrupt(player)
        player.interaction = null
        npcInteractions.leave(player)
        player.waypoints.clear()
        // Ctrl held inverts walking and running on the way, as for Attack ([attackPlayer]).
        player.invertRun = ctrl
        val refusal = pvpCombat.cast(player, target, component)
        if (refusal.isNotEmpty()) {
            player.session.queue(SetMapFlagV2.RESET)
            for (line in refusal) message(player, line)
        }
    }

    /**
     * The player used something on the player at [index]: the item in slot [sub] of [interfaceId]:[componentId], or a
     * spell. Only inventory items are handled; see [InventoryTab.useOnPlayer].
     */
    fun onPlayerTarget(player: Player, index: Int, interfaceId: Int, componentId: Int, sub: Int, obj: Int, ctrl: Boolean = false) {
        // Looked up as the packet is read, as for an option on a player.
        val clicked = players.getOrNull(index)
        act(player) {
            if (held(player)) return@act
            trades.interrupt(player)
            val target = clicked?.takeIf { players[it.index] === it && it !== player }
            if (interfaceId == Clans.CREATION && componentId == Clans.CREATION_INVITE && target != null) {
                clans.inviteOrAccept(player, target)
                return@act
            }
            if (interfaceId == Spells.SPELLBOOK && target != null) {
                castOnPlayer(player, target, componentId, ctrl)
                return@act
            }
            if (interfaceId != InventoryTab.INTERFACE || componentId != InventoryTab.ITEMS || target == null) {
                logger.info { "${player.username} used $interfaceId:$componentId sub $sub on player ${clicked?.username} (not handled)" }
                return@act
            }
            inventoryTab.useOnPlayer(player, sub, obj, target)
        }
    }

    /** Examine on obj [id] on the ground: the same examine as in the inventory. Guessed, not checked against live. */
    fun onGroundObjExamine(player: Player, id: Int, x: Int, z: Int) = act(player) {
        val obj = groundObjs.visibleAt(player, x, z, player.level).firstOrNull { it.id == id } ?: return@act
        val type = objTypes[id] ?: return@act
        inventoryTab.examine(player, type, obj.count)
    }

    /**
     * Runs [op] again for [player] from the next tick, as RS2's `p_oploc`, `p_opobj` and `p_opnpc` do, until something
     * else replaces their interaction: how a gathering action keeps going. Options on locs, objs on the ground and NPCs
     * (fishing spots).
     */
    fun repeatOp(player: Player, op: Op) {
        val loc = op.loc
        val obj = op.groundObj
        val npc = op.npc
        when {
            op.target == OpTarget.LOC && loc != null -> locInteractions.repeat(player, loc, op.option)
            op.target == OpTarget.GROUND_OBJ && obj != null -> groundObjs.repeat(player, obj, op.option)
            op.target == OpTarget.NPC && npc != null -> npcInteractions.repeat(player, npc, op.option)
            else -> throw IllegalArgumentException("Only loc, ground obj and NPC options can repeat, not $op")
        }
    }

    /**
     * A click on option [option] (1 to 5) of loc [id] whose south-west tile is [x], [z]; [sub] is the sub-option, -1 for
     * none. [ctrl] flips walk and run.
     */
    fun onLocOp(player: Player, id: Int, x: Int, z: Int, option: Int, ctrl: Boolean, sub: Int = -1) = act(player) {
        trades.interrupt(player)
        // Inferred, as for a walk: a delayed player's clicks do nothing.
        if (held(player)) return@act
        npcInteractions.leave(player)
        locInteractions.click(player, id, x, z, option, ctrl, sub)
        // A loc that had gone by the time the click was read leaves any follow behind; the click still ends it.
        follows.clickedElsewhere(player)
    }

    /**
     * The player used something on loc [id] whose south-west tile is [x], [z]: the item in slot [sub] of
     * [interfaceId]:[componentId], or a spell. Only inventory items are handled; spells on locs come later.
     */
    /**
     * The player used something on obj [id] on the ground at [x], [z]: a spell from the magic tab ([interfaceId]
     * [Spells.SPELLBOOK]), of which only Telekinetic Grab does anything; an item used on it isn't handled yet.
     */
    fun onGroundObjTarget(player: Player, id: Int, x: Int, z: Int, interfaceId: Int, componentId: Int, sub: Int, obj: Int, ctrl: Boolean) = act(player) {
        if (held(player)) return@act
        trades.interrupt(player)
        if (interfaceId != Spells.SPELLBOOK || !telekineticGrab.casts(componentId)) {
            logger.info { "${player.username} used $interfaceId:$componentId sub $sub ($obj) on ground obj $id (not handled)" }
            follows.clickedElsewhere(player)
            return@act
        }
        npcInteractions.leave(player)
        scripts.interrupt(player)
        telekineticGrab.click(player, id, x, z, ctrl)
        follows.clickedElsewhere(player)
    }

    fun onLocTarget(player: Player, id: Int, x: Int, z: Int, interfaceId: Int, componentId: Int, sub: Int, obj: Int, ctrl: Boolean) = act(player) {
        if (held(player)) return@act
        trades.interrupt(player)
        if (interfaceId != InventoryTab.INTERFACE || componentId != InventoryTab.ITEMS) {
            logger.info { "${player.username} used $interfaceId:$componentId sub $sub on loc $id (not handled)" }
            follows.clickedElsewhere(player)
            return@act
        }
        npcInteractions.leave(player)
        locInteractions.useObj(player, id, x, z, sub, obj, ctrl)
        follows.clickedElsewhere(player)
    }

    /**
     * A click on option [option] (1 to 5) of the NPC at [index]; [sub] is the sub-option, -1 for none. [ctrl] flips walk
     * and run.
     */
    fun onNpcOp(player: Player, index: Int, option: Int, sub: Int, ctrl: Boolean) = act(player) {
        trades.interrupt(player)
        // Inferred, as for a walk: a delayed player's clicks do nothing.
        if (held(player)) return@act
        npcInteractions.click(player, index, option, sub, ctrl)
        follows.clickedElsewhere(player)
    }

    /**
     * The player used something on the NPC at [index]: the item in slot [sub] of [interfaceId]:[componentId], or a spell.
     * Only inventory items are handled; spells come with magic.
     */
    fun onNpcTarget(player: Player, index: Int, interfaceId: Int, componentId: Int, sub: Int, obj: Int, ctrl: Boolean) = act(player) {
        if (held(player)) return@act
        trades.interrupt(player)
        if (interfaceId == Spells.SPELLBOOK) {
            npcInteractions.castOn(player, index, ctrl) { npc -> magicCombat.cast(player, npc, componentId) }
            follows.clickedElsewhere(player)
            return@act
        }
        if (interfaceId != InventoryTab.INTERFACE || componentId != InventoryTab.ITEMS) {
            logger.info { "${player.username} used $interfaceId:$componentId sub $sub on NPC $index (not handled)" }
            follows.clickedElsewhere(player)
            return@act
        }
        npcInteractions.useObj(player, index, sub, obj, ctrl)
        follows.clickedElsewhere(player)
    }

    /**
     * Examine on loc [id], the type the player sees (after any multiloc change). Sent as an object-examine chat message,
     * type 29 in RuneLite's ChatMessageType. Live's examine texts aren't in the cache: the words are in the dialogue
     * file (see [Examines]), and for a loc not listed there yet the message says what the loc is.
     */
    fun onLocExamine(player: Player, id: Int) = act(player) {
        val line = Examines.loc(id)
        if (line != null) {
            player.session.queue(MessageGame(CHATTYPE_OBJEXAMINE, textFor(player)[line]))
            return@act
        }
        val type = locs.types[id]
        val name = type?.internalName?.let { " $it" }.orEmpty()
        player.session.queue(MessageGame(CHATTYPE_OBJEXAMINE, "${type?.name ?: "Loc"} (loc $id$name): no examine text yet."))
    }

    /** A `::` command typed in the chatbox, without the `::`. Commands run straight away, even while paused. */
    fun onCommand(player: Player, input: String) {
        // A command that changes things (an admin one) leaves a trade first, so nothing changes the inventory under it.
        if (player.trade != null && commands.isAdminCommand(input)) trades.interrupt(player)
        commands.execute(player, input, player::message)
    }

    /** Moves [player] straight to the tile, dropping any route. The client is told at the end of the tick. */
    fun teleport(player: Player, x: Int, z: Int, level: Int): Boolean {
        // A tile off the map would fail the player's info every tick from here on; see [kick].
        if (level !in 0 until LEVELS || x !in 0 until MAP_SIZE || z !in 0 until MAP_SIZE) {
            logger.error(IllegalArgumentException("teleport to $x, $z, $level")) { "Refused to teleport ${player.username} off the map" }
            return false
        }
        player.waypoints.clear()
        player.forcedSteps.clear()
        player.interaction = null
        npcInteractions.leave(player)
        // Out of a random event's place by any way, its own items stay there.
        randomEvents.areas.moving(player, x, z)
        osrsps.game.content.randomevents.Pillory.moving(player, x, z, level)
        player.x = x
        player.z = z
        player.level = level
        // Anyone following them heads for the tile west of where they land, as after a login (RSMod).
        player.lastStepFrom = null
        player.teleported = true
        return true
    }

    /** Takes off what [player] wears in [wearpos] into their backpack, as a slot's Remove does; false with no room. */
    fun takeOff(player: Player, wearpos: Int): Boolean = equipment.remove(player, wearpos) == EquipResult.Done

    /** Whether a walker of size 1 can step from ([x], [z]) on [level] by ([dx], [dz]): a boss's mark beside a player. */
    fun canStep(level: Int, x: Int, z: Int, dx: Int, dz: Int): Boolean = movement.canStep(level, x, z, dx, dz)

    /** Whether no wall edge stands between [x], [z] and the tile [dx], [dz] from it; what stands on that tile isn't asked. */
    fun noWallBetween(level: Int, x: Int, z: Int, dx: Int, dz: Int): Boolean =
        osrsps.map.Steps.canStep(collision, level, x, z, dx, dz, block = 0)

    /** Whether [player] could walk to beside a [size] by [size] footprint at [x], [z] (a route that isn't the closest-tile fallback). */
    fun canWalkBeside(player: Player, x: Int, z: Int, size: Int): Boolean = !movement.find(player, RouteTarget.entity(x, z, size)).alternative

    /** A route from where [player] stands to the tile [x], [z], without walking it (an obstacle's start). */
    fun findRoute(player: Player, x: Int, z: Int): Route = movement.find(player, RouteTarget.tile(x, z))

    /** Whether the cache has terrain for the map square holding [x], [z]. */
    fun hasMap(x: Int, z: Int): Boolean = collision[x, z, 0] != CollisionFlag.UNLOADED

    /** Whether a player can stand on [x], [z] on [level]: loaded and not blocked by the floor or a loc. */
    fun canStand(x: Int, z: Int, level: Int): Boolean = collision[x, z, level] and CollisionFlag.BLOCK_WALK == 0

    /** Public chat is game input like a click, so while paused it is held for the next tick. */
    fun onPublicChat(player: Player, message: MessagePublic) = act(player) {
        if (message.type == PublicChat.TYPE_FRIENDS_CHAT) {
            friendChats.talk(player, message.message)
        } else if (message.type == Clans.CHAT_TYPE_CLAN && message.clanType == Clans.CLAN_TYPE_CLAN) {
            clans.talk(player, message.message)
        } else if (message.type == Clans.CHAT_TYPE_GUEST) {
            clans.talkGuest(player, message.message)
        } else if (message.type == Clans.CHAT_TYPE_CLAN) {
            // Group ironman clan chat isn't built.
            logger.info { "${player.username} sent clan chat type ${message.type} clan type ${message.clanType} (not built)" }
        } else {
            sayPublicChat(player, message)?.let { reports.heard(player, it) }
        }
    }

    /** The clan creation panel's name prompt; see [Clans.setName]. Then Confirm again, if it came from Confirm. */
    private fun askClanName(player: Player, thenConfirm: Boolean) {
        scripts.start(player) {
            if (clans.setName(player, stringDialog(textFor(player)[ClanLines.NAME_PROMPT])) && thenConfirm) clans.confirm(player, ::askClanName)
        }
    }

    /** The Another Clan page's Find prompt; see [Clans.find]. */
    private fun askGuestClanName(player: Player) {
        scripts.start(player) { clans.find(player, stringDialog(textFor(player)[ClanLines.GUEST_PROMPT])) }
    }

    /** MAP_BUILD_COMPLETE: the first one after a login or reconnect sends the friends and ignore lists again. */
    fun onMapBuildComplete(player: Player) = actWhileDead(player) {
        if (!player.listsAfterMapBuild) return@actWhileDead
        player.listsAfterMapBuild = false
        ignoreLists.sendAll(player)
        friendLists.sendAll(player)
    }

    fun onReport(player: Player, name: String, rule: Int, mute: Boolean) = actWhileDead(player) { reports.submit(player, name, rule, mute) }

    /** A rank picked for a friend in the friends chat setup list. */
    fun onFriendsChatSetRank(player: Player, name: String, rank: Int) = actWhileDead(player) {
        if (friendChats.setRank(player, name, rank)) friendLists.resend(player, name)
    }

    /** Kick user on a friends chat member. */
    fun onFriendsChatKick(player: Player, name: String) = act(player) { friendChats.kick(player, name) }

    /** Kick guest in the clan channel's list; see [Clans.kickFromChannel]. */
    fun onClanKick(player: Player, clanType: Int, name: String) = act(player) { clans.kickFromChannel(player, clanType, name) }

    /** Ban guest in the clan channel's list; see [Clans.banFromChannel]. */
    fun onClanBan(player: Player, clanType: Int, name: String) = act(player) { clans.banFromChannel(player, clanType, name) }

    /** Join Chat's typed name, or Leave Chat (no name). Works while dead, as the client changes its panel at once. */
    fun onFriendsChatJoinLeave(player: Player, name: String?) = actWhileDead(player) {
        if (name == null) friendChats.leave(player) else friendChats.join(player, name)
    }

    /** A click on an interface component. [obj] is the item the client showed there, -1 if none. */
    fun onButton(player: Player, interfaceId: Int, componentId: Int, sub: Int, op: Int, obj: Int = -1) = act(player) {
        if (player.echoButtons) player.message("Button $interfaceId:$componentId slot $sub op $op" + if (obj >= 0) " obj $obj" else "")
        if (interfaceId == InventoryTab.INTERFACE && componentId == InventoryTab.ITEMS) {
            inventoryTab.click(player, sub, obj, op)
            return@act
        }
        if (trades.click(player, interfaceId, componentId, sub, obj, op)) return@act
        trades.interrupt(player)
        if (interfaceId == Chatbox.CHATBOX && componentId == Reports.CHATBOX_BUTTON && op == Reports.OP_REPORT_ABUSE) {
            reports.open(player, null)
            return@act
        }
        if (interfaceId == Reports.INTERFACE && componentId == Reports.CLOSE) {
            if (player.chatModal == Reports.INTERFACE) reports.close(player)
            return@act
        }
        if (bankScreen.click(player, interfaceId, componentId, sub, obj, op)) return@act
        if (depositBox.click(player, interfaceId, componentId, sub, obj, op)) return@act
        if (bankPinSettings.resume(player, interfaceId, componentId)) return@act
        if (shopScreen.click(player, interfaceId, componentId, sub, obj, op)) return@act
        if (omnishopScreen.click(player, interfaceId, componentId, sub, op, obj)) return@act
        if (grandExchangeScreen.click(player, interfaceId, componentId, sub, op, obj)) return@act
        if (priceChecker.click(player, interfaceId, componentId, sub, op, obj)) return@act
        if (clanParty.click(player, interfaceId, componentId, sub, op, obj)) return@act
        if (hangman.click(player, interfaceId, componentId)) return@act
        if (costumeRoom.click(player, interfaceId, componentId, sub, op, obj)) return@act
        if (itemSetsScreen.click(player, interfaceId, componentId, sub, op, obj)) return@act
        if (collectionLogWindow.click(player, interfaceId, componentId, sub, op)) return@act
        if (makeoverScreen.click(player, interfaceId, componentId, sub)) return@act
        if (designScreen.click(player, interfaceId, componentId, sub)) return@act
        if (archiveChestWindow.click(player, interfaceId, componentId, sub, op, obj)) return@act
        if (interfaceId == EquipmentTab.WORNITEMS && componentId == PriceChecker.WORNITEMS_BUTTON) {
            priceChecker.open(player)
            return@act
        }
        if (interfaceId == EquipmentTab.WORNITEMS && equipmentTab.clickWornItems(player, componentId, op)) return@act
        if (equipmentTab.clickStats(player, interfaceId, componentId, sub, obj, op)) return@act
        if (interfaceId == EquipmentTab.COMBAT && componentId == EquipmentTab.COMBAT_SPECIAL || interfaceId == GameFrame.ORBS && componentId == GameFrame.ORBS_SPEC_BUTTON) {
            specialAttacks.toggle(player, combat.weapon(player))
            return@act
        }
        if (interfaceId == EquipmentTab.COMBAT) {
            val wasBlock = combat.bulwarkBlock(player)
            if (equipmentTab.clickCombatTab(player, componentId)) {
                // Off the bulwark's Block, the next attack waits 8 ticks, whatever weapon makes it (OSRS Wiki, Dinh's bulwark).
                if (wasBlock && !combat.bulwarkBlock(player)) {
                    player.attackLockedUntil = tick + DinhsBulwark.BLOCK_DELAY
                    player.nextAttackTick = maxOf(player.nextAttackTick, player.attackLockedUntil)
                }
                return@act
            }
        }
        if (interfaceId == EquipmentTab.AUTOCAST && equipmentTab.clickAutocastMenu(player, componentId, sub)) return@act
        if (interfaceId == Prayers.PRAYERBOOK && prayers.click(player, componentId, op)) return@act
        if (interfaceId == GameFrame.ORBS && componentId == GameFrame.ORBS_WORLDMAP) {
            // The floater holds one window: All Settings closes by its own path first, so a prompt or picker it was
            // asking goes with it rather than answering into a window that is gone.
            allSettings.close(player)
            worldMap.toggle(player)
            return@act
        }
        // Op 1 is the X; Esc sends the same button (keypress_permit triggers its op). Any op closes.
        if (interfaceId == WorldMapScreen.INTERFACE && componentId == WorldMapScreen.CLOSE) {
            worldMap.close(player)
            return@act
        }
        if (interfaceId == PollBooths.BALLOT && componentId == PollBooths.CLOSE) {
            if (player.floater == PollBooths.BALLOT) interfaces.closeFloater(player)
            return@act
        }
        if (interfaceId == GameFrame.ORBS && componentId == GameFrame.ORBS_RUN_BUTTON) {
            player.runEnabled = !player.runEnabled
            return@act
        }
        if (interfaceId == GameFrame.ORBS && componentId == GameFrame.ORBS_PRAYER_BUTTON) {
            when (op) {
                1 -> prayers.toggleQuick(player)
                2 -> openQuickPrayerSetup(player)
            }
            return@act
        }
        if (interfaceId == Prayers.QUICKPRAYER && clickQuickPrayerSetup(player, componentId, sub)) return@act
        if (interfaceId == GameFrame.SETTINGS_SIDE && componentId == GameFrame.SETTINGS_CLIENT_LAYOUT_BUTTONS) {
            val frame = GameFrame.forLayoutOption(sub)
            if (frame != null) interfaces.requestFrame(player, frame, tick)
            return@act
        }
        if (interfaceId == SettingsSide.INTERFACE && componentId == SettingsSide.SETTINGS_OPEN) {
            allSettings.open(player)
            return@act
        }
        if (interfaceId == SettingsSide.INTERFACE && settingsSide.click(player, componentId, sub, op)) return@act
        if (interfaceId == AllSettings.INTERFACE && allSettings.click(player, componentId, sub, op, tick)) return@act
        if (interfaceId == Clans.SIDE_CHANNELS && componentId in Clans.SIDE_CHANNELS_TABS) {
            clans.selectTab(player, componentId - Clans.SIDE_CHANNELS_TABS.first, interfaces::openChatChannel)
            return@act
        }
        if (interfaceId == Clans.CREATION && clans.clickCreation(player, componentId, sub, ::askClanName)) return@act
        if (interfaceId == Clans.GUEST_SIDEPANEL && clans.clickGuest(player, componentId, ::askGuestClanName)) return@act
        if (interfaceId == Clans.INFO && clans.clickInfo(player, componentId)) return@act
        if (interfaceId == Clans.APPLICANTS && clans.clickApplicants(player, componentId)) return@act
        if (interfaceId == Clans.MEMBERS && clans.clickMembers(player, componentId, sub)) return@act
        if (interfaceId == Clans.BANNED && clans.clickBanned(player, componentId)) return@act
        if (interfaceId == Clans.PERMISSIONS && clans.clickPermissions(player, componentId, sub)) return@act
        if (interfaceId == Clans.YOUR_CLAN && componentId == Clans.YOUR_CLAN_SETTINGS) {
            clans.openYourInfo(player)
            return@act
        }
        if (interfaceId == Clans.YOUR_CLAN && componentId == Clans.YOUR_CLAN_CHAT) {
            clans.toggleChannel(player)
            return@act
        }
        if (interfaceId == FriendChats.CURRENT && componentId == FriendChats.CURRENT_SETUP) {
            openFriendsChatSetup(player)
            return@act
        }
        if (interfaceId == FriendChats.SETUP && componentId == FriendChats.SETUP_PREFIX) {
            when (op) {
                1 -> scripts.start(player) {
                    val name = stringDialog(textFor(player)[FriendsChatLines.SET_PREFIX]).trim()
                    if (!friendChats.validName(name)) {
                        player.message(textFor(player)[FriendsChatLines.BAD_NAME])
                        return@start
                    }
                    friendChats.setName(player, name)
                    friendChats.showSetup(player)
                }
                2 -> {
                    friendChats.disable(player)
                    friendChats.showSetup(player)
                }
            }
            return@act
        }
        if (interfaceId == FriendChats.SETUP && componentId in FriendChats.SETUP_OPTIONS) {
            if (friendChats.setOption(player, componentId, op)) friendChats.showSetup(player)
            return@act
        }
        if (interfaceId == JournalTab.SIDE_JOURNAL) {
            val tab = JournalTab.forButton(componentId)
            if (tab != null) {
                interfaces.openJournalTab(player, tab)
                return@act
            }
        }
        // The Friends tab and the ignore tab swap places in the side panel (RSMod opens them the same way).
        if (interfaceId == IgnoreLists.FRIENDS_TAB && componentId == IgnoreLists.FRIENDS_TAB_IGNORE_BUTTON) {
            interfaces.openSide(player, FrameSlot.SIDE9, IgnoreLists.IGNORE_TAB)
            return@act
        }
        if (interfaceId == IgnoreLists.IGNORE_TAB && componentId == IgnoreLists.IGNORE_TAB_FRIENDS_BUTTON) {
            interfaces.openSide(player, FrameSlot.SIDE9, IgnoreLists.FRIENDS_TAB)
            return@act
        }
        if (interfaceId == LOGOUT_TAB && componentId == LOGOUT_BUTTON) {
            // A delayed player (part way along an agility obstacle, say) can't log out, or they would be saved on a tile
            // the move only passes through (round 12 exploit review, R12B-1). Inferred from live's p_delay.
            if (player.scripts.delayed) return@act
            // In a Fight Cave or Inferno wave the first click pauses the run at the wave's end instead.
            if (fightCaves.logoutClicked(player) || inferno.logoutClicked(player)) return@act
            if (inCombat(player)) {
                player.message(textFor(player)[GameLines.CANT_LOG_OUT])
                return@act
            }
            interfaces.closeModals(player)
            player.logoutRequested = true
            return@act
        }
        // A window's op button that a script waits on as a pause (the Certer's answers, the Sandwich lady's tray, the
        // Quiz Master's chat box window): only in a window that is open, main or chat box, and dropped while delayed, as onResumePauseButton does (exploit review R50A-2).
        if (op == 1 && !player.scripts.delayed && (interfaceId in player.modals.values || interfaceId == player.chatModal) &&
            scripts.resumePauseButton(player, Op.packButton(interfaceId, componentId), sub)
        ) return@act
        if (scripts.trigger(player, Op.button(interfaceId, componentId, op, sub))) return@act
        logger.info { "${player.username} clicked $interfaceId:$componentId sub $sub op $op (not handled)" }
    }

    /**
     * A client script told the server to run its server-side half (IF_SCRIPT_TRIGGER) on [componentId] of [interfaceId],
     * with [args] decoded by the types [SettingsSide.SCRIPT_TRIGGERS] or [AllSettings.SCRIPT_TRIGGERS] give for its id.
     */
    fun onScriptTrigger(player: Player, interfaceId: Int, componentId: Int, sub: Int, args: List<Any>) = act(player) {
        trades.interrupt(player)
        if (player.echoButtons) player.message("Script trigger $interfaceId:$componentId slot $sub args ${args.toList()}")
        if (interfaceId == SettingsSide.INTERFACE && settingsSide.scriptTrigger(player, componentId, args)) return@act
        if (interfaceId == AllSettings.INTERFACE && allSettings.scriptTrigger(player, componentId, sub, args)) return@act
        // The omnishop's own triggers come with the clicks it acts on.
        if (interfaceId == OmnishopScreen.MAIN) return@act
        logger.info { "${player.username} triggered a script on $interfaceId:$componentId sub $sub args $args (not handled)" }
    }

    /** A script trigger whose script or arguments the server can't read: logged, and echoed with `::buttons` so a test sees it arrived. */
    fun onUnreadScriptTrigger(player: Player, interfaceId: Int, componentId: Int, sub: Int, script: Int, problem: String) = act(player) {
        if (player.echoButtons) player.message("Script trigger $interfaceId:$componentId slot $sub script ${script.toUInt()} $problem")
        logger.info { "${player.username} triggered script ${script.toUInt()} on $interfaceId:$componentId sub $sub, which $problem" }
    }

    /** The player dragged a component's item, from slot [fromSub] onto [toComponentId]'s slot [toSub]. */
    fun onButtonDrag(player: Player, interfaceId: Int, componentId: Int, fromSub: Int, fromObj: Int, toInterfaceId: Int, toComponentId: Int, toSub: Int) = act(player) {
        trades.interrupt(player)
        val inventory = interfaceId == InventoryTab.INTERFACE && componentId == InventoryTab.ITEMS
        if (inventory && toInterfaceId == interfaceId && toComponentId == componentId) {
            inventoryTab.drag(player, fromSub, fromObj, toSub)
            return@act
        }
        if (bankScreen.drag(player, interfaceId, componentId, fromSub, fromObj, toInterfaceId, toComponentId, toSub)) return@act
        if (depositBox.drag(player, interfaceId, componentId, fromSub, fromObj, toInterfaceId, toComponentId, toSub)) return@act
        if (osrsps.game.content.randomevents.Beekeeper.drag(this, player, interfaceId, componentId, toInterfaceId, toComponentId)) return@act
        logger.info { "${player.username} dragged $interfaceId:$componentId sub $fromSub onto $toInterfaceId:$toComponentId sub $toSub (not handled)" }
    }

    /** The player used one component's item on another's ("Use" then a click). */
    fun onButtonTarget(player: Player, interfaceId: Int, componentId: Int, fromSub: Int, fromObj: Int, toInterfaceId: Int, toComponentId: Int, toSub: Int, toObj: Int) = act(player) {
        trades.interrupt(player)
        val fromInventory = interfaceId == InventoryTab.INTERFACE && componentId == InventoryTab.ITEMS
        if (fromInventory && toInterfaceId == interfaceId && toComponentId == componentId) {
            inventoryTab.use(player, fromSub, fromObj, toSub, toObj)
            return@act
        }
        // A spell cast on an inventory item: the spell's slot and obj are -1, the item's are the target's.
        if (interfaceId == Spells.SPELLBOOK && toInterfaceId == InventoryTab.INTERFACE && toComponentId == InventoryTab.ITEMS) {
            if (held(player)) return@act
            inventoryTab.castOn(player, interfaceId, componentId, toSub, toObj)
            return@act
        }
        logger.info { "${player.username} used $interfaceId:$componentId sub $fromSub on $toInterfaceId:$toComponentId sub $toSub (not handled)" }
    }

    /**
     * Examine on an NPC of type [id], its words from the dialogue file (see [Examines]). Inferred: live answers with a
     * game message of chat type 28, which RuneLite's ChatMessageType calls NPC_EXAMINE; not checked against a recording.
     */
    fun onNpcExamine(player: Player, id: Int) = act(player) {
        val line = Examines.npc(id)
        if (line != null) {
            player.session.queue(MessageGame(CHATTYPE_NPC_EXAMINE, textFor(player)[line]))
            return@act
        }
        // Not live behaviour: tells the tester the NPC isn't in examines.json.
        val name = npcTypes[id]?.name ?: "NPC"
        player.message("No examine text for $name ($id) yet.")
    }

    private fun spawnNpcs() {
        var spawned = 0
        for (spawn in npcSpawns) {
            if (spawnNpc(spawn) != null) spawned++
        }
        if (npcSpawns.isNotEmpty()) logger.info { "Spawned $spawned of ${npcSpawns.size} NPCs" }
    }

    /** Puts an NPC in the world. Returns null, after logging why, if there is no room for it. */
    fun spawnNpc(spawn: NpcSpawn): Npc? {
        // A respawn into an instance that has ended has nowhere to go.
        if (instances.inDynamicArea(spawn.x, spawn.z) && instances.at(spawn.x, spawn.z) == null) return null
        val npc = npcs.add(spawn, tick)
        if (npc == null) {
            logger.warn { "No free NPC slot for ${spawn.type} from ${spawn.source}" }
            return null
        }
        // No network in unit tests: the NPC then exists without being sent to anyone.
        if (this::network.isInitialized) {
            npc.avatar = network.npcAvatarFactory.alloc(npc.index, spawn.type.id, npc.level, npc.x, npc.z, direction = spawn.direction.id)
        }
        return npc
    }

    /** The loot drop notification settings; see [LootNotifications]. */
    val lootNotifications = LootNotifications({ this.itemPrices.price(it) }, ::textFor)

    /** The collection log's record of what each player has obtained; see [osrsps.game.collection.CollectionLog]. */
    val collectionLog = osrsps.game.collection.CollectionLog(
        collectionLogCatalog, { objTypes[it]?.name ?: "Item $it" }, ::textFor,
        popup = { player, title, text ->
            interfaces.openSide(player, FrameSlot.NOTIFICATIONS, osrsps.game.collection.CollectionLog.NOTIFICATION_DISPLAY)
            // -1 is the script's null colour, which it draws in its default orange.
            interfaces.runClientScript(player, osrsps.game.collection.CollectionLog.NOTIFICATION_DISPLAY_INIT, listOf(title, text, -1))
        },
    )

    /** The makeover screen; see [osrsps.game.look.MakeoverScreen]. Thessalia's line after a Confirm is hers. */
    val makeoverScreen = osrsps.game.look.MakeoverScreen(
        { makeoverCatalog }, interfaces, show = { player, look -> sendLook(player, look) }, keep = ::setLook,
        confirmed = { player, _, by -> (by as? Npc)?.let { osrsps.game.content.VarrockStores.compliment(this, player, it) } },
    )

    /** The Character Creator a new account gets at its first login; see [osrsps.game.look.DesignScreen]. */
    val designScreen = osrsps.game.look.DesignScreen({ makeoverCatalog }, interfaces, keep = ::setLook, switchBodyType = makeoverScreen::switchBodyType)

    /** The collection log's windows: the log and its overview; see [osrsps.game.collection.CollectionLogWindow]. */
    val collectionLogWindow = osrsps.game.collection.CollectionLogWindow(
        collectionLog, interfaces::openModal, interfaces::closeModals, interfaces::runClientScript, interfaces::setVarbitNow,
        setVarp = { player, id, value ->
            if (id < player.vars.types.varpCount) {
                player.vars[id] = value
                interfaces.sendVarpNow(player, id)
            }
        },
        now = { tick },
    )

    /**
     * [count] of [type] dropped for [player] as loot (an NPC's drop, a boss's share, a raid chest's): the loot drop
     * notification their settings ask for, and the collection log.
     */
    fun lootDropped(player: Player, type: ObjType, count: Int) {
        lootNotifications.dropped(player, type, count)
        collectionLog.add(player, type.id, count)
    }

    /**
     * [lootDropped] for the player saved under [key]; one who has logged out gets the collection log's entry at their next
     * login and no notification.
     */
    fun lootDroppedFor(key: String, type: ObjType, count: Int) {
        val player = onlinePlayers.firstOrNull { it.saveKey == key && !it.loggedOut }
        if (player != null) lootDropped(player, type, count) else collectionLog.addLater(key, type.id, count)
    }

    /**
     * Rolls [npc]'s drops and puts them on its tile: the killer's alone for [GroundObjs.DROP_PRIVATE_TICKS], then
     * everyone's, gone after [GroundObjs.LOOT_DESPAWN_TICKS] (OSRS Wiki, Drop). With no killer, or one who has left,
     * they are everyone's from the start (guessed).
     */
    fun dropLoot(npc: Npc, killer: Player?) {
        // A Treasure Trails key step's key goes down with the loot, as the death animation ends.
        trails.fights.dropKey(npc, killer)
        // A Wilderness boss with group loot puts its own down, split by damage; Scurrius's goes to his most damage and
        // the rest apart. A Larran's key rolled on the kill still drops, each its credited player's alone (Codex review
        // on #1102).
        if (wildernessBosses.loot(npc) || scurriusLoot.loot(npc)) {
            LarransKeys.drops(this, npc, killer = null)
            // A Wilderness boss's looting bag too, its top damage dealer's (Codex review on #1105).
            val top = wildernessBosses.handledTop(npc)
            val mvp = top?.let { key -> onlinePlayers.firstOrNull { it.saveKey == key && !it.loggedOut } }
            for (bag in LootingBag.drops(this, npc, mvp)) {
                groundObjs.addPrivate(bag.type, bag.count, npc.x, npc.z, npc.level, top!!, GroundObjs.DROP_PRIVATE_TICKS, GroundObjs.LOOT_DESPAWN_TICKS)
                lootDroppedFor(top, bag.type, bag.count)
            }
            return
        }
        // Any other Wilderness boss's goes to whoever dealt it the most damage, not its last hit; everyone's for nobody.
        val solo = wildernessBosses.soloLooter(npc)
        val killer = if (solo != null) solo.key?.let { key -> onlinePlayers.firstOrNull { it.saveKey == key } } else killer
        // The revenants' shared table hangs on their combat level and the killer's skull (Wilderness step W5.3). A
        // superior's three rolls on its normal counterpart's table come after its own drops.
        val rolled = if (npc.type.id in osrsps.game.content.Revenants.IDS) {
            val ownsBag = killer != null && osrsps.game.content.RevenantDrops.ownsBag(this, killer)
            osrsps.game.content.RevenantDrops.roll(random, npc.type.id, npc.type.combatLevel, (killer?.skullTicks ?: 0) > 0, ownsBag) { objTypes[it] }
        } else {
            npcDrops[npc.type]?.roll(random).orEmpty() + slayer.superiors.extraDrops(npc, random).orEmpty() +
                osrsps.game.content.EvilChicken.extraDrops(this, npc, killer)
        } + extraDrops(npc, killer) + LarransKeys.drops(this, npc, killer) + LootingBag.drops(this, npc, killer)
        // A champion's scroll for a champion the killer has beaten doesn't drop.
        val drops = championsChallenge.filterDrops(killer, rolled)
        // A solo boss's drop stays its top damager's even if they log out as the body falls (exploit review round 40,
        // R40B-6), as group loot does; anyone else's goes public once its killer has left.
        val owner = if (solo != null) solo.key else killer?.takeIf { !it.loggedOut }?.saveKey
        val despawn = osrsps.game.content.KingBlackDragon.lootTicks(this, npc, GroundObjs.LOOT_DESPAWN_TICKS)
        val at = dropTiles[npc.type.id]?.invoke(npc, killer) ?: osrsps.map.Tile(npc.x, npc.z)
        for (rolled in drops) {
            // Every quest counts as done, X Marks the Spot included: a clue scroll comes as its scroll box, or not at all past the cap.
            val type = trails.dropFor(killer?.takeIf { !it.loggedOut }, rolled.type) ?: continue
            val drop = if (type === rolled.type) rolled else rolled.copy(type = type)
            if (owner != null) {
                groundObjs.addPrivate(drop.type, drop.count, at.x, at.z, npc.level, owner, GroundObjs.DROP_PRIVATE_TICKS, despawn)
                lootDroppedFor(owner, drop.type, drop.count)
            } else {
                groundObjs.addPublic(drop.type, drop.count, at.x, at.z, npc.level, despawn)
            }
        }
    }

    /**
     * Puts a fired arrow or bolt down under its target for [owner] alone for [GroundObjs.DROP_PRIVATE_TICKS], gone after
     * [GroundObjs.DROP_DESPAWN_TICKS]; everyone's from the start when they have left. Guessed: the Wiki gives no timers
     * for fired ammunition, so these are a drop's.
     */
    /** Drops [count] of [type] under [player], theirs alone at first, as an item dropped from the backpack is. */
    private fun dropUnder(player: Player, type: ObjType, count: Int) {
        val stacks = if (type.stackable) listOf(count) else List(count) { 1 }
        for (n in stacks) {
            groundObjs.addPrivate(type, n, player.x, player.z, player.level, player.saveKey, GroundObjs.DROP_PRIVATE_TICKS, GroundObjs.DROP_DESPAWN_TICKS)
        }
    }

    private fun dropAmmo(type: ObjType, x: Int, z: Int, level: Int, owner: Player) {
        // Lost in water: the Wiki's Duck page, for ducks off land, taken to hold on any floor that can't be walked on.
        if (collision[x, z, level] and CollisionFlag.FLOOR != 0) return
        if (owner.loggedOut) {
            groundObjs.addPublic(type, 1, x, z, level, GroundObjs.DROP_DESPAWN_TICKS)
        } else {
            groundObjs.addPrivate(type, 1, x, z, level, owner.saveKey, GroundObjs.DROP_PRIVATE_TICKS, GroundObjs.DROP_DESPAWN_TICKS)
        }
    }

    fun removeNpc(npc: Npc) {
        // Players walking to it give up in their next movement phase; see NpcInteractions.
        npcs.remove(npc)
        npcInteractions.removed(npc, players.asIterable())
        slayer.removed(npc)
        wildernessBosses.removed(npc)
        randomEvents.removed(npc)
        scurriusLoot.removed(npc)
        npc.avatar?.let(network.npcAvatarFactory::release)
        npc.avatar = null
    }

    /**
     * Takes [npc] out of sight and out of play while it stays in the world ([Npc.hidden]): no client is shown it
     * (RSProt's inaccessible avatar, as it has for an NPC waiting to respawn), players facing or fighting it stop, it
     * fights no one, and its tiles are free. Its fight ([osrsps.game.encounter.Encounters]), timers and hitpoints go
     * on. Returns false for one that is gone or hidden already.
     */
    fun hide(npc: Npc): Boolean {
        if (!npcs.hide(npc)) return false
        npc.target = null
        npc.attacker = null
        npc.holdTicks = 0
        npcInteractions.removed(npc, players.asIterable())
        npc.avatar?.setInaccessible(true)
        return true
    }

    /** Brings a hidden [npc] back where it stands, for every client in range to see and fight. See [hide]. */
    fun show(npc: Npc): Boolean {
        if (!npcs.show(npc)) return false
        npc.avatar?.setInaccessible(false)
        return true
    }

    /**
     * The player clicked a dialogue's "Click here to continue" or a chat menu option: [sub] is -1, or the option from 1.
     * See [Dialogues.resume]. A click while delayed is dropped, as other clicks are.
     */
    fun onResumePauseButton(player: Player, interfaceId: Int, componentId: Int, sub: Int) = act(player) {
        trades.interrupt(player)
        if (player.scripts.delayed) return@act
        if (!dialogues.resume(player, interfaceId, componentId, sub) && !WildernessDitch.toggle(player, interfaceId, componentId) &&
            !bankPinSettings.resume(player, interfaceId, componentId) &&
            !clans.reviewApplicant(player, interfaceId, componentId, sub) && !clans.clickBoard(player, interfaceId, componentId, sub)
        ) {
            logger.debug { "${player.username} continued $interfaceId:$componentId sub $sub, which nothing waits for" }
        }
    }

    /**
     * The player typed an amount into a prompt (resume_p_countdialog). A script waiting for it carries on now; with none
     * waiting (the prompt was closed) it does nothing. Dropped while delayed, as other clicks are.
     */
    /** The client picked [obj] in the chatbox's item search (resume_p_objdialog). */
    fun onResumeObj(player: Player, obj: Int) = act(player) {
        if (!grandExchangeScreen.chooseItem(player, obj) && !priceChecker.chooseItem(player, obj)) logger.debug { "${player.username} picked item $obj, which nothing waits for" }
    }

    fun onResumeCount(player: Player, count: Int) = act(player) {
        if (player.scripts.delayed) return@act
        if (!scripts.resumeCount(player, count)) logger.debug { "${player.username} entered $count, which nothing waits for" }
    }

    fun onResumeString(player: Player, text: String) = act(player) {
        if (player.scripts.delayed) return@act
        if (scripts.resumeString(player, text) || clans.typedOnBanned(player, text)) return@act
        logger.debug { "${player.username} typed text nothing waits for" }
    }

    /**
     * The player changed a chatbox tab's filter. Inferred: the tab's label changes only when the server sends the
     * filters back. They are saved and sent again at login; nothing filters chat on the server yet.
     */
    fun onChatFilters(player: Player, filters: ChatFilters) = act(player) {
        val old = player.chatFilters.private
        player.chatFilters = filters
        sendChatFilters(player)
        friendLists.privateFilterChanged(player, old)
    }

    /** The player added [name] to their friends list. Kept while dead: the death animation doesn't close the tab. */
    fun onFriendAdd(player: Player, name: String) = actWhileDead(player) {
        friendLists.add(player, name)
        friendChats.ownerFriendsChanged(player)
    }

    /** The player deleted [name] from their friends list, which their client has already done. Kept while dead. */
    fun onFriendDelete(player: Player, name: String) = actWhileDead(player) {
        friendLists.delete(player, name)
        friendChats.ownerFriendsChanged(player)
    }

    /** The player sent [name] a private message. Guessed: kept while dead, as the side panel's lists are. */
    fun onPrivateMessage(player: Player, name: String, text: String) = actWhileDead(player) { privateMessages.send(player, name, text) }

    /** The player added [name] to their ignore list. Kept while dead, as friends are. */
    fun onIgnoreAdd(player: Player, name: String) = actWhileDead(player) { ignoreLists.add(player, name) }

    /** The player deleted [name] from their ignore list, which their client has already done. Kept while dead, as friends are. */
    fun onIgnoreDelete(player: Player, name: String) = actWhileDead(player) { ignoreLists.delete(player, name) }

    /**
     * The display name of the account [name] is: the player's if they are here, else the one in their save. Null when
     * there is no such account, or no save to tell.
     */
    internal fun accountName(name: String): String? {
        val key = SaveStore.saveKey(name) ?: return null
        findPlayer(key)?.let { return it.username }
        val text = unwritten[key] ?: try {
            saves.read(key)
        } catch (e: Exception) {
            logger.error(e) { "Couldn't read the save for $key" }
            null
        } ?: return null
        return PlayerSave.usernameIn(text) ?: name.trim()
    }

    /**
     * The owner of a friends chat channel called by [name]: from them if they are here, else from their save. Null when
     * there is no such account.
     */
    private fun channelOwner(name: String): FriendChats.ChannelOwner? {
        val key = SaveStore.saveKey(name) ?: return null
        findPlayer(key)?.let { return FriendChats.ChannelOwner(it.username, it.friendsChat, it.friends.toList()) }
        val text = unwritten[key] ?: try {
            saves.read(key)
        } catch (e: Exception) {
            logger.error(e) { "Couldn't read the save for $key" }
            null
        } ?: return null
        val save = try {
            PlayerSave.fromJson(text)
        } catch (e: IllegalArgumentException) {
            logger.error(e) { "The save for $key can't be read" }
            return null
        }
        return FriendChats.ChannelOwner(PlayerSave.usernameIn(text) ?: name.trim(), save.friendsChat, save.friends)
    }

    private fun sendChatFilters(player: Player) {
        val filters = player.chatFilters
        player.session.queue(ChatFilterSettings(filters.public, filters.trade))
        player.session.queue(ChatFilterSettingsPrivateChat(filters.private))
    }

    /** The client closed its modal: Esc, or a close button. */
    fun onCloseModal(player: Player) = act(player) { scripts.interrupt(player) }

    fun interfaceExists(interfaceId: Int): Boolean = interfaceIds?.contains(interfaceId) ?: (interfaceId >= 0)

    fun openModal(player: Player, slot: FrameSlot, interfaceId: Int) = interfaces.openModal(player, slot, interfaceId)

    /**
     * A poll booth's ballot ([PollBooths]): opened in the floater, which holds one window, so All Settings closes by its
     * own path first (as for the world map orb); then the empty poll history.
     */
    fun openBallot(player: Player) {
        allSettings.close(player)
        interfaces.openFloater(player, PollBooths.BALLOT)
        interfaces.runClientScript(player, PollBooths.SCRIPT_LIST_BUILD, PollBooths.emptyHistory(PollBooths.thisYear()))
    }

    private fun move(player: Player) {
        val result = movement.process(player)
        if (result != MoveResult.NONE) player.lastMoveTick = tick
        // A teleport earlier in the tick leaves the trail where the player now stands, so the hooks still see the step
        // (round 61: a walk the tick of a put-back stepped onto an arena trap unjumped); one after the walk doesn't.
        if (result != MoveResult.NONE && player.stepTrail.lastOrNull() == Tile(player.x, player.z)) for (hook in stepHooks) hook(player, player.stepTrail)
        val extendedInfo = player.infos.playerInfo.avatar.extendedInfo
        val speed = when (result) {
            MoveResult.NONE -> null
            MoveResult.WALKED -> MOVE_SPEED_WALK
            MoveResult.RAN -> MOVE_SPEED_RUN
        }
        if (player.teleported) {
            finishTeleport(player)
        } else if (speed != null && speed != moveSpeed(player)) {
            // Inferred: a tick moved at a speed other than the orb's (ctrl-click, the last odd tile of a run) is sent
            // as a one-tick temporary speed so the client animates it right.
            extendedInfo.setTempMoveSpeed(speed)
        }
        sendRunState(player)
        rebuildIfNeeded(player)
    }

    /**
     * A teleport is sent as the one-tick teleport speed so the client jumps instead of walking there, and the old route's
     * flag is cleared. Clearing the flag is guessed, not checked against live.
     */
    private fun finishTeleport(player: Player) {
        player.infos.playerInfo.avatar.extendedInfo.setTempMoveSpeed(MOVE_SPEED_TELEPORT)
        player.session.queue(SetMapFlagV2.RESET)
        player.teleported = false
    }

    private fun moveSpeed(player: Player) = if (player.runEnabled) MOVE_SPEED_RUN else MOVE_SPEED_WALK

    /**
     * Works out what [player] carries for this tick's run energy, and their graceful bonus, and tells the client when the whole kilograms change
     * (UPDATE_RUNWEIGHT, which the Equipment Stats screen and RuneLite show). Inferred: live sends it on a change only.
     */
    private fun sendWeight(player: Player) {
        player.weightGrams = itemWeights.total(player)
        player.restoreBonusPercent = graceful.restorePercent(player)
        val kilograms = ItemWeights.kilograms(player.weightGrams)
        if (kilograms != player.sentWeight) {
            player.session.queue(UpdateRunWeight(kilograms))
            player.sentWeight = kilograms
        }
    }

    /** Sends the move speed that goes with the run orb, and the run energy, when they change. The orb is a varp. */
    private fun sendRunState(player: Player) {
        if (player.runEnabled != player.sentRunEnabled) {
            player.infos.playerInfo.avatar.extendedInfo.setMoveSpeed(moveSpeed(player))
            player.sentRunEnabled = player.runEnabled
        }
        if (player.runEnergy != player.sentRunEnergy) {
            player.session.queue(UpdateRunEnergy(player.runEnergy))
            player.sentRunEnergy = player.runEnergy
        }
    }

    /**
     * Turns the player to whoever they follow, and stops turning them once they don't, when that changes. Walk mode 0:
     * they look where they walk and turn back to the target once they stop. Inferred from RSProt's docs and RSMod, not
     * checked against live. Only in the movement phase: a face set later in the cycle (a loc's) must not be undone.
     */
    private fun sendFace(player: Player) = follows.updateFace(player) { target ->
        val extendedInfo = player.infos.playerInfo.avatar.extendedInfo
        if (target == null) {
            extendedInfo.resetFacing()
        } else {
            extendedInfo.setFacePlayer(target.index, false, 0, Follows.angle(player.x, player.z, target.x, target.z))
        }
    }

    /**
     * Sends the varps that changed this tick. Varps start at 0 on both sides at login, so only changes are sent; live
     * may also send zeros at login, which isn't checked.
     */
    private fun sendVars(player: Player) {
        player.vars.flush { varp, value ->
            // Same split as the client's two packets: a value that fits a signed byte goes in the small one.
            player.session.queue(if (value in Byte.MIN_VALUE..Byte.MAX_VALUE) VarpSmall(varp, value) else VarpLarge(varp, value))
        }
    }

    /**
     * Sends the skills that changed this cycle, and the combat level over player info when it changes. Every skill is
     * sent on the first cycle, as the client starts them all at 0.
     */
    private fun sendStats(player: Player) {
        player.skills.flush { skill, currentLevel, xp ->
            // Guessed: the invisible boost is the current level unless something hides a boost, which nothing does yet.
            player.session.queue(UpdateStatV2(skill.id, currentLevel, currentLevel, xp))
        }
        val combatLevel = player.skills.combatLevel
        if (combatLevel != player.sentCombatLevel) {
            player.infos.playerInfo.avatar.extendedInfo.setCombatLevel(combatLevel)
            player.sentCombatLevel = combatLevel
        }
    }

    /**
     * Sends the animation, spotanims, sound effects and jingle set on [player] this cycle: the first two through player
     * info for everyone who sees them, the rest to the player. Also on paused cycles, so a ::anim typed while paused
     * plays straight away.
     */
    private fun sendEffects(player: Player) {
        val extendedInfo = player.infos.playerInfo.avatar.extendedInfo
        player.effects.flush(
            anim = { extendedInfo.setSequence(it.id, it.delay) },
            spotanim = { slot, spot -> extendedInfo.setSpotAnim(slot, spot.id, spot.delay, spot.height) },
            sound = { player.session.queue(SynthSound(it.id, it.loops, it.delay)) },
            // The length is no longer read by the client (RSProt's MidiJingle), so it is left at 0.
            jingle = { player.session.queue(MidiJingle(it)) },
            hit = { extendedInfo.addHitMark(it.source, it.selfType, it.sourceType, it.otherType, it.value, it.delay) },
            headBar = { extendedInfo.addHeadBar(it.source, it.type, it.type, it.fill) },
            // The client takes the tiles as deltas from the player's tile in this same update (RSProt's setExactMove).
            exactMove = {
                extendedInfo.setExactMove(
                    it.fromX - player.x, it.fromZ - player.z, it.startCycles, it.toX - player.x, it.toZ - player.z, it.endCycles, it.angle,
                )
            },
            say = { extendedInfo.setSay(it) },
        )
    }

    /** Sends an NPC's animation, hitsplats, health bars and overhead text through its avatar; see [NpcEffects]. */
    private fun sendNpcEffects(npc: Npc) {
        val extendedInfo = npc.avatar?.extendedInfo
        npc.effects.flush(
            anim = { extendedInfo?.setSequence(it.id, it.delay) },
            hit = { extendedInfo?.addHitMark(it.source, it.selfType, it.otherType, it.value, it.delay) },
            headBar = { extendedInfo?.addHeadBar(it.source, it.type, it.type, it.fill) },
            spotanim = { extendedInfo?.setSpotAnim(it.slot, it.id, it.delay, it.height) },
            say = { extendedInfo?.setSay(it) },
        )
    }

    /**
     * Rebuilds the client's 104x104 build area around the player once they come within 16 tiles of its edge.
     * The 16-tile margin is inferred from the client's scene size, not measured on live.
     */
    private fun rebuildIfNeeded(player: Player) {
        val originX = (player.buildAreaZoneX - 6) shl 3
        val originZ = (player.buildAreaZoneZ - 6) shl 3
        val localX = player.x - originX
        val localZ = player.z - originZ
        if (localX in REBUILD_MARGIN until BUILD_AREA_SIZE - REBUILD_MARGIN &&
            localZ in REBUILD_MARGIN until BUILD_AREA_SIZE - REBUILD_MARGIN &&
            instances.at(player.x, player.z) === player.buildAreaInstance
        ) return
        rebuild(player)
    }

    /**
     * Centres [player]'s build area on them and tells the client: a REBUILD_NORMAL out in the world, or in an instance a
     * REBUILD_REGION naming the map zone each of its zones copies ([Instances.referenceZone]). Also when they go into or
     * out of an instance, however short the step.
     */
    private fun rebuild(player: Player) {
        player.buildAreaZoneX = player.x shr 3
        player.buildAreaZoneZ = player.z shr 3
        player.infos.updateRootBuildAreaCenteredOnPlayer(player.x, player.z)
        val instance = instances.at(player.x, player.z)
        player.buildAreaInstance = instance
        if (instance == null) {
            player.session.queue(RebuildNormalV2(player.buildAreaZoneX, player.buildAreaZoneZ, -1))
        } else {
            // Guessed: reload, so the client draws the region again even where its zones look the same as before.
            player.session.queue(RebuildRegionV2(player.buildAreaZoneX, player.buildAreaZoneZ, true, instances::referenceZone))
        }
        // Guessed safe rather than checked: the client may carry zones that stay in view across a rebuild, but sending
        // them all again in full is right either way. The ground items and loc changes a reconnect missed go again too.
        player.zoneView.reset()
    }

    /** Sends everyone in [instance] its zones again: for a part of it laid anew ([Instances.replace]). */
    fun redrawInstance(instance: Instance) {
        for (player in players) if (player != null && instance.contains(player.x, player.z)) rebuild(player)
    }

    /**
     * Ends each instance nobody is in any more, with everything in it: NPCs, objs and loc changes. A player whose
     * connection dropped still counts until they are removed, so a reconnect finds it.
     */
    private fun endEmptyInstances() {
        if (instances.all.isEmpty()) return
        for (instance in instances.all.toList()) {
            if (players.any { it != null && instance.contains(it.x, it.z) }) continue
            endInstance(instance)
        }
    }

    /** Ends [instance] now, with everything in it. Anyone still inside is first sent to its exit. */
    fun endInstance(instance: Instance) {
        for (player in players) {
            if (player != null && instance.contains(player.x, player.z)) teleport(player, instance.exitX, instance.exitZ, instance.exitLevel)
        }
        // A grave in it goes to the exit, so what its owner lost can still be taken back. Guessed.
        deaths.moveGraves({ instance.contains(it.x, it.z) }, instance.exitX, instance.exitZ, instance.exitLevel)
        for (npc in npcs.all.toList()) if (instance.contains(npc.x, npc.z)) removeNpc(npc)
        // Nothing that was due there later comes back into the block, which the next instance may have by then.
        meleeCombat.forgetArea(instance::contains)
        rangedCombat.forgetArea(instance::contains)
        firemaking.forgetArea(instance::contains)
        hunter.traps.forgetArea(instance::contains)
        // A zone further each way, into the free square round the block: a door or gate on its edge opens onto the tile
        // beyond.
        val fromX = instance.baseX - ZoneKey.SIZE
        val fromZ = instance.baseZ - ZoneKey.SIZE
        val toX = instance.maxX + ZoneKey.SIZE
        val toZ = instance.maxZ + ZoneKey.SIZE
        groundObjs.forgetArea(fromX, fromZ, toX, toZ)
        locs.forgetArea(fromX, fromZ, toX, toZ)
        zones.forgetArea(fromX shr 3, fromZ shr 3, toX shr 3, toZ shr 3)
        instances.destroy(instance)
        logger.info { "Ended $instance" }
    }

    private fun sendInfo(player: Player, tickEnd: Boolean) {
        val session = player.session
        val packets = player.infos.getPackets().rootWorldInfoPackets
        session.queue(packets.activeWorld)
        session.queue(packets.npcUpdateOrigin)
        packets.worldEntityInfo.onSuccess(session::queue).onFailure { logger.error(it) { "World entity info failed for ${player.username}" } }
        packets.playerInfo.onSuccess(session::queue).onFailure { logger.error(it) { "Player info failed for ${player.username}" } }
        val npcInfo = packets.npcInfo
        if (npcInfo.isEmpty()) npcInfo.safeReleaseOrThrow() else npcInfo.onSuccess(session::queue)
        // After the infos, as RSProt's guide orders them. Also on paused cycles, so a ::gfx typed while paused shows.
        zones.update(player, session::queue)
        // Live closes every tick with ServerTickEnd, and RuneLite fires its GameTick (and replays deferred events such
        // as VarbitChanged) only on it, so without it the client never sees a tick. A paused cycle is not a tick.
        if (tickEnd) session.queue(ServerTickEnd)
        if (player.logoutRequested && !player.logoutForced && inCombat(player)) {
            // Hit later in the tick that the button was clicked in: the NPC phase comes after input.
            player.logoutRequested = false
            player.message(textFor(player)[GameLines.CANT_LOG_OUT])
        }
        // A request made in the tick a delay began waits for the delay to end, so the move finishes first (R12B-1).
        if (player.logoutForced || (player.logoutRequested && !player.scripts.delayed)) {
            // Sends the client back to the login screen. requestClose flushes and drops our disconnection hook, so
            // the player is removed on the next tick by hand.
            session.queue(Logout)
            session.requestClose()
            player.loggedOut = true
            return
        }
        session.flush()
    }

    /**
     * The prayer orb's Setup: the quick prayer setup in the prayer book's place, its prayers (one client-made child per
     * bit, laid out by its onload script quickprayer_init) clickable, and the prayer tab shown. As RSMod opens it.
     */
    private fun openQuickPrayerSetup(player: Player) {
        interfaces.openSide(player, FrameSlot.SIDE5, Prayers.QUICKPRAYER)
        interfaces.setEvents(player, Prayers.QUICKPRAYER, Prayers.QUICKPRAYER_BUTTONS, 0, Prayers.ALL_BITS.countOneBits() - 1, Interfaces.IF_EVENT_OP1)
        interfaces.switchSideTab(player, GameFrame.SIDE_TAB_PRAYER)
    }

    /** A click in the quick prayer setup: a prayer, by its bit, or Done, which puts the prayer book back. */
    private fun clickQuickPrayerSetup(player: Player, component: Int, sub: Int): Boolean = when (component) {
        Prayers.QUICKPRAYER_BUTTONS -> prayers.selectQuick(player, sub)
        Prayers.QUICKPRAYER_CLOSE -> {
            interfaces.openSide(player, FrameSlot.SIDE5, Prayers.PRAYERBOOK)
            true
        }
        else -> false
    }

    /** The friends chat panel's Setup: the setup screen, as the owner's settings are, with its options clickable. */
    private fun openFriendsChatSetup(player: Player) {
        interfaces.openModal(player, FrameSlot.MAINMODAL, FriendChats.SETUP)
        friendChats.showSetup(player)
        interfaces.setEvents(player, FriendChats.SETUP, FriendChats.SETUP_PREFIX, -1, -1, Interfaces.IF_EVENT_OP1 or Interfaces.IF_EVENT_OP2)
        // Ops 1 to 9 on who may enter and talk, 4 to 9 on who may kick (chatchannel_setup's transmitop lists).
        interfaces.setEvents(player, FriendChats.SETUP, FriendChats.SETUP_ENTER, -1, -1, OPS_1_TO_9)
        interfaces.setEvents(player, FriendChats.SETUP, FriendChats.SETUP_TALK, -1, -1, OPS_1_TO_9)
        interfaces.setEvents(player, FriendChats.SETUP, FriendChats.SETUP_KICK, -1, -1, OPS_1_TO_9 and 0b1_1111_1000)
    }

    /** Whether [player] was hit within the last [LOGOUT_COMBAT_TICKS], so can't log out. */
    internal fun inCombat(player: Player): Boolean =
        (player.attackedTick >= 0 && tick - player.attackedTick < LOGOUT_COMBAT_TICKS) ||
            (player.attackedByPlayerTick >= 0 && tick - player.attackedByPlayerTick < LOGOUT_COMBAT_TICKS) ||
            // A player's swing still on its way counts already, so processing order can't let them log out from under it.
            pvpCombat.incoming(player)

    /** Whether a player hit [player] within the last [LOGOUT_COMBAT_TICKS], or a player's hit is on its way to them. */
    private fun inPvpCombat(player: Player): Boolean =
        (player.attackedByPlayerTick >= 0 && tick - player.attackedByPlayerTick < LOGOUT_COMBAT_TICKS) || pvpCombat.incoming(player)

    /** Saves and removes a player who logged out or whose wait for a reconnect is over. */
    /**
     * Bounty Hunter's states of players who logged out with a timer or the penalty still running, by save key: a relog
     * no longer clears a skip penalty, the half-points kill, the skip window or exclusion, or a post-kill cooldown
     * (exploit review round 71, R71B-2). Kept for this run of the server only; ones run out are dropped as others go in.
     */
    internal val keptBounty = HashMap<String, osrsps.game.content.BountyState>()

    /** Keeps [player]'s Bounty Hunter state for their next login, if anything in it still runs. */
    internal fun keepBounty(player: Player) {
        keptBounty.values.removeIf { !it.running(tick) }
        if (player.bounty.running(tick)) keptBounty[player.saveKey] = player.bounty
    }

    private fun remove(player: Player) {
        try {
            // Nobody is saved dead: a leaver's death finishes now, grave and all.
            if (player.dead) deaths.respawn(player)
            // Down in a raid, leaving counts as a death (RAID-2), also when the death just finished put them down.
            archiveRaids.leaving(player)
            // After the death above, so a run's death is paid before the save.
            fightCaves.leaving(player)
            inferno.leaving(player)
            trades.leave(player)
            keepBounty(player)
            // Once a trade's offer is back in the backpack: saved at the instance's exit, out of any raid run, so its
            // supplies stay in it (R26A-1; Codex review on #636).
            archiveRaids.settleSupplies(player)
            houses.leaving(player)
            thieving.forgive(player)
            friendChats.logout(player)
            clans.logout(player)
            parties.logout(player)
            reports.forget(player)
            swampCavesHazards.forget(player)
            caveGoblins.forget(player)
            wallBeasts.forget(player)
            pvpCombat.forget(player)
            canoes.forget(player)
            clanHallFurniture.forget(player)
            fairyRings.forget(player)
            balloons.forget(player)
            makeoverScreen.forget(player)
            hunter.tracking.loggedOut(player)
            randomEvents.leaving(player)
            ratPits.logout(player)
            cats.logout(player)
            npcs.forget(player, scripts::busy)
            save(player)
        } finally {
            // Whatever failed above, the slot is freed, or the removal would fail again every cycle.
            players[player.index] = null
            freedSlots[player.index] = cycles
            network.infoProtocols.dealloc(player.infos)
            player.session.clear()
        }
        // Once they are out of the world, so they show as offline.
        try {
            friendLists.changed(player)
        } catch (e: Exception) {
            logger.error(e) { "Couldn't tell ${player.username}'s friends they left" }
        }
        logger.info { "${player.username} logged out" + if (player.loggedOut) "" else " (connection lost)" }
    }

    companion object {
        const val TICK_MILLIS = 600L
        const val MAX_PLAYERS = 2048

        /** Levels are 0 to 3, and x and z 0 to 16383 (the client's 14 bits). */
        const val LEVELS = 4
        const val MAP_SIZE = 1 shl 14

        /** The logout tab and its "Click here to logout" button, logout:logout. */
        const val LOGOUT_TAB = 182
        const val LOGOUT_BUTTON = 8

        /** Every interface and component id above with its gameval name in the rev 242 cache, for [osrsps.cache.GameFrameCheck]. */
        val CACHE_NAMES: Map<Int, Pair<String, Map<Int, String>>>
            get() = mapOf(
                LOGOUT_TAB to ("logout" to mapOf(LOGOUT_BUTTON to "logout")),
            )

        /** The logout button does nothing until this many ticks after the player was last hit (OSRS Wiki, Logout button). */
        const val LOGOUT_COMBAT_TICKS = 16L

        /**
         * How long a player whose connection dropped stays in the world for the client to reconnect: 60 s, the
         * wiki's "60 second timer before the game forcibly logs you out after an unexpected disconnection" (Logout
         * button). The wiki gives it for combat; using it outside combat too is inferred.
         */
        const val LINGER_TICKS = 100L

        /** 3 minutes of cycles. */
        const val AUTOSAVE_CYCLES = 300L

        /** IF_SETEVENTS ops 1 to 9: bits 0 to 8. */
        const val OPS_1_TO_9 = 0b1_1111_1111

        /** How long the game may go without ending a cycle before [isUp] calls it down: 10 s. Our own figure. */
        const val STALL_MILLIS = 10_000L

        /** How long an emptied slot is kept from logins while others are free: 10 cycles (6 s). Guessed. */
        const val SLOT_HOLD_CYCLES = 10L

        /**
         * Logins at most waiting on a password check; more are refused with "too many login attempts". At tens of ms a
         * hash, 32 is a second or two of work. Our own figure.
         */
        const val MAX_AUTH_WAITING = 32

        /** Guessed bound on clicks held per player while paused, so a long pause can't pile them up without end. */
        const val MAX_HELD_ACTIONS = 50

        const val MOVE_SPEED_WALK = 1
        const val MOVE_SPEED_RUN = 2
        const val MOVE_SPEED_TELEPORT = 127

        /** option_run: the run orb's on/off state. */
        const val VARP_RUN = 173

        const val BUILD_AREA_SIZE = 104
        const val REBUILD_MARGIN = 16

        // Lumbridge castle courtyard.
        const val SPAWN_X = 3222
        const val SPAWN_Z = 3218
        const val SPAWN_LEVEL = 0

        /** OBJECT_EXAMINE in RuneLite's ChatMessageType. */
        const val CHATTYPE_OBJEXAMINE = 29
        /** RuneLite's ChatMessageType.NPC_EXAMINE. */
        const val CHATTYPE_NPC_EXAMINE = 28

        /** has_displayname_transmitter in RuneLite's VarbitID. */
        const val VARBIT_HAS_DISPLAYNAME = 8119

        /** inside_wilderness (5963): 1 while the player is inside the Wilderness. */
        const val VARBIT_INSIDE_WILDERNESS = 5963

        /** wildy_hub_buffer (10530): 1 inside Ferox Enclave, where the Wilderness overlay shows "Level: --". */
        const val VARBIT_WILDY_HUB_BUFFER = 10530

    }
}

/** The player's real address: with a relay's PROXY header, the one it names, else the connection's own. */
private val GameLoginResponseHandler<*>.address: String get() = ctx.hostAddress()
