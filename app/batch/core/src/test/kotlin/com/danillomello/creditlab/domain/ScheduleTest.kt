package com.danillomello.creditlab.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

fun terms(
    principal: String = "10000.00",
    rate: String = "1",
    term: Int = 12,
    amortization: Amortization = Amortization.PRICE,
    disbursedOn: String = "2026-01-15",
    firstDueOn: String = "2026-02-15",
) = LoanTerms(
    Money.of(principal),
    Rate.percent(rate),
    term,
    amortization,
    LocalDate.parse(disbursedOn),
    LocalDate.parse(firstDueOn),
)

class ScheduleTest {
    @Test
    fun `price keeps the installment and the last one absorbs the rounding`() {
        val s = schedule(terms())
        assertEquals(12, s.size)
        assertEquals(Installment(1, LocalDate.parse("2026-02-15"), Money.of("788.49"), Money.of("100.00"), Money.of("9211.51")), s[0])
        assertEquals(Money.of("92.12"), s[1].interest) // interest falls as the balance falls
        assertTrue(s.dropLast(1).all { it.amount == Money.of("888.49") })
        assertEquals(Money.of("888.47"), s.last().amount)
        assertEquals(Money.ZERO, s.last().balanceAfter)
    }

    @Test
    fun `sac keeps the amortization and the installment falls`() {
        val s = schedule(terms(principal = "12000.00", amortization = Amortization.SAC))
        assertTrue(s.all { it.principal == Money.of("1000.00") })
        assertEquals(Money.of("1120.00"), s.first().amount)
        assertEquals(Money.of("1010.00"), s.last().amount)
        assertEquals(Money.of("780.00"), s.fold(Money.ZERO) { acc, i -> acc + i.interest })
    }

    @Test
    fun `sac pays more at the start and less interest overall than price`() {
        val price = schedule(terms(principal = "12000.00"))
        val sac = schedule(terms(principal = "12000.00", amortization = Amortization.SAC))
        val interest = { s: List<Installment> -> s.fold(Money.ZERO) { acc, i -> acc + i.interest } }
        assertTrue(sac.first().amount > price.first().amount)
        assertTrue(interest(sac) < interest(price))
    }

    @Test
    fun `a longer first period charges pro rata interest and raises the payment`() {
        val s = schedule(terms(firstDueOn = "2026-03-01")) // 46 days
        assertEquals(Money.of("153.33"), s.first().interest) // 10000 * 1% * 46 / 30
        assertEquals(Money.of("893.18"), s.first().amount)
        assertEquals(Money.of("893.16"), s.last().amount)
        assertEquals(Money.ZERO, s.last().balanceAfter)
    }

    @Test
    fun `every schedule pays back exactly the principal`() {
        for (amortization in Amortization.entries) {
            for (term in listOf(1, 7, 12, 360)) {
                val t = terms(principal = "9999.99", rate = "2.49", term = term, amortization = amortization)
                val s = schedule(t)
                assertEquals(t.principal, s.fold(Money.ZERO) { acc, i -> acc + i.principal }, "$amortization/$term")
                assertEquals(Money.ZERO, s.last().balanceAfter, "$amortization/$term")
            }
        }
    }

    @Test
    fun `zero rate splits the principal`() {
        val s = schedule(terms(principal = "100.00", rate = "0", term = 3))
        assertEquals(listOf("33.33", "33.33", "33.34").map(Money::of), s.map { it.amount })
    }

    @Test
    fun `due dates follow the first one, even past short months`() {
        val s = schedule(terms(disbursedOn = "2026-01-01", firstDueOn = "2026-01-31", term = 3))
        assertEquals(listOf("2026-01-31", "2026-02-28", "2026-03-31").map(LocalDate::parse), s.map { it.dueOn })
    }

    @Test
    fun `invalid terms do not build`() {
        assertFailsWith<IllegalArgumentException> { terms(principal = "0") }
        assertFailsWith<IllegalArgumentException> { terms(term = 0) }
        assertFailsWith<IllegalArgumentException> { terms(firstDueOn = "2026-01-15") }
        assertFailsWith<IllegalArgumentException> { terms(firstDueOn = "2026-04-15") }
    }
}
