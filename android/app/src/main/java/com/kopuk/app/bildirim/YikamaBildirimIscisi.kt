package com.kopuk.app.bildirim

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

/**
 * WorkManager tarafından zamanı gelince çalıştırılan bildirim işçisi (adım 5.2 ve 6.4).
 * Uygulama kapalı olsa bile Android sistemi bu işçiyi tetikleyip bildirimi gösterir.
 */
class YikamaBildirimIscisi(
    context: Context,
    params: WorkerParameters,
) : Worker(context, params) {

    companion object {
        const val KEY_BILDIRIM_ID = "bildirim_id"
        const val KEY_BASLIK = "baslik"
        const val KEY_ICERIK = "icerik"
    }

    override fun doWork(): Result {
        val id = inputData.getInt(KEY_BILDIRIM_ID, 1001)
        val baslik = inputData.getString(KEY_BASLIK) ?: return Result.failure()
        val icerik = inputData.getString(KEY_ICERIK) ?: return Result.failure()

        BildirimYardimcisi.bildirimGoster(applicationContext, id, baslik, icerik)
        return Result.success()
    }
}
