---
title: Découvrir DuckCatMine
description: "Retrouvez votre bande sur Minecraft Java 26.3 : construisez un village, explorez, changez de skin et faites vivre votre monde."
sidebar: { order: 1 }
---

DuckCatMine réunit un serveur Minecraft Java privé et un panneau d’administration accessible sur ordinateur ou téléphone. Le Val d’Aube accueille votre partie classique. Ground Zero ajoute un scénario de survie dans une ville infestée.

[**Ouvrir la démo →**](/DuckCatMine/demo/#home) · [Installer mon serveur](/DuckCatMine/guides/installation/)

## Quelle version choisir ?

| Distribution | Profil Minecraft Java | Serveur |
| --- | --- | --- |
| Installateur publié `v0.2.0-alpha.5` | **26.3** | Paper 202 |
| Branche de développement | **26.4** | Paper 65 alpha |

Sélectionnez le profil correspondant à votre serveur dans le lanceur. La démo montre la branche de développement, avec les deux mondes, la mission de la ligne 7 et les sauvegardes par monde. Elle fonctionne sans compte. Les joueurs et les actions sont simulés. Vous pouvez explorer l’administration du scénario. Pour jouer la mission, rejoignez un serveur équipé de l’extension Ground Zero alpha.28.

![Accueil du panneau sur ordinateur](/DuckCatMine/screens/desktop-home.jpg)

## Où aller dans le panneau ?

| Vous souhaitez… | Ouvrez… |
| --- | --- |
| Voir qui joue et retrouver les dernières copies | [Accueil](/DuckCatMine/demo/#home) |
| Vérifier le sac d’un ami, son skin ou ses droits | [Joueurs](/DuckCatMine/demo/#players) |
| Retrouver une maison sur la carte ou poser une construction | [Val d’Aube](/DuckCatMine/demo/#world) |
| Repérer les survivants, les infectés ou un sac perdu | [Ground Zero](/DuckCatMine/demo/#apocalypse) |
| Restaurer un terrain ou toute la partie | [Sauvegardes](/DuckCatMine/demo/#backups) |
| Lire une discussion et répondre depuis le navigateur | Chat |
| Ajuster les performances et les options du compte | Réglages |

## Deux mondes sur le même serveur

**Val d’Aube** désigne votre monde classique. Le terrain dépend de votre partie. La carte de démonstration montre un village déjà construit sur un vrai serveur. Une nouvelle installation génère son propre monde.

![Village, chemins et rivière dans une partie existante](/DuckCatMine/screens/world-real.jpg)

**Ground Zero** est un scénario facultatif avec son propre inventaire. Découvrez [la première sortie et la mission radio](/DuckCatMine/guides/ground-zero/). Pour revenir au Val d’Aube, utilisez `/apoc leave`.

## Ce que fournit l’installateur publié

- Minecraft Java **26.3**, Paper **build 202**, Java 25.
- Interface Svelte, API Node.js et worker de maintenance séparé.
- BlueMap 5.29, SkinsRestorer 15.12.6 et WorldEdit 7.4.6.
- DuckCatWelcome : guide d’accueil, maisons, warps et aide entre joueurs.
- DuckCatTowers : petits modèles défensifs et import `.schem`.
- HTTPS avec Caddy, sauvegardes quotidiennes, application web installable.

Les extensions tierces sont téléchargées depuis leurs sources officielles pendant l’installation, avec vérification des sommes de contrôle. Les textures des objets sont générées localement à partir du client officiel, après acceptation de l’EULA Minecraft.

## Portée de cette version alpha

Cette version vise **un serveur Java privé** et un petit groupe de confiance. Les comptes du panneau disposent de droits d’administration complets. Le pseudo web sert d’identifiant ; le mot de passe web est indépendant du compte Microsoft.

Le mode Bedrock, les réseaux de plusieurs serveurs, le SSO Microsoft, les rôles web fins et une place de marché d’extensions ne sont pas intégrés. mCraft reste une extension facultative ; les trains ne font pas partie du socle public.

Le dépôt fournit un exemple cloud-init. Aucune image DuckCatMine n’est actuellement publiée dans les places de marché des hébergeurs.
