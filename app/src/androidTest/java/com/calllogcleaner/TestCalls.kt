package com.calllogcleaner

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.provider.CallLog.Calls
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

object TestCalls {
    val protectedLog = listOf("+919876543210", "09123456789")
    val otherLog = listOf("9000000001", "9000000002", "+14155550100", "121", "")

    val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    /** Wipes the call log and app data, then inserts 2 protected and 5 unprotected calls. */
    fun seed() {
        // These tests erase the call log, so they refuse to run on a real phone.
        assertTrue("Emulator only", Build.HARDWARE == "ranchu" || Build.HARDWARE == "goldfish")
        stopBackgroundCleaning()
        context.contentResolver.delete(Calls.CONTENT_URI, null, null)
        assertEquals("Log not empty after wipe: ${dump()}", 0, numbersInLog().size)
        Prefs(context).reset()
        History(context).clear()
        Prefs(context).protectedNumbers = setOf("98765 43210", "+91 91234 56789")
        val now = System.currentTimeMillis()
        (protectedLog + otherLog).forEachIndexed { index, number ->
            insert(number, now - index * 60_000L, 10L + index)
        }
        assertEquals("Unexpected rows after seeding: ${dump()}", 7, numbersInLog().size)
    }

    fun insert(
        number: String,
        date: Long = System.currentTimeMillis(),
        duration: Long = 5L,
        type: Int = Calls.INCOMING_TYPE,
    ) {
        val presentation =
            if (number.isEmpty()) Calls.PRESENTATION_RESTRICTED else Calls.PRESENTATION_ALLOWED
        val values = ContentValues().apply {
            put(Calls.NUMBER, number)
            put(Calls.DATE, date)
            put(Calls.TYPE, type)
            put(Calls.DURATION, duration)
            put(Calls.NUMBER_PRESENTATION, presentation)
        }
        context.contentResolver.insert(Calls.CONTENT_URI, values)
    }

    /** An earlier test may have left cleaning switched on, which would delete the seeded rows. */
    private fun stopBackgroundCleaning() {
        Prefs(context).autoClean = false
        CleanWorker.schedule(context, false)
        // Stopping a service that is still starting crashes it, so let it finish starting.
        SystemClock.sleep(500)
        WatchService.sync(context)
        // Waits out a cleaning run that was already in progress.
        Cleaner.preview(context)
    }

    /** Every row as id/number/date/duration, for failure messages. */
    fun dump(): String {
        val columns = arrayOf(Calls._ID, Calls.NUMBER, Calls.DATE, Calls.DURATION)
        val rows = mutableListOf<String>()
        context.contentResolver.query(Calls.CONTENT_URI, columns, null, null, null)?.use {
            while (it.moveToNext()) {
                rows.add(columns.indices.joinToString("/") { column -> it.getString(column).orEmpty() })
            }
        }
        return rows.joinToString("; ")
    }

    fun numbersInLog(): List<String> {
        val result = mutableListOf<String>()
        val cursor = checkNotNull(
            context.contentResolver.query(Calls.CONTENT_URI, arrayOf(Calls.NUMBER), null, null, null),
        )
        cursor.use {
            while (it.moveToNext()) result.add(it.getString(0).orEmpty())
        }
        return result.sorted()
    }
}
