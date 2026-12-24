package community.flock.detekt.persistence.rules

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.RequiresAnalysisApi
import dev.detekt.api.Rule
import dev.detekt.api.config
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.psi.KtCallableDeclaration
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtProperty

/**
 * Rule that reports a database id whose type is not a UUID.
 *
 * A property is an id when it has one of the `idAnnotations`, resolved by fully qualified name
 * (by default `jakarta.persistence.Id`, `javax.persistence.Id` and
 * `org.springframework.data.annotation.Id`). Every use-site form counts: `@Id`, `@field:Id`,
 * `@get:Id`, on constructor properties and on body properties. The id must be `java.util.UUID` or
 * `kotlin.uuid.Uuid`, nullable or not.
 *
 * External keys used as ids, such as a message id or a serial number typed `String`, are reported
 * too. Suppress the ones that exist on purpose.
 *
 * This rule needs type resolution, so it only runs in the type-resolving tasks (e.g. `detektMain`,
 * `detektTest`).
 *
 * <noncompliant>
 * @Entity
 * class ChargerEntity(@Id val serialNumber: String)
 * </noncompliant>
 *
 * <compliant>
 * @Entity
 * class ChargerEntity(@Id val id: UUID, val serialNumber: String)
 * </compliant>
 */
class IdMustBeUuid(config: Config) :
    Rule(config, "A database id must be a `java.util.UUID` or `kotlin.uuid.Uuid`."),
    RequiresAnalysisApi {

    private val idAnnotations: List<String> by config(DEFAULT_ID_ANNOTATIONS)

    override fun visitProperty(property: KtProperty) {
        super.visitProperty(property)
        check(property)
    }

    override fun visitParameter(parameter: KtParameter) {
        super.visitParameter(parameter)
        if (parameter.hasValOrVar()) check(parameter)
    }

    private fun check(declaration: KtCallableDeclaration) {
        if (declaration.annotationEntries.isEmpty()) return
        val isNotUuid = analyze(declaration) {
            val property = propertyOf(declaration) ?: return@analyze false
            annotationsOf(property).hasAny(idAnnotations) &&
                (property.returnType as? KaClassType)?.classId?.asFqNameString() !in UUID_TYPES
        }
        if (!isNotUuid) return
        val typeName = declaration.typeReference?.text ?: "non-UUID type"
        report(
            Finding(
                Entity.from(declaration),
                "Id `${declaration.name}` is a `$typeName`; a database id must be a `UUID` or `Uuid`."
            )
        )
    }
}
