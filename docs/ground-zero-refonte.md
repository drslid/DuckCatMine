# Ground Zero · registre de la refonte 2060

Point de départ du 27 décembre 2026, main propre 24e3a48, alpha.148. Ce registre complète [les 142 règles](ground-zero-suivi.md). Les identifiants ci-dessous décomposent ce lot sans renuméroter les règles historiques. Une mention de classe indique une piste vérifiable, pas une recette réussie. P0 bloque la livraison du lot concerné, P1 jouabilité, P2 extension. Les statuts « en cours » incluent les fonctions partielles.

**Décision A01 du propriétaire** — Conserver la taille actuelle. Remplace la nouvelle demande ×14. Bordure de 15 360 blocs, 235,9296 km² à un bloc par mètre. Le seuil historique de 14 × 1 200² vaut 20,16 km². Une zone dense inclut jardins et routes et ne mesure pas l'emprise du bâti. Aucun déplacement de la bordure ni reconstruction implicite.

**Socle et risques** — Java 25, Paper 26.4 build 65 alpha dans le dépôt, compatibilité 26.3 séparée pour le VPS. Générateur FLAT par chunks, plan Estuaire 6, cellules de 48, cartes du jeu et du panneau distinctes. Les modèles du pack utilisent six parties pour les rigs et les véhicules des Display Entities. Aucun mod client requis. Toute géométrie modifiée doit rester versionnée avec ses stocks et ses accès. Éviter les lectures de chunks voisins, les entités sans limite et la réécriture des inventaires classiques. Les deux pièces jointes ont la même empreinte SHA-256 84bea51cac4bb4c87809b9e2978de22f16e34cffd2c9891c416278cc162ea964. Le répertoire joint contient seulement le texte. Aucun modèle, son ou schéma sous licence fourni.

