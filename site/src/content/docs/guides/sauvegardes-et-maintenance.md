---
title: Sauvegardes et maintenance
description: Sauvegarder, restaurer et préparer une mise à jour de DuckCatMine.
sidebar: { order: 6 }
---

## Que faut-il restaurer ?

Dans la [démo des sauvegardes](/DuckCatMine/demo/#backups), choisissez **Serveur**, **Val d’Aube** ou **Ground Zero**. La branche de développement propose ces trois catégories. Si vous avez utilisé l’installateur publié `v0.2.0-alpha.5`, les sauvegardes complètes se trouvent dans **Réglages → Sauvegardes**.

| Catégorie | Ce qui revient à la date choisie |
| --- | --- |
| **Val d’Aube** | Terrain du monde classique, du Nether et de l’End. |
| **Ground Zero** | Terrain de la ville et de ses environs dans le monde du scénario. |
| **Serveur** | Tous les mondes, données des joueurs, inventaires, réglages et extensions Minecraft. |

Une copie de **terrain** couvre uniquement les dossiers `region`, `entities` et `poi`. Elle inclut les blocs, les coffres et leur contenu, les entités et les points d’intérêt. Les autres mondes, les positions des joueurs, leurs profils et inventaires, ainsi que les bases de données des extensions restent dans leur état actuel.

**Exemple.** Un pont s’est effondré et le village a brûlé. Restaurez le terrain du Val d’Aube pour récupérer les constructions. Si un joueur a déplacé un objet d’un coffre vers son sac entre-temps, l’objet peut se retrouver aux deux endroits. Pour retrouver les coffres, les sacs et la progression d’une même date, choisissez une copie **Serveur**.

## Créer et conserver des copies

Ouvrez **Sauvegardes**, choisissez la catégorie puis **Sauvegarder**. Attendez la fin de l’opération avant de télécharger l’archive. La sauvegarde quotidienne du serveur reste indépendante de vos copies de terrain.

La branche conserve **cinq copies par catégorie**. La plus récente de chacune est protégée contre la suppression. Le nettoyage attend la vérification de la dernière archive et respecte les restaurations en cours. Avant de supprimer une copie plus ancienne, vérifiez sa catégorie et sa date.

Gardez aussi une copie **hors du VPS**. Un incident sur le disque pourrait affecter à la fois la partie et ses archives locales.

## Reconstruire Ground Zero

Dans **Ground Zero → Gestion → Carte et rues → Redessiner le terrain**, choisissez **Carte 2D** pour actualiser l’image ou calculer la coupe du métro. Les secteurs inexplorés peuvent être générés. Les autres secteurs conservent leurs constructions.

**Ville neuve** repart de zéro pour le terrain du scénario. Récupérez les sacs de mort, terminez les travaux et attendez la fin du rendu. Mettez le scénario en pause et faites déconnecter tous les joueurs des deux mondes. Vérifiez le nom du monde et sa génération. Le panneau demande le mot de passe et la confirmation `RECONSTRUIRE`.

Le service vérifie une sauvegarde complète, arrête Minecraft et déplace l’ancienne dimension avec une copie de sa base dans `backups/ground-zero-<génération>-<suffixe>/`. Ces dossiers échappent à la rotation automatique des archives. Au redémarrage, la nouvelle ville reste en pause. Vérifiez son numéro de génération et son état avant de la rouvrir.

Les joueurs conservent leur vie et leur équipement porté. Les bâtiments, les véhicules et le butin stocké restent dans la copie précédente. Pour revenir en arrière, restaurez la sauvegarde complète du serveur. Le Val d’Aube reviendra aussi à cet instant. Une copie de terrain d’une autre génération est incompatible. Ne remplacez jamais la base seule.

## Restaurer

1. Vérifiez le monde et la date. Pour une restauration de terrain, placez les joueurs dans une zone restée sûre aux deux dates.
2. Faites déconnecter **tout le serveur**, y compris les joueurs de l’autre monde. Minecraft doit encore répondre pour que le panneau vérifie les présences.
3. Choisissez **Restaurer**, relisez le récapitulatif et confirmez avec votre mot de passe web et le mot `RESTAURER`.
4. Le serveur conserve un point de secours de l’état précédent avant de remplacer les données. Attendez le redémarrage, puis vérifiez le résultat avant de rouvrir la partie. Le point de secours figure dans l’historique sous **Copie avant restauration**.

Pour une restauration complète, le worker vérifie la présence des extensions nécessaires. Si une ancienne archive est incomplète, récupérez les fichiers compatibles avant de tenter une restauration manuelle sur une installation séparée.

## Ce qu’il faut conserver pour récupérer toute la stack

| Chemin | Contenu |
| --- | --- |
| `data/` | Mondes, inventaires, extensions et paramètres Minecraft. |
| `admin/state/` | Comptes web hachés, audit et abonnements push. |
| `.env` et `secrets/` | Domaine, configuration et secrets locaux. |
| `backups/` | Archives du jeu. |
| Volumes Caddy | État HTTPS, régénérable avec un DNS correct. |

Les sauvegardes Minecraft ne couvrent pas les comptes web et secrets. Sauvegardez ces derniers séparément dans un emplacement privé. Ne les joignez jamais à une issue GitHub.

## Mettre à jour cette alpha

L’installation refuse volontairement d’écraser un monde existant. Il n’existe pas encore de mise à jour automatique avec migration et retour arrière garantis.

Avant de changer de version : sauvegardez le monde et les fichiers ci-dessus, lisez les notes de version, testez la nouvelle version dans une installation séparée, puis planifiez la migration. Ne remplacez pas la version du jeu au hasard : un monde ouvert par une version plus récente peut ne plus être compatible avec l’ancienne.

## Arrêter sans effacer

```bash
cd /opt/duckcatmine
sudo docker compose down
```

Les dossiers de données restent présents. N’ajoutez pas `--volumes` si vous souhaitez garder l’état Caddy.
