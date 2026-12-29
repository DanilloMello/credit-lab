package com.danillomello.creditlab.eventstore

import org.junit.jupiter.api.assertThrows
import org.postgresql.util.PSQLException
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the table guarantees by itself, whoever writes to it. */
class EventsTableTest {
	private val stream = "contract-${UUID.randomUUID()}"

	private fun insert(version: Long, type: String = "ContractBooked", data: String = """{"type":"ContractBooked","schemaVersion":1}""") {
		TestPostgres.dataSource.connection.use { connection ->
			connection.prepareStatement(
				"INSERT INTO events (stream_id, version, type, schema_version, data, occurred_at) VALUES (?, ?, ?, 1, ?::jsonb, now())",
			).use {
				it.setString(1, stream)
				it.setLong(2, version)
				it.setString(3, type)
				it.setString(4, data)
				it.executeUpdate()
			}
		}
	}

	private fun constraintBrokenBy(block: () -> Unit): String? =
		assertThrows<PSQLException>(block).serverErrorMessage?.constraint

	@Test
	fun `the same version of a stream is written once`() {
		insert(1)
		insert(2)
		assertEquals("events_stream_version_key", constraintBrokenBy { insert(2) })
	}

	@Test
	fun `the first version is 1`() {
		assertEquals("events_version_check", constraintBrokenBy { insert(0) })
	}

	@Test
	fun `the body names the same type and schema version as the columns`() {
		assertEquals("events_type_matches_data", constraintBrokenBy { insert(1, type = "InstallmentPaid") })
		assertEquals("events_type_matches_data", constraintBrokenBy { insert(1, data = """{"schemaVersion":1}""") })
		assertEquals(
			"events_schema_version_matches_data",
			constraintBrokenBy { insert(1, data = """{"type":"ContractBooked","schemaVersion":2}""") },
		)
	}
}
