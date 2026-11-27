package com.kopuk.app.veri

import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.kopuk.app.model.Camasirhane
import com.kopuk.app.model.Makine
import com.kopuk.app.model.MakineDurumu
import com.kopuk.app.model.MakineTuru
import java.util.Locale

/**
 * Makine ve çamaşırhane verilerinin Firestore'daki tek giriş noktası (adım 3.3 + 3.4).
 *
 * Ana sayfa [makineleriDinle] ile Firestore'a canlı bağlanır; her değişiklikte önbellek
 * güncellenir ve diğer ekranlar ([makineBul], [benimMakinem] vb.) güncel listeyi okur.
 */
object MakineDeposu {

    private const val KOLEKSIYON_CAMASIRHANELER = "camasirhaneler"
    private const val ALT_KOLEKSIYON_MAKINELER = "makineler"

    // Lazy başlatma: birim testlerde Firebase başlatılmadan saf yardımcı fonksiyonlar çağrılabilsin.
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    /** Firestore'dan gelen en son makine listesi (canlı dinleme günceller). */
    private var sonMakineler: List<Makine> = emptyList()

    /** Son dinlenen çamaşırhane kimliği (rezervasyon ekranında kullanılır). */
    var sonCamasirhaneId: String = "a-blok"
        private set

    /**
     * Kullanıcı profilindeki blok adını Firestore belge kimliğine çevirir (karar 3.1.1).
     * Örnek: "A Blok" → "a-blok", "C Blok" → "c-blok". Boşsa varsayılan "a-blok".
     */
    fun camasirhaneId(blok: String?): String {
        val temiz = blok?.trim().orEmpty()
        if (temiz.isEmpty()) return "a-blok"
        return temiz
            .lowercase(Locale.ROOT)
            .replace('ç', 'c')
            .replace('ğ', 'g')
            .replace('ı', 'i')
            .replace('ö', 'o')
            .replace('ş', 's')
            .replace('ü', 'u')
            .replace(Regex("\\s+"), "-")
    }

    /** Çamaşırhane üst bilgisini (ad, blok, konum) Firestore'dan bir kez okur. */
    fun camasirhaneGetir(camasirhaneId: String): Task<Camasirhane?> =
        db.collection(KOLEKSIYON_CAMASIRHANELER)
            .document(camasirhaneId)
            .get()
            .continueWith { gorev ->
                val belge = gorev.result
                if (belge == null || !belge.exists()) null
                else Camasirhane(
                    id = belge.id,
                    ad = belge.getString("ad").orEmpty(),
                    blok = belge.getString("blok").orEmpty(),
                    konum = belge.getString("konum").orEmpty(),
                )
            }

    /**
     * Seçili çamaşırhanenin makinelerini Firestore'dan canlı olarak dinler (adım 3.4).
     * Herhangi bir makinenin durumu değiştiğinde [guncellendi] kendiliğinden çağrılır.
     * Ekran kapanırken (onStop) dönen [ListenerRegistration.remove] çağrılmalıdır.
     */
    fun makineleriDinle(
        camasirhaneId: String,
        aktifKullaniciId: String?,
        guncellendi: (List<Makine>) -> Unit,
        hataOldu: (Exception) -> Unit,
    ): ListenerRegistration {
        sonCamasirhaneId = camasirhaneId
        return db.collection(KOLEKSIYON_CAMASIRHANELER)
            .document(camasirhaneId)
            .collection(ALT_KOLEKSIYON_MAKINELER)
            .orderBy("sira")
            .addSnapshotListener { anlik, hata ->
                if (hata != null) {
                    hataOldu(hata)
                    return@addSnapshotListener
                }
                val simdi = System.currentTimeMillis()
                val liste = anlik?.documents
                    ?.map { belgeyiMakineyeCevir(it, aktifKullaniciId, simdi) }
                    .orEmpty()
                sonMakineler = liste
                guncellendi(liste)
            }
    }

    private fun belgeyiMakineyeCevir(
        belge: DocumentSnapshot,
        aktifKullaniciId: String?,
        simdiMs: Long,
    ): Makine {
        val kullananId = belge.getString("kullananId")
        val durum = Makine.durumHesapla(belge.getString("durum"), kullananId, aktifKullaniciId)
        val baslangicMs = belge.getTimestamp("baslangic")?.toDate()?.time
        val bitisMs = belge.getTimestamp("bitis")?.toDate()?.time
        return Makine(
            id = belge.id,
            ad = belge.getString("ad") ?: belge.id,
            tur = Makine.turCozumle(belge.getString("tur")),
            durum = durum,
            kalanDakika = Makine.kalanDakikaHesapla(durum, bitisMs, simdiMs),
            kapasiteKg = belge.getLong("kapasiteKg")?.toInt() ?: 8,
            sira = belge.getLong("sira")?.toInt() ?: 0,
            kullananId = kullananId,
            program = belge.getString("program"),
            baslangicMs = baslangicMs,
            bitisMs = bitisMs,
        )
    }

    /** Tüm makineler (önbellekten). [tur] verilirse sadece o türdekiler. */
    fun makineleriGetir(tur: MakineTuru? = null): List<Makine> =
        if (tur == null) sonMakineler else sonMakineler.filter { it.tur == tur }

    fun makineBul(id: String): Makine? = sonMakineler.find { it.id == id }

    /** Kullanıcının şu an çalışan makinesi (yoksa null). */
    fun benimMakinem(): Makine? = sonMakineler.find { it.durum == MakineDurumu.SENIN }

    /** Adım 6.3: Yıkama bitince önerilecek ilk boş kurutma makinesi (yoksa null). */
    fun ilkBosKurutma(): Makine? =
        sonMakineler.firstOrNull { it.tur == MakineTuru.KURUTMA && it.durum == MakineDurumu.BOS }

    fun bosSayisi(tur: MakineTuru): Int =
        sonMakineler.count { it.tur == tur && it.durum == MakineDurumu.BOS }

    /** Seçilen güne göre dolu olan rezervasyon saatleri (adım 4.2'de Firestore'a bağlanacak). */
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
