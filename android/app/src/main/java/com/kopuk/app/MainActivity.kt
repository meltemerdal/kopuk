package com.kopuk.app

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.recyclerview.widget.GridLayoutManager
import com.kopuk.app.databinding.ActivityMainBinding
import com.kopuk.app.model.Makine
import com.kopuk.app.model.MakineDurumu
import com.kopuk.app.model.MakineTuru
import com.kopuk.app.veri.MakineDeposu

/**
 * Ana sayfa: çamaşırhanedeki makinelerin listesi ve kullanıcının aktif yıkaması.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    // Karta tıklanınca ne olacağını adaptöre fonksiyon olarak veriyoruz.
    private val adapter = MakineAdapter { makine -> makineTiklandi(makine) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.main.sistemCubuklarinaGoreBoslukVer()

        // 2 sütunlu ızgara
        binding.makineListesi.layoutManager = GridLayoutManager(this, 2)
        binding.makineListesi.adapter = adapter

        // Filtre çipi değişince listeyi yeniden süz.
        binding.filtreGrubu.setOnCheckedStateChangeListener { _, _ -> listeyiGoster() }

        binding.aktifYikamaKarti.setOnClickListener {
            startActivity(Intent(this, AktifYikamaActivity::class.java))
        }
        binding.bildirimButonu.setOnClickListener { yakinda() }
        binding.camasirhaneAdi.setOnClickListener { yakinda() }

        altMenuyuKur()
    }

    override fun onResume() {
        super.onResume()
        // Başka ekrandan dönünce veriler değişmiş olabilir; ekranı tazele.
        binding.altMenu.selectedItemId = R.id.menu_ana_sayfa
        ozetiGoster()
        listeyiGoster()
    }

    /** Üstteki aktif yıkama kartı ve boş makine sayıları. */
    private fun ozetiGoster() {
        val benimMakinem = MakineDeposu.benimMakinem()
        binding.aktifYikamaKarti.isVisible = benimMakinem != null
        if (benimMakinem != null) {
            binding.aktifMakineAdi.text = benimMakinem.ad
            binding.aktifKalanSure.text = getString(R.string.kalan_dk, benimMakinem.kalanDakika)
            binding.aktifProgram.text = getString(R.string.aktif_alt_bilgi, "Normal 40°C")
        }
        binding.bosYikamaSayisi.text = MakineDeposu.bosSayisi(MakineTuru.YIKAMA).toString()
        binding.bosKurutmaSayisi.text = MakineDeposu.bosSayisi(MakineTuru.KURUTMA).toString()
    }

    private fun listeyiGoster() {
        val tur = when (binding.filtreGrubu.checkedChipId) {
            R.id.filtreYikama -> MakineTuru.YIKAMA
            R.id.filtreKurutma -> MakineTuru.KURUTMA
            else -> null // Tümü
        }
        adapter.listeyiGuncelle(MakineDeposu.makineleriGetir(tur))
    }

    private fun makineTiklandi(makine: Makine) {
        when (makine.durum) {
            MakineDurumu.ARIZALI ->
                Toast.makeText(this, R.string.arizali_makine_secilemez, Toast.LENGTH_SHORT).show()
            MakineDurumu.SENIN ->
                startActivity(Intent(this, AktifYikamaActivity::class.java))
            else -> {
                // Hangi makine seçildiğini rezervasyon ekranına "extra" olarak gönderiyoruz.
                val intent = Intent(this, RezervasyonActivity::class.java)
                intent.putExtra(RezervasyonActivity.EXTRA_MAKINE_ID, makine.id)
                startActivity(intent)
            }
        }
    }

    private fun altMenuyuKur() {
        binding.altMenu.setOnItemSelectedListener { sekme ->
            when (sekme.itemId) {
                R.id.menu_ana_sayfa -> true
                R.id.menu_rezervasyon -> {
                    // İlk boş yıkama makinesi için rezervasyon ekranını aç.
                    val bosMakine = MakineDeposu.makineleriGetir(MakineTuru.YIKAMA)
                        .firstOrNull { it.durum == MakineDurumu.BOS }
                    if (bosMakine != null) makineTiklandi(bosMakine)
                    false // Sekme seçili kalmasın, ana sayfada kalıyoruz.
                }
                R.id.menu_aktif -> {
                    startActivity(Intent(this, AktifYikamaActivity::class.java))
                    false
                }
                R.id.menu_profil -> {
                    startActivity(Intent(this, ProfilActivity::class.java))
                    false
                }
                else -> {
                    yakinda()
                    false
                }
            }
        }
    }

    private fun yakinda() {
        Toast.makeText(this, R.string.yakinda, Toast.LENGTH_SHORT).show()
    }
}
