package com.danillomello.creditlab.domain

import java.time.LocalDate
import java.time.Period

/** A policy is immutable: a change is a new version, and old decisions keep pointing at theirs. */
data class PolicyRef(val name: String, val version: Int) {
    init {
        require(name.isNotBlank() && version > 0) { "invalid policy reference: $name/v$version" }
    }

    override fun toString() = "$name/v$version"
}

/**
 * The policy in force for a modality, limits included. It is data registered in the catalogue (ADR 007) and
 * arrives in the snapshot already resolved (ADR 008): the core inherits nothing.
 */
data class EligibilityPolicy(
    val ref: PolicyRef,
    val minAge: Int,
    val maxAge: Int,
    val minMonthlyIncome: Money,
    /** Largest share of the monthly income the installment may take. */
    val maxCommitment: Rate,
    val minScore: Int,
    val maxPrincipal: Money,
)

data class Applicant(val birthDate: LocalDate, val monthlyIncome: Money, val score: Int)

data class CreditRequest(val applicant: Applicant, val terms: LoanTerms, val requestedOn: LocalDate)

/**
 * What the policy looks at, and nothing else. It is recorded with the decision, so another policy version
 * can judge the same facts later. The age is recorded, not the birth date.
 */
data class CreditFacts(
    val age: Int,
    val monthlyIncome: Money,
    val score: Int,
    val principal: Money,
    /** The largest installment of the schedule: in SAC, the first one. */
    val installment: Money,
)

fun creditFacts(request: CreditRequest) = CreditFacts(
    age = Period.between(request.applicant.birthDate, request.requestedOn).years,
    monthlyIncome = request.applicant.monthlyIncome,
    score = request.applicant.score,
    principal = request.terms.principal,
    installment = schedule(request.terms).maxOf { it.amount },
)

enum class RejectionReason {
    UNDER_MIN_AGE,
    OVER_MAX_AGE,
    INCOME_BELOW_MIN,
    COMMITMENT_ABOVE_MAX,
    SCORE_BELOW_MIN,
    PRINCIPAL_ABOVE_MAX,
}

/** Every decision says which policy version made it: that is what a replay compares against. */
sealed interface Decision {
    val policy: PolicyRef

    data class Approved(override val policy: PolicyRef) : Decision

    data class Rejected(override val policy: PolicyRef, val reasons: Set<RejectionReason>) : Decision
}

/** Checks every rule and returns all the reasons, not only the first: the applicant gets one answer. */
fun evaluate(policy: EligibilityPolicy, facts: CreditFacts): Decision {
    val reasons = buildSet {
        if (facts.age < policy.minAge) add(RejectionReason.UNDER_MIN_AGE)
        if (facts.age > policy.maxAge) add(RejectionReason.OVER_MAX_AGE)
        if (facts.monthlyIncome < policy.minMonthlyIncome) add(RejectionReason.INCOME_BELOW_MIN)
        if (exceedsCommitment(facts, policy.maxCommitment)) add(RejectionReason.COMMITMENT_ABOVE_MAX)
        if (facts.score < policy.minScore) add(RejectionReason.SCORE_BELOW_MIN)
        if (facts.principal > policy.maxPrincipal) add(RejectionReason.PRINCIPAL_ABOVE_MAX)
    }
    return if (reasons.isEmpty()) Decision.Approved(policy.ref) else Decision.Rejected(policy.ref, reasons)
}

/** Compares installment with income * max, exactly: no division, so no rounding and no zero income to guard. */
private fun exceedsCommitment(facts: CreditFacts, max: Rate): Boolean =
    facts.installment.toBigDecimal() > facts.monthlyIncome.toBigDecimal().multiply(max.value)
