package com.kopuk.app

import android.Manifest
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.kopuk.app.bildirim.BildirimPlanlayici
import com.kopuk.app.bildirim.BildirimYardimcisi
import com.kopuk.app.databinding.ActivityAktifYikamaBinding
import com.kopuk.app.databinding.SatirAdimBinding
import com.kopuk.app.veri.MakineDeposu
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Kullanıcının çalışan yıkamasını gösteren ekran.
 * - Geri sayım CountDownTimer ile güncellenir.
 * - Bildirim anahtarı WorkManager üzerinden 5 dk kala, bitti ve 10 dk unutulan çamaşır
 *   hatırlatmalarını planlar (adım 5.1, 5.2, 6.4).
 * - Yıkama bitince boş kurutma makinesi ayırma önerisi sunar (adım 6.3).
 * - Arıza bildir butonu fotoğraflı arıza bildirim ekranını açar (adım 6.5).
 */
class AktifYikamaActivity : AppCompatActivity() {

    companion object {
        private const val TOPLAM_DAKIKA = 45
        private const val YIKAMA_BITIS = 25
        private const val DURULAMA_BITIS = 37
        private var bitisZamani: Long = 0L
    }

    private lateinit var binding: ActivityAktifYikamaBinding
    private var sayac: CountDownTimer? = null
    private var aktifMakineId: String = "y03"
    private var aktifMakineAdi: String = "Yıkama 03"
    private var kurutmaOnerisiGosterildi: Boolean = false

