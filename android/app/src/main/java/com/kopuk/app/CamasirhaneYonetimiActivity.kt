package com.kopuk.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.kopuk.app.databinding.ActivityCamasirhaneYonetimiBinding
import com.kopuk.app.databinding.DialogCamasirhaneBinding
import com.kopuk.app.model.Camasirhane
import com.kopuk.app.veri.MakineDeposu

/**
 * Çamaşırhane yönetimi (adım 6B.5) — sadece yöneticiler.
 *
 * Yeni çamaşırhanenin bloğu, kayıt ekranındaki blok listesinden (@array/bloklar) seçilir.
 * Öğrencinin çamaşırhanesi profilindeki bloktan bulunduğu için ("B Blok" → "b-blok"),
 * listede olmayan bir blok adı yazılsaydı o çamaşırhaneyle hiçbir öğrenci eşleşmezdi.
 */
class CamasirhaneYonetimiActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCamasirhaneYonetimiBinding
    private var camasirhaneler: List<Camasirhane> = emptyList()
    private var dinleyici: ListenerRegistration? = null

    private val adapter = CamasirhaneAdapter(
        duzenle = { pencereyiAc(it) },
        sil = { silmeyiDene(it) },
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityCamasirhaneYonetimiBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.main.sistemCubuklarinaGoreBoslukVer()

        binding.camasirhaneListesi.adapter = adapter
        binding.geriButonu.setOnClickListener { finish() }
        binding.ekleButonu.setOnClickListener { pencereyiAc(null) }
        binding.ornekYukleButonu.setOnClickListener { ornekBloklariYukleOnayi() }
    }

    /** A, B ve C Blok çamaşırhaneleri ile eksik makineleri tek tıkla Firestore'a ekler (7.3). */
    private fun ornekBloklariYukleOnayi() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.ornek_bloklari_yukle)
            .setMessage(R.string.ornek_bloklari_yukle_mesaj)
            .setNegativeButton(R.string.vazgec, null)
            .setPositiveButton(R.string.yukle) { _, _ ->
                if (!internetGerekli()) return@setPositiveButton
                binding.ornekYukleButonu.isEnabled = false
                binding.yukleniyor.isVisible = true
                MakineDeposu.ornekBlokVeMakineleriYukle()
                    .addOnSuccessListener { (blokSayisi, makineSayisi) ->
                        if (isFinishing || isDestroyed) return@addOnSuccessListener
                        binding.ornekYukleButonu.isEnabled = true
                        binding.yukleniyor.isVisible = false
                        val mesaj = if (blokSayisi == 0 && makineSayisi == 0) {
                            getString(R.string.ornek_bloklar_zaten_var)
                        } else {
                            getString(R.string.ornek_bloklar_eklendi, blokSayisi, makineSayisi)
                        }
                        Toast.makeText(this, mesaj, Toast.LENGTH_LONG).show()
                    }
                    .addOnFailureListener { hata ->
                        if (isFinishing || isDestroyed) return@addOnFailureListener
                        binding.ornekYukleButonu.isEnabled = true
                        hatayiGoster(hata)
                    }
            }
            .show()
    }

    override fun onStart() {
        super.onStart()
        binding.yukleniyor.isVisible = true
        dinleyici = MakineDeposu.camasirhaneleriDinle(
            guncellendi = { liste ->
                if (isFinishing || isDestroyed) return@camasirhaneleriDinle
                camasirhaneler = liste
                adapter.listeyiGuncelle(liste)
                binding.yukleniyor.isVisible = false
                binding.bosListeYazisi.bosDurumMetni(R.string.camasirhane_yok)
                binding.bosListeYazisi.isVisible = liste.isEmpty()
            },
            hataOldu = { hatayiGoster(it) },
        )
    }

    override fun onStop() {
        super.onStop()
        dinleyici?.remove()
        dinleyici = null
    }

    /** Henüz çamaşırhanesi olmayan bloklar (kayıt ekranındaki listeden). */
    private fun bosBloklar(): List<String> {
        val varOlanlar = camasirhaneler.map { it.id }.toSet()
        return resources.getStringArray(R.array.bloklar)
            .filter { MakineDeposu.camasirhaneId(it) !in varOlanlar }
    }

    /** [camasirhane] null ise "Çamaşırhane ekle", değilse "Çamaşırhaneyi düzenle". */
    private fun pencereyiAc(camasirhane: Camasirhane?) {
        val p = DialogCamasirhaneBinding.inflate(layoutInflater)

        if (camasirhane == null) {
            val bloklar = bosBloklar()
            if (bloklar.isEmpty()) {
                Toast.makeText(this, R.string.tum_bloklarda_var, Toast.LENGTH_LONG).show()
                return
            }
            p.blokSecimi.setSimpleItems(bloklar.toTypedArray())
            // Blok seçilince adı otomatik doldur ("B Blok Çamaşırhanesi"); yönetici isterse değiştirir.
            p.blokSecimi.setOnItemClickListener { _, _, konum, _ ->
                p.adGirdisi.setText(getString(R.string.camasirhane_varsayilan_ad, bloklar[konum]))
            }
            p.konumGirdisi.setText("Zemin kat")
        } else {
            p.blokSecimi.setText(camasirhane.blok, false)
            p.blokKutusu.isEnabled = false
            p.blokKutusu.helperText = getString(R.string.blok_degismez_ipucu)
            p.adGirdisi.setText(camasirhane.ad)
            p.konumGirdisi.setText(camasirhane.konum)
        }

        val pencere = MaterialAlertDialogBuilder(this)
            .setTitle(if (camasirhane == null) R.string.camasirhane_ekle else R.string.camasirhaneyi_duzenle)
            .setView(p.root)
            .setNegativeButton(R.string.vazgec, null)
            .setPositiveButton(R.string.kaydet, null) // Tıklamayı aşağıda kendimiz yönetiyoruz.
            .show()

        // Form hatalıysa pencere kapanmasın diye Kaydet'i sonradan bağlıyoruz.
        pencere.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { buton ->
            val blok = p.blokSecimi.text?.toString().orEmpty()
            val ad = p.adGirdisi.text?.toString()?.trim().orEmpty()
            val konum = p.konumGirdisi.text?.toString()?.trim().orEmpty()
            p.blokKutusu.error = if (blok.isEmpty()) getString(R.string.hata_blok) else null
            p.adKutusu.error = if (ad.isEmpty()) getString(R.string.hata_camasirhane_adi) else null
            p.konumKutusu.error = if (konum.isEmpty()) getString(R.string.hata_konum) else null
            if (p.blokKutusu.error != null || p.adKutusu.error != null || p.konumKutusu.error != null) {
                return@setOnClickListener
            }

            if (!internetGerekli()) return@setOnClickListener
            buton.isEnabled = false
            val basarisiz = { hata: Exception ->
                buton.isEnabled = true
                hatayiGoster(hata)
            }
            if (camasirhane == null) {
                MakineDeposu.camasirhaneEkle(blok, ad, konum)
                    .addOnSuccessListener {
                        Toast.makeText(this, getString(R.string.camasirhane_eklendi, ad), Toast.LENGTH_LONG).show()
                        pencere.dismiss()
                    }
                    .addOnFailureListener { basarisiz(it) }
            } else {
                MakineDeposu.camasirhaneGuncelle(camasirhane.id, ad, konum)
                    .addOnSuccessListener {
                        Toast.makeText(this, R.string.camasirhane_guncellendi, Toast.LENGTH_SHORT).show()
                        pencere.dismiss()
                    }
                    .addOnFailureListener { basarisiz(it) }
            }
        }
    }

    /** İçinde makine olan çamaşırhaneyi silme (makineler sahipsiz kalırdı); boşsa onay iste. */
    private fun silmeyiDene(c: Camasirhane) {
        MakineDeposu.makineSayisi(c.id)
            .addOnSuccessListener { sayi ->
                if (isFinishing || isDestroyed) return@addOnSuccessListener
                if (sayi > 0) {
                    Toast.makeText(this, getString(R.string.camasirhane_makineli_silinemez, sayi), Toast.LENGTH_LONG).show()
                    return@addOnSuccessListener
                }
                MaterialAlertDialogBuilder(this)
                    .setTitle(getString(R.string.camasirhane_sil_baslik, c.ad.ifBlank { c.id }))
                    .setMessage(R.string.camasirhane_sil_mesaj)
                    .setNegativeButton(R.string.vazgec, null)
                    .setPositiveButton(R.string.sil) { _, _ ->
                        if (!internetGerekli()) return@setPositiveButton
                        MakineDeposu.camasirhaneSil(c.id)
                            .addOnSuccessListener {
                                Toast.makeText(this, R.string.camasirhane_silindi, Toast.LENGTH_SHORT).show()
                            }
                            .addOnFailureListener { hatayiGoster(it) }
                    }
                    .show()
            }
            .addOnFailureListener { hatayiGoster(it) }
    }

    private fun hatayiGoster(hata: Exception) {
        if (isFinishing || isDestroyed) return
        binding.yukleniyor.isVisible = false
        val mesaj = if (hata is FirebaseFirestoreException &&
            hata.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        ) {
            getString(R.string.yetki_yok)
        } else {
            hataMesaji(hata)
        }
        Toast.makeText(this, mesaj, Toast.LENGTH_LONG).show()
    }
}
