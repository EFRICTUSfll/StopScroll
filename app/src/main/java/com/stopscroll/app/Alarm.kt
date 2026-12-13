package com.stopscroll.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.time.ZonedDateTime

/**
 * Réveil.
 *
 * - Programmé avec AlarmManager.setAlarmClock : alarme exacte conçue pour les réveils, qui ne demande
 *   AUCUNE permission spéciale, sonne à l'heure même en veille profonde et app fermée.
 * - La sonnerie est jouée par un service de premier plan (nécessaire : sans lui Android coupe le son).
 * - Quand l'utilisateur arrête le réveil (ou après 10 min sans l'arrêter), un blocage de 15 min démarre.
 */
object AlarmState {
    /** Vrai pendant que le réveil sonne (lu par l'écran du réveil pour se fermer tout seul). */
    var ringing by mutableStateOf(false)
}

object AlarmScheduler {
    private const val REQ_FIRE = 7001
    private const val REQ_SHOW = 7002

    /** Prochaine sonnerie : heure locale, décalage horaire et changement d'heure gérés par java.time. */
    fun nextTriggerMs(hour: Int, minute: Int, now: ZonedDateTime = ZonedDateTime.now()): Long {
        var t = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
        if (!t.isAfter(now.plusSeconds(30))) t = t.plusDays(1)
        return t.toInstant().toEpochMilli()
    }

    private fun firePending(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, REQ_FIRE, Intent(ctx, AlarmReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    /** (Re)programme le prochain réveil, ou l'annule s'il est désactivé. */
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (!Store.alarmEnabled(ctx)) {
            am.cancel(firePending(ctx))
            return
        }
        val at = nextTriggerMs(Store.alarmHour(ctx), Store.alarmMinute(ctx))
        val show = PendingIntent.getActivity(
            ctx, REQ_SHOW, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), firePending(ctx))
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        AlarmScheduler.schedule(context)          // prochain réveil : demain
        if (!Store.alarmEnabled(context)) return
        val i = Intent(context, AlarmService::class.java).setAction(AlarmService.ACTION_RING)
        try {
            ContextCompat.startForegroundService(context, i)
        } catch (e: Exception) {
            AlarmNotifications.postFallback(context)   // au pire : notification d'alarme
        }
    }
}

/** Redémarrage, mise à jour de l'app, changement d'heure ou de fuseau : on reprogramme. */
class AlarmBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        AlarmScheduler.schedule(context)
    }
}

object AlarmSounds {
    class Sound(val title: String, val uri: String)

    private val attrs: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    fun defaultUri(): Uri =
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

    fun resolve(ctx: Context): Uri {
        val s = Store.alarmSound(ctx)
        return if (s.isBlank()) defaultUri() else Uri.parse(s)
    }

    /** Sonneries d'alarme installées sur le téléphone (pas de fichier audio embarqué dans l'app). */
    fun list(ctx: Context): List<Sound> = runCatching {
        val rm = RingtoneManager(ctx)
        rm.setType(RingtoneManager.TYPE_ALARM)
        val c = rm.cursor
        val out = ArrayList<Sound>()
        out.add(Sound("Sonnerie par défaut", ""))
        while (c.moveToNext() && out.size < 13) {
            out.add(Sound(c.getString(RingtoneManager.TITLE_COLUMN_INDEX), rm.getRingtoneUri(c.position).toString()))
        }
        c.close()
        out as List<Sound>
    }.getOrDefault(listOf(Sound("Sonnerie par défaut", "")))

    fun titleOf(ctx: Context, uri: String): String {
        if (uri.isBlank()) return "Sonnerie par défaut"
        return runCatching { RingtoneManager.getRingtone(ctx, Uri.parse(uri)).getTitle(ctx) }
            .getOrDefault("Sonnerie choisie")
    }

    /** Ringtone configurée pour le canal « alarme » (volume d'alarme du téléphone). */
    fun ringtone(ctx: Context, uri: Uri, loop: Boolean): Ringtone? {
        val r = runCatching { RingtoneManager.getRingtone(ctx, uri) }.getOrNull() ?: return null
        r.setAudioAttributes(attrs)
        r.setLooping(loop)
        return r
    }
}

object AlarmNotifications {
    const val CH_RING = "alarm_ring"
    const val CH_FALLBACK = "alarm_fallback"

    fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val ring = NotificationChannel(CH_RING, "Réveil", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Notification affichée pendant que le réveil sonne"
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val fallback = NotificationChannel(CH_FALLBACK, "Réveil (secours)", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Utilisé si le système refuse de lancer la sonnerie"
            setSound(
                AlarmSounds.defaultUri(),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
            )
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannels(listOf(ring, fallback))
    }

    fun build(ctx: Context, channel: String): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val stop = PendingIntent.getService(
            ctx, 7103, Intent(ctx, AlarmService::class.java).setAction(AlarmService.ACTION_STOP), flags
        )
        val open = PendingIntent.getActivity(
            ctx, 7104,
            Intent(ctx, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            flags
        )
        val stopAction = Notification.Action.Builder(
            Icon.createWithResource(ctx, android.R.drawable.ic_media_pause), "Arrêter", stop
        ).build()
        return Notification.Builder(ctx, channel)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Réveil")
            .setContentText("%02d:%02d".format(Store.alarmHour(ctx), Store.alarmMinute(ctx)))
            .setCategory(Notification.CATEGORY_ALARM)
            .setOngoing(true)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .addAction(stopAction)
            .build()
    }

    fun postFallback(ctx: Context) {
        ensureChannels(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.notify(AlarmService.NOTIF_ID, build(ctx, CH_FALLBACK))
    }
}

class AlarmService : Service() {

    companion object {
        const val ACTION_RING = "com.stopscroll.app.RING"
        const val ACTION_STOP = "com.stopscroll.app.STOP"
        const val NOTIF_ID = 7100
        const val MAX_RING_MS = 10 * 60_000L      // coupe le son après 10 min si personne ne l'arrête
    }

    private var ringtone: Ringtone? = null
    private val handler = Handler(Looper.getMainLooper())
    private val timeout = Runnable { finishAlarm() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) finishAlarm() else ring()
        return START_NOT_STICKY
    }

    private fun ring() {
        if (AlarmState.ringing) return
        AlarmState.ringing = true
        AlarmNotifications.ensureChannels(this)
        startForeground(
            NOTIF_ID,
            AlarmNotifications.build(this, AlarmNotifications.CH_RING),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )
        ringtone = AlarmSounds.ringtone(this, AlarmSounds.resolve(this), loop = true)
            ?: AlarmSounds.ringtone(this, AlarmSounds.defaultUri(), loop = true)
        runCatching { ringtone?.play() }
        handler.postDelayed(timeout, MAX_RING_MS)
    }

    /** Arrêt (bouton ou délai de 10 min) : on coupe le son et le blocage de 15 min démarre. */
    private fun finishAlarm() {
        handler.removeCallbacks(timeout)
        runCatching { ringtone?.stop() }
        ringtone = null
        AlarmState.ringing = false
        Store.startWakeBlock(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(timeout)
        runCatching { ringtone?.stop() }
        AlarmState.ringing = false
        super.onDestroy()
    }
}

/** Écran du réveil : s'affiche même téléphone verrouillé, avec un seul bouton. */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            StopScrollTheme {
                GlassBackground {
                    var seenRinging by remember { mutableStateOf(false) }
                    if (AlarmState.ringing) seenRinging = true
                    LaunchedEffect(AlarmState.ringing, seenRinging) {
                        // le son s'est arrêté tout seul (délai de 10 min) : on ferme l'écran
                        if (seenRinging && !AlarmState.ringing) finish()
                    }
                    AlarmScreen(onStop = { stopAlarm() })
                }
            }
        }
    }

    private fun stopAlarm() {
        startService(Intent(this, AlarmService::class.java).setAction(AlarmService.ACTION_STOP))
        finish()
    }
}

@Composable
private fun AlarmScreen(onStop: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Réveil", fontSize = 18.sp, color = TextSoft)
        Text(
            "%02d:%02d".format(Store.alarmHour(ctx), Store.alarmMinute(ctx)),
            fontSize = 72.sp,
            fontWeight = FontWeight.Light
        )
        Text(
            "Quand tu arrêtes le réveil, tes apps bloquées restent bloquées " +
                "${Store.WAKE_BLOCK_MINUTES} minutes.",
            fontSize = 14.sp,
            color = TextSoft,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        GlassButton(text = "Arrêter", onClick = onStop, modifier = Modifier.fillMaxWidth())
    }
}
