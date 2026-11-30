package com.calllogcleaner

import android.provider.CallLog.Calls
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import androidx.work.ListenableWorker
import androidx.work.testing.TestWorkerBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.Executors

@RunWith(AndroidJUnit4::class)
class CleanerTest {
    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(*Cleaner.PERMISSIONS)

    private val context = TestCalls.context
    private val protectedSorted = TestCalls.protectedLog.sorted()

    @Before
    fun setUp() = TestCalls.seed()

    @Test
    fun previewCountsWithoutDeleting() {
        val preview = Cleaner.preview(context)
        assertEquals(TestCalls.dump(), Preview(toDelete = 5, toKeep = 2), preview)
        assertEquals(7, TestCalls.numbersInLog().size)
    }

    @Test
    fun deletesEverythingExceptProtectedAndSavesHistory() {
        assertEquals(5, Cleaner.clean(context))
        assertEquals(protectedSorted, TestCalls.numbersInLog())
        assertEquals(TestCalls.otherLog.sorted(), History(context).load().map { it.number }.sorted())
    }

    @Test
    fun historyOffDeletesWithoutSaving() {
        Prefs(context).keepHistory = false
        assertEquals(5, Cleaner.clean(context))
        assertEquals(protectedSorted, TestCalls.numbersInLog())
        assertEquals(emptyList<CallEntry>(), History(context).load())
    }

    @Test
    fun restoredCallReturnsAndSurvivesNextClean() {
        Cleaner.clean(context)
        val entry = History(context).load().first { it.number == "9000000001" }

        Cleaner.restore(context, entry)

        assertEquals((protectedSorted + "9000000001").sorted(), TestCalls.numbersInLog())
        assertEquals(4, History(context).load().size)
        assertEquals(0, Cleaner.clean(context))
        assertEquals(3, TestCalls.numbersInLog().size)
    }

    @Test
    fun missedCallsAreKeptByDefault() {
        TestCalls.insert("9000000008", duration = 0L, type = Calls.MISSED_TYPE)

        assertEquals(Preview(toDelete = 5, toKeep = 3), Cleaner.preview(context))
        assertEquals(5, Cleaner.clean(context))

        assertEquals((protectedSorted + "9000000008").sorted(), TestCalls.numbersInLog())
        assertEquals(5, History(context).load().size)
    }

    @Test
    fun missedCallsAreDeletedWhenChosenExceptProtected() {
        TestCalls.insert("9000000008", duration = 0L, type = Calls.MISSED_TYPE)
        TestCalls.insert("9876543210", duration = 0L, type = Calls.MISSED_TYPE)
        Prefs(context).deleteMissed = true

        assertEquals(6, Cleaner.clean(context))

        assertEquals((protectedSorted + "9876543210").sorted(), TestCalls.numbersInLog())
        assertTrue(History(context).load().any { it.number == "9000000008" })
    }

    @Test
    fun clearHistoryErasesIt() {
        Cleaner.clean(context)
        Cleaner.clearHistory(context)
        assertEquals(emptyList<CallEntry>(), History(context).load())
    }

    @Test
    fun workerDoesNothingWhenAutoCleanIsOff() {
        assertEquals(ListenableWorker.Result.success(), runWorker())
        assertEquals(7, TestCalls.numbersInLog().size)
    }

    @Test
    fun workerCleansWhenAutoCleanIsOn() {
        Prefs(context).autoClean = true
        assertEquals(ListenableWorker.Result.success(), runWorker())
        assertEquals(protectedSorted, TestCalls.numbersInLog())
    }

    private fun runWorker() =
        TestWorkerBuilder<CleanWorker>(context, Executors.newSingleThreadExecutor()).build().doWork()
}
