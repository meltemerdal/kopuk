package com.kopuk.app

import android.app.Activity
import android.content.res.ColorStateList
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.kopuk.app.databinding.SheetMakineBilgiBinding
import com.kopuk.app.model.Makine
import com.kopuk.app.model.MakineDurumu
import com.kopuk.app.model.MakineTuru
import com.kopuk.app.veri.KullaniciDeposu
import com.kopuk.app.veri.RezervasyonDeposu
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Yöneticinin ana sayfada bir makineye tıklayınca gördüğü bilgi kartı (adım 6B.6).
 * Yönetici rezervasyon yapmaz; öğrencilere bilgi verebilmesi için makinenin
 * durumunu, kimin kullandığını, ne zaman biteceğini ve sıradaki rezervasyonu gösterir.
 */
object MakineBilgiKarti {

    private val saatBicimi = SimpleDateFormat("HH:mm", Locale.forLanguageTag("tr"))
    private val gunSaatBicimi = SimpleDateFormat("d MMM HH:mm", Locale.forLanguageTag("tr"))

    fun goster(activity: Activity, makine: Makine, camasirhaneId: String) {
        val b = SheetMakineBilgiBinding.inflate(activity.layoutInflater)
        val pencere = BottomSheetDialog(activity)
        pencere.setContentView(b.root)

        // Başlık: ikon, ad, tür · kapasite, durum rozeti
        val kurutma = makine.tur == MakineTuru.KURUTMA
        val (durumYazi, zemin, renk) = when (makine.durum) {
            MakineDurumu.BOS -> Triple(R.string.durum_bos, R.color.bos_zemin, R.color.bos_yazi)
            MakineDurumu.ARIZALI -> Triple(R.string.durum_arizali, R.color.arizali_zemin, R.color.arizali_yazi)
            else -> Triple(R.string.durum_dolu, R.color.dolu_zemin, R.color.dolu_yazi)
        }
        val zeminRengi = ColorStateList.valueOf(ContextCompat.getColor(activity, zemin))
        val yaziRengi = ContextCompat.getColor(activity, renk)
        b.makineAdi.text = makine.ad
        b.turKapasite.text = activity.getString(
            R.string.bilgi_tur_kapasite,
            activity.getString(if (kurutma) R.string.filtre_kurutma else R.string.filtre_yikama),
            makine.kapasiteKg,
        )
        b.makineIkonu.setImageResource(if (kurutma) R.drawable.ic_kurutma else R.drawable.ic_camasir)
        b.makineIkonu.backgroundTintList = zeminRengi
        b.makineIkonu.imageTintList = ColorStateList.valueOf(yaziRengi)
        b.durumRozeti.setText(durumYazi)
        b.durumRozeti.backgroundTintList = zeminRengi
        b.durumRozeti.setTextColor(yaziRengi)

        // Makine doluysa: kim kullanıyor, program, başlangıç → bitiş, kalan süre
        val dolu = makine.durum == MakineDurumu.DOLU || makine.durum == MakineDurumu.SENIN
        b.kullanimBilgileri.isVisible = dolu
        if (dolu) {
            b.program.text = makine.program ?: "—"
            val baslangic = makine.baslangicMs?.let { saatBicimi.format(Date(it)) } ?: "—"
            val bitis = makine.bitisMs?.let { saatBicimi.format(Date(it)) } ?: "—"
            b.zaman.text = activity.getString(R.string.bilgi_zaman_deger, baslangic, bitis)
            val suresiDoldu = makine.bitisMs != null && makine.bitisMs < System.currentTimeMillis()
            b.kalanSure.text = if (suresiDoldu) {
                activity.getString(R.string.bilgi_suresi_doldu)
            } else {
                activity.getString(R.string.bilgi_kalan_deger, makine.kalanDakika)
            }

            b.kullananAdi.setText(R.string.bilgi_yukleniyor)
            kullaniciAdiniYaz(activity, makine.kullananId) { b.kullananAdi.text = it }
        }

        // Sıradaki rezervasyon (Firestore'dan bir kez okunur)
        RezervasyonDeposu.siradakiRezervasyon(camasirhaneId, makine.id)
            .addOnSuccessListener { rez ->
                if (activity.isFinishing) return@addOnSuccessListener
                if (rez == null) {
                    b.siradaki.setText(R.string.bilgi_siradaki_yok)
                    return@addOnSuccessListener
                }
                val zaman = gunSaatBicimi.format(Date(rez.baslangicMs))
                kullaniciAdiniYaz(activity, rez.kullaniciId) { ad ->
                    b.siradaki.text = activity.getString(R.string.bilgi_siradaki_deger, zaman, ad)
                }
            }
            .addOnFailureListener { b.siradaki.text = "—" }

        pencere.show()
    }

    /**
     * Kullanıcı kimliğinden "Ad Soyad (@kullaniciadi)" metni üretir.
     * Yönetici öğrencinin profilini okuyabilir (firestore.rules, 6B.6).
     */
    private fun kullaniciAdiniYaz(activity: Activity, uid: String?, sonuc: (String) -> Unit) {
        if (uid.isNullOrBlank()) {
            sonuc(activity.getString(R.string.bilgi_bilinmeyen_kullanici))
            return
        }
        KullaniciDeposu.profilGetir(uid)
            .addOnSuccessListener { k ->
                if (activity.isFinishing) return@addOnSuccessListener
                sonuc(
                    if (k == null || k.ad.isBlank()) activity.getString(R.string.bilgi_bilinmeyen_kullanici)
                    else if (k.kullaniciAdi.isBlank()) k.ad
                    else "${k.ad} (@${k.kullaniciAdi})"
                )
            }
            .addOnFailureListener { sonuc(activity.getString(R.string.bilgi_bilinmeyen_kullanici)) }
    }
}
