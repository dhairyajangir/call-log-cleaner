package com.calllogcleaner

/** Phone number matching. Pure Kotlin so it runs in plain unit tests. */
object Numbers {
    private const val SIGNIFICANT_DIGITS = 10
    private const val MIN_DIGITS = 3

    fun digits(raw: String): String = raw.filter { it in '0'..'9' }

    fun isValid(raw: String): Boolean = digits(raw).length >= MIN_DIGITS

    /**
     * Numbers with 10 or more digits match on their last 10, so country codes and
     * leading zeros are ignored. Shorter numbers must match exactly.
     */
    fun matches(a: String, b: String): Boolean {
        val x = digits(a)
        val y = digits(b)
        if (x.isEmpty() || y.isEmpty()) return false
        if (x.length >= SIGNIFICANT_DIGITS && y.length >= SIGNIFICANT_DIGITS) {
            return x.takeLast(SIGNIFICANT_DIGITS) == y.takeLast(SIGNIFICANT_DIGITS)
        }
        return x == y
    }

    fun isProtected(number: String, protectedNumbers: Collection<String>): Boolean =
        protectedNumbers.any { matches(number, it) }
}
