package community.flock.detekt.persistence.rules

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.RequiresAnalysisApi
import dev.detekt.api.Rule
import dev.detekt.api.config
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.annotations.KaAnnotation
import org.jetbrains.kotlin.analysis.api.annotations.KaAnnotationValue
import org.jetbrains.kotlin.analysis.api.resolution.singleFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaConstructorSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaFunctionSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaPropertySymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaValueParameterSymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtCallElement
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtCallableDeclaration
import org.jetbrains.kotlin.psi.KtConstructorDelegationCall
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtSuperTypeCallEntry
import org.jetbrains.kotlin.psi.psiUtil.collectDescendantsOfType

/**
 * Rule that reports a random (v4) UUID used as a database id.
 *
 * A property is an id when it has one of the `idAnnotations`, resolved by fully qualified name
 * (by default `jakarta.persistence.Id`, `javax.persistence.Id` and
 * `org.springframework.data.annotation.Id`), in any use-site form. The v4 calls are
 * `java.util.UUID.randomUUID()`, `kotlin.uuid.Uuid.random()` and `kotlin.uuid.Uuid.generateV4()`.
 * The rule reports such a call when it appears:
 * - in the default value of an id property;
 * - in the argument for an id property when constructing its class, named or positional, including
 *   a superclass constructor call, a `this(...)` delegation and a data class `copy(...)`;
 * - on the right-hand side of an assignment to an id property.
 *
 * It also reports an id that Hibernate generates as v4: `@GeneratedValue(strategy = UUID)`,
 * `@GeneratedValue` with `AUTO` (the default) on a `java.util.UUID` id, and `@UuidGenerator` with
 * style `AUTO` (the default) or `RANDOM`. Not reported: a `@UuidGenerator` with another style
 * (`TIME` is version 1 and `VERSION_6`/`VERSION_7` are time-based, per Hibernate's user guide), a
 * `@GeneratedValue` that names a `generator`, and an id with another annotation that is itself
 * annotated with Hibernate's `@IdGeneratorType` (a custom generator).
 *
 * A v4 call anywhere else, such as a correlation id or a Kafka key, is not reported. Set `message`
 * to name the generator your project uses.
 *
 * Known limit: the rule only sees the call that creates the UUID. An id passed in as a variable, a
 * parameter or the result of another function is not reported, because the rule cannot know which
 * version it is. A UUID computed in a getter body is not checked either.
 *
 * The default configuration excludes test sources (`src/test`): tests often create ids with
 * `UUID.randomUUID()`.
 *
 * This rule needs type resolution, so it only runs in the type-resolving tasks (e.g. `detektMain`,
 * `detektTest`).
 *
 * <noncompliant>
 * @Entity
 * class SessionEntity(@Id val id: UUID = UUID.randomUUID())
 *
 * val session = SessionEntity(id = UUID.randomUUID())
 * </noncompliant>
 *
 * <compliant>
 * @Entity
 * class SessionEntity(@Id val id: UUID = Uuid.generateV7().toJavaUuid())
 *
 * val session = SessionEntity(id = Uuid.generateV7().toJavaUuid())
 * </compliant>
 */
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
        checkIdArguments(expression)
    }

    override fun visitSuperTypeCallEntry(call: KtSuperTypeCallEntry) {
        super.visitSuperTypeCallEntry(call)
        checkIdArguments(call)
    }

    override fun visitConstructorDelegationCall(call: KtConstructorDelegationCall) {
        super.visitConstructorDelegationCall(call)
        checkIdArguments(call)
    }

    private fun checkIdArguments(element: KtCallElement) {
        if (element.valueArguments.isEmpty()) return
        val idArguments = analyze(element) {
            val call = element.resolveToCall()?.singleFunctionCallOrNull() ?: return@analyze emptyList()
            call.argumentMapping.filter { (_, parameter) ->
                val property = propertyFor(call.symbol, parameter.symbol)
                property != null && annotationsOf(property, parameter.symbol).hasAny(idAnnotations)
            }.keys
        }
        idArguments.forEach(::reportV4Calls)
    }

    // A constructor parameter declares its property; a parameter of a data class's copy has its name.
    private fun KaSession.propertyFor(function: KaFunctionSymbol, parameter: KaValueParameterSymbol): KaPropertySymbol? {
        if (function is KaConstructorSymbol) return parameter.generatedPrimaryConstructorProperty
        val callableId = function.callableId ?: return null
        if (callableId.callableName.asString() != "copy") return null
        val dataClass = callableId.classId?.let(::findClass) as? KaNamedClassSymbol ?: return null
        if (!dataClass.isData) return null
        return dataClass.declaredMemberScope.callables(parameter.name).filterIsInstance<KaPropertySymbol>().firstOrNull()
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
    // AUTO (the default) on a UUID id, use it with its default style, unless @UuidGenerator sets one,
    // @GeneratedValue names a generator, or another @IdGeneratorType annotation replaces it.
    private fun KaSession.hibernateGeneratesV4(annotations: List<KaAnnotation>, isUuid: Boolean): Boolean {
        val uuidGenerator = annotations.firstOrNull { it.classId?.asFqNameString() == UUID_GENERATOR }
        if (uuidGenerator != null) return uuidGenerator.enumArgument("style", "AUTO") in setOf("AUTO", "RANDOM")
        if (annotations.any { isGeneratorAnnotation(it) }) return false
        val generatedValue = annotations.firstOrNull { it.classId?.asFqNameString() in GENERATED_VALUE }
            ?: return false
        if (generatedValue.stringArgument("generator").isNotEmpty()) return false
        return when (generatedValue.enumArgument("strategy", "AUTO")) {
            "UUID" -> true
            "AUTO" -> isUuid
            else -> false
        }
    }

    private fun KaSession.isGeneratorAnnotation(annotation: KaAnnotation): Boolean =
        annotation.classId?.let(::findClass)?.annotations?.any {
            it.classId?.asFqNameString() == ID_GENERATOR_TYPE
        } == true

    private fun KaAnnotation.stringArgument(name: String): String {
        val argument = arguments.firstOrNull { it.name.asString() == name } ?: return ""
        return (argument.expression as? KaAnnotationValue.ConstantValue)?.value?.value as? String ?: ""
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
        const val ID_GENERATOR_TYPE = "org.hibernate.annotations.IdGeneratorType"
        val GENERATED_VALUE = setOf("jakarta.persistence.GeneratedValue", "javax.persistence.GeneratedValue")
    }
}
