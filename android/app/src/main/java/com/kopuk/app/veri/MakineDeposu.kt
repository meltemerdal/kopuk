package com.kopuk.app.veri

import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.QuerySnapshot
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

    /** Kullanıcının şu an çalışan tüm makineleri (mevcut çamaşırhane önbelleğinden). */
    fun benimMakinelerim(): List<Makine> = sonMakineler.filter { it.durum == MakineDurumu.SENIN }

    /** Kullanıcının şu an çalışan ilk makinesi (yoksa null). */
    fun benimMakinem(): Makine? = benimMakinelerim().firstOrNull()

    /**
     * Kullanıcının TÜM bloklardaki (A, B, C…) aktif makinelerini getirir.
     * Tek alanlı sorgu (`kullananId`) kullanır, bileşik dizin gerektirmez.
     * Dönen çift: (camasirhaneId, Makine).
     */
    fun kullanicininTumAktifMakineleri(aktifKullaniciId: String): Task<List<Pair<String, Makine>>> =
        camasirhaneleriGetir().continueWithTask { blokGorevi ->
            val bloklar = blokGorevi.result.orEmpty()
            if (bloklar.isEmpty()) return@continueWithTask Tasks.forResult(emptyList())

            val sorgular = bloklar.map { blok ->
                makinelerKoleksiyonu(blok.id)
                    .whereEqualTo("kullananId", aktifKullaniciId)
                    .get()
            }
            Tasks.whenAllSuccess<QuerySnapshot>(sorgular).continueWith { sonuclarGorevi ->
                val simdi = System.currentTimeMillis()
                val liste = mutableListOf<Pair<String, Makine>>()
                val sonuclar = sonuclarGorevi.result.orEmpty()
                bloklar.forEachIndexed { indeks, blok ->
                    sonuclar.getOrNull(indeks)?.documents.orEmpty().forEach { belge ->
                        val makine = belgeyiMakineyeCevir(belge, aktifKullaniciId, simdi)
                        if (makine.durum == MakineDurumu.SENIN) {
                            liste.add(blok.id to makine)
                        }
                    }
                }
                liste.sortedWith(compareBy({ it.first }, { it.second.sira }))
            }
        }

    /** Adım 6.3: Yıkama bitince önerilecek ilk boş kurutma makinesi (yoksa null). */
    fun ilkBosKurutma(): Makine? =
        sonMakineler.firstOrNull { it.tur == MakineTuru.KURUTMA && it.durum == MakineDurumu.BOS }

    fun bosSayisi(tur: MakineTuru): Int =
        sonMakineler.count { it.tur == tur && it.durum == MakineDurumu.BOS }

    // ------------------------------------------------------------------
    // Yönetici işlemleri (adım 6B.3). Güvenlik kuralları bunlara sadece
    // yoneticiler/{uid} belgesi olan kullanıcıların izin verir.
    // ------------------------------------------------------------------

    /** Tüm çamaşırhaneleri (blok sırasıyla) bir kez okur. Yöneticinin hangi bloğu yöneteceğini seçmesi için. */
    fun camasirhaneleriGetir(): Task<List<Camasirhane>> =
        db.collection(KOLEKSIYON_CAMASIRHANELER).get()
            .continueWith { gorev ->
                gorev.result?.documents.orEmpty()
                    .map {
                        Camasirhane(
                            id = it.id,
                            ad = it.getString("ad").orEmpty(),
                            blok = it.getString("blok").orEmpty(),
                            konum = it.getString("konum").orEmpty(),
                        )
                    }
                    .sortedBy { it.id }
            }

    /**
     * Yönetim ekranı için bir çamaşırhanenin makinelerini canlı dinler.
     * [makineleriDinle]'den farkı: ana sayfanın önbelleğine ([sonMakineler], [sonCamasirhaneId]) dokunmaz,
     * böylece yönetici başka bir bloğu yönetirken kendi ana sayfası karışmaz.
     */
    fun yonetimIcinDinle(
        camasirhaneId: String,
        guncellendi: (List<Makine>) -> Unit,
        hataOldu: (Exception) -> Unit,
    ): ListenerRegistration =
        makinelerKoleksiyonu(camasirhaneId)
            .orderBy("sira")
            .addSnapshotListener { anlik, hata ->
                if (hata != null) {
                    hataOldu(hata)
                    return@addSnapshotListener
                }
                val simdi = System.currentTimeMillis()
                guncellendi(anlik?.documents?.map { belgeyiMakineyeCevir(it, null, simdi) }.orEmpty())
            }

    /**
     * Yeni makine ekler. Belge kimliği ve sıra numarası mevcut makinelere bakılarak otomatik verilir:
     * yıkama → y01, y02…; kurutma → k01, k02…; sıra = en büyük sıra + 1.
     * Aynı kimlikte bir makine varsa (iki yönetici aynı anda eklerse) üzerine yazmaz, hata verir.
     */
    fun makineEkle(
        camasirhaneId: String,
        mevcutMakineler: List<Makine>,
        ad: String,
        tur: MakineTuru,
        kapasiteKg: Int,
    ): Task<String> {
        val yeniId = yeniMakineId(mevcutMakineler, tur)
        val yeniSira = (mevcutMakineler.maxOfOrNull { it.sira } ?: 0) + 1
        val ref = makinelerKoleksiyonu(camasirhaneId).document(yeniId)
        val veri = hashMapOf<String, Any>(
            "ad" to ad,
            "tur" to tur.name,
            "kapasiteKg" to kapasiteKg,
            "sira" to yeniSira,
            "durum" to MakineDurumu.BOS.name,
        )
        return db.runTransaction { islem ->
            if (islem.get(ref).exists()) {
                throw IllegalStateException("$yeniId kimlikli makine zaten var, tekrar dene.")
            }
            islem.set(ref, veri)
            yeniId // İşlem başarılı olunca eklenen makinenin kimliğini döndür.
        }
    }

    /** Makinenin adını ve kapasitesini günceller (tür değişmez, çünkü kimliğin harfi türe göre). */
    fun makineGuncelle(camasirhaneId: String, makineId: String, ad: String, kapasiteKg: Int): Task<Void> =
        makinelerKoleksiyonu(camasirhaneId).document(makineId)
            .update(mapOf("ad" to ad, "kapasiteKg" to kapasiteKg))

    fun makineSil(camasirhaneId: String, makineId: String): Task<Void> =
        makinelerKoleksiyonu(camasirhaneId).document(makineId).delete()

    /** Türün harfi + iki haneli sıradaki numara: mevcut y01, y02, y05 varsa yeni yıkama y06 olur. */
    fun yeniMakineId(mevcutMakineler: List<Makine>, tur: MakineTuru): String {
        val harf = if (tur == MakineTuru.KURUTMA) "k" else "y"
        val enBuyuk = mevcutMakineler
            .mapNotNull { m -> m.id.takeIf { it.startsWith(harf) }?.drop(1)?.toIntOrNull() }
            .maxOrNull() ?: 0
        return harf + (enBuyuk + 1).toString().padStart(2, '0')
    }

    // --- Çamaşırhane yönetimi (6B.5) ---

    /** Tüm çamaşırhaneleri canlı dinler (yönetici çamaşırhane ekranı). */
    fun camasirhaneleriDinle(
        guncellendi: (List<Camasirhane>) -> Unit,
        hataOldu: (Exception) -> Unit,
    ): ListenerRegistration =
        db.collection(KOLEKSIYON_CAMASIRHANELER)
            .addSnapshotListener { anlik, hata ->
                if (hata != null) {
                    hataOldu(hata)
                    return@addSnapshotListener
                }
                guncellendi(
                    anlik?.documents.orEmpty()
                        .map {
                            Camasirhane(
                                id = it.id,
                                ad = it.getString("ad").orEmpty(),
                                blok = it.getString("blok").orEmpty(),
                                konum = it.getString("konum").orEmpty(),
                            )
                        }
                        .sortedBy { it.id },
                )
            }

    /**
     * Yeni çamaşırhane ekler. Belge kimliği bloktan üretilir ("B Blok" → "b-blok"),
     * çünkü öğrencinin çamaşırhanesi de profilindeki bloktan aynı şekilde bulunuyor.
     * Aynı blokta zaten çamaşırhane varsa üzerine yazmaz, hata verir.
     */
    fun camasirhaneEkle(blok: String, ad: String, konum: String): Task<String> {
        val id = camasirhaneId(blok)
        val ref = db.collection(KOLEKSIYON_CAMASIRHANELER).document(id)
        val veri = hashMapOf("ad" to ad, "blok" to blok, "konum" to konum)
        return db.runTransaction { islem ->
            if (islem.get(ref).exists()) {
                throw IllegalStateException("$blok için zaten bir çamaşırhane var.")
            }
            islem.set(ref, veri)
            id
        }
    }

    /** Çamaşırhanenin adını ve konumunu günceller (blok değişmez, çünkü kimlik bloktan üretildi). */
    fun camasirhaneGuncelle(camasirhaneId: String, ad: String, konum: String): Task<Void> =
        db.collection(KOLEKSIYON_CAMASIRHANELER).document(camasirhaneId)
            .update(mapOf("ad" to ad, "konum" to konum))

    /** Çamaşırhanede kaç makine var? (Makinesi olan çamaşırhane silinmesin diye.) */
    fun makineSayisi(camasirhaneId: String): Task<Int> =
        makinelerKoleksiyonu(camasirhaneId).get().continueWith { it.result?.size() ?: 0 }

    /**
     * Çamaşırhaneyi siler. Firestore'da bir belge silinince alt koleksiyonları (makineler) silinmez,
     * sahipsiz kalır. Bu yüzden ekran önce [makineSayisi] ile boş olduğunu kontrol eder.
     */
    fun camasirhaneSil(camasirhaneId: String): Task<Void> =
        db.collection(KOLEKSIYON_CAMASIRHANELER).document(camasirhaneId).delete()

    /**
     * Yönetici tek tıkla A, B ve C Blok çamaşırhanelerini ve her bloğa 7–8 örnek makineyi ekler (7.3).
     * Mevcut çamaşırhanelerin ve makinelerin üzerine ASLA yazmaz (sadece eksikleri ekler).
     * Dönen çift: (eklenenBlokSayisi, eklenenMakineSayisi).
     */
    fun ornekBlokVeMakineleriYukle(): Task<Pair<Int, Int>> {
        data class OrnekMakine(val id: String, val ad: String, val tur: MakineTuru, val kapasiteKg: Int, val sira: Int)
        data class OrnekBlok(val id: String, val blok: String, val ad: String, val konum: String, val makineler: List<OrnekMakine>)

        val varsayilanYedi = listOf(
            OrnekMakine("y01", "Yıkama 01", MakineTuru.YIKAMA, 8, 1),
            OrnekMakine("y02", "Yıkama 02", MakineTuru.YIKAMA, 8, 2),
            OrnekMakine("y03", "Yıkama 03", MakineTuru.YIKAMA, 8, 3),
            OrnekMakine("y04", "Yıkama 04", MakineTuru.YIKAMA, 9, 4),
            OrnekMakine("k01", "Kurutma 01", MakineTuru.KURUTMA, 8, 5),
            OrnekMakine("k02", "Kurutma 02", MakineTuru.KURUTMA, 8, 6),
            OrnekMakine("k03", "Kurutma 03", MakineTuru.KURUTMA, 8, 7),
        )
        val aBlokSekiz = listOf(
            OrnekMakine("y01", "Yıkama 01", MakineTuru.YIKAMA, 8, 1),
            OrnekMakine("y02", "Yıkama 02", MakineTuru.YIKAMA, 8, 2),
            OrnekMakine("y03", "Yıkama 03", MakineTuru.YIKAMA, 8, 3),
            OrnekMakine("y04", "Yıkama 04", MakineTuru.YIKAMA, 9, 4),
            OrnekMakine("y05", "Yıkama 05", MakineTuru.YIKAMA, 8, 5),
            OrnekMakine("k01", "Kurutma 01", MakineTuru.KURUTMA, 8, 6),
            OrnekMakine("k02", "Kurutma 02", MakineTuru.KURUTMA, 8, 7),
            OrnekMakine("k03", "Kurutma 03", MakineTuru.KURUTMA, 8, 8),
        )
        val hedefBloklar = listOf(
            OrnekBlok("a-blok", "A Blok", "A Blok Çamaşırhanesi", "Zemin kat", aBlokSekiz),
            OrnekBlok("b-blok", "B Blok", "B Blok Çamaşırhanesi", "Zemin kat", varsayilanYedi),
            OrnekBlok("c-blok", "C Blok", "C Blok Çamaşırhanesi", "Zemin kat", varsayilanYedi),
        )

        val blokSorgusu = db.collection(KOLEKSIYON_CAMASIRHANELER).get()
        val makineSorgulari = hedefBloklar.map { makinelerKoleksiyonu(it.id).get() }

        return Tasks.whenAllSuccess<QuerySnapshot>(listOf(blokSorgusu) + makineSorgulari)
            .continueWithTask { gorev ->
                val sonuclar = gorev.result ?: emptyList()
                val varOlanBloklar = sonuclar.firstOrNull()?.documents?.map { it.id }?.toSet().orEmpty()

                var eklenenBlok = 0
                var eklenenMakine = 0
                val batch = db.batch()

                hedefBloklar.forEachIndexed { indeks, blok ->
                    if (blok.id !in varOlanBloklar) {
                        val blokRef = db.collection(KOLEKSIYON_CAMASIRHANELER).document(blok.id)
                        batch.set(
                            blokRef,
                            mapOf("ad" to blok.ad, "blok" to blok.blok, "konum" to blok.konum),
                        )
                        eklenenBlok++
                    }

                    val varOlanMakineler = sonuclar.getOrNull(indeks + 1)
                        ?.documents?.map { it.id }?.toSet().orEmpty()

                    for (m in blok.makineler) {
                        if (m.id !in varOlanMakineler) {
                            val makineRef = makinelerKoleksiyonu(blok.id).document(m.id)
                            batch.set(
                                makineRef,
                                mapOf(
                                    "ad" to m.ad,
                                    "tur" to m.tur.name,
                                    "kapasiteKg" to m.kapasiteKg,
                                    "sira" to m.sira,
                                    "durum" to MakineDurumu.BOS.name,
                                ),
                            )
                            eklenenMakine++
                        }
                    }
                }

                if (eklenenBlok == 0 && eklenenMakine == 0) {
                    Tasks.forResult(0 to 0)
                } else {
                    batch.commit().continueWith { commitSonucu ->
                        if (!commitSonucu.isSuccessful) {
                            throw commitSonucu.exception ?: IllegalStateException("Örnek veriler eklenemedi")
                        }
                        eklenenBlok to eklenenMakine
                    }
                }
            }
    }

    /** Bir çamaşırhanedeki sadece ARIZALI makineleri canlı dinler (yönetici arıza ekranı, 6B.4). */
    fun arizaliMakineleriDinle(
        camasirhaneId: String,
        guncellendi: (List<Makine>) -> Unit,
        hataOldu: (Exception) -> Unit,
    ): ListenerRegistration = durumaGoreDinle(camasirhaneId, MakineDurumu.ARIZALI, guncellendi, hataOldu)

    /** Bir çamaşırhanedeki şu an çalışan (DOLU) makineleri canlı dinler (yönetici Aktif sekmesi, 6B.8). */
    fun doluMakineleriDinle(
        camasirhaneId: String,
        guncellendi: (List<Makine>) -> Unit,
        hataOldu: (Exception) -> Unit,
    ): ListenerRegistration = durumaGoreDinle(camasirhaneId, MakineDurumu.DOLU, guncellendi, hataOldu)

    /**
     * Makineyi tekrar BOS yapar. İki yerden çağrılır:
     * - Yönetici, süresi bittiği halde DOLU kalan makineyi elle boşaltır (6B.8).
     * - Öğrenci, sahibinin 10 dk içinde almadığı çamaşırları çıkarıp makineyi boşaltır (6.7);
     *   güvenlik kuralı 10 dk dolmadan buna izin vermez.
     * (Sahibinin kendisi boşaltırken RezervasyonDeposu.yikamayiTamamla kullanılır, 6.6.)
     */
    fun makineyiBosalt(camasirhaneId: String, makineId: String): Task<Void> =
        makinelerKoleksiyonu(camasirhaneId).document(makineId).update(
            mapOf(
                "durum" to MakineDurumu.BOS.name,
                "kullananId" to null,
                "program" to null,
                "baslangic" to null,
                "bitis" to null,
            ),
        )

    private fun durumaGoreDinle(
        camasirhaneId: String,
        durum: MakineDurumu,
        guncellendi: (List<Makine>) -> Unit,
        hataOldu: (Exception) -> Unit,
    ): ListenerRegistration =
        makinelerKoleksiyonu(camasirhaneId)
            .whereEqualTo("durum", durum.name)
            .addSnapshotListener { anlik, hata ->
                if (hata != null) {
                    hataOldu(hata)
                    return@addSnapshotListener
                }
                val simdi = System.currentTimeMillis()
                guncellendi(
                    anlik?.documents.orEmpty()
                        .map { belgeyiMakineyeCevir(it, null, simdi) }
                        .sortedBy { it.sira },
                )
            }

    private fun makinelerKoleksiyonu(camasirhaneId: String) =
        db.collection(KOLEKSIYON_CAMASIRHANELER).document(camasirhaneId).collection(ALT_KOLEKSIYON_MAKINELER)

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
