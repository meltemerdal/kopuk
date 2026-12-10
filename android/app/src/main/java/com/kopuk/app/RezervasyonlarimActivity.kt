package com.kopuk.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.ListenerRegistration
import com.journeyapps.barcodescanner.ScanContract
import com.kopuk.app.bildirim.BildirimPlanlayici
import com.kopuk.app.bildirim.BildirimYardimcisi
import com.kopuk.app.databinding.ActivityRezervasyonlarimBinding
import com.kopuk.app.model.Rezervasyon
import com.kopuk.app.qr.QrKodYardimcisi
import com.kopuk.app.veri.MakineMusaitDegilException
import com.kopuk.app.veri.QrEslesmiyorException
import com.kopuk.app.veri.RezervasyonDeposu
import com.kopuk.app.veri.RezervasyonSuresiDolduException

/**
 * Kullanıcının rezervasyonlarını canlı listeleyen, QR ile makine başlatma (adım 5.3 + 6.1),
 * iptal/silme (4.5) ve saat değiştirme/güncelleme (4.6) imkânı sunan ekran.
 */
class RezervasyonlarimActivity : AppCompatActivity() {

    companion object {
        private const val KEY_HEDEF_ID = "hedef_id"
        private const val KEY_HEDEF_CAMASIRHANE = "hedef_camasirhane"
        private const val KEY_HEDEF_MAKINE_ID = "hedef_makine_id"
        private const val KEY_HEDEF_MAKINE_ADI = "hedef_makine_adi"
        private const val KEY_HEDEF_PROGRAM = "hedef_program"
        private const val KEY_HEDEF_SURE = "hedef_sure"
        private const val KEY_HEDEF_BASLANGIC = "hedef_baslangic"
    }

    private lateinit var binding: ActivityRezervasyonlarimBinding
    private val auth = FirebaseAuth.getInstance()
    private var dinleyici: ListenerRegistration? = null

    /** QR okutulurken başlatılacak hedef rezervasyon (Activity yeniden oluşursa state'ten kurtarılır). */
    private var baslatilacakRezervasyon: Rezervasyon? = null

