# Ground Zero · contrôle des secteurs du plan 6

**Lot A01, A02, A06, B05, B07** du [registre 2060](ground-zero-refonte.md). Graine 4242, rues et commerces modernes. La bordure reste à 15 360 blocs, soit 235,9296 km² en comptant un mètre par bloc. Aucun agrandissement supplémentaire.

## Lecture du terrain

Le [test régional](../apocalypse/src/test/java/org/duckcatmine/apocalypse/scenario/city/RegionalCoverageTest.java) interroge le relief du générateur tous les 32 blocs sur X et Z à partir de −7 680. Il mesure 230 400 points et distingue 14 quartiers. Les points terrestres de densité supérieure à 0,35, noyau inclus, représentent **environ 46,48 km²**. Ce chiffre inclut les rues et les jardins. La mesure antérieure de 46,46 km² utilisait une maille de 8 blocs et le relief brut de la Vallée. L'écart entre ces deux estimations ne démontre aucune croissance.

Le comptage des activités porte uniquement sur les 6 560 parcelles de rue du générateur périphérique. Les 3 781 logements peuvent être des maisons ou des immeubles. Les 2 779 activités comprennent aussi les services publics. Chaque type d'activité compte une fois dans la colonne « Fonctions ». Les tirets signalent un autre générateur ou un secteur sans ces parcelles. Les coordonnées X/Z indiquent un seuil extérieur à vérifier sur place ou un repère de terrain dans les autres secteurs. Les hauteurs incluent le fond marin.

| Secteur | Y échantillonné | Logements | Activités | Fonctions | Témoin X/Z |
|---|---:|---:|---:|---:|---|
| Archipel | 39–147 | 134 | 105 | 23 | −3803, −583 |
| Canopée | 62–155 | 36 | 35 | 12 | 10, 4080 |
| Docks | 62–158 | 438 | 326 | 20 | −1771, −19 |
| Faubourgs | 65–106 | 536 | 382 | 22 | −1136, 1201 |
| Forges mortes | 62–145 | 314 | 227 | 10 | 5174, −2756 |
| Hauts de givre | 62–267 | 333 | 235 | 23 | −6, −5334 |
| La Fracture | 62–137 | 386 | 284 | 20 | −1137, −1291 |
| Les Vergers | 62–107 | 828 | 591 | 23 | 18, 2019 |
| Orchidées | 64–78 | — | — | — | 768, 512 |
| Port englouti | 39–64 | — | — | — | −2052, −6 (entrée des Brisants) |
| Salines rouges | 70–107 | 217 | 172 | 23 | 2323, 2401 |
| Silex | 64–80 | — | — | — | 0, −1152 |
| Verre Noir | 62–144 | 559 | 422 | 23 | 1579, −565 |
| Zéro | 55–79 | — | — | — | 0, 0 |

Les régions présentent des contrastes mesurables. Dans l'Archipel, 40 205 des 46 161 points sont sous Y 62. Dans la Canopée, 34 106 des 34 530 points ont un profil forestier selon la densité et la distance à la côte. Les Hauts de givre s'étagent sur 205 blocs. Ces critères décrivent le terrain potentiel. La végétation effectivement visible et les variations de météo restent à examiner en jeu.

## Huit chemins de montagne corrigés

Une courbe de la chaussée pouvait provoquer une marche de deux blocs au milieu du chemin reliant le logement ou le commerce à la route. Sur la révision 5, huit axes vers l'est étaient interrompus dans les Hauts de givre. Les centres des parcelles sont indiqués en X/Z.

| Centre | Centre | Centre | Centre |
|---|---|---|---|
| −802, −3739 | 379, −4883 | 555, −4355 | 1144, −4297 |
| 933, −4866 | 717, −4589 | 2055, −3575 | 4986, −3491 |

Pour les nouveaux chunks de la révision 6, le plan repère ces discontinuités une fois, puis aligne les trois colonnes de chaque chemin concerné sur le niveau de la chaussée. Il conserve les routes et les parcelles. Les chunks déjà enregistrés gardent leur relief antérieur, y compris les éventuels obstacles. Vérifier les raccords anciens et neufs sur copie avant toute rénovation. Un retour à la version précédente du plugin rétablit l'ancien calcul pour les futurs chunks, sans réécrire les blocs générés.

## Contrôles et limites

- `mvn -o -f apocalypse/pom.xml -Dtest=RegionalCoverageTest test` sous Java 25. Deux tests réussis sur copie isolée, avec vérification de la révision 5 comme référence. En révision 6, les 6 560 axes rejoignent une chaussée sans saut vertical de plus d'un bloc. Les deux colonnes latérales de chaque accès corrigé passent le même contrôle. Les hauteurs juste à l'extérieur des chemins sont conservées.
- Les 74 emplacements portuaires sont en eau au centre. L'annuaire donne 22 bornes express et trois hypermarchés Horizon, aux coordonnées (−1104, 432), (528, 1584) et (1296, −1296). Deux se trouvent en périphérie et un sur l'ancien noyau. Les deux forts restent absents de l'annuaire à leurs coordonnées centrales. Les défenses et les cartes de découverte exigent des contrôles distincts.
- Sur copie temporaire avec Python 3.13.15 et nbtlib 2.0.4, génération et comparaison des NBT puis de l'atlas. 16 tests de génération et 3 tests de prévisualisation réussis. Les 27 structures et l'atlas de 40 intérieurs sont identiques aux exports livrés. Aucun nouvel intérieur n'est compté dans ce lot.
- Le test de hauteur commence en bord de parcelle et s'arrête à la première chaussée. Les blocs de décoration, les ouvertures de portes, l'éclairage, la circulation automobile, les habitats réellement occupés et la charge multijoueur exigent des contrôles complémentaires sur Paper et en client. Présenter les témoins au propriétaire avant toute extension de la méthode.
