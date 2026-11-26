package com.kopuk.app.veri

import com.kopuk.app.model.Makine
import com.kopuk.app.model.MakineDurumu
import com.kopuk.app.model.MakineTuru

/**
 * Makine verilerinin tek kaynağı.
 *
 * ŞİMDİLİK: Sabit örnek veri döndürüyor, böylece ekranlar internetsiz çalışıyor.
 * SONRA: Bu fonksiyonların içi Firebase Firestore okumalarıyla değiştirilecek.
 * Ekranlar sadece bu nesneyi çağırdığı için onlarda değişiklik gerekmeyecek.
 */
object MakineDeposu {

    private val makineler = listOf(
        Makine("y01", "Yıkama 01", MakineTuru.YIKAMA, MakineDurumu.BOS),
        Makine("y02", "Yıkama 02", MakineTuru.YIKAMA, MakineDurumu.BOS),
        Makine("y03", "Yıkama 03", MakineTuru.YIKAMA, MakineDurumu.SENIN, kalanDakika = 18),
        Makine("y04", "Yıkama 04", MakineTuru.YIKAMA, MakineDurumu.DOLU, kalanDakika = 32),
        Makine("k01", "Kurutma 01", MakineTuru.KURUTMA, MakineDurumu.BOS),
        Makine("k02", "Kurutma 02", MakineTuru.KURUTMA, MakineDurumu.DOLU, kalanDakika = 7),
        Makine("y05", "Yıkama 05", MakineTuru.YIKAMA, MakineDurumu.ARIZALI),
        Makine("k03", "Kurutma 03", MakineTuru.KURUTMA, MakineDurumu.BOS),
    )

    /** Tüm makineler. [tur] verilirse sadece o türdekiler. */
    fun makineleriGetir(tur: MakineTuru? = null): List<Makine> =
        if (tur == null) makineler else makineler.filter { it.tur == tur }

    fun makineBul(id: String): Makine? = makineler.find { it.id == id }

    /** Kullanıcının şu an çalışan makinesi (yoksa null). */
    fun benimMakinem(): Makine? = makineler.find { it.durum == MakineDurumu.SENIN }

    fun bosSayisi(tur: MakineTuru): Int =
        makineler.count { it.tur == tur && it.durum == MakineDurumu.BOS }

    /** Seçilen güne göre dolu olan rezervasyon saatleri. */
    fun doluSaatler(gunIndeksi: Int): List<String> = when (gunIndeksi) {
        0 -> listOf("17:00", "18:00", "20:00", "21:00") // bugün
        1 -> listOf("08:00", "19:00", "20:00")          // yarın
        else -> listOf("17:00", "22:00")
    }

    val rezervasyonSaatleri = listOf(
        "08:00", "09:00", "10:00", "12:00", "14:00", "16:00",
        "17:00", "18:00", "19:00", "20:00", "21:00", "22:00",
    )
}
