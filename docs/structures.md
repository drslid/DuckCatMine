# Construire un quartier de Ground Zero

[Ouvrir l’atlas des 27 maquettes](../site/public/atlas-structures.html). Sur GitHub, télécharge le fichier HTML et ouvre-le dans un navigateur. Il fonctionne hors ligne. Fais pivoter un bâtiment, retire les étages avec la hauteur de coupe ou active les repères de fouille. Les couleurs et les volumes sont indicatifs. Le moteur du jeu assure le rendu final.

## Intérieurs du plan V14

L’atlas compare les [20 intérieurs de maisons](https://drslid.github.io/DuckCatMine/atlas-structures.html#interiors/houses/01/12) et les [20 intérieurs d’appartements](https://drslid.github.io/DuckCatMine/atlas-structures.html#interiors/flats/01/02) dans deux bâtiments témoins. `PavilionRooms` adapte les pièces aux neuf pavillons intégrés. `RowRooms` transpose les mêmes thèmes aux parcelles étroites. `FlatRooms` conserve les ateliers propres à chaque résidence. Les modèles de maison personnalisés gardent leur intérieur.

`Interiors` utilise la graine de la parcelle sans consommer les tirages de la façade ou des réserves. Pour chaque immeuble, il choisit un plan initial et un pas premier avec 20. Il parcourt ensuite les appartements de gauche à droite et de bas en haut. Les seize logements d’une tour de huit étages sont donc tous différents.

Sur une ville existante, rends-toi dans le quartier. `HomeRepairs` traite les anciennes réparations dans les secteurs chargés. `ResidentialUpgrade` compare ensuite les plans finis V13 et V14. Si la façade V13 a changé et que le marqueur `home_v13_*` manque, le contrôle accepte aussi les blocs V12. La parcelle peut chevaucher plusieurs générations de chunks. Le serveur vérifie toutes les différences avant d’appliquer les travaux et d’inscrire `home_v14_*` une seule fois. Une entité sur le chantier reporte l’intervention. Un bloc incompatible, un dépôt sur le chantier, un dégât de siège ou une protection empêchent les travaux. Lits, robinets, réserves et objets déposés restent à leur place.

## Maisons et immeubles du plan V13

[Voir les dix nouvelles constructions](screens/ground-zero-homes.png) ou les examiner dans l’atlas avec **Par étage**. Les immeubles y sont présentés sur cinq niveaux. Les étages, les dégâts et les campements varient selon la parcelle en jeu.

`Pavilions` conserve le tirage historique pour la géométrie. Un second tirage choisit un modèle compatible dans la même famille. Les schémas locaux gardent la priorité. Les repères des escaliers, des échelles et des robinets sont communs à chaque famille.

| Plan de référence | Modèle ajouté | Grenier |
| --- | --- | --- |
| `orchard` | `baker` · Fournil des Cendres | Provisions |
| `lockdown` | `clockmaker` · Maison de l’horloger | Cache sous alarme |
| `heath` | `mariner` · Maison du navigateur | Matériel de récupération |
| `hill` | `painter` · Villa de la peintre | Outillage |
| `heath` | `potter` · Maison de la potière | Matériel de récupération |

## Immeubles des plans V10 à V13

Les [neuf styles d’immeubles](ground-zero.md#fouiller-les-immeubles) sont générés en Java. `ApartmentStyles` choisit la silhouette à partir de la graine de la parcelle de 15 × 15. Les trois à huit niveaux gardent leur hauteur de quatre blocs, leurs deux logements et leurs six réserves. Les fenêtres à hauteur des yeux restent accessibles aux sièges. Les passages vers la tente et les deux voies des passerelles restent libres.

Pour les immeubles antérieurs à la V10, `HomeRepairs` examine les parcelles chargées près des joueurs. `ApartmentUpgrade` compare les blocs à modifier au plan V9, ruines et passerelles comprises. Il accepte aussi les portions déjà générées en V10. Un conflit, une base ou une exclusion arrête les travaux sur cette parcelle. Un occupant sur le passage les reporte. Après la pose, le marqueur `apartment_style_*` du chunk d’origine empêche une deuxième intervention.

Dans `places.<pièce>`, `apartment-extra` règle le nombre de piles supplémentaires et `apartment-supplies` sélectionne des entrées de `loot` avec leurs poids et quantités. Une valeur de zéro désactive ce complément. Si une ancienne configuration modifie les limites de tirage de la pièce, le complément reste désactivé jusqu’à l’ajout explicite de la clé. Les anciens logements qui utilisent `house` sont distingués des maisons et des caves par la parcelle et la hauteur.

## Greniers du plan V9

Dans l’atlas, coupe les [pavillons](ground-zero.md#fouiller-les-greniers) à **Y +12** pour voir leur grenier meublé. Les quatre modèles de référence de `structures/houses/` conservent leur emprise de 15 × 14, les lits, les points d’eau et les anciens conteneurs. Une échelle relie le palier à une nouvelle réserve.

| Fichier | Silhouette et pièce | Conteneur et table `city_loot` |
| --- | --- | --- |
| `orchard.nbt` | Mansarde du verger, séchoir sous deux lucarnes cuivrées | Tonneau de provisions `stockpile` |
| `lockdown.nbt` | Fortin du guetteur, poste radio dans la tour | Coffre sous alarme `survivor` |
| `heath.nbt` | Chalet de la couturière, atelier sous une charpente pentue | Coffre de récupération `cellar` |
| `hill.nbt` | Villa des terrasses, studio sous verrière | Tonneau d’outils `hardware` |

Avant rotation, garde l’échelle continue en X 8, Z 10, de Y +6 à +10, contre le mur en X 9. Laisse deux blocs libres au-dessus et devant la sortie. La réserve se trouve en X 3, Y +11, Z 6. Pour `lockdown`, `hill`, `clockmaker` et `painter` en miroir, remplace chaque X par 14 − X et inverse les orientations est et ouest.

`RowAttics` génère les maisons en rangée avec un pignon haut, des lucarnes ou un parapet en escalier. Un escalier à deux voies mène au tonneau près de la lanterne. La graine détermine séparément le toit et la réserve de provisions, d’outils ou de matériaux. Toutes les réserves de grenier suivent le réassort partagé de **25 minutes de jeu actif** par défaut.

Dans une ville V8 active, **approche-toi de la maison**. Une fois la parcelle chargée, `AtticUpgrade` compare le toit d’origine au nouveau plan. La migration préserve les fouilles existantes et ne nécessite ni rénovation manuelle ni reconstruction. Elle écarte les modèles locaux de pavillon, les bâtiments protégés et les travaux en conflit avec un bloc posé, un autre aménagement ou un dégât de siège. Elle attend si une entité occupe la zone à modifier.

Conserve les références de `history/v8/houses/` quand tu régénères les NBT. Le marqueur `Keys.ATTIC` identifie la réserve créée par le serveur. Un coffre personnel posé au même endroit garde son contenu.

## Réparer les entrées dans une ville existante

Depuis la version 0.1.0-alpha.58, approche-toi des habitations et laisse au serveur quelques secondes pour examiner le quartier. Tu peux conserver la partie en cours. Les quatre pavillons intégrés retrouvent les deux montants et le linteau de leur façade. Dans les immeubles, le meuble et le montant de la salle d’eau changent de place pour dégager le chemin du lit. Les lampadaires qui bloquaient une porte de maison en rangée laissent la place à l’auvent.

Le serveur reconnaît les défauts du plan d’origine dans les secteurs chargés. Il attend que le passage se libère et laisse intacts les bases revendiquées, les quartiers exclus, les dégâts de siège et les éléments modifiés par les joueurs. Il mémorise le contrôle dans la parcelle pour éviter de reboucher les ouvertures créées ensuite. Les modèles de maison personnalisés conservent leurs propres entrées.

## Renouveler les intérieurs en gardant la partie

Dans les maisons en rangée et les immeubles, les anciens occupants ont laissé une bibliothèque, un coin couture, des plantations, un établi de mécanicien, un salon de musique ou un atelier de maçon. Chaque logement peut être intact, abandonné ou envahi par la végétation. La graine de la parcelle, l’étage et le côté du palier déterminent l’aménagement. Les deux voisins ont toujours des pièces de vie différentes. Les neuf pavillons intégrés ont aussi leur propre décor, du jardin d’intérieur au poste de repérage derrière les volets.

Pour conserver les vies, les inventaires et la progression, sauvegarde le serveur puis fais quitter Ground Zero aux joueurs ou demande-leur de rejoindre un quartier préservé. Dans **Ground Zero → Gestion → Rénover les bâtiments**, indique le centre X et Z et un rayon de 16 à 768 blocs. Clique sur **Rénover la zone** et confirme avec `RENOVER`. La commande administrateur équivalente est `/apocalypse admin renovate <x> <z> <rayon> confirm`. Le panneau affiche l’avancement. Les travaux attendent si un joueur revient en dehors des quartiers préservés.

La rénovation actualise les appartements et les maisons en rangée sur les parcelles inchangées déjà générées. Elle conserve les conteneurs, les ajouts des joueurs et les dégâts de siège, et évite les bases revendiquées et les zones protégées. Elle ne redimensionne aucune parcelle pour y installer un pavillon de 15 × 14. Les pavillons existants compatibles reçoivent leur [grenier](#greniers-du-plan-v9) à l’approche d’un joueur.

## Égouts de la version 0.1.0-alpha.60

Le plan V7 réserve les collecteurs entre les îlots. Les trappes affleurent à Y 64, les passerelles sont à Y 55 et la carte du panneau montre les pieds à Y 56. Les dérivations et les passages qui s’avancent sous les parcelles s’arrêtent à Y 58 pour conserver le sol des caves. Gardez les encadrements des échelles dégagés. Les postes de pompage ont leurs propres réserves de type `sublevel`, distinctes des coffres des structures.

Les plans des versions antérieures restent disponibles pour identifier le butin. Une rénovation d’immeuble laisse les collecteurs et leurs réserves en place. Pour obtenir un réseau sans discontinuité dans une ville ancienne, [reconstruis le terrain après sauvegarde](ground-zero.md#redessiner-le-terrain).

## Les établissements du plan V12

Depuis l’alpha.100, les nouvelles villes enregistrent `meta.venue_plan=1`. Une ancienne ville sans ce marqueur garde sa répartition V6, même dans les secteurs inexplorés. La révision est indépendante de `street_plan`. Une révision inconnue suspend le scénario.

Après les retraits de voirie, `Venues` cherche une parcelle par îlot près de 18 points répartis dans les quartiers. Il conserve la mairie, les écoles, les banques, les églises, les armureries et l’exemplaire le plus central de chaque commerce courant. `DistrictShops` produit les serres, bibliothèques, usines et boutiques de chasse. `Strongholds` produit les camps et les abris. Toutes les adresses réutilisent les trois emplacements de fouille de surface. Les abris ajoutent deux réserves au-dessus des égouts, avec un plancher à Y 60.

La migration 28 ajoute les tables absentes et enrichit le butin standard du laboratoire, du restaurant et de la caserne. Une liste d’objets personnalisée garde ses poids et son ordre. Les nouveaux établissements sont produits par le code Java et laissent les modèles NBT locaux en place.

## Quartiers de la version 0.1.0-alpha.59

Les quatre pavillons ont des paliers dégagés, les maisons en rangée ont des garde-corps autour des trémies et les étages des immeubles sont repérables au sol. Le [guide de fouille](ground-zero.md#où-fouiller-dans-les-nouveaux-quartiers) décrit les onze activités de quartier et les nouveaux barrages.

Le plan V6 répartit ces activités sur les anciennes parcelles de commerce après le tracé des rues. La mairie occupe la parcelle la plus proche du centre. Le générateur conserve les clés de fouille des versions précédentes. La migration 18 ajoute les tables manquantes de `places` sans remplacer les tables personnalisées. La boutique d’armurerie utilise directement la table `armory`.

Les réserves aléatoires de cave concernent les maisons en rangée et les quatre pavillons intégrés. Un modèle personnalisé garde ses propres conteneurs. Les ajouts V6 apparaissent à la génération. La rénovation manuelle ne transforme pas un commerce existant et ne crée pas de réserves de cave V6. Pour renouveler tout le terrain, utilise [Ville neuve](ground-zero.md#redessiner-le-terrain) après sauvegarde. Les constructions et objets laissés sur place disparaissent.

## Ajouter un modèle sans recompiler

1. Dans un monde de création, oriente la façade au nord. Le trottoir se trouve du côté des Z décroissants. Place le seuil au milieu de la première rangée, en X = largeur divisée par deux, arrondie vers le bas. Le supermarché utilise X = 16.
2. Sélectionne le sol et le bâtiment, puis exporte en structure Java `.nbt` ou en schéma Sponge v2 ou v3 `.schem`. Avec Axiom, WorldEdit ou FAWE, choisis l’un de ces formats. Pour un sous-sol, voir la section suivante.
3. Dépose le fichier dans le dossier du thème sous `data/plugins/DuckCatApocalypse/structures/`. Par exemple, `houses/cerisiers.schem` ajoute une maison au catalogue local. Conserve une copie de tes originaux.
4. Redémarre le serveur de test. Cherche **Structures Ground Zero** dans le journal et vérifie le nombre de variantes locales. Un modèle rejeté est identifié par son chemin et la raison du refus. Quand au moins un modèle local est valide, ce dossier a priorité sur les fichiers intégrés de son thème. Pour mélanger les deux, copie aussi les variantes intégrées souhaitées dans ce dossier.
5. Teste sur un monde jetable. Les nouveaux chunks utilisent le catalogue chargé au démarrage. Changer les modèles en cours de partie peut couper un bâtiment à une frontière entre chunks ou déplacer du butin encore non découvert. Garde le même catalogue pour toute la partie et avec sa sauvegarde.

**Pour déployer la ville complète**, sauvegarde d’abord Ground Zero, puis choisis **Ground Zero → Nouvelle partie** dans le panneau. Cette action efface la progression de la partie. **Redessiner le terrain** a une portée différente, décrite dans le [guide des sauvegardes](ground-zero.md). Les opérations sur la ville restent séparées du Val d’Aube.

## Gabarits

Les mesures sont en blocs, largeur de façade × profondeur, avant rotation. Les coordonnées commencent à zéro. Les modèles plus étroits autorisés sont centrés en X.

| Dossier | Emprise | Accès à conserver |
|---|---|---|
| `houses/` | jusqu’à 15 × 14 | Porche central et descente de cave |
| `police/` | 21 × 17 | Escalier de service vers l’ouest depuis (9, 5), cellules en (2, 14) et (6, 14) |
| `hospital/` | 33 × 29 | Escalier depuis (9, 3) vers l’arrière, héliport central à +15 |
| `shops/` | 31 × 25 | Escalier vers l’ouest depuis (13, 20) |
| `firestation/` | jusqu’à 29 × 25 | Accès aux réserves et dortoirs |
| `gasstation/` | 35 × 35 | Pompes en (7, 9), (11, 9), (15, 9), bloc de fer à +1 et muret d’andésite à +2 |
| `military/` | jusqu’à 21 × 21 | Couloir central sur la route |
| `subway/` | 7 × 4, hauteur 5 | Ouverture en (3, 0), coffre unique en (1, 2) à +1 sur ardoise polie avec plafond de briques d’ardoise à +4 |
| `wrecks/` | 4 × 3 | Roues au niveau zéro, sans conteneur |

Laisse deux blocs libres au-dessus du seuil sur les trois premières rangées. Prévois trois blocs au-dessus des marches. Les trémies de service occupent deux voies parallèles. Pars du plan fourni pour ne pas fermer les paliers. Un coffre doit avoir un couvercle dégagé et chaque lit ou réserve doit pouvoir être atteint à pied. La rotation porte sur les coordonnées, les escaliers, les lits, les portes et les autres états directionnels.

Le lecteur accepte les données brutes ou gzip, dans la limite de 4 Mio avant et après décompression, 32 blocs de haut et 32 variantes par dossier. Il ignore les entités, le contenu des inventaires et les données de blocs. Les coffres piégés sont convertis en coffres simples. Les blocs de commande, portails et générateurs de monstres sont refusés. Les blocs doivent exister dans la version Paper configurée.

## Butin et sous-sols

Dans `places.<lieu>`, `cellar-extra` fixe le nombre de piles supplémentaires en cave, de 0 à 27. `cellar-supplies` sélectionne des objets de la table `loot` en conservant leurs poids et leurs quantités. Chaque objet peut compléter le lot une seule fois. La sélection privilégie les objets absents du tirage initial et exclut l’eau scellée, les billets et les objets de `RARE_ITEMS`. Le lot de base, les trouvailles rares et les bottes ont priorité sur les cases libres.

Les anciennes configurations héritent des valeurs du plugin. Si tu avais personnalisé les limites de tirage d’un lieu, indique explicitement `cellar-extra` pour activer le complément à cet endroit. Une valeur de 0 le désactive. Les objets retirés d’une table restent absents. Aucune modification du plan de ville ou du réassort en cours n’est nécessaire.

Le plancher de rue correspond à la première couche du fichier, sauf si la racine porte le champ entier `city_floor` entre 0 et 5. Une cave à cinq blocs sous la rue utilise `city_floor = 5`. Les vides creusés dans le terrain doivent contenir des blocs d’air explicites. Le relief rural est nivelé à partir de la hauteur médiane de la parcelle puis raccordé au terrain naturel.

Le plugin détecte coffres, tonneaux, distributeurs et droppers. Pour une structure Java, le champ texte facultatif `city_loot` se place sur l’entrée de `blocks`, à côté de `pos` et `state`. Les éditeurs peuvent supprimer ces métadonnées lors d’un nouvel export. En leur absence, le dossier fournit la table de référence. Les tables se règlent dans `config.yml`, section `places`.

| Emplacement | Valeurs usuelles de `city_loot` |
|---|---|
| Logement | `kitchen`, `bathroom`, `bedroom`, `cellar`, `stockpile`, `survivor` |
| Services publics | `police`, `armory`, `hospital`, `firestation`, `military`, `school`, `town_hall`, `bank`, `church` |
| Commerces | `supermarket`, `hardware`, `garage`, `gas_station`, `cafe`, `bar`, `salon`, `repair_shop`, `clothing`, `restaurant` |
| Rame déraillée | `sublevel` |

Les modèles modulaires utilisent des tables spécialisées. Par exemple, `garage` sélectionne `motorpool`, `hospital` sélectionne `triage` et `armory` sélectionne `reserve`. Les anciennes tables restent disponibles pour les bâtiments historiques. La première fouille d’une cache `survivor` déclenche une alarme. Le pied-de-biche ouvre les portes en fer prévues au plan de l’hôpital et du commissariat.

Depuis l’alpha.94, le [complément des caves résidentielles](ground-zero.md#fouiller-les-caves) dépend aussi de l’emplacement. Les coffres de cave utilisent `cellar` ou `survivor`, les tonneaux de provisions `stockpile` et les locaux spécialisés des immeubles `motorpool`, `triage` ou `hardware`. Un grenier qui partage la même table garde ses quantités habituelles. Aucune régénération des structures n’est nécessaire.

## Reconstruire la bibliothèque intégrée

Le script produit les 18 fichiers originaux de `apocalypse/src/main/resources/structures/`. Utilise Python 3.13 et `nbtlib==2.0.4` dans un environnement isolé. Pour examiner les fichiers avant copie, ajoute `--out chemin-du-dossier`.

```bash
python3 scripts/generate_structures.py
mvn -B -f apocalypse/pom.xml clean verify
# Si le rendu Java des immeubles ou des intérieurs a changé, utiliser le dossier data d’une copie Paper 26.4 jetable.
bash scripts/atlas/capture.sh /chemin/vers/copie/data apocalypse/target/duckcat-apocalypse-0.1.0-alpha.120.jar
python3 scripts/preview_structures.py --out site/public/atlas-structures.html
python3 -m unittest discover -s tests -p 'test_*structures.py'
```

`scripts/atlas/capture.sh` compile la sonde `AtlasExport` dans un conteneur temporaire hors réseau. Elle lit les bibliothèques d’une installation Paper de test initialisée et dessine les neuf immeubles et les quarante aménagements en mémoire. Conserve `scripts/atlas/apartments.json.gz` et `scripts/atlas/interiors.json.gz` avec l’atlas. Ces exports contiennent les palettes, les coordonnées et les libellés de fouille. Régénère les deux après modification des intérieurs ou du pavillon témoin.

`StructureLibrary` prépare les états à l’activation du plugin. `Structures` choisit une variante avec la graine de la parcelle. `Frame` applique la rotation et `ChunkCanvas` limite les écritures au chunk en cours. `CityLayout.placeAt` rejoue le plan pour la fouille. `AccessAudit` contrôle les quatre orientations et les correspondances souterraines. Les [autotests Paper](../AGENTS.md) comparent aussi le plan à des buffers de chunks générés. Exécute-les uniquement sur une copie locale jetable.

## Aménager les logements V16

Les immeubles longent les rues desservies. Les mitoyennes et pavillons gardent les parcelles résidentielles reliées à la voirie. Réserver les logements ruraux aux lisières et aux fermes. Dans la Vallée, respecter le retrait des étages, les vues depuis la chambre et l’accès commun des immeubles sur commerce. Dans le centre, dessiner les stocks et les ouvertures avant de meubler. Ne jamais condamner une réserve pour agrandir une cuisine.

Les [23 exemples, scripts et tables de butin](../structures/foyers/README.md) utilisent les plans Java du centre. Les [exports des Brisants](../structures/brisants/README.md) couvrent les variantes régionales. Les accessoires du pack suivent les coordonnées et orientations données par `Canvas.decor`. Un support détruit ou remplacé suspend l’affichage. Le plan de cuisine emploie la même position pour le clic. Conserver les volumes accessibles même lorsque le pack est refusé.

Le côté utile de chaque objet est le +Z local. Appliquer le demi-tour compensatoire dans `HomeFurniture.pose`, puis l’orientation du plan. Garder la porte du micro-ondes et les commandes devant une case accessible. Pour des WC, réserver deux blocs opaques en hauteur derrière le réservoir. Un mur percé masque les WC jusqu’à réparation. Vérifier la vue depuis le canapé vers l’écran, dégager la table basse de l’axe de passage et exclure les assises des chemins calculés. Tester les variantes en blocs sans pack et les anciens logements V14 et V15, y compris les ornements laissés par une rénovation intermédiaire.

Vérifier sur copie jetable les accès dans `InteriorAudit` et `BuildingAudit`, les rénovations protégées et les anciennes tablettes dans `SelfTest`. Inspecter le dégagement de chaque palier et traverser les pièces dans les deux sens. Les objets décoratifs doivent rester hors des passages même s’ils n’ont aucune collision côté client. Les deux exports d’atlas décrivent le bâti. La [planche du mobilier](../resource-pack/mobilier.png) présente les petits modèles affichés à proximité.
