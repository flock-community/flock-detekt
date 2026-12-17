plugins {
    alias(libs.plugins.kotlin.jvm)
}

publishing {
    publications {
        named<MavenPublication>("maven") {
            artifactId = "kotlin-idiom-detekt-rules"
            pom {
                name.set("Kotlin Idiom Detekt Rules")
                description.set("Detekt rules that push Kotlin code toward modern language idioms")
            }
        }
    }
}
