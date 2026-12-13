# Conformité : points de vigilance et ce que tu dois faire toi-même

## Audit du manifeste (fait)

- Permissions conservées : PACKAGE_USAGE_STATS, POST_NOTIFICATIONS, INTERNET, RECEIVE_BOOT_COMPLETED. Chacune est justifiée dans le manifeste.
- QUERY_ALL_PACKAGES : absente. La visibilité des apps passe par `<queries>` (intents MAIN/LAUNCHER et HOME).
- allowBackup désactivé ; règles d'extraction de données excluant tout (cloud et transfert d'appareil).
- Trafic non chiffré interdit (usesCleartextTraffic false).
- Composants exportés : seule l'activité principale l'est. Le récepteur de démarrage ne l'est plus (les diffusions du système lui parviennent quand même).
- Aucun appel de journalisation (Log) dans le code lu.

## Limites connues

- Le SDK publicitaire peut s'initialiser tout seul au démarrage via son propre composant. DELAY_APP_MEASUREMENT_INIT retarde ses mesures, mais je n'ai pas pu vérifier sur appareil qu'aucune requête ne part avant le consentement. Teste avec un analyseur réseau ou Logcat avant publication.
- Le service d'accessibilité reçoit des événements de toutes les applications (le fichier de configuration ne restreint pas les paquets, car les apps ajoutées par l'utilisateur sont dynamiques). Le code ignore immédiatement les applications non choisies. La divulgation le dit.
- Google peut refuser la déclaration d'accessibilité. Il n'existe pas de garantie d'acceptation.
- Appui automatique sur l'onglet du fil d'Instagram : à évaluer en partie 10 (risque de règle Play sur les actions automatiques).

## Disponibilité du nom « StopScroll »

- INPI (base de données des marques, France) et EUIPO (TMview) pour les marques dans les classes logiciels (9) et services informatiques (42).
- Base mondiale de l'OMPI (Global Brand Database).
- Recherche directe dans Google Play et l'App Store, et dans un moteur de recherche (noms proches : « Stop Scroll », « StopScrolling »).
- Nom de domaine et comptes de réseaux sociaux.
- Ce n'est pas un avis juridique : pour sécuriser le nom, demande conseil à un conseil en propriété industrielle.

## Marques de tiers

Aucun logo tiers n'est embarqué : les icônes affichées viennent des applications installées. La mention de non-affiliation figure dans l'application (Réglages, Confidentialité et légal, Marques et limites), à reprendre dans la fiche Play. Ne mentionne ni Apple, ni iOS, ni « Liquid Glass » dans la fiche.

## Allégations

Aucune promesse médicale (addiction, santé mentale, sommeil) ni chiffre invérifiable ne doit figurer dans l'application ni dans la fiche. Le README contient peut-être de tels passages : ils seront nettoyés en partie 12.

## Ta checklist personnelle

1. Compte développeur Google Play : frais d'inscription uniques, vérification d'identité, adresse et numéro de téléphone. Pour un compte personnel créé récemment, Google impose un test fermé avec un nombre minimal de testeurs pendant une durée minimale avant l'accès à la production : vérifie le nombre et la durée exacts dans la Play Console, ils ont changé plusieurs fois.
2. Statut d'éditeur : particulier ou entreprise. Si tu vends ou monétises dans l'UE, le règlement sur les services numériques impose d'afficher publiquement le nom, l'adresse et un moyen de contact de l'éditeur (statut « commerçant » dans la Play Console).
3. Compte AdMob : création, vérification de l'adresse et des informations de paiement, ajout de l'application, création des blocs bannière et récompensée.
4. Fichier app-ads.txt : publier sur le site web du développeur déclaré dans la fiche Play (ligne fournie par AdMob).
5. Hébergement de la politique de confidentialité : une page web publique, accessible sans connexion, qui n'est pas un PDF, à l'URL indiquée dans la Play Console et dans PRIVACY_URL (GitHub Pages convient).
6. Remplir les champs entre crochets des documents juridiques, puis les faire relire.
7. Déclaration des revenus publicitaires aux impôts (selon ton pays et ton statut) : demande à un comptable.
8. Tester sur un vrai téléphone : consentement publicitaire, divulgations, refus, retrait de consentement, effacement des données.
