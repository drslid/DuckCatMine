# Ground Zero — règles et suivi des demandes

**Référence au 31 décembre 2026 · alpha.151** · [Guide de jeu](ground-zero.md) · [Journal des validations](#journal-de-validation) · [Sources et inspirations](https://drslid.github.io/DuckCatMine/guides/sources-estuaire/)

**[Compatibilité des règles](#compatibilité-des-règles)** · [Arbitrages](#arbitrages) · **[Règles permanentes de construction](#construction-modulaire)** · [Premier quartier](#premier-quartier)

**31 décembre 2026 · Intérieurs des logements** — [Proposition par gabarit](interieurs-2060/README.md) pour les règles 09, 57–61, 63–64, 72–74, 86, 115, 122 et 132. Chaque logement doit avoir une cuisine, une salle d’eau intime, des couchages accessibles et un séjour. Priorité aux deux points d’eau fonctionnels et à la circulation. Accord pour refaire les intérieurs et adapter l’extérieur si nécessaire. Donner la priorité aux trajets depuis la rue, y compris vers les lits, robinets, appareils, réserves et paliers. Adosser les réservoirs des WC au mur. Orienter les façades des appareils vers une case d’approche dans la pièce. Installer le salon annoncé avec assise face à l’écran et table basse si le passage le permet. Exclure les assises, tables basses, douches et WC des trajets. [Explorer les parcours réels des plans V16](interieurs-2060/parcours.html). Les vingt maquettes B02 ne tiennent pas telles quelles dans les enveloppes existantes.

**Expédition 2060 · alpha.149** — [Registre détaillé](ground-zero-refonte.md) · [Mesures des quartiers](ground-zero-secteurs.md) · [Faune et son](ground-zero-faune.md) · [Comparer les vingt logements témoins](https://drslid.github.io/DuckCatMine/habitats2060.html). Bordure inchangée. Aucun remplacement de maison avant validation.

**Flotte routière · alpha.148** — [Six nouveaux véhicules](ground-zero.md#les-six-nouveaux-véhicules-routiers), quatre sons de moteur existants, coffres jusqu’à 54 cases et motos dans certains garages. La flotte nautique reste suivie au numéro 16.

**Sac à dos · alpha.147** — Masquer le modèle dès sa création au porteur, y compris après reconnexion. Pour les autres joueurs, suivre le torse à chaque tick en marche et en position accroupie. Conserver les deux poches, les manuels et le poids cumulatif. Contrôle visuel à deux joueurs à confirmer en jeu.

**Carte web · 27 décembre 2026** — Une seule carte 2D de surface pour toute la Vallée, zoom jusqu’à ×128, recentrage, arrêts express et itinéraires. Conserver les positions en direct, les coupes et la 3D optionnelle. Les parcelles du plan régional sont indicatives. Seul le rendu daté reflète les blocs du monde au moment du relevé. Après modification de la voirie, lancer `scripts/ValleyVectors.java` avec les classes du plugin et les bibliothèques Paper puis enregistrer sa sortie JSON dans `admin/client/src/valley-vectors.json`.

**Règle · 87 — [Commerces de la Vallée](ground-zero.md#commerces-et-services-régionaux).** Donner aux secteurs habités hors du centre des réserves adaptées et des services utilisables. Le GPS guide vers les entrées, les escortes peuvent rejoindre les cliniques.

**66 et 141** — Un appui sur Saut sans accélérer coupe le moteur après freinage. [Choisir une destination sur le plan](ground-zero.md#guider-le-gps-depuis-le-plan) active le guidage dans la boussole.

**142 — [Port des Brisants](ground-zero.md#traverser-le-port).** Aucun accès sec par une porte sous la mer. Conserver les fenêtres, les cales inondées et les navires fixes. Contrôler les passages après chaque ajout de mobilier.

**11 — Métro régional.** Les 22 bornes de la Vallée sont aussi desservies par des rames physiques. Voir [le tracé et les accès](ground-zero.md#métro-régional--m6-à-m9).

**Exploitation.** Pour une mise à jour Ground Zero autorisée, sauvegarder et déconnecter les joueurs si nécessaire sans nouvelle demande. Pour les alpha.149 à 151, garder le terrain, les profils et les archives.

**141 — [Plan de la ville](ground-zero.md#plan-de-la-ville).** Un objet courant des logements, distinct du GPS.

**140 — Soif en sprint.** La jauge se vide 10 % plus vite pendant le sprint que pendant la marche, avec ou sans fièvre.

**139 — Région plus vaste et lisières naturelles.** [Priorités du territoire](#territoire-et-quartiers).

**138 — Escorte dans les bâtiments.** Les civils suivent un chemin praticable vers le joueur et respectent les portes fermées.

**106 — Manuels dans les sacs à dos.** Chaque livre distinct dans les deux poches de tous les sacs portés conserve son bonus. [Détail des effets](ground-zero.md#manuels-et-équipement).

**137 — Voirie continue.** [Traverser le port](ground-zero.md#traverser-le-port).

**136 — Parachute automatique.** [Fonctionnement et fabrication](ground-zero.md#parachute-de-secours).

**135 — Manuels en direct.** Le GPS indique les gains cumulés des livres actifs. [Voir les valeurs](ground-zero.md#manuels-et-équipement).

**133 — Mort et sacs publics.** Seuls les sacs à dos et leur contenu sont récupérables par tous pendant 10 minutes de jeu actif. [Cas du Revenant](#arbitrages).

## Tableau de suivi

Clique sur un thème ou recherche un numéro avec **Ctrl + F**. Les numéros 01 à 85 restent inchangés. Les numéros 86 à 130 regroupent des demandes plus anciennes, reprises ici pour faciliter les contrôles.

| Thème | Vérifié | Partiel | À vérifier | À réaliser | Total |
| --- | ---: | ---: | ---: | ---: | ---: |
| [Ville et architecture](#ville-et-architecture) | 2 | 14 | 7 | 6 | 29 |
| [Transports et véhicules](#transports-et-véhicules) | 0 | 6 | 9 | 1 | 16 |
| [Créatures et horreur](#créatures-et-horreur) | 0 | 2 | 9 | 8 | 19 |
| [Armes, équipements et défenses](#armes-équipements-et-défenses) | 1 | 10 | 7 | 2 | 20 |
| [Survie et immersion](#survie-et-immersion) | 1 | 11 | 21 | 6 | 39 |
| [Administration et performances](#administration-et-performances) | 2 | 5 | 7 | 5 | 19 |
| **Ensemble** | 6 | 48 | 60 | 28 | 142 |

- **Vérifié** — résultat contrôlé dans la version indiquée au journal.
- **Partiel** — une partie est disponible. La case reste ouverte pour les éléments manquants.
- **À vérifier** — règle demandée dont le fonctionnement complet reste à confirmer. Elle peut déjà être active.
- **À réaliser** — travail prévu ou évolution demandée.

Ces nombres mesurent le suivi des demandes. Une seule case peut couvrir plusieurs fonctions. Les règles historiques restent à contrôler individuellement, même quand les tests généraux passent.

## Décisions qui remplacent une ancienne consigne

**27 décembre · A01, règle 75** — Le propriétaire maintient la bordure actuelle de 15 360 blocs. Pas de nouvel agrandissement ×14. Le [registre de refonte 2060](ground-zero-refonte.md) détaille les sous-exigences, leurs dépendances et les preuves sans les compter deux fois.

| Sujet | Décision retenue | Règles |
| --- | --- | --- |
| Départ | Première arrivée dans la rue, puis dernier lit enregistré. Le refuge central est retiré. | 38, 110 |
| Résonant | Vitesse de 1,5 fois celle du loup noir au lieu de 2,5. Une apparition toutes les 10 minutes. | 20, 96–97 |
| Infiltration | Marche silencieuse sur herbe et sable. Ailleurs le Résonant peut entendre les pas accroupis à moins de 10 blocs. | 81, 97, 112 |
| Civils | Escorter vers les soins et recevoir une récompense. Abandon du travail salarié. | 39, 69–70 |
| Nuit | La coupure électrique par quartier doit remplacer l’éclipse. Cette évolution reste à terminer. | 43, 72–74, 123 |
| Visibilité | Les administrateurs peuvent tout afficher. Le GPS du joueur garde ses limites de détection. | 54–56, 111, 125 |
| Manuels | Les exemplaires portés se cumulent sans clic ni consommation. | 34, 106, 135 |

## Compatibilité des règles

Cette méthode vaut pour les règles anciennes, les évolutions en cours et les prochaines demandes. Une règle demandée décrit la cible. Son statut indique ce qui a réellement été vérifié.

1. **Avant de modifier**, retrouver les numéros concernés et les décisions antérieures. Comparer les acteurs, les lieux, les déclencheurs, les durées, les valeurs et les exceptions. Vérifier aussi les effets sur les sauvegardes, le panneau et les guides.
2. **Quand les règles se complètent**, conserver les deux. Préciser le domaine de chacune et le résultat attendu lorsqu’elles s’appliquent en même temps. Une correction explicite remplace uniquement le point corrigé.
3. **En cas de contradiction non résolue**, indiquer les numéros, donner un exemple concret et présenter les options et leurs conséquences au joueur. Noter « À trancher » sous le tableau. Garder le comportement existant sur ce point et continuer les travaux indépendants. Ne pas décider par le seul ordre des messages.
4. **Après arbitrage**, consigner le choix et la règle remplacée, puis aligner les fiches liées, les guides et les tests. Un arbitrage fixe la cible sans valider l’implémentation. Conserver les identifiants historiques et actualiser les totaux si un statut change.

### Cas à vérifier ensemble

| Règles liées | Situation | Résultat attendu |
| --- | --- | --- |
| 65, 85, 106, 114, 133 | Deux survivants trouvent les mêmes sacs | La première prise validée retire le sac pour tous. Le poids change pour le porteur. Les manuels des sacs récupérés deviennent actifs pour le nouveau porteur. L’emplacement des autres joueurs n’est pas publié sur le GPS. |
| 38, 57, 110, 119 | Première arrivée puis extraction après enregistrement d’un lit | L’arrivée se fait dans la rue. L’extraction réussie ramène au dernier lit valide, sans rétablir de refuge central. |
| 81, 97, 107, 112, 131 | Un joueur accroupi avance dans l’herbe puis ouvre une porte | Le pas reste silencieux. L’ouverture porte à 12 blocs. Sur sol dur, même un pas étouffé peut alerter le Résonant à moins de 10 blocs. Rester immobile ne supprime pas une piste déjà mémorisée. |
| 35, 56, 111, 125 | Un infecté se tient derrière un mur | Le GPS ordinaire ne donne pas de point rouge. La visière thermique et la carte administrateur ont leurs propres droits de visibilité. |
| 17, 36, 65, 85, 106, 113 | Un joueur sous adrénaline porte deux sacs et dépose un manuel dans une poche | Le manuel rangé dans le sac porté conserve son bonus. Les sacs laissent 64 % de la vitesse obtenue avec les bonus encore actifs. Un chariot ne compte pas comme un sac. |
| 63, 64, 78, 122 | Une boutique est fouillée à nouveau avant puis après 25 minutes de jeu actif | Aucun nouveau tirage avant échéance. Au réassort, préserver les dépôts et compléter les stocks ordinaires avec des objets communs du lieu. Une seule source de remplissage par contenant, même si une table JSON est fournie. |
| 64, 87, 107, 122 | La menace augmente dans un bâtiment accessible | Le type de pièce borne la liste des objets. Risque, accès et vague font varier la rareté dans cette liste. Le remplissage ne doit pas créer d’objets hors sujet. |
| 81, 97, 112, 115–116, 132 | Accroupi sur de l’herbe, un joueur mange puis boit au robinet | Les pas restent silencieux. Le repas et la gorgée produisent chacun un signal. Les bottes ne masquent aucun des deux. Le Résonant conserve son ouïe spéciale. |
| 66–68, 94, 95, 132 | Moteur coupé, un occupant mange sous la pluie pendant une attaque | Le moteur reste silencieux et ne consomme rien. L’habitacle protège de la pluie. Chaque attaque effective retire un point d’intégrité. Un repas reste audible à 6 blocs. |
| 39, 69, 70, 94 | Un civil secouru monte en voiture puis rejoint les soins | Le trajet reste une escorte temporaire, sans recrutement. Une seule récompense à l’admission. |
| 43, 72–74, 123 | Une coupure commence de nuit, un seul bâtiment possède un groupe alimenté | L’électricité revient dans son quartier uniquement. La protection contre les apparitions intérieures reste locale au bâtiment équipé. Les bougies fonctionnent de part et d’autre de la limite. |
| 32, 98, 103, 107 | Les PV de Némésis augmentent avec la menace | Contrôler les seuils de 20 et 30 impacts sur un Némésis à pleine vie, à plusieurs vagues. Distinguer sa résistance aux armes du joueur du calibrage des canons. |

### Arbitrages

À trancher — 114 et 133. À 100 % d’infection, le Revenant conserve son verrou actuel et le délai part de la mort en attendant le choix du joueur. Décider si les sacs tombent immédiatement ou après sa défaite et à quel moment commencent les dix minutes.

Décision du 27 décembre 2026 — 32, 72, 73 et 123. Pendant une coupure, toutes les tours, mini-arbalète comprise, cessent le tir sans groupe électrogène alimenté. Les munitions restent illimitées. À la remise sous tension, les appareils arrêtés manuellement restent en pause. Le [guide des circuits](ground-zero.md#pendant-la-coupure) détaille les secteurs de 48 blocs et les bâtiments revendiqués.

## Priorités de contrôle

| Ordre | Parcours à essayer | Règles |
| --- | --- | --- |
| 1 | Ouvrir les cartes 2D et 3D, changer les calques et examiner les quartiers éloignés. | 48, 54–56, 125 |
| 2 | Entrer dans un logement, monter, cliquer sur un lit et retrouver sa base. | 53, 57–62, 86, 110 |
| 3 | Fouiller, remplir deux sacs puis en déposer un et contrôler la vitesse. | 36, 63–65, 85 |
| 4 | Couper le moteur et subir les attaques de plusieurs infectés. | 66–68, 94–95 |
| 5 | Escorter un civil, traverser une vague de froid et rétablir le courant. | 39, 69–74, 123 |

**Cadre permanent.** Ground Zero doit être jouable sur Paper avec le pack serveur, sans mod obligatoire. Conserver les versions épinglées et protéger le Val d’Aube et ses inventaires. Utiliser des créations originales ou des ressources autorisées. Les crédits sont sur la page dédiée. Une ancienne autorisation de reconstruction ou de suppression de sauvegardes ne vaut que pour l’opération concernée.

## Construction modulaire

Ces consignes s’appliquent aux anciennes demandes, aux chantiers en cours et aux futurs bâtiments. Elles servent de critères de réception pour chaque module, y compris les rénovations. Elles ne valident pas rétroactivement les bâtiments existants.

1. **Justifier le site avant de générer.** Décrire le biome, le relief, les arrivées d’eau, les liaisons routières et commerciales, les livraisons, la population et les écarts de richesse. Expliquer le rôle défensif des sites militaires. Vérifier les accès à pied et en véhicule, les parcelles voisines et les réseaux souterrains.
2. **Donner du relief aux façades.** Définir une palette par quartier et par usage. Varier les tons, accentuer les soubassements humides par la mousse et les fissures, modeler tableaux de fenêtres, corniches et retraits avec escaliers, dalles et trappes. Éviter les grands murs plats uniformes. Adapter l’usure au climat et à l’exposition.
3. **Aménager chaque pièce.** Prévoir cuisine, chauffage, rangement, couchage et circulation dans chaque logement. Dans les habitations modestes, employer bois brut, terre ou paille si l’environnement le justifie, matériaux de récupération et mobilier réparé. Dans les logements aisés, prévoir tapis, bibliothèque, luminaires et lits doubles. Dans les commerces, installer enseigne, comptoir, caisse, atelier ou réserve à l’arrière, tonneaux, éclairage chaleureux, lanternes et foyers éteints lorsque pertinents. Vérifier chaque étage, lit, porte, escalier et contenant.
4. **Relier le butin à la vie du bâtiment.** Livrer pour chaque bâtiment une table JSON dans `data/<namespace>/loot_table/<quartier>/<batiment>.json`, avec des variantes par pièce si nécessaire. Justifier chaque objet par l’activité ou l’occupant. Une ferme fournit par exemple des céréales et des outils usés, un atelier du métal et du combustible. Aucun diamant ni tirage générique hors sujet. Contrôler la rareté et le remplissage avec les règles 63, 64 et 122. Préserver les dépôts et éviter un double remplissage par le datapack et le plugin.
5. **Livrer un module reproductible.** Fournir un script Python utilisant `mcschematic` ou des commandes WorldEdit précises pour les blocs, meubles et coffres reliés aux bonnes tables. Fournir les JSON du datapack et, si un assemblage procédural est demandé, les éléments Jigsaw nécessaires. Préciser version, dépendances de création, point d’ancrage, orientation et méthode d’installation. Tester sur une copie isolée avec les versions du projet, sans imposer de mod client.
6. **Tracer les contrôles.** Conserver dans le suivi les liens vers le plan, le script ou les commandes, les tables et les résultats des contrôles de circulation, de collisions et de fouille. Pour une rénovation, préciser ce qui change dans les zones existantes et ce qui nécessite une régénération.

## Premier quartier

Le cadre reste Ground Zero, survie post-apocalyptique sur Minecraft Java et Paper. Les versions et thèmes d’exemple ne changent pas les versions déployées. Les trois choix ci-dessous ont été confirmés le 27 décembre 2026.

| Décision | Choix du joueur |
| --- | --- |
| Style architectural | Ville de 2060 abandonnée, béton fissuré et végétation dense. |
| Biomes dominants | Forêt tempérée, fleuve et marais en plaine. Taïga enneigée et montagnes en altitude. |
| Progression et rareté du butin | Croiser risque et difficulté d’accès avec la vague de menace et le type de bâtiment. |

### Proposition de parcours — Les Écluses

**Étude préalable, quartier non construit.** Le plan actuel d’`Estuary.java` place Amirauté à X −1 584, Z −528, près du Port englouti, et Aurore à X −1 296, Z −1 968 dans les Hauts de givre. Le fleuve et les marais sont des aménagements proposés. Réserver les emprises après vérification des routes, du pont, des stations, des parcelles occupées et des galeries. Respecter les modules de 96 blocs de la couronne.

| Étape proposée | Pourquoi à cet endroit | Découverte et risque |
| --- | --- | --- |
| Quai bas, ouest d’Amirauté | Un débarcadère reçoit les vivres. Une digue sépare la forêt humide et les ateliers de pompage des eaux du port. | Cantine ouverte avec conserves et bouteilles. Local de maintenance inondé avec pièces de pompe et outils. |
| Rue des ateliers | La voie de livraison rejoint les Forges mortes. Les ouvriers habitaient au-dessus des boutiques, près des équipes de nuit. | Petites cuisines, casiers et chambres réparées. Réserve fermée donnant sur une cour bruyante. |
| Terrasses hautes | Les logements aisés occupaient les hauteurs hors crue. Un poste de contrôle surveillait la route industrielle et le pont. | Séjours vitrés et bibliothèque. Matériel de soins dans les salles d’eau. Les munitions restent au poste de garde. |
| Route d’Aurore | La forêt tempérée laisse progressivement place aux conifères puis à la taïga enneigée dans la montée vers les Hauts de givre. | Relais de déneigement avec vêtements chauds et pièces de rechange. Froid et isolement compliquent le retour. |

**Règle de tirage proposée.** Sélectionner d’abord la liste autorisée pour la pièce. La difficulté d’accès fixe le palier local, la vague ajuste les chances à l’intérieur de ce palier. Une cuisine reste alimentaire même à la vague 200. Une armoire technique difficile à atteindre peut fournir une meilleure pièce de pompe. Garder les produits courants majoritaires et ne jamais améliorer le butin à chaque réouverture.

## Ville et architecture

- [ ] **142 · À vérifier** — Port, cinq navires fixes et entrepôts vitrés. Tester en jeu la plongée et la remontée, les passerelles, la circulation de nuit et le rendu des intérieurs. [Contrôles de génération](../structures/brisants/README.md).

- [x] **137 · Vérifié** — Contrôler hors ligne la continuité de la voirie sur tout le plan moderne de référence. Refuser les routes noyées, les dévers et les tronçons coupés. Vérifier aussi un échantillon de blocs générés sous Paper. Les nouveaux chunks du plan 6 corrigent huit ruptures des Hauts de givre, sans réécrire les anciennes liaisons.

### Territoire et quartiers

**La Vallée · alpha.140** · [Plan calculé à partir du générateur](../admin/client/src/ground-zero-valley.png)

| Priorité | Disponible dans le code | Reste à faire |
| --- | --- | --- |
| 1 · Terrain et routes (139, 76, 03, 62) | Bordure de 15 360 blocs, cours d’eau au nord, côte et îles à l’ouest, relief au nord, salines au sud-est. 2 662 tronçons régionaux et 6 656 emplacements réservés hors centre. | Revoir la grille du noyau historique, conduire sur les pentes et les culées de pont, tester les accès au port. |
| 2 · Architecture (58–61, 77) | Cinq formes de maison et quatre agencements par forme, parcelles orientées sur la voirie, ateliers et mobilier selon le commerce. | Développer de véritables duplex, suites et patios. Contrôler chaque étage, les anciens immeubles et les garages. |
| 3 · Transports (11, 12) | Quatre boucles souterraines, 22 ascenseurs et vue régionale. | Vérifier les trajets en client réel et étudier les viaducs. |
| 4 · Exploration et charge (08, 48, 52, 53) | Carte régionale hors ligne, index du GPS alloué par pages. | Plongée et épaves, mesure des performances avec plusieurs explorateurs. Les autres priorités de jeu restent détaillées dans les rubriques suivantes. |

La surface de jeu passe de 58,98 à 235,93 km². L’estimation de 46,46 km² de secteurs denses compte les pixels terrestres du plan dont la densité dépasse 0,35, centre compris. Elle inclut les jardins et les rues. Les bâtiments ne couvrent donc pas toute cette surface.

- [ ] **139 · Partiel** — Agrandir de nouveau la région et la ville au-delà du premier objectif 75. Repenser ensemble le centre, les faubourgs et l’extérieur. Faire traverser la ville par le relief et l’eau. Éviter la rupture carrée entre lots de 96 blocs et forêt. Varier la profondeur des lisières et la densité des bâtiments. Conserver les chaussées planes en travers et les pentes progressives dans le sens de circulation.

**Ordre proposé pour la 139** · Définir d’abord le bassin versant et les reliefs (76, 08), puis les pôles et quartiers (77, 10), les corridors de circulation (03, 62, 11, 12) et les bâtiments anciens et nouveaux (58 à 61, 78). Valider sur une copie un trajet continu du port vers les hauteurs, en passant par la ville et un village. Mesurer séparément la surface réellement urbanisée, les temps de trajet, les performances et la continuité des accès (48, 52, 53, 137). Mesurer la charge en exploration simultanée avant de précharger de grandes zones.

- [x] **75 · Vérifié** — Agrandir la surface urbaine au moins quatorze fois. Carré de 4 800 blocs de côté, zone portuaire, relief et bordure de 7 680 blocs. Contrôle de superficie dans EstuaryTest.
- [ ] **76 · Partiel** — Affiner la transition forêt, campagne, neige, montagne, désert et littoral. Espacer les maisons isolées. Éviter les ruptures de pente.
- [ ] **77 · Partiel** — Centre futuriste vers 2060, quartiers riches rares, secteurs modestes et intermédiaires, noms et palettes régionales. Limiter les doublons et rendre les caves facultatives.
- [ ] **03 · Partiel** — Virages, contournement de NEXUS et liaison ouest en place. Restent les échangeurs, rocades et autoroutes abandonnées. Réduire la répétition du quadrillage.
- [ ] **62 · Partiel** — **Routes.** Plateforme plane, rampes par demi-dalles et ponts raccordés. Vérifier en conduite les seuils de garage et toutes les variantes de véhicule.
- [ ] **90 · À vérifier** — Voirie. Retirer les feux tricolores, améliorer les barrages, rendre les ponts franchissables et préserver les passages pour les véhicules et piétons.
- [ ] **04 · À vérifier** — Végétation dense après des années d’abandon. Varier lianes, racines, arbres sur toiture et façades sans bloquer les portes.
- [ ] **08 · Partiel** — Port englouti. Ajouter épaves, plongée, itinéraires dans les étages noyés et réserves sous-marines.
- [ ] **10 · À réaliser** — Monuments uniques et repères GPS, notamment un seul manoir dominant un quartier pauvre.

### Maisons et immeubles

- [ ] **86 · À vérifier** — Maisons et immeubles. Diversifier au moins cinq types de chaque famille, vingt intérieurs par famille, garages avec ouverture par bouton intérieur, greniers accessibles et caves facultatives bien fournies. Préserver les escaliers, le passage et les portes entourées de murs. Vingt maquettes supplémentaires en comparaison hors jeu. Les aménagements V16 respectent les emprises du monde courant. B07 suit séparément les nouveaux volumes.
- [ ] **57 · Partiel** — **Lits.** L’alpha.129 accepte les décorations hors du volume du joueur. Les deux moitiés d’un lit intact, accessible et couvert doivent enregistrer le point de retour. Vérifier les maisons anciennes et neuves, les étages, les tapis, les frontières de chunks et le GPS après reconnexion.
- [ ] **58 · Partiel** — **Ancienne ville.** Rénovation V16 à la visite des habitations centrales compatibles. Conserver les emplacements du butin, les lits et les modifications locales. Reprendre les anciens bâtiments, terminer les murs et revoir l’aménagement, y compris dans les chunks déjà générés.
- [ ] **59 · Partiel** — **Nouveaux bâtiments trop vides.** Salons, salles d’eau, bureaux, commerces et dépôts meublés dans la Vallée. Vérifier les variations en jeu. Meubler les pièces selon leur usage et leur ancien occupant, ajouter désordre, décoration et réserves accessibles.
- [ ] **60 · Partiel** — **Formes intérieures.** Vingt véritables plans supplémentaires de maisons, avec pièces en L, circulations, suites, studios, duplex ou patios. Varier aussi les immeubles. Les variantes actuelles de cloisons et de meubles ne suffisent pas.
- [ ] **61 · Partiel** — **Étages.** Escaliers doubles sur les nouveaux tronçons résidentiels de l’Estuaire. Escaliers praticables dans les deux sens à chaque niveau habitable. Réserver les échelles aux accès techniques. Vérifier hauteur libre, paliers et accès depuis le rez-de-chaussée.
- [ ] **01 · À réaliser** — Villas contemporaines et logements haut de gamme rares. Distinguer plans, volumes, jardins, matériaux et vue depuis les pièces.
- [ ] **02 · Partiel** — Immeubles éventrés ou penchés dans certains quartiers. Vérifier chaque étage, les décombres et les voies de fuite.
- [ ] **06 · À réaliser** — Villas isolées, chalets et deux ou trois maisons dans les arbres au maximum. Adapter bois, accès et chauffage au climat.
- [ ] **09 · Partiel** — Mobilier 3D, électroménager, cloisons, fenêtres, portails, toitures et rangements cohérents avec chaque pièce. Prévoir les appareils de cuisine à l’échelle du plan de travail, la vaisselle, les poubelles, les sanitaires, le linge et les objets personnels. Quatorze modèles du pack 1.16.0 dont deux variantes de lavabo, un canapé modulable, une table basse et une télévision. Vérifier le sens des objets, la vue vers l’écran et la place devant les sanitaires. [État des pièces et des contrôles](interieurs-2060/README.md). Vérifier sur client les proportions, l’éclairage, les angles étroits et l’escorte.

### Commerces et souterrains

- [ ] **87 · À vérifier** — Plan 6 avec 25 types d’établissements régionaux. Tester en partie les escortes, paiements et ravitaillements hors du centre. Quartiers vivants avant la catastrophe. Prévoir cafés, bars, restaurants, coiffeurs, vêtements, ateliers, garages, armureries, écoles, bibliothèques, mairies, banques, bureaux, églises, marchés, pharmacies, cliniques, commissariats, casernes, laboratoires, usines, chantiers, magasins de chasse, fermes, serres et camps. Adapter enseigne, mobilier et butin au lieu.
- [ ] **78 · À réaliser** — Refaire les commerces ordinaires, leurs vitrines, réserves et zones de caisse. Conserver exactement trois hypermarchés sans marque réelle. Prévoir une poissonnerie près de l’eau.
- [ ] **05 · À réaliser** — Hôtels avec accueil et chambres, centres commerciaux et parkings souterrains utilisables.
- [ ] **07 · Partiel** — Deux bunkers militaires. Deux dépôts avec plans existent. Ajouter des défenses actives et des accès sécurisés.
- [ ] **79 · À réaliser** — Ajouter un seul abri secret et un seul complexe souterrain en complément des deux dépôts militaires. Intégrer des maisons fortifiées.
- [ ] **88 · À vérifier** — Égouts. Répartir les bouches d’accès, élargir le canal en conservant un passage sec, raccorder les stations et les caves. Alterner obscurité et zones éclairées. Prévoir robinets, infectés rapides et réserves abondantes avec objets rares.
- [ ] **89 · À vérifier** — Galeries sous les commerces et bâtiments civiques. Relier les locaux techniques et les sous-sols. Vérifier les trajets aller-retour, les embuscades de Rampants et de Stalkers et les coffres rares sans bloquer les accès.

## Transports et véhicules

### Métro et quais

- [ ] **91 · À vérifier** — Métro. Conserver les cinq lignes centrales M1 à M5. Rames automatiques dans les deux sens, virages, rails en contrebas, arrêt de 10 secondes et ouverture du côté du quai. Les portes se ferment avant le départ. Préserver la vitesse accrue en trajet.
- [ ] **92 · À vérifier** — Rames accessibles à pied, sans clic ni siège obligatoire. Entrer en diagonale, circuler à bord et sortir par les portes ouvertes. Empêcher les traversées de la coque par les infectés. Une rame en marche blesse ceux qui restent sur les rails.
- [ ] **93 · À vérifier** — Stations. Grandes entrées, bancs dégagés, cloisons vitrées infranchissables pour les joueurs et les infectés. Traversée par les escaliers. Distributeurs payants de produits rares, eau, nourriture et fournitures à prix intermédiaires à élevés.
- [ ] **11 · À vérifier** — Rails et rames M6 à M9, 26 arrêts supplémentaires et quatre correspondances. Parcourir les boucles sur client Java et mobile.
- [ ] **12 · À réaliser** — Métro aérien, viaducs et stations extérieures adaptés aux dénivelés.

### Conduite et entretien

- [ ] **66 · Partiel** — **Arrêt silencieux.** Une pression sur Saut sans avancer ni reculer déclenche le freinage jusqu’à la coupure du moteur. Vérifier en partie. Couper et redémarrer le moteur en restant au volant. Afficher la commande et l’état. Zéro consommation et aucune émission de bruit à l’arrêt moteur coupé.
- [ ] **67 · Partiel** — **Intégrité du véhicule.** Jauge et message de réparation mis à jour. Remplacer les dégâts moteur par l’état du véhicule partout, y compris HUD, réparations, panneau et anciennes sauvegardes.
- [ ] **68 · Partiel** — **Attaques.** Les coups enregistrés sur les occupants retirent un point avant le bouclier. Vérifier les cas où les infectés restent bloqués contre la carrosserie sans atteindre l’occupant. Chaque attaque effective de chaque infecté retire un point de pourcentage d’intégrité à un véhicule occupé. Tester plusieurs agresseurs, les sièges passagers, la panne et le véhicule vide.
- [ ] **94 · À vérifier** — Conduite. Traverser les feuilles et les herbes, rester bloqué par les troncs et les murs. Empêcher les infectés de traverser l’habitacle. Autoriser les objets, notamment la nourriture. Protéger les occupants de la pluie contaminée et embarquer le civil escorté.
- [ ] **95 · À vérifier** — Entretien. Afficher essence et intégrité, remplir les jerrycans aux pompes et réparer avec un kit. Coffre arrière partagé. L’accélération et les dégâts augmentent le bruit. Les Sprinteurs et Bondisseurs attirés peuvent s’accrocher et ralentir le véhicule.
- [ ] **15 · À vérifier** — Garages, parkings, véhicules abandonnés et épaves irrécupérables. Aucune voiture coincée dans un logement.
- [ ] **13 · Partiel** — Remplacer les carrosseries par des modèles 3D originaux à l’échelle des rues, portes et passagers.
- [ ] **14 · À vérifier** — SUV, pickups, véhicules militaires, ambulances et camions. Définir maniabilité, places, coffre et consommation.
- [ ] **18 · À vérifier** — Sons par motorisation au ralenti, à l’accélération et au freinage. Réutiliser les sons validés si besoin. Choix A retenu pour la berline, la moto, la camionnette et le 4×4. Faire valider les futurs changements véhicule par véhicule. Conserver le son du métro.

### Port et magasins

- [ ] **16 · Partiel** — Hors-bord rapides, bateaux à moteur, embarcations militaires et de marais pilotables. Rafale et Roseau pilotables aux Brisants, en plus des trois modèles natifs. Essai humain à faire.
- [ ] **17 · Partiel** — Chariot roulant poussable en magasin. Le chariot transportable contient 216 cases. Préserver trois fois le stockage du sac.

## Créatures et horreur

### Traque et perception

- [ ] **96 · À vérifier** — Résonant. Aveugle, suit le dernier bruit entendu de très loin et pousse un cri strident. Vitesse de 1,5 fois celle du loup noir, saut de trois blocs, une apparition toutes les 10 minutes. Les individus s’accumulent jusqu’à leur mort.
- [ ] **97 · À vérifier** — Résonant en poursuite. Contourner les immeubles et monter les escaliers avant de casser un obstacle à la vitesse d’une pioche en cuivre. Permettre une descente vers un bruit du métro sans détruire les voies. Entendre les pas accroupis à moins de 10 blocs, sauf sur les surfaces silencieuses de la règle 81. L’immobilité coupe la piste. Les deux volets bruns s’écartent pendant l’écoute de dix secondes. Vérifier le rendu et la fermeture en client.
- [ ] **20 · Partiel** — Résonant brun. Ouvrir réellement la tête pendant ses dix secondes d’écoute immobile, balayer les environs et repartir dans le silence.
- [ ] **98 · À vérifier** — Némésis. Apparaître à 80–120 blocs, suivre les bruits de tirs, moteurs et alarmes entre quartiers, monter les escaliers et charger les obstacles fragiles en cas de blocage. Mémoriser les dégâts dominants pour adapter la résistance à la prochaine apparition et donner un indice sonore ou visuel.
- [ ] **99 · À vérifier** — Meute. Un Hurleur ou une alarme attire les Marcheurs et Sprinteurs vers la dernière position connue dans un rayon configurable. Certains infectés humains adultes peuvent ouvrir les portes. Exclure les animaux. Sans vue ni bruit, abandonner la recherche et s’éloigner.
- [ ] **81 · À vérifier** — Vérifier le silence de la marche sur herbe et sable, y compris face au Résonant, et les indications du radar. Distinguer sprint, armes et moteurs. La marche est muette, le sprint porte deux fois moins loin sur ces deux sols.
- [ ] **26 · À vérifier** — Sons uniques par espèce pour détection distante, proximité, chasse, cri d’alerte et mort. Tester l’atténuation à plusieurs distances et derrière les murs.
- [ ] **101 · À vérifier** — Animations d’alerte. Patrouille lente et voûtée, tremblements à la détection, gestes propres au Cracheur, Bondisseur, Briseur et Némésis. Synchroniser les poses avec le comportement réel.
- [ ] **27 · À réaliser** — Animations de déplacement, attaque spéciale, chute, écoute et mort. Ajuster silhouettes et couleurs.

### Espèces et territoires

- [ ] **100 · À vérifier** — Loups. Les loups noirs infectés courent plus vite qu’un joueur au sprint. Réduire de moitié les dégâts des loups blancs et noirs par rapport au réglage initial.
- [ ] **19 · Partiel** — Modèles originaux animés pour le Rat des drains, le Veilleur des cendres, le Naufragé du gel, le Dévoreur de vase et la Sonde des abysses. Corps natifs actuellement.
- [ ] **21 · À réaliser** — Crocodiles infectés à l’affût sur les berges et capables de sortir de l’eau.
- [ ] **22 · À réaliser** — Requins infectés attirés par le sang dans l’eau.
- [ ] **23 · À réaliser** — Léviathan rare en eau profonde, capable de renverser les bateaux.
- [ ] **24 · À réaliser** — Leurre lumineux forestier, avec explication crédible de la lumière et moyen de l’identifier.
- [ ] **25 · À réaliser** — Colosse en exosquelette industriel, capable de briser des obstacles en respectant les protections.
- [ ] **28 · À réaliser** — Habitants infectés identifiables par métier et quartier.
- [ ] **29 · À réaliser** — Territoires et migrations de hordes. Régler la fréquence, les capacités et les récompenses rares par espèce.
- [ ] **80 · À vérifier** — Calibrer les tailles, les animations, les sons et les collisions des modèles. Inventorier les fichiers disponibles et leurs droits avant intégration.

## Armes, équipements et défenses

### Sacs et équipement

- [x] **85 · Vérifié** — **Poids des sacs.** Depuis l’alpha.130, chaque sac porté multiplie la vitesse par 0,8. Inventaire, barre rapide, main secondaire et curseur comptent. Les sacs déposés et les chariots sont exclus. Les sacs restent indépendants et sans plafond supplémentaire. Le malus est réversible et ne concerne que Ground Zero.
- [ ] **65 · Partiel** — **Sac d’expédition.** Modèle 3D et aide ajoutés dans le pack 1.14.0. Clic droit en main principale pour ouvrir, puis fermer et faire Maj + clic droit pour changer de compartiment. Vérifier fermeture, décès, reconnexion et absence de duplication.
- [ ] **36 · Partiel** — Sacs 3D portés dans le dos et capacités variées. Conserver le sac d’expédition à 72 cases supplémentaires.
- [ ] **105 · À vérifier** — Jetpack. Diviser la consommation initiale par trois et afficher le niveau de carburant dès l’équipement.
- [ ] **136 · Partiel** — Parachute automatique porté dans l’inventaire ou les deux poches d’un sac d’expédition. Freinage et protection de la chute, jauge de 250 points, usure à l’ouverture puis par tranche de 10 blocs. Vérifier en jeu la réception, le dernier vol et le passage du jetpack à la chute libre.
- [ ] **135 · Partiel** — Afficher discrètement près du GPS les effets cumulés des manuels actifs. Quatre mises à jour par seconde hors pause, sans rangs achetés ni bonus de vague. Sans pack, ligne de texte en haut. Contrôler en jeu les changements de sac, l’échelle de l’interface et le repli Bedrock.
- [ ] **106 · Partiel** — Manuels. Bonus passifs cumulables par exemplaire unique dans l’inventaire, en main secondaire ou dans les deux poches de chaque sac à dos porté, sans lecture ni consommation. Retirer les bonus au dépôt du sac ou du livre et les rétablir à la récupération. Le chariot reste exclu. Les copies d’un même identifiant ne doublent pas le bonus.
- [ ] **34 · Partiel** — Quarante compétences de livres distinctes et cumulables. Les 40 volumes actuels couvrent cinq compétences. Éviter les doublons d’identité.
- [ ] **33 · Partiel** — Trente combinaisons complètes, chacune avec identité visuelle et pouvoir propres. Les 30 ensembles associent six familles de bonus à des spécialités différentes. Contrôler leur apparence et leur équilibre en partie.
- [ ] **35 · Partiel** — Vision thermique à travers les murs avec silhouettes et contraste infrarouge. 24 marqueurs privés dans les 64 blocs, 18 secondes de vision puis 6 secondes de recharge. Les silhouettes restent à faire.
- [ ] **37 · À réaliser** — Boucliers balistiques, drones et détecteurs de mouvement. Définir les limites d’usage, l’énergie et les contreparties.

### Combat et fortification

- [ ] **102 · À vérifier** — Tir au clic gauche. Conserver le rechargement, les effets de recul et le bruit des tirs. Les projectiles spéciaux tels que les roquettes gardent leur usage propre.
- [ ] **30 · Partiel** — Arsenal futuriste avec modèles spécifiques. Aube et Atlas utilisent des modèles existants. Balles universelles pour toutes les armes à balles.
- [ ] **31 · À réaliser** — Accessoires compatibles, silencieux, optiques et chargeurs. Vérifier le bruit et les statistiques réellement appliquées.
- [ ] **104 · À vérifier** — Leurres et pièges. Le leurre sonne 12 secondes et attire aussi Némésis. Le fumigène lumineux coupe la vue dans un rayon de huit blocs, étourdit les Smilers et signale la position. La mine de proximité est fabricable pour défendre les entrées.
- [ ] **32 · Partiel** — Cinq tourelles métalliques distinctes, balles, roquettes, lasers blanc, violet et rouge. Conserver tirs illimités, PV, destruction, recettes, rareté en armurerie et reprise des anciennes tours. Pendant les pannes, tout tir nécessite un groupe alimenté, y compris pour la mini-arbalète.
- [ ] **103 · À vérifier** — Canons laser sur sol plat. Portée de 20 blocs et ciblage automatique des ennemis. Violet rare, un tir par seconde et 20 impacts contre Némésis. Blanc plus accessible, un tir toutes les deux secondes et 30 impacts. Rouge, 15 impacts théoriques, un tir effectif par seconde à 20 TPS. Vérification sur Némésis à compléter.
- [ ] **108 · À vérifier** — Fortification. Revendiquer un bâtiment seul ou en équipe. Paliers visibles avec barricades, éclairage et établi avancé, puis coffre fortifié ou retour sécurisé. Fournir les outils nécessaires à la construction.
- [ ] **109 · À vérifier** — Sièges. Vitres brisées, fissures et barricades trouées par les Briseurs et explosions. Conserver les dégâts à la rénovation et au redémarrage jusqu’à réparation par un joueur. Respecter les zones protégées.
- [ ] **123 · À vérifier** — Alimentation des bâtiments. Générateurs au jerrycan, éclairage, alimentation des tourelles reliées et suppression des apparitions intérieures dans le bâtiment équipé. Le bruit attire des rôdeurs. Articuler ces effets locaux avec le rétablissement du quartier prévu en 73. En panne, les tours du bâtiment revendiqué dépendent de son propre groupe en marche.

## Survie et immersion

- [ ] **138 · Partiel** — Les civils escortés contournent les cloisons, franchissent les portes ouvertes et empruntent les escaliers dans les deux sens. Revérifier chaque pas si le passage se ferme. Reste à observer le suivi d’un groupe dans des immeubles occupés en partie réelle.

### Arrivée, orientation et progression

- [ ] **141 · Partiel** — Plan de la ville dans les chambres et séjours, 50 % par rangement avec place pour un objet courant. Point rouge personnel, quatre vues, métro M1 à M9, commerces, hôpitaux et filtres. Le viseur sélectionne une adresse ou un point libre pour le GPS, avec guidage routier et arrêt à quatre blocs. Confirmer la prise en main sur client Java et sur mobile.

- [ ] **38 · Partiel** — Première arrivée dans la rue aux portes de la ville. La transmission de six secondes indique le quartier et signale l’urgence de s’abriter. Elle peut être passée. Contrôler les interruptions sur un client.
- [ ] **110 · À vérifier** — Réveil. Aucun refuge central. Après l’arrivée initiale en rue, utiliser le dernier lit enregistré comme base. Pas d’arme à feu de départ. Autoriser un outil ou un couteau aléatoire. Le GPS guide vers le lit et les joueurs connectés visibles.
- [ ] **111 · À vérifier** — GPS. Toujours afficher le fond de carte, les rues et les repères utiles. Placer toutes les flèches directionnelles en dehors du cercle. Afficher en rouge les infectés visibles sans révéler les ennemis derrière les murs hors équipement spécial.
- [ ] **132 · À vérifier** — Manger émet un bruit de 6 blocs, boire de 4 blocs. Une consommation terminée déclenche un seul signal à l’endroit du joueur ou au robinet. Aucun signal de boisson pour un simple remplissage. Contrôler en partie les deux mains, les actions interrompues, les robinets et l’habitacle.
- [ ] **131 · À vérifier** — Ouverture manuelle d’une porte ordinaire, trappe ou portillon. Un bruit de 12 blocs part du seuil et alimente la jauge. Contrôler en partie les deux mains, les bottes silencieuses et les clics refusés. Conserver les portées propres aux accès spéciaux.
- [ ] **112 · À vérifier** — Infiltration. Jauge de bruit indiquant le risque d’être entendu et la fin de la recherche. Accroupi hors de vue, réduire la détection. Camouflage de 60 secondes contre les Marcheurs et Rampants, rompu par la course, un tir ou la pluie. Pulsations discrètes si une menace majeure invisible approche à moins de 15 blocs.
- [ ] **107 · À vérifier** — Progression. Passer de 50 à 200 vagues de menace, augmenter les PV et les dégâts des infectés à chaque vague. Permettre de renforcer vie, force, endurance et mobilité avec les compétences et le butin. Prévoir bottes de vitesse et bottes silencieuses trouvables.
- [ ] **119 · À vérifier** — Extraction. Une balise sur un toit civique ou une place lance deux minutes d’alarme avec fusée. Intensifier les vagues et attirer Némésis. À l’issue du délai, les survivants présents conservent leur butin, reçoivent progression et schémas rares et retournent au dernier lit.
- [ ] **45 · Partiel** — Galerie réservée aux skins de survie. Le filtre du panneau doit devenir un catalogue contrôlé, y compris côté serveur.
- [ ] **46 · À réaliser** — Écran d’accueil, présentation de la partie et chargement personnalisés dans les limites du client vanilla.

### Survivants et compagnons

- [ ] **39 · À vérifier** — Civils en détresse. Améliorer les animations et distinguer les cris de fuite et de morsure des adultes et enfants. Transformation dix secondes après la chute.
- [ ] **69 · Partiel** — **Évacuation.** Trajet vers l’hôpital du centre implémenté. Tester le parcours complet en groupe et ajouter des cliniques. Accompagner une personne secourue jusqu’à un hôpital ou une clinique. À proximité de l’entrée elle rejoint le bâtiment, disparaît et donne systématiquement une récompense très rare annoncée à l’écran. Garantir une seule attribution même en groupe, inventaire plein ou reconnexion.
- [ ] **70 · À vérifier** — **Fin des employés.** Retirer les anciens ordres de travail, postes, explorations, menus et résidus de recrutement. Conserver la fuite et l’escorte temporaire.
- [ ] **120 · À vérifier** — Compagnons. Le chien prévient son maître à moins de 20 blocs des Stalkers et Smilers dissimulés. Sur ordre ou avec un os, il guide vers le butin non fouillé. Cheval discret, effrayé par les hurlements et explosions proches. Neuf cases de sacoches par animal apprivoisé.
- [ ] **40 · À réaliser** — Radios abandonnées, messages de détresse, indices et journaux.
- [ ] **41 · À réaliser** — Missions scénarisées et progression vers l’origine du virus.

### Santé, provisions et économie

- [ ] **113 · À vérifier** — Infection. Tripler la durée d’incubation initiale. À 25 %, fièvre et soif accrue. À 50 %, toux audible par les infectés. À 80 %, hallucinations, vision tunnel et vitesse augmentée de 15 %. Retirer les effets après guérison.
- [ ] **133 · Partiel** — À la mort, seuls les sacs d’expédition et leurs poches intactes restent récupérables. Le reste est perdu, chariots compris. Chaque sac peut être repris une seule fois par un survivant à proximité, sans condition d’équipe, dans les dix minutes de jeu actif suivant le décès. Les anciennes règles de partage restent réservées aux dépôts antérieurs. Vérifier deux joueurs concurrents et le cas 114.
- [ ] **114 · À vérifier** — Mort à 100 % d’infection. Un Revenant reprend l’apparence et l’équipement du joueur. Son sac reste verrouillé jusqu’à la défaite du porteur. Préserver le délai de récupération et éviter les doubles retraits.
- [x] **140 · Vérifié** — La consommation du sprint vaut 1,10 fois celle de la marche. La fièvre double les deux valeurs dès 25 % d’infection.
- [ ] **115 · À vérifier** — Soif. Rendre l’eau rare, conserver les distributeurs et trouver parfois de l’eau ou une fiole vide en habitation. Boire directement au robinet domestique ou remplir une fiole à la maison et dans les égouts. Une fiole du robinet rend 50 points comme l’eau scellée, sans effacer le risque sanitaire.
- [ ] **116 · À vérifier** — Restaurants et bars. Davantage de vivres et de boissons. Bière, vodka et whisky donnent une minute d’ivresse et divisent les dégâts reçus par deux sans cumul. La bière hydrate deux fois moins que l’eau, soit 25 points. Distinguer l’alcool médical.
- [ ] **63 · Partiel** — **Butin.** Les contenants ordinaires reçoivent un complément commun. Les réserves souterraines spéciales, distributeurs, dépôts et anciens stocks ont des règles distinctes. À chaque première fouille ou réassort, viser au moins la moitié des cases occupées dans les conteneurs de butin. Préserver les dépôts et les 25 minutes de jeu actif entre réassorts. Pas de remplissage exploitable en rouvrant la caisse.
- [ ] **64 · À vérifier** — **Rareté.** Objets communs majoritaires, peu de rares et très peu d’exceptionnels. Respecter le lieu et la pièce, conserver les exclusivités payantes. Contrôler la distribution sur de nombreux tirages.
- [ ] **122 · À vérifier** — Butin local. Davantage d’armes en habitation, avec une cible de trois maisons sur dix pour le pistolet. Varier la rareté des étages et enrichir caves et greniers. Boutiques de vêtements fournies, pièces d’exception payantes. Garder les médicaments, outils, vivres et munitions cohérents avec les établissements.
- [ ] **44 · À vérifier** — Pièces physiques, prix, commerces, achats et revente. Préserver les soldes et les objets existants.
- [ ] **121 · À vérifier** — Économie. Plusieurs comptoirs rachètent tout type d’objet en dessous de son prix d’achat. Fixer un prix pour les objets sans référence et mieux valoriser les lingots, surtout l’or. Varier les tarifs des distributeurs de rue pour un même produit. Réserver les offres très rares et coûteuses à des machines distinctes. L’alpha.149 distribue des pièces du réseau et accepte les anciens billets à parité.

### Météo, courant et ambiance

- [ ] **72 · Partiel** — **Coupure électrique.** Remplacer la nuit d’éclipse dans le jeu, les commandes, les réglages, le panneau et la démo. Déclenchement nocturne uniquement. Une coupure persiste à l’intérieur jusqu’au rétablissement du quartier. Le verrou des six appareils est actif pendant l’éclipse et les pannes locales. Le remplacement de la météo et la persistance de la panne restent à faire.
- [ ] **73 · Partiel** — **Groupes électrogènes.** Objets trouvables et fabricables. Un groupe alimenté rétablit uniquement son quartier. Gérer plusieurs groupes, l’épuisement du carburant, les redémarrages et les chunks déchargés. Les groupes des bases alimentent déjà les tours de leur équipe dans le même secteur. La coupure arrête les tours privées de groupe.
- [ ] **74 · À réaliser** — **Lumière autonome.** Bougies, torches et autres éclairages non électriques restent visibles dedans et dehors pendant une panne. Tester aussi les limites entre quartiers.
- [ ] **43 · Partiel** — Réseau électrique à restaurer quartier par quartier. Appliquer les règles 72 à 74.
- [ ] **71 · Partiel** — **Neige.** Durée par défaut portée à huit minutes et voile de neige local sur les sols exposés. La fonte est immédiate à la fin de la vague. Allonger la vague de froid. Accumulation visible à ciel ouvert pendant les précipitations et fonte progressive. Préserver les intérieurs, les rails, les accès et les constructions.
- [ ] **42 · À réaliser** — Tempêtes de sable, blizzards et brouillard localisés par région.
- [ ] **117 · À vérifier** — Pluie contaminée. Exposer les sources extérieures au risque d’infection. Permettre la purification et protéger les joueurs réellement à l’intérieur ou en véhicule. Vérifier les seuils, toitures et entrées.
- [ ] **118 · À vérifier** — Horde migratoire. Au moins 30 infectés suivent un axe routier avec grondement distant. Favoriser le silence et les lampes éteintes. Dans le brouillard dense, rendre la lampe utile et vérifier la fuite des Stalkers et Smilers exposés à son faisceau.
- [ ] **47 · À réaliser** — Ambiances sonores locales et transitions intérieur, rue, métro, égout, forêt et eau.
- [ ] **129 · À vérifier** — Ambiance. Teinte rouge, ruines envahies par la végétation et lumières naturelles sur les modèles. Cartes normales et spéculaires LabPBR pour armes, véhicules et créatures. Effets d’infection sans dépendance client obligatoire. Shaders facultatifs.

## Administration et performances

### Accès mobile

- [ ] **134 · Partiel** — [Android et iOS](../site/src/content/docs/guides/mobile.md) avec compte Xbox autorisé, sans mod client. Même Val et même Ground Zero, profils Java et Bedrock distincts. Vérifier la connexion sur téléphone, les commandes tactiles, les transports, le GPS et la reconnexion. Pack Bedrock à adapter.

### Cartes et suivi en direct

- [ ] **54 · Partiel** — **Carte invisible sur le site.** Sélecteur et vue de secours ajoutés. Après reconstruction, afficher une vue exploitable même sans image de terrain ou si BlueMap est indisponible. Afficher l’état réel et le moyen de relancer le rendu.
- [ ] **55 · Partiel** — **2D et 3D périmées.** Clés de cache par génération et option de calcul 4 800 blocs. Vérifier le temps du rendu intégral. Invalider les rendus et tuiles d’une autre génération. Afficher la date, la couverture et l’avancement. Contrôler le cache du navigateur.
- [ ] **56 · Partiel** — **Visibilité administrateur.** Les commandes Lieux et Métro pilotent aussi les repères natifs BlueMap. Conserver toutes les couches, y compris les infectés, les sous-sols et les quartiers éloignés. Les rendre activables séparément. Priorité au fonctionnement des deux cartes.
- [ ] **48 · Partiel** — Carte satellite couvrant toute la nouvelle ville avec repères exacts. Le schéma express sert à l’orientation.
- [ ] **125 · À vérifier** — Surveillance en direct. Carte et radar avec bruit, chaleur, largages, sièges, véhicules et positions des infectés. Réserver les vues complètes aux administrateurs. Vérifier les couches du métro et des égouts et le rafraîchissement après reconstruction.
- [ ] **126 · À vérifier** — Fiche joueur. Jauges de vie, soif, infection aux seuils 25, 50 et 80 %, camouflage, armes, sac et jetpack près de l’avatar. Localiser le sac ou le Revenant, soigner, téléporter vers un équipier et envoyer un message privé.
- [ ] **49 · À réaliser** — Bestiaire 3D animé avec statistiques réelles, rareté, capacités, butin et tests administrateur.
- [ ] **127 · À vérifier** — Bestiaire et catalogue. Lire les statistiques du serveur, afficher faiblesses, sensibilité, attaques et adaptation de Némésis. Permettre une apparition de test près d’un joueur. Comparer deux armes avec dégâts, cadence, recul, bruit, munitions et recettes. Synchroniser la démo.
- [ ] **82 · À vérifier** — Garder les vues 2D et 3D des objets, véhicules et créatures synchronisées avec le pack. Revoir la lisibilité des icônes et les aperçus manquants.
- [ ] **128 · À vérifier** — Radio d’urgence. Journal filtrable pour extractions, zombifications, pannes de générateur, coupures et alarmes. Notifications sur abonnement pour sièges et largages. Diffusion de messages en jeu avec signal sonore.

### Gestion et qualité

- [ ] **124 · À vérifier** — Panneau. Distinguer le Val d’Aube et Ground Zero, leurs sauvegardes et leurs restaurations. Proposer nouvelle partie complète, ville neuve avec progression conservée et remise à zéro des vies comme actions distinctes. Ne jamais effacer les données du second mode.
- [ ] **130 · À vérifier** — Identité visuelle. Logo chat et canard dans la liste des serveurs, tableau de bord Minecraft en 2D et variante horrifique pour Ground Zero. Préserver les images des créatures du Val d’Aube, contrôler la téléportation et distinguer un problème de session d’un problème serveur.
- [ ] **50 · À réaliser** — Réglage des populations par quartier, espèce et plage horaire.
- [ ] **51 · À réaliser** — Éditeur de bâtiments depuis le panneau. Prévisualiser les conflits, les réserves et les protections avant application.
- [ ] **52 · À réaliser** — Mesurer le temps de génération, les ticks, la mémoire et les déplacements rapides sur la nouvelle superficie. Publier le protocole et les résultats.
- [ ] **53 · À réaliser** — Audit automatique des parcours, lits, étages, portes, collisions, véhicules, limites de chunks et conteneurs sur plusieurs graines.
- [x] **83 · Vérifié** — Publier le guide, la démo et la page dédiée aux inspirations sur GitHub Pages. Conserver les crédits sur cette page.
- [x] **84 · Vérifié** — Reconstruire l’Estuaire sur le VPS et supprimer les anciennes sauvegardes propres à Ground Zero. Génération 10. Préserver les archives communes contenant le Val d’Aube.

## Mise à jour du fichier

Pour une nouvelle règle, prendre le prochain numéro libre et l’insérer dans son thème. Pour une correction, conserver son numéro et préciser ce qui change. Mettre à jour la décision correspondante et les totaux. Cocher uniquement après contrôle, avec version et limites dans le journal.

## Journal de validation

**31 décembre 2026 · alpha.151** — Règles 09, 57–61, 63–64 et 86. Sur chaque copie isolée de Paper 26.4 et 26.3, 794 tests JUnit, 120 contrôles SelfTest et HorrorSelfTest réussis. Vérification du sens des objets dans quatre orientations à partir des transformations Paper, du mur derrière les WC, de l’axe canapé-écran, des accès de face et des migrations partielles avec conservation des dépôts. Les [23 bâtiments témoins](interieurs-2060/parcours.html) regroupent 104 logements, 104 télévisions, 104 WC et 1 736 destinations. Parcours contrôlés dans Chrome, avec captures sur ordinateur et en largeur de téléphone. Il reste à observer les modèles dans le client Minecraft et à vérifier le passage d’un civil en situation de jeu.

**31 décembre 2026 · alpha.150** — Règles 09, 57–61, 63–64, 72–74, 86, 115, 122 et 132. Sur copies isolées, 790 tests JUnit sur chaque version, 26.4 et 26.3. Les deux versions passent les 120 contrôles SelfTest et HorrorSelfTest. L’audit de génération vérifie notamment 1 958 parcelles centrales et 32 280 robinets. Essais de rénovation avec anciennes tablettes, raccords de chunks, conflits et dépôts. Les [23 exemples du centre](../structures/foyers/README.md) donnent 1 000 destinations contrôlées depuis le seuil. VPS 26.3 en alpha.150, scénario ouvert et base opérationnelle après sauvegarde. Pack 1.15.0 vérifié en HTTPS. Contrôle visuel et déplacement d’un joueur accompagné en conditions réelles à poursuivre.

**27 décembre 2026 · activation alpha.149** — [Contrôle de production et de publication](ground-zero-refonte.md#contrôle-après-publication-du-27-décembre-2026). Génération 15 et progression conservées. Les vingt maquettes sont consultables sur Pages, hors de la partie active.

**27 décembre 2026 · alpha.149** — [Registre et preuves de la refonte](ground-zero-refonte.md#livraison-alpha149). Sur chaque copie jetable de Paper 26.3 et 26.4, les trois modules compilent, 784 tests JUnit et 118 contrôles SelfTest réussissent, HorrorSelfTest et TurretSelfTest également. Pendant la suite exhaustive, une alerte de dix secondes par version a signalé un blocage du thread de test. L’audit porte sur 6 560 façades par graine, 98 et 100 variantes de services échantillonnées, les souterrains et le port. Le panneau affiche les treize véhicules de démonstration en vue d’ensemble à 390 et 1 280 px. La prise en main et les performances en présence de plusieurs joueurs restent à confirmer.

**27 décembre 2026 · alpha.146** — Règles 44, 87, 121 et 138. Le plan 6 distribue 2 779 établissements de 25 types dans 169 secteurs habités de la Vallée, dont 169 épiceries, 153 cliniques, 144 stations et 138 banques. Les deux copies isolées ont passé 761 tests JUnit, 110 contrôles SelfTest et HorrorSelfTest. L’audit a parcouru 6 560 façades par graine et échantillonné les blocs de 98 et 100 combinaisons métier/orientation. Une alerte de 10 secondes a été observée sur la copie 26.4 pendant la suite complète, réservée aux tests. Les paiements, escortes et interactions de chaque nouvelle enseigne restent à confirmer en multijoueur.

**27 décembre 2026 · alpha.145** — Règles 66 et 141. Sur chaque copie isolée de Paper 26.3 et 26.4, 760 tests JUnit, 110 contrôles SelfTest et HorrorSelfTest réussis. Vérifications du freinage, de la reprise, du viseur, de la bordure et de la sélection. Prise en main à confirmer en jeu.

**27 décembre 2026 · alpha.144** — Port des Brisants. Sur chacune des copies jetables de Paper 26.3 et 26.4, 757 tests JUnit, 110 contrôles SelfTest et HorrorSelfTest réussis. Parcours des cinq navires, de 74 entrepôts, de 6 560 façades et de cinq dépôts. Selon la graine, 1 002 ou 988 lots de la couronne et 2 008 ou 1 958 parcelles centrales contrôlés. Les [contrôles diffèrent selon les familles](../structures/brisants/README.md). Sept maquettes et 100 tonneaux par version vérifiés par lecture du NBT. Les essais à la nage, le collage WorldEdit et la visite visuelle restent à faire.

**27 décembre 2026 · alpha.143** — M6 à M9. Sur chacune des copies isolées de Paper 26.3 et 26.4, 756 tests JUnit, 109 contrôles SelfTest et HorrorSelfTest réussis. Les tampons de génération couvrent les 22 ascenseurs, les rails des 26 stations et les quatre liaisons à pied. Le panneau passe 69 tests et les outils d’administration 66. Vérification du trajet Serrières → Chantiers et des 22 destinations du panneau dans Chromium à 390 et 1 280 px. La traversée intégrale en client reste à confirmer.

**27 décembre 2026 · alpha.142** — Plan de la ville. Sur chaque copie isolée de Paper 26.3 et 26.4, 755 tests JUnit, 108 contrôles SelfTest et HorrorSelfTest passent. Les quatre vues ont été générées sans charger de chunk. Les deux graines de test donnent 2 304 et 2 367 adresses publiques. Le rendu dans le guide montre la graine 4242 avant conversion à la palette du client.

**27 décembre 2026 · alpha.141** — Le calcul précédent pouvait s’arrêter à 6 144 blocs ou ignorer une borne éloignée de la chaussée. Le test GPS rejoint désormais la route des 22 destinations depuis le centre. La limite de recherche reste à 80 000 visites. Sur les longs trajets, le guidage peut proposer un détour. Le dernier segment à pied est indicatif. Les 752 tests JUnit, les 107 contrôles SelfTest et HorrorSelfTest passent sur les deux versions de Paper.

**Déploiement de la Vallée** — [PR 129](https://github.com/drslid/DuckCatMine/pull/129). Deux sauvegardes complètes ont précédé le remplacement du terrain. La génération 12 a conservé les profils, les points et les 82 vies enregistrées, avec la vague 30 et la menace inchangées à la reprise. La bordure mesurée fait 15 360 blocs. Les constructions et anciens points de réveil appartiennent à la génération 11.

**27 décembre 2026 · alpha.140** — Sur la graine 4242, ValleyTest parcourt les 4 215 681 blocs de chaussée du plan en une seule composante et contrôle les profils en travers. Le contrôle Paper vérifie 22 bornes, les portes et les réserves de cuisine de 20 variantes ainsi que 86 tronçons échantillonnés. Sur chaque copie isolée de Paper 26.3 et 26.4, 751 tests JUnit, 107 contrôles SelfTest et HorrorSelfTest passent. Les 22 destinations ont été sélectionnées dans Chromium à 390 et 1 280 px. Il reste à parcourir la région en conditions de jeu.

**27 décembre 2026 · alpha.139** — ThirstServiceTest vérifie le rapport entre marche et sprint pour trois durées de jauge et InfectionRulesTest contrôle la fièvre dès 25 % ainsi que les stades suivants.

**27 décembre 2026 · alpha.138** — EscortRouteTest couvre un détour à contre-sens, deux étages superposés et un passage condamné. Sur Paper 26.3 isolé, le civil franchit une porte ouverte après un détour, s’arrête si elle se ferme, puis monte et redescend deux marches. La recherche est limitée à 640 nœuds par civil et par seconde.

**27 décembre 2026 · alpha.137** — SelfTest vérifie les manuels dans deux sacs, en main secondaire et dans les deux poches, dont la dernière case de la poche ouverte. Il contrôle le cumul, les doublons, les anciens livres consommés et la disparition des bonus au dépôt. Reste à observer sur client le GPS pendant un échange de sacs entre deux survivants.

**27 décembre 2026 · alpha.136** — Sur la graine 4242, RoadAudit relie 3 064 353 cases dont 22 687 sur pont. Il vérifie 4 381 tronçons et 8 826 transitions de niveau. Sur Paper 26.3 et 26.4 isolés, 745 tests JUnit du module, 105 contrôles SelfTest dont les sondes routières sur 82 tronçons, et HorrorSelfTest réussis. Le contrôle exhaustif porte sur le plan. Les sondes vérifient le rendu de blocs après génération par échantillonnage.

- **Alpha.128** — [PR 113](https://github.com/drslid/DuckCatMine/pull/113) et [PR 114](https://github.com/drslid/DuckCatMine/pull/114). Génération testée sur copies isolées de Paper 26.3 et 26.4. Vérifications des stations, des dépôts, des trois hypermarchés et des embarcations. Plan express testé à 390 et 1 280 px. Les problèmes de carte et d’habitabilité signalés après la livraison restent ouverts.

- **Alpha.129** — 732 tests JUnit du plugin sur chaque version de Paper, 103 contrôles SelfTest et HorrorSelfTest réussis sur les deux copies isolées. Les 18 tests du pack passent. Contrôle du panneau avec Chromium à 390 et 1 280 px. La sauvegarde du 27 décembre 2026 à 16 h 23 précède le redémarrage. Cette version ne redessine pas les quartiers existants.
- **Cartes de la génération 10** — Rendu 2D central de 1 920 × 1 920 blocs terminé en 170 secondes sur le VPS. Rendu 3D BlueMap réactivé en présence de joueurs. Les secteurs non calculés restent noirs pendant le traitement.
- **Alpha.130** — [PR 116](https://github.com/drslid/DuckCatMine/pull/116). 733 tests JUnit, 103 contrôles SelfTest et HorrorSelfTest réussis sur les copies isolées de Paper 26.3 et 26.4. Vérification du facteur de vitesse et du retrait du malus sur une entité témoin.
- **Alpha.131** — 734 tests JUnit, 103 contrôles SelfTest et HorrorSelfTest réussis sur les copies isolées de Paper 26.3 et 26.4. Un infecté témoin a localisé les deux moitiés au même seuil. Le clic d’un joueur en partie reste à vérifier.
- **Alpha.132** — 735 tests JUnit, 103 contrôles SelfTest et HorrorSelfTest réussis sur les copies isolées de Paper 26.3 et 26.4. Un infecté témoin a entendu un repas à 5 blocs et une boisson à 3 blocs, mais a ignoré la boisson à 5 blocs. La consommation réelle par un joueur reste à contrôler.
- **Alpha.133** — 737 tests JUnit et 104 contrôles SelfTest ainsi que HorrorSelfTest réussis sur les copies isolées de Paper 26.3 et 26.4. Filtrage des sacs, conservation des poches, migration des dépôts privés, délai du mode difficile et refus des retraits concurrents contrôlés. Le test avec deux joueurs réels reste à faire.
- **Alpha.134** — 739 tests JUnit, 104 contrôles SelfTest et HorrorSelfTest sur les deux versions de Paper. Largeur du GPS, cumul des manuels et retrait contrôlés. Affichage à vérifier dans le client.
- **Alpha.135** — Sur la copie de Paper 26.3, 741 tests JUnit, 105 contrôles SelfTest et HorrorSelfTest réussis. Vérification du parachute dans le second compartiment et de l’ajout de la recette à une ancienne installation. Saut réel à vérifier.
