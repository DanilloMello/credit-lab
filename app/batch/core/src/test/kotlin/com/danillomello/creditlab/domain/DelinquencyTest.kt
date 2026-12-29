package com.danillomello.creditlab.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class DelinquencyTest {
    private val installment =
        Installment(1, LocalDate.parse("2026-02-15"), Money.of("788.49"), Money.of("100.00"), Money.of("9211.51"))

    private fun dueOn(day: String) = amountDue(installment, LocalDate.parse(day), LatePolicy.STANDARD)

    @Test
    fun `on time or early, only the installment`() {
        for (day in listOf("2026-02-10", "2026-02-15")) {
            assertEquals(AmountDue(Money.of("888.49"), Money.ZERO, Money.ZERO, 0), dueOn(day), day)
        }
    }

    @Test
    fun `one day late already charges the whole late fee`() {
        val due = dueOn("2026-02-16")
        assertEquals(Money.of("17.77"), due.lateFee) // 2% of 888.49
        assertEquals(Money.of("0.30"), due.defaultInterest) // 1% * 1/30 of 888.49
    }

    @Test
    fun `default interest grows with the days, the late fee does not`() {
        val due = dueOn("2026-02-25") // 10 days
        assertEquals(10, due.daysLate)
        assertEquals(Money.of("17.77"), due.lateFee)
        assertEquals(Money.of("2.96"), due.defaultInterest) // 888.49 * 1% * 10 / 30
        assertEquals(Money.of("909.22"), due.total)
    }

    @Test
    fun `days late are calendar days`() {
        assertEquals(28, daysLate(LocalDate.parse("2026-02-01"), LocalDate.parse("2026-03-01")))
        assertEquals(0, daysLate(LocalDate.parse("2026-02-01"), LocalDate.parse("2026-01-20")))
    }

    @Test
    fun `buckets change on days 1, 31, 61 and 91`() {
        listOf(
            0 to Bucket.CURRENT,
            1 to Bucket.DPD_1_30,
            30 to Bucket.DPD_1_30,
            31 to Bucket.DPD_31_60,
            60 to Bucket.DPD_31_60,
            61 to Bucket.DPD_61_90,
            90 to Bucket.DPD_61_90,
            91 to Bucket.DPD_OVER_90,
            1_000 to Bucket.DPD_OVER_90,
        ).forEach { (days, want) -> assertEquals(want, Bucket.of(days), "$days days") }
    }
}
