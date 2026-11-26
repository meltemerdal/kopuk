package com.kopuk.app

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Uygulama ekranın kenarına kadar çizildiği için (edge-to-edge) içeriğin
 * durum çubuğu ve gezinme çubuğunun altında kalmaması için kenar boşluğu ekler.
 * [altDahil] false ise sadece üst ve yanlara boşluk verir.
 */
fun View.sistemCubuklarinaGoreBoslukVer(altDahil: Boolean = true) {
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val cubuklar = insets.getInsets(WindowInsetsCompat.Type.systemBars())
        v.setPadding(cubuklar.left, cubuklar.top, cubuklar.right, if (altDahil) cubuklar.bottom else 0)
        insets
    }
}
