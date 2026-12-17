package community.flock.detekt.idioms.rules

import dev.detekt.api.Config
import dev.detekt.test.lint
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class UseDataObjectTest {

    private val rule = UseDataObject(Config.empty)

    @Test
    fun `reports plain objects in sealed interface and sealed class hierarchies`() {
        val code = """
            package com.example

            sealed interface LoadState {
                object Loading : LoadState
                data class Loaded(val items: List<String>) : LoadState
            }

            sealed class Result<out T>
            object Empty : Result<Nothing>()
        """.trimIndent()

        val findings = rule.lint(code)
        assertEquals(2, findings.size)
        assert(findings[0].message.contains("data object Loading"))
    }

    @Test
    fun `does not report data objects and objects outside a sealed hierarchy`() {
        val code = """
            package com.example

            sealed interface LoadState {
                data object Loading : LoadState
            }

            interface Plain
            object NotSealed : Plain
            object Standalone
        """.trimIndent()

        assertEquals(0, rule.lint(code).size)
    }

    @Test
    fun `does not report companion objects, object expressions or objects with their own toString`() {
        val code = """
            package com.example

            sealed interface Event {
                companion object : Event
                object Custom : Event {
                    override fun toString() = "custom"
                }
            }

            val anonymous = object : Event {}
        """.trimIndent()

        assertEquals(0, rule.lint(code).size)
    }
}
