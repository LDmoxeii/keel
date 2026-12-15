# pwsh -File generator/examples/value-binding/check.ps1
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
$repo = (Resolve-Path "$PSScriptRoot/../../..").Path
$flags = '--offline','--max-workers=2','--no-configuration-cache'
$wrapper = if ($IsWindows) { 'gradlew.bat' } else { 'gradlew' }
$launcher = if ($IsWindows) { 'keel.bat' } else { 'keel' }
$cli = "$repo/tooling/keel-cli/build/install/keel/bin/$launcher"
$fixture = "build/billing-$([guid]::NewGuid().ToString('N').Substring(0,8))"
$root = "$repo/$fixture"

function Read-BillingPlan([string]$destination) {
    $lines = & $cli render --project $root --out $destination --verbose
    $paths = @($lines | Where-Object { $_.StartsWith('plan ') } | ForEach-Object { $_.Substring(5) })
    $files = @(Get-ChildItem -LiteralPath $destination -Recurse -File | ForEach-Object {
        [IO.Path]::GetRelativePath($destination, $_.FullName).Replace('\','/')
    })
    if (Compare-Object ($paths + 'build/keel/views/schema.sql') $files -CaseSensitive) {
        throw 'Rendered files do not match the CLI plan'
    }
    foreach ($path in $files | Sort-Object) { "$path $((Get-FileHash -LiteralPath "$destination/$path").Hash)" }
}

Push-Location $repo
try {
    & "./$wrapper" @flags publishMavenPublicationToFunctionalRepoRepository :tooling:keel-gradle-plugin:publishPluginMavenPublicationToFunctionalRepoRepository :tooling:keel-gradle-plugin:publishKeelPipelinePluginMarkerMavenPublicationToFunctionalRepoRepository :tooling:keel-cli:installDist
    & $cli new --project $root --group example.billing
    Set-Location $root
    # The CLI's isolated verification invokes the consumer wrapper without an init script.
    $settings = "$root/settings.gradle.kts"
    $repository = 'maven { url = uri("' + $repo.Replace('\','/') + '/build/functional-repo") }'
    Set-Content $settings ((Get-Content -Raw $settings).Replace('repositories {', "repositories {`n        $repository"))
    $model = "$root/model/_shared.model.yaml"
    $storage = "$root/model/storage.model.yaml"
    Copy-Item "$PSScriptRoot/billing.model.yaml" $model
    try {
        $PSNativeCommandUseErrorActionPreference = $false
        $missing = (& $cli render --project $root --out "$root/build/missing" 2>&1) -join "`n"
        if ($LASTEXITCODE -ne 2 -or $missing -notmatch 'aggregates\.Bill\.fields\.total\.type.*persistence\.Bill::Money') {
            throw "Missing or incorrect persistence diagnostic: $missing"
        }
    } finally {
        $PSNativeCommandUseErrorActionPreference = $true
    }
    Copy-Item "$PSScriptRoot/storage.model.yaml" $storage
    $src = "$root/domain/src/main/kotlin"
    $test = "$root/domain/src/test"
    New-Item -ItemType Directory -Force $src,"$test/kotlin","$test/resources" | Out-Null
    Copy-Item "$PSScriptRoot/Discount.kt" $src
    Copy-Item "$PSScriptRoot/BillingTest.kt" "$test/kotlin"
    Add-Content "$root/domain/build.gradle.kts" @'
dependencies {
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin")
    testImplementation("org.hibernate.orm:hibernate-core")
    testImplementation(libs.spring.boot.starter.test)
    testRuntimeOnly(libs.h2)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
tasks.test { useJUnitPlatform() }
'@
    & git init -q
    & git add .
    & git -c user.name=Fixture -c user.email=fixture@example.invalid commit -qm 'Existing billing code and model'
    $first = Read-BillingPlan "$root/build/first"
    if ($first -match 'Discount\.kt|Instant\.kt|QuoteJsonAttributeConverter\.kt') {
        throw 'Took ownership of a native type or inferred persistence for Quote'
    }
    Copy-Item "$PSScriptRoot/storage.model.yaml" $model
    Copy-Item "$PSScriptRoot/billing.model.yaml" $storage
    $second = Read-BillingPlan "$root/build/second"
    if (Compare-Object $first $second -CaseSensitive) { throw 'Slice order changed outputs' }
    Copy-Item "$PSScriptRoot/billing.model.yaml" $model
    Copy-Item "$PSScriptRoot/storage.model.yaml" $storage

    & $cli update --project $root
    $money = "$src/example/billing/domain/aggregates/bill/Money.kt"
    $member = ' { fun label() = "$currency $amount" }'
    Set-Content $money ((Get-Content -Raw $money).TrimEnd() + $member)
    # Evolve the generated value while keeping its handwritten member.
    $updated = (Get-Content -Raw $model).Replace('currency: { type: string, required: true }',
        "memo: { type: string }`n      currency: { type: string, required: true }")
    Set-Content $model $updated
    & $cli update --project $root
    $merged = (Get-FileHash $money).Hash
    & $cli update --project $root
    if ((Get-FileHash $money).Hash -ne $merged) { throw 'Repeated update changed Money' }
    if ((Get-Content -Raw $money) -notmatch 'val memo: String\?' -or
        (Get-FileHash "$src/Discount.kt").Hash -ne (Get-FileHash "$PSScriptRoot/Discount.kt").Hash) {
        throw 'Lost model edit or changed native source'
    }
    $final = Read-BillingPlan "$root/build/final"
    Copy-Item "$root/build/final/build/keel/views/schema.sql" "$test/resources/"
    & "./$wrapper" @flags keelPlan :domain:test --tests '*BillingTest'
    $plan = (Get-Content -Raw "$root/build/keel/plan.json" | ConvertFrom-Json).items
    $values = @($plan | Where-Object generatorId -eq 'types-value-object')
    if ($values.Count -ne 7) { throw 'Expected four value classes and three converters' }
    foreach ($item in $values) {
        $path = $item.outputPath
        if (-not (Test-Path "$root/$path") -or -not ($final -like "$path *")) { throw "Missing output $path" }
        if ($item.outputKind -eq 'CHECKED_IN_SOURCE') {
            $id = $item.origin.id
            $proof = & $cli evidence --project $root --layer l2 --element $id --stdout | ConvertFrom-Json
            if ($proof.verification -ne 'lock-backed' -or $proof.generatedPaths.Count -ne 1 -or
                $proof.generatedPaths[0] -cne $path) { throw "Wrong evidence for $id" }
            if ($id -eq 'types.Bill::Quote' -and
                (Compare-Object @('types.Bill::Money','example.billing.Discount','java.time.Instant') $proof.references -CaseSensitive)) {
                throw 'Wrong Quote references'
            }
        }
    }
    foreach ($owner in 'Bill','Refund') {
        $proof = & $cli evidence --project $root --layer l2 --element "aggregates.$owner" --stdout | ConvertFrom-Json
        if (Compare-Object @("types.${owner}::Money",'types.Money') $proof.references -CaseSensitive) {
            throw "Wrong references for $owner"
        }
    }
    & $cli verify --project $root
    $quote = "$src/example/billing/domain/aggregates/bill/Quote.kt"
    $original = [IO.File]::ReadAllText($quote)
    try {
        [IO.File]::WriteAllText($quote, $original.Replace('price: Money','price: example.billing.domain.aggregates.refund.Money'))
        $PSNativeCommandUseErrorActionPreference = $false
        $drift = & $cli verify --project $root | ConvertFrom-Json
        if ($LASTEXITCODE -ne 5 -or -not ($drift.drift | Where-Object {
            $_.expected -ceq 'example.billing.domain.aggregates.bill.Money' -and
            $_.actual -ceq 'example.billing.domain.aggregates.refund.Money'
        })) { throw 'Verification missed a wrong same-name type' }
    } finally {
        $PSNativeCommandUseErrorActionPreference = $true
        [IO.File]::WriteAllText($quote, $original)
    }
    Write-Output "Billing consumer: $fixture"
} finally {
    Pop-Location
}
