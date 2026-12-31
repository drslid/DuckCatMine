# AGENTS.md — DuckCatMine

Lire [CONTRIBUTING.md](CONTRIBUTING.md) et inspecter `git status --short`. Préserver les changements de l’utilisateur. Les chemins et commandes partent de la racine du dépôt. Les tests Paper exigent une copie jetable.

**Avant toute validation, exécuter Maven, JUnit, `SelfTest` et `HorrorSelfTest`** selon la procédure ci-dessous. La CI seule ne lance pas les deux tests Paper. En cas de blocage, indiquer le contrôle manquant et la cause. Ne jamais annoncer une validation complète sur des résultats partiels.

## Repères du dépôt

`compose.yaml` relie Paper, le panneau Node, le worker Python, les sauvegardes et Caddy. `scripts/setup.py` installe les dépendances épinglées dans `plugins.lock.json`. Cette branche cible Java 25 et Paper 26.4 build 65 alpha. Aligner les trois POM, les `plugin.yml` et Compose avant tout changement de version. Pour une ville 26.3 existante, suivre [la procédure de migration](docs/minecraft-26.4.md).

Chaque plugin a son propre `pom.xml`, ses sources sous `src/main/java/org/duckcatmine/` et ses ressources sous `src/main/resources/`. Maintenir les commandes, permissions, alias et versions de `plugin.yml` en accord avec le code et le POM.

| Module | Entrée et responsabilités | Contrat à préserver |
| --- | --- | --- |
| `apocalypse/` | `apocalypse.DuckCatApocalypse`, scénario optionnel Ground Zero | `/apocalypse` ou `/apoc`, permissions `duckcat.apocalypse.play`, `duckcat.apocalypse.admin` et `duckcat.apocalypse.bypass`. `Dockerfile.plugins` ne copie le JAR vers le serveur que si `DUCKCAT_APOCALYPSE=1`. |
| `towers/` | `towers.DuckCatTowers`, WorldEdit obligatoire, fichiers `schematics/` et `towers.yml` du plugin | Passerelle `dctower`, permission `duckcat.towers.manage`, réponses `DCTOWER:`. Garder les contrôles d’emplacement et la distinction entre vérification et application. |
| `welcome/` | `welcome.DuckCatWelcome`, accueil, maisons, points de voyage et `data.yml` | `PanelBridge` réserve `dcpanel` à la console et à RCON. Conserver le protocole `DCPLAYER:`, les révisions d’inventaire et le refus des mutations dans un monde marqué scénario. |

Ne pas versionner de secrets, de comptes, d’états d’exécution, de mondes, de sauvegardes, de JAR téléchargés ni de textures du client officiel. Ne jamais tester une mutation sur une installation réelle.

## Ground Zero — `org.duckcatmine.apocalypse.*`

Les chemins Java de cette section partent de `apocalypse/src/main/java/org/duckcatmine/apocalypse/`. Les tests suivent la même arborescence sous `apocalypse/src/test/java/`.

### Registre des règles et conception des quartiers

Avant une modification de Ground Zero, lire les règles concernées dans le [registre des demandes](docs/ground-zero-suivi.md). Le tenir à jour dans la même modification, y compris pour les demandes en cours et les changements de consigne. Conserver les numéros, les décisions qui remplacent une ancienne règle, les totaux et les contrôles restant à faire. Ne cocher une livraison qu’après vérification.

