package com.danillomello.creditlab.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class EligibilityTest {
    private val v1 = EligibilityPolicy(
        ref = PolicyRef("consumer", 1),
        minAge = 18,
        maxAge = 75,
        minMonthlyIncome = Money.of("1500.00"),
        maxCommitment = Rate.percent("30"),
        minScore = 500,
        maxPrincipal = Money.of("50000.00"),
    )
    private val facts = CreditFacts(
        age = 35,
        monthlyIncome = Money.of("5000.00"),
        score = 700,
        principal = Money.of("10000.00"),
        installment = Money.of("888.49"),
    )

    @Test
    fun `approves and says which version approved`() {
        assertEquals(Decision.Approved(PolicyRef("consumer", 1)), evaluate(v1, facts))
    }

    @Test
    fun `each rule rejects on its own`() {
        listOf(
            facts.copy(age = 17) to RejectionReason.UNDER_MIN_AGE,
            facts.copy(age = 76) to RejectionReason.OVER_MAX_AGE,
            facts.copy(
                monthlyIncome = Money.of("1499.99"),
                installment = Money.of("100.00")
            ) to RejectionReason.INCOME_BELOW_MIN,
            facts.copy(monthlyIncome = Money.of("2900.00")) to RejectionReason.COMMITMENT_ABOVE_MAX,
            facts.copy(score = 499) to RejectionReason.SCORE_BELOW_MIN,
            facts.copy(principal = Money.of("50000.01")) to RejectionReason.PRINCIPAL_ABOVE_MAX,
        ).forEach { (broken, reason) ->
            assertEquals(Decision.Rejected(v1.ref, setOf(reason)), evaluate(v1, broken), reason.name)
        }
    }

    @Test
    fun `limits are inclusive`() {
        val atTheLimit = CreditFacts(
            age = 18,
            monthlyIncome = Money.of("3000.00"),
            score = 500,
            principal = Money.of("50000.00"),
            installment = Money.of("900.00"), // exactly 30% of the income
        )
        assertEquals(Decision.Approved(v1.ref), evaluate(v1, atTheLimit))
        assertEquals(Decision.Approved(v1.ref), evaluate(v1, atTheLimit.copy(age = 75)))
        assertEquals(
            Decision.Rejected(v1.ref, setOf(RejectionReason.COMMITMENT_ABOVE_MAX)),
            evaluate(v1, atTheLimit.copy(installment = Money.of("900.01"))),
        )
    }

    @Test
    fun `returns every reason, not only the first`() {
        assertEquals(
            Decision.Rejected(
                v1.ref,
                setOf(
                    RejectionReason.INCOME_BELOW_MIN,
                    RejectionReason.COMMITMENT_ABOVE_MAX,
                    RejectionReason.SCORE_BELOW_MIN
                ),
            ),
            evaluate(v1, facts.copy(monthlyIncome = Money.ZERO, score = 100)),
        )
    }

    @Test
    fun `the age turns on the birthday`() {
        listOf("2008-01-15" to 18, "2008-01-16" to 17).forEach { (birthDate, want) ->
            val applicant = Applicant(LocalDate.parse(birthDate), Money.of("5000.00"), 700)
            val request = CreditRequest(applicant, terms(), LocalDate.parse("2026-01-15"))
            assertEquals(want, creditFacts(request).age, birthDate)
        }
    }

    @Test
    fun `the installment judged is the largest of the schedule`() {
        val applicant = Applicant(LocalDate.parse("1990-06-10"), Money.of("5000.00"), 700)
        val sac = terms(principal = "12000.00", amortization = Amortization.SAC)
        assertEquals(
            Money.of("1120.00"),
            creditFacts(CreditRequest(applicant, sac, LocalDate.parse("2026-01-15"))).installment
        )
    }
}
