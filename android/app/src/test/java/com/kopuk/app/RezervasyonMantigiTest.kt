package com.kopuk.app

import com.kopuk.app.model.Rezervasyon
import com.kopuk.app.model.RezervasyonDurumu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * Aşama 4 rezervasyon hesaplama mantığı için birim testler:
 * - Çakışma önleyici belge kimliği üretimi
 * - Slot doluluk ve değiştirilebilirlik kuralları
 * - Başlangıç zamanı dönüşümü
 */
class RezervasyonMantigiTest {

    @Test
    fun belgeKimligi_beklenenBicimdeUretilir() {
        val id = Rezervasyon.belgeKimligi(
            camasirhaneId = "a-blok",
            makineId = "y02",
            tarih = LocalDate.of(2026, 11, 27),
            saat = "19:00",
        )
        assertEquals("a-blok_y02_20261127-1900", id)
    }

    @Test
    fun slotuDoluTutarMi_sadeceAktifDurumlardaTrueDoner() {
        assertTrue(Rezervasyon.slotuDoluTutarMi(RezervasyonDurumu.BEKLIYOR))
        assertTrue(Rezervasyon.slotuDoluTutarMi(RezervasyonDurumu.BASLADI))
        assertFalse(Rezervasyon.slotuDoluTutarMi(RezervasyonDurumu.TAMAMLANDI))
        assertFalse(Rezervasyon.slotuDoluTutarMi(RezervasyonDurumu.IPTAL))
        assertFalse(Rezervasyon.slotuDoluTutarMi(RezervasyonDurumu.SURESI_DOLDU))
    }

    @Test
    fun durumCozumle_bilinmeyenDegerdeBekliyorDoner() {
        assertEquals(RezervasyonDurumu.BASLADI, Rezervasyon.durumCozumle("BASLADI"))
        assertEquals(RezervasyonDurumu.SURESI_DOLDU, Rezervasyon.durumCozumle("suresi_doldu"))
        assertEquals(RezervasyonDurumu.BEKLIYOR, Rezervasyon.durumCozumle(null))
    }

    @Test
    fun degistirilebilirMi_sadeceBekliyorIcinTrue() {
        val baz = Rezervasyon(
            id = "a-blok_y02_20261127-1900",
            kullaniciId = "u1",
            camasirhaneId = "a-blok",
            makineId = "y02",
            makineAdi = "Yıkama 02",
            program = "Normal",
            sureDakika = 45,
            baslangicMs = 1_000_000L,
            durum = RezervasyonDurumu.BEKLIYOR,
        )
        assertTrue(baz.degistirilebilirMi)
        assertFalse(baz.copy(durum = RezervasyonDurumu.BASLADI).degistirilebilirMi)
        assertFalse(baz.copy(durum = RezervasyonDurumu.TAMAMLANDI).degistirilebilirMi)

        assertFalse(baz.solaKaydirilipSilinebilirMi)
        assertTrue(baz.copy(durum = RezervasyonDurumu.SURESI_DOLDU).solaKaydirilipSilinebilirMi)
        assertFalse(baz.copy(durum = RezervasyonDurumu.BASLADI).solaKaydirilipSilinebilirMi)
    }

    @Test
    fun baslangicMilisaniyesi_tarihSaatGeriDonusumuTutarli() {
        val bolge = ZoneId.of("Europe/Istanbul")
        val tarih = LocalDate.of(2026, 11, 28)
        val ms = Rezervasyon.baslangicMilisaniyesi(tarih, "14:00", bolge)
        val rezervasyon = Rezervasyon(
            id = "test",
            kullaniciId = "u1",
            camasirhaneId = "a-blok",
            makineId = "y01",
            makineAdi = "Yıkama 01",
            program = "Hızlı",
            sureDakika = 30,
            baslangicMs = ms,
        )
        val sonuc = rezervasyon.baslangicTarihSaati(bolge)
        assertEquals(tarih, sonuc.toLocalDate())
        assertEquals(14, sonuc.hour)
        assertEquals(0, sonuc.minute)
    }
}
