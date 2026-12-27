<p align="center"><img src="site/public/logo.svg" width="88" alt="DuckCatMine logo"></p>
<h1 align="center">DuckCatMine</h1>
<p align="center"><strong>Two ways to survive on one Minecraft server.</strong><br>Build your village in Val d’Aube or track a missing bus through the streets of Ground Zero.<br>Manage both worlds from your PC or phone. Free, open source and self-hosted.</p>
<p align="center"><a href="https://drslid.github.io/DuckCatMine/">Website</a> · <a href="https://drslid.github.io/DuckCatMine/demo/">Interactive demo</a> · <a href="https://drslid.github.io/DuckCatMine/guides/installation/">Installation guide</a> · <a href="https://github.com/drslid/DuckCatMine/issues">Issues</a></p>

![DuckCatMine dashboard — real interface with fictional demo data](site/public/screens/desktop-home.jpg)

**[Android and iOS cross-play](site/src/content/docs/guides/mobile.md)** is optional. Geyser and Floodgate use Xbox authentication and a separate allowlisted identity. The Java resource pack is not translated.

> **Alpha — v0.2.0-alpha.5.** Built for a private Minecraft Java server and a small trusted group. Back up before migrating an existing world. The installer creates a fresh stack and refuses to overwrite an existing installation. Automated upgrades and fine-grained web roles are not included yet.

