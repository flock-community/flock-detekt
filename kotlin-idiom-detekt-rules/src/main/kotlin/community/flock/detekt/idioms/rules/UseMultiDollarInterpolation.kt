package community.flock.detekt.idioms.rules

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.config.LanguageFeature
import org.jetbrains.kotlin.psi.KtBlockStringTemplateEntry
import org.jetbrains.kotlin.psi.KtEscapeStringTemplateEntry
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtStringTemplateEntry
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.psiUtil.collectDescendantsOfType

/**
 * Rule that reports string literals that escape a dollar sign with `\$` or `${'$'}`.
 *
 * Since Kotlin 2.2 (stable), multi-dollar interpolation sets how many `$` start an
 * interpolation: in `$$"..."` a single `$` is a literal character and `$$name` interpolates.
 * This makes strings with literal dollars, such as JSON schemas, GraphQL queries, regular
 * expressions, Spring property placeholders and password hashes, readable without escapes. In raw
 * strings (`"""`), where `\$` does not work, it replaces the `${'$'}` workaround.
 *
 * Every escaped dollar is reported, also where the escape is not needed (as in `"^[A-Z]{2}\$"`):
 * one rule, "a string with a literal dollar gets a `$$` prefix", is easier to follow than knowing
 * when a lone `$` is already literal. The rule reports each string literal once, however many
 * escapes it contains, and skips strings that already use a multi-dollar prefix.
 *
 * The rule only reports when the language settings support multi-dollar interpolation: Kotlin 2.2+,
 * or 2.1 with `-Xmulti-dollar-interpolation`. detekt's Gradle tasks pass the compile task's
 * `languageVersion` and `freeCompilerArgs`; without an explicit `languageVersion`, detekt assumes
 * the Kotlin version it embeds.
 *
 * <noncompliant>
 * val schema = """{ "${'$'}schema": "https://json-schema.org/draft/2020-12/schema", "title": "$title" }"""
 * val price = "\$${amount}"
 * @Value("\${kafka.topics.sessions}") val topic: String
 * </noncompliant>
 *
 * <compliant>
 * val schema = $$"""{ "$schema": "https://json-schema.org/draft/2020-12/schema", "title": "$$title" }"""
 * val price = $$"$$${amount}"
 * @Value($$"${kafka.topics.sessions}") val topic: String
 * </compliant>
 */
class UseMultiDollarInterpolation(config: Config) : Rule(
    config,
    $$"Use multi-dollar interpolation (`$$\"...\"`) instead of escaping dollar signs with `\\$` or `${'$'}`."
) {

    override fun visitKtFile(file: KtFile) {
        super.visitKtFile(file)
        if (!languageVersionSettings.supportsFeature(LanguageFeature.MultiDollarInterpolation)) return
        stringsWithEscapedDollars(file).forEach { expression ->
            report(
                Finding(
                    Entity.from(expression),
                    $$$"This string escapes '$' with `\\$` or `${'$'}`. Use multi-dollar interpolation instead: " +
                        $$$"prefix the string with `$$`, write literal dollars as `$`, and interpolate with `$$name` " +
                        $$$"or `$${expression}`."
                )
            )
        }
    }

    private fun stringsWithEscapedDollars(file: KtFile): List<KtStringTemplateExpression> =
        file.collectDescendantsOfType<KtStringTemplateExpression>(::needsPrefix)

    private fun needsPrefix(expression: KtStringTemplateExpression): Boolean =
        !expression.text.startsWith("$") && expression.entries.any(::isEscapedDollar)

    private fun isEscapedDollar(entry: KtStringTemplateEntry): Boolean = when (entry) {
        is KtEscapeStringTemplateEntry -> entry.text == "\\$"
        is KtBlockStringTemplateEntry -> entry.expression?.text == "'$'"
        else -> false
    }
}
