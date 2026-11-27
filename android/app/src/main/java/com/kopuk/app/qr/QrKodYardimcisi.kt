package com.kopuk.app.qr

import com.journeyapps.barcodescanner.ScanOptions

/**
 * Makine üzerindeki QR koddan çözülen bilgiler (karar 3.1.4, adım 5.3 & 6.1).
 * Beklenen biçim: `kopuk://makine/{camasirhaneId}/{makineId}`
 */
data class QrMakineBilgisi(
    val camasirhaneId: String,
    val makineId: String,
)

object QrKodYardimcisi {

    private const val ON_EK = "kopuk://makine/"

    /** Sunum ve makine etiketleri için standart QR içeriği üretir (adım 5.4). */
    fun qrIcerigiOlustur(camasirhaneId: String, makineId: String): String =
        "$ON_EK${camasirhaneId.trim()}/${makineId.trim()}"

    /**
     * Okunan QR metnini doğrular ve `{camasirhaneId, makineId}` çiftine ayırır.
     * Geçersiz veya başka bir uygulamaya ait QR ise null döndürür.
     */
    fun qrCozumle(hamIcerik: String?): QrMakineBilgisi? {
        val temiz = hamIcerik?.trim().orEmpty()
        if (!temiz.startsWith(ON_EK, ignoreCase = true)) return null

        val parcalar = temiz.substring(ON_EK.length).split("/")
        if (parcalar.size != 2) return null

        val camasirhaneId = parcalar[0].trim()
        val makineId = parcalar[1].trim()
        if (camasirhaneId.isEmpty() || makineId.isEmpty()) return null

        return QrMakineBilgisi(camasirhaneId = camasirhaneId, makineId = makineId)
    }

    /** ZXing kamera tarayıcısı için standart ayarlar. */
    fun taramaAyarlari(ipucu: String): ScanOptions = ScanOptions().apply {
        setDesiredBarcodeFormats(ScanOptions.QR_CODE)
        setPrompt(ipucu)
        setBeepEnabled(true)
        setOrientationLocked(false)
    }
}
