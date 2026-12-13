# Ground Zero · pack original

Neuf silhouettes de créatures articulées (cracheur, bondisseur, rampant, traqueur, boursouflé, briseur, abomination, Némésis et Souriant), quatre armes originales, quatre skins de survivants (et leur version mordue), la police du radar en haut à droite de l’écran, textures de 32 pixels et treize sons synthétisés. Aucun asset de Minecraft ni modèle téléchargé n’est redistribué. Licence GPL-3.0-only, comme le reste du projet.

Le pack prêt à servir se trouve dans `admin/public/packs/`, avec son manifeste SHA-1. Chaque créature possède six articulations (torse, tête, bras et jambes), pour la marche, la course et les attaques. Les pivots partagés avec le plugin sont définis dans `apocalypse/src/main/resources/horror-rigs.json`. Les miniatures du panneau sont calculées à partir des mêmes modèles et textures.

Le pack 1.5.1 accepte les formats de ressources **97.1 (Minecraft Java 26.3) à [104.0 (Minecraft Java 26.4)](https://www.minecraft.net/en-us/article/minecraft-java-edition-26-4)**. Les deux clients utilisent les mêmes chemins pour le modèle du papier, le fond du radar et les deux textures de la jauge d’eau. Cette plage concerne uniquement les ressources. Pour rejoindre la partie, utilise la même version de Minecraft que le serveur.

Pour reconstruire le pack avec Python 3.13 et FFmpeg avec libvorbis, exécute ces commandes depuis la racine du dépôt.

```sh
python3 resource-pack/build.py --out admin/public/packs
python3 resource-pack/test_pack.py
```

L’installation utilise les fichiers fournis et ne nécessite pas FFmpeg. La génération écrit aussi des miniatures dans `admin/public/horror/`. `preview.json` sert à la revue locale de la géométrie et n’est pas exposé par le serveur HTTP.

L’installateur HTTPS crée `data/plugins/DuckCatApocalypse/resource-pack.json`. Voici son contenu pour le pack 1.5.1 fourni.

```json
{"url":"https://votre-domaine.example/packs/duckcatmine-horror-136fbfc063f38b35.zip","sha1":"136fbfc063f38b35ee1e0789688794d04d47c389"}
```

Pour une installation existante, sauvegarde le monde et la configuration. Déploie d’abord le panneau avec la nouvelle archive. Dans `resource-pack.json`, garde ton domaine HTTPS et remplace le chemin et le SHA-1 par les valeurs `path` et `sha1` de `admin/public/packs/manifest.json`. Redémarre ensuite le serveur Minecraft. Les anciennes archives vérifiées restent accessibles à leurs URL immuables pendant la transition.

Le pack s’ajoute aux autres packs. En cas de refus ou d’échec du chargement, l’apparence native reste disponible. Pour vérifier le rendu, rejoins Ground Zero avec un client 26.4, accepte le pack et contrôle le radar, la jauge d’eau et les animations des créatures. En quittant ce monde, vérifie que la barre d’expérience retrouve son apparence habituelle.
