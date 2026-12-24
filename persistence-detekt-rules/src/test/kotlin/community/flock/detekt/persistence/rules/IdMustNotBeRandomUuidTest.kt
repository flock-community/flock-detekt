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
    fun `reports v4 calls passed as the id when constructing a class, named and positional`() {
        val code = """
            package com.example

            import jakarta.persistence.Id
            import java.util.UUID
            import kotlin.uuid.Uuid

            class SessionEntity(@Id val id: UUID, val name: String)

            class ChargerEntity(@field:Id val id: Uuid, val serialNumber: String)

            fun create(existing: UUID?) = listOf(
                SessionEntity(id = UUID.randomUUID(), name = "a"),
                SessionEntity(name = "b", id = existing ?: UUID.randomUUID()),
                ChargerEntity(Uuid.random(), "c"),
            )
        """.trimIndent()

        assertEquals(3, lint(code).size)
    }

    @Test
    fun `reports v4 calls passed as the id to copy, a superclass constructor and a delegating constructor`() {
        val code = """
            package com.example

            import jakarta.persistence.Id
            import java.util.UUID

            data class SessionEntity(@Id val id: UUID, val name: String)

            open class BaseEntity(@field:Id val id: UUID)

            class ChargerEntity : BaseEntity(UUID.randomUUID())

            class CardEntity(@Id val id: UUID, val number: String) {
                constructor(number: String) : this(UUID.randomUUID(), number)
            }

            fun renew(session: SessionEntity) = session.copy(id = UUID.randomUUID())
        """.trimIndent()

        assertEquals(3, lint(code).size)
    }

    @Test
    fun `does not report v4 calls passed to copy for a non-id property`() {
        val code = """
            package com.example

            import jakarta.persistence.Id
            import java.util.UUID

            data class SessionEntity(@Id val id: UUID, val correlationId: UUID)

            data class Event(val id: UUID)

            fun f(session: SessionEntity, event: Event) = listOf(
                session.copy(correlationId = UUID.randomUUID()),
                event.copy(id = UUID.randomUUID()),
            )
        """.trimIndent()

        assertEquals(0, lint(code).size)
    }

    @Test
    fun `does not report v4 calls passed to other parameters or as ids of unannotated classes`() {
        val code = """
            package com.example

            import jakarta.persistence.Id
            import java.util.UUID
            import kotlin.uuid.Uuid

            class SessionEntity(@Id val id: Uuid, val correlationId: UUID)

            class Event(val id: UUID)

            fun send(key: UUID) = println(key)

            fun create(id: Uuid) = listOf(
                SessionEntity(id = Uuid.generateV7(), correlationId = UUID.randomUUID()),
                SessionEntity(id, UUID.randomUUID()),
                Event(id = UUID.randomUUID()),
                send(UUID.randomUUID()),
            )
        """.trimIndent()

        assertEquals(0, lint(code).size)
    }

    @Test
    fun `reports v4 calls assigned to an id property`() {
        val code = """
            package com.example

            import jakarta.persistence.Id
            import java.util.UUID

            class SessionEntity {
                @Id
                var id: UUID? = null

                @get:Id
                var otherId: UUID? = null

                fun reset() {
                    id = UUID.randomUUID()
                }
            }

            fun create(entity: SessionEntity) {
                entity.id = UUID.randomUUID()
                entity.otherId = UUID.randomUUID()
            }
        """.trimIndent()

        assertEquals(3, lint(code).size)
    }

    @Test
    fun `does not report v4 calls assigned to other properties or locals`() {
        val code = """
            package com.example

            import jakarta.persistence.Id
            import java.util.UUID

            class SessionEntity {
                @Id
                var id: UUID? = null
                var correlationId: UUID? = null
            }

            fun create(entity: SessionEntity, newId: UUID) {
                var key: UUID
                key = UUID.randomUUID()
                entity.correlationId = key
                entity.id = newId
            }
        """.trimIndent()

        assertEquals(0, lint(code).size)
    }

    @Test
    fun `reports ids that Hibernate generates as v4`() {
        val code = """
            package com.example

            import jakarta.persistence.GeneratedValue
            import jakarta.persistence.GenerationType
            import jakarta.persistence.Id
            import java.util.UUID
            import org.hibernate.annotations.UuidGenerator

            class SessionEntity(
                @Id @field:GeneratedValue(strategy = GenerationType.UUID) val id: UUID? = null,
            )

            class AutoEntity {
                @Id @GeneratedValue
                var id: UUID? = null
            }

            class DefaultStyleEntity {
                @Id @GeneratedValue @UuidGenerator
                var id: UUID? = null
            }

            class RandomStyleEntity {
                @Id @UuidGenerator(style = UuidGenerator.Style.RANDOM)
                var id: UUID? = null
            }
        """.trimIndent()

        assertEquals(4, lint(code).size)
    }

    @Test
    fun `does not report time-based Hibernate styles, named or custom generators, numeric generated ids or non-ids`() {
        val code = """
            package com.example

            import jakarta.persistence.GeneratedValue
            import jakarta.persistence.GenerationType
            import jakarta.persistence.Id
            import java.util.UUID
            import org.hibernate.annotations.UuidGenerator

            class V7Entity {
                @Id @GeneratedValue(strategy = GenerationType.UUID) @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
                var id: UUID? = null
            }

            class TimeEntity {
                @Id @UuidGenerator(style = UuidGenerator.Style.TIME)
                var id: UUID? = null
            }

            class SequenceEntity {
                @Id @GeneratedValue
                var id: Long? = null
            }

            class NotAnId {
                @GeneratedValue(strategy = GenerationType.UUID)
                var key: UUID? = null
            }

            class NamedGeneratorEntity {
                @Id @GeneratedValue(generator = "uuid7")
                var id: UUID? = null
            }

            class V7GeneratorType

            @org.hibernate.annotations.IdGeneratorType(V7GeneratorType::class)
            @Target(AnnotationTarget.FIELD)
            annotation class UuidV7Generated

            class CustomGeneratorEntity {
                @Id @GeneratedValue @field:UuidV7Generated
                var id: UUID? = null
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
