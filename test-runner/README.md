# Test Runner (RuneLite plugin)

Runs scripted tests in our test client against our own server and writes a pass/fail result per script, so a
repeatable check needs nobody watching the screen. A script says what to do (send `::tele`, walk to a tile, Talk-to an
NPC, continue a dialogue) and what should then be true (where the player stands, what the dialogue says, which chat
message arrived). Every step has a timeout.

It acts through RuneLite's client API: each click is the menu entry a real click would make, so the client sends the
same packets. Nothing is matched on pixels.

## Only our server, only test accounts

The plugin clicks for you. That is botting on Jagex's worlds, so:

- It is only ever sideloaded into the RSProx test client pointed at OSRSPS. It is not for the Plugin Hub or any other
  RuneLite.
- A script names its `account`, and only runs while that account is logged in. The account must also be in the
  plugin's **Test accounts** setting (default `test, test2`). Never add a real Jagex account there.

## Headless: no RuneLite, no VM

The same scripts play without RuneLite: `./gradlew headlessScripts` starts our server in-process on the live 242 cache
(OpenRS2 2757, fetched once into `build/headless/data`) and plays every example through the headless test client
(`src/test/kotlin/osrsps/testrunner`, `HeadlessGame` standing in for `ClientGame`). As the nightly did: the account is
put back before each script, a failure is played once more (a pass then is flaky), and the results and `summary.json`
go to `build/headless/results`. `-Pscripts=hans-demo.json,lumbridge-bank.json` plays some; `-PheadlessTickMs=300` plays
faster than live's 600 ms ticks. Fresh accounts start in the fixed frame there, as the VMs' clients were.

CI plays them too (`.github/workflows/headless.yml`): a pull request that changes scripts here plays the ones it changed
(the `changed` check), and every night at 04:00 UTC every script is played in six parts. The night's `nightly` job lists
what failed in its summary and keeps one `summary.json`, in the VM nightly's format, as the artifact `headless-summary`;
"Run workflow" on the Actions page starts the same run by hand.

A two-player pair (`x-test.json` with `x-test2.json`) plays as two headless clients at once, whichever half is asked for,
each half with its own result; a failed half plays the pair again. Other players are found by the name in their
appearance, and chat (public, private, friends chat and clan) reaches `assertMessage` as the plugin hands it on.

What only the real client does is stood in for where a script needs it: the friend and ignore lists' Add and Delete
prompts, the private message and Join Chat prompts (client scripts 107 and 111), and Kick guest, Ban guest and Unban on
the clan lists. Any other client script, `mouseClick`, `typeText` or text an interface has only in the cache fails saying
so. Animations, graphics, hitsplats, health bars and the player's model are read from the server's player and NPC info,
as the client reads them.

## Installing

RSProx starts its RuneLite in developer mode with the RuneLite folder `C:\RSPS\.rlcustom`, and developer mode loads every
jar in `sideloaded-plugins` at startup.

1. Fetch `test-runner-jar` with `powershell -ExecutionPolicy Bypass -File C:\RSPS\bin\repo-fetch.ps1 -Artifact test-runner-jar -OutFile C:\RSPS\downloads\test-runner-jar.zip` and unzip it
   (it takes only this repository's own `main` builds; an artifact picked by hand from the Actions page could be a fork pull request's, and developer mode runs whatever jar is in `sideloaded-plugins`, exploit review R54C-1).
