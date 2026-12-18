# Isolated integration checks

These scripts deliberately change, back up and restore a disposable world. They refuse any panel whose `PUBLIC_ORIGIN` is not `http://127.0.0.1:18080`. Use a fresh installation made with `scripts/setup.py --local`, never a production project.

The main check is documented in the root README. To exercise the extension manager too, compile the original, harmless Java fixture using the test server's cached Paper API:

```bash
docker run --rm --user "$(id -u):$(id -g)" \
  -v "$PWD/data/libraries:/libraries:ro" \
  -v "$PWD/tests/plugin-fixture:/fixture" \
  -v "$PWD/admin/jobs:/out" -w /fixture \
  maven:3.9.11-eclipse-temurin-25 sh -c \
  'mkdir -p classes; javac -cp "$(find /libraries -name "*.jar" | paste -sd :)" -d classes DCTestPlugin.java; cp plugin.yml classes/; jar cf /out/plugin-fixture.jar -C classes .'

docker compose exec -T panel node - < tests/plugins-integration.cjs
```

The check uses the real Modrinth catalogue, verifies a real download, cancels it, streams the fixture upload, confirms that staging leaves the running server untouched, cancels and imports again, then activates it with a backed-up restart. It checks Paper's `onEnable` log and restores the preceding backup, confirming that the added plugin disappears and the core plugins remain. A temporary web account is removed in `finally`.

Unit tests cover incompatible archives, protected core names, missing dependencies, unexpected changes to an installed JAR, rollback after a failed copy, authentication/CSRF, transfer verification, and health indicator thresholds. Run those without a Minecraft server using the root README commands.

## Ground Zero emergency radio

1. Run the checks in `AGENTS.md`. The Node smoke test uses a temporary state directory, a local RCON fixture and a Web Push stub. Check SSE and HTTP delivery, recipient privacy, single-use pairing, a disconnected team member, revocation and no duplicate notifications. Never reuse live subscriptions.
2. On disposable Paper, check that the first alarm pulse and landed crate appear exactly once in `SelfTest`. With two survivors and a classic player, broadcast a line from the panel. Only the survivors should hear the bell and see the literal text. Confirm the recipient count and verify the refusal with no survivors.
3. Pair a test device via `/apoc alertes`, try the same code again, then revoke with `/apoc alertes stop`. Check repeated siege hits on one base and the next attack after a minute of quiet. Verify the drop notification on landing. A real end-device delivery check needs an HTTPS staging origin and a consenting test device.
4. Open `demo/#radio` on desktop and mobile. Combine search and category, switch channels with unfinished drafts and send a simulated broadcast. Check that the ordinary chat is unchanged and that no live API or Push service receives a request.

## Ground Zero field guide

1. Run the checks in `AGENTS.md`. `WeaponLabTest` verifies the published demo fixture against Java rules. Check the five-second plugin status for ten weapon records, recipes grouped by output and fifteen archetypes. Verify that changing pistol damage or sound radius and reloading updates the panel.
2. On disposable Paper, select an exposed survivor on a clear street. Check `/apoc admin spawn <player> <kind>` for ordinary creatures, infected animals and the unique delayed boss. Check the audit, global and per-species caps, refusal for offline, protected and Refuge players, and refusal when no clear spot exists. `SelfTest` covers the health of newly infected and reloaded wolves.
3. Run the built static demo at 320, 390, 1024 and 1440 pixels. Open the comparison for the Spitter, adjust hits, change both selections and inspect both recipes. Escape should return focus to the trigger. Spawn Némésis for Sam and check that its resistance only affects matching damage. Verify **Joueurs → Objets** for Sam and Robin, including returning to the vanilla catalogue.
4. Check for zero calls to `/api` in the demo. Stop the cold front, run the eclipse and rain, then wait for extraction to finish before starting a migration. Check the warning, the 32 moving Walkers, the fleet, cancellation and reset. The adapter tests advance the clock without sleeping.

## Ground Zero player monitor

Run the plugin checks from `AGENTS.md`, the Node HTTP smoke test and the Svelte tests. Use fictional players for browser captures. The demo has Sam and Alex on the same team, Mia alone, Robin in the classic world and Lea offline with a guarded bag.

1. Check **Joueurs → Sam** at 320, 390, 1024 and 1440 pixels. Turn the skin, inspect both hands, read fuel and verify the four accessible gauges. Check reduced motion, infection thresholds at 25, 50 and 80 percent, disabled thirst and a health maximum other than 20.
2. On disposable Paper, check a single cure before the deadline. Verify the journal, unchanged HP, cleared symptoms and persistence. Retry after the deadline and after a successful cure. Both attempts must fail.
3. Move Sam beside Alex, then remove Alex from the team between selection and dispatch. Check that the second move fails. Send an accented private message, verify only Sam receives it and check both audits for absence of the text and encoded argument.
4. Open Lea’s profile, locate the Revenant and follow the selected bag through release. Check two simultaneous bags, the UUID after a name change, the Y coordinate, expiry and a new city epoch. Check that a stale snapshot hides the gauges, buttons and locations. Robin must retain the classic controls.

## Ground Zero player infection timing

On a disposable server, apply each preset and check the first countdown after a new infection. Expect 02:15 for Nightmare, 03:00 for Normal and 06:00 for Relaxed. Confirm the same values through `/apoc guide` and the panel. On Normal, expect fever at 45 seconds, cough at 90 and hallucinations at 144. While a player is infected, change `infection-seconds` to 135. Check that the stored deadline stays fixed, including after a reconnect. Cure the player and verify the next infection uses 135 seconds. Check that the remaining-time warnings still fire at 30, 10 and 5 seconds.

