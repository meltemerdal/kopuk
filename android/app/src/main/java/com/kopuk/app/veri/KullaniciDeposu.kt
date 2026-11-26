package com.kopuk.app.veri

import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FirebaseFirestore
import com.kopuk.app.model.Kullanici

/**
 * Kullanıcı profillerinin Firestore'daki tek giriş noktası.
 * Ekranlar Firestore'u doğrudan çağırmaz, bu nesneyi kullanır.
 * Böylece koleksiyon adı ya da yapı değişirse tek yerden düzeltilir.
 */
object KullaniciDeposu {

    private const val KOLEKSIYON = "kullanicilar"

    private val db = FirebaseFirestore.getInstance()

    /**
     * kullanicilar/{uid} belgesini oluşturur (varsa üzerine yazar).
     * Güvenlik kuralı gereği sadece giriş yapmış kullanıcı KENDİ uid'sine yazabilir.
     */
    fun profilKaydet(uid: String, kullanici: Kullanici): Task<Void> =
        db.collection(KOLEKSIYON).document(uid).set(kullanici)

    /** Giriş yapmış kullanıcının profilini okur (profil ekranı ve ana sayfa için, adım 2.5). */
    fun profilGetir(uid: String): Task<Kullanici?> =
        db.collection(KOLEKSIYON).document(uid).get()
            .continueWith { it.result?.toObject(Kullanici::class.java) }
}
