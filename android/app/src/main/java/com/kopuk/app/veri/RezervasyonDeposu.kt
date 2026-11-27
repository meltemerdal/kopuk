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
                if (Rezervasyon.slotuDoluTutarMi(mevcutDurum)) {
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
                if (Rezervasyon.slotuDoluTutarMi(hedefDurum)) {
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
                val doluSaatler = anlik?.documents
                    ?.asSequence()
                    ?.filter { it.id != haricTutulanId }
                    ?.filter { it.getString("camasirhaneId") == camasirhaneId }
                    ?.filter {
                        val durum = Rezervasyon.durumCozumle(it.getString("durum"))
                        Rezervasyon.slotuDoluTutarMi(durum)
                    }
                    ?.mapNotNull { belge ->
                        val ms = belge.getTimestamp("baslangic")?.toDate()?.time ?: return@mapNotNull null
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
                val liste = anlik?.documents
                    ?.mapNotNull(::belgeyiRezervasyonaCevir)
                    ?.sortedBy { it.baslangicMs }
                    .orEmpty()
                guncellendi(liste)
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
        )
    }
}
