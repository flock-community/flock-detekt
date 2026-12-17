package community.flock.detekt.idioms.rules

import dev.detekt.api.Config
import dev.detekt.test.TestConfig
import dev.detekt.test.lint
import org.jetbrains.kotlin.config.ApiVersion
import org.jetbrains.kotlin.config.LanguageFeature
import org.jetbrains.kotlin.config.LanguageVersion
import org.jetbrains.kotlin.config.LanguageVersionSettingsImpl
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class RedundantFieldUseSiteTargetTest {

    private val rule = RedundantFieldUseSiteTarget(Config.empty)

    @Test
    fun `reports field targets on bean validation annotations of constructor properties`() {
        val code = """
            package com.example

            import jakarta.validation.Valid
            import jakarta.validation.constraints.NotBlank
            import javax.validation.constraints.*

            data class CreateUser(
                @field:NotBlank val name: String,
                @field:Size(max = 10) var nick: String,
                @field:jakarta.validation.constraints.Email val email: String,
                @field:Valid val address: Address,
            )
        """.trimIndent()

        val findings = rule.lint(code)
        assertEquals(4, findings.size)
        assert(findings[0].message.contains("`@NotBlank` instead of `@field:NotBlank`"))
    }

    @Test
    fun `does not report other targets, other annotations, plain parameters or class body properties`() {
        val code = """
            package com.example

            import jakarta.validation.constraints.NotBlank
            import com.fasterxml.jackson.annotation.JsonProperty

            class CreateUser(
                @NotBlank val name: String,
                @param:NotBlank val alias: String,
                @field:JsonProperty("x") val x: String,
                @field:Unknown val y: String,
                plain: String,
            ) {
                @field:NotBlank val inBody: String = plain
            }
        """.trimIndent()

        assertEquals(0, rule.lint(code).size)
    }

    @Test
    fun `uses the configured annotation packages`() {
        val code = """
            package com.example

            import com.example.validation.Positive
            import jakarta.validation.constraints.NotBlank

            data class Amount(@field:Positive val value: Int, @field:NotBlank val unit: String)
        """.trimIndent()

        val configured = RedundantFieldUseSiteTarget(TestConfig("annotationPackages" to listOf("com.example.validation")))
        val findings = configured.lint(code)
        assertEquals(1, findings.size)
        assert(findings[0].message.contains("Positive"))
    }

    @Test
    fun `reports only when the language settings enable the new default target rule`() {
        val code = """
            package com.example

            import jakarta.validation.constraints.NotBlank

            data class CreateUser(@field:NotBlank val name: String)
        """.trimIndent()

        val kotlin23 = LanguageVersionSettingsImpl(LanguageVersion.KOTLIN_2_3, ApiVersion.KOTLIN_2_3)
        val kotlin23WithFlag = LanguageVersionSettingsImpl(
            LanguageVersion.KOTLIN_2_3,
            ApiVersion.KOTLIN_2_3,
            emptyMap(),
            mapOf(LanguageFeature.PropertyParamAnnotationDefaultTargetMode to LanguageFeature.State.ENABLED),
        )
        val kotlin24FirstOnly = LanguageVersionSettingsImpl(
            LanguageVersion.KOTLIN_2_4,
            ApiVersion.KOTLIN_2_4,
            emptyMap(),
            mapOf(LanguageFeature.PropertyParamAnnotationDefaultTargetMode to LanguageFeature.State.DISABLED),
        )

        assertEquals(0, rule.lint(code, kotlin23).size)
        assertEquals(1, rule.lint(code, kotlin23WithFlag).size)
        assertEquals(0, rule.lint(code, kotlin24FirstOnly).size)
    }
}
