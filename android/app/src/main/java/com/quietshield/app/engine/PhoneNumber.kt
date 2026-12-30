package com.quietshield.app.engine

/**
 * Number handling shared by the screening engine.
 *
 * Pure Kotlin (zero Android imports) so the whole decision pipeline can be
 * unit-tested on the JVM without an emulator.
 *
 * The helpers assume the *national significant number* is the last 10 digits,
 * which holds for India (+91) and North America (+1) — the two markets the
 * bundled database targets. Numbers from other regions still work, they simply
 * lose country-code based comparisons.
 */
object PhoneNumber {

    private const val NSN_LENGTH = 10

    /** Everything that looks like a digit, in order. "+91 80452-19201" -> "918045219201". */
    fun digits(raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        val builder = StringBuilder(raw.length)
        for (ch in raw) {
            if (ch.isDigit()) builder.append(ch)
        }
        return builder.toString()
    }

    /** Digit string with a leading "+" when the caller supplied an international prefix. */
    fun canonical(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        val d = digits(trimmed)
        if (d.isEmpty()) return ""
        val looksInternational = trimmed.startsWith("+") || d.startsWith("00")
        val stripped = if (d.startsWith("00") && d.length > 2) d.substring(2) else d
        return if (looksInternational) "+$stripped" else stripped
    }

    /** The last 10 digits — the part people actually compare between two numbers. */
    fun nationalSignificant(number: String?): String {
        val d = digits(number)
        return if (d.length > NSN_LENGTH) d.takeLast(NSN_LENGTH) else d
    }

    /** Country code guess: everything before the final 10 digits, minus padding zeros. */
    fun countryCode(number: String?): String {
        val d = digits(number)
        if (d.length <= NSN_LENGTH) return ""
        return d.dropLast(NSN_LENGTH).trimStart('0')
    }

    /** True when two numbers refer to the same line, with or without a country code. */
    fun matches(a: String?, b: String?): Boolean {
        val da = digits(a)
        val db = digits(b)
        if (da.isEmpty() || db.isEmpty()) return false
        if (da == db) return true
        val na = nationalSignificant(da)
        val nb = nationalSignificant(db)
        return na.length >= 7 && na == nb
    }

    /** Neighbour-spoofing check: do both numbers start with the same subscriber prefix? */
    fun sharesPrefix(a: String?, b: String?, length: Int): Boolean {
        val na = nationalSignificant(a)
        val nb = nationalSignificant(b)
        if (na.length < length + 3 || nb.length < length + 3) return false
        return na.take(length) == nb.take(length)
    }

    /** A number a real network could plausibly deliver: 7..15 digits. */
    fun isPlausible(number: String?): Boolean {
        val d = digits(number)
        return d.length in 7..15
    }

    /** Length of the longest run of one repeated digit ("99999" -> 5). */
    fun longestRepeatRun(number: String?): Int {
        val d = digits(number)
        var best = 0
        var run = 0
        var previous = ' '
        for (ch in d) {
            run = if (ch == previous) run + 1 else 1
            previous = ch
            if (run > best) best = run
        }
        return best
    }

    /** Machine-dialled patterns such as 1234567890 or 9876543210. */
    fun hasSequence(number: String?, minRun: Int = 6): Boolean {
        val d = digits(number)
        if (d.length < minRun) return false
        var ascending = 1
        var descending = 1
        for (index in 1 until d.length) {
            val delta = d[index] - d[index - 1]
            ascending = if (delta == 1) ascending + 1 else 1
            descending = if (delta == -1) descending + 1 else 1
            if (ascending >= minRun || descending >= minRun) return true
        }
        return false
    }

    /** True when the caller's country code differs from the user's own. */
    fun isInternational(caller: String?, own: String?): Boolean {
        val callerCode = countryCode(caller)
        val ownCode = countryCode(own)
        if (callerCode.isEmpty() || ownCode.isEmpty()) return false
        return callerCode != ownCode
    }

    /** "+91 80452 19201" style display string. Falls back to the raw digits. */
    fun display(number: String?): String {
        val d = digits(number)
        if (d.isEmpty()) return ""
        val code = countryCode(d)
        if (code.isNotEmpty()) {
            val nsn = d.takeLast(NSN_LENGTH)
            return "+$code ${nsn.take(5)} ${nsn.drop(5)}"
        }
        if (d.length == NSN_LENGTH) return "${d.take(5)} ${d.drop(5)}"
        return d
    }
}
