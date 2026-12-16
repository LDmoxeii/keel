[CmdletBinding()]
param()

$ErrorActionPreference = "Stop"
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '../../../..')).Path
$pwsh = (Get-Command pwsh -ErrorAction Stop).Source
$validateScript = Join-Path $PSScriptRoot "validate-pr-body.ps1"
$createScript = Join-Path $repoRoot "scripts/create-pr.ps1"
$exportFactsScript = Join-Path $PSScriptRoot 'export-capability-contract-facts.ps1'
$classifyScript = Join-Path $PSScriptRoot 'classify-ci-change.ps1'
$ciWorkflow = Join-Path $repoRoot ".github/workflows/ci.yml"

function Invoke-ScriptProcess {
    param([string] $Script, [string[]] $Arguments, [int] $ExpectedExitCode, [string] $ExpectedOutputPattern, [string] $WorkingDirectory)
    $effectiveWorkingDirectory = if ($WorkingDirectory) { $WorkingDirectory } else { $repoRoot }
    Push-Location -LiteralPath $effectiveWorkingDirectory
    try {
        $output = & $pwsh -NoProfile -ExecutionPolicy Bypass -File $Script @Arguments 2>&1
        $actualExitCode = $LASTEXITCODE
    } finally {
        Pop-Location
    }
    $text = ($output | Out-String).Trim()
    if ($actualExitCode -ne $ExpectedExitCode) { throw "Expected exit code $ExpectedExitCode from $Script with arguments [$($Arguments -join ', ')] but got $actualExitCode.`n$text" }
    if ($ExpectedOutputPattern -and $text -notmatch $ExpectedOutputPattern) { throw "Expected output to match '$ExpectedOutputPattern'.`n$text" }
}

function Assert-CiClassification {
    param(
        [string] $Name,
        [string[]] $DiffLines,
        [bool] $RunGradle,
        [bool] $DocsOnly,
        [bool] $GovernanceSkillOnly,
        [bool] $GradleSkippable,
        [string] $TempRoot
    )

    $safeName = $Name -replace '[^a-zA-Z0-9.-]', '-'
    $diffFile = Join-Path $TempRoot "classification-$safeName.txt"
    [IO.File]::WriteAllLines($diffFile, $DiffLines, [System.Text.UTF8Encoding]::new($false))
    $output = & $pwsh -NoProfile -ExecutionPolicy Bypass -File $classifyScript -ChangedFilesFile $diffFile 2>&1
    $actualExitCode = $LASTEXITCODE
    $text = ($output | Out-String).Trim()
    if ($actualExitCode -ne 0) { throw "Classification '$Name' failed with exit code $actualExitCode.`n$text" }
    $result = $text | ConvertFrom-Json

    $expectedChangedPathCount = 0
    foreach ($line in $DiffLines) {
        if ([string]::IsNullOrWhiteSpace($line)) { continue }
        $parts = $line -split "`t"
        $expectedChangedPathCount += if ($parts[0] -match '^[RC][0-9]*$' -and $parts.Count -ge 3) { 2 } else { 1 }
    }
    $expected = [ordered]@{
        run_gradle = $RunGradle
        docs_only = $DocsOnly
        governance_skill_only = $GovernanceSkillOnly
        gradle_skippable = $GradleSkippable
        changed_file_count = $expectedChangedPathCount
    }
    foreach ($entry in $expected.GetEnumerator()) {
        $actual = $result.($entry.Key)
        if ($actual -ne $entry.Value) {
            throw "Classification '$Name' expected $($entry.Key)=$($entry.Value) but got $actual."
        }
    }
}

function New-ValidPrBody {
    param(
        [string] $Parent = '#123',
        [string] $Direct = '#124',
        [string] $Closing = 'Closes #124',
        [string] $Owners = '| Generator | modified | modified | 描述符变更 | |',
        [string] $Checks = '| Generator | AgentFacts, Analyzer, CLI, Gradle, Public Docs, Regeneration, Skill | unchanged | verified-no-change | 入口契约测试通过 | |',
        [string] $Forecast = 'brief.md'
    )
    return @"
## Summary

- Implements the child slice and preserves the parent contract.

## Target Branch

- [x] ``master``

## Change Type

- [x] Code, build, scripts, workflow, tests, fixtures, or templates
- [ ] Documentation-only
- [x] Repository governance or GitHub configuration

## Issue Hierarchy

- Parent: $Parent
- Direct issue: $Direct
- Closing target: $Closing

## Acceptance IDs

- A1
- A3

## Capability Impact

- Forecast: $Forecast

| Responsibility | Expected | Actual | Evidence | Reason |
| --- | --- | --- | --- | --- |
$Owners

## Shared Contracts

- Pipeline descriptors, public tasks, Agent section catalog, Runtime facts, and PR governance.

## Propagation Closure

| Source | Consumers | Expected | Actual | Evidence | Reason |
| --- | --- | --- | --- | --- | --- |
$Checks

## Composition Evidence

- Focused checks pass; parent closure will confirm all accepted child commits on one origin/master lineage.

## Sibling Slice Responsibility

- Issue #125 owns release follow-up and is not closed by this PR.

## Audit Focus

- Check dependency-edge direction, false negatives in marked sets, and parent/child closing semantics.

## Verification

- [ ] Full Gradle check: ``./gradlew check``
- [x] Focused tests: capability contract and PR workflow tests
- [x] Capability contract validation: ``./.agents/skills/keel-development/scripts/validate-capability-contract.ps1``
- [x] Static validation: PowerShell parser and YAML review
- [ ] Not run because:

## Full Gradle Skip Reason

- N/A - full Gradle required

## Related Spec Or Plan

- ``docs/comet/specs/capability-contract-governance/spec.md``

## Agent Review

- [ ] Requested as non-blocking advisory review
- [x] Not requested because: deterministic validation is sufficient for this fixture.

## Release Note

- Capability contract governance and hierarchy checks.
"@
}

