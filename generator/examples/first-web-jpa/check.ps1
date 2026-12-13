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
    & git init -q -b feature/slice-fixture
    & git add -- .
    & git -c user.name=Fixture -c user.email=fixture@example.invalid commit -qm 'Record model inputs'
    & $cli update --project $testRoot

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

    & (Join-Path $testRoot $wrapper) -I "$PSScriptRoot/candidate.gradle" "-Dcandidate.repo=$repo/build/functional-repo" clean :start:test --tests '*FirstSliceTest' --max-workers=2
}
finally {
    Pop-Location
}
