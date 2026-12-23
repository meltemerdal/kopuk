package com.kopuk.app

import android.Manifest
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.auth.FirebaseAuth
import com.kopuk.app.bildirim.BildirimPlanlayici
import com.kopuk.app.bildirim.BildirimYardimcisi
import com.kopuk.app.databinding.ActivityAktifYikamaBinding
import com.kopuk.app.databinding.SatirAdimBinding
import com.kopuk.app.model.Makine
import com.kopuk.app.model.MakineTuru
import com.kopuk.app.veri.MakineDeposu
import com.kopuk.app.veri.RezervasyonDeposu
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/**
 * Kullanıcının çalışan yıkama veya kurutma makinelerini gösteren ekran.
 * - Birden fazla aktif makine varsa sola/sağa kaydırarak veya üst çubuktaki oklarla geçiş yapılır.
 * - Ana sayfadan belirli bir aktif makineye (ör. Kurutma 01) tıklandıysa doğrudan o makine açılır.
 * - Bildirim anahtarı WorkManager üzerinden 5 dk kala, bitti ve 10 dk unutulan çamaşır
 *   hatırlatmalarını planlar (adım 5.1, 5.2, 6.4).
 * - Yıkama makinesi bitince boş kurutma makinesi ayırma önerisi sunar (adım 6.3).
 */
class AktifYikamaActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_CAMASIRHANE_ID = "camasirhane_id"
        const val EXTRA_MAKINE_ID = "makine_id"
        const val EXTRA_MAKINE_ADI = "makine_adi"
        const val EXTRA_PROGRAM = "program"
        const val EXTRA_BASLANGIC_MS = "baslangic_ms"
        const val EXTRA_BITIS_MS = "bitis_ms"

        private const val VARSAYILAN_DAKIKA = 45
        private const val KAYDIRMA_MESAFE_ESIGI = 90f
        private const val KAYDIRMA_HIZ_ESIGI = 120f
    }

    private data class AktifMakineOgesi(
        val camasirhaneId: String,
        val makineId: String,
        val makineAdi: String,
        val kurutmaMi: Boolean,
        val program: String?,
        val baslangicMs: Long?,
        val bitisMs: Long,
    ) {
        val anahtar: String get() = "$camasirhaneId/$makineId"

        fun toplamDakika(): Int =
            if (baslangicMs != null && bitisMs > baslangicMs) {
                ((bitisMs - baslangicMs) / 60_000L).toInt().coerceAtLeast(1)
            } else {
                VARSAYILAN_DAKIKA
            }
    }

    private lateinit var binding: ActivityAktifYikamaBinding
    private lateinit var kaydirmaAlgilayici: GestureDetector
    private var sayac: CountDownTimer? = null

    private val aktifMakineler: MutableList<AktifMakineOgesi> = mutableListOf()
    private var seciliIndeks: Int = 0
    private val kurutmaOnerisiGosterilenler: MutableSet<String> = mutableSetOf()
    private var bildirimAnahtariProgramatikDegisim: Boolean = false

    private val bildirimIzniIste = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { verildi ->
        val aktif = suAnkiMakine() ?: return@registerForActivityResult
        if (verildi) {
            BildirimPlanlayici.yikamaBildirimleriniPlanla(this, aktif.makineAdi, aktif.bitisMs)
            Toast.makeText(this, R.string.bildirim_acik, Toast.LENGTH_SHORT).show()
        } else {
            bildirimAnahtariProgramatikDegisim = true
            binding.bildirimAnahtari.isChecked = false
            bildirimAnahtariProgramatikDegisim = false
            Toast.makeText(this, R.string.bildirim_izni_gerekli, Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityAktifYikamaBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.main.sistemCubuklarinaGoreBoslukVer()

        binding.geriButonu.setOnClickListener { finish() }
        binding.anaSayfaButonu.setOnClickListener { finish() }
        binding.oncekiMakineButonu.setOnClickListener { makineDegistir(-1) }
        binding.sonrakiMakineButonu.setOnClickListener { makineDegistir(+1) }

        kaydirmaAlgilayici = GestureDetector(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onFling(
                    e1: MotionEvent?,
                    e2: MotionEvent,
                    velocityX: Float,
                    velocityY: Float,
                ): Boolean {
                    if (e1 == null || aktifMakineler.size <= 1) return false
                    val dx = e2.x - e1.x
                    val dy = e2.y - e1.y
                    if (abs(dx) > abs(dy) * 1.2f &&
                        abs(dx) > KAYDIRMA_MESAFE_ESIGI &&
                        abs(velocityX) > KAYDIRMA_HIZ_ESIGI
                    ) {
                        // Sola kaydırma (dx < 0) → sonraki makine; sağa kaydırma (dx > 0) → önceki makine.
                        if (dx < 0) makineDegistir(+1) else makineDegistir(-1)
                        return true
                    }
                    return false
                }
            },
        )

        binding.arizaButonu.setOnClickListener {
            val aktif = suAnkiMakine() ?: return@setOnClickListener
            val intent = Intent(this, ArizaBildirActivity::class.java).apply {
                putExtra(ArizaBildirActivity.EXTRA_CAMASIRHANE_ID, aktif.camasirhaneId)
                putExtra(ArizaBildirActivity.EXTRA_MAKINE_ID, aktif.makineId)
                putExtra(ArizaBildirActivity.EXTRA_MAKINE_ADI, aktif.makineAdi)
            }
            startActivity(intent)
        }

        binding.kurutmaButonu.setOnClickListener { bosKurutmaAyir() }
        binding.camasirlariAldimButonu.setOnClickListener { yikamayiTamamla() }

        binding.bildirimAnahtari.setOnCheckedChangeListener { _, acik ->
            if (bildirimAnahtariProgramatikDegisim) return@setOnCheckedChangeListener
            val aktif = suAnkiMakine() ?: return@setOnCheckedChangeListener
            if (acik) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !BildirimYardimcisi.izniVarMi(this)
                ) {
                    bildirimIzniIste.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    BildirimPlanlayici.yikamaBildirimleriniPlanla(this, aktif.makineAdi, aktif.bitisMs)
                    Toast.makeText(this, R.string.bildirim_acik, Toast.LENGTH_SHORT).show()
                }
            } else {
                BildirimPlanlayici.yikamaBildirimleriniIptalEt(this)
                Toast.makeText(this, R.string.bildirim_kapali, Toast.LENGTH_SHORT).show()
            }
        }

        baslangicListesiniHazirla()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (aktifMakineler.size > 1 && binding.yikamaIcerigi.isVisible) {
            kaydirmaAlgilayici.onTouchEvent(ev)
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onStart() {
        super.onStart()
        if (aktifMakineler.isNotEmpty()) {
            seciliMakineyiGoster(animasyonYonu = 0)
        } else {
            bosDurumuGoster()
        }
        tumAktifMakineleriTazele()
    }

    override fun onStop() {
        super.onStop()
        sayac?.cancel()
    }

    /** Önce yerel önbellek ve Intent'ten gelen makineyle anında listeyi kurar (gecikmesiz açılış). */
    private fun baslangicListesiniHazirla() {
        aktifMakineler.clear()

        val yerelCamasirhane = MakineDeposu.sonCamasirhaneId
        MakineDeposu.benimMakinelerim().forEach { makine ->
            aktifMakineler.add(makinedenOgeye(yerelCamasirhane, makine))
        }

        // Ana sayfadan veya QR başlatmadan tıklanan belirli bir makine varsa listeye ekle ve onu seç.
        val intentMakineId = intent.getStringExtra(EXTRA_MAKINE_ID)
        if (!intentMakineId.isNullOrBlank()) {
            val intentCamasirhane = intent.getStringExtra(EXTRA_CAMASIRHANE_ID)
                ?.takeIf { it.isNotBlank() }
                ?: yerelCamasirhane
            val mevcutIndeks = aktifMakineler.indexOfFirst {
                it.camasirhaneId == intentCamasirhane && it.makineId == intentMakineId
            }
            if (mevcutIndeks >= 0) {
                seciliIndeks = mevcutIndeks
            } else {
                val baslangic = intent.getLongExtra(EXTRA_BASLANGIC_MS, 0L).takeIf { it > 0L }
                val bitis = intent.getLongExtra(EXTRA_BITIS_MS, 0L).takeIf { it > 0L }
                    ?: (System.currentTimeMillis() + VARSAYILAN_DAKIKA * 60_000L)
                val yeniOge = AktifMakineOgesi(
                    camasirhaneId = intentCamasirhane,
                    makineId = intentMakineId,
                    makineAdi = intent.getStringExtra(EXTRA_MAKINE_ADI) ?: intentMakineId,
                    kurutmaMi = intentMakineId.startsWith("k", ignoreCase = true),
                    program = intent.getStringExtra(EXTRA_PROGRAM),
                    baslangicMs = baslangic,
                    bitisMs = bitis,
                )
                aktifMakineler.add(yeniOge)
                seciliIndeks = aktifMakineler.lastIndex
            }
        } else {
            seciliIndeks = 0
        }
    }

    /** Tüm bloklardaki aktif makineleri Firestore'dan tazeler (farklı bloklardaki makineler de görünür). */
    private fun tumAktifMakineleriTazele() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        MakineDeposu.kullanicininTumAktifMakineleri(uid)
            .addOnSuccessListener { bulunanlar ->
                if (isFinishing || isDestroyed) return@addOnSuccessListener
                if (bulunanlar.isEmpty()) {
                    // Çevrimdışı değilse ve Firestore'da aktif makine kalmadıysa boş durumu göster.
                    if (aktifMakineler.isEmpty()) bosDurumuGoster()
                    return@addOnSuccessListener
                }

                val oncekiAnahtar = suAnkiMakine()?.anahtar
                val yeniListe = bulunanlar.map { (blokId, makine) -> makinedenOgeye(blokId, makine) }
                aktifMakineler.clear()
                aktifMakineler.addAll(yeniListe)

                val yeniIndeks = oncekiAnahtar?.let { hedef ->
                    aktifMakineler.indexOfFirst { it.anahtar == hedef }
                } ?: -1
                seciliIndeks = if (yeniIndeks >= 0) yeniIndeks else 0
                seciliMakineyiGoster(animasyonYonu = 0)
            }
    }

    private fun makinedenOgeye(camasirhaneId: String, makine: Makine): AktifMakineOgesi =
        AktifMakineOgesi(
            camasirhaneId = camasirhaneId,
            makineId = makine.id,
            makineAdi = makine.ad,
            kurutmaMi = makine.tur == MakineTuru.KURUTMA || makine.id.startsWith("k", ignoreCase = true),
            program = makine.program,
            baslangicMs = makine.baslangicMs,
            bitisMs = makine.bitisMs ?: (System.currentTimeMillis() + VARSAYILAN_DAKIKA * 60_000L),
        )

    private fun suAnkiMakine(): AktifMakineOgesi? = aktifMakineler.getOrNull(seciliIndeks)

    /** [adim]: +1 sonraki makine (sola kaydırma), -1 önceki makine (sağa kaydırma). */
    private fun makineDegistir(adim: Int) {
        if (aktifMakineler.size <= 1) return
        val hedefIndeks = (seciliIndeks + adim).coerceIn(0, aktifMakineler.lastIndex)
        if (hedefIndeks == seciliIndeks) return
        seciliIndeks = hedefIndeks
        seciliMakineyiGoster(animasyonYonu = adim)
    }

    private fun seciliMakineyiGoster(animasyonYonu: Int) {
        val aktif = suAnkiMakine()
        if (aktif == null) {
            bosDurumuGoster()
            return
        }

        binding.yikamaIcerigi.isVisible = true
        binding.bosDurum.isVisible = false
        binding.arizaButonu.visibility = View.VISIBLE

        val coklu = aktifMakineler.size > 1
        binding.makineGecisCubugu.isVisible = coklu
        if (coklu) {
            binding.makineSayacYazisi.text = getString(
                R.string.aktif_makine_sayac,
                seciliIndeks + 1,
                aktifMakineler.size,
            )
            binding.oncekiMakineButonu.isEnabled = seciliIndeks > 0
            binding.oncekiMakineButonu.alpha = if (seciliIndeks > 0) 1f else 0.3f
            binding.sonrakiMakineButonu.isEnabled = seciliIndeks < aktifMakineler.lastIndex
            binding.sonrakiMakineButonu.alpha = if (seciliIndeks < aktifMakineler.lastIndex) 1f else 0.3f
        }

        binding.makineAdi.text = aktif.makineAdi
        binding.programBilgisi.text = aktif.program ?: "Normal · ${aktif.toplamDakika()} dk"
        binding.kurutmaButonu.isVisible = !aktif.kurutmaMi
        binding.camasirlariAldimButonu.isEnabled = true

        if (animasyonYonu != 0) {
            val kayma = 72f * resources.displayMetrics.density * animasyonYonu
            binding.yikamaIcerigi.animate().cancel()
            binding.yikamaIcerigi.translationX = kayma
            binding.yikamaIcerigi.alpha = 0.25f
            binding.yikamaIcerigi.animate()
                .translationX(0f)
                .alpha(1f)
                .setDuration(190L)
                .start()
        }

        sayaciBaslat(aktif)
    }

    /** Çalışan yıkama yokken: geri sayım, adımlar, bildirim ve arıza/kurutma butonları gizlenir. */
    private fun bosDurumuGoster() {
        sayac?.cancel()
        binding.makineAdi.setText(R.string.aktif_yikama)
        binding.makineGecisCubugu.isVisible = false
        binding.yikamaIcerigi.isVisible = false
        binding.bosDurum.isVisible = true
        binding.arizaButonu.visibility = View.INVISIBLE
        binding.kurutmaButonu.isVisible = false
        binding.camasirlariAldimButonu.isVisible = false
        binding.rezervasyonlarimButonu.setOnClickListener {
            startActivity(Intent(this, RezervasyonlarimActivity::class.java))
            finish()
        }
    }

    private fun sayaciBaslat(aktif: AktifMakineOgesi) {
        val kalanMs = (aktif.bitisMs - System.currentTimeMillis()).coerceAtLeast(0L)
        val bitis = LocalTime.now().plusSeconds(kalanMs / 1000)
        binding.bitisSaati.text = getString(
            R.string.bitis_saati, bitis.format(DateTimeFormatter.ofPattern("HH:mm")),
        )

        sayac?.cancel()
        sayac = object : CountDownTimer(kalanMs, 1000L) {
            override fun onTick(kalan: Long) = ekraniGuncelle(aktif, kalan)
            override fun onFinish() {
                ekraniGuncelle(aktif, 0L)
                if (!aktif.kurutmaMi) kurutmaZinciriOner(aktif)
            }
        }.start()
        ekraniGuncelle(aktif, kalanMs)
    }

    /** Adım 6.3: Yıkama bitince boş kurutma makinesi varsa tek tıkla ayırma önerisi gösterir. */
    private fun kurutmaZinciriOner(aktif: AktifMakineOgesi) {
        if (aktif.anahtar in kurutmaOnerisiGosterilenler || isFinishing || isDestroyed) return
        val bosKurutma = MakineDeposu.ilkBosKurutma() ?: return
        kurutmaOnerisiGosterilenler.add(aktif.anahtar)

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.kurutma_zinciri_baslik)
            .setMessage(getString(R.string.kurutma_zinciri_mesaj, bosKurutma.ad))
            .setNegativeButton(R.string.vazgec, null)
            .setPositiveButton(R.string.kurutma_ayir) { _, _ -> bosKurutmaAyir() }
            .show()
    }

    private fun bosKurutmaAyir() {
        val aktif = suAnkiMakine()
        val bosKurutma = MakineDeposu.ilkBosKurutma()
        val hedefId = bosKurutma?.id ?: "k01"
        val hedefAd = bosKurutma?.ad ?: "Kurutma 01"
        val intent = Intent(this, RezervasyonActivity::class.java).apply {
            putExtra(RezervasyonActivity.EXTRA_CAMASIRHANE_ID, aktif?.camasirhaneId ?: MakineDeposu.sonCamasirhaneId)
            putExtra(RezervasyonActivity.EXTRA_MAKINE_ID, hedefId)
            putExtra(RezervasyonActivity.EXTRA_MAKINE_ADI, hedefAd)
        }
        startActivity(intent)
    }

    /**
     * Adım 6.6: seçili makineyi BOS, rezervasyonu TAMAMLANDI yapar; başka aktif makine varsa ona geçer.
     */
    private fun yikamayiTamamla() {
        val aktif = suAnkiMakine() ?: return
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        if (!internetGerekli()) return
        binding.camasirlariAldimButonu.isEnabled = false
        RezervasyonDeposu.yikamayiTamamla(aktif.camasirhaneId, aktif.makineId, uid)
            .addOnSuccessListener {
                if (isFinishing || isDestroyed) return@addOnSuccessListener
                BildirimPlanlayici.yikamaBildirimleriniIptalEt(this)
                Toast.makeText(this, getString(R.string.yikama_tamamlandi, aktif.makineAdi), Toast.LENGTH_SHORT).show()
                aktifMakineler.removeAll { it.anahtar == aktif.anahtar }
                if (aktifMakineler.isEmpty()) {
                    finish()
                } else {
                    seciliIndeks = seciliIndeks.coerceAtMost(aktifMakineler.lastIndex)
                    seciliMakineyiGoster(animasyonYonu = 0)
                }
            }
            .addOnFailureListener { hata ->
                if (isFinishing || isDestroyed) return@addOnFailureListener
                binding.camasirlariAldimButonu.isEnabled = true
                Toast.makeText(this, hataMesaji(hata), Toast.LENGTH_LONG).show()
            }
    }

    private fun ekraniGuncelle(aktif: AktifMakineOgesi, kalanMs: Long) {
        val kalanSaniye = (kalanMs / 1000).toInt()
        val toplamDk = aktif.toplamDakika()
        val toplamSaniye = (toplamDk * 60).coerceAtLeast(60)
        val gecenSaniye = (toplamSaniye - kalanSaniye).coerceIn(0, toplamSaniye)

        binding.kalanSure.text = if (kalanSaniye == 0) {
            getString(R.string.yikama_bitti)
        } else {
            String.format("%02d:%02d", kalanSaniye / 60, kalanSaniye % 60)
        }
        binding.camasirlariAldimButonu.isVisible = kalanSaniye == 0
        binding.ilerlemeHalkasi.progress = gecenSaniye * 100 / toplamSaniye

        val gecenDakika = gecenSaniye / 60
        val adim1Bitis = (toplamDk * 55) / 100
        val adim2Bitis = (toplamDk * 82) / 100
        if (aktif.kurutmaMi) {
            adimiGoster(binding.adim1, 1, R.string.adim_isitma, 0, adim1Bitis, gecenDakika)
            adimiGoster(binding.adim2, 2, R.string.adim_kurutma, adim1Bitis, adim2Bitis, gecenDakika)
            adimiGoster(binding.adim3, 3, R.string.adim_sogutma, adim2Bitis, toplamDk, gecenDakika)
        } else {
            adimiGoster(binding.adim1, 1, R.string.adim_yikama, 0, adim1Bitis, gecenDakika)
            adimiGoster(binding.adim2, 2, R.string.adim_durulama, adim1Bitis, adim2Bitis, gecenDakika)
            adimiGoster(binding.adim3, 3, R.string.adim_sikma, adim2Bitis, toplamDk, gecenDakika)
        }
    }

    private fun adimiGoster(
        satir: SatirAdimBinding,
        sira: Int,
        adId: Int,
        baslangic: Int,
        bitis: Int,
        gecenDakika: Int,
    ) {
        satir.adimAdi.setText(adId)
        when {
            gecenDakika >= bitis -> {
                satir.adimNumarasi.text = "✓"
                satir.adimNumarasi.backgroundTintList = renk(R.color.bos_zemin)
                satir.adimNumarasi.setTextColor(ContextCompat.getColor(this, R.color.bos_yazi))
                satir.adimAdi.setTypeface(null, android.graphics.Typeface.NORMAL)
                satir.adimDurumu.setText(R.string.tamamlandi)
            }
            gecenDakika >= baslangic -> {
                satir.adimNumarasi.text = sira.toString()
                satir.adimNumarasi.backgroundTintList = renk(R.color.kopuk_mavi)
                satir.adimNumarasi.setTextColor(ContextCompat.getColor(this, R.color.white))
                satir.adimAdi.setTypeface(null, android.graphics.Typeface.BOLD)
                satir.adimDurumu.setText(R.string.su_an)
            }
            else -> {
                satir.adimNumarasi.text = sira.toString()
                satir.adimNumarasi.backgroundTintList = renk(R.color.arka_plan)
                satir.adimNumarasi.setTextColor(ContextCompat.getColor(this, R.color.yazi_ikincil))
                satir.adimAdi.setTypeface(null, android.graphics.Typeface.NORMAL)
                satir.adimDurumu.text = getString(R.string.kalan_dk, (bitis - baslangic).coerceAtLeast(1))
            }
        }
    }

    private fun renk(renkId: Int) = ColorStateList.valueOf(ContextCompat.getColor(this, renkId))
}
