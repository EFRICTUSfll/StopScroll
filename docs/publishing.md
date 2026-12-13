# Publier StopScroll : signature, AAB et identifiants AdMob

## 0. Mettre à jour le workflow (à faire par toi)

Le jeton GitHub utilisé par l'assistant ne peut pas modifier `.github/workflows`. Copie le contenu de `docs/workflow-build.yml` dans `.github/workflows/build.yml` (interface web de GitHub, icône crayon). Le workflow produit l'APK de test comme avant, et l'AAB signé dès que les secrets ci-dessous existent.

## 1. Créer la clé de signature (une seule fois)

Sur ton ordinateur (Java installé) :

    keytool -genkeypair -v -keystore stopscroll-release.jks -alias stopscroll -keyalg RSA -keysize 4096 -validity 10000

Retiens les deux mots de passe (stockage et clé). Ne commite jamais ce fichier. Sauvegarde-le hors ligne (deux copies : gestionnaire de mots de passe et disque externe). Perdre la clé empêche de publier des mises à jour, sauf si tu actives Play App Signing (recommandé : Google conserve la clé de signature de l'application, la tienne devient la clé d'envoi, remplaçable en cas de perte).

## 2. Secrets et variables GitHub

Dépôt, Settings, Secrets and variables, Actions.

Secrets :

| Nom | Contenu |
|---|---|
| KEYSTORE_BASE64 | le fichier .jks encodé : sous Linux ou macOS `base64 -w0 stopscroll-release.jks` ; sous Windows PowerShell `[Convert]::ToBase64String([IO.File]::ReadAllBytes("stopscroll-release.jks"))` |
| KEYSTORE_PASSWORD | mot de passe du stockage |
| KEY_ALIAS | stopscroll |
| KEY_PASSWORD | mot de passe de la clé |
| ADMOB_APP_ID | identifiant d'application AdMob (ca-app-pub-...~...) |
| ADMOB_BANNER_ID | bloc d'annonces bannière |
| ADMOB_REWARDED_ID | bloc d'annonces récompensée |
| ADMOB_INTERSTITIAL_ID | facultatif (plein écran désactivé) |

Variables (non secrètes) : PUBLISHER_NAME, PUBLISHER_ADDRESS, SUPPORT_EMAIL, PRIVACY_URL, TERMS_URL.

Sans les secrets de signature, le workflow produit seulement l'APK de test (identifiants publicitaires de test). Avec eux, il produit aussi l'AAB signé (artefact StopScroll-AAB) et s'arrête en erreur si un identifiant AdMob manque, pour ne jamais publier d'identifiants de test.

## 3. Numéros de version

versionCode = 100 + numéro d'exécution du workflow (toujours croissant). versionName : propriété VERSION_NAME (défaut 1.3.0).

## 4. Envoi

Play Console, Production ou Test fermé, Créer une version, envoyer StopScroll-AAB (app-release.aab).

## 5. Cible Android (targetSdk) : à relever avant de publier

Le projet cible encore l'API 34. Google impose un niveau minimum qui augmente chaque année, et 34 est probablement insuffisant aujourd'hui : vérifie l'exigence en vigueur dans la Play Console (page « Exigences relatives au niveau d'API cible »).

Passer à l'API 36 demande de changer ensemble : le plugin Android Gradle (8.5.2 vers 8.9.1 dans `build.gradle.kts` à la racine), Gradle (8.11.1, déjà dans `docs/workflow-build.yml`), puis `compileSdk` et `targetSdk` à 36 dans `app/build.gradle.kts`. Je n'ai pas pu le faire dans le même commit, car cela dépend du workflow à mettre à jour d'abord (section 0). Dis-moi quand le workflow est en place et je pousse ce changement séparément, pour pouvoir le revenir facilement si la compilation échoue.

## 6. Tester le consentement publicitaire

En debug, le formulaire simule l'Espace économique européen. Sur un téléphone réel, ajoute ton identifiant d'appareil haché : lance l'application, cherche dans Logcat « Use new ConsentDebugSettings.Builder().addTestDeviceHashedId » puis passe la valeur en propriété UMP_TEST_DEVICE. Utilise un test pour vérifier qu'aucune publicité n'apparaît avant ton choix.
