package com.calllogcleaner

import android.content.Context
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Backup for [WatchService]: cleans every 15 minutes in case the phone stopped the service. */
class CleanWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        val context = applicationContext
        if (!Prefs(context).autoClean || !Cleaner.hasPermission(context)) return Result.success()
        WatchService.sync(context)
        return try {
            Cleaner.clean(context)
            Result.success()
        } catch (e: Exception) {
            Log.e("CleanWorker", "Cleaning failed", e)
            Result.retry()
        }
    }

    companion object {
        private const val NAME = "auto-clean"
        private const val MINUTES = 15L

        /** WorkManager keeps the schedule across app restarts and reboots. */
        fun schedule(context: Context, enabled: Boolean) {
            val manager = WorkManager.getInstance(context)
            if (enabled) {
                val request = PeriodicWorkRequestBuilder<CleanWorker>(MINUTES, TimeUnit.MINUTES).build()
                manager.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
            } else {
                manager.cancelUniqueWork(NAME)
            }
        }
    }
}
