package com.kopuk.app

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.kopuk.app.databinding.ItemYoneticiRezervasyonBinding
import com.kopuk.app.model.Rezervasyon
import com.kopuk.app.model.RezervasyonDurumu
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Yöneticinin rezervasyon listesi (adım 6B.7). Öğrenci adları ayrıca yüklendiği için
 * [adlariGuncelle] ile sonradan gelir; o zamana kadar "…" görünür.
 */
class YoneticiRezervasyonAdapter : RecyclerView.Adapter<YoneticiRezervasyonAdapter.SatirTutucu>() {

    private var liste: List<Rezervasyon> = emptyList()
    private var adlar: Map<String, String> = emptyMap()

    private val gunBicimi = DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("tr"))
    private val saatBicimi = DateTimeFormatter.ofPattern("HH:mm")

    @SuppressLint("NotifyDataSetChanged") // Liste küçük, tamamını yenilemek yeterli.
    fun listeyiGuncelle(yeniListe: List<Rezervasyon>) {
        liste = yeniListe
        notifyDataSetChanged()
    }

    /** Kullanıcı kimliği → "Ad (@kullaniciadi)" eşlemesi. */
    @SuppressLint("NotifyDataSetChanged")
    fun adlariGuncelle(yeniAdlar: Map<String, String>) {
        adlar = yeniAdlar
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SatirTutucu =
        SatirTutucu(ItemYoneticiRezervasyonBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: SatirTutucu, position: Int) = holder.bagla(liste[position])

    override fun getItemCount(): Int = liste.size

    inner class SatirTutucu(private val b: ItemYoneticiRezervasyonBinding) : RecyclerView.ViewHolder(b.root) {

        fun bagla(r: Rezervasyon) {
            val c = b.root.context
            val zaman = r.baslangicTarihSaati()
            val bugun = LocalDate.now()
            b.gun.text = when (zaman.toLocalDate()) {
                bugun -> c.getString(R.string.bugun)
                bugun.plusDays(1) -> c.getString(R.string.yarin)
                else -> zaman.format(gunBicimi)
            }
            b.saat.text = zaman.format(saatBicimi)
            b.makineAdi.text = r.makineAdi
            b.ogrenciAdi.text = adlar[r.kullaniciId] ?: "…"
            b.program.text = c.getString(R.string.rez_satir_zaman, r.program, "${r.sureDakika} dk")

            // Öğrencinin "Rezervasyonlarım" ekranıyla aynı renkler
            val (yazi, zemin, renk) = when (r.durum) {
                RezervasyonDurumu.BEKLIYOR -> Triple(R.string.rez_durum_bekliyor, R.color.senin_zemin, R.color.senin_yazi)
                RezervasyonDurumu.BASLADI -> Triple(R.string.rez_durum_basladi, R.color.bos_zemin, R.color.bos_yazi)
                RezervasyonDurumu.TAMAMLANDI -> Triple(R.string.rez_durum_tamamlandi, R.color.bos_zemin, R.color.bos_yazi)
                RezervasyonDurumu.IPTAL -> Triple(R.string.rez_durum_iptal, R.color.arizali_zemin, R.color.arizali_yazi)
                RezervasyonDurumu.SURESI_DOLDU -> Triple(R.string.rez_durum_suresi_doldu, R.color.dolu_zemin, R.color.dolu_yazi)
            }
            b.durumRozeti.setText(yazi)
            b.durumRozeti.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(c, zemin))
            b.durumRozeti.setTextColor(ContextCompat.getColor(c, renk))
        }
    }
}
