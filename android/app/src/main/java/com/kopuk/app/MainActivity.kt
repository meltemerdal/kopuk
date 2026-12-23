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
import com.kopuk.app.veri.RezervasyonDeposu
import com.kopuk.app.bildirim.ArizaIptalBildirici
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
    private var arizaIptalDinleyici: ListenerRegistration? = null
    private var aktifCamasirhaneId: String? = null

    /** Firestore'dan ilk makine listesi geldi mi? Gelene kadar "yükleniyor" gösterilir (7.1). */
    private var ilkVeriGeldi = false

    /** Dinleme hata verdiyse (ör. yetki, bağlantı) boş durum kartında bunu göster. */
    private var dinlemeHatasi = false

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
            val ilkAktif = MakineDeposu.benimMakinem()
            if (ilkAktif != null) aktifEkraniniAc(ilkAktif)
            else startActivity(Intent(this, AktifYikamaActivity::class.java))
        }
        binding.bildirimButonu.setOnClickListener { yakinda() }
        binding.camasirhaneAdi.setOnClickListener { camasirhaneSeciciAc() }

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
        arizaIptalDinleyici?.remove()
        arizaIptalDinleyici = null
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

        // 7.3: Rezervasyonum makine arızalandığı için iptal edildiyse uygulama açıkken hemen haber ver.
        arizaIptalDinleyici?.remove()
        arizaIptalDinleyici = RezervasyonDeposu.arizaIptalleriniDinle(uid) { iptaller ->
            if (!isFinishing && !isDestroyed) ArizaIptalBildirici.isle(this, iptaller)
        }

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

    /** Üstteki blok başlığına tıklanınca Firestore'daki çamaşırhaneler arasında geçiş yaptırır (7.3). */
    private fun camasirhaneSeciciAc() {
        val uid = auth.currentUser?.uid ?: return
        MakineDeposu.camasirhaneleriGetir()
            .addOnSuccessListener { liste ->
                if (isFinishing || isDestroyed) return@addOnSuccessListener
                if (liste.isEmpty()) {
                    Toast.makeText(this, R.string.camasirhane_yok, Toast.LENGTH_SHORT).show()
                    return@addOnSuccessListener
                }
                val adlar = liste.map { it.ad.ifBlank { it.id } }.toTypedArray()
                val seciliIndeks = liste.indexOfFirst { it.id == aktifCamasirhaneId }.coerceAtLeast(0)
                MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.camasirhane_sec_baslik)
                    .setSingleChoiceItems(adlar, seciliIndeks) { pencere, indeks ->
                        val secilen = liste[indeks]
                        aktifCamasirhaneId = secilen.id
                        binding.camasirhaneAdi.text = secilen.ad.ifBlank { secilen.id }
                        ilkVeriGeldi = false
                        dinlemeHatasi = false
                        binding.canliDurum.setText(R.string.canli_yukleniyor)
                        listeyiGoster()
                        makineleriDinle(secilen.id, uid)
                        pencere.dismiss()
                    }
                    .setNegativeButton(R.string.vazgec, null)
                    .show()
            }
            .addOnFailureListener { hata ->
                if (isFinishing || isDestroyed) return@addOnFailureListener
                Toast.makeText(this, hataMesaji(hata), Toast.LENGTH_LONG).show()
            }
    }

    private fun makineleriDinle(camasirhaneId: String, uid: String) {
        makineDinleyici?.remove()
        makineDinleyici = MakineDeposu.makineleriDinle(
            camasirhaneId = camasirhaneId,
            aktifKullaniciId = uid,
            guncellendi = { makineler ->
                if (isFinishing || isDestroyed) return@makineleriDinle
                ilkVeriGeldi = true
                dinlemeHatasi = false
                ozetiGoster()
                listeyiGoster()
                binding.canliDurum.text = if (!internetVarMi()) {
                    // Firestore önbellekteki son veriyi gösteriyor; canlı değil.
                    getString(R.string.canli_cevrimdisi)
                } else if (makineler.isEmpty()) {
                    getString(R.string.makine_listesi_bos)
                } else {
                    val saat = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
                    getString(R.string.canli_saat, saat)
                }
            },
            hataOldu = { hata ->
                if (isFinishing || isDestroyed) return@makineleriDinle
                binding.canliDurum.setText(R.string.canli_hata)
                ilkVeriGeldi = true
                dinlemeHatasi = true
                listeyiGoster()
                Toast.makeText(
                    this,
                    hataMesaji(hata),
                    Toast.LENGTH_LONG,
                ).show()
            },
        )
    }

    /** Üstteki aktif yıkama kartı ve boş makine sayıları. */
    private fun ozetiGoster() {
        val aktifMakineler = MakineDeposu.benimMakinelerim()
        val benimMakinem = aktifMakineler.firstOrNull()
        binding.aktifYikamaKarti.isVisible = benimMakinem != null
        if (benimMakinem != null) {
            binding.aktifMakineAdi.text = if (aktifMakineler.size > 1) {
                getString(R.string.aktif_coklu_ek, benimMakinem.ad, aktifMakineler.size - 1)
            } else {
                benimMakinem.ad
            }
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
        val liste = MakineDeposu.makineleriGetir(tur)
        adapter.listeyiGuncelle(liste)
        bosDurumuGoster(liste.isEmpty(), tur)
    }

    /**
     * Adım 7.1 — liste altındaki durumlar: ilk veri gelene kadar yükleniyor; liste boşsa nedenine
     * göre kart (internet yok / hata / blokta makine yok / seçili filtrede makine yok).
     */
    private fun bosDurumuGoster(listeBos: Boolean, tur: MakineTuru?) {
        binding.makineYukleniyor.isVisible = !ilkVeriGeldi
        binding.makineBosDurumKarti.isVisible = ilkVeriGeldi && listeBos
        if (!binding.makineBosDurumKarti.isVisible) return

        val hicMakineYok = MakineDeposu.makineleriGetir().isEmpty()
        val (ikon, baslik, aciklama) = when {
            hicMakineYok && !internetVarMi() ->
                Triple(R.drawable.ic_uyari, R.string.internet_yok_baslik, R.string.internet_yok_aciklama)
            hicMakineYok && dinlemeHatasi ->
                Triple(R.drawable.ic_uyari, R.string.makine_yuklenemedi_baslik, R.string.makine_yuklenemedi_aciklama)
            hicMakineYok ->
                Triple(R.drawable.ic_camasir, R.string.makine_listesi_bos, R.string.makine_listesi_bos_aciklama)
            tur == MakineTuru.KURUTMA ->
                Triple(R.drawable.ic_kurutma, R.string.filtre_kurutma_bos, R.string.filtre_bos_aciklama)
            else ->
                Triple(R.drawable.ic_camasir, R.string.filtre_yikama_bos, R.string.filtre_bos_aciklama)
        }
        binding.makineBosDurumIkon.setImageResource(ikon)
        binding.makineBosDurumBaslik.setText(baslik)
        binding.makineBosDurumAciklama.setText(aciklama)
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
                aktifEkraniniAc(makine)
            else -> rezervasyonEkraniniAc(makine)
        }
    }

    /** Tıklanan aktif yıkama veya kurutma makinesini doğrudan kendi süresiyle açar. */
    private fun aktifEkraniniAc(makine: Makine) {
        val intent = Intent(this, AktifYikamaActivity::class.java).apply {
            putExtra(AktifYikamaActivity.EXTRA_CAMASIRHANE_ID, aktifCamasirhaneId ?: MakineDeposu.sonCamasirhaneId)
            putExtra(AktifYikamaActivity.EXTRA_MAKINE_ID, makine.id)
            putExtra(AktifYikamaActivity.EXTRA_MAKINE_ADI, makine.ad)
            putExtra(AktifYikamaActivity.EXTRA_PROGRAM, makine.program)
            putExtra(AktifYikamaActivity.EXTRA_BASLANGIC_MS, makine.baslangicMs ?: 0L)
            putExtra(AktifYikamaActivity.EXTRA_BITIS_MS, makine.bitisMs ?: 0L)
        }
        startActivity(intent)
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
                if (!internetGerekli()) return@setPositiveButton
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
                            hataMesaji(hata)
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
