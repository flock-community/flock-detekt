package community.flock.detekt.idioms.rules

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.RequiresAnalysisApi
import dev.detekt.api.Rule
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.singleFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaClassKind
import org.jetbrains.kotlin.analysis.api.symbols.KaClassSymbol
import org.jetbrains.kotlin.name.CallableId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.psi.KtCallExpression

/**
 * Rule that reports `values()` on enum classes and `enumValues<T>()`.
 *
 * `values()` allocates and copies a new array on every call, and an array is mutable. Since
 * Kotlin 1.9, `entries` returns a pre-allocated, immutable `EnumEntries<E>` (a `List<E>`), and
 * `enumEntries<T>()` replaces `enumValues<T>()`.
 *
 * This rule needs type resolution to know the receiver is an enum, so it only runs in the
 * type-resolving tasks (e.g. `detektMain`, `detektTest`). Java enums are covered too.
 *
 * <noncompliant>
 * enum class Color { RED, GREEN }
 *
 * val names = Color.values().map { it.name }
 * inline fun <reified T : Enum<T>> all() = enumValues<T>()
 * </noncompliant>
 *
 * <compliant>
 * enum class Color { RED, GREEN }
 *
 * val names = Color.entries.map { it.name }
 * inline fun <reified T : Enum<T>> all() = enumEntries<T>()
 * </compliant>
 */
class UseEnumEntries(config: Config) :
    Rule(
        config,
        "Use `entries` instead of `values()` on enum classes, and `enumEntries<T>()` instead of `enumValues<T>()`."
    ),
    RequiresAnalysisApi {

    override fun visitCallExpression(expression: KtCallExpression) {
        super.visitCallExpression(expression)
        val name = expression.calleeExpression?.text
        if (name != "values" && name != "enumValues") return
        if (expression.valueArguments.isNotEmpty()) return

        val message = analyze(expression) {
            val callableId = expression.resolveToCall()?.singleFunctionCallOrNull()?.symbol?.callableId
                ?: return@analyze null
            when {
                callableId == ENUM_VALUES -> "Use `enumEntries<T>()` instead of `enumValues<T>()`."
                callableId.callableName == VALUES && isEnumClass(callableId) ->
                    "Use `${callableId.classId?.shortClassName}.entries` instead of `values()`."
                else -> null
            }
        }
        if (message != null) {
            report(Finding(Entity.from(expression), message))
        }
    }

    private fun KaSession.isEnumClass(callableId: CallableId): Boolean {
        val classId = callableId.classId ?: return false
        return (findClass(classId) as? KaClassSymbol)?.classKind == KaClassKind.ENUM_CLASS
    }

    private companion object {
        val VALUES = Name.identifier("values")
        val ENUM_VALUES = CallableId(FqName("kotlin"), Name.identifier("enumValues"))
    }
}
