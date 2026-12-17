package community.flock.detekt.idioms.rules

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.psiUtil.containingClassOrObject

/**
 * Rule that reports Java-style getter functions.
 *
 * Kotlin has properties: `fun getName(): String` is written `val name: String`, with a custom
 * getter when the value is computed (`val name: String get() = ...`). Java callers still see
 * `getName()`, so the change is source- and binary-compatible for Java code.
 *
 * Reported functions are named `get` followed by an upper-case letter (backticked names such as
 * test names are not), take no parameters and no type parameters, and have an expression body
 * whose declared type, if any, is not `Unit`. Skipped are:
 * - functions with a block body (`{ ... }`): a block body usually does work, such as I/O or
 *   building a value step by step, which the Kotlin coding conventions advise against in a property;
 * - functions with the `override`, `open`, `abstract`, `suspend` or `operator` modifier, and
 *   functions declared in an interface: overrides would have to change too, or a property cannot
 *   express them;
 * - functions with any annotation other than `@Suppress`: an annotation usually means a framework
 *   calls the function as a method (`@GetMapping`, `@Query`, `@Bean`, `@JsonIgnore`, `@JvmStatic`).
 *
 * The rule cannot see side effects: suppress it on a `getX()` that changes state or does I/O.
 *
 * <noncompliant>
 * class Charger(private val connectors: List<Connector>) {
 *     fun getConnectorCount(): Int = connectors.size
 * }
 * </noncompliant>
 *
 * <compliant>
 * class Charger(private val connectors: List<Connector>) {
 *     val connectorCount: Int get() = connectors.size
 * }
 * </compliant>
 */
class UsePropertyForGetter(config: Config) : Rule(
    config,
    "Functions named `getX()` without parameters should be properties (`val x`)."
) {

    override fun visitNamedFunction(function: KtNamedFunction) {
        super.visitNamedFunction(function)
        val name = function.name ?: return
        if (!GETTER_NAME.matches(name)) return
        if (function.valueParameters.isNotEmpty() || function.typeParameters.isNotEmpty()) return
        if (!function.hasBody() || function.hasBlockBody() || function.typeReference?.text == "Unit") return
        if (SKIPPED_MODIFIERS.any { function.hasModifier(it) }) return
        if ((function.containingClassOrObject as? KtClass)?.isInterface() == true) return
        if (function.annotationEntries.any { it.shortName?.asString() !in ALLOWED_ANNOTATIONS }) return

        val propertyName = name.removePrefix("get").replaceFirstChar { it.lowercaseChar() }
        val receiver = function.receiverTypeReference?.let { "${it.text}." }.orEmpty()
        report(
            Finding(
                Entity.atName(function),
                "Replace `fun $receiver$name()` with the property `val $receiver$propertyName`" +
                    " (use `get() = ...` if the value is computed)."
            )
        )
    }

    private companion object {
        val GETTER_NAME = Regex("get[A-Z]\\w*")
        val ALLOWED_ANNOTATIONS = setOf("Suppress", "SuppressWarnings")
        val SKIPPED_MODIFIERS = listOf(
            KtTokens.OVERRIDE_KEYWORD,
            KtTokens.OPEN_KEYWORD,
            KtTokens.ABSTRACT_KEYWORD,
            KtTokens.SUSPEND_KEYWORD,
            KtTokens.OPERATOR_KEYWORD,
        )
    }
}
