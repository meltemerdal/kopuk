package com.kopuk.app.bildirim

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.kopuk.app.R
import java.util.concurrent.TimeUnit

/**
 * Yıkama bildirimlerini WorkManager ile planlar (adım 5.2 ve 6.4):
 * 1) Bitmeden 5 dk önce
 * 2) Yıkama bittiğinde
 * 3) Bittikten 10 dk sonra — unutulan çamaşır hatırlatması (adım 6.4)
 */
object BildirimPlanlayici {

    private const val IS_BES_DK_KALA = "kopuk_bildirim_5dk"
    private const val IS_BITTI = "kopuk_bildirim_bitti"
    private const val IS_UNUTULAN = "kopuk_bildirim_unutulan_10dk"

    private const val BES_DK_MS = 5 * 60_000L
    private const val ON_DK_MS = 10 * 60_000L

    /** Birim test edilebilir saf gecikme hesabı. */
    data class PlanlananGecikmeler(
        val besDkKalaMs: Long?,
        val bitisMs: Long?,
        val unutulanMs: Long?,
    )

    fun gecikmeleriHesapla(bitisZamaniMs: Long, simdiMs: Long = System.currentTimeMillis()): PlanlananGecikmeler {
        val bitiseKalan = bitisZamaniMs - simdiMs
        val besDkKala = (bitiseKalan - BES_DK_MS).takeIf { it > 0L }
        val bitis = bitiseKalan.takeIf { it > 0L }
        val unutulan = (bitiseKalan + ON_DK_MS).takeIf { it > 0L }
        return PlanlananGecikmeler(
            besDkKalaMs = besDkKala,
            bitisMs = bitis,
            unutulanMs = unutulan,
        )
    }

    fun yikamaBildirimleriniPlanla(context: Context, makineAdi: String, bitisZamaniMs: Long) {
        BildirimYardimcisi.kanaliOlustur(context)
        val gecikmeler = gecikmeleriHesapla(bitisZamaniMs)
        val wm = WorkManager.getInstance(context)

        gecikmeler.besDkKalaMs?.let { gecikme ->
            planla(
                wm = wm,
                benzersizAd = IS_BES_DK_KALA,
                bildirimId = 1001,
                gecikmeMs = gecikme,
                baslik = context.getString(R.string.bildirim_5dk_baslik, makineAdi),
                icerik = context.getString(R.string.bildirim_5dk_icerik),
            )
        } ?: wm.cancelUniqueWork(IS_BES_DK_KALA)

        gecikmeler.bitisMs?.let { gecikme ->
            planla(
                wm = wm,
                benzersizAd = IS_BITTI,
                bildirimId = 1002,
                gecikmeMs = gecikme,
                baslik = context.getString(R.string.bildirim_bitti_baslik, makineAdi),
                icerik = context.getString(R.string.bildirim_bitti_icerik),
            )
        } ?: wm.cancelUniqueWork(IS_BITTI)

        gecikmeler.unutulanMs?.let { gecikme ->
            planla(
                wm = wm,
                benzersizAd = IS_UNUTULAN,
                bildirimId = 1003,
                gecikmeMs = gecikme,
                baslik = context.getString(R.string.bildirim_unutulan_baslik, makineAdi),
                icerik = context.getString(R.string.bildirim_unutulan_icerik),
            )
        } ?: wm.cancelUniqueWork(IS_UNUTULAN)
    }

    fun yikamaBildirimleriniIptalEt(context: Context) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(IS_BES_DK_KALA)
        wm.cancelUniqueWork(IS_BITTI)
        wm.cancelUniqueWork(IS_UNUTULAN)
    }

    private fun planla(
        wm: WorkManager,
        benzersizAd: String,
        bildirimId: Int,
        gecikmeMs: Long,
        baslik: String,
        icerik: String,
    ) {
        val veri = Data.Builder()
            .putInt(YikamaBildirimIscisi.KEY_BILDIRIM_ID, bildirimId)
            .putString(YikamaBildirimIscisi.KEY_BASLIK, baslik)
            .putString(YikamaBildirimIscisi.KEY_ICERIK, icerik)
            .build()

        val istek = OneTimeWorkRequestBuilder<YikamaBildirimIscisi>()
            .setInitialDelay(gecikmeMs, TimeUnit.MILLISECONDS)
            .setInputData(veri)
            .build()

        wm.enqueueUniqueWork(benzersizAd, ExistingWorkPolicy.REPLACE, istek)
    }
}
