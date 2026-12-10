package com.kopuk.app

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.kopuk.app.databinding.ItemYonetimMakineBinding
import com.kopuk.app.model.Makine
import com.kopuk.app.model.MakineDurumu
import com.kopuk.app.model.MakineTuru

/**
 * Yönetici makine listesi (adım 6B.3). Her satırda düzenle ve sil butonları var;
 * ne yapılacağına MakineYonetimiActivity karar verir.
 */
class YonetimMakineAdapter(
    private val qrGoster: (Makine) -> Unit,
    private val duzenle: (Makine) -> Unit,
    private val sil: (Makine) -> Unit,
) : RecyclerView.Adapter<YonetimMakineAdapter.SatirTutucu>() {

    private var makineler: List<Makine> = emptyList()

    @SuppressLint("NotifyDataSetChanged") // Liste küçük, tamamını yenilemek yeterli.
    fun listeyiGuncelle(yeniListe: List<Makine>) {
        makineler = yeniListe
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SatirTutucu =
        SatirTutucu(ItemYonetimMakineBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: SatirTutucu, position: Int) = holder.bagla(makineler[position])

    override fun getItemCount(): Int = makineler.size

    inner class SatirTutucu(private val b: ItemYonetimMakineBinding) : RecyclerView.ViewHolder(b.root) {

        fun bagla(m: Makine) {
            val c = b.root.context
            val kurutma = m.tur == MakineTuru.KURUTMA

            // Durum rengi ve yazısı (öğrenci ekranındaki MakineAdapter ile aynı renkler)
            val (yazi, zemin, renk) = when (m.durum) {
                MakineDurumu.BOS -> Triple(R.string.durum_bos, R.color.bos_zemin, R.color.bos_yazi)
                MakineDurumu.ARIZALI -> Triple(R.string.durum_arizali, R.color.arizali_zemin, R.color.arizali_yazi)
                else -> Triple(R.string.durum_dolu, R.color.dolu_zemin, R.color.dolu_yazi)
            }
            val zeminRengi = ColorStateList.valueOf(ContextCompat.getColor(c, zemin))
            val yaziRengi = ContextCompat.getColor(c, renk)

            b.makineAdi.text = m.ad
            b.makineBilgisi.text = c.getString(
                R.string.makine_satir_bilgi,
                m.id,
                c.getString(if (kurutma) R.string.filtre_kurutma else R.string.filtre_yikama),
                m.kapasiteKg,
            )
            b.makineIkonu.setImageResource(if (kurutma) R.drawable.ic_kurutma else R.drawable.ic_camasir)
            b.makineIkonu.backgroundTintList = zeminRengi
            b.makineIkonu.imageTintList = ColorStateList.valueOf(yaziRengi)
            b.durumRozeti.setText(yazi)
            b.durumRozeti.backgroundTintList = zeminRengi
            b.durumRozeti.setTextColor(yaziRengi)

            b.qrButonu.setOnClickListener { qrGoster(m) }
            b.duzenleButonu.setOnClickListener { duzenle(m) }
            b.silButonu.setOnClickListener { sil(m) }
        }
    }
}
