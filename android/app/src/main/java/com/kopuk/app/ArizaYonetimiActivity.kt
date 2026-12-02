package com.kopuk.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.kopuk.app.databinding.ActivityArizaYonetimiBinding
import com.kopuk.app.model.ArizaBildirimi
import com.kopuk.app.model.ArizaliMakine
import com.kopuk.app.model.Camasirhane
import com.kopuk.app.model.Makine
import com.kopuk.app.veri.ArizaDeposu
import com.kopuk.app.veri.MakineDeposu

/**
 * Arıza yönetimi (adım 6B.4) — sadece yöneticiler.
 *
 * Tüm çamaşırhanelerdeki ARIZALI makineleri ve onlara gelmiş açık bildirimleri canlı listeler.
 * Yönetici "Onarıldı" deyince makine tekrar BOS olur ve bildirimler kapanır.
 *
 * Neden makineler üzerinden listeliyoruz? Bir makine bildirimsiz de arızalı olabilir
 * (ör. konsoldan elle arızalı yapılmışsa); sadece bildirimleri listeleseydik o makine hiç görünmezdi.
 */
class ArizaYonetimiActivity : AppCompatActivity() {

    private lateinit var binding: ActivityArizaYonetimiBinding
    private val auth = FirebaseAuth.getInstance()

    private var camasirhaneler: List<Camasirhane>? = null // null = henüz yüklenmedi

    /** Ekran görünür mü? (onStart–onStop arası). Geç gelen cevaplar kapalı ekranda dinleyici açmasın. */
    private var gorunur = false

    /** Çamaşırhane kimliği → o çamaşırhanedeki arızalı makineler (her çamaşırhane ayrı dinleniyor). */
    private val arizaliMakineler = mutableMapOf<String, List<Makine>>()
    private var acikBildirimler: List<ArizaBildirimi> = emptyList()

    private val dinleyiciler = mutableListOf<ListenerRegistration>()

    private val adapter = ArizaAdapter { arizali -> onarmaOnayiSor(arizali) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityArizaYonetimiBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.main.sistemCubuklarinaGoreBoslukVer()

        binding.arizaListesi.adapter = adapter
        binding.geriButonu.setOnClickListener { finish() }
    }

    override fun onStart() {
        super.onStart()
        gorunur = true
        dinlemeyiBaslat()
    }

    override fun onStop() {
        super.onStop()
        gorunur = false
        // Ekran görünmüyorken Firestore'u boşuna dinleme.
        dinleyiciler.forEach { it.remove() }
        dinleyiciler.clear()
    }

    private fun dinlemeyiBaslat() {
        binding.yukleniyor.isVisible = true

        // 1) Açık bildirimler (tek dinleyici)
        dinleyiciler += ArizaDeposu.acikBildirimleriDinle(
            guncellendi = { liste ->
                acikBildirimler = liste
                listeyiOlustur()
            },
            hataOldu = { hatayiGoster(it) },
        )

        // 2) Her çamaşırhanenin arızalı makineleri (çamaşırhane başına bir dinleyici)
        MakineDeposu.camasirhaneleriGetir()
            .addOnSuccessListener { liste ->
                if (!gorunur || isFinishing || isDestroyed) return@addOnSuccessListener
                camasirhaneler = liste
                listeyiOlustur()
                for (c in liste) {
                    dinleyiciler += MakineDeposu.arizaliMakineleriDinle(
                        camasirhaneId = c.id,
                        guncellendi = { makineler ->
                            arizaliMakineler[c.id] = makineler
                            listeyiOlustur()
                        },
                        hataOldu = { hatayiGoster(it) },
                    )
                }
            }
            .addOnFailureListener { hatayiGoster(it) }
    }

    /** İki kaynaktan (makineler + bildirimler) gelen veriyi birleştirip listeyi çizer. */
    private fun listeyiOlustur() {
        if (isFinishing || isDestroyed) return
        // Çamaşırhaneler gelmeden "arızalı makine yok" demeyelim.
        val camasirhaneListesi = camasirhaneler ?: return
        val satirlar = camasirhaneListesi.flatMap { c ->
            arizaliMakineler[c.id].orEmpty().map { makine ->
                ArizaliMakine(
                    camasirhaneId = c.id,
                    camasirhaneAdi = c.ad.ifBlank { c.id },
                    makine = makine,
                    bildirimler = acikBildirimler.filter {
                        it.camasirhaneId == c.id && it.makineId == makine.id
                    },
                )
            }
        }
        adapter.listeyiGuncelle(satirlar)
        binding.yukleniyor.isVisible = false
        binding.bosListeYazisi.bosDurumMetni(R.string.arizali_makine_yok)
        binding.bosListeYazisi.isVisible = satirlar.isEmpty()
    }

    private fun onarmaOnayiSor(a: ArizaliMakine) {
        val yoneticiId = auth.currentUser?.uid ?: return
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.onar_baslik, a.makine.ad))
            .setMessage(R.string.onar_mesaj)
            .setNegativeButton(R.string.vazgec, null)
            .setPositiveButton(R.string.onarildi) { _, _ ->
                if (!internetGerekli()) return@setPositiveButton
                ArizaDeposu.makineyiOnar(
                    camasirhaneId = a.camasirhaneId,
                    makineId = a.makine.id,
                    bildirimIdleri = a.bildirimler.map { it.id },
                    yoneticiId = yoneticiId,
                )
                    .addOnSuccessListener {
                        // Canlı dinleme sayesinde makine listeden kendiliğinden kalkar.
                        Toast.makeText(this, getString(R.string.makine_onarildi, a.makine.ad), Toast.LENGTH_SHORT).show()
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
