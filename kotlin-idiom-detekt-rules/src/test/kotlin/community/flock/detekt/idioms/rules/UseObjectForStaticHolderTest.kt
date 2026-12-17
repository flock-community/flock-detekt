package community.flock.detekt.idioms.rules

import dev.detekt.api.Config
import dev.detekt.test.lint
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class UseObjectForStaticHolderTest {

    private val rule = UseObjectForStaticHolder(Config.empty)

    @Test
    fun `reports classes that only hold a companion object`() {
        val code = """
            package com.example

            class Headers private constructor() {
                companion object {
                    const val CORRELATION_ID = "X-Correlation-Id"
                }
            }

            class Defaults {
                companion object {
                    val TIMEOUT = 30
                }
            }
        """.trimIndent()

        val findings = rule.lint(code)
        assertEquals(2, findings.size)
        assert(findings[0].message.contains("object Headers"))
    }

    @Test
    fun `does not report classes with other members, constructor parameters, supertypes or annotations`() {
        val code = """
            package com.example

            class WithMember {
                fun hello() = "hi"
                companion object { const val A = 1 }
            }

            class WithParam(val name: String) {
                companion object { const val A = 1 }
            }

            class WithSupertype : Runnable {
                companion object { const val A = 1 }
            }

            @Suppress("unused")
            class Annotated {
                companion object { const val A = 1 }
            }

            open class Open {
                companion object { const val A = 1 }
            }
        """.trimIndent()

        assertEquals(0, rule.lint(code).size)
    }

    @Test
    fun `does not report a class that is instantiated in the same file`() {
        val code = """
            package com.example

            class Marker {
                companion object { fun create() = Marker() }
            }
        """.trimIndent()

        assertEquals(0, rule.lint(code).size)
    }
}
