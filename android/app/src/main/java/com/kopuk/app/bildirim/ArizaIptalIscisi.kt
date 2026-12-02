package com.kopuk.app.bildirim

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.kopuk.app.veri.RezervasyonDeposu
import java.util.concurrent.TimeUnit

/**
 * 7.3 — Uygulama kapalıyken de "rezervasyonun arıza yüzünden iptal edildi" bildirimi gelsin diye
 * ~15 dk'da bir (Android'in izin verdiği en kısa periyot) Firestore'u kontrol eden arka plan işçisi.
 */
class ArizaIptalIscisi(
    context: Context,
    params: WorkerParameters,
) : Worker(context, params) {

    override fun doWork(): Result {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return Result.success()
        return try {
            val iptaller = Tasks.await(RezervasyonDeposu.arizaIptalleriniGetir(uid), 30, TimeUnit.SECONDS)
            ArizaIptalBildirici.isle(applicationContext, iptaller)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val IS_ADI = "kopuk_ariza_iptal_kontrolu"

        /** Uygulama her açıldığında çağrılır; iş zaten planlıysa dokunmaz (KEEP). */
        fun planla(context: Context) {
            val istek = PeriodicWorkRequestBuilder<ArizaIptalIscisi>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(IS_ADI, ExistingPeriodicWorkPolicy.KEEP, istek)
        }
    }
}
