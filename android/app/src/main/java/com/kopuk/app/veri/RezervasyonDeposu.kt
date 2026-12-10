package com.kopuk.app.veri

import com.google.android.gms.tasks.Task
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.kopuk.app.model.Rezervasyon
import com.kopuk.app.model.RezervasyonDurumu
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date

/** Seçilen makine ve saat başka bir öğrenci tarafından zaten alınmışsa fırlatılır (adım 4.3). */
class SlotDoluException : Exception("Seçilen saat zaten dolu.")

/** Okutulan QR kod, başlatılmak istenen rezervasyonun makinesiyle eşleşmiyorsa fırlatılır (adım 6.1). */
class QrEslesmiyorException : Exception("Okutulan QR kod bu makineye ait değil.")

/** 15 dakika kuralı nedeniyle rezervasyon süresi dolmuşsa fırlatılır (adım 6.2). */
class RezervasyonSuresiDolduException : Exception("Rezervasyon süresi (15 dk) dolduğu için başlatılamaz.")

/** Makine şu an BOS değilse (DOLU veya ARIZALI) QR ile başlatma reddedilir. */
class MakineMusaitDegilException : Exception("Bu makine şu an boş değil, başlatılamaz.")

/**
 * Rezervasyonların Firestore'daki tek giriş noktası (adım 4.1 – 4.6).
 *
 * - Ekleme (4.1) ve saat güncelleme (4.6) işlemleri çakışmayı önlemek için Firestore
 *   **transaction** içinde çalışır (4.3).
 * - Dolu saatler (4.2) ve "Rezervasyonlarım" listesi (4.4) `addSnapshotListener` ile
 *   canlı güncellenir ve ek bileşik dizin (composite index) gerektirmez.
 */
object RezervasyonDeposu {

    private const val KOLEKSIYON = "rezervasyonlar"
    private val SAAT_BICIMI: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    /**
     * Yeni rezervasyon oluşturur (adım 4.1 + 4.3).
     * Aynı makine + gün + saat için aktif bir belge zaten varsa transaction [SlotDoluException] fırlatır.
     */
    fun rezervasyonOlustur(
        kullaniciId: String,
        camasirhaneId: String,
        makineId: String,
        makineAdi: String,
        program: String,
        sureDakika: Int,
        tarih: LocalDate,
        saat: String,
    ): Task<String> {
        val belgeId = Rezervasyon.belgeKimligi(camasirhaneId, makineId, tarih, saat)
        val baslangicMs = Rezervasyon.baslangicMilisaniyesi(tarih, saat)
        val ref = db.collection(KOLEKSIYON).document(belgeId)

        return db.runTransaction { transaction ->
            val mevcut = transaction.get(ref)
            if (mevcut.exists()) {
                val mevcutDurum = Rezervasyon.durumCozumle(mevcut.getString("durum"))
                val mevcutBaslangic = mevcut.getTimestamp("baslangic")?.toDate()?.time ?: 0L
                if (Rezervasyon.slotuDoluTutarMi(mevcutDurum, mevcutBaslangic)) {
                    throw SlotDoluException()
                }
            }
            transaction.set(
                ref,
                belgeVerisi(
                    kullaniciId = kullaniciId,
                    camasirhaneId = camasirhaneId,
                    makineId = makineId,
                    makineAdi = makineAdi,
                    program = program,
                    sureDakika = sureDakika,
                    baslangicMs = baslangicMs,
                ),
            )
            belgeId
        }
    }

