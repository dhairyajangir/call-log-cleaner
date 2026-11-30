package com.calllogcleaner

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Brings instant cleaning back after a reboot or an app update. */
class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            WatchService.sync(context)
        }
    }
}
