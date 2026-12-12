# StopScroll

App Android qui réduit les distractions (scroll infini) tout en laissant passer les messages.

- **Blocage au choix** (onglet Blocage) : pour chaque app, on choisit de bloquer l'application entière
  ou seulement la partie qui fait scroller (Reels Instagram, Shorts YouTube, Spotlight Snapchat,
  Reels Facebook). Les apps du téléphone peuvent aussi être bloquées entièrement ou sur une seule
  section (nom d'onglet).
- **Instagram** : seuls les Reels sont bloqués. Messages, profils, recherche et fil restent libres.
  Un reel reçu en message peut être regardé, mais passer au suivant est bloqué.
- **Mode focus** (blocage) ou **mode conscient** (15 min, puis retour automatique au focus).
- **Objectif quotidien** choisi au démarrage. L'accueil affiche le pourcentage de l'objectif atteint.
- **Bilan du soir** : temps passé, pourcentage de l'objectif, comparaison avec hier.
- Temps d'écran en direct, déverrouillages, projections 1 an / 20 ans, projets dans les notifications.

## Obtenir l'APK
1. Envoie ce projet sur GitHub (nouveau dépôt).
2. Onglet **Actions** → workflow **Build APK** → attends le ✅ (3 à 6 min).
3. Clique sur le run → section **Artifacts** → télécharge **StopScroll-APK**.
4. Dézippe, envoie `app-debug.apk` sur ton téléphone, installe-le.

## Logo
Remplace `app/src/main/res/drawable-nodpi/logo.png` (carré, 1024x1024, garde le motif dans les ~60 %
du centre) : c'est l'icône de l'app, le logo dans l'app et la grande icône des notifications.
La petite icône de la barre de statut (`res/drawable/ic_notification.xml`) doit rester blanche et
transparente : Android l'impose.

## Pubs (AdMob)
Voir `Ads.kt`. IDs de test par défaut : remplace-les par les tiens avant de publier.

Les pubs restent légères, car c'est le reproche le plus courant fait aux apps du même type :
- **Bannières** : accueil, blocage, réglages.
- **Pub récompensée** : pour passer en mode conscient, faire une pause, ou retirer une app du blocage.
- **Pub plein écran** (changement d'onglet) : désactivée. `Ads.INTERSTITIAL_ENABLED = true` la réactive.

Un délai de 10 secondes s'applique avant chaque pub qui débloque quelque chose : une pub courte
ne rend jamais le déblocage plus rapide.

## Mode conscient (15 minutes)
Passer du mode focus au mode conscient demande de regarder une pub récompensée (après le délai de
réflexion). Sans pub disponible : attente supplémentaire.

Le mode conscient dure **15 minutes**, puis l'app repasse **automatiquement en mode focus**. Si tu es
alors sur une app bloquée entièrement (TikTok par exemple, si elle est choisie), elle est bloquée
tout de suite. Rappels pendant le conscient : à 5 puis 10 min.

## Choix des apps à bloquer
- **Ajouter** une app : illimité, sans pub.
- **Remettre** une app retirée : à tout moment, sans pub.
- **Retirer** une app du blocage : délai de réflexion, pub, et **2 retraits maximum par jour**.

## Batterie
L'analyse de l'écran est limitée à une fois toutes les 0,6 s, et la vérification en arrière-plan toutes
les 15 s.
