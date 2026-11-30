package com.calllogcleaner

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.CallLog.Calls
import android.provider.Settings
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.Date
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val background = Executors.newSingleThreadExecutor()
    private lateinit var prefs: Prefs
    private lateinit var header: View
    private val adapter = HistoryAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)

        // One scrolling list: all controls sit in its header, history rows below.
        val padding = (16 * resources.displayMetrics.density).toInt()
        val list = ListView(this).apply {
            setPadding(padding, 0, padding, padding)
            clipToPadding = false
            itemsCanFocus = true
            divider = null
        }
        header = layoutInflater.inflate(R.layout.header, list, false)
        list.addHeaderView(header, null, false)
        list.adapter = adapter
        setContentView(list)

        bind<Button>(R.id.grantButton).setOnClickListener { requestPermissions(Cleaner.PERMISSIONS, 1) }
        bind<Button>(R.id.settingsButton).setOnClickListener {
            val uri = Uri.fromParts("package", packageName, null)
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
        }
        bind<Button>(R.id.addButton).setOnClickListener { addNumber() }
        bind<EditText>(R.id.numberInput).setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) addNumber()
            false
        }
        bind<Switch>(R.id.autoSwitch).setOnClickListener { toggleAuto() }
        bind<Switch>(R.id.missedSwitch).setOnClickListener { toggleMissed() }
        bind<Button>(R.id.backgroundButton).setOnClickListener { askToRunInBackground() }
        bind<Switch>(R.id.historySwitch).setOnClickListener {
            prefs.keepHistory = bind<Switch>(R.id.historySwitch).isChecked
        }
        bind<Button>(R.id.cleanButton).setOnClickListener { cleanNow() }
        bind<Button>(R.id.clearButton).setOnClickListener { confirmClear() }

        if (savedInstanceState == null && !Cleaner.hasPermission(this)) {
            requestPermissions(Cleaner.PERMISSIONS, 1)
        }
    }

    override fun onResume() {
        super.onResume()
        // Re-asserts background cleaning in case the system stopped it (for example after a force stop).
        if (prefs.autoClean) CleanWorker.schedule(this, true)
        WatchService.sync(this)
        refresh()
    }

    override fun onDestroy() {
        background.shutdown()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        WatchService.sync(this)
        refresh()
    }

    private fun <T : View> bind(id: Int): T = header.findViewById(id)

    private fun refresh() {
        val granted = Cleaner.hasPermission(this)
        bind<View>(R.id.permissionBox).visibility = if (granted) View.GONE else View.VISIBLE
        bind<Switch>(R.id.autoSwitch).apply {
            isEnabled = granted || prefs.autoClean
            isChecked = prefs.autoClean
        }
        bind<Switch>(R.id.missedSwitch).isChecked = prefs.deleteMissed
        bind<View>(R.id.backgroundBox).visibility =
            if (prefs.autoClean && !runsUnrestricted()) View.VISIBLE else View.GONE
        bind<Switch>(R.id.historySwitch).isChecked = prefs.keepHistory
        bind<Button>(R.id.cleanButton).isEnabled = granted
        bind<TextView>(R.id.lastRun).text = if (prefs.lastRunAt == 0L) {
            getString(R.string.never_run)
        } else {
            val time = DateUtils.getRelativeTimeSpanString(prefs.lastRunAt)
            getString(R.string.last_run, time, prefs.lastRunDeleted)
        }
        showProtected()
        inBackground({ History(applicationContext).load() }) { entries ->
            adapter.entries = entries
            adapter.notifyDataSetChanged()
            bind<View>(R.id.historyEmpty).visibility = if (entries.isEmpty()) View.VISIBLE else View.GONE
            bind<Button>(R.id.clearButton).isEnabled = entries.isNotEmpty()
        }
    }

    private fun showProtected() {
        val container = bind<LinearLayout>(R.id.protectedList)
        container.removeAllViews()
        val numbers = prefs.protectedNumbers.sorted()
        if (numbers.isEmpty()) {
            container.addView(TextView(this).apply { setText(R.string.no_protected) })
        }
        numbers.forEach { number ->
            val row = layoutInflater.inflate(R.layout.row, container, false)
            row.findViewById<TextView>(R.id.rowText).text = number
            row.findViewById<Button>(R.id.rowButton).apply {
                setText(R.string.remove)
                contentDescription = "${getString(R.string.remove)} $number"
                setOnClickListener {
                    prefs.protectedNumbers = prefs.protectedNumbers - number
                    showProtected()
                }
            }
            container.addView(row)
        }
    }

    private fun addNumber() {
        val input = bind<EditText>(R.id.numberInput)
        val number = input.text.toString().trim()
        when {
            !Numbers.isValid(number) -> input.error = getString(R.string.invalid_number)
            Numbers.isProtected(number, prefs.protectedNumbers) ->
                input.error = getString(R.string.already_protected)
            else -> {
                prefs.protectedNumbers = prefs.protectedNumbers + number
                input.text.clear()
                input.error = null
                showProtected()
            }
        }
    }

    private fun toggleAuto() {
        val switch = bind<Switch>(R.id.autoSwitch)
        if (!switch.isChecked) {
            setAuto(false)
            return
        }
        // Stays off until the user has seen what will be deleted and agreed.
        switch.isChecked = false
        confirmDelete(getString(R.string.confirm_auto), R.string.enable) {
            setAuto(true)
            if (!runsUnrestricted()) askToRunInBackground()
        }
    }

    private fun toggleMissed() {
        val switch = bind<Switch>(R.id.missedSwitch)
        // Only turning it on while instant delete runs removes calls right away, so only that asks.
        if (!switch.isChecked || !prefs.autoClean) {
            setDeleteMissed(switch.isChecked)
            return
        }
        switch.isChecked = false
        confirmDelete(getString(R.string.confirm_missed), R.string.enable, deleteMissed = true) {
            setDeleteMissed(true)
        }
    }

    private fun setDeleteMissed(enabled: Boolean) {
        prefs.deleteMissed = enabled
        WatchService.sync(this)
        refresh()
    }

    private fun runsUnrestricted(): Boolean =
        getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

    /** Asks Android to stop battery saving from shutting the app down. Fine for a sideloaded app. */
    @SuppressLint("BatteryLife")
    private fun askToRunInBackground() {
        val request = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.fromParts("package", packageName, null),
        )
        try {
            startActivity(request)
        } catch (e: ActivityNotFoundException) {
            Log.w("MainActivity", "No battery exemption screen", e)
            toast(getString(R.string.background_manual))
        }
    }

    private fun setAuto(enabled: Boolean) {
        prefs.autoClean = enabled
        CleanWorker.schedule(this, enabled)
        WatchService.sync(this)
        refresh()
    }

    private fun cleanNow() = confirmDelete(null, R.string.delete) {
        inBackground({ Cleaner.clean(applicationContext) }) { count ->
            toast(getString(R.string.deleted_count, count))
            refresh()
        }
    }

    private fun confirmDelete(
        extra: String?,
        action: Int,
        deleteMissed: Boolean = prefs.deleteMissed,
        onConfirm: () -> Unit,
    ) {
        inBackground({ Cleaner.preview(applicationContext, deleteMissed) }) { preview ->
            val warning = if (prefs.keepHistory) R.string.confirm_restorable else R.string.confirm_permanent
            val message = listOfNotNull(
                extra,
                getString(R.string.confirm_counts, preview.toDelete, preview.toKeep),
                if (deleteMissed) null else getString(R.string.confirm_missed_kept),
                getString(warning),
                if (prefs.protectedNumbers.isEmpty()) getString(R.string.confirm_no_protected) else null,
            ).joinToString("\n\n")
            AlertDialog.Builder(this)
                .setTitle(R.string.confirm_title)
                .setMessage(message)
                .setPositiveButton(action) { _, _ -> onConfirm() }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    private fun confirmClear() {
        AlertDialog.Builder(this)
            .setMessage(R.string.clear_history_confirm)
            .setPositiveButton(R.string.clear_history) { _, _ ->
                inBackground({ Cleaner.clearHistory(applicationContext) }) { refresh() }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun restore(entry: CallEntry) {
        if (!Cleaner.hasPermission(this)) {
            requestPermissions(Cleaner.PERMISSIONS, 1)
            return
        }
        inBackground({ Cleaner.restore(applicationContext, entry) }) {
            toast(getString(R.string.restored))
            refresh()
        }
    }

    private fun <T> inBackground(work: () -> T, done: (T) -> Unit) {
        if (background.isShutdown) return
        background.execute {
            val result = runCatching(work)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.onSuccess(done).onFailure {
                    Log.e("MainActivity", "Operation failed", it)
                    toast(getString(R.string.failed))
                }
            }
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private inner class HistoryAdapter : BaseAdapter() {
        var entries: List<CallEntry> = emptyList()

        override fun getCount() = entries.size
        override fun getItem(position: Int) = entries[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = convertView ?: layoutInflater.inflate(R.layout.row, parent, false)
            val entry = entries[position]
            val who = entry.number.ifEmpty { getString(R.string.unknown_number) }
            val title = entry.name?.takeIf { it.isNotBlank() }?.let { "$it\n$who" } ?: who
            val date = Date(entry.date)
            val day = DateFormat.getMediumDateFormat(this@MainActivity).format(date)
            val clock = DateFormat.getTimeFormat(this@MainActivity).format(date)
            val type = getString(
                when (entry.type) {
                    Calls.INCOMING_TYPE -> R.string.type_incoming
                    Calls.OUTGOING_TYPE -> R.string.type_outgoing
                    Calls.MISSED_TYPE -> R.string.type_missed
                    Calls.REJECTED_TYPE -> R.string.type_rejected
                    else -> R.string.type_other
                },
            )
            val details = "$type · $day $clock · ${DateUtils.formatElapsedTime(entry.duration)}"
            row.findViewById<TextView>(R.id.rowText).text = listOf(title, details).joinToString("\n")
            row.findViewById<Button>(R.id.rowButton).apply {
                setText(R.string.restore)
                contentDescription = "${getString(R.string.restore)} $who"
                setOnClickListener { restore(entry) }
            }
            return row
        }
    }
}
