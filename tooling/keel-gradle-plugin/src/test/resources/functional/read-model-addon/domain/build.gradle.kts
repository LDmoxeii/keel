plugins { kotlin("jvm") }
dependencies {
    implementation("io.github.ldmoxeii:keel-runtime-core:0.6.0-dev")
    compileOnly(files(providers.gradleProperty("repositoryJar").get()))
    compileOnly("org.springframework.boot:spring-boot-starter-data-jpa:3.5.6")
}
