package com.danillomello.creditlab.eventstore

import org.postgresql.util.PSQLException
import java.sql.Connection
import java.sql.SQLException
import java.sql.Timestamp
import javax.sql.DataSource

private const val UNIQUE_VIOLATION = "23505"
private const val VERSION_CONSTRAINT = "events_stream_version_key"

/** The Event Store on Postgres (ADR 006), in plain JDBC: one transaction per append, optimistic by expected version. */
class PostgresEventStore(private val dataSource: DataSource) : EventStore {

	override fun append(streamId: String, expectedVersion: Long, events: List<NewEvent>): AppendResult {
		require(events.isNotEmpty()) { "nothing to append to $streamId" }
		require(expectedVersion >= 0) { "expected version cannot be negative: $expectedVersion" }

		dataSource.connection.use { connection ->
			connection.autoCommit = false
			try {
				if (currentVersion(connection, streamId) != expectedVersion) {
					connection.rollback()
					return AppendResult.Conflict
				}
				insert(connection, streamId, expectedVersion, events)
				connection.commit()
				return AppendResult.Appended(expectedVersion + events.size)
			} catch (e: SQLException) {
				connection.rollback()
				if (isVersionConflict(e)) return AppendResult.Conflict
				throw e
			}
		}
	}

	override fun read(streamId: String): List<StoredEvent> =
		dataSource.connection.use { connection ->
			connection.prepareStatement(
				"""
				SELECT position, stream_id, version, type, schema_version, data, metadata, occurred_at
				FROM events
				WHERE stream_id = ?
				ORDER BY version
				""".trimIndent(),
			).use { statement ->
				statement.setString(1, streamId)
				statement.executeQuery().use { rows ->
					buildList {
						while (rows.next()) {
							add(
								StoredEvent(
									position = rows.getLong("position"),
									streamId = rows.getString("stream_id"),
									version = rows.getLong("version"),
									type = rows.getString("type"),
									schemaVersion = rows.getInt("schema_version"),
									data = rows.getString("data"),
									metadata = rows.getString("metadata"),
									occurredAt = rows.getTimestamp("occurred_at").toInstant(),
								),
							)
						}
					}
				}
			}
		}

	/** Catches a stale or impossible expected version. Two writers at the same instant both pass here. */
	private fun currentVersion(connection: Connection, streamId: String): Long =
		connection.prepareStatement("SELECT coalesce(max(version), 0) FROM events WHERE stream_id = ?").use { statement ->
			statement.setString(1, streamId)
			statement.executeQuery().use { rows ->
				rows.next()
				rows.getLong(1)
			}
		}

	private fun insert(connection: Connection, streamId: String, expectedVersion: Long, events: List<NewEvent>) {
		connection.prepareStatement(
			"""
			INSERT INTO events (stream_id, version, type, schema_version, data, metadata, occurred_at)
			VALUES (?, ?, ?, ?, ?::jsonb, ?::jsonb, ?)
			""".trimIndent(),
		).use { statement ->
			events.forEachIndexed { index, event ->
				statement.setString(1, streamId)
				statement.setLong(2, expectedVersion + index + 1)
				statement.setString(3, event.type)
				statement.setInt(4, event.schemaVersion)
				statement.setString(5, event.data)
				statement.setString(6, event.metadata)
				statement.setTimestamp(7, Timestamp.from(event.occurredAt))
				statement.addBatch()
			}
			statement.executeBatch()
		}
	}

	/** Only this constraint means "somebody wrote first". The batch wraps the Postgres error, so look through the chain. */
	private fun isVersionConflict(error: SQLException): Boolean =
		error.any { cause ->
			cause is PSQLException &&
				cause.sqlState == UNIQUE_VIOLATION &&
				cause.serverErrorMessage?.constraint == VERSION_CONSTRAINT
		}
}
