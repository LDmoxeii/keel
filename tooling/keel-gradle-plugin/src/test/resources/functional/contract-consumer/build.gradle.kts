plugins {
    kotlin("jvm") version "2.2.20"
}

repositories {
    maven { url = uri("../repository") }
    mavenCentral()
}

dependencies {
    implementation("com.acme:contract:1.0")
}

tasks.register("checkConsumption") {
    dependsOn("compileKotlin")
    doLast {
        for (name in listOf("compileClasspath", "runtimeClasspath")) {
            val jars = configurations.getByName(name).files.map { it.name }
            check(jars.any { it == "contract-1.0.jar" }) { "$name: $jars" }
            check(jars.any { it.startsWith("keel-contract-api-") }) { "$name: $jars" }
            check(jars.all {
                it == "contract-1.0.jar" || it.startsWith("keel-contract-api-") ||
                    it.startsWith("kotlin-stdlib-") || it.startsWith("annotations-")
            }) { "$name: $jars" }
        }
    }
}
