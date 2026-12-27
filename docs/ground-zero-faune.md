# Faune de la Vallée et perception sonore

[Registre de la refonte](ground-zero-refonte.md) · [Sources, inspirations et droits](../site/src/content/docs/guides/sources-estuaire.md)

## D02 · Reconnaître la distance d’un infecté

Pour une voix ordinaire à pleine puissance, le serveur envoie 100 % du volume de départ à trois blocs ou moins, 20 % à cinq blocs et environ 3,85 % à huit blocs. Il coupe le son à seize blocs. À cinq blocs, un mur ou une vitre sur le trajet direct réduit donc le signal à **6 %**. Le client et le réglage « Créatures hostiles » peuvent encore le réduire.

| Son | Portée maximale | Part conservée derrière un obstacle |
| --- | ---: | ---: |
| Pas | 12 blocs | 30 % |
| Voix | 16 blocs | 30 % |
| Action spéciale | 24 blocs | 65 % |
| Cri | 48 blocs | 80 % |
| Rugissement, colonne | 160 et 320 blocs | 100 % |

Le mixage est individuel. Un seul rayon par signal local et par auditeur à portée vérifie les collisions entre les oreilles et la source. Il ignore les liquides et les blocs traversables. Une zone non chargée entre les deux compte comme un obstacle. Les murs supplémentaires ne cumulent aucun malus. Les avertissements de quartier gardent leur portée et ne lancent aucun rayon. Ces réglages ne changent ni la perception des infectés dans `NoiseService`, ni les points rouges du radar. Derrière une vitre, un infecté peut être à la fois visible et assourdi.

Les cinq espèces régionales utilisent chacune un son natif différent. La hauteur du son change en chasse et l’intervalle entre deux voix varie de 3,8 à 7,8 secondes. L’enregistrement de nouvelles voix, le contrôle d’une meute au casque et la comparaison Java/mobile restent ouverts.

## D04 · Habitat des cinq espèces actuelles

Les tirages partagent les places déjà autorisées par le directeur de menace. Les pourcentages sont conditionnels. Ils ne donnent pas une fréquence par minute. Quand un survivant abat l’une de ces espèces, le supplément propre à l’espèce a une chance sur cinq de tomber.

| Espèce | Tirage et silhouette native | Danger et signal | Supplément |
| --- | --- | --- | --- |
| Veilleur des cendres | 12 % des marcheurs extérieurs admissibles aux Forges mortes et aux Salines rouges. Zombie momifié ×1,04 | Faim, plainte rauque | Carabine Aube |
| Naufragé du gel | Même tirage dans les Hauts de givre. Vagabond ×1,02 | Ralentissement, cliquetis | Sac à dos |
| Rat des drains | Une place sur sept des patrouilles d’égout admissibles. Poisson d’argent ×1,55 | Poison, couinement | Bottes silencieuses |
| Dévoreur de vase | Rencontre marine admissible hors tirage réussi de Sonde. Gardien ×1,30 | Faiblesse, grésillement | Visière thermique |
| Sonde des abysses | Une chance sur douze par rencontre marine en eau profonde. Gardien ×1,95 | Obscurité, PV triplés dans la limite de 1 024, grondement | Fusil Atlas |

En zone inondée, un candidat marcheur sur quatre peut donner une rencontre marine. Les deux gardiens requièrent un volume libre de **3 × 3 × 3** blocs d’eau sous la surface comprise, de Y 60 à 62. Une pile de pont, une coque en blocs, une bordure, une protection ou un chunk absent sur l’emprise interdit l’apparition. Pour une Sonde, la colonne centrale doit rester en eau jusqu’à Y 55 inclus, soit **huit blocs**. Dans trois à sept blocs d’eau, le Dévoreur prend sa place. Le contrôle porte sur les blocs au moment du tirage. Les collisions avec les embarcations mobiles restent à essayer sur le terrain.

## D10 à D23 · Choix de conception

Les pistes suivantes sont des propositions originales à comparer aux cinq profils ci-dessus avant tout ajout. Les coûts sont des objectifs par rencontre, sans mesure de charge. Les lignes écartées ont une fréquence nulle, aucun butin supplémentaire et aucun coût en jeu.

