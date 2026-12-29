package com.danillomello.creditlab.domain   

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MoneyTest {
    @Test
    fun `adds cents with no floating point error`() {
        assertEquals(Money.of("0.30"), Money.of("0.10") + Money.of("0.20"))
    }

    @Test
    fun `rounds half a cent up, once`() {
        listOf(
            "10.005" to "10.01",
            "10.004999" to "10.00",
            "-10.005" to "-10.01",
            "888.48787" to "888.49",
        ).forEach { (raw, want) ->
            assertEquals(Money.of(want), Money.of(BigDecimal(raw)), raw)
        }
    }
 
    @Test
    fun `multiplies by a rate and rounds the result`() {
        assertEquals(Money.of("17.77"), Money.of("888.49") * BigDecimal("0.02")) // 17.7698
    }

    @Test
    fun `splitting leaves a residual someone must absorb`() {
        val part = Money.of("100.00") / 3
        assertEquals(Money.of("33.33"), part)
        assertEquals(Money.of("0.01"), Money.of("100.00") - part - part - part)
    }

    @Test
    fun `overflow fails instead of wrapping around`() {
        assertFailsWith<ArithmeticException> { Money(Long.MAX_VALUE) + Money(1) }
    }

    @Test
    fun `rate pro rata is linear over a 30-day month`() {
        assertEquals(0, BigDecimal("0.005").compareTo(Rate.percent("1").proRata(15)))
        assertFailsWith<IllegalArgumentException> { Rate(BigDecimal("-0.01")) }
    }

    @Test
    fun `days360 counts every month as 30 days`() {
        listOf(
            Triple("2026-01-15", "2026-02-15", 30),
            Triple("2026-02-15", "2026-03-15", 30),
            Triple("2026-01-15", "2026-03-01", 46),
            Triple("2026-01-31", "2026-02-28", 28),
            Triple("2026-12-10", "2027-01-10", 30),
        ).forEach { (from, to, want) ->
            assertEquals(want, days360(LocalDate.parse(from), LocalDate.parse(to)), "$from -> $to")
        }
    }
}
