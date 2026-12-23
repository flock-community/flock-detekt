package community.flock.detekt.persistence.rules

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.RequiresAnalysisApi
import dev.detekt.api.Rule
import dev.detekt.api.config
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.singleFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaConstructorSymbol
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtCallableDeclaration
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.psiUtil.collectDescendantsOfType

class IdMustNotBeRandomUuid(config: Config) :
    Rule(config, "A database id must not be a random (v4) UUID."),
    RequiresAnalysisApi {

    private val idAnnotations: List<String> by config(DEFAULT_ID_ANNOTATIONS)
    private val message: String by config(
        "A database id must not be a random (v4) UUID. Create it with a UUID v7 generator, " +
            "such as `Uuid.generateV7()`."
    )

    override fun visitProperty(property: KtProperty) {
        super.visitProperty(property)
        checkDefaultValue(property, property.initializer)
    }

    override fun visitParameter(parameter: KtParameter) {
        super.visitParameter(parameter)
        if (parameter.hasValOrVar()) checkDefaultValue(parameter, parameter.defaultValue)
    }

    override fun visitCallExpression(expression: KtCallExpression) {
        super.visitCallExpression(expression)
        if (expression.valueArguments.isEmpty()) return
        val idArguments = analyze(expression) {
            val call = expression.resolveToCall()?.singleFunctionCallOrNull() ?: return@analyze emptyList()
            if (call.symbol !is KaConstructorSymbol) return@analyze emptyList()
            call.argumentMapping.filter { (_, parameter) ->
                val property = parameter.symbol.generatedPrimaryConstructorProperty
                property != null && annotationsOf(property, parameter.symbol).hasAny(idAnnotations)
            }.keys
        }
        idArguments.forEach(::reportV4Calls)
    }

    private fun checkDefaultValue(declaration: KtCallableDeclaration, value: KtExpression?) {
        if (value == null || declaration.annotationEntries.isEmpty()) return
        val isId = analyze(declaration) {
            propertyOf(declaration)?.let { annotationsOf(it).hasAny(idAnnotations) } == true
        }
        if (isId) reportV4Calls(value)
    }

    private fun reportV4Calls(value: KtExpression) {
        value.collectDescendantsOfType<KtCallExpression>()
            .filter(::isV4Call)
            .forEach { report(Finding(Entity.from(it), message)) }
    }

    private fun isV4Call(call: KtCallExpression): Boolean = analyze(call) {
        call.resolveToCall()?.singleFunctionCallOrNull()?.symbol?.callableId?.asSingleFqName()?.asString() in V4_CALLS
    }

    private companion object {
        val V4_CALLS = setOf(
            "java.util.UUID.randomUUID",
            "kotlin.uuid.Uuid.Companion.random",
            "kotlin.uuid.Uuid.Companion.generateV4",
        )
    }
}