    private val bildirimIzniIste = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* İzin verilmezse bildirim sessizce atlanır; akışı kesmeyiz. */ }

    private val qrTarayici = registerForActivityResult(ScanContract()) { sonuc ->
        val icerik = sonuc.contents ?: return@registerForActivityResult
        val hedef = baslatilacakRezervasyon ?: return@registerForActivityResult
        qrSonucunuIsle(hedef, icerik)
    }

    private val adapter = RezervasyonAdapter(
        qrBaslatTiklandi = { rezervasyon -> qrIleBaslat(rezervasyon) },
        saatDegistirTiklandi = { rezervasyon -> saatiDegistir(rezervasyon) },
        iptalTiklandi = { rezervasyon -> iptalOnayiSor(rezervasyon) },
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityRezervasyonlarimBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.main.sistemCubuklarinaGoreBoslukVer()

        if (savedInstanceState != null) {
            val hedefId = savedInstanceState.getString(KEY_HEDEF_ID)
            val uid = auth.currentUser?.uid
            if (hedefId != null && uid != null) {
                baslatilacakRezervasyon = Rezervasyon(
                    id = hedefId,
                    kullaniciId = uid,
                    camasirhaneId = savedInstanceState.getString(KEY_HEDEF_CAMASIRHANE).orEmpty(),
                    makineId = savedInstanceState.getString(KEY_HEDEF_MAKINE_ID).orEmpty(),
                    makineAdi = savedInstanceState.getString(KEY_HEDEF_MAKINE_ADI).orEmpty(),
                    program = savedInstanceState.getString(KEY_HEDEF_PROGRAM).orEmpty(),
                    sureDakika = savedInstanceState.getInt(KEY_HEDEF_SURE, 45),
                    baslangicMs = savedInstanceState.getLong(KEY_HEDEF_BASLANGIC, 0L),
                )
            }
        }

        binding.geriButonu.setOnClickListener { finish() }
        binding.rezervasyonListesi.layoutManager = LinearLayoutManager(this)
        binding.rezervasyonListesi.adapter = adapter
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        baslatilacakRezervasyon?.let { h ->
            outState.putString(KEY_HEDEF_ID, h.id)
            outState.putString(KEY_HEDEF_CAMASIRHANE, h.camasirhaneId)
            outState.putString(KEY_HEDEF_MAKINE_ID, h.makineId)
            outState.putString(KEY_HEDEF_MAKINE_ADI, h.makineAdi)
            outState.putString(KEY_HEDEF_PROGRAM, h.program)
            outState.putInt(KEY_HEDEF_SURE, h.sureDakika)
            outState.putLong(KEY_HEDEF_BASLANGIC, h.baslangicMs)
        }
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
                // İnternet yoksa ve önbellek boşsa "rezervasyonun yok" demek yanıltıcı olur (7.1).
                val internetVar = internetVarMi()
                binding.bosDurumBaslik.setText(
                    if (internetVar) R.string.rezervasyon_yok_baslik else R.string.internet_yok_baslik,
                )
                binding.bosDurumAciklama.setText(
                    if (internetVar) R.string.rezervasyon_yok_aciklama else R.string.internet_yok_aciklama,
                )
                binding.bosDurumKarti.isVisible = liste.isEmpty()
                binding.rezervasyonListesi.isVisible = liste.isNotEmpty()
                adapter.listeyiGuncelle(liste)
            },
            hataOldu = { hata ->
                if (isFinishing || isDestroyed) return@kullaniciRezervasyonlariniDinle
                binding.yukleniyor.isVisible = false
                Toast.makeText(
                    this,
                    hataMesaji(hata),
                    Toast.LENGTH_LONG,
                ).show()
            },
        )
    }

    /** Adım 5.3 + 6.1: Makine üzerindeki QR kodu okutmak için dikey kamera tarayıcısını açar. */
    private fun qrIleBaslat(rezervasyon: Rezervasyon) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !BildirimYardimcisi.izniVarMi(this)) {
            bildirimIzniIste.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        baslatilacakRezervasyon = rezervasyon
        qrTarayici.launch(
            QrKodYardimcisi.taramaAyarlari(
                getString(R.string.qr_tarama_ipucu, rezervasyon.makineAdi),
            ),
        )
    }

    private fun qrSonucunuIsle(hedef: Rezervasyon, hamQr: String) {
        val qrBilgisi = QrKodYardimcisi.qrCozumle(hamQr)
        if (qrBilgisi == null) {
            Toast.makeText(this, R.string.qr_gecersiz, Toast.LENGTH_LONG).show()
            return
        }
        val uid = auth.currentUser?.uid ?: return
        if (!internetGerekli()) return

        RezervasyonDeposu.qrIleMakineyiBaslat(
            rezervasyon = hedef,
            qrCamasirhaneId = qrBilgisi.camasirhaneId,
            qrMakineId = qrBilgisi.makineId,
            aktifKullaniciId = uid,
        ).addOnSuccessListener { bitisMs ->
            if (isFinishing || isDestroyed) return@addOnSuccessListener
            baslatilacakRezervasyon = null
            // Adım 5.2 + 6.4: 5 dk kala, bitti ve 10 dk sonra unutulan çamaşır bildirimlerini planla.
            BildirimPlanlayici.yikamaBildirimleriniPlanla(this, hedef.makineAdi, bitisMs)
            Toast.makeText(
                this,
                getString(R.string.qr_makine_baslatildi, hedef.makineAdi),
                Toast.LENGTH_SHORT,
            ).show()
            startActivity(Intent(this, AktifYikamaActivity::class.java))
            finish()
        }.addOnFailureListener { hata ->
            if (isFinishing || isDestroyed) return@addOnFailureListener
            val mesaj = when {
                hata is QrEslesmiyorException || hata.cause is QrEslesmiyorException ->
                    getString(R.string.qr_yanlis_makine, hedef.makineAdi)
                hata is MakineMusaitDegilException || hata.cause is MakineMusaitDegilException ->
                    getString(R.string.qr_makine_musait_degil)
                hata is RezervasyonSuresiDolduException || hata.cause is RezervasyonSuresiDolduException ->
                    getString(R.string.rezervasyon_15dk_doldu)
                else ->
                    hataMesaji(hata)
            }
            Toast.makeText(this, mesaj, Toast.LENGTH_LONG).show()
        }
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
                if (!internetGerekli()) return@setPositiveButton
                RezervasyonDeposu.rezervasyonIptalEt(rezervasyon.id)
                    .addOnSuccessListener {
                        if (isFinishing || isDestroyed) return@addOnSuccessListener
                        Toast.makeText(this, R.string.rezervasyon_iptal_edildi, Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener { hata ->
                        if (isFinishing || isDestroyed) return@addOnFailureListener
                        Toast.makeText(
                            this,
                            hataMesaji(hata),
                            Toast.LENGTH_LONG,
                        ).show()
                    }
            }
            .show()
    }
}
