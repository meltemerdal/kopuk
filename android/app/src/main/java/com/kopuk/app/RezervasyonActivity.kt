package com.kopuk.app

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Paint
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.chip.Chip
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.ListenerRegistration
import com.kopuk.app.databinding.ActivityRezervasyonBinding
import com.kopuk.app.model.MakineDurumu
import com.kopuk.app.model.MakineTuru
import com.kopuk.app.veri.MakineDeposu
import com.kopuk.app.veri.RezervasyonDeposu
import com.kopuk.app.veri.SlotDoluException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Seçilen makine için program, gün ve saat seçilip Firestore'a rezervasyon kaydedilen ekran
 * (adım 4.1, 4.2, 4.3 ve 4.6).
 *
 * [EXTRA_DUZENLENECEK_ID] verilirse ekran "Saati değiştir" modunda açılır ve mevcut rezervasyonu
 * atomik transaction ile yeni saatine taşır (4.6).
 */
class RezervasyonActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_MAKINE_ID = "makine_id"
        const val EXTRA_MAKINE_ADI = "makine_adi"
        const val EXTRA_CAMASIRHANE_ID = "camasirhane_id"
        const val EXTRA_DUZENLENECEK_ID = "duzenlenecek_rezervasyon_id"
        const val EXTRA_ESKI_PROGRAM = "eski_program"
        const val EXTRA_ESKI_BASLANGIC_MS = "eski_baslangic_ms"

        private val TR_LOCALE: Locale = Locale.forLanguageTag("tr")
        private val SAAT_BICIMI: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    }

    private lateinit var binding: ActivityRezervasyonBinding
    private val auth = FirebaseAuth.getInstance()

    private lateinit var camasirhaneId: String
    private lateinit var makineId: String
    private lateinit var makineAdi: String
    private var duzenlenecekId: String? = null

    /** Seçilebilir 3 gün: Bugün, Yarın, Öbür gün. */
    private val gunler: List<LocalDate> = listOf(
        LocalDate.now(),
        LocalDate.now().plusDays(1),
        LocalDate.now().plusDays(2),
    )

    /** Firestore'dan canlı gelen dolu saatler (seçili gün için). */
    private var doluSaatler: Set<String> = emptySet()
    private var doluSaatDinleyici: ListenerRegistration? = null

    /** Seçili saat; null ise henüz saat seçilmemiş. */
    private var seciliSaat: String? = null
    private var islemSuruyor: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityRezervasyonBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.main.sistemCubuklarinaGoreBoslukVer()

        camasirhaneId = intent.getStringExtra(EXTRA_CAMASIRHANE_ID)
            ?.takeIf { it.isNotBlank() }
            ?: MakineDeposu.sonCamasirhaneId
        makineId = intent.getStringExtra(EXTRA_MAKINE_ID) ?: "y02"
        duzenlenecekId = intent.getStringExtra(EXTRA_DUZENLENECEK_ID)

        val makine = MakineDeposu.makineBul(makineId)
        makineAdi = intent.getStringExtra(EXTRA_MAKINE_ADI)
            ?: makine?.ad
            ?: makineId

        gunCipleriniHazirla()
        makineBilgisiniGoster()
        duzenlemeModunuHazirla()

        binding.geriButonu.setOnClickListener { finish() }
        binding.programGrubu.setOnCheckedStateChangeListener { _, _ -> ozetiGuncelle() }
        binding.gunGrubu.setOnCheckedStateChangeListener { _, _ -> doluSaatleriDinle() }
        binding.onaylaButonu.setOnClickListener { onayla() }

        // 7.3: Arıza bildirimi (6.5) sadece çalışan yıkamanın ekranından yapılabiliyordu; bozuk makineyi
        // gören öğrenci bildiremiyordu. Saat değiştirirken (4.6) gerek yok, buton gizli.
        binding.arizaButonu.visibility = if (duzenlenecekId == null) View.VISIBLE else View.GONE
        binding.arizaButonu.setOnClickListener { arizaBildir() }

        saatleriOlustur()
    }

    override fun onStart() {
        super.onStart()
        doluSaatleriDinle()
    }

    override fun onStop() {
        super.onStop()
        doluSaatDinleyici?.remove()
        doluSaatDinleyici = null
    }

    /** 3. gün çipine sabit "Cuma" yerine gerçek gün adını (ör. "Pazar") yazar. */
    private fun gunCipleriniHazirla() {
        val ucuncuGun = gunler[2].dayOfWeek
            .getDisplayName(TextStyle.FULL, TR_LOCALE)
            .replaceFirstChar { it.titlecase(TR_LOCALE) }
        binding.gunCuma.text = ucuncuGun
    }

    private fun makineBilgisiniGoster() {
        val makine = MakineDeposu.makineBul(makineId)

        binding.makineAdi.text = makineAdi
        binding.makineKonum.text = getString(
            R.string.makine_konum_dinamik,
            camasirhaneId.replace('-', ' ').replaceFirstChar { it.titlecase(TR_LOCALE) },
            makine?.kapasiteKg ?: 8,
        )

        val kurutmaMi = makine?.tur == MakineTuru.KURUTMA || makineId.startsWith("k", ignoreCase = true)
        binding.makineIkonu.setImageResource(
            if (kurutmaMi) R.drawable.ic_kurutma else R.drawable.ic_camasir,
        )

        val doluMu = makine?.durum == MakineDurumu.DOLU
        val zemin = if (doluMu) R.color.dolu_zemin else R.color.bos_zemin
        val yazi = if (doluMu) R.color.dolu_yazi else R.color.bos_yazi
        binding.makineIkonu.backgroundTintList = renk(zemin)
        binding.makineIkonu.imageTintList = renk(yazi)
        binding.durumRozeti.setText(if (doluMu) R.string.durum_dolu else R.string.durum_bos)
        binding.durumRozeti.backgroundTintList = renk(zemin)
        binding.durumRozeti.setTextColor(ContextCompat.getColor(this, yazi))
    }

    /** Arıza bildirim ekranını açar. Bildirim gönderilirse bu ekran da kapanır (makine artık Arızalı). */
    private val arizaEkrani = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { sonuc ->
        if (sonuc.resultCode == RESULT_OK) finish()
    }

    private fun arizaBildir() {
        // Başkasının çalışan yıkamasını bildirmek o kişinin yıkamasını silerdi; önce makinenin boşalması gerekir.
        if (MakineDeposu.makineBul(makineId)?.durum == MakineDurumu.DOLU) {
            Toast.makeText(this, R.string.ariza_dolu_makine, Toast.LENGTH_LONG).show()
            return
        }
        val intent = Intent(this, ArizaBildirActivity::class.java).apply {
            putExtra(ArizaBildirActivity.EXTRA_CAMASIRHANE_ID, camasirhaneId)
            putExtra(ArizaBildirActivity.EXTRA_MAKINE_ID, makineId)
            putExtra(ArizaBildirActivity.EXTRA_MAKINE_ADI, makineAdi)
        }
        arizaEkrani.launch(intent)
    }

    /** Saat değiştirme (4.6) modundaysa başlığı, butonu ve önceki seçimleri doldurur. */
    private fun duzenlemeModunuHazirla() {
        if (duzenlenecekId == null) return

        binding.ekranBaslik.setText(R.string.saati_degistir)
        binding.onaylaButonu.setText(R.string.guncelle)

        val eskiProgram = intent.getStringExtra(EXTRA_ESKI_PROGRAM).orEmpty()
        when {
            eskiProgram.startsWith("Hızlı", ignoreCase = true) -> binding.programHizli.isChecked = true
            eskiProgram.startsWith("Yoğun", ignoreCase = true) -> binding.programYogun.isChecked = true
            eskiProgram.startsWith("Hassas", ignoreCase = true) -> binding.programHassas.isChecked = true
            else -> binding.programNormal.isChecked = true
        }

        val eskiMs = intent.getLongExtra(EXTRA_ESKI_BASLANGIC_MS, 0L)
        if (eskiMs > 0L) {
            val eskiTarihSaat = Instant.ofEpochMilli(eskiMs)
                .atZone(ZoneId.systemDefault())
                .toLocalDateTime()
            when (eskiTarihSaat.toLocalDate()) {
                gunler[1] -> binding.gunYarin.isChecked = true
                gunler[2] -> binding.gunCuma.isChecked = true
                else -> binding.gunBugun.isChecked = true
            }
            seciliSaat = eskiTarihSaat.format(SAAT_BICIMI)
        }
    }

    /** Seçili gün ve makine için Firestore'daki dolu saatleri canlı dinler (adım 4.2). */
    private fun doluSaatleriDinle() {
        doluSaatDinleyici?.remove()
        doluSaatDinleyici = RezervasyonDeposu.doluSaatleriDinle(
            camasirhaneId = camasirhaneId,
            makineId = makineId,
            tarih = seciliTarih(),
            haricTutulanId = duzenlenecekId,
            guncellendi = { yeniDoluSaatler ->
                if (isFinishing || isDestroyed) return@doluSaatleriDinle
                doluSaatler = yeniDoluSaatler
                saatleriOlustur()
            },
            hataOldu = { hata ->
                if (isFinishing || isDestroyed) return@doluSaatleriDinle
                Toast.makeText(
                    this,
                    hataMesaji(hata),
                    Toast.LENGTH_LONG,
                ).show()
            },
        )
    }

    /** Seçili güne göre saat çiplerini oluşturur. Dolu veya geçmiş saatler pasif ve üstü çizili olur. */
    private fun saatleriOlustur() {
        val secilenTarih = seciliTarih()
        val bugunMu = secilenTarih == LocalDate.now()
        val suAn = LocalTime.now()

        binding.saatGrubu.removeAllViews()

        for (saat in MakineDeposu.rezervasyonSaatleri) {
            val gecmisMi = bugunMu && LocalTime.parse(saat).isBefore(suAn)
            val doluMu = saat in doluSaatler || gecmisMi
            val cip = layoutInflater.inflate(R.layout.cip_saat, binding.saatGrubu, false) as Chip
            cip.id = View.generateViewId()
            cip.text = saat
            cip.isEnabled = !doluMu
            if (doluMu) cip.paintFlags = cip.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            cip.isChecked = saat == seciliSaat && !doluMu
            cip.setOnCheckedChangeListener { _, secili ->
                if (secili) seciliSaat = saat
                else if (seciliSaat == saat) seciliSaat = null
                ozetiGuncelle()
            }
            binding.saatGrubu.addView(cip)
        }

        val seciliGecmisMi = seciliSaat != null && bugunMu && LocalTime.parse(seciliSaat).isBefore(suAn)
        if (seciliSaat in doluSaatler || seciliGecmisMi) seciliSaat = null
        ozetiGuncelle()
    }

    private fun seciliTarih(): LocalDate = when (binding.gunGrubu.checkedChipId) {
        R.id.gunYarin -> gunler[1]
        R.id.gunCuma -> gunler[2]
        else -> gunler[0]
    }

    private fun seciliGunAdi(): String =
        findViewById<Chip>(binding.gunGrubu.checkedChipId)?.text?.toString().orEmpty()

    private fun seciliProgramBilgisi(): Pair<String, Int> = when (binding.programGrubu.checkedChipId) {
        R.id.programHizli -> "Hızlı" to 30
        R.id.programYogun -> "Yoğun kirli" to 60
        R.id.programHassas -> "Hassas" to 40
        else -> "Normal" to 45
    }

    private fun seciliProgramEtiketi(): String =
        findViewById<Chip>(binding.programGrubu.checkedChipId)?.text?.toString().orEmpty()

    /** Alt çubuktaki "Bugün · 19:00 / Normal · 45 dk" özetini günceller. */
    private fun ozetiGuncelle() {
        binding.ozetGunSaat.text = getString(
            R.string.rezervasyon_ozeti,
            seciliGunAdi(),
            seciliSaat ?: getString(R.string.saat_sec),
        )
        binding.ozetProgram.text = seciliProgramEtiketi()
    }

    private fun onayla() {
        if (islemSuruyor) return
        val saat = seciliSaat
        if (saat == null) {
            Toast.makeText(this, R.string.once_saat_sec, Toast.LENGTH_SHORT).show()
            return
        }
        val uid = auth.currentUser?.uid
        if (uid == null) {
            Toast.makeText(this, R.string.hata_oturum_yok, Toast.LENGTH_LONG).show()
            return
        }

        if (!internetGerekli()) return

        val (programAdi, sureDakika) = seciliProgramBilgisi()
        val tarih = seciliTarih()
        val eskiId = duzenlenecekId

        islemDurumu(true)
        val gorev = if (eskiId == null) {
            RezervasyonDeposu.rezervasyonOlustur(
                kullaniciId = uid,
                camasirhaneId = camasirhaneId,
                makineId = makineId,
                makineAdi = makineAdi,
                program = programAdi,
                sureDakika = sureDakika,
                tarih = tarih,
                saat = saat,
            )
        } else {
            RezervasyonDeposu.rezervasyonSaatiDegistir(
                eskiRezervasyonId = eskiId,
                kullaniciId = uid,
                camasirhaneId = camasirhaneId,
                makineId = makineId,
                makineAdi = makineAdi,
                yeniProgram = programAdi,
                yeniSureDakika = sureDakika,
                yeniTarih = tarih,
                yeniSaat = saat,
            )
        }

        gorev.addOnSuccessListener {
            if (isFinishing || isDestroyed) return@addOnSuccessListener
            islemDurumu(false)
            val mesaj = if (eskiId == null) {
                getString(R.string.rezervasyon_alindi, seciliGunAdi(), saat)
            } else {
                getString(R.string.rezervasyon_guncellendi, seciliGunAdi(), saat)
            }
            Toast.makeText(this, mesaj, Toast.LENGTH_SHORT).show()

            if (eskiId == null) {
                startActivity(Intent(this, RezervasyonlarimActivity::class.java))
            }
            finish()
        }.addOnFailureListener { hata ->
            if (isFinishing || isDestroyed) return@addOnFailureListener
            islemDurumu(false)
            val mesaj = when {
                hata is SlotDoluException || hata.cause is SlotDoluException ->
                    getString(R.string.rezervasyon_slot_dolu)
                hata is FirebaseNetworkException ->
                    getString(R.string.hata_internet)
                else ->
                    hataMesaji(hata)
            }
            Toast.makeText(this, mesaj, Toast.LENGTH_LONG).show()
        }
    }

    private fun islemDurumu(suruyor: Boolean) {
        islemSuruyor = suruyor
        binding.onaylaButonu.isEnabled = !suruyor
    }

    private fun renk(renkId: Int) = ColorStateList.valueOf(ContextCompat.getColor(this, renkId))
}
