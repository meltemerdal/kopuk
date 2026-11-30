package com.kopuk.app.model

/** Çamaşırhanedeki makinenin türü. */
enum class MakineTuru { YIKAMA, KURUTMA }

/**
 * Makinenin anlık durumu.
 * SENIN: makineyi şu an giriş yapmış kullanıcı kullanıyor (veritabanında tutulmaz,
 * durum == DOLU ve kullananId == aktifKullaniciId olduğunda istemcide hesaplanır).
 */
enum class MakineDurumu { BOS, DOLU, SENIN, ARIZALI }

/**
 * Tek bir çamaşır/kurutma makinesi (adım 3.3).
 * Firestore yolu: "camasirhaneler/{camasirhaneId}/makineler/{makineId}".
 */
data class Makine(
    val id: String,
    val ad: String,
    val tur: MakineTuru,
    val durum: MakineDurumu,
    /** Dolu ise programın bitmesine kalan dakika, değilse 0 (bitis'ten hesaplanır). */
    val kalanDakika: Int = 0,
    val kapasiteKg: Int = 8,
    val sira: Int = 0,
    val kullananId: String? = null,
    val program: String? = null,
    val baslangicMs: Long? = null,
    val bitisMs: Long? = null,
) {
    /** Aktif yıkama kartındaki ilerleme çubuğu için 0–100 arası yüzde. */
    fun ilerlemeYuzdesi(simdiMs: Long = System.currentTimeMillis()): Int =
        ilerlemeYuzdesiHesapla(baslangicMs, bitisMs, simdiMs)

    /** Program bitti mi? (Makine hâlâ DOLU görünüyor ama süresi dolmuş.) — adım 6.7 */
    fun bittiMi(simdiMs: Long = System.currentTimeMillis()): Boolean =
        (durum == MakineDurumu.DOLU || durum == MakineDurumu.SENIN) &&
            bitisMs != null && simdiMs >= bitisMs

    /**
     * Unutulan çamaşır kuralı (adım 6.7): bitişten [UNUTMA_SURESI_MS] (10 dk) sonra hâlâ boşaltılmamışsa
     * makine "unutulmuş" sayılır ve herhangi bir öğrenci boşaltabilir.
     */
    fun unutulduMu(simdiMs: Long = System.currentTimeMillis()): Boolean =
        bittiMi(simdiMs) && simdiMs >= bitisMs!! + UNUTMA_SURESI_MS

    /** Bitişten bu yana geçen dakika (bitmemişse 0). */
    fun bitistenBeriDakika(simdiMs: Long = System.currentTimeMillis()): Int =
        if (!bittiMi(simdiMs)) 0 else ((simdiMs - bitisMs!!) / 60_000L).toInt()

    companion object {
        /** Bitişten sonra sahibine tanınan süre; sonrasında başkası boşaltabilir (6.7). Kurallarla aynı: 10 dk. */
        const val UNUTMA_SURESI_MS: Long = 10 * 60_000L

        /** Firestore'daki "YIKAMA" / "KURUTMA" metnini enum'a çevirir. */
        fun turCozumle(deger: String?): MakineTuru =
            if (deger.equals("KURUTMA", ignoreCase = true)) MakineTuru.KURUTMA else MakineTuru.YIKAMA

        /**
         * Firestore'daki ham durum ("BOS" / "DOLU" / "ARIZALI") ile kullananId'ye bakarak
         * ekranda gösterilecek durumu hesaplar (karar 3.1.2).
         */
        fun durumHesapla(
            hamDurum: String?,
            kullananId: String?,
            aktifKullaniciId: String?,
        ): MakineDurumu = when (hamDurum?.uppercase()) {
            "ARIZALI" -> MakineDurumu.ARIZALI
            "DOLU" -> if (!aktifKullaniciId.isNullOrBlank() && kullananId == aktifKullaniciId) {
                MakineDurumu.SENIN
            } else {
                MakineDurumu.DOLU
            }
            else -> MakineDurumu.BOS
        }

        /** Bitiş zamanına göre kalan dakikayı yukarı yuvarlayarak hesaplar. */
        fun kalanDakikaHesapla(
            durum: MakineDurumu,
            bitisMs: Long?,
            simdiMs: Long = System.currentTimeMillis(),
        ): Int {
            if (durum != MakineDurumu.DOLU && durum != MakineDurumu.SENIN) return 0
            if (bitisMs == null) return 0
            val kalanMs = (bitisMs - simdiMs).coerceAtLeast(0L)
            if (kalanMs == 0L) return 0
            return ((kalanMs + 59_999L) / 60_000L).toInt()
        }

        /** Başlangıç ve bitiş zamanına göre 0–100 arası ilerleme yüzdesi hesaplar. */
        fun ilerlemeYuzdesiHesapla(
            baslangicMs: Long?,
            bitisMs: Long?,
            simdiMs: Long = System.currentTimeMillis(),
        ): Int {
            if (baslangicMs == null || bitisMs == null || bitisMs <= baslangicMs) return 0
            val toplam = bitisMs - baslangicMs
            val gecen = (simdiMs - baslangicMs).coerceIn(0L, toplam)
            return ((gecen * 100L) / toplam).toInt()
        }
    }
}
