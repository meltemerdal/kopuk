package com.kopuk.app

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.os.CountDownTimer
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.kopuk.app.databinding.ActivityAktifYikamaBinding
import com.kopuk.app.databinding.SatirAdimBinding
import com.kopuk.app.veri.MakineDeposu
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Kullanıcının çalışan yıkamasını gösteren ekran.
 * Kalan süre CountDownTimer ile her saniye güncellenir.
 * SONRA: Süre bitince bildirim (NotificationManager / WorkManager) gönderilecek.
 */
class AktifYikamaActivity : AppCompatActivity() {

    companion object {
        /** Normal program toplam süresi (dakika). */
        private const val TOPLAM_DAKIKA = 45

        /** Adımların bittiği dakikalar: yıkama 0-25, durulama 25-37, sıkma 37-45. */
        private const val YIKAMA_BITIS = 25
        private const val DURULAMA_BITIS = 37

        /**
         * Yıkamanın biteceği an (milisaniye). Ekran kapanıp açılınca süre baştan başlamasın diye
         * burada (uygulama açık kaldığı sürece) saklıyoruz. İlk açılışta 18 dk 24 sn sonrasına ayarlanır.
         * SONRA: Bu bilgi Firestore'dan okunacak.
         */
        private var bitisZamani: Long = 0L
    }

    private lateinit var binding: ActivityAktifYikamaBinding
    private var sayac: CountDownTimer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityAktifYikamaBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.main.sistemCubuklarinaGoreBoslukVer()

        val benimMakinem = MakineDeposu.benimMakinem()
        binding.makineAdi.text = benimMakinem?.ad ?: "Yıkama 03"
        binding.programBilgisi.text = benimMakinem?.program ?: "Normal · 40°C · $TOPLAM_DAKIKA dk"

        if (benimMakinem?.bitisMs != null) {
            bitisZamani = benimMakinem.bitisMs
        } else if (bitisZamani == 0L) {
            bitisZamani = System.currentTimeMillis() + (18 * 60 + 24) * 1000L
        }

        binding.geriButonu.setOnClickListener { finish() }
        binding.anaSayfaButonu.setOnClickListener { finish() }
        binding.arizaButonu.setOnClickListener {
            // Fotoğraflı arıza bildirimi (kamera) ileride eklenecek.
            Toast.makeText(this, R.string.yakinda, Toast.LENGTH_SHORT).show()
        }
        binding.kurutmaButonu.setOnClickListener {
            val intent = Intent(this, RezervasyonActivity::class.java)
            intent.putExtra(RezervasyonActivity.EXTRA_MAKINE_ID, "k01")
            startActivity(intent)
        }
        binding.bildirimAnahtari.setOnCheckedChangeListener { _, acik ->
            val mesaj = if (acik) R.string.bildirim_acik else R.string.bildirim_kapali
            Toast.makeText(this, mesaj, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onStart() {
        super.onStart()
        sayaciBaslat()
    }

    override fun onStop() {
        super.onStop()
        // Ekran görünmüyorken boşuna çalışmasın.
        sayac?.cancel()
    }

    private fun sayaciBaslat() {
        val kalanMs = (bitisZamani - System.currentTimeMillis()).coerceAtLeast(0L)
        val bitis = LocalTime.now().plusSeconds(kalanMs / 1000)
        binding.bitisSaati.text = getString(
            R.string.bitis_saati, bitis.format(DateTimeFormatter.ofPattern("HH:mm"))
        )

        sayac?.cancel()
        sayac = object : CountDownTimer(kalanMs, 1000L) {
            override fun onTick(kalan: Long) = ekraniGuncelle(kalan)
            override fun onFinish() = ekraniGuncelle(0L)
        }.start()
        ekraniGuncelle(kalanMs)
    }

    /** Geri sayım yazısını, halkayı ve adımları kalan süreye göre günceller. */
    private fun ekraniGuncelle(kalanMs: Long) {
        val kalanSaniye = (kalanMs / 1000).toInt()
        val toplamSaniye = TOPLAM_DAKIKA * 60
        val gecenSaniye = toplamSaniye - kalanSaniye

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

    /** Bir adım satırını "bitti / şu an / bekliyor" durumuna göre boyar. */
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
            gecenDakika >= bitis -> { // bitti
                satir.adimNumarasi.text = "✓"
                satir.adimNumarasi.backgroundTintList = renk(R.color.bos_zemin)
                satir.adimNumarasi.setTextColor(ContextCompat.getColor(this, R.color.bos_yazi))
                satir.adimAdi.setTypeface(null, android.graphics.Typeface.NORMAL)
                satir.adimDurumu.setText(R.string.tamamlandi)
            }
            gecenDakika >= baslangic -> { // şu an bu adımda
                satir.adimNumarasi.text = sira.toString()
                satir.adimNumarasi.backgroundTintList = renk(R.color.kopuk_mavi)
                satir.adimNumarasi.setTextColor(ContextCompat.getColor(this, R.color.white))
                satir.adimAdi.setTypeface(null, android.graphics.Typeface.BOLD)
                satir.adimDurumu.setText(R.string.su_an)
            }
            else -> { // henüz başlamadı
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
