# DuckCatApocalypse — Ground Zero

> Cette branche cible Minecraft Java 26.4 et Paper 65 alpha. Pour un monde existant, lis le [guide de migration](../docs/minecraft-26.4.md) avant de le lancer. Les résultats historiques ci-dessous indiquent leur version de test.

Ground Zero est un scénario de survie horrifique dans un monde dédié de DuckCatMine. Après une morsure infectieuse, tu as trois minutes par défaut pour terminer un antidote. La mort met fin à ta progression de la vie en cours. Les constructions restent en place et ton équipe peut retrouver ton sac.

**État : alpha, jalon J5 « ensemble ou seul ».** Ce n'est pas encore la v0.1 décrite dans le cahier des charges : voir les tableaux ci-dessous.

[Guide du panneau Ground Zero et captures d’écran](../docs/ground-zero.md)

## Réveil en maison

Au premier départ, tu ouvres les yeux sur le lit d’un logement choisi dans la ville ou la campagne. Six secondes de sons et de titres introduisent la scène. Tu peux bouger immédiatement ou passer la scène avec `/apoc intro skip`. **Le centre-ville est hostile.** Une ancienne ville conserve ses murs. Les panneaux d’origine reconnus signalent l’évacuation de la place.

- **GPS.** Le point central indique ta position. À l’extérieur du cadran, la flèche orange pointe vers ton lit, les flèches bleues vers les autres survivants visibles et connectés à Ground Zero et la flèche jaune vers ta destination. Chaque infecté visible apparaît sous forme de point rouge. Le point disparaît dès que tu le perds de vue. Utilise `/apoc gps` pour les noms et le guidage, `/apoc gps carte` pour suivre les pointillés sur la carte en main et `/apoc gps zoom` pour changer d’échelle. La carte et le [guidage](../docs/ground-zero.md#lire-le-gps) fonctionnent aussi sans le pack.
- **Poches.** Tu as une chance sur deux de partir les mains vides. Sinon, tu reçois une pelle, une pioche, une hache ou un couteau de cuisine. Fouille les lieux pour trouver le reste. Une reprise ne redonne aucun objet.
- **Lit.** Fais un clic droit sur un autre lit entier, sous un toit et dégagé pour le mémoriser. La mort et l’extraction ramènent au dernier lit valide. La mort démarre une nouvelle vie et laisse ton équipement sur place. L’extraction conserve ta vie et ton butin. Après une sortie ordinaire, tu reprends là où tu étais.
- **Incidents.** Un lit détruit, inaccessible ou occupé déclenche la recherche d’un autre logement. Les nouvelles arrivées sont espacées de 40 blocs au moins. En cas d’échec, l’entrée est refusée et le profil classique reste intact. Dans un monde importé sans plans, la recherche utilise les lits couverts des secteurs déjà chargés autour du centre ou du joueur.

Dans le panneau, `city-chance` règle la part de recherches en ville (0,65 par défaut) et `tool-chance` la probabilité de trouver un outil dans ses poches (0,5). Le plugin lit `spawn.city-chance` et `spawn.tool-chance`. Les anciens champs `start-kit`, `respawn.bed` et `spawn.refuge-margin` sont ignorés. La protection de réveil dure 30 secondes par défaut et cesse à la première attaque. Le lit ne protège aucune zone.

## Sauvetages en véhicule et loups noirs

Les [survivants en mode Me suivre](../docs/ground-zero.md#emmener-un-survivant-en-véhicule) utilisent les places passagers disponibles à la montée de leur joueur. Le PNJ conserve son identité et son sac pendant le trajet. Il descend avec son joueur.

Les apparitions naturelles en extérieur réservent un tirage de loup infecté sur quatre au **loup noir infecté**. Le plafond de la faune reste commun. Par défaut, quatre loups noirs au maximum peuvent être présents simultanément. La section `archetypes.infected_black_wolf` de `config.yml` règle ses caractéristiques, dont ses 18 PV de base et sa vitesse de 0,44. Le bestiaire du panneau affiche les valeurs actives.

Les deux loups infectés infligent **2 points de dégâts de base** avant le multiplicateur de vague et l’armure. Au passage à la version 21 du contenu, les valeurs de 4 points dans `archetypes.infected_wolf.damage` et `archetypes.infected_black_wolf.damage` passent à 2. Les autres valeurs restent inchangées.

Installe le plugin et le panneau de la même révision. Ces ajouts fonctionnent sur la ville existante sans migration SQLite ni nouveau pack de ressources.

## Intérieurs des logements · alpha.120

Dans l’atlas, compare [les 20 plans de maisons](https://drslid.github.io/DuckCatMine/atlas-structures.html#interiors/houses/01/12) et [les 20 appartements](https://drslid.github.io/DuckCatMine/atlas-structures.html#interiors/flats/01/02). Une même façade peut cacher une salle de banquet ou un jardin d’hiver. Dans une tour de huit étages, les seize logements ont chacun leur plan.

Les quartiers déjà construits se mettent à jour à l’approche d’un joueur. Si les travaux attendent, sors de la pièce et reste dans la rue quelques instants. Les [contrôles du plan V14](../docs/structures.md#intérieurs-du-plan-v14) préservent les constructions incompatibles, les lits, les réserves et les objets déposés. Garde la partie en cours.

## Greniers des maisons · alpha.93

Depuis l’alpha.118, les nouveaux pavillons abritent un fournil et les ateliers de l’horloger, du navigateur, de la peintre et de la potière. Le Rialto, les Arcades, les Pignons, le Phare et le Relais ajoutent cinq silhouettes d’immeubles. [Visite les 27 maquettes, étage par étage](https://drslid.github.io/DuckCatMine/atlas-structures.html#apartments/rialto).

Dans les [neuf pavillons](../docs/ground-zero.md#fouiller-les-greniers), grimpe à l’échelle au fond du palier. Le verger abrite des provisions, le chalet du matériel de récupération et la villa des outils. Au fortin, la première fouille du coffre du guetteur déclenche une alarme.

Dans les maisons en rangée à pignon, à lucarnes ou à parapet en escalier, suis les lanternes du double escalier jusqu’au tonneau du grenier. Chaque réserve suit le réassort partagé de **25 minutes de scénario actif** par défaut. Le tirage d’arme reste attaché à la chambre.

Le plan V9 conserve les lits et les anciennes fouilles. Dans une ville V8 active, `HomeRepairs` appelle `AtticUpgrade` à l’approche d’un joueur. La [migration des toitures](../docs/structures.md#greniers-du-plan-v9) exige un toit d’origine compatible et laisse de côté les bâtiments protégés ou en conflit. Elle fonctionne sans reconstruction.

## Butin des caves résidentielles · alpha.94

Les [réserves de cave](../docs/ground-zero.md#fouiller-les-caves) reçoivent un complément dans les cases libres. Avec les réglages par défaut, le coffre ordinaire passe de 1–3 à **5–7 piles**, celui du fortin de 2–4 à **5–7**, les tonneaux de provisions de 4–6 à **6–8** et les tonneaux spécialisés des immeubles de 1–3 à **4–6**.

Les objets supplémentaires varient à chaque tirage. Ils n’ajoutent ni eau, ni billets, ni équipement rare. Le bonus des immeubles reste inchangé. Sur la carte existante, le complément arrive à la première fouille ou au réassort normal après 25 minutes de scénario actif par défaut. Les dépôts sont conservés.

## Canons laser · alpha.97

Consulte `/apoc recettes laser` ou le carnet pour retrouver les [deux plans](../docs/ground-zero.md#canons-laser). Aurore tire en blanc toutes les deux secondes, Pulsar en violet chaque seconde. Le canon pivote vers l’infecté visible le plus proche à 20 blocs maximum. Il faut respectivement 30 et 20 impacts pour tuer un Némésis à pleine vie, à vague constante et sans autre source de dégâts.

Les tourelles d’argent et d’or existantes deviennent Aurore et Pulsar. Les identifiants `laser_turret` et `laser_turret_gold`, les socles de fer et d’or, les propriétaires et la pause restent compatibles. Un ancien exemplaire en inventaire peut garder son texte historique jusqu’à sa pose puis sa récupération. Le contenu v27 ajoute les recettes absentes. Aucune reconstruction ni modification du pack nécessaire.

## Se diriger en ville · alpha.96

Fais un clic droit à main vide sur un lampadaire à plaque ou ouvre **Mon adresse** dans le carnet. Le raccourci `/apoc rue` donne tes coordonnées à copier, les prochains métros et cinq destinations GPS. Les plaques indiquent la station la plus proche à vol d’oiseau. En surface, les horaires sont prévisionnels. Vérifie les portes sur le quai.

Le GPS suit les rues par défaut. Choisis `/apoc gps direct` pour couper par une ruelle et `/apoc gps route` pour reprendre la chaussée. Les quatre véhicules ralentissent en virage serré. Au pas, ils peuvent réduire le braquage pour longer un poteau si le passage est libre. Les barricades restent à éviter. Aucune reconstruction nécessaire.

## Quatre styles d’immeubles · alpha.95

[Les Mansardes, les Jardins, les Forges et les Verrières](../docs/ground-zero.md#fouiller-les-immeubles) se reconnaissent à leurs façades, paliers et toits. Les étages habités gagnent jusqu’à **dix piles par niveau**. Chaque appartement reçoit deux piles dans sa cuisine, deux dans sa chambre et une dans sa salle de bains si la place le permet.

Les [travaux du plan V10](../docs/structures.md#immeubles-du-plan-v10) se font en approchant des immeubles compatibles. Les fouilles conservent leurs coordonnées, leurs échéances et les dépôts. Les nouvelles quantités s’appliquent dès la première fouille ou au prochain réassort, même si la façade reste protégée.

## Immeubles et sous-sols · alpha.73

La [fouille des immeubles](../docs/ground-zero.md#fouiller-les-immeubles) donne une chance de trouver un objet rare adapté à la pièce. Le tirage suit `loot.bonus-roll-chance`, multiplié par 0,25 au rez-de-chaussée, puis par 0,125 de plus à chaque étage, et par 2 au sous-sol. La valeur zéro désactive ce bonus. Les spécialités et les plafonds de piles restent prioritaires.

Les caves V8 ont une réserve grillagée, un local spécialisé et parfois une cache derrière un pilier. Dans les quartiers existants, le plugin aménage les caves modernes compatibles lorsque les joueurs approchent, sans réinitialiser les fouilles. Les bâtiments protégés et les caves transformées conservent leur état.

## Les six nouvelles adresses · alpha.100

Utilise `/apoc gps` avec `chasse`, `bibliotheque`, `serre`, `usine`, `camp` ou `abri`. Le guidage mène à l’entrée la plus proche. Suis la ligne orange de l’abri pour accéder à l’infirmerie et aux machines. Au camp de pillards, une échelle dessert le poste de guet. Consulte le [guide de fouille](../docs/ground-zero.md#où-fouiller-dans-les-nouveaux-quartiers) pour le butin par enseigne.

Les [établissements V12](../docs/structures.md#les-établissements-du-plan-v12) apparaissent à la création ou à la reconstruction de Ground Zero. Les anciennes cartes gardent leurs commerces d’origine.

## Le Receleur · alpha.102

Survole le lingot d’or au guichet pour consulter les prix. Un lingot rapporte **2 $ en cuivre, 4 $ en fer, 18 $ en or ou 96 $ en Netherite**. Un bloc vaut neuf lingots. Les pépites d’or se vendent à l’unité pour 2 $ et celles de fer et de cuivre par neuf. Les canons laser conservent leur propre tarif. Les explosions de blocs et d’entités ne libèrent plus le métal de leur socle.

Dans une banque ou sur le quai du butin rare, repère la borne en cuivre marquée d’un **$ vert** avec `/apoc gps revente`. Un clic droit ouvre le [guichet de reprise](../docs/ground-zero.md#revendre-au-receleur). Dans ton inventaire, clic gauche pour un lot ou clic droit pour le maximum. Confirme le devis sur le bloc d’émeraude. Le réseau complet compte 60 guichets de métro. La reprise fonctionne aussi dans les stations et banques compatibles des villes existantes.

`ResaleSites` vérifie les murs et les accès réels dans les chunks chargés. `ResaleDisplays` installe des décors temporaires. `ResaleService` contrôle les droits, la proximité, la vie, l’époque et le courant. `ResalePrices` valorise les objets ordinaires et ceux du scénario, puis limite la reprise selon la boutique et les lots configurés du métro. Après une modification des recettes, vérifier aussi la valeur des objets transformés. `Trade.resell` prépare la vente sur une copie de l’inventaire et ne valide que si tous les billets tiennent.

## Distributeurs de rue · alpha.72

Utilise `/apoc gps marché` pour comparer les offres à 128 blocs. Clique sur un tarif pour rejoindre le distributeur. `/apoc gps eau` indique la bouteille disponible la plus proche. Elle coûte **2 à 4 $** par défaut et rend 50 points d’hydratation. Le prix de base du panneau sert à calculer la fourchette, et un tarif de zéro reste gratuit.

Les distributeurs rouges vendent les vivres, les cyan les soins et les violets les manuels et l’équipement. Les distributeurs or vendent le canon violet Pulsar et alternent entre le casque Bastion et les jambières Percée. Ces deux pièces NEXUS sont exclusives aux machines or. Consulte le [tableau des prix](../docs/ground-zero.md#distributeurs-de-rue).

Le passage à la révision 2 des appareils se fait sur les trottoirs lors du chargement du quartier. Les appareils existants conservent leur stock et leur échéance. Chaque tarif dépend du produit, de l’adresse et de la graine. Les offres violettes et or changent au réassort. La comparaison et le guidage consultent les disponibilités sans charger de tronçon ni déclencher la livraison.

## Eau dans les logements · alpha.90

Fouille la cuisine pour trouver de l’eau scellée ou des fioles vides, parfois les deux. Regarde aussi dans la salle de bains pour une fiole. Fais un clic droit à main vide sur le robinet ou le lavabo pour boire directement. Une fiole vide dans une main est remplie en priorité. Même une vasque vide fonctionne. L’eau du robinet rend **50 points d’hydratation**, comme une bouteille scellée. Dans les égouts, purifie l’eau du robinet au feu de camp avant de boire. Elle garde ses 50 points. Consulte [le guide de l’eau](../docs/ground-zero.md#trouver-de-leau).

La migration de contenu 26 ajuste les tables de cuisine, de salle de bains, de logement ancien et de ferme. Elle conserve les poids et quantités personnalisés. Le butin déjà tiré reste en place jusqu’au réassort. La ville existante ne nécessite aucune reconstruction.

## Métro automatique, carte et rues · alpha.98

Repère les **60 arrêts** et les **13 correspondances** sur le [plan interactif](https://drslid.github.io/DuckCatMine/metro/). La M1 orange traverse la ville d’ouest en est. Quatre boucles desservent le centre (M2 cyan), le nord (M3 verte), l’ouest (M4 violette) et les quartiers du sud et de l’est (M5 rose).

Les 59 bouches ont un palier jaune et deux files de marches éclairées dès le trottoir. Sur une ville existante, la [procédure de rénovation](../docs/ground-zero.md#le-métro-automatique) permet d’élargir les marches et de dégager le quai sous chaque escalier en conservant la partie.

Dans une ville neuve, quatre giratoires relient le boulevard circulaire aux diagonales et à la rocade. Les rues résidentielles, les impasses et les passages piétons varient avec la graine. Compare [les deux plans](../docs/ground-zero.md#choisir-son-itinéraire) pour choisir ton trajet.

À République, la M1 et la M2 partagent la même entrée. Les [douze autres correspondances](../docs/ground-zero.md#changer-de-ligne-sans-remonter-dans-la-rue) passent sous les voies. Les galeries de service rejoignent le tunnel entre République et Hôpital.

Utilise `/apoc gps metro` pour trouver une entrée ou `/apoc gps metro M3` pour viser la plus proche sur la M3. Avec `/apoc metro`, clique sur la ligne de ton choix. La commande `/apoc metro M4` affiche directement les arrêts et correspondances de la M4.

L’escalier débouche sur un **quai extérieur**. Des parois vitrées séparent les quais des voies. Pour changer de direction, suis les panneaux **↓ Passage** et prends le petit escalier qui passe sous les rails. Les portes vitrées s’ouvrent en même temps que celles de la rame, uniquement sur le quai desservi.

Chaque station neuve ou [rénovée](../docs/ground-zero.md#rénover-les-quais) dispose de trois bancs de trois places. À la place de l’ancien guichet vitré, trois blocs libres séparent le banc de la bande jaune. Depuis l’allée, fais un clic droit sur une place libre avec la main principale vide. Appuie sur la touche d’accroupissement pour te lever.

Chaque station neuve ou rénovée compte **quatre distributeurs**, soit 240 sur le réseau complet. Les tarifs sont fixes dans le métro. Sur le quai, tape `/apoc gps eau` pour trouver une bouteille scellée à **4 $** ou `/apoc gps marché` pour consulter les offres d’eau, de rations et de dépannage. La ration coûte 7 $. La machine rose vend des bandages à 7 $, des fumigènes lumineux à 10 $ et de l’adrénaline à 12 $.

La machine **BUTIN RARE** garde ses deux ou trois lots à **8 $** par défaut (`places.sublevel`). Aux Docks, aux Halles et à Fonderie, cherche-la dans la rame déraillée.

Fais un clic droit pour voir les articles et ton solde, puis un clic gauche sur l’article à acheter. En cas de panne, de solde insuffisant, d’inventaire plein ou d’article déjà vendu, tu gardes tes billets. Chaque machine a son propre stock partagé entre les survivants. Par défaut, le premier accès après **25 minutes de scénario actif** renouvelle ce stock.

Dans les deux sens, les portes des deux voitures s’ouvrent uniquement côté quai extérieur. Vérifie l’afficheur au-dessus de ta voie. Si l’ancien escalier laisse trop peu de place, la rame dessert le quai central. Tu as **10 secondes** pour monter ou descendre à pied, sans cliquer. Deux signaux sonores annoncent la fermeture.

Depuis l’alpha.82, chaque porte s’ouvre sur **deux blocs de large**. Tu peux entrer ou sortir en biais. Si ton épaule accroche un montant, le jeu ajuste légèrement ton pas vers l’ouverture. Les rames déjà en service bénéficient de cette modification sans travaux sur les quais.

Tu peux marcher dans ta voiture même quand la rame roule. Les deux voitures sont séparées. Pour changer de voiture, passe par le quai à l’arrêt suivant. Aux terminus de la M1, tout le monde descend. Une voie coupée arrête le trajet. Le bruit du métro peut attirer les infectés jusque dans les tunnels.

Quand la rame percute un infecté sur les rails, il subit de 2 à 24 points de dégâts avant protections, selon la vitesse. S’il survit, il est écarté et la seconde voiture ne le blesse pas à nouveau. Sur le quai ou à l’arrêt, le métro ne blesse personne.

Les infectés restent à l’extérieur des deux voitures, même quand les portes s’ouvrent. Une fois à bord, tu es à l’abri de leurs coups et morsures. Sur le quai, ils peuvent toujours t’attaquer.

À pied, passe derrière un obstacle opaque et change de cachette accroupi. Une patrouille cherche autour de la dernière position observée puis repart si elle ne retrouve aucune piste. Une lampe allumée, la toux ou un moteur peuvent te trahir.

L’embarquement à pied fonctionne sur les lignes existantes sans reconstruire la carte. Pour installer la M3, la M4 et la M5 dans toute une ancienne ville, fais une sauvegarde complète puis choisis [Redessiner le terrain → Ville neuve](../docs/ground-zero.md#redessiner-le-terrain). Cette opération remplace la ville et ce qui y est resté. Les survivants gardent leur vie, leur équipement porté et leur progression.

## 200 vagues · alpha.47

Consulte le [guide des vagues et des bottes](../docs/ground-zero.md#les-200-vagues). `/apoc status` et le carnet indiquent la vague et les bonus collectifs. Les compétences `/apoc skills up vitalite` et `/apoc skills up force` s’ajoutent aux trois compétences existantes. Configure leur gain avec `progress.vitality-per-rank` et `progress.strength-per-rank`. Les valeurs par défaut s’appliquent aux anciens fichiers de configuration.

- La vague 1 reprend les statistiques des archétypes. À chaque vague suivante, les infectés gagnent 1,5 % de leurs PV initiaux et 0,6 % de leurs dégâts initiaux. Les points de base augmentent de 0,5 % par vague avant répartition et arrondi. Le gain de PV est réparti sur les 199 intervalles jusqu’à 1 024 PV maximum, y compris pour Némésis.
- Les renforts de fin de campagne gardent les statistiques de la vague 200. La cadence de Némésis continue selon `boss.every-waves` (1 à 200, 10 par défaut). Le test manuel `admin horde`, les migrations et les vagues d’extraction n’avancent pas la campagne.
- SQLite conserve ensemble la menace et le compteur des hordes. À la première lecture d’un ancien monde, le niveau de menace sauvegardé détermine la vague si les compteurs divergent. Le réglage `threat.per-hour` augmente la pression entre les vagues, jusqu’à 0,99 au-dessus du rang. Seule une vague acceptée fait passer au rang suivant. Une nouvelle partie remet la ville en préparation.
- Le tirage de bottes reprend `loot.bonus-roll-chance`. Il vaut la moitié dans les commerces et entrepôts, la valeur entière pour les commissariats, sites militaires, Sprinteurs et Bondisseurs, et cinq fois cette valeur pour Némésis, avec un plafond de 100 %.

## Éclairage et effets visuels · alpha.46

Le [catalogue de bâtiments](../docs/structures.md) charge les plans NBT et Sponge au démarrage. Les créateurs peuvent ajouter des variantes dans `plugins/DuckCatApocalypse/structures/`. Les contrôles portent sur les quatre orientations, les coffres, les lits, les escaliers, le métro et l’héliport.

Avec le [pack 1.10.0](../resource-pack/README.md), le ciel rougit et la brume se concentre au loin. Les bords de l’écran passent du vert au rouge et ondulent à mesure que l’infection progresse. Tape `/apoc effets off` pour couper ces effets ou `/apoc effets on` pour les rétablir. Le jeu mémorise ce choix.

La nuit sans lune et le brouillard de l’éclipse restent actifs le long des murs et sous les auvents. Franchis la porte pour retrouver la visibilité habituelle dans les pièces et à la cave.

Depuis l’intérieur des bâtiments de la ville, la rue reste noire à travers les fenêtres et les ouvertures de la façade, même avec une torche. Briser une vitre ne lève pas le voile. Chaque joueur voit l’effet selon sa position, même sans pack. Les blocs et leurs collisions restent inchangés, sans reconstruction de la ville.

Dans le métro, le voile disparaît à partir de la cinquième marche, sous la chaussée, et reste absent jusque dans les rames. Garde une torche ou une lanterne pour les tunnels non éclairés.

Les créatures et les carrosseries suivent la lumière du décor. Seuls les feux des véhicules en marche reçoivent un éclairage supplémentaire. Les anciennes carrosseries compatibles sont converties à l’arrêt, au rythme maximal de deux par tick. La conversion conserve le contenu du coffre.

## Autonomie du jetpack · alpha.45

Équipe le jetpack sur le torse pour voir tes réserves, même au sol et sans pack de ressources. La jauge personnelle additionne tes jerricans, y compris les contenants vides pour la capacité. Elle indique les litres utilisables et le temps de poussée restant. Elle devient jaune à 30 secondes et rouge à 10 secondes. Enlève le jetpack pour la masquer.

Un plein de 20 L donne **2 min 30 s de poussée** à 20 ticks par seconde, contre 50 secondes auparavant. Chaque impulsion consomme son carburant dès le premier tick. Relâche Saut pour économiser tes réserves. La poussée, le bruit et la descente ralentie sont inchangés.

## Fréquence radio d’urgence · alpha.44

Installe le panneau et le plugin de la même révision. La ville et la base SQLite restent compatibles. Dans **Chat → Fréquence radio d’urgence**, les administrateurs peuvent filtrer les signaux et diffuser une annonce sonore aux survivants de Ground Zero. La radio privée et la mission de la ligne 7 conservent leurs propres commandes.

Pour recevoir les sièges de ton équipe et les largages sur ton appareil, tape `/apoc alertes` puis ouvre **Alertes joueur** sur la page de connexion. Garde le code pour toi. Il est valable une seule fois pendant dix minutes. `/apoc alertes stop` révoque tous tes appareils. [Guide des alertes](../site/src/content/docs/guides/notifications.md)

## Bestiaire et comparateur · alpha.43

Installe le plugin et le panneau de la même révision. Aucune rénovation de la ville ni migration SQLite nécessaire. Les loups infectés récupèrent le maximum de PV configuré au chargement, en conservant la proportion de vie restante.

La commande administrateur `/apocalypse admin spawn <joueur> <espèce>` correspond à **Spawner près d’un joueur** dans le [bestiaire](../docs/ground-zero.md#bestiaire-et-comparateur). Sur une copie de test, utilise la complétion pour choisir un survivant actif dont la protection de réveil est terminée puis une espèce active. La sélection manuelle dispense du tirage par quartier et par niveau de menace. Les places disponibles, les protections et la chasse unique de Némésis restent contrôlées par Paper.

Les capacités `bestiary-spawn` et `weapon-lab` activent les nouvelles commandes du panneau. Le comparateur lit le relevé de cinq secondes, avec les recettes et les statistiques de la configuration chargée. Il ne modifie aucun inventaire.

## Moniteur de survie · alpha.42

Dans le panneau, **Joueurs → Profil** réunit les jauges de survie, l’équipement, le carburant du jetpack et les sacs à récupérer. L’administration peut soigner une infection, regrouper des coéquipiers et envoyer une transmission privée. Une note brève précède le message en jeu. La ligne 7 et les enregistrements restent indépendants de ces transmissions.

Installe ensemble le panneau et le plugin de cette révision. La capacité `biometrics` active les interventions. Les villes existantes ne demandent aucune rénovation. [Guide du moniteur](../docs/ground-zero.md#moniteur-de-survie)

## Camouflage macabre et battements de cœur · alpha.41

**Se fondre dans l’ombre.** Range les sources de lumière des deux mains. Reste au sol, accroupi et immobile pendant **5 secondes** dans l’obscurité. Le compte à rebours apparaît au-dessus de ta barre d’objets. Tu peux regarder autour de toi. Un déplacement, un éclairage trop fort ou le fait de te relever interrompt la préparation.

**Utiliser un voile.** Un Errant ou un Rampant abattu peut laisser un **Voile macabre** (`macabre_veil`). Prends-le en main principale et fais un clic droit à pied pour te camoufler immédiatement, même en plein jour. L’objet s’empile par quatre. Un deuxième clic pendant l’effet conserve le voile de réserve et la durée restante.

Les deux méthodes te camouflent **60 secondes**. Les Errants et les Rampants perdent ta trace visuelle à plus de **3 blocs**, même s’ils étaient déjà lancés à ta poursuite. Ils peuvent encore rejoindre le dernier endroit où ils t’ont vu ou entendu. Reste accroupi pour avancer en silence. Les autres créatures et le Revenant qui garde un sac conservent leurs sens habituels.

**La course, un tir ou un pas sous la pluie dissipent aussitôt le camouflage.** La pluie contaminée compte aussi. À couvert, tu peux marcher. Le GPS affiche les secondes restantes. Le camouflage s’arrête à la mort, à la déconnexion ou en quittant le scénario.

**Le Résonant.** Le cri annonce une charge vers ton dernier bruit à 1,5 fois la vitesse du loup noir infecté. Il monte les escaliers vers le dernier bruit. À moins de dix blocs, reste immobile. Il entend tes pas même accroupi ou chaussé de bottes silencieuses. Même en plein jour, ce prédateur ne voit rien. Il entend un signal jusqu’à huit fois plus loin, avec un maximum de 160 blocs. Un nouveau Résonant peut arriver toutes les 10 minutes de jeu actif, même si les précédents sont encore en vie. Un essai du bestiaire utilise le même délai pour toute la ville. Le silence les éloigne et chacun conserve ses blessures. [Survivre à la rencontre](../docs/ground-zero.md#le-résonant).

Depuis l’alpha.117, le bestiaire compte tous les Résonants en vie et distingue ceux qui sont actifs des autres. Une seule apparition réussie déclenche le délai de dix minutes, enregistré sous `resonant_next:<epoch>`. Un délai déjà engagé va jusqu’à son terme. La migration de contenu 32 remplace l’ancien plafond de 1 par 0, sans plafond spécifique. Les valeurs personnalisées supérieures et les limites générales d’apparition restent en vigueur.

La table SQLite `resonants` conserve la dernière position et les PV de chacun pour la ville en cours. Après une pause, un redémarrage ou un déchargement, les survivants reviennent dans leur secteur lorsque l’emplacement est sûr et que les limites locales le permettent. Une mort confirmée retire seulement la victime. Une reconstruction commence avec une population vide.

Depuis l’alpha.110, le Résonant peut creuser vers un bruit entendu sous la rue. Le serveur cherche un passage sec à six blocs au plus du bruit et vérifie chaque couche avant de frapper. Les protections et le plafond de destruction du siège restent actifs. Un trou déjà creusé reste ouvert. Les rames vides continuent d’attirer les autres infectés.

**Ton bruit.** Sous le radar, lis à gauche la source du bruit récent et sa portée en blocs. Tape `/apoc gps bruit` pour savoir jusqu’où tes pas portent sur ce sol avec tes bottes. Si tu lis **SILENCE** et **PISTE** ensemble, attends encore à couvert.

**Jauge de discrétion.** À droite, **!** prévient que tes pas peuvent alerter un infecté. **BRUIT** indique qu’il t’a entendu. Si tu vois **VU**, coupe la ligne de vue. Attends en silence pendant **PISTE**. Le compteur estime le délai avant la fin de la dernière recherche. Quand **OK** revient, repars accroupi si **!** reste allumé. Le GPS sans pack indique les mêmes états en texte. [Lire la jauge](../docs/ground-zero.md#savoir-quand-repartir).

**Écouter le cœur.** Un Némésis, un Traqueur ou une horde hors de vue à moins de **15 blocs** fait pulser un cœur sur le GPS. Le rythme s’accélère par paliers de trois blocs, d’un battement toutes les 1,5 s à un battement toutes les 0,5 s. Seul le joueur concerné l’entend. Les infectés ne le perçoivent pas. Le battement ne révèle ni la direction ni le nombre des infectés.

Le serveur estime ton regard avec un cône de 110° orienté vers ta visée et vérifie la vue sur la tête ou le torse. Un mur ou la fumée masquent le danger. Tu peux normalement voir les infectés à travers une vitre. Dès que le voile de l’éclipse te les cache, leurs points rouges disparaissent du GPS. Repérer un membre de la horde proche suffit à faire taire son alerte. Une deuxième horde cachée ou un Traqueur dans ton dos peuvent toujours déclencher un battement. Sans pack, le GPS en mode texte affiche le cœur et le temps de camouflage.

Les administrateurs peuvent régler le seuil de pénombre avec `perception.dark-light-level` (4 par défaut). Le voile suit la probabilité de bonus du butin (`loot.bonus-roll-chance`, 12 % par défaut), avec un tirage indépendant par infecté éligible. Le butin habituel reste intact.

## Extraction · alpha.77

**Prépare le retour.** Dans le carnet, choisis **Extraction** ou tape `/apoc extraction`. Suis les coordonnées de la balise la plus proche. Trois sites existent en ville, sur l’héliport de l’hôpital et sur les deux parvis des commissariats. Le centre doit rester à ciel ouvert. Un toit revendiqué, une zone préservée ou un sol endommagé peuvent rendre la balise indisponible. Les anciennes villes reconnaissent le pavage des parvis sans rénovation.

**Appelle les secours.** Place-toi à trois blocs ou moins de la balise. Soigne toute infection et garde un antidote en réserve. La protection de départ cesse à l’appel.

| Action | En jeu | Commande |
| --- | --- | --- |
| Confirmer ta place pour 45 s | Clic droit sur la balise | `/apoc extraction pret` |
| Lancer le décompte | Maj + clic droit | `/apoc extraction lancer` |
| Renoncer à ta place | Même pendant le décompte | `/apoc extraction annuler` |

En solo, lance directement le décompte. En équipe, un joueur lance après les confirmations des autres. Seuls les coéquipiers prêts et encore près de la même balise sont inscrits avec lui. La liste se ferme immédiatement. Un seul vol peut être en cours en ville. Attends que la horde migratoire soit passée. Si le groupe abandonne aussitôt, la même balise reste indisponible jusqu’à 30 s après l’appel.

**Tiens le cercle pendant deux minutes.** La barre rouge affiche le temps et le nombre de survivants en zone. Reste au niveau de la balise, dans un rayon de **7 blocs**. Une fusée rouge remonte toutes les 30 s. La sirène attire les infectés en continu et peut détourner un Némésis déjà actif. Les renforts dépendent du terrain et des limites du secteur.

| Temps écoulé | Renforts attendus |
| --- | --- |
| 0 s | Deux Sprinteurs |
| 30 et 55 s | Cracheur et Sprinteurs |
| 75, 90 et 105 s | Briseur, Cracheur et Sprinteurs, jusqu’à quatre infectés par vague |

Sortir du cercle, mourir ou se déconnecter fait perdre sa place pour ce vol. Les autres peuvent tenir jusqu’au bout, même si le premier joueur est parti. Si tu as subi une morsure, termine l’antidote avant le départ. Une infection encore active empêche ton extraction. La fermeture du scénario ou la perte de la balise interrompt le vol.

**À la fin des deux minutes**, tu reviens directement à ton dernier lit dans Ground Zero. Tu conserves la même vie, ton équipement et tout ton butin. Si le lit est inutilisable, le jeu cherche une autre chambre sûre comme au réveil. Si aucun lit ne convient ou si la téléportation échoue, tu restes sur place sans prime.

Chaque réussite apporte **150 points** à la vie et au cumul de carrière. Tu peux reprendre l’exploration immédiatement. Pour rentrer au Val d’Aube, utilise `/apoc leave` hors extraction. Cette sortie conserve ta position en ville sans accorder de prime.

Ouvre **Schémas** dans le carnet ou utilise `/apoc recipes jetpack`. Les déblocages sont personnels et persistent après la mort. `/apoc stats` indique tes réussites. Un jetpack trouvé peut toujours être porté.

| Réussites | Recette à l’atelier mécanique | Composants |
| --- | --- | --- |
| 1 | Turbine de jetpack (`jetpack_turbine`) | 6 ferrailles, 2 ressorts, 2 lingots de fer, 2 poudres de redstone |
| 2 | Jetpack (`jetpack`) | 2 turbines, 4 tissus, 2 rubans techniques, 4 ferrailles |

La migration de contenu v15 ajoute les recettes manquantes et conserve les personnalisations. SQLite initialise le compteur des anciennes carrières à zéro. En cas d’interruption pendant le retour au lit, la reconnexion permet au journal de confirmer ou d’annuler l’opération. Attends cette vérification avant de réinitialiser les vies.

## Chantier · alpha.76

À l’établi, l’icône d’échafaudage ouvre [Construction](../docs/ground-zero.md#construire-et-réparer). Le catalogue `/apoc recettes construction` reste en lecture seule. Les 31 recettes utilisent le poste `workbench` et le préfixe `construction_`. Les neuf recettes `construction_outil_` apparaissent en premier. Chaque page contient jusqu’à 45 recettes.

Les identifiants `build_hammer`, `tape_measure` et `tool_belt` désignent le marteau, le mètre et la ceinture. La version 22 du contenu ajoute les recettes manquantes et complète les tables de fouille qui conservent au moins la moitié des références d’origine. Les poids locaux et les recettes personnalisées sont conservés. Le réassort habituel suffit pour les coffres existants. Aucun nouveau pack ou terrain à installer.

## Bases alimentées · alpha.39

Pose un **générateur de bâtiment** à l’intérieur d’une maison, d’un immeuble, d’une boutique, d’un supermarché, d’une pharmacie, d’un commissariat, d’un garage, d’un entrepôt, d’un chalet ou du laboratoire. Choisis un sol solide sous un toit, hors des quartiers préservés. Un seul générateur par bâtiment. Une balise d’un autre propriétaire empêche la pose, même entre coéquipiers.

| Recette | Poste | Composants |
| --- | --- | --- |
| Générateur (`generator`) | Atelier mécanique | 4 ferrailles, 2 lingots de fer, 2 poudres de redstone, 1 ressort |
| I · Kit de barricadage (`fortify_kit`) | Établi | 4 barricades légères, 2 rubans techniques, 2 ferrailles |
| II · Kit d’atelier (`power_kit`) | Établi | 1 atelier mécanique, 2 poudres de redstone, 4 torches |
| III · Kit de coffre fortifié (`vault_kit`) | Atelier mécanique | 1 coffre, 4 lingots de fer, 6 ferrailles, 2 ressorts |

**Réseau.** Clic droit avec un jerrican pour faire le plein et démarrer. Le surplus reste dans le jerrican. Maj + clic droit avec le jerrican pour couper ou relancer. Avant le niveau III, un clic droit à main vide suffit aussi. Chaque litre dure 2 minutes, jusqu’à 40 minutes par plein. La consommation suit le temps actif du scénario et s’arrête au déchargement du secteur du générateur.

Le réseau alimente les plafonniers, les lampes à redstone et les ampoules de cuivre. L’éclairage est envoyé aux clients et préserve le câblage. Les tourelles d’équipe du bâtiment suivent le courant et conservent leur pause manuelle. Les installations extérieures restent autonomes. Le courant empêche les nouvelles embuscades dans le bâtiment et son sous-sol, sans vider les pièces déjà infestées ni protéger les galeries publiques. Les salles déjà explorées conservent leur état.

**Bruit.** Le démarrage met fin à ta protection de départ. Le ronronnement produit une zone sonore de 24 blocs toutes les 4 secondes. Toutes les 75 secondes, jusqu’à trois Errants peuvent rejoindre les fenêtres si un membre exposé de l’équipe reste dans les 64 blocs. Leur arrivée dépend des infectés disponibles, des secteurs chargés et des limites d’apparition. Un leurre sonore permet de les détourner. Les dégâts de siège restent à réparer.

**Améliorations.** Clic droit avec chaque kit, dans l’ordre. Le premier renforce les vitres intactes et préserve les accès. Le deuxième ajoute des points lumineux et un atelier mécanique intégré, accessible sous tension avec Maj + clic droit à main vide. Au niveau III, un clic droit à main vide ouvre les 27 cases du coffre d’équipe, y compris à l’arrêt. Les entonnoirs sont bloqués. Les conteneurs de fouille de la ville restent publics.

**Propriété.** L’équipe actuelle du propriétaire partage les accès. Une coupure laisse la revendication intacte. Seul le propriétaire accroupi peut démonter le générateur arrêté, coffre vide et fermé. Il récupère le générateur sans essence ni kits. Les barricades restent. La migration v14 ajoute les recettes manquantes en préservant les recettes personnalisées.

## Faire diversion · alpha.38

Lance ces objets d’un **clic droit** en survie, hors des bases protégées d’une autre équipe. Le lancer met fin à ta protection de départ. Chaque objet s’utilise une seule fois et s’empile par quatre.

| Recette | Poste et ingrédients | Effet à l’impact |
| --- | --- | --- |
| Leurre sonore (`sonic_decoy`) | Atelier mécanique · 1 leurre de poche et 2 poudres de redstone | Un bip par seconde pendant 12 s. À 96 blocs à la ronde, les Errants, les Sprinteurs et Némésis abandonnent leur poursuite pour rejoindre le son. Les Revenants gardent leur sac. |
| Fumigène lumineux (`smoke_flare`) | Établi · 1 poudre de redstone, 1 torche et 2 tissus récupérés | Une balise indique le point de ralliement pendant 12 s. Toute ligne de vue des infectés qui traverse la brume de 8 blocs de rayon est coupée. Un Souriant qui voit l’éclat dans cette zone est étourdi une fois, jusqu’à 3 s. |
| Fil-piège (`snare`) | Établi · 1 poudre de redstone et 2 ficelles | Vise un seuil ou une marche. Le premier infecté qui croise le fil lumineux subit Lenteur V pendant 5 s. Ton équipe reçoit un son et les coordonnées. Le fil disparaît au déclenchement ou après 90 s. |

Tu peux maintenir trois fils. Le quatrième remplace le plus ancien. Les animaux et les joueurs passent librement. Le fil ne modifie aucun bloc et laisse les embuscades des salles intactes. Le brouillard laisse passer le bruit. Si tu cours, les infectés peuvent encore te suivre à l’oreille.

**Mise à jour.** Le contenu de survie v13 ajoute les recettes manquantes au démarrage et préserve les recettes personnalisées. L’ancien `decoy` devient le « leurre de poche » lors de la fabrication. Les exemplaires déjà en inventaire restent utilisables. Le réveil et le minuteur gardent leurs délais. Retrouve les recettes avec `/apocalypse recipes`. Les effets en cours s’arrêtent quand Ground Zero est désactivé ou le serveur redémarre.

## Compagnons de reconnaissance · alpha.37

| Action | Commande en jeu | Résultat |
| --- | --- | --- |
| Donner une piste | Clic droit avec un os sur ton chien apprivoisé | L’os reste en main. Ton chien cherche à 32 blocs pendant 45 secondes au plus. Il attend à 7 blocs d’avance et repart quand tu reviens à 4 blocs. |
| Arrêter la recherche | Clic droit à main vide, debout | Ton chien s’assoit. Il reste à l’écoute. |
| Ouvrir les sacoches | À pied, accroupi, clic droit à main vide sur ton animal sans cavalier | 9 cases par animal, réservées au maître. Le premier cavalier d’un cheval sans maître le devient. |
| Franchir les gravats | Monte sur un cheval apprivoisé | Pas de 1,5 bloc. Les sabots portent à 3 blocs au plus. Ils n’alertent pas la horde migratoire et ne laissent aucune piste à Némésis. |

**Alerte privée.** Reste à 16 blocs au plus de ton chien. Il grogne pour toi quand un Traqueur ou un Souriant camouflé se trouve à moins de 20 blocs de lui. La meute émet au plus un avertissement par maître toutes les dix secondes. Le grognement ne crée aucune zone de bruit. La défense contre les infectés à 12 blocs reste prioritaire sur le pistage. Le chien ignore les Revenants.

**Fouille.** Le chien suit le conteneur admissible le plus proche parmi les secteurs chargés. Seule l’ouverture déclenche la fouille. Les dépôts, les bases étrangères, les largages et les coffres verrouillés sont exclus. Une cache spéciale déjà apparue exige sa carte dans ton inventaire. Garde la carte en main à l’ouverture pour terminer la quête. Si la piste se perd, dégage le passage ou redonne l’ordre avec l’os après trois secondes.

**Monture.** Un cri de Hurleur à 20 blocs au plus ou une explosion à 12 blocs au plus fait cabrer le cheval environ une seconde sans éjecter son cavalier. Le cheval dispose ensuite de six secondes entre deux frayeurs. La protection de départ reste valable. La lumière, la toux du cavalier et la ligne de vue comptent toujours.

**Transport.** Les sacoches suivent l’animal au déchargement du secteur et au redémarrage. La selle et l’armure restent indépendantes. Les autres joueurs peuvent monter ton cheval sans accéder aux neuf cases. Le contenu tombe au sol à la mort de l’animal. Pense à vider les sacoches d’un cheval mordu pendant son agonie.

## Infection et Revenant · alpha.36

La barre rouge, `/apoc infection`, le carnet et la [fiche du panneau](../docs/ground-zero.md#infection-et-revenant) suivent l’avancement de NEXUS-13. Les seuils restent proportionnels à la durée de l’infection. Tu as **2 min 15 s en Cauchemar**, **3 min en Normal** et **6 min en Détendu**. Le tableau indique le temps écoulé en Normal.

| Temps écoulé | Stade | Effet en jeu |
| --- | --- | --- |
| 0 s | Incubation | Termine un antidote avant la fin du compte à rebours. |
| 45 s | 25 % · Fièvre | La consommation d’eau double si la soif est activée. Le sprint coûte toujours davantage. |
| 1 min 30 s | 50 % · Toux | Hors protection, une première quinte survient après 1 à 3 secondes. Les suivantes sont espacées de 4 à 8 secondes. Les infectés entendent la toux à 24 blocs, même si tu restes accroupi. |
| 2 min 24 s | 80 % · Hallucinations | Des pas se rapprochent derrière toi, à 7, 5 puis 3 blocs. Seul ton client les entend. La vision se rétrécit et l’adrénaline ajoute 15 % de vitesse. |
| 3 min | 100 % · Zombification | La vie s’achève. Un Revenant prend ton sac. |

L’antidote met fin aux symptômes. La vision de l’éclipse garde la priorité dans la rue. L’adrénaline est un modificateur temporaire qui disparaît aussi à la sortie du scénario.

**Retrouver le matériel.** Le Revenant garde le corps et la démarche d’un Errant. Sa tête reprend le skin du joueur. Sa tenue, ses objets en main et son sac à dos 3D permettent de l’identifier. Le casque reste dans le sac pour laisser le visage visible. Son équipement est purement visuel. Le porteur ne donne aucun butin supplémentaire. Utilise `/apoc bag` pour retrouver sa position ou celle des porteurs de ton équipe. Toi ou un coéquipier devez l’éliminer. Ensuite, le propriétaire ou un coéquipier autorisé peut ouvrir le sac au sol. Le chef règle le partage avec `/apoc team bags on` ou `off`.

Le sac expire après **600 secondes par défaut** depuis la mort. Le porteur reste près du lieu du décès. Si l’endroit est dangereux, le scénario essaie la dernière position sûre puis, en dernier recours, le centre de la carte. Les chunks déchargés et les plafonds de population retardent son apparition. Un décès avant 100 % laisse le sac ordinaire au sol.

**Reprise.** Un départ normal pendant l’infection conserve un relevé des objets portés. Si le délai expire hors ligne, l’équipe peut récupérer le sac avant le retour du joueur. Sans relevé fiable, le serveur reconstitue le sac à la reconnexion dans la limite du délai initial. Une transition interrompue doit d’abord être résolue à partir du fichier joueur. Le verrou et les retraits sont conservés dans SQLite. Un redémarrage ne déverrouille aucun sac.

## Événements atmosphériques · alpha.35

Le directeur de menace tire une alerte en phase **indices** si la ville compte un survivant exposé. La nuit double le poids de l’éclipse, une tempête celui de la pluie. Les événements disponibles passent chacun à leur tour avant un nouveau tirage. La vague de froid a sa propre horloge et attend la fin de l’alerte. La fermeture du scénario ou le redémarrage met fin à l’événement.

Une cloche, une barre et une consigne donnent **20 secondes** pour réagir. Relis la consigne avec `/apoc meteo` ou `/apoc carnet`.

| Alerte | Effet et parade |
| --- | --- |
| Nuit d’éclipse | Minuit et brouillard en extérieur, lampadaires éteints. Le poids d’apparition des Traqueurs et Souriants est multiplié par cinq dans les secteurs qui les autorisent, avec les plafonds habituels. Une torche ou une lanterne dans une main les repousse dans un cône de 50° sur 12 blocs. Le cuivre porte à 11 blocs, les âmes à 8 et la redstone à 5. Un mur coupe le faisceau. |
| Pluie contaminée | À ciel ouvert, la jauge atteint 100 % en 15 s, puis la pluie retire 1 PV toutes les 5 s à partir de ce seuil. Sous un toit, dans une rame ou à bord d’un véhicule (moto comprise), les dégâts cessent et la jauge se vide deux fois plus vite. Toutes les places protègent, même à l’arrêt. Le risque d’infection d’une bouteille marquée vaut 35 % multiplié par le réglage de morsure et plafonné à 100 %. La purification supprime le risque. Une fiole remplie au robinet rend 50 points avant comme après purification. |
| Horde migratoire | Huit rangs de quatre Errants suivent un axe de 1 200 blocs. Le grondement porte à 320 blocs. Les membres qui voient une lampe à 32 blocs au plus ou entendent un bruit quittent la colonne. Les autres poursuivent leur route sans cibler les joueurs ni attaquer les barricades. |

Les prélèvements dans une source ou un chaudron à ciel ouvert pendant la pluie gardent leur marque dans l’inventaire après l’accalmie. Utilise le clic droit sur un feu de camp allumé pour purifier une bouteille ou un seau. Un seau contaminé ne peut pas être vidé. Les écoulements du monde ne conservent aucun historique. La protection de départ préserve les survivants des effets de l’alerte.

Le [guide du panneau](../docs/ground-zero.md#événements-atmosphériques) décrit la programmation, les commandes d’administration et le suivi de la colonne. Aucune régénération de ville n’est nécessaire.

## Expéditions en véhicule · alpha.34

Le [pack 1.12.0](../resource-pack/README.md#sons-des-véhicules) utilise des enregistrements sous licence CC0 pour les quatre moteurs routiers. [Écoute la berline essence feutrée, la moto légère de 150 cm³, la camionnette turbo diesel et le 4×4 diesel de piste](../site/public/audio/moteurs-ground-zero.mp3). Les klaxons et les sons du métro restent inchangés.

Avance ou recule pour démarrer. Freine avec **Saut** et reste au volant pour entendre le ralenti. **Sprint** actionne le klaxon. Descendre coupe le moteur. Aucune reconstruction de la ville n’est nécessaire.

Au volant ou comme passager, utilise tes objets comme à pied, même en roulant. Maintiens le **clic droit** pour manger, boire ou poser un bandage. Relâcher avant la fin interrompt le geste. Le voile macabre s’applique aussi depuis ton siège.

Dans le manifeste du pack 1.12.0, `recordedEngines` indique au plugin la cadence à utiliser pour les enregistrements. Le pack 1.10.0 reste utilisable avec son manifeste d’origine, ses moteurs de synthèse et leur cadence initiale.

En voiture, à moto, en camionnette ou en 4×4, tu peux traverser les haies, les buissons et les feuilles sans les casser. Les roues restent au sol. Méfie-toi des troncs et des souches cachés dans le feuillage, même en marche arrière.

Utilise `/apoc guide` pour repérer la station-service la plus proche. La pompe propose le nombre de litres que tes billets permettent d’acheter. Vérifie le prix avant de confirmer. Une panne de courant bloque la vente dans le quartier. À pied, tiens ton jerrican en main. Au volant, arrête-toi à la pompe pour remplir directement le réservoir.

| Action sur un véhicule vide à l’arrêt | Geste |
| --- | --- |
| Monter | Clic droit sur le côté |
| Ouvrir le coffre partagé | Clic droit à main vide depuis l’arrière |
| Verser le contenu du jerrican | Clic droit avec le jerrican |
| Siphonner de l’essence | Maj + clic droit avec le jerrican |
| Réparer le moteur | Clic droit avec un kit (+50 points) ou de la ferraille (+15) |

Un **kit de réparation** se fabrique à l’atelier avec deux ferrailles, un ruban adhésif et un ressort. Les garages et les stations-service peuvent aussi en contenir. Une intervention réussie consomme un seul objet et le moteur reste plafonné à 100 %. Une épave reste irréparable.

Le moteur perd un point tous les 200 blocs parcourus, en plus des dégâts de collision. La consommation suit la distance et le modèle. La barre du conducteur indique vitesse, essence et état moteur. Les accélérations et les dégâts augmentent la portée du bruit. Le réglage `vehicles.engine-noise` fixe le rayon de base en blocs, avec un plafond de 160 après modulation. À zéro, le bruit du moteur cesse d’attirer les infectés. Les joueurs entendent toujours le moteur. Le klaxon reste indépendant.

Les infectés restent à l’extérieur du véhicule, même à l’arrêt ou en marche arrière. Ils peuvent longer les portières et continuer à te poursuivre. Un infecté coincé entre la carrosserie et un mur peut bloquer la manœuvre. Sur la moto, tu restes exposé.

Les **Sprinteurs** et les **Bondisseurs** peuvent s’accrocher au passage sur les flancs pendant six secondes si un véhicule a attiré leur attention dans les deux dernières secondes. Chaque prise réduit l’accélération et la vitesse maximale de 20 %, avec une prise par côté et une seule sur la moto. **Saut** actionne le frein à main et les décroche. Ils lâchent aussi prise à l’arrêt.

Le coffre a 9 cases sur la voiture, 18 sur le 4×4 et 27 sur la camionnette. La moto n’en a pas. Les équipiers accèdent au même inventaire. **Tout survivant** peut y accéder depuis l’arrière. S’éloigner ferme la vue et monter ferme le coffre pour tous. Après un incendie, récupère le contenu à l’arrière de l’épave, en retrait uniquement.

Les véhicules existants gardent leur carrosserie, leur état et leur cargaison. La version 12 du contenu ajoute la recette et complète le butin sans recréer la carte. La [fiche du survivant](../docs/ground-zero.md#suivre-un-véhicule) permet de suivre le trajet.

## Némésis apprend de ses rencontres · alpha.33

Par défaut, toutes les dix vagues, un Némésis peut apparaître entre **80 et 120 blocs** d’un survivant. La distance horizontale est revérifiée après le chargement du quartier. Aucun autre joueur ne peut se trouver à moins de 80 blocs. Si le survivant part ou qu’aucun point sûr n’est trouvé, l’arrivée est annulée.

- **Traque.** Sans piste, il vise d’abord un carrefour du quartier où la vague a commencé. Il retient le dernier bruit audible, y compris les tirs, les moteurs, les klaxons et les alarmes. Il entend ces signaux jusqu’à trois fois leur portée ordinaire, avec un plafond de 128 blocs. Une trace expire après `archetypes.nemesis.memory-seconds` (60 secondes par défaut), à compter de son émission. Le cri du boss ne prolonge pas sa propre piste.
- **Contact visuel.** Il doit voir un survivant à 24 blocs ou moins et tient compte de sa discrétion. Quand la cible disparaît, il cherche au dernier point connu. Une alarme peut le détourner. Les renforts du rugissement requièrent un contact visuel.
- **Passage.** Après `siege.blocked-seconds` d’immobilité (2 secondes par défaut), il prépare une charge d’une seconde contre une porte en bois fermée ou une barricade légère. Il faut une cible confirmée à vue. Le bloc et ses protections sont vérifiés une nouvelle fois à l’impact. Le boss se baisse sous un linteau puis reprend sa taille dès qu’il a la place.
- **Adaptation.** La table SQLite `nemesis_damage` conserve le total des PV perdus par catégorie lors de la dernière rencontre avec dégâts reconnus. À l’apparition suivante, la catégorie dominante reçoit une réduction de 30 % avant armure. Une seule résistance est active. À égalité, la priorité va aux balles, puis aux explosions, puis au feu. Les dégâts annulés et les PV excédentaires du dernier coup sont ignorés.

La barre du boss et le panneau indiquent sa résistance. Les [signaux de proximité](../docs/ground-zero.md#la-traque-de-némésis) fonctionnent également sans pack. Le bilan d’apprentissage et les vagues survivent au redémarrage. La position, les PV du boss et les traces sonores sont temporaires. Une nouvelle génération de ville repart sans résistance.

## Carte en direct · alpha.32

Les [calques de la carte et du sonar](../docs/ground-zero.md#carte-et-sonar-en-direct) affichent les zones de bruit des survivants, les tirs, les sièges en cours, les véhicules chargés et les caisses de ravitaillement. Le panneau lit un relevé léger chaque seconde pendant la consultation de la carte. La vue 2D et BlueMap partagent ces données.

Dans **Bestiaire**, les PV, les dégâts et la vitesse de base proviennent de la configuration active. Pour modifier ces valeurs sur une installation existante, utilise le panneau ou modifie `plugins/DuckCatApocalypse/config.yml` puis lance `/apocalypse admin reload`. Le YAML de `src/main/resources/` fournit les valeurs initiales et la démo. Le panneau conserve les dernières valeurs valides si le plugin refuse un rechargement.

## La chasse · alpha.31

[Voir les quatre créatures en mouvement](../docs/screens/ground-zero-hunt.webp) · Démonstration 3D de six secondes réalisée avec les poses Java et les modèles du pack. Le cadrage, l’éclairage et la trajectoire du saut sont propres à cet aperçu.

Avec le pack actif, les neuf créatures articulées patrouillent le dos voûté. Un bruit entendu les fait tressaillir pendant 1,6 seconde. Elles poursuivent ensuite leur recherche jusqu’à avoir perdu la piste. Un contact visuel prend le dessus. Le Cracheur rejette la tête en arrière, le Bondisseur se ramasse puis tend les bras, le Briseur frappe l’obstacle et Némésis distingue son rugissement de sa frappe à deux mains. Ces gestes utilisent les six articulations existantes. L’IA fonctionne aussi avec l’apparence native.

Quand un Hurleur repère un survivant, il communique sa position à cet instant aux Errants et Sprinteurs proches. Il renouvelle l’appel quand il retrouve un joueur ou change de cible, avec un délai de deux secondes entre deux appels. Les cris et leurs renforts gardent leurs propres règles. Les alarmes attirent la meute vers l’appareil dès la première sonnerie, puis renouvellent la piste chaque seconde. Les infectés qui voient déjà un joueur gardent leur cible. Une piste transmise ne suffit pas pour engager un siège.

Le [rayon de coordination](../docs/ground-zero.md#coordination-de-la-meute) se règle en jeu ou dans `config.yml` avec `perception.pack-radius`. La durée de recherche après le dernier signal reste réglable avec `perception.investigate-seconds` (30 s par défaut).

## Sous la ville · alpha.30

Sur une ville neuve, deux commissariats, deux supermarchés et l’hôpital communiquent par des galeries de trois blocs de large. Cherche les bandes bleues dans les bâtiments publics et orange dans les réserves commerciales. Les cinq escaliers mènent à un sol à Y 55. Chaque sous-sol abrite un coffre de deux ou trois piles rares par défaut (`places.sublevel`). Les Rampants et les Traqueurs peuvent attendre dans les salles ou les galeries. Fouiller le rez-de-chaussée ne sécurise pas le sous-sol.

Le réseau est généré dans les nouveaux chunks. Une ville partiellement explorée peut présenter des tronçons séparés par de la roche. La rénovation de surface ne creuse pas dans les quartiers existants. Pour explorer le réseau complet sans toucher aux constructions, crée une ville sur une installation de test distincte.

Les coups des infectés et les explosions du scénario abîment les façades et les barricades. Les fissures restent visibles à proximité. Une vitre qui cède laisse une vraie ouverture. Les zones exclues, les bases dont toute l’équipe est absente, les conteneurs et les stations sont protégés. Les explosions ciblent uniquement les façades reconnues et les barricades enregistrées. Les coups et explosions partagent le plafond `siege.max-blocks-per-second`.

- Pour consolider un bloc fissuré, fais un clic droit avec des planches pour le bois, de la ferraille pour le métal, du verre pour une vitre ou des pierres (`cobblestone`) ou des briques pour la maçonnerie.
- Pour fermer une brèche, pose un bloc qui bloque le passage à l’emplacement détruit. La rénovation et la suspension du siège conservent les dégâts.
- Le serveur conserve l’état dans SQLite (`siege_damage`) par monde, génération et coordonnées. Si l’état des dégâts a changé, le [retour du terrain seul](../docs/ground-zero.md) est refusé pour Ground Zero. Utilise une sauvegarde complète pour retrouver ensemble le terrain et son état de jeu.

## Vagues de froid · alpha.29

La radio prévient 30 secondes avant la neige. Ouvre `/apoc froid` pour savoir si tu as le temps de traverser le quartier. Si la jauge atteint 100 %, tes dents claquent et les infectés peuvent t’entendre. Une pièce de cuir, un toit ou un feu de camp allumé à trois blocs suffisent pour te réchauffer. La laine étouffe tes pas, y compris sur ses marches et ses dalles.

Le panneau permet de [déclencher la vague et régler son rythme](../docs/ground-zero.md#vagues-de-froid). Les nouveaux campements et la chambre froide NEXUS fonctionnent dès 26.3. Les marcheurs givrés et les cristaux de glace nécessitent un serveur 26.4 natif.

## Les voix de la ligne 7 · alpha.28

Le dernier bus n’est jamais rentré au dépôt. À ton arrivée dans Ground Zero, clique sur **Radio · Ligne 7** ou ouvre **`/apoc radio`** depuis le chat. Le carnet de survie propose aussi cette mission facultative.

1. Choisis **Suivre la ligne**. La barre bleue indique le prochain arrêt, sa distance et sa direction. Les premières coordonnées apparaissent dans le chat. À moins de 64 blocs, des étincelles indiquent le cap.
2. Près de chaque poste, la barre passe au vert. À pied, reste **accroupi pendant 3 secondes** dans un rayon de 16 blocs pour capter un message. Si tu relâches la touche ou perds le signal, seul l’enregistrement en cours recommence.
3. Après les trois messages en ville, capte le dernier sur la place du terminus. Tu obtiens **150 points une fois par vie**, à dépenser avec `/apoc skills`. Tu peux relire toute l’histoire dans `/apoc radio`.

Les repères et les sons sont personnels. Coupe la radio avec `/apoc radio pause` et reprends avec `/apoc radio suivre`, y compris après une déconnexion ou un redémarrage. Les messages enregistrés restent liés à ta vie en cours. La mission s’appuie sur les commerces de la ville générée et ne place aucun bloc. Elle fonctionne sans objet, sans place libre dans l’inventaire et sans pack de ressources.

## Carnet de survie et appels radio

Ouvre **`/apoc carnet`** pour faire le point sur tes réserves, tes symptômes et les signaux du GPS. Le jeu continue pendant la lecture. Échap ferme le carnet.

Les appels en préparation s’annulent si le joueur quitte Ground Zero ou change de vie. Un appel de secours sans réponse libère sa place après 20 minutes, même loin des joueurs. Le plafond de trois largages simultanés vaut aussi pour les administrateurs. Si le terrain est occupé à l’atterrissage, la radio signale l’annulation. Le retrait d’une caisse expirée vérifie son identifiant pour préserver un coffre de remplacement.

Pour retrouver une cache, garde la carte en main. Une croix de particules apparaît à proximité du coffre sans modifier le sol. La cache peut se décaler sur un terrain libre et la carte suit sa position. Un autre coffre à proximité ou à un étage différent laisse la carte intacte.

Sur une copie de test, `rcon-cli apocalypse admin selftest` renvoie un bilan court avec les éventuels échecs. Les journaux Paper conservent le détail. Les contrôles de fouille et de réassort se font dans des tonneaux temporaires pour préserver le contenu des coffres de la ville. L’autotest complet manipule des blocs et des entités, il reste destiné à un monde de test.

## Cuisinier, soutes et éclairage — alpha.24

- **Cuisinier** : nouveau métier de survivant à secourir (comme l'ingénieur ou le scientifique). Une fois recruté, dépose dans son sac **2 pains et 2 pommes de terre cuites** ; son menu propose la recette « Ration » (4 rations en 45 s), à récupérer une seule fois dans son sac. Son infecté garde l'allure d'un fermier.
- Le coffre conserve le butin avec le véhicule. Depuis l’alpha.34, place-toi à l’arrière à main vide et fais un clic droit. Les [consignes de déchargement](#expéditions-en-véhicule--alpha34) s’appliquent aussi aux anciennes soutes.
- **Voix des infectés.** Le serveur mesure la distance entre chaque joueur et l’infecté, hauteur comprise. Il envoie les grognements à leur position réelle, à pleine puissance jusqu’à 3 blocs, à environ 14 % à 8 blocs et 5 % à 12 blocs. Dès 16 blocs, il ne les envoie plus. Les alertes d’attaque gardent leur portée de 24 blocs.
- **Cris d’ambiance.** Tu peux entendre un cri humain ou un infecté au loin. Ces sons privés sont espacés d’au moins 25 secondes. Ils ne déclenchent ni attaque ni renfort.
- **Icônes** : le billet (émeraude), le fragment de plan d'arsenal (teinture bleue) et le jetpack (élytre) ne se confondent plus avec la ferraille, le pansement et les tenues (cuir teint).
- **Éclairage public** : pendant une panne de quartier, les lanternes des rues du quartier s'éteignent pour les joueurs qui les voient, et se rallument avec le courant.

## Manuels et équipement

Les [cinq manuels et quatre équipements](../docs/ground-zero.md#manuels-et-équipement) sont disponibles sans reconstruction. Les nouveaux tirages de 34 tables et certaines éliminations créditées peuvent donner ces objets. La migration de contenu 20 ajoute les entrées absentes aux tables qui conservent au moins la moitié des références habituelles. Elle conserve les poids déjà définis. Les équipements et manuels se donnent aussi depuis le catalogue de Ground Zero.

Chaque manuel dans les 36 cases de l’inventaire, barre rapide comprise, ou en main secondaire donne **un rang passif**. Le jeu applique le bonus automatiquement et conserve le livre. Deux exemplaires de la même compétence donnent deux rangs. Les bonus de compétences différentes s’appliquent ensemble. Ils s’ajoutent aux achats même au-delà du plafond et apparaissent dans `/apoc skills`.

Le bonus cesse dès que tu retires le livre. Un manuel sur le curseur, dans un coffre ou dans un sac déposé reste inactif. Tu peux le transmettre à un coéquipier ou le récupérer dans ton sac après ta mort. La Vitalité augmente les PV maximum sans rendre de vie.

Le plugin compte chaque identifiant `manual_id` du PDC une seule fois. Les nouveaux bonus dépendent de l’inventaire et ne modifient ni les points disponibles ni le classement. Les rangs obtenus avant la mise à jour et enregistrés dans `read_manuals` restent acquis pour la vie en cours. Une copie restaurée d’un livre déjà consommé ne donne aucun bonus supplémentaire. Seuls les rangs achetés coûtent des points.

## Boutiques de vêtements · alpha.115

`/apoc gps habits` indique l’entrée de Fil de Nuit ou de La Friperie. Le métier à tisser d’origine vend [dix pièces renforcées](../docs/ground-zero.md#acheter-des-vêtements-renforcés). La commande est livrée sur confirmation, en échange de billets dans le sac. Les bonus, identifiants et restrictions des objets restent les mêmes. Les enchantements supplémentaires suivent la pièce dans les profils et les sacs. La vente nécessite l’économie, le courant et l’accès à l’atelier.

La migration de contenu 31 passe le stock gratuit standard de 2–4 à 5–8 piles par contenant. Les tenues d’éclaireur et de sauveteur quittent la table gratuite de ces boutiques. Leurs autres sources restent disponibles. Les tables personnalisées et les limites ajustées sont conservées. Les contenants déjà fouillés attendent leur réassort normal. Aucun changement de terrain.

## Bottes silencieuses · alpha.81

Équipe les **bottes silencieuses** à la place des bottes de rapidité pour marcher debout sans alerter les infectés. Cherche cette paire vert sombre en boutique de vêtements, au poste de garde ou dans une chambre. Le panneau la propose dans **Donner un objet** sous le nom **Bottes silencieuses** (`silent_boots`).

La jauge de discrétion et la carte des bruits tiennent compte de la paire portée. Les sons de pas du client Minecraft restent possibles. Le sprint, les tirs et la fouille restent audibles pour les infectés. Ils peuvent toujours te voir et suivre une piste antérieure.

La migration du contenu vers la version 24 complète les tables de butin compatibles. Les bottes peuvent apparaître dès la prochaine fouille ou au réassort habituel, sans reconstruction de la ville. Un tirage supplémentaire depuis l’alpha.110 augmente les chances [en boutique, aux postes de garde, dans les chambres et sur le Résonant](../docs/ground-zero.md#marcher-en-bottes-silencieuses). Il respecte les exclusions des tables locales.

## Bars et restaurants · alpha.80

Chaque lot de bar offre 4 à 6 tirages dont au moins une boisson. Au restaurant, les 5 à 7 tirages comprennent au moins un plat chaud. Les lots s’adaptent aux cases libres. La bière (`beer`) est la plus fréquente, devant la vodka (`vodka`) et le whisky (`whisky`). Les trois bouteilles se trouvent dans les deux lieux, par piles de quatre au maximum.

Maintiens le clic droit pendant 1,6 seconde pour boire. Relâcher avant la fin conserve la bouteille. Le jeu rend une fiole vide et applique **Nausée I pendant 60 secondes**. Une nouvelle bouteille relance les 1 200 ticks sans cumul. Le lait peut dissiper l’effet. La jauge de soif reste inchangée. L’alcool médical (`alcohol`) reste réservé aux recettes.

La migration du contenu vers la version 23 s’applique aux tables existantes lors du démarrage. Elle conserve les réglages personnalisés et le réassort de 25 minutes. Les lots déjà ouverts changent à leur prochaine échéance. La ville reste en place.

## Armes dans les logements · alpha.91

Fouille le **coffre de la chambre** des pavillons, maisons en rangée et fermettes, ou le coffre principal des cabanes. À la première fouille puis à chaque réassort, tu as **80 % de chances de trouver une arme**. Les armes à feu contiennent déjà 30 à 100 balles.

| Arme | Maison, cabane ou fermette | Chambre d’appartement sans bonus rare |
| --- | ---: | ---: |
| Pistolet de fortune | 30 % | 15 % |
| Fusil à pompe | 20 % | 10 % |
| Mitraillette | 10 % | 5 % |
| Lame de récupération | 10 % | 5 % |
| Massue renforcée | 10 % | 5 % |

Dans les immeubles, le tirage rare de l’étage garde la priorité pour chaque coffre de chambre. Le tirage d’arme de la chambre ne s’applique ni aux tonneaux, ni aux caves, ni aux granges.

Le plan désigne un seul coffre par maison, même sur une carte existante. Le tirage réserve une case pour l’arme et conserve la spécialité du lieu. Si moins de deux cases sont disponibles, la spécialité reste prioritaire. Les coffres déjà fouillés attendent leur prochain réassort. La mise à jour ne nécessite aucune reconstruction.

## Réassort et butin par lieu · alpha.70

Chaque coffre ou tonneau de fouille a son propre délai de **25 minutes de scénario actif** à partir du dernier tirage. Le premier accès après l’échéance renouvelle le butin pour tous. Si tu gardes le coffre ouvert, le nouveau lot apparaît dans la seconde qui suit l’échéance. Le jeu remplace les piles intactes et conserve les objets déplacés ou déposés. Les coffres des joueurs, les réserves converties en stockage, les largages et les trésors uniques suivent leurs propres règles.

Avec les tables par défaut, chaque nouveau lot contient au moins un objet typique du lieu. Cherche des billets à la banque, un ressort, un jerrican ou un kit de réparation au garage et des soins à la pharmacie. Le [guide de fouille](../docs/ground-zero.md#où-fouiller-dans-les-nouveaux-quartiers) détaille les autres lieux.

Depuis l’alpha.91, le jeu compare les objets des nouveaux lots à leur copie enregistrée. Un redémarrage de Paper peut modifier l’ordre des données d’un objet intact. Pour les anciennes réserves dont il ne reste qu’une empreinte, le jeu conserve tout objet qu’il ne reconnaît plus. Si une telle réserve reste bloquée après 25 minutes, récupère son contenu et rouvre-la vide.

La migration de contenu 19 remplace le délai de référence de 60 minutes par 25 (`search.refill-minutes`) et conserve les autres valeurs personnalisées. Chaque liste `places.<lieu>.specialties` désigne des entrées de la table `loot` du lieu. Les poids et les quantités de ces entrées restent applicables.

## Arsenal, trésors et tenues — alpha.22

- **Fragments et plan d'arsenal** : une nouvelle famille de fragments (« Fragment de plan d'arsenal », trouvés surtout dans les postes de police, casernes, entrepôts et garages) ; trois de la même famille s'assemblent (clic droit) en un « Plan d'arsenal » qui guide vers une cache marquée de béton bleu, riche en armes et en munitions (au moins une arme et deux boîtes de cartouches). Mélanger des fragments de trésor et d'arsenal ne valide aucune recette.
- **Cartes au trésor** : la cache contient toujours une tourelle laser, **60 $**, une pièce d'équipement rare (jetpack ou armure de diamant) et de bons objets, **jamais de nourriture ni de boisson** (pomme dorée retirée). Seul le coffre portant la marque de la carte la valide : un coffre voisin ne compte pas.
- **Tenues** (au torse, bonus chiffré tant qu'elles sont portées, sans cumul) : patrouille +4 PV max, manutentionnaire +2 dégâts de mêlée, éclaireur +12 % de vitesse de marche et de sprint, sauveteur nage +60 % et +4 s de souffle. Trouvables à l'hôpital, au commissariat, en entrepôt, dans les garages, fermes et casernes.

## Économie de survie — alpha.21

- **Billets** : l'argent est un objet physique (« Billet », pile de 64). On en trouve en fouillant (maisons, commerces, stations, postes de police, armureries, largages...), en prime de sauvetage (+25 $ la première fois qu'un survivant te rejoint) et il reste dans le sac de mort. Trajet de référence simulé par les tests : quatre maisons rapportent en moyenne plus de 20 $, de quoi payer une ration (6 $) **ou** les litres du retour en voiture (environ 10 $) dans plus de 9 sorties sur 10.
- **Distributeurs de rue**. Les stocks sont partagés. Chaque machine rouge reçoit par défaut cinq rations et cinq bouteilles. Les machines or et violettes reçoivent un exemplaire de chaque article affiché. Le premier accès après 60 minutes réelles déclenche le réassort. Une offre périmée ou déjà vendue, un solde insuffisant et un inventaire plein ne coûtent rien.
- **Pompes** des stations-service : en voiture, le menu s'ouvre une seule fois à l'arrivée (jusqu'à ce que tu repartes) avec prix du litre (2 $), litres actuels, maximum du modèle et total ; on choisit la quantité (+/- 1, +/- 5, Plein) puis on confirme. À pied, clic droit sur la pompe avec un jerrican : même menu, limité à la place restante du bidon (18/20 L : 2 L).
- **Pannes de quartier** : toutes les ~40 min, un quartier (une case de 48 blocs de la ville) perd le courant pendant 12 min : pompes, distributeurs et groupes affichent « HORS TENSION » et refusent toute vente sans débit. Le **groupe électrogène** orange du quartier repart avec 5 L d'un jerrican (clic droit), pour tout le monde. Siphonner une voiture reste possible. `/apocalypse admin outage <joueur> [minutes|stop]` provoque ou arrête une panne.
- **Chiens** : un véhicule qui touche un chien (assis ou en mouvement, marche avant ou arrière, quel que soit le conducteur) le pousse sur un bloc libre à côté, sans lui retirer de vie.
- Réglages dans le panneau, groupe « Économie » : prix, prime, fréquence et durée des pannes.

## Chiens, 4x4 et jetpack — alpha.19 et alpha.20

- **Jetpack (alpha.20)** : une caisse de largage sur cinq en contient un. Porte-le sur le torse ; en l'air, maintiens **Saut** pour monter. Il brûle l'essence d'un jerrican de ton inventaire (50 s de poussée pour 20 L à l’origine, 2 min 30 s depuis l’alpha.45) et laisse une descente ralentie pour atterrir. Très bruyant : les infectés l'entendent à près de 50 blocs.
- **Chiens de compagnie** : de temps en temps, un chien errant apparaît dans les rues à une vingtaine de blocs de toi. Donne-lui de la viande (crue ou cuite, même de la chair putréfiée) ou un os : au bout de quelques bouchées il t'adopte. Il te suit, attaque les infectés à moins de 12 blocs, et les infectés ne l'attaquent jamais (ni ne le contaminent). Clic droit : il reste à cet endroit ; clic droit à nouveau : il te suit.
- **4x4** : un véhicule garé sur six (hors camionnettes), 4 places, abrite comme une voiture, roule à pleine vitesse hors des routes et franchit des marches d'un bloc et demi, comme un cheval. Les rues déjà visitées en reçoivent à leur prochain chargement.
- **Bestiaire du panneau** : chaque infecté a désormais son portrait, y compris l'errant, le poursuivant, le sprinteur, le hurleur, le loup, la bête infectée, le Némésis et le Souriant.

## Historique des versions antérieures

Les descriptions et tableaux qui suivent retracent les précédentes versions jusqu’aux procédures de jeu. Le [réveil en maison](#réveil-en-maison) remplace le refuge, les largages de joueurs, les kits et les radars décrits dans cet historique.

## Radar net, motos, discrétion — alpha.18

- **Radar plus net** (pack 1.5.0) : flèches, « N », points et ta propre flèche sont dessinés trois fois plus finement que la carte. Les flèches vers les autres joueurs (**violet**) et vers les caisses (blanc) sont **à l'extérieur du cercle**, le « N » aussi. Points : joueurs connectés en violet, **survivants à sauver en bleu**, infectés en rouge, boss en rose, caisses en blanc. Sous la jauge, en vert pâle : **ping et temps de jeu** de la session (le serveur ne peut pas connaître les FPS du client).
- **Motos réparées pour de bon** : garées, elles étaient entourées de blocs invisibles qui cachaient leur zone de clic ; on ne pouvait pas monter dessus. Elles ne sont plus solides à l'arrêt, et les motos collées à une camionnette sont reculées.
- **Voiture bloquée** : un joueur debout à côté des portières immobilisait la voiture ; seul ce qui se trouve devant (ou derrière en marche arrière) l'arrête maintenant. Clic droit avec un jerrican sur un véhicule plein (ou avec un jerrican vide) : on monte au lieu d'être bloqué dehors.
- **Sac de mort : 10 minutes** au lieu de 5 pour revenir chercher ses affaires.
- **Discrétion** : les infectés ne remarquent un survivant silencieux que devant eux (champ de vision de 130°) ; on les entend marcher et courir, jamais accroupi. Hors de vue et sans bruit pendant 30 s, ils abandonnent et repartent ailleurs.
- **Double-clic** sur un objet d'un coffre ou d'un conteneur : il va directement dans l'inventaire.
- **Torche en main** (ou lanterne, dans l'une ou l'autre main) : elle éclaire autour de toi, mais dans le noir les infectés te voient aussi.

## Radar GPS, discrétion et camionnettes — alpha.16

- **Radar GPS** (pack 1.4.0) : la carte en main disparaît (elle est retirée des inventaires). En haut à droite, un radar rond, au pixel près, tourne avec toi : **le haut est la direction où tu regardes**, un « N » rouge sur le bord indique le nord. Il couvre **128 blocs** autour de toi : relief, routes, toits, eau et arbres en couleur ; infectés en rouge (boss en rose), survivants en bleu, coffres de fouille pas encore ouverts en vert, caisses en blanc. Des **flèches sur le bord** pointent vers chaque survivant connecté à Ground Zero et vers les caisses hors de portée ; sous le radar, **chrono et distance** de la caisse la plus proche.
- **Jauge de repérage** sous le radar : vide quand aucun infecté ne t'a remarqué, verte puis orange puis rouge quand ils sont nombreux à te voir ou à fouiller l'endroit où ils t'ont entendu. Pleine : cache-toi. Sans le pack, la même jauge s'affiche en barre de boss.
- **Largages** : plus de barre permanente ; seul le message radio s'affiche quand la caisse tombe (puis le radar donne la direction).
- **Eau en bleu** : avec le pack, la barre d'hydratation est bleue et sans chiffre vert ; le pack est retiré en quittant Ground Zero, la barre d'expérience redevient verte ailleurs.
- **À l'abri en voiture** : dans une voiture ou une camionnette, seuls le briseur, l'abomination et le Némésis peuvent encore te blesser. La moto ne protège pas.
- **Camionnettes** : une place de stationnement sur quatre, 4 places (2 dans une voiture). Le premier monté conduit. Plus lente, gros réservoir, consomme plus. Dans les rues déjà visitées, une voiture garée sur quatre devient une camionnette au prochain chargement.
- **Motos corrigées** : la détection des obstacles utilisait le gabarit d'une voiture, une moto garée derrière une voiture restait bloquée. Les autotests conduisent désormais voiture, moto et camionnette jusqu'au mur.
- **Plus d'essence (alpha.17)** : voitures et camionnettes garées contiennent deux fois plus d'essence (4 à 28 L), celles déjà garées voient leur réservoir doublé une fois, et elles consomment deux fois moins (camionnette : 0,7 fois la consommation de base). Les motos ne changent pas.

## Survie étendue — alpha.15

**Ils sont plus nombreux.** Densité ×3,5 (au lieu de ×2,5), plafond de 200 infectés, 4 renforts par passage ; réglable sur le site (Ground Zero → Règles). Discrétion : **20 secondes** sans être vu ni entendu et ils passent leur chemin ; la marche s’entend à 8 blocs, la course à **32 blocs**. Seules les anciennes valeurs de référence sont remplacées : un réglage personnalisé reste tel quel.

| Nouveauté | Comment ça marche |
|---|---|
| Munitions | Pistolet, fusil à pompe et mitraillette partagent les **balles** ; le lance-roquettes utilise des **roquettes**. Une arme trouvée contient 30 à 100 balles (5 à 20 roquettes). **F** recharge depuis l’inventaire (100 balles ou 20 roquettes au plus). Balles surtout à la police, à l’armurerie et aux barrages militaires. Les armes déjà possédées reçoivent une fois leur chargement ; les anciens lance-roquettes gardent leurs tirs restants. |
| Portée ×2 | Pistolet 80 blocs, fusil à pompe 36, mitraillette 64, lance-roquettes 192. |
| Soif | La barre d’expérience devient la jauge d’hydratation (100 = désaltéré). Elle se vide en ~35 min de jeu (environ trois vagues), plus vite en courant. L’eau scellée et l’eau du robinet rendent 50 points, jusqu’à 100 %. En ville avec économie active, le lait et l’eau puisée en pleine nature, même purifiée, remontent la jauge jusqu’à 35 % maximum. La lenteur commence sous 25 %, la faiblesse sous 10 % et les dégâts à sec. |
| Lit | Clic droit sur un lit de Ground Zero : ta prochaine vie commence à côté, s’il est encore debout. On ne dort pas (le cycle jour/nuit continue). |
| Réveil et minuteur | Leurres à lancer. Accroupi + clic droit pour régler le délai (réveil : 30 s à 5 min, très fort ; minuteur : 10 s à 1 min, tic-tac puis sonnerie). Ils se ramassent ensuite. Trouvés dans les maisons et magasins. |
| Ravitaillement | Toutes les 5 à 15 minutes de jeu, message radio militaire et caisse parachutée à 60–150 blocs d’un survivant : **carré blanc** sur la carte du site, barre blanche et chrono dans le jeu. **10 minutes** pour l’ouvrir, sinon elle disparaît. |
| Némésis | Il apparaît entre 80 et 120 blocs, suit les bruits et peut briser les portes en bois et les barricades légères. Sa résistance dépend de la dernière rencontre. Il reste capable de tuer en un coup. |
| Le Souriant | Nouvel infecté lent à la tête énorme et au sourire diabolique : la nuit, on ne voit presque que son sourire lumineux (sans pack : une tête de citrouille flottante). Sa frappe progresse avec la vague et ignore l’armure. |
| Hurleurs | Trois cris : appel de renforts, alerte qui porte deux fois plus loin et avance le prochain pic, cri strident qui assombrit la vue et ralentit les survivants proches. |
| Survivants | Un appel au talkie toutes les ~15 min : un survivant attend à 40–90 blocs (4 au plus par joueur). Clic droit pour le recruter, puis clic droit pour ses missions. **Ingénieur** : fabrique une arme, des balles ou des roquettes avec ce que tu déposes dans son sac (45 s). **Scientifique** : antidote ou bandages. **Garde** : se poste où tu es et tire sur les infectés avec l’arme de la 1re case de son sac (balles prises dans son sac). **Explorateur** : part 5 minutes et ramène du matériel (risque de morsure ou de disparition). « Me suivre / Rester ici », « Renvoyer ». Un survivant **mordu** (40 % le sont déjà à l’appel) refuse toute mission : soigne-le avec un antidote dans les 5 minutes, sinon il devient un infecté vêtu de son métier. Il peut aussi mourir. |
| Infectés de métier | Des errants et poursuivants portent la tenue d’ingénieur, de scientifique, de garde ou d’explorateur. |
| Cartes au trésor | Trois **fragments** (fouilles) forment une carte : tiens-la en main pour la direction et la distance. La cache, marquée d’un X rouge à la campagne, contient un **canon Aurore** (blanc, 85 %) ou **Pulsar** (violet, 15 %), et un gros butin. |
| Chevaux | Sellés, dans les bois hors de la ville : monte et pars. Un cheval mordu meurt après une courte agonie, il ne se transforme jamais. |
| Motos | Une place de stationnement sur cinq a une moto derrière la voiture : 2 places, 25 % plus rapide, petit réservoir, frugale. Jerricans pleins dans les maisons, garages et stations-service. |
| Prison, bunkers, caves | Une **prison** au nord-ouest de la ville (armurerie : armes, munitions, armures), cinq **bunkers** cachés à la campagne (trappe en fer, armurerie, lits) et des **caves** sous un tiers des maisons (trappe dans le sol). Construits une fois, à l’approche d’un survivant, sans régénérer le monde. |
| Police | Plus d’armures (mailles, fer) et beaucoup de balles. |
| Radar en haut à droite | Avec le pack : mini-carte colorée en haut à droite de l’écran, nord en haut. Infectés en points rouges, survivants en bleu, coffres de fouille pas encore ouverts en vert. Sans le pack, le sonar en main reste disponible. |
| Bestiaire plus détaillé | Côtes, colonne vertébrale, mâchoires, vêtements déchirés, sang et yeux lumineux sur les mutants ; textures retravaillées. |

Administration : `/apocalypse admin nemesis|drop|survivor <joueur>`, `/apocalypse admin site [id]`, et les mêmes boutons sur la fiche d’un survivant du site. Nouveaux réglages dans **Règles → Survie** (soif, lit, largages, Némésis, survivants) et **Faune** (chevaux). La migration de contenu 8 sauvegarde `config.yml`, ajoute les nouveaux butins, recettes (roquette) et infectés, sans toucher aux réglages personnalisés. Le pack passe en **1.3.0** (~340 Ko) : nouveaux modèles, sons (rugissement du Némésis, rire du Souriant), skins des survivants, police du radar.

À vérifier avec un client Minecraft : rendu du radar (position selon la taille de l’interface), skins des survivants, sourire du Souriant la nuit. Les autotests serveur couvrent Némésis (résistance, charge et navigation sonore), les caisses, les survivants (sac, morsure, transformation) et les munitions.

## Sens de marche des mutants — alpha.14

Le rendu compense le demi-tour ajouté par le client Minecraft aux entités d’affichage d’objets. La correction porte sur le maillage, sans retourner les pivots ni modifier la marche, les collisions ou les vitesses. Les tests incluent désormais cette étape du client 26.3, dans les quatre directions et pour les six articulations. Le pack reste inchangé.

## Bestiaire articulé et rencontres — alpha.13

**Ground Zero → Bestiaire** permet de choisir chaque infecté, voir sa silhouette et modifier sa vie, ses dégâts, sa vitesse, son armure, sa taille, sa force contre les murs, son risque de morsure, sa fréquence et ses capacités spéciales. Les attributs changent sur les créatures déjà présentes, sans les soigner : la proportion de vie restante est conservée. Fréquence et plafond concernent les prochaines apparitions ; une fréquence de 0 désactive les apparitions du type.

Les mutants articulés possèdent six parties articulées, tournent de face selon leur mouvement réel et adaptent la cadence de marche/course à leur déplacement. Les préparations d’attaque animent aussi le corps et les bras. Le rendu est borné à 16 créatures / 96 pièces près des joueurs et s’arrête sans spectateur. Le pack 1.12.0 pèse environ 1 Mo.

Les apparitions ordinaires ont lieu **à plus de 100 et moins de 200 blocs**, avec un réglage par défaut de 110–190 blocs et vérification de la distance à tous les joueurs. Les infectés sont retirés si aucun joueur du monde n’est à 200 blocs ou moins, même si les apparitions sont désactivées. Trois groupes d’approche et 36 chunks maximum ; au plus un groupe intérieur en attente. Le plafond par défaut passe à 120, densité 2,5, trois renforts par passage. Les plafonds personnalisés sont préservés.

Dans les égouts, une patrouille compte jusqu’à trois Sprinteurs et Poursuivants selon le secteur et la menace. Elle suit un axe fixe et cède la poursuite à la vue et à l’ouïe normales au premier contact. Sa vitesse de base est multipliée par 1,8 et plafonnée à 0,60. Ce bonus cesse en quittant les égouts. Un même survivant peut provoquer un départ toutes les 30 secondes de jeu actif. Les départs tiennent compte de six places au maximum dans les égouts à 200 blocs, des plafonds du serveur et des réservations de chunks. Désactiver les apparitions ou régler `indoor-chance` à zéro suspend les départs.

Les réserves des chambres de pompage se déploient à la visite dans les secteurs chargés et intacts. Les stocks existants gardent leur prochaine échéance. Le [guide des égouts](../docs/ground-zero.md#traverser-la-ville-par-les-égouts) détaille les lots et le réassort.

Certains **bâtiments abandonnés générés** peuvent abriter des infectés : 35 % des bâtiments sont éligibles, et 30 % des préparations cherchent un intérieur. Une visite laisse une marque persistante dans le chunk ; les pièces visitées et les bases revendiquées ne sont pas repeuplées. Les quartiers de `renovation-exclusions.json` sont aussi protégés. Les hôpitaux et les maisons construites par les joueurs sont exclus. Un fichier de protection invalide suspend les rencontres intérieures.

Les armes à feu donnent un recul de visée différent : faible sur la mitraillette, modéré au pistolet, fort au fusil à pompe et au lance-roquettes. S’accroupir le réduit. Rotation relative de caméra, sans déplacement ni retour forcé de la souris ; aucun recul ni usure supplémentaire quand le tir est refusé.

La migration de contenu 7 sauvegarde la configuration, applique l’anneau 110–190 / nettoyage 200 et relève les anciens plafonds standard. L’autotest Paper vérifie les six articulations, les quatre orientations, une vraie modification d’attributs à chaud, la conservation de vie et le verrouillage d’une pièce visitée. Le rendu visuel complet et le ressenti du recul doivent aussi être essayés avec un client 26.3.

## Arsenal en 3D et lance-roquettes — alpha.12

Le pistolet, le fusil à pompe et la mitraillette ont des modèles originaux reconnaissables en main, dans l’inventaire et au sol, avec leurs sons et leurs aperçus dans le panneau. Les armes déjà possédées reçoivent leur nouvelle apparence sans changer leur identité ni leur usure. Le pack facultatif commun passe à environ **150 Ko**, sans mod.

Le **lance-roquettes** devient l’arme de zone la plus puissante : projectile visible jusqu’à 96 blocs, impact arrêté par les obstacles, explosion de 6 blocs et 80 dégâts maximum avant distance, murs et protections. Les règles de PvP et du refuge s’appliquent ; attention aux tirs trop proches. Les dégâts de siège s’appliquent aux façades et aux barricades. Les inventaires restent protégés.

Chaque lanceur contient **10 tirs au total**, avec compteur et barre d’usure. Le dixième tir épuise l’arme. Ni recharge ni réparation, et le compteur persiste avec l’objet. Deux secondes entre les tirs, huit projectiles simultanés maximum ; le vol cesse si le tireur quitte la partie ou si la trajectoire sort des chunks chargés.

Fabrication à l’atelier mécanique : **8 pièces d’arme, 16 ferrailles, 6 charges propulsives, 4 ressorts, 4 rubans**. Également très rare dans le butin militaire et du laboratoire ; jamais dans un kit de départ. `/apocalypse recipes rocket_launcher` affiche la recette. Le catalogue administrateur Ground Zero permet aussi de le donner.

Panneau : **Ground Zero → Règles → L’arsenal de survie**, ou sélectionne un survivant pour choisir l’arme dans le catalogue. Sans le pack, les armes gardent un objet de repli nommé et leur fonctionnement ; le papier ordinaire conserve son apparence.

Le test `/apocalypse admin rocket-selftest`, réservé à un scénario vide, vérifie le vol réel, l’arrêt sur un mur, les dégâts, la conservation d’un coffre et de ses diamants, le plafond et le nettoyage des projectiles. Les tests d’objets vérifient aussi la limite de dix tirs après sérialisation et la conservation des anciennes armes. Le rendu en main reste à vérifier avec un client Minecraft.

## Bâtiments, sonar et bestiaire — alpha.11

**La ville devient praticable.** Entrées des maisons étroites dégagées, portes cohérentes et approches reliées à la rue. La rénovation vérifie les accès aux pièces, lits, escaliers et coffres avant modification. Les inventaires, blocs personnalisés et bases revendiquées sont conservés ; un bâtiment dont un ajout bloque le passage est ignoré. Aucune régénération du monde.

Pour préserver un quartier, crée `plugins/DuckCatApocalypse/renovation-exclusions.json` :

```json
{"version":1,"areas":[{"world":"ground_zero","label":"Mon quartier","minX":0,"maxX":95,"minZ":0,"maxZ":95}]}
```

Toutes les hauteurs sont couvertes, bornes incluses. Les bâtiments dont l’approche touche la zone sont entièrement exclus. Un fichier de protection invalide bloque la rénovation. Le panneau Maintenance affiche les exclusions. La rénovation avance si le monde est vide ou si tous les joueurs restent dans les quartiers préservés. Elle se met en pause dès qu’un joueur se trouve ailleurs.

**Repère le danger avant le contact.** Sonar de **100 blocs** dans Minecraft et sur le site. Accroupi + clic droit : zoom 50 / 100 blocs. Points bleus extérieurs : direction des joueurs éloignés. Actualisation native toutes les 500 ms, web toutes les 5 s ; aucun chargement de chunk par le radar.

**Ils arrivent de loin.** À l’exception de Némésis, chaque apparition automatique, animal infecté, renfort et membre d’une horde reste à **plus de 100 blocs horizontalement de tous les joueurs** et à moins de 200 blocs d’au moins un joueur. Préparation asynchrone, trois groupes d’approche et 36 chunks simultanés au maximum ; journal d’appartenance et nettoyage à l’arrêt. Les infectés approchent le lieu initial sans suivre les coordonnées d’un joueur caché. L’approche expire après deux minutes ; les plafonds incluent les réservations. Les hordes annoncent une préparation, pas un nombre déjà apparu.

| Infecté | Comment réagir |
|---|---|
| Cracheur d’acide | Charge verte, crachat à vue jusqu’à 20 blocs, flaque de 3 s. Frapper pendant la préparation l’interrompt. |
| Bondisseur | Élan avant un saut physique de plus de 3 blocs ; récupération de 7 s. |
| Rampant | Collision native de moins d’un bloc. Surveille les passages bas. |
| Traqueur décharné | Approche silencieuse, cri avant une courte accélération, puis récupération. |
| Boursouflé | Nuage toxique de 4 s sur 3 blocs autour du corps après élimination. Recule ! |
| Briseur | Force de siège doublée (14 → 28 par défaut), sans doubler ses dégâts directs. |

Acide et nuages respectent le refuge, les protections d’arrivée, les joueurs hors scénario, les modes créatif/spectateur et les murs. Aucun bloc, inventaire ou animal sain n’est abîmé. Plafonds de 12 projectiles et 12 zones actives ; dégâts toxiques limités à une application par joueur et par seconde.

**Pack original facultatif (~150 Ko).** Sept modèles et onze sons, sans mod. L’installation HTTPS prépare son URL portable. Le client peut refuser ; les créatures restent natives avec les mêmes statistiques. Si un joueur présent n’a pas chargé le pack, l’apparence native est conservée pour tous. Au plus 16 modèles de six pièces sont animés près des joueurs. Les autres packs du serveur restent chargés.

`/apocalypse admin horror-selftest` vérifie les vrais crachats, murs, sauts, rigs et locations de chunks dans un scénario vide. Résultat : `horror-selftest.json`. Le rendu final et l’acceptation du pack demandent aussi une vérification avec un client Minecraft.

La migration vers le contenu 5 sauvegarde `config.yml`, relève les distances, double une seule fois la force de siège et ajoute les profils rares. Les autres règles et poids existants restent conservés ; un poids 0 désactive un profil.

## Apparitions extérieures — alpha.10

Le filtre des apparitions extérieures reste strict : les intérieurs des bâtiments sont exclus, même après une modification de leur toit. Un toit ajouté par les joueurs bloque aussi les apparitions dessous et sur le toit dans le monde généré Ground Zero. Le même filtre s'applique aux apparitions ordinaires, animaux infectés du directeur, renforts des hurleurs et à chaque membre d'une horde. Les infectés déjà présents peuvent toujours entrer en marchant ou en enfonçant les obstacles.

Depuis alpha.13, `spawning.indoor-chance` active séparément les rencontres limitées aux bâtiments abandonnés ; le filtre extérieur continue de protéger les toits et les constructions personnelles. Contrôles bornés aux chunks chargés et aux essais existants, sans recherche de pièces ni balayage de bâtiments en arrière-plan.

## Coffres de loot utilisables — alpha.9

Les coffres et tonneaux de fouille acceptent les dépôts, glisser-déposer, Maj+clic et entonnoirs. Tu peux les casser : Minecraft fait tomber leur contenu. Un coffre non encore ouvert reçoit son butin une seule fois avant la casse. Les coffres doubles gardent des marqueurs séparés par moitié ; une extension posée par un joueur ne génère pas de loot.

Le [réassort](#réassort-et-butin-par-lieu--alpha70) fonctionne même si tu restes dans le quartier. Tes dépôts restent en place.

## Discrétion et recherche — alpha.8

Les infectés entendent les pas à **8 blocs en marchant** et **32 blocs en courant** sur sol dur avec les réglages par défaut. Dans l’herbe ou sur le sable, ces distances passent à **4 et 16 blocs**. Tape `/apoc gps bruit` pour les vérifier. Rester accroupi, tourner la caméra ou maintenir Sprint sans avancer ne fait pas de bruit.

Le terrain ne change rien aux autres bruits. Les infectés peuvent entendre un bloc cassé à 12 blocs, un bloc posé à 8 et du verre brisé à 16. Ils enquêtent aussi sur les coffres, les combats, les tirs et les moteurs.

**Écoute la poignée.** Après t’avoir vu, les Errants, Poursuivants, Sprinteurs et Hurleurs adultes savent ouvrir une porte en bois, même en tenue civile. Le Marcheur givré en est également capable quand il est présent. Le clic te laisse une seconde pour sortir de leur champ de vision. La porte reste ouverte et le reste de la meute peut suivre. Un bruit seul ne suffit pas à déclencher le geste. Si l’infecté perd ta piste avant l’ouverture, il lâche la poignée.

Les enfants infectés, les animaux et les mutants n’actionnent jamais les poignées. Les portes en métal, alimentées par la redstone, endommagées ou situées dans une base revendiquée échappent à ce geste. Les sièges restent possibles selon les protections habituelles. Désactiver les sièges coupe aussi l’ouverture par les infectés.

Une fois à couvert, change de pièce en silence. Les infectés cherchent **ta dernière position vue ou entendue**. Avec les réglages par défaut, un Errant se souvient de toi pendant 6 secondes, un Sprinteur pendant 8 et un Poursuivant pendant 15. S’ils inspectent un emplacement vide, ils abandonnent cette piste au bout de deux secondes. Leurs propres coups et cris ne prolongent pas la poursuite.

Les conteneurs, les postes de fabrication, le terrain naturel et les bases dont tous les membres sont absents conservent leurs protections. Dans Ground Zero → Règles → **Discrétion**, tu peux régler les portées et la durée maximale de recherche. Cette durée borne la mémoire propre à chaque espèce.

## Mini-arbalète automatique — alpha.7

Fabrique-la à l'**atelier mécanique** : **1 arbalète Minecraft, 6 ferrailles, 2 ressorts et 4 planches**. Le catalogue `/apocalypse recipes auto_turret` affiche les ingrédients et le poste de fabrication. L'objet est également disponible dans le catalogue du panneau Ground Zero.

Pose-la sur un sol solide avec un bloc libre au-dessus. Son arbalète visible s'oriente vers l'infecté le plus proche à **8 blocs**, avec un véritable carreau toutes les **1,25 seconde**, sans munitions à recharger. Les murs bloquent les tirs. Les joueurs et les animaux sains ne sont jamais blessés par ses carreaux. Un tir inflige 4 points de dégâts avant armure.

**Clic droit à main vide** pour activer ou mettre en pause. Le propriétaire, son équipe ou un administrateur peuvent la casser pour récupérer l'objet ; la pause et le propriétaire sont conservés au rechargement du chunk et après relance. Quatre bases maximum par zone de 16 × 16 blocs. Ciblage borné par lots et aucun chargement de chunk pour surveiller les alentours.

Le test Paper asynchrone `/apocalypse admin turret-selftest` est réservé à un scénario vide : tirs réels, mur, cible hors portée, animal sain, pause et réindexation sans doublon. Il mesure aussi la cadence et les impacts des deux lasers face à deux Némésis placés à exactement 20 blocs. Il restaure son terrain et publie son résultat dans `turret-selftest.json`. Exécuter uniquement sur une copie jetable.

## Mise à jour survie — alpha.6

- **Carte → touche le sol → Me téléporter ici** : le compte web déplace son personnage après confirmation et vérification du sol. Chargement asynchrone ; inventaire, vie et progression conservés.
- **Un départ équipé** : chaque nouvelle vie reçoit une arme de mêlée aléatoire, 4–6 aliments, 2 bandages, 8 torches, une pioche et des provisions aléatoires. Une reconnexion ne redonne pas le kit. Les vies existantes reçoivent ce kit une seule fois.
- **Fouille plus généreuse** : 5–9 piles dans les maisons et boutiques, 7–12 au supermarché, 4–8 à la police et à l'entrepôt lorsque les anciens réglages par défaut étaient utilisés. Les anciens conteneurs de fouille reçoivent une seule fois 3 piles supplémentaires dans leurs emplacements libres. Les coffres des joueurs sont exclus.
- **Usure des armes à feu.** Le pistolet, le fusil à pompe et la mitraillette perdent un point de durabilité par tir, même pour une gerbe complète. Répare ton arme à l’atelier avant qu’elle casse.
- **Sonar personnel** : carte en seconde main (F), cercle de 100 blocs orienté selon le regard. Survivants en bleu, infectés et joueurs mordus proches en rouge ; joueurs lointains sur l'anneau extérieur bleu. `/apocalypse radar` récupère une carte perdue. Sur le panneau, sélectionne un survivant pour son sonar (positions toutes les 5 secondes).
- **Maisons et magasins** : pièces meublées, cuisines, salles de bain, escaliers d'immeuble et rayons contenant du stock à prendre au clic droit. Les nouvelles zones utilisent ces modèles dès leur génération.
- **Rénovation de l'existant** : Ground Zero → Maintenance. Zone limitée et scénario vide ; préparation asynchrone des chunks déjà générés seulement. Pause tant qu'un joueur est dans ce monde. Seuls les blocs encore identiques au modèle d'origine sont remplacés ; conteneurs, ajouts et bases revendiquées conservés. Un ancien coffre peut donc rester à son emplacement d'origine.

La conversion des anciens tronçons de rue utilise une file bornée qui accepte les chargements de chunks déclenchés pendant une conversion, sans invalider son parcours.

La migration copie `config.yml`, ajoute les recettes et conserve les autres réglages personnalisés. Les tests Paper vérifient le kit, le radar contextuel, les plans dans quatre orientations, les rayons, les tirs bloqués par un mur, les arrivées sûres et la conservation d'un ajout et du contenu d'un coffre. La sensation de tir automatique et le rendu de la carte en seconde main restent à confirmer avec un client Minecraft.

## Ce que contient J5

| Fonction | État | Vérification |
|---|---|---|
| Équipes : création, invitation cliquable (2 min), acceptation/refus, départ (le chef passe la main), retrait par le chef, dissolution, liste avec l'état de chacun ; 4 membres au plus ; propriété par UUID ; la mort ne retire pas de l'équipe | Implémenté | Tests de la base (unicité du nom, une équipe par joueur) ; **non testé en jeu** |
| PvP désactivé par défaut, activable (`/apocalypse admin pvp on`) ; jamais entre coéquipiers ni au refuge, tirs et projectiles compris ; règles annoncées à l'entrée et à chaque changement | Implémenté | Commande testée sur serveur réel ; **combat non testé en jeu** |
| Bases : dans le rayon d'une balise, les autres survivants ne peuvent ni casser, ni poser, ni ouvrir les conteneurs posés ou les stations (les coffres de fouille de la ville restent ouverts à tous) ; les infectés n'assiègent pas une base dont toute l'équipe est absente | Implémenté | **Non testé en jeu** |
| Sacs : récupérables par les coéquipiers si le chef l'autorise (`/apocalypse team bags on|off`, autorisé par défaut), jamais par les autres | Implémenté | **Non testé en jeu** |
| Antidote injecté à un autre survivant mordu : accroupi, clic droit sur lui antidote en main, 2 s sans s'éloigner ; une dose consommée seulement si la guérison est validée ; ne ranime jamais une vie terminée | Implémenté | **Non testé en jeu** |
| Points partagés en fonction des dégâts réels. Chaque compétence propose trois rangs à acheter par défaut. Les manuels transportés ajoutent des rangs passifs. Les compétences restent réservées à Ground Zero. | Implémenté | Tests de progression et vérification sur Paper avec joueur simulé |
| Introduction d'environ 50 s à la première entrée (NEXUS-13, alarme, rupture, radio du refuge, réveil, « Survis jusqu'à la prochaine aube. ») dans le refuge protégé, puis largage ; ignorable (`/apocalypse intro skip`), rejouable depuis le refuge sans morsure, reprise si on se déconnecte pendant ; les survivants qui avaient déjà joué ne la voient pas d'office | Implémenté | Test de migration ; **non testé en jeu** |

## Ce que contient J4

| Fonction | État | Vérification |
|---|---|---|
| Siège : un infecté bloqué sur le chemin d'un survivant frappe l'obstacle (porte, vitre, barricade, mur construit) ; fissures visibles, sons, résistance par matériau (barricade 20, bois 40, maçonnerie 120, métal et barricade renforcée 250), puissance par archétype (errant 3, briseur 28, abomination 25) ; jamais la roche ou la terre naturelles, les conteneurs, les stations, le refuge, ni une base revendiquée dont le propriétaire est absent ; au plus 3 assaillants par bloc et 8 blocs détruits par seconde ; aucun objet lâché | Implémenté | Autotest en situation : porte enfoncée par un errant en 14 coups, roche intacte ; **non testé en jeu** |
| Réparation d'un bloc entamé : clic droit avec des planches (bois, barricade), de la ferraille (métal), du verre (vitres) ou de la pierre/des briques (maçonnerie), une fois par seconde | Implémenté | **Non testé en jeu** |
| Menace persistante : monte seulement quand quelqu'un joue hors du refuge (3 par heure), jamais pendant l'absence, pas remise à zéro par la mort ; augmente le plafond local et la part d'infectés spéciaux ; sprinteurs dès 1, hurleurs et briseurs à 2, abomination à 4 | Implémenté | Autotest ; **non testé en jeu** |
| Cycle de tension : calme, indices (gémissements lointains), pression, pic avec une horde qui marche vers l'endroit où tu étais, répit ; un tir ou une explosion avance le pic ; à la tombée de la nuit, une horde de plus | Implémenté | **Non testé en jeu** |
| Faune : vaches, moutons et cochons autour des fermes et dans les prairies, meutes de loups en forêt ; un infecté qui blesse un animal peut le contaminer (50 %), incubation visible de 30 à 60 s (particules, plaintes, lenteur), puis l'animal devient hostile et mord comme un infecté ; plus de reproduction ni d'apprivoisement ; 12 animaux infectés au plus, 6 contaminations par 10 min ; l'état survit aux redémarrages | Implémenté | Autotest (conversion d'une vache) ; génération vérifiée sur serveur réel (12 vaches, 25 moutons, 2 loups sur 169 tronçons de campagne) ; **non testé en jeu** |
| Administration : `threat [valeur]`, `destruction on|off` (persistant), `horde <joueur>`, ligne d'état (menace, phase, hordes, siège, incubations) | Implémenté | Serveur réel |

## Ce que contient J3

| Fonction | État | Vérification |
|---|---|---|
| Largage : chaque nouvelle vie (première entrée ou après une mort) commence n'importe où sur la carte (65 % en ville, le reste en campagne), jamais dans le refuge, dans un bâtiment, dans l'eau, près du laboratoire ni à côté d'un autre survivant | Implémenté | Autotest (40 tirages) ; **non testé en jeu** |
| Provisions de départ aléatoires, uniquement des objets courants (les objets rares sont refusés par la configuration) ; 40 % de chances d'avoir de quoi fabriquer une première arme ; rien si la vie précédente a duré moins de 10 min | Implémenté | Tests de configuration ; **non testé en jeu** |
| Fabrication : menu de recettes sur l'établi (avec accès à l'établi classique), l'atelier mécanique et le poste médical ; ingrédients authentifiés, consommés seulement si tout est là ; résultat dans l'inventaire ou au sol ; bruit selon la recette ; catalogue `/apocalypse recipes` | Implémenté | Autotest (15 recettes valides) ; **non testé en jeu** |
| Armes de mêlée : massue, lame, lance (portée 4 blocs), massue renforcée ; dégâts, cadence et usure réelles, barre d'usure visible | Implémenté | Autotest (composants) ; **non testé en jeu** |
| Tir et usure du pistolet, du fusil à pompe et de la mitraillette | Implémenté | Rayons et composants vérifiés sur Paper ; contrôles client à confirmer |
| Réparation à l'atelier (50 % de l'usure contre des composants) | Implémenté | **Non testé en jeu** |
| Barricades (légère, renforcée), piège à pointes (charges, crédite son propriétaire présent), leurre sonore à lancer, balise de base : identité gardée dans le tronçon, rendue à la casse, insensible aux pistons | Implémenté | **Non testé en jeu** ; la casse par les infectés arrive avec J4 |
| Bruit et perception : tir, explosion, course, vitre brisée, coups, fouille, fabrication et leurre attirent les infectés vers l'endroit du bruit ; tout infecté fouille la dernière position où il t'a vu (6 à 15 s selon l'archétype) ; accroupi ou dans le noir sans courir, on n'est repéré que de près | Implémenté | **Non testé en jeu** |

## Ce que contient J2

| Fonction | État | Vérification |
|---|---|---|
| Ground Zero généré : ville de 1 200 blocs (25 × 25 îlots) autour du refuge, rues marquées, voitures, barricades, lampadaires ; puis campagne vallonnée, forêts, lacs, fermes, cabanes, 4 barrages militaires, 4 stations-service et le complexe NEXUS ; bordure de 3 072 blocs | Terminé | Paper 26.3 réel : génération de 2 200 × 2 200 blocs, rendus vus du dessus et en coupe ; tests du plan (déterminisme, aucun bâtiment sur la rue ni superposé) |
| Secteurs : quartier du refuge, résidentiel, centre-ville, zone industrielle, abords de l'hôpital, périphérie, campagne, complexe NEXUS | Terminé | Tests unitaires du plan |
| Bâtiments meublés et fouillables : maisons (1-2 étages), immeubles (3-5 étages, échelles), commerces, supermarchés, pharmacies, garages, entrepôts, hôpital (3 étages, héliport), postes de police (armurerie), ruines, parcs, fermes, laboratoire | Terminé | Autotest : 129 conteneurs générés retrouvés et identifiés sur 8 îlots |
| Fouille par type de lieu. Le butin partagé se renouvelle après 25 min de scénario actif par défaut. Les dépôts et les coffres personnels sont préservés. | Implémenté | Autotest de tirage et réassort sur copie jetable |
| Six archétypes : errant, poursuivant (fouille la dernière position connue), sprinteur (rafale annoncée puis essoufflement), hurleur (cri préparé, interrompu par un coup, attire les voisins, 2 renforts plafonnés), briseur (lent, robuste), abomination (frappe au sol annoncée, longue récupération, une seule en vie) | Implémenté | Autotest : statistiques et vitesses réelles ; **comportements non testés en jeu** |
| 17 apparences indépendantes du comportement (voir le manifeste) | Implémenté | Autotest : 17 apparences sans armure ni effet de jeu |
| Morsure aléatoire : chaque coup reçu a une chance d'être une morsure (25 à 50 % selon l'archétype, environ 1 sur 3 en moyenne) ; signal discret (barre de boss, message court, son léger) | Implémenté | Configuration testée ; **non testé en jeu** |
| Apparitions par secteur : plafond local, mélange d'archétypes, +2 la nuit, toujours au sol (jamais sur un toit), parfois dans un bâtiment abandonné sombre, jamais dans un lieu éclairé ni au refuge | Implémenté | **Non testé en jeu** |
| Infectés protégés du soleil (Paper 26.3 ignore `setShouldBurnInDay`) | Terminé | Autotest |
| Composants : ruban, ressort, pièces d'arme, douilles, charge propulsive, alcool médical, seringue, sérum scellé, inhibiteur ; bandage (rend 2 cœurs, ne soigne pas la morsure) ; notes à lire | Implémenté | Autotest ; les recettes arrivent avec J3 |
| Carte : `/apocalypse admin map [rayon] [y]` écrit `map.png` (vue du dessus, ou coupe à la hauteur y avec les conteneurs en couleur) | Terminé | Serveur réel |
| Configuration version 2 ; une config.yml v1 est mise de côté (`config.v1.yml`), jamais effacée | Terminé | Serveur réel |

## Ce que contient J1

| Fonction | État | Vérification |
|---|---|---|
| Monde dédié `ground_zero`, refuge public muré, règles de jeu propres au monde | Terminé | Paper 26.3 build 202 réel : création, blocs du refuge, redémarrage |
| Entrée/sortie avec inventaire séparé (objets, armure, main secondaire, XP, effets, santé, faim, position, mode de jeu) | Implémenté | Journal et reprise testés unitairement ; **non testé en jeu** |
| Frontière : téléportations de plugins, `/home`, `/spawn`, `/warp`, boutons du guide, portails, coffre de l'Ender, lit, mode de jeu | Implémenté | **Non testé en jeu** |
| Morsure avec 3 min par défaut sur l’horloge du scénario, barre de boss, alertes à 30/10/5 s, morsures suivantes sans effet sur le compte à rebours | Implémenté | Règles testées unitairement ; **non testé en jeu** |
| Antidote NEXUS : 2 s, sans ralentissement, une dose consommée seulement si la guérison est validée | Implémenté | **Non testé en jeu** (composants `consumable`/`use_effects` à confirmer avec un client) |
| Mort : fin de la vie, sac de 10 min, porté par un Revenant à 100 % d’infection, nouvelle vie sous la même identité | Implémenté | Base testée unitairement ; **non testé en jeu** |
| Mort par infection hors ligne, reprise à la reconnexion | Implémenté | **Non testé en jeu** |
| Errant (marche lente, renforts/ramassage/conversions/combustion désactivés) et butin : au moins un objet par élimination admissible | Implémenté | Tirage testé unitairement ; **non testé en jeu** |
| Protection de départ de 30 s, terminée à la première attaque | Implémenté | **Non testé en jeu** |
| Horloge du scénario figée serveur arrêté ou scénario suspendu | Terminé | Tests unitaires + redémarrage réel |
| Sauvegarde cohérente : instantané de la base pendant le `save-all` des sauvegardes, base vive exclue, reprise depuis l'instantané après restauration | Terminé | Serveur réel : cycle save-off/save-all/save-on puis restauration simulée |
| Panneau : don, chute d'objets, horde, pluie d'objets, soin, nourriture, XP et modification d'inventaire refusés pour un joueur dans Ground Zero | Terminé | Test de fumée du panneau |
| Configuration invalide : règles de référence appliquées et signalées ; base inaccessible : mode sûr | Implémenté | Configuration invalide testée sur serveur réel ; mode sûr non testé |

Pas encore là : pack de ressources (modèles d'objets dédiés), scènes d'introduction avec caméra.

## Règles pour les joueurs

- Utilise `/apocalypse join` pour choisir ton départ. Ton inventaire habituel reste dans le Val d’Aube. Au réveil, utilise `/apoc gps` pour identifier les autres signaux.
- Fouille les maisons, commerces, pharmacies, garages, hôpitaux et commissariats pour trouver de la nourriture, des soins et de l’équipement. Chaque réserve se renouvelle après 25 minutes de jeu actif par défaut, même si tu restes sur place.
- Fabrique sur un établi (clic droit : recettes du scénario, bouton « Établi classique » pour Minecraft), puis sur un atelier mécanique ou un poste médical que tu poses. `/apocalypse recipes` montre toutes les recettes.
- Avec le pistolet, le fusil à pompe, la mitraillette ou le lance-roquettes en main principale, fais un **clic gauche** par tir. Le fusil tire une gerbe de huit plombs pour une balle. Pour le tir automatique de la mitraillette, maintiens le **clic droit**. Accroupis-toi pour réduire le recul. Appuie sur **F** pour recharger.
- Le bruit attire : courir, tirer, casser une vitre, fouiller. Accroupi, ou dans le noir sans courir, tu n'es repéré que de près. Un infecté qui te perd de vue fouille l'endroit où il t'a vu pour la dernière fois.
- Une porte ou un mur ne protègent pas indéfiniment : un infecté bloqué qui te veut frappe l'obstacle jusqu'à le briser (les fissures montrent l'état). Consolide au clic droit avec des planches, de la ferraille ou de la pierre. Une balise protège ta base pendant ton absence, pas quand tu es dedans.
- Plus le monde est joué, plus la menace monte : plus d'infectés autour de toi et plus de spéciaux. Des gémissements lointains annoncent une horde ; un coup de feu la fait venir plus tôt. La nuit, ils sont plus nombreux.
- Méfie-toi des animaux qui traînent, toussent et ralentissent : ils ont été mordus et deviendront hostiles. Leur morsure t'infecte comme celle d'un infecté.
- À plusieurs : `/apocalypse team create <nom>`, puis `invite`. Pas de dégâts entre coéquipiers ; un coéquipier peut reprendre ton sac si le chef l'autorise, et n'importe quel survivant peut t'injecter un antidote (accroupi, clic droit). Le PvP est désactivé sauf annonce contraire.
- Chaque infecté éliminé rapporte des points à ceux qui l’ont blessé. Dépense-les avec `/apocalypse skills` pour progresser en vitalité, force, endurance, mêlée et souffle. À ta mort, tu perds les rangs achetés. Récupère tes manuels dans ton sac pour retrouver leurs bonus.
- Les infectés mordent au hasard : **un coup sur trois environ est une morsure**. **Une morsure infectieuse laisse 3 minutes par défaut pour finir un antidote** (clic droit maintenu 2 s). Commencer trop tard ne sauve pas.
- Repère les infectés spéciaux : le sprinteur hurle avant de foncer puis s'essouffle ; le hurleur se fige pour crier (frappe-le pour l'interrompre) ; le briseur est lent mais encaisse ; l'abomination prépare une frappe au sol, écarte-toi.
- À ta mort, ta vie est terminée : objets portés dans un **sac qui reste 10 minutes** par défaut. À 100 % d’infection, un Revenant le porte près du lieu du décès. Tu perds ton XP et ta progression. Tu te réveilles sur ton dernier lit valide et dois retourner chercher ton sac. Tes constructions et tes coffres restent.
- `/apocalypse bag` donne la position et le temps restant (aucune téléportation) ; `/apocalypse bag open` ouvre ton sac à portée si son apparence a disparu.
- Pour quitter la ville, tape `/apocalypse leave` et reste immobile sans combattre. Soigne toute infection avant de partir.

## Installation et retour arrière

Le module est construit avec les autres plugins mais installé seulement sur demande. Pour une installation neuve, ajoute `--apocalypse` à `scripts/setup.py`. Pour une installation existante :

1. Crée une sauvegarde complète depuis le panneau et télécharge l'archive hors du VPS.
2. Dans le dossier d'installation : ajoute `DUCKCAT_APOCALYPSE=1` à `.env`, puis `docker compose run --build --rm plugins`.
3. Relance Minecraft (relance sauvegardée depuis le panneau).
4. En console ou en jeu (OP) : `/apocalypse admin world create`, puis `/apocalypse admin enable`.

Le monde est créé une seule fois sous `world/dimensions/minecraft/ground_zero` ; aucun monde existant n'est modifié et un nom déjà pris est refusé.

Revenir en arrière :

- **Suspendre** : `/apocalypse admin disable`. Les joueurs présents retrouvent leur survie habituelle ; les états (sacs, infections, inventaires) sont conservés et les horloges figées.
- **Désinstaller** : garder le plugin installé, même suspendu, tant que `/apocalypse admin status` indique des inventaires classiques gardés par le scénario. Chaque survivant hors ligne récupère le sien à sa prochaine connexion ; quand le compteur vaut 0, le JAR peut être retiré.
- **Tout annuler** : restaurer depuis le panneau la sauvegarde créée avant l'installation (ce qui s'est passé depuis est perdu).

Pour remplacer la ville, suis la [procédure du panneau](../docs/ground-zero.md#redessiner-le-terrain). La commande de récupération `/apocalypse admin world recreate confirm` exige une dimension absente et un serveur vide. Réserve-la à une reprise après vérification de la sauvegarde, de la base et de la génération. Une ville externe associée par `world bind` ne peut pas être remplacée depuis le panneau.

## Commandes

| Commande | Permission |
|---|---|
| `/apocalypse join [ground_zero]`, `leave`, `status`, `infection`, `bag [open]` | `duckcat.apocalypse.play` (tous) |
| `/apoc carnet`, `/apoc metro [M1…M5]`, `/apoc gps metro [M1…M5]` | `duckcat.apocalypse.play` |
| `/apocalypse recipes [objet]`, `stats`, `skills [up <compétence>]`, `intro [skip]` | `duckcat.apocalypse.play` |
| `/apocalypse team create <nom>`, `invite <joueur>`, `accept`, `decline`, `leave`, `kick <joueur>`, `bags on|off`, `disband`, `info` | `duckcat.apocalypse.play` |
| `/apocalypse admin status`, `enable`, `disable`, `reload`, `selftest` | `duckcat.apocalypse.admin` (OP) |
| `apocalypse admin metro-furniture preview <x> <z>` puis `confirm` avec les mêmes coordonnées du [centre de station](../docs/ground-zero.md#rénover-les-quais) | Console ou RCON uniquement |
| `/apocalypse admin map [rayon] [y]` : carte `map.png` dans le dossier du plugin (génère les tronçons manquants) | `duckcat.apocalypse.admin` |
| `/apocalypse admin threat [1-200]` (menace), `destruction on|off` (casse de blocs par les infectés), `horde <joueur>`, `pvp on|off` (tracés) | `duckcat.apocalypse.admin` |
| `/apocalypse admin world create`, `world bind <monde> confirm` | `duckcat.apocalypse.admin` |
| `/apocalypse admin give <joueur> <objet> [n]` (tracé ; objets : `antidote`, `bandage`, `scrap`, `cloth`, `tape`, `spring`, `gun_parts`, `casings`, `propellant`, `alcohol`, `syringe`, `serum`, `inhibitor`, `note`) | `duckcat.apocalypse.admin` |
| Traverser la frontière avec son profil habituel, pour observer (tracé) | `duckcat.apocalypse.bypass` (OP) |

## Panneau web

Le plugin écrit toutes les 5 s `plugins/DuckCatApocalypse/status.json` (état, menace, règles, infectés par type, survivants présents avec leur position, équipes) ; le panneau DuckCatMine le lit en lecture seule et affiche l'onglet **Ground Zero** dès que ce fichier existe :

`/apocalypse join` ouvre le choix de départ. Le mode solo démarre directement. `/apocalypse group` rejoint une salle commune et `/apocalypse start` déclenche le compte à rebours de cinq secondes. Chaque vie garde sa propre destination. Pour quitter la salle d’attente, tape `/apocalypse leave`. Le profil du Val d’Aube reste intact si aucune chambre ne convient.

Le panneau affiche le groupe en attente et permet de lancer ou d'annuler son départ. Sur une fiche de survivant, **Rejoindre ce joueur** déplace le survivant sélectionné près de la destination choisie après confirmation. `/apocalypse admin teleport <joueur> <survivant>` offre la même action en jeu ; elle est réservée à deux survivants présents, cherche une place libre et sûre dans des chunks chargés, conserve les morsures et trace le déplacement. Aucun changement de monde ni sol dangereux accepté.

Les voitures suivent la direction du regard avec une vitesse de rotation limitée ; les touches gauche/droite restent utilisables, avancer/reculer, saut (frein), sprint (klaxon) et Maj (descendre) gardent leurs rôles. La rotation des sièges invisibles reste fixe pour préserver la caméra. Seuls les mouvements synchrones des sièges enregistrés sont admis par le garde de téléportation. Une voiture en mouvement ne donne plus d'immunité aux attaques : la protection de début de vie reste applicable.

- **Carte** : BlueMap intégré comme dans Monde, avec zoom, déplacement, rotation et positions des joueurs en direct. Cliquer sur un joueur ouvre ses actions ; « Voir ce joueur » recentre la carte sans la recharger. Le détail des survivants est actualisé toutes les 5 s. Une vue légère du dessus reste disponible si BlueMap manque ou si l'appareil préfère l'image. Un seul affichage de carte est monté à la fois ; les changements d'onglet retirent le lecteur 3D. Le catalogue visuel donne les objets Ground Zero avec une quantité ; une horde ou une évacuation demandent confirmation. Le journal, les équipes et le classement sont repliables.
- **Règles** : préréglages Détendu, Normal et Cauchemar ; menace, PvP, destruction et les 19 réglages du catalogue, groupés par thème et modifiables à chaud. Les morsures et sacs déjà en cours gardent leurs échéances.
- **Maintenance** : diagnostic, autotest, rechargement, rendu de carte avec coupe en hauteur facultative, actualisation des rues autour du centre-ville et accès aux sauvegardes. Commandes avancées de création, association et recréation d'un monde absent. La recréation devient disponible après mise à l'écart de l'ancien dossier, serveur arrêté.
- **Nouvelle partie** : termine les vies et expire les sacs, avec confirmation saisie et refus tant qu'un survivant est présent. Le terrain et les inventaires classiques sont conservés.

Chaque action passe par une liste fermée de commandes `/apocalypse admin …`, avec authentification, CSRF, contrôle des types, bornes et confirmations côté API, puis trace dans le journal du panneau. Le plugin vérifie de nouveau le joueur et le monde au moment d'agir. Les refus du jeu apparaissent comme des erreurs dans le site. Les dons administrateurs utilisent le catalogue dédié ; les dons et modifications d'inventaire ordinaires restent protégés pour les survivants. Un `status.json` de plus de 30 s désactive les actions. Le suivi lit le fichier partagé et ne déclenche aucune commande RCON ; l'écran Ground Zero est chargé à la demande.

Sur téléphone, le chat reste accessible dans la barre de navigation avec sa pastille. La bulle flottante est masquée dans Ground Zero pour laisser les actions entièrement visibles. Les champs mobiles utilisent une police de 16 px.

**Infectés sur la carte** — Le panneau mémorise le choix du calque sur l’appareil. La version alpha.32 publie `live-map.json` chaque seconde avec le monde et sa génération. Le relevé comprend au maximum 512 infectés suivis, 64 zones sonores, 128 blocs assiégés, 256 véhicules et 3 largages. Les véhicules occupés sont prioritaires. Le suivi travaille dans les chunks déjà chargés. Le panneau utilise la route authentifiée `GET /api/apocalypse/live` sans commande RCON. Les plugins plus anciens conservent le rythme du bilan général.

## Configuration

`plugins/DuckCatApocalypse/config.yml` (version 2), commenté. Toutes les durées, vitesses, chances de morsure, budgets d'apparition par secteur, capacités des archétypes et tables de butin (infectés et lieux) ont des bornes ; une valeur hors bornes ou une référence inconnue (archétype, apparence, secteur, lieu, objet) est refusée avec son chemin. `reload` garde la configuration précédente si la nouvelle est invalide, et une infection ou un sac en cours garde l'échéance calculée à sa création. Un fichier d'une version précédente est renommé `config.v1.yml` au démarrage et remplacé par la nouvelle version : reporte tes réglages à la main.

## Apparences des infectés (manifeste)

L'apparence ne change jamais les statistiques : elle est tirée parmi celles autorisées pour l'archétype, avec plus de soignants près de l'hôpital, d'ouvriers en zone industrielle et de fermiers à la campagne. Sans pack de ressources, ce sont des zombies vanilla : variante, taille et vêtements teints purement cosmétiques (sans armure).

| ID | Visible sans pack | Limite honnête |
|---|---|---|
| `citizen` | Zombie, t-shirt et pantalon de couleurs variées, taille 0,97-1,03 | Même visage et même peau |
| `citizen_tall` | Manteau long sombre, taille 1,08-1,14 | |
| `citizen_short` | Taille 0,88-0,93 | |
| `child` | Bébé zombie vêtu de couleurs vives, sans le bonus de vitesse vanilla | Pas d'autre morphologie d'enfant |
| `elder` | Gilet beige ou brun, pantalon gris, parfois cheveux gris (casque teint) | Âge seulement suggéré |
| `nurse` | Blouse et pantalon blancs ou bleu clair | |
| `paramedic` | Veste rouge, pantalon bleu marine | |
| `worker` | Gilet orange, pantalon bleu, casque de chantier | |
| `security` | Tenue noire, parfois casquette | |
| `farmer` | Zombie villageois fermier (chapeau de paille), régions variées | |
| `villager` | Zombie villageois de 7 régions et 13 métiers | Diversité d'origines par les régions vanilla, pas des nationalités |
| `drifter` | Husk (peau sable), parfois veste | L'effet de faim du husk est retiré |
| `runner` | Haut de sport coloré, baskets blanches | |
| `howler` | Zombie villageois sans métier (robe verte), un peu plus grand | Signal lisible du hurleur |
| `heavy_worker` | Casque de chantier et plastron de fer, taille 1,15-1,23 | Signal lisible du briseur |
| `heavy_security` | Casque et plastron de fer anti-émeute, tenue noire, taille 1,15-1,23 | Signal lisible du briseur |
| `abomination` | Zombie torse nu de taille 1,6 | Pas de modèle de boss spécifique |

Non réalisé sans pack : visages, teintes de peau, femmes et hommes distincts, corpulences. La diversité visuelle complète demande un pack de ressources qui n'est pas encore livré.

## Données et reprise après incident

- Base SQLite `plugins/DuckCatApocalypse/apocalypse.db` (pilote fourni par Paper), un seul fil d'écriture.
- Chaque transition d'un joueur (entrée, sortie, mort, retrait d'un objet du sac) est journalisée avant d'agir en jeu ; le fichier joueur enregistre ensuite le numéro de la dernière opération appliquée. À la reconnexion, une opération interrompue est confirmée, annulée ou rejouée selon ce numéro : jamais d'objet perdu en silence ni dupliqué.
- Une vie ne peut finir qu'une fois (contrainte en base), une seule infection active par vie, un objet ne quitte le sac qu'une fois.
- Une mort en attente est finalisée avant une sortie ou une correction de frontière. Une seconde notification de réapparition ne réinitialise pas à nouveau l'inventaire. La base refuse d'enregistrer un profil de retour pour une vie terminée, une ancienne vie ou un autre joueur ; la transaction annulée conserve le profil classique.
- L'horloge du scénario est enregistrée toutes les 5 s : après un arrêt brutal, au plus 5 s sont rendues aux joueurs.
- Les sauvegardes DuckCatMine archivent l'instantané `backup/apocalypse-snapshot.db` pris pendant leur `save-all`, pas la base vive. Après une restauration, l'instantané devient la base. Si le monde et la base ne correspondent pas, le scénario se suspend.
- Ne supprime jamais `apocalypse.db` à la main.
- Les ajouts de J5 (tables `teams` et `team_members`, colonnes de points, compétences et introduction) sont additifs : un JAR précédent ignore ces données, le retour arrière par simple remplacement du JAR reste possible. La menace, le PvP et la destruction de blocs sont dans la table `meta`.

## Tests

```sh
mvn -B -f apocalypse/pom.xml verify   # Java 25 ; ou l'image maven:3.9.11-eclipse-temurin-25
```

72 tests Java : infection et antidote, horloge, butin, configuration et réglages à chaud, plan de la ville, conduite à la souris, départ groupé (annulation, déconnexion, préparation tardive), progression, sacs, reprise, profils et SQLite réel. La régression de sortie après un décès vérifie que le profil classique reste intact et qu'une vie terminée ne devient pas un profil de retour.

Les tests Node `admin/apocalypse.test.js` et `admin/smoke-test.js` vérifient les commandes du panneau, les bornes des 19 réglages, l'authentification, le CSRF, les confirmations, les états périmés et les refus du plugin. Les tests HTTP utilisent un serveur RCON simulé. La vérification de l'interface utilise la démo fictive ; un essai sur téléphone physique reste distinct d'une vérification de largeur dans Chromium.

`admin/map-picker.test.js` vérifie le pont BlueMap : messages limités au parent de même origine, coordonnées finies, caméra conservée, sélection des joueurs et maintien de l'éditeur Monde existant. Il vérifie aussi le recyclage et le retrait des repères infectés, le masquage, la limite de 512 positions et les libellés échappés. La carte privée reste protégée par `/api/map-auth`. Le réglage « priorité au jeu » continue de suspendre le rendu du terrain pendant qu'un joueur est connecté ; consulter la carte ne lance aucun rendu ni commande RCON.

`/apocalypse admin selftest` vérifie sur le serveur réel, sans joueur, les API dont dépend le scénario : objets et composants de l'antidote, sérialisation d'un inventaire avec emplacements vides, écriture en base, règles du monde, errant protégé du soleil, chaque archétype (santé, armure, vitesse réelle) et chaque apparence, conteneurs générés conformes au plan de la ville, tirage d'une fouille. Il génère au besoin quelques îlots au centre et dans les quartiers résidentiels (une ou deux secondes la première fois).

### Tester sur une instance isolée de ton VPS

`scripts/apocalypse-test.sh` installe une copie de la branche dans `~/duckcatmine-apocalypse-test` (jamais le dossier de production, qu'il refuse), avec ses propres ports en boucle locale et son propre monde. Il crée et ouvre Ground Zero, puis lance l'autotest. Avec ton utilisateur habituel : le script ajoute `sudo` à Docker si nécessaire.

```sh
curl -fsSLo ~/apocalypse-test.sh https://raw.githubusercontent.com/drslid/DuckCatMine/main/scripts/apocalypse-test.sh
bash ~/apocalypse-test.sh install TonPseudo --accept-eula
```

`--accept-eula` vaut acceptation de l'EULA Minecraft : lis-la avant. Le script affiche ensuite le tunnel SSH à ouvrir depuis le PC qui a Minecraft Java 26.4, puis l'adresse `localhost:25585`. Le tunnel donne aussi le panneau de test sur `http://localhost:18080` ; pour y créer un compte : `docker compose exec -T panel node server.js invite TonPseudo` dans le dossier de test.

Ensuite, depuis `~/duckcatmine-apocalypse-test` :

```sh
scripts/apocalypse-test.sh update     # récupère la dernière version de la branche, reconstruit, relance, autotest
scripts/apocalypse-test.sh logs       # lignes utiles du journal du serveur
scripts/apocalypse-test.sh status     # conteneurs et état du scénario
scripts/apocalypse-test.sh cmd "apocalypse admin status"
scripts/apocalypse-test.sh down       # arrête l'instance de test, données conservées
```

Pour raccourcir un test, modifie `data/plugins/DuckCatApocalypse/config.yml` (par exemple `bag-lifetime-seconds: 60`) puis `/apocalypse admin reload`.

Procédure manuelle J1 sur une instance isolée, avec un client Minecraft Java 26.4 :

1. Entrer sur un lit, vérifier les poches et le GPS, quitter la ville puis contrôler le retour de l’inventaire classique.
2. Laisser approcher un errant : protection de départ, puis fin à la première attaque.
3. Vérifier la montée de 0 à 100 %, la soif à 25 %, la toux à 50 % et les faux pas privés à 80 %. Par défaut, une deuxième morsure ne remet pas le compteur à zéro.
4. `/apocalypse admin give <joueur> antidote 2` : boire guérit et consomme une dose ; boire sain ne consomme rien.
5. Atteindre 100 %. Vérifier la tenue du Revenant, le verrouillage du sac et sa libération après élimination par un coéquipier. Refaire le test en mourant avant 100 % pour vérifier le sac ordinaire.
6. Reprendre une partie du sac : le temps restant continue ; laisser expirer : contenu perdu.
7. Tuer un errant : au moins un objet tombe.
8. Depuis Ground Zero : `/spawn`, `/home`, `/warp`, coffre de l'Ender refusés.
9. Se déconnecter après une morsure. Laisser un coéquipier récupérer le sac après la zombification, puis revenir et vérifier que les objets ne sont plus dans l’inventaire.
10. Redémarrer le serveur pendant une infection : le compte reprend où il en était.

Procédure J2 :

1. Sortir de la maison, rejoindre la place centrale et vérifier les apparitions d’infectés de jour comme de nuit.
2. Ouvrir un coffre d'une maison : son nom indique le lieu, le butin apparaît ; refermer et rouvrir : même contenu ; y déposer un objet puis le reprendre ; casser le coffre : son contenu tombe une seule fois.
3. Se laisser toucher plusieurs fois : toutes les attaques ne mordent pas ; à la morsure, barre de boss et message court, sans titre plein écran.
4. Approcher un sprinteur, un hurleur et un briseur (centre-ville, hôpital, zone industrielle) et vérifier leurs signaux.
5. Utiliser un bandage : 2 cœurs rendus, la morsure continue.

## Limites connues

- La durée d'administration de l'antidote est comptée en ticks par le client et le serveur : un serveur ralenti l'allonge, l'échéance reste en temps réel.
- Les objets tenus au curseur ou dans la grille de fabrication au moment de la mort tombent au sol comme en vanilla.
- Les progrès et statistiques Minecraft restent communs aux deux profils.
- Les infectés repèrent encore les survivants avec la détection vanilla (portée de poursuite) ; le bruit, l'accroupissement et l'obscurité ne font que la retarder ou la limiter.
- Les infectés n'ouvrent pas les portes : ils les enfoncent (siège), ce qui prend du temps.
- La faune n'apparaît que dans les tronçons de campagne générés après la mise à jour J4 (le centre déjà généré est urbain et n'en avait pas).
- Les infectés ne ciblent pas un joueur en mode créatif ou spectateur (règle du serveur) : tester en survie.
- Les étages des immeubles et de l'hôpital se parcourent par des échelles ; les apparitions automatiques se font uniquement dehors.
- Le monde est généré à la volée : la première visite d'une zone coûte un peu plus au serveur qu'un monde plat.
