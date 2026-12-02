package com.kopuk.app.veri

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.kopuk.app.model.ArizaBildirimi
import com.kopuk.app.model.Rezervasyon
import com.kopuk.app.model.RezervasyonDurumu
import java.io.ByteArrayOutputStream

/**
 * Makine arıza bildirimlerinin Firestore'daki tek giriş noktası (adım 6.5).
 * Bildirim kaydı oluşturur ve ilgili makinenin durumunu atomik olarak `ARIZALI` yapar.
 */
object ArizaDeposu {

    private const val KOLEKSIYON_ARIZALAR = "arizaBildirimleri"
    private const val KOLEKSIYON_CAMASIRHANELER = "camasirhaneler"
    private const val ALT_KOLEKSIYON_MAKINELER = "makineler"
    private const val KOLEKSIYON_REZERVASYONLAR = "rezervasyonlar"

    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    /**
     * İsteğe bağlı fotoğrafı kompakt JPEG Base64 veri URL'sine çevirir
     * (Firebase Spark ücretsiz planda ek Storage kurulumu gerektirmez).
     */
    fun fotografiKodla(bitmap: Bitmap): String {
        val cikis = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 70, cikis)
        val base64 = Base64.encodeToString(cikis.toByteArray(), Base64.NO_WRAP)
        return "data:image/jpeg;base64,$base64"
    }

    /**
     * Arıza bildirimini `arizaBildirimleri` koleksiyonuna yazar ve aynı anda
     * makinenin durumunu `ARIZALI` olarak günceller (canlı listede herkeste anında görünür).
     *
     * 7.3: Makinenin ileri (henüz başlamamış) rezervasyonları da aynı batch'te `IPTAL` yapılır
     * (`iptalNedeni: ARIZA`). Onarımın ne zaman biteceği belli olmadığı için sahipleri boşuna beklemesin,
     * başka makineye rezervasyon yapabilsin. Sahiplerin uygulaması bunu görüp bildirim gösterir.
     * Güvenlik kuralı başkasının rezervasyonunu sadece makine aynı batch'te ARIZALI oluyorsa iptal ettirir.
     *
     * Dönen değer: iptal edilen (başka kişilere ait) rezervasyon sayısı.
     */
    fun arizaBildir(
        camasirhaneId: String,
        makineId: String,
        kullaniciId: String,
        aciklama: String,
        fotografUrl: String?,
    ): Task<Int> {
        val bildirimRef = db.collection(KOLEKSIYON_ARIZALAR).document()
        val makineRef = db.collection(KOLEKSIYON_CAMASIRHANELER)
            .document(camasirhaneId)
            .collection(ALT_KOLEKSIYON_MAKINELER)
            .document(makineId)

        val veri = hashMapOf<String, Any?>(
            "camasirhaneId" to camasirhaneId,
            "makineId" to makineId,
            "kullaniciId" to kullaniciId,
            "aciklama" to aciklama,
            "fotografUrl" to fotografUrl,
            "tarih" to FieldValue.serverTimestamp(),
        )

        // Tek alanlı sorgu (makineId); gerisi kodda süzülür, bileşik dizin gerekmez.
        return db.collection(KOLEKSIYON_REZERVASYONLAR)
            .whereEqualTo("makineId", makineId)
            .get()
            .continueWithTask { gorev ->
                val simdiMs = System.currentTimeMillis()
                val iptalEdilecekler = gorev.result?.documents.orEmpty().filter { belge ->
                    val durum = Rezervasyon.durumCozumle(belge.getString("durum"))
                    val baslangicMs = belge.getTimestamp("baslangic")?.toDate()?.time ?: return@filter false
                    // Henüz başlamamış ve 15 dk kuralı dolmamış rezervasyonlar
                    val bekleyen = durum == RezervasyonDurumu.BEKLIYOR &&
                        Rezervasyon.slotuDoluTutarMi(durum, baslangicMs, simdiMs)
                    // Bildirenin kendi çalışan yıkaması (Aktif ekranından bildirdiyse)
                    val kendiYikamasi = durum == RezervasyonDurumu.BASLADI &&
                        belge.getString("kullaniciId") == kullaniciId
                    belge.getString("camasirhaneId") == camasirhaneId && (bekleyen || kendiYikamasi)
                }

                db.runBatch { batch ->
                    batch.set(bildirimRef, veri)
                    batch.update(
                        makineRef,
                        mapOf(
                            "durum" to "ARIZALI",
                            "kullananId" to null,
                            "program" to null,
                            "baslangic" to null,
                            "bitis" to null,
                        ),
                    )
                    for (belge in iptalEdilecekler) {
                        batch.update(
                            belge.reference,
                            mapOf(
                                "durum" to RezervasyonDurumu.IPTAL.name,
                                "iptalNedeni" to Rezervasyon.IPTAL_NEDENI_ARIZA,
                                "iptalTarihi" to FieldValue.serverTimestamp(),
                            ),
                        )
                    }
                }.continueWith {
                    if (!it.isSuccessful) throw it.exception ?: IllegalStateException("Arıza bildirilemedi")
                    iptalEdilecekler.count { belge -> belge.getString("kullaniciId") != kullaniciId }
                }
            }
    }

    // ------------------------------------------------------------------
    // Yönetici işlemleri (adım 6B.4)
    // ------------------------------------------------------------------

    /**
     * Henüz çözülmemiş arıza bildirimlerini canlı dinler (en yenisi önce).
     * "cozuldu" alanı eski bildirimlerde hiç olmadığı için filtreyi sorguda değil kodda yapıyoruz
     * (Firestore'da "alanı olmayan" belgeleri sorguyla seçmek mümkün değil).
     */
    fun acikBildirimleriDinle(
        guncellendi: (List<ArizaBildirimi>) -> Unit,
        hataOldu: (Exception) -> Unit,
    ): ListenerRegistration =
        db.collection(KOLEKSIYON_ARIZALAR)
            .orderBy("tarih", Query.Direction.DESCENDING)
            .addSnapshotListener { anlik, hata ->
                if (hata != null) {
                    hataOldu(hata)
                    return@addSnapshotListener
                }
                val liste = anlik?.documents.orEmpty()
                    .map { b ->
                        ArizaBildirimi(
                            id = b.id,
                            camasirhaneId = b.getString("camasirhaneId").orEmpty(),
                            makineId = b.getString("makineId").orEmpty(),
                            aciklama = b.getString("aciklama").orEmpty(),
                            fotografUrl = b.getString("fotografUrl"),
                            tarihMs = b.getTimestamp("tarih")?.toDate()?.time,
                            cozuldu = b.getBoolean("cozuldu") == true,
                        )
                    }
                    .filter { !it.cozuldu }
                guncellendi(liste)
            }

    /**
     * Makineyi onarıldı olarak işaretler: makine tekrar BOS olur ve o makineye ait açık bildirimler
     * "çözüldü" diye kapanır. Hepsi tek bir batch'te: ya hepsi olur ya hiçbiri.
     */
    fun makineyiOnar(
        camasirhaneId: String,
        makineId: String,
        bildirimIdleri: List<String>,
        yoneticiId: String,
    ): Task<Void> {
        val makineRef = db.collection(KOLEKSIYON_CAMASIRHANELER)
            .document(camasirhaneId)
            .collection(ALT_KOLEKSIYON_MAKINELER)
            .document(makineId)

        return db.runBatch { batch ->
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
            for (id in bildirimIdleri) {
                batch.update(
                    db.collection(KOLEKSIYON_ARIZALAR).document(id),
                    mapOf(
                        "cozuldu" to true,
                        "cozenYoneticiId" to yoneticiId,
                        "cozulmeTarihi" to FieldValue.serverTimestamp(),
                    ),
                )
            }
        }
    }

    /** "data:image/jpeg;base64,..." biçimindeki fotoğrafı ekranda gösterilebilir resme çevirir. */
    fun fotografiCoz(fotografUrl: String?): Bitmap? {
        val base64 = fotografUrl?.substringAfter("base64,", missingDelimiterValue = "") ?: return null
        if (base64.isEmpty()) return null
        return runCatching {
            val baytlar = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(baytlar, 0, baytlar.size)
        }.getOrNull()
    }
}
