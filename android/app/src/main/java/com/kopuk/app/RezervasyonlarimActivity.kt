package com.kopuk.app

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.ListenerRegistration
import com.kopuk.app.databinding.ActivityRezervasyonlarimBinding
import com.kopuk.app.model.Rezervasyon
import com.kopuk.app.veri.RezervasyonDeposu

/**
 * Kullanıcının rezervasyonlarını canlı listeleyen, iptal (silme) ve saat değiştirme (güncelleme)
 * imkânı sunan ekran (adım 4.4, 4.5, 4.6).
 */
class RezervasyonlarimActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRezervasyonlarimBinding
    private val auth = FirebaseAuth.getInstance()
    private var dinleyici: ListenerRegistration? = null

    private val adapter = RezervasyonAdapter(
        saatDegistirTiklandi = { rezervasyon -> saatiDegistir(rezervasyon) },
        iptalTiklandi = { rezervasyon -> iptalOnayiSor(rezervasyon) },
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityRezervasyonlarimBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.main.sistemCubuklarinaGoreBoslukVer()

        binding.geriButonu.setOnClickListener { finish() }
        binding.rezervasyonListesi.layoutManager = LinearLayoutManager(this)
        binding.rezervasyonListesi.adapter = adapter
    }

    override fun onStart() {
        super.onStart()
        rezervasyonlariDinle()
    }

    override fun onStop() {
        super.onStop()
        dinleyici?.remove()
        dinleyici = null
    }

    private fun rezervasyonlariDinle() {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            finish()
            return
        }

        binding.yukleniyor.isVisible = true
        dinleyici?.remove()
        dinleyici = RezervasyonDeposu.kullaniciRezervasyonlariniDinle(
            kullaniciId = uid,
            guncellendi = { liste ->
                if (isFinishing || isDestroyed) return@kullaniciRezervasyonlariniDinle
                binding.yukleniyor.isVisible = false
                binding.bosDurumKarti.isVisible = liste.isEmpty()
                binding.rezervasyonListesi.isVisible = liste.isNotEmpty()
                adapter.listeyiGuncelle(liste)
            },
            hataOldu = { hata ->
                if (isFinishing || isDestroyed) return@kullaniciRezervasyonlariniDinle
                binding.yukleniyor.isVisible = false
                Toast.makeText(
                    this,
                    getString(R.string.hata_bilinmeyen, hata.localizedMessage),
                    Toast.LENGTH_LONG,
                ).show()
            },
        )
    }

    /** Adım 4.6: Rezervasyon ekranını güncelleme modunda açar. */
    private fun saatiDegistir(rezervasyon: Rezervasyon) {
        val intent = Intent(this, RezervasyonActivity::class.java).apply {
            putExtra(RezervasyonActivity.EXTRA_CAMASIRHANE_ID, rezervasyon.camasirhaneId)
            putExtra(RezervasyonActivity.EXTRA_MAKINE_ID, rezervasyon.makineId)
            putExtra(RezervasyonActivity.EXTRA_MAKINE_ADI, rezervasyon.makineAdi)
            putExtra(RezervasyonActivity.EXTRA_DUZENLENECEK_ID, rezervasyon.id)
            putExtra(RezervasyonActivity.EXTRA_ESKI_PROGRAM, rezervasyon.program)
            putExtra(RezervasyonActivity.EXTRA_ESKI_BASLANGIC_MS, rezervasyon.baslangicMs)
        }
        startActivity(intent)
    }

    /** Adım 4.5: Yanlışlıkla iptal edilmesin diye onay penceresi gösterir, onaylanırsa Firestore'dan siler. */
    private fun iptalOnayiSor(rezervasyon: Rezervasyon) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.rezervasyon_iptal_baslik)
            .setMessage(getString(R.string.rezervasyon_iptal_mesaj, rezervasyon.makineAdi))
            .setNegativeButton(R.string.vazgec, null)
            .setPositiveButton(R.string.iptal_et) { _, _ ->
                RezervasyonDeposu.rezervasyonIptalEt(rezervasyon.id)
                    .addOnSuccessListener {
                        if (isFinishing || isDestroyed) return@addOnSuccessListener
                        Toast.makeText(this, R.string.rezervasyon_iptal_edildi, Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener { hata ->
                        if (isFinishing || isDestroyed) return@addOnFailureListener
                        Toast.makeText(
                            this,
                            getString(R.string.hata_bilinmeyen, hata.localizedMessage),
                            Toast.LENGTH_LONG,
                        ).show()
                    }
            }
            .show()
    }
}
