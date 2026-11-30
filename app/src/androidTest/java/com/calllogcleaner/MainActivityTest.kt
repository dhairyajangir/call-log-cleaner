package com.calllogcleaner

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.CallLog.Calls
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Switch
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.work.WorkManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    private companion object {
        const val INSTANT_MILLIS = 3000L
    }

    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(*Cleaner.PERMISSIONS)

    @Before
    fun setUp() {
        // Already exempt from battery saving, so no system dialog covers the screen under test.
        val command = "dumpsys deviceidle whitelist +${TestCalls.context.packageName}"
        val output = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
        TestCalls.seed()
    }

    @Test
    fun deleteMissedSwitchRemovesTheKeptMissedCall() {
        TestCalls.insert("9000000008", duration = 0L, type = Calls.MISSED_TYPE)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.findViewById<Switch>(R.id.autoSwitch).performClick() }
            SystemClock.sleep(2000)
            onView(withText(R.string.enable)).inRoot(isDialog()).perform(click())
            waitUntil { TestCalls.numbersInLog().size == 3 }
            assertTrue("9000000008" in TestCalls.numbersInLog())

            scenario.onActivity { it.findViewById<Switch>(R.id.missedSwitch).performClick() }
            SystemClock.sleep(2000)
            onView(withText(R.string.enable)).inRoot(isDialog()).perform(click())
            waitUntil { TestCalls.numbersInLog().size == 2 }

            assertEquals(TestCalls.protectedLog.sorted(), TestCalls.numbersInLog())
            assertTrue(Prefs(TestCalls.context).deleteMissed)
            scenario.onActivity { it.findViewById<Switch>(R.id.autoSwitch).performClick() }
        }
    }

    @Test
    fun addNumberThenCleanNowThroughTheScreen() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {
                it.findViewById<EditText>(R.id.numberInput).setText("9000000001")
                it.findViewById<Button>(R.id.addButton).performClick()
                assertEquals(3, it.findViewById<LinearLayout>(R.id.protectedList).childCount)
                it.findViewById<Button>(R.id.cleanButton).performClick()
            }
            // The dialog appears after a background count.
            SystemClock.sleep(2000)
            onView(withText(R.string.delete)).inRoot(isDialog()).perform(click())

            waitUntil { TestCalls.numbersInLog().size == 3 }
            assertEquals((TestCalls.protectedLog + "9000000001").sorted(), TestCalls.numbersInLog())
        }
    }

    @Test
    fun restoreButtonInHistoryListPutsTheCallBack() {
        Cleaner.clean(TestCalls.context)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            // History loads in the background; scroll to the first row once it is there.
            SystemClock.sleep(2000)
            scenario.onActivity { list(it).setSelection(1) }
            SystemClock.sleep(1000)
            scenario.onActivity {
                val list = list(it)
                val row = list.getChildAt(1 - list.firstVisiblePosition)
                row.findViewById<Button>(R.id.rowButton).performClick()
            }
            waitUntil { History(TestCalls.context).load().size == 4 }
            assertEquals(4, History(TestCalls.context).load().size)
            assertEquals(3, TestCalls.numbersInLog().size)
        }
    }

    @Test
    fun cancellingTheDialogDeletesNothing() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.findViewById<Switch>(R.id.autoSwitch).performClick() }
            SystemClock.sleep(2000)
            onView(withText(R.string.cancel)).inRoot(isDialog()).perform(click())
            SystemClock.sleep(1000)

            assertFalse(Prefs(TestCalls.context).autoClean)
            assertEquals(7, TestCalls.numbersInLog().size)
        }
    }

    @Test
    fun autoCleanSwitchSchedulesRunsAndCancels() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.findViewById<Switch>(R.id.autoSwitch).performClick() }
            SystemClock.sleep(2000)
            onView(withText(R.string.enable)).inRoot(isDialog()).perform(click())

            // The real WorkManager runs the first cleaning shortly after it is scheduled.
            waitUntil { TestCalls.numbersInLog().size == 2 }
            assertEquals(TestCalls.protectedLog.sorted(), TestCalls.numbersInLog())
            assertTrue(Prefs(TestCalls.context).autoClean)
            assertEquals(1, scheduledJobs())

            scenario.onActivity { it.findViewById<Switch>(R.id.autoSwitch).performClick() }
            waitUntil { scheduledJobs() == 0 }
            assertFalse(Prefs(TestCalls.context).autoClean)
            assertEquals(0, scheduledJobs())
        }
    }

    @Test
    fun newCallIsDeletedWithinSecondsEvenWithTheScreenClosed() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.findViewById<Switch>(R.id.autoSwitch).performClick() }
            SystemClock.sleep(2000)
            onView(withText(R.string.enable)).inRoot(isDialog()).perform(click())
            waitUntil { TestCalls.numbersInLog().size == 2 }
        }

        TestCalls.insert("9000000007")
        TestCalls.insert("9876543210", duration = 30L)
        val inserted = SystemClock.elapsedRealtime()
        waitUntil { "9000000007" !in TestCalls.numbersInLog() }
        val took = SystemClock.elapsedRealtime() - inserted

        assertFalse("9000000007" in TestCalls.numbersInLog())
        assertTrue("Took $took ms", took < INSTANT_MILLIS)
        // The two seeded protected calls plus the new protected one.
        assertEquals(3, TestCalls.numbersInLog().size)
        assertTrue(History(TestCalls.context).load().any { it.number == "9000000007" })
    }

    @Test
    fun newCallStaysWhenInstantDeleteIsOff() {
        ActivityScenario.launch(MainActivity::class.java).use {
            TestCalls.insert("9000000007")
            SystemClock.sleep(INSTANT_MILLIS)
            assertTrue("9000000007" in TestCalls.numbersInLog())
        }
    }

    private fun list(activity: MainActivity) =
        activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ListView

    private fun scheduledJobs() = WorkManager.getInstance(TestCalls.context)
        .getWorkInfosForUniqueWork("auto-clean").get()
        .count { !it.state.isFinished }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 15_000
        while (!condition() && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(200)
    }
}
