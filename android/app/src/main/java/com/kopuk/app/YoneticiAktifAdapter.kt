package com.kopuk.app

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.kopuk.app.databinding.ItemYoneticiAktifBinding
import com.kopuk.app.model.Makine
import com.kopuk.app.model.MakineTuru
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Yöneticinin çalışan makineler listesi (adım 6B.8).
 * Kalan süre her bağlamada şimdiki saate göre hesaplanır; ekran bunu düzenli aralıklarla yeniler.
 * Süresi dolmuş makinelerde "Boşalt" butonu görünür.
 */
class YoneticiAktifAdapter(
    private val bosalt: (Makine) -> Unit,
) : RecyclerView.Adapter<YoneticiAktifAdapter.SatirTutucu>() {

    private var liste: List<Makine> = emptyList()
    private var adlar: Map<String, String> = emptyMap()
    private val saatBicimi = SimpleDateFormat("HH:mm", Locale.forLanguageTag("tr"))

    @SuppressLint("NotifyDataSetChanged") // Liste küçük, tamamını yenilemek yeterli.
    fun listeyiGuncelle(yeniListe: List<Makine>) {
        liste = yeniListe
        notifyDataSetChanged()
    }

    @SuppressLint("NotifyDataSetChanged")
    fun adlariGuncelle(yeniAdlar: Map<String, String>) {
        adlar = yeniAdlar
        notifyDataSetChanged()
    }

    /** Kalan süreleri yeniden hesaplatmak için (veri değişmeden). */
    @SuppressLint("NotifyDataSetChanged")
    fun sureleriYenile() = notifyDataSetChanged()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SatirTutucu =
        SatirTutucu(ItemYoneticiAktifBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: SatirTutucu, position: Int) = holder.bagla(liste[position])

    override fun getItemCount(): Int = liste.size

    inner class SatirTutucu(private val b: ItemYoneticiAktifBinding) : RecyclerView.ViewHolder(b.root) {

        fun bagla(m: Makine) {
            val c = b.root.context
            val simdi = System.currentTimeMillis()

            b.makineAdi.text = m.ad
            b.makineIkonu.setImageResource(
                if (m.tur == MakineTuru.KURUTMA) R.drawable.ic_kurutma else R.drawable.ic_camasir
            )
            b.kullananAdi.text = m.kullananId?.let { adlar[it] } ?: "…"

            val baslangic = m.baslangicMs?.let { saatBicimi.format(Date(it)) } ?: "—"
            val bitis = m.bitisMs?.let { saatBicimi.format(Date(it)) } ?: "—"
            b.programZaman.text = "${m.program ?: "—"}  ·  $baslangic → $bitis"

            // Kalan süre / süresi doldu (ve "Boşalt" butonu)
            val bitisMs = m.bitisMs
            val (yazi, zemin, renk, bosaltilabilir) = when {
                bitisMs == null ->
                    Dortlu(c.getString(R.string.aktif_bitis_bilinmiyor), R.color.arizali_zemin, R.color.arizali_yazi, true)
                bitisMs <= simdi -> {
                    val gecenDk = ((simdi - bitisMs) / 60_000L).toInt()
                    Dortlu(c.getString(R.string.aktif_bitti_once, gecenDk), R.color.dolu_zemin, R.color.dolu_yazi, true)
                }
                else -> {
                    val kalanDk = ((bitisMs - simdi + 59_999L) / 60_000L).toInt()
                    Dortlu(c.getString(R.string.aktif_kalan, kalanDk), R.color.senin_zemin, R.color.senin_yazi, false)
                }
            }
            b.kalanRozeti.text = yazi
            b.kalanRozeti.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(c, zemin))
            b.kalanRozeti.setTextColor(ContextCompat.getColor(c, renk))

            b.bosaltButonu.isVisible = bosaltilabilir
            b.bosaltButonu.setOnClickListener { bosalt(m) }
        }
    }

    /** Rozet yazısı, zemin rengi, yazı rengi ve "boşaltılabilir mi" bilgisini birlikte taşımak için. */
    private data class Dortlu(val yazi: String, val zemin: Int, val renk: Int, val bosaltilabilir: Boolean)
}
