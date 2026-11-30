package com.kopuk.app

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.kopuk.app.databinding.ItemArizaBinding
import com.kopuk.app.model.ArizaliMakine
import com.kopuk.app.model.MakineTuru
import com.kopuk.app.veri.ArizaDeposu
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Yönetici arıza listesi (adım 6B.4): her satır bir arızalı makine ve ona gelen açık bildirimler.
 * "Onarıldı" butonuna basınca ne olacağına ArizaYonetimiActivity karar verir.
 */
class ArizaAdapter(
    private val onar: (ArizaliMakine) -> Unit,
) : RecyclerView.Adapter<ArizaAdapter.SatirTutucu>() {

    private var liste: List<ArizaliMakine> = emptyList()
    private val tarihBicimi = SimpleDateFormat("d MMM HH:mm", Locale.forLanguageTag("tr"))

    @SuppressLint("NotifyDataSetChanged") // Liste küçük, tamamını yenilemek yeterli.
    fun listeyiGuncelle(yeniListe: List<ArizaliMakine>) {
        liste = yeniListe
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SatirTutucu =
        SatirTutucu(ItemArizaBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: SatirTutucu, position: Int) = holder.bagla(liste[position])

    override fun getItemCount(): Int = liste.size

    inner class SatirTutucu(private val b: ItemArizaBinding) : RecyclerView.ViewHolder(b.root) {

        fun bagla(a: ArizaliMakine) {
            val c = b.root.context
            b.makineAdi.text = a.makine.ad
            b.makineIkonu.setImageResource(
                if (a.makine.tur == MakineTuru.KURUTMA) R.drawable.ic_kurutma else R.drawable.ic_camasir
            )
            b.camasirhaneAdi.text = if (a.bildirimler.isEmpty()) {
                a.camasirhaneAdi
            } else {
                "${a.camasirhaneAdi} · ${c.getString(R.string.ariza_bildirim_sayisi, a.bildirimler.size)}"
            }

            // Her bildirim bir satır: "30 Kas 14:05 — açıklama"
            b.bildirimMetinleri.text = if (a.bildirimler.isEmpty()) {
                c.getString(R.string.ariza_bildirim_yok)
            } else {
                a.bildirimler.joinToString("\n") { bildirim ->
                    val tarih = bildirim.tarihMs?.let { tarihBicimi.format(Date(it)) } ?: "—"
                    "$tarih — ${bildirim.aciklama}"
                }
            }

            // Fotoğraflı en yeni bildirimin fotoğrafını göster (liste zaten en yeni önce sıralı).
            val fotograf = a.bildirimler.firstNotNullOfOrNull { ArizaDeposu.fotografiCoz(it.fotografUrl) }
            b.arizaFotografi.setImageBitmap(fotograf)
            b.arizaFotografi.isVisible = fotograf != null

            b.onarildiButonu.setOnClickListener { onar(a) }
        }
    }
}
