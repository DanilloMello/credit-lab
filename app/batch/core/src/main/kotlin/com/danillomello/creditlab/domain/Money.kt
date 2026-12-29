package com.danillomello.creditlab.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Precision for intermediate results. Only the final amount is rounded, to the cent. */
internal val MC = MathContext(20, RoundingMode.HALF_EVEN)

/**
 * An amount in cents. Long, never Double: 0.1 + 0.2 must be 0.3.
 * Every operation that can produce fractions of a cent rounds once, with [ROUNDING].
 */
@JvmInline
value class Money(val cents: Long) : Comparable<Money> {
    operator fun plus(other: Money) = Money(Math.addExact(cents, other.cents))

    operator fun minus(other: Money) = Money(Math.subtractExact(cents, other.cents))

    /** Multiplies by a fraction (a rate, days / 30, 1 / n...) and rounds to the cent. */
    operator fun times(factor: BigDecimal): Money = of(toBigDecimal().multiply(factor, MC))

    /** Splits into [n] parts, rounded to the cent; the caller decides who absorbs the residual. */
    operator fun div(n: Int): Money = of(toBigDecimal().divide(BigDecimal(n), MC))

    override fun compareTo(other: Money) = cents.compareTo(other.cents)

    val isPositive get() = cents > 0

    fun toBigDecimal(): BigDecimal = BigDecimal.valueOf(cents, 2)

    override fun toString(): String = toBigDecimal().toPlainString()

    companion object {
        /** The rule written in the contract: from half a cent up, round up. */
        val ROUNDING = RoundingMode.HALF_UP

        val ZERO = Money(0)

        fun of(amount: BigDecimal) = Money(amount.setScale(2, ROUNDING).unscaledValue().longValueExact())

        fun of(amount: String) = of(BigDecimal(amount))
    }
}
