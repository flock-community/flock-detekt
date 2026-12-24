plugins {
    alias(libs.plugins.kotlin.jvm)
}

publishing {
    publications {
        named<MavenPublication>("maven") {
            artifactId = "persistence-detekt-rules"
            pom {
                name.set("Persistence Detekt Rules")
                description.set("Opinionated detekt rules for persistence code, such as entity ids")
            }
        }
    }
}