$tempRoot = Join-Path ([System.IO.Path]::GetTempPath()) ("keel-pr-workflow-test-" + [System.Guid]::NewGuid())
New-Item -ItemType Directory -Path $tempRoot | Out-Null
$detachedWorktree = Join-Path $tempRoot "detached-worktree"
try {
    $workflowText = Get-Content -LiteralPath $ciWorkflow -Raw -Encoding UTF8
    foreach ($required in @('classify-ci-change.ps1', 'validate-pr-body.ps1', 'export-capability-contract-facts.ps1', 'validate-capability-contract.ps1', 'validate-keel-skills.ps1', 'validate-current-runtime-facts.ps1', 'test-capability-contract.ps1', 'test-pr-workflow.ps1', 'ChangedFilesFile', 'git diff --name-status --find-renames')) {
        if (-not $workflowText.Contains($required)) { throw "CI workflow must invoke or declare $required." }
    }
    if (-not $workflowText.Contains("if (`$env:BASE_REF -cne 'master')")) { throw 'CI must reject pull requests whose base is not master.' }

    Assert-CiClassification -Name 'docs' -DiffLines @("M`tdocs/public/reference/agent-api.md") -RunGradle $false -DocsOnly $true -GovernanceSkillOnly $false -GradleSkippable $true -TempRoot $tempRoot
    Assert-CiClassification -Name 'agents' -DiffLines @("M`tAGENTS.md") -RunGradle $false -DocsOnly $false -GovernanceSkillOnly $true -GradleSkippable $true -TempRoot $tempRoot
    Assert-CiClassification -Name 'repo-skill' -DiffLines @("M`t.agents/skills/issue-governance/SKILL.md") -RunGradle $false -DocsOnly $false -GovernanceSkillOnly $true -GradleSkippable $true -TempRoot $tempRoot
    Assert-CiClassification -Name 'authoring-skill' -DiffLines @("M`tskill/keel-authoring/routing.yaml") -RunGradle $false -DocsOnly $false -GovernanceSkillOnly $true -GradleSkippable $true -TempRoot $tempRoot
    Assert-CiClassification -Name 'skill-validator' -DiffLines @("M`tskill/scripts/validate-keel-skills.ps1") -RunGradle $false -DocsOnly $false -GovernanceSkillOnly $true -GradleSkippable $true -TempRoot $tempRoot
    Assert-CiClassification -Name 'comet-config' -DiffLines @("M`t.comet/config.yaml") -RunGradle $false -DocsOnly $false -GovernanceSkillOnly $true -GradleSkippable $true -TempRoot $tempRoot
    Assert-CiClassification -Name 'mixed-lightweight' -DiffLines @("M`tdocs/public/reference/agent-api.md", "M`tskill/keel-authoring/routing.yaml") -RunGradle $false -DocsOnly $false -GovernanceSkillOnly $false -GradleSkippable $true -TempRoot $tempRoot
    Assert-CiClassification -Name 'workflow' -DiffLines @("M`t.github/workflows/ci.yml") -RunGradle $true -DocsOnly $false -GovernanceSkillOnly $false -GradleSkippable $false -TempRoot $tempRoot
    Assert-CiClassification -Name 'root-script' -DiffLines @("M`tscripts/validate-pr-body.ps1") -RunGradle $true -DocsOnly $false -GovernanceSkillOnly $false -GradleSkippable $false -TempRoot $tempRoot
    Assert-CiClassification -Name 'dev-impact' -DiffLines @("M`t.agents/skills/keel-development/impact/src/main/kotlin/com/only4/keel/development/CapabilityContractFacts.kt") -RunGradle $true -DocsOnly $false -GovernanceSkillOnly $false -GradleSkippable $false -TempRoot $tempRoot
    Assert-CiClassification -Name 'dev-script' -DiffLines @("M`t.agents/skills/keel-development/scripts/validate-pr-body.ps1") -RunGradle $true -DocsOnly $false -GovernanceSkillOnly $false -GradleSkippable $false -TempRoot $tempRoot
    Assert-CiClassification -Name 'source' -DiffLines @("M`tgenerator/keel-generator-api/src/main/kotlin/Contract.kt") -RunGradle $true -DocsOnly $false -GovernanceSkillOnly $false -GradleSkippable $false -TempRoot $tempRoot
    Assert-CiClassification -Name 'mixed-impacting' -DiffLines @("M`tskill/keel-authoring/routing.yaml", "M`tscripts/validate-pr-body.ps1") -RunGradle $true -DocsOnly $false -GovernanceSkillOnly $false -GradleSkippable $false -TempRoot $tempRoot
    Assert-CiClassification -Name 'rename-to-lightweight' -DiffLines @("R100`tscripts/old.ps1`tskill/scripts/old.ps1") -RunGradle $true -DocsOnly $false -GovernanceSkillOnly $false -GradleSkippable $false -TempRoot $tempRoot
    Assert-CiClassification -Name 'rename-from-lightweight' -DiffLines @("R100`tskill/scripts/old.ps1`tscripts/old.ps1") -RunGradle $true -DocsOnly $false -GovernanceSkillOnly $false -GradleSkippable $false -TempRoot $tempRoot

    $validBody = Join-Path $tempRoot 'valid.md'
    $sameIssueBody = Join-Path $tempRoot 'same-issue.md'
    $missingDirectBody = Join-Path $tempRoot 'missing-direct.md'
    $wrongClosingBody = Join-Path $tempRoot 'wrong-closing.md'
    $bareNaBody = Join-Path $tempRoot 'bare-na.md'
    $missingSurfaceBody = Join-Path $tempRoot 'missing-surface.md'
    $placeholderEvidenceBody = Join-Path $tempRoot 'placeholder-evidence.md'
    $wrongTargetBody = Join-Path $tempRoot 'wrong-target.md'
    $wrongCaseTargetBody = Join-Path $tempRoot 'wrong-case-target.md'
    $customTemplate = Join-Path $tempRoot 'custom-template.md'
    $customBody = Join-Path $tempRoot 'custom-body.md'
    $factsFile = Join-Path $tempRoot 'facts.json'
    $generatorChanges = Join-Path $tempRoot 'generator-changes.txt'
    $publicDocsChanges = Join-Path $tempRoot 'public-docs-changes.txt'
    $governanceChanges = Join-Path $tempRoot 'governance-changes.txt'
    $renameChanges = Join-Path $tempRoot 'rename-changes.txt'

    & $exportFactsScript -OutputFile $factsFile | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Failed to export capability facts for PR workflow tests.' }
    [IO.File]::WriteAllText($generatorChanges, "M`tgenerator/keel-generator-api/src/main/kotlin/com/only4/keel/plugin/pipeline/api/PipelineCapabilityDescriptors.kt`n")
    [IO.File]::WriteAllText($publicDocsChanges, "M`tdocs/public/reference/agent-api.md`n")
    [IO.File]::WriteAllText($governanceChanges, "M`t.github/PULL_REQUEST_TEMPLATE.md`n")
    [IO.File]::WriteAllText($renameChanges, "R100`tgenerator/keel-generator-api/src/main/kotlin/com/only4/keel/plugin/pipeline/api/OldContract.kt`tdocs/superpowers/OldContract.kt`n")

    $valid = New-ValidPrBody
    $markdownMaster = ([string][char]96) + 'master' + ([string][char]96)
    [IO.File]::WriteAllText($validBody, $valid)
    [IO.File]::WriteAllText($sameIssueBody, (New-ValidPrBody -Parent '#123' -Direct '#123' -Closing 'Closes #123'))
    [IO.File]::WriteAllText($missingDirectBody, (New-ValidPrBody -Parent '#123' -Direct 'N/A - no child linked' -Closing 'N/A - intermediate PR'))
    [IO.File]::WriteAllText($wrongClosingBody, (New-ValidPrBody -Parent '#123' -Direct '#124' -Closing 'Closes #125'))
    [IO.File]::WriteAllText($bareNaBody, (New-ValidPrBody -Parent 'N/A' -Direct 'N/A' -Closing 'N/A'))
    [IO.File]::WriteAllText($missingSurfaceBody, (New-ValidPrBody -Owners ''))
    [IO.File]::WriteAllText($placeholderEvidenceBody, $valid.Replace('描述符变更', 'Explain the check.'))
    [IO.File]::WriteAllText($wrongTargetBody, $valid.Replace("- [x] $markdownMaster", "- [ ] $markdownMaster"))
    [IO.File]::WriteAllText($wrongCaseTargetBody, $valid.Replace($markdownMaster, (([string][char]96) + 'Master' + ([string][char]96))))
    [IO.File]::WriteAllText($customTemplate, "## Summary`n`n-`n`n## Verification`n`n-`n")
    [IO.File]::WriteAllText($customBody, "## Summary`n`n- Custom validation.`n`n## Verification`n`n- Static test.`n")

    $pair = @('-FactsFile',$factsFile,'-ChangedFilesFile',$generatorChanges)
    Invoke-ScriptProcess $validateScript (@('-BodyFile', $validBody, '-Base', 'master', '-RequireChangeType') + $pair) 0 'capability-governance evidence'
    Invoke-ScriptProcess $validateScript @('-BodyFile', $sameIssueBody, '-Base', 'master', '-RequireChangeType') 1 'Parent and Direct issue must reference different issues'
    Invoke-ScriptProcess $validateScript @('-BodyFile', $missingDirectBody, '-Base', 'master', '-RequireChangeType') 1 'must identify its direct Child issue'
    Invoke-ScriptProcess $validateScript @('-BodyFile', $wrongClosingBody, '-Base', 'master', '-RequireChangeType') 1 'must close the Direct issue'
    Invoke-ScriptProcess $validateScript @('-BodyFile', $bareNaBody, '-Base', 'master', '-RequireChangeType') 1 'N/A - <reason>'
    Invoke-ScriptProcess $validateScript (@('-BodyFile',$missingSurfaceBody,'-Base','master','-RequireChangeType') + $pair) 1 'Missing direct responsibility: Generator'
    Invoke-ScriptProcess $validateScript @('-BodyFile', $placeholderEvidenceBody, '-Base', 'master', '-RequireChangeType') 1 'requires concrete evidence'
    Invoke-ScriptProcess $validateScript @('-BodyFile', $wrongTargetBody, '-Base', 'master', '-RequireChangeType') 1 'check exactly base branch'
    Invoke-ScriptProcess $validateScript @('-BodyFile', $wrongCaseTargetBody, '-Base', 'master', '-RequireChangeType') 1 'preserve tracked template option'
    Invoke-ScriptProcess $validateScript @('-Template', $customTemplate, '-BodyFile', $customBody) 0 'capability-governance evidence'
    $placeholderBody = Join-Path $tempRoot 'placeholder.md'
    $doubleAgentReviewBody = Join-Path $tempRoot 'double-agent-review.md'
    $emptyAgentReasonBody = Join-Path $tempRoot 'empty-agent-reason.md'
    $mixedVerificationBody = Join-Path $tempRoot 'mixed-verification.md'
    $emptyVerificationBody = Join-Path $tempRoot 'empty-verification.md'
    [IO.File]::WriteAllText($placeholderBody, $valid.Replace('Implements the child slice', 'TODO: Implements the child slice'))
    [IO.File]::WriteAllText($doubleAgentReviewBody, $valid.Replace('- [ ] Requested as non-blocking advisory review', '- [x] Requested as non-blocking advisory review'))
    [IO.File]::WriteAllText($emptyAgentReasonBody, $valid.Replace('Not requested because: deterministic validation is sufficient for this fixture.', 'Not requested because: TBD'))
    [IO.File]::WriteAllText($mixedVerificationBody, $valid.Replace('- [ ] Not run because:', '- [x] Not run because: CI unavailable'))
    [IO.File]::WriteAllText($emptyVerificationBody, ($valid -replace '(?m)^- \[x\] (Focused tests|Capability contract validation|Static validation):.*$', '- [ ] $1:'))
    Invoke-ScriptProcess $validateScript @('-BodyFile', $placeholderBody, '-Base', 'master', '-RequireChangeType') 1 'unresolved author placeholder'
    Invoke-ScriptProcess $validateScript @('-BodyFile', $doubleAgentReviewBody, '-Base', 'master', '-RequireChangeType') 1 'Agent Review must check exactly one option'
    Invoke-ScriptProcess $validateScript @('-BodyFile', $emptyAgentReasonBody, '-Base', 'master', '-RequireChangeType') 1 'unresolved author placeholder|concrete reason'
    Invoke-ScriptProcess $validateScript @('-BodyFile', $mixedVerificationBody, '-Base', 'master', '-RequireChangeType') 1 'cannot select executed checks and Not run because together'
    Invoke-ScriptProcess $validateScript @('-BodyFile', $emptyVerificationBody, '-Base', 'master', '-RequireChangeType') 1 'preserve tracked template option|Verification must check at least one executed item'

    $guidanceBody = Join-Path $tempRoot 'template-guidance.md'
    $arbitraryChangeTypeBody = Join-Path $tempRoot 'arbitrary-change-type.md'
    $arbitraryVerificationBody = Join-Path $tempRoot 'arbitrary-verification.md'
    $arbitraryAgentReviewBody = Join-Path $tempRoot 'arbitrary-agent-review.md'
    $issuePlaceholderBody = Join-Path $tempRoot 'issue-placeholder.md'
    [IO.File]::WriteAllText($guidanceBody, $valid.Replace('- Pipeline descriptors, public tasks, Agent section catalog, Runtime facts, and PR governance.', '- Name the descriptors, registries, canonical models, schemas, tasks, artifacts, or governance contracts touched. Use N/A only when no shared contract applies.'))
    [IO.File]::WriteAllText($arbitraryChangeTypeBody, $valid.Replace('Code, build, scripts, workflow, tests, fixtures, or templates', 'Arbitrary type'))
    [IO.File]::WriteAllText($arbitraryVerificationBody, $valid.Replace('Focused tests: capability contract and PR workflow tests', 'Looks good'))
    [IO.File]::WriteAllText($arbitraryAgentReviewBody, $valid.Replace('Requested as non-blocking advisory review', 'Arbitrary review choice'))
    [IO.File]::WriteAllText($issuePlaceholderBody, $valid.Replace('- Parent: #123', '- Parent: N/A - explain why this is a standalone change'))
    Invoke-ScriptProcess $validateScript @('-BodyFile', $guidanceBody, '-Base', 'master', '-RequireChangeType') 1 'unresolved author placeholder|concrete content'
    Invoke-ScriptProcess $validateScript @('-BodyFile', $arbitraryChangeTypeBody, '-Base', 'master', '-RequireChangeType') 1 'preserve tracked template option'
    Invoke-ScriptProcess $validateScript @('-BodyFile', $arbitraryVerificationBody, '-Base', 'master', '-RequireChangeType') 1 'preserve tracked template option'
    Invoke-ScriptProcess $validateScript @('-BodyFile', $arbitraryAgentReviewBody, '-Base', 'master', '-RequireChangeType') 1 'preserve tracked template option'
    Invoke-ScriptProcess $validateScript @('-BodyFile', $issuePlaceholderBody, '-Base', 'master', '-RequireChangeType') 1 'unresolved author placeholder'

    # 本地分析器与 CI 正文校验使用相同输入。预期职责独立列举，不从被测结果倒推。
    function Get-TestImpact([string] $Diff) {
        & (Join-Path $PSScriptRoot 'analyze.ps1') -FactsFile $factsFile -ChangedFilesFile $Diff | ConvertFrom-Json
    }
    function Assert-ImpactBody([string] $Diff, [string] $Body, [string] $Failure) {
        $bodyPath = Join-Path $tempRoot 'impact.md'
        [IO.File]::WriteAllText($bodyPath, $Body)
        $options = @('-BodyFile',$bodyPath,'-Base','master','-RequireChangeType','-FactsFile',$factsFile,'-ChangedFilesFile',$Diff)
        if ($Failure) { Invoke-ScriptProcess $validateScript $options 1 $Failure }
        else { Invoke-ScriptProcess $validateScript $options 0 'capability-governance evidence' }
    }
    function New-UnforecastBody($Impact) {
        $owners = foreach ($owner in $Impact.Responsibilities) {
            "| $owner | unknown | modified | $owner 路径归属回归样本 | |"
        }
        $checks = foreach ($relation in $Impact.Relations) {
            foreach ($target in $relation.Consumers) {
                "| $($relation.Source) | $target | unknown | not-run | 历史差异仅检验 $target 的传播记录 | 未重跑业务验证 |"
            }
        }
        New-ValidPrBody -Owners ($owners -join "`n") -Checks ($checks -join "`n") -Forecast 'none - 历史样本未留预判'
    }

    Assert-ImpactBody $generatorChanges ($valid.Replace('modified | modified','modified | verified-no-change')) 'Generator.*must be modified'
    Assert-ImpactBody $generatorChanges (New-ValidPrBody -Checks '| Generator | Analyzer | unchanged | not-applicable | 未查分析器 | |') 'Generator -> Analyzer requires Actual'
    Assert-ImpactBody $generatorChanges ($valid.Replace('Generator | modified','Skill | modified')) 'No changed path.*Skill'
    Assert-ImpactBody $generatorChanges ($valid.Replace('Generator | AgentFacts','Runtime | AgentFacts')) 'Missing consumer check: Generator'
    Assert-ImpactBody $generatorChanges ($valid.Replace('modified | modified','unchanged | modified')) 'Generator requires a reason'
    Assert-ImpactBody $generatorChanges ($valid.Replace('unchanged | verified-no-change','unplanned | verified-no-change')) 'requires a reason'
    Assert-ImpactBody $generatorChanges ($valid.Replace('unchanged | verified-no-change','modified | verified-no-change')) 'requires a reason'
    Assert-ImpactBody $generatorChanges ($valid.Replace('入口契约测试通过','未运行入口契约测试')) 'unexecuted check'
    Assert-ImpactBody $generatorChanges ($valid.Replace('入口契约测试通过','N/A')) 'requires concrete evidence'
    Assert-ImpactBody $generatorChanges ($valid.Replace('入口契约测试通过','<!-- 证据 -->')) 'requires concrete evidence'
    Assert-ImpactBody $generatorChanges ($valid.Replace('brief.md','none - 历史无预判')) 'must use unknown'
    Assert-ImpactBody $generatorChanges ($valid.Replace('brief.md','')) 'Forecast must reference'
    Assert-ImpactBody $generatorChanges ($valid.Replace('brief.md','none - 原因')) 'Forecast: none requires a concrete reason'
    Assert-ImpactBody $generatorChanges ($valid.Replace('AgentFacts, Analyzer','AgentFacts, AgentFacts, Analyzer')) 'Duplicate relation: Generator -> AgentFacts'
    Assert-ImpactBody $generatorChanges ($valid.Replace('| --- | --- | --- | --- | --- | --- |','')) 'Missing separator'
    $skipped = ($valid -replace '(?m)^- \[x\] (Focused tests|Capability contract validation|Static validation):', '- [ ] $1:').Replace('- [ ] Not run because:', '- [x] Not run because: 仅准备样例')
    Assert-ImpactBody $generatorChanges $skipped 'unexecuted check'
    Assert-ImpactBody $generatorChanges ($valid.Replace('unchanged | verified-no-change | 入口契约测试通过 | |', 'modified | verified-no-change | 入口契约测试通过 | 复用现有入口，无需改动 |'))
    Assert-ImpactBody $generatorChanges ($valid.Replace('modified | modified | 描述符变更 | |', 'unplanned | modified | 描述符变更 | 补齐缺失的注册 |'))
    Assert-ImpactBody $generatorChanges ($valid.Replace('modified | modified | 描述符变更 | |', "modified | modified | 描述符变更 | |`n| CLI | modified | verified-no-change | 入口契约测试通过 | 原实现已覆盖 |"))
    Assert-ImpactBody $publicDocsChanges (New-ValidPrBody -Owners '| Public Docs | modified | modified | agent-api.md | |' -Checks '')
    Assert-ImpactBody $governanceChanges (New-ValidPrBody -Owners '| Governance | modified | modified | PR 模板 | |' -Checks '')
    Assert-ImpactBody $renameChanges $valid 'Missing direct responsibility: Governance'
    Assert-ImpactBody $renameChanges ($valid.Replace('描述符变更 | |', "描述符变更 | |`n| Governance | unplanned | modified | docs/superpowers/OldContract.kt | 移入历史资料 |"))

    $routeDiff = Join-Path $tempRoot 'route.diff'
    foreach ($route in @(
        @{ Path='tooling/keel-gradle-plugin/README.md'; Owners='Public Docs' }
        @{ Path='model/keel-model-schema/src/main/kotlin/Specs.kt'; Owners='Model' }
        @{ Path='contract/keel-contract-api/src/main/kotlin/EndpointRequest.kt'; Owners='Contract' }
        @{ Path='tooling/keel-cli/src/main/resources/archetypes/minimal/start/src/test/kotlin/ApplicationContextTest.kt.template'; Owners='CLI' }
        @{ Path='analyzer/keel-analyzer-verification/src/main/kotlin/com/only4/keel/analyzer/verification/EntityMappingContract.kt'; Owners='Analyzer' }
        @{ Path='tooling/keel-cli/src/main/kotlin/com/only4/keel/cli/KeelCli.kt'; Owners='CLI' }
        @{ Path='tooling/keel-cli/src/main/kotlin/com/only4/keel/cli/ProjectArguments.kt'; Owners='CLI' }
        @{ Path='tooling/keel-cli/src/main/kotlin/com/only4/keel/cli/KeelAnalysisCommands.kt'; Owners='CLI' }
        @{ Path='tooling/keel-cli/src/main/kotlin/com/only4/keel/cli/KeelVerificationIr.kt'; Owners='CLI' }
        @{ Path='tooling/keel-cli/src/main/kotlin/com/only4/keel/cli/KeelEvidence.kt'; Owners='CLI' }
        @{ Path='tooling/keel-gradle-plugin/src/main/kotlin/com/only4/keel/plugin/pipeline/gradle/KeelAgentSnapshotTask.kt'; Owners='AgentFacts,Gradle' }
        @{ Path='regeneration/keel-regeneration/src/main/kotlin/com/only4/keel/regeneration/KeelUpdateEngine.kt'; Owners='Regeneration' }
        @{ Path='generator/plan/keel-generator-plan-design/src/test/kotlin/TypeSymbolRegistryTest.kt'; Owners='' }
    )) {
        [IO.File]::WriteAllText($routeDiff, "M`t$($route.Path)`n")
        $impact = Get-TestImpact $routeDiff
        if (($impact.Responsibilities -join ',') -ne $route.Owners) { throw "Wrong owners for $($route.Path): $($impact.Responsibilities)" }
        Assert-ImpactBody $routeDiff (New-UnforecastBody $impact)
    }

    # 取实际合入差异。浅克隆缺父提交时使用同一 PR 中覆盖关键关系的固定路径，不下载历史。
    function Get-ImpactSample([string] $Commit, [string[]] $Paths) {
        $file = Join-Path $tempRoot "$Commit.diff"
        git -C $repoRoot rev-parse --verify --quiet "$Commit^" | Out-Null
        if ($LASTEXITCODE -eq 0) {
            git -C $repoRoot -c core.quotePath=false diff --name-status --find-renames "$Commit^" $Commit | Set-Content $file
            if ($LASTEXITCODE) { throw "无法读取 $Commit 的差异" }
        } else {
            $Paths | ForEach-Object { "M`t$_" } | Set-Content $file
        }
        return $file
    }
    $diff245 = Get-ImpactSample 'a422fda3' @(
        'docs/comet/archive/2026-12-14-align-conflict-marker-detection/brief.md'
        'regeneration/keel-regeneration/src/main/kotlin/com/only4/keel/regeneration/ThreeWayMerger.kt'
        'tooling/keel-cli/src/test/kotlin/com/only4/keel/cli/CliExitCodeTest.kt'
        'tooling/keel-gradle-plugin/src/test/kotlin/com/only4/keel/plugin/pipeline/gradle/KeelRegenerationTest.kt'
    )
    $sample = Get-TestImpact $diff245
    if (($sample.Responsibilities -join ',') -ne 'Regeneration' -or $sample.Tests.Count -ne 2 -or
        'CLI' -notin $sample.Relations[0].Consumers -or 'Gradle' -notin $sample.Relations[0].Consumers) {
        throw '#245 必须区分再生成产品修改与 CLI、Gradle 消费测试'
    }
    $body245 = New-UnforecastBody $sample
    Assert-ImpactBody $diff245 $body245
    Assert-ImpactBody $diff245 ($body245 -replace '(?m)^\| Regeneration \| CLI \|.*$', '') 'Missing consumer check: Regeneration -> CLI'

    $diff253 = Get-ImpactSample 'd00ef7f2' @(
        '.agents/skills/keel-development/scripts/test-capability-contract.ps1'
        'README.md'
        'generator/plan/keel-generator-plan-aggregate/src/main/kotlin/com/only4/keel/plugin/pipeline/generator/aggregate/EntityArtifactPlanner.kt'
        'generator/plan/keel-generator-plan-types/src/main/kotlin/com/only4/keel/plugin/pipeline/generator/types/ValueObjectArtifactPlanner.kt'
        'model/keel-model-loader/src/main/kotlin/com/only4/keel/model/loader/TypeScope.kt'
        'regeneration/keel-regeneration/src/main/kotlin/com/only4/keel/regeneration/KeelUpdateEngine.kt'
        'runtime/keel-runtime-core/src/main/kotlin/com/only4/keel/ddd/core/domain/aggregate/impl/DefaultAggregateFactorySupervisor.kt'
        'skill/keel-authoring/references/tactical-carriers.md'
        'tooling/keel-cli/src/main/kotlin/com/only4/keel/cli/KeelCli.kt'
        'tooling/keel-gradle-plugin/src/main/kotlin/com/only4/keel/plugin/pipeline/gradle/KeelAgentSnapshotTask.kt'
    )
    $sample = Get-TestImpact $diff253
    if (($sample.Responsibilities -join ',') -ne 'AgentFacts,CLI,Generator,Governance,Gradle,Model,Public Docs,Regeneration,Runtime,Skill') {
        throw "Wrong #253 responsibilities: $($sample.Responsibilities)"
    }
    $body253 = (New-UnforecastBody $sample) -replace '(?m)^\| Generator/value-object \| Skill \|.*$', '| Generator/value-object | Skill | unknown | modified | tactical-carriers.md 的金额类型 | |'
    if ($body253 -notmatch 'Generator/value-object \| Skill \| unknown \| modified') { throw 'Missing value-object -> Skill' }
    # 模拟独立核实后不用改；与值对象修改可同时成立。删除其中一条则必须定位到具体关系。
    $body253 = $body253 -replace '(?m)^\| Runtime/entity-creation \| Skill \|.*$', '| Runtime/entity-creation | Skill | unknown | verified-no-change | 模拟已核对实体接纳说明，现有指引适用 | |'
    Assert-ImpactBody $diff253 $body253
    foreach ($source in 'Runtime/entity-creation','Generator/entity-creation') {
        $missing = $body253 -replace "(?m)^\| $source \| Skill \|.*$", ''
        Assert-ImpactBody $diff253 $missing "Missing consumer check: $source -> Skill"
    }

    $dryRun = @('-Base','master','-Head','fix/pr-template-guard','-Title','test','-BodyFile',$validBody,'-DryRun','-AllowDirty')
    Invoke-ScriptProcess $createScript ($dryRun + $pair) 0 'DRY RUN.*PULL_REQUEST_TEMPLATE'
    Invoke-ScriptProcess $createScript ($dryRun + @('-FactsFile',$factsFile,'-ChangedFilesFile',$diff245)) 1 'No changed path.*Generator'
    Invoke-ScriptProcess $createScript $dryRun 1 'different Head requires FactsFile'

    Invoke-ScriptProcess $validateScript @('-BodyFile', $validBody, '-Base', 'master', '-RequireChangeType', '-FactsFile', $factsFile) 1 'must be provided together'
    Invoke-ScriptProcess $validateScript @('-BodyFile', $validBody, '-Base', 'master', '-RequireChangeType', '-ChangedFilesFile', $generatorChanges) 1 'must be provided together'
    $prepare = Join-Path $PSScriptRoot 'prepare.ps1'
    Invoke-ScriptProcess $prepare @('-NewBranch','fix/entry-check','-Worktree',$detachedWorktree,'-WhatIf') 0 'fix/entry-check'
    Invoke-ScriptProcess $prepare @('-NewBranch','codex/invalid','-Worktree',$detachedWorktree) 1 'short-lived'
    if (Test-Path -LiteralPath $detachedWorktree) { throw 'Rejected branch created a worktree' }
    Invoke-ScriptProcess $createScript @('-Base', 'master', '-Head', 'codex/invalid', '-Title', 'test', '-BodyFile', $validBody, '-DryRun', '-AllowDirty') 1 'short-lived'
    Invoke-ScriptProcess $createScript @('-Base', 'release/candidate', '-Head', 'fix/pr-template-guard', '-Title', 'test', '-BodyFile', $validBody, '-DryRun', '-AllowDirty') 1 'Unsupported base branch'
    Invoke-ScriptProcess $createScript @('-Base', 'master', '-Head', 'LDmoxeii:fix/pr-template-guard', '-Title', 'test', '-BodyFile', $validBody, '-DryRun', '-AllowDirty') 1 'unqualified same-repository head branch'
    Invoke-ScriptProcess $createScript @('-Base', 'master', '-Head', 'master', '-Title', 'test', '-BodyFile', $validBody, '-DryRun', '-AllowDirty') 1 'short-lived'
    Invoke-ScriptProcess $createScript @('-Base', 'master', '-Head', 'develop', '-Title', 'test', '-BodyFile', $validBody, '-DryRun', '-AllowDirty') 1 'short-lived'
    Invoke-ScriptProcess $createScript @('-Base', 'master', '-Head', 'release/candidate', '-Title', 'test', '-BodyFile', $validBody, '-DryRun', '-AllowDirty') 1 'short-lived'
    Invoke-ScriptProcess $createScript @('-Base', 'master', '-Head', 'verify/candidate', '-Title', 'test', '-BodyFile', $validBody, '-DryRun', '-AllowDirty') 1 'short-lived'
    Invoke-ScriptProcess $createScript @('-Base', 'master', '-Head', 'fix/pr-template-guard', '-Title', 'test', '-BodyFile', $validBody, '-MachineReadable', '-AllowDirty') 1 'requires ExpectedHeadSha, FactsFile, and ChangedFilesFile'

    & git -C $repoRoot worktree add --detach $detachedWorktree HEAD | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Failed to create detached worktree for PR workflow test.' }
    Copy-Item -LiteralPath (Join-Path $repoRoot '.github/PULL_REQUEST_TEMPLATE.md') -Destination (Join-Path $detachedWorktree '.github/PULL_REQUEST_TEMPLATE.md') -Force
    Invoke-ScriptProcess $createScript ($dryRun + $pair) 0 'DRY RUN.*PULL_REQUEST_TEMPLATE' $detachedWorktree
    Invoke-ScriptProcess $createScript @('-Base', 'master', '-Head', 'fix/pr-template-guard', '-Title', 'test', '-BodyFile', $validBody, '-Template', $customTemplate, '-DryRun', '-AllowDirty') 1 'Template override must reference a tracked PR template'
} finally {
    if (Test-Path -LiteralPath $detachedWorktree) { & git -C $repoRoot worktree remove --force $detachedWorktree | Out-Null }
    Remove-Item -LiteralPath $tempRoot -Recurse -Force
}

Write-Output 'OK: PR workflow script tests passed.'
