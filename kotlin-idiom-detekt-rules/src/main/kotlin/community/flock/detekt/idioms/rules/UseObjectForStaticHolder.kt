package community.flock.detekt.idioms.rules

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtObjectDeclaration
import org.jetbrains.kotlin.psi.psiUtil.collectDescendantsOfType

/**
 * Rule that reports classes that only hold a companion object.
 *
 * A class whose only member is a companion object is the Java "static utility class" pattern:
 * nobody needs an instance, and the class exists only as a namespace. In Kotlin, an `object`
 * expresses that directly; callers keep writing `Holder.member`.
 *
 * Reported classes have a body with a single companion object, at most an empty
 * `private constructor()`, no supertypes, no annotations, no type parameters and no modifiers
 * such as `open`, `abstract`, `sealed` or `data`. The rule works on syntax alone: it skips a
 * class that is instantiated in the same file, but cannot see instances created in other files
 * (a `private constructor()` rules those out).
 *
 * Callers that name the companion explicitly, such as `import Holder.Companion.member` or
 * `mockkObject(Holder.Companion)`, must drop `.Companion` after the change.
 *
 * <noncompliant>
 * class Headers private constructor() {
 *     companion object {
 *         const val CORRELATION_ID = "X-Correlation-Id"
 *     }
 * }
 * </noncompliant>
 *
 * <compliant>
 * object Headers {
 *     const val CORRELATION_ID = "X-Correlation-Id"
 * }
 * </compliant>
 */
class UseObjectForStaticHolder(config: Config) : Rule(
    config,
    "A class whose only member is a companion object should be an `object`."
) {

    override fun visitClass(klass: KtClass) {
        super.visitClass(klass)
        if (!isStaticHolder(klass) || isInstantiatedInFile(klass)) return

        report(
            Finding(
                Entity.atName(klass),
                "Class '${klass.name}' only holds a companion object. Replace it with " +
                    "`object ${klass.name} { ... }` and move the companion's members into it. " +
                    "Callers that write `${klass.name}.Companion` must drop `.Companion`."
            )
        )
    }

    private fun isStaticHolder(klass: KtClass): Boolean {
        if (klass.isInterface() || klass.isEnum() || klass.isAnnotation()) return false
        if (klass.modifierList?.node?.getChildren(null)?.any { it.elementType in DISQUALIFYING_MODIFIERS } == true) {
            return false
        }
        if (klass.annotationEntries.isNotEmpty() || klass.typeParameters.isNotEmpty()) return false
        if (klass.superTypeListEntries.isNotEmpty() || klass.secondaryConstructors.isNotEmpty()) return false

        val primaryConstructor = klass.primaryConstructor
        if (primaryConstructor != null) {
            val isEmptyPrivate = primaryConstructor.valueParameters.isEmpty() &&
                primaryConstructor.annotationEntries.isEmpty() &&
                primaryConstructor.hasModifier(KtTokens.PRIVATE_KEYWORD)
            if (!isEmptyPrivate) return false
        }

        val declarations = klass.declarations
        return declarations.size == 1 && (declarations.single() as? KtObjectDeclaration)?.isCompanion() == true
    }

    private fun isInstantiatedInFile(klass: KtClass): Boolean =
        klass.containingKtFile.collectDescendantsOfType<KtCallExpression>()
            .any { it.calleeExpression?.text == klass.name }

    private companion object {
        val DISQUALIFYING_MODIFIERS = setOf(
            KtTokens.OPEN_KEYWORD,
            KtTokens.ABSTRACT_KEYWORD,
            KtTokens.SEALED_KEYWORD,
            KtTokens.DATA_KEYWORD,
            KtTokens.INNER_KEYWORD,
            KtTokens.VALUE_KEYWORD,
            KtTokens.EXPECT_KEYWORD,
            KtTokens.ACTUAL_KEYWORD,
            KtTokens.EXTERNAL_KEYWORD,
        )
    }
}
