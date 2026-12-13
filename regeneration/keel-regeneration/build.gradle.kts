plugins {
    id("buildsrc.convention.kotlin-jvm")
}

dependencies {
    api(project(":generator:keel-generator-api"))
    api(project(":model:keel-model-loader"))
    implementation(project(":generator:keel-generator-core"))
    implementation(project(":generator:keel-generator-config"))
    implementation(libs.jackson.dataformat.yaml)
    implementation("org.jetbrains.kotlin:kotlin-compiler-embeddable:2.2.20")

    testImplementation(platform(libs.junit.bom))
    testImplementation("org.junit.jupiter:junit-jupiter-api")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
