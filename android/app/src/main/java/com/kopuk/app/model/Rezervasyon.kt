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
) {
    /** Sadece henüz başlamamış (BEKLIYOR) rezervasyonlar iptal edilebilir veya saati değiştirilebilir. */
    val degistirilebilirMi: Boolean
        get() = durum == RezervasyonDurumu.BEKLIYOR

    /** Başlangıç tarih/saatini yerel saat diliminde döndürür. */
    fun baslangicTarihSaati(bolge: ZoneId = ZoneId.systemDefault()): LocalDateTime =
        Instant.ofEpochMilli(baslangicMs).atZone(bolge).toLocalDateTime()

    companion object {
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

        /** Bu durumdaki bir rezervasyon ilgili saat slotunu dolu tutar mı? */
        fun slotuDoluTutarMi(durum: RezervasyonDurumu): Boolean =
            durum == RezervasyonDurumu.BEKLIYOR || durum == RezervasyonDurumu.BASLADI
    }
}
