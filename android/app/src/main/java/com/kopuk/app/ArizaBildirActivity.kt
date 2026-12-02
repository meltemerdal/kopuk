package com.kopuk.app

import android.graphics.Bitmap
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.google.firebase.auth.FirebaseAuth
import com.kopuk.app.databinding.ActivityArizaBildirBinding
import com.kopuk.app.veri.ArizaDeposu
import com.kopuk.app.veri.MakineDeposu

/**
 * İsteğe bağlı fotoğrafla makine arıza bildirimi yapılan ekran (adım 6.5).
 * Gönderilince `arizaBildirimleri` koleksiyonuna kayıt eklenir ve makine `ARIZALI` olur.
 */
class ArizaBildirActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_CAMASIRHANE_ID = "camasirhane_id"
        const val EXTRA_MAKINE_ID = "makine_id"
        const val EXTRA_MAKINE_ADI = "makine_adi"
    }

    private lateinit var binding: ActivityArizaBildirBinding
    private val auth = FirebaseAuth.getInstance()

    private lateinit var camasirhaneId: String
    private lateinit var makineId: String
    private var seciliFotograf: Bitmap? = null

    private val kameraCekimi = registerForActivityResult(
        ActivityResultContracts.TakePicturePreview(),
    ) { bitmap ->
        if (bitmap != null) {
            seciliFotograf = bitmap
            binding.fotografOnizleme.setImageBitmap(bitmap)
            binding.fotografOnizleme.isVisible = true
            binding.fotografButonu.setText(R.string.ariza_fotograf_degistir)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityArizaBildirBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.main.sistemCubuklarinaGoreBoslukVer()

        camasirhaneId = intent.getStringExtra(EXTRA_CAMASIRHANE_ID)
            ?.takeIf { it.isNotBlank() }
            ?: MakineDeposu.sonCamasirhaneId
        makineId = intent.getStringExtra(EXTRA_MAKINE_ID) ?: "y03"
        val makineAdi = intent.getStringExtra(EXTRA_MAKINE_ADI) ?: makineId

        binding.makineAdi.text = makineAdi
        binding.geriButonu.setOnClickListener { finish() }
        binding.fotografButonu.setOnClickListener { kameraCekimi.launch(null) }
        binding.gonderButonu.setOnClickListener { gonder() }
    }

    private fun gonder() {
        val aciklama = binding.aciklamaGirdisi.text?.toString()?.trim().orEmpty()
        binding.aciklamaKutusu.error =
            if (aciklama.length < 5) getString(R.string.hata_ariza_aciklama) else null
        if (binding.aciklamaKutusu.error != null) return

        val uid = auth.currentUser?.uid
        if (uid == null) {
            Toast.makeText(this, R.string.hata_oturum_yok, Toast.LENGTH_LONG).show()
            return
        }

        if (!internetGerekli()) return
        val fotografUrl = seciliFotograf?.let { ArizaDeposu.fotografiKodla(it) }
        yukleniyor(true)
        ArizaDeposu.arizaBildir(
            camasirhaneId = camasirhaneId,
            makineId = makineId,
            kullaniciId = uid,
            aciklama = aciklama,
            fotografUrl = fotografUrl,
        ).addOnSuccessListener { iptalSayisi ->
            if (isFinishing || isDestroyed) return@addOnSuccessListener
            yukleniyor(false)
            val mesaj = if (iptalSayisi > 0) {
                getString(R.string.ariza_gonderildi_iptalli, iptalSayisi)
            } else {
                getString(R.string.ariza_gonderildi)
            }
            Toast.makeText(this, mesaj, Toast.LENGTH_LONG).show()
            setResult(RESULT_OK) // Rezervasyon ekranından açıldıysa o da kapansın (7.3).
            finish()
        }.addOnFailureListener { hata ->
            if (isFinishing || isDestroyed) return@addOnFailureListener
            yukleniyor(false)
            Toast.makeText(
                this,
                hataMesaji(hata),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun yukleniyor(acik: Boolean) {
        binding.gonderButonu.isEnabled = !acik
        binding.yukleniyor.isVisible = acik
    }
}
