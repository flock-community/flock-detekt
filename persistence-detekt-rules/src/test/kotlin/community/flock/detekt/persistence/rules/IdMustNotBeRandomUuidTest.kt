package community.flock.detekt.persistence.rules

import dev.detekt.api.Config
import dev.detekt.test.TestConfig
import dev.detekt.test.lintWithContext
import dev.detekt.test.utils.createEnvironment
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class IdMustNotBeRandomUuidTest {

    private val env = createEnvironment()
    private val rule = IdMustNotBeRandomUuid(Config.empty)

    private fun lint(code: String, rule: IdMustNotBeRandomUuid = this.rule) =
        rule.lintWithContext(env, "@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)\n\n$code", *STAND_INS)

    @Test
    fun `reports v4 calls in the default value of an id`() {
        val code = """
            package com.example

            import jakarta.persistence.Id
            import java.util.UUID
            import java.util.UUID.randomUUID
            import kotlin.uuid.Uuid
            import kotlin.uuid.toJavaUuid

            class Session(
                @Id val id: UUID = UUID.randomUUID(),
            )

            class Charger(@field:Id val id: Uuid = Uuid.random())

            class Tariff(@get:Id val id: Uuid = Uuid.generateV4())

            class Card(@Id val id: UUID = Uuid.random().toJavaUuid())

            class Token {
                @Id
                var id: UUID? = randomUUID()
            }
        """.trimIndent()

        val findings = lint(code)
        assertEquals(5, findings.size)
        assertEquals(
            "A database id must not be a random (v4) UUID. Create it with a UUID v7 generator, " +
                "such as `Uuid.generateV7()`.",
            findings[0].message,
        )
    }

    @Test
    fun `does not report v7 defaults, non-id properties, other annotations or ids from a function`() {
        val code = """
            package com.example

            import jakarta.persistence.Id
            import java.util.UUID
            import kotlin.time.Clock
            import kotlin.uuid.Uuid

            fun newId(): UUID = UUID(0, 0)

            class Session(
                @Id val id: Uuid = Uuid.generateV7(),
                val correlationId: UUID = UUID.randomUUID(),
            )

            class Charger(@Id val id: Uuid = Uuid.generateV7NonMonotonicAt(Clock.System.now()))

            class Card(@Id val id: UUID = newId())

            class Other(@com.example.other.Id val id: UUID = UUID.randomUUID())

            fun handle() {
                val messageKey = UUID.randomUUID()
                println(messageKey)
            }
        """.trimIndent()

        assertEquals(0, lint(code).size)
    }

    @Test
    fun `uses the configured message`() {
        val code = """
            package com.example

            import jakarta.persistence.Id
            import java.util.UUID

            class Session(@Id val id: UUID = UUID.randomUUID())
        """.trimIndent()

        val rule = IdMustNotBeRandomUuid(TestConfig("message" to "Use nl.fastned.uuid.UuidV7Generator."))
        assertEquals("Use nl.fastned.uuid.UuidV7Generator.", lint(code, rule).single().message)
    }
}
