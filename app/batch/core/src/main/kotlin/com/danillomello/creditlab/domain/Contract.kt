package com.danillomello.creditlab.domain

import java.time.LocalDate

/** Facts about a contract, in the past tense. The state is never stored: it is a fold of these. */
sealed interface ContractEvent {
    val contractId: String

    /** The credit decision, with the facts it was made on and the catalogue version the policy came from. */
    data class ContractApproved(
        override val contractId: String,
        val terms: LoanTerms,
        val facts: CreditFacts,
        val policy: PolicyRef,
        val catalogueVersion: Long,
    ) : ContractEvent

    /** Rejections are recorded too: a replay with a new policy has to find who would now be approved. */
    data class ContractRejected(
        override val contractId: String,
        val terms: LoanTerms,
        val facts: CreditFacts,
        val policy: PolicyRef,
        val catalogueVersion: Long,
        val reasons: Set<RejectionReason>,
    ) : ContractEvent

    /** Carries the schedule itself: if the schedule rules change, this contract keeps the one it was sold with. */
    data class ContractBooked(
        override val contractId: String,
        val installments: List<Installment>,
    ) : ContractEvent

    data class InstallmentPaid(
        override val contractId: String,
        val number: Int,
        val paidOn: LocalDate,
        val paid: AmountDue,
    ) : ContractEvent

    data class ContractSettled(override val contractId: String, val settledOn: LocalDate) : ContractEvent
}

sealed interface ContractState {
    data object None : ContractState

    data class Approved(val contractId: String, val terms: LoanTerms) : ContractState

    data class Rejected(val contractId: String, val reasons: Set<RejectionReason>) : ContractState

    data class Active(
        val contractId: String,
        val terms: LoanTerms,
        val installments: List<Installment>,
        val paidCount: Int,
    ) : ContractState {
        /** Installments are paid in order, so the next one is the oldest unpaid. */
        val next get() = installments[paidCount]

        val outstandingPrincipal get() = if (paidCount == 0) terms.principal else installments[paidCount - 1].balanceAfter
    }

    data class Settled(val contractId: String, val settledOn: LocalDate) : ContractState
}

/**
 * Applies one event. An event is a fact that already happened, so it is never rejected here:
 * an impossible sequence is a bug, not a business rule.
 */
fun evolve(state: ContractState, event: ContractEvent): ContractState =
    when (event) {
        is ContractEvent.ContractApproved -> {
            check(state is ContractState.None) { "${event.contractId}: decided twice" }
            ContractState.Approved(event.contractId, event.terms)
        }
        is ContractEvent.ContractRejected -> {
            check(state is ContractState.None) { "${event.contractId}: decided twice" }
            ContractState.Rejected(event.contractId, event.reasons)
        }
        is ContractEvent.ContractBooked -> {
            check(state is ContractState.Approved) { "${event.contractId}: booked without an approval" }
            ContractState.Active(event.contractId, state.terms, event.installments, paidCount = 0)
        }
        is ContractEvent.InstallmentPaid -> {
            check(state is ContractState.Active && state.next.number == event.number) {
                "${event.contractId}: installment ${event.number} paid out of order"
            }
            state.copy(paidCount = state.paidCount + 1)
        }
        is ContractEvent.ContractSettled -> {
            check(state is ContractState.Active && state.paidCount == state.installments.size) {
                "${event.contractId}: settled with installments open"
            }
            ContractState.Settled(event.contractId, event.settledOn)
        }
    }

fun replay(events: List<ContractEvent>): ContractState = events.fold(ContractState.None, ::evolve)

/** What a command returns: the new events, or why nothing happened. */
sealed interface Outcome<out R> {
    data class Accepted(val events: List<ContractEvent>) : Outcome<Nothing>

    data class Rejected<R>(val reason: R) : Outcome<R>
}

enum class DecisionRejection { ALREADY_DECIDED }

enum class BookingRejection { NOT_APPROVED }

enum class PaymentRejection { NOT_ACTIVE, NOT_NEXT_INSTALLMENT, WRONG_AMOUNT }

/** The credit decision. A rejected contract is an accepted command: something happened, and it is recorded. */
fun decide(
    state: ContractState,
    contractId: String,
    request: CreditRequest,
    policy: EligibilityPolicy,
    catalogueVersion: Long,
): Outcome<DecisionRejection> {
    if (state !is ContractState.None) return Outcome.Rejected(DecisionRejection.ALREADY_DECIDED)
    val facts = creditFacts(request)
    val event = when (val decision = evaluate(policy, facts)) {
        is Decision.Approved ->
            ContractEvent.ContractApproved(contractId, request.terms, facts, decision.policy, catalogueVersion)
        is Decision.Rejected ->
            ContractEvent.ContractRejected(contractId, request.terms, facts, decision.policy, catalogueVersion, decision.reasons)
    }
    return Outcome.Accepted(listOf(event))
}

/** The booking step: creates the schedule and activates the contract, always with the terms that were approved. */
fun book(state: ContractState): Outcome<BookingRejection> {
    if (state !is ContractState.Approved) return Outcome.Rejected(BookingRejection.NOT_APPROVED)
    return Outcome.Accepted(listOf(ContractEvent.ContractBooked(state.contractId, schedule(state.terms))))
}

/** Pays the oldest open installment. The amount must be exactly what is due that day: no partial payments yet. */
fun pay(
    state: ContractState,
    number: Int,
    paidOn: LocalDate,
    amount: Money,
    policy: LatePolicy,
): Outcome<PaymentRejection> {
    if (state !is ContractState.Active) return Outcome.Rejected(PaymentRejection.NOT_ACTIVE)
    if (state.next.number != number) return Outcome.Rejected(PaymentRejection.NOT_NEXT_INSTALLMENT)
    val due = amountDue(state.next, paidOn, policy)
    if (amount != due.total) return Outcome.Rejected(PaymentRejection.WRONG_AMOUNT)

    val paid = ContractEvent.InstallmentPaid(state.contractId, number, paidOn, due)
    val last = state.paidCount + 1 == state.installments.size
    return Outcome.Accepted(if (last) listOf(paid, ContractEvent.ContractSettled(state.contractId, paidOn)) else listOf(paid))
}

/** Days past due of the oldest unpaid installment; zero when nothing is open or late. */
fun daysPastDue(state: ContractState, on: LocalDate): Int =
    if (state is ContractState.Active) daysLate(state.next.dueOn, on) else 0

fun bucket(state: ContractState, on: LocalDate): Bucket = Bucket.of(daysPastDue(state, on))
