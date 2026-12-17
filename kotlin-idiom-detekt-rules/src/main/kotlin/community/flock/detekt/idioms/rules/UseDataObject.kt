package community.flock.detekt.idioms.rules

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtObjectDeclaration
import org.jetbrains.kotlin.psi.psiUtil.collectDescendantsOfType

/**
 * Rule that requires objects in a sealed hierarchy to be `data object`s.
 *
 * A plain `object` prints as `Loading@1b6d3586` from `toString()`. A `data object` (Kotlin 1.9+)
 * prints its name (`Loading`), like the `data class` siblings in the same sealed hierarchy, and
 * gets a matching `equals`/`hashCode`.
 *
 * The rule works on syntax alone: it only sees sealed classes and interfaces declared in the same
 * file as the object. Objects that implement a sealed type from another file are not reported.
 * Companion objects, object expressions and objects that declare their own `toString()` are
 * skipped.
 *
 * <noncompliant>
 * sealed interface LoadState {
 *     object Loading : LoadState
 *     data class Loaded(val items: List<Item>) : LoadState
 * }
 * </noncompliant>
 *
 * <compliant>
 * sealed interface LoadState {
 *     data object Loading : LoadState
 *     data class Loaded(val items: List<Item>) : LoadState
 * }
 * </compliant>
 */
class UseDataObject(config: Config) : Rule(
    config,
    "Objects that are subtypes of a sealed class or interface should be `data object`s, " +
        "so `toString()` prints their name."
) {

    override fun visitKtFile(file: KtFile) {
        super.visitKtFile(file)
        plainSealedObjects(file).forEach { (declaration, sealedParent) ->
            report(
                Finding(
                    Entity.atName(declaration),
                    "Object '${declaration.name}' implements sealed type '$sealedParent'. Make it a " +
                        "`data object ${declaration.name}` so `toString()` prints its name."
                )
            )
        }
    }

    /** Pairs each plain object that implements a sealed type declared in [file] with that type's name. */
    private fun plainSealedObjects(file: KtFile): List<Pair<KtObjectDeclaration, String>> {
        val sealedTypeNames = file.collectDescendantsOfType<KtClass> { it.hasModifier(KtTokens.SEALED_KEYWORD) }
            .mapNotNull { it.name }
            .toSet()
        return file.collectDescendantsOfType<KtObjectDeclaration> {
            !it.isCompanion() && !it.isObjectLiteral() && !it.hasModifier(KtTokens.DATA_KEYWORD) && !declaresToString(it)
        }.mapNotNull { declaration ->
            declaration.superTypeListEntries
                .mapNotNull { it.typeReference?.text?.substringBefore('<')?.substringAfterLast('.')?.trim() }
                .firstOrNull { it in sealedTypeNames }
                ?.let { declaration to it }
        }
    }

    private fun declaresToString(declaration: KtObjectDeclaration): Boolean =
        declaration.declarations.any { it is KtNamedFunction && it.name == "toString" && it.valueParameters.isEmpty() }
}
