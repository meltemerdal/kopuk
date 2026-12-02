package com.kopuk.app

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.kopuk.app.databinding.ActivityYoneticiAktifBinding
import com.kopuk.app.model.Camasirhane
import com.kopuk.app.model.Makine
import com.kopuk.app.veri.KullaniciDeposu
import com.kopuk.app.veri.MakineDeposu

/**
 * Yöneticinin "Aktif" sekmesi (adım 6B.8).
 * Seçilen çamaşırhanede şu an çalışan (DOLU) makineleri canlı listeler: kim kullanıyor, program,
 * başlangıç → bitiş, kalan süre. Süresi dolduğu halde hâlâ DOLU görünen makineyi yönetici "Boşalt" ile
 * tekrar kullanıma açabilir (yıkama bitince makineyi otomatik boşaltan kod henüz yok — yol haritası 7.3).
 */
class YoneticiAktifActivity : AppCompatActivity() {

    private companion object {
        /** Kalan sürelerin ekranda yenilenme aralığı. */
        const val YENILEME_MS = 30_000L
    }

    private lateinit var binding: ActivityYoneticiAktifBinding
    private val adapter = YoneticiAktifAdapter { makine -> bosaltmaOnayiSor(makine) }

    private var camasirhaneler: List<Camasirhane> = emptyList()
    private var seciliCamasirhaneId: String? = null
    private var dinleyici: ListenerRegistration? = null

    private val adlar = mutableMapOf<String, String>()
    private val istenenAdlar = mutableSetOf<String>()

    /** Firestore değişmese de "kalan süre" akıp gitsin diye listeyi düzenli yeniler. */
    private val zamanlayici = Handler(Looper.getMainLooper())
    private val yenile = object : Runnable {
        override fun run() {
            adapter.sureleriYenile()
            zamanlayici.postDelayed(this, YENILEME_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityYoneticiAktifBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.main.sistemCubuklarinaGoreBoslukVer()

        binding.makineListesi.adapter = adapter
        binding.geriButonu.setOnClickListener { finish() }
        binding.camasirhaneSecimi.setOnItemClickListener { _, _, konum, _ ->
            camasirhaneSec(camasirhaneler[konum])
        }

        camasirhaneleriYukle()
    }

    override fun onStart() {
        super.onStart()
        seciliCamasirhaneId?.let { dinlemeyiBaslat(it) }
        zamanlayici.postDelayed(yenile, YENILEME_MS)
    }

    override fun onStop() {
        super.onStop()
        dinleyici?.remove()
        dinleyici = null
        zamanlayici.removeCallbacks(yenile)
    }

    private fun camasirhaneleriYukle() {
        MakineDeposu.camasirhaneleriGetir()
            .addOnSuccessListener { liste ->
                if (isFinishing || isDestroyed) return@addOnSuccessListener
                camasirhaneler = liste
                if (liste.isEmpty()) {
                    binding.yukleniyor.isVisible = false
                    binding.bosListeYazisi.setText(R.string.camasirhane_yok)
                    binding.bosListeYazisi.isVisible = true
                    return@addOnSuccessListener
                }
                binding.camasirhaneSecimi.setSimpleItems(liste.map { it.ad.ifBlank { it.id } }.toTypedArray())
                val varsayilan = liste.find { it.id == MakineDeposu.sonCamasirhaneId } ?: liste.first()
                camasirhaneSec(varsayilan)
            }
            .addOnFailureListener { hatayiGoster(it) }
    }

    private fun camasirhaneSec(c: Camasirhane) {
        seciliCamasirhaneId = c.id
        binding.camasirhaneSecimi.setText(c.ad.ifBlank { c.id }, false)
        dinlemeyiBaslat(c.id)
    }

    private fun dinlemeyiBaslat(camasirhaneId: String) {
        dinleyici?.remove()
        binding.yukleniyor.isVisible = true
        dinleyici = MakineDeposu.doluMakineleriDinle(
            camasirhaneId = camasirhaneId,
            guncellendi = { liste ->
                if (isFinishing || isDestroyed) return@doluMakineleriDinle
                // Süresi dolanlar en üstte (yöneticinin ilgilenmesi gereken onlar), sonra en erken bitecek olan.
                val sirali = liste.sortedWith(
                    compareBy<Makine>({ (it.bitisMs ?: 0L) > System.currentTimeMillis() }, { it.bitisMs ?: 0L })
                )
                adapter.listeyiGuncelle(sirali)
                adlariYukle(liste)
                binding.yukleniyor.isVisible = false
                binding.bosListeYazisi.bosDurumMetni(R.string.calisan_makine_yok)
                binding.bosListeYazisi.isVisible = liste.isEmpty()
            },
            hataOldu = { hatayiGoster(it) },
        )
    }

    /** Makineyi kullanan öğrencilerin adlarını bir kez okur. */
    private fun adlariYukle(liste: List<Makine>) {
        val yeniler = liste.mapNotNull { it.kullananId }.filter { it.isNotBlank() && it !in istenenAdlar }.toSet()
        for (uid in yeniler) {
            istenenAdlar += uid
            KullaniciDeposu.profilGetir(uid)
                .addOnSuccessListener { k ->
                    adlar[uid] = when {
                        k == null || k.ad.isBlank() -> getString(R.string.bilgi_bilinmeyen_kullanici)
                        k.kullaniciAdi.isBlank() -> k.ad
                        else -> "${k.ad} (@${k.kullaniciAdi})"
                    }
                    if (!isFinishing && !isDestroyed) adapter.adlariGuncelle(adlar.toMap())
                }
                .addOnFailureListener {
                    adlar[uid] = getString(R.string.bilgi_bilinmeyen_kullanici)
                    if (!isFinishing && !isDestroyed) adapter.adlariGuncelle(adlar.toMap())
                }
        }
    }

    private fun bosaltmaOnayiSor(makine: Makine) {
        val camasirhaneId = seciliCamasirhaneId ?: return
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.bosalt_baslik, makine.ad))
            .setMessage(R.string.bosalt_mesaj)
            .setNegativeButton(R.string.vazgec, null)
            .setPositiveButton(R.string.bosalt) { _, _ ->
                if (!internetGerekli()) return@setPositiveButton
                MakineDeposu.makineyiBosalt(camasirhaneId, makine.id)
                    .addOnSuccessListener {
                        // Canlı dinleme sayesinde makine listeden kendiliğinden kalkar.
                        Toast.makeText(this, getString(R.string.makine_bosaltildi, makine.ad), Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener { hatayiGoster(it) }
            }
            .show()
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
