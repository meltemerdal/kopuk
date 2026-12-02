package com.kopuk.app

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.journeyapps.barcodescanner.ScanContract
import com.kopuk.app.databinding.ActivityGirisBinding
import com.kopuk.app.qr.QrKodYardimcisi

/**
 * Uygulamanın açılış ekranı.
 * E-posta ve şifreyi Firebase Authentication ile doğrular (adım 2.3),
 * doğruysa ana sayfaya geçer.
 */
class GirisActivity : AppCompatActivity() {

    // ViewBinding: XML'deki her id'li görünüme binding.<id> ile ulaşırız (findViewById gerekmez).
    private lateinit var binding: ActivityGirisBinding

    private val auth = FirebaseAuth.getInstance()

    private val qrTarayici = registerForActivityResult(ScanContract()) { sonuc ->
        val icerik = sonuc.contents ?: return@registerForActivityResult
        val bilgi = QrKodYardimcisi.qrCozumle(icerik)
        if (bilgi == null) {
            Toast.makeText(this, R.string.qr_gecersiz, Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(
                this,
                getString(R.string.qr_giris_sonrasi_mesaj, bilgi.camasirhaneId, bilgi.makineId),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Adım 7.2: açılış ekranı (lacivert zeminde logo). super.onCreate'ten önce çağrılmalı.
        installSplashScreen()
        super.onCreate(savedInstanceState)

        // Adım 2.4: Firebase oturumu telefonda saklar. Kullanıcı daha önce giriş yapmış
        // ve çıkış yapmamışsa giriş ekranını hiç göstermeden ana sayfaya geç.
        if (auth.currentUser != null) {
            anaSayfayaGec()
            return
        }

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
            qrTarayici.launch(
                QrKodYardimcisi.taramaAyarlari(getString(R.string.qr_tarama_genel_ipucu)),
            )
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

        // Firebase Authentication ile e-posta/şifre doğrulaması (adım 2.3).
        yukleniyor(true)
        auth.signInWithEmailAndPassword(eposta, sifre)
            .addOnSuccessListener {
                yukleniyor(false)
                anaSayfayaGec()
            }
            .addOnFailureListener { hata ->
                yukleniyor(false)
                hatayiGoster(hata)
            }
    }

    /** Firebase'den gelen giriş hatasını Türkçe mesaja çevirir. */
    private fun hatayiGoster(hata: Exception) {
        when (hata) {
            // Yanlış şifre ya da hatalı e-posta. Firebase güvenlik için çoğu zaman
            // ikisini ayırt etmez, bu yüzden tek mesaj gösteriyoruz.
            is FirebaseAuthInvalidCredentialsException ->
                binding.sifreKutusu.error = getString(R.string.hata_giris_bilgileri)
            // Bu e-postayla hesap yok (ya da hesap devre dışı bırakılmış).
            is FirebaseAuthInvalidUserException ->
                binding.epostaKutusu.error = getString(R.string.hata_hesap_yok)
            is FirebaseTooManyRequestsException ->
                Toast.makeText(this, R.string.hata_cok_deneme, Toast.LENGTH_LONG).show()
            is FirebaseNetworkException ->
                Toast.makeText(this, R.string.hata_internet, Toast.LENGTH_LONG).show()
            else ->
                Toast.makeText(this, hataMesaji(hata), Toast.LENGTH_LONG).show()
        }
    }

    private fun anaSayfayaGec() {
        startActivity(Intent(this, MainActivity::class.java))
        finish() // Geri tuşuna basınca giriş ekranına dönülmesin.
    }

    /** İstek sürerken butonu kilitle ve yükleniyor çubuğunu göster. */
    private fun yukleniyor(acik: Boolean) {
        binding.girisButonu.isEnabled = !acik
        binding.yukleniyor.isVisible = acik
    }
}