2. Copy `test-runner-<version>.jar` to `C:\RSPS\.rlcustom\sideloaded-plugins\` (remove an older test-runner jar).
3. Start `C:\RSPS\RSProx.cmd`. **OSRSPS Test Runner** is on by default; its folders are created on first start.

## Logging in

Nobody needs to type a password. While the client is on the login screen, the plugin logs in the **Auto login
account** (default `test`, empty turns it off) with the **Auto login password** (default `test`). The server's first login
claims a name with its password, and on 214 the test accounts are admins, so set a private password here (never a real
one) before anyone else can reach the server. The account must be one of the **Test accounts**. It
waits 3 s after the login screen shows, retries every 15 s, and stops after 5 tries in a row until a login succeeds or
the plugin restarts.

A second client on the same machine runs the plugin too. To log another account in on it, just start typing: a key
pressed on the login screen, a name other than the one auto login typed found in the login box (a logout since
included), or a login under another name tells the plugin a person is at that client, and auto login leaves it alone
until the plugin restarts.

So starting `C:\RSPS\RSProx.cmd` (or its scheduled task) is enough: the client logs in, runs every `runOnLogin`
script, and then any script dropped into the tests folder.

RSProx itself still waits for a click on **Launch Session**. [`launch\`](launch/README.md) has an `RSProx.cmd` that
clicks it, and `start-client.ps1`, which (re)starts the client and waits until it is logged in.

## Running a script

Scripts are `*.json` files in `C:\RSPS\.rlcustom\tests\`. A script runs:

- when it is copied into that folder or changed there (setting **Run dropped scripts**). Files already there when the
  client starts don't run; save one again to rerun it.
- after each login, when the script has `"runOnLogin": true` (setting **Run login scripts**).

Scripts run one at a time, in the order they were found. A script waits for a login before any step but
`waitForLogin`. The chatbox says when a script starts and how it ended.

To run many and get one table of results, `run-scripts.ps1` writes them into the tests folder one at a time, each once
the last one's result is in, and prints each script's result, steps passed, time and failure:

```powershell
.\test-runner\run-scripts.ps1 .\test-runner\examples          # every example, by file name
.\test-runner\run-scripts.ps1 .\test-runner\examples\castle-talk-cook.json .\test-runner\examples\hans-demo.json
```

It exits with 0 only when every script passed. Every example says `"account": "test"`; on a client logged in as another test account (VM 217 is `test2`),
add `-Account test2` and each copy dropped into the tests folder says that instead, while the files in git stay as
they are. Scripts written for another account (the second half of a two-player pair) are left as written. Where Windows won't run scripts, start it with
`powershell -ExecutionPolicy Bypass -File .\test-runner\run-scripts.ps1 ...`, which allows it for that one run only.

```powershell
Copy-Item .\test-runner\examples\hans-demo.json C:\RSPS\.rlcustom\tests\
Get-Content C:\RSPS\.rlcustom\test-results\hans-demo.json
```

`hans-demo.json` first sends `::keys on`, so Hans says each line's key (`[hans.greeting]`) instead of the words in the
server's `data/dialogue.txt`, and the script passes whether or not that file has his words. Scripts in git check keys,
never words: the words are Jagex's and stay out of git (see the main README's Dialogue words).

(0.27.0) A script that leaves `::keys` on gets a `::keys off` from the runner once it ends, pass or fail, before the
next script starts, and after a failure's screenshot. A `::keys` step that failed counts as on. It goes only to the
script's own account while that is logged in and still a test account, waits through region loads, is in no result,
and is dropped after 10 seconds or a fresh login (a login starts with keys off). A test client someone is watching
between scripts then shows the words a player sees, not `[key]`.

`examples\` also has the Lumbridge Castle checks. They need runner 0.4.2 or later (`locOption` came in 0.3.0;
`takeItem`, `assertInventory`, `finishDialogue` and Examine in 0.4.0; `assertLoc` in 0.4.2). The combat checks
(`combat-attack-man.json`) need 0.5.0, which brought `assertHitsplat`, `assertNpcHealth`, `assertStat`,
`assertGroundItem` and `assertAnimation`; `combat-die-grave.json` needs 0.6.1 (`assertInterface`, and `clickWidget` from 0.6.0). `combat-harlan.json` needs 0.6.3, which reads and continues the two-item box (objectbox_double). `combat-raid-bows.json`
(the twisted bow, and the Venator bow's bounce in a zone `::multi` makes multi-way) needs 0.5.0. `combat-blowpipe.json` (charged with `::blowpipe`, shot, checked worn, then taken off and uncharged) needs 0.6.0 for `wornOption`. `combat-bolt-effects.json` (emerald bolts (e) from a rune crossbow at a giant frog spawned east of the castle on 1000 hitpoints, Magical Poison's graphic on it and the frog poisoned at 5, read off `::npcs`) needs 0.7.0 for `assertSpotanim`. `combat-thrown.json` (three rune knives thrown at a giant frog spawned east of the castle on 1000 hitpoints, under `::god`, from the weapon slot, their animation and launch graphic, the empty slot and a knife on the floor, then a light ballista firing rune javelins and refusing rune bolts, with `::keys on`) needs 0.7.0 for `assertSpotanim` (and `assertGroundItem`). `combat-chinchompa.json` (black chinchompas thrown at a man, and their blast catching the man beside him in a `::multi` zone) needs 0.5.0. `combat-magic-strike.json` (Fire Strike from the spellbook on a man: its animation, graphics, runes and XP, the refusals for too low a level and too few runes, and a staff of fire standing in for the fire runes) needs 0.7.0 for `castOnNpc` and `assertSpotanim`. `combat-magic-autocast.json` (Wind Strike picked for autocast on the combat tab with a staff of fire, a man fought from one Attack click, defensive autocast's Defence XP, and a style button turning autocast off) needs 0.7.0 for `assertSpotanim`. `combat-magic-weakness.json` (the courtyard imp's 10% water weakness raising autocast Water Bolt's max hit from 10 to 11 in `::combat`, then the bolt cast on the imp) needs 0.7.0 for `assertSpotanim`. `combat-magic-bind.json` (Bind holding a man where he stands, a second Bind refused while he is held, and the immunity after, read off `::npcs`) needs 0.7.0 for `castOnNpc` and `assertSpotanim`. `combat-magic-ice.json` (Ice Barrage from the Ancient book, switched to with `::spellbook`, on one of two imps spawned side by side in a `::multi` zone, both frozen, read off `::npcs`) needs 0.7.0 for `castOnNpc` and `assertSpotanim`. `combat-magic-shadow.json` (Tumeken's shadow charged with `::shadow`, checked, wielded, its own spell cast on a man from one Attack click with a charge a cast and no runes, then taken off and uncharged for the runes back) needs 0.7.0 for `assertSpotanim`. `magic-bolt-enchant.json` (Enchant Crossbow Bolt cast from the magic tab with no bolts refused, then 20 opal bolts enchanted in two casts from the Make-X box, its animation and graphic, and the cosmic and air runes taken, with `::keys on`) needs 0.7.0 for `assertSpotanim` (and `clickWidget` with `op`, `assertInterface`). `magic-alchemy.json` (High Level Alchemy refused on coins, then cast on a rune scimitar through the valuable-item warning for 15,360 coins, its animation, graphic and runes, and Low Level Alchemy on a bucket going for no coins, with `::keys on`) needs 0.29.0 for `castOnItem`. `magic-jewellery-enchant.json` (Lvl-1 Enchant refusing a ruby ring, then turning two sapphire rings into rings of recoil, the second on its own 7 ticks later, and Lvl-5 Enchant turning a dragonstone amulet into an amulet of glory, with `::keys on`) needs 0.29.0 for `castOnItem`. `magic-jewellery-teleports.json` (a ring of dueling rubbed to Castle Wars, a worn amulet of glory's last charge to Edgeville leaving it uncharged, and a skills necklace's second page and back to the Fishing Guild, with `::keys on`) needs 0.6.0 for `wornOption`. `magic-jewellery-teleports-2.json` (a necklace of passage crumbling away at The Outpost, a digsite pendant to the Digsite, a ring of returning straight back to Lumbridge, and a burning amulet's Wilderness warning refused, then accepted to the Chaos Temple, with `::keys on`) needs no step newer than 0.5.0. `magic-jewellery-effects.json` (a phoenix necklace, a necklace of faith and a ring of life each saving the player from `::hit n me`, with `::keys on`) needs 0.6.0 for `assertEquipment`. `magic-jewellery-skilling.json` (a ring of forging smelting five iron ores into five bars at Lumbridge's furnace with its Check before and after, and a bracelet of clay mining soft clay at Rimmington mine, with `::keys on`) needs 0.6.0 for `wornOption`. `magic-bones-to-fruit.json` (Bones to Bananas cast from the magic tab refused with no bones and with only dragon bones, then turning bones and big bones into five bananas with its animation and graphic, and Bones to Peaches refused at level 15 and cast at 60, with `::keys on`) needs 0.7.0 for `assertSpotanim` (and `clickWidget` with `op`). `magic-telekinetic-grab.json` (Telekinetic Grab cast on coins put down 8 tiles east of Lumbridge's spawn, the stack coming to the player where they stand with its animation and graphic, then on logs 14 tiles off, walked into range first, with `::keys on`) needs 0.30.0 for `castOnGroundItem`. `magic-superheat.json` (Superheat Item refused on coal, then cast on iron ore with two coal for a steel bar, its animation and graphic, and on iron ore alone for a sure iron bar, with `::keys on`) needs 0.29.0 for `castOnItem`. `magic-home-teleport.json` (Home Teleport cast from the spellbook east of the castle opening the lodestone map, our interface 30000, with `::keys on`, Teleport on Lumbridge's row, the lodestone cast's charge, rise and landing animations and its white pulse (our own ids, from 65000), landing on the stone at 3233, 3221, a second cast opening the map again with no cooldown read off `::varp 892` and its close button casting nothing, Previous destination casting there again, and a cast cut short by walking away) needs 0.7.0 for `assertSpotanim` (and `clickWidget` with `op`, `assertInterface`, `assertWidgetText`). `lodestone-network.json` (every stone activated once with `locOption` and redrawn active, read off `::varbit lodestone.<site>`, Lumbridge's minimap icon on its dormant and its active look read off the client's loc config, Lumbridge's Examine key; `::lodestone` opening the map, Teleport on a row and on an icon landing on the stone 17 ticks on, Previous destination's name on 30000:7, the close button, a locked stone refused by name, and no cast above level 20 Wilderness) needs 0.26.0 for `assertMapIcon` (and `assertInterface`, `clickWidget` with `op`, `assertWidgetText`, `assertLoc`). `world-map.json` (the globe orb opening the world map, interface 595, in the frame's floater, the orb again closing it, and its close button; the map's drawing is the client's) needs 0.6.1 for `assertInterface` (and `clickWidget`). `prayer-protect.json` (Protect from Melee clicked on in the prayer book, a man's punches blocked, its drain, Thick Skin alongside, the Piety refusal, and every prayer off at no points, read off `::prayers`) needs 0.6.0 for `clickWidget`. `prayer-boosts.json` (Piety clicked on raising a man fight's attack roll, max hit and defence roll in `::combat` from the next tick, and back once it is off) needs 0.6.0 for `clickWidget`. `prayer-redemption.json` (Redemption clicked on, a `::hit` leaving 9 of 99 hitpoints healed by 24, and every prayer point gone) needs 0.6.0 for `clickWidget`. `prayer-quick.json` (quick prayers: the prayer orb refused with nothing picked, Piety and Protect from Melee picked in its Setup, Done putting the prayer book back, and the orb turning both on and every prayer off, read off `::prayers` and `::varbit 4103`) needs 0.6.1 for `clickWidget` with `op` and `assertInterface`. `food-combo.json` (a shark and a karambwan eaten one after the other healing 38, then a meat pie in two bites leaving its dish, read off `::hp`) needs 0.6.0 for `itemOption`. `potions.json` (a super combat dose boosting the three stats by 19 and leaving 3 doses, a Saradomin brew healing past 99 and lowering Attack and Strength, a super restore bringing a drained Attack back, and a divine dose costing 10 hitpoints, read off `::stats` and `::hp` with `::keys on`) needs 0.6.0 for `itemOption`. `poison.json` (`::poison 20` hitting 4 thirty ticks on, an antipoison dose curing it and leaving 5 periods of immunity, venom getting through that immunity, and an anti-venom dose curing it and keeping venom off, read off `::poison` with `::keys on`) needs 0.6.0 for `itemOption`. `poison-npc.json` (`::poison npc 30` on a man spawned east of the castle, his 6 thirty ticks on read off `::npcs`, and the second 6 killing him with no XP) needs 0.5.0. `drain-npc.json` (`::drain defence 1` on a man spawned east of the castle, his defence roll in `::combat` falling from 430 to 387, read off `::npcs`, and the level back a minute on) needs 0.5.0. `spec-warhammer.json` (the spec orb lighting the bar, a dragon warhammer's Smash on a giant frog spawned east of the castle taking half the energy, its animation and graphic, the frog's Defence drained from 6 to 5 read off `::npcs`, and the combat tab's bar refused at 0%) needs 0.8.0 for `assertVarp` (and `assertSpotanim`). `spec-godsword.json` (the combat tab's bar lit, `::combat` showing Warstrike's doubled attack roll against slash, the godsword's animation and graphic on a giant frog spawned east of the castle, half the energy taken, and the frog's Defence drained by the damage, read off `::npcs`) needs 0.8.0 for `assertVarp` (and `assertSpotanim`). `spec-bulwark.json` (the combat tab's bar lit in a `::multi` zone east of the castle, a giant frog on 100 hitpoints attacked with Dinh's bulwark, and Shield Bash's animation and a hitsplat on a man beside it who was never attacked, for half the energy) needs 0.8.0 for `assertVarp`. `spec-bulwark-block.json` (the combat tab's Block button refusing an attack on a giant frog spawned east of the castle, read with `::keys on`, then Pummel hitting it once the 8 ticks off Block are up) needs 0.8.0 for `assertVarp`. `aggro.json` (a giant spider spawned with `::npc` beside the player going for them unprovoked, read off `::npcs`, and `::aggro` setting and showing the tolerance count) needs 0.5.0. `aggro-sight.json` (a giant spider spawned outside Lumbridge Castle's shut west large doors leaving the player inside alone, read off `::npcs` and `::los`, then going for them once they open the doors) needs 0.4.2 for `assertLoc`. `aggro-leash.json` (a giant spider spawned with `::npc` beside the player letting go of them once they stand 12 tiles off, walking home, and going for them again when they come back, read off `::npcs`) needs 0.5.0. `instance-castle.json` (a copy of the castle's west large doors made with `::instance`: shut, they block `::los`; opened from inside the copy, they don't; then `::instance leave` back to the real, shut doors) needs 0.3.0 for `locOption`. `party-scaling.json` (the Archive Guardian put in with `::raidnpc` getting the Wiki's hitpoints for a player alone, counted as two, and for 3 and 8 players, flying and grounded, read off its replies and `::npcs`) needs only `command`, which every runner has. `archive-lobby.json` (raid step 14: the Chasm of Tears' cavity crawled through into The Fractured Archive's lobby, the Wizard apprentice's first talk and the later one it unlocks, General Montoya, the Record Keeper, the banker's talk and Bank, the bank chest's Collect and Use, and the lobby's Opening back to the chasm, with `::keys on`) needs 0.8.0 for `assertVarbit`. `combat-hold.json` (a giant spider spawned beside a player fighting a man under `::god` leaving them alone in single-way combat, its `::npcs` line saying it fights no one, and the hurt man still fighting them) needs 0.5.0. `retreat.json` (a unicorn spawned with `::npc` and put on 4 hitpoints walking away from the player who attacks it, read off `::npcs`) needs 0.5.0. `npc-hidden.json` (a unicorn spawned with `::npc` hidden with `::hidenpc mine`: `::npcs` says so, `::hit` by name no longer finds it, and shown again it is attacked from its menu and hit; that the client stops drawing it is the headless test's, as no step waits for an NPC to be absent) needs 0.5.0. `stun.json` (`::stun 9` showing the birds, a second stun refused, the stun over nine ticks on and the player walking again, then `::stun end`) needs 0.7.0 for `assertSpotanim`. `stats-restore.json` (a Strength boost losing a level and a Mining drain getting one back in a minute, Rapid Restore clicked on bringing the drain back twice as fast, a boost's 12-second segment kept over a `logout`, and Rapid Heal clicked on holding boosted Hitpoints a minute from the click, read off `::stats` and `::hp`) needs 0.6.0 for `clickWidget`.

`archive-raid-flow.json` (raid step 15: two solo runs of The Fractured Archive's empty rooms, one by the west doors and one by the east, each from the lobby's Archive Door through the Guardian's hall, three rooms, the transporters and a Passageway back out onto the tile the door was gone through from (4140,5598 for Dreadnoth's, as in Sam's recording), and the nexus's Archive Door north to Ocellus's room, with the nexus still on the cache's level 2, read off `::raid run`; the first run then leaves by the reward vault of raid step 28: `::raid travel`, its Merit scroll and Rift read off `::locs`; raid step 29a: the run's pay read off `::raid loot`, chest 1 shown as the player's own by `tfa_vault_own_chest`, and Open on it leaving the Rift; raid step 29b: Search on the Rift opening `tfa_chests` (973) and Bank-all emptying it, `tfa_has_claimable_loot` back at 0; then a death up its walk with `::hit 99 me` that leaves the player up at its arrival tile with the run still there and nobody down (exploit review R23A-1), and Leave on the Rift out back to the lobby) needs 0.3.0 for `locOption`. `archive-uniques.json` (raid step 30: the Fractured Archive's uniques worn with their levels set: the Rondache taken off by the two-handed Obligator, read off `assertEquipment` and `assertInventory`, the Obligator's combat tab read off `assertVarbit 357` and `::combat` showing Thrust every 5 ticks and, after the Smash button, Smash every 3; the ascension crossbows refusing rune bolts with the key `[combat.wrong_bolts]` and shooting ascension bolts at a castle man every 3 ticks; Zorya's tome charged with `::tome 100`, Check, wielded, its tab and `::combat`, and its own spell cast on a man from one Attack click, a charge a cast, with its animation and graphic) needs 0.8.0 for `assertVarbit` (and `clickWidget` with `op`, `assertSpotanim`). `archive-raid-wipe.json` (raid step 15: a solo death in the raid wiping the party back to the lobby in front of the Archive Door, the three most valuable items kept and the rest looted from the grave there, with `::keys on`) needs 0.6.0 for `clickWidget`. `archive-raid-death-costs.json` (raid step 31: a Hardcore Ironman with no clears, set with `::varbit 1777 3` and `::varp 5894 0`, wiping solo in the Guardian's room with four dragon boots: the status lost, read off the key and `assertVarbit 1777`, three boots kept and the fourth in the grave's paid list, Unlock refused with the bank empty at 125 coins (1,000, an Ironman's half, the raid's quarter), then paid once 125 coins are deposited, and the boots taken) needs 0.8.0 for `assertVarbit` (and `clickWidget` with `op`, `assertInterface`). `archive-guardian.json` (raid step 16a: the Archive Guardian solo, touched in the nexus's hall and told No then Yes, its shots blocked by Protect from Missiles, its fall to the ground with the grounded hitpoints, its shield whole again 35 ticks later and its second fall with the hitpoints it had left, its lift-off at 30% behind the shield with the beams, the chat line naming the player and the beam, its last time down with the next beam, and its death doing the room, with `::keys on`, moved through with `::hit` and read off `::raid`, `::raid log`, `::hp` and `::raid run`) needs 0.6.0 for `clickWidget` (and `assertAnimation`). `archive-guardian-hazards.json` (raid step 16b: a Vine rising beside the player in the grounded phase and swiping, then a mushroom growing by the player in the shield phase, read off `::raid log`) needs 0.6.0 for `clickWidget`. `archive-guardian-batteries.json` (raid step 16c: an inert guardian beaten to 0 with `::hit` under the shield, charged for 40% of it, then under the beams' shield the one behind the player spent by a beam, its charge taking 40% of the shield 4 ticks later, read off `::raid log`) uses only `command` and `waitTicks`. The flow and wipe scripts mark the Guardian's room done with `::raid clear` since step 16. `archive-guardian-entrance.json` (exploit review R22A-1: in a run of one with a shortbow, the Guardian woken, then from the last row of the nexus's entrance Attack on the nearest awake inert guardian refused with the can't-reach line's key and no fight begun, read off `::fight` and `::raid run`; back in the hall the fight still on with its shield whole, and Attack taken) needs 0.6.0 for `itemOption`. `archive-ocellus-corridor.json` (exploit review R23B-1: in a run of one with a shortbow, the four rooms before his marked done and his fight begun at the hooded figure, then from 4127,5659 in his corridor, a row south of the doorway onto his arena, Attack on him refused with the can't-reach line's key and no fight begun, read off `::fight`, `::raid run` and `::raid`; from 4127,5663 on his arena Attack taken) needs 0.6.0 for `itemOption`. `archive-ezekiel.json` (raid steps 17a, 17b and 17c: Ezekiel solo, his fight beginning as the player comes into his room, his walk over with lightning, his swings under Protect from Melee, the cross after every second one and the flying swords with it, his enrage at 35% with its arena and strikes, his death doing the room, and the Alliance Navigator followed back to the nexus, with `::keys on` for his line, read off `::raid`, `::raid log` and `::raid run`) needs 0.6.0 for `clickWidget` (and `assertAnimation`); the flow script marks his room done with `::raid clear` since then. `archive-ezekiel-kiting.json` (raid step 17, kiting: Ezekiel held out of the player's reach with `::raid hold`, his attacks all lightning, the second still bringing the cross and the flying swords, read off `::raid log`) needs 0.3.0 for `locOption`. `archive-bork.json` (raid steps 18a to 18c: Bork and the Smorks solo, their fight beginning as the player takes the room's transporter onto the arena's floor, both at the Wiki's hitpoints, Bork beating his gong under Protect from Melee, napalm's oil under the player, the heavy cannonball missing Bork and his stomp after it, his flat armour and the tempo rising as the Smorks are hurt, the Smorks' frenzy once Bork is dead with its napalm's call naming the player, and the room done only once both are dead, read off `::raid`, `::raid log` and `::raid run`) needs 0.6.0 for `clickWidget` (and `assertAnimation`); the flow script marks their room done with `::raid clear` since then. `archive-bork-smorks-first.json` (raid step 18c: the same fight with the Smorks killed first, Bork at the fastest tempo, his lone stomp over the whole room about 45 ticks later with its shockwaves on the player, and the room done once he is dead too, read off `::raid log` and `::raid run`) needs 0.6.0 for `clickWidget` (and `assertAnimation`). `archive-dreadnoth.json` (raid step 20a: Dreadnoth the Jellied solo, his fight beginning as the player takes the room's transporter onto his arena, his crawl over and his swing under Protect from Melee, the first wave at 85% with its slam blocked by the prayer, its shots and the jelly rising where they landed, the jelly's hit draining prayer, its fall leaving jelly on the floor, and his death doing the room, read off `::raid`, `::raid log` and `::raid run`) needs 0.6.0 for `clickWidget` (and `assertAnimation`); the flow script marks his room done with `::raid clear` since then. `archive-moia.json` (raid step 19: Moia solo, her fight beginning as the player is put onto her room's round floor with `::raid tp 4072 5663` (the real client draws the room black from about x 4080 east, so not its east edge), at the Wiki's hitpoints with seven binders round the ring, her daggers under Protect from Missiles, her cough infecting the player and the infection's first hit draining prayer, her teleport (read off the log: the client showed no animation for it) and the magic dagger after it, a binder killed, her enrage at a third with its diamond of four binders killed to break the charge, and her death doing the room, read off `::raid`, `::raid log` and `::raid run`) needs 0.6.0 for `clickWidget` (and `assertAnimation`). `archive-supplies.json` (raid step 21: the Quartermaster solo, credits from before gone as the run is entered, him coming to the nexus once the third row's room is done with 50 Supply Credits read off `assertVarbit 16381`, his Talk-to's "fine for now" with `::keys on`, Resupply opening Alliance Supplies (819 and 806, `omnishop_lastshop` 17150), the list's Buy-2 and Buy-5 on the brews (four left for the second), Select on the Manta rays and the fourth button's Buy-5, the refusal for too few credits by its key, the shop closing as the fourth row's room is begun and done with `::raid clear`, and what was bought gone once the player is teleported out of the run (exploit review R26A-1)) needs 0.8.0 for `assertVarbit` and `assertVarp` (and `clickWidget` with `op`, `assertInterface`). `archive-dagonhai.json` (raid step 23: the Dagon'hai Elder and his two Monks solo, auto retaliate off with `::varp 172 1`, their fight beginning as the room's transporter puts the player on their floor, one pool of 640 hitpoints shared by the three and the cauldron's stability of 1000, the Elder's first shot, a channel and a tome search, the pool taking a hit on the Elder, emptied five times with `::hit`, each break taking 200 off the stability and opening rifts with imps coming out, then the cauldron bursting with a Monk dying, the two left on 7 hitpoints killed and the room done, read off `::raid`, `::raid log` and `::raid run`) needs 0.3.0 for `locOption`; stopping a channel with its element's spell and blocking a tome on its gust are in HeadlessDagonhaiTest, and the flow script marks their room done with `::raid clear` since then. `archive-xarth.json` (raid steps 19a and 19b: Xarth solo, his fight beginning as the player takes the room's transporter onto his arena, at the Wiki's hitpoints with his three rubble heaps, his fireballs under Protect from Magic, the AoE binding the player, the flame blast and three waves with a heap falling each time, phase two's fires, shots, Corpses and the fires spreading, and his death doing the room, read off `::raid`, `::raid log` and `::raid run`) needs 0.6.0 for `clickWidget` (and `assertAnimation`); the flow script marks his room done with `::raid clear` since then. `archive-ocellus.json` (raid steps 24a to 27c: Ocellus solo, his arena upstairs, the hooded figure reached with `::raid tp 4126 5666` since it is out of view from the landing, Talk-to readying the player up and his fight beginning at once alone, his first phase at the Wiki's hitpoints under Protect from Melee, at a corner his cracks, line and explosion, then on to the next, at two thirds the middle with its side cracks and his charge expended, the hold at the end of his blue bar, and his second phase with `::hit` on the Blade, its portals, 43% of the Blade's damage off his bar, the first quadrant's six volleys, its pools, every portal purple, the floor portal and the last volley, then his third phase with `::hit` on him: the cross fallen to stepping stones and the censers standing, his quadrant, its void bombs and his specials, the cog, the void and Untether, the Void Siphons as Untether ends, the quadrants falling at 75, 50 and 25% with Insolence first in the next and Void Augmenters then Rifts with his first attack there, then his final stand in the last quadrant: Deflect Melee and its void, the lifeforce wind and a void burst, his landing, a blast and Soul Split, Deflect Range and its void, and the Rifts, until he dies, and 14 ticks later the Blade where he fell, read off `::npcs`, `::raid`, `::raid log` and `::raid run`) needs 0.3.0 for `locOption`; the flow script marks his room done with `::raid clear` since then. `archive-raid-escape-test.json` and `archive-raid-escape-test2.json` (RAID-2: two players at once, test on one VM and test2 on the other, like the clan pairs; test2 joins test's party and gets its trade request, goes down in the nexus's entrance with test standing, answers the request with no trade opening (R18A-1), teleports out and dies of it, back in the lobby with three axes and its grave to loot, and test reads its two deaths off `::raid run`) need 0.16.0 for `playerOption`. `archive-room-end-test.json` and `archive-room-end-test2.json` (a won room's end, two players at once the same way: test2 goes down in the nexus's entrance with test standing, test, hurt and its prayer low with `::boost`, kills Ezekiel alone, and his room won puts test2 back standing on his arena (read off `::raid run`, 4067,5535 of the raid) with both players' hitpoints and prayer whole (read off `::stats`); Sam's recording of 2026-11-10 after Bork) need 0.16.0 for `playerOption`. `wilderness-pvp-test.json` and `wilderness-pvp-test2.json` (Wilderness step W1.10: two players at once the same way, both in `::scenario pvp` and jumped to level 50 with `::wildy 50`; test2 on 10 hitpoints with auto retaliate off, test attacks it with `::sure max` and kills it with one punch, takes the rune full helm it dropped and reads its own skull off `::skull`; test2 comes back on the Lumbridge spawn unskulled with its rune platebody, platelegs and kiteshield kept and no sharks) need 0.16.0 for `playerOption`. `ferox-bank.json` (Wilderness step W2.3, for test2 on 217: Ferox Enclave's south barrier passed in and out, `wildy_hub_buffer` (10530) 1 inside and 0 outside, a Pool of Refreshment's message after `::hit 3 me`, and the bank from the bank chest and from the banker's Bank) needs 0.8.0 for `assertVarbit` (and `assertInterface`). `kill-dark-warrior.json` (Wilderness step W2.4, for test on 215: a dark warrior at the Dark Warriors' Fortress attacked under `::god on`, its bones read off `::drops`, killed with `::kill`, its human_death animation and its bones on the floor) needs 0.5.0 for `assertHitsplat` (and `assertAnimation`). `dragonfire-green-dragon.json` (Wilderness step W2.4, for test on 215: a green dragon at level 20 attacked under `::god on`, its dragon_firebreath_attack animation (86) and firebreath_attack spotanim (1) on a breath, the bare breath's burnt or resisted key, then an anti-dragon shield wielded and the next breath's `[dragonfire.shield]` key) needs 0.8.0 for `assertSpotanim` with `npc` (and `assertEquipment`). `wilderness-examines.json` (Wilderness step W2.5, for test on 215: Examine under `::keys on` on an elder Chaos druid, a black unicorn and the Corporeal Beast's cave mouth, each read off its `examine.` key) needs 0.3.0 for `locOption`. `take-obelisk.json` (Wilderness step W3.1, for test on 215: Activate on a corner stone of the level 13 obelisk, the stone read lit (14825) with `assertLoc`, a step back into the 3x3 and the arrival's key `[obelisk.teleported]`) needs 0.4.2 for `assertLoc` (and `locOption`). `pull-edgeville-lever.json` (Wilderness step W3.2, for test2 on 217: the Edgeville lever pulled, its key `[wildy_lever.pull]`, the player on the Deserted Keep's lever, that one pulled out to East Ardougne's with `[wildy_lever.out]`) and `bandit-camp-mine.json` (Wilderness step W3.3, for test2 on 217: mithril mined at the Bandit Camp mine at level 31 with `::scenario gathering`; its step for the Wilderness God Wars Dungeon's mouth moved to `wilderness-god-wars-dungeon.json` at W6.3), `wilderness-21-35-monsters.json` (Wilderness step W3.3, for test on 215: a chaos dwarf at level 30 and an Ankou in the Forgotten Cemetery attacked, killed with `::kill` and leaving their bones) and `lava-maze-runite.json` (Wilderness step W3.4, for test on 215: runite mined north of the Lava Maze with `::scenario gathering`, the rock empty after, then a lava dragon attacked on Lava Dragon Isle under `::god`), `wilderness-36-48-monsters.json` (Wilderness step W3.4, for test on 215: a greater demon in the Demonic Ruins killed with `::kill` and leaving vile ashes, then a King Scorpion in the Lava Maze killed) and `lava-maze-dungeon.json` (Wilderness step W3.4b, for test2 on 217: the pen's ladder down to the King Black Dragon's lever and back up, read off `assertLoc`, then the muddy chest's `[lava_maze.chest_locked]`, a muddy key from `::item 991`, `[lava_maze.chest_treasure]` and the uncut ruby in the backpack, then a black dragon in the dungeon killed with `::kill` and its dragon bones on the ground) needs 0.4.2 for `assertLoc` (and `locOption`). `chaos-temple-altar.json` (Wilderness step W3.4c, for test on 215: Prayer set to 50, five bones used on the Chaos Temple's altar and offered until none are left, then Talk-to on the Elder Chaos druid and his `[chaos_temple.welcome]`, then lava dragon bones from `::item 11943` buried) needs 0.15.0 for `useItemOnLoc`. `fountain-of-rune.json` (Wilderness step W3.4d, for test2 on 217: an amulet of glory(1) used on the Fountain of Rune, `[fountain_of_rune.recharge]` and an amulet of glory(6) in the backpack) needs 0.15.0 for `useItemOnLoc`. `wilderness-far-north.json` (Wilderness step W3.5, for test on 215: under `::god`, an ice warrior attacked on the Frozen Waste Plateau and a rogue at Rogues' Castle, each read off `assertHitsplat`, then a hellhound killed with `::kill` and its vile ashes on the ground) needs 0.5.0 for `assertHitsplat`. `resource-area.json` (Wilderness step W3.6a, for test on 215: 7,500 coins, Open on the Resource Area's gate from outside and `[resource_area.pay_yes]` on its menu, the player inside with no coins left, Peek from inside, Piles' talk, and Open from inside out again) needs 0.4.2 for `locOption`. `resource-area-golem.json` (Wilderness step W3.6b, for test2 on 217: under `::god`, a runite golem killed with `::kill`, Mine on the runite rocks its head leaves and `[mining.get_ore ore=runite]`, then Cage on a dark crab spot and `[fishing.catch_dark_crab]`) uses only `command`, `npcOption`, `assertMessage` and `assertInventory`. `rogues-castle-chest.json` (Wilderness step W3.5b, for test2 on 217: under `::god`, a Rogues' Castle chest searched for traps at Thieving 84, `[thieving_lock.treasure]`, the chest open (26758) and restocked (26757) 34 ticks later, read off `assertLoc`) needs 0.4.2 for `assertLoc` (and `locOption`). `mage-bank-pirates.json` (Wilderness step W3.7, for test on 215: under `::god`, Search on the sack between the Mage Arena hut's webs and `[mage_arena_bank.sack_knife]` with a knife in the backpack, the hut's lever down to the bank, Gundai's talk and its first option opening the bank, Lundail's Trade opening his shop, then the Pirates' Hideout's west door: Open from outside `[thieving_lock.door_locked]`, Pick-lock at 39 with no lockpick `[thieving_lock.need_lockpick]`, and Open from its own tile inside `[thieving_lock.through]` out to 3037,3956) needs 0.4.0 for `assertInventory` (and `locOption`, `assertInterface`). `wilderness-examines-3.json` (Wilderness step W3.8, for test on 215: Examine under `::keys on` on Mandrith and the Resource Area gate outside it and on Piles inside, each read off its `examine.` key) needs 0.3.0 for `locOption`. `wilderness-boss-command.json` (Wilderness step W4.1, for test on 215: `::wboss` before any boss is built, its empty list and its refusal of an unknown name) uses only `command`. `wilderness-multi.json` (Wilderness step W4.4a, for test on 215: the multi-way icon, `multiway_indicator` (4605), on at the Bandit Camp and the Dark Warriors' Fortress and off at the Chaos Fanatic's spot and in Ferox Enclave, each after a `::tele`) needs 0.8.0 for `assertVarbit`. `crazy-archaeologist.json` (Wilderness step W4.2, for test on 215: under `::god`, Attack on the crazy archaeologist in the Ruins at level 23, a hitsplat on him, `::kill` and his kill count's key `[wilderness_boss.kill_count ...]`, then his bones on the floor) needs 0.5.0 for `assertHitsplat` (and `assertGroundItem`). `chaos-fanatic.json` (Wilderness step W4.3, for test2 on 217: under `::god`, Attack on the Chaos Fanatic west of the Lava Maze at level 42, a hitsplat on him, `::kill` and his kill count's key `[wilderness_boss.kill_count ...]`, then his bones on the floor) needs 0.5.0 for `assertHitsplat` (and `assertGroundItem`). `scorpia.json` (Wilderness step W4.4, for test on 215: under `::god`, Enter on the Scorpion Pit's north-west cavern down to Scorpia's cave, Attack on Scorpia and a hitsplat on her, `::kill` and her kill count's key, then Use on the crevice back up to the cavern) needs 0.5.0 for `assertHitsplat` (and `locOption`). `volcanic-forge.json` (Wilderness step W4.4b, for test2 on 217: the three malediction shards from `::item`, one used on the Volcanic Forge at the Blighted Volcano, `[volcanic_forge.forged]` and the malediction ward in the backpack) needs 0.15.0 for `useItemOnLoc`. `chaos-elemental.json` (Wilderness step W4.5, for test2 on 217: under `::god`, Attack on the Chaos Elemental west of Rogues' Castle at level 51, a hitsplat on it, `::kill` and its kill count's key) needs 0.5.0 for `assertHitsplat`. `king-black-dragon.json` (Wilderness step W4.6, for test on 215: under `::god`, Commune on the Lava Maze Dungeon's lever and its key `[kbd.commune ...]`, Pull on it into the King Black Dragon's lair, Attack on him and a hitsplat, `::kill` and his kill count's key, then Pull on the lair's lever back to the dungeon) needs 0.5.0 for `assertHitsplat`. `king-black-dragon-private.json` (Wilderness step W4.6b, for test2 on 217: under `::god`, 50,000 coins from `::item`, Private on the Lava Maze Dungeon's lever and the menu's `[kbd.private_yes]`, Attack on the King Black Dragon in the private lair and a hitsplat, `::kill` and his kill count's key) needs 0.5.0 for `assertHitsplat`. `artio.json` (Wilderness step W4.8, for test on 215: under `::god`, Check-Fee on Hunter's End's way in and its key, the fee set unpaid with `::varbit 14693 0`, 50,000 coins from `::item`, Enter and the menu's `[wildy_lair_fee.yes]`, Attack on Artio and a hitsplat, `::kill` and her kill count's key, then Exit back outside the way in) needs 0.5.0 for `assertHitsplat`. `calvarion.json` (Wilderness step W4.9, for test2 on 217: under `::god`, Check-Fee on the Skeletal Tomb's way in and its key, the fee set unpaid with `::varbit 14693 0`, 50,000 coins from `::item`, Enter and the menu's `[wildy_lair_fee.yes]` down to the tomb on level 1, Attack on Calvar'ion and a hitsplat, `::kill` bringing back his enraged form and a second `::kill` ending it, his kill count's key, then Exit back outside the way in) needs 0.5.0 for `assertHitsplat`. `spindel.json` (Wilderness step W4.10, for test on 215: under `::god`, Check-Fee on the Web Chasm's way in and its key, the fee set unpaid with `::varbit 14693 0`, 50,000 coins from `::item`, Enter and the menu's `[wildy_lair_fee.yes]` down to the chasm on level 2, Attack on Spindel and a hitsplat, `::kill` and her kill count's key, then Exit back outside the way in) needs 0.5.0 for `assertHitsplat`. `escape-caves.json` (Wilderness step W4.11, for test2 on 217: under `::god`, Check-Fee on the Escape Caves' southern surface cave and its key, the fee set unpaid with `::varbit 14693 0`, 50,000 coins from `::item`, Enter and the menu's `[wildy_lair_fee.yes]` down beside the caves' southern way out, then Exit on it back up) needs 0.4.2 for `locOption`. `callisto.json` (Wilderness step W4.12, for test on 215: under `::god`, Check-Fee on Callisto's Den's way in and its key, the fee set unpaid with `::varbit 14693 0`, 50,000 coins from `::item`, Enter and the menu's `[wildy_lair_fee.yes]`, Attack on Callisto and a hitsplat, `::kill` and his kill count's key, then Exit out into the Escape Caves, read off `::pos`) needs 0.5.0 for `assertHitsplat`. `vetion.json` (Wilderness step W4.13, for test2 on 217: under `::god`, Check-Fee on Vet'ion's Rest's crevice and its key, the fee set unpaid with `::varbit 14693 0`, 50,000 coins from `::item`, Jump-Down and the menu's `[wildy_lair_fee.yes]` down to the rest on level 1, Attack on Vet'ion and a hitsplat, `::kill` bringing back his enraged form and a second `::kill` ending it, his kill count's key, then Exit out into the Escape Caves, read off `::pos`) needs 0.5.0 for `assertHitsplat`. `venenatis.json` (Wilderness step W4.14: under `::god`, Check-Fee on the Silk Chasm's way in and its key, the fee set unpaid with `::varbit 14693 0`, 50,000 coins from `::item`, Enter and the menu's `[wildy_lair_fee.yes]` down to the chasm on level 2, Attack on Venenatis and a hitsplat, `::kill` and her kill count's key, then Exit out into the Escape Caves, read off `::pos`) needs 0.5.0 for `assertHitsplat`. `corporeal-beast.json` (Wilderness step W4.15: under `::god`, Enter on the cave at level 20 down to the lair on level 2, Peek on the Passage and its key, Go-through, Attack on the Corporeal Beast and a hitsplat, `::kill` and its kill count's key, then back through the Passage and out by the Cave exit) needs 0.5.0 for `assertHitsplat`. `revenant-caves.json` (Wilderness step W5.1: under `::god`, the fee set unpaid with `::varp revenant_fee_paid 0`, 100,000 coins from `::item`, Enter on the level 17 cavern and the menu's `[revenant_caves.yes]` down into the caves, Jump-to on the easy pillar at Agility 65 and across (step W5.1b), Climb-up on the southern stairs out by the level 17 trapdoor, then Jump-Down on the level 26 crevice back in with no menu) needs 0.4.2 for `locOption`. `revenants.json` (Wilderness step W5.2: under `::god`, Attack on a revenant imp in the caves' south, a hitsplat on it, then `::kill`) needs 0.5.0 for `assertHitsplat`. `emblem-trader.json` (Wilderness step W5.3: under `::god`, Rewards on the Emblem Trader and his `[emblem_trader.no_rewards]`, Skull opening his skull menu (or the extension, if still skulled from an earlier run), `::skull`, then a revenant imp killed with `::kill` and its revenant ether on the floor) needs 0.5.0 for `assertHitsplat` (and `assertDialogue`, `assertGroundItem`). `revenant-maledictus.json` (Wilderness step W5.4: under `::god`, the Revenant maledictus put out with `::wboss revenant maledictus` in the caves' hellhound ruins, Attack on it and a hitsplat, then `::kill`) needs 0.5.0 for `assertHitsplat`. `deep-wilderness-dungeon.json` (Wilderness step W6.1: under `::god`, Climb-down on the broken house's stairs at level 51 into the Deep Wilderness Dungeon and Climb-up back out, then Use on the crevice at Agility 46 over to the fire giants, one attacked with a hitsplat and `::kill`, and back through the crevice) needs 0.5.0 for `assertHitsplat` (and `locOption`). `wilderness-slayer-cave.json` (Wilderness step W6.2: under `::god`, Walk-down on the level 18 stairs into the Wilderness Slayer Cave and Exit on its southern opening back out, Walk-down on the level 29 stairs, Squeeze-Through on the east crevice at Agility 77, then with no task Attack on an abyssal demon stopped by Peeve's `[peeve.woo]`, and a hellhound attacked with a hitsplat and `::kill`) needs 0.5.0 for `assertHitsplat` (and `assertDialogue`, `locOption`). `wilderness-god-wars-dungeon.json` (Wilderness step W6.3: under `::god`, Enter on the Wilderness God Wars Dungeon's cave at level 28 down to its empty cavern and Use on the crevice back out, Pass on the jutting wall at Agility 60 and Use on the crevice behind it down to Bandos's camp, an ork attacked with a hitsplat and `::kill`, the crevice there back up and the jutting wall back, then Move on the boulder at Strength 60) needs 0.5.0 for `assertHitsplat` (and `locOption`). `wilderness-agility.json` (Wilderness step W6.4: under `::god`, the Wilderness Agility Course's way-in door refused at Agility 51 with `[agility.level level=52]` and walked through at 99, one lap of the pipe, ropeswing, stepping stones, log balance and rocks to its lap count's key, Tag on the agility dispenser giving a ticket and Redeem taking it for 200 XP, the ladder past the ropeswing down to the course's dungeon and back up, and the gate back out) needs 0.4.0 for `assertInventory` (and `locOption`).

`karamja-ships.json` (Karamja step K1.1, for test on 215: 100 coins from `::item`, Captain Tobias's Musa Point option on Port Sarim's dock and `[karamja_ship.paid fare=30]`, the ship journey screen (299), the landing on Musa Point's deck (2956,3143, plane 1) and its arrival box, the gangplank ashore to 2956,3146; then a Karamjan rum from `::item 431`, the customs officer's Port Sarim option and `[karamja_ship.confiscated]` with no fare taken, her talk's journey and boarding options sailing back to Port Sarim's deck (3032,3217, plane 1) for 30 more, and the gangplank ashore to 3029,3217) needs 0.4.0 for `assertInventory` (and `locOption`, `assertInterface`).

`musa-point.json` (Karamja step K1.2, for test on 215: the banana crate emptied with `::varp banana_crate 0`, Luthas's employment option, Pick on the banana tree at 2930,3155 and `[musa_point.banana_picked]` with the tree then 2074, ten bananas from `::item`, one used on his crate (2072 at 2939,3149) and `[musa_point.pack_one]`, Search and `[musa_point.crate_has count=1 s=]`, Fill and nine more gone, Search's full box, his pay of 30 coins, and Zembo's yes opening his shop (300)) needs 0.15.0 for `useItemOnLoc` (and `assertLoc`, `assertInventory`).

`musa-point-people.json` (Karamja step K1.3, for test on 215: under `::god`, Examine under `::keys on` on the Karamja man by Musa Point's dock (3652) and on a snake west of the general store (2845), each read off its `examine.` key, then Attack on the snake, a hitsplat, `::kill` and its bones on the floor) needs 0.5.0 for `assertHitsplat` (and `assertGroundItem`).

`karamja-lodestone.json` (Karamja step K1.1b, for test on 215: `::varp lodestones 0`, Activate on the Karamja stone at 2759,3146 south of Brimhaven and `[lodestone.activated name=[lodestone.karamja]]`, `::varbit lodestone.karamja` reading bit 5 set, the stone redrawn with Teleport, then from Lumbridge `::lodestone karamja` landing on 2760,3147) needs 0.4.2 for `assertLoc`.

`karamja-volcano.json` (Karamja step K1.4, for test on 215: under `::god`, Climb-down on the volcano's rocks (11441 at 2856,3168) to 2856,9570, Open on the wall (2606 at 2836,9600) both ways, Climb on the rope below (18969) back to 2856,3167, Enter on Crandor's hole (25154 at 2833,3255) to 2834,9656 and Climb on its rope (25213) back to 2834,3254, then `::npcs 10` among Crandor's King Scorpions) needs nothing newer than `assertLocation`.

`mor-ul-rek.json` (Karamja step K2.1, for test on 215: two Karamjan rums (431) from `::item` under `::god`, Enter on the cave entrance (11835 at 2863,9571) to 2480,5175 with `[mor_ul_rek.rum_explodes]` and the rum gone, TzHaar-Ket-Zuh's greeting naming the player `JalYt-...`, his what-did-you-call-me option, Bank opening the bank (12), Smelt on the lava forge (11978 at 2446,5152) opening the Make-X box and making a bronze bar, a raw shrimp used on a sulphur vent (11851 at 2451,5171) cooking, and Enter on the cave exit (11836 at 2479,5176) back to 2862,9572) needs nothing newer than `assertDialogue`.

`tzhaar-shops.json` (Karamja step K2.2, for test on 215: 1,000 Tokkul (6529) from `::item`, Trade on TzHaar-Hur-Tel (2183) and a Toktz-xil-ul bought for 375 Tokkul and sold back, TzHaar-Hur-Lek's (2184) talk into his shop, and TzHaar-Mej-Roh's (2185) talk through the castes) needs nothing newer than `assertDialogue`.

`mor-ul-rek-inner.json` (Karamja step K2.3, for test on 215: `::varp mor_ul_rek_access 0`, Pass on the west hot vent door (30266 at 2436,5120) refused with `[tzhaar_guard.no_pass]`, a fire cape (6570) from `::item` shown to the barrier guard through his talk, his next greeting naming the player `...-Xo-...`, the door both ways (2436,5119 and 2436,5121), TzHaar-Ket-Yil's Bank, TzHaar-Hur-Zal's Trade and TzHaar-Mej-Dir's talk) needs nothing newer than `assertDialogue`.

`mor-ul-rek-eels.json` (Karamja step K2.4, for test on 215: Fishing 80 by `::setlevel`, an oily fishing rod (1585), bait, a hammer and ice gloves (1580) from `::item`, Bait on the west infernal eel spot (7676 at 2446,5104) refused with `[fishing.no_ice_gloves]`, the gloves worn, an eel caught, and the hammer used on it until none are left) needs nothing newer than `useItemOnItem`.

`barnaby-ship.json` (Karamja step K3.1, for test on 215: 100 coins from `::item`, Captain Barnaby's talk on Brimhaven's dock (2773,3229) and his Ardougne option, `[barnaby.sail_ardougne]` and the landing on Ardougne's deck (2683,3263, plane 1) for 30 coins, the gangplank ashore to 2683,3266; his Rimmington option on Ardougne's dock to Rimmington's deck (2915,3222, plane 1) and the gangplank ashore to 2915,3225; his Brimhaven option there to Brimhaven's deck (2775,3234, plane 1) and the gangplank ashore to 2772,3234) needs 0.4.0 for `assertInventory` (and `locOption`).

`brimhaven-town.json` (Karamja step K3.2, for test on 215: 30 coins from `::item`, Davon's talk (8680 at 2803,3152) opening his store (300), the Dead Man's Chest's bartender (1314 at 2797,3155) selling a Karamjan rum for 27 coins, Alfonse the waiter's talk (4920 at 2793,3188) opening the Shrimp and Parrot, Agility 10 by `::setlevel`, and the ropeswings: 23568 from 2709,3209 to Moss Giant Island at 2704,3209, and 23569 from 2704,3205 back to 2709,3205; the ropeswing tiles are guessed, so a failure there says where live puts the player) needs 0.4.0 for `assertInventory` (and `locOption`, `assertInterface`).

`brimhaven-fighters.json` (Karamja step K3.2b, for test on 215: under `::god`, Examine under `::keys on` on a Brimhaven pirate (522) on Palm Street, then Attack, a hitsplat, `::kill` and its bones; the same for a tribesman (530) in the camp west of the town; and Attack, `::kill` and the carcass for a jungle spider (3020) north of it) needs 0.5.0 for `assertHitsplat` (and `assertGroundItem`).

`brimhaven-dungeon.json` (Karamja step K3.3, for test on 215: 875 coins from `::item` paid through Saniboch's talk (2345 at 2745,3152), the entrance (20877 at 2743,3153) to 2713,9564 inside, Woodcutting 10 and a bronze axe through the first vines (21731 at 2690,9564) from 2691,9564 to 2689,9564 and back by hand, Agility 22 through the entrance pipe (60841 at 2655,9567, back by 21728 at 2655,9571) between 2655,9566 and 2655,9573, and the exit (20878 at 2714,9564) back to 2744,3152; the arrival tiles are guessed, so a failure there says where live puts the player) needs 0.4.0 for `locOption`.

`brimhaven-dungeon-monsters.json` (Karamja step K3.3b, for test on 215: under `::god`, Examine under `::keys on` on a wild dog (112) west of the dungeon's entrance, then Attack, a hitsplat, `::kill` and its bones; the same without the examine for a red dragon (247) and its dragon bones, and a steel dragon (274) and its steel bars) needs 0.5.0 for `assertHitsplat` (and `assertGroundItem`).

`agility-arena.json` (Karamja step K3.4, for test on 215: 200 coins from `::item` paid through Cap'n Izzy No-Beard's talk (5789 at 2807,3190), the hut's ladder (3617 at 2809,3194) down to 2805,9589 on level 3, a Tag of the dispenser at 2805,9579 (a ticket only when the hint arrow is over it, so the step only asks for one of the arena's messages), and the ladder (3618 at 2805,9590) back up to 2810,3194; the ladders' landing tiles are inferred, so a failure there says where live puts the player) needs 0.4.0 for `locOption`.

`agility-arena-obstacles.json` (Karamja step K3.4b, for test on 215: `::tele` straight onto the arena's platforms, the hand holds (3583 at 2759,9559) refusing below 20 Agility, then at 99, where nothing fails and every plank holds, the hand holds, the rope swing (3566 at 2766,9569), a western plank (3570 at 2769,9557), the balancing rope (3551 at 2772,9559), the pillars (3578 at 2761,9549) and the low wall (3565 at 2777,9590), each to its far side, and a climbing rope (3610 at 2771,9557) from the pit back up; the landing tiles come from the 242 map, so a failure there says where live puts the player) needs 0.4.0 for `locOption`.

`agility-arena-store.json` (Karamja step K3.4c, for test on 215: two tickets and ten vouchers from `::item`, Pirate Jackie the Fruit's Trade (5516 at 2811,3192) opening the omnishop window on row 583, a ticket's 345 Agility XP, a noted toadflax for 3 vouchers, and the Pirate's hook refused at 800; the entries' places in the list are the cache's row order) needs 0.4.0 for `clickWidget`.

`agility-arena-traps.json` (Karamja step K3.4d, for test on 215: at 99 Agility a walk south over the floor spikes (3582 at 2772,9551-9552) landing on 2772,9550, and over the pressure pad (3585 at 2772,9584-9585) landing on 2772,9583; the landing tiles are guessed as the first beyond the trap, so a failure there says where live puts the player) needs 0.2.0 for `walk`.

`cairn-isle.json` (Karamja step K4.1, for test on 215: at 99 Agility the rock slide (2231 at 2794,2979) climbed to the promontory at 2791,2979, a walk west onto the bridge (z 2979, x 2785 to 2771) ending in either the balance message or the fall's (the bridge can fail even at 99), and `::npcs` among the jungle's jogres by 2916,3050; the fall's shore tile is guessed) needs 0.4.0 for `locOption`.

`tai-bwo-wannai.json` (Karamja step K4.2, for test on 215: the Cleanup's varp, favour (varbit 907) and Murcaily's varbit (900) reset, Woodcutting 99 and a machete, Hack on the light jungle (9010 at 2770,3061) refused before Murcaily is met, his greeting at 2815,3083, the jungle hacked for a light thatch spar, the rotten fence (9025 at 2772,3064) repaired with it, his talk giving 4 trading sticks for the 0.4% favour, the Hardwood Grove's door (9038 at 2817,3083) taking 100 sticks in to 2817,3083 and letting the player out to 2816,3083 for free, and Gabooty's Trade-Co-op opening the Cooperative; the grove's tiles are guessed, so a failure there says where live puts the player) needs 0.4.0 for `locOption`.

`tai-bwo-wannai-events.json` (Karamja step K4.2b, for test on 215: Woodcutting and Mining 99, a machete, a spade and a rune pickaxe, then `::tbwevent` before each hack south of the village (light jungle 9010 at 2770,3061, 2771,3062 and 2774,3058 on the 242 map): the gout tuber plant (9033) dug for a gout tuber, the gem rock (9030 to 9032) mined three times, and a jungle spider killed under `::god` for its carcass) needs 0.5.0 for `assertGroundItem` (and `useItemOnLoc`).

`tai-bwo-wannai-broodoo.json` (Karamja step K4.2c, for test on 215: under `::god`, `::tbwevent broodoo_poison` before a hack on the light jungle at 2770,3061 and `::kill` on the green Broodoo victim (6409) for its tribal mask; the runner has no step for using an item on an NPC, so the weakness items are only the headless test's) needs 0.5.0 for `assertGroundItem`.

`tai-bwo-wannai-parcels.json` (Karamja step K4.2d, for test on 215: 25 trading sticks, 100 coins and 5 logs, Rionasta's Send-parcel (6432, wandering by 2782,3094) opening the parcel service on the deposit box screen (192), whose deposit-inventory button sends 2 logs for 20 sticks and refuses the coins; the screen is a guess, so a failure there may only mean live has its own) needs 0.6.1 for `assertInterface` and `clickWidget`.

`shilo-village.json` (Karamja step K4.3, for test on 215: Mosol Rei's Follow (8696, wandering by 2883,2951) taking the player just inside the wooden gate (a guessed tile), the broken cart (2216) climbed from the west, the metal gate (2259) walked through, Obli's talk opening his store, the river's stepping stone (16466) crossed north to south at 32 Agility (tiles inferred from the map) and a banker's Bank) needs 0.6.1 for `assertInterface`.

`shilo-village-people.json` (Karamja step K4.3b, for test on 215: 51 coins and two each of copper and tin ore, Kaleb Paramaya (5358, upstairs in the Paramaya Inn at 2863,2997) selling a jug of wine for 1, Yohnus's Coffer (5359, wandering by 2857,2965) taking 40 of 50 coins in twenties, and his furnace (29662 at 2856,2967, shown lit once the quest is done) smelting two bronze bars for 20 coins each out of the coffer, then Yanni Salika (5361, in his house by 2835,2985) talked to through his not-interested option, then Seravel (5360, upstairs in the fishing hut by 2870,2974) selling a ship ticket for 25 coins) needs 0.6.1 for `assertInterface`, `clickWidget` and `enterAmount`.

`shilo-village-travel.json` (Karamja step K4.3c, for test on 215: 1,000 coins and a Karamjan rum, Hajedy (5356 at 2779,3211) driving the cart to Shilo Village for 50, Vigroy's Pay-fare (5357 at 2834,2954) back to Brimhaven for 200, and Captain Shanks (5364 on the Lady of the Waves' deck at 2763,2961, level 1) selling a ship ticket for 20 to 50 coins and sailing to Port Sarim, the rum lost at dice) needs nothing new.

`shilo-gem-mine.json` (Karamja step K4.3d, for test on 215: the Medium Karamja Diary's reward varbit 3598 set at login, the ladder hole (23586 at 2825,2998) down to the underground gem mine, the bank deposit chest (10530 at 2842,9382) opening the deposit box, and the ladder (23584 at 2838,9388) back up) needs 0.6.1 for `assertInterface`.

`karamja-shipyard.json` (Karamja step K5, for test on 215: the Karamja Shipyard's fence gate (2438 at 2945,3041) walked through and back, the gate guard (1430 at 2944,3040) starting one of the workers' talks, ended by walking off, and G.L.O. Caranock (1460, in his hut by 2956,3025) telling the player to get out) needs nothing new.

`combat-respawn.json` (a castle man and a cow killed with `::kill`, still listed by `::respawns` until their Wiki
respawn times of 25 and 45 ticks are up) needs 0.5.0.

- `lumbridge-castle-doors.json` (the smallest, run it first) and `castle-doors-rest.json`: every door.
- `lumbridge-castle-travel.json`, `castle-stairs-all.json` and `castle-ladders-all.json`: every option on the stairs,
  ladders, trapdoor and cellar ladder.
- `lumbridge-castle-search.json`, `castle-search-rest.json` and `castle-drawers.json`: every crate, sack, chest and
  drawers.
- `castle-talk-*.json`: Talk-to on each castle NPC. Like `hans-demo.json` they turn `::keys on` and expect each
  line's `[key]`, so they pass with or without words in `data/dialogue.txt`. The man's and woman's talks go a random
  way after the first line, so those two click through the rest with `finishDialogue`.
- `castle-examine.json`: Examine on every castle NPC and some locs, with `::keys on` (each answer is its
  `[examine....]` key).
- `castle-take-items.json`: empties the inventory, takes every castle item spawn and checks the inventory after each.
  An item taken less than 100 ticks before is not back yet, so each Take waits up to 70 s.

The equipment and ground item checks need 0.6.0 (`itemOption`, `wornOption`, `clickWidget`, `assertEquipment`,
`assertWidgetText`, `assertPose`, `logout`) and start from `::scenario lumbridge-bare`, ending with `::reset`:

- `equipment-wield.json`: Wield a bronze axe (worn, on the model, the combat tab says Axe), the stats screen's
  bonuses, Equip a shield from the stats screen, a two-handed sword taking the shield off, the whip's 70 Attack, the
  whip still worn after a logout, and Remove.
- `ground-drop-take.json`: drop an axe, see it on the ground, take it back.
- `lumbridge-bury-bones.json`: bury two bones, 4.5 Prayer XP each.
- `scatter-ashes.json`: scatter vile and infernal ashes, 25 and 110 Prayer XP.
- `rotten-potato-eat.json`: the rotten potato's Eat menu: Set all stats to 50 one skill a tick, Heal me after a `::hit`, and Wipe inventory keeping the potato. Teleport to player needs a second player and Spawn NPC would leave an NPC in Lumbridge, so the headless tests cover them.
- `rotten-potato-peel.json` (needs 0.24.0): the rotten potato's Peel, Teleport to a tile and Spawn an item through the text prompt (`enterText`), then Bank menu opening the bank on the Lumbridge spawn.
- `rotten-potato-slice.json`: the rotten potato's Slice, God mode and Sure hits on and off, then Reset ending the scenario. The XP rate and scenario prompts are text, covered headless.
- `rotten-potato-mash.json`: the rotten potato's Mash, Kill me dying to a hit of every hitpoint. Kick me out ends the runner's session, so the headless tests cover it.
- `rotten-potato-use.json`: the rotten potato's Use, coins used on it and it used on bones, both deleted. The potato used on a player needs a second account, so the headless tests cover it.
- `lumbridge-bank.json`: at a castle bank booth, deposit, withdraw 5 and as notes, deposit the inventory, log out and
  back in and take out what is still banked. It can't type an amount, so Withdraw-X isn't in it.
- `lumbridge-bank-tabs.json`: from `::scenario lumbridge-bank-tabs`, a tab with a placeholder that takes the logs back
  into their slot, Collapse tab, bank fillers and Clear-All's confirmation. The runner can't drag, so items aren't
  moved into tabs here.
- `lumbridge-deposit-box.json`: the castle's deposit box (Deposit-1, the 5 button, Wield from the extra option, a worn
  slot's Bank), then the bank's worn items view (its bonus lines, Wield, Remove and Deposit) and the banker's PIN
  settings screen.
- `lumbridge-shops.json`: the Lumbridge General Store (Value, Buy 1 and selling a pot back for nothing, the Quantity 5
  button, Sell 50) and Bob's Brilliant Axes (a pot refused, a bronze axe bought and sold back).
- `lumbridge-talk-shopkeepers.json`, `lumbridge-talk-sheared-ram.json`, `lumbridge-talk-donie-gee.json`,
  `lumbridge-talk-tutors.json`, `lumbridge-talk-townsfolk.json`: talk to each of the town centre's NPCs through every
  option with `::keys on`, checking each line's key (the Sheared Ram's needs 0.8.0 for `assertVarbit`).
- `lumbridge-freds-farm.json`: Fred the Farmer's talk (with `::keys on`), an onion picked from his patch, a sheep
  sheared for wool that the client then shows as sheared, and eight chickens killed for their feathers.
- `lumbridge-mill.json`: Millie Miller's and Gillie Groats' talks (with `::keys on`), wheat picked into grain, the
  grain up Mill Lane Mill's ladders into the hopper and through the controls into two pots of flour (checking
  varbits mill_flour and mill_showflour), Gillie's talk when milking with no bucket, and a dairy cow milked into two
  buckets. Needs 0.8.0 for `assertVarbit`.
- `lumbridge-ducks.json`: Examine (with `::keys on`) on a drake and a duck on the River Lum, the ducklings, the
  attackable duckling at the pond by Fred's farm and the duck and drake that walk on Groats' farm; Attack on a drake
  on the water says it can't be reached, and `::kill duck` shows the duck's death animation.
- `lumbridge-east.json`: east of the River Lum: Barfy Bill's talk (with `::keys on`) for a player below level 12
  Woodcutting, Examine on Bill, a giant spider and a goblin, and `::kill goblin` showing the goblin's death animation
  and leaving its bones, which are then taken.
- `lumbridge-swamp.json`: Lumbridge Swamp: Examine (with `::keys on`) on a level 6 giant rat, a frog, a big frog, a
  giant frog, the level 5 goblin and the unicorn; `::kill` on a giant rat (its death animation, then its raw rat meat
  taken) and a giant frog (its big bones taken); Father Urhney's spare ghostspeak amulet, given once; the four
  adventurers' talks; the candle seller refusing a player with no coins, then selling a lit candle for 1000; and the
  Mining and Fishing tutors' basics (with a pickaxe and a net carried), the Mining tutor's quests and the small net
  fish.
- `lumbridge-swamp-rest.json`: Misthalin piece 7 step 1: through the swamp shed's door and back, its tools giving a
  spade (by the menu) then a rake, a water talisman refused at the Water Altar's ruins (with `::keys on`), the River
  Lum's raft by Grapple (crossbow and mith grapple) and back by Jump-to, the stepping stone to the desert and back at
  66 Agility, and one coal from the west swamp mine.
- `light-sources.json`: Misthalin piece 7 step 2a: a tinderbox lights a candle and Extinguish puts it out, an oil
  lantern refused below 26 Firemaking then lit, a candle put into an empty candle lantern, and an unlit torch lit on
  Lumbridge Castle's range (with `::keys on`).
- `swamp-caves.json`: Misthalin piece 7 step 2b: the Lumbridge Swamp Caves' dark hole refusing until a rope is
  tied, down and back up the climbing rope, a candle flaring and exploding in the north-west gas, the insects' warning
  and swarm with no light until the candle is lit again, and through the tunnel to the Chasm of Tears (with `::keys on`).
- `swamp-caves-monsters.json`: Misthalin piece 7 step 3a: a cave slime refusing an attack below Slayer 17 and
  killed at 17 for its swamp tar, a cave goblin's plea and the promise not to hurt it, and the west spot's Small Net
  refused below 33 Fishing then netting frog spawn or swamp weed (with `::keys on` and `::god on`).
- `swamp-caves-slayer.json`: Misthalin piece 7 step 3b: a wall beast grabbing a player with no helmet and coming out
  of its hole to fight one in a spiny helmet, and a rockslug held at 1 hitpoint (with `::keys on` and `::god on`; the
  bag of salt that finishes it is in the headless test, as the runner has no item-on-NPC step).
- `slayer-tasks.json`: Slayer step 1: `::slayer task` giving 2 cows from Vannaka, the enchanted gem's Check, each cow
  killed counting down with Slayer XP, and the last completing the task with the streak up (with `::keys on`).
- `slayer-masters.json`: Slayer step 2: Aya in Burthorpe giving a new account a task by Assignment, telling what is
  left of it when asked again, and the enchanted gem's Check agreeing (with `::keys on`). Vannaka's gate, the tips,
  Aya's swap and the combat check are in the headless test.
- `slayer-masters-step3.json`: Slayer step 3: Steve at the Stronghold Slayer Cave's entrance turning away a player
  under combat 85, then giving a task with no tip at 99 (with `::keys on`). Mazchna, Chaeldar, Kuradal and the cancel
  offer are in the headless test.
- `slayer-rewards.json` (needs 0.8.0 for `assertVarbit`): Slayer step 4: Vannaka's Rewards option opening the rewards
  screen with him in focus and the points it shows. The unlocks, cancel and block are in the headless test, as their
  confirm box only exists once the client has drawn the clicked unlock.
- `slayer-rewards-shop.json` (needs 0.8.0 for `assertVarbit`): Slayer steps 4 and 5 at Vannaka in Edgeville Dungeon:
  Trade and Talk-to's Look at shop opening the Slayer Equipment shop, Rewards opening the rewards screen, and its Buy
  tab's slayer ring and broad bolts paid for in points (with `::keys on`). The unlocks, cancel and block are in the
  headless test, as their confirm box only exists once the client has drawn the clicked unlock.
- `slayer-helm.json`: Slayer step 5b: a black mask worn, a cow punched at 60 in every skill 7/6 as accurately and
  hard on a cows task and plain off it, read off `::combat`.
- `slayer-superior.json` (needs 0.8.0 for `assertVarp`): Slayer step 6: a chasm crawler put out with `::slayer
  superior` on a cave crawler task, its message by key and its kill counting one off the task (with `::keys on`).
- `slayer-helmet.json`: Slayer step 7: the Slayer helmet refused without Malevolent Masquerade, then assembled from a
  charged black mask and its six parts at 55 Crafting, its Check, and Disassemble giving back an uncharged black mask
  and the parts (with `::keys on`). The level, missing-part, no-room, worn Check and imbued cases are in the headless test.
- `ham-hideout.json`: Misthalin piece 7 step 4a: the H.A.M. Hideout's trapdoor locked, picked open at 99 Thieving
  with a lockpick, climbed down and back up by the ladder, a H.A.M. member pickpocketed, and Jimmy's cell door locked
  from outside and picked from inside (with `::keys on` and `::god on`; the concussions are in the headless test).
- `thieving-t1a.json`: Thieving 2 step T1a: a farmer pickpocketed at 99 with the gloves of silence and its coin
  pouches opened, Check on carried gloves and a dodgy necklace, and an Al Kharid warrior and an Edgeville guard
  pickpocketed (with `::keys on` and `::god on`; the gloves' wear and the necklace's saves are in the headless test).
- `ham-storerooms.json`: Misthalin piece 7 step 4b: the H.A.M. Storerooms' hidden trapdoor climbed down, the
  south-east room's door locked and picked, its chest opened with a steel key, the door opened from inside, a crack
  squeezed through both ways, a guard pickpocketed and the ladder back up (with `::keys on` and `::god on`; the guards
  attacking a picker and settling are in the headless test).
- `digsite.json`: Misthalin piece 7 step 9a: a Digsite workman, the three students, Elissa and the Panning guide talked
  to as after The Dig Site, two signposts read, Captain Errdo by his crashed glider, Ed Wood, the barge foreman, the
  canal's barge guard refusing Quick-Travel and helping the player aboard, the Lead Navigator refusing Fossil Island by
  Travel and by talk, the Junior Navigator, Disembark, Embark and leaving by talk, the workers' gate east of Varrock
  turned away without Kudos (by the gate and by its guard), and the teddy student and a workman pickpocketed (with
  `::keys on`; the menus' other paths, the busy overhead lines and the pickpocket loot are in the headless test, the
  tables and spawns in the unit tests).
- `digsite-digs.json`: Misthalin piece 7 step 9b: a specimen tray searched with no jar and a trowel used in it, soil dug
  at a training site and a workman stopping a spade and a brush there, level 1 refused without gloves and then without
  boots and dug once both are worn, a rock pick refused there, level 2 refusing a trowel and dug with the rock pick, level
  3 refused without a jar, the specimen-jar sacks giving a jar and then nothing, the other sacks, a buried skeleton
  searched and a trowel on it, level 3 dug, the tray searched with the jar, and the panning tent's tray taken, used at
  a panning point, refused when full and its mud searched (with `::keys on`; the XP and a missing workman are in the
  headless test, the finds tables and site maps in the unit test).
- `exam-centre.json`: Misthalin piece 7 step 10: two examiners (a lost trowel given back, then refused with one
  carried), the Researcher, a bookcase, Terry Balando's Digsite talk, both cupboards, the west winch without a rope,
  without 10 Agility and then down with the rope kept, a silver rock mined, the rope back up, the private dig's winch
  down by Doug Deeping, his talk and Steal-from, and his rope back up (with `::keys on`; finds used on Terry are in the
  headless test, as the runner has no item-on-NPC step).
- `misthalin-sweep.json`: Misthalin piece 7 step 12a: Johanhus Ulsbrecht's talk, a seated H.A.M. member and a guard
  answering the menu, the hideout's empty boxes, nettles stinging bare hands and picked with gloves on, a coop's egg, an
  empty crate by the Digsite barge, and one of the new goblins north-west of Lumbridge Castle to attack (with
  `::keys on`; Jimmy the Chisel and the random answers are in the headless test).
- `misthalin-walk.json`: Misthalin piece 7 step 12b: the piece's roads walked in stages of at most 4 tiles on the
  server's own pathing, teleporting between four legs: Lumbridge Castle north past the farms into Varrock; the castle to
  the H.A.M. Hideout's trapdoor; Varrock's east gate north to the Lumber Yard, through the members' gate and Silvarea to
  Paterdomus; the east gate south through the Digsite's gate to the Exam Centre and north through the digs to the barge.
  Combat level 126 and `::god on` for the dark wizards, `::reset` at the end. Takes about five minutes.
- `farming-allotment.json`: Farming step 1: with `::scenario farming`, Falador's north-west allotment (every patch
  overgrown, the farming clock held with `::farmclock pause`) raked, planted with potatoes, watered, grown with `::farmtick 8` and harvested until it is empty (the backpack emptied but for a
  spade and Farming set to 50 first, so the crop fits and no level-up box stops it), each stage read off `farming_transmit_a` (varbit 4771), with
  `::keys on` and `::reset` at the end. Needs 0.8.0 for `assertVarbit`.
- `farming-herb-flower.json`: Farming step 2: with `::scenario farming`, Falador's flower patch planted with
  limpwurt, watered, grown with `::farmtick 4` and picked once, the backpack emptied for a rake, a dibber and a guam seed, and its herb patch planted with guam, grown with
  `::farmtick 16` and picked with a spade until it is empty (the backpack emptied but for a spade and Farming set to 50
  first, so every herb fits and no level-up box stops it), read off varbits 4773 and 4774, with `::keys on` and
  `::reset` at the end. Needs 0.8.0 for `assertVarbit`.
- `farming-disease.json`: Farming step 3: with `::scenario farming`, compost on Falador's north-west allotment
  (the bucket back), potatoes planted and grown a stage, made ill with `::farmdisease` and cured with a plant cure (the
  vial back), made ill again and left to die over `::farmtick 4`, and cleared with a spade, read off varbit 4771, with
  `::keys on` and `::reset` at the end. Needs 0.8.0 for `assertVarbit`.
- `farming-tree.json`: Farming step 4: with `::scenario farming` and `::tele` to Lumbridge's tree patch, a plant pot
  filled, an acorn planted in it, watered and grown into a sapling with `::farmtick 1`, the sapling planted with a
  spade, grown with `::farmtick 32`, checked, chopped to its stump (Woodcutting 99, the backpack emptied but for the axe) and the
  stump dug up for four roots (the pack emptied again); then another sapling made ill with `::farmdisease` and pruned with secateurs, read off
  varbit 4771, with `::keys on` and `::reset` at the end. Needs 0.8.0 for `assertVarbit`.
- `farming-fruit-tree.json`: Farming step 5: with `::scenario farming` and `::tele` to Catherby's fruit tree patch, an
  apple sapling planted in ultracompost (with `::farmdisease off`), grown with `::farmtick 192`, checked, its six apples picked, a seventh grown
  with `::farmtick 8` and picked, the bare tree chopped down and its stump cleared; then another sapling made ill with
  `::farmdisease` and pruned with secateurs, read off varbit 4771, with `::keys on` and `::reset` at the end. Needs
  0.8.0 for `assertVarbit`.
- `farming-hops-bush.json`: Farming step 6: with `::scenario farming` (and `::farmdisease off`), `::tele` to the
  Lumbridge hops patch: four hammerstone seeds planted, watered, grown with `::farmtick 8` and harvested to the last
  hop, then three jute seeds planted; `::tele` to the Champions' Guild bush patch: a redberry bush grown with
  `::farmtick 20`, checked, its berries picked, one grown back with `::farmtick 4` and picked, the bare bush cleared;
  then another made ill with `::farmdisease`, pruned with secateurs, grown, checked and dug up with Clear while it
  still has berries, read off varbit 4771, with `::keys on` and `::reset` at the end. Needs 0.8.0 for `assertVarbit`.
- `farming-compost-bin.json`: Farming step 7: with `::scenario farming` and `::tele` to the Falador compost bin, 15
  weeds put in, the bin closed, rotted with `::farmtick 16`, opened and emptied into 15 buckets of compost; then 15
  watermelons made into supercompost, turned to ultracompost with 25 volcanic ash, a bucket taken and the rest dumped,
  read off varbit 4775, with `::keys on` and `::reset` at the end. Needs 0.8.0 for `assertVarbit`.
- `farming-gardeners.json`: Farming step 8: with `::scenario farming` and `::tele` to Lumbridge's tree patch, Fayeth
  refusing an empty patch, taking a noted basket of tomatoes through Pay to look after an oak, chopping the grown oak
  down for 200 coins from her menu, and opening Farming Supplies, read off varbit 4771, with `::keys on` and `::reset`
  at the end. Items used on a gardener or Tool Leprechaun are in the headless test only (no use-item-on-NPC step).
- `farming-tool-store.json`: Farming step 9: with `::scenario farming` and `::tele` to Lumbridge's tree patch, the Tool
  Leprechaun's Deposit-all with nothing to store, "Yes please." opening his store (125 and 126), six rakes stored by
  Store-1 and Store-5 and three taken back by Remove-X, 300 noted compost stored with the All button and taken back with
  Banknotes, and a second watering can refused, read off the store's varbits. Exchange opening it is `farms-roads.json`'s;
  closing it is the headless test's (a walk click with the store open found no Walk here on 215), with `::keys on` and `::reset` at the end. Needs 0.11.0 for `enterAmount` (and 0.8.0 `assertVarbit`).
- `farms-roads.json`: Misthalin piece 7 step 5: from Lumbridge to Varrock by `::tele`, Fayeth and a Tool Leprechaun
  by the castle, Seth Groats, Vasquen, Dreven, Tarquin at the canoe station, Rat Burgiss on the road and Treznor by the
  palace talked to, the gardeners' empty patches and Farming Supplies, and the leprechauns' store refused (with `::keys on`; the spawn counts are
  in the unit test, Tarquin's higher-level talk in the headless test).
- `lumber-yard.json`: Misthalin piece 7 step 6: the Lumber Yard's broken fence climbed both ways, oak planks made at
  the Sawmill by talk (with too few coins for all, so he names his fee), Buy-plank refused without teak logs, his shop on
  Trade, a mewing crate, a crate and a barrel searched, an earth talisman used on the Earth Altar's ruins, Tolna talked to
  and a hole in his rift and a warning sign used (with `::keys on`; the spawns are in the unit test).
- `tolnas-rift.json`: Misthalin piece 7 step 6b: one of Tolna's rift's holes refused, the rope down into the dungeon's
  lobby, an angry giant rat, a fear reaper, a confusion beast and a hopeless creature fought in their four rooms (the rat
  nearest the rope dropping bones; the others' attack animations and `::fight`), and the rope back up beside Tolna (with `::keys on`
  and `::god`; the spawns are in the unit test).
- `paterdomus.json`: Misthalin piece 7 step 8: Paterdomus's front doors opened through, the north spiral stairs and
  the ladder up to the top floor's bucket and back down the south stairs, the trapdoor north of the temple into the
  mausoleum and its west gate, Drezel handing back the wolfbane dagger and the library key and then talking, Ivan
  Strom handing over Drakan's medallion and saying goodbye, the Holy barrier and the ornate railing refused, and the
  secret library's trapdoor and ladder (with `::keys on`; the full backpack, Ivan's long talk and the stairs' tiles are
  in the headless test).
- `silvarea.json`: Misthalin piece 7 step 7: Varrock's members' gate opened (both leaves) and walked through, a
  limestone rock mined at 99 through its three stages and back whole, a bat killed for its bones, the Odd Old Man
  handing back a ram skull helm then a bonesack and then talking about his sorting, his wish-list read, and the
  trapdoor to Zemouregal's base refused (with `::keys on`; the restore times and spawns are in the headless and unit
  tests).
- `thieving-t1b.json`: Thieving 2 step T1b: a Knight of Ardougne, a hero, a paladin, a warrior, a watchman, a gnome and
  a rogue pickpocketed at 99, each reached by `::tele` (with `::keys on` and `::god on`; the tables, extras, stuns and
  the room check are in the headless and unit tests).
- `thieving-t1c.json`: Thieving 2 step T1c: a cave goblin, a Fremennik citizen, a bandit, a wealthy citizen, a vyre,
  an elf and a TzHaar-Hur pickpocketed at 99, each reached by `::tele` (with `::keys on` and `::god on`; the heat and
  the ice gloves are in the headless test).
- `thieving-t2.json`: Thieving 2 step T2: East Ardougne's 10-coin chest set off, searched and left empty, and its
  house's north door gone through from inside, found locked from outside and picked (with `::keys on` and `::god on`;
  the other chests, the traps' damage and the trapped doors are in the headless and unit tests).
- `thieving-t3.json`: Thieving 2 step T3: East Ardougne market's six stalls each found and its level asked for at
  Thieving 1 (with `::keys on`; the loot, the keepers and the guards who see a theft are in the headless and unit tests).
- `al-kharid-toll-gate.json`: Al Kharid step 1: Open on the toll gate from both sides with no coins, a Border
  Guard's talk (with `::keys on`) that ends with the player through the gate, and the palace's west large doors
  opened together and shut again, and the curtain upstairs in the palace opened and shut.
- `al-kharid-bank.json`: Al Kharid step 2: Bank on a booth (logs deposited), a banker's talk (with `::keys on`) that
  opens the bank (logs withdrawn), and a banker's Bank across the booth, with a relog between each to close the bank
  (an open bank hides the bankers from the mouse).
- `al-kharid-shops.json`: Al Kharid step 3: Trade with each of Al Kharid's seven shops (the General Store, Zeke,
  Dommik, Louie Legs, Ranael, the Gem trader and Ali Morrisane), buying one of the first item and selling it back,
  Ali's junk sold as his shop closes, then Louie Legs's talk (with `::keys on`) into his shop.
- `al-kharid-traders.json`: Al Kharid step 4: a kebab bought from Karim through his talk (with `::keys on`) and
  eaten, and silk haggled down to 2 gp from the Silk trader.
- `al-kharid-tanning.json`: Al Kharid step 4b: Ellis's talk (with `::keys on`) with cowhides carried, into the
  tanning screen; Tan 1, then Trade and Tan All, turning three cowhides into soft leather for a coin each.
- `al-kharid-palace.json`: Al Kharid step 5 (with `::keys on`): Chancellor Hassan's and Prince Ali's after-quest
  lines, a big window refused by Hassan, and a Keris bought from Osman for 20,000 coins.
- `al-kharid-fighters.json`: Al Kharid step 6 (with `::keys on`): Examine on an Al Kharid warrior, a man and a
  scorpion; a warrior killed for its bones and a scorpion killed, each put in on a quiet tile; Al the Camel's talk.
- `al-kharid-mine-fish.json`: Al Kharid step 7: gold and silver ore mined at 99 in the Al Kharid mine, shrimps netted
  at a Small Net spot by the sea, and the boxes at Ali Morrisane's stall searched (with `::keys on`).
- `al-kharid-shantay-pass.json`: Al Kharid step 8 (with `::keys on`): the outlaw's arrest with no coins, which ends
  in Port Sarim's prison, and its lock picked at Thieving 99; the Shantay Pass gate refused without a pass, a pass bought with Buy-pass, Shantay's shop, the gate with a pass (the desert isn't built yet), and the bank chest.
  Needs 0.6.1 for `assertInterface`.
- `al-kharid-arena-glider.json`: Al Kharid step 9 (with `::keys on`): Captain Dalbur's Glider and his talk's glider
  answer end at the stub message, Arena Guard Fronk, the Duel Guide and the 1v1 Tournament Guide talk, and the
  recruitment board and the staging area steps say the Arena isn't open yet.
- `edgeville-town.json`: Edgeville step 1 (with `::keys on`): the grange's large doors opened and shut, its haystack
  searched (any of the three outcomes), a coffin in the mausoleum opened and shut, the leather gloves taken, a wardrobe
  in the east house opened, searched and shut, Cross on the Wilderness Ditch refused, and the bank opened from a
  banker's talk and from a booth.
- `edgeville-shops.json`: Edgeville step 2 (with `::keys on`): a knife bought and sold back at the General Store, its
  assistant's talk into the shop, an anti-dragon shield bought and sold back at Oziach's, two of his talk's options,
  Richard's talk into his shop for a cape bought and sold back, then a yew chopped, a bronze bar smelted at the furnace
  and two shrimps cooked on Evil Dave's stove.
- `edgeville-people.json`: Edgeville step 3a (with `::keys on`): Doris's talk, the Basement of Doom's trapdoor opened,
  shut, opened and gone down, Evil Dave's talk, the cellar stairs back up, Lucien's and Hari's talk, the canoe station's level check,
  and the refusals on the fairy ring, Soul Wars portal and Death's Domain.
- `edgeville-outlaws.json`: Edgeville step 3b: an outlaw in the camp attacked (a punch and a hitsplat), killed with
  `::kill` and leaving bones.
- `edgeville-monastery.json`: Edgeville step 4 (with `::keys on`): the ladder's refusal and the Abbot's join menu at
  30 and 31 Prayer (`assertVarbit` 4907), the climb, a monk's robe top taken, the altar, Brother Jered, the climb down,
  the Abbot's and a monk's heal, Brother Althric and a cabbage picked. Needs 0.8.0 for `assertVarbit`.
- `barbarian-village.json`: Edgeville step 5 (with `::keys on`): a bronze med helm bought from Peksa, wool spun,
  a pot thrown on Tassie's wheel and fired in her oven, Tassie's talk, the lookout tower's ladders up to Hunding and
  down, and the talk of Atlas, Litara, Checkal and Sigurd.
- `barbarian-fighters.json`: Edgeville step 7 (with `::keys on` and `::god on`): a barbarian's line and his attack
  after it, Gunthor the brave fighting back, read off `::npcs`, and the goblins and unicorns in their places.
- `barbarian-mine-fish.json`: Edgeville step 8 (with `::keys on`): tin and coal mined, a fish lured from the River
  Barbarian's spot (1526) and cooked on the permanent fire, and the tower's ladder still climbing.
- `cooks-guild.json`: Edgeville step 9 (with `::keys on`): the Head chef turning away 1 Cooking at the front door
  and letting in 32 in a chef's hat, the spiral stairs up and down, grain through the hopper into a pot of flour, the
  north-east room's door refusing below 99 and letting 99 through, its range, the Head chef's cape and hood bought for
  99,000 coins, and Romily Weaklax's Pie Shop.
- `edgeville-dungeon.json`: Edgeville step 10 (with `::keys on` and `::god on`): down the trapdoor south of the bank,
  a level 18 zombie killed for its bones, iron mined, a metal gate opened, the north gate refusing, the odd looking
  wall pushed through, and back up the ladder.
- `hill-giants.json`: Edgeville step 11 (with `::keys on` and `::god on`): the brass key taken, the shed's door
  locked and then unlocked with it, the ladder down, a hill giant killed for its big bones, Obor's gate refusing, and
  back up.
- `stronghold-of-security.json`: Edgeville step 12 (with `::keys on` and `::god on`): down the entrance in the
  Barbarian Village mine, the Dead Explorer's notes, the portal to the reward room at combat level 34, the Gift of
  Peace claimed once (2,000 coins, `assertVarbit` 2309), a pair of Gates of War passed without a question, and back up
  the reward room's ladder.
- `catacomb-of-famine.json`: Edgeville step 13a (with `::keys on` and `::god on`): down the Vault of War's ladder,
  back up and down again, the Grain of Plenty claimed once (3,000 coins, `assertVarbit` 2310), its portal, a pair of
  Rickety doors passed without a question, and up a rope back to the start of the floor.
- `pit-of-pestilence.json`: Edgeville step 13b (with `::keys on` and `::god on`): down the Catacomb of Famine's
  ladder and back up the dripping vine, the Box of Health claimed once (5,000 coins, `assertVarbit` 2311), its portal,
  a pair of oozing barriers passed without a question, and up the goo covered vine back to the start of the floor.
- `sepulchre-of-death.json`: Edgeville step 14a (with `::keys on` and `::god on`): down the Pit of Pestilence's
  dripping vine and back up the Boney ladder, the portal refused, the notice, the Cradle of Life searched twice (the
  Stamp emote, `assertVarbit` 2312, then fancy boots and fighting boots), its portal, a pair of portals of death passed
  without a question, and up a bone chain back to the start of the floor.
- `skull-sceptre.json`: Edgeville step 14b (with `::keys on` and `::god on`): the four pieces joined into the skull
  sceptre, Divine and Invoke (to the Stronghold's entrance), Solztun's imbue once he sees fancy boots (`assertVarbit`
  5638), and the imbued sceptre charged with the bone fragments a chisel breaks a piece into.
- `edgeville-examine.json`: Edgeville step 15: Examine (`::keys on`) on Gunthor the brave, the Barbarian anvil,
  Edgeville's furnace, Abbot Langley and the Cradle of Life on the Stronghold of Security's fourth floor.
- `edgeville-multi.json`: Edgeville step 6: the multi-way icon's varbit (`assertVarbit` 4605) on in Barbarian
  Village, off at Edgeville bank and on again after walking back in over the village's north edge, on the road from Edgeville. Needs 0.8.0 for
  `assertVarbit`.
- `draynor-village.json`: Draynor step 1: the pig pen's gate opened (both leaves) and shut, Morgan's stairs up and
  down with garlic from his cupboard, the Wise Old Man's stairs, Aggie's wardrobe and her cheese and tomato on the
  ground, and the bank opened from a banker's talk (`::keys on`) and from a booth. Needs 0.6.1 for `assertInterface`.
- `varrock-city.json`: Varrock step 1 (with `::keys on`): in through the south gate, a house's poor door opened and
  shut, a north-climbing and a south-climbing straight staircase up and down, a ladder, drawers opened, searched and
  shut, Pet on a stray dog and a man's talk.
- `varrock-banks.json`: Varrock step 2 (with `::keys on`): logs banked at a West Bank booth and taken back through a
  banker's talk, Knock-at on the West Bank's locked door, and the East Bank opened through a banker's Bank and a booth.
- `varrock-grand-exchange.json`: Varrock step 3 (with `::keys on`): a Grand Exchange clerk's Exchange, History and
  Talk-to (setting up offers), an exchange booth's Collect, a banker's Collect and a bank booth's Bank.
- `varrock-shops.json`: Varrock step 4: Trade at the Swordshop, Horvik's, Lowe's and Zaff's, buying one item at each
  and selling it back, then each keeper's talk (with `::keys on`) into their shop.
- `varrock-stores.json`: Varrock step 5: Trade at the General Store, Aubury's, Thessalia's, the Fancy Clothes Store
  and Ye olde Tea Shoppe, buying one item at each and selling it back, then each keeper's talk (with `::keys on`) into
  their shop.
- `varrock-traders.json`: Varrock step 5b (with `::keys on`): Benny's newspaper bought for 50 coins, a fur bought
  from Baraek for 20 and sold back to him for 12, the Apothecary's hair potion topic and back to his menu, and (step
  5c) a strength potion bought on his potions screen.
- `varrock-palace.json`: Varrock step 6 (with `::keys on`): King Roald, Aeonisig Raispher, Sir Prysin, Queen
  Ellamaria, Reldo and three of the library's bookcases, the altar, Ambassador Ferrnook, Captain Rovin, the roof by
  ladder and the training Captain, then down the spiral stairs to the ground floor.
- `palace-garden.json`: post-quest step 1 (with `::scenario farming`, `::keys on` and `::farmclock pause`): Varrock
  Palace's garden as Garden of Tranquillity leaves it (varbits 983, 963 and 964), the White Tree's four fruit picked one
  by one (varbit 985 from 12 to 8) and grown back with `::farmtick`, the trellis shortcut climbed in and out at Agility
  35, and Marlo's mended house (varbits 10568 and 10569), with `::reset` at the end.
- `phoenix-gang.json`: post-quest step 2 (with `::scenario lumbridge-bare` and `::keys on`): Straven handing over a
  spare weapon store key and his treasures, thieving and go talk, the Phoenix Gang hideout's door both ways, its empty
  chest and its ladder up, the weapon store's door locked without the key and through with it, the Weaponsmaster's talk
  and his `[weaponsmaster.stravens]` on a crossbow taken upstairs, Katrine's `[katrine.phoenix_scum]` and the Black Arm
  Gang's inner door locked, with `::reset` at the end.
- `guidor-bea.json`: post-quest step 3 (with `::scenario lumbridge-bare` and `::keys on`): Guidor's gate both ways,
  his bedroom door refused with Julie's four lines, then through in the priest gown (426 and 428 worn) to his talk and out
  again, Farmer Bea's talk every way ending in her shop (interface 300), Swap-darts refused at 34 wasp darts and a bag of
  Bea's supplies for 35, and the bag opened, with `::reset` at the end.
- `culinaromancers-chest.json`: post-quest step 5 (with `::keys on`): the Culinaromancer's Chest's Bank (interface 12),
  Collect (402), Buy-food and Buy-items (300) in Lumbridge Castle's cellar, then the Wizards' Tower basement's altar bare
  (varbit 2130 at 1) and its Search's `[game.nothing_interesting]`.
- `dorgeshuun-tunnels.json`: post-quest step 6 (with `::scenario lumbridge-bare` and `::keys on`): Lumbridge Castle
  cellar's hole refused at Agility 12 and squeezed through both ways at 13, Kazgar's Mines, Mistag's talk with no ore
  and then buying 3 iron and a silver for 100 coins, Nardok's Trade (interface 300), Mistag's Watermill, the tunnel to
  the water mill cellar both ways, its ladder up to Groats' farm, an empty machine-part crate there and the trapdoor
  back down, Dartog's talk to the cellar, the hole between the Goblin Maze and the Swamp Caves both ways, and Sigmund's
  chest's `[lost_tribe.chest_found]`, with `::reset` at the end.
- `digsite-camp.json`: post-quest step 7 (with `::scenario lumbridge-bare` and `::keys on`): a Digsite bush's
  `[digsite_camp.bush_nothing]`, the teddy from its bush, the panning tent's chest locked, then opened with the chest key
  (709), searched for chemical powder and closed, the barrel's sealed line, a trowel opening it (varbit 2547 at 1) and a
  vial filled with unidentified liquid as the lid goes back, and the stone tablet taken in the dungeon's after-quest copy
  and refused once owned, with `::reset` at the end.
- `champions-challenge.json`: post-quest step 9 (with `::keys on`): Larxus with a giant champion scroll held, the duel
  arranged by `::varp` (the runner can't use an item on an NPC), the Champion Statue opened and climbed down, the giant
  champion killed (varp 617's bit set and the scroll taken), the portcullis and ladder out, and the Chest of Champions'
  lamp rubbed, with varp 617 cleared at the end.
- `tears-of-guthix.json`: post-quest step 10 (with `::keys on`): the Lumbridge Swamp Caves' tunnel down to the Chasm of
  Tears, both rock slopes crossed, Juna's Story with the last visit cleared, a game shortened to 20 quest points
  collecting at a weeping wall, and the drink's skill message by Juna.
- `cats.json`: post-quest step 13 (with `::keys on`): a pet kitten dropped to follow (varp 448 holding its item),
  stroked from Interact, asked its age from Talk-to and picked up again, with the cat varps cleared at the end.
- `rat-pits.json`: post-quest step 14 (with `::keys on`): Hooknosed Jack's About the pits topics and the manual he
  hands over, then down the manhole to the Varrock rat pits and back up their ladder.
- `killerwatt-plane.json`: post-quest step 15 (with `::keys on`): Professor Oddenstein's warning at the rift on Draynor
  Manor's top floor, through to the Killerwatt plane, and back by the Portal Home.
- `post-quest-leftovers.json`: post-quest step 16 (with `::keys on`): Rat Burgiss's broken cart searched, and ogre
  bellows filled at the Lumbridge Swamp's bubbles by Suck and by using one on them, and Lucien's door opened, walked
  through and shut again behind the player.
- `sourhog-cave.json`: post-quest step 8: the strange hole east of Draynor Manor climbed down into the Sourhog Cave,
  the blockage climbed over both ways, and the exit rope climbed back up beside the hole.
- `varrock-churches-inns.json`: Varrock step 7 (with `::keys on`): Pray-at at the church's altar and the chapel's
  chaos altar, Father Lawrence, Elsie upstairs in the church, the Mage of Zamorak, a beer bought at each of the three
  inns, the Blue Moon cook's cabbage and the Jolly Boar cook's jokes.
- `varrock-townsfolk.json`: Varrock step 8a (with `::keys on`): Romeo, Shilop, Aris, Iffie, the Town Crier, Dr Harlow,
  Jonny the Beard, Charlie the Tramp given a coin, Draul Leptoc, and a kitten bought from Gertrude for 100 coins.
- `varrock-fitzharmons.json`: Varrock step 8b (with `::keys on`): Dimintheis handing back family gauntlets, Johnathon
  turning them into chaos gauntlets for 25,000 coins through his Gauntlets option, his talk, and Old Man Yarlo.
- `varrock-museum.json`: Varrock step 9a (with `::keys on`): the museum's curator (treasure and medallion topics) and
  information clerk (Kudos, then a museum map), the first and second floors by their straight stairs and back, the
  Natural History floor and back, the cleaning area's gate through its guard and out, and the back entrance's guard and
  its double doors.
- `varrock-museum-people.json`: Varrock step 9b (with `::keys on`): Historian Minas's information topic, Torrcs,
  Art Critic Jacques and the teacher and pupil on the second floor, then on the Natural History floor Orlando Smith, a
  schoolboy and a natural historian (his first talk ended, then his later greeting and menu).
- `varrock-champions-guild.json`: Varrock step 10 (with `::keys on`): in through the Champions' Guild's door past the
  Guildmaster's greeting, his talk, upstairs to buy at Scavvo's and Valaine's (selling to Valaine, who buys anything),
  their talk, down the trapdoor to the basement and back up its ladder, and out of the door again.
- `varrock-fighters.json`: Varrock step 12 (with `::keys on`): a mugger put in beside a level 3 account attacks it
  unprovoked and is killed for its bones; a thief, the Black Knight and a grizzly bear are put in and killed (the bear
  always drops its fur); the Blue Moon Inn's barbarian talks over the drink, screaming twice.
- `varrock-skilling.json`: Varrock step 11 (with `::keys on`): mines copper at the south-east mine, hammers a bronze
  dagger on the west anvils, cooks a shrimp on a house's range, chops a dying tree to its stump, fills buckets at a sink
  and a well, and hits a training dummy north of the East Bank until level 8 has nothing more to teach.
- `varrock-thieving.json`: Varrock step 13 (with `::keys on`): the tea stall's level box at Thieving 4, a theft at 5
  from its west side (a cup of tea, 16 XP, the stall empty for 4 ticks and back), then at 99 a pickpocket of a palace
  guard and of a warrior woman behind the palace (each a coin pouch, or a stun).
- `varrock-dark-wizards.json`: Varrock step 14: into the middle of the stone circle south of the city, where its dark
  wizards (level 7s and 20s) cast at the player unprovoked from where they stand: a casting graphic on a wizard, then
  the spell's impact or a splash on the player.
- `varrock-aubury-teleport.json`: Aubury's talk (`::keys on`) and his Teleport each send the player to the rune
  essence mine, and the mine's portal brings them back to his shop.
- `varrock-sewers.json`: Varrock step 15 (with `::keys on`): opens the manhole east of the palace, climbs down to the
  sewers and back up the ladder, does the same through the bear pen's trapdoor, tries the web east of the deadly red
  spiders with no blade and then uses an Armadyl godsword on it (slash +132, which always cuts), and kills a moss giant for its big
  bones.
- `varrock-guards.json`: a Varrock guard and an Edgeville guard each put in on a quiet tile and killed, each dying with
  `human_death` and leaving bones.
- `draynor-willows.json`: Draynor step 2: the bronze axe taken off the logs by the willows and back 30 seconds later,
  a willow chopped at level 30, a shrimp netted at the shore's Small Net spots and cooked on the permanent fire.
- `draynor-market.json`: Draynor step 3: Fortunato's, Olivia's and Diango's talks (`::keys on`) into their shops, and
  one buy in each at the Wiki's price (a jug of wine for 1, a potato seed for 2, a Disk of Returning for 21,000, a Chronicle for 300), then a second Chronicle refused while one is held.
- `lumbridge-church.json`: Lumbridge church as since 242.1: Examine (with `::keys on`) on Father Aereck and Count
  Check; Pray-at the altar with drained prayer points (then again, full); Father Aereck's prayer tips and his talk of
  Saradomin, and Count Check's advice, who he is, the Salve, the Stronghold offer turned down and his check.
- `ge-nigel.json`: Nigel at the Grand Exchange (since 242.1 on normal worlds): Examine, his Deadman questions and his
  Trade, the store shut.
- `lumbridge-examine.json`: Examine (with `::keys on`) on scenery outside the castle: the church's altar, organ,
  pews and candles, and the graveyard's two gravestones.
- `draynor-ned-aggie.json`: Draynor step 4: Ned's rope talk (`::keys on`), the rope bought for 15 coins with the free
  one after The Fremennik Isles, one bought in his shop for 16; Aggie's red dye from her Dyes option and her 5-coin
  fine for the insult. Needs 0.8.0 for `assertVarbit`.
- `lumbridge-walk.json`: Rest of Lumbridge step 12: walks from the castle courtyard to each area outside the castle in
  stages of at most 4 tiles (straight line), on the server's own pathing, teleporting back to the castle between three
  legs: the general store, Fred's farmhouse and Mill Lane Mill; Bob's axes, the church's west door, over the bridge
  and north to the Groats' farm; the swamp, its east and west mines and the adventurers' camp. Takes about six
  minutes.
- `draynor-jail.json`: Draynor step 5: Leela's talk (`::keys on`), out of the jail cell through its door and locked
  from outside, a hit on a jail guard, Morgan's first talk after Vampyre Slayer (`assertVarbit` 15611) and a later one.
- `draynor-wise-old-man.json`: Draynor step 6: the Wise Old Man shown after Swan Song (`::keys on`), his free hood, the
  cape for 99,000 coins and the Wilderness topic; the bank guard's recording (`assertVarbit` 960), Miss Schism's news
  after it, the telescope upstairs and the hat talk that confronts him.
- `draynor-stalls.json`: Draynor step 7: the seed stall's level box at level 1 (`::keys on`), a theft at 27 (one seed,
  10 XP, the stall empty and back 4 ticks later), and Olivia refusing to trade after it. `::reset` makes her forget.
- `agility-draynor.json`: Agility step 2: one lap of the Draynor Village Rooftop Course at Agility 30 (`::xprate 1`),
  each of the seven obstacles crossed to its landing tile, then the lap count (`::keys on`) and the lap's 120 XP.
- `agility-grace.json`: Agility step 3: down the Toad and Chicken's trapdoor into the Rogues' Den and through its door,
  Grace's shop paid in marks of grace (Value, Buy 1, Value and Sell 1 back at 80%, `::keys on`), up the passageway,
  then the whole graceful set worn from the backpack (`assertEquipment` needs 0.6.0).
- `agility-alkharid.json`: Agility step 4: one lap of the Al Kharid Rooftop Course at Agility 30 (`::xprate 1`), each
  of the eight obstacles crossed to its landing tile, then the lap count (`::keys on`) and the lap's 216 XP. A fall on
  Tightrope 1 or the zip line fails the run at that obstacle's location check; run it again.
- `agility-varrock.json`: Agility step 5: one lap of the Varrock Rooftop Course at Agility 40 (`::xprate 1`), each of
  the nine obstacles crossed to its landing tile, then the lap count (`::keys on`) and the lap's 269.7 XP. A fall on the
  clothes line or the wall fails the run at that obstacle's location check; run it again.
- `agility-gnome.json`: Agility step 6: one lap of the Gnome Stronghold Agility Course at Agility 10 (`::xprate 1`),
  each of the seven obstacles crossed to its landing tile, then the lap count (`::keys on`) and the lap's 110.5 XP.
- `agility-shortcuts.json`: Agility step 7: the six Misthalin shortcuts at Agility 52, each crossed there and back to
  its side's tile (the Varrock fence, both underwall tunnels, both Champions' Guild stepping stones, Draynor Manor's
  broken fence).
- `draynor-pickpocket.json`: Draynor step 8: the Master Farmer's level message at Thieving 37 (`::keys on`) and an
  attempt at 99; the man's 28-pouch limit, Open-all for 84 coins, and an attempt on him.
- `draynor-dark-wizards.json`: Draynor step 9: a dark wizard south of the bank, attacked, casting back from where it
  stands (its casting graphic, then Water Strike's or Confuse's impact or a splash on the player). Needs 0.7.0 for
  `assertSpotanim`.
- `draynor-sewers.json`: Draynor step 10: both Draynor Sewers entrances opened, climbed down and back up (each landing
  beside the trapdoor or ladder), a zombie fought (`::god on`), Ruantun's anvil talk (`::keys on`) and the anvil.
- `draynor-manor-grounds.json`: Draynor step 11: Veronica's talk (`::keys on`), Chop on an undead tree without and with
  an axe and its swipe (`::god on`), a vine's whip, the compost heap, the fountain, and in by the front doors that
  won't open from inside.
- `draynor-manor-inside.json`: Draynor step 12a: Draynor Manor's main staircase and spiral stairs up and down, the top
  floor's tinderbox, the bookcase passage and its lever, the locked closet, and out by the back door, which won't open
  from outside (`::keys on`, `::god on`).
- `wizards-tower.json`: Draynor step 14: the Wizards' Tower's spiral staircase up its three floors and back down (the
  middle's Climb menu too), the ladder to the basement and back, a library bookcase's three boxes and the first floor's
  boxes (`::keys on`), a level 9 wizard casting Fire Strike back and its bones, and the caged lesser demon hit by Fire
  Strike through its railing while a punch can't reach it. Needs 0.7.0 for `castOnNpc` and `assertSpotanim`.
- `essence-mine.json`: Draynor step 15a: Archmage Sedridor's talk (`::keys on`) and his Teleport sending the player to
  the rune essence mine, the north-west portal back to the Wizards' Tower basement, and the Rune Essence rock giving
  rune essence below Mining 30 and pure essence from 30, mining on by itself. Needs 0.7.0 for `assertSpotanim`.
- `wizards-tower-people.json`: Draynor step 15b: the Wizards' Tower's people (`::keys on`): Professor Onglewip's talk,
  Wizard Traiborn's wizard branch, Wizard Grayzag's lines, and Wizard Mizgog's Purchase Amulet turning away a player
  without the beads, then his talk trading one of each bead for an amulet of accuracy.
- `jalarast.json`: Draynor step 15c: Wizard Jalarast (`::keys on`) turning away a player without the bark, fine cloth
  or coins, then making a splitbark body from his talk's third option and splitbark gauntlets from Trade.
- `rick.json`: Draynor step 15d: Rick's talk about himself (`::keys on`), turning away a player without 75,000
  coins, and Buy-crystals selling as many escape crystals as the coins pay for (`enterAmount`).
- `draynor-examine.json`: Draynor step 16: Examine (`::keys on`) on the Wizards' Tower's people, a rune essence
  mine portal, the Rune Essence rock, and the ladder, a puzzle door and lever B in Draynor Manor's basement.
- `lumbridge-take-items.json`: takes one item spawn in each area outside the castle (the general store's onion,
  Lozar's iron dagger, an egg and the shears at Fred's farm, the Groats' bucket, Father Urhney's leather gloves, swamp
  tar), teleporting onto each tile.
- `skills-levelup.json`: `::addxp` past a Woodcutting level, then an Attack level that raises the combat level: the
  chat message, the fireworks, the level-up box with each line's key (`::keys on`), and the combat level's box after
  the skill's. Walking closes each box. Needs only 0.7.0.
- `xp-rate.json`: `::xprate 2`, then a bone buried for 9 Prayer XP (4.5 at 1x), then `::xprate restore` back to the
  server's rate. It changes the rate for everyone on the server for a few seconds; a failure part way leaves it at 2x,
  so check `::xprate` after one. Needs only 0.5.0.
- `woodcutting-lumbridge.json`: Chop down with no axe, then a bronze axe on a tree north of the castle (one log, the
  stump, the tree back), then a level 99 dragon axe on the oak south of the castle (12 logs before its timer fells it).
  Needs only 0.5.0.
- `woodcutting-nests.json`: `::nest seeds` and `::nest ring` drop a nest next to the player as a log's 1/256 roll does;
  each is taken and searched, leaving an empty nest and the seed or ring. Needs only 0.6.0.
- `firemaking-after-chopping.json`: chops the oak south of the castle at 99 and lights the first oak logs straight
  away, while the woodcutting clock still runs; the tinderbox strikes (animation 733) and the attempt message shows at
  once, which the shared skill clock skipped before 30 Oct 2026. Needs 0.10.0.
- `firemaking-lumbridge.json`: at the spawn, a tinderbox on oak logs (level 15 needed), then on logs (lit after a
  roll or more, a step west, 40 XP), Light on logs on the ground at level 43, and the first fire's ashes. Needs 0.10.0
  (`useItemOnItem`, `groundItemOption`).
- `firemaking-picked-crop.json`: picks an onion in Fred's patch, stands on its tile and uses a tinderbox on logs; the
  fire is refused, the logs stay in the backpack and the onion grows back (third exploit review). Needs 0.10.0.
- `mining-lumbridge.json`: at the Lumbridge Swamp mine, Mine with no pickaxe, then a bronze pickaxe on copper (one
  ore, the empty rock, the copper back) and tin, and mithril's level 55. Needs only 0.5.0.
- `fishing-lumbridge.json`: at the Lumbridge Swamp, Net with no net, then a net nets a shrimp (10 XP); Bait's
  level 5, and on the River Lum, Lure's level 20. Needs only 0.5.0.
- `cooking-lumbridge.json`: in the Lumbridge Castle kitchen, Cook on the range with nothing raw, then at 99 the Make-X
  box over three raw shrimps cooks all three (90 XP).
- `smithing-lumbridge.json`: north of Lumbridge Castle, the furnace's Make-X box smelts a bronze bar, then the rusted
  anvil needs a hammer and hammers the bar into a dagger. Needs 0.8.0 (`assertVarbit`).
- `fletching-logs.json`: a knife on three logs at 99 cuts three shortbows (u) through the Make-X box (15 XP), then at
  level 1 a longbow needs 10. Needs 0.10.0 (`useItemOnItem`).
- `fletching-arrows.json`: at 99, feathers on 20 arrow shafts make headless arrows in sets (15, then 5), bronze
  arrowtips make 15 bronze arrows, a bow string strings a shortbow and a feather on dart tips makes 10 darts. Needs
  0.10.0.
- `fletching-crossbows.json` (Artisan 2, A1): at 99, bronze limbs on a wooden stock with a hammer held and a crossbow
  string make a bronze crossbow; a feather on unfinished bolts makes 10 bolts with no box, and opens the box with Make-X
  for darts and bolts on; a chisel cuts an opal into 12 bolt tips, which tip 12 bronze bolts in two sets; bronze javelin
  tips on 15 shafts make 15 javelins. Needs 0.10.0.
- `herblore-mixing.json` (Artisan 2, A2a): at 99, a super combat potion(4) from a torstol and the three super
  potions, two stamina potion(3) from super energy and amylase, a sanfew serum(4) in three steps, and an extended
  antifire(2) from two lava scale shards (550 XP). Needs 0.10.0.
- `crafting-gaps.json` (Artisan 2, A3): at 99, a water orb on a battlestaff makes a water battlestaff, a chisel on a
  blamish myre shell a myre snelm, and on amethyst opens the box over its four cuts and makes 15 bolt tips; then at South
  Falador Farm's loom, reached with `::tele`, Weave turns 4 balls of wool into a strip of cloth (204.5 XP). Needs 0.10.0.
  Not yet run on a VM.
- `decanting.json` (Artisan 2, A2b): Bob Barter (herbs) at the Grand Exchange: Decant opening the decant interface
  (582) and the 4 key taking four super energy(3) to three super energy(4) and a vial back, then his Talk-to's "Can you
  decant things for me?" and the 1 key taking two noted super energy(2) to four noted super energy(1), the two missing
  vials bought, with `::keys on`. Needs 0.12.0 for `typeText` (and `assertInterface`). Not yet run on a VM.
- `crafting-spinning.json`: at Lumbridge Castle's first-floor spinning wheel, Spin with nothing does nothing, then at
  99 two wool spin into balls (5 XP), and at level 1 flax needs 10. Needs only 0.5.0.
- `crafting-leather.json`: at 99, a needle on leather makes two pairs of gloves with one thread (one left), steel
  studs stud a leather body, and at level 1 green d'hide chaps need 60. Needs 0.10.0.
- `crafting-gems.json`: at 99 a chisel cuts two sapphires (100 XP); at level 1 a sapphire needs 20 and three uncut
  opals are all cut or crushed. Needs 0.10.0.
- `crafting-jewellery.json`: at the furnace north of Lumbridge Castle, a gold bar opens `crafting_gold` and All makes
  two sapphire rings, a tiara mould opens `silver_crafting` and makes a tiara, and a ball of wool strings a gold
  amulet. Needs 0.15.0 (`useItemOnLoc`).
- `artisan-scenario.json`: `::scenario lumbridge-artisan` stands you by the furnace north of Lumbridge Castle at 50
  Crafting, Fletching and Herblore with the kit; a guam is cleaned and made into an attack potion and a sapphire is cut
  from it. Needs 0.10.0.
- `crafting-glass.json`: at the furnace north of Lumbridge Castle, soda ash and sand make molten glass (the buckets
  back), a pipe blows two vials, and water softens clay; at Barbarian Village's potter's wheel one soft clay shapes four
  unfired cups, which the oven fires. Needs 0.15.0.
- `herblore-basics.json`: at level 1 a grimy guam needs 3; at 99 two clean (5 XP), go into vials of water as
  unfinished potions, a pestle grinds two unicorn horns, and two vials fill at Lumbridge Castle's kitchen sink. Needs
  0.15.0 (`useItemOnLoc`).
- `herblore-potions.json`: at level 1 an attack potion needs 3; at 99 eye of newt on two guam potions (unf) makes
  two attack potions(3) (50 XP), and unicorn horn dust on a marrentill potion (unf) makes an antipoison. Needs 0.10.0.
- `ground-high-id-take.json`: an item with an id above 32767 (rosewood logs, 32910) goes from the ground when taken,
  which tells whether the client keeps all 16 bits of the id in OBJ_DEL. Needs only 0.5.0.

The settings checks need 0.8.0 (`assertVarp`, `assertVarbit`, `mouseClick`). They set each setting
to a known start with `::varp` and `::varbit` and put the account back at the end:

- `settings-side.json`: the settings side panel's three tabs, scroll-wheel zoom, accept aid, skull prevention, run,
  the player attack priority dropdown, the master and music sliders (a mouse click in the middle of each, 58%) and the
  master mute; every one checked in both the server's copy and the client's, then again after a relog.
- `settings-toggles.json`: the All Settings window from the side panel's button; a toggle in each category but Popout
  (clicked by its clickzone child, the row's place in its category), the wiki button refused while the data orbs are
  off, and a search (its text set with `runClientScript` 5968), where children count across every category; then
  close, relog and check every one.
- `settings-dropdowns.json`: dropdowns and F-key binds in the All Settings window, each picked from its list (the
  row's clickzone child, then child 3n + 2 of dropdown_buttons for option n) and checked once the client has read it
  again: attack priority, the combat and prayer tab keys (a key taken from the tab that had it), login/logout
  notifications and quest list sort; and the master and music sliders (a mouse click in the middle of each one's
  clickzone, a settings_content child, 53%); then close, relog and check every one.
- `npc-talk-fight-test.json` and `npc-talk-fight-test2.json` (need 0.18.0, for `chat`): two players at once; once
  `test2` stands on its tile, `test` spawns a monk beside it, `test2` talks to the monk and leaves the chat open, and
  `test` shoots the monk from 4 tiles. The monk walks over and hits `test` back; only then does `test` say so in public
  chat, and `test2`'s chat is still on the monk's first line (exploit review round 10, NPC-1). `test` starts from `lumbridge-bare`, removes the monk and
  ends with `::reset`.
- `social-friends-test.json` and `social-friends-test2.json` (need 0.13.0): two players at once, `test` on one VM
  and `test2` on the other, started together. Each empties its friends list (`::clearfriends`), logs out and in, and
  adds the other; `test` sees `test2` come online on world 301, go offline at `test2`'s logout and come back. Run alone,
  each waits up to 3 minutes for the other and then fails.
- `social-pm-test.json` and `social-pm-test2.json` (need 0.14.0): two players at once like the friends pair; each adds the
  other, `test` messages `test2` and `test2` answers.
- `social-trade-offer-test.json` and `social-trade-offer-test2.json` (need 0.16.0): two players at once; `test` offers
  10 coins, sees `test2`'s bronze axe on offer, takes 5 coins back and declines, and both get their items back. Each
  starts from `lumbridge-bare` and ends with `::reset`.
- `social-trade-request-test.json` and `social-trade-request-test2.json` (need 0.16.0): two players at once; `test` asks
  `test2` to trade, `test2` accepts, both trade screens open and `test` declines.
- `social-trade-test.json` and `social-trade-test2.json` (need 0.16.0): two players at once; `test` offers 10 coins for
  `test2`'s bronze axe, both accept on both screens and the items swap. Each starts from `lumbridge-bare` and ends with
  `::reset`.
- `social-friends-chat-test.json` and `social-friends-chat-test2.json` (need 0.18.0): two players at once; `test` names
  its friends chat channel through Setup and joins it, `test2` joins by `test`'s name, each sees the other's `/` line,
  and both leave.
- `social-friends-chat-setup.json` (needs 0.18.0): `test` names its channel and sets who may enter, talk and kick on
  the setup screen, disables it, names it again and puts the options back.
- `social-friends-chat-ranks-test.json` and `social-friends-chat-ranks-test2.json` (need 0.23.0): two players at once;
  `test` adds `test2` as a friend, ranks it Corporal from the setup screen's list, sees it join at that rank and kicks
  it from the channel's list; `test2` sees itself as a Corporal, is kicked, and is refused when it tries to join again.
- `social-report.json` (needs 0.23.0): `test` opens the report screen from the chatbox's Report button, types `test2`,
  picks Scamming, is thanked, and `::reports` lists it; `::clearignores` after, as the screen's ignore tick box is on.
- `social-clan-found-test.json` and `social-clan-found-test2.json` (need 0.24.0, for `enterText`): two players at once
  in the Clan Hub, with `::clanfounding 2 0` (put back to live's `5 25` after); `test` opens Your Clan's creation
  panel and recruits `test2`, which accepts with its own Recruit (as the invitation's Form clan does); `test` presses
  Confirm, names the clan in the prompt, and both are in it, with Your Clan showing it. `::clandisband` first deletes
  the last run's clan.
- `social-ignore.json` (needs 0.14.0): `test` ignores `test2` through the ignore tab's prompt and deletes the name again; the ignore tab's friends button goes back to the Friends tab.
- `social-ignore-2.json` (needs 0.14.0): the same with the names swapped, for a client logged in as `test2` (the nightly run's account).
- `quest-list-footer.json` (needs 0.6.0): the quest tab opened on its quest list, whose footer reads 183/183 quests
  completed and 342/342 quest points on the 241 cache, as every account counts as having finished every quest.
- `settings-inputs.json` (needs 0.11.0): the loot notification and Alchemy warning values typed into the server's
  number prompt with `enterAmount`, public chat's colour picked in the colour picker and saved, then a cancelled pick,
  and the public chat filter set to friends; then close, relog and check every one, the filter by its label.
- `settings-buttons.json`: the All Settings window's buttons. The Wilderness teleport and tablet warnings switched on
  and off a section at a time, the opaque chat colours reset, the keybinds restored and the volumes reset; then close,
  relog and check, and the keys put back to none.
- `settings-maxhit.json` (needs 0.20.0): Max hit hitsplats. With `::sure max` and a threshold of 1, a new account's
  punches of 1 on a man show as max hits (hitmark 43) with the toggle on and off, and as ordinary hits at a threshold of 2.
- `settings-player-ops.json` (needs 0.22.0): Player Trade options and Player Report options switched off with `::varbit`
  take Trade with and Report off other players' menus after a relog, and back on after another.
- `wilderness-attack-option.json` (needs 0.22.0): Wilderness step W1.2. Attack absent from other players' menus at
  Edgeville, there at level 10 after `::wildy 10` (with `inside_wilderness` 1), and gone again back south.
- `wilderness-pvp-scenario.json`: Wilderness step W1.9. `::scenario pvp` stands the player at 3090,3592 (level 10)
  in rune armour with a rune scimitar, 20 sharks and five Tele Blocks' runes; `::skull` with nothing, `on` and `off`
  reports, gives and takes a skull; `::pj` says no PJ timer runs; `::reset` puts the account back.
- `wilderness-south.json`: Wilderness step W2.2. Under `::god` and `::scenario gathering`, a mammoth south-east of
  Ferox Enclave (level 10) takes a hit, then iron is mined at the South Wilderness mine (level 7) and coal at the
  South-west mine (level 10); `::reset` puts the account back.
- `wilderness-pvp-ranged-test.json` and `wilderness-pvp-ranged-test2.json` (need 0.20.0, for `assertHitsplat` with
  `self` and `playerOption`): Wilderness step W1.4, two players at once (test on one VM and test2 on the other). At
  level 50, test shoots test2 with a shortbow and bronze arrows for a sure 12, read off its Ranged XP and test2's
  hitsplat. Spells cast on a player and freezes are in HeadlessPvpRangedMagicTest only: the runner has no step that
  casts on a player yet.
- `wilderness-pvp-single-way-test.json` and `wilderness-pvp-single-way-test2.json` (need 0.20.0, for `assertHitsplat`
  with `self` and `playerOption`): Wilderness step W1.5, two players at once. At level 50, test spawns a cow on its
  tile with `::npc cow`, then punches test2 (auto retaliate off), which starts the PJ timer. Attack on the cow is then
  refused with `[combat.already_under_attack]`, and is allowed once the 20 ticks are up. A third player kept off a
  fight, and Burst and Barrage on several players, are in HeadlessPvpSingleWayTest only: the runner pairs have two
  players.
- `wilderness-pvp-skull-test.json` and `wilderness-pvp-skull-test2.json` (need 0.20.0, for `assertHitsplat` with
  `self` and `playerOption`): Wilderness step W1.6, two players at once. At level 50 with PK Skull Prevention on
  (`::varbit 13131 1`), test's attack on test2 is refused with `[pvp.skull_prevented]`; with it off, test punches test2.
  The skull itself is checked with `::skull` in the W1.10 kill pair, and in HeadlessPvpSkullTest.
- `wilderness-teleblock-test.json` and `wilderness-teleblock-test2.json` (need 0.28.0, for `castOnPlayer`): Wilderness
  step W1.8, two players at once. At level 20, test casts Tele Block on test2 from the standard spellbook (85 Magic and the
  runes given); test2 gets `[pvp.teleblocked name=test]` and `teleblock_cycles` (varbit 4163) at 600, is refused
  `::lodestone lumbridge` with `[pvp.teleport_blocked]`, and the block ends as it leaves the Wilderness. Assumes the two
  accounts' combat levels are within 20 of each other with test at 85 Magic.
- `wilderness-pvp-death-test.json` and `wilderness-pvp-death-test2.json` (need 0.20.0, for `playerOption`): Wilderness
  step W1.7, two players at once. test2, carrying four rune pieces on 1 hitpoint with auto retaliate off (`::varp 172 1`),
  is killed at level 50 by test's sure punch; test takes the rune full helm that fell for it alone, and test2 comes back
  with the platebody, platelegs and kiteshield, its three most valuable items. Assumes test2 wears nothing worth more.
- `settings-search.json` (needs 0.12.0): the All Settings search typed with real key presses, a found row clicked,
  and a window closed mid-search reopening on its category, also after a relog.
- `random-events-genie.json`: random events step 1 (with `::keys on`): turns the account's random events off, sends the
  Genie with `::randomevent genie`, takes his lamp, rubs it and picks Agility in the experience reward window, for 300
  XP at level 30.
- `random-events-talk.json`: random events step 2 (with `::keys on`): Dr Jekyll asks for the torstol over the guam leaf
  and gives a Stamina potion(4) for it, the Drunken Dwarf gives a kebab and a beer, and the Strange plant, once grown,
  gives a strange fruit that is then eaten; Count Check gives a lamp, Rick Turpentine a gift, and the Mysterious Old
  Man, with the backpack full of beer, says his gift went on the ground.
- `random-events-certer.json`: random events step 3 (with `::keys on`): Miles (sent with `::randomevent certer 5437`)
  opens macro_certer, and an answer (the first, right or wrong as the item falls) ends it.
- `random-events-sandwich-lady.json`: random events step 3 (with `::keys on`): the Sandwich lady names a food and opens
  her tray; Key shows the names, Back hides them, and a pick (the baguette, right or wrong as her pick falls) ends it.
- `random-events-freaky-forester.json`: random events step 4 (with `::keys on`): the Freaky Forester takes the player to
  his forest, a pheasant is killed and its carcass handed in, and the exit portal brings them back to 3222,3218 with a
  Lederhosen piece (or a lamp for an account that has all three).
- `random-events-drill-demon.json`: random events step 5 (with `::keys on`): Sergeant Damien takes the player to his
  camp and orders an exercise; one go on a mat brings his next order, and "I want to leave." sends them back to
  3222,3218 with nothing. The four-in-a-row reward needs the signs read, so the headless test does that part.
- `random-events-gravedigger.json`: random events step 6 (with `::keys on`): Leo takes the player to his graveyard; a
  gravestone is read and a coffin taken and checked (look at both windows' pictures), "Remind me" repeats the task, and
  "I want to leave now." sends them back to 3222,3218 with the coffin gone. Solving it needs the pictures matched, so
  the headless test does that part.
- `random-events-mime.json`: random events step 7 (with `::keys on`): the Mysterious Old Man takes the player to the
  mime's stage; the mime does an emote, the window of eight opens, and two picks (Think, then Dance) each close it, the
  player cheering or crying as the pick falls. Four right in a row needs the mime's emote read, so the headless test
  does that part, and the script leaves by `::tele`.
- `random-events-beekeeper.json`: random events step 8 (with `::keys on`): the Bee keeper takes the player to his
  field and opens the beehive window; Confirm with the slots empty is wrong, Close and talking to him reopen it, and six
  wrong builds send the player back to 3222,3218 with nothing. Dragging the parts right is the headless test's part
  (and worth one try by hand while watching).
- `random-events-capt-arnav.json`: random events step 9 (with `::keys on`): Capt' Arnav's lock opens, its arrows roll
  the columns, and two Unlocks that are wrong (by chance; rerun if the first is right) bring his explanation, then send
  him off with nothing. Matching the words is the headless test's part; the words themselves are still held empty.
- `random-events-evil-bob.json`: random events step 10 (with `::keys on`): Evil Bob takes the player to his island, his
  servant's cutscene turns the camera to a statue (look that it does, and comes back), a net from the beach catches a
  fishlike thing at the nearest spot, Eat is refused, the uncooking pot makes it raw, one of his talks plays, and the
  portal takes the player home with nothing and without the island's net and fish. Feeding him (no runner step uses
  an item on an NPC yet) and the XP are the headless test's part.
- `random-events-prison-pete.json`: random events step 11 (with `::keys on`): Evil Bob's prison form takes the player to
  ScapeRune's prison, Pete explains, the main door is refused, the lever opens the balloon window (look that it shows
  one spinning animal), a popped balloon's key is tried (right only by chance), and asking to leave takes the player
  home with nothing. Three right keys, the walk out and the present are the headless test's part.
- `random-events-evil-twin.json`: random events step 12 (with `::keys on`): Postie Pete's message takes the player to
  Molly's room (look that five suspects stand in the pen, one dressed like her), the door stops them until Molly has
  explained, her briefing and the controls' explanation, the control panel opens the claw controls (look that the claw
  and its mark move two tiles east), and asking to leave from the control room takes the player home with nothing.
  Catching suspects, the gems and the failure teleport are the headless test's part.
- `random-events-kiss-the-frog.json`: random events step 13 (with `::keys on`): the pointy-hat frog takes the player to
  the swamp (look that eight frogs stand in a ring, one crowned), a top-hat frog's line, and the crowned frog's question
  (look that a touch and a refusal show in either order, then a kiss); the kiss turns it into the prince or princess
  (look at the kiss and the change), who gives a frog token and sends the player home. The touch, the polite no and
  Frogland are the headless test's part.
- `random-events-maze.json`: random events step 14 (with `::keys on`): the Mysterious Old Man's maze form takes the
  player to a corner of the maze (look at the cube walls and the chests), the timer window shows the reward left (look
  that it drops about a point every three seconds), and a teleport out closes it. The chests, the shrine, its rewards and
  running out of time are the headless test's part.
- `random-events-pillory.json`: random events step 15 (with `::keys on`): the Pillory Guard's arrest puts the player in
  a cage (look that it is one of the three towns' pillories) with the lock window open (look at the lock, the swinging
  keys and the small locks, and whether the lock's shape matches a key: the model pairing is a guess), one key tried,
  and `::randomevent end` lets them out with nothing. Solving it, the rewards and logging out in a cage are the
  headless test's part.
- `random-events-pinball.json`: random events step 16 (with `::keys on`): Flippa takes the player to the pinball
  room (look at the five posts, one with glowing rings, and the two trolls), Tilt gives the rules on arrival and again
  on Talk-To, the score window shows Score: 0, and the exit before ten sends the player home with nothing and closes
  it. Tagging the posts, ten points and the gem reward are the headless test's part.
- `random-events-quiz-master.json`: random events step 17 (with `::keys on`): the Quiz Master takes the player to
  the black chair in his studio (look at the chair, the spotlight and him facing the player), welcomes them, and the
  odd-one-out window shows (look at the three spinning items, two of one kind, each with Select); a teleport ends it.
  Answering, the prizes and opening the mystery box are the headless test's part.
- `random-events-surprise-exam.json`: random events step 18 (with `::keys on`): the dunce takes the player to the
  classroom (look at Mr. Mordaut at his desk, the dunce on his stool and the four doors), Mr. Mordaut explains the exam
  and the what-comes-next window shows (look at the three objects, the question mark and the four to pick from), and a
  door sends the player home. Answering, passing, failing and the Book of Knowledge are the headless test's part.
- `evil-chicken.json`: random events step 19 (with `::keys on`): the Evil Chicken stands still in the Champions'
  Guild coop (look at it, level 159 with Attack), examines, and killed with `::kill` says a line overhead and drops
  feathers, bones and raw chicken. Its fight and the feather count are the headless test's part.
- `settings-sweep-0.json` to `settings-sweep-7.json`: one category each, Activities to Warnings. Every toggle in
  it with no dependency, guard or var shared with another row is set to 0, clicked on and checked, then checked again
  after a relog and put back to 0. Generated from the 241 cache's settings catalog; run them one at a time.
- `collection-log-new-item.json` (needs 0.8.0, for `assertVarp` and `assertVarbit`): collection log step 1. With
  `::keys on`, `::clog reset` and both of the log's new-item settings on (`::varbit 11959 3`), `::clog add Dragon
  pickaxe` announces it with `[collection_log.new_item item=Dragon pickaxe]` and the pop-up (660), `collection_count`
  (varp 2943) goes to 1 and the pickaxe is the overview's latest item (varp 4623); the King Black Dragon's other three
  items fill his page (`collection_bosses_dragon_completed`, varbit 11978, 1), and five more pickaxes count on to 6 with
  `collection_count` still 4. Ends with `::clog reset` and the settings off.
- `collection-log-window.json` (needs 0.21.0, for `clickWidget` on a slot): collection log step 2. Two Dragon pickaxes
  logged and `::varp 1514 31`, then `::clog open 0 28` opens the log (621) on the King Black Dragon's page with his
  kills in `collection_category_count` (varp 2048) and the page kept in `collection_last_category` (varbit 6906, 28);
  Check on the bosses' first page (621:11 slot 0) shows Abyssal Sire with 0, View on the Other tab keeps 4 in
  `collection_last_tab` (6905), the burger menu's Overview (621:73 slot 12) opens the overview (908) and its Bosses
  button (908:22 slot 0) the log again, then the close button. Ends with `::clog reset` and the kills back at 0. On the
  VMs the header reads "King Black Dragon kills: 31" and "Obtained: 1/4"; headless can't read script-drawn text.
- `collection-log-collector.json` (needs 0.21.0): collection log step 3, with `::keys on`. At The Collector by the
  Varrock Museum's stairs (3265, 3455), Get-log hands over a collection log (`[collector.gives_log]`, item 22711) and a
  second Get-log says `[collector.have_one]`; the log's Read opens the log (621) and Collections overview the overview
  (908); Claim-log-rewards with nothing logged starts `[collector.count_please]`; Create-book on a bronze staff of
  collection (30597, from `::item`) makes the bronze collection log (30579); Destroy on that book opens the destroy
  check (584), and a mouse click on its drawn No (universe child 0) keeps the book while Yes (child 1) takes it. Starts
  and ends with `::empty`.

## Results

Results go to `C:\RSPS\.rlcustom\test-results\`:

- `<script>.json`: the last run, replaced by each run (written whole, then moved into place).
- `<script>.png`: the client's picture when that run failed (setting **Screenshot on failure**). A passing run deletes
  it, so a png is always the picture of the result next to it.
- `history\<UTC time>_<script>.json`: every run (time to the millisecond).

`<script>` is the file name without `.json`, with any character but letters, digits, `.`, `_` and `-` written as `%XX` (so `my test.json` gives `my%20test`). If a failure's screenshot comes in after a newer run of the same script has finished, the older result only goes to `history`.

```json
{
  "script": "hans-demo",
  "name": "Teleport, walk and talk to Hans",
  "result": "fail",
  "failure": "step 7 (assert dialogue from Hans contains \"[hans.greeting]\"): timed out after 20000 ms: no dialogue open",
  "startedAt": "2026-10-24T20:00:00Z",
  "ms": 23140,
  "ticks": 38,
  "trigger": "file",
  "runner": "0.1.0",
  "screenshot": "hans-demo.png",
  "steps": [
    {"n": 1, "step": "waitForLogin", "does": "wait for login", "result": "pass", "detail": "logged in as test", "ms": 0, "ticks": 0},
    {"n": 7, "step": "assertDialogue", "does": "...", "result": "fail", "detail": "timed out after 20000 ms: no dialogue open", "ms": 20000, "ticks": 33},
    {"n": 8, "step": "continueDialogue", "does": "continue dialogue", "result": "skipped"}
  ]
}
```

`result` is `pass`, `fail`, or `error` when the file could not be read as a script (then `failure` says why and no step
ran). `ms` and `ticks` are wall time and game ticks seen; after a failing step the rest are `skipped`.

## Script format

```json
{
  "name": "Teleport, walk and talk to Hans",
  "account": "test",
  "runOnLogin": false,
  "timeoutMs": 10000,
  "steps": [
    {"step": "waitForLogin"},
    {"step": "command", "text": "::tele 3222 3218", "expectMessage": "Teleported to 3222, 3218"},
    {"step": "assertLocation", "x": 3222, "y": 3218, "plane": 0}
  ]
}
```

`account` and `steps` are required. `timeoutMs` (default 10000) is the timeout of every step that doesn't set its own.
Any object may carry a `comment`. Unknown fields are an error, so a typo can't be silently ignored. Tiles are
`x`, `y`, `plane` as RuneLite shows them (`y` is our server's `z`).

The runner polls the current step every client cycle (20 ms). A step that acts does so once, as soon as it can, and
then waits to see it worked; an assert passes as soon as it holds. So an assert right after an action waits for the
server's answer instead of failing on what was there before.

| `step` | Fields | Does |
| --- | --- | --- |
| `waitForLogin` | | Waits until a player is logged in. Default timeout 120 s. (0.25.0) After a fresh login (a `logout` in the script, or a restart) it also waits 5 game ticks, because the first command typed straight after a relog got no reply. |
| `command` | `text`, `expectMessage` | Puts `text` in the chat input and presses Enter. `::` is added if missing. With `expectMessage`, waits for a chat message containing it. |
| `chat` | `text`, `expectMessage` | Same, without adding `::`. |
| `assertLocation` | `x`, `y`, `plane` | Waits until the player stands on the tile, as the server has it and as the client draws it. Without `plane`, any plane. If the client draws the player on another tile, the step says where. |
| `walk` | `x`, `y` | Moves the mouse over the tile and, once the client has drawn a frame with it there, clicks the Walk here the client offers at that spot; then waits until the player stands on it. The tile must be on screen; until it is (right after a teleport the scene can lag a moment), it keeps trying, turning the camera toward the tile and tilting it down. If the player stops on another tile for 3 game ticks, it clicks again, and while they head for another tile the step says which. It doesn't click while the client draws the standing player on another tile than the server has them on, since the camera follows the drawn player; and it passes once the player is drawn on the tile. (0.31.0) A player who stood on the tile and was carried on from it (Cairn Isle's bridge) passes too, once drawn where they stand, and isn't sent back. A tile that stays off screen is reported with the camera's angles and position. Default timeout 30 s. |
| `npcOption` | `npc` (name) or `npcId`, `option` | Clicks the option (such as `Talk-to`, or `Examine`, which every NPC has) on the nearest such NPC, retrying until one is in view. An NPC on a long walk can be out of view for a while (Hans's lap of the castle takes about a minute): give its step a `timeoutMs` that covers the walk. Doesn't wait for the result: follow it with an assert. |
| `locOption` | `loc` (name) or `locId`, `option`, `x`+`y` | Clicks the option (such as `Open`, `Climb-up`, `Search`, or `Examine`, which every loc has) on the nearest such loc on the player's plane, retrying until one is in the scene. With `x` and `y`, only a loc on that tile (a big loc on any tile it covers). A loc that changes with a varbit is matched, and examined, by what it is now. Doesn't wait for the result: follow it with an assert. |
| `assertLoc` | `loc` (name) or `locId`, `x`, `y`, `option` | Waits until such a loc is on the tile on the player's plane (a big loc on any tile it covers), with `option` when given: a door's `Open` once it has shut. Put one after a last Close before a teleport: a teleport cancels a click the server hasn't carried out yet, and the door would stay open for the next run. |
| `assertMapIcon` | `loc` (name) or `locId`, `x`, `y`, `icon` | (0.26.0) Waits until such a loc on the tile on the player's plane carries minimap icon `icon`: the map element (config archive 35) that what the loc is now names, with a sprite the client has. The stone's icon is our element 65000. The icon's drawing on the minimap is the client's own, not checked. Headless, the element comes from the server's loc types and the sprite isn't checked (the overlay's definition of an element of ours is). |
| `takeItem` | `item` (name) or `itemId`, `x`+`y` | Clicks Take on the nearest such item on the ground on the player's plane, retrying until one is in the scene. With `x` and `y`, only an item on that tile. Take is the third ground option, as the server has it. Doesn't wait for the result: follow it with `assertInventory`. |
| `assertInventory` | `item` (name) or `itemId`, `count` | Waits until the inventory holds exactly `count` of the item (all stacks added up), or any at all without `count`. `count` 0 waits until there are none. |
| `assertDialogue` | `contains`, `speaker` | Waits until an open dialogue's text contains `contains` and its name is `speaker` (both optional). Colour tags and line breaks are removed first. |
| `continueDialogue` | | Waits for a dialogue with Click here to continue, clicks it, and waits until that dialogue has changed or closed. (0.17.0) The level-up box counts too; (0.21.0) it is clicked again every 3 ticks while it stays, as the server drops a click while the player is delayed. |
| `chooseOption` | `text` | Waits for an option menu, clicks the option equal to `text` (else the first containing it), and waits until the menu has gone. |
| `assertNoDialogue` | | Waits until no dialogue is open. |
| `finishDialogue` | | Clicks through whatever dialogue is open until none is: continue on each page, the first option on a menu. Passes at once when none is open. For talks that go a random way. (0.17.0) Clicks a level-up box away too; `assertDialogue` and `assertNoDialogue` still ignore it. |
| `assertMessage` | `contains` | Waits for a chat message containing `contains`, counting only messages since the last step that acted. |
| `waitTicks` | `ticks` | Waits that many game ticks. |
| `assertHitsplat` | `npc` (name) or `self: true`, `amount`, `types` | Waits for a hitsplat on the NPC of that name (the one the player is fighting or talking to, else the nearest; several castle NPCs are a `Man`), or on the player, counting only hitsplats since the last step that acted. With `amount`, one showing exactly that; a miss shows 0. With `types` (0.20.0), one of those hitmark ids: RuneLite may report the id sent or the one its multimark turns it into, so list both (43, damage_max_me, shows as 48 with Max hit hitsplats on and 28 with it off). |
| `assertNpcHealth` | `npc` (name) or `npcId`, `min`, `max` | Waits until that NPC's health bar (the NPC chosen as for `assertHitsplat`) is within the bounds, in percent (`max: 99` is "hurt"). The client is only told an NPC's health once it is hit, so this also waits for the first hit to show, and says `no health bar` until then. |
| `assertStat` | `skill`, `level`, `xp` | Waits until the player's real (unboosted) level and experience in the skill are at least those given. `skill` is a name as the stats tab shows it, such as `Attack`. |
| `assertGroundItem` | `item` (name) or `itemId`, `x`+`y`, `absent` | Waits until such an item lies on the ground in the scene on the player's plane (on the tile, with `x` and `y`), or, with `absent: true`, until none does; absence on a tile counts only once that tile is in the loaded scene. |
| `assertAnimation` | `id`, `npc` (name) | Waits until the player, or the NPC of that name (chosen as for `assertHitsplat`), has started animation `id` (a cache sequence id, such as 422 for a punch), counting only animations since the last step that acted. |
| `assertSpotanim` | `id` or `ids`, `npc` (name) | (0.7.0) Waits until the player, or the NPC of that name (chosen as for `assertHitsplat`), has been given spotanim `id` (a cache spotanim id, such as 101 for Fire Strike's impact), or any of the list `ids`, counting only spotanims since the last step that acted. The client doesn't say which spotanim changed, so one the actor already had counts again when it gets another. |
| `castOnNpc` | `interfaceId`, `component`, `npc` (name) or `npcId` | (0.7.0) Picks the spell at that component (the standard spellbook is 218; Fire Strike is 218:19) and casts it on the NPC, chosen as for `assertHitsplat`, as clicking the spell and then Cast on the NPC would; retries until the interface is loaded and the NPC in view. Doesn't wait for the result. |
| `castOnPlayer` | `interfaceId`, `component`, `player` | (0.28.0) Picks the spell at that component (Tele Block is 218:75) and casts it on the other player named `player`, as clicking the spell and then Cast on them would; retries until the interface is loaded and the player in view. Doesn't wait for the result. |
| `castOnItem` | `interfaceId`, `component`, `item` or `itemId` | (0.29.0) Picks the spell at that component (High Level Alchemy is 218:47) and casts it on the first inventory item with that name or id, as clicking the spell and then Cast on the item would; retries until the interface is loaded and the item held. Doesn't wait for the result. |
| `castOnGroundItem` | `interfaceId`, `component`, `item` or `itemId`, `x`, `y` | (0.30.0) Picks the spell at that component (Telekinetic Grab is 218:30) and casts it on the nearest item on the ground with that name or id on the player's plane (only one on `x`, `y` when given), as clicking the spell and then Cast on the item would; retries until the interface is loaded and the item in the scene. Doesn't wait for the result. |
| `itemOption` | `item` (name) or `itemId`, `option` | Clicks the option (such as `Wield`, `Wear`, `Eat`, `Drop`, or `Examine`) on the first such item in the inventory, retrying until there is one. Doesn't wait for the result: follow it with an assert. (0.31.1) Its result says which op it sent on which slot, and the slot's actions and the item's iops it chose it from. |
| `wornOption` | `slot`, `option` | Clicks the option (`Remove`, `Examine`, or one of the item's own) on a slot of the equipment tab. `slot` is one of `head`, `cape`, `neck`, `weapon`, `body`, `shield`, `legs`, `hands`, `feet`, `ring`, `ammo`. |
| `clickWidget` | `interfaceId`, `component`, `slot`, `name`, `op` | Clicks op `op` (default 1) on an interface component, or on its slot `slot` (an item in an interface's inventory), as that menu entry would; retries until the interface is open. The equipment tab's View equipment stats is 387:1. (0.21.0) Op 1 on an old-style (if1) button, such as the tanning screen's Tan buttons, is sent as that button's click rather than an if3 op. (0.23.0) `name` instead of `slot` picks the first slot a client script built for that name and that offers the op, as the friends chat lists' rows (7:12, the setup screen's 94:28); it retries until there is one. |
| `assertEquipment` | `slot`, `item` (name) or `itemId`, `empty` | Waits until the slot of the worn inventory holds the item, or with `empty: true` nothing, and the player's model shows the same (rings and ammo aren't on the model). |
| `assertWidgetText` | `interfaceId`, `component`, `contains` | Waits until the component's text, with everything inside it, contains `contains`; without `component`, any text in the interface. Colour tags are removed first. The interface must be open. Text the server sets (IF_SETTEXT) is there on a side tab that isn't showing, but text a tab's own client scripts write (the combat tab's style buttons) only follows changes while that tab shows: open it first with `clickWidget` on its stone (fixed frame 548, stone0 64 for combat). |
| `assertPose` | `idle` | Waits until the player stands in that animation: the ready pose of their weapon's stance (808 is human_ready). |
| `logout` | | Clicks Click here to logout and waits until the client is logged out. Auto login logs the account back in; follow it with `waitForLogin`. |
| `assertInterface` | `interfaceId`, `absent` | Waits until the interface (by id, such as 672 for the gravestone) is open, or, with `absent: true`, until it is not. |
| `assertVarp` | `id`, `value` | (0.8.0) Waits until varp `id` holds `value` both as the server last sent it and in the client's own copy. The client's scripts change their copy first for most settings, so a setting the server ignored shows as the client alone holding it; the result shows both. |
| `assertVarbit` | `id`, `value` | (0.8.0) The same for varbit `id`, worked out from both copies of its varp with the client's varbit definition. |
| `runClientScript` | `id`, `args` | (0.8.0) Runs client script `id` from the cache with `args` (whole numbers and strings in the script's order; a component is interface × 65536 + component), as the client's interfaces would. For what the runner can't do by clicking. A script's `if_runscript` sends nothing when run this way, so a slider needs a `mouseClick` instead (VM, 2026-10-29). |
| `assertWeight` | `kg` | (0.9.0) Waits until the carried weight the server last sent is `kg` whole kilograms (rounded toward zero, so -4.535 kg is -4), as RuneLite's weight shows it. |
| `groundItemOption` | `item` (name) or `itemId`, `op`, `option`, `x`+`y` | (0.10.0) Clicks ground op `op` (1 to 5; Take is 3, logs' Light is 4) on the nearest such item on the ground, as `takeItem` does Take; `option` is the menu text. RuneLite doesn't give an item's ground options, so the script names the op. |
| `useItemOnItem` | `item` (name) or `itemId`, `onItem` or `onItemId` | (0.10.0) Clicks Use on the first such item in the inventory, then the first other slot holding the second item, as the server reads it (IF_BUTTONT). Retries until both are there; doesn't wait for the result. |
| `useItemOnLoc` | `item` (name) or `itemId`, `loc` (name) or `locId`, `x`+`y` | (0.15.0) Clicks Use on the first such item in the inventory, then the nearest such loc (on that tile, when given), as the server reads it (OPLOCT). Retries until both are there; doesn't wait for the result. |
| `enterText` | `text` | (0.24.0) Waits for the chatbox's text prompt (meslayer mode 9, as the rotten potato's Teleport to player asks for a name), puts the text in it and presses Enter, then waits until the prompt has closed. |
| `enterAmount` | `amount` | (0.11.0) Waits for the chatbox's number prompt (meslayer mode 7, as after Withdraw-X or a settings number), puts the amount in it and presses Enter, then waits until the prompt has closed. |
| `addFriend`, `deleteFriend` | `name` | (0.13.0) Clicks the Friends tab's Add Friend (or Delete Friend) button, waits for its chatbox prompt, types the name and presses Enter, as a player does; the client's own scripts then check it and tell the server. Waits for the list to arrive first and for the prompt to close after. Doesn't wait for the server's answer; follow it with `assertFriend`. |
| `assertFriend` | `name`, `world` or `absent` | (0.13.0) Waits until the friends list shows the name (case and spaces against underscores don't matter) on world `world`, 0 for offline; or, with `absent: true`, until the name isn't on it. The result lists the whole list. |
| `typeText` | `text` | (0.12.0) Types the text as key presses, one character at a time (press, typed, release on the client's canvas), for what reads the keyboard itself, such as the All Settings search box after its Search. Passes a game tick after the keys reach the canvas, so the client has taken them before the next step; check their effect with that step. |
| `addIgnore`, `deleteIgnore` | `name` | (0.14.0) The same through the ignore tab's Add Name and Delete Name buttons (prompts 4 and 5), opening the ignore tab from the Friends tab first when it isn't open. |
| `assertIgnore` | `name`, `absent` | (0.14.0) Waits until the ignore list holds the name, or, with `absent: true`, doesn't. |
| `privateMessage` | `name`, `text` | (0.14.0) Opens the private message prompt for `name` (client script 107, meslayer_mode6, which a friend's Message option runs), types `text` and presses Enter. Check delivery with `assertMessage` on the other client. |
| `playerOption` | `player`, `option`, `x`+`y` | (0.16.0) Clicks an option on the other player with that name, as their right-click menu does ("Trade with", "Follow"); retries until they are in view, and with `x` and `y` until they stand on that tile (a two-VM script's sign that the other side has finished its setup). A trade request's Accept trade is Trade with on its sender, so this accepts one too. |
| `assertPlayerOption` | `option`, `absent` | (0.22.0) Passes when the right-click options the server set on other players (SET_PLAYER_OP) include `option` (ignoring case), or with `absent: true`, when they don't. Needs no other player in view. |
| `setFriendsChatName` | `name` | (0.18.0) Opens the friends chat Setup screen (its button on the Chat-channel tab's friends chat panel) if it isn't open, picks Set prefix, and types `name` into the server's text prompt. Check it with `assertWidgetText` on 94:10. |
| `joinFriendsChat` | `owner` | (0.18.0) Opens Join Chat's prompt (client script 111, meslayer_mode10, which the Join Chat button runs) and types the owner's name. Leave Chat is `clickWidget` on 7:18. Talk with `chat` and a `/` in front. |
| `assertFriendsChat` | `owner`, `member`, `absent`, `rank` | (0.18.0) Passes when the client is in `owner`'s friends chat, with `member` listed when given (or, with `absent`, not listed). `absent` alone passes when it is in no channel. (0.23.0) `rank` also needs `member` shown at that rank, as the server numbers them: -1 unranked, 0 friend, 1 Recruit to 6 General, 7 owner. |
| `mouseClick` | `interfaceId`, `component`, `slot` | (0.8.0) Presses the left mouse button on the middle of the component (or its slot), for what opens on the mouse click itself rather than on a menu option, such as a dropdown's box. Assumes stretched mode is off. |

Dialogues are the chatbox's chat_left (NPC), chat_right (player), chatmenu (options), messagebox, objectbox and (0.6.3)
objectbox_double, the box with two items.

## Known limits

- Chat is sent by putting the text in the chat input and sending an Enter key to the client's canvas. If a key
  remapping plugin is on, it may swallow the Enter. When the client leaves the line in the input, the runner asks for
  the canvas's keyboard focus and presses Enter again, up to five times two ticks apart (0.5.1); the result says
  whether the canvas had focus. (0.17.0) An open chatbox prompt takes the Enter for itself, so one of those tries
  closes it instead (once per line), and the result also says whether the Swing thread had sent the last Enter,
  where the keyboard focus was, whether the window was active and any prompt still open. (0.19.0) It also names
  which of the chatbox's own checks would drop the key: no key handler on chatbox:universe, a hidden mes_layer_hide or
  chatdisplay, varbit has_displayname_transmitter at 0 or keyboard_timeout; or that none of them would. The listening
  varcs and settings search varbits, which count only with a window open, are noted apart. If the line still stays,
  restart the client and keep that result: its detail is what will find the cause. (0.21.0) A level-up box over the
  chatbox leaves no input to type into, so `command` and `chat` click it away first and send once it has gone.
- `walk` needs the tile on screen: it clicks the 3D view, as a player does. Walk in stages for far tiles. When the tile
  is off screen it turns the camera toward it, so a script can leave the camera however it finds it.
- Auto login starts the login by setting the client's game state to LOGGING_IN, as RuneLite's developer tools do.
  If it doesn't log in, the plugin log (`C:\RSPS\.runelite\logs\client.log`) says what it tried.

## Building

`./gradlew -p test-runner build` (CI's `test-runner` job). The tests run without a client: steps, the runner, script
parsing and the result files are plain Java, behind the `Game` interface that `ClientGame` implements over RuneLite.
