rootProject.name = "flock-detekt"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include("hexagonal-detekt-rules")
include("arrow-detekt-rules")
include("wirespec-detekt-rules")
include("kotlin-idiom-detekt-rules")
include("persistence-detekt-rules")
