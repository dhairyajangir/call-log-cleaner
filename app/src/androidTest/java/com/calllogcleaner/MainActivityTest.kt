package com.calllogcleaner

import android.os.SystemClock
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(*Cleaner.PERMISSIONS)

    @Before
    fun setUp() = TestCalls.seed()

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

            val deadline = SystemClock.elapsedRealtime() + 10_000
            while (TestCalls.numbersInLog().size != 3 && SystemClock.elapsedRealtime() < deadline) {
                SystemClock.sleep(200)
            }
            assertEquals((TestCalls.protectedLog + "9000000001").sorted(), TestCalls.numbersInLog())
        }
    }
}