| ID | Priorité | Dépend de | Système et critère de réception | Statut | Preuve ou reste à faire |
|---|---|---|---|---|---|
| P00 | P0 | — | Rejouer les trois builds, JUnit, SelfTest et HorrorSelfTest isolés avant travaux | vérifié | Référence alpha.148, journal P00 ci-dessous |
| A01 | P0 | P00 | Valley, bordure actuelle et mesure séparée urbanisation | en cours | 75, décision ci-dessus |
| A02 | P1 | A01 | Terrain, forêt, relief, climats et eau échantillonnés par région | planifié | 76, vérifier ruptures |
| A03 | P1 | A01 | MetroNetwork, 9 lignes, correspondances, accès, collisions et trajets réels | en cours | RegionalMetroTest, parcours client à faire |
| A04 | P1 | A02 | StreetPlan, ponts et chemins continus, accès au port et aux épaves | en cours | 90, vérifier pente et portes inondées |
| A05 | P1 | A02 | UrbanDetails, lianes et reconquête sans obstruction ni surcoût excessif | planifié | Mesurer sur secteurs témoins |
| A06 | P1 | A02 | ValleySites, densité des lieux uniques et territoires par habitat | planifié | Mesurer répartition et répétition |
| B01 | P1 | A06 | Quartiers nommés du centre 2060 au littoral, palettes et classes reconnaissables | en cours | 77, comparer les témoins |
| B02 | P1 | B01 | Interiors, 20 plans de maison supplémentaires distincts et meublés | planifié | Ne pas recompter les 20 historiques, 86 |
| B03 | P2 | B01 | Maisons, tours inclinées localisées, hôtels, commerces, caves facultatives et ≤3 cabanes | planifié | AccessAudit et comparaison des silhouettes |
| B04 | P1 | A06 | Deux dépôts militaires protégés et cartes de découverte, au plus un abri secret | en cours | 79, vérifier défenses et cartes |
| B05 | P1 | A06 | Trois hypermarchés originaux et magasins avec caisse, vitrine et réserve | en cours | 78, vérifier plan 6 et enseignes |
| B06 | P1 | B03 | PlaceLoot, JSON par fonction, réassort sans écraser les dépôts | en cours | 63, 64, 122, vérifier rareté et usages |
| B07 | P0 | A02 | Prototypes par région, portes, éclairage, parcours, densité et coût | planifié | Validation propriétaire avant généralisation |
| C01 | P1 | A01 | Entrée de rue et récit d'urgence uniquement au premier accueil | en cours | 38, tester reprise et interruption |
| C02 | P1 | C01 | SurvivorService, fuite, escortes, chute et conversion à 10 s sans travail recruté | en cours | 39, 138, vérifier pause et morsure |
| C03 | P2 | C02 | Cris distincts par profil et état, animation de chute | à étudier | Écoute client nécessaire |
| D01 | P0 | P00 | NoiseService, pas muets herbe et sable, portes audibles | en cours | 81, 97, 131, vérifier Résonant |
| D02 | P1 | D01 | Atténuation, variation loin, près et appel par espèce | en cours | Mesure puis écoute en intérieur et extérieur |
| D03 | P1 | D01 | Résonant brun, écoute immobile tête ouverte 10 s, départ au silence | en cours | 97, tester posture et poursuite |
| D04 | P1 | A06 | SpawnDirector, territoires, rareté, son et butin par profil | à étudier | Propositions D10–D23 avant introduction |
| E01 | P1 | P00 | TurretService, balles et roquettes métalliques à munitions illimitées | en cours | 32, comparer acquisition, PV, alliés et coûts |
| E02 | P1 | E01 | LaserCannon, trois puissances et couleurs, portée et cadence distinctes | en cours | 32, vérifier les trois séquences |
| E03 | P1 | E01 | Coupures électriques et générateurs, persistance des anciennes tours | bloqué | 32, 72, 73 et 123, arbitrage ouvert |
| E04 | P1 | P00 | FieldGear, 30 ensembles complets avec pouvoir propre | en cours | Six familles existantes, distinguer les profils |
| E05 | P1 | P00 | 40+ manuels cumulables, bornes, UUID, HUD, sacs et reprise | en cours | 106, contrôler copies et sauvegarde |
| E06 | P1 | P00 | Armes et munitions universelles, migration et aide, projectiles spéciaux séparés | en cours | 102, tester rechargement et anciennes piles |
| E07 | P1 | P00 | Sac porté, 36 + 72 = 108 cases nominales, poids et rareté | en cours | 85, 133, vérifier rendu et perte |
| E08 | P1 | P00 | Thermique privée à travers murs, portée, énergie, contraste et coût bornés | en cours | 35, marqueurs existants, comparer au GPS |
| E09 | P2 | E07 | Chariot 3 × 72 = 216, déplacement, dépôt et retrait uniques | en cours | 17, mobilité à réaliser |
| F01 | P1 | P00 | Flotte civile et militaire, sons autorisés, épaves, parkings et garages | en cours | alpha.148, essai en conduite à compléter |
| F02 | P1 | A02 | Embarcations pilotables eau libre et chenal, modèle rapide et HUD | planifié | 16, trois coques natives au port |
| F03 | P1 | B05 | Trade, pièces, conversion sans perte, vente sous prix d'achat et stocks | en cours | 121, vérifier anciens soldes |
| F04 | P0 | F01 | VehicleService, aucun véhicule coincé en habitation | en cours | Test d'obstruction de garage et volume libre |
| G01 | P0 | P00 | Site, guide, démo et publication Pages alignés sur la livraison | planifié | Vérifier build et diffusion |
| G02 | P0 | P00 | Page dédiée et état réel des 158 URL, provenance, licences | en cours | 83, rapprocher URL par URL |
| G03 | P1 | C01 | Écran d'accueil Ground Zero cohérent et accessible | planifié | Vérifier lisibilité et reprise |
| G04 | P0 | P00 | Sauvegarde, migration, retour arrière sans toucher au Val | en cours | Aucun effacement prévu |
| G05 | P0 | P00 | Intégration, nouveau monde, reprise, charge et sessions réelles | planifié | Isoler de la production |
| D10 | P2 | G02 | Zombie biologique, évaluer habitat, aptitude, gabarit, son, butin, risque et coût | à étudier | Fichier source et licence absents |
| D11 | P2 | G02 | Forêt de cauchemars (ambiance), évaluer habitat, aptitude, gabarit, son, butin, risque et coût | à étudier | Fichier source et licence absents |
| D12 | P2 | G02 | Grande silhouette, évaluer habitat, aptitude, gabarit, son, butin, risque et coût | à étudier | Fichier source et licence absents |
| D13 | P2 | G02 | Rat des égouts, évaluer habitat, aptitude, gabarit, son, butin, risque et coût | à étudier | Fichier source et licence absents |
| D14 | P2 | G02 | Troll massif, évaluer habitat, aptitude, gabarit, son, butin, risque et coût | à étudier | Fichier source et licence absents |
| D15 | P2 | G02 | Boss, évaluer habitat, aptitude, gabarit, son, butin, risque et coût | à étudier | Fichier source et licence absents |
| D16 | P2 | G02 | Léviathan, évaluer habitat, aptitude, gabarit, son, butin, risque et coût | à étudier | Fichier source et licence absents |
| D17 | P2 | G02 | Crocodile, évaluer habitat, aptitude, gabarit, son, butin, risque et coût | à étudier | Fichier source et licence absents |
| D18 | P2 | G02 | Cerf lumineux, évaluer habitat, aptitude, gabarit, son, butin, risque et coût | à étudier | Fichier source et licence absents |
| D19 | P2 | G02 | Gobelin, évaluer habitat, aptitude, gabarit, son, butin, risque et coût | à étudier | Fichier source et licence absents |
| D20 | P2 | G02 | Golem, évaluer habitat, aptitude, gabarit, son, butin, risque et coût | à étudier | Fichier source et licence absents |
| D21 | P2 | G02 | Demogorgon, évaluer habitat, aptitude, gabarit, son, butin, risque et coût | à étudier | Fichier source et licence absents |
| D22 | P2 | G02 | Requins infectés, évaluer habitat, aptitude, gabarit, son, butin, risque et coût | à étudier | Fichier source et licence absents |
| D23 | P2 | G02 | Hollow, évaluer habitat, aptitude, gabarit, son, butin, risque et coût | à étudier | Fichier source et licence absents |

