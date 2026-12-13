---
title: Alertes de Ground Zero et du chat
description: Recevoir les alertes de siège et de largage sur téléphone ou ordinateur, avec ou sans compte administrateur.
sidebar: { order: 5 }
---

Une caisse vient de toucher le sol ou un infecté frappe votre avant-poste. Avec le panneau et DuckCatApocalypse **alpha.44**, vous pouvez recevoir ces deux alertes même après avoir fermé le site. Chaque appareil a ses propres réglages.

## Préparer son appareil

Ouvrez le site du serveur en **HTTPS**. Sur ordinateur et Android, utilisez un navigateur compatible avec Web Push. Sur iPhone et iPad, utilisez iOS ou iPadOS 16.4 ou plus récent. Dans Safari, choisissez **Partager → Sur l’écran d’accueil**, puis ouvrez DuckCatMine depuis cette icône. Cette [installation est nécessaire sur iOS](https://webkit.org/blog/13966/web-push-for-web-apps-on-ios-and-ipados/).

## Recevoir les alertes comme joueur

1. Dans Minecraft, tapez `/apoc alertes`. Cliquez sur le code pour le copier. Gardez-le privé. Il expire au bout de dix minutes et ne fonctionne qu’une fois.
2. Sur la page de connexion du serveur, ouvrez **Alertes joueur** et saisissez le code. Aucun compte web n’est nécessaire.
3. Cochez **Largages**, **Sièges** ou les deux. Appuyez sur **Activer les notifications** et acceptez la demande du navigateur.

Les sièges concernent vos avant-postes et ceux de votre équipe au moment de l’attaque. Les largages concernent toute la ville. Les coordonnées peuvent être visibles sur l’écran verrouillé.

Pour changer vos choix ou ajouter un appareil, recommencez avec un nouveau code. Vous pouvez associer jusqu’à huit appareils. Pour révoquer tous les appareils et le code en attente, tapez `/apoc alertes stop` dans le jeu.

## Régler les alertes comme administrateur

Dans **Chat → Notifications**, choisissez les messages du **Chat**, les **Largages** et la portée des **Sièges des avant-postes**. Choisissez **Mes bases et mon équipe** si votre compte porte votre pseudo Minecraft ou **Tous les sièges** pour superviser la ville entière. Les anciens abonnements restent limités au chat jusqu’à modification.

Utilisez **Activer les notifications** ou **Enregistrer mes choix**. Le bouton **Désactiver** retire l’abonnement de cet appareil. Sur un appareil partagé, retirez l’ancien abonnement avant de changer de compte. Gardez les comptes du panneau réservés aux administrateurs.

## Comprendre les envois

Une alerte de siège part au premier coup porté par un infecté sur une défense revendiquée. Les coups suivants font partie du même siège jusqu’à une minute sans impact. Le panneau ne renvoie pas les anciens événements au redémarrage.

La [démo de la fréquence radio](/DuckCatMine/demo/#radio) simule les envois. Sur un vrai serveur, **Tester l’affichage** vérifie que le navigateur affiche une notification locale. **Tester l’envoi** vérifie que le service Web Push accepte une notification du serveur. L’affichage dépend ensuite du système. Vérifiez les autorisations de l’application, le mode Concentration et les restrictions d’énergie. Si vous avez effacé les données du navigateur, réactivez votre abonnement.
