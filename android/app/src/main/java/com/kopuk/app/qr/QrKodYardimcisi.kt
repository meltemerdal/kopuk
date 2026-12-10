package com.kopuk.app.qr

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.BarcodeEncoder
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

    /** Uygulama içi QR önizlemesi ve sunum demosu için QR kod görseli (Bitmap) üretir. */
    fun qrBitmapUret(camasirhaneId: String, makineId: String, boyutPx: Int = 600): Bitmap =
        BarcodeEncoder().encodeBitmap(
            qrIcerigiOlustur(camasirhaneId, makineId),
            BarcodeFormat.QR_CODE,
            boyutPx,
            boyutPx,
        )

    /** ZXing kamera tarayıcısı için dikey (portrait) sabitlenmiş ayarlar. */
    fun taramaAyarlari(ipucu: String): ScanOptions = ScanOptions().apply {
        setCaptureActivity(DikeyQrTarayiciActivity::class.java)
        setDesiredBarcodeFormats(ScanOptions.QR_CODE)
        setPrompt(ipucu)
        setBeepEnabled(true)
        setOrientationLocked(true)
    }
}
