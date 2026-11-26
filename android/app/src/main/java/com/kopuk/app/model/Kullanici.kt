package com.kopuk.app.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.ServerTimestamp

/**
 * Uygulamayı kullanan öğrencinin profil bilgileri.
 * Firestore'da "kullanicilar/{uid}" belgesinde durur. Belge kimliği (uid),
 * Firebase Authentication'ın bu kullanıcıya verdiği benzersiz kimliktir.
 *
 * Firestore bir belgeyi bu sınıfa dönüştürebilsin diye her alanın varsayılan değeri var
 * ve alanlar "var": Firestore önce boş bir nesne oluşturup alanları sonra tek tek doldurur.
 */
data class Kullanici(
    var ad: String = "",
    var kullaniciAdi: String = "",
    var eposta: String = "",
    var blok: String = "",
    var kat: Int = 0,
    /** Kayıt anı. null gönderilirse Firestore sunucunun saatini yazar (@ServerTimestamp). */
    @get:ServerTimestamp var kayitTarihi: Timestamp? = null,
)