    /**
     * Mevcut bir rezervasyonun saatini/programını atomik transaction ile günceller (adım 4.6).
     * - Aynı saat seçildiyse yalnızca program ve süre güncellenir.
     * - Farklı saat seçildiyse yeni slotun boş olduğu kontrol edilir, yeni belge yazılıp eskisi silinir.
     */
    fun rezervasyonSaatiDegistir(
        eskiRezervasyonId: String,
        kullaniciId: String,
        camasirhaneId: String,
        makineId: String,
        makineAdi: String,
        yeniProgram: String,
        yeniSureDakika: Int,
        yeniTarih: LocalDate,
        yeniSaat: String,
    ): Task<String> {
        val yeniBelgeId = Rezervasyon.belgeKimligi(camasirhaneId, makineId, yeniTarih, yeniSaat)
        val yeniBaslangicMs = Rezervasyon.baslangicMilisaniyesi(yeniTarih, yeniSaat)
        val eskiRef = db.collection(KOLEKSIYON).document(eskiRezervasyonId)
        val yeniRef = db.collection(KOLEKSIYON).document(yeniBelgeId)

        return db.runTransaction { transaction ->
            val eskiBelge = transaction.get(eskiRef)
            if (!eskiBelge.exists()) {
                throw IllegalStateException("Güncellenecek rezervasyon bulunamadı.")
            }

            if (yeniBelgeId == eskiRezervasyonId) {
                transaction.update(
                    eskiRef,
                    mapOf(
                        "program" to yeniProgram,
                        "sureDakika" to yeniSureDakika,
                    ),
                )
                return@runTransaction yeniBelgeId
            }

            val hedefBelge = transaction.get(yeniRef)
            if (hedefBelge.exists()) {
                val hedefDurum = Rezervasyon.durumCozumle(hedefBelge.getString("durum"))
                val hedefBaslangic = hedefBelge.getTimestamp("baslangic")?.toDate()?.time ?: 0L
                if (Rezervasyon.slotuDoluTutarMi(hedefDurum, hedefBaslangic)) {
                    throw SlotDoluException()
                }
            }

            transaction.set(
                yeniRef,
                belgeVerisi(
                    kullaniciId = kullaniciId,
                    camasirhaneId = camasirhaneId,
                    makineId = makineId,
                    makineAdi = makineAdi,
                    program = yeniProgram,
                    sureDakika = yeniSureDakika,
                    baslangicMs = yeniBaslangicMs,
                ),
            )
            transaction.delete(eskiRef)
            yeniBelgeId
        }
    }

    /** Rezervasyonu Firestore'dan silerek iptal eder ve saati hemen boşa çıkarır (adım 4.5). */
    fun rezervasyonIptalEt(rezervasyonId: String): Task<Void> =
        db.collection(KOLEKSIYON).document(rezervasyonId).delete()

