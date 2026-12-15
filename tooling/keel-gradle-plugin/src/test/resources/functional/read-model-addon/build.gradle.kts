plugins {
    kotlin("jvm") version "2.2.20" apply false
    id("io.github.ldmoxeii.keel.pipeline")
}

if (providers.gradleProperty("readModel").isPresent) {
    dependencies { add("keelPipeline", project(":addon")) }
}
