package community.flock.detekt.persistence.rules

import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.annotations.KaAnnotation
import org.jetbrains.kotlin.analysis.api.symbols.KaPropertySymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaValueParameterSymbol
import org.jetbrains.kotlin.psi.KtCallableDeclaration
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtProperty

internal val DEFAULT_ID_ANNOTATIONS = listOf(
    "jakarta.persistence.Id",
    "javax.persistence.Id",
    "org.springframework.data.annotation.Id",
)

internal val UUID_TYPES = setOf("java.util.UUID", "kotlin.uuid.Uuid")

/** The property a constructor `val`/`var` or a member property declares, or null. */
internal fun KaSession.propertyOf(declaration: KtCallableDeclaration): KaPropertySymbol? = when (declaration) {
    is KtProperty -> declaration.symbol as? KaPropertySymbol
    is KtParameter -> (declaration.symbol as? KaValueParameterSymbol)?.generatedPrimaryConstructorProperty
    else -> null
}

/**
 * The annotations on a property, wherever the use-site target put them: the property, its backing
 * field, its getter, and for a constructor property also the constructor parameter. Pass
 * `parameter` when the property comes from a compiled class, which has no source to read it from.
 */
internal fun KaSession.annotationsOf(
    property: KaPropertySymbol,
    parameter: KaValueParameterSymbol? = null,
): List<KaAnnotation> =
    property.annotations +
        property.backingFieldSymbol?.annotations.orEmpty() +
        property.getter?.annotations.orEmpty() +
        ((property.psi as? KtParameter)?.symbol as? KaValueParameterSymbol)?.annotations.orEmpty() +
        parameter?.annotations.orEmpty()

internal fun List<KaAnnotation>.hasAny(fqNames: Collection<String>): Boolean =
    any { it.classId?.asFqNameString() in fqNames }
