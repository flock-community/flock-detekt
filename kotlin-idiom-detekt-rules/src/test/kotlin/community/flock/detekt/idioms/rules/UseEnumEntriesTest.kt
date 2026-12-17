package community.flock.detekt.idioms.rules

import dev.detekt.api.Config
import dev.detekt.test.lintWithContext
import dev.detekt.test.utils.createEnvironment
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class UseEnumEntriesTest {

    private val env = createEnvironment()
    private val rule = UseEnumEntries(Config.empty)

    @Test
    fun `reports values on an enum class, unqualified in the enum body and enumValues`() {
        val code = """
            package com.example

            enum class Color {
                RED, GREEN;

                companion object {
                    fun names() = values().map { it.name }
                }
            }

            fun all() = Color.values()

            inline fun <reified T : Enum<T>> allOf() = enumValues<T>()
        """.trimIndent()

        val findings = rule.lintWithContext(env, code)
        assertEquals(3, findings.size)
        assert(findings.any { it.message.contains("Color.entries") })
        assert(findings.any { it.message.contains("enumEntries<T>()") })
    }

    @Test
    fun `does not report entries and enumEntries`() {
        val code = """
            package com.example

            enum class Color { RED, GREEN }

            fun all() = Color.entries

            inline fun <reified T : Enum<T>> allOf() = enumEntries<T>()
        """.trimIndent()

        val findings = rule.lintWithContext(env, code)
        assertEquals(0, findings.size)
    }

    @Test
    fun `does not report values on non-enum receivers`() {
        val code = """
            package com.example

            object Registry {
                fun values(): List<String> = listOf("a")
            }

            fun all() = Registry.values() + mapOf(1 to "a").values
        """.trimIndent()

        val findings = rule.lintWithContext(env, code)
        assertEquals(0, findings.size)
    }
}
