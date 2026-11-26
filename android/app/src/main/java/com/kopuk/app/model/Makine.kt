package com.kopuk.app.model

/** Çamaşırhanedeki makinenin türü. */
enum class MakineTuru { YIKAMA, KURUTMA }

/**
 * Makinenin anlık durumu.
 * SENIN: makineyi şu an giriş yapmış kullanıcı kullanıyor.
 */
enum class MakineDurumu { BOS, DOLU, SENIN, ARIZALI }

/**
 * Tek bir çamaşır/kurutma makinesi.
 * Firebase'e geçtiğimizde Firestore'daki "makineler" koleksiyonundaki her belge bu sınıfa dönüşecek.
 */
data class Makine(
    val id: String,
    val ad: String,
    val tur: MakineTuru,
    val durum: MakineDurumu,
    /** Dolu ise programın bitmesine kalan dakika, değilse 0. */
    val kalanDakika: Int = 0,
)
