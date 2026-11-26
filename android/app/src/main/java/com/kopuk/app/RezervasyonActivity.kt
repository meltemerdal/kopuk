package com.kopuk.app

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Paint
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.chip.Chip
import com.kopuk.app.databinding.ActivityRezervasyonBinding
import com.kopuk.app.model.MakineTuru
import com.kopuk.app.veri.MakineDeposu

/**
 * Seçilen makine için program, gün ve saat seçilip rezervasyon yapılan ekran.
 * ŞİMDİLİK: Onaylayınca Aktif Yıkama ekranına geçer.
 * SONRA: Rezervasyon Firestore'a kaydedilecek (veri ekleme) ve iptal/güncelleme yapılabilecek.
 */
class RezervasyonActivity : AppCompatActivity() {

    companion object {
        /** Ana sayfadan hangi makinenin seçildiğini taşıyan Intent anahtarı. */
        const val EXTRA_MAKINE_ID = "makine_id"
    }

    private lateinit var binding: ActivityRezervasyonBinding

    /** Seçili saat; null ise henüz saat seçilmemiş. */
    private var seciliSaat: String? = "19:00"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityRezervasyonBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.main.sistemCubuklarinaGoreBoslukVer()

        makineBilgisiniGoster()

        binding.geriButonu.setOnClickListener { finish() }
        binding.programGrubu.setOnCheckedStateChangeListener { _, _ -> ozetiGuncelle() }
        binding.gunGrubu.setOnCheckedStateChangeListener { _, _ -> saatleriOlustur() }
        binding.onaylaButonu.setOnClickListener { onayla() }

        saatleriOlustur()
    }

    private fun makineBilgisiniGoster() {
        val id = intent.getStringExtra(EXTRA_MAKINE_ID) ?: "y02"
        val makine = MakineDeposu.makineBul(id) ?: return

        binding.makineAdi.text = makine.ad
        binding.makineIkonu.setImageResource(
            if (makine.tur == MakineTuru.KURUTMA) R.drawable.ic_kurutma else R.drawable.ic_camasir
        )
        binding.makineIkonu.backgroundTintList = renk(R.color.bos_zemin)
        binding.makineIkonu.imageTintList = renk(R.color.bos_yazi)

        binding.durumRozeti.setText(R.string.durum_bos)
        binding.durumRozeti.backgroundTintList = renk(R.color.bos_zemin)
        binding.durumRozeti.setTextColor(ContextCompat.getColor(this, R.color.bos_yazi))
    }

    /** Seçili güne göre saat çiplerini baştan oluşturur. Dolu saatler pasif ve üstü çizili olur. */
    private fun saatleriOlustur() {
        val doluSaatler = MakineDeposu.doluSaatler(seciliGunIndeksi())
        binding.saatGrubu.removeAllViews()

        for (saat in MakineDeposu.rezervasyonSaatleri) {
            val dolu = saat in doluSaatler
            val cip = layoutInflater.inflate(R.layout.cip_saat, binding.saatGrubu, false) as Chip
            cip.id = View.generateViewId()
            cip.text = saat
            cip.isEnabled = !dolu
            if (dolu) cip.paintFlags = cip.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            cip.isChecked = saat == seciliSaat && !dolu
            cip.setOnCheckedChangeListener { _, secili ->
                if (secili) seciliSaat = saat
                else if (seciliSaat == saat) seciliSaat = null
                ozetiGuncelle()
            }
            binding.saatGrubu.addView(cip)
        }
        // Önceki seçili saat bu günde doluysa seçimi kaldır.
        if (seciliSaat in doluSaatler) seciliSaat = null
        ozetiGuncelle()
    }

    private fun seciliGunIndeksi(): Int = when (binding.gunGrubu.checkedChipId) {
        R.id.gunYarin -> 1
        R.id.gunCuma -> 2
        else -> 0
    }

    private fun seciliGunAdi(): String =
        findViewById<Chip>(binding.gunGrubu.checkedChipId)?.text?.toString().orEmpty()

    private fun seciliProgramAdi(): String =
        findViewById<Chip>(binding.programGrubu.checkedChipId)?.text?.toString().orEmpty()

    /** Alt çubuktaki "Bugün · 19:00 / Normal · 45 dk" özetini günceller. */
    private fun ozetiGuncelle() {
        binding.ozetGunSaat.text = getString(
            R.string.rezervasyon_ozeti,
            seciliGunAdi(),
            seciliSaat ?: getString(R.string.saat_sec),
        )
        binding.ozetProgram.text = seciliProgramAdi()
    }

    private fun onayla() {
        val saat = seciliSaat
        if (saat == null) {
            Toast.makeText(this, R.string.once_saat_sec, Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(
            this,
            getString(R.string.rezervasyon_alindi, seciliGunAdi(), saat),
            Toast.LENGTH_SHORT,
        ).show()
        startActivity(Intent(this, AktifYikamaActivity::class.java))
        finish()
    }

    private fun renk(renkId: Int) = ColorStateList.valueOf(ContextCompat.getColor(this, renkId))
}