**Minecraft Java 26.4 is available for testing from this source tree.** It uses Paper 65 (alpha), Java 25 and WorldEdit 7.4.7 Beta 1. Read the [Ground Zero upgrade and rollback guide](docs/minecraft-26.4.md) before opening an existing world. Paper [advises against unstable builds for production](https://docs.papermc.io/misc/downloads-service/).

The tagged installer below still installs **26.3** (Paper 202). The two-world dashboard, terrain history and radio mission described here are in this source tree. Choose the launcher profile matching your server.

## Quick install

Requirements:

- A fresh Ubuntu LTS or Debian VPS, x86-64, sudo access.
- 4 GB RAM minimum; 8 GB recommended for ten slots. At least 15 GB free disk, more for worlds and backups.
- `curl`, `tar`, `python3`, CA certificates. Docker Compose; the installer offers the official Docker installation if missing.
- A DuckDNS subdomain or your own domain pointing to the VPS.
- TCP ports 80, 443 and 25565 available and allowed in the provider firewall.
- Official Minecraft Java accounts. You must read and accept the Minecraft EULA.

```bash
curl -fsSL https://raw.githubusercontent.com/drslid/DuckCatMine/v0.2.0-alpha.5/install.sh | sudo bash
```

[Inspect the bootstrap first](install.sh). The command is pinned to a release tag. It does not upgrade the operating system or change its firewall.

The installer guides you through:

1. Minecraft EULA acceptance.
2. Your domain, with optional DuckDNS renewal.
3. The exact Minecraft names of your administrators.
4. A Small or Friends resource profile.
5. Docker builds, verified plugin downloads and startup.
6. Private activation links: set each web password in your browser.

Example output:

```text
Panel: https://minecraft.example.com
Minecraft Java: minecraft.example.com
Private activation links (48 hours).
```

The VPS, domain if purchased, and Minecraft accounts remain at your expense. DuckCatMine itself has no subscription.

## Val d’Aube and Ground Zero

The dashboard shows who is playing in each world, the latest backups, tick rate, CPU and memory. The pixel cat is also the 64 × 64 multiplayer server icon. The installer preserves an existing `data/server-icon.png`.

**Val d’Aube** is the classic survival world. Explore the map, manage players and builds, or open **Climat et règles** to change the time, weather and survival rules on the surface.

[Ground Zero request tracker](docs/ground-zero-suivi.md) · rules by theme, delivery status and verification notes.

**[Regional services](docs/ground-zero.md#commerces-et-services-régionaux)** · Use `/apoc gps services` to navigate to a clinic, fuel station, bank or supply shop outside the centre. New worlds use plan 6. Existing worlds retain their original street addresses.

**[Port des Brisants](docs/ground-zero.md#traverser-le-port)** · Walk down from the bridge at X −2052, Z −8 to explore five moored ships. The dry sorting rooms overlook submerged cargo bays. [Export the seven furnished examples](structures/brisants/README.md) for a separate WorldEdit world.

**[Estuary expedition](docs/ground-zero.md#expédition-dans-lestuaire)** · New Ground Zero worlds span 15,360 blocks across. Reach the flooded port, snowy highlands and salt flats via 22 express stops. Use `/apoc metro express` near a subway entrance. Existing worlds retain their original terrain until rebuilt.

**Ground Zero** is an optional horror scenario. Pass `--apocalypse` during a fresh setup and follow the printed city creation and activation commands. Use `/apoc join` to enter. A group can start the countdown together, but each new survivor gets a separate bed and starts outside when a safe street is available. First arrivals favor the outer ring of the historic core. Later searches respect the spawn settings.

**Your first morning.** The six-second introduction names your district and directs you to shelter. You have 30 seconds of personal protection by default. Attacking ends it early. Each new life has a 50% chance of starting empty-handed and a 50% chance of getting a single shovel, pickaxe, axe or kitchen knife. Search houses and shops for supplies and weapons. [Adjust wake-up settings](docs/ground-zero.md#régler-le-réveil) · [Desktop](docs/screens/ground-zero-wake.png) · [Mobile](docs/screens/ground-zero-wake-mobile.png)

**Read the shop signs.** Seventeen [neighbourhood destinations](docs/ground-zero.md#où-fouiller-dans-les-nouveaux-quartiers) have their own supplies. Try `/apoc gps bibliotheque` for skill manuals or `/apoc gps abri` for emergency supplies. Follow the orange stripe downstairs for two extra caches. Look for repair kits in workshops, food in restaurants and cash at the bank. Watch for elevated guard posts at the city exits and leave room for the drive back.

**[Find a clothing shop](docs/ground-zero.md#acheter-des-vêtements-renforcés).** Follow `/apoc gps habits` to a pink shirt. The two barrels and the chest each hold 5–8 free stacks by default when space permits. Right-click the loom by the shop window to order reinforced gear. Check the price and bonuses, then confirm with the green button.

**Compare [20 house interiors](https://drslid.github.io/DuckCatMine/atlas-structures.html#interiors/houses/01/12) and [20 apartment layouts](https://drslid.github.io/DuckCatMine/atlas-structures.html#interiors/flats/01/02).** The same front door can lead to a winter garden, a mapmaker’s desk or a room full of arcade cabinets. No two flats in one tower share a layout. Visit a neighbourhood to update compatible homes in an existing game.

**[Visit the nine house designs](https://drslid.github.io/DuckCatMine/atlas-structures.html#houses/baker).** The baker, clockmaker, sailor, painter and potter each left a distinctive workshop and an attic stash. Check both flats on every landing in the five new towers. Look for an open-air cinema, a dry fountain, a violin maker’s workshop, a lighthouse or a radio dish on the roof. Intact buildings update as you approach, with beds, taps and storage in their original positions.

**[Explore the attics](docs/ground-zero.md#fouiller-les-greniers).** Look for a ladder at the far end of the upstairs landing in the orchard house, the chalet, the glass-fronted villa and the fortified lookout. The lookout stash triggers an alarm on first search. In row houses with a steep gable, dormers or a stepped parapet, follow the lanterns up the stairs to a barrel of tools or supplies.

In an active V8 city, visiting the neighbourhood upgrades eligible original roofs without a rebuild. Protected homes and conflicting player edits stay intact.

**Search [apartment towers](docs/ground-zero.md#fouiller-les-immeubles).** Look for slate dormers, garden pergolas, twin factory chimneys or a glass rooftop lounge. The two flats on each floor now share up to ten extra stacks across their six containers. Existing towers update as you approach, preserving claimed buildings and stored items. The higher you climb, the better your odds of a rare find. Take the stairs down to the residents’ storage cage and a workshop, clinic or tool room. About one tower in five hides an extra stash behind a basement pillar.

**[Check the cellar](docs/ground-zero.md#fouiller-les-caves).** With default settings and enough room, residential cellar chests hold 5–7 stacks. About one house in five has four extra supply barrels with 6–8 stacks each. Existing cities get the extra supplies on the first search or the next restock without a rebuild.

Each searchable chest or barrel restocks after **25 minutes of active play** by default. Items you deposit or move stay in place.

**Open a garage from inside.** Right-click the stone button on the side wall just behind the metal shutter. Clear the doorway before pressing it again. The motor can attract infected. Intact, unclaimed pavilions receive the button when survivors approach.

**[Find water at home](docs/ground-zero.md#trouver-de-leau).** Kitchens can hold empty bottles, sealed water or both. Bathrooms sometimes have an empty bottle. Right-click a tap with an empty main hand to drink directly. An empty glass bottle in either hand takes priority. To carry water, hold the bottle and right-click a tap or sink in a house or apartment, even when the basin is empty. A bottle from a household or sewer tap restores 50 hydration points, just like sealed water. Purify contaminated water at a lit campfire before drinking. It still restores 50 points.

**Check the bedroom chest.** On average, **8 in 10 houses** hold a weapon. Expect a pistol in 30%, a shotgun in 20%, an SMG in 10%, a blade in 10% and a reinforced club in 10%. Firearms come with 30–100 rounds. Cabins and farmhouses use the same odds. Everyone shares one draw per home at first search and on each restock. Each apartment bedroom chest has a 40% chance if it did not roll a rare floor bonus.

**[Fire and reload](docs/ground-zero.md#tirer-et-recharger).** Left-click to fire one shot with the pistol, shotgun, SMG or rocket launcher. The shotgun fires eight pellets per shot. Hold right-click for automatic fire with the SMG. Press **F** to reload and crouch to reduce recoil.

**[Sell your loot](docs/ground-zero.md#revendre-au-receleur).** Follow `/apoc gps revente` to a green counter in a bank or one of the 60 metro stops. Right-click the counter. Left-click an item in your own inventory for one lot or right-click it for the largest complete lot selection. Review the price and click the emerald block to collect your bills. You keep any remainder. Hover over the gold ingot to see metal prices. Each gold ingot pays $18, and five gold nuggets from a bank pay $10.

**Compare [street vending machines](docs/ground-zero.md#distributeurs-de-rue).** Type `/apoc gps marché` and click a price to navigate to a stocked machine. Look for red for supplies, cyan for medicine, purple for training and gold for exclusive NEXUS armour. Each address has its own prices. Street stock refreshes after an hour by default.

**[Carry skill manuals](docs/ground-zero.md#manuels-et-équipement).** Search schools for manuals. Each distinct book in your inventory, hotbar or offhand adds one rank automatically, even above the purchase cap. Two Vitality manuals raise your maximum health by four hearts. You still need to heal to fill them. Check your ranks with `/apoc skills`. Putting a book in a chest removes its bonus.

**Equip field gear.** Find a medic helmet in a hospital for an extra heart or wear parkour leggings from a clothing store to step over debris and survive longer falls.

**Find each other.** Your GPS starts automatically. The center dot marks your position. Arrows outside the dial point to other visible survivors online across all teams (blue), your bed (orange) and your selected destination (yellow). Red dots mark infected you can see and disappear as soon as you lose sight of them. Use `/apoc gps` for names and destinations, `/apoc gps carte` for a north-up map with a dotted guidance line and `/apoc gps zoom` to change scale. Right-click an intact, sheltered bed to set a new respawn point. To return to Val d’Aube, use `/apoc leave` and stay still for ten seconds. Your next visit resumes where you left off.

**[Navigate the streets](docs/ground-zero.md#lire-le-gps).** Right-click a signed lamp post with an empty hand or type `/apoc rue` to copy your address, check metro forecasts and pick a destination. The yellow arrow follows bends and roundabouts in town. Use `/apoc gps direct` for a shortcut and `/apoc gps route` to return to the streets. Vehicles slow into tight turns. Watch for roadblocks, parked cars and player barricades.

**[Build a laser cannon](docs/ground-zero.md#canons-laser).** Look up `/apoc recettes laser`. Craft the white Aurore at a workbench, then upgrade it to the violet Pulsar at a mechanical workshop. Both cover 20 blocks and automatically aim at the nearest visible infected. A full-health Nemesis takes 30 white hits or 20 violet hits. Place the base on a flat surface with one block of air above it. Right-click the base empty-handed to pause or resume fire.

**Listen for line 7.** Type `/apoc radio suivre` to start the [radio mission](site/src/content/docs/guides/ground-zero.md#les-voix-de-la-ligne-7). Collect the driver’s three messages, then go to **Place du terminus** for the final recording. In older cities, the walls still stand and the original entrance sign now reads **ÉVACUÉ**. Infected can follow you inside.

**Ride the [automatic metro](docs/ground-zero.md#le-métro-automatique).** Open the [interactive map](https://drslid.github.io/DuckCatMine/metro/) or type `/apoc metro` to plan a trip across **nine lines, 86 stops and 17 transfers**. The orange M1 runs west to east. Four regional loops (M6–M9) connect all 22 express terminals. Sneak and right-click a beacon to descend, then use the underpass to reach the indicated side. Click the island beacon to return. Four inner loops serve the centre (cyan M2), north (green M3), west (purple M4) and the southern and eastern districts (pink M5). Use `/apoc gps metro M3` to find the nearest M3 entrance or `/apoc metro M4` to check M4 stops and connections.

Glass screens separate the platforms from the tracks. To change direction, follow the **↓ Passage** signs down the small stairs and walk under the tracks. The glass doors open with the train on the platform it serves. Both cars open on the outer side. If the space under an older staircase is too narrow, the display directs you to the island platform instead. You have ten full seconds to walk on or off. Two chimes warn you before the doors close. You can walk around your car while the train moves. To switch cars, use the platform at the next stop. Everyone gets off at each M1 terminus. Trains draw attention, so watch the dark alcoves between stations. Existing tracks support boarding on foot without a map rebuild.

**Change lines underground.** At République, follow the corridor between M1 and M2 at platform level. For the [12 other transfers](docs/ground-zero.md#changer-de-ligne-sans-remonter-dans-la-rue), take the small stairs under the tracks and follow the signs to the connecting station.

**While you wait**, right-click a free bench seat from the aisle with an empty hand. Sneak to stand up. Each new or [renovated station](docs/ground-zero.md#rénover-les-quais) has nine seats across three benches and four vending machines.

**Stock up on the platform.** Use `/apoc gps eau` to find bottled water ($4) or `/apoc gps marché` for rations ($7), bandages ($7), smoke flares ($10) and adrenaline ($12). The **BUTIN RARE** machine sells rare lots for $8 each. Right-click to browse, then left-click to pay. Each machine has its own shared stock and restocks after 25 minutes of active play by default.

**Start a new game.** Select **Nouvelle partie** in the Val d’Aube or Ground Zero header. This replaces the selected world and clears its progression for everyone. Have survivors return with `/apoc leave` and disconnect everyone first. The worker verifies a full backup before restarting Minecraft. [Check what each option erases](docs/ground-zero.md#nouvelle-partie).

**Redraw or rebuild.** In **Ground Zero → Gestion → Carte et rues → Redessiner le terrain**, choose **Carte 2D** to render the surface or the tracks at Y 46. To install M3, M4 and M5 across an older city, choose **Ville neuve**. This backs up the server and replaces the Ground Zero dimension. Buildings, stored loot and vehicles stay in the old city. Players retain their lives, carried items and progress. [Read the recovery steps](docs/ground-zero.md#redessiner-le-terrain) before rebuilding.

**Listen for the handle.** Adult Walkers, Pursuers, Runners and Howlers can open wooden doors after seeing you, even in civilian clothes. This includes Frostbite walkers when available. The click gives you one second to get out of sight. They leave the door open, so the rest of the horde can follow. [Learn how to lose a patrol](docs/ground-zero.md#semer-une-patrouille).

**Below the streets**, five stairways link the hospital, two police stations and two supermarkets in newly generated cities. Look for blue or orange floor markings. Rare supplies and ambushes await below. Broken windows and damaged barricades persist until survivors [repair them](site/src/content/docs/guides/ground-zero.md#passer-sous-la-ville). Existing chunks keep their original terrain, so previously explored areas can interrupt the tunnels.

**Admin map and sonar.** Follow sound zones, supply drops, active sieges and loaded vehicles on the [admin map](docs/ground-zero.md#carte-et-sonar-en-direct). Select a survivor to inspect nearby activity on the panel’s sonar. The [personal GPS](docs/ground-zero.md#lire-le-gps) uses each survivor’s own sightings and private bag markers. The bestiary reads base health, damage and movement speed from the running plugin.

**Civilians flee infected.** A bitten civilian turns ten seconds after falling. Move away from the screams.

**Supply runs.** Fill a jerrycan at a gas station, repair your engine and load the shared trunk from the rear. A damaged engine draws more infected. Hit the handbrake to shake off a Runner or Jumper before unloading at your base. Select a rider to check [fuel, engine condition and noise](docs/ground-zero.md#suivre-un-véhicule).

**[Ground Zero 2060](docs/ground-zero-refonte.md)** · Alpha.149 adds two motorboats at Les Brisants, district power for five turrets, thermal cycles and specialist gear. [Compare 20 housing prototypes](https://drslid.github.io/DuckCatMine/habitats2060.html) before any changes to live houses. The world border stays at 15,360 blocks.

**Choose a vehicle.** Alpha.148 adds six road models, from the two-seat Éclair coupé to the 54-slot Fret truck. The Silex pickup and Bastion patrol vehicle can climb rubble. [Compare seats, cargo capacity and fuel use](docs/ground-zero.md#les-six-nouveaux-véhicules-routiers).

**Listen for traffic.** [Resource pack 1.12.0](resource-pack/README.md#sons-des-véhicules) uses real engine recordings for the quiet petrol sedan, light 150 cc motorcycle, turbo diesel van and off-road diesel 4×4. [Hear all four engines and the metro](site/public/audio/moteurs-ground-zero.mp3) in 54 seconds. The horns and metro sounds are unchanged. Lowering the volume has no effect on what infected can hear.

**Watch the infected.** A Walker’s [groan](docs/ground-zero.md#repérer-un-infecté-à-loreille) fades quickly beyond three blocks and falls silent at 16. When a hunched creature turns and starts shaking, it heard something. A Howler can send nearby Walkers and Runners to the spot where it saw you. Break cover in a different direction or draw the pack away with a timer. Operators can [adjust the pack radius](docs/ground-zero.md#coordination-de-la-meute) during play.

**[Escape the Résonant](docs/ground-zero.md#le-résonant).** Its copper forks pick up a gunshot from 160 blocks away. It charges at 1.5 times the speed of an infected black wolf. It looks for stairs to reach a sound above it and can run around buildings or vault three blocks before resorting to breaking walls. On hard ground within ten blocks even crouching and silent boots give you away. Walking on grass or sand is silent. Stand still away from the last noise. It attacks that spot even if you are already somewhere else. One survivor noise can attract several hunters. A new one can join every ten minutes of active play. Silence ends the pursuit, but living hunters stay in town until killed. Use a decoy to send them down another street. Check `/apoc gps bruit` for the range of your footsteps. On a metro platform, watch for dust falling from the ceiling. The hunter can dig through the street towards your last sound. Move away quietly before it drops onto the platform.

**Némésis** starts 80–120 blocks away and follows a trail of sounds. An alarm can draw it away from your hiding place. If it sees you slip inside, a wooden door may buy you only a few seconds. The next encounter brings one resistance based on the last fight. Check the [boss bar and the admin panel](docs/ground-zero.md#la-traque-de-némésis) to see what changed.

**Explore the [field guide](docs/ground-zero.md#bestiaire-et-comparateur).** Inspect all 17 creatures, see how each reacts to sound and light, and compare two of the ten Ground Zero weapons against the selected creature. The panel uses the current server rules, recipes and Némésis resistance. Try spawning a creature in the [standalone demo](https://drslid.github.io/DuckCatMine/demo/#apocalypse) first. On Paper this action creates a real encounter.

**Tune in to the [emergency radio](docs/ground-zero.md#fréquence-radio-durgence).** Filter live events in **Chat**, then send a **Broadcast Radio** announcement with a chime to Ground Zero survivors. Players can use `/apoc alertes` to subscribe to team sieges or citywide supply drops without an admin account. Use `/apoc alertes stop` to revoke all paired devices. [Desktop](docs/screens/ground-zero-radio-desktop.png) · [Mobile](docs/screens/ground-zero-radio-mobile.png) · [Web Push setup](site/src/content/docs/guides/notifications.md)

**Monitor a survivor.** Open **Joueurs → Profil** to check health, water, infection, camouflage, held items and jetpack fuel. Cure an infection, move a survivor beside a teammate or send a private radio message. A fallen player's profile links to the bag or its carrier on the city map. [Operator guide](docs/ground-zero.md#moniteur-de-survie) · [Desktop](docs/screens/ground-zero-monitor-desktop.png) · [Mobile](docs/screens/ground-zero-monitor-mobile.png)

**[Check your noise](docs/ground-zero.md#savoir-quand-repartir).** The GPS shows how far your recent actions carry on the left and how long infected may keep searching on the right. If you see **SILENCE** and **PISTE** together, stay hidden. Type `/apoc gps bruit` to compare walking and sprinting with your current boots and floor.

**Move quietly.** Walking on grass or sand is silent. Sprinting still carries 16 blocks by default. Look for [silent boots](docs/ground-zero.md#marcher-en-bottes-silencieuses) in clothing shops, guard posts and bedrooms. Equip them to walk upright without alerting infected. They can still hear you sprint or fire a weapon.

**Move unseen.** Crouch without moving for five seconds in the dark or use a Macabre Veil to reduce Walker and Crawler sight to three blocks for one minute. Sprinting, shooting or walking in rain breaks cover. A private heartbeat pulses faster when a hidden Stalker, Némésis or horde closes in within fifteen blocks. [Stealth guide](apocalypse/README.md#camouflage-macabre-et-battements-de-cœur--alpha41)

**Survive [200 waves](docs/ground-zero.md#les-200-vagues).** Preview a wave under **Ground Zero → Règles → Menace**. Each wave raises infected health, damage and kill rewards. Every 20 waves all survivors gain extra health and strength against infected. Spend points in `/apoc skills` and look for five tiers of speed boots.

**Check your [jetpack gauge](docs/ground-zero.md#jauge-du-jetpack).** Equip the jetpack to see the total fuel in your cans and remaining thrust time. A 20 L can now lasts 2 minutes and 30 seconds at 20 ticks per second. The gauge works without the resource pack.

**Explore the new city.** Find a crowbar in a garage or cross from roof to roof. BlueMap groups districts, services and station entrances separately. Open the [interactive building atlas](site/public/atlas-structures.html) offline to rotate all 27 models, isolate a floor and inspect loot. The [building guide](docs/structures.md) explains how to add original Java NBT and Sponge schematics. Custom house packs keep priority.

**Take the [sewer route](docs/ground-zero.md#traverser-la-ville-par-les-égouts).** Use `/apoc gps egout` to find an intact manhole in loaded chunks. The main collectors carry two blocks of contaminated water alongside a three-block dry path. Follow yellow markings back to the street or look for the colour of your metro line. The full network has 24 stairways from the sewers to stations across all five lines. The dashboard’s **Égouts · Y 56** view shows ladders, water and supply lockers. [See the test city's underground map](admin/client/public/ground-zero-sewers.png).

Fast patrols of up to three infected now run along the dry paths. Duck behind a pump to break sight, then check the south-east corner of the room. A full reserve holds 9–13 stacks including a skill manual, rare gear, a firearm and ammunition. Existing sewers get these supplies as you explore.

**Adjust the [visual effects](resource-pack/README.md).** Pack 1.10.0 turns the sky crimson and adds distant haze while keeping nearby objects clear. New streets have sagging cables, overgrown kerbs and broken towers. Watch the edges of the screen for infection symptoms, which shift from green to red. Use `/apoc effets off` for comfort and `/apoc effets on` to restore the effects. Optional LabPBR materials add wet skin and metallic reflections with compatible shaders.

**Take shelter during an eclipse.** An eclipse brings moonless night and fog outdoors. Inside city buildings you can see the room normally, but the street looks pitch black through windows, broken panes and other openings, even with a torch. Red GPS dots disappear when the darkness hides the infected. Each player sees the effect from their own position, even without the pack. Glass stays intact and you can still walk through gaps. Existing cities need no rebuild. Visibility in the metro stays normal. Keep a light handy for unlit tunnels.

**Add optional client shaders.** Download the profile matching your server, [Java 26.4](site/public/shaders/duckcatmine-26.4.mrpack?raw=1) or [Java 26.3](site/public/shaders/duckcatmine-26.3.mrpack?raw=1). Open the `.mrpack` in Modrinth App or [import it in Prism Launcher](https://prismlauncher.org/wiki/getting-started/download-modpacks/). Both profiles use Fabric Loader, Iris and Sodium and enable [Complementary Reimagined](https://modrinth.com/shader/complementary-reimagined/version/fokAwHpM) by Complementary Development with LabPBR. Accept the server resource pack when you join. Switch back to your usual profile to play without shaders.

**Call for extraction.** Use `/apoc extraction` to find the hospital helipad or a police forecourt. Teammates opt in with `/apoc extraction pret`. One survivor calls `/apoc extraction lancer`. Stay within seven blocks of the beacon for two minutes and treat any infection before departure.

At zero, you return directly to your last bed in Ground Zero with your life and loot intact. If the bed is unusable, the game looks for another safe room. If no bed is available or the teleport fails, you stay at the beacon and earn no reward. Each successful flight awards 150 points. The first two unlock the turbine and jetpack recipes. Use `/apoc leave` to return to Val d’Aube. [Extraction guide](apocalypse/README.md#extraction--alpha77)

**Claim a building.** Install a generator indoors to claim the building for your team. Refuel it with a vehicle jerrycan to light the rooms, run connected equipment and keep new ambushes out. Walkers hear the motor. Reinforce the windows, add a powered workshop and unlock a team vault that stays accessible during blackouts. See the [building guide](site/src/content/docs/guides/ground-zero.md#revendiquer-un-bâtiment).

**Make an escape.** A sonic decoy draws Walkers, Runners and Nemesis away for 12 seconds. A luminous smoke screen breaks sight lines and briefly stuns exposed Smilers. A glowing thread warns your team and slows the first infected to cross it. See [crafting and controls](site/src/content/docs/guides/ground-zero.md#faire-diversion).

**Bring a companion.** Only you hear your dog’s warning growl when a Stalker or a hidden Smiler gets close. Right-click your dog with a bone to track the nearest unsearched container. A horse can step over rubble without drawing the whole horde, though a Howler or a nearby explosion may make it rear. Sneak and right-click your companion with an empty hand to open nine private slots. See the [companion guide](site/src/content/docs/guides/ground-zero.md#partir-avec-un-compagnon).

**NEXUS-13** gives you 3 minutes to finish an antidote on Normal, 2 minutes 15 seconds on Nightmare and 6 minutes on Relaxed. Check your remaining time with `/apoc infection`. At 25% you need twice as much water. At 50% a cough can give away your hiding place. At 80% you move 15% faster, but your vision narrows and you hear footsteps nobody else can hear. Finish an antidote before 100% or a Revenant will carry your backpack. Use `/apoc bag` to find it. You or a teammate must defeat the carrier before anyone can recover your gear. The [live dashboard](docs/ground-zero.md#infection-et-revenant) tracks both stages and bags.

**Atmospheric events** give you 20 seconds to react. Use `/apoc meteo` to check the warning. Aim your torch at light-sensitive infected during an eclipse. During contaminated rain, get under a roof or take any seat in a vehicle, even a parked one. Purify outdoor water over a lit campfire. When 32 Walkers march down an avenue, put the torch away and sneak. Operators can [announce or stop an event](docs/ground-zero.md#événements-atmosphériques) and follow its progress in the dashboard.

**Cold waves** give you 30 seconds to reach shelter. Use `/apoc froid` for the forecast. At full exposure, chattering teeth alert nearby infected. Leather, a roof or a lit campfire can save a stealth run. The [operator guide](docs/ground-zero.md#vagues-de-froid) covers manual events, the NEXUS cold room and which features need a native 26.4 server.

Artists can [open all nine Ground Zero creatures in Blockbench](resource-pack/README.md#ouvrir-le-bestiaire-dans-blockbench). Each project includes the textures and six independently movable parts from the game.

![Ground Zero map, live survivor alerts and city controls with demo data](docs/screens/ground-zero-desktop.png)

### Choose what to roll back

| Backup category | What goes back to the selected date | When it runs |
| --- | --- | --- |
| Val d’Aube | Terrain in the Overworld, Nether and End | On demand |
| Ground Zero | Terrain in the scenario dimension | On demand |
| Serveur | Minecraft worlds, player data, inventories, plugin data and game configuration | Daily and on demand |

Terrain archives cover `region`, `entities` and `poi`. **Chests rewind but player inventories and positions stay current.** Moving items between a chest and a backpack can duplicate or lose items across a rollback. Use a server backup for a consistent return to an earlier game state. Keep panel accounts, secrets and deployment files separately.

Everyone must disconnect before a restore. Check the world and timestamp, enter your web password and type `RESTAURER`. The worker makes a safety copy first. It rejects incompatible terrain, including a different city generation, conflicting Ground Zero profiles or changes in unresolved siege damage. Each category keeps five archives and protects its newest copy. See the [backup and recovery guide](site/src/content/docs/guides/sauvegardes-et-maintenance.md).

![Choosing a Val d’Aube recovery point](site/public/screens/desktop-backups.jpg)

## What DuckCatMine is

Turn “let’s start a server” into a place your friends come back to. Find each other on the map, help someone gear up, choose a skin, drop a new build into the world and keep chatting between sessions. DuckCatMine brings Minecraft Paper, a visual web panel and backups together in one Docker Compose stack.

Included features:

- **World controls** include a live map with contextual player, creature and construction actions in Val d’Aube and 2D and 3D views of Ground Zero.
- **Visual player management:** inventory slots, equipment, Ender chest, items, skins, health, game mode, OP and whitelist.
- **Live chat:** shared SSE connection, unread indicator, messages identified as `[Web:Name]`, optional Web Push.
- **Builds:** visual presets, personal `.schem` uploads, terrain check and confirmation before placement.
- **Small defense towers:** three original 3 × 3 × 6 presets, 32-block range against monsters in loaded chunks.
- **Friendly arrival:** `/guide`, `/spawn`, `/home`, warps and volunteers who can help.
- **Maintenance:** daily backups, download and restore, staged settings, backup before a scheduled restart.
- **Extensions:** searchable Modrinth catalogue, compatible version selection and `.jar` imports; stage, review dependencies, cancel or activate during a backed-up restart.
- **Server health:** a compact colour and text indicator, Minecraft CPU share of VPS capacity and container RAM, with a diagnostic one click away.
- **Game priority:** one map-render thread, terrain updates paused while players are online; positions stay live.
- **Private by default:** authenticated panel and map, noindex headers, no public RCON port.

The public demo combines fictional players and simulated actions with a screenshot from a real played world. It never connects to the private game server. A fresh installation generates its own world.

![Explore a real played Minecraft world in the World demo](site/public/screens/desktop-world.jpg)

## Join your server

1. Open **Minecraft Java** on PC. Select 26.3 for the tagged installer or 26.4 for a server built from this tree.
2. Choose **Multiplayer → Add Server**.
3. Enter your domain as the server address.
4. Join and open `/guide`.

## VPS sizing: from a few friends to 100 concurrent players

Start with your regular crew and grow when the community does. These are **DuckCatMine planning estimates, not measured player capacities or hosting guarantees**. The larger tiers have not been load-tested at their target player counts. They assume one Paper survival world, a modest plugin set, pre-generated terrain and controlled entity/farm activity.

RAM below is for the **whole VPS**. The Java heap and Minecraft container limit are separate budgets; the panel, operating system, file cache and backups also need headroom.

| Concurrent player target | CPU allocation | VPS RAM | Java heap / Minecraft container limit | SSD/NVMe capacity to start with | Host budget / month¹ |
| --- | --- | --- | --- | --- | --- |
| Up to **6** — Small installer preset | 2 fast vCPU | 4 GB | 2 GB / 3 GB | 40 GB | €4–8 |
| Up to **10** — Friends installer preset | 4 fast vCPU | 8 GB | 4 GB / 6 GB | 80 GB | €4–15 |
| Up to **25** — manual tuning | 4 fast, dedicated vCPU | 16 GB | 6 GB / 8 GB | 120 GB | €35–55 |
| Up to **50** — manual tuning | 6 fast, dedicated vCPU | 16 GB | 8 GB / 11 GB | 160 GB | €35–75 |
| Up to **75** — manual tuning | 8 fast, dedicated vCPU | 24 GB | 10 GB / 14 GB | 240 GB | €67–100 |
| Up to **100** — manual tuning | 8–12 fast, dedicated vCPU | 32 GB | 12 GB / 16 GB | 320 GB | €67–120 |

¹ Indicative host-only planning ranges based on the shortlist below, checked **20 October 2026**, for European locations and approximately French consumer VAT. External backups, a purchased domain and setup fees are extra. The lower end can require a promotion or long prepayment; these ranges are not a statistical market average.

**Prioritize a fast core and predictable CPU time.** Paper's main tick loop runs on one thread, so extra vCPU alone cannot guarantee a smooth game. Keep the container limit above the Java heap and leave RAM outside that container for the rest of the stack. See [Paper's CPU and memory guidance](https://docs.papermc.io/paper/basic-troubleshooting/).

Disk sizes are starting budgets, including some local backup space. World size, BlueMap tiles and backup retention can push usage much higher. Keep an additional backup off the VPS, choose a region close to your players and check the provider's network transfer allowance.

### Low-cost offers from well-known hosts

A price-first shortlist among **Contabo, OVHcloud, Hetzner and netcup**, with direct official links and no affiliate tracking. All configurations below are x86-64. Shared-CPU offers are starting candidates for a small group; they do not satisfy the dedicated-CPU recommendations for the larger tiers just by matching their RAM.

| Offer | CPU / RAM / storage | Monthly price reference | Tax basis and conditions |
| --- | --- | --- | --- |
| [Contabo Cloud VPS 4](https://contabo.com/en-us/vps/) | 4 shared vCPU / 8 GB / 100 GB SSD | **€4.40 promotional**, €5.50 regular price displayed | VAT included as advertised; promotion shown for the first 24 months. Confirm local VAT, contract, setup and location charges at checkout. |
| [OVHcloud VPS-1](https://www.ovhcloud.com/fr/vps/) | 2 vCore / 4 GB / 40 GB NVMe | From **€4.57** | French VAT included; the advertised configurator link selects 12-month prepayment. |
| [Hetzner CX23](https://www.hetzner.com/cloud/cost-optimized/) | 2 shared vCPU / 4 GB / 40 GB NVMe | About **€7.19** | Calculated with French 20% VAT and one Primary IPv4; hourly billing with a monthly cap. Check stock. |
| [OVHcloud VPS-2](https://www.ovhcloud.com/fr/vps/) | 4 vCore / 8 GB / 75 GB NVMe | From **€8.65** | French VAT included; 12-month prepayment in the advertised link. Disk is slightly below the 80-GB planning budget. |
| [Hetzner CX33](https://www.hetzner.com/cloud/cost-optimized/) | 4 shared vCPU / 8 GB / 80 GB NVMe | About **€10.79** | Calculated with French 20% VAT and one Primary IPv4; hourly billing with a monthly cap. Check stock. |
| [netcup RS 2000 G12.5 — 24M EU](https://www.netcup.com/en/server/root-server/rs-2000-g12.5-iv-24m-eu) | 8 dedicated cores / 16 GB / 256 GB NVMe | About **€34.89** | French-VAT estimate from €34.60 incl. German 19% VAT; **24-month contract and billing period**, automatic EU location, IPv4 included. |
| [netcup RS 4000 G12.5 — 24M EU](https://www.netcup.com/en/server/root-server/rs-4000-g12.5-iv-24m-eu) | 12 dedicated cores / 32 GB / 512 GB NVMe | About **€66.72** | French-VAT estimate from €66.16 incl. German 19% VAT; **24-month contract and billing period**, automatic EU location, IPv4 included. |
| [Hetzner EX44-1-LTD](https://www.hetzner.com/dedicated-rootserver/ex44/) | Dedicated i5-13500 machine / 64 GB / 2 × 512 GB NVMe | About **€70.80** | French 20% VAT and Primary IPv4 included in this estimate; limited-stock price, €0 advertised setup. Verify the exact LTD offer is available. |

Price sources and calculation: [OVHcloud's advertised 12-month configuration](https://www.ovhcloud.com/fr/vps/configurator/?brick=VPS%2BModel%2B1&planCode=vps-2027-model1&pricing=upfront12&processor=+&storage=40__SSD__NVMe&vcore=2__vCore), [Contabo's VAT-inclusive price list](https://contabo.com/en-us/pricing/), [Hetzner's current price schedule](https://docs.hetzner.com/general/infrastructure-and-availability/price-adjustment/) and [IPv4 fees](https://docs.hetzner.com/general/infrastructure-and-availability/ipv4-pricing/). Hetzner totals use `(net monthly price + IPv4) × 1.20`; netcup estimates use `advertised German total ÷ 1.19 × 1.20`. The linked netcup product pages give the exact commitment and billing period. Checkout determines the final local price, renewal and availability.

For the lowest entry cost, compare **Contabo's promotion and OVHcloud VPS-1**. For ten slots, compare **Contabo, OVHcloud VPS-2 and Hetzner CX33**. For the larger CPU-dedicated targets, start with the **netcup RS** offers and compare [Hetzner's Server Auction](https://www.hetzner.com/sb/); auction prices and hardware change, so no fixed auction quote is promised here. None of these providers has been load-tested by DuckCatMine at the larger player targets.

### What the current alpha supports

The installer offers **Small (6 slots)** and **Friends (10 slots)**. Larger tiers require manual configuration through the Compose variables `MC_HEAP`, `MC_LIMIT`, `MAX_PLAYERS`, `VIEW_DISTANCE` and `SIMULATION_DISTANCE`, followed by a backed-up restart. The web settings currently accept **at most 50 slots**: the 75- and 100-player rows are infrastructure targets, with a manual slot override required and no complete panel workflow validated at that scale. A slot cap is not a capacity test.

### Before inviting 50–100 players

- **Prepare the adventure:** set a world border and pre-generate the playable areas of the Overworld, Nether and End before opening. Watch disk growth while doing this.
- **Tune how much world stays active:** try a view/simulation distance of **6/4 chunks** for 25–50 players and **4–6/4 chunks** for 75–100, then measure. Lower distances affect scenery and how far entities and farms keep ticking; review the [Paper setting definitions](https://docs.papermc.io/paper/reference/server-properties/).
- **Give the game priority:** keep DuckCatMine's single BlueMap render thread and pause terrain rendering while players are online. A busy server needs an empty-server maintenance window to catch up on terrain changes; player positions still update live. [BlueMap documents these controls](https://bluemap.bluecolored.de/wiki/getting-started/Configuration.html).
- **Validate during real play:** grow in stages, check tick times and garbage collection, and capture a [spark profile](https://docs.papermc.io/paper/profiling/) during a busy session. Aim for **20 TPS**, with tick times comfortably below the **50 ms** budget. [Paper explains the tick budget](https://docs.papermc.io/paper/reference/commands/).

For a 100-player community, trial a VPS with dedicated CPU allocation or a dedicated machine before committing long term. Heavy farms, entities, plugins or simultaneous exploration can exhaust the main thread even on the largest tier. If that remains the bottleneck, a multi-server architecture needs a separate design and compatibility review; this alpha manages one Paper server.

[Small-server budget and provider guide](https://drslid.github.io/DuckCatMine/guides/choisir-un-vps/).

## Screenshots

<p><img src="site/public/screens/desktop-skins.jpg" width="740" alt="Visual skin preview in a player profile"><img src="site/public/screens/mobile-home.jpg" width="215" alt="Compact DuckCatMine mobile navigation"></p>

Real interface, fictional players, and a real world screenshot in Val d’Aube. [Explore the world demo](https://drslid.github.io/DuckCatMine/demo/#world).

## Architecture

```mermaid
flowchart LR
  Browser[Desktop / installed mobile PWA] -->|HTTPS| Caddy
  Caddy --> Panel[Svelte UI + Node.js API]
  Caddy -->|authenticated proxy| Map[BlueMap]
  Panel -->|private RCON| Paper[Minecraft Paper]
  Panel --> Queue[File job queue]
  Queue --> Worker[Maintenance worker]
  Worker -->|Docker socket| Docker[Compose services]
  Paper --- Map
  Backups[Daily backup service] --> Paper
  Backups --> Archives[Local backup archives]
  Worker -->|Terrain and recovery points| Archives
```

Only HTTP/HTTPS and the game port are published. The API has no Docker socket. The worker has no HTTP listener and holds the privileged maintenance access. No database, Redis or Kubernetes is required.

Runtime versions are pinned in [compose.yaml](compose.yaml), plugin URLs and SHA-512 hashes in [plugins.lock.json](plugins.lock.json). For a 26.4 test installation, run the setup script from this checkout in a fresh directory.

## Documentation

- [Discover the interface](https://drslid.github.io/DuckCatMine/guides/decouvrir/)
- [Install with DuckDNS or your own domain](https://drslid.github.io/DuckCatMine/guides/installation/)
- [Manage players, builds and a live game](https://drslid.github.io/DuckCatMine/guides/utiliser-le-panneau/)
- [Ground Zero and the line 7 radio mission](site/src/content/docs/guides/ground-zero.md)
- [Performance and memory](https://drslid.github.io/DuckCatMine/guides/performances/)
- [Android and iOS notifications](https://drslid.github.io/DuckCatMine/guides/notifications/)
- [Backups, restore and maintenance](https://drslid.github.io/DuckCatMine/guides/sauvegardes-et-maintenance/)
- [Access model and optional extensions](https://drslid.github.io/DuckCatMine/guides/securite-et-extensions/)
- [Cloud-init example](examples/cloud-init.yaml)

## Development

Use Node.js **24** for the site and UI, Python 3.12+ for worker tests. Maven builds use Java 25 in Docker.

```bash
# Panel/API checks
cd admin && npm ci && node --test *.test.js && node smoke-test.js
python3 -m pip install PyYAML==6.0.2
python3 -m unittest worker_test plugin_manager_test backup_manager_test

# UI and standalone, server-free demo
cd client && npm ci && npm run check && node --experimental-strip-types --test *.test.js && npm run build && npm run build:demo

# Documentation and public website
cd ../../site && npm ci && npm run build && npm run dev
```

```text
admin/        API, maintenance worker, Svelte panel and checks
apocalypse/   Ground Zero city, survival systems, story and profile storage
towers/       Original construction/defense Paper plugin
welcome/      Arrival guide and console-only player bridge
scripts/      Fresh-install assistant and DuckDNS updater
site/         Static Astro/Starlight website and wiki
tests/        Destructive integration check, isolated localhost stack only
examples/     Cloud-init template
```

For an isolated integration installation, clone into a **new Linux directory** and run:

```bash
python3 scripts/setup.py --local --apocalypse --admins YourJavaName --profile small --accept-eula --non-interactive --no-invites
tests/ground-zero.sh
docker compose exec -T panel node - < tests/integration.cjs
docker compose exec -T -e TEST_TERRAIN=1 panel node - < tests/integration.cjs
docker compose down
```

Read the EULA before passing the flag. This starts disposable worlds on loopback ports 18080, 18443 and 25585. These tests edit blocks, exercise the plugins and perform full and per-world restores. The terrain test places different blocks at the same coordinates in both worlds and checks that each rollback leaves the other world intact. Never run these tests against a live installation.

## Security and scope

- Every web account is a full administrator. Web access and Minecraft OP are separate; removing OP does not revoke the web account.
- Web passwords are independently hashed with scrypt; activation tokens expire. Session cookies, origin checks and CSRF protect writes.
- The worker's Docker socket grants host-level maintenance power. Deploy on a machine you control.
- Keep world backups **off the VPS** and preserve the private web state/configuration separately.
- Never commit `.env`, `secrets`, account state, worlds, downloaded JARs or asset caches.
- Public Pages content is indexable; private panels send noindex directives and require authentication.
- Web Push delivery depends on browser/OS settings. iOS requires an installed Home Screen web app and iOS 16.4+.
- Bedrock, multi-server hosting, Microsoft SSO, automatic upgrades and marketplace deployment are outside this alpha.

See [SECURITY.md](SECURITY.md), [third-party notices](THIRD_PARTY_NOTICES.md) and [verification notes](docs/verification.md).

## License

DuckCatMine original code and original demo assets: **GPL-3.0-or-later**. See [LICENSE](LICENSE).

Third-party software, Minecraft assets, skins and user builds retain their respective licenses. No Minecraft binaries, proprietary texture bundle, private world or third-party plugin JAR is distributed in this repository. This is an independent project, not affiliated with Mojang or Microsoft.
