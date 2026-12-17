package community.flock.detekt.idioms

import community.flock.detekt.idioms.rules.RedundantFieldUseSiteTarget
import community.flock.detekt.idioms.rules.UseDataObject
import community.flock.detekt.idioms.rules.UseEnumEntries
import community.flock.detekt.idioms.rules.UseMultiDollarInterpolation
import community.flock.detekt.idioms.rules.UseObjectForStaticHolder
import community.flock.detekt.idioms.rules.UsePropertyForGetter
import dev.detekt.api.RuleSet
import dev.detekt.api.RuleSetId
import dev.detekt.api.RuleSetProvider

class KotlinIdiomsRuleSetProvider : RuleSetProvider {
    override val ruleSetId: RuleSetId = RuleSetId("kotlin-idioms")

    override fun instance(): RuleSet = RuleSet(
        ruleSetId,
        listOf(
            ::UseEnumEntries,
            ::UseDataObject,
            ::UseMultiDollarInterpolation,
            ::UseObjectForStaticHolder,
            ::UsePropertyForGetter,
            ::RedundantFieldUseSiteTarget,
        )
    )
}
