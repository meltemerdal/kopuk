package com.kopuk.app

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.kopuk.app.databinding.ItemCamasirhaneBinding
import com.kopuk.app.model.Camasirhane

/** Yönetici çamaşırhane listesi (adım 6B.5): her satırda düzenle ve sil butonları. */
class CamasirhaneAdapter(
    private val duzenle: (Camasirhane) -> Unit,
    private val sil: (Camasirhane) -> Unit,
) : RecyclerView.Adapter<CamasirhaneAdapter.SatirTutucu>() {

    private var liste: List<Camasirhane> = emptyList()

    @SuppressLint("NotifyDataSetChanged") // Liste küçük, tamamını yenilemek yeterli.
    fun listeyiGuncelle(yeniListe: List<Camasirhane>) {
        liste = yeniListe
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SatirTutucu =
        SatirTutucu(ItemCamasirhaneBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: SatirTutucu, position: Int) = holder.bagla(liste[position])

    override fun getItemCount(): Int = liste.size

    inner class SatirTutucu(private val b: ItemCamasirhaneBinding) : RecyclerView.ViewHolder(b.root) {
        fun bagla(c: Camasirhane) {
            b.camasirhaneAdi.text = c.ad.ifBlank { c.id }
            b.camasirhaneBilgisi.text = b.root.context.getString(
                R.string.camasirhane_satir_bilgi,
                c.blok.ifBlank { c.id },
                c.konum.ifBlank { "—" },
            )
            b.duzenleButonu.setOnClickListener { duzenle(c) }
            b.silButonu.setOnClickListener { sil(c) }
        }
    }
}
