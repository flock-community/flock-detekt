package community.flock.detekt.idioms.rules

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import dev.detekt.api.config
import org.jetbrains.kotlin.config.LanguageFeature
import org.jetbrains.kotlin.descriptors.annotations.AnnotationUseSiteTarget
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtPrimaryConstructor
import org.jetbrains.kotlin.psi.psiUtil.collectDescendantsOfType

/**
 * Rule that reports `@field:` use-site targets on constructor properties for annotations that
 * no longer need them.
 *
 * Before the new defaulting rule for annotation use-site targets, an annotation without a target
 * on a `val`/`var` constructor parameter only applied to the parameter, so Bean Validation
 * constraints had to be written `@field:NotBlank` to take effect. With the new rule, such an
 * annotation applies to the parameter and to the property, or to the backing field when it cannot
 * target a Kotlin property (as with Java annotations like `jakarta.validation.constraints.*`).
 * Kotlin 2.2.0 added the new rule as a preview behind `-Xannotation-default-target=param-property`;
 * Kotlin 2.4.0 made it stable and the default (`-Xannotation-default-target=first-only` restores the
 * old rule). Without the new rule, removing `@field:` puts the annotation on the constructor
 * parameter only, and the constraint silently stops being checked.
 *
 * The rule only reports when the language settings detekt receives enable the new rule. The
 * type-resolving Gradle tasks (`detektMain`, `detektTest`) pass the compile task's
 * `languageVersion` and `freeCompilerArgs`. When a project sets neither, detekt assumes the
 * language version of its own embedded compiler, which is 2.4 or later. For that reason the rule is
 * opt-in: only enable it for code compiled with Kotlin 2.4+ or with the flag.
 *
 * The rule checks annotations whose package starts with one of `annotationPackages` (by default
 * `jakarta.validation` and `javax.validation`, which covers the constraints and `@Valid`).
 * Annotation names are resolved through the file's imports (explicit and star imports) or a fully
 * qualified name; it works on syntax alone.
 *
 * <noncompliant>
 * import jakarta.validation.constraints.NotBlank
 *
 * data class CreateUser(@field:NotBlank val name: String)
 * </noncompliant>
 *
 * <compliant>
 * import jakarta.validation.constraints.NotBlank
 *
 * data class CreateUser(@NotBlank val name: String)
 * </compliant>
 */
class RedundantFieldUseSiteTarget(config: Config) : Rule(
    config,
    "`@field:` is redundant on constructor-property annotations with the new default target rule " +
        "(Kotlin 2.4+, or 2.2+ with -Xannotation-default-target=param-property)."
) {

    private val annotationPackages: List<String> by config(
        listOf("jakarta.validation", "javax.validation")
    )

    override fun visitKtFile(file: KtFile) {
        super.visitKtFile(file)
        if (!languageVersionSettings.supportsFeature(LanguageFeature.PropertyParamAnnotationDefaultTargetMode)) return
        redundantFieldTargets(file).forEach { entry ->
            val name = entry.typeReference?.text
            report(
                Finding(
                    Entity.from(entry),
                    "Write `@$name` instead of `@field:$name`: on a constructor property the annotation " +
                        "already applies to the parameter and the field with the new default target rule."
                )
            )
        }
    }

    private fun redundantFieldTargets(file: KtFile): List<KtAnnotationEntry> =
        file.collectDescendantsOfType<KtPrimaryConstructor>()
            .flatMap { it.valueParameters }
            .filter { it.hasValOrVar() }
            .flatMap { it.annotationEntries }
            .filter { it.useSiteTarget?.getAnnotationUseSiteTarget() == AnnotationUseSiteTarget.FIELD }
            .filter(::isConfiguredAnnotation)

    private fun isConfiguredAnnotation(entry: KtAnnotationEntry): Boolean {
        val writtenName = entry.typeReference?.text ?: return false
        val fqName = if ('.' in writtenName) {
            writtenName
        } else {
            val imports = entry.containingKtFile.importDirectives
            val explicit = imports.firstOrNull { !it.isAllUnder && it.importedName?.asString() == writtenName }
            if (explicit != null) {
                explicit.importedFqName?.asString()
            } else {
                imports.filter { it.isAllUnder }
                    .map { "${it.importedFqName?.asString()}.$writtenName" }
                    .firstOrNull { candidate -> annotationPackages.any { candidate.startsWith("$it.") } }
            }
        } ?: return false
        return annotationPackages.any { fqName.startsWith("$it.") }
    }
}
