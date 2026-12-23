package community.flock.detekt.hexagonal

import dev.detekt.api.RuleSetProvider
import java.util.ServiceLoader
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DefaultConfigTest {

    // detekt reads a rule jar's defaults only from config/config.yml (detekt-core DefaultConfigProvider).
    @Test
    fun `config yml activates every rule set and lists every rule`() {
        val config = assertNotNull(javaClass.classLoader.getResource("config/config.yml"), "config/config.yml is missing")
        val lines = config.readText().lines()
        val providers = ServiceLoader.load(RuleSetProvider::class.java).toList()
        assertTrue(providers.isNotEmpty(), "no RuleSetProvider registered")

        providers.map { it.instance() }.forEach { ruleSet ->
            val section = lines
                .dropWhile { it != "${ruleSet.id.value}:" }
                .drop(1)
                .takeWhile { it.isBlank() || it.startsWith(" ") }
            assertTrue("  active: true" in section, "rule set ${ruleSet.id.value} is missing or not active")
            ruleSet.rules.keys.forEach { rule ->
                assertTrue("  ${rule.value}:" in section, "rule ${rule.value} has no entry under ${ruleSet.id.value}")
            }
        }
    }
}
