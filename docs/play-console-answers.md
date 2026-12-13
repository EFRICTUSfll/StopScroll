# Réponses recommandées pour la Google Play Console

À vérifier avant envoi : les formulaires de Google évoluent. Relis chaque question dans la console et compare avec la documentation officielle actuelle (centre d'aide Play Console, rubriques « Sécurité des données », « Déclaration d'utilisation d'AccessibilityService », « Public cible et contenu »).

## 1. Formulaire « Sécurité des données »

Principe : Google appelle « collecte » toute donnée transmise hors de l'appareil. Les données locales de StopScroll (temps d'écran, apps bloquées, prénom, projets, réponses de pause, séries, sessions) ne quittent pas l'appareil : à ne pas déclarer comme collectées.

Le SDK AdMob, lui, transmet des données à Google. Réponses recommandées :

| Question | Réponse recommandée |
|---|---|
| L'appli collecte ou partage-t-elle des données ? | Oui (via le SDK publicitaire) |
| Données chiffrées en transit ? | Oui |
| Moyen de demander la suppression ? | Oui : bouton « Effacer toutes mes données » pour les données locales ; pour les données publicitaires, outils Google |
| Identifiants de l'appareil ou autres | Collecté et partagé. Finalités : publicité ou marketing, prévention de la fraude, sécurité et conformité |
| Activité dans l'appli (interactions avec les pubs) | Collecté et partagé. Finalités : publicité ou marketing, analyse |
| Infos sur l'appli et performances (journaux de plantage, diagnostics) | Collecté et partagé. Finalités : analyse, performances |
| Position approximative | À vérifier : la page d'aide Google sur les données d'AdMob indique si l'adresse IP est comptée ici |
| Collecte facultative ou obligatoire ? | Dans l'EEE, au Royaume-Uni et en Suisse elle dépend du consentement ; ailleurs elle n'est pas désactivable dans l'appli. Choisis l'option qui correspond à ta lecture de la page d'aide Google |
| Examen de sécurité indépendant | Non |

Si la configuration distante est un jour activée : déclarer une requête réseau (adresse IP du serveur d'hébergement) et mettre à jour la politique.

## 2. Déclaration « Contient des publicités »

Oui. Formats : bannières et publicités récompensées (plein écran désactivé par défaut).

## 3. Classification du contenu (IARC)

Questionnaire : aucune violence, aucun contenu sexuel, aucun langage grossier, aucun contenu généré par les utilisateurs, aucun partage de position, aucun achat intégré, aucun jeu d'argent. L'application est un outil. Réponds honnêtement à chaque question : la note est calculée par le questionnaire, pas choisie.

## 4. Public cible

Recommandation : 16-17 ans et 18 ans et plus, cohérent avec la politique de confidentialité (16 ans minimum). Ne coche aucune tranche d'âge inférieure à 16 ans : l'application n'est pas destinée aux enfants et ne doit pas relever de la politique Familles.

Alternative plus prudente : ne cocher que « 18 ans et plus ». Cela évite des questions sur l'âge de consentement numérique selon les pays (certains États de l'UE fixent 16 ans), au prix d'exclure les 16-17 ans de la cible déclarée. Si tu choisis cette option, mets à jour l'âge minimum dans la politique et les conditions.

## 5. Déclaration d'utilisation de l'API AccessibilityService

Voir docs/accessibility-declaration.md. Point d'honnêteté : Google examine ces déclarations de près et peut refuser une application qui n'est pas un outil d'accessibilité. Je ne peux pas garantir l'acceptation. Ne coche pas « outil d'accessibilité » (isAccessibilityTool) : StopScroll n'en est pas un.

## 6. Accès aux statistiques d'usage (PACKAGE_USAGE_STATS)

Fonction principale : afficher et analyser le temps d'écran de l'utilisateur, ses objectifs et ses bilans, en local. Justification : sans cette permission, l'application ne peut ni mesurer le temps d'écran, ni calculer l'objectif du jour, ni appliquer un temps autorisé par application. Les données ne quittent pas l'appareil. L'utilisateur donne son accord dans un écran dédié avant d'ouvrir les réglages Android, et peut le retirer à tout moment. Alternative sans cette permission : aucune qui donne un résultat équivalent (le temps par application n'est pas accessible autrement).
