# Exercise the bundled CLI and published candidate artifacts, without a sibling checkout.
# Run from any directory with pwsh -File generator/examples/first-web-jpa/check.ps1.
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
$repo = (Resolve-Path (Join-Path $PSScriptRoot '../../..')).Path
$wrapper = if ($IsWindows) { 'gradlew.bat' } else { 'gradlew' }
$launcher = if ($IsWindows) { 'keel.bat' } else { 'keel' }
$cli = Join-Path $repo "tooling/keel-cli/build/install/keel/bin/$launcher"
$testRoot = Join-Path $repo "build/first-web-jpa/$([Guid]::NewGuid())/first-slice"

Push-Location -LiteralPath $repo
try {
    $tasks = @(
        'publishMavenPublicationToFunctionalRepoRepository'
        ':tooling:keel-gradle-plugin:publishPluginMavenPublicationToFunctionalRepoRepository'
        ':tooling:keel-gradle-plugin:publishKeelPipelinePluginMarkerMavenPublicationToFunctionalRepoRepository'
        ':tooling:keel-cli:installDist'
        '--max-workers=2'
    )
    if ($IsWindows) { & .\gradlew.bat @tasks } else { & sh ./gradlew @tasks }

    & $cli --version
    & $cli new --project $testRoot --group example.slice
    Set-Location -LiteralPath $testRoot
    Copy-Item -LiteralPath "$PSScriptRoot/catalog.model.yaml" -Destination 'model/_shared.model.yaml'
    # CLI verification runs its own wrapper without -I. Isolate its composite from the scaffold.
    function Test-SliceIr([string]$stage) {
        # Keep the relocated checkout below Windows wrapper path limits.
        $copy = Join-Path $repo "build/ir-$stage-$([Guid]::NewGuid().ToString('N').Substring(0,8))"
        Copy-Item -LiteralPath $testRoot -Destination $copy -Recurse -Force
        $settings = Join-Path $copy 'settings.gradle.kts'
        $include = 'includeBuild("' + $repo.Replace('\', '/') + '")'
        Set-Content $settings ((Get-Content -Raw $settings).Replace('pluginManagement {', "pluginManagement {`n    $include"))
        Add-Content $settings $include
        & $cli verify --project $copy
    }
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
    Test-SliceIr 'extension'
    $member = @'
    fun onCreate() {
        code = "created:$code"
    }
}
'@
    Set-Content -LiteralPath $item -Value ($source -replace '}\s*$', $member)
    Set-Content -LiteralPath $extensions -Value $extension -NoNewline
    # 对照实体、工厂和手写扩展，验证证据只列出这个聚合真正受管的文件。
    function Read-ItemEvidence {
        $evidence = & $cli evidence --project $testRoot --layer l2 --element aggregates.Item --stdout | ConvertFrom-Json
        $expected = @($item, "$aggregate/factory/CatalogItemFactory.kt")
        if (Compare-Object $expected $evidence.generatedPaths -CaseSensitive) {
            throw "Unexpected Item evidence paths: $($evidence.generatedPaths)"
        }
        return $evidence
    }
    $before = Read-ItemEvidence
    $model = 'model/_shared.model.yaml'
    Set-Content -LiteralPath $model -Value ((Get-Content -Raw $model).Replace('max: 64', 'max: 65'))
    $pending = Read-ItemEvidence
    if ($pending.verification -ne 'model-drift' -or $pending.modelDigest -eq $before.modelDigest -or
        $pending.lockedModelDigest -ne $before.modelDigest -or $pending.generationFingerprint -ne $before.generationFingerprint) {
        throw 'Expected new model and original locked baseline before update'
    }
    & $cli update --project $testRoot
    $updated = Read-ItemEvidence
    if ($updated.verification -ne 'lock-backed' -or $updated.modelDigest -ne $pending.modelDigest -or
        $updated.lockedModelDigest -ne $updated.modelDigest -or $updated.generationFingerprint -eq $before.generationFingerprint) {
        throw 'Expected the updated model and lock to agree'
    }
    if ((Get-Content -Raw $extensions) -cne $extension) { throw 'Lost project extension' }
    Test-SliceIr 'member'

    # Supply only business implementations and the real HTTP test, never Gradle dependencies.
    $command = 'application/src/main/kotlin/example/slice/application/commands/catalog/AddItemCmd.kt'
    $source = [IO.File]::ReadAllText((Resolve-Path $command).Path)
    # 请求和结果有同名字段。确认说明分别投影到对应声明，而非只在文件中出现。
    $descriptions = @{ Request = '调用方提供的条目编码'; Response = '已保存的条目编码' }
    foreach ($type in $descriptions.Keys) {
        $field = "class $type\s*\(\s*/\*\*\s*\*?\s*$($descriptions[$type])\s*\*/\s*val code:\s*String\b"
        if ($source -cnotmatch $field) { throw "Missing $type.code KDoc in $command" }
    }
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
