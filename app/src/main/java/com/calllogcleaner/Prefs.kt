package com.calllogcleaner

import android.content.Context
import android.content.SharedPreferences

class Prefs(context: Context) {
    private val store: SharedPreferences =
        context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    // SharedPreferences sets must never be mutated in place, so every read returns a copy.
    var protectedNumbers: Set<String>
        get() = store.getStringSet("protected", emptySet()).orEmpty().toSet()
        set(value) = store.edit().putStringSet("protected", value).apply()

    /** Keys of calls the user restored; the cleaner leaves these alone. */
    var restoredKeys: Set<String>
        get() = store.getStringSet("restored", emptySet()).orEmpty().toSet()
        set(value) = store.edit().putStringSet("restored", value).apply()

    var autoClean: Boolean
        get() = store.getBoolean("auto", false)
        set(value) = store.edit().putBoolean("auto", value).apply()

    var deleteMissed: Boolean
        get() = store.getBoolean("deleteMissed", false)
        set(value) = store.edit().putBoolean("deleteMissed", value).apply()

    var keepHistory: Boolean
        get() = store.getBoolean("keepHistory", true)
        set(value) = store.edit().putBoolean("keepHistory", value).apply()

    val lastRunAt: Long get() = store.getLong("lastRunAt", 0L)
    val lastRunDeleted: Int get() = store.getInt("lastRunDeleted", 0)

    fun recordRun(time: Long, deleted: Int) =
        store.edit().putLong("lastRunAt", time).putInt("lastRunDeleted", deleted).apply()

    fun reset() {
        store.edit().clear().commit()
    }
}
