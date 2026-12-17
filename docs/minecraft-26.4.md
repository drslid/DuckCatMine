# Tester Minecraft Java 26.4 avec Ground Zero

Le code source cible [Minecraft Java 26.4](https://www.minecraft.net/en-us/article/minecraft-java-edition-26-4), [Paper 65 alpha](https://fill.papermc.io/v3/projects/paper/versions/26.4/builds/65) et Java 25. Le fichier `plugins.lock.json` fixe BlueMap 5.31 Paper, SkinsRestorer 15.12.7 et WorldEdit 7.4.7 Beta 1. Le pack [Ground Zero 1.10.0](../resource-pack/README.md) couvre les formats 97.1 à 104.0.

[Paper déconseille les builds instables en production](https://docs.papermc.io/misc/downloads-service/). Pour accueillir des clients 26.4 sur un serveur 26.3 sans convertir le monde, [ViaVersion 5.13.0](https://github.com/ViaVersion/ViaVersion/releases/tag/5.13.0) propose la traduction du protocole. Les blocs et contenus natifs de 26.4 demandent un serveur 26.4.

## Conserver Paper 26.3 stable avec Ground Zero alpha.98

Le 13 décembre 2026, [les builds Paper 26.4](https://fill.papermc.io/v3/projects/paper/versions/26.4/builds) vont jusqu’au build 66 alpha. La [26.4.1 RC 1 de Mojang](https://feedback.minecraft.net/hc/en-us/articles/51053298222477-Minecraft-Java-Edition-26-4-1-Release-Candidate-1) concerne le téléversement vers Realms. Pour une ville existante sous Paper 26.3 build 202, on peut déjà déployer le [métro M1 à M5](ground-zero.md#le-métro-automatique) et la [nouvelle partie](ground-zero.md#nouvelle-partie) sans changer de serveur ni convertir de monde.

Pour reproduire la compilation de compatibilité de l’alpha.98, utilise cette branche, Java 25 et Maven. Ces commandes Bash extraient la version validée de Ground Zero dans un répertoire temporaire, puis reviennent aux dépendances, aux sons et au générateur compatibles avec 26.3. Les sources de travail restent intactes.

```bash
set -euo pipefail
mkdir -p .cache
build=$(mktemp -d .cache/ground-zero-263.XXXXXX)
git archive HEAD apocalypse/src apocalypse/pom.xml | tar -xf - -C "$build"
git apply --check --directory="$build" scripts/ground-zero-26.3.patch
git apply --directory="$build" scripts/ground-zero-26.3.patch
mvn -B -ntp -f "$build/apocalypse/pom.xml" clean verify
ls "$build"/apocalypse/target/*.jar
```

Le JAR de ce répertoire est destiné à **Paper 26.3 build 202**. Celui produit directement à la racine du dépôt cible **26.4**. Teste le JAR adapté sur une copie de la ville avant remplacement du plugin, serveur arrêté. Pour migrer ensuite vers 26.4, reprends la procédure de conversion ci-dessous avec la version native du plugin.

Avec ce JAR, déploie aussi le panneau et le worker de la même révision. Conserve le catalogue `items.json` et les icônes de la version de Minecraft installée. Le panneau Docker doit monter `admin/public/icons` dans `/app/public/icons` en lecture seule. La mise à jour conserve les anciens quartiers. Seule une reconstruction les remplace intégralement.

## Monde neuf sur la machine de développement

Dans une copie propre, après lecture et acceptation de [l’EULA](https://www.minecraft.net/eula), remplace `YourJavaName` par ton pseudo officiel. Le script crée une installation sur l’interface de bouclage.

```bash
python3 scripts/setup.py --local --admins YourJavaName --profile small --apocalypse --non-interactive --accept-eula --no-invites
tests/ground-zero.sh
docker compose exec -T panel node - < tests/integration.cjs
tests/ground-zero.sh
docker compose down
```

Le premier test crée la ville et contrôle notamment les îlots, les conteneurs et les rues. Le deuxième sauvegarde puis restaure le monde. Le dernier vérifie la même ville après la restauration. Ces essais modifient le monde de test. Ne les lance jamais sur une partie privée.

## Sauvegarde 26.3 existante

1. En l’absence de joueurs, arrête proprement le serveur de jeu et le service de sauvegarde. Conserve une copie à froid du répertoire complet, y compris les conteneurs de données, les fichiers de configuration et secrets, les mondes, les extensions, la base SQLite de DuckCatApocalypse et l’état du panneau. Protège cette copie. Travaille sur un duplicata isolé avec des chemins, des ports et un nom de projet distincts.
2. Prépare la dimension **avant le premier démarrage 26.4**. Le [générateur de terrain de Paper 65](https://github.com/PaperMC/Paper/blob/b7147929abeedb8609c44bfef76cdb0ea24cfe39/paper-server/patches/sources/net/minecraft/world/level/levelgen/NoiseBasedChunkGenerator.java.patch) peut produire du terrain vanilla dans les nouveaux tronçons malgré le générateur du scénario. Une ville neuve utilise désormais un délégué plat. Pour une ancienne ville générée par DuckCatApocalypse, exécute les commandes suivantes depuis le duplicata, avec le compte propriétaire du monde.

```bash
python3 -m venv .cache/migration
.cache/migration/bin/python -m pip install nbtlib==2.0.4
.cache/migration/bin/python scripts/migrate-ground-zero.py data/world/dimensions/minecraft/ground_zero
.cache/migration/bin/python scripts/migrate-ground-zero.py data/world/dimensions/minecraft/ground_zero --apply
```

La première exécution du script affiche un diagnostic. La seconde sauvegarde le fichier et change le délégué de génération. Elle conserve la graine et les régions existantes. Elle ne répare pas les tronçons déjà générés par erreur. N’applique jamais cette procédure à un monde classique ou à un monde personnalisé associé manuellement.

3. Reporte les versions de Compose sur la copie en conservant ses chemins, ses secrets et son réseau. Recompile les trois plugins avec `DUCKCAT_APOCALYPSE=1 docker compose run --build --rm plugins`. Enlève de la copie les anciennes versions des JAR avant d’installer les nouvelles via `python3 -c 'from scripts.setup import download_plugins; download_plugins()'`. Conserve les dossiers de configuration. Vérifie séparément toute autre extension installée. Pour [BlueMap 5.31](https://github.com/BlueMap-Minecraft/BlueMap/releases/tag/v5.31), mets de côté l’ancien `bluemap/web/index.html` afin de mettre à jour le client web.
4. Reconstruis le panneau. Mets à jour le [pack et son SHA-1](../resource-pack/README.md) et les icônes avec `python3 admin/build-item-visuals.py`. Attends la disponibilité du serveur avant toute commande. Vérifie les extensions actives, la carte, le refuge, les nouveaux quartiers et le retour à l’inventaire classique avec un profil de test. Confirme les textures et le son depuis un client Java 26.4.
5. Pour revenir en arrière, arrête la copie et restaure **tout** le dossier à froid et les anciennes images ensemble. Ne démarre jamais un ancien serveur sur un monde déjà enregistré en 26.4.
