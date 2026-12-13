# Piloter une partie de Ground Zero

Ouvre **Ground Zero** dans le panneau. Le bandeau suit le jour et la nuit du jeu. Les positions et les indicateurs sont actualisés toutes les cinq secondes. Quand le scénario ne répond plus, les commandes deviennent indisponibles.

![Carte et alertes de Ground Zero avec données fictives](screens/ground-zero-desktop.png)

## En cours de partie

- **Carte** affiche la vue 2D et permet de basculer vers BlueMap 3D quand elle est disponible. Les calques Infectés, Secours et Lieux permettent de retrouver les appels, les caisses, les sacs et les bâtiments utiles. Dans la vue 2D, zoome sur une sélection ou déplace la carte agrandie. Les repères ne couvrent que le terrain rendu. Passe par Gestion pour actualiser son étendue.
- **Morsure** ouvre la fiche du joueur le plus urgent. Donner un antidote demande confirmation. Le joueur doit ensuite le boire avant la fin du compte à rebours. Le serveur reste la référence pour les échéances.
- **Survivants** affiche la santé, l’eau et le secteur. La fiche donne accès au sonar, aux objets, aux téléportations et aux événements. Les commandes de quartier concernent la position du joueur au moment de la confirmation. Le refuge est protégé.
- **Journal** filtre les événements par type ou par texte. Le classement peut être trié et les joueurs présents peuvent être retrouvés sur la carte.
- Dans le jeu, entre avec `/apocalypse join ground_zero` et ouvre `/apoc carnet` pour voir ta priorité et retrouver les lieux utiles. La partie continue pendant la lecture.

## Régler la difficulté

Compare les valeurs actuelles avec un profil avant son application dans **Règles**. Les modifications individuelles se sauvegardent ligne par ligne. Tu peux conserver un brouillon en passant au Bestiaire et revenir finir le réglage. Recharge la page uniquement après avoir enregistré les modifications voulues.

Dans **Économie**, ajuste le coût du carburant, de la nourriture et de l’eau, la prime de sauvetage et les pannes de courant. Dans **Bestiaire**, recherche un nom ou un rôle, ou limite la liste aux types présents. L’alpha.27 publie au total 196 réglages pour le scénario et ses 15 types d’infectés.

## Maintenance

Le diagnostic en lecture seule permet de vérifier l’état du monde et de la base. L’autotest agit sur des blocs et des entités. Réserve-le à une copie de test. Une sauvegarde de Ground Zero créée par le panneau est contrôlée avant une relance. Le service exige le plugin, les fichiers de monde et un instantané SQLite valide. Une copie de secours effectuée serveur arrêté contient la base elle-même.

Quand une ville est associée à la partie, l’archive doit aussi contenir son générateur, au moins une région et l’identifiant du monde enregistré dans la base. Une archive incomplète bloque sa restauration. Si c’est la plus récente, le nettoyage des anciennes copies est suspendu. Ce contrôle ne garantit pas l’intégrité de chaque tronçon. Teste régulièrement une restauration sur une installation isolée.

La sauvegarde automatique du jeu ne remplace pas une copie à froid de l’installation complète. Pour la [migration 26.4](minecraft-26.4.md), protège notamment les inventaires classiques détenus par le scénario. Laisse DuckCatApocalypse installé tant que le compteur d’inventaires conservés est positif.

[Aperçu mobile avec joueurs fictifs](screens/ground-zero-mobile.png)

## Choix de conception de l’alpha.27

- [Project Zomboid 42.20](https://projectzomboid.com/blog/features-overview-build-42-20/) renforce le rôle des zones urbaines dans la répartition des infectés. Dans Ground Zero, compare le calque des infectés à celui des lieux utiles pour estimer le risque entre un appel de secours et la pharmacie la plus proche. La carte montre les entités signalées par le serveur. Une rue sans repère peut encore présenter un danger.
- Les [dialogues natifs de Paper](https://docs.papermc.io/paper/dev/dialogs/) permettent au carnet de regrouper priorité, réserves et directions sans installation côté joueur. Les données sont relevées à l’ouverture. Le bouton **Actualiser** recalcule les distances après un déplacement.
- Les [données persistantes de Paper](https://docs.papermc.io/paper/dev/pdc/) identifient chaque génération de la ville. Après une reconstruction, deux mondes peuvent s’appeler `ground_zero`. L’identifiant empêche de valider une sauvegarde qui associerait les profils d’une partie au terrain de l’autre.
