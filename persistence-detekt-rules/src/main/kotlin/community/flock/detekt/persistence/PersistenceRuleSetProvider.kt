package community.flock.detekt.persistence

import community.flock.detekt.persistence.rules.IdMustBeUuid
import community.flock.detekt.persistence.rules.IdMustNotBeRandomUuid
import dev.detekt.api.RuleSet
import dev.detekt.api.RuleSetId
import dev.detekt.api.RuleSetProvider

class PersistenceRuleSetProvider : RuleSetProvider {
    override val ruleSetId: RuleSetId = RuleSetId("persistence")

    override fun instance(): RuleSet = RuleSet(ruleSetId, listOf(::IdMustBeUuid, ::IdMustNotBeRandomUuid))
}
