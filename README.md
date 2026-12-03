# StopScroll

App Android qui réduit les distractions (scroll infini) tout en laissant passer les messages.

- **Blocage au choix** (onglet Blocage) : Instagram (Reels), TikTok, Snapchat (Spotlight),
  YouTube (Shorts), Facebook (Reels), X, Reddit, Pinterest, + n'importe quelle app installée.
- **Mode focus** (blocage) ou **mode conscient** (rappels à 5 puis 25 min).
- **Pause** de 10 s de respiration pour suspendre le blocage 10 min (sans pub).
- **Bilan du soir** : ta moyenne par jour, % vs semaine dernière, série sous ton objectif.
- Temps d'écran en direct, déverrouillages, projections 1 an / 20 ans, projets dans les notifs.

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

## Quitter le mode focus
Passer du mode focus au mode conscient demande de regarder une pub récompensée (souvent 15 à 30 s,
la durée est choisie par la régie, pas par l'app). Sans pub disponible : attente de 30 s.
Passer du conscient au focus reste instantané.