    /**
     * Adım 6.1 + 6.2: Makinenin üzerindeki QR kodu doğrulayarak yıkamayı/kurutmayı başlatır.
     * Tek bir atomik Firestore transaction içinde:
     * 1) Rezervasyonun süresi (15 dk kuralı) dolmadıysa durumunu `BASLADI` yapar.
     * 2) Makinenin durumunu `DOLU`, `kullananId`, `program`, `baslangic` ve `bitis` alanlarıyla günceller.
     * Dönen Long değeri programın bitiş zamanıdır (milisaniye).
     */
    fun qrIleMakineyiBaslat(
        rezervasyon: Rezervasyon,
        qrCamasirhaneId: String,
        qrMakineId: String,
        aktifKullaniciId: String,
    ): Task<Long> {
        val simdiMs = System.currentTimeMillis()
        if (!qrCamasirhaneId.equals(rezervasyon.camasirhaneId, ignoreCase = true) ||
            !qrMakineId.equals(rezervasyon.makineId, ignoreCase = true)
        ) {
            return com.google.android.gms.tasks.Tasks.forException(QrEslesmiyorException())
        }
        if (Rezervasyon.suresiDolduMu(rezervasyon.durum, rezervasyon.baslangicMs, simdiMs)) {
            db.collection(KOLEKSIYON).document(rezervasyon.id)
                .update("durum", RezervasyonDurumu.SURESI_DOLDU.name)
            return com.google.android.gms.tasks.Tasks.forException(RezervasyonSuresiDolduException())
        }

        val rezRef = db.collection(KOLEKSIYON).document(rezervasyon.id)
        val makineRef = db.collection("camasirhaneler")
            .document(rezervasyon.camasirhaneId)
            .collection("makineler")
            .document(rezervasyon.makineId)

        val bitisMs = simdiMs + rezervasyon.sureDakika * 60_000L
        val baslangicTs = Timestamp(Date(simdiMs))
        val bitisTs = Timestamp(Date(bitisMs))

        return db.runTransaction { transaction ->
            val rezBelge = transaction.get(rezRef)
            val makineBelge = transaction.get(makineRef)
            if (!rezBelge.exists()) {
                throw IllegalStateException("Rezervasyon bulunamadı.")
            }
            if (!makineBelge.exists() || makineBelge.getString("durum") != "BOS") {
                throw MakineMusaitDegilException()
            }
            val guncelDurum = Rezervasyon.durumCozumle(rezBelge.getString("durum"))
            val guncelBaslangic = rezBelge.getTimestamp("baslangic")?.toDate()?.time ?: rezervasyon.baslangicMs
            if (Rezervasyon.suresiDolduMu(guncelDurum, guncelBaslangic, simdiMs)) {
                transaction.update(rezRef, "durum", RezervasyonDurumu.SURESI_DOLDU.name)
                throw RezervasyonSuresiDolduException()
            }

            transaction.update(
                rezRef,
                mapOf(
                    "durum" to RezervasyonDurumu.BASLADI.name,
                    "baslangic" to baslangicTs,
                ),
            )
            transaction.update(
                makineRef,
                mapOf(
                    "durum" to "DOLU",
                    "kullananId" to aktifKullaniciId,
                    "program" to "${rezervasyon.program} · ${rezervasyon.sureDakika} dk",
                    "baslangic" to baslangicTs,
                    "bitis" to bitisTs,
                ),
            )
            bitisMs
        }
    }

    /**
     * Bir makinenin seçili gündeki dolu saatlerini ("17:00", "18:00"…) canlı dinler (adım 4.2).
     * [haricTutulanId]: saat değiştirme ekranında kullanıcının kendi mevcut saatini pasif yapmamak için.
     */
    fun doluSaatleriDinle(
        camasirhaneId: String,
        makineId: String,
        tarih: LocalDate,
        haricTutulanId: String? = null,
        guncellendi: (Set<String>) -> Unit,
        hataOldu: (Exception) -> Unit,
    ): ListenerRegistration =
        db.collection(KOLEKSIYON)
            .whereEqualTo("makineId", makineId)
            .addSnapshotListener { anlik, hata ->
                if (hata != null) {
                    hataOldu(hata)
                    return@addSnapshotListener
                }
                val bolge = ZoneId.systemDefault()
                val simdiMs = System.currentTimeMillis()
                val doluSaatler = anlik?.documents
                    ?.asSequence()
                    ?.filter { it.id != haricTutulanId }
                    ?.filter { it.getString("camasirhaneId") == camasirhaneId }
                    ?.mapNotNull { belge ->
                        val ms = belge.getTimestamp("baslangic")?.toDate()?.time ?: return@mapNotNull null
                        val durum = Rezervasyon.durumCozumle(belge.getString("durum"))
                        if (!Rezervasyon.slotuDoluTutarMi(durum, ms, simdiMs)) return@mapNotNull null
                        val tarihSaat = Instant.ofEpochMilli(ms).atZone(bolge).toLocalDateTime()
                        if (tarihSaat.toLocalDate() == tarih) tarihSaat.format(SAAT_BICIMI) else null
                    }
                    ?.toSet()
                    .orEmpty()
                guncellendi(doluSaatler)
            }

