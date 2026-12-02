package com.kopuk.app

import android.app.Application
import com.kopuk.app.bildirim.ArizaIptalIscisi

/**
 * Uygulama başlarken bir kez çalışır: tüm ekranlar için internet uyarısını kurar (adım 7.1)
 * ve arıza iptali kontrolünü planlar (7.3).
 */
class KopukUygulamasi : Application() {
    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(BaglantiUyarisi())
        // 7.3: arıza yüzünden iptal edilen rezervasyonlar için arka plan kontrolü
        ArizaIptalIscisi.planla(this)
    }
}
