# Engine (Kotlin, Spring Batch)

- Build: `scripts/check.sh kt` from the root (runs `./gradlew test -q`). Do not run `bootRun` unless the slice asks for it.
- Versions only in `gradle/libs.versions.toml`. Java 25 toolchain.
- The credit core lives in a `domain` package with no Spring, database or clock imports. It is manual.
- Spring Batch: jobs and steps in `@Configuration`; read bucket files in chunks; never load a whole file in memory.