## Ground Zero extraction

Use a disposable Ground Zero city with the default settings. Run the empty-world checks from `AGENTS.md` before connecting any clients. `SelfTest` verifies the generated pads, the temporary beacon, the siren, a late wave and the Némésis signal. `HorrorSelfTest` checks native navigation after the first physics ticks.

For a client playtest, use two teammates and a third player outside their team. Give each teammate a different saved bed in Ground Zero and record its coordinates. Record the contents of both inventories and the initial results of `/apoc stats` and `/apoc recipes jetpack`.

1. Find a pad with `/apoc extraction`. Check the helipad and a police forecourt. A player one floor below the helipad must be refused.
2. Have the teammate and outsider right-click the beacon. Within 45 seconds the leader uses Shift + right-click. Only the two teammates should see the countdown. Confirm the red flare, alternating alarm and seven-block ring. Verify that the live rescue marker shows two passengers.
3. At seven blocks the leader remains eligible. At eight the leader loses their place. Moving back, trying to register again and trying to launch a second flight must all leave one passenger. Check death and disconnect on separate attempts. With nobody left, the siren, marker and countdown must stop.
4. Hold the circle for two minutes with the remaining player. Check the six wave times against the [player guide](../apocalypse/README.md#extraction--alpha77). Population caps can limit the number of arrivals. A survivor still infected at zero must stay at the beacon without a reward.
5. Complete a flight with both teammates. Each must return directly to their own bed in Ground Zero with the same life and inventory, 150 extra points and the turbine recipe. Repeat with a loot container open at departure. Check that it closes and that the second success unlocks the jetpack. Use `/apoc leave` to verify the original Val d’Aube inventory. Rejoining and reconnecting must grant no extra points or starter items.
6. Obstruct one saved bed and check that its owner reaches another safe room. Repeat with no accessible beds and verify that the survivors stay at the pad with their inventories, points and extraction counts unchanged. Restore the beds and cancel just one player’s teleport. Only the other teammate should return to bed and earn the reward.
7. Check recovery in `StoreTest` before and after the player save. A confirmed direct flight must preserve `CLASSIC` and remove its temporary `APOCALYPSE` snapshot. An older flight that applied `CLASSIC` must keep its survivor snapshot for the next entry. Confirming twice must pay only once.

## Ground Zero streets and automatic metro

With modern streets and seed 30, check the café at République. The sign at X −12, Y 67, Z −115 should read **CAFÉ / L'Aurore / Torréfaction** on a fresh city and after an upgrade from alpha.62. Check that the sign remains passable and the landing underneath is yellow. Repeat after reloading the city.

On a disposable city with all 14 original M1 and M2 entrances generated before alpha.67, check the track closest to the old stair support. The display should indicate the island platform and both cars should open there. Check that the other track serves its outer platform. Then follow the [entrance upgrade procedure](../docs/ground-zero.md#le-métro-automatique). Check that a changed block near the bottom or a player marker on the first step rejects the entire operation, leaving the other steps untouched. Restore the original blocks and markers. Expect 54 changes for each previously widened entrance and up to 80 for an original narrow one. République has a single shared entrance. Save and restart. All previews should return `METRO_CURRENT`. Check both lanes of 20 steps with three blocks of headroom and both 2 × 2 landings. Check the clear 9 × 2 × 3 space under the stairs. Walk from each lane to both outer platforms and back via the underpass, including at Jardin Est and Université. Never cross the tracks.

Use an isolated, generated city with the current DuckCatApocalypse build. Run `tests/ground-zero.sh`, `scripts/apocalypse-test.sh selftest` and the matching `horror-selftest` job in [AGENTS.md](../AGENTS.md). Check the log for all four façade rotations, the utility junction, 33 reachable bays on M1, 13 transfers and 60 stops. Expect 7 stops on M1, 8 on M2, 17 on M3, 11 on M4 and 17 on M5.

Compare the 59 surface entrances with the [interactive map](https://drslid.github.io/DuckCatMine/metro/). République shares a single entrance. For every integer X and Z from −600 through 600, the horizontal straight-line distance to the nearest entrance should be at most 197 blocks. Street routes can be longer. Check the 24 stairways from the sewers against the [station list](../docs/ground-zero.md#traverser-la-ville-par-les-égouts).

On a disposable server, enter a pump room as a survivor. Verify that a fast patrol starts at the configured distance along a dry collector and closes in without teleporting. Move silently behind a pump and test a diversion. Inspect both an original and a newly equipped room. A full barrel should have 9–13 stacks including a manual, rare equipment, firearm and ammunition. Leave a personal item, check the shared 25-minute deadline with a second survivor, then break the barrel. Revisit after a restart to confirm that the barrel stays gone. Check a claimed room and a surface-only visit as negative controls.

Check the full two-block doorway in both directions. Walk straight at 0.45, 0.55 and 0.70 blocks either side of the centre, then approach diagonally. Expect no cancelled movement. At 0.88 blocks the jamb should guide a shoulder inward once without turning the camera. Repeat with 0.032-block steps to cover movement below Paper’s event threshold. Check that brushing the outside of a car in parallel does not board it. At 1.14 blocks the glass must still block entry and exit. During closure, stand on each side of the sill and verify that the nearer side wins. A terminus allows exit only.

1. Request `apocalypse admin map 640 46` from the test console. Wait for the PNG and JSON timestamp to change. On a pristine city, compare the 1,280 × 1,280 image with `MetroNetwork.ROUTES`. Follow orange M1, cyan M2, green M3, purple M4 and pink M5. Check every bend in both directions.
2. Enter as a survivor and run `/apoc metro`. Check `/apoc gps metro M3` selects the nearest green entrance and `/apoc metro M4` lists stops and transfers in order. Click **[GPS]** to switch to M4. Walk to X −10, Z −116. Check the shared street sign and underpass. Check both tracks on each line. Each display should indicate the outer platform and both cars should open only on that side. Time **ten full seconds** from the end of opening to the start of closing. Listen for two warnings before the doors close. Check that closed doors, windows and the opposite side block passage, including when you sprint or right-click.
3. At Atelier, walk into separate cars with two survivors. Use movement keys alone to board, walk around and exit. During turns, check that each survivor stays on the floor, can look around and cannot cross between cars or leave through closed doors. At République, walk onto the outer platform with one rider and continue to Archives with the other. Repeat in the reverse direction and at a north–south station. Ride each loop through its last stop and back to the first. Check that everyone gets off safely at both M1 termini before the turnaround.
4. Repeat boarding on a copy of an existing M1 line without rebuilding the map. Remove a rail on the disposable track and check for safe release. Test a disconnect, an admin teleport and scenario suspension during a trip. Check for unexpected returns to the train, forced chunk loads and leftover carts, displays or interactions after everyone leaves.
5. Use a dark service bay. Break line of sight, crouch past an opaque wall and leave the last seen position. Check that the infected inspects the empty spot and leaves, then responds to a fresh sound or a new sighting. Repeat in daylight and from behind at close range. Test the train noise and ensure a surveyed bay stays clear after reloading the chunk.
6. Only on the disposable stack, verify refusal while the city is open, a player is connected or a bag remains. Close Ground Zero, disconnect everyone, then rebuild from **Gestion → Carte et rues → Redessiner le terrain → Ville neuve**. Check the full backup, retained dimension and SQLite copy, changed world ID, incremented epoch, unchanged profiles and paused status. Confirm an old terrain-only restore cannot cross epochs. Refresh the map before reopening and verify that the rebuilt city has continuous tracks on M3, M4 and M5.

### Infected and metro passengers

1. On a disposable city, board both cars with one survivor per car. Keep another survivor outside. Approach each open doorway, window and closing door with a walker or runner. Check that the infected stays outside. At melee distance, hits must hurt only the survivor on the platform. Repeat immediately after disembarking.
2. Check both directions through a bend on each loop and at an M1 terminus. Place a stationary walker on the recessed rail ahead of a train, then a crawler in the path of the rear car. Check that both clear the train without going through a wall or losing the passengers. Try teleporting a walker into the car, then to the same horizontal coordinates on a different floor. Only the first teleport should fail.
3. Check the first impact on real rails, including legacy raised M1 and a curve. Expect 2 raw damage just after departure and up to 24 at cruise. A surviving breaker pushed back between the cars should take one hit even across a station stop. Another train can hit it again. Check zero damage on initial appearance, at rest, on the platform, on a passive animal and on a protected bag carrier. Verify cancellation of the Paper damage event and safe displacement of survivors.

### Platform screens

1. On a disposable city, check both sides of all 60 stops with no train present. Walk along the glass. Try a diagonal sprint, a jump, small steps and a detour around each end. Follow the **↓ Passage** stairs to the opposite platform and back. Take the level corridor at République. Walk all 12 other [transfer passages](../docs/ground-zero.md#changer-de-ligne-sans-remonter-dans-la-rue) in both directions. Check the line, destination and distance on each sign.
2. Watch each doorway through arrival, the ten-second stop and departure. Only the served side should open. Walk through each open door in both directions. Check that the closed side blocks passage even with trains on both tracks. Test the island fallback with an older staircase.
3. Leave and return to check that displays disappear and come back once. Check a legacy M1 with raised rails and no underpass. It should remain accessible without screens.

### Resale counters

1. On a disposable world, try `/apoc gps revente` on both street plans. Check bank entrances, both platforms of République, the wrecks and both M1 termini. On an existing city check each support against the real blocks, verify the nearby chest stays usable, then unload the chunk and check the cabinet disappears. Distant bearings must never load chunks.
2. Try a stack of eleven scrap. Left-click it to select four, right-click for eight, then cancel. Confirm the maximum for two bills and three items left. Repeat with 63 bills, full storage, an item freeing its own slot, insufficient space, changed inventory, exchanged serial numbers, double-click, dragging, number keys and a quote older than 60 seconds. Never discard an unpaid item or spill bills.
3. Test ordinary items, worn boots, a backpack manual, cash, a GPS, a filled bundle and a filled shulker. Verify the manual bonus disappears after the sale. Compare each resale price against the cheapest available purchase per unit. Test a zero-price shop and large rare metro lots. Reject sales after a change of life or world, walking away, loss of base access, power failure and damage to the support. Confirm the classic world is unaffected.

### Platform seats and vending machines

1. Compare a fresh city with a disposable alpha.67 city after the [station upgrade](../docs/ground-zero.md#rénover-les-quais). Use the 15 original M1 and M2 station centres, including both République stops. Check that a changed block, a player marker, a protected area or a nonempty chest or barrel prevents the entire station update. Empty a searched chest before retrying. Check its original search time, stock and refill deadline after saving and restarting. Repeat the preview and expect `METRO_CURRENT`.
2. Count 540 seats and 240 machines across the 60 stops in a new city. The original 15 stops account for 135 seats and 60 machines after renovation. On a fresh Y 46 map, look for one marker of each colour per station. Check the legend and prices on desktop and mobile, including the demo. Inspect the wrecks at Les Docks, Halles and Fonderie and the rotated platforms at Jardin Est and Université. Check clearance along the aisles, doorways and tracks. At Gare du Sud, check that the old glass booth and red and green readers are gone. Right-click the seat at X 46, Y 45, Z 257 from three blocks away at Z 260 with an empty main hand. Check both clear rows in front of the other benches. A second survivor must be unable to take the same seat. Sneak to stand in the aisle. Check that disconnecting frees the seat and that walking onto a train still works.
3. Approach a station on a disposable alpha.69 map and verify the original **BUTIN RARE** sign now shows **8 $ / lot**. Confirm that a customised sign and a sign inside a protected area stay unchanged. Compare the inventory and refill timestamp before and after the visit.
4. Right-click the rare machine with two survivors. Expect two or three shared rare lots by default. Opening and closing the menu must cost nothing. Have both players left-click the same offer. Only one should receive the selected lot and pay $8. Check that a full inventory, seven bills, a power outage or an outdated offer leaves both cash and stock intact. Check that hoppers and redstone cannot remove supplies. Pause and resume the scenario, then verify the remaining time and the first refill after 25 active minutes. The neighbouring station keeps its own stock.
5. Upgrade a station with a partially sold rare inventory. Check its remaining stock and deadline. At a stop on every line, compare each machine’s menu, delivered item and actual debit. Buy sealed water for $4 at the light blue machine, a ration for $7 at the lime machine and a bandage ($7), smoke flare ($10) and adrenaline ($12) at the pink machine. Repeat the race for the last item, power failure and stale offer checks. Verify that each machine keeps its own stock through a restart.
6. On the platform, check `/apoc gps eau` and `/apoc gps marché` with machines in stock, sold out, unpowered, claimed by another team and unloaded. Check that the GPS reads available offers without loading chunks or triggering a refill. Return to the street and confirm street prices and refill times remain unchanged.

### Location-specific loot and restocking

In an existing city and a new one, right-click residential taps and basins in furnished houses and apartment kitchens with a glass bottle. Check empty sinks and filled cauldrons retain their level. Test either hand, a stack of two and full storage. Expect a single refill per click, no dropped items, and the empty bottle back after drinking. At 40% hydration a tap refill should reach 90%, including a clean bottle saved before alpha.121. At 85% it should reach 100%. Check the journal sees the bottle. Check coat hooks, ordinary cauldrons, sewer fixtures and taps in another team's claim. Verify rain contamination with and without a roof.

Visit a disposable alpha.110 collector on alpha.111. Check both orientations across a chunk boundary. Expect two adjacent water sources on mossy bricks, three dry lanes and dry crossings at ladders and metro stairs. Both sources must mark a bottle as contaminated. Leave a claim, a modified tile and an opening in the retaining wall and check that those tiles stay dry. Fill a widened tile back in, restart, and verify that the visit never reopens it. Compare with freshly generated collectors.

In a sewer bypass, aim at both outlets behind the copper grate. Check both orientations, mossy supports, empty basins and filled basins. Right-click either the hook or its base with a glass bottle. Expect one contaminated refill per click even in dry weather, with the original block and water level intact. Verify both hands and full storage. Check +50 points from a tap both before and after purification on a lit campfire. The unpurified bottle still carries the infection risk. A bottle taken from the channel keeps its separate emergency limit. Breaking the hook or replacing it with a player hook must disable the outlet.

In a disposable city, check kitchens in both houses and apartments. Expect food alongside occasional sealed water or empty bottles. Check bathroom supplies for empty bottles. With two empty bottles, right-click a water source and verify one bottle remains empty. During contaminated rain, fill a bottle outdoors and purify it on a lit campfire. With the city economy enabled, drink it at 10% hydration and expect 35% and an empty bottle back. A sealed bottle should then bring hydration to 85%.

On disposable cities with both street plans, check one eligible chest per house, cabin or farmhouse. Count bedroom barrels, barns and cellars separately as controls. Across first openings and refills, expect 30% pistols, 20% shotguns, 10% SMGs, 10% blades and 10% reinforced clubs. Check each firearm for 30–100 rounds. In apartment bedrooms, exclude floor bonuses from the sample and expect half those rates. Verify that rare floor bonuses still occur at the configured rates.

The default detached house bedroom lot must still contain a local item and at most two stacks. Verify that a second player sees the same weapon, reopening does not replace a taken weapon, and a single free slot is reserved for local loot. Swap a firearm for another of the same type, restart Paper and check that the next restock preserves the deposit.

On a new city, leave generated items in bathroom and kitchen barrels, cellar chests and garage storage. Record their slots and full values. Restart Paper, wait for the deadline, then check that all untouched stacks renew and no personal items move. On an older city, an unrecognized hash must leave the stack intact. Empty such a container and verify that the next opening restores its normal restock cycle.

1. On a disposable world with the default tables, check freshly rolled containers for at least one local item. Look for cash at a bank, a firearm at a gun shop and a spring, jerrycan or repair kit at a garage. Check that a school supplies a book, paper or compass and a church supplies a book or candle.
2. Open a generated chest with two players. Move one stack and deposit another item. Keep the chest open for 25 active minutes. Both players should see the same refill within one second of the deadline, with both reserved slots intact. Open a barrel later and check that its deadline is independent. Leave it closed past its deadline, then open it twice and verify a single refill.
3. Repeat with a player chest, a generated chest emptied and used for personal storage, an airdrop and a one-time treasure. None should receive a periodic loot refill.

### Bar and restaurant drinks

In a disposable city, check both first opening and refill. With default rules and enough space, a bar should offer 4–6 draws including a drink and a restaurant 5–7 including a hot meal. Check a player deposit survives a refill. Try beer, vodka and whisky in each hand with a full hunger bar. Release early, then finish a bottle. Expect one empty glass and 1,200 ticks of nausea. Starting at 40% hydration, expect 65% after beer, 90% after sealed water and no change after vodka or whisky. Check the 100% cap, disabled thirst, both economy settings and an old beer stack after pickup. Compare identical hits before and during intoxication. Check that the health lost after armour and the absorption hearts spent are each halved. A second bottle refreshes the same effect without stacking the reduction. Check milk, natural expiry, unrelated nausea, cancellation, a new life and the classic profile. Check the last bottle and medical alcohol separately. Search for `boisson` in the panel catalogue and check the three colours and maximum quantity of four.

### Apartment styles and supplies

On a disposable V9 city, sample each style in four orientations. Compare with fresh V10 chunks, including a building across a seam. Check the hall, beds, sinks, stairs, cellar, damaged upper floors, bridge lanes, campsite and fortified windows. Try an exclusion, a claimed tower, an occupied edit, a changed block and a private tile. Check that the conversion waits for occupants, skips conflicts and never repeats after a restart.

Record the slots and deadlines of all six containers per floor. With the defaults and empty slots, expect two extra stacks per kitchen and bedroom, one per bathroom. Check each style’s preferences, two simultaneous viewers, a deposit and a nearly full chest. At the 25-minute refill, compare the ordinary weapon and rare rolls, attic, basement, roof and house controls. Test an older custom roll cap and an explicit `apartment-extra: 0`.

### Apartment basements

Start with a disposable alpha.72 city and record the contents and refill deadlines of the original cellar chests. Visit apartment towers on alpha.73 and check the stairs, the route to the sewers, the storage cage and all three types of workroom. Confirm the extra stash only appears in selected towers. Include an exclusion, a claimed tower, a modified staircase and an unmarked private barrel on a planned loot position. None of those rooms should be populated. Break a new barrel, restart and revisit. Verify no replacement and no change to the original chests. Compare with newly generated chunks, including a tower spanning chunk boundaries.

Use the default bonus rate and then zero on the disposable copy. Check single shared lots, the 25-minute refill, preserved deposits, and the absence of apartment bonuses on roofs, in ordinary houses and in deeper tunnels. The two NEXUS armour pieces remain exclusive to gold vending machines.

## Ground Zero cellar supplies

On a disposable alpha.93 city, record the contents and deadlines of residential cellar chests and barrels, including a fortified house, a rich basement, the three apartment themes, attics and surface storage. Keep the old configuration on upgrade. Check two simultaneous viewers, a moved stack, a deposit and a nearly full container. Expect no early roll or second lot on reopening. At the 25-minute deadline, ordinary cellar chests gain four stacks, fortified chests and specialist barrels gain three, and supply barrels gain two if space permits. Confirm room-specific supplies, unchanged attic and shop limits, no additional water or cash and no changes to player storage. Repeat after a restart.

## Ground Zero attics

On disposable V8 and fresh V9 cities, sample both street plans and all rotations. Record the beds, taps, existing loot coordinates, contents and refill times. Walk from the bedroom landing up the five rungs of each of the four detached houses or both lanes of the back stairs under the three terrace roofs. Open the attic cache, descend and repeat across a chunk boundary. Check the themed title, the first lookout alarm, the shared 25-minute refill and the original bedroom and cellar loot. During an eclipse, check the two dormer recesses, the ladder exit, the studio window, the street and the terrace.

Visit occupied, protected and player-modified plots on the V8 copy. Check that the conversion waits for occupants, skips protected or conflicting work, and never turns unmarked storage into loot. Check the attic marker after generation, migration and restart, including after removing a looted cache. Verify that a custom houses folder disables the built-in pavilion upgrade.

## Ground Zero clothing shops

On a disposable copy, run `ClothingSitesTest`, `ClothingRackTest`, `GpsChartTest`, `PlaceLootTest` and `SurvivalUpgradeTest`. Run the full Paper checks. Use `/apoc gps habits` in both street plans. Check the original loom by the shop window, a loom in a house and a player-placed one. A power cut disables purchases while both barrels and the chest remain searchable. Check 5–8 stacks per empty container, a leather piece, the 25-minute restock and a retained deposit.

Select a scout outfit with 42 bills and one free slot. Confirm once and check balance, item ID, +12% speed while equipped, Protection III and Unbreaking III. Reopen with 41 bills. Check full storage, cancel, repeated clicks, drag, hotbar keys, distance, access rights and a life change before purchase. At a speed tier change the old boots quote must be refused. Check a bag round trip with the reinforced silent boots and Feather Falling IV.

## Ground Zero stealth

Compare two survivors with and without the pack on disposable Paper. Stand still, then walk, sprint, crouch and open a chest. At default settings check **Silence**, **Pas 8 m**, **Course 32 m**, **Silence** and **Fouille 5 m**. The second player should remain quiet. Shoot and take a step a second later. The 48 m shot should stay visible for two seconds, then yield to the step. Check that the search timer can outlast the noise. Run `/apoc gps bruit` on stone and wool and verify that the command creates no new signal. Check the five bars, three digits, a long route name, heartbeat and camouflage. Repeat after changing life and after pausing.

Compare the GPS forecast, meter, noise zone and response of an unseen Walker 6 blocks away. On stone it should hear a normal step. On grass blocks, short or tall grass over dirt, sand and red sand it should stay idle at that distance. Check 4 and 16 blocks for walking and sprinting, and 32 and 128 for the Résonant. Check wool, crouching and silent boots, then verify that a shot still carries 48 blocks on either surface.

Walk on stone behind a wall within four blocks of an idle Walker. Compare bare feet, a renamed pair, speed boots, silent boots in the backpack and silent boots equipped. Only the equipped silent pair should remove the walking warning, the new noise marker and the Walker's reaction. Sprint and fire a shot with the pair equipped. Both should leave audible leads. Equipping the boots during an investigation must leave the existing search intact. Remove them and check the warning again. The local Minecraft step sound can still play.

After the empty-world door check, use a disposable corridor with a two-block lintel. Let a Pursuer see you through an open wooden door. Close it and move away silently. Check the click, one second of warning, both halves opening together, natural passage and no damage. Reverse the approach and hinge. Repeat from three blocks away with a guard, security officer and engineer Walker. From farther away, the Walker may forget the trail before crossing. The handle must stay untouched for a plain Walker, an infected wolf, a noise-only lead, an iron door, a powered door, a claimed building or a cancelled interaction. Ordinary siege attacks remain independent.

During an eclipse on a disposable city, keep one survivor outside and move another across the threshold in both directions. Check the porch, window overhang, open doorway, first interior block, upper room, balcony and cellar on mirrored and rotated houses. Repeat with a torch, without the pack and after teleportation. Verify the street mask and personal time change independently of real potion effects. Check that a lone canopy still blocks rain and leaves the eclipse visible. Descend each metro entrance in both lanes. The first four steps remain exposed, then the underground flight, platforms, trains, bends and transfers stay clear until the player steps outside again.

In an existing city block, face a visible infected in the street through a window. Start an eclipse. From inside, check that the room and its glass partitions stay clear while the street turns black and the infected loses its red GPS dot. Compare the other survivor’s view from outside. Repeat at a shopfront, a broken window and an open doorway with a torch and no pack. Walk through a passable breach in both directions. End the eclipse and verify that the view and GPS contact return when the infected is in sight. Confirm that intact panes and gaps match their original block states without a rebuild.

After the empty-world checks, use a test survivor outside the Refuge with no spawn protection. Try both with and without the resource pack.

1. Use the **Voile macabre** from the Ground Zero catalogue. Check the 60-second countdown. A second click must leave the spare item intact. A Walker four blocks away should lose visual contact while a Walker at three blocks and a Stalker remain capable of seeing the player.
2. Repeat by crouching in an unlit room for five seconds. Turning in place is allowed. A step halfway through must restart the timer. Verify that sprinting, a successful shot and stepping into open rain each remove the effect. Compare walking under a roof and walking outdoors during contaminated rain.
3. Face a Stalker within fifteen blocks, turn away, then approach. Check the heartbeat with a clear view, glass, opaque cover and smoke. Verify that a second player cannot hear the cue and no sound marker appears on the web map. Repeat for Némésis and two separate hordes. Check that the normal detection gauge still works.

## Résonant on disposable Paper

1. Run SelfTest in an empty enabled city. Check acoustic retargeting, lack of sight, inspection, departure, the copper pickaxe delay, interruption and protected blocks. Run HorrorSelfTest for a measured wolf chase, a targetless charge at 1.5 times the calibrated wolf speed and a three-block leap. With the default wolf setting of 0.44, expect about 8.45 and 12.67 blocks per second on the same flat lane.
2. On a fresh test copy, fire once in an open district. Crouch and leave the origin in full light. Check the impact at the origin and use a decoy during the retreat. Confirm the new destination and the absence of a player target. Stand at the next audible impact point to check damage.
3. Start a natural hunt with a gunshot. A burst must still create one hunter. Try another at 599 seconds, then at 600 seconds of active time through the bestiary. After another 600 seconds use a gunshot. Check three independent memories, no visual target and shared convergence. Let all three lose the trail and check that the population stays at three. Kill one and wound two. Check their HP and count after a pause, unloading the area and restarting. Cancel a death and pause during an asynchronous arrival. Check that neither affects the population or cooldown and no tickets leak. Compare a client with pack 1.12.0 and one without.
4. Leave a wounded hunter 114 blocks away outside simulation range. After the area unloads, fire once within hearing range. Verify the return on the same floor with the saved HP after Paper promotes the chunk to entity ticking. Check the countdown and population remain unchanged and the tickets are released after the hunt.
5. In a disposable city with seed 4242, put the hunter on the street by X 4, Z −125 and make a shot at Y 45 on the République platform while empty trains run. Check each contact from Y 64 through Y 50, native gravity, the warning and the strike near the echo. Repeat off-centre. Check a claimed area stays intact and a vetoed block stays in place. Delay the first three impacts and go silent. The shaft should stop advancing ten seconds after the last sound. Check that the platform, trains and rails remain intact.

## Infected sounds on a Java client

1. In a disposable city, place two listeners 2 and 12 blocks from the same walker. Keep the **Hostile Creatures** slider identical. Swap positions, then compare the same distances vertically. Groans should be loud nearby, quiet at 8 blocks, faint at 12 and absent at 16. Check the real sound origin at 12 blocks and verify a Spitter can still signal an attack from 20 blocks. Footsteps end at 12 blocks and stop when the walker stands still.
2. Accept the pack on one client and decline it on the other. Compare a charging Jumper, a dying Bloated and a Smiler. Listen for a single cue per action. Check the Stalker's quiet breathing with the pack and its silent movement on both clients.
3. Listen for a Howler, a migrating horde and Némésis at increasing distance. Turn around and check the direction of the distant sound. Verify that a wave never produces a full-volume zombie at the listener’s feet. Changing sound volume must leave the hearing gauge and infected reactions unchanged.

## Vehicle sounds on a Java client

Use an isolated city and the [HTTPS pack setup](../resource-pack/README.md#construire-et-installer-le-pack). The local HTTP installer does not offer a pack. Run the empty-world checks before connecting players. Test each supported client against its matching Paper version.

1. Accept pack 1.12.0 with `vehicleSounds` and `recordedEngines` enabled in its manifest. Have one player drive, another ride along and a third stand by the road. Compare the quiet petrol sedan, light 150 cc motorcycle, turbo diesel van and off-road diesel 4×4 against the [54-second guide sample](../site/public/audio/moteurs-ground-zero.mp3). Each engine plays for 12 seconds in that order. The metro starts at 0:48. Listen for movement past the roadside player and for gaps, clicks or overlapping engine sounds inside the vehicle.
2. Before moving, check that the engine is silent. Accelerate, cruise, release the throttle and brake with **Jump**. Stay seated to hear the idle. Press **Sprint** to check the horn. Exit, re-enter and start in reverse. Verify that dismounting, running out of fuel or destroying the engine ends its sound. Check that a parked wreck stays silent and that stopping one vehicle leaves a second nearby vehicle of the same model audible.
3. Listen on both a platform and a train. Check braking on approach, ventilation while stopped, electric traction at departure and rolling between stations. Verify that the door warnings remain audible and the sound ends when the train disappears.
4. Repeat with pack 1.10.0 and its original manifest without `recordedEngines`. Verify that the synthesised engines play at their original cadence and that both packs have identical horn and metro sounds.
5. Have one listener decline the pack while a second accepts it. Check the vanilla fallback for the first listener and the custom sounds for the second. With pack 1.9.2 and its original manifest without `vehicleSounds`, both listeners should hear the fallback. Check the client log for unknown sounds. Restore 1.11.0 and verify that leaving Ground Zero, disconnecting and rejoining clear stale audio.
6. Compare the panel’s noise reading and infected response on the same route with and without the pack, using matching speed and engine health. Check that changing client volume leaves the simulation unchanged.

## Jetpack and visual checks on a 26.4 client

1. Join Ground Zero without the pack. Equip the jetpack with no cans, then add a full 20 L can and an empty one. Expect `Aucun jerrican`, then `20 / 40 L · 02:30`. Stand still and verify that the reading holds. Thrust in short bursts and check the profile panel. At 20 TPS, one full can gives 150 seconds of thrust. Check the yellow and red warnings at 30 and 10 seconds. Unequip and leave the world to check cleanup.
2. Repeat with pack 1.10.0, first on vanilla and then on Iris with LabPBR enabled in each supported shader pack. Compare a dark garage and daylight. Inspect skin highlights, metal, paint, tires and ordinary concrete. Check parked and running lights, the shadow under each model and cargo after loading an older vehicle.
3. With pack 1.10.0, check that the red sky and distant pink haze leave the held item clear, foliage green and tunnels dark. Visit a newly generated avenue and check the hospital cross, rooftop markers, cables and kerb growth. With pack 1.8.0 and its original manifest, verify that a healthy player gets no `dusk` chain. Restore 1.10.0. Check green edges at 25% infection, a red rim at 50% and peripheral colour separation at 80%. Verify a sharp crosshair and a legible jetpack bar. Face the moon and trigger an eclipse. Check that the sky goes black after the warning and stays dark as you equip and put away a torch. Verify that the normal sky and personal clock return when the eclipse ends. Check `/apoc effets off` across a reconnect and restore with `/apoc effets on`. Cure, end the eclipse and return to the classic world. Check the client log for shader errors and confirm that unrelated post effects survive.

## Ground Zero campaign

On an isolated city with revision 1 street fixtures, record old hitboxes, stock and resupply deadlines. Revisit the same streets with revision 2, then restart. Check that the old machines survive both passes and new ones never block a door, claim, sewer hatch, roadway or metro entrance. Repeat on a new city.

Use `/apoc gps marché` to compare prices for the same product at two addresses. Check that distances and prices match the label, menu and debit. Reject stale or forged links, empty stock and outages. Race two purchases of the last antidote. Check both NEXUS items across a resupply and cancel a gold purchase before confirming. Verify that only one buyer pays and receives each unique item.

Use an isolated city. Run the empty-world checks from `AGENTS.md` before connecting a player. Repeat at `/apoc admin threat 200` and restart the disposable server to verify the saved wave. A new game must restore preparation and the full boss countdown.

- In the panel, preview 50, 100, 150 and 200. Only **Appliquer** should change the wave. Check that the bestiary preserves editable base values and the actual health of a wounded boss. An old plugin should still cap the control at 50.
- Equip speed boots, replace them with a different tier and remove them. Check that only the equipped pair affects movement. At 199.9 the current tier is IV. Wave 200 unlocks tier V.
- Start a fresh life at wave 0 without gear. Carry one Vitality manual in storage and a second distinct copy in the hotbar. Put a Strength manual in the offhand. Without clicking, check `/apoc skills` for two Vitality ranks and one Strength rank. Expect 20/28 HP and 20% extra damage against infected. Check that right-clicking consumes nothing and a duplicate UUID adds no rank.
- Move a book between the 36 storage slots and the offhand. Check that it counts once. Hold it on the cursor, store it in a chest, then give it to another survivor. The bonus follows the holder and stays inactive on the cursor or in storage outside the player inventory. Repeat while wounded and verify that retrieving a Vitality manual never heals the player.
- With 157 points and a carried Endurance manual, buy Endurance for 150. Expect two effective ranks and seven available points after re-entry. With three purchased ranks and two distinct manuals of the same skill, expect five effective ranks. Verify that a fourth purchase is refused, removing both books leaves three ranks and passive bonuses never change career score.
- Restore a life with a rank earned under the old `read_manuals` rules. Check that the rank survives re-entry without costing points and a restored copy of the consumed book grants no extra rank. Verify that the classic profile receives no bonus. After death, the new life starts without the old ranks or bonuses from books in the dropped bag. Recovering the bag restores only the bonuses from the books now carried.
- Wear the medic helmet with three Vitality ranks at wave 0. Check 34/34 HP after returning from Val d’Aube and 32 maximum after removing the helmet. Repeat while wounded and check that switching profiles never heals the injury. Test knockback resistance with the riot helmet, stepping and falling with parkour leggings, and attack recovery with assault leggings. Check that each bonus ends on removal.
- Join at wave 200 with a fresh life. Expect 40 HP before gear. Buy Vitality and Strength through `/apoc skills`. Each default Vitality rank gives 4 HP. Check that a wounded survivor above 20 HP keeps the same health after a profile swap. Check that the classic profile retains its own HP, inventory and speed.
- Return to wave 19 and watch a natural wave launch with multiple survivors. Check for one collective bonus at wave 20, no free healing and one boss countdown update. Moving to the Refuge, leaving the server empty or staging an extraction must not advance ordinary waves.

## New games and creature icons

Only on the disposable localhost installation with an empty server, the worker running and a generated Ground Zero city open, run the following command. It erases both test games.

```bash
docker compose exec -T -e TEST_WORLDS=both panel node - < tests/integration.cjs
```

The test checks every spawn egg PNG, summons a cow over a loaded chunk and checks its position. It then verifies successive resets through the authenticated API, including the backup receipts, Val identity, Ground Zero generation, seven M1 stations, the six new venue types and wave zero. Keep the newly created city empty until the Val reset has taken its backup. This checks that the first terrain region is published even before a player joins or a map is rendered. Use `TEST_WORLDS=icons` for the spawn check alone, or `zero` or `val` for a single reset. The Val-only test expects a city in preparation for the first wave.

On mobile and desktop, check **Nouvelle partie** in both headers. Escape must clear the password. A wrong password or the other mode’s confirmation must leave the worlds untouched. In the static demo use `demo` as the password.

## Street navigation and vehicle handling

Use a disposable Ground Zero city. Try both street plans. Match the plate to the approaching lane, right-click its post with an empty hand and compare `/apoc rue` with the journal shortcut. Check the private copy action, GPS buttons, claimed or missing posts and removal on pause. At République expect four forecasts, one at each M1 terminus and two elsewhere. Check east–west and north–south stations on every loop. Match line colours, next stops and transfer signs to the timetable and check that all directions run at least once a minute with clear tracks at 20 TPS. Only a platform with an actual train may confirm boarding.

Select `/apoc gps labo` from the centre. Check the route on the dial and paper map, leave a turn behind, then switch between `direct` and `route`. Check the bed bearing, unknown terrain, another run and descent into the metro. Repeat with the pack declined. Temporary obstructions still require a detour.

Drive all four vehicles around each roundabout in both directions with keyboard and mouse steering. At parking speed, check clearance near a post. Test a frontal obstacle and a wall at higher speed. Keep the vehicle contact test pedestrian on foot even when vanilla would spawn a jockey.

With hungry players in each seat, aim through the vehicle's boarding area at open air. Hold use to eat bread, drink from the off hand and apply a bandage. Repeat on the move with the driver and a passenger using items simultaneously. Check for one consumption and one effect per action, one empty bottle after drinking and no loss on early release. Apply a macabre veil and fire to break cover. Leave one passenger seated while another gets out and boards again. Check that the seated rider can still eat and that a pedestrian can still board. Once everyone is out, check rear storage, refuelling and repairs.

## Ground Zero firearm controls

On an isolated city, equip a loaded pistol, shotgun, SMG and launcher in turn. Use a fresh target and allow the gun to cool down before each shot. Keep the launcher clear of players and buildings.

1. Attack once in the air, against a block and at a nearby infected. Check that the magazine and durability each drop by one. The shotgun uses one round for all eight pellets. Check for a single noise pulse and no extra melee hit. Check the block before any rocket impact.
2. Use a chest with the gun in hand. Check that the chest opens and ammunition stays unchanged. Check that attacking with a tool still mines normally.
3. Hold Use with the SMG aimed beyond block reach. Check that repeated shots stop on release or weapon change. Press Swap Hands with spare rounds and check that reloading blocks firing and preserves the offhand.
4. On an existing city, check a previously loaded weapon in a chest. Picking it up should update its instructions without changing its identity, wear or magazine.

## Laser cannons in Ground Zero

In an empty, disposable and enabled scenario, use `scripts/apocalypse-test.sh cmd 'apocalypse admin turret-selftest'`. Allow up to 150 seconds. Match the returned `DCAPO_TEST` UUID to the new `data/plugins/DuckCatApocalypse/turret-selftest.json` report. Require `ok` and both firing sequences. The test uses the real tick loop, a solid wall, two isolated Nemesis targets at exactly 20 blocks, a healthy animal and an out-of-range infected.

With survivors in the disposable city, check `/apoc recettes laser`, missing materials and both workstations. Reject plain iron as an upgrade input. Check upper and lower slabs, obstructions, generator shutdown, team controls, simultaneous beams and a locked Revenant. Confirm no duplicate displays or item returns after chunk reload and restart. Inspect both models with and without the resource pack.
