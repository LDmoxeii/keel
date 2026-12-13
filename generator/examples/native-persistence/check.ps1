$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
$repo = (Resolve-Path "$PSScriptRoot/../../..").Path
$flags = '--offline','--max-workers=2','--no-configuration-cache'
$wrapper = if ($IsWindows) { 'gradlew.bat' } else { 'gradlew' }
$launcher = if ($IsWindows) { 'keel.bat' } else { 'keel' }
$cli = "$repo/generator/keel-generator-cli/build/install/keel/bin/$launcher"
$root = "$repo/build/native-$([guid]::NewGuid().ToString('N').Substring(0,8))"
Push-Location $repo
try {
    & "./$wrapper" @flags publishMavenPublicationToFunctionalRepoRepository :generator:keel-generator-gradle-plugin:publishPluginMavenPublicationToFunctionalRepoRepository :generator:keel-generator-gradle-plugin:publishKeelPipelinePluginMarkerMavenPublicationToFunctionalRepoRepository :generator:keel-generator-cli:installDist
    & $cli new --project $root --group example.nativeproof
    Set-Location $root
    Copy-Item "$PSScriptRoot/catalog.model.yaml" model/_shared.model.yaml
    Add-Content keel.yaml '  overrideDirs: ["codegen/templates"]'
    New-Item -ItemType Directory codegen/templates/aggregate | Out-Null
    # Keep constructor, ID and setter generation in sync with the candidate preset.
    $preset = "$repo/generator/keel-generator-renderer-pebble/src/main/resources/presets/ddd-default/aggregate/entity.kt.peb"
    $template = [IO.File]::ReadAllText($preset)
    $company = [IO.File]::ReadAllText("$PSScriptRoot/company.peb").Trim()
    $override = $template -replace '(?m)^\) \{\r?$', $company
    if ($override -eq $template) { throw 'Entity constructor not found' }
    Set-Content codegen/templates/aggregate/entity.kt.peb $override -NoNewline
    & git init -q -b feature/native-proof
    & git add .
    & git -c user.name=Fixture -c user.email=fixture@example.invalid commit -qm 'Company inputs'
    & $cli update --project $root
    # Individual business behavior belongs in the shared source, not the company template.
    $ticket = 'domain/src/main/kotlin/example/nativeproof/domain/aggregates/ticket/Ticket.kt'
    $source = [IO.File]::ReadAllText((Resolve-Path $ticket).Path)
    $member = $source -replace 'SharedRow\(\) \{', "SharedRow() {`n    fun rename(value: String) { title = value }"
    if ($member -eq $source) { throw 'Missing shared ticket mapping' }
    Set-Content $ticket $member -NoNewline
    Add-Content domain/build.gradle.kts @"
dependencies {
    implementation("org.hibernate.orm:hibernate-core")
    testImplementation(libs.spring.boot.starter.test)
    testRuntimeOnly(libs.h2)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
tasks.test { useJUnitPlatform() }
"@
    Copy-Item "$PSScriptRoot/Company.kt" domain/src/main/kotlin/
    New-Item -ItemType Directory -Force domain/src/test/kotlin | Out-Null
    Copy-Item "$PSScriptRoot/NativeTest.kt" domain/src/test/kotlin/
    & "./$wrapper" @flags -I "$PSScriptRoot/../first-web-jpa/candidate.gradle" "-Dcandidate.repo=$repo/build/functional-repo" :domain:test --tests '*NativeTest'
} finally {
    Pop-Location
}
