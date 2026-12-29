package com.danillomello.creditlab.domain

import java.math.BigDecimal
import java.time.LocalDate

/** A rate as a fraction: 1% is Rate("0.01"). BigDecimal, never Double. */
@JvmInline
value class Rate(val value: BigDecimal) {
    init {
        require(value.signum() >= 0) { "rate must not be negative: $value" }
    }

    /**
     * The share of a monthly rate for [days] days, linear over a 30-day commercial month.
     * 1% a month for 15 days is 0.5%.
     */
    fun proRata(days: Int): BigDecimal = value.multiply(BigDecimal(days)).divide(BigDecimal(30), MC)

    override fun toString(): String = value.movePointRight(2).stripTrailingZeros().toPlainString() + "%"

    companion object {
        val ZERO = Rate(BigDecimal.ZERO)

        fun percent(p: String) = Rate(BigDecimal(p).movePointLeft(2))
    }
}

/**
 * Days between two dates in the 30E/360 convention: every month has 30 days.
 * 15 Jan to 15 Feb is 30 days, and so is 15 Feb to 15 Mar.
 */
fun days360(from: LocalDate, to: LocalDate): Int {
    val d1 = minOf(from.dayOfMonth, 30)
    val d2 = minOf(to.dayOfMonth, 30)
    return (to.year - from.year) * 360 + (to.monthValue - from.monthValue) * 30 + (d2 - d1)
}
