package com.kopuk.app

import android.os.Bundle
import android.util.Patterns
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.kopuk.app.databinding.ActivityKayitBinding
import com.kopuk.app.model.Kullanici
import com.kopuk.app.veri.KullaniciDeposu

/**
 * Kayıt ekranı (adım 2.1 + 2.2).
 * 1) Formu kontrol eder.
 * 2) Firebase Authentication'da e-posta/şifre ile yeni hesap oluşturur.
 * 3) Ad, kullanıcı adı, e-posta, blok ve kat bilgilerini Firestore'da "kullanicilar/{uid}" belgesine yazar.
 */
class KayitActivity : AppCompatActivity() {

    private lateinit var binding: ActivityKayitBinding

    // Firebase Authentication'a erişim noktası
    private val auth = FirebaseAuth.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityKayitBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.main.sistemCubuklarinaGoreBoslukVer()

        binding.geriButonu.setOnClickListener { finish() }
        binding.kayitButonu.setOnClickListener { kayitOl() }
    }

    /** Girdilerin metnini boşlukları kırparak alır. */
    private fun metin(girdi: android.widget.EditText) = girdi.text?.toString()?.trim().orEmpty()

    private fun kayitOl() {
        val ad = metin(binding.adGirdisi)
        val kullaniciAdi = metin(binding.kullaniciAdiGirdisi)
        val eposta = metin(binding.epostaGirdisi)
        val sifre = binding.sifreGirdisi.text?.toString().orEmpty()
        val sifreTekrar = binding.sifreTekrarGirdisi.text?.toString().orEmpty()
        val blok = binding.blokSecimi.text?.toString().orEmpty()
        val kat = metin(binding.katGirdisi)

        // 1) Form kontrolü: her kutunun hatasını kendi altında göster.
        binding.adKutusu.error = if (ad.isEmpty()) getString(R.string.hata_ad) else null
        binding.kullaniciAdiKutusu.error =
            if (!kullaniciAdi.matches(Regex("[a-z0-9._]{3,20}"))) getString(R.string.hata_kullanici_adi) else null
        binding.epostaKutusu.error =
            if (!Patterns.EMAIL_ADDRESS.matcher(eposta).matches()) getString(R.string.hata_eposta) else null
        binding.sifreKutusu.error =
            if (sifre.length < 6) getString(R.string.hata_sifre_kisa) else null
        binding.sifreTekrarKutusu.error =
            if (sifreTekrar != sifre) getString(R.string.hata_sifre_uyusmuyor) else null
        val katSayi = kat.toIntOrNull()
        binding.blokKutusu.error = if (blok.isEmpty()) getString(R.string.hata_blok) else null
        binding.katKutusu.error =
            if (katSayi == null || katSayi !in -5..50) getString(R.string.hata_kat) else null

        val hataVar = listOf(
            binding.adKutusu, binding.kullaniciAdiKutusu, binding.epostaKutusu, binding.sifreKutusu,
            binding.sifreTekrarKutusu, binding.blokKutusu, binding.katKutusu,
        ).any { it.error != null }
        if (hataVar || katSayi == null) return

        // 2) Firebase Authentication'da hesap oluştur.
        //    İstek internete gittiği için sonucu dinleyicilerle (listener) alıyoruz.
        yukleniyor(true)
        auth.createUserWithEmailAndPassword(eposta, sifre)
            .addOnSuccessListener { sonuc ->
                // 3) Hesap açıldı: profil bilgilerini Firestore'a yaz (adım 2.2).
                val kullanici = Kullanici(
                    ad = ad,
                    kullaniciAdi = kullaniciAdi,
                    eposta = eposta,
                    blok = blok,
                    kat = katSayi,
                )
                val uid = sonuc.user!!.uid
                KullaniciDeposu.profilKaydet(uid, kullanici)
                    .addOnSuccessListener { kayitTamamlandi() }
                    .addOnFailureListener { hata ->
                        // Profil yazılamadıysa yarım kalmış hesabı sil; kullanıcı tekrar deneyebilsin.
                        sonuc.user?.delete()
                        yukleniyor(false)
                        hatayiGoster(hata)
                    }
            }
            .addOnFailureListener { hata ->
                yukleniyor(false)
                hatayiGoster(hata)
            }
    }

    private fun kayitTamamlandi() {
        yukleniyor(false)
        // Firebase yeni hesabı otomatik olarak oturum açmış sayar.
        // Kullanıcı giriş ekranından kendisi giriş yapsın diye bu oturumu kapatıyoruz.
        auth.signOut()
        Toast.makeText(this, R.string.kayit_basarili, Toast.LENGTH_LONG).show()
        girisEkraninaDon()
    }

    /** Firebase'den gelen hatayı kullanıcının anlayacağı Türkçe mesaja çevirir. */
    private fun hatayiGoster(hata: Exception) {
        when (hata) {
            is FirebaseAuthUserCollisionException ->
                binding.epostaKutusu.error = getString(R.string.hata_eposta_kayitli)
            is FirebaseAuthWeakPasswordException ->
                binding.sifreKutusu.error = getString(R.string.hata_sifre_zayif)
            is FirebaseAuthInvalidCredentialsException ->
                binding.epostaKutusu.error = getString(R.string.hata_eposta_gecersiz)
            is FirebaseNetworkException ->
                Toast.makeText(this, R.string.hata_internet, Toast.LENGTH_LONG).show()
            else ->
                Toast.makeText(this, hataMesaji(hata), Toast.LENGTH_LONG).show()
        }
    }

    /** İstek sürerken butonu kilitle ve yükleniyor çubuğunu göster (iki kez basılmasın). */
    private fun yukleniyor(acik: Boolean) {
        binding.kayitButonu.isEnabled = !acik
        binding.yukleniyor.isVisible = acik
    }

    /**
     * Kayıt ekranı giriş ekranının üstünde açıldığı için bu ekranı kapatmak
     * kullanıcıyı giriş ekranına geri götürür.
     */
    private fun girisEkraninaDon() {
        finish()
    }
}
