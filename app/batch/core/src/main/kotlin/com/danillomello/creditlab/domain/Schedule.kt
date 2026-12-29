package com.danillomello.creditlab.domain

import java.math.BigDecimal
import java.time.LocalDate

/** How the principal is paid back. */
enum class Amortization {
    /** Price (French annuity): every installment has the same amount. */
    PRICE,

    /** SAC (constant amortization): every installment pays back the same principal. */
    SAC,
}

/** What was agreed when the credit was granted. */
data class LoanTerms(
    val principal: Money,
    val monthlyRate: Rate,
    val term: Int,
    val amortization: Amortization,
    val disbursedOn: LocalDate,
    val firstDueOn: LocalDate,
) {
    init {
        require(principal.isPositive) { "principal must be positive: $principal" }
        require(term in 1..MAX_TERM) { "term must be between 1 and $MAX_TERM: $term" }
        require(firstPeriodDays in 1..MAX_FIRST_PERIOD) {
            "first due date must be 1 to $MAX_FIRST_PERIOD days after disbursement: $firstPeriodDays"
        }
    }

    /** The first period may be shorter or longer than a month; its interest is pro rata. */
    val firstPeriodDays get() = days360(disbursedOn, firstDueOn)

    companion object {
        const val MAX_TERM = 420
        const val MAX_FIRST_PERIOD = 60
    }
}

data class Installment(
    val number: Int,
    val dueOn: LocalDate,
    /** Amortization: the part that pays back the principal. */
    val principal: Money,
    val interest: Money,
    /** Outstanding principal once this installment is paid. */
    val balanceAfter: Money,
) {
    val amount get() = principal + interest
}

/**
 * The repayment schedule. Interest is charged on the outstanding balance of each period;
 * the last installment pays exactly what is left, so rounding never leaves a cent behind.
 */
fun schedule(terms: LoanTerms): List<Installment> {
    val payment = when (terms.amortization) {
        Amortization.PRICE -> pricePayment(terms)
        Amortization.SAC -> null
    }
    val samePrincipal = terms.principal / terms.term

    var balance = terms.principal
    return (1..terms.term).map { n ->
        val periodRate = if (n == 1) terms.monthlyRate.proRata(terms.firstPeriodDays) else terms.monthlyRate.value
        val interest = balance * periodRate
        val principal = when {
            n == terms.term -> balance
            payment != null -> payment - interest
            else -> samePrincipal
        }
        balance -= principal
        // plusMonths from the first due date, not from the previous one: 31 Jan, 28 Feb, 31 Mar.
        Installment(n, terms.firstDueOn.plusMonths(n - 1L), principal, interest, balance)
    }
}

/**
 * Price installment: the principal is the present value of [LoanTerms.term] equal payments.
 * The first payment is discounted by the pro rata rate of the first period, the others by the monthly rate:
 * PMT = P / (1/(1+r1) * sum(v^k, k = 0..n-1)), v = 1/(1+i). With r1 = i this is P * i / (1 - (1+i)^-n).
 */
internal fun pricePayment(terms: LoanTerms): Money {
    val i = terms.monthlyRate.value
    val r1 = terms.monthlyRate.proRata(terms.firstPeriodDays)
    val n = terms.term
    val annuity = if (i.signum() == 0) {
        BigDecimal(n)
    } else {
        val v = BigDecimal.ONE.divide(BigDecimal.ONE + i, MC)
        (BigDecimal.ONE - v.pow(n, MC)).divide(BigDecimal.ONE - v, MC)
    }
    val factor = annuity.divide(BigDecimal.ONE + r1, MC)
    return Money.of(terms.principal.toBigDecimal().divide(factor, MC))
}
