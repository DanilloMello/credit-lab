package com.danillomello.creditlab.eventstore

import com.danillomello.creditlab.domain.Amortization
import com.danillomello.creditlab.domain.AmountDue
import com.danillomello.creditlab.domain.ContractEvent
import com.danillomello.creditlab.domain.ContractEvent.ContractApproved
import com.danillomello.creditlab.domain.ContractEvent.ContractBooked
import com.danillomello.creditlab.domain.ContractEvent.ContractRejected
import com.danillomello.creditlab.domain.ContractEvent.ContractSettled
import com.danillomello.creditlab.domain.ContractEvent.InstallmentPaid
import com.danillomello.creditlab.domain.CreditFacts
import com.danillomello.creditlab.domain.Installment
import com.danillomello.creditlab.domain.LoanTerms
import com.danillomello.creditlab.domain.Money
import com.danillomello.creditlab.domain.PolicyRef
import com.danillomello.creditlab.domain.Rate
import com.danillomello.creditlab.domain.RejectionReason
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.node.ObjectNode
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/**
 * Contract events to JSON and back, field by field on purpose. What is stored is read for years, so renaming
 * a class or a property in the core must not change it. Money is in cents (`...Cents`), rates are text.
 */
object ContractEventJson {
	private const val SCHEMA_VERSION = 1
	private val mapper = JsonMapper.builder().build()

	fun encode(event: ContractEvent, occurredAt: Instant): NewEvent {
		val type = when (event) {
			is ContractApproved -> "ContractApproved"
			is ContractRejected -> "ContractRejected"
			is ContractBooked -> "ContractBooked"
			is InstallmentPaid -> "InstallmentPaid"
			is ContractSettled -> "ContractSettled"
		}
		val data = mapper.createObjectNode()
			.put("type", type)
			.put("schemaVersion", SCHEMA_VERSION)
			.put("contractId", event.contractId)
		when (event) {
			is ContractApproved -> data.putDecision(event.terms, event.facts, event.policy, event.catalogueVersion)
			is ContractRejected -> {
				data.putDecision(event.terms, event.facts, event.policy, event.catalogueVersion)
				val reasons = data.putArray("reasons")
				event.reasons.sorted().forEach { reasons.add(it.name) }
			}
			is ContractBooked -> {
				val installments = data.putArray("installments")
				event.installments.forEach { installments.addObject().putInstallment(it) }
			}
			is InstallmentPaid -> {
				data.put("number", event.number).put("paidOn", event.paidOn.toString())
				data.putObject("paid").putAmountDue(event.paid)
			}
			is ContractSettled -> data.put("settledOn", event.settledOn.toString())
		}
		return NewEvent(type, SCHEMA_VERSION, mapper.writeValueAsString(data), occurredAt)
	}

	/** Fails on a type or version it does not know: skipping an event would rebuild the wrong contract. */
	fun decode(event: StoredEvent): ContractEvent {
		check(event.schemaVersion == SCHEMA_VERSION) { "${event.at}: unknown schema version ${event.schemaVersion}" }
		val data = mapper.readTree(event.data)
		val contractId = data.text("contractId")
		return when (event.type) {
			"ContractApproved" ->
				ContractApproved(contractId, data.terms(), data.facts(), data.policy(), data.long("catalogueVersion"))
			"ContractRejected" ->
				ContractRejected(
					contractId, data.terms(), data.facts(), data.policy(), data.long("catalogueVersion"),
					data.items("reasons").map { RejectionReason.valueOf(it.stringValue()) }.toSet(),
				)
			"ContractBooked" -> ContractBooked(contractId, data.items("installments").map { it.installment() })
			"InstallmentPaid" ->
				InstallmentPaid(contractId, data.int("number"), data.date("paidOn"), data.required("paid").amountDue())
			"ContractSettled" -> ContractSettled(contractId, data.date("settledOn"))
			else -> error("${event.at}: unknown event type ${event.type}")
		}
	}

	private val StoredEvent.at get() = "$streamId version $version"

	private fun ObjectNode.putDecision(terms: LoanTerms, facts: CreditFacts, policy: PolicyRef, catalogueVersion: Long) {
		putObject("terms")
			.put("principalCents", terms.principal.cents)
			.put("monthlyRate", terms.monthlyRate.value.toPlainString())
			.put("term", terms.term)
			.put("amortization", terms.amortization.name)
			.put("disbursedOn", terms.disbursedOn.toString())
			.put("firstDueOn", terms.firstDueOn.toString())
		putObject("facts")
			.put("age", facts.age)
			.put("monthlyIncomeCents", facts.monthlyIncome.cents)
			.put("score", facts.score)
			.put("principalCents", facts.principal.cents)
			.put("installmentCents", facts.installment.cents)
		putObject("policy").put("name", policy.name).put("version", policy.version)
		put("catalogueVersion", catalogueVersion)
	}

	private fun JsonNode.terms() = required("terms").let {
		LoanTerms(
			principal = it.money("principalCents"),
			monthlyRate = Rate(BigDecimal(it.text("monthlyRate"))),
			term = it.int("term"),
			amortization = Amortization.valueOf(it.text("amortization")),
			disbursedOn = it.date("disbursedOn"),
			firstDueOn = it.date("firstDueOn"),
		)
	}

	private fun JsonNode.facts() = required("facts").let {
		CreditFacts(
			age = it.int("age"),
			monthlyIncome = it.money("monthlyIncomeCents"),
			score = it.int("score"),
			principal = it.money("principalCents"),
			installment = it.money("installmentCents"),
		)
	}

	private fun JsonNode.policy() = required("policy").let { PolicyRef(it.text("name"), it.int("version")) }

	private fun ObjectNode.putInstallment(installment: Installment) {
		put("number", installment.number)
		put("dueOn", installment.dueOn.toString())
		put("principalCents", installment.principal.cents)
		put("interestCents", installment.interest.cents)
		put("balanceAfterCents", installment.balanceAfter.cents)
	}

	private fun JsonNode.installment() = Installment(
		number = int("number"),
		dueOn = date("dueOn"),
		principal = money("principalCents"),
		interest = money("interestCents"),
		balanceAfter = money("balanceAfterCents"),
	)

	private fun ObjectNode.putAmountDue(due: AmountDue) {
		put("installmentCents", due.installment.cents)
		put("lateFeeCents", due.lateFee.cents)
		put("defaultInterestCents", due.defaultInterest.cents)
		put("daysLate", due.daysLate)
	}

	private fun JsonNode.amountDue() = AmountDue(
		installment = money("installmentCents"),
		lateFee = money("lateFeeCents"),
		defaultInterest = money("defaultInterestCents"),
		daysLate = int("daysLate"),
	)

	// Each of these throws when the field is missing or has another type.
	private fun JsonNode.text(field: String): String = required(field).stringValue()
	private fun JsonNode.int(field: String): Int = required(field).intValue()
	private fun JsonNode.long(field: String): Long = required(field).longValue()
	private fun JsonNode.items(field: String): Collection<JsonNode> =
		required(field).also { check(it.isArray) { "$field is not a list" } }.values()
	private fun JsonNode.money(field: String) = Money(long(field))
	private fun JsonNode.date(field: String): LocalDate = LocalDate.parse(text(field))
}
