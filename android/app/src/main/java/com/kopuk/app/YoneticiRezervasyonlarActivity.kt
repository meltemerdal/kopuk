package com.kopuk.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.kopuk.app.databinding.ActivityYoneticiRezervasyonlarBinding
import com.kopuk.app.model.Camasirhane
import com.kopuk.app.model.Rezervasyon
import com.kopuk.app.model.RezervasyonDurumu
import com.kopuk.app.veri.KullaniciDeposu
import com.kopuk.app.veri.MakineDeposu
import com.kopuk.app.veri.RezervasyonDeposu
import java.time.LocalDate
import java.time.ZoneId

/**
 * Yöneticinin "Rezervasyonlar" sekmesi (adım 6B.7).
 * Seçilen çamaşırhanedeki tüm öğrencilerin rezervasyonlarını canlı listeler; her satırda
 * makine, gün/saat, program, durum ve rezervasyonu yapan öğrencinin adı var.
 * Yönetici burada rezervasyon yapmaz, iptal etmez; sadece görür.
 */
class YoneticiRezervasyonlarActivity : AppCompatActivity() {

    private lateinit var binding: ActivityYoneticiRezervasyonlarBinding
    private val adapter = YoneticiRezervasyonAdapter()

    private var camasirhaneler: List<Camasirhane> = emptyList()
    private var seciliCamasirhaneId: String? = null
    private var dinleyici: ListenerRegistration? = null

    /** Firestore'dan gelen tüm rezervasyonlar (filtre çipine göre ekranda süzülür). */
    private var tumRezervasyonlar: List<Rezervasyon> = emptyList()

    /** Kullanıcı kimliği → görünen ad. Aynı öğrenci için tekrar tekrar sorgu atmamak için. */
    private val adlar = mutableMapOf<String, String>()
    private val istenenAdlar = mutableSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityYoneticiRezervasyonlarBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.main.sistemCubuklarinaGoreBoslukVer()

        binding.rezervasyonListesi.adapter = adapter
        binding.geriButonu.setOnClickListener { finish() }
        binding.filtreGrubu.setOnCheckedStateChangeListener { _, _ -> listeyiGoster() }
        binding.camasirhaneSecimi.setOnItemClickListener { _, _, konum, _ ->
            camasirhaneSec(camasirhaneler[konum])
        }

        camasirhaneleriYukle()
    }

    override fun onStart() {
        super.onStart()
        seciliCamasirhaneId?.let { dinlemeyiBaslat(it) }
    }

    override fun onStop() {
        super.onStop()
        dinleyici?.remove()
        dinleyici = null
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
                // Varsayılan: ana sayfada görülen çamaşırhane (yöneticinin kendi bloğu), yoksa ilki.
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
        dinleyici = RezervasyonDeposu.camasirhaneRezervasyonlariniDinle(
            camasirhaneId = camasirhaneId,
            guncellendi = { liste ->
                if (isFinishing || isDestroyed) return@camasirhaneRezervasyonlariniDinle
                tumRezervasyonlar = liste
                binding.yukleniyor.isVisible = false
                adlariYukle(liste)
                listeyiGoster()
            },
            hataOldu = { hatayiGoster(it) },
        )
    }

    /**
     * Yaklaşan: bekleyen ya da şu an çalışan, bugün veya sonrası (eskiden en yakına).
     * Geçmiş ve iptal: geri kalanlar (en yeniden eskiye).
     */
    private fun listeyiGoster() {
        val bugunBasi = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val yaklasanMi = { r: Rezervasyon ->
            (r.durum == RezervasyonDurumu.BEKLIYOR || r.durum == RezervasyonDurumu.BASLADI) &&
                r.baslangicMs + r.sureDakika * 60_000L >= bugunBasi
        }
        val yaklasanSecili = binding.filtreGrubu.checkedChipId != R.id.filtreGecmis
        val gosterilecek = if (yaklasanSecili) {
            tumRezervasyonlar.filter(yaklasanMi)
        } else {
            tumRezervasyonlar.filterNot(yaklasanMi).sortedByDescending { it.baslangicMs }
        }
        adapter.listeyiGuncelle(gosterilecek)
        binding.bosListeYazisi.setText(
            if (yaklasanSecili) R.string.yaklasan_rezervasyon_yok else R.string.gecmis_rezervasyon_yok
        )
        binding.bosListeYazisi.isVisible = gosterilecek.isEmpty()
    }

    /** Listede adı henüz bilinmeyen öğrencilerin profilini bir kez okur. */
    private fun adlariYukle(liste: List<Rezervasyon>) {
        val yeniler = liste.map { it.kullaniciId }.filter { it.isNotBlank() && it !in istenenAdlar }.toSet()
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

    private fun hatayiGoster(hata: Exception) {
        if (isFinishing || isDestroyed) return
        binding.yukleniyor.isVisible = false
        val mesaj = if (hata is FirebaseFirestoreException &&
            hata.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        ) {
            getString(R.string.yetki_yok)
        } else {
            getString(R.string.hata_bilinmeyen, hata.localizedMessage)
        }
        Toast.makeText(this, mesaj, Toast.LENGTH_LONG).show()
    }
}
