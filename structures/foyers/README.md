# Logements du centre · Ground Zero

Ces maquettes d’étude reprennent les plans des logements de la ville à l’échelle du jeu. Les immeubles bordent les grandes rues desservies par les commerces et le réseau d’eau. Les petites maisons s’alignent sur les rues secondaires, les pavillons avec atelier sur les lots plus profonds. Le logis agricole se place à la lisière des cultures, avec une voie vers le marché. Choisir un terrain plat, sec, relié au trottoir, avec de la place sous le sol pour la cave. Éviter les galeries et les voies du métro.

## Générer les 23 maquettes

Depuis la racine du dépôt, utiliser le dossier de données d’une copie Paper 26.4 build 65 jetable, déjà démarrée avec la licence acceptée, et le JAR compilé pour cette version. La capture requiert Docker et l’image `maven:3.9.11-eclipse-temurin-25` en cache. Elle utilise uniquement les bibliothèques et fichiers de démarrage, dans un répertoire temporaire sans réseau. Les plans restent en mémoire, sans charger de construction existante.

```bash
bash structures/foyers/capture.sh /chemin/paper-test/data /chemin/DuckCatApocalypse.jar .cache/foyers
python3.13 -m venv .cache/foyers/venv
.cache/foyers/venv/bin/pip install mcschematic==11.4.4 nbtlib==2.0.4
.cache/foyers/venv/bin/python structures/foyers/export.py .cache/foyers/foyers.json .cache/foyers/26.4 --minecraft 26.4
```

Pour les schémas 26.3, remplacer les deux occurrences de `26.4` de la dernière commande par `26.3`. Cette option règle la version des données WorldEdit. La capture utilise toujours Paper 26.4.

Le fichier intermédiaire `foyers.json` contient la graine de chaque logement, ses blocs `[x,y,z,état,table]`, les cases accessibles `walk` et les accessoires `decor` au format `[x,y,z,modèle,orientation]`. L’origine est le seuil extérieur. La porte se trouve en `[0,0,1]`, le sud vers les Z positifs.

## Visiter un logement

1. Utiliser un monde créatif séparé. Copier `pack.mcmeta` et `data/` dans son dossier `datapacks/foyers/` avant démarrage. Contrôler le chargement avec `/datapack list enabled`.
2. Déposer les 23 fichiers `.schem` de la version cible dans `plugins/WorldEdit/schematics/`. Choisir `studio`, `duplex`, `logis`, `mitoyenne`, `familiale`, l’un des neuf pavillons ou l’une des neuf tours de cinq niveaux.
3. Charger par exemple `//schem load pavillon-orchard` ou `//schem load tour-mansard`. Se placer au niveau du trottoir, face au sud, devant la future entrée. Réserver 7 blocs à gauche et à droite, 16 vers le sud, 6 sous les pieds et 30 au-dessus. Utiliser `//paste` pour dégager aussi la cave. Revenir en arrière avec `//undo`.

Les tiroirs et réserves tirent leur butin à la première ouverture. Chaque logement a sa table de chambre sous [foyers](data/duckcatmine/loot_table/foyers). Les huit autres [tables](data/duckcatmine/loot_table/foyers/pieces) correspondent à l’usage de la pièce. Les 13 premiers tirages donnent des objets ordinaires. Le dernier offre une chance sur 25 de trouver la spécialité du lieu.

**Garder ces maquettes et le datapack hors du monde actif.** Les schémas incluent les blocs et contenants. Les accessoires 3D, interactions, dépôts et réassorts toutes les 25 minutes restent gérés en jeu par le plugin.

La capture vérifie les trajets aller-retour depuis l’entrée avec `AccessAudit`, les deux moitiés des lits, une place accessible au même niveau à côté de chaque lit et le chargement des tables sur Paper. La conversion relit le fichier WorldEdit et compare chaque bloc et chaque réserve aux positions vérifiées.

## Rejouer les trajets

[Ouvrir les plans de circulation](../../docs/interieurs-2060/parcours.html) dans un navigateur. Les plans sont autonomes. Choisir le logement, le niveau puis la destination. Le trajet se termine sur une case voisine praticable, à hauteur du lit, du point d’eau, de la réserve ou de l’appareil. Sélectionner un meuble pour voir sa façade. Le triangle indique le côté utile. Les vues en plan et de face utilisent les volumes de l’archive indiquée dans `admin/public/packs/manifest.json`, avec des couleurs simplifiées. Le script contrôle aussi les cases devant les appareils et le mur derrière les WC.

Après la capture, exécuter `python3 structures/foyers/paths.py .cache/foyers/foyers.json` pour reconstruire le document. La sonde Paper fournit les positions réellement atteignables dans le plan. Le script recalcule les plus courts chemins par cases, contrôle les montées, les échelles et les approches et s’arrête si un accès manque. Les tracés montrent un exemple de trajet jusqu’au meuble. Les passages d’un civil et les interactions à la souris restent à vérifier en jeu.
