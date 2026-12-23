package community.flock.detekt.persistence.rules

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.RequiresAnalysisApi
import dev.detekt.api.Rule
import dev.detekt.api.config
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.annotations.KaAnnotation
import org.jetbrains.kotlin.analysis.api.annotations.KaAnnotationValue
import org.jetbrains.kotlin.analysis.api.resolution.singleFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaConstructorSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaPropertySymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtCallableDeclaration
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtQualifiedExpression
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
        checkIdDeclaration(property, property.initializer)
    }

    override fun visitParameter(parameter: KtParameter) {
        super.visitParameter(parameter)
        if (parameter.hasValOrVar()) checkIdDeclaration(parameter, parameter.defaultValue)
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

    override fun visitBinaryExpression(expression: KtBinaryExpression) {
        super.visitBinaryExpression(expression)
        if (expression.operationToken != KtTokens.EQ) return
        val value = expression.right ?: return
        val left = expression.left
        val target = (left as? KtQualifiedExpression)?.selectorExpression ?: left
        if (target !is KtNameReferenceExpression) return
        val isId = analyze(target) {
            val property = target.mainReference.resolveToSymbol() as? KaPropertySymbol
            property != null && annotationsOf(property).hasAny(idAnnotations)
        }
        if (isId) reportV4Calls(value)
    }

    private fun checkIdDeclaration(declaration: KtCallableDeclaration, value: KtExpression?) {
        if (declaration.annotationEntries.isEmpty()) return
        val generatesV4 = analyze(declaration) {
            val property = propertyOf(declaration) ?: return@analyze null
            val annotations = annotationsOf(property)
            if (!annotations.hasAny(idAnnotations)) return@analyze null
            val isUuid = (property.returnType as? KaClassType)?.classId?.asFqNameString() == "java.util.UUID"
            hibernateGeneratesV4(annotations, isUuid)
        } ?: return
        if (generatesV4) report(Finding(Entity.from(declaration), message))
        if (value != null) reportV4Calls(value)
    }

    // Hibernate's UuidGenerator: style AUTO (the default) and RANDOM are v4. GenerationType.UUID, and
    // AUTO (the default) on a UUID id, use it with its default style unless @UuidGenerator sets one.
    private fun hibernateGeneratesV4(annotations: List<KaAnnotation>, isUuid: Boolean): Boolean {
        val uuidGenerator = annotations.firstOrNull { it.classId?.asFqNameString() == UUID_GENERATOR }
        if (uuidGenerator != null) return uuidGenerator.enumArgument("style", "AUTO") in setOf("AUTO", "RANDOM")
        val generatedValue = annotations.firstOrNull { it.classId?.asFqNameString() in GENERATED_VALUE }
            ?: return false
        return when (generatedValue.enumArgument("strategy", "AUTO")) {
            "UUID" -> true
            "AUTO" -> isUuid
            else -> false
        }
    }

    private fun KaAnnotation.enumArgument(name: String, default: String): String? {
        val argument = arguments.firstOrNull { it.name.asString() == name } ?: return default
        return (argument.expression as? KaAnnotationValue.EnumEntryValue)?.callableId?.callableName?.asString()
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
        const val UUID_GENERATOR = "org.hibernate.annotations.UuidGenerator"
        val GENERATED_VALUE = setOf("jakarta.persistence.GeneratedValue", "javax.persistence.GeneratedValue")
    }
}
