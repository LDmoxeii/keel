// 仅供仓库内部使用：不向 Maven 发布，运行时也不依赖 Gradle。
plugins {
    kotlin("jvm")
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation(project(":generator:keel-generator-agent"))
    implementation(project(":generator:keel-generator-core"))
    testImplementation(platform(libs.junit.bom))
    testImplementation("org.junit.jupiter:junit-jupiter-api")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test { useJUnitPlatform() }

val factsFile = providers.gradleProperty("capabilityContractFactsOutput")
    .map { project.file(it) }
    .orElse(rootProject.layout.buildDirectory.file("keel/capability-contract-facts.json").map { it.asFile })
    .get()

tasks.register<JavaExec>("exportCapabilityContractFacts") {
    group = "verification"
    description = "导出产品能力事实和 Keel 仓库的变更审查策略。"
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("com.only4.keel.development.CapabilityContractFactsExporter")
    outputs.file(factsFile)
    args(factsFile.absolutePath)
}
