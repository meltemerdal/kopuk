package com.kopuk.app

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.kopuk.app.databinding.ActivityYoneticiPaneliBinding
import com.kopuk.app.databinding.SatirPanelKartiBinding
import com.kopuk.app.veri.YoneticiDeposu

/**
 * Yönetici paneli ana ekranı (adım 6B.2).
 * Sadece yöneticilere açılır; buradan makine yönetimi (6B.3), arıza bildirimleri (6B.4)
 * ve çamaşırhane yönetimi (6B.5) ekranlarına gidilir.
 */
class YoneticiPaneliActivity : AppCompatActivity() {

    private lateinit var binding: ActivityYoneticiPaneliBinding
    private val auth = FirebaseAuth.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityYoneticiPaneliBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.main.sistemCubuklarinaGoreBoslukVer()

        binding.geriButonu.setOnClickListener { finish() }

        // Üç menü kartı aynı düzeni (satir_panel_karti.xml) kullanıyor; sadece içerikleri farklı.
        kartiDoldur(binding.kartMakineler, R.drawable.ic_camasir, R.string.panel_makineler, R.string.panel_makineler_aciklama)
        kartiDoldur(binding.kartArizalar, R.drawable.ic_uyari, R.string.panel_arizalar, R.string.panel_arizalar_aciklama)
        kartiDoldur(binding.kartCamasirhaneler, R.drawable.ic_ev, R.string.panel_camasirhaneler, R.string.panel_camasirhaneler_aciklama)

        binding.kartMakineler.root.setOnClickListener {
            startActivity(Intent(this, MakineYonetimiActivity::class.java)) // 6B.3
        }
        binding.kartArizalar.root.setOnClickListener {
            startActivity(Intent(this, ArizaYonetimiActivity::class.java)) // 6B.4
        }
        // Çamaşırhane yönetimi sıradaki adımda (6B.5) bağlanacak.
        binding.kartCamasirhaneler.root.setOnClickListener { yakinda() }

        yetkiyiKontrolEt()
    }

    private fun kartiDoldur(
        kart: SatirPanelKartiBinding,
        @DrawableRes ikon: Int,
        @StringRes baslik: Int,
        @StringRes aciklama: Int,
    ) {
        kart.kartIkonu.setImageResource(ikon)
        kart.kartBasligi.setText(baslik)
        kart.kartAciklamasi.setText(aciklama)
    }

    /**
     * Bu ekrana yönetici olmayan biri gelirse kapat.
     * (Butonu sadece yöneticilere gösteriyoruz ama ikinci bir güvence olarak burada da bakıyoruz.
     * Asıl koruma yine Firestore güvenlik kurallarında.)
     */
    private fun yetkiyiKontrolEt() {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            finish()
            return
        }
        YoneticiDeposu.yoneticiMi(uid).addOnSuccessListener { yonetici ->
            if (!yonetici && !isFinishing) {
                Toast.makeText(this, R.string.yetki_yok, Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }

    private fun yakinda() {
        Toast.makeText(this, R.string.yakinda, Toast.LENGTH_SHORT).show()
    }
}
