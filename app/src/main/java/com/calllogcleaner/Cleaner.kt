package com.calllogcleaner

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog.Calls
import java.io.IOException

data class Preview(val toDelete: Int, val toKeep: Int)

/** All call log access. Synchronized so the screen and the background job never overlap. */
object Cleaner {
    private const val DELETE_BATCH = 400

    val PERMISSIONS = arrayOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG)

    fun hasPermission(context: Context): Boolean =
        PERMISSIONS.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    @Synchronized
    fun preview(context: Context, deleteMissed: Boolean = Prefs(context).deleteMissed): Preview {
        val (doomed, kept) = partition(context, deleteMissed)
        return Preview(doomed.size, kept)
    }

    /**
     * Deletes every call that is neither protected nor restored, leaving missed calls alone
     * unless the user chose to delete them. Returns how many were deleted.
     */
    @Synchronized
    fun clean(context: Context): Int {
        val prefs = Prefs(context)
        val (doomed, _) = partition(context, prefs.deleteMissed)
        // History is written first: if saving fails, nothing gets deleted.
        if (prefs.keepHistory && doomed.isNotEmpty()) History(context).add(doomed.map { it.second })

        var deleted = 0
        doomed.map { it.first }.chunked(DELETE_BATCH).forEach { ids ->
            val placeholders = ids.joinToString(",") { "?" }
            deleted += context.contentResolver.delete(
                Calls.CONTENT_URI,
                "${Calls._ID} IN ($placeholders)",
                ids.map { it.toString() }.toTypedArray(),
            )
        }
        // Runs that find nothing (such as the one our own delete triggers) keep the last real result.
        if (deleted > 0) prefs.recordRun(System.currentTimeMillis(), deleted)
        return deleted
    }

    /** Puts a call back into the phone's call log and protects it from future cleaning. */
    @Synchronized
    fun restore(context: Context, entry: CallEntry) {
        val prefs = Prefs(context)
        val values = ContentValues().apply {
            put(Calls.NUMBER, entry.number)
            put(Calls.DATE, entry.date)
            put(Calls.TYPE, entry.type)
            put(Calls.DURATION, entry.duration)
            put(Calls.NUMBER_PRESENTATION, entry.presentation)
            put(Calls.PHONE_ACCOUNT_COMPONENT_NAME, entry.accountComponent)
            put(Calls.PHONE_ACCOUNT_ID, entry.accountId)
            put(Calls.NEW, 0)
        }
        // Mark first, so a cleaning run can never see the call without its mark.
        prefs.restoredKeys = prefs.restoredKeys + entry.key
        context.contentResolver.insert(Calls.CONTENT_URI, values)
            ?: throw IOException("Call log rejected the restored entry")
        History(context).remove(entry)
    }

    @Synchronized
    fun clearHistory(context: Context) = History(context).clear()

    /** Returns the (id, entry) pairs to delete, and the number of calls to keep. */
    private fun partition(context: Context, deleteMissed: Boolean): Pair<List<Pair<Long, CallEntry>>, Int> {
        val prefs = Prefs(context)
        val protectedNumbers = prefs.protectedNumbers
        val restored = prefs.restoredKeys
        val columns = arrayOf(
            Calls._ID,
            Calls.NUMBER,
            Calls.CACHED_NAME,
            Calls.DATE,
            Calls.TYPE,
            Calls.DURATION,
            Calls.NUMBER_PRESENTATION,
            Calls.PHONE_ACCOUNT_COMPONENT_NAME,
            Calls.PHONE_ACCOUNT_ID,
        )
        val doomed = mutableListOf<Pair<Long, CallEntry>>()
        var kept = 0
        val cursor = context.contentResolver.query(Calls.CONTENT_URI, columns, null, null, null)
            ?: throw IOException("Call log is unavailable")
        cursor.use {
            while (it.moveToNext()) {
                val entry = CallEntry(
                    number = it.getString(1).orEmpty(),
                    name = it.getString(2),
                    date = it.getLong(3),
                    type = it.getInt(4),
                    duration = it.getLong(5),
                    presentation = it.getInt(6),
                    accountComponent = it.getString(7),
                    accountId = it.getString(8),
                )
                val keptAsMissed = !deleteMissed && entry.type == Calls.MISSED_TYPE
                if (keptAsMissed || entry.key in restored ||
                    Numbers.isProtected(entry.number, protectedNumbers)
                ) {
                    kept++
                } else {
                    doomed.add(it.getLong(0) to entry)
                }
            }
        }
        return doomed to kept
    }
}
