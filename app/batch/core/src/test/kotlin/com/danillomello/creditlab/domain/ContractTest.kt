package com.danillomello.creditlab.domain

import com.danillomello.creditlab.domain.ContractEvent.ContractApproved
import com.danillomello.creditlab.domain.ContractEvent.ContractBooked
import com.danillomello.creditlab.domain.ContractEvent.ContractRejected
import com.danillomello.creditlab.domain.ContractEvent.ContractSettled
import com.danillomello.creditlab.domain.ContractEvent.InstallmentPaid
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class ContractTest {
    private val v1 = EligibilityPolicy(
        ref = PolicyRef("consumer", 1),
        minAge = 18,
        maxAge = 75,
        minMonthlyIncome = Money.of("1500.00"),
        maxCommitment = Rate.percent("30"),
        minScore = 500,
        maxPrincipal = Money.of("50000.00"),
    )
    private val t = terms(principal = "300.00", term = 3)
    private val late = LatePolicy.STANDARD

    private fun day(s: String) = LocalDate.parse(s)

    private fun events(outcome: Outcome<*>) = assertIs<Outcome.Accepted>(outcome).events

    private fun request(score: Int = 700) =
        CreditRequest(Applicant(day("1990-06-10"), Money.of("5000.00"), score), t, day("2026-01-15"))

    private fun decided(score: Int = 700) = events(decide(ContractState.None, "C1", request(score), v1, catalogueVersion = 42))

    private fun booked(): List<ContractEvent> = decided() + events(book(replay(decided())))

    private fun payNext(state: ContractState, on: String): List<ContractEvent> {
        val next = assertIs<ContractState.Active>(state).next
        return events(pay(state, next.number, day(on), amountDue(next, day(on), late).total, late))
    }

    @Test
    fun `an approval records the facts, the policy and the catalogue version`() {
        val event = assertIs<ContractApproved>(decided().single())
        assertEquals(creditFacts(request()), event.facts)
        assertEquals(PolicyRef("consumer", 1), event.policy)
        assertEquals(42, event.catalogueVersion)
        assertEquals(Outcome.Rejected(DecisionRejection.ALREADY_DECIDED), decide(replay(decided()), "C1", request(), v1, 42))
    }

    @Test
    fun `a rejection is recorded too, and a new policy can judge the same facts`() {
        val event = assertIs<ContractRejected>(decided(score = 450).single())
        assertEquals(setOf(RejectionReason.SCORE_BELOW_MIN), event.reasons)

        val v2 = v1.copy(ref = PolicyRef("consumer", 2), minScore = 400)
        assertEquals(Decision.Approved(v2.ref), evaluate(v2, event.facts)) // the replay of phase 7
    }

    @Test
    fun `only an approved contract is booked, with the approved terms`() {
        val event = assertIs<ContractBooked>(booked().last())
        assertEquals(schedule(t), event.installments)
        listOf(ContractState.None, replay(decided(score = 450)), replay(booked())).forEach { state ->
            assertEquals(Outcome.Rejected(BookingRejection.NOT_APPROVED), book(state), "$state")
        }
    }

    @Test
    fun `the balance falls with each payment and the last one settles the contract`() {
        val log = booked().toMutableList()
        assertEquals(Money.of("300.00"), assertIs<ContractState.Active>(replay(log)).outstandingPrincipal)

        log += payNext(replay(log), "2026-02-15")
        val afterFirst = assertIs<ContractState.Active>(replay(log))
        assertEquals(afterFirst.installments[0].balanceAfter, afterFirst.outstandingPrincipal)

        log += payNext(replay(log), "2026-03-15")
        val last = payNext(replay(log), "2026-04-20") // 5 days late: fee and default interest
        assertEquals(5, assertIs<InstallmentPaid>(last[0]).paid.daysLate)
        assertEquals(ContractSettled("C1", day("2026-04-20")), last[1])
        log += last

        assertEquals(ContractState.Settled("C1", day("2026-04-20")), replay(log))
    }

    @Test
    fun `payments are rejected with a reason, never thrown`() {
        val state = replay(booked())
        val next = assertIs<ContractState.Active>(state).next
        listOf(
            pay(ContractState.None, 1, day("2026-02-15"), next.amount, late) to PaymentRejection.NOT_ACTIVE,
            pay(state, 2, day("2026-02-15"), next.amount, late) to PaymentRejection.NOT_NEXT_INSTALLMENT,
            pay(state, 1, day("2026-02-15"), next.amount - Money(1), late) to PaymentRejection.WRONG_AMOUNT,
            pay(state, 1, day("2026-02-16"), next.amount, late) to PaymentRejection.WRONG_AMOUNT, // forgot the late charges
        ).forEach { (outcome, want) -> assertEquals(Outcome.Rejected(want), outcome, want.name) }
    }

    @Test
    fun `delinquency follows the oldest unpaid installment`() {
        val state = replay(booked())
        listOf(
            "2026-02-15" to Bucket.CURRENT,
            "2026-02-16" to Bucket.DPD_1_30,
            "2026-03-18" to Bucket.DPD_31_60,
            "2026-05-16" to Bucket.DPD_61_90, // 90 days past 15 Feb
            "2026-05-17" to Bucket.DPD_OVER_90,
        ).forEach { (on, want) -> assertEquals(want, bucket(state, day(on)), on) }

        val caughtUp = replay(booked() + payNext(state, "2026-03-01"))
        assertEquals(Bucket.DPD_1_30, bucket(caughtUp, day("2026-03-20"))) // now counted from 15 Mar
    }

    @Test
    fun `an impossible history is a bug and fails loudly`() {
        val paidTwo = InstallmentPaid("C1", 2, day("2026-03-15"), AmountDue(Money.ZERO, Money.ZERO, Money.ZERO, 0))
        listOf(
            "decided twice" to decided() + decided(),
            "booked with no decision" to listOf(booked().last()),
            "booked after a rejection" to decided(score = 450) + booked().last(),
            "paid out of order" to booked() + paidTwo,
            "settled with installments open" to booked() + ContractSettled("C1", day("2026-02-15")),
        ).forEach { (name, history) -> assertFailsWith<IllegalStateException>(name) { replay(history) } }
    }
}
