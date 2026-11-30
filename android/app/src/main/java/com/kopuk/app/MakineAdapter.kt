package com.kopuk.app

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.kopuk.app.databinding.ItemMakineBinding
import com.kopuk.app.model.Makine
import com.kopuk.app.model.MakineDurumu
import com.kopuk.app.model.MakineTuru

/**
 * Makine listesini RecyclerView'a bağlayan adaptör.
 * Her makine için item_makine.xml'den bir kart oluşturur ve durumuna göre renklendirir.
 * [tiklandi]: bir karta tıklanınca çağrılır (MainActivity karar verir ne olacağına).
 */
class MakineAdapter(
    private val tiklandi: (Makine) -> Unit,
) : RecyclerView.Adapter<MakineAdapter.MakineViewHolder>() {

    private var makineler: List<Makine> = emptyList()

    @SuppressLint("NotifyDataSetChanged") // Liste küçük, tamamını yenilemek yeterli.
    fun listeyiGuncelle(yeniListe: List<Makine>) {
        makineler = yeniListe
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MakineViewHolder {
        val binding = ItemMakineBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return MakineViewHolder(binding)
    }

    override fun onBindViewHolder(holder: MakineViewHolder, position: Int) {
        holder.bagla(makineler[position])
    }

    override fun getItemCount(): Int = makineler.size

    /** Durum başına rozet yazısı ve renkleri. */
    private data class DurumGorunumu(
        @param:StringRes val yazi: Int,
        @param:ColorRes val zemin: Int,
        @param:ColorRes val renk: Int,
    )

    private fun gorunumSec(durum: MakineDurumu) = when (durum) {
        MakineDurumu.BOS -> DurumGorunumu(R.string.durum_bos, R.color.bos_zemin, R.color.bos_yazi)
        MakineDurumu.DOLU -> DurumGorunumu(R.string.durum_dolu, R.color.dolu_zemin, R.color.dolu_yazi)
        MakineDurumu.SENIN -> DurumGorunumu(R.string.durum_senin, R.color.senin_zemin, R.color.senin_yazi)
        MakineDurumu.ARIZALI -> DurumGorunumu(R.string.durum_arizali, R.color.arizali_zemin, R.color.arizali_yazi)
    }

    inner class MakineViewHolder(private val binding: ItemMakineBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bagla(makine: Makine) {
            val context = binding.root.context
            val simdi = System.currentTimeMillis()
            // Adım 6.7: başkasının makinesi bitip 10 dk geçtiyse "Alınmadı" (turuncu), daha erkense "Bitti".
            val unutuldu = makine.durum == MakineDurumu.DOLU && makine.unutulduMu(simdi)
            val bitti = makine.bittiMi(simdi)
            val gorunum = when {
                unutuldu -> DurumGorunumu(R.string.durum_alinmadi, R.color.uyari_zemin, R.color.dolu_yazi)
                bitti && makine.durum == MakineDurumu.DOLU ->
                    DurumGorunumu(R.string.durum_bitti, R.color.dolu_zemin, R.color.dolu_yazi)
                else -> gorunumSec(makine.durum)
            }
            val zemin = ColorStateList.valueOf(ContextCompat.getColor(context, gorunum.zemin))
            val renk = ContextCompat.getColor(context, gorunum.renk)

            binding.makineAdi.text = makine.ad

            binding.makineIkonu.setImageResource(
                if (makine.tur == MakineTuru.KURUTMA) R.drawable.ic_kurutma else R.drawable.ic_camasir
            )
            binding.makineIkonu.backgroundTintList = zemin
            binding.makineIkonu.imageTintList = ColorStateList.valueOf(renk)

            binding.durumRozeti.setText(gorunum.yazi)
            binding.durumRozeti.backgroundTintList = zemin
            binding.durumRozeti.setTextColor(renk)

            binding.makineDetayi.text = when {
                makine.durum == MakineDurumu.BOS -> context.getString(R.string.hemen_kullanilabilir)
                makine.durum == MakineDurumu.ARIZALI -> context.getString(R.string.ariza_bildirildi)
                unutuldu -> context.getString(R.string.detay_alinmadi, makine.bitistenBeriDakika(simdi))
                bitti && makine.durum == MakineDurumu.SENIN -> context.getString(R.string.detay_senin_bitti)
                bitti -> context.getString(R.string.detay_bitti_sahibi_bekleniyor)
                makine.durum == MakineDurumu.SENIN -> context.getString(R.string.senin_kalan, kalanDakika(makine, simdi))
                else -> context.getString(R.string.kalan_dk_kaldi, kalanDakika(makine, simdi))
            }

            // Arızalı makine soluk görünsün.
            binding.root.alpha = if (makine.durum == MakineDurumu.ARIZALI) 0.7f else 1f
            binding.root.setOnClickListener { tiklandi(makine) }
        }

        /** Kalan dakikayı bağlama anındaki saate göre hesaplar (liste düzenli yenilendiği için akar). */
        private fun kalanDakika(makine: Makine, simdi: Long): Int =
            Makine.kalanDakikaHesapla(makine.durum, makine.bitisMs, simdi)
    }
}
