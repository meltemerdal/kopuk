package com.kopuk.app

import com.kopuk.app.model.Makine
import com.kopuk.app.model.MakineDurumu
import com.kopuk.app.model.MakineTuru
import com.kopuk.app.veri.MakineDeposu
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Aşama 3 saf Kotlin hesaplama mantığı için birim testler:
 * - Blok → çamaşırhane ID dönüşümü
 * - SENIN / DOLU / BOS / ARIZALI durum hesabı
 * - Kalan dakika ve ilerleme yüzdesi hesabı
 */
class MakineMantigiTest {

    @Test
    fun camasirhaneId_blokAdiniDogruDonusturur() {
        assertEquals("a-blok", MakineDeposu.camasirhaneId("A Blok"))
        assertEquals("b-blok", MakineDeposu.camasirhaneId("B Blok"))
        assertEquals("c-blok", MakineDeposu.camasirhaneId("  C   Blok  "))
        assertEquals("a-blok", MakineDeposu.camasirhaneId(""))
        assertEquals("a-blok", MakineDeposu.camasirhaneId(null))
    }

    @Test
    fun durumHesapla_aktifKullaniciIseSeninDoner() {
        assertEquals(
            MakineDurumu.SENIN,
            Makine.durumHesapla("DOLU", kullananId = "uid-1", aktifKullaniciId = "uid-1"),
        )
        assertEquals(
            MakineDurumu.DOLU,
            Makine.durumHesapla("DOLU", kullananId = "uid-2", aktifKullaniciId = "uid-1"),
        )
        assertEquals(
            MakineDurumu.BOS,
            Makine.durumHesapla("BOS", kullananId = null, aktifKullaniciId = "uid-1"),
        )
        assertEquals(
            MakineDurumu.ARIZALI,
            Makine.durumHesapla("ARIZALI", kullananId = "uid-1", aktifKullaniciId = "uid-1"),
        )
    }

    @Test
    fun turCozumle_yikamaVeKurutmaAyirir() {
        assertEquals(MakineTuru.KURUTMA, Makine.turCozumle("KURUTMA"))
        assertEquals(MakineTuru.YIKAMA, Makine.turCozumle("YIKAMA"))
        assertEquals(MakineTuru.YIKAMA, Makine.turCozumle(null))
    }

    @Test
    fun kalanDakikaHesapla_dogruYuvarlarVeSifirlar() {
        val simdi = 1_000_000L
        // 18 dk 1 sn kaldıysa 19 dk göster
        val bitis = simdi + (18 * 60 + 1) * 1000L
        assertEquals(19, Makine.kalanDakikaHesapla(MakineDurumu.DOLU, bitis, simdi))
        assertEquals(19, Makine.kalanDakikaHesapla(MakineDurumu.SENIN, bitis, simdi))
        // Süresi geçmişse 0
        assertEquals(0, Makine.kalanDakikaHesapla(MakineDurumu.DOLU, simdi - 5_000L, simdi))
        // Boş makinede 0
        assertEquals(0, Makine.kalanDakikaHesapla(MakineDurumu.BOS, bitis, simdi))
    }

    @Test
    fun ilerlemeYuzdesiHesapla_araligiKorur() {
        val baslangic = 0L
        val bitis = 100_000L
        assertEquals(50, Makine.ilerlemeYuzdesiHesapla(baslangic, bitis, simdiMs = 50_000L))
        assertEquals(0, Makine.ilerlemeYuzdesiHesapla(baslangic, bitis, simdiMs = -10_000L))
        assertEquals(100, Makine.ilerlemeYuzdesiHesapla(baslangic, bitis, simdiMs = 200_000L))
        assertEquals(0, Makine.ilerlemeYuzdesiHesapla(null, bitis, simdiMs = 50_000L))
    }
}
