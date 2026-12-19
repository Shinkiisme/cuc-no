package com.debtflow.core.domain.model

import kotlin.math.abs

/**
 * Overflow-safe integer VND arithmetic and formatting utilities.
 * Money in DebtFlow is strictly represented as [Long] in VND (never Float/Double).
 */
object MoneyVnd {
    fun safeAddVnd(a: Long, b: Long): Long = Math.addExact(a, b)

    fun safeSubVnd(a: Long, b: Long): Long = Math.subtractExact(a, b)

    fun safeMulVnd(a: Long, b: Long): Long = Math.multiplyExact(a, b)

    fun safeSumVnd(values: Iterable<Long>): Long {
        var total = 0L
        for (value in values) {
            total = safeAddVnd(total, value)
        }
        return total
    }

    /**
     * Formats integer VND values using Vietnamese dot thousands separators and the `đ` suffix.
     * Examples: `215000 -> "215.000đ"`, `-155000 -> "−155.000đ"`, `0 -> "0đ"`.
     */
    fun formatVnd(amount: Long): String {
        if (amount == Long.MIN_VALUE) {
            return "−9.223.372.036.854.775.808đ"
        }
        val sign = if (amount < 0L) "−" else ""
        val digits = abs(amount).toString()
        val grouped = buildString(digits.length + digits.length / 3) {
            for (i in digits.indices) {
                if (i > 0 && (digits.length - i) % 3 == 0) {
                    append('.')
                }
                append(digits[i])
            }
        }
        return "$sign${grouped}đ"
    }
}
