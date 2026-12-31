package com.danillomello.creditlab.eventstore

import org.postgresql.ds.PGSimpleDataSource
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.MountableFile
import java.nio.file.Path
import javax.sql.DataSource

/**
 * One real Postgres for the whole test run, with the migrations of `db/migrations` applied by the image at start,
 * in file name order: that is why their numbers have three digits.
 * It is never cleaned between tests: each test uses its own stream id.
 */
object TestPostgres {
	val dataSource: DataSource by lazy {
		val container = PostgreSQLContainer("postgres:18.7-alpine")
			.withCopyFileToContainer(
				MountableFile.forHostPath(Path.of(System.getProperty("migrations.dir"))),
				"/docker-entrypoint-initdb.d",
			)
		container.start()
		PGSimpleDataSource().apply {
			setURL(container.jdbcUrl)
			user = container.username
			password = container.password
		}
	}
}
