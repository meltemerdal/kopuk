package com.kopuk.app

import com.kopuk.app.bildirim.ArizaIptalBildirici
import com.kopuk.app.model.Rezervasyon
import com.kopuk.app.model.RezervasyonDurumu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 7.3 — Arıza yüzünden iptal edilen rezervasyonlar ve hangilerine bildirim gideceği. */
class ArizaIptalMantigiTest {

    private val simdi = 1_800_000_000_000L

    private fun rez(
        id: String,
        durum: RezervasyonDurumu = RezervasyonDurumu.IPTAL,
        neden: String? = Rezervasyon.IPTAL_NEDENI_ARIZA,
        baslangic: Long = simdi + 3_600_000L,
    ) = Rezervasyon(
        id = id,
        kullaniciId = "u1",
        camasirhaneId = "a-blok",
        makineId = "y02",
        makineAdi = "Yıkama 02",
        program = "Normal",
        sureDakika = 45,
        baslangicMs = baslangic,
        durum = durum,
        iptalNedeni = neden,
    )

    @Test
    fun arizaIleIptal_sadeceIptalVeArizaNedeniyle() {
        assertTrue(rez("a").arizaIleIptalMi)
        assertFalse(rez("b", neden = null).arizaIleIptalMi) // kullanıcı kendisi iptal etti
        assertFalse(rez("c", durum = RezervasyonDurumu.BEKLIYOR).arizaIleIptalMi)
    }

    @Test
    fun bildirilecekler_dahaOnceGosterilenVeEskiOlanlarAtlanir() {
        val liste = listOf(
            rez("yeni"),
            rez("gosterildi"),
            rez("eski", baslangic = simdi - 2 * 3_600_000L),
            rez("kendisi-iptal", neden = null),
        )
        val sonuc = ArizaIptalBildirici.bildirilecekler(liste, setOf("gosterildi"), simdi)
        assertEquals(listOf("yeni"), sonuc.map { it.id })
    }
}
