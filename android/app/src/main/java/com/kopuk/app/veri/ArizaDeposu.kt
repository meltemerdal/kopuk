package com.kopuk.app.veri

import android.graphics.Bitmap
import android.util.Base64
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.io.ByteArrayOutputStream

/**
 * Makine arıza bildirimlerinin Firestore'daki tek giriş noktası (adım 6.5).
 * Bildirim kaydı oluşturur ve ilgili makinenin durumunu atomik olarak `ARIZALI` yapar.
 */
object ArizaDeposu {

    private const val KOLEKSIYON_ARIZALAR = "arizaBildirimleri"
    private const val KOLEKSIYON_CAMASIRHANELER = "camasirhaneler"
    private const val ALT_KOLEKSIYON_MAKINELER = "makineler"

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
     */
    fun arizaBildir(
        camasirhaneId: String,
        makineId: String,
        kullaniciId: String,
        aciklama: String,
        fotografUrl: String?,
    ): Task<Void> {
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

        return db.runBatch { batch ->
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
        }
    }
}
