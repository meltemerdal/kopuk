package com.kopuk.app

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.kopuk.app.databinding.ItemRezervasyonBinding
import com.kopuk.app.model.Rezervasyon
import com.kopuk.app.model.RezervasyonDurumu
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Rezervasyonlarım ekranındaki kart listesi adaptörü (adım 4.4, 4.5, 4.6).
 */
class RezervasyonAdapter(
    private val qrBaslatTiklandi: (Rezervasyon) -> Unit,
    private val saatDegistirTiklandi: (Rezervasyon) -> Unit,
    private val iptalTiklandi: (Rezervasyon) -> Unit,
) : RecyclerView.Adapter<RezervasyonAdapter.RezervasyonViewHolder>() {

    companion object {
        private val TARIH_SAAT_BICIMI: DateTimeFormatter =
            DateTimeFormatter.ofPattern("d MMM · HH:mm", Locale.forLanguageTag("tr"))
    }

    private var rezervasyonlar: List<Rezervasyon> = emptyList()

    @SuppressLint("NotifyDataSetChanged")
    fun listeyiGuncelle(yeniListe: List<Rezervasyon>) {
        rezervasyonlar = yeniListe
        notifyDataSetChanged()
    }

    fun rezervasyonGetir(position: Int): Rezervasyon? = rezervasyonlar.getOrNull(position)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RezervasyonViewHolder {
        val binding = ItemRezervasyonBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return RezervasyonViewHolder(binding)
    }

    override fun onBindViewHolder(holder: RezervasyonViewHolder, position: Int) {
        holder.bagla(rezervasyonlar[position])
    }

    override fun getItemCount(): Int = rezervasyonlar.size

    private data class DurumGorunumu(
        @param:StringRes val yazi: Int,
        @param:ColorRes val zemin: Int,
        @param:ColorRes val renk: Int,
    )

    private fun gorunumSec(durum: RezervasyonDurumu) = when (durum) {
        RezervasyonDurumu.BEKLIYOR ->
            DurumGorunumu(R.string.rez_durum_bekliyor, R.color.senin_zemin, R.color.senin_yazi)
        RezervasyonDurumu.BASLADI ->
            DurumGorunumu(R.string.rez_durum_basladi, R.color.bos_zemin, R.color.bos_yazi)
        RezervasyonDurumu.TAMAMLANDI ->
            DurumGorunumu(R.string.rez_durum_tamamlandi, R.color.bos_zemin, R.color.bos_yazi)
        RezervasyonDurumu.IPTAL ->
            DurumGorunumu(R.string.rez_durum_iptal, R.color.arizali_zemin, R.color.arizali_yazi)
        RezervasyonDurumu.SURESI_DOLDU ->
            DurumGorunumu(R.string.rez_durum_suresi_doldu, R.color.dolu_zemin, R.color.dolu_yazi)
    }

    inner class RezervasyonViewHolder(private val binding: ItemRezervasyonBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bagla(rezervasyon: Rezervasyon) {
            val context = binding.root.context
            val gorunum = gorunumSec(rezervasyon.durum)
            val zemin = ColorStateList.valueOf(ContextCompat.getColor(context, gorunum.zemin))
            val renk = ContextCompat.getColor(context, gorunum.renk)

            binding.makineAdi.text = rezervasyon.makineAdi
            binding.durumRozeti.setText(gorunum.yazi)
            binding.durumRozeti.backgroundTintList = zemin
            binding.durumRozeti.setTextColor(renk)

            binding.tarihSaat.text = rezervasyon.baslangicTarihSaati().format(TARIH_SAAT_BICIMI)
            binding.programBilgisi.text = context.getString(
                R.string.rezervasyon_program_sure,
                rezervasyon.program,
                rezervasyon.sureDakika,
            )

            // 7.3: makine arızalandığı için iptal edildiyse nedenini göster.
            binding.arizaIptalNotu.isVisible = rezervasyon.arizaIleIptalMi
            binding.silmeIpucu.isVisible = rezervasyon.solaKaydirilipSilinebilirMi

            binding.islemSatiri.isVisible = rezervasyon.degistirilebilirMi
            binding.qrBaslatButonu.setOnClickListener { qrBaslatTiklandi(rezervasyon) }
            binding.saatDegistirButonu.setOnClickListener { saatDegistirTiklandi(rezervasyon) }
            binding.iptalButonu.setOnClickListener { iptalTiklandi(rezervasyon) }
        }
    }
}
