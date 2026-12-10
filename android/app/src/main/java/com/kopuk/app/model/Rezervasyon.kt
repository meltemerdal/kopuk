package com.kopuk.app.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Rezervasyon yaşam döngüsü durumları (docs/veri-yapisi.md).
 * BEKLIYOR → BASLADI → TAMAMLANDI, ya da IPTAL / SURESI_DOLDU.
 */
enum class RezervasyonDurumu {
    BEKLIYOR,
    BASLADI,
    TAMAMLANDI,
    IPTAL,
    SURESI_DOLDU,
}

/**
 * Tek bir makine rezervasyonu (adım 4.1–4.6).
 * Firestore yolu: "rezervasyonlar/{rezervasyonId}".
 */
data class Rezervasyon(
    val id: String,
    val kullaniciId: String,
    val camasirhaneId: String,
    val makineId: String,
    val makineAdi: String,
    val program: String,
    val sureDakika: Int,
    val baslangicMs: Long,
    val durum: RezervasyonDurumu = RezervasyonDurumu.BEKLIYOR,
    val olusturmaTarihiMs: Long? = null,
    /** İptal edildiyse neden: şimdilik sadece [IPTAL_NEDENI_ARIZA] (makine arızalandı, 7.3). */
    val iptalNedeni: String? = null,
) {
    /** Makine arızalandığı için sistem tarafından iptal edilmiş mi? (7.3) */
    val arizaIleIptalMi: Boolean
        get() = durum == RezervasyonDurumu.IPTAL && iptalNedeni == IPTAL_NEDENI_ARIZA

    /** Sadece henüz başlamamış ve 15 dk kuralı dolmamış (BEKLIYOR) rezervasyonlar değiştirilebilir. */
    val degistirilebilirMi: Boolean
        get() = durum == RezervasyonDurumu.BEKLIYOR

    /** Süresi dolmuş rezervasyonlar Rezervasyonlarım ekranında sola kaydırılarak silinebilir. */
    val solaKaydirilipSilinebilirMi: Boolean
        get() = durum == RezervasyonDurumu.SURESI_DOLDU

    /** 15 dakika kuralını (adım 6.2) uygulayarak ekranda gösterilecek güncel durumu döndürür. */
    fun efektifDurum(simdiMs: Long = System.currentTimeMillis()): RezervasyonDurumu =
        if (suresiDolduMu(durum, baslangicMs, simdiMs)) RezervasyonDurumu.SURESI_DOLDU else durum

    /** Başlangıç tarih/saatini yerel saat diliminde döndürür. */
    fun baslangicTarihSaati(bolge: ZoneId = ZoneId.systemDefault()): LocalDateTime =
        Instant.ofEpochMilli(baslangicMs).atZone(bolge).toLocalDateTime()

    companion object {
        /** Adım 6.2: Rezervasyon saatinden sonra 15 dk içinde başlatılmazsa sıra boşa çıkar. */
        const val ON_BES_DAKIKA_MS: Long = 15 * 60_000L

        /** Arıza bildirilince makinenin ileri rezervasyonları bu nedenle iptal edilir (7.3). */
        const val IPTAL_NEDENI_ARIZA = "ARIZA"

        private val BELGE_TARIH_SAAT_BICIMI: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")

        /**
         * Çakışmayı önleyen belirleyici belge kimliği (karar 3.1.3):
         * `{camasirhaneId}_{makineId}_{yyyyMMdd-HHmm}` → ör. `a-blok_y02_20261127-1900`.
         */
        fun belgeKimligi(
            camasirhaneId: String,
            makineId: String,
            tarih: LocalDate,
            saat: String,
        ): String {
            val yerelSaat = LocalTime.parse(saat)
            val damga = LocalDateTime.of(tarih, yerelSaat).format(BELGE_TARIH_SAAT_BICIMI)
            return "${camasirhaneId}_${makineId}_$damga"
        }

        /** Seçilen gün + "HH:mm" metnini milisaniye (epoch) değerine çevirir. */
        fun baslangicMilisaniyesi(
            tarih: LocalDate,
            saat: String,
            bolge: ZoneId = ZoneId.systemDefault(),
        ): Long = LocalDateTime.of(tarih, LocalTime.parse(saat))
            .atZone(bolge)
            .toInstant()
            .toEpochMilli()

        /** Firestore'daki durum metnini enum'a çevirir. */
        fun durumCozumle(deger: String?): RezervasyonDurumu = when (deger?.uppercase()) {
            "BASLADI" -> RezervasyonDurumu.BASLADI
            "TAMAMLANDI" -> RezervasyonDurumu.TAMAMLANDI
            "IPTAL" -> RezervasyonDurumu.IPTAL
            "SURESI_DOLDU" -> RezervasyonDurumu.SURESI_DOLDU
            else -> RezervasyonDurumu.BEKLIYOR
        }

        /** Adım 6.2: BEKLIYOR durumundaki rezervasyon başlangıçtan 15 dk sonra süresi dolmuş sayılır. */
        fun suresiDolduMu(
            durum: RezervasyonDurumu,
            baslangicMs: Long,
            simdiMs: Long = System.currentTimeMillis(),
        ): Boolean = durum == RezervasyonDurumu.BEKLIYOR && simdiMs > baslangicMs + ON_BES_DAKIKA_MS

        /** Bu durumdaki bir rezervasyon ilgili saat slotunu dolu tutar mı? */
        fun slotuDoluTutarMi(durum: RezervasyonDurumu): Boolean =
            durum == RezervasyonDurumu.BEKLIYOR || durum == RezervasyonDurumu.BASLADI

        /** 15 dakika kuralını da hesaba katarak saat slotunun hâlâ dolu olup olmadığını döndürür. */
        fun slotuDoluTutarMi(
            durum: RezervasyonDurumu,
            baslangicMs: Long,
            simdiMs: Long = System.currentTimeMillis(),
        ): Boolean = when (durum) {
            RezervasyonDurumu.BASLADI -> true
            RezervasyonDurumu.BEKLIYOR -> !suresiDolduMu(durum, baslangicMs, simdiMs)
            else -> false
        }
    }
}
