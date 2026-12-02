package com.kopuk.app

import android.app.Activity
import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.annotation.StringRes
import android.widget.Toast
import com.google.android.material.snackbar.Snackbar
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestoreException

/**
 * Adım 7.1 — internet bağlantısı yardımcıları.
 *
 * Firestore internet yokken önbellekteki son veriyi gösterir, yazma işlemlerini ise sıraya koyar
 * (transaction'lar hata verir, batch'ler internet gelene kadar bekler). Kullanıcı ne olduğunu
 * anlasın diye: her ekranın altında "İnternet yok" uyarısı, yazma işlemlerinden önce kontrol
 * ve anlaşılır hata mesajları.
 */

/** Telefon şu an internete bağlı mı? */
fun Context.internetVarMi(): Boolean {
    val cm = getSystemService(ConnectivityManager::class.java) ?: return true
    val ag = cm.activeNetwork ?: return false
    val ozellik = cm.getNetworkCapabilities(ag) ?: return false
    return ozellik.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

/**
 * Firestore'a yazan bir işlemden önce çağrılır. İnternet yoksa uyarı gösterip false döner.
 * (İnternet yokken batch yazma sessizce sıraya girer ve buton sonsuza kadar "bekliyor" kalırdı.)
 */
fun Activity.internetGerekli(): Boolean {
    if (internetVarMi()) return true
    Toast.makeText(this, R.string.internet_gerekli, Toast.LENGTH_LONG).show()
    return false
}

/** Hata için kullanıcıya gösterilecek mesaj: bağlantı sorunuysa anlaşılır metin, değilse ayrıntı. */
fun Context.hataMesaji(hata: Exception): String {
    val baglantiHatasi = hata is FirebaseNetworkException ||
        (hata is FirebaseFirestoreException && hata.code == FirebaseFirestoreException.Code.UNAVAILABLE) ||
        !internetVarMi()
    return if (baglantiHatasi) {
        getString(R.string.hata_internet)
    } else {
        getString(R.string.hata_bilinmeyen, hata.localizedMessage)
    }
}

/**
 * Açık olan ekranın altında, internet gidince "İnternet yok" şeridi gösterir; gelince kaldırır.
 * [KopukUygulamasi] her ekran için kendiliğinden kurar, ekranlara ayrıca kod eklemeye gerek yok.
 */
class BaglantiUyarisi : Application.ActivityLifecycleCallbacks {

    private val anaIs = Handler(Looper.getMainLooper())
    private var izlenen: Activity? = null
    private var serit: Snackbar? = null

    private val geriCagirim = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = durumuGuncelle()
        override fun onLost(network: Network) = durumuGuncelle()
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = durumuGuncelle()
    }

    override fun onActivityResumed(activity: Activity) {
        izlenen = activity
        activity.getSystemService(ConnectivityManager::class.java)
            ?.registerDefaultNetworkCallback(geriCagirim)
        durumuGuncelle()
    }

    override fun onActivityPaused(activity: Activity) {
        if (izlenen !== activity) return
        runCatching {
            activity.getSystemService(ConnectivityManager::class.java)
                ?.unregisterNetworkCallback(geriCagirim)
        }
        serit?.dismiss()
        serit = null
        izlenen = null
    }

    /** Ağ geri çağırımları arka plan iş parçacığında gelir; arayüzü ana iş parçacığında güncelle. */
    private fun durumuGuncelle() {
        anaIs.post {
            val activity = izlenen ?: return@post
            if (activity.isFinishing || activity.isDestroyed) return@post
            if (activity.internetVarMi()) {
                serit?.dismiss()
                serit = null
            } else if (serit == null) {
                val kok = activity.findViewById<View>(android.R.id.content) ?: return@post
                serit = Snackbar.make(kok, R.string.internet_yok_serit, Snackbar.LENGTH_INDEFINITE).apply {
                    // Ana sayfada alt menünün üstünde dursun.
                    activity.findViewById<View>(R.id.altMenu)?.let { anchorView = it }
                    show()
                }
            }
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}

/**
 * Boş liste yazısı. İnternet yokken Firestore'un önbelleği de boşsa liste "boş" gelir;
 * bu durumda "henüz kayıt yok" demek yanıltıcı olur, onun yerine bağlantı uyarısı gösterilir.
 */
fun TextView.bosDurumMetni(@StringRes bosMetin: Int) {
    setText(if (context.internetVarMi()) bosMetin else R.string.bos_liste_internet_yok)
}
