package com.danillomello.creditlab.eventstore

import com.danillomello.creditlab.eventstore.AppendResult.Appended
import com.danillomello.creditlab.eventstore.AppendResult.Conflict
import org.junit.jupiter.api.assertThrows
import java.sql.SQLException
import java.time.Instant
import java.util.*
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PostgresEventStoreTest {
	private val store = PostgresEventStore(TestPostgres.dataSource)
	private val stream = newStream()

	private fun newStream() = "contract-${UUID.randomUUID()}"

	private fun event(type: String) = NewEvent(
		type = type,
		schemaVersion = 1,
		data = """{"type": "$type", "schemaVersion": 1}""",
		metadata = """{"by": "test"}""",
		occurredAt = Instant.parse("2027-01-15T10:00:00Z"),
	)

	private fun typesIn(streamId: String) = store.read(streamId).map { it.type }

	@Test
	fun `an unknown stream is empty`() {
		assertEquals(emptyList(), store.read(stream))
	}

	@Test
	fun `events come back in order, with everything that was written`() {
		assertEquals(Appended(2), store.append(stream, 0, listOf(event("Approved"), event("Booked"))))

		val stored = store.read(stream)
		assertEquals(listOf(1L, 2L), stored.map { it.version })
		assertEquals(listOf("Approved", "Booked"), stored.map { it.type })
		val first = stored.first()
		assertEquals(event("Approved"), NewEvent(first.type, first.schemaVersion, first.data, first.occurredAt, first.metadata))
		assertTrue(stored[0].position < stored[1].position)
	}

	@Test
	fun `the next append continues from the version that was read`() {
		store.append(stream, 0, listOf(event("Approved")))
		assertEquals(Appended(2), store.append(stream, 1, listOf(event("Booked"))))
		assertEquals(listOf(1L, 2L), store.read(stream).map { it.version })
	}

	@Test
	fun `any other expected version is a conflict and writes nothing`() {
		store.append(stream, 0, listOf(event("Approved"), event("Booked")))

		// 0 and 1: somebody wrote first. 5: would leave a gap, and the unique constraint alone would allow it.
		listOf(0L, 1L, 5L).forEach { expected ->
			assertEquals(Conflict, store.append(stream, expected, listOf(event("Paid"), event("Paid"))), "expected $expected")
		}
		assertEquals(listOf("Approved", "Booked"), typesIn(stream))
	}

	@Test
	fun `each stream has its own versions`() {
		val other = newStream()
		assertEquals(Appended(1), store.append(stream, 0, listOf(event("Approved"))))
		assertEquals(Appended(1), store.append(other, 0, listOf(event("Approved"))))
	}

	@Test
	fun `of two writers at the same time, one wins and the other gets a conflict`() {
		val start = CyclicBarrier(2)
		Executors.newFixedThreadPool(2).use { pool ->
			repeat(20) {
				val contested = newStream()
				val results = List(2) { writer ->
					pool.submit(Callable {
						start.await()
						store.append(contested, 0, listOf(event("Writer$writer-a"), event("Writer$writer-b")))
					})
				}.map { it.get() }

				assertEquals(1, results.count { it == Appended(2) })
				assertEquals(1, results.count { it == Conflict })
				val winner = results.indexOf(Appended(2))
				assertEquals(listOf("Writer$winner-a", "Writer$winner-b"), typesIn(contested))
			}
		}
	}

	@Test
	fun `when one event of the append is invalid, none is written and the error surfaces`() {
		val broken = event("Booked").copy(data = "{}")
		assertThrows<SQLException> { store.append(stream, 0, listOf(event("Approved"), broken)) }
		assertEquals(emptyList(), store.read(stream))
	}

	@Test
	fun `an empty append is a mistake of the caller`() {
		assertThrows<IllegalArgumentException> { store.append(stream, 0, emptyList()) }
	}
}
