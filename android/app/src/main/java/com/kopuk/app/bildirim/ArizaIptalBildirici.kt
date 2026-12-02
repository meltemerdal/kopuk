package com.kopuk.app.bildirim

import android.content.Context
import com.kopuk.app.R
import com.kopuk.app.RezervasyonlarimActivity
import com.kopuk.app.model.Rezervasyon
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 7.3 — Rezervasyonu, makine arızalandığı için iptal edilen öğrenciye bildirim gösterir.
 *
 * Spark (ücretsiz) planda sunucu kodu çalışmadığı için başka telefona anında push gönderilemiyor.
 * Bunun yerine rezervasyon sahibinin kendi uygulaması iptali fark edip yerel bildirim gösteriyor:
 * ana sayfa açıkken canlı dinleyerek, kapalıyken [ArizaIptalIscisi] ile ~15 dk'da bir kontrol ederek.
 * Aynı iptal için iki kez bildirim gitmesin diye gösterilenler telefonda saklanır.
 */
object ArizaIptalBildirici {

    private const val TERCIHLER = "ariza_iptal_bildirimleri"
    private const val ANAHTAR_GOSTERILENLER = "gosterilenler"

    /** Başlangıcı bu kadar önce geçmiş iptaller için artık bildirim göstermeye gerek yok. */
    private const val ESKI_SAYILMA_MS = 60 * 60_000L

    private val TARIH_SAAT_BICIMI: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMMM HH:mm", Locale.forLanguageTag("tr"))

    /** [iptaller] içinden daha önce bildirilmemiş olanlar için bildirim gösterir. */
    fun isle(context: Context, iptaller: List<Rezervasyon>, simdiMs: Long = System.currentTimeMillis()) {
        val tercihler = context.getSharedPreferences(TERCIHLER, Context.MODE_PRIVATE)
        val gosterilenler = tercihler.getStringSet(ANAHTAR_GOSTERILENLER, emptySet()).orEmpty()

        val yeniler = bildirilecekler(iptaller, gosterilenler, simdiMs)
        if (yeniler.isEmpty()) return

        for (rez in yeniler) {
            BildirimYardimcisi.bildirimGoster(
                context = context,
                bildirimId = 2000 + (rez.id.hashCode() and 0xFFFF),
                baslik = context.getString(R.string.bildirim_ariza_iptal_baslik, rez.makineAdi),
                icerik = context.getString(
                    R.string.bildirim_ariza_iptal_icerik,
                    rez.baslangicTarihSaati().format(TARIH_SAAT_BICIMI),
                ),
                hedef = RezervasyonlarimActivity::class.java,
            )
        }
        tercihler.edit()
            .putStringSet(ANAHTAR_GOSTERILENLER, gosterilenler + yeniler.map { it.id })
            .apply()
    }

    /** Birim test edilebilir süzme: arıza iptali, daha önce gösterilmemiş ve çok eski değil. */
    fun bildirilecekler(
        iptaller: List<Rezervasyon>,
        gosterilenler: Set<String>,
        simdiMs: Long,
    ): List<Rezervasyon> = iptaller.filter {
        it.arizaIleIptalMi && it.id !in gosterilenler && it.baslangicMs > simdiMs - ESKI_SAYILMA_MS
    }
}
