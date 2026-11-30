package com.kopuk.app

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.firestore.FirebaseFirestoreException
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.recyclerview.widget.GridLayoutManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.ListenerRegistration
import com.kopuk.app.databinding.ActivityMainBinding
import com.kopuk.app.model.Makine
import com.kopuk.app.model.MakineDurumu
import com.kopuk.app.model.MakineTuru
import com.kopuk.app.veri.KullaniciDeposu
import com.kopuk.app.veri.MakineDeposu
import com.kopuk.app.veri.YoneticiDeposu
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Ana sayfa: kullanıcının bloğundaki çamaşırhane makinelerini Firestore'dan canlı listeler (adım 3.3 + 3.4)
 * ve varsa aktif yıkama kartını gösterir.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val auth = FirebaseAuth.getInstance()
    private var makineDinleyici: ListenerRegistration? = null
    private var aktifCamasirhaneId: String? = null

    /**
     * Giriş yapan yönetici mi? (adım 6B.6) Yönetici makineleri görür ama rezervasyon yapamaz;
     * makineye tıklayınca bilgi kartı açılır, sekmeler yönetici ekranlarına gider.
     * null = henüz kontrol edilmedi.
     */
    private var yonetici: Boolean? = null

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
        ozetiGoster()
    }

    /**
     * Firestore'da bir şey değişmese de zaman akıyor: kalan süreler azalıyor, "Bitti" olan makine
     * 10 dk sonra "Alınmadı" oluyor (6.7). Bu yüzden ekran açıkken listeyi 30 sn'de bir yeniden çiziyoruz.
     */
    private val zamanlayici = Handler(Looper.getMainLooper())
    private val yenile = object : Runnable {
        override fun run() {
            ozetiGoster()
            listeyiGoster()
            zamanlayici.postDelayed(this, 30_000L)
        }
    }

    override fun onStart() {
        super.onStart()
        canliDinlemeyiBaslat()
        zamanlayici.postDelayed(yenile, 30_000L)
    }

    override fun onResume() {
        super.onResume()
        binding.altMenu.selectedItemId = R.id.menu_ana_sayfa
    }

    override fun onStop() {
        super.onStop()
        zamanlayici.removeCallbacks(yenile)
        // Ekran arka plana geçince Firestore dinleyicisini kapat (boşa okuma ve sızıntı olmasın).
        makineDinleyici?.remove()
        makineDinleyici = null
    }

    /** Kullanıcının profilindeki bloka göre çamaşırhanesini bulur ve makineleri canlı dinler. */
    private fun canliDinlemeyiBaslat() {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            val intent = Intent(this, GirisActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
            return
        }

        binding.canliDurum.setText(R.string.canli_yukleniyor)

        // Rolü bir kez öğren (6B.6). Sonuç gelene kadar makineye tıklanırsa öğrenci gibi davranılmasın diye
        // makineTiklandi() null durumunu da kontrol ediyor.
        if (yonetici == null) {
            YoneticiDeposu.yoneticiMi(uid).addOnSuccessListener { yonetici = it }
        }

        // Blok daha önce çözüldüyse tekrar profil sorgusu atmadan doğrudan dinlemeye başla.
        val mevcutId = aktifCamasirhaneId
        if (mevcutId != null) {
            makineleriDinle(mevcutId, uid)
            return
        }

        KullaniciDeposu.profilGetir(uid)
            .addOnSuccessListener { kullanici ->
                if (isFinishing || isDestroyed) return@addOnSuccessListener
                val blok = kullanici?.blok.orEmpty().ifBlank { "A Blok" }
                val camasirhaneId = MakineDeposu.camasirhaneId(blok)
                aktifCamasirhaneId = camasirhaneId

                if (kullanici != null && kullanici.kat > 0) {
                    binding.camasirhaneAdi.text = getString(R.string.konum_gosterim, blok, kullanici.kat)
                }
                camasirhaneBasliginiYukle(camasirhaneId)
                makineleriDinle(camasirhaneId, uid)
            }
            .addOnFailureListener {
                if (isFinishing || isDestroyed) return@addOnFailureListener
                // Profil okunamazsa varsayılan çamaşırhaneden devam et.
                val varsayilanId = "a-blok"
                aktifCamasirhaneId = varsayilanId
                camasirhaneBasliginiYukle(varsayilanId)
                makineleriDinle(varsayilanId, uid)
            }
    }

    private fun camasirhaneBasliginiYukle(camasirhaneId: String) {
        MakineDeposu.camasirhaneGetir(camasirhaneId)
            .addOnSuccessListener { camasirhane ->
                if (isFinishing || isDestroyed) return@addOnSuccessListener
                if (camasirhane != null && camasirhane.ad.isNotBlank()) {
                    binding.camasirhaneAdi.text = camasirhane.ad
                }
            }
    }

    private fun makineleriDinle(camasirhaneId: String, uid: String) {
        makineDinleyici?.remove()
        makineDinleyici = MakineDeposu.makineleriDinle(
            camasirhaneId = camasirhaneId,
            aktifKullaniciId = uid,
            guncellendi = { makineler ->
                if (isFinishing || isDestroyed) return@makineleriDinle
                ozetiGoster()
                listeyiGoster()
                binding.canliDurum.text = if (makineler.isEmpty()) {
                    getString(R.string.makine_listesi_bos)
                } else {
                    val saat = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
                    getString(R.string.canli_saat, saat)
                }
            },
            hataOldu = { hata ->
                if (isFinishing || isDestroyed) return@makineleriDinle
                binding.canliDurum.setText(R.string.canli_hata)
                Toast.makeText(
                    this,
                    getString(R.string.hata_bilinmeyen, hata.localizedMessage),
                    Toast.LENGTH_LONG,
                ).show()
            },
        )
    }

    /** Üstteki aktif yıkama kartı ve boş makine sayıları. */
    private fun ozetiGoster() {
        val benimMakinem = MakineDeposu.benimMakinem()
        binding.aktifYikamaKarti.isVisible = benimMakinem != null
        if (benimMakinem != null) {
            binding.aktifMakineAdi.text = benimMakinem.ad
            binding.aktifKalanSure.text = getString(
                R.string.kalan_dk,
                Makine.kalanDakikaHesapla(benimMakinem.durum, benimMakinem.bitisMs),
            )
            binding.aktifProgram.text = getString(
                R.string.aktif_alt_bilgi,
                benimMakinem.program ?: "Normal · 40°C",
            )
            binding.aktifIlerleme.progress = benimMakinem.ilerlemeYuzdesi()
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
        // Rol henüz öğrenilmediyse (ilk birkaç milisaniye) hiçbir şey yapma.
        val rol = yonetici ?: return

        // Yönetici: rezervasyon yok, makinenin bilgi kartı (6B.6).
        if (rol) {
            MakineBilgiKarti.goster(this, makine, aktifCamasirhaneId ?: MakineDeposu.sonCamasirhaneId)
            return
        }

        // Adım 6.7: sahibi 10 dk içinde çamaşırını almadıysa, öğrenci makineyi boşaltabilir.
        if (makine.durum == MakineDurumu.DOLU && makine.unutulduMu()) {
            unutulanMakinePenceresi(makine)
            return
        }

        when (makine.durum) {
            MakineDurumu.ARIZALI ->
                Toast.makeText(this, R.string.arizali_makine_secilemez, Toast.LENGTH_SHORT).show()
            MakineDurumu.SENIN ->
                startActivity(Intent(this, AktifYikamaActivity::class.java))
            else -> rezervasyonEkraniniAc(makine)
        }
    }

    private fun rezervasyonEkraniniAc(makine: Makine) {
        // Hangi makine ve çamaşırhane seçildiğini rezervasyon ekranına "extra" olarak gönderiyoruz.
        val intent = Intent(this, RezervasyonActivity::class.java)
        intent.putExtra(RezervasyonActivity.EXTRA_MAKINE_ID, makine.id)
        intent.putExtra(RezervasyonActivity.EXTRA_MAKINE_ADI, makine.ad)
        intent.putExtra(
            RezervasyonActivity.EXTRA_CAMASIRHANE_ID,
            aktifCamasirhaneId ?: MakineDeposu.sonCamasirhaneId,
        )
        startActivity(intent)
    }

    /**
     * Adım 6.7 — unutulan çamaşır: makine bitişten 10 dk sonra hâlâ DOLU ise öğrenciye
     * "Çamaşırları çıkardım, boşalt" seçeneği sunulur. Güvenlik kuralı da 10 dk dolmadan
     * başkasının boşaltmasına izin vermez (firebase/firestore.rules).
     */
    private fun unutulanMakinePenceresi(makine: Makine) {
        val camasirhaneId = aktifCamasirhaneId ?: MakineDeposu.sonCamasirhaneId
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.unutulan_baslik, makine.ad))
            .setMessage(getString(R.string.unutulan_mesaj, makine.bitistenBeriDakika()))
            .setNeutralButton(R.string.vazgec, null)
            .setNegativeButton(R.string.unutulan_rezervasyon) { _, _ -> rezervasyonEkraniniAc(makine) }
            .setPositiveButton(R.string.unutulan_bosalt) { _, _ ->
                MakineDeposu.makineyiBosalt(camasirhaneId, makine.id)
                    .addOnSuccessListener {
                        Toast.makeText(this, getString(R.string.unutulan_bosaltildi, makine.ad), Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener { hata ->
                        // Kural reddettiyse büyük ihtimalle 10 dk henüz dolmamış (telefon saati ileri olabilir).
                        val mesaj = if (hata is FirebaseFirestoreException &&
                            hata.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                        ) {
                            getString(R.string.unutulan_henuz_degil)
                        } else {
                            getString(R.string.hata_bilinmeyen, hata.localizedMessage)
                        }
                        Toast.makeText(this, mesaj, Toast.LENGTH_LONG).show()
                    }
            }
            .show()
    }

    private fun altMenuyuKur() {
        binding.altMenu.setOnItemSelectedListener { sekme ->
            when (sekme.itemId) {
                R.id.menu_ana_sayfa -> true
                R.id.menu_rezervasyon -> {
                    if (yonetici == true) {
                        // Yönetici: çamaşırhanedeki tüm rezervasyonlar (6B.7).
                        startActivity(Intent(this, YoneticiRezervasyonlarActivity::class.java))
                    } else {
                        // Rezervasyonlarım ekranını aç (adım 4.4).
                        startActivity(Intent(this, RezervasyonlarimActivity::class.java))
                    }
                    false // Sekme seçili kalmasın, ana sayfada kalıyoruz.
                }
                R.id.menu_aktif -> {
                    if (yonetici == true) {
                        // Yönetici: şu an çalışan makineler (6B.8).
                        startActivity(Intent(this, YoneticiAktifActivity::class.java))
                    } else {
                        startActivity(Intent(this, AktifYikamaActivity::class.java))
                    }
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
