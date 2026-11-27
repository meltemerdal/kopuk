package com.kopuk.app.model

/**
 * Bir yurt bloğundaki çamaşırhane belgesi (adım 3.2 / 3.3).
 * Firestore yolu: "camasirhaneler/{camasirhaneId}" (ör. "a-blok").
 */
data class Camasirhane(
    val id: String = "",
    val ad: String = "",
    val blok: String = "",
    val konum: String = "",
)
