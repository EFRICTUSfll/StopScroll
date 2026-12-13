# Réveil et pause journalière : permissions et limites

## Nouvelles permissions du manifeste

| Permission | Pourquoi | Remarque |
|---|---|---|
| FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PLAYBACK | jouer la sonnerie du réveil | permissions « normales », accordées automatiquement. Le service ne tourne que pendant que le réveil sonne (10 min maximum) |
| USE_FULL_SCREEN_INTENT | afficher l'écran du réveil téléphone verrouillé | sur Android 14 et plus, Google restreint cette permission aux apps de réveil ou d'appel : si elle est refusée, le réveil sonne quand même et une notification avec le bouton Arrêter s'affiche |

Aucune permission d'alarme exacte n'est demandée : le réveil utilise `AlarmManager.setAlarmClock`.

## À déclarer dans la Play Console

- Déclaration des types de service de premier plan : type « lecture multimédia », justification : sonnerie d'un réveil choisi par l'utilisateur, arrêt par bouton ou après 10 minutes. Je ne peux pas garantir l'acceptation : Google contrôle ces déclarations.
- Permission d'intention plein écran : même justification (réveil).
- Politique de confidentialité : ajouter que l'heure du réveil, la sonnerie choisie et la durée de la pause journalière sont stockées sur le téléphone, sans envoi.

## Limites connues du réveil

- Après un redémarrage, le réveil est reprogrammé quand le téléphone est déverrouillé pour la première fois : les réglages ne sont pas lisibles avant. Un réveil réglé tôt le matin peut donc être manqué si le téléphone redémarre pendant la nuit et reste verrouillé.
- Si l'app est « arrêtée de force » depuis les réglages Android, le système annule ses alarmes jusqu'à la prochaine ouverture.
- Certains fabricants (Xiaomi, Huawei, Oppo…) peuvent restreindre les apps en arrière-plan. Pour un réveil, désactiver l'optimisation de batterie de StopScroll est conseillé.
- Le volume utilisé est celui de l'alarme du téléphone : à zéro, le réveil est silencieux.
- Le blocage de 15 minutes se mesure avec l'horloge du téléphone : changer l'heure manuellement peut le raccourcir.
