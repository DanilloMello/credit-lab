package com.danillomello.creditlab.eventstore

import java.time.Instant

/** An event about to be written. [data] is a JSON object that carries its own `type` and `schemaVersion` (ADR 004). */
data class NewEvent(
	val type: String,
	val schemaVersion: Int,
	val data: String,
	val occurredAt: Instant,
	val metadata: String = "{}",
)

/** An event read back. [version] is its number in the stream, [position] its number in the whole table. */
data class StoredEvent(
	val position: Long,
	val streamId: String,
	val version: Long,
	val type: String,
	val schemaVersion: Int,
	val data: String,
	val metadata: String,
	val occurredAt: Instant,
)

/** A conflict is an expected answer, not an exception: the caller rereads the stream and decides again. */
sealed interface AppendResult {
	/** [version] is the stream's version after the write. */
	data class Appended(val version: Long) : AppendResult

	data object Conflict : AppendResult
}

interface EventStore {
	/**
	 * Writes all [events] or none. [expectedVersion] is the version the caller read, 0 for a new stream.
	 * If the stream is at any other version, nothing is written and the answer is [AppendResult.Conflict].
	 */
	fun append(streamId: String, expectedVersion: Long, events: List<NewEvent>): AppendResult

	/** The events of the stream in version order; empty when the stream does not exist. */
	fun read(streamId: String): List<StoredEvent>
}
