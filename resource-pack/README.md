# Ground Zero · pack original

Neuf silhouettes de créatures articulées (cracheur, bondisseur, rampant, traqueur, boursouflé, briseur, abomination, Némésis et Souriant), quatre armes originales, quatre skins de survivants (et leur version mordue), la police du radar en haut à droite de l’écran, textures de 32 pixels et dix-huit sons synthétisés. Aucun asset de Minecraft ni modèle téléchargé n’est redistribué. Licence GPL-3.0-only, comme le reste du projet.

Le pack prêt à servir se trouve dans `admin/public/packs/`, avec son manifeste SHA-1. Chaque créature possède six articulations (torse, tête, bras et jambes), pour la marche, la course et les attaques. Les pivots partagés avec le plugin sont définis dans `apocalypse/src/main/resources/horror-rigs.json`. Les miniatures du panneau sont calculées à partir des mêmes modèles et textures.

Le pack 1.9.2 accepte les formats de ressources **97.1 (Minecraft Java 26.3) à [104.0 (Minecraft Java 26.4)](https://www.minecraft.net/en-us/article/minecraft-java-edition-26-4)**. Les deux clients utilisent les mêmes chemins pour le modèle du papier, le fond du radar et les deux textures de la jauge d’eau. Cette plage concerne uniquement les ressources. Pour rejoindre la partie, utilise la même version de Minecraft que le serveur.

La version 1.5.2 garde les cheveux et le couvre-chef de chaque survivant après une morsure. Le teint, les yeux et les traces de sang signalent toujours l’infection.

## Profils de shaders facultatifs

Choisis la version du serveur. Ouvre le fichier `.mrpack` avec [Modrinth App](https://modrinth.com/app) ou utilise **Ajouter une instance → Importer** dans [Prism Launcher](https://prismlauncher.org/wiki/getting-started/download-modpacks/). Lance ce profil et accepte le pack de ressources du serveur en te connectant.

| Profil client | Iris | Sodium |
| --- | --- | --- |
| [Java 26.4](../site/public/shaders/duckcatmine-26.4.mrpack?raw=1) | [1.12.4](https://modrinth.com/mod/iris/version/ZPKMScvh) | [0.9.4](https://modrinth.com/mod/sodium/version/Q5eO2uNw) |
| [Java 26.3](../site/public/shaders/duckcatmine-26.3.mrpack?raw=1) | [1.12.3](https://modrinth.com/mod/iris/version/fvZhQOqk) | [0.9.3](https://modrinth.com/mod/sodium/version/tFcTKXDx) |

Les deux profils utilisent Fabric Loader 0.20.1 et activent [Complementary Reimagined r5.10.1](https://modrinth.com/shader/complementary-reimagined/version/fokAwHpM) de Complementary Development. Le préréglage active LabPBR et limite les ombres à 96 blocs. La parallaxe (POM) et le vignettage du shader restent désactivés pour préserver la lisibilité des textures et des effets d’infection. Ces réglages restent sur ton PC. Pour jouer sans shaders, relance ton profil habituel.

Pour régénérer les deux profils, lance `python3 scripts/build_shaders.py --verify-downloads` depuis la racine du dépôt. Le script contrôle les empreintes de `scripts/shaders.lock.json`, puis écrit les fichiers dans `site/public/shaders/`. Chaque archive contient uniquement un manifeste et les réglages du client.

La version 1.9.1 du pack associe aussi une texture de particules aux 59 modèles autonomes. Elle conserve les modèles 3D, leurs matériaux et les sons de la version 1.9.0.

## Éclairage et matériaux

Les créatures et les véhicules suivent la lumière du monde, avec une ombre au sol par modèle. Quand le moteur tourne, seuls les feux avant et arrière gardent un minimum de lumière. Moteur coupé, ils retrouvent la luminosité ambiante. Les objets de carrosserie portent une clé dédiée, de sorte que le béton ordinaire conserve sa texture.

Le pack comprend **86 paires de textures** au format [LabPBR 1.3](https://shaderlabs.org/wiki/LabPBR_Material_Standard). Les cartes `_n.png` décrivent le relief et l’occlusion. Les cartes `_s.png` règlent les reflets du métal et de la peinture, le fini mat du caoutchouc et l’aspect humide des créatures. Le jeu sans shaders utilise les couleurs de base.

Avec [Iris](https://shaders.properties/current/how-to/pbr_standards/), vérifie si ta version de Complementary ou BSL prend en charge les matériaux LabPBR et active cette option dans les réglages du shader. La prise en charge des objets et entités dépend du shader choisi. Le fichier `assets/minecraft/optifine/texture.properties` déclare le format pour la pile de ressources. Évite de mélanger des packs oldPBR et LabPBR.

## Son de la ville

Le pack 1.9.2 contient cinq ambiances mono originales générées par Python. Dans la rue, on entend parfois une sirène lointaine ou une radio qui grésille. Sur les avenues à ciel ouvert, des câbles grincent au vent et quelques cendres dérivent par temps sec. Les poutres craquent à l’intérieur. Dès la fièvre, le souffle du personnage peut devenir audible. Ces sons locaux ne créent aucune piste pour les infectés. La horde migratoire a la priorité.

Les cinq événements `minecraft:duckcatmine.city.*` sont déclarés dans `assets/minecraft/sounds.json`. Les fichiers Vorbis et les sous-titres français et anglais restent dans `assets/duckcatmine/`. Les treize sons existants conservent leurs identifiants. Sans le pack, le scénario utilise ses cris Minecraft habituels.

## Effets d’écran

Le plugin utilise les [effets par joueur de Paper 26.4](https://jd.papermc.io/paper/26.4/io/papermc/paper/entity/PlayerPostEffects.html). Ils fonctionnent aussi avec le client standard. Après chargement du pack, une seule chaîne combine le ciel rouge, les stades d’infection et l’éclipse. Le filtre utilise la profondeur de la scène pour garder les couleurs proches et concentrer la brume sur les silhouettes éloignées. En temps normal, les nuages, les astres et la luminosité suivent le cycle du monde. Pendant l’éclipse, le filtre masque les pixels du ciel à profondeur nulle, même avec une torche. Le serveur fixe aussi l’heure personnelle des survivants exposés à minuit en phase de nouvelle lune. La météo et l’heure du monde continuent de suivre leur cycle.

La fièvre teinte les bords de vert à 25 %. À 50 %, un liseré rouge apparaît et la déformation augmente. À 80 %, les couleurs se dédoublent en périphérie. Le centre du viseur reste net. Pendant l’éclipse, le brouillard sombre ondule et s’atténue avec une lumière en main.

Tape `/apoc effets off` pour désactiver le ciel rouge, les cendres, le vignettage et la distorsion, ou `/apoc effets on` pour les rétablir. Cette préférence personnelle persiste après déconnexion. Les effets des autres extensions restent intacts.

`build.py` produit douze variantes dans `assets/duckcatmine/post_effect/` à partir de `shaders/lens.vsh` et `shaders/lens.fsh`. Chaque variante applique le filtre puis recopie l’image avec le programme standard du jeu. Les chaînes restent réservées à Ground Zero. Un pack refusé, en échec ou configuré sans `postEffects` garde les symptômes et les règles de visibilité du jeu sans appliquer ces filtres.

## Ouvrir le bestiaire dans Blockbench

[Télécharger les neuf projets Blockbench](../docs/modeles/ground-zero-blockbench.zip). Décompresse l’archive, puis ouvre par exemple `smiler.bbmodel` dans [Blockbench 5](https://www.blockbench.net/). Les sept textures sont intégrées à chaque fichier. Dans le panneau **Éléments**, sélectionne le groupe `head` puis l’outil de rotation pour faire pivoter la tête autour du cou. Les deux bras et les deux jambes se manipulent de la même façon.

![Le Souriant dans Blockbench avec ses six groupes et ses textures intégrées](../docs/screens/ground-zero-blockbench.png)

Les projets utilisent le [format générique de Blockbench](https://www.blockbench.net/wiki/docs/bbmodel/). L’export assemble les six pièces du ZIP servi aux joueurs et restaure les pivots de `horror-rigs.json`. Les mouvements et la luminosité en jeu dépendent de Paper et du pack. Enregistrer un projet dans l’éditeur ne met pas à jour le serveur.

### Régénérer les projets

Depuis la racine du dépôt, lance `python3 resource-pack/blockbench.py`. Le script lit le pack désigné par le manifeste, vérifie son empreinte et crée `resource-pack/dist/ground-zero-blockbench.zip`. Pour garder plusieurs versions, utilise `--out chemin/vers/nouveau.zip`. Un fichier existant est préservé.

Les formes originales se trouvent dans `resource-pack/creatures.py`. Après avoir changé la géométrie ou les textures des créatures, reconstruis le pack, exporte les projets dans une nouvelle archive, vérifie le rendu et actualise `docs/modeles/ground-zero-blockbench.zip`. Le test compare les projets publiés au pack puis vérifie la position des cubes, les pivots et les textures de chaque face.

## Construire et installer le pack

Pour reconstruire le pack avec Python 3.13 et FFmpeg avec libvorbis, exécute ces commandes depuis la racine du dépôt.

```sh
python3 resource-pack/build.py --out admin/public/packs
python3 resource-pack/test_pack.py
```

Pour vérifier le ciel hors écran sur une machine avec EGL et le module Python `moderngl`, exécute `python3 resource-pack/test_eclipse.py`. Le test compare un disque lumineux dans le ciel et un mur éclairé à trois blocs dans les douze variantes du filtre.

L’installation utilise les fichiers fournis et ne nécessite pas FFmpeg. La génération écrit aussi des miniatures dans `admin/public/horror/`. `preview.json` sert à la revue locale de la géométrie et n’est pas exposé par le serveur HTTP.

L’installateur HTTPS crée `data/plugins/DuckCatApocalypse/resource-pack.json`. Voici son contenu pour le pack 1.9.2 fourni.

```json
{"url":"https://votre-domaine.example/packs/duckcatmine-horror-3915431f017b0f49.zip","sha1":"3915431f017b0f49adcc17977aac61b79ffb6e07","postEffects":true,"dusk":true}
```

Pour une installation existante, sauvegarde le monde et la configuration. Déploie d’abord le panneau avec la nouvelle archive. Dans `resource-pack.json`, garde ton domaine HTTPS et remplace le chemin et le SHA-1 par les valeurs `path` et `sha1` de `admin/public/packs/manifest.json`. Vérifie que la nouvelle URL HTTPS sert le bon ZIP et que son empreinte correspond. Recopie aussi les booléens `postEffects` et `dusk` du manifeste dans `resource-pack.json`. Redémarre ensuite le serveur Minecraft. Lors d’un retour à une ancienne archive, retire chaque champ absent de son manifeste. En particulier, le pack 1.8.0 conserve `postEffects` mais ne connaît ni la chaîne `dusk` ni le son des câbles. Les anciennes archives vérifiées restent accessibles à leurs URL immuables pendant la transition.

Le pack s’ajoute aux autres packs. En cas de refus ou d’échec du chargement, l’apparence native reste disponible. Pour vérifier le rendu, rejoins Ground Zero avec un client 26.4, accepte le pack et contrôle le radar, la jauge d’eau et les animations des créatures. En quittant ce monde, vérifie que la barre d’expérience retrouve son apparence habituelle.