    /** Giriş yapmış kullanıcının rezervasyonlarını başlangıç saatine göre canlı dinler (adım 4.4). */
    fun kullaniciRezervasyonlariniDinle(
        kullaniciId: String,
        guncellendi: (List<Rezervasyon>) -> Unit,
        hataOldu: (Exception) -> Unit,
    ): ListenerRegistration =
        db.collection(KOLEKSIYON)
            .whereEqualTo("kullaniciId", kullaniciId)
            .addSnapshotListener { anlik, hata ->
                if (hata != null) {
                    hataOldu(hata)
                    return@addSnapshotListener
                }
                val simdiMs = System.currentTimeMillis()
                val liste = anlik?.documents
                    ?.mapNotNull(::belgeyiRezervasyonaCevir)
                    ?.map { rez ->
                        val guncelDurum = rez.efektifDurum(simdiMs)
                        if (guncelDurum != rez.durum && guncelDurum == RezervasyonDurumu.SURESI_DOLDU) {
                            // 15 dk kuralı dolan kendi rezervasyonunu arka planda işaretle (adım 6.2).
                            db.collection(KOLEKSIYON).document(rez.id)
                                .update("durum", RezervasyonDurumu.SURESI_DOLDU.name)
                        }
                        rez.copy(durum = guncelDurum)
                    }
                    ?.sortedBy { it.baslangicMs }
                    .orEmpty()
                guncellendi(liste)
            }

    /**
     * Adım 6.6 — "Çamaşırlarımı aldım": yıkama bitince makinenin sahibi makineyi boşaltır.
     * Tek batch'te: makine → BOS (kullanım alanları silinir) ve bu makinedeki BASLADI rezervasyonu → TAMAMLANDI.
     * Güvenlik kuralları buna izin veriyor: öğrenci makinede sadece kullanım alanlarını,
     * rezervasyonda sadece kendi belgesini değiştirebiliyor.
     */
    fun yikamayiTamamla(camasirhaneId: String, makineId: String, kullaniciId: String): Task<Void> =
        db.collection(KOLEKSIYON)
            .whereEqualTo("kullaniciId", kullaniciId)
            .get()
            .continueWithTask { gorev ->
                val baslamisRezervasyonlar = gorev.result?.documents.orEmpty()
                    .mapNotNull(::belgeyiRezervasyonaCevir)
                    .filter {
                        it.camasirhaneId == camasirhaneId &&
                            it.makineId == makineId &&
                            it.durum == RezervasyonDurumu.BASLADI
                    }
                val makineRef = db.collection("camasirhaneler").document(camasirhaneId)
                    .collection("makineler").document(makineId)

                db.runBatch { batch ->
                    batch.update(
                        makineRef,
                        mapOf(
                            "durum" to "BOS",
                            "kullananId" to null,
                            "program" to null,
                            "baslangic" to null,
                            "bitis" to null,
                        ),
                    )
                    for (rez in baslamisRezervasyonlar) {
                        batch.update(
                            db.collection(KOLEKSIYON).document(rez.id),
                            "durum",
                            RezervasyonDurumu.TAMAMLANDI.name,
                        )
                    }
                }
            }

    /**
     * Bir çamaşırhanedeki TÜM rezervasyonları başlangıç saatine göre canlı dinler (yönetici, adım 6B.7).
     * Durum 15 dk kuralına göre ekranda güncellenir ama veritabanına yazılmaz
     * (o rezervasyon yöneticinin değil; kural gereği sadece sahibi değiştirebilir).
     */
    fun camasirhaneRezervasyonlariniDinle(
        camasirhaneId: String,
        guncellendi: (List<Rezervasyon>) -> Unit,
        hataOldu: (Exception) -> Unit,
    ): ListenerRegistration =
        db.collection(KOLEKSIYON)
            .whereEqualTo("camasirhaneId", camasirhaneId)
            .addSnapshotListener { anlik, hata ->
                if (hata != null) {
                    hataOldu(hata)
                    return@addSnapshotListener
                }
                val simdiMs = System.currentTimeMillis()
                guncellendi(
                    anlik?.documents.orEmpty()
                        .mapNotNull(::belgeyiRezervasyonaCevir)
                        .map { it.copy(durum = it.efektifDurum(simdiMs)) }
                        .sortedBy { it.baslangicMs },
                )
            }

