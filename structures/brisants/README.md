# Port des Brisants

Les maquettes de [Paper 26.3](https://drslid.github.io/DuckCatMine/brisants-26.3.zip) et [Paper 26.4](https://drslid.github.io/DuckCatMine/brisants-26.4.zip) proviennent du même générateur que la ville. Chaque archive contient les fichiers WorldEdit et un dossier de données pour le butin. Les plans sont originaux.

## Visiter une maquette

1. Dans un monde de création séparé, placer le dossier `brisants` contenant `pack.mcmeta` dans `datapacks/` avant démarrage. Contrôler sa présence avec `/datapack list enabled`.
2. Mettre les fichiers `.schem` de la version voulue dans `plugins/WorldEdit/schematics/`. Charger par exemple `//schem load port`. Réserver 230 × 230 blocs libres, 25 blocs sous le quai et 36 au-dessus. Le point de collage se situe sur le quai au pied de la voie d’accès.
3. En mer, se placer un bloc au-dessus de l’eau et utiliser `//paste -a` pour conserver l’eau entre les coques. Pour `entrepot`, vider ensuite à l’éponge la salle vitrée en bas de l’escalier. Garder la cale latérale en eau. Sur terrain plat vide, utiliser `//paste` pour `maison`, `immeuble`, `cafe`, `fort` ou `marche`.
4. Les maquettes `vallee-*` se collent sur terrain plat à partir du bord du trottoir. Les enseignes, ventes, services, interactions et apparitions de véhicules nécessitent le plugin dans son scénario.
5. Les tonneaux de ces maquettes tirent leur contenu à la première ouverture. Les tables JSON distinguent les métiers et les pièces. Dans la partie Ground Zero, le plugin gère déjà les objets et le réassort. Ne pas y installer ce datapack ni coller les maquettes sur le monde actif.

## Régénérer les maquettes

Depuis une copie Paper jetable avec scénario configuré, sans joueur, exécuter depuis la racine du dépôt de test avec le plugin de cette branche déjà installé.

```bash
touch data/.full-city-audit
scripts/apocalypse-test.sh selftest
rm data/.full-city-audit
python3 -m venv .venv
.venv/bin/pip install mcschematic==11.4.4 nbtlib==2.0.4
.venv/bin/python scripts/brisants.py data/brisants sortie --minecraft 26.4
```

Utiliser le numéro correspondant au serveur de test. Vérifier la ligne **Accès et port** du journal. Le marqueur demande à `BuildingAudit` de parcourir les plans sur la graine du serveur et d’écrire sept exemples TSV et une façade pour chaque métier de la Vallée sous le préfixe `vallee-`. Cette tâche longue s’exécute sur le thread Paper. Les fichiers décrivent les blocs finaux et les catégories de stock, sans copie de monde ni profil de joueur.

Le contrôle vérifie les entrées, les lits, les portes et les réserves accessibles à pied des façades et des lots résidentiels. Dans les entrepôts, il exclut le tonneau de plongée du trajet à pied. Il compare un échantillon de verre, d’air, d’eau et de contenants avec les vrais blocs générés. Les cinq navires sont parcourus depuis le viaduc. Dans le centre, les logements et magasins passent par `AccessAudit`, les places fortes par leur contrôle dédié et les autres parcelles par un contrôle de stock. Les décors ajoutés sur les meubles dans les chunks du centre restent à inspecter visuellement. Le test ne simule ni les courants après destruction d’une vitre ni les déplacements d’un joueur en multijoueur.