Vérifier la [compatibilité des règles](docs/ground-zero-suivi.md#compatibilité-des-règles) avant chaque évolution, y compris les reprises d’anciennes demandes. Comparer les règles qui s’appliquent simultanément et tester leur interaction. En cas de conflit que les consignes explicites ne résolvent pas, noter les numéros et les conséquences dans « Arbitrages », puis demander à l’utilisateur de trancher. Ne suspendre que le point concerné. Inscrire sa décision dans toutes les règles liées sans confondre décision et mise en service.

Appliquer les [règles de construction modulaire](docs/ground-zero-suivi.md#construction-modulaire) aux bâtiments neufs et aux rénovations. Justifier le site avant toute génération, puis contrôler façades, aménagement complet et circulation. Pour chaque bâtiment demandé, fournir un script Python `mcschematic` ou des commandes WorldEdit et les tables JSON sous `data/<namespace>/loot_table/`. Rattacher chaque contenant à son usage, exclure diamant et objets hors sujet, vérifier l’intégration avec le réassort du plugin. Fournir les JSON Jigsaw pour les assemblages procéduraux demandés. Préserver les versions épinglées et les contrôles du générateur ci-dessous.

### Cycle de vie et responsabilité des packages

- `DuckCatApocalypse.java` assemble le plugin. Garder les règles de Ground Zero isolées du Val d’Aube. Dans `onEnable`, respecter l’ordre configuration → clés et validation des objets → base et horloge → services → écouteurs et `commands/ApocalypseCommand`. Conserver le mode de sécurité en cas de panne. Dans `onDisable`, libérer tâches, entités temporaires et tickets de chunks, puis terminer les écritures avant de fermer la base.
- `tick()` passe tous les cinq ticks serveur. Respecter les cadences propres aux services. Utiliser `core/SystemClock` (`clock_ms`) pour les échéances suspendues avec le scénario.
- Garder joueurs, inventaires et mutations du monde vivant sur le thread principal. Après une tâche asynchrone, revenir sur ce thread, retrouver le joueur par UUID puis revérifier sa session, son monde et sa vie.
- `config/ApocalypseConfig` analyse `config.yml`. `SurvivalUpgrade` gère les migrations de contenu. `SettingsService` borne les réglages, vérifie la configuration complète et remplace le fichier atomiquement. `reloadSettings()` doit garder les dernières règles valides en cas d’erreur. Préserver les échéances déjà engagées.

| Packages | Où intervenir |
| --- | --- |
| `session`, `journal`, `persistence` | Frontière des mondes, profils, reprise après incident, transactions |
| `scenario`, `scenario.city`, `spawn`, `intro` | Monde, ville, départs, réveil dans un logement |
| `items`, `crafting`, `loot`, `economy` | Identité des objets, recettes, blocs posés, fouille et services de la ville |
| `mobs`, `perception`, `threat`, `siege`, `combat`, `fauna` | Apparitions, comportement des entités, bruit, pression et interactions |
| `survival`, `survivors`, `infection`, `death` | Règles de survie, radio, froid, PNJ, infections, décès et sacs |
| `teams`, `progress`, `vehicles`, `radar` | Coopération, progression, déplacements et affichage |
| `commands`, `panel` | Commandes, autotests Paper, journal d’événements et état du panneau |

### Clés persistantes, SQLite et profils

- `Keys.java` centralise les clés partagées du `PersistentDataContainer` (PDC). `Keys.SCENARIO` est le marqueur `STRING` du monde `duckcatmine:scenario`, lu aussi par `org.duckcatmine.welcome.PanelBridge`. Les clés créées via `new NamespacedKey(plugin, …)` dépendent du nom du plugin. Préserver les supports, noms et types ou fournir une migration. Sur le joueur, `profile` et `run` sont des chaînes, `applied_seq` un `LONG` et `world_epoch` un `INTEGER`.
- `persistence/Database.java` sérialise les transactions sur une connexion dédiée à `data/plugins/DuckCatApocalypse/apocalypse.db`, avec WAL, `synchronous=FULL` et clés étrangères. `call` attend la fin de la transaction, `submit` est asynchrone. Ne jamais imbriquer un `call` dans l’exécuteur SQL ni y manipuler des objets Bukkit.
- `persistence/Store.java` regroupe les requêtes paramétrées pour joueurs, vies, profils, opérations, infections, sacs, équipes et audit. Grouper les écritures liées dans une transaction. Laisser `Database` la valider ou l’annuler.
- `persistence/Schema.java` crée les tables et contrôle `meta.schema_version`. Refuser les versions futures. Utiliser `additive` et `addColumn` pour les extensions rétrocompatibles et idempotentes avec valeurs par défaut. Toute rupture demande une migration versionnée et un plan de retour. Tester base neuve, ancienne base et réouverture dans `StoreTest`.
- `session/SessionService`, `ProfileCodec`, `ProfileSnapshot` et `BoundaryListener` isolent les profils `CLASSIC` et `APOCALYPSE`. Enregistrer l’opération en `PENDING` dans `ops`, appliquer en jeu, persister `applied_seq` avec `player.saveData()`, puis confirmer. Ne jamais supprimer le plugin tant qu’il détient des profils classiques.
- `journal/RecoveryPlanner` confirme une opération appliquée, annule une entrée, sortie ou prise de sac non appliquée et rejoue un décès non appliqué. Couvrir les interruptions avec `RecoveryPlannerTest` et `ProfileSnapshotTest`.
- Sur `save-all`, `BackupListener` appelle `Database.snapshotTo`. `VACUUM INTO` et un renommage atomique publient `backup/apocalypse-snapshot.db` dans le dossier du plugin. Exclure la base active et les fichiers WAL/SHM des archives à chaud. Contrôler la fraîcheur de l’instantané et ne le promouvoir que si la base manque.

### Objets et scénario

- Déclarer les objets dans `items/ItemRegistry.java`. `create` écrit l’identifiant stable dans `keys.item` en `STRING`. Utiliser `is` ou `idOf` pour l’identité, jamais le nom affiché ou le matériau seul. `resolve` accepte `apocalypse:<id>` et `minecraft:<id>`. `loot` prépare les variantes.
- `validate` contrôle les tables, kits et recettes avec le registre Paper. Vérifier aussi `VanillaUseGuard`, `crafting/PlacedBlocks`, les libellés, les icônes et les données déjà sérialisées.
- `scenario/ScenarioService.java` charge le monde nommé dans SQLite et compare son PDC `world_id` à la valeur de la base. Respecter `world_epoch` lors d’une reconstruction. Contrôler `isEnabled()`, `isScenarioWorld(...)` et `sessions().isSurvivor(...)` selon l’action. Préserver les protections des bases et les transitions de profil. Suspendre en cas de monde absent ou incompatible. Ne jamais le recréer implicitement. Le générateur Ground Zero sous 26.4 exige le délégué `FLAT`.
- Dans `scenario/`, `GroundZeroGenerator.generateSurface` délègue à `CityLayout.of(seed).generate` dans `scenario/city/`. Tester avec `CityLayoutTest` et `RuralDetailsTest`. Préserver le déterminisme par graine et coordonnées, y compris négatives, ainsi que le découpage en cellules de 48 blocs.
- `Terrain`, `Streets` et `Structures` produisent le relief, les voies et les bâtiments. Utiliser `Frame` pour les rotations, `Canvas` et `ChunkCanvas` pour borner les écritures. `CityPopulator` travaille via `LimitedRegion`. Ne pas charger de chunks voisins depuis la génération.
- Les structures modulaires suivent [le guide de création](docs/structures.md). Après modification du générateur, exécuter `python3 scripts/generate_structures.py` puis `python3 -m unittest discover -s tests -p 'test_generate_structures.py'` avec Python 3.13 et nbtlib 2.0.4. Régénérer l’atlas avec `python3 scripts/preview_structures.py --out site/public/atlas-structures.html`. Versionner les scripts, l’atlas et les fichiers NBT ensemble. `StructureLibrary.load` décode et valide les quatre rotations avant publication. Aucune lecture disque dans le générateur. Vérifier le nombre de modèles acceptés puis les coffres des chunks dans `SelfTest`.
- `CityLayout.placeAt` retrouve les conteneurs via `ProbeCanvas` en rejouant les plans V6 et les références historiques. Pour un commerce, conserver le repli V5 sur les deux tracés de rues. Préserver les anciens plans, l’ordre des tirages et les marqueurs de fouille. `RuralDetails` ajoute uniquement du décor aux nouveaux chunks.
- `Venues` affecte les activités après le retrait des parcelles coupées par la voirie. L’absence de `meta.venue_plan` conserve les onze activités V6. La création et la reconstruction enregistrent la révision 1 avec l’identité du monde. Transmettre cette révision au générateur, au populateur et au cache de `CityLayout` avant tout chunk. Conserver les emplacements de `Storefronts.stock` et réserver les anciens rayons V4/V5. Vérifier les 17 activités de V12 avec `VenueAudit` sur Paper, les stocks dans `PlaceLootTest` et les accès GPS via `CityLayout.destinations()`. Garder les réserves de `CellarStock` et les portiques de `Roadblock` hors des modèles personnalisés. Ne pas ajouter de réserves lors d’une rénovation.
- Pour l’existant, passer par les vérifications de `CityRenovator`, `BuildingUpgrade` ou `NexusUpgrade`. Respecter les exclusions, les bases et les blocs posés. Tester les limites de chunks, les accès, les rotations et la préservation du butin.
- Pour les logements V16, conserver les réserves, lits et accès historiques. Vérifier `InteriorAudit.verifyRoutes` et `RegionalAccess` après la pose des meubles. Exclure les WC, douches, poubelles, canapés et tables basses des itinéraires d’aller et de retour, même sans collision. Réserver deux blocs de mur opaques derrière le WC, une approche de face devant chaque appareil et un axe dégagé entre écran et assise. Le côté utile du modèle est +Z. Conserver dans `HomeFurniture.pose` la compensation du demi-tour du rendu client et tester les quatre orientations avec les deux rendus de salon. Préserver les migrations V14 et V15 de `ResidentialUpgrade` et `ValleyRenovation` pour les logements chargés non protégés. Contrôler les deux points d’eau, la cuisine, la migration et l’affichage temporaire dans `SelfTest`. Après tout changement de plan, [régénérer les 23 maquettes et les parcours](structures/foyers/README.md), les exports de la Vallée et l’atlas.

- Pour les intérieurs V14, conserver l’ordre des vingt plans de chaque famille dans `Interiors`, `PavilionRooms`, `RowRooms` et `FlatRooms`. Garder les seize appartements distincts dans une tour de huit étages, les ateliers, les accès et les tirages de la V13. Tester `InteriorsTest`, `InteriorAudit` et les migrations de `ResidentialUpgrade` sur Paper isolé. Après modification, [régénérer les deux exports](docs/structures.md#reconstruire-la-bibliothèque-intégrée) dont `scripts/atlas/interiors.json.gz`, puis l’atlas et ses tests.

- Pour les habitations V13, conserver les familles de `Pavilions` par nom de fichier et les tirages V8, V9 et V10–12. Garder les lits, échelles, réserves, branchements d’eau et profils de `EclipseRoom` compatibles dans chaque famille. Contrôler `ResidentialUpgrade` sur Paper jetable, y compris les jonctions de chunks, les conflits, les dépôts et les protections. Les modèles locaux gardent la priorité. Après modification du rendu Java des immeubles, régénérer `scripts/atlas/apartments.json.gz` et les 27 maquettes selon [le guide](docs/structures.md#reconstruire-la-bibliothèque-intégrée). Exécuter également `test_preview_structures.py`.
- Pour les immeubles V10, garder le tirage de `ApartmentStyles` indépendant des étages, des ruines et de la cave. Préserver les six réserves par niveau, les fenêtres de siège et les voies des passerelles. `ApartmentUpgrade` compare l’habillage avec la V9 après `UrbanDetails` et `RoofRoutes`, dans les seuls secteurs chargés. Tester les conflits, les dépôts, les exclusions, la reprise et les quatre orientations de chaque style sur Paper. Réserver `apartment-extra` aux contenants identifiés des niveaux habités. Vérifier les anciennes tables et l’absence de supplément sur les toits ou dans les maisons.

- Pour les maisons V9, garder les quatre références de `history/v8/houses/` immuables et hors du tirage. `AtticUpgrade` compare les deux plans avec le décor urbain et réserve `Keys.ATTIC` aux contenants générés. Conserver les emplacements historiques, la montée et la descente par échelle ou escalier, les retraits des lucarnes dans `EclipseRoom` et le réassort indépendant des caves. Vérifier `AccessAudit.verifyAttic`, `VenueAudit` et le contrôle de migration dans `SelfTest`.
- `ServiceNetwork` dessine les sous-sols dans `CityLayout.generate`. Conserver les clés historiques de surface et distinguer les étages dans `IndoorSpawns`. Vérifier les trajets aller-retour et les coffres avec `AccessAudit.verifyNetwork`, puis contrôler les chunks produits sur Paper. Un plan en mémoire peut être correct alors que le générateur ne le dessine pas.
- Pour tout dégât de façade, vérifier la parcelle, les protections et la limite commune de `SiegeManager`. Préserver les fenêtres en `GLASS_PANE` que `CityRenovator` reconnaît pour les sièges. `SiegeLedger` indexe `siege_damage` par chunk. Conserver les dégâts à la rénovation comme au redémarrage, jusqu’à réparation. Maintenir le contrôle de correspondance dans `admin/terrain.py` pour les retours du terrain seul. Tester `CityLayoutTest`, `IndoorSitesTest`, `StoreTest` et les réparations sur Paper.

### Fouilles et distributeurs

- Pour les boutiques de vêtements, conserver les trois réserves en fouille libre. `ClothingSites` repère le métier à tisser du plan, le GPS guide à l’entrée même sans courant. Vérifier la vie, le monde, le bloc d’origine, les droits, la distance, le courant et le palier des bottes à la confirmation. Garder les aperçus sans identité d’objet et les pièces livrées avec leur identité d’origine. Vérifier `ClothingSitesTest`, `ClothingRackTest`, `GpsChartTest`, `PlaceLootTest`, `SurvivalUpgradeTest` et le contrôle Paper de l’atelier.

- Dans `FixtureService`, garder les anciens distributeurs rouges, leurs stocks et leur échéance. Le GPS consulte les offres accessibles sans réassort ni chargement de chunk. Revalider prix, article, livraison, solde, proximité et accès avant paiement. Vérifier `StreetMarketTest`, `StreetPlacementTest`, `GpsChartTest` et les quatre couleurs dans `SelfTest`. Les machines de rue et du métro ont des tarifs et horloges distincts.

- Garder les comptoirs du Receleur de `ResaleSites` sur les maçonneries d’origine des banques et des stations. Les décors de `ResaleDisplays` restent temporaires. Le GPS ne charge aucun chunk. Avant la confirmation, revérifier la vie, le monde, le guichet, le courant, les droits et la pile entière. Conserver un prix de reprise inférieur au prix d’achat par unité, lots du métro compris. `Trade.resell` applique en une fois le retrait et la totalité du paiement. Contrôler `ResalePricesTest`, `ResaleSitesTest`, `GpsChartTest` et la revente dans `SelfTest` sur copie jetable.

- Conserver l’identité de chaque manuel (`Keys.manualId`, UUID en chaîne) dans les inventaires et les sacs. Compter une fois chaque UUID valide présent dans les 36 cases de stockage, barre rapide comprise, en main secondaire ou dans l’une des deux poches de chaque sac à dos porté du survivant. Pour la poche ouverte, compter son contenu courant à la place de sa copie enregistrée. Exclure le curseur, les chariots, les coffres, les sacs déposés et les exemplaires déjà consommés selon `read_manuals`. Chaque exemplaire ajoute un rang passif, cumulable par compétence au-delà du plafond d’achat. Appliquer et retirer ces bonus sans clic, consommation, soin ni écriture de rang permanent. Conserver les anciens rangs lus pour la vie en cours. Seuls les achats coûtent des points. Vérifier `/apoc skills`, les doublons, les transferts, la mort, la récupération du sac et le cumul avec `FieldGear` après restauration du profil.

- Dans `SearchService`, calculer les 25 minutes par conteneur sur l’horloge active. Tester le coffre ouvert par deux survivants et le premier accès après échéance. Conserver les dépôts et les anciennes signatures de stock. Ne pas charger de chunk pour le réassort.
- Depuis la V8, `ApartmentCellar` ajoute du mobilier aux caves des immeubles. Marquer les conteneurs via `Keys.APARTMENT_CELLAR` dans `CityPopulator` et les nouveaux tonneaux lors de la visite par `HomeRepairs`. Garder le coffre historique, les marches, les protections et l’accès aux égouts. Ne jamais identifier un nouveau tonneau de cave d’après sa seule position. Vérifier les trois variantes avec `AccessAudit`, la migration unique sur Paper et les deux tracés de rues.
- Pour chaque lot d’immeuble, `CityLayout.apartmentLevel` exclut les toits et les tunnels. Tirer au plus une fois le bonus `ApartmentLoot`, même si le réassort rejoue un lot identique. Respecter les spécialités, les limites de piles et les exclusivités des distributeurs or. Conserver les compléments des anciens coffres sans bonus.
- Dans `MetroDispenser`, revérifier la génération du lot, le prix, le solde et la place avant la vente. Tester deux acheteurs sur le même lot et une offre périmée. Conserver les stocks indépendants des quatre machines de chaque station et le délai des lots rares lors d’une rénovation. Après redémarrage, comparer les objets du distributeur à leur copie désérialisée dans `stock_sig` (`item:`). L’ordre des composants NBT peut changer. Réserver la reprise des anciennes empreintes de lots par case, identifiant et quantité au distributeur rare fermé aux dépôts. Aligner les prix de `MetroMarket`, les enseignes de `MetroFurniture`, les repères de `MapRenderer`, la légende de `GroundZeroMetro.svelte` et la démo. Vérifier le GPS eau et marché sur les quais sans charger de chunk ni déclencher de réassort. Contrôler les spécialités avec `PlaceLootTest` et les anciennes configurations avec `SurvivalUpgradeTest`.

### Carte et rues, métro et infiltration

- Depuis le plan V7, `SewerGrid` réserve les axes, les dérivations et les sorties. Générer après le métro avec `SewerWorks`, `Manholes` et `SewerTransfers`. Conserver les clés historiques des galeries et les clés `sewer_` des embuscades distinctes. Les passages sous les parcelles laissent Y 59 intact. À chaque changement, contrôler `SewerGridTest`, `IndoorSitesTest`, `AccessAudit.verifyCollectors` et les vraies marches dans `SewerTransfers.verify`. Vérifier les deux plans de rues.
- Pour les patrouilles, vérifier `SewerRoutesTest`, `SewerPatrolsTest` et le déplacement réel sur Paper isolé. Conserver les distances de `SpawnDirector`, les réservations, la perte de vue et les marqueurs d’embuscade. Réserver `SewerLoot` aux tonneaux reconnus par `SewerCaches.stock`. Conserver les marqueurs du chunk et du tonneau, les dépôts, les échéances et les protections. Vérifier `SewerLootTest` et le contrôle des réserves dans `SelfTest`.
- Dans les collecteurs, garder les côtés −2 et −1 en eau sur fond moussu et les côtés 0 à 2 au sec. Laisser les traversées de `Run.wet` et les galeries de service libres. `SewerChannels` traite les anciens tronçons à la visite. Conserver le marqueur de chunk `Keys.SEWER_CHANNEL`, les protections, les blocs modifiés et la vérification des chunks voisins sans chargement forcé. Vérifier les deux rangées dans les tampons Paper et la contamination après mise à niveau.
- `StreetAtlas` repère les lampadaires et les entrées communes du métro. `StreetGuide` affiche uniquement sur les supports intacts des chunks chargés, sans luminosité forcée ni écriture de terrain. Garder les prévisions de surface sur `MetroTimetable.waitTicks` et la confirmation de l’ouverture au quai. Tester les deux orientations des boucles M2 à M5 et les quatre directions de République avec `StreetAtlasTest` et sur Paper isolé.
- `RoadGuide` travaille hors du thread principal sur la voirie immuable des deux plans. Ne lui transmettre aucun objet Bukkit. Garder les calculs bornés, la cible et la vie courantes, le cap direct de secours et la visibilité limitée du tracé dans `GpsChart`. Tester les virages, les trottoirs et les deux sens des quatre giratoires avec `RoadGuideTest` et `VehiclePhysicsTest`.

- Garder la carte en main, la coupe `SewerMap` à Y 56 et la démo du panneau cohérentes. Le GPS et `SewerAmbience` utilisent seulement les blocs chargés. Les gouttes et la rame entendue sous la galerie restent privées. Pour renouveler `admin/client/public/ground-zero-sewers.png`, rendre les tampons Paper de la graine 4242 avec les rues modernes sur X/Z −640 à 639 et appliquer la palette et les repères de `SewerMap`.

- Utiliser `CityLayout.of(world)` en jeu et transmettre la révision au générateur et au populateur avant le premier chunk. La surcharge `of(seed)` conserve le quadrillage historique. L’absence de `meta.street_plan` garde ce tracé même dans les secteurs inexplorés. Seules la création et la reconstruction inscrivent la version 1 avec l’identité du monde. Suspendre le chargement sur une révision inconnue. Vérifier `StreetPlanPersistenceTest` et le redémarrage des deux générations.
- Garder `StreetPlan` commun au terrain, au stationnement et au GPS. Réserver les axes continus de M1 et des migrations. Vérifier la connexion de toutes les chaussées et les parcelles intactes avec `StreetPlanTest`, puis contrôler les giratoires, les sentiers et les jonctions entre chunks dans `SelfTest` sur Paper isolé.
- `MetroNetwork` définit les arrêts, circuits et correspondances de M1 à M5. Utiliser `color` et `concrete` pour les couleurs des lignes. Aligner le GPS, les panneaux des quais et des rames, les cartes et la démo. Vérifier les 60 arrêts et les 59 entrées avec `MetroNetworkTest`, puis `/apoc gps metro M3` et `/apoc metro M4` en jeu.
- Depuis l’alpha.146, les créations et reconstructions enregistrent `estuary_plan=6`. La révision 5 conserve le tirage des anciennes façades. Pour le plan 6, utiliser les mêmes affectations de `ValleyServices` pour la génération, les sondes de stock, les enseignes, le GPS et les guichets. Ne jamais placer un appareil en dehors de son chunk. Vérifier `ValleyServicesTest`, les orientations et les supports physiques dans `BuildingAudit`. Préserver le plan 4 avec les rames régionales et sans le port. Réserver `Seaport` et `LivingRooms` aux révisions 5 et 6. Vérifier `SeaportTest` et [le parcours complet de BuildingAudit](structures/brisants/README.md) sur une copie Paper jetable.
- Depuis l’alpha.143, le plan 4 active le métro régional. Conserver les 60 arrêts du centre. Le plan complet M1 à M9 comporte 86 arrêts, 81 entrées et 17 correspondances. Vérifier `RegionalMetroTest`, les 22 ascenseurs et les quatre couloirs avec `RegionalMetroAudit` sur Paper jetable. Conserver les coordonnées de `Valley.STOPS` et le clic debout pour l’express. Après un changement de tracé, comparer la sortie de `MetroStatusTest` avec `apocalypse/src/test/resources/metro-plan.json` puis actualiser ce fichier partagé avec la démo et le plan interactif du site.
- Garder le couloir historique de République au niveau des quais. Vérifier les douze passages de `MetroTransfers` sous les voies et les 24 raccordements de `SewerTransfers`. Sur une ville existante, tester l’extension complète avec **Redessiner le terrain → Ville neuve** sur une copie jetable après sauvegarde. Les rénovations de la M1 et de la M2 conservent les voies existantes.
- Générer `UrbanDetails`, `StreetDetails` et `Metro` sur les nouveaux tronçons uniquement. Préserver les voies de migration, les accès et les réserves. Tester `AccessAudit.verifyMetro` sur le réseau joint puis comparer les blocs aux vrais tampons Paper dans `CityLayout.verifyUnderground`. Vérifier les frontières de chunks et les 4 orientations.
- Conserver les clés `metro_` indépendantes de `sub_`. Dans `IndoorSpawns`, contrôler l’étage, la géométrie réelle, les marqueurs d’exploration et les protections avant de préparer une embuscade. Garder les rails et commandes libres.
- `MetroService` anime les deux voitures de chaque rame sur les rails chargés. Garder la sélection locale des circuits avec `MetroTimetable.nearby`. Aligner le gabarit de `MetroCabin` sur `MetroCar` et les portes sur `MetroTimetable`. Garder les joueurs à pied dans `MetroWalk`, sans siège ni chargement forcé. Rétablir les blocs du plancher côté client et retirer les décors à l’arrêt du service. Tester les deux sens, le seuil à la fermeture, les virages et les terminus avec `MetroTimetableTest`, `MetroCabinTest`, `MetroScreensTest`, `MetroBarrierTest` et sur Paper isolé.
- Pour le seuil de deux blocs, contrôler les trois colonnes de passage par voiture dans `AccessAudit` et `MetroCabin.boardingSide`. Réserver le guidage aux déplacements à travers une porte ouverte. Vérifier les petits pas groupés par Paper, les diagonales et la sortie. Garder `MetroHull` fermé aux infectés.
- `NoiseService` distingue les pas des signaux explicites. Une poursuite sans contact utilise le dernier point perçu. Vérifier la perte de vue, le départ après inspection, la réacquisition, les alarmes et les leurres avec les deux autotests Paper.
- Le Résonant écoute uniquement les coordonnées de `NoiseService`. Pour les pas étouffés, respecter la distance stricte de moins de dix blocs dans les trois dimensions sans réveiller les autres espèces ni déclencher une apparition. Vérifier la montée sur les marches de `HorrorSelfTest`. Laisser les objectifs natifs désactivés et réserver les frappes à la zone du dernier bruit. Garder `ResonantHunter.reach` commun à la détection et au GPS, le délai commun de 10 minutes sur l’horloge active dans `resonant_next:<epoch>` et une réservation `ApproachChunks` par approche distante. Chaque Résonant possède sa propre mémoire et conserve son identifiant, sa position et ses PV dans `resonants`. Seule une mort confirmée réduit la population de la partie. Le silence libère la réservation. Distinguer les actifs et les vivants dans le bestiaire et vérifier les retours après pause, déchargement et redémarrage. Vérifier les cibles forcées, le silence et les protections du siège dans `SelfTest`, puis la course et le saut dans `HorrorSelfTest`.
- `MetroBreach` réserve l’exception de creusement à une colonne sèche au-dessus d’un bruit de métro encore actif. Vérifier la colonne entière, la géométrie des voies, les blocs posés et les protections avant et après `EntityChangeBlockEvent`. La chute reste physique. Tester `MetroBreachTest` et le scénario de République sur Paper jetable. Préserver les tirages de vitesse, les plafonds et les exclusions locales des bottes silencieuses dans `PlaceLootTest`.

- Réserver `DoorHandle` aux Errants, Poursuivants, Sprinteurs et Hurleurs adultes de forme humaine, Marcheur givré compris. Vérifier le corps et la tenue ensemble. Le Rampant et le Bondisseur réutilisent des tenues humaines. Ne jamais le donner aux animaux adoptés. Exiger une piste confirmée pendant tout le geste. `SiegeManager` revérifie les deux moitiés, les protections et l’interaction avant d’ouvrir. Tester le franchissement et l’oubli sans prolonger la mémoire.
- Séparer la carte calculée par `MapRenderer` et le plan de `StatusWriter`. Pour `terrain-rebuild`, revalider la provenance `world_origin`, l’identité PDC, la génération, les joueurs, les sacs et la sauvegarde complète avant le déplacement hors ligne. Garder la dimension et sa base ensemble. Une réponse RCON perdue exige de vérifier l’état avant toute reprise. Tester uniquement sur une copie jetable.

### Nouvelle partie depuis le panneau

- Distinguer `zero-reset` (ville et progression, réouverture), `terrain-rebuild` (ville seule, en pause), `lives-reset` (vies seules) et `val-reset` (dimensions et profils classiques). Ne jamais supprimer la racine partagée `world/`. Contrôler la génération ou les trois identités Paper, les opérations en attente, les profils CLASSIC et les joueurs à chaque transition. Ne pas mélanger une ancienne base SQLite avec une nouvelle génération.
- Exécuter `python3 -m unittest worker_test val_reset_test plugin_manager_test backup_manager_test` dans `admin/`. Vérifier les deux remises à zéro dans une copie jetable avec `TEST_WORLDS=both` selon [tests/README.md](tests/README.md). Laisser Paper créer les dossiers du Val avant de réinstaller les éventuelles configurations locales.

### Réveil et GPS

- Les coordonnées historiques `refuge.*` servent encore à la bordure et à l’identification des anciennes villes. Conserver la provenance des mondes. Aucun périmètre central ne protège les joueurs. Pour les anciennes constructions, respecter les contrôles de `LegacyPlaza`.
- `BedSpawns.find` prépare une chambre. Avant la téléportation, vérifier la session, la vie, l’époque et le lit réel. `commit` mémorise le pied du lit dans `meta` sous `bed:<UUID>`. Libérer les tickets après chaque recherche. Garder les anciennes clés du Val d’Aube indépendantes.
- `SessionService` et `DeathService` utilisent `wake_pending` pour reprendre un réveil interrompu ou une ancienne extraction vers le Val. Seule une nouvelle vie reçoit le tirage de `DropService`, sauvegardé avec `starter_kit_run_v2` et `applied_seq`. Tester le retour ordinaire, l’extraction, le décès et les départs simultanés sur une copie isolée.
- `Gps` réserve les directions aux autres survivants visibles et au lit. Conserver ce filtrage avec et sans pack et sur les anciennes cartes tenues. Distinguer ces repères des données réservées au panneau.

### Infection et sacs

- Depuis l’alpha.133, conserver uniquement les objets identifiés `backpack` avec leurs compartiments dans les nouveaux dépôts de mort de Ground Zero. Appliquer le même filtre en ligne, hors ligne et en reprise. `bags.public_packs` vaut 1 pour un dépôt public, 0 pour les anciens inventaires privés. Ne jamais rendre publics les anciens stocks. Revérifier la vie, la portée, le verrou, les dix minutes de jeu actif et le retrait unique à chaque prise. L’accès public sur place n’étend pas la diffusion des coordonnées. Les préréglages de difficulté ne doivent pas raccourcir ce délai.

- Calculer les stades dans `InfectionRules` à partir du début et de l’échéance enregistrés pour la vie courante. Garder la toux dans `NoiseService`, les hallucinations côté client et l’adrénaline transitoire. Nettoyer ces effets lors d’une guérison, d’une mort, d’une suspension et d’un changement de profil. Le panneau lit le pourcentage du serveur.
- Dans `Store`, un `bags.carrier` non nul verrouille le sac, même avec une apparence vide. Seule la défaite du Revenant actif libère ce sac une fois. Le déchargement du chunk, la suppression d’une entité ou un redémarrage ne valent jamais une victoire. Conserver le délai initial et le journal des retraits. Le porteur reste sans inventaire réel.
- Une déconnexion peut laisser une copie temporaire dans `infections.departure`. Vérifier la vie et toute transition en attente avant de matérialiser le sac. Rejouer le décès uniquement sur le profil survivant correspondant. Couvrir ces cas par `StoreTest`, `InfectionRulesTest`, `CarrierAppearanceTest` et les contrôles Paper de la toux, de la tenue et du sac.

### Événements atmosphériques

- Distinguer les boissons de bar (`beer`, `vodka`, `whisky`) de l’alcool médical (`alcohol`) et de l’eau. La consommation native rend la fiole et applique 1 200 ticks de nausée. Seule la bière rend la moitié du gain de l’eau scellée, jusqu’à 100 %, même avec les distributeurs actifs. Actualiser les anciennes étiquettes dans l’inventaire du survivant sans modifier les lots de fouille. Ne pas décompter une seconde bouteille côté plugin. Dans `Intoxication`, associer la consommation validée à l’application native de Nausée pendant le même tick. Le marqueur `drunkRun` suit la vie et la durée de l’effet natif. Diviser par deux les pertes de PV et d’absorption après armure, sans cumul. Vérifier les spécialités, les réglages locaux et la migration du contenu avec `PlaceLootTest`, `SurvivalUpgradeTest` et le contrôle Paper des boissons.

- Distinguer l’origine de l’eau de son état sanitaire. Les robinets des logements et des égouts rendent les mêmes 50 points que l’eau scellée, jusqu’à 100 %, même après contamination ou purification. Préserver `Keys.tapWater` en `BYTE` à la sérialisation et au feu de camp, indépendamment de `Keys.purifiedWater` et de `Keys.contaminatedWater`. En ville générée avec économie active, réserver le plafond de secours de 35 % au lait et aux fioles de source ou d’origine inconnue, même purifiées, sans jamais abaisser la jauge. Le GPS eau lit les machines chargées sans déclencher le réassort. Tester les deux robinets, les anciennes fioles, la purification, le prix, les stocks indépendants et la panne dans `SelfTest`. Vérifier les chances par conteneur après tous les tirages dans `SurvivalUpgradeTest`.

- `ResidentialTaps` rapproche la vasque réelle du plan du logement. Conserver les protections et l’eau du chaudron. Dans `ContaminatedRain`, bloquer le second clic de l’autre main côté serveur. Un délai appliqué à l’objet peut laisser Paper vider le chaudron. Vérifier les deux mains, le sac plein et la pluie avec et sans toit.

- `threat/WaveProgress` conserve ensemble `threat_level` et `waves`. Garder la vague 0 de préparation, le plafond de 200 et le décompte de Némésis après ce plafond. Vérifier les blessures des infectés, la reprise des anciens mondes, le monde classique et les PV au-delà de 20 après restauration. Aligner le panneau, la démo et les tests de `admin/client/src/threat.ts` avec les multiplicateurs de `StatusWriter` et les paliers de `items/SpeedBoots`.

- `threat/ThreatDirector` pilote `Atmosphere` sur l’horloge du scénario. Préserver le préavis, l’exclusion avec `ColdService` et la vérification de génération. Libérer les effets personnels, les barres et les tickets à la fermeture du scénario.
- Pour l’éclipse, réserver `ThreatDirector.eclipse()` à l’état global. Utiliser `eclipseFor(player)` pour les effets personnels et `eclipseAt(feet)` pour un emplacement chargé. L’abri dépend du toit et de l’étage, y compris dans le métro. Garder `exposed(player)` indépendant de l’abri pour les infections, le bruit et la migration. Tester deux survivants de part et d’autre du seuil puis leur retour dans la rue.
- `EclipseRoom` suit les façades et les ailes des maisons en miroir. Conserver les porches et balcons dehors. `Metro.outdoorEntrance` prime sur le toit de la verrière et `Metro.eclipseShelter` couvre les voies et les escaliers souterrains. Vérifier les deux hauteurs de pied sur chaque marche. Garder la pluie indépendante et contrôler le déplacement réellement effectué au tick suivant, sans charger de tronçon.
- `EclipseFacade` déduit le contour extérieur de `EclipseRoom`. Garder les affichages de `EclipseWindows` privés, sans collision ni persistance, et les retirer à la sortie du bâtiment ou à la fin de l’éclipse. Exécuter `HandLight.tick` avant `Sightings.tick` pour que le GPS vérifie les mêmes surfaces. Contrôler une vitre intacte, une brèche et une cloison intérieure avec deux survivants de part et d’autre de la façade.
- `HandLight` et `FixtureService` envoient la nuit, les effets de visibilité et les lampadaires au client. Au retour, conserver les effets réels et les coupures de quartier. `ContaminatedRain` vérifie le toit avec `IndoorSpawns` et marque le récipient au prélèvement via `Keys.contaminatedWater`. Garder cette marque jusqu’à purification.
- `Migration` suit une `Streets.Axis`. Respecter les places réservées par `SpawnDirector`, les distances et les baux de `ApproachChunks`. Les membres de la colonne ignorent le ciblage ordinaire et les sièges jusqu’à leur sortie des rangs. Tester les trois événements avec JUnit et les contrôles de `SelfTest` sur Paper isolé. Vérifier aussi les refus de commandes concurrentes et le retour à l’état calme dans `status.json`.

### Camouflage et radar

- Utiliser la même portée dans `NoiseService.stepReach` pour la jauge et les pas émis. Sur l’herbe et le sable, diviser la portée des pas par deux une seule fois avant le calcul du Résonant. Vérifier le sol sous les pieds et la végétation à leur hauteur. Garder la laine silencieuse. Seules les `silent_boots` authentifiées aux pieds neutralisent `WALK` par l’équipement. Préserver le sprint, les bruits explicites, la vue et les pistes déjà enregistrées. Vérifier `FootstepsTest`, le contrôle Paper des bottes et la migration du butin.

- `perception/CamouflageService` associe l’effet à la vie et à l’époque de la ville. Garder la posture indépendante du bruit des pas et vérifier le mouvement réel lors de la pluie, même sur laine. Un tir réussi rompt le voile avant la diffusion du bruit, y compris si son rayon est nul.
- Appliquer le contrôle de vue dans `MobService` et à l’acquisition native. Conserver la mémoire du dernier contact, l’audition et les règles du Revenant. Les habits cosmétiques de `Wardrobe` restent distincts du voile, attribué par `LootService` après validation de la participation.
- `Keys.horde` identifie en `STRING` le groupe d’origine après la fin des réservations de chunks. Pour la migration, interroger `ThreatDirector.marching`. Le battement du `HudRadarService` reste privé et n’alimente jamais `NoiseService`. Couvrir les deux modes d’affichage, la visibilité, les hordes distinctes et la limite stricte de 15 blocs.

### Extraction

- Séparer l’arrivée en ville (`DepartureService` et `DropService`), les caisses de `SupplyDropService` et le retour au lit par `spawn/ExtractionService`. Conserver les emplacements de `scenario/city/ExtractionSites` compatibles avec les parvis déjà générés. Interdire le chargement de chunks pour le guidage.
- Figer les participants consentants au lancement et vérifier la même vie, le monde, le cercle et l’infection à l’arrivée. Utiliser l’horloge active. Libérer les affichages et terminer la pression de `ThreatDirector` sur tous les chemins de sortie. Garder les quotas de `SpawnDirector` et le signal de `AlarmService`. Tester la mémoire dans `SelfTest` et la navigation native après un tick physique dans `HorrorSelfTest`.
- Après deux minutes, ramener chaque survivant éligible à son dernier lit dans Ground Zero. Si le lit est inutilisable, chercher une autre chambre sûre avec `BedSpawns`. Sans lit valide ou en cas de refus de téléportation, laisser le joueur sur place sans prime.
- Journaliser `LEAVE` avec `Store.EXTRACTION` et une copie du profil vivant. Après la téléportation, sauvegarder `applied_seq` avec le profil `APOCALYPSE` et la même vie. Passer cette vie à `Store.confirmExtraction` pour conserver `CLASSIC`, supprimer uniquement la copie temporaire `APOCALYPSE` de cette opération et créditer la vie, la carrière et `players.extractions` dans une seule transaction.
- À la reprise, réserver la confirmation sans identifiant de vie aux anciennes extractions qui ont appliqué `CLASSIC`. Elles gardent le profil de survie pour la prochaine entrée. Couvrir les deux modes, l’annulation, le changement de vie et la double confirmation dans `StoreTest`. Vérifier le verrou de fabrication sur le résultat de la recette avant tout prélèvement.
- Dans le flux de carte, `extractions` contient uniquement le signal actif ou une liste vide. Tester le retrait en fin de vol et en cas de relevé périmé.

### Bâtiments revendiqués

- Dans `scenario/city/`, `GeneratorGrid` garde l’index des propriétaires dans le PDC du monde (`building_generator_x_y_z`). Le marqueur de chunk `PlacedBlocks.Placed` du tonneau conserve le propriétaire et l’entier de `GeneratorState` (temps restant en millisecondes, interrupteur, niveau). Toujours réconcilier l’index au chargement du chunk. Préserver les coffres illisibles fermés.
- Distinguer propriété et électricité. `TeamService` vérifie les membres actuels. `BuildingGenerators` pilote les effets uniquement pour les secteurs chargés et le scénario actif. Le coffre du niveau III utilise l’inventaire natif du tonneau. Revérifier les droits au transfert et interdire les entonnoirs. Conserver la protection des bases hors ligne et la distinction entre balise et bâtiment dans `IndoorSpawns`.
- Une amélioration doit respecter les exclusions, les accès, les dégâts et les blocs posés. Les fenêtres renforcées portent la valeur -1 pour éviter un objet gratuit à la casse. Garder les lampes temporaires côté client. Contrôler le plein, les droits, les trois niveaux, la coupure, les visites, la reprise après redémarrage et le démontage sur une copie isolée.

### Canons laser

- Garder les marqueurs historiques de `PlacedBlocks`. `TurretService` contrôle les supports plats, la pause, les droits du propriétaire, le courant, la ligne de vue et la portée de 20 blocs entre le pied du socle et celui de l’ennemi. Nettoyer chaque `LaserModel` au retrait et au déchargement. Les joueurs, les compagnons et les Revenants verrouillés restent protégés.
- `LaserCannon` marque uniquement son impulsion dans la source de dégâts Paper. Garder les annulations et les récompenses natives. Vérifier `LaserCannonTest`, la migration v27 et `/apoc admin turret-selftest` sur copie jetable. Contrôler dans `turret-selftest.json` le nouvel identifiant, `ok` et les deux séquences complètes de 30 tirs blancs tous les 40 ticks et 20 tirs violets tous les 20 ticks.

### Objets de diversion

- Pour les objets tactiques de `combat/ThrowableService`, vérifier le profil, la vie en cours et les droits de base au lancer et à l’impact. Isoler les identifiants des objets sans dégâts. Une valeur inconnue ne doit déclencher aucun effet.
- Le leurre utilise `NoiseService.decoy` et une échéance fixe de `HuntMemory`. Faire passer les tests de vision des infectés par `MobService.canSee`. Éviter les chargements de chunks et les écritures de blocs. Couvrir les étages, les effets temporaires et leur nettoyage avec JUnit et les trois contrôles Paper de diversion.

### Compagnons

- Garder le grognement de `DogService` privé. Le flair de `SearchService` lit uniquement les secteurs chargés, sans tirage de butin. Revérifier la fouille et les droits sur la cache pendant le trajet. Respecter les bases, les cartes au trésor et les Revenants.
- `Saddlebags` conserve neuf cases dans la clé PDC `saddlebags` de l’animal. Garder la propriété native, la selle et l’armure indépendantes du contenu. Valider le format avant désérialisation avec `StoredInventory`. Vérifier le propriétaire à chaque transfert, fermer les vues et sauver le dernier déplacement avant déchargement ou décès.
- Le pas du cheval monté reste temporaire. Séparer le bruit des sabots des alertes de horde et des traces de moteur. Vérifier la peur au cri réellement poussé et à l’explosion. Sur Paper, contrôler la récupération après cabrage, les sacoches et le trajet du chien après plusieurs ticks physiques dans `HorrorSelfTest`.

### Véhicules

- Les moteurs enregistrés exigent les deux marqueurs `vehicleSounds` et `recordedEngines`. Garder les cadences séparées pour les anciens packs et les joueurs sans pack. Vérifier `VehicleAudioTest`, `HorrorPackTest` et la correspondance des fichiers OGG avec le pack publié.
- Conserver la compatibilité des clés `vehicle_state` et `vehicle_hold` sur la carrosserie. Avant tout remplacement, fermer les vues et transférer les octets du coffre avec `VehicleHold.takeSnapshot` et `restore`. Ne jamais écraser une cargaison illisible. Tester le changement de carrosserie et la récupération après redémarrage.
- Distinguer une interaction avec le véhicule garé de la commande de la pompe au volant. Revérifier la session, le monde, le prix et la place avant tout débit. Conserver les pompes reconnues par `CityLayout.pumps` sur les anciens plans. Vérifier la migration avec `SurvivalUpgradeTest`.
- `VehiclePhysics` calcule le bruit avant la collision. `NoiseService.vehicle` publie la position sonore. Les supports temporaires de `VehicleClingers` doivent libérer leurs passagers à l’arrêt et au déchargement du monde. Vérifier les quatre modèles, les soutes, les infectés et l’économie dans `SelfTest`. Seules les jauges publiques d’un occupant accompagnent sa position sur la carte.

## Panneau et contrats entre services

- `panel/StatusWriter.java` prend un instantané sur le thread principal toutes les cinq secondes, puis écrit `status.json` hors de ce thread par remplacement atomique. `scenario/MapRenderer.java` produit `map.png`. `admin/server.js` lit ces fichiers via `/mc-data` en lecture seule et expose `GET /api/apocalypse` et `GET /api/apocalypse/map.png`. Conserver les contrôles de fraîcheur (30 s), `running`, `capabilities` et le comportement en l’absence du plugin.
- Pour la capacité `emergency-radio`, émettre dans `EventLog` une seule entrée identifiée par transition effective. Figer les destinataires des sièges au premier impact avec `SiegeAlerts`. Garder les UUID et noms de routage dans le fichier côté serveur. Exclure ces champs des réponses HTTP, des trames SSE et des notifications. Ne jamais analyser les libellés pour déclencher un envoi.
- Réserver `broadcast` et `radio-pair` à la console. Vérifier session et CSRF pour les annonces, origine et limitation des tentatives pour les associations publiques. Conserver les codes à usage unique de `RadioLinks` hors des journaux. Vérifier le marqueur `radio-grants/<UUID>` avant chaque envoi joueur. Refuser aux joueurs le chat et les sièges hors équipe. Tester les anciens abonnements, la révocation et les doublons avec `radio.test.js`, `sw.test.js`, `smoke-test.js` et `emergency-radio.test.js`.
- `Player.svelte` et `SurvivalMonitor.svelte` lisent `GET /api/apocalypse?monitor=<pseudo>`. Garder les objets en main limités aux identifiants et libellés du catalogue, le carburant cohérent avec `JetpackService` et les sacs liés à leur propriétaire, leur identifiant, leur monde et leur époque. Les interventions `cure`, `rally` et `radio` exigent la capacité `biometrics`. Revérifier `SessionService.canAssist` sur Paper et l’équipe au déplacement. Exclure le texte de la radio et sa forme encodée des audits, même en cas de refus. Tester `biometrics.test.js`, `apocalypse.test.js` et `smoke-test.js`.
- Le relevé léger `live-map.json` est produit chaque seconde sur Paper. Garder la route `GET /api/apocalypse/live` authentifiée, borner chaque calque et purger les positions à quatre secondes, en pause, à l’arrêt et au changement de monde ou d’époque. Conserver la carte 2D, le sonar et le pont BlueMap cohérents. Vérifier `admin/map-picker.test.js`, `admin/client/ground-zero-live.test.js` et les tests HTTP de `admin/smoke-test.js`. Ne pas charger de chunk pour la carte.
- Les attributs du bestiaire suivent `status.archetypes` et les réglages confirmés de Paper. La démo extrait uniquement les champs publics du YAML livré via `demo-assets.mjs` pendant la compilation Vite. Conserver la construction Docker autonome du panneau et vérifier `admin/client/bestiary.test.js`.
- `panel/WeaponLab` produit les données du comparateur à partir de la configuration active, de `Gun` et de `Recoil`. Laisser `admin/items.json` au catalogue vanilla. Pour modifier ces règles, comparer `apocalypse/target/weapon-lab.json` produit par `WeaponLabTest` à `apocalypse/src/test/resources/weapon-lab.json`. Si le changement est voulu, actualiser la copie de démo, puis relancer Maven, les tests client et les deux builds Vite. Conserver le type et le multiplicateur de résistance séparés du libellé traduit.
- L’action `spawn` du bestiaire passe par les contrôles Node et `SpawnDirector.spawnForBestiary`. Revérifier la session, les protections, les plafonds et la place dans les chunks déjà simulés. Pour Némésis, utiliser la chasse unique et sa réservation. Tester les refus et le journal sur une copie jetable. Dans la démo, partager les populations entre les deux routes de suivi.
- `admin/client/src/App.svelte` charge `Apocalypse.svelte` et les composants `GroundZero*.svelte`. Passer par `api.ts` pour `POST /api/apocalypse/action`. Le serveur Node vérifie session, origine et CSRF. `admin/apocalypse.js` valide les actions et paramètres autorisés avant RCON. `commands/ApocalypseCommand.java` doit revérifier l’état et les permissions. Conserver l’audit des décisions, les marqueurs `DCAPO_ERROR` et `DCAPO_PENDING` et la protection des réglages confirmés contre les instantanés plus anciens.
- Pour un réglage, suivre le trajet `config.yml` → `ApocalypseConfig` → `SettingsService` → `StatusWriter` (`settings` et `settingsCatalog`) → validation Node → interface et `demo.ts`. Garder les mêmes unités, bornes et valeurs par défaut. Tester l’action refusée, l’action acceptée et le retour d’état. La démo doit fonctionner sans serveur.
- Réserver le socket Docker au worker. `admin/server.js` dépose des requêtes dans `admin/jobs/`. `admin/worker.py` les traite avec `backup_manager.py`, `terrain.py` et `plugin_manager.py`. Préserver la validation des archives, les verrous, le contrôle des joueurs et les copies de secours. Les restaurations `val` et `zero` portent sur le terrain. Le retour des profils et inventaires exige une sauvegarde `server` cohérente.

## Génération des ressources

### Pack original Ground Zero

Pour les matériaux, régénérer les paires `_n` et `_s` avec `resource-pack/labpbr.py`. Synchroniser les sélecteurs de `vehicles.py` avec `VehicleModel`, conserver le modèle standard des objets sans marqueur et laisser intactes les textures des blocs du monde. Vérifier la lumière ambiante, les feux et le coffre après conversion.

Pour les effets d’écran, aligner `GroundZeroLens`, les chaînes `post_effect` de `build.py` et les sources de `resource-pack/shaders/`. N’activer qu’une seule chaîne du scénario après confirmation du chargement d’un pack compatible. Préserver les effets tiers, la préférence du joueur et la sortie propre du scénario. Tester aussi le refus du pack et les anciens manifestes. Le booléen `dusk` complète `postEffects` à partir du pack 1.9.0. Vérifier la profondeur sur une façade proche, une silhouette lointaine et une galerie noire.

Pour les poses en jeu, conserver la séparation entre `perception/HuntMemory` (état et dernière position connue), `mobs/MobService` (coordination, orientation et navigation) et `mobs/HorrorModels` (affichage). Les actions temporaires de `HorrorRig` utilisent l’horloge du scénario. Une alarme ou une position partagée ne doit jamais confirmer une cible pour le siège. Tester aussi le comportement sans pack. Un changement de pose Java seul conserve les modèles et les archives existants.

Pour Némésis, conserver la mémoire de `MobService` partagée avec l’affichage. `NemesisService` ne garde qu’une position observée et `NoiseService` enregistre des traces bornées par monde, génération et date. Réserver les chunks via `ApproachChunks` et les libérer aussi en cas d’annulation. Toute charge passe par `SiegeManager` avec une cible confirmée et une nouvelle vérification à l’impact. Seul le boss actif alimente `Store.addNemesisDamage`. Tester la réouverture SQLite et garder les créatures d’essai hors de cet historique.

1. `resource-pack/build.py` orchestre les modèles, textures, sons, skins et miniatures. `resource-pack/creatures.py` décrit les volumes orientés vers +Z. `rebase` recentre chaque partie en `(8, 8, 8)` avec les pivots de `apocalypse/src/main/resources/horror-rigs.json`.
2. Aligner `ROSTER`, les identifiants du bestiaire, le JSON version 2 et `mobs/HorrorRig.java`. L’ordre des six parties est `body`, `head`, `arm_left`, `arm_right`, `left`, `right`. Le rendu utilise 16 pixels par bloc. `HorrorModels.java` anime les `ItemDisplay` via les modèles `duckcatmine:<espèce>_<partie>`. Préserver le rendu natif en l’absence du pack.
3. `resource-pack/weapons.py` fournit à `build.py` via `build_weapons` les modèles d’objets et leurs miniatures. Préserver le contrat graphique avec `items/GunModels.java`, la sélection `minecraft:custom_model_data` à l’index 0 dans `assets/minecraft/items/paper.json` et le repli sur le papier vanilla.
4. Construire d’abord dans une copie jetable avec Python 3.13 et FFmpeg doté de libvorbis. Incrémenter `VERSION` pour une nouvelle version du pack. Même avec un autre `--out`, le générateur réécrit les SVG suivis de `admin/public/horror/` et `admin/public/weapons/`. Vérifier leurs identifiants dans `admin/server.js`.

```bash
python3 resource-pack/build.py --out admin/public/packs
```

Si le SHA-1 change sans modification attendue, comparer les fichiers décompressés et vérifier les versions de Python, FFmpeg et libvorbis, en particulier pour les sons OGG. Ne pas remplacer le manifeste pour un simple essai.

Conserver dans `admin/public/packs/` le fichier `manifest.json` et les ZIP immuables de moins de 1 Mio, nommés d’après les 16 premiers caractères du SHA-1. Garder les anciennes URL et exclure `preview.json` du dépôt et des routes publiques. `admin/resource-pack.js` valide les archives au démarrage. `scripts/setup.py` écrit `data/plugins/DuckCatApocalypse/resource-pack.json` uniquement pour une origine HTTPS. Pour un déploiement, rendre d’abord disponible l’URL vérifiée, puis aligner URL et SHA-1 du plugin selon le [guide du pack](resource-pack/README.md).

Pour un changement de créature, exporter le ZIP reconstruit avec `python3 resource-pack/blockbench.py --out chemin-neuf.zip`, inspecter les projets, puis actualiser `docs/modeles/ground-zero-blockbench.zip`. Cet export est à sens unique. La suite du pack compare l’archive documentaire au pack distribué.

### Catalogue vanilla du panneau

`python3 admin/build-item-visuals.py` est exécuté par `scripts/setup.py`. Il vérifie le client officiel et les traductions françaises par SHA-1, puis régénère `admin/items.json` (suivi par Git, consommé par Node) et `admin/public/icons/` (local, monté en lecture seule). Garder `_client-*.jar` et les PNG extraits hors de Git. Les objets du scénario restent déclarés dans `ItemRegistry`.

## Procédure de validation obligatoire

### 1. Compiler les trois plugins et exécuter JUnit

JDK 25 et Maven 3.9, comme dans [le build des plugins](.github/workflows/plugins.yml) et `Dockerfile.plugins`. Les trois POM sont indépendants. Arrêter au premier échec.

```bash
set -euo pipefail
mvn -B -f towers/pom.xml clean package
mvn -B -f welcome/pom.xml clean package
mvn -B -f apocalypse/pom.xml clean verify
```

Exiger trois compilations réussies et examiner `apocalypse/target/surefire-reports/`. `verify` exécute JUnit Jupiter via Surefire, avec SQLite JDBC en portée test. Ne jamais utiliser `-DskipTests` ou `-Dmaven.test.skip=true` pour valider. Vérifier que les tests attendus ont tourné, sans erreur ni échec. `towers` et `welcome` n’ont actuellement aucune suite JUnit propre. Couvrir leurs modifications sur Paper. Ajouter un test de comportement pour chaque régression.

### 2. Vérifier sur Paper isolé avec `SelfTest`

**Ces commandes modifient la base, des blocs, des entités et des réglages.** Travailler dans une copie jetable de la révision à valider, modifications locales incluses, sans données réelles ni joueurs. Exécuter le script présent dans cette copie. Son amorçage externe et la commande `update` téléchargent `main` et remplacent `apocalypse/`. Ne jamais les utiliser pour valider la branche locale.

- Pour une première installation, après acceptation de l’EULA, lancer `scripts/apocalypse-test.sh install PseudoJava --accept-eula` en remplaçant `PseudoJava` par un pseudo Java valide. Le script crée et active la ville puis lance un premier autotest.
- Sur une copie de test déjà installée, vérifier son isolation **avant** toute reconstruction. Utiliser `scripts/apocalypse-test.sh rebuild` pour recompiler les sources présentes et redémarrer. Relancer `install` ne garantit pas la reconstruction du JAR.
- Contrôler `docker compose --profile tools config` sans publier sa sortie. Vérifier le projet `duckcatmine-stage`, `PUBLIC_ORIGIN=http://127.0.0.1:18080`, le port du jeu `127.0.0.1:25585`, `DUCKCAT_APOCALYPSE=1` et le montage de `./data` de la copie sur `/data`. Conserver les paramètres de référence, la ville ouverte et aucun joueur connecté.

```bash
set -euo pipefail
scripts/apocalypse-test.sh status
tests/ground-zero.sh
scripts/apocalypse-test.sh selftest
```

`tests/ground-zero.sh` contrôle l’isolation puis lance le test général. Le sous-ordre `selftest` répète `apocalypse admin selftest` → `SelfTest.run` dans `commands/SelfTest.java`. Exiger `Autotest réussi.`, zéro échec, aucune réponse `DCAPO_ERROR` et aucun contrôle pertinent ignoré. Lire les lignes `Autotest ·` dans les journaux Paper. Un code retour RCON nul ou une ville absente peuvent masquer un test incomplet.

### 3. Exécuter `HorrorSelfTest` séparément

`commands/HorrorSelfTest.java` vérifie notamment les collisions, les déplacements, les articulations et la libération des chunks. **`DCAPO_TEST:<UUID>` confirme le lancement seulement.** Garder la ville vide jusqu’à la fin. Attendre le rapport de cet UUID avec `ok` strictement égal à `true`. Un ancien rapport, une réponse `DCAPO_ERROR` ou un délai dépassé invalident le contrôle.

```bash
set -euo pipefail
reply=$(scripts/apocalypse-test.sh cmd 'apocalypse admin horror-selftest')
python3 - "$reply" <<'PY'
import json, pathlib, re, sys, time
reply = sys.argv[1]
match = re.search(r'DCAPO_TEST:([0-9a-f-]{36})', reply)
if not match or "DCAPO_ERROR" in reply:
    raise SystemExit(reply or "Aucun identifiant de test")
path = pathlib.Path("data/plugins/DuckCatApocalypse/horror-selftest.json")
limit = time.monotonic() + 120
while time.monotonic() < limit:
    if path.exists():
        result = json.loads(path.read_text(encoding="utf-8"))
        if result.get("id") == match[1]:
            print(result["id"], result.get("details"))
            sys.exit(0 if result.get("ok") is True else 1)
    time.sleep(1)
raise SystemExit("Rapport manquant pour " + match[1])
PY
```

En cas d’erreur, consulter `scripts/apocalypse-test.sh logs` et `docker compose logs minecraft`. Après les vérifications, exécuter `scripts/apocalypse-test.sh down` dans la copie jetable, même en cas d’échec. La commande laisse les données locales sur disque.

### 4. Compléter selon les fichiers touchés

Reprendre [les vérifications du panneau et du site](.github/workflows/pages.yml) avec Node 24, Python 3.13 et, pour les tests Python de migration et du worker, `nbtlib==2.0.4` et `PyYAML==6.0.2` dans un environnement isolé. Exécuter les groupes concernés dans l’ordre.

```bash
set -euo pipefail
# Pack et distribution HTTP
python3 resource-pack/test_pack.py
node --test admin/resource-pack.test.js

# API, worker et migrations
python3 -m unittest discover -s tests -p 'test_*.py'
(
  cd admin
  npm ci
  node --test *.test.js
  node smoke-test.js
  python3 -m unittest worker_test plugin_manager_test backup_manager_test
)

# Interface Svelte, démo et site
(
  cd admin/client
  npm ci
  npm run check
  node --experimental-strip-types --test *.test.js
  npm run build
  npm run build:demo
)
(
  cd site
  npm ci
  npm run build
)
```

- Modifier les sources Svelte 5 et TypeScript de `admin/client/src/`. Vite remplace `admin/public/v2/` et la démo `site/public/demo/`. Vérifier les vues ordinateur et mobile avec des données fictives.
- Pour les ressources visuelles, contrôler aussi le rendu et le repli dans un client Java. La pile locale HTTP ne propose pas automatiquement le pack HTTPS.
- Pour les sauvegardes, restaurations, extensions ou modifications entre services, exécuter les scénarios pertinents du [README](README.md) et de [tests/README.md](tests/README.md) avant l’arrêt de la pile isolée. Inclure `TEST_TERRAIN=1` pour les retours par monde.
- Terminer avec `git diff --check` et `git status --short`. Relire le diff, vérifier les fichiers générés, actualiser la documentation concernée et rendre compte des commandes exécutées, résultats et limites.

### Voirie de l’Estuaire

Conserver la génération historique pour `estuary_plan=1`. Conserver les anciennes villes sur leur révision à chaque chargement. Garder les altitudes, le GPS et les réservations de terrain synchronisés sur `EstuaryRoads`. Exécuter `mvn -B -f apocalypse/pom.xml -Dtest=EstuaryTest,RoadGuideTest,StreetPlanPersistenceTest test` pour contrôler la connectivité du carré de 7 680 blocs, les ponts et les pentes avec RoadAudit. Compléter par SelfTest sur Paper jetable pour contrôler les blocs après les décors. Ne jamais charger toute la carte en production pour cet audit.

### Civils escortés

Conserver le trajet à pied de `EscortRoute` dans les secteurs chargés. Recalculer le trajet à la seconde, contrôler chaque pas sur le monde courant et interrompre la marche en véhicule, après morsure, au changement de vie ou à la suspension. Ne pas forcer de porte. Vérifier `EscortRouteTest` et le parcours de `SelfTest` sur Paper isolé avec porte refermée et escalier aller-retour.

### La Vallée (alpha.140)

Les révisions 3 à 6 de `estuary_plan` utilisent la bordure de 15 360 blocs. Conserver les révisions 0 à 5 sur les mondes existants. `ValleyRoads` fixe les profils de route avant la réservation des parcelles dans `ValleySites`. Garder le terrain, les sondes de butin, les véhicules et les 22 bornes alignés. Relancer `ValleyTest`, `StreetPlanPersistenceTest` et le contrôle Vallée de SelfTest sur copie isolée. Avec les classes de test et dépendances Maven au classpath, exécuter `org.duckcatmine.apocalypse.scenario.city.ValleyAtlas admin/client/src/ground-zero-valley.png` et reporter les destinations imprimées dans `admin/client/src/demo.ts`.

Après modification des routes de la Vallée ou du guidage, régénérer les itinéraires du panneau avec la classe de test `org.duckcatmine.apocalypse.radar.ValleyRoutes admin/client/src/valley-routes.json`. Vérifier les 22 destinations depuis le centre dans `RoadGuideTest`. L’aperçu indique une distance routière puis une approche à vol d’oiseau.

### Plan de la ville

Conserver les identifiants de carte distincts de `radar-map-id.txt` et `city-map-id.txt`. Le plan `city_map` utilise le répertoire public de `CityDirectory`, sans lecture de chunk ou d’inventaire. Vérifier les filtres, les limites du point rouge et les accès au métro dans `CityMapTest`. Le tirage des logements remplace uniquement un objet de remplissage dans `SearchService.pad`. Exécuter `CityMapLootTest` et les contrôles Paper du plan, des appartements et des réassorts.
