package com.danillomello.creditlab.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What is charged when an installment is paid late. */
data class LatePolicy(
    /** One-off fee on the installment amount, from the first day late. Consumer credit caps it at 2%. */
    val lateFee: Rate,
    /** Monthly default interest on the installment amount, pro rata for the days late. */
    val defaultInterest: Rate,
) {
    companion object {
        val STANDARD = LatePolicy(lateFee = Rate.percent("2"), defaultInterest = Rate.percent("1"))
    }
}

/** What it takes to pay an installment on a given day. */
data class AmountDue(
    val installment: Money,
    val lateFee: Money,
    val defaultInterest: Money,
    val daysLate: Int,
) {
    val total get() = installment + lateFee + defaultInterest
}

/** Days late are calendar days: the debtor is late on the day after the due date, weekend or not. */
fun daysLate(dueOn: LocalDate, on: LocalDate): Int = ChronoUnit.DAYS.between(dueOn, on).toInt().coerceAtLeast(0)

fun amountDue(installment: Installment, on: LocalDate, policy: LatePolicy): AmountDue {
    val days = daysLate(installment.dueOn, on)
    if (days == 0) return AmountDue(installment.amount, Money.ZERO, Money.ZERO, 0)
    return AmountDue(
        installment = installment.amount,
        lateFee = installment.amount * policy.lateFee.value,
        defaultInterest = installment.amount * policy.defaultInterest.proRata(days),
        daysLate = days,
    )
}

/** Delinquency buckets by days past due of the oldest unpaid installment. */
enum class Bucket(val days: IntRange) {
    CURRENT(0..0),
    DPD_1_30(1..30),
    DPD_31_60(31..60),
    DPD_61_90(61..90),
    DPD_OVER_90(91..Int.MAX_VALUE),
    ;

    companion object {
        fun of(daysPastDue: Int): Bucket = entries.first { daysPastDue in it.days }
    }
}
