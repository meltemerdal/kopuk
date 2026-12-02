package com.kopuk.app.bildirim

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.kopuk.app.AktifYikamaActivity
import com.kopuk.app.R

/**
 * Android bildirim kanalı ve izin kontrolü (adım 5.1).
 */
object BildirimYardimcisi {

    const val KANAL_ID = "kopuk_yikama_bildirimleri"

    /** Android 8+ için bildirim kanalını oluşturur (tekrar çağrılması güvenlidir). */
    fun kanaliOlustur(context: Context) {
        val kanal = NotificationChannel(
            KANAL_ID,
            context.getString(R.string.bildirim_kanal_adi),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.bildirim_kanal_aciklama)
        }
        val yonetici = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        yonetici.createNotificationChannel(kanal)
    }

    /** Android 13 (API 33) ve üzerinde POST_NOTIFICATIONS izni verilmiş mi? */
    fun izniVarMi(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    /** Bildirimi gösterir; izin yoksa sessizce atlar. Dokununca [hedef] ekranı açılır. */
    fun bildirimGoster(
        context: Context,
        bildirimId: Int,
        baslik: String,
        icerik: String,
        hedef: Class<out Activity> = AktifYikamaActivity::class.java,
    ) {
        kanaliOlustur(context)
        if (!izniVarMi(context)) return

        val acilisIntent = Intent(context, hedef).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val bekleyenIntent = PendingIntent.getActivity(
            context,
            bildirimId,
            acilisIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val bildirim = NotificationCompat.Builder(context, KANAL_ID)
            .setSmallIcon(R.drawable.ic_camasir)
            .setContentTitle(baslik)
            .setContentText(icerik)
            .setStyle(NotificationCompat.BigTextStyle().bigText(icerik))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(bekleyenIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(bildirimId, bildirim)
        } catch (_: SecurityException) {
            // İzin çalışma anında geri alınmışsa çökmeden çık.
        }
    }
}
