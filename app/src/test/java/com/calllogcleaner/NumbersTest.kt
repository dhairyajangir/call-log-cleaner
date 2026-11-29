package com.calllogcleaner

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NumbersTest {
    private val saved = "+91 98765 43210"

    @Test
    fun matchesSameNumberInDifferentFormats() {
        listOf("9876543210", "09876543210", "+919876543210", "(987) 654-3210", "0091 9876543210")
            .forEach { assertTrue(it, Numbers.matches(saved, it)) }
    }

    @Test
    fun rejectsSimilarLookingNumber() {
        assertFalse(Numbers.matches(saved, "9876543211"))
        assertFalse(Numbers.matches(saved, "8876543210"))
    }

    @Test
    fun shortNumbersMustMatchExactly() {
        assertTrue(Numbers.matches("121", "121"))
        assertFalse(Numbers.matches("121", "1121"))
        assertFalse(Numbers.matches("543210", saved))
    }

    @Test
    fun hiddenNumbersAreNeverProtected() {
        assertFalse(Numbers.matches("", saved))
        assertFalse(Numbers.matches("", ""))
        assertFalse(Numbers.isProtected("", listOf(saved)))
    }

    @Test
    fun protectedWhenAnyEntryMatches() {
        assertTrue(Numbers.isProtected("09876543210", listOf("121", saved)))
        assertFalse(Numbers.isProtected("09876543210", emptyList()))
    }

    @Test
    fun validatesInput() {
        assertTrue(Numbers.isValid("121"))
        assertFalse(Numbers.isValid("12"))
        assertFalse(Numbers.isValid("abc"))
    }
}
