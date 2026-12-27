---
title: Jouer sur Android et iPhone
description: Rejoindre le Val d’Aube et Ground Zero avec Minecraft Bedrock et un compte Xbox autorisé.
sidebar: { order: 3 }
---

## Rejoindre la partie

1. Ouvrez **Minecraft** sur Android, iPhone ou iPad et connectez-vous à votre compte Microsoft. Utilisez l’édition standard, hors Preview.
2. Communiquez votre **gamertag Xbox** à l’administrateur pour la liste blanche. Ne partagez aucun mot de passe.
3. Dans **Jouer → Serveurs → Ajouter un serveur**, saisissez le nom DuckCatMine, l’adresse communiquée par l’administrateur et le port **19132**. Omettre le préfixe HTTPS.
4. Rejoignez le serveur. Dans le chat, utilisez `/apoc` pour accéder au menu de Ground Zero quand le scénario est ouvert.

Le compte mobile a sa propre identité, précédée d’un point. Il ne reprend ni les droits ni l’inventaire du compte Java. Les joueurs partagent les mêmes mondes. Aucun achat de Java Edition supplémentaire n’est nécessaire.

## Différences avec Java

Geyser traduit les échanges entre le téléphone et Paper. [Il ne convertit pas automatiquement le pack Java](https://geysermc.org/wiki/geyser/custom-content/). Dans Ground Zero, la présence d’un joueur sans pack rétablit les créatures natives du scénario pour tous les joueurs du monde. Les sons personnalisés, le GPS et les modèles peuvent différer. Le métro, les véhicules et le tir tactile restent à vérifier sur appareil.

## Activer la passerelle sur une installation existante

Depuis la racine du dépôt, après une première installation, sauvegardez et arrêtez Paper. Exécutez le script avec le compte propriétaire du dossier de données. Remplacez le domaine par celui du serveur. L’adresse doit pointer directement vers le serveur Minecraft.

```sh
docker compose stop minecraft
python3 scripts/mobile.py jeu.example.org
```

Le script vérifie les empreintes des trois plugins de `mobile.lock.json`. En présence d’une autre version ou configuration, examinez les fichiers avant de continuer. Gardez `online-mode=true`, la liste blanche et le préfixe Floodgate. Conservez la clé privée `data/plugins/floodgate/key.pem` hors de toute publication.

Pour une installation Linux standard, ajoutez ces deux lignes dans `.env`. Si vous utilisez déjà des fichiers Compose complémentaires, ajoutez le fichier mobile à leur liste. Pour un essai isolé, gardez `BEDROCK_IP=127.0.0.1` et passez `127.0.0.1` au script.

```ini
COMPOSE_FILE=compose.yaml:compose.mobile.yaml
BEDROCK_IP=0.0.0.0
```

Autorisez **19132 TCP et UDP** et **19133 UDP** sur le pare-feu du fournisseur. Le téléphone utilise toujours 19132. Le second port UDP transporte la partie NetherNet. [Guide réseau Geyser](https://geysermc.org/wiki/geyser/port-forwarding/).

```sh
docker compose config --quiet
docker compose up -d --no-deps minecraft
scripts/check-mobile.sh
docker compose exec minecraft rcon-cli fwhitelist add GamertagXbox
```

Utilisez le gamertag sans point. Si la recherche échoue, faites tenter une première connexion, puis consultez [la commande Floodgate](https://geysermc.org/wiki/floodgate/features/). Pour révoquer cet accès, utilisez `fwhitelist remove GamertagXbox`. La réponse à la découverte réseau ne confirme pas la connexion Xbox. Vérifiez sur téléphone la connexion depuis un réseau extérieur, le retour au Val et la reconnexion avec le même inventaire.

En cas de version incompatible, comparez `geyser version` aux [versions prises en charge](https://geysermc.org/wiki/geyser/supported-versions/). Pour désactiver la passerelle, arrêtez Paper, retirez les deux paramètres ajoutés et déplacez hors de `data/plugins` les JAR ajoutés par cette installation. Préservez tout ViaVersion préexistant et les dossiers de configuration. Relancez le service avec la même commande Compose.
