package community.flock.detekt.idioms.rules

import dev.detekt.api.Config
import dev.detekt.test.lint
import org.jetbrains.kotlin.config.ApiVersion
import org.jetbrains.kotlin.config.LanguageFeature
import org.jetbrains.kotlin.config.LanguageVersion
import org.jetbrains.kotlin.config.LanguageVersionSettingsImpl
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class UseMultiDollarInterpolationTest {

    private val rule = UseMultiDollarInterpolation(Config.empty)

    @Test
    fun `reports backslash-escaped dollars and the char-literal workaround`() {
        val code = $$$"""
            val price = "\$${amount}"
            val schema = '''{ "${'$'}schema": "$title" }'''
        """.trimIndent().withRawStrings()

        assertEquals(2, rule.lint(code).size)
    }

    @Test
    fun `reports only when the language settings support multi-dollar interpolation`() {
        val code = """val price = "\$5""""
        val kotlin21 = LanguageVersionSettingsImpl(LanguageVersion.KOTLIN_2_1, ApiVersion.KOTLIN_2_1)
        val kotlin21WithFlag = LanguageVersionSettingsImpl(
            LanguageVersion.KOTLIN_2_1,
            ApiVersion.KOTLIN_2_1,
            emptyMap(),
            mapOf(LanguageFeature.MultiDollarInterpolation to LanguageFeature.State.ENABLED),
        )
        val kotlin22 = LanguageVersionSettingsImpl(LanguageVersion.KOTLIN_2_2, ApiVersion.KOTLIN_2_2)

        assertEquals(0, rule.lint(code, kotlin21).size)
        assertEquals(1, rule.lint(code, kotlin21WithFlag).size)
        assertEquals(1, rule.lint(code, kotlin22).size)
    }

    @Test
    fun `reports a string with several escapes once`() {
        val code = $$$"""
            val query = "\$first \$second ${'$'}third"
        """.trimIndent().withRawStrings()

        assertEquals(1, rule.lint(code).size)
    }

    @Test
    fun `does not report multi-dollar strings or strings without escaped dollars`() {
        val code = $$$$"""
            val schema = $$'''{ "$schema": "$$title" }'''
            val price = $$"$$${amount}"
            val greeting = "Hello $name, you owe ${amount * 2}"
            val escapedBackslash = "C:\\"
        """.trimIndent().withRawStrings()

        assertEquals(0, rule.lint(code).size)
    }

    // Kotlin raw strings cannot contain `"""`, so the samples write raw strings as `'''`.
    private fun String.withRawStrings() = replace("'''", "\"\"\"")
}
