# Motor (Kotlin, Spring Batch)

- Build: `scripts/check.sh kt` na raiz (usa `./gradlew test -q`). Não rode `bootRun` sem a fatia pedir.
- Versões só em `gradle/libs.versions.toml`. Toolchain Java 25.
- O núcleo de crédito fica num pacote `dominio`, sem import de Spring, banco ou relógio. Ele é manual.
- Spring Batch: job e steps em `@Configuration`; leitura do bucket em chunks; nada de carregar arquivo inteiro.
