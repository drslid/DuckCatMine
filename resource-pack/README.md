# Ground Zero · pack original

Dix silhouettes de créatures articulées (cracheur, bondisseur, rampant, traqueur, boursouflé, briseur, abomination, Némésis, Souriant et Résonant), quatre armes originales, quatre skins de survivants (et leur version mordue), la police du radar en haut à droite de l’écran, textures de 32 pixels et 47 sons, dont 20 extraits de moteurs enregistrés et 27 sons synthétisés. Aucun asset de Minecraft ni modèle téléchargé n’est redistribué. Les sources audio et leurs licences sont détaillées dans les [crédits](../THIRD_PARTY_NOTICES.md#ground-zero-engine-recordings).

Le pack prêt à servir se trouve dans `admin/public/packs/`, avec son manifeste SHA-1. Chaque créature possède six articulations (torse, tête, bras et jambes), pour la marche, la course et les attaques. Les pivots partagés avec le plugin sont définis dans `apocalypse/src/main/resources/horror-rigs.json`. Les miniatures du panneau sont calculées à partir des mêmes modèles et textures.

Le pack 1.16.0 accepte les formats de ressources **97.1 (Minecraft Java 26.3) à [104.0 (Minecraft Java 26.4)](https://www.minecraft.net/en-us/article/minecraft-java-edition-26-4)**. Les deux clients utilisent les mêmes chemins pour le modèle du papier, le fond du radar et les deux textures de la jauge d’eau. Cette plage concerne uniquement les ressources. Pour rejoindre la partie, utilise la même version de Minecraft que le serveur.

La version 1.5.2 garde les cheveux et le couvre-chef de chaque survivant après une morsure. Le teint, les yeux et les traces de sang signalent toujours l’infection.

## Mobilier des logements

Le pack 1.16.0 contient quatorze modèles, dont deux versions de l’évier. La vasque `sink_hook` conserve le robinet de la maison quand il y a déjà un crochet au-dessus du chaudron. Les poignées, touches, tasses et bouteilles sont intégrées au modèle de leur support. La radio et son courrier utilisent ainsi un seul affichage.

Dans le salon, la télécommande repose devant l’écran éteint du téléviseur sur pied (`tv`). La table basse (`table`) porte une tasse et une plante, avec un livre sur la tablette inférieure. Les modules de canapé (`sofa`) se juxtaposent sans accoudoir central. L’assise se trouve à un demi-bloc du sol.

![Modèles du mobilier, reconstruits à partir des volumes et des textures du pack](mobilier.png)

La planche montre les modèles isolés avec un éclairage simulé. Le plugin décide quels ensembles afficher à proximité et gère les interactions avec les blocs. Les modèles du pack ne créent ni collision ni contenant. Sans ce pack, le plugin représente le canapé, la table et la télévision avec des blocs ordinaires en affichage simple.

`furniture.py` produit le sélecteur `duckcatmine:home` et les modèles sous `item/home/`. Le plugin utilise un `ItemDisplay` en mode `NONE` à l’échelle 1, centré horizontalement au-dessus du support. Dans les modèles, la façade regarde vers +Z et le mur se trouve côté −Z. Java applique [un demi-tour aux objets affichés](https://www.minecraft.net/en-us/article/minecraft-snapshot-23w16a) avant la rotation de l’entité. `HomeFurniture.pose` compense ce demi-tour puis tourne les commandes vers la pièce. La douche a son origine un demi-bloc plus haut pour couvrir les deux blocs de la cabine. La première chaîne de `custom_model_data` choisit le modèle, par exemple `duckcatmine:toaster`. La première couleur teinte le voyant du grille-pain, de la machine à café ou du micro-ondes. Le gris foncé sert de valeur par défaut. Les objets suivent la lumière ambiante et réemploient les matériaux LabPBR du pack.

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

Le pack comprend **93 paires de textures** au format [LabPBR 1.3](https://shaderlabs.org/wiki/LabPBR_Material_Standard). Les cartes `_n.png` décrivent le relief et l’occlusion. Les cartes `_s.png` règlent les reflets du métal et de la peinture, le fini mat du caoutchouc et l’aspect humide des créatures. Le jeu sans shaders utilise les couleurs de base.

Avec [Iris](https://shaders.properties/current/how-to/pbr_standards/), vérifie si ta version de Complementary ou BSL prend en charge les matériaux LabPBR et active cette option dans les réglages du shader. La prise en charge des objets et entités dépend du shader choisi. Le fichier `assets/minecraft/optifine/texture.properties` déclare le format pour la pile de ressources. Évite de mélanger des packs oldPBR et LabPBR.

## Le Résonant

Le pack 1.12.0 ajoute le [Résonant](../admin/public/horror/resonant.svg). La créature incline ses deux diapasons de cuivre pour écouter, puis les stabilise pendant la course. Son cri dévoile la cloche du thorax. Les griffes du bras droit s’arment avant de frapper les obstacles. Les sept matériaux de `resonant.bbmodel` comprennent le basalte, les cristaux turquoise et le masque sans yeux. Ils réagissent à la lumière du monde.

Le cri `duckcatmine:horror.resonant_screech` dure 1,2 seconde. Dans [`build.py`](build.py), deux vibrations métalliques légèrement désaccordées se superposent à une voix synthétique. Le son mono à 22 050 Hz et le modèle articulé demandent le champ `resonant` activé dans le manifeste du plugin. Les anciens packs conservent le cri et l’apparence de secours de Minecraft.

## Sons des véhicules

Le pack 1.11.0 reprend les **28 événements audio** de la version 1.10.0 et remplace les 20 sons de moteurs routiers. Le métro et les quatre klaxons gardent exactement les mêmes fichiers. Chacun des quatre véhicules routiers a son propre démarrage (`start`), son ralenti (`idle`), son bruit de roulage (`drive`), sa montée en régime (`rev`), sa coupure moteur (`stop`) et son klaxon (`horn`).

| Véhicule | Modèle | Son à reconnaître |
| --- | --- | --- |
| Berline | `sedan` | Moteur essence feutré |
| Moto | `motorbike` | Pulsations rapides d’une moto légère de 150 cm³ |
| Camionnette | `van` | Turbo diesel au ralenti régulier |
| 4×4 | `jeep` | Diesel de piste à la reprise marquée |
| Métro | `metro` | Ventilation à quai (`idle`), traction électrique au départ (`start`), roulement sur les rails (`drive`) et freinage à l’approche du quai (`stop`) |

Les prises réelles sont découpées, filtrées et équilibrées en mono à 22 050 Hz. [Les fichiers Ogg Vorbis](engines/) servent de sources au générateur. Chaque extrait dure 1,36 s. À vitesse normale, Paper enchaîne les extraits après 24 ticks, avec 160 ms de recouvrement. Le réglage `recordedEngines` dans `resource-pack.json` active cette cadence. Conserve le manifeste de chaque version avec son archive. Sans cet indicateur, le plugin garde la cadence de 12 ticks pour les sons de synthèse du pack 1.10.0.

[`motors.py`](motors.py) synthétise toujours les klaxons et la rame. [`build.py`](build.py) les encode, copie les moteurs sans réencodage, ajoute les sous-titres français et anglais et déclare les événements `duckcatmine:vehicle.<modèle>.<action>` dans `assets/duckcatmine/sounds.json`.

Le plugin active ces sons pour chaque joueur dès que son client confirme le chargement du pack et que `vehicleSounds` vaut `true` dans `resource-pack.json`. Si le joueur refuse le pack, si le chargement échoue ou si ce champ manque, il conserve les sons Minecraft de secours. Cette option est indépendante de `postEffects` et de `dusk`. Aucun bruit de moteur ne persiste après la coupure ou sur une épave.

[Écouter les cinq véhicules](../site/public/audio/moteurs-ground-zero.mp3). La commande `python3 resource-pack/preview_motors.py` recrée cet extrait de 54 secondes à partir du pack publié avec FFmpeg et libmp3lame.

## Son de la ville

Le pack 1.10.0 contient cinq ambiances mono originales générées par Python. Dans la rue, on entend parfois une sirène lointaine ou une radio qui grésille. Sur les avenues à ciel ouvert, des câbles grincent au vent et quelques cendres dérivent par temps sec. Les poutres craquent à l’intérieur. Dès la fièvre, le souffle du personnage peut devenir audible. Ces sons locaux ne créent aucune piste pour les infectés. La horde migratoire a la priorité.

Les cinq événements `minecraft:duckcatmine.city.*` sont déclarés dans `assets/minecraft/sounds.json`. Les fichiers Vorbis et les sous-titres français et anglais restent dans `assets/duckcatmine/`. Les treize sons du groupe `horror` conservent leurs identifiants. Sans le pack, le scénario utilise ses cris Minecraft habituels.

## Effets d’écran

Le plugin utilise les [effets par joueur de Paper 26.4](https://jd.papermc.io/paper/26.4/io/papermc/paper/entity/PlayerPostEffects.html). Ils fonctionnent aussi avec le client standard. Après chargement du pack, une seule chaîne combine le ciel rouge, les stades d’infection et l’éclipse. Le filtre utilise la profondeur de la scène pour garder les couleurs proches et concentrer la brume sur les silhouettes éloignées.

Pendant l’éclipse, seuls les survivants à l’extérieur voient la nuit et le brouillard sombre. Le serveur fixe leur heure personnelle à minuit en phase de nouvelle lune. Une torche atténue le brouillard, mais le filtre continue de masquer les pixels du ciel à profondeur nulle. Dans les bâtiments et le métro, l’heure et la visibilité habituelles reviennent. La météo et l’heure du monde poursuivent leur cycle.

La fièvre teinte les bords de vert à 25 %. À 50 %, un liseré rouge apparaît et la déformation augmente. À 80 %, les couleurs se dédoublent en périphérie. Le centre du viseur reste net.

Tape `/apoc effets off` pour désactiver le ciel rouge, les cendres, le vignettage et la distorsion, ou `/apoc effets on` pour les rétablir. Cette préférence personnelle persiste après déconnexion. Les effets des autres extensions restent intacts.

`build.py` produit douze variantes dans `assets/duckcatmine/post_effect/` à partir de `shaders/lens.vsh` et `shaders/lens.fsh`. Chaque variante applique le filtre puis recopie l’image avec le programme standard du jeu. Les chaînes restent réservées à Ground Zero. Un pack refusé, en échec ou configuré sans `postEffects` garde les symptômes et les règles de visibilité du jeu sans appliquer ces filtres.

## Ouvrir le bestiaire dans Blockbench

[Télécharger les dix projets Blockbench](../docs/modeles/ground-zero-blockbench.zip). Décompresse l’archive, puis ouvre par exemple `smiler.bbmodel` dans [Blockbench 5](https://www.blockbench.net/). Les sept textures sont intégrées à chaque fichier. Dans le panneau **Éléments**, sélectionne le groupe `head` puis l’outil de rotation pour faire pivoter la tête autour du cou. Les deux bras et les deux jambes se manipulent de la même façon.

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

L’installateur HTTPS crée `data/plugins/DuckCatApocalypse/resource-pack.json`. Cet exemple pour le pack 1.16.0 convient aux deux formats de client Java pris en charge.

```json
{"url":"https://votre-domaine.example/packs/duckcatmine-horror-939cfe8f81857c59.zip","sha1":"939cfe8f81857c59266dae01f63606e974208711","postEffects":true,"dusk":true,"vehicleSounds":true,"recordedEngines":true,"resonant":true,"furniture":true,"lounge":true}
```

Pour une installation existante, sauvegarde le monde et la configuration avant la mise à jour.

1. Déploie le panneau avec la nouvelle archive et conserve les anciennes URL. Le panneau vérifie les ZIP au démarrage.
2. Ouvre `admin/public/packs/manifest.json`. Ajoute la valeur `path` à ton domaine HTTPS et vérifie que le ZIP servi à cette adresse a la taille `size` et l’empreinte `sha1` du manifeste.
3. Dans `resource-pack.json`, renseigne cette URL et son SHA-1. Recopie les booléens `postEffects`, `dusk`, `vehicleSounds`, `recordedEngines`, `resonant`, `furniture` et `lounge` du manifeste, puis redémarre le serveur Minecraft avec le plugin à jour.

Lors d’un retour à une ancienne archive, retire chaque champ absent de son manifeste. Pour le pack 1.15.0, retire `lounge`. Pour le pack 1.14.0, retire aussi `furniture`. Pour le pack 1.11.0, retire aussi `resonant`. Pour le pack 1.10.0, retire aussi `recordedEngines`. Pour le pack 1.9.2, retire aussi `vehicleSounds`. Pour le pack 1.8.0, retire également `dusk` et conserve `postEffects`.

Le pack s’ajoute aux autres packs. En cas de refus ou d’échec du chargement, l’apparence native reste disponible. Pour vérifier le rendu, rejoins Ground Zero avec un client 26.4, accepte le pack et contrôle le radar, la jauge d’eau et les animations des créatures. En quittant ce monde, vérifie que la barre d’expérience retrouve son apparence habituelle.
