package com.kopuk.app.qr

import com.journeyapps.barcodescanner.CaptureActivity

/**
 * ZXing'in varsayılan CaptureActivity'si kütüphane manifestinde yatay (sensorLandscape) zorlar.
 * Bu alt sınıf AndroidManifest.xml'de `screenOrientation="portrait"` ile tanımlanarak
 * QR kamera tarayıcısının her telefonda dikey açılmasını ve dikeyde sorunsuz okumasını sağlar.
 */
class DikeyQrTarayiciActivity : CaptureActivity()
