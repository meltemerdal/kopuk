package com.kopuk.app

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.auth.FirebaseAuth
import com.kopuk.app.databinding.ActivityProfilBinding
import com.kopuk.app.model.Kullanici
import com.kopuk.app.veri.KullaniciDeposu
import com.kopuk.app.veri.YoneticiDeposu

/**
 * Profil ekranı (adım 2.5).
 * Giriş yapmış kullanıcının bilgilerini Firestore'daki "kullanicilar/{uid}" belgesinden okur
 * ve çıkış yapmayı sağlar.
 */
class ProfilActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProfilBinding
    private val auth = FirebaseAuth.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityProfilBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.main.sistemCubuklarinaGoreBoslukVer()

        binding.geriButonu.setOnClickListener { finish() }
        binding.cikisButonu.setOnClickListener { cikisOnayiSor() }

        profiliYukle()
        yoneticiRozetiniGoster()
    }

    /**
     * Kullanıcı yöneticiyse adının altında "Yönetici" rozetini (6B.1)
     * ve "Yönetici paneli" butonunu (6B.2) göster.
     */
    private fun yoneticiRozetiniGoster() {
        val uid = auth.currentUser?.uid ?: return
        YoneticiDeposu.yoneticiMi(uid).addOnSuccessListener { yonetici ->
            if (isFinishing || isDestroyed) return@addOnSuccessListener
            binding.yoneticiRozeti.isVisible = yonetici
            binding.yoneticiPaneliButonu.isVisible = yonetici
        }
        binding.yoneticiPaneliButonu.setOnClickListener {
            startActivity(Intent(this, YoneticiPaneliActivity::class.java))
        }
    }

    private fun profiliYukle() {
        // Oturum yoksa (normalde olmaz) giriş ekranına dön.
        val uid = auth.currentUser?.uid ?: return girisEkraninaDon()

        KullaniciDeposu.profilGetir(uid)
            .addOnSuccessListener { kullanici ->
                binding.yukleniyor.isVisible = false
                if (kullanici == null) {
                    // 2.2'den önce açılmış deneme hesaplarında profil belgesi yok.
                    Toast.makeText(this, R.string.hata_profil_yok, Toast.LENGTH_LONG).show()
                    binding.eposta.text = auth.currentUser?.email
                    binding.profilIcerigi.isVisible = true
                } else {
                    profiliGoster(kullanici)
                }
            }
            .addOnFailureListener { hata ->
                binding.yukleniyor.isVisible = false
                Toast.makeText(this, getString(R.string.hata_bilinmeyen, hata.localizedMessage), Toast.LENGTH_LONG).show()
            }
    }

    private fun profiliGoster(k: Kullanici) {
        binding.basHarfler.text = basHarfler(k.ad)
        binding.adSoyad.text = k.ad
        binding.kullaniciAdi.text = getString(R.string.kullanici_adi_gosterim, k.kullaniciAdi)
        binding.eposta.text = k.eposta
        binding.konum.text = getString(R.string.konum_gosterim, k.blok, k.kat)
        binding.profilIcerigi.isVisible = true
    }

    /** "Meltem Erdal" → "ME". Tek kelimeyse ilk harf. */
    private fun basHarfler(ad: String): String =
        ad.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }

    /** Yanlışlıkla basılmasın diye önce onay iste. */
    private fun cikisOnayiSor() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.cikis_onay_baslik)
            .setMessage(R.string.cikis_onay_mesaj)
            .setNegativeButton(R.string.vazgec, null)
            .setPositiveButton(R.string.cikis_yap) { _, _ ->
                auth.signOut()
                girisEkraninaDon()
            }
            .show()
    }

    private fun girisEkraninaDon() {
        val intent = Intent(this, GirisActivity::class.java)
        // Açık olan tüm ekranları kapat: geri tuşuyla ana sayfaya dönülemesin.
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }
}
