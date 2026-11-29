package com.calllogcleaner

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import org.json.JSONArray
import org.json.JSONException
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** Deleted calls, newest first, stored as JSON in private app storage. */
class History(context: Context) {
    private val file = File(context.applicationContext.filesDir, "history.json")

    fun load(): List<CallEntry> = synchronized(LOCK) { read() }

    /** Throws if the entries could not be written, so the caller can abort the delete. */
    fun add(entries: List<CallEntry>) = synchronized(LOCK) {
        // New entries come first, so the cap only ever drops old history, never calls about to be deleted.
        val merged = (entries + read()).distinctBy { it.key }.take(maxOf(MAX_ENTRIES, entries.size))
        save(merged.sortedByDescending { it.date })
    }

    fun remove(entry: CallEntry) = synchronized(LOCK) {
        save(read().filterNot { it.key == entry.key })
    }

    fun clear() {
        synchronized(LOCK) {
            AtomicFile(file).delete()
            File(file.path + ".bad").delete()
        }
    }

    private fun read(): List<CallEntry> {
        val text = try {
            String(AtomicFile(file).readFully(), Charsets.UTF_8)
        } catch (e: FileNotFoundException) {
            return emptyList()
        }
        return try {
            val array = JSONArray(text)
            List(array.length()) { CallEntry.fromJson(array.getJSONObject(it)) }
        } catch (e: JSONException) {
            // Keep the unreadable file for recovery instead of overwriting it.
            Log.e(TAG, "History file is unreadable, setting it aside", e)
            if (!file.renameTo(File(file.path + ".bad"))) throw IOException("Cannot move bad history", e)
            emptyList()
        }
    }

    private fun save(entries: List<CallEntry>) {
        val array = JSONArray()
        entries.forEach { array.put(it.toJson()) }
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try {
            stream.write(array.toString().toByteArray(Charsets.UTF_8))
            stream.fd.sync()
            atomic.finishWrite(stream)
        } catch (e: IOException) {
            atomic.failWrite(stream)
            throw e
        }
    }

    companion object {
        const val MAX_ENTRIES = 2000
        private const val TAG = "History"
        private val LOCK = Any()
    }
}
