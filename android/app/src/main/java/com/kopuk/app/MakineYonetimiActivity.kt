package com.kopuk.app

import android.os.Bundle
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.kopuk.app.databinding.ActivityMakineYonetimiBinding
import com.kopuk.app.databinding.DialogMakineBinding
import com.kopuk.app.model.Camasirhane
import com.kopuk.app.model.Makine
import com.kopuk.app.model.MakineDurumu
import com.kopuk.app.model.MakineTuru
import com.kopuk.app.qr.QrKodYardimcisi
import com.kopuk.app.veri.MakineDeposu

/**
 * Makine yönetimi (adım 6B.3) — sadece yöneticiler.
 * Yönetici bir çamaşırhane seçer; o çamaşırhanenin makinelerini canlı listeler,
 * yeni makine ekler (ekleme), adını/kapasitesini değiştirir (güncelleme) ve siler (silme).
 */
class MakineYonetimiActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMakineYonetimiBinding

    private var camasirhaneler: List<Camasirhane> = emptyList()
    private var seciliCamasirhane: Camasirhane? = null

    /** Şu an listede görünen makineler (yeni kimlik ve sıra hesaplamak için de kullanılıyor). */
    private var makineler: List<Makine> = emptyList()
    private var dinleyici: ListenerRegistration? = null

    private val adapter = YonetimMakineAdapter(
        qrGoster = { makine -> qrPenceresiniAc(makine) },
        duzenle = { makine -> makinePenceresiniAc(makine) },
        sil = { makine -> silmeOnayiSor(makine) },
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMakineYonetimiBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.main.sistemCubuklarinaGoreBoslukVer()

        binding.makineListesi.adapter = adapter
        binding.geriButonu.setOnClickListener { finish() }
        binding.ekleButonu.setOnClickListener { makinePenceresiniAc(null) }

        // Açılır listeden çamaşırhane seçilince o çamaşırhanenin makinelerini dinle.
        binding.camasirhaneSecimi.setOnItemClickListener { _, _, konum, _ ->
            camasirhaneSec(camasirhaneler[konum])
        }

        camasirhaneleriYukle()
    }

    override fun onStart() {
        super.onStart()
        seciliCamasirhane?.let { dinlemeyiBaslat(it.id) }
    }

    override fun onStop() {
        super.onStop()
        // Ekran görünmüyorken Firestore'u boşuna dinleme.
        dinleyici?.remove()
        dinleyici = null
    }

    private fun camasirhaneleriYukle() {
        binding.yukleniyor.isVisible = true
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
                camasirhaneSec(liste.first())
            }
            .addOnFailureListener { hata -> hatayiGoster(hata) }
    }

    private fun camasirhaneSec(camasirhane: Camasirhane) {
        seciliCamasirhane = camasirhane
        // false: metni değiştirirken açılır listeyi yeniden filtreleme.
        binding.camasirhaneSecimi.setText(camasirhane.ad.ifBlank { camasirhane.id }, false)
        binding.ekleButonu.isEnabled = true
        dinlemeyiBaslat(camasirhane.id)
    }

    private fun dinlemeyiBaslat(camasirhaneId: String) {
        dinleyici?.remove()
        binding.yukleniyor.isVisible = true
        dinleyici = MakineDeposu.yonetimIcinDinle(
            camasirhaneId = camasirhaneId,
            guncellendi = { liste ->
                if (isFinishing || isDestroyed) return@yonetimIcinDinle
                makineler = liste
                adapter.listeyiGuncelle(liste)
                binding.yukleniyor.isVisible = false
                binding.bosListeYazisi.bosDurumMetni(R.string.camasirhanede_makine_yok)
                binding.bosListeYazisi.isVisible = liste.isEmpty()
            },
            hataOldu = { hata ->
                if (isFinishing || isDestroyed) return@yonetimIcinDinle
                hatayiGoster(hata)
            },
        )
    }

    /** Makinenin QR kodunu ekranda gösterir (sunumda başka telefondan okutmak veya test için, 7.3). */
    private fun qrPenceresiniAc(makine: Makine) {
        val camasirhane = seciliCamasirhane ?: return
        val uri = QrKodYardimcisi.qrIcerigiOlustur(camasirhane.id, makine.id)
        val bitmap = QrKodYardimcisi.qrBitmapUret(camasirhane.id, makine.id, boyutPx = 640)

        val bosluk = (20 * resources.displayMetrics.density).toInt()
        val kutu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(bosluk, bosluk, bosluk, bosluk / 2)
        }
        val gorsel = ImageView(this).apply {
            setImageBitmap(bitmap)
            adjustViewBounds = true
            contentDescription = getString(R.string.qr_kodu_goster)
        }
        val etiket = TextView(this).apply {
            text = uri
            gravity = Gravity.CENTER
            textSize = 13f
            setPadding(0, bosluk / 2, 0, 0)
        }
        kutu.addView(gorsel)
        kutu.addView(etiket)

        MaterialAlertDialogBuilder(this)
            .setTitle("${camasirhane.ad.ifBlank { camasirhane.id }} · ${makine.ad}")
            .setView(kutu)
            .setPositiveButton(R.string.kapat, null)
            .show()
    }

    /** [makine] null ise "Makine ekle", değilse "Makineyi düzenle" penceresi. */
    private fun makinePenceresiniAc(makine: Makine?) {
        val camasirhane = seciliCamasirhane ?: return
        val p = DialogMakineBinding.inflate(layoutInflater)
        val duzenleme = makine != null

        if (makine != null) {
            p.adGirdisi.setText(makine.ad)
            p.kapasiteGirdisi.setText(makine.kapasiteKg.toString())
            p.turSecimi.check(if (makine.tur == MakineTuru.KURUTMA) R.id.turKurutma else R.id.turYikama)
            // Tür değişmez: belge kimliğinin harfi (y/k) türe göre verildi.
            p.turYikama.isEnabled = false
            p.turKurutma.isEnabled = false
            p.turIpucu.isVisible = true
        } else {
            p.kapasiteGirdisi.setText("8")
        }

        val pencere = MaterialAlertDialogBuilder(this)
            .setTitle(if (duzenleme) R.string.makineyi_duzenle else R.string.makine_ekle)
            .setView(p.root)
            .setNegativeButton(R.string.vazgec, null)
            .setPositiveButton(R.string.kaydet, null) // Tıklamayı aşağıda kendimiz yönetiyoruz.
            .show()

        // Kaydet'e basınca form hatalıysa pencere kapanmasın diye dinleyiciyi sonradan bağlıyoruz.
        pencere.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val ad = p.adGirdisi.text?.toString()?.trim().orEmpty()
            val kapasite = p.kapasiteGirdisi.text?.toString()?.toIntOrNull()
            p.adKutusu.error = if (ad.isEmpty()) getString(R.string.hata_makine_adi) else null
            p.kapasiteKutusu.error =
                if (kapasite == null || kapasite !in 1..30) getString(R.string.hata_kapasite) else null
            if (p.adKutusu.error != null || p.kapasiteKutusu.error != null || kapasite == null) {
                return@setOnClickListener
            }

            if (!internetGerekli()) return@setOnClickListener
            it.isEnabled = false // İki kez basılmasın.
            if (makine == null) {
                val tur = if (p.turSecimi.checkedButtonId == R.id.turKurutma) MakineTuru.KURUTMA else MakineTuru.YIKAMA
                MakineDeposu.makineEkle(camasirhane.id, makineler, ad, tur, kapasite)
                    .addOnSuccessListener { yeniId ->
                        Toast.makeText(this, getString(R.string.makine_eklendi, "$ad ($yeniId)"), Toast.LENGTH_SHORT).show()
                        pencere.dismiss()
                    }
                    .addOnFailureListener { hata ->
                        it.isEnabled = true
                        hatayiGoster(hata)
                    }
            } else {
                MakineDeposu.makineGuncelle(camasirhane.id, makine.id, ad, kapasite)
                    .addOnSuccessListener {
                        Toast.makeText(this, R.string.makine_guncellendi, Toast.LENGTH_SHORT).show()
                        pencere.dismiss()
                    }
                    .addOnFailureListener { hata ->
                        it.isEnabled = true
                        hatayiGoster(hata)
                    }
            }
        }
    }

    private fun silmeOnayiSor(makine: Makine) {
        val camasirhane = seciliCamasirhane ?: return
        // Biri şu an çamaşır yıkıyorsa makineyi silmeyelim.
        if (makine.durum == MakineDurumu.DOLU || makine.durum == MakineDurumu.SENIN) {
            Toast.makeText(this, R.string.makine_kullanimda_silinemez, Toast.LENGTH_LONG).show()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.makine_sil_baslik, makine.ad))
            .setMessage(R.string.makine_sil_mesaj)
            .setNegativeButton(R.string.vazgec, null)
            .setPositiveButton(R.string.sil) { _, _ ->
                if (!internetGerekli()) return@setPositiveButton
                MakineDeposu.makineSil(camasirhane.id, makine.id)
                    .addOnSuccessListener {
                        Toast.makeText(this, R.string.makine_silindi, Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener { hata -> hatayiGoster(hata) }
            }
            .show()
    }

    private fun hatayiGoster(hata: Exception) {
        if (isFinishing || isDestroyed) return
        binding.yukleniyor.isVisible = false
        // Güvenlik kuralı isteği reddettiyse (yönetici değilse) anlaşılır mesaj göster.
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
