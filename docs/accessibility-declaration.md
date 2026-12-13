# Déclaration d'utilisation du service d'accessibilité

Texte à adapter dans le formulaire de la Play Console. Il décrit ce que fait réellement le code : relis-le avec le code avant envoi.

## Fonction principale de l'application

StopScroll aide les utilisateurs à réduire le défilement sans fin. L'utilisateur choisit des applications (par exemple Instagram, TikTok, YouTube) et, pour certaines, une section précise à bloquer (Reels, Shorts, Spotlight). Quand il ouvre la section choisie, StopScroll le ramène en arrière.

## Pourquoi le service d'accessibilité est nécessaire

Android ne fournit aucune autre interface permettant de savoir quelle section d'une autre application est affichée, ni de revenir en arrière. Sans le service, seul un blocage de l'application entière (sans choix de section) serait possible, ce qui oblige l'utilisateur à renoncer à des usages légitimes comme les messages.

## Données consultées

- Nom du paquet de l'application au premier plan (événements de fenêtre).
- Pour les seules applications choisies par l'utilisateur : la structure de l'écran (identifiants, descriptions et état « sélectionné » des onglets et boutons de navigation), lue en mémoire pour repérer la section visée.

## Ce que le service ne fait pas

Il ne lit pas les messages, les mots de passe ni les saisies. Il ne stocke pas le contenu des écrans. Il n'envoie aucune donnée hors de l'appareil. Il ne remplit pas de formulaires et n'effectue pas d'achats.

## Actions effectuées

Action Retour, action Écran d'accueil et, dans Instagram, un appui sur l'onglet du fil d'actualité pour sortir de l'onglet Reels.

## Divulgation et consentement

Avant d'ouvrir les réglages d'accessibilité, l'application affiche un écran dédié (« Accepter et continuer » / « Refuser ») qui décrit les données lues, la finalité et ce qui n'est pas fait. La date de l'accord est enregistrée. Sans accord, le service n'analyse aucun écran et l'application reste utilisable pour les statistiques. L'accord peut être retiré dans les réglages de l'application ou en désactivant le service dans Android.

## Script de la vidéo de démonstration (environ 30 secondes)

1. (0 à 5 s) Écran d'accueil de StopScroll, bandeau « À configurer ». Appui sur « Activer ».
2. (5 à 12 s) L'écran de divulgation s'affiche. Défilement lent pour montrer les quatre blocs (ce qui est lu, pourquoi, ce qui n'est pas fait, tu gardes la main). Appui sur « Accepter et continuer ».
3. (12 à 18 s) Réglages Android d'accessibilité : activation du service StopScroll, validation de la boîte de dialogue système.
4. (18 à 30 s) Dans Instagram : ouvrir les messages, un profil et la recherche (rien n'est bloqué), puis toucher l'onglet Reels : l'application revient au fil et StopScroll affiche une notification.

Prévoir une capture d'écran de l'écran de divulgation pour le formulaire.
