package community.flock.detekt.idioms.rules

import dev.detekt.api.Config
import dev.detekt.test.lint
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class UsePropertyForGetterTest {

    private val rule = UsePropertyForGetter(Config.empty)

    @Test
    fun `reports getter functions with a return type or expression body`() {
        val code = """
            package com.example

            class Charger(private val connectors: List<String>) {
                fun getConnectorCount(): Int = connectors.size
                @Suppress("unused") fun getFirst() = connectors.first()
            }
        """.trimIndent()

        val findings = rule.lint(code)
        assertEquals(2, findings.size)
        assert(findings[0].message.contains("val connectorCount"))
    }

    @Test
    fun `keeps the receiver of an extension getter in the message`() {
        val code = """
            package com.example

            fun String.getInitial(): Char = first()
        """.trimIndent()

        val findings = rule.lint(code)
        assertEquals(1, findings.size)
        assert(findings[0].message.contains("`val String.initial`"))
    }

    @Test
    fun `does not report getters with parameters, Unit result, skipped modifiers or annotations`() {
        val code = """
            package com.example

            interface Named {
                fun getName(): String
                fun getDefault(): String = "default"
            }

            abstract class Base {
                abstract fun getId(): String
                open fun getScore(): Int = 0
            }

            class Impl : Base() {
                override fun getId(): String = "impl"
                fun getById(id: String): String = id
                fun <T> getTyped(): T? = null
                suspend fun getRemote(): String = "remote"
                operator fun getValue(): String = "v"
                fun getNothing() { println("side effect") }
                fun getLatest(): String {
                    return "loaded"
                }
                fun getUnit(): Unit = Unit
                @GetMapping("/all") fun getAll(): List<String> = emptyList()
                @JsonIgnore fun getHours(): Long = 1
                fun getter(): String = "not a getter name"
                @Test fun `getById should return the item`() = Unit
                @Test fun `getAll returns items`(): String = "test"
                companion object {
                    @JvmStatic fun getInstance(): Impl = Impl()
                }
            }
        """.trimIndent()

        assertEquals(0, rule.lint(code).size)
    }
}