    private val bildirimIzniIste = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { verildi ->
        if (verildi) {
            BildirimPlanlayici.yikamaBildirimleriniPlanla(this, aktifMakineAdi, bitisZamani)
            Toast.makeText(this, R.string.bildirim_acik, Toast.LENGTH_SHORT).show()
        } else {
            binding.bildirimAnahtari.isChecked = false
            Toast.makeText(this, R.string.bildirim_izni_gerekli, Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityAktifYikamaBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.main.sistemCubuklarinaGoreBoslukVer()

        val benimMakinem = MakineDeposu.benimMakinem()
        aktifMakineId = benimMakinem?.id ?: "y03"
        aktifMakineAdi = benimMakinem?.ad ?: "Yıkama 03"

        binding.makineAdi.text = aktifMakineAdi
        binding.programBilgisi.text = benimMakinem?.program ?: "Normal · 40°C · $TOPLAM_DAKIKA dk"

        if (benimMakinem?.bitisMs != null) {
            bitisZamani = benimMakinem.bitisMs
        } else if (bitisZamani == 0L) {
            bitisZamani = System.currentTimeMillis() + (18 * 60 + 24) * 1000L
        }

        binding.geriButonu.setOnClickListener { finish() }
        binding.anaSayfaButonu.setOnClickListener { finish() }

        // Adım 6.5: Fotoğraflı arıza bildirimi ekranını aç.
        binding.arizaButonu.setOnClickListener {
            val intent = Intent(this, ArizaBildirActivity::class.java).apply {
                putExtra(ArizaBildirActivity.EXTRA_CAMASIRHANE_ID, MakineDeposu.sonCamasirhaneId)
                putExtra(ArizaBildirActivity.EXTRA_MAKINE_ID, aktifMakineId)
                putExtra(ArizaBildirActivity.EXTRA_MAKINE_ADI, aktifMakineAdi)
            }
            startActivity(intent)
        }

        // Adım 6.3: İlk boş kurutma makinesini ayırmak için rezervasyon ekranını aç.
        binding.kurutmaButonu.setOnClickListener { bosKurutmaAyir() }

        // Adım 5.1, 5.2 ve 6.4: Bildirim izni + 5 dk kala / bitince / 10 dk sonra hatırlatma.
        binding.bildirimAnahtari.setOnCheckedChangeListener { _, acik ->
            if (acik) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !BildirimYardimcisi.izniVarMi(this)
                ) {
                    bildirimIzniIste.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    BildirimPlanlayici.yikamaBildirimleriniPlanla(this, aktifMakineAdi, bitisZamani)
                    Toast.makeText(this, R.string.bildirim_acik, Toast.LENGTH_SHORT).show()
                }
            } else {
                BildirimPlanlayici.yikamaBildirimleriniIptalEt(this)
                Toast.makeText(this, R.string.bildirim_kapali, Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        sayaciBaslat()
    }

    override fun onStop() {
        super.onStop()
        sayac?.cancel()
    }

    private fun sayaciBaslat() {
        val kalanMs = (bitisZamani - System.currentTimeMillis()).coerceAtLeast(0L)
        val bitis = LocalTime.now().plusSeconds(kalanMs / 1000)
        binding.bitisSaati.text = getString(
            R.string.bitis_saati, bitis.format(DateTimeFormatter.ofPattern("HH:mm")),
        )

        sayac?.cancel()
        sayac = object : CountDownTimer(kalanMs, 1000L) {
            override fun onTick(kalan: Long) = ekraniGuncelle(kalan)
            override fun onFinish() {
                ekraniGuncelle(0L)
                kurutmaZinciriOner()
            }
        }.start()
        ekraniGuncelle(kalanMs)
    }

    /** Adım 6.3: Yıkama bitince boş kurutma makinesi varsa tek tıkla ayırma önerisi gösterir. */
    private fun kurutmaZinciriOner() {
        if (kurutmaOnerisiGosterildi || isFinishing || isDestroyed) return
        val bosKurutma = MakineDeposu.ilkBosKurutma() ?: return
        kurutmaOnerisiGosterildi = true

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.kurutma_zinciri_baslik)
            .setMessage(getString(R.string.kurutma_zinciri_mesaj, bosKurutma.ad))
            .setNegativeButton(R.string.vazgec, null)
            .setPositiveButton(R.string.kurutma_ayir) { _, _ -> bosKurutmaAyir() }
            .show()
    }

    private fun bosKurutmaAyir() {
        val bosKurutma = MakineDeposu.ilkBosKurutma()
        val hedefId = bosKurutma?.id ?: "k01"
        val hedefAd = bosKurutma?.ad ?: "Kurutma 01"
        val intent = Intent(this, RezervasyonActivity::class.java).apply {
            putExtra(RezervasyonActivity.EXTRA_CAMASIRHANE_ID, MakineDeposu.sonCamasirhaneId)
            putExtra(RezervasyonActivity.EXTRA_MAKINE_ID, hedefId)
            putExtra(RezervasyonActivity.EXTRA_MAKINE_ADI, hedefAd)
        }
        startActivity(intent)
    }

    private fun ekraniGuncelle(kalanMs: Long) {
        val kalanSaniye = (kalanMs / 1000).toInt()
        val toplamSaniye = TOPLAM_DAKIKA * 60
        val gecenSaniye = (toplamSaniye - kalanSaniye).coerceIn(0, toplamSaniye)

        binding.kalanSure.text = if (kalanSaniye == 0) {
            getString(R.string.yikama_bitti)
        } else {
            String.format("%02d:%02d", kalanSaniye / 60, kalanSaniye % 60)
        }
        binding.ilerlemeHalkasi.progress = gecenSaniye * 100 / toplamSaniye

        val gecenDakika = gecenSaniye / 60
        adimiGoster(binding.adim1, 1, R.string.adim_yikama, 0, YIKAMA_BITIS, gecenDakika)
        adimiGoster(binding.adim2, 2, R.string.adim_durulama, YIKAMA_BITIS, DURULAMA_BITIS, gecenDakika)
        adimiGoster(binding.adim3, 3, R.string.adim_sikma, DURULAMA_BITIS, TOPLAM_DAKIKA, gecenDakika)
    }

    private fun adimiGoster(
        satir: SatirAdimBinding,
        sira: Int,
        adId: Int,
        baslangic: Int,
        bitis: Int,
        gecenDakika: Int,
    ) {
        satir.adimAdi.setText(adId)
        when {
            gecenDakika >= bitis -> {
                satir.adimNumarasi.text = "✓"
                satir.adimNumarasi.backgroundTintList = renk(R.color.bos_zemin)
                satir.adimNumarasi.setTextColor(ContextCompat.getColor(this, R.color.bos_yazi))
                satir.adimAdi.setTypeface(null, android.graphics.Typeface.NORMAL)
                satir.adimDurumu.setText(R.string.tamamlandi)
            }
            gecenDakika >= baslangic -> {
                satir.adimNumarasi.text = sira.toString()
                satir.adimNumarasi.backgroundTintList = renk(R.color.kopuk_mavi)
                satir.adimNumarasi.setTextColor(ContextCompat.getColor(this, R.color.white))
                satir.adimAdi.setTypeface(null, android.graphics.Typeface.BOLD)
                satir.adimDurumu.setText(R.string.su_an)
            }
            else -> {
                satir.adimNumarasi.text = sira.toString()
                satir.adimNumarasi.backgroundTintList = renk(R.color.arka_plan)
                satir.adimNumarasi.setTextColor(ContextCompat.getColor(this, R.color.yazi_ikincil))
                satir.adimAdi.setTypeface(null, android.graphics.Typeface.NORMAL)
                satir.adimDurumu.text = getString(R.string.kalan_dk, bitis - baslangic)
            }
        }
    }

    private fun renk(renkId: Int) = ColorStateList.valueOf(ContextCompat.getColor(this, renkId))
}
