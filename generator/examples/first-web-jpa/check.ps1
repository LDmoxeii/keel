# Exercise the bundled CLI and published candidate artifacts, without a sibling checkout.
# Run from any directory with pwsh -File generator/examples/first-web-jpa/check.ps1.
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
$repo = (Resolve-Path (Join-Path $PSScriptRoot '../../..')).Path
$wrapper = if ($IsWindows) { 'gradlew.bat' } else { 'gradlew' }
$launcher = if ($IsWindows) { 'keel.bat' } else { 'keel' }
$cli = Join-Path $repo "generator/keel-generator-cli/build/install/keel/bin/$launcher"
$testRoot = Join-Path $repo "build/first-web-jpa/$([Guid]::NewGuid())/first-slice"

Push-Location -LiteralPath $repo
try {
    $tasks = @(
        'publishMavenPublicationToFunctionalRepoRepository'
        ':generator:keel-generator-gradle-plugin:publishPluginMavenPublicationToFunctionalRepoRepository'
        ':generator:keel-generator-gradle-plugin:publishKeelPipelinePluginMarkerMavenPublicationToFunctionalRepoRepository'
        ':generator:keel-generator-cli:installDist'
        '--max-workers=2'
    )
    if ($IsWindows) { & .\gradlew.bat @tasks } else { & sh ./gradlew @tasks }

    & $cli --version
    & $cli new --project $testRoot --group example.slice
    Set-Location -LiteralPath $testRoot
    Copy-Item -LiteralPath "$PSScriptRoot/catalog.model.yaml" -Destination 'model/_shared.model.yaml'
    # The verifier also launches the project wrapper, so both builds need the candidate.
    $candidate = ([uri](Join-Path $repo 'build/functional-repo')).AbsoluteUri
    $settings = Get-Content -Raw settings.gradle.kts
    $local = 'maven("' + $candidate + '") { content { includeGroup("io.github.ldmoxeii"); includeGroup("io.github.ldmoxeii.keel.pipeline") } }'
    Set-Content settings.gradle.kts ($settings.Replace('repositories {', "repositories {`n        $local"))
    & git init -q -b feature/slice-fixture
    & git add -- .
    & git -c user.name=Fixture -c user.email=fixture@example.invalid commit -qm 'Record model inputs'
    & $cli update --project $testRoot

    $aggregate = 'domain/src/main/kotlin/example/slice/domain/aggregates/catalog_item'
    $item = "$aggregate/CatalogItem.kt"
    $extensions = "$aggregate/CatalogItemBehavior.kt"
    if (Test-Path -LiteralPath $extensions) { throw 'Unexpected behavior scaffold' }
    $source = Get-Content -Raw -LiteralPath $item
    if ($source -notmatch 'var code: String = code\s+private set') { throw 'Expected private business state' }
    # Keep the extension file and its unrelated functions. Migrate the known callback
    # once: move its body into the class, drop its receiver and delete the old definition.
    $extension = 'package example.slice.domain.aggregates.catalog_item' + "`nfun CatalogItem.label() = code"
    $callback = 'fun CatalogItem.onCreate() { code = "created:$code" }'
    Set-Content $extensions ($extension + "`n" + $callback) -NoNewline
    Set-Content $item ($source.Replace('private set', 'internal set')) -NoNewline
    & $cli update --project $testRoot
    if ((Get-Content -Raw $extensions) -cne ($extension + "`n" + $callback)) { throw 'Lost callback' }
    & $cli verify --project $testRoot
    $member = @'
    fun onCreate() {
        code = "created:$code"
    }
}
'@
    Set-Content -LiteralPath $item -Value ($source -replace '}\s*$', $member)
    Set-Content -LiteralPath $extensions -Value $extension -NoNewline
    $model = 'model/_shared.model.yaml'
    Set-Content -LiteralPath $model -Value ((Get-Content -Raw $model).Replace('max: 64', 'max: 65'))
    & $cli update --project $testRoot
    if ((Get-Content -Raw $extensions) -cne $extension) { throw 'Lost project extension' }
    & $cli verify --project $testRoot

    # Supply only business implementations and the real HTTP test, never Gradle dependencies.
    $command = 'application/src/main/kotlin/example/slice/application/commands/catalog/AddItemCmd.kt'
    $source = [IO.File]::ReadAllText((Resolve-Path $command).Path)
    $body = $source.Replace('TODO("set code")', 'example.slice.application.addItem(command.code)')
    if ($body -eq $source) { throw "Missing command assignment in $command" }
    Set-Content -LiteralPath $command -Value $body -Encoding utf8NoBOM -NoNewline
    $link = $command.Replace('AddItemCmd.kt', 'LinkItemCmd.kt')
    $source = [IO.File]::ReadAllText((Resolve-Path $link).Path)
    $body = $source -replace 'return Response\(\s*receiptId = TODO\("set receiptId"\),\s*voucherId = TODO\("set voucherId"\)\s*\)', 'return example.slice.application.linkItem(command)'
    if ($body -eq $source) { throw "Missing link assignment in $link" }
    Set-Content -LiteralPath $link -Value $body -Encoding utf8NoBOM -NoNewline
    Copy-Item "$PSScriptRoot/IdentityCommands.kt" 'application/src/main/kotlin/example/slice/'
    Copy-Item "$PSScriptRoot/ItemPredicate.kt" 'application/src/main/kotlin/example/slice/application/'
    Copy-Item "$PSScriptRoot/AddItemEndpointHandler.kt" 'adapter/src/main/kotlin/example/slice/adapter/endpoints/catalog/'
    Copy-Item "$PSScriptRoot/FirstSliceTest.kt" 'start/src/test/kotlin/example/slice/'

    & (Join-Path $testRoot $wrapper) clean :start:test --tests '*FirstSliceTest' --max-workers=2
}
finally {
    Pop-Location
}
