package com.kopuk.app

import com.kopuk.app.bildirim.BildirimPlanlayici
import com.kopuk.app.model.Rezervasyon
import com.kopuk.app.model.RezervasyonDurumu
import com.kopuk.app.qr.QrKodYardimcisi
import com.kopuk.app.qr.QrMakineBilgisi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Aşama 5 ve 6 saf Kotlin iş mantığı birim testleri:
 * - QR kod üretimi ve doğrulaması (5.3, 5.4, 6.1)
 * - Bildirim gecikme hesabı: 5 dk kala, bitti, 10 dk sonra unutulan çamaşır (5.2, 6.4)
 * - 15 dakika kuralı ve slotun boşa çıkması (6.2)
 */
class Asama5Ve6MantigiTest {

    @Test
    fun qrKod_gecerliIcerigiUretirVeCozumler() {
        val uri = QrKodYardimcisi.qrIcerigiOlustur("a-blok", "y02")
        assertEquals("kopuk://makine/a-blok/y02", uri)
        assertEquals(QrMakineBilgisi("a-blok", "y02"), QrKodYardimcisi.qrCozumle(uri))
        assertEquals(QrMakineBilgisi("b-blok", "k01"), QrKodYardimcisi.qrCozumle("  KOPUK://MAKINE/b-blok/k01  "))
    }

    @Test
    fun qrKod_gecersizIcerikleriReddeder() {
        assertNull(QrKodYardimcisi.qrCozumle(null))
        assertNull(QrKodYardimcisi.qrCozumle(""))
        assertNull(QrKodYardimcisi.qrCozumle("https://example.com/makine/a-blok/y01"))
        assertNull(QrKodYardimcisi.qrCozumle("kopuk://makine/a-blok"))
        assertNull(QrKodYardimcisi.qrCozumle("kopuk://makine/a-blok/y01/fazla"))
    }

    @Test
    fun bildirimPlanlayici_ucHatirlatmaGecikmesiniDogruHesaplar() {
        val simdi = 1_000_000L
        val bitis = simdi + 30 * 60_000L // 30 dk kaldı

        val gecikmeler = BildirimPlanlayici.gecikmeleriHesapla(bitis, simdi)
        assertEquals(25 * 60_000L, gecikmeler.besDkKalaMs)
        assertEquals(30 * 60_000L, gecikmeler.bitisMs)
        assertEquals(40 * 60_000L, gecikmeler.unutulanMs)
    }

    @Test
    fun bildirimPlanlayici_sonBesDakikadaVeSonrasindaGecmisleriAtlar() {
        val simdi = 1_000_000L

        // 3 dk kaldıysa 5 dk kala bildirimi planlanmaz
        val sonUcDk = BildirimPlanlayici.gecikmeleriHesapla(simdi + 3 * 60_000L, simdi)
        assertNull(sonUcDk.besDkKalaMs)
        assertEquals(3 * 60_000L, sonUcDk.bitisMs)
        assertEquals(13 * 60_000L, sonUcDk.unutulanMs)

        // 15 dk önce bittiyse hiçbiri planlanmaz
        val coktanBitti = BildirimPlanlayici.gecikmeleriHesapla(simdi - 15 * 60_000L, simdi)
        assertNull(coktanBitti.besDkKalaMs)
        assertNull(coktanBitti.bitisMs)
        assertNull(coktanBitti.unutulanMs)
    }

    @Test
    fun onBesDakikaKurali_suresiGecinceSlotuBosaCikarir() {
        val baslangic = 1_000_000L
        val onDortDkSonra = baslangic + 14 * 60_000L
        val onAltiDkSonra = baslangic + 16 * 60_000L

        assertFalse(Rezervasyon.suresiDolduMu(RezervasyonDurumu.BEKLIYOR, baslangic, onDortDkSonra))
        assertTrue(Rezervasyon.slotuDoluTutarMi(RezervasyonDurumu.BEKLIYOR, baslangic, onDortDkSonra))

        assertTrue(Rezervasyon.suresiDolduMu(RezervasyonDurumu.BEKLIYOR, baslangic, onAltiDkSonra))
        assertFalse(Rezervasyon.slotuDoluTutarMi(RezervasyonDurumu.BEKLIYOR, baslangic, onAltiDkSonra))

        // Başlamış yıkama 15 dk kuralından etkilenmez
        assertFalse(Rezervasyon.suresiDolduMu(RezervasyonDurumu.BASLADI, baslangic, onAltiDkSonra))
        assertTrue(Rezervasyon.slotuDoluTutarMi(RezervasyonDurumu.BASLADI, baslangic, onAltiDkSonra))
    }
}
