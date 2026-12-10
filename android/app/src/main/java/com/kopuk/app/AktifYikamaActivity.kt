package com.kopuk.app

import android.Manifest
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.auth.FirebaseAuth
import com.kopuk.app.bildirim.BildirimPlanlayici
import com.kopuk.app.bildirim.BildirimYardimcisi
import com.kopuk.app.databinding.ActivityAktifYikamaBinding
import com.kopuk.app.databinding.SatirAdimBinding
import com.kopuk.app.model.MakineTuru
import com.kopuk.app.veri.MakineDeposu
import com.kopuk.app.veri.RezervasyonDeposu
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Kullanıcının çalışan yıkama veya kurutma makinesini gösteren ekran.
 * - Geri sayım CountDownTimer ile güncellenir (hem yıkama hem kurutma makinelerini destekler).
 * - Bildirim anahtarı WorkManager üzerinden 5 dk kala, bitti ve 10 dk unutulan çamaşır
 *   hatırlatmalarını planlar (adım 5.1, 5.2, 6.4).
 * - Yıkama makinesi bitince boş kurutma makinesi ayırma önerisi sunar (adım 6.3).
 * - Arıza bildir butonu fotoğraflı arıza bildirim ekranını açar (adım 6.5).
 */
class AktifYikamaActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_CAMASIRHANE_ID = "camasirhane_id"
        const val EXTRA_MAKINE_ID = "makine_id"
        const val EXTRA_MAKINE_ADI = "makine_adi"
        const val EXTRA_PROGRAM = "program"
        const val EXTRA_BASLANGIC_MS = "baslangic_ms"
        const val EXTRA_BITIS_MS = "bitis_ms"

        private const val VARSAYILAN_DAKIKA = 45
        private var bitisZamani: Long = 0L
    }

    private lateinit var binding: ActivityAktifYikamaBinding
    private var sayac: CountDownTimer? = null
    private var aktifCamasirhaneId: String = "a-blok"
    private var aktifMakineId: String = "y03"
    private var aktifMakineAdi: String = "Yıkama 03"
    private var kurutmaMi: Boolean = false
    private var toplamDakika: Int = VARSAYILAN_DAKIKA
    private var kurutmaOnerisiGosterildi: Boolean = false
    private var gercekYikamaVar: Boolean = false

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

        binding.geriButonu.setOnClickListener { finish() }
        binding.anaSayfaButonu.setOnClickListener { finish() }

        // QR ile yeni başlatılan makine doğrudan Intent'ten gelir (önbellek henüz yenilenmeden açıldığı için).
        val intentMakineId = intent.getStringExtra(EXTRA_MAKINE_ID)
        val benimMakinem = MakineDeposu.benimMakinem()

        if (intentMakineId != null) {
            gercekYikamaVar = true
            aktifCamasirhaneId = intent.getStringExtra(EXTRA_CAMASIRHANE_ID)
                ?.takeIf { it.isNotBlank() }
                ?: MakineDeposu.sonCamasirhaneId
            aktifMakineId = intentMakineId
            aktifMakineAdi = intent.getStringExtra(EXTRA_MAKINE_ADI) ?: intentMakineId
            kurutmaMi = intentMakineId.startsWith("k", ignoreCase = true)
            val baslangicMs = intent.getLongExtra(EXTRA_BASLANGIC_MS, 0L)
            val gelenBitisMs = intent.getLongExtra(EXTRA_BITIS_MS, 0L)
            bitisZamani = if (gelenBitisMs > 0L) gelenBitisMs else System.currentTimeMillis() + VARSAYILAN_DAKIKA * 60_000L
            toplamDakika = if (baslangicMs > 0L && gelenBitisMs > baslangicMs) {
                ((gelenBitisMs - baslangicMs) / 60_000L).toInt().coerceAtLeast(1)
            } else {
                VARSAYILAN_DAKIKA
            }
            binding.makineAdi.text = aktifMakineAdi
            binding.programBilgisi.text = intent.getStringExtra(EXTRA_PROGRAM) ?: "Normal · $toplamDakika dk"
        } else if (benimMakinem != null) {
            gercekYikamaVar = true
            aktifCamasirhaneId = MakineDeposu.sonCamasirhaneId
            aktifMakineId = benimMakinem.id
            aktifMakineAdi = benimMakinem.ad
            kurutmaMi = benimMakinem.tur == MakineTuru.KURUTMA || benimMakinem.id.startsWith("k", ignoreCase = true)
            val baslangicMs = benimMakinem.baslangicMs
            val gelenBitisMs = benimMakinem.bitisMs
            bitisZamani = gelenBitisMs ?: (System.currentTimeMillis() + VARSAYILAN_DAKIKA * 60_000L)
            toplamDakika = if (baslangicMs != null && gelenBitisMs != null && gelenBitisMs > baslangicMs) {
                ((gelenBitisMs - baslangicMs) / 60_000L).toInt().coerceAtLeast(1)
            } else {
                VARSAYILAN_DAKIKA
            }
            binding.makineAdi.text = aktifMakineAdi
            binding.programBilgisi.text = benimMakinem.program ?: "Normal · 40°C · $toplamDakika dk"
        } else {
            gercekYikamaVar = false
            bosDurumuGoster()
            return
        }

        // Kurutma makinesindeyken tekrar "Kurutma ayır" butonu gösterme.
        binding.kurutmaButonu.visibility = if (kurutmaMi) View.GONE else View.VISIBLE

        // Adım 6.5: Fotoğraflı arıza bildirimi ekranını aç.
        binding.arizaButonu.setOnClickListener {
            val intent = Intent(this, ArizaBildirActivity::class.java).apply {
                putExtra(ArizaBildirActivity.EXTRA_CAMASIRHANE_ID, aktifCamasirhaneId)
                putExtra(ArizaBildirActivity.EXTRA_MAKINE_ID, aktifMakineId)
                putExtra(ArizaBildirActivity.EXTRA_MAKINE_ADI, aktifMakineAdi)
            }
            startActivity(intent)
        }

        // Adım 6.3: İlk boş kurutma makinesini ayırmak için rezervasyon ekranını aç.
        binding.kurutmaButonu.setOnClickListener { bosKurutmaAyir() }

        // Adım 6.6: Yıkama/kurutma bitince makineyi boşalt ve rezervasyonu tamamla.
        binding.camasirlariAldimButonu.setOnClickListener { yikamayiTamamla() }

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
        if (gercekYikamaVar) sayaciBaslat()
    }

    /** Çalışan yıkama yokken: geri sayım, adımlar, bildirim ve arıza/kurutma butonları gizlenir. */
    private fun bosDurumuGoster() {
        binding.makineAdi.setText(R.string.aktif_yikama)
        binding.yikamaIcerigi.visibility = View.GONE
        binding.bosDurum.visibility = View.VISIBLE
        binding.arizaButonu.visibility = View.INVISIBLE
        binding.kurutmaButonu.visibility = View.GONE
        binding.camasirlariAldimButonu.visibility = View.GONE
        binding.rezervasyonlarimButonu.setOnClickListener {
            startActivity(Intent(this, RezervasyonlarimActivity::class.java))
            finish()
        }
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
                if (!kurutmaMi) kurutmaZinciriOner()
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
            putExtra(RezervasyonActivity.EXTRA_CAMASIRHANE_ID, aktifCamasirhaneId)
            putExtra(RezervasyonActivity.EXTRA_MAKINE_ID, hedefId)
            putExtra(RezervasyonActivity.EXTRA_MAKINE_ADI, hedefAd)
        }
        startActivity(intent)
    }

    /**
     * Adım 6.6: makineyi BOS, rezervasyonu TAMAMLANDI yapar; bekleyen hatırlatma bildirimlerini
     * (5 dk kala / bitti / unutulan çamaşır) iptal eder ve ekranı kapatır.
     */
    private fun yikamayiTamamla() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        if (!internetGerekli()) return
        binding.camasirlariAldimButonu.isEnabled = false
        RezervasyonDeposu.yikamayiTamamla(aktifCamasirhaneId, aktifMakineId, uid)
            .addOnSuccessListener {
                BildirimPlanlayici.yikamaBildirimleriniIptalEt(this)
                bitisZamani = 0L
                Toast.makeText(this, getString(R.string.yikama_tamamlandi, aktifMakineAdi), Toast.LENGTH_SHORT).show()
                finish()
            }
            .addOnFailureListener { hata ->
                binding.camasirlariAldimButonu.isEnabled = true
                Toast.makeText(this, hataMesaji(hata), Toast.LENGTH_LONG).show()
            }
    }

    private fun ekraniGuncelle(kalanMs: Long) {
        val kalanSaniye = (kalanMs / 1000).toInt()
        val toplamSaniye = (toplamDakika * 60).coerceAtLeast(60)
        val gecenSaniye = (toplamSaniye - kalanSaniye).coerceIn(0, toplamSaniye)

        binding.kalanSure.text = if (kalanSaniye == 0) {
            getString(R.string.yikama_bitti)
        } else {
            String.format("%02d:%02d", kalanSaniye / 60, kalanSaniye % 60)
        }
        binding.camasirlariAldimButonu.visibility =
            if (kalanSaniye == 0 && gercekYikamaVar) View.VISIBLE else View.GONE
        binding.ilerlemeHalkasi.progress = gecenSaniye * 100 / toplamSaniye

        val gecenDakika = gecenSaniye / 60
        val adim1Bitis = (toplamDakika * 55) / 100
        val adim2Bitis = (toplamDakika * 82) / 100
        if (kurutmaMi) {
            adimiGoster(binding.adim1, 1, R.string.adim_isitma, 0, adim1Bitis, gecenDakika)
            adimiGoster(binding.adim2, 2, R.string.adim_kurutma, adim1Bitis, adim2Bitis, gecenDakika)
            adimiGoster(binding.adim3, 3, R.string.adim_sogutma, adim2Bitis, toplamDakika, gecenDakika)
        } else {
            adimiGoster(binding.adim1, 1, R.string.adim_yikama, 0, adim1Bitis, gecenDakika)
            adimiGoster(binding.adim2, 2, R.string.adim_durulama, adim1Bitis, adim2Bitis, gecenDakika)
            adimiGoster(binding.adim3, 3, R.string.adim_sikma, adim2Bitis, toplamDakika, gecenDakika)
        }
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
                satir.adimDurumu.text = getString(R.string.kalan_dk, (bitis - baslangic).coerceAtLeast(1))
            }
        }
    }

    private fun renk(renkId: Int) = ColorStateList.valueOf(ContextCompat.getColor(this, renkId))
}