    /**
     * Bir makinenin sıradaki (henüz başlamamış, 15 dk kuralı dolmamış) rezervasyonu; yoksa null.
     * Yöneticinin makine bilgi kartı için (adım 6B.6). Tek alanlı sorgu (makineId), geri kalan süzme kodda;
     * böylece Firestore'da ek "bileşik dizin" oluşturmak gerekmiyor.
     */
    fun siradakiRezervasyon(camasirhaneId: String, makineId: String): Task<Rezervasyon?> =
        db.collection(KOLEKSIYON)
            .whereEqualTo("makineId", makineId)
            .get()
            .continueWith { gorev ->
                val simdiMs = System.currentTimeMillis()
                gorev.result?.documents.orEmpty()
                    .mapNotNull(::belgeyiRezervasyonaCevir)
                    .filter { it.camasirhaneId == camasirhaneId }
                    .filter { it.efektifDurum(simdiMs) == RezervasyonDurumu.BEKLIYOR }
                    .minByOrNull { it.baslangicMs }
            }

    /**
     * 7.3 — Kullanıcının, makine arızalandığı için iptal edilen rezervasyonları.
     * Ana sayfa açıkken canlı dinler; arka plan işçisi ([com.kopuk.app.bildirim.ArizaIptalIscisi]) bir kez okur.
     */
    fun arizaIptalleriniDinle(
        kullaniciId: String,
        guncellendi: (List<Rezervasyon>) -> Unit,
    ): ListenerRegistration =
        db.collection(KOLEKSIYON)
            .whereEqualTo("kullaniciId", kullaniciId)
            .addSnapshotListener { anlik, _ ->
                guncellendi(anlik?.documents.orEmpty().mapNotNull(::belgeyiRezervasyonaCevir).filter { it.arizaIleIptalMi })
            }

    fun arizaIptalleriniGetir(kullaniciId: String): Task<List<Rezervasyon>> =
        db.collection(KOLEKSIYON)
            .whereEqualTo("kullaniciId", kullaniciId)
            .get()
            .continueWith { gorev ->
                gorev.result?.documents.orEmpty().mapNotNull(::belgeyiRezervasyonaCevir).filter { it.arizaIleIptalMi }
            }

    private fun belgeVerisi(
        kullaniciId: String,
        camasirhaneId: String,
        makineId: String,
        makineAdi: String,
        program: String,
        sureDakika: Int,
        baslangicMs: Long,
    ): Map<String, Any> = mapOf(
        "kullaniciId" to kullaniciId,
        "camasirhaneId" to camasirhaneId,
        "makineId" to makineId,
        "makineAdi" to makineAdi,
        "program" to program,
        "sureDakika" to sureDakika,
        "baslangic" to Timestamp(Date(baslangicMs)),
        "durum" to RezervasyonDurumu.BEKLIYOR.name,
        "olusturmaTarihi" to FieldValue.serverTimestamp(),
    )

    private fun belgeyiRezervasyonaCevir(belge: DocumentSnapshot): Rezervasyon? {
        val baslangicMs = belge.getTimestamp("baslangic")?.toDate()?.time ?: return null
        return Rezervasyon(
            id = belge.id,
            kullaniciId = belge.getString("kullaniciId").orEmpty(),
            camasirhaneId = belge.getString("camasirhaneId").orEmpty(),
            makineId = belge.getString("makineId").orEmpty(),
            makineAdi = belge.getString("makineAdi") ?: belge.getString("makineId").orEmpty(),
            program = belge.getString("program").orEmpty(),
            sureDakika = belge.getLong("sureDakika")?.toInt() ?: 45,
            baslangicMs = baslangicMs,
            durum = Rezervasyon.durumCozumle(belge.getString("durum")),
            olusturmaTarihiMs = belge.getTimestamp("olusturmaTarihi")?.toDate()?.time,
            iptalNedeni = belge.getString("iptalNedeni"),
        )
    }
}
