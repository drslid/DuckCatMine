# Habitats 2060 · vingt maquettes témoins

**B02 et B07** du [registre Ground Zero](../../docs/ground-zero-refonte.md). Étude de logements à visiter dans un monde de création jetable. Les plans et les réserves sont originaux. Les maquettes ne remplacent aucun des vingt anciens plans. Le choix du propriétaire et les contrôles d'intégration restent nécessaires avant de les proposer dans la ville.

## Choix des sites avant construction

| Secteur | Site à rechercher et activité avant l'évacuation |
|---|---|
| Docks | Terrasse sèche avec arrivée d'eau potable, près de la livraison de poissons et du dépôt de câbles. Les familles des équipes de marée récupéraient le bois des palettes. |
| Forges mortes | Front de rue en retrait des ateliers et des fumées, eau de ville, revenu modeste. Les réparateurs conservaient de petites pièces dans une annexe. |
| Les Vergers | Chemin de collecte reliant les vergers à la laiterie, plaine drainée près du réseau d'irrigation. Bois local et cultures dans les cours. |
| Hauts de givre | Palier sec exposé au sud, accès au déneigement et à la conduite d'eau hors gel. Les équipes isolées stockaient laine et matériel. |
| Verre Noir | Terrasse haute alimentée par la ville, proche des transports et hors des crues. Les ménages aisés aménageaient ateliers privés, bibliothèques et chambres doubles. |

Gabarit commun de plain-pied dans une parcelle plane de 35 × 35, entrée au nord. L'emprise de collage de 27 × 27 laisse une marge de quatre blocs de chaque côté pour les services et le passage. Pas d'excavation, de garage, de véhicule ni de défense militaire. Vérifier la desserte, les points d'eau, les limites des parcelles, le métro et les égouts au moment de proposer de vrais sites. Les secteurs indiquent des intentions de conception, sans réserver de coordonnées.

## Visite hors scénario

1. Choisir l'archive pour la version visée dans [le comparateur](https://drslid.github.io/DuckCatMine/habitats2060.html). Installer le dossier `habitats2060` contenant `pack.mcmeta` dans les datapacks d'un monde de test isolé avant son démarrage et vérifier `/datapack list enabled`.
2. Copier les fichiers `.schem` dans `plugins/WorldEdit/schematics/`. Utiliser par exemple `//schem load 01-maree`. Se tenir debout sur le sol fini, un bloc au nord du seuil de la porte, et coller avec `//paste`. Réserver 16 blocs de chaque côté, 26 blocs au sud et sept blocs en hauteur sur terrain vide. La copie inclut l'air.
3. Chaque habitation dispose de quatre tonneaux. Les tables vanilla tirent 14 objets à la première fouille. La cuisine fournit des provisions, le bain des fournitures d'hygiène, la chambre des effets personnels, l'atelier le matériel de son occupant. Le dernier objet de l'atelier peut être une pièce distinctive. Aucune arme payante ni objet identifié du plugin.
4. **Ne pas installer sur la partie active.** En cas de sélection, convertir ces quatre usages en repères de fouille dans le générateur et laisser le plugin seul gérer les identités, les chances d'armes, les paliers, la conservation des dépôts et les 25 minutes de réassort (règles 63, 64 et 122). Vérifier sur Paper les deux moitiés des lits, l'éclairage, les blocs voisins, la tenue après rechargement et la circulation. Ce datapack seul ne fournit pas ces fonctions.

## Reproduction

Depuis la racine du dépôt sous Python 3.13, installer `mcschematic==11.4.4` et `nbtlib==2.0.4` dans un environnement de création. Exécuter `python3 scripts/habitats2060.py` puis `python3 -m unittest discover -s tests -p test_habitats2060.py`. Les tables sont sous `data/duckcatmine/loot_table`. Le script écrit le comparateur et les deux archives dans `site/public`. Les modèles sont fixes et ne nécessitent ni assemblage Jigsaw ni mod client.

## Résultat de l'audit hors ligne

Les 20 coupes de murs diffèrent, même en ignorant les couleurs, les meubles et les noms. Six maisons disposent d'une cour intérieure accessible. Le relevé compte 191 portes, 24 lits et 80 tonneaux. Les quatre logements de Verre Noir ont chacun deux lits accolés. Pour la visite, comparer notamment les logements 01 et 18, puis 06 et 16 pour leurs cours.

Le test de circulation part du trottoir, suppose les portes ouvertes et impose deux blocs libres. Il vérifie chaque zone, les deux parties de chaque lit, les cours et les réserves. Les deux archives sont relues bloc par bloc. Cet audit ne simule ni les mises à jour physiques de WorldEdit ni le rendu dans un client Minecraft. Les tables utilisent 13 tirages courants et un tirage comportant une chance sur 25 d'obtenir l'objet distinctif de la pièce. La règle des gains du plugin reste hors de ces maquettes.
