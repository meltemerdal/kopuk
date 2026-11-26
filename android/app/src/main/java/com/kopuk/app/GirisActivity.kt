package com.kopuk.app

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.kopuk.app.databinding.ActivityGirisBinding

/**
 * Uygulamanın açılış ekranı.
 * ŞİMDİLİK: Alanlar doluysa doğrudan ana sayfaya geçer.
 * SONRA: Firebase Authentication ile gerçek giriş yapılacak.
 */
class GirisActivity : AppCompatActivity() {

    // ViewBinding: XML'deki her id'li görünüme binding.<id> ile ulaşırız (findViewById gerekmez).
    private lateinit var binding: ActivityGirisBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityGirisBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Üst kısım koyu renkli olduğu için durum çubuğu ikonlarını beyaz yap.
        WindowCompat.getInsetsController(window, binding.root).isAppearanceLightStatusBars = false
        binding.main.sistemCubuklarinaGoreBoslukVer(altDahil = false)
        // Beyaz panel gezinme çubuğunun altına kadar uzansın, içerik ise üstünde kalsın.
        // Klavye açıkken (ime) panel klavyenin yüksekliği kadar yukarı itilir,
        // böylece şifre kutusu ve Giriş butonu klavyenin altında kalmaz.
        val panelAltBoslugu = binding.girisPaneli.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.girisPaneli) { v, insets ->
            val gezinmeCubugu = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
            val klavye = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            val alt = maxOf(gezinmeCubugu, klavye)
            v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, panelAltBoslugu + alt)
            insets
        }

        binding.girisButonu.setOnClickListener { girisYap() }

        binding.qrButonu.setOnClickListener {
            // Kamera ile QR okutma bir sonraki adımda eklenecek.
            Toast.makeText(this, R.string.yakinda, Toast.LENGTH_SHORT).show()
        }
        binding.kayitButonu.setOnClickListener {
            startActivity(Intent(this, KayitActivity::class.java))
        }
    }

    private fun girisYap() {
        val eposta = binding.epostaGirdisi.text?.toString()?.trim().orEmpty()
        val sifre = binding.sifreGirdisi.text?.toString().orEmpty()

        // Boş alan kontrolü: hata mesajını kutunun altında göster.
        binding.epostaKutusu.error =
            if (!Patterns.EMAIL_ADDRESS.matcher(eposta).matches()) getString(R.string.hata_eposta) else null
        binding.sifreKutusu.error = if (sifre.isEmpty()) getString(R.string.hata_sifre) else null
        if (binding.epostaKutusu.error != null || sifre.isEmpty()) return

        // ŞİMDİLİK: Kontrol geçince ana sayfaya geçiyor.
        // SONRA (adım 2.3): Firebase Authentication ile e-posta/şifre gerçekten doğrulanacak.
        startActivity(Intent(this, MainActivity::class.java))
        finish() // Geri tuşuna basınca giriş ekranına dönülmesin.
    }
}
