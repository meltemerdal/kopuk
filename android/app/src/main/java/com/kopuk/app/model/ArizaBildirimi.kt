package com.kopuk.app.model

/**
 * Bir öğrencinin gönderdiği arıza bildirimi (adım 6.5; yönetimi 6B.4).
 * Firestore yolu: "arizaBildirimleri/{id}".
 */
data class ArizaBildirimi(
    val id: String,
    val camasirhaneId: String,
    val makineId: String,
    val aciklama: String,
    /** İsteğe bağlı fotoğraf: "data:image/jpeg;base64,..." biçiminde. */
    val fotografUrl: String?,
    val tarihMs: Long?,
    /** Yönetici makineyi onarınca true olur (6B.4). Eski bildirimlerde alan yoktur → false. */
    val cozuldu: Boolean,
)

/**
 * Yönetici arıza ekranında bir satır: arızalı makine ve ona gelmiş açık bildirimler.
 * Konsoldan elle arızalı yapılan makinelerin bildirimi olmayabilir; liste o zaman boştur.
 */
data class ArizaliMakine(
    val camasirhaneId: String,
    val camasirhaneAdi: String,
    val makine: Makine,
    val bildirimler: List<ArizaBildirimi>,
)