| ID et piste | Décision proposée, habitat et fréquence | Silhouette, animation, signal et difficulté | Récompense et coût prévu |
| --- | --- | --- | --- |
| D10 · Zombie biologique | Garder le Veilleur dans les décharges des Forges, tirage actuel | Adulte voûté, poitrine qui se contracte avant la toux. Faim, risque moyen | Garder la carabine. Un corps, deux pièces animées au plus |
| D11 · Forêt de cauchemars | Retenir une ambiance de Canopée, une alerte espacée par groupe | Craquement puis branches agitées, sans attaquant garanti. Risque faible | Aucun gain. Un son et quelques particules locales |
| D12 · Silhouette élancée | Écarter une seconde espèce de traque nocturne | La silhouette haute, le pas suspendu et le souffle du Stalker occupent déjà ce rôle difficile | Conserver le budget de Stalker |
| D13 · Rat des égouts | Conserver les patrouilles actuelles | Corps bas, queue articulée et bond bref annoncé par un grattement. Danger moyen en groupe | Garder les bottes. Une pièce mobile par rat |
| D14 · Troll | Écarter ce géant des rues | Masse lourde, frappe lente et cri grave feraient doublon avec le Briseur | Aucun ajout |
| D15 · Boss | Écarter le deuxième poursuivant majeur | Charge et rugissement de forte intensité nuiraient à la reconnaissance de Némésis | Aucun ajout |
| D16 · Léviathan | Approfondir la Sonde existante en haute mer, même tirage rare | Nageoires larges, sillage latéral puis grondement. Forte menace, esquive possible en virant avant l’impact | Garder Atlas. Deux nageoires mobiles, tester le renversement séparément |
| D17 · Crocodile | Prototyper un affût de berge en marais, une chance sur dix à la place du Dévoreur près d’une rive | Deux blocs de long, claquement de mâchoire avant une sortie limitée à trois blocs. Risque élevé | Visière du Dévoreur. Un corps, mâchoire et queue |
| D18 · Cerf lumineux | Essayer un animal paisible balisé en forêt, au plus un par secteur actif | Taille d’un cheval, lueur ambre intermittente du collier, tête levée et fuite au bip. Risque indirect | Une piste vers une cache, aucun gain à le tuer. Un corps et un collier |
| D19 · Gobelin guerrier | Écarter le combattant fantastique | Petite silhouette armée, parades et cri martial éloignés de la faune de 2060 | Aucun ajout |
| D20 · Golem | Tester un ancien manutentionnaire en exosquelette aux Forges, au plus un par groupe de siège | Trois blocs de haut, vérins bruyants puis coup frontal. Danger élevé, respecter les protections et l’accès latéral | Kit de réparation. Quatre pièces animées, réemploi des limites du siège |
| D21 · Créature à tête ouverte | Écarter la reproduction de la référence. Poursuivre le masque propre au Résonant | En alpha.149 deux volets bruns articulés s’ouvrent en 700 ms pendant les dix secondes d’écoute. Déclic à étudier | Aucun second monstre. Deux plaques à tester sur le modèle existant |
| D22 · Requins | Tester un prédateur du chenal après blessure dans l’eau, une seule poursuite active par nageur | Deux blocs de long, aileron et battement d’eau avant la charge. Forte menace, fin de piste à la sortie de l’eau | Trousse de soin rare. Un corps et un aileron, aucune recherche globale |
| D23 · Hollow | Garder le Naufragé sur les hauteurs, tirage actuel | Taille humaine, manteau raidi, boiterie et tintement de glace. Risque moyen accru dans la neige | Garder le sac. Une pièce de manteau au plus |

## Accès aux références et contrôles

Le 27 décembre 2026, consultation des fiches D11 et D22 avec droits réservés. La fiche gratuite D13 indique Minecraft 1.21 et Blockbench, sans autorisation de redistribution établie. Seul le titre de D20 était exploitable. Les dix autres fiches n’étaient pas accessibles lors de cette lecture. Les propositions correspondantes partent des indications du propriétaire. Aucun modèle, son ou code de ces fiches n’a été importé. La [page Sources](../site/src/content/docs/guides/sources-estuaire.md) rassemble les liens.

- `InfectedAudioTest` couvre les courbes, les seuils et les coefficients. Le contrôle Paper de `Sightings.selfTest` compare le même auditeur et le même infecté en plein air puis derrière la pierre et le verre.
- `MarineHabitatTest` contrôle les seuils de profondeur, les neuf colonnes, les coordonnées négatives et le nombre de sondages. Il simule les colonnes refusées. À compléter par une observation des gardiens au port, près d’une pile de pont et d’une limite de zone revendiquée.
- Garder les contrôles de pas sur herbe et sable, d’écoute et de retrait silencieux du Résonant. Vérifier sur client la lisibilité du masque et la variation du timbre avec la distance.
