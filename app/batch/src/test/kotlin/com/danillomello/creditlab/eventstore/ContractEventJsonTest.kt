package com.danillomello.creditlab.eventstore

import com.danillomello.creditlab.domain.Amortization
import com.danillomello.creditlab.domain.AmountDue
import com.danillomello.creditlab.domain.ContractEvent
import com.danillomello.creditlab.domain.ContractState
import com.danillomello.creditlab.domain.CreditFacts
import com.danillomello.creditlab.domain.Installment
import com.danillomello.creditlab.domain.LoanTerms
import com.danillomello.creditlab.domain.Money
import com.danillomello.creditlab.domain.Outcome
import com.danillomello.creditlab.domain.PolicyRef
import com.danillomello.creditlab.domain.Rate
import com.danillomello.creditlab.domain.RejectionReason
import com.danillomello.creditlab.domain.book
import com.danillomello.creditlab.domain.replay
import org.junit.jupiter.api.assertThrows
import tools.jackson.databind.json.JsonMapper
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * The files in `resources/events` are the stored format. If one of these tests breaks, old events would stop
 * being readable: add a schema version instead of editing the file.
 */
class ContractEventJsonTest {
	private val mapper = JsonMapper.builder().build()
	private val at = Instant.parse("2027-01-15T10:00:00Z")

	private val terms = LoanTerms(
		principal = Money.of("300.00"),
		monthlyRate = Rate.percent("1"),
		term = 3,
		amortization = Amortization.PRICE,
		disbursedOn = LocalDate.parse("2027-01-15"),
		firstDueOn = LocalDate.parse("2027-02-15"),
	)
	private val facts = CreditFacts(30, Money.of("3000.00"), 700, Money.of("300.00"), Money.of("102.01"))
	private val policy = PolicyRef("consumer", 1)
	private val approved = ContractEvent.ContractApproved("c-1", terms, facts, policy, 42)

	private val events = listOf(
		approved,
		ContractEvent.ContractRejected(
			"c-1", terms, facts, policy, 42,
			setOf(RejectionReason.SCORE_BELOW_MIN, RejectionReason.INCOME_BELOW_MIN),
		),
		ContractEvent.ContractBooked(
			"c-1",
			listOf(Installment(1, LocalDate.parse("2027-02-15"), Money(9901), Money(300), Money(20099))),
		),
		ContractEvent.InstallmentPaid(
			"c-1", 1, LocalDate.parse("2027-02-20"), AmountDue(Money(10201), Money(204), Money(17), daysLate = 5),
		),
		ContractEvent.ContractSettled("c-1", LocalDate.parse("2027-04-15")),
	)

	private fun golden(type: String) = javaClass.getResource("/events/$type.json")!!.readText()

	private fun stored(event: NewEvent, version: Long = 1) =
		StoredEvent(version, "c-1", version, event.type, event.schemaVersion, event.data, event.metadata, event.occurredAt)

	@Test
	fun `every event type is written as its golden file`() {
		assertEquals(ContractEvent::class.sealedSubclasses.toSet(), events.map { it::class }.toSet(), "an event type has no case here")
		events.forEach { event ->
			val written = ContractEventJson.encode(event, at)
			assertEquals(mapper.readTree(golden(written.type)), mapper.readTree(written.data), written.type)
		}
	}

	@Test
	fun `every golden file is read back as its event`() {
		events.forEach { event ->
			val type = ContractEventJson.encode(event, at).type
			assertEquals(event, ContractEventJson.decode(stored(NewEvent(type, 1, golden(type), at))), type)
		}
	}

	@Test
	fun `a contract rebuilt from JSON has the same state`() {
		val booked = assertIs<Outcome.Accepted>(book(replay(listOf(approved)))).events
		val history = listOf(approved) + booked

		val state = replay(history.map { ContractEventJson.decode(stored(ContractEventJson.encode(it, at))) })

		assertIs<ContractState.Active>(state)
		assertEquals(replay(history), state)
	}

	@Test
	fun `what it does not know, or what is incomplete, fails`() {
		val good = ContractEventJson.encode(approved, at)
		listOf(
			good.copy(type = "ContractSold"),
			good.copy(schemaVersion = 2),
			good.copy(data = """{"contractId": "c-1"}"""),
			good.copy(data = good.data.replace("30000", "\"30000\"")),
		).forEach { assertThrows<RuntimeException>(it.toString()) { ContractEventJson.decode(stored(it)) } }
	}
}
