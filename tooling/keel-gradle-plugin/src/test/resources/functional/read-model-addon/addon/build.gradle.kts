plugins { kotlin("jvm") }
dependencies {
    compileOnly(files(providers.gradleProperty("generatorApiJar").get()))
}
