import org.gradle.api.tasks.testing.Test
import org.gradle.jvm.tasks.Jar
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.time.Duration

plugins {
    id("buildsrc.convention.kotlin-jvm")
    `java-gradle-plugin`
}

// 再生成引擎及其私有依赖仅供隔离 Worker 使用，不发布到插件运行类路径。
val regenerationWorker by configurations.creating {
    isCanBeConsumed = false
    attributes.attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
}

dependencies {
    implementation(gradleApi())
    implementation(gradleKotlinDsl())
    implementation(project(":generator:keel-generator-api"))
    implementation(project(":generator:keel-generator-agent"))
    implementation(project(":generator:keel-generator-config"))
    implementation(project(":generator:keel-generator-core"))
    compileOnly(project(":regeneration:keel-regeneration"))
    testImplementation(project(":regeneration:keel-regeneration"))
    regenerationWorker(project(":regeneration:keel-regeneration"))
    testImplementation(project(":generator:plan:keel-generator-plan-aggregate"))
    testImplementation(project(":generator:diagram:keel-generator-diagram"))
    testImplementation(project(":generator:keel-generator-renderer-api"))
    testImplementation(project(":generator:keel-generator-renderer-pebble"))
    testImplementation(project(":generator:source:keel-generator-source-model"))
    testImplementation(project(":generator:source:keel-generator-source-ir-analysis"))
    implementation(project(":model:keel-model-loader"))
    testImplementation(project(":generator:plan:keel-generator-plan-design"))
    testImplementation(project(":generator:plan:keel-generator-plan-types"))
    implementation(project(":generator:keel-generator-json"))
    implementation(libs.h2)

    testImplementation(gradleTestKit())
    testImplementation(platform(libs.junit.bom))
    testImplementation(testFixtures(project(":generator:keel-generator-core")))
    testImplementation(project(":tooling:keel-cli"))
    testImplementation(project(":model:keel-model-view"))
    testImplementation(project(":analyzer:keel-analyzer-compiler"))
    testImplementation(project(":analyzer:keel-analyzer-core"))
    testImplementation(project(":runtime:keel-runtime-core"))
    testImplementation(project(":runtime:keel-runtime-domain-repo-jpa"))
    testImplementation("org.junit.jupiter:junit-jupiter-api")
    testImplementation(libs.kotlin.compile.testing)
    testImplementation("org.jetbrains.kotlin:kotlin-compiler-embeddable:2.2.20")
    testImplementation("org.jetbrains.kotlin:kotlin-annotation-processing-embeddable:2.2.20")
    testImplementation(libs.spring.context)
    testImplementation(libs.jpa)
    testImplementation(libs.jackson.module.kotlin)
    testImplementation(libs.postgresql)
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

gradlePlugin {
    plugins {
        create("keelPipeline") {
            id = "io.github.ldmoxeii.keel.pipeline"
            implementationClass = "com.only4.keel.plugin.pipeline.gradle.PipelinePlugin"
            displayName = "Keel Pipeline Plugin"
            description = "Runs the Keel generator pipeline from keel.yaml."
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

tasks.withType<Test>().configureEach {
    timeout.set(Duration.ofMinutes(60))
}

tasks.processResources {
    from(regenerationWorker - configurations.runtimeClasspath.get()) {
        into("META-INF/keel-worker")
    }
}

val functionalRepoDir = rootProject.layout.buildDirectory.dir("functional-repo")

tasks.named<Test>("test") {
    // Functional fixtures resolve keel runtime modules from build/functional-repo,
    // so the published repository is a real input of the test task.
    dependsOn(rootProject.tasks.named("prepareFunctionalRepo"))
    // Most fixtures run nested Gradle builds; a few forks use the machine without
    // starving the nested daemons on smaller hosts.
    maxParallelForks = (Runtime.getRuntime().availableProcessors() / 3).coerceIn(2, 4)
    // maven-metadata.xml carries publish timestamps; it is not part of what tests read.
    inputs.files(
        fileTree(functionalRepoDir.get().asFile) {
            exclude("**/maven-metadata.xml", "**/maven-metadata.xml.*")
        },
    )
    inputs.property("testPostgresUrl", providers.environmentVariable("KEEL_TEST_POSTGRES_URL").orElse(""))
    inputs.property("testPostgresUser", providers.environmentVariable("KEEL_TEST_POSTGRES_USER").orElse(""))
    inputs.property("testPostgresPassword", providers.environmentVariable("KEEL_TEST_POSTGRES_PASSWORD").orElse(""))
    systemProperty("keel.parity.fixture", rootProject.file("generator/examples/parity").absolutePath)
    val pluginJar = tasks.named<Jar>("jar").flatMap { it.archiveFile }
    inputs.file(pluginJar)
    systemProperty("keel.plugin.jar", pluginJar.get().asFile.absolutePath)
}

tasks.named<Jar>("jar") {
    manifest.attributes["Implementation-Version"] = project.version.toString()
}
