plugins { kotlin("jvm") }
dependencies {
    implementation(project(":domain"))
    implementation(project(":application"))
    implementation("io.github.ldmoxeii:keel-runtime-core:0.6.0-dev")
    implementation("org.springframework:spring-context:6.2.11")
    // Standard repository only. No read model technology is required.
    compileOnly(files(providers.gradleProperty("repositoryJar").get()))
    compileOnly("jakarta.persistence:jakarta.persistence-api:3.1.0")
}

tasks.register("inspectConsumer") {
    doLast {
        check(configurations.getByName("implementation").dependencies.none { it.group == "jakarta.persistence" })
        check(layout.buildDirectory.dir("generated/keel/main/kotlin").get().asFile in kotlin.sourceSets["main"].kotlin.srcDirs)
        println("consumer-classpath=" + configurations.getByName("compileClasspath").files.map { it.name }.sorted())
    }
}
