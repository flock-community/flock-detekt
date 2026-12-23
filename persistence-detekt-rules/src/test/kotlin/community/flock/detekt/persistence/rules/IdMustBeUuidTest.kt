package community.flock.detekt.persistence.rules

import dev.detekt.api.Config
import dev.detekt.test.TestConfig
import dev.detekt.test.lintWithContext
import dev.detekt.test.utils.createEnvironment
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class IdMustBeUuidTest {

    private val env = createEnvironment()
    private val rule = IdMustBeUuid(Config.empty)

    @Test
    fun `reports ids that are not UUIDs, for each default annotation and use-site form`() {
        val code = """
            package com.example

            import jakarta.persistence.Id

            class Session(
                @Id val messageId: String,
            )

            class Charger(
                @field:javax.persistence.Id val serialNumber: String,
            )

            class Tariff(
                @get:org.springframework.data.annotation.Id val code: Long,
            )

            class Card {
                @Id
                var id: Long? = null
            }
        """.trimIndent()

        val findings = rule.lintWithContext(env, code, *STAND_INS)
        assertEquals(4, findings.size)
        assertEquals(
            "Id `messageId` is a `String`; a database id must be a `UUID` or `Uuid`.",
            findings[0].message,
        )
    }

    @Test
    fun `does not report UUID ids, nullable UUID ids or annotations from other packages`() {
        val code = """
            @file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

            package com.example

            import jakarta.persistence.Id
            import java.util.UUID
            import kotlin.uuid.Uuid

            class Session(
                @Id val id: UUID,
                val messageId: String,
            )

            class Charger(@field:Id val id: Uuid?)

            class Card {
                @get:Id
                var id: UUID? = null
            }

            class Other(@com.example.other.Id val id: String)
        """.trimIndent()

        assertEquals(0, rule.lintWithContext(env, code, *STAND_INS).size)
    }

    @Test
    fun `reports ids with an added annotation from idAnnotations`() {
        val code = """
            package com.example

            import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey

            class Item(@get:DynamoDbPartitionKey val key: String)
        """.trimIndent()

        val rule = IdMustBeUuid(
            TestConfig(
                "idAnnotations" to listOf(
                    "jakarta.persistence.Id",
                    "software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey",
                )
            )
        )
        assertEquals(1, rule.lintWithContext(env, code, *STAND_INS).size)
    }
}
