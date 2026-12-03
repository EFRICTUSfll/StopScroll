package com.stopscroll.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap

/** Toutes les notifications de l'app passent ici : même logo partout. */
object Notifier {
    const val CH_MOTIV = "stopscroll_channel"
    const val CH_REPORT = "stopscroll_report"

    const val ID_BLOCK = 1
    const val ID_CONSCIOUS = 2
    const val ID_REPORT = 3

    fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CH_MOTIV, "Motivation", NotificationManager.IMPORTANCE_HIGH)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_REPORT, "Bilan du soir", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    private fun logo(ctx: Context): Bitmap? =
        ContextCompat.getDrawable(ctx, R.drawable.ic_logo)?.toBitmap(192, 192)

    fun send(ctx: Context, id: Int, text: String, channel: String = CH_MOTIV, title: String = "StopScroll") {
        ensureChannels(ctx)
        val open = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setLargeIcon(logo(ctx))
            .setColor(0xFF2A86FF.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(id, n)
    }
}