## Ordre et sauvegarde

P00 et inventaire → contrats de données et tests → échantillons régionaux avant extension → lots de jeu indépendants → intégration sur copies jetables → guide, publication et contrôle. Les versions existantes de la ville restent sur leur plan. Ne pas modifier le terrain de production pendant ces contrôles.

Avant une migration réelle, relever le chemin de dimension depuis Paper et vérifier identité PDC, génération et base. Avec save-all flush, contrôler la fraîcheur de data/plugins/DuckCatApocalypse/backup/apocalypse-snapshot.db. Conserver une archive complète hors du répertoire des mondes avec dimension, profils, configuration, pack et JAR correspondant. Vérifier intégrité de l'archive, somme, PRAGMA integrity_check et démarrage restauré hors ligne sur copie. Ne pas promouvoir le snapshot par-dessus une base active. Si échec, arrêter Paper et remettre ensemble dimension, profils et base de même génération avec la version précédente. Aucune suppression permanente sans accord explicite. Ne jamais effacer world/ ou les archives communes.

### P00 · référence avant changement

- Copie jetable Paper 26.4 build 65, Java 25 Docker hors réseau pour Maven. `mvn -o -B -f <module>/pom.xml clean package` pour towers et welcome, `clean verify` pour apocalypse, trois succès, 765 JUnit sans échec, erreur ni omission.
- `scripts/apocalypse-test.sh selftest` donne 116 OK, 0 échec. `scripts/apocalypse-test.sh cmd 'apocalypse admin horror-selftest'` avec vérification de l'identifiant et du JSON réussie. Traces locales non versionnées sous `.cache/refonte149/base*`. Aucun client connecté.
- Les contrôles serveur ne valident pas la perception visuelle ni l'équilibre multijoueur. La taille est décidée. La validation des témoins régionaux précédera toute extension globale.
