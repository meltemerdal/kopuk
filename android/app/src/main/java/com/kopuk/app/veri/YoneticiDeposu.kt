package com.kopuk.app.veri

import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Yönetici (yurt görevlisi) rolünün tek giriş noktası (adım 6B.1).
 *
 * Bir kullanıcı, Firestore'da "yoneticiler/{uid}" belgesi varsa yöneticidir.
 * Bu belgeler uygulamadan yazılamaz, sadece Firebase konsolundan eklenir;
 * böylece kimse kendini yönetici yapamaz (bkz. firebase/firestore.rules).
 *
 * Not: Bu kontrol sadece ekranda yönetici butonlarını gösterip gizlemek içindir.
 * Asıl koruma güvenlik kurallarında: yönetici olmayan biri butonu bir şekilde görse bile
 * makine ekleme/silme isteği Firestore tarafından reddedilir.
 */
object YoneticiDeposu {

    private const val KOLEKSIYON = "yoneticiler"

    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    /** Kullanıcı yönetici mi? Belge yoksa (ya da okunamazsa) false. */
    fun yoneticiMi(uid: String): Task<Boolean> =
        db.collection(KOLEKSIYON).document(uid).get()
            .continueWith { gorev -> gorev.isSuccessful && gorev.result?.exists() == true }
}
