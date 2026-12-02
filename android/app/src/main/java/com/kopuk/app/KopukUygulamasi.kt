package com.kopuk.app

import android.app.Application

/** Uygulama başlarken bir kez çalışır: tüm ekranlar için internet uyarısını kurar (adım 7.1). */
class KopukUygulamasi : Application() {
    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(BaglantiUyarisi())
    }
}
