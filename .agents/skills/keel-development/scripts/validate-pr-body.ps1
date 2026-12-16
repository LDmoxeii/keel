[CmdletBinding()]
param(
    [string] $Template = ".github/PULL_REQUEST_TEMPLATE.md",

    [Parameter(Mandatory = $true)]
    [string] $BodyFile,

    [string] $Base,

    [switch] $RequireChangeType,

    [string] $FactsFile,

    [string] $ChangedFilesFile
)

$ErrorActionPreference = "Stop"

function Get-MarkdownSection {
    param([string] $Markdown, [string] $Heading)
    $lines = $Markdown -split "\r?\n"
    $sectionLines = [System.Collections.Generic.List[string]]::new()
    $insideSection = $false
    foreach ($line in $lines) {
        if ($line.Trim() -eq $Heading) { $insideSection = $true; continue }
        if ($insideSection -and $line -match "^##\s+\S") { break }
        if ($insideSection) { $sectionLines.Add($line) }
    }
    return ($sectionLines -join "`n")
}

function Test-Checked { param([string] $Mark) return $Mark -match "^[xX]$" }

function Get-CheckboxItems {
    param([string] $Markdown, [string] $Heading)
    $section = Get-MarkdownSection -Markdown $Markdown -Heading $Heading
    return @($section -split "\r?\n" | Where-Object { $_ -match '^\s*-\s*\[(?<mark>[ xX])\]\s*(?<label>.+?)\s*$' } | ForEach-Object {
        [pscustomobject]@{ Checked = Test-Checked $Matches.mark; Label = $Matches.label.Trim() }
    })
}

function Assert-TemplateCheckboxContract {
    param([string] $TemplateMarkdown, [string] $BodyMarkdown, [string] $Heading)
    $templateItems = @(Get-CheckboxItems -Markdown $TemplateMarkdown -Heading $Heading)
    $bodyItems = @(Get-CheckboxItems -Markdown $BodyMarkdown -Heading $Heading)
    if ($templateItems.Count -eq 0 -or $bodyItems.Count -ne $templateItems.Count) { throw "$Heading must preserve every tracked template checkbox and may not add options." }
    $resolved = [System.Collections.Generic.List[object]]::new()
    foreach ($templateItem in $templateItems) {
        $allowsDetail = $templateItem.Label.EndsWith(':', [System.StringComparison]::Ordinal)
        $matches = @($bodyItems | Where-Object {
            if ($allowsDetail) { $_.Label.StartsWith($templateItem.Label, [System.StringComparison]::Ordinal) }
            else { [string]::Equals($_.Label, $templateItem.Label, [System.StringComparison]::Ordinal) }
        })
        if ($matches.Count -ne 1) { throw "$Heading must preserve tracked template option '$($templateItem.Label)'." }
        $resolved.Add([pscustomobject]@{ Checked=$matches[0].Checked; Label=$matches[0].Label; TemplateLabel=$templateItem.Label; AllowsDetail=$allowsDetail })
    }
    return @($resolved)
}

function Get-MeaningfulText {
    param([string] $Text)
    return (($Text -split "\r?\n") |
        Where-Object { $_ -notmatch '^\s*<!--' -and $_ -notmatch '^\s*Use ' -and $_ -notmatch '^\s*Allowed results:' } |
        ForEach-Object { $_.Trim() } |
        Where-Object { $_ -and $_ -notin @('-', 'N/A', 'NA', 'None', 'TBD') -and $_ -notmatch '^-?\s*(?:Name the descriptors|State cross-module|State what remains|Tell reviewers|If all changed paths)' }) -join "`n"
}

function Assert-MeaningfulSection {
    param([string] $Markdown, [string] $Heading)
    $section = Get-MarkdownSection -Markdown $Markdown -Heading $Heading
    if ([string]::IsNullOrWhiteSpace((Get-MeaningfulText $section))) {
        throw "$Heading must contain concrete content or a reasoned N/A."
    }
}

function Get-IssueValue {
    param([string] $Section, [string] $Label)
    $match = [regex]::Match($Section, "(?mi)^\s*-\s*" + [regex]::Escape($Label) + ":\s*(?<value>.+?)\s*$")
    if (-not $match.Success) { throw "Issue Hierarchy must declare '${Label}:'." }
    return $match.Groups['value'].Value.Trim()
}

function Test-ReasonedNa { param([string] $Value) return $Value -match '^N/A\s+-\s+\S.+' }
function Test-IssueReference { param([string] $Value) return $Value -match '^#(?<number>[1-9][0-9]*)$' }
function Test-ClosingReference { param([string] $Value) return $Value -match '^Closes\s+#(?<number>[1-9][0-9]*)$' }

function Assert-IssueHierarchy {
    param([string] $Markdown)
    $section = Get-MarkdownSection -Markdown $Markdown -Heading '## Issue Hierarchy'
    $parent = Get-IssueValue -Section $section -Label 'Parent'
    $direct = Get-IssueValue -Section $section -Label 'Direct issue'
    $closing = Get-IssueValue -Section $section -Label 'Closing target'
    if (-not (Test-IssueReference $parent) -and -not (Test-ReasonedNa $parent)) { throw 'Parent must be #<number> or N/A - <reason>.' }
    if (-not (Test-IssueReference $direct) -and -not (Test-ReasonedNa $direct)) { throw 'Direct issue must be #<number> or N/A - <reason>.' }
    if ((Test-IssueReference $parent) -and -not (Test-IssueReference $direct)) { throw 'A PR with a Parent must identify its direct Child issue as #<number>.' }
    if (-not (Test-ClosingReference $closing) -and -not (Test-ReasonedNa $closing)) { throw 'Closing target must be Closes #<number> or N/A - <reason>.' }
    if ((Test-IssueReference $parent) -and (Test-IssueReference $direct)) {
        $parentNumber = [regex]::Match($parent, '\d+').Value
        $directNumber = [regex]::Match($direct, '\d+').Value
        if ($parentNumber -eq $directNumber) { throw 'Parent and Direct issue must reference different issues.' }
    }
    if (Test-ClosingReference $closing) {
        if (-not (Test-IssueReference $direct)) { throw 'Closing target requires a concrete Direct issue.' }
        $directNumber = [regex]::Match($direct, '\d+').Value
        $closingNumber = [regex]::Match($closing, '\d+').Value
        if ($directNumber -ne $closingNumber) { throw 'Closing target must close the Direct issue, not the Parent or a sibling issue.' }
    }
}

function Assert-AcceptanceIds {
    param([string] $Markdown)
    $section = Get-MarkdownSection -Markdown $Markdown -Heading '## Acceptance IDs'
    if ($section -match '\bA[1-9][0-9]*\b') { return }
    $meaningful = Get-MeaningfulText $section
    if ($meaningful -notmatch '(?m)^-?\s*N/A\s+-\s+\S.+') { throw 'Acceptance IDs must list at least one A<number> or N/A - <reason>.' }
}

function Test-ImpactEvidence {
    param([string] $Text)
    $value = ($Text -replace '<!--.*?-->', '').Trim('`* ')
    return $value -match '[\p{L}\p{N}]' -and $value -notmatch '^(?:N/?A|none|TBD|TODO|placeholder|待定|待补充|待查|待验证|占位|证据|原因|略|同上|<[^>]*>)$'
}

function Read-ImpactTable {
    param([string] $Section, [string] $Header)
    $lines = @($Section -split '\r?\n' | ForEach-Object Trim | Where-Object { $_.StartsWith('|') })
    if ($lines.Count -lt 2 -or ($lines[0] -replace '\s','') -ne ($Header -replace '\s','')) {
        throw "Missing impact table: $Header"
    }
    $width = $Header.Split('|').Count - 2
    if ($lines[1] -notmatch "^\|(?:\s*:?-+:?\s*\|){$width}$") { throw "Missing separator for $Header" }
    foreach ($line in ($lines | Select-Object -Skip 2)) {
        $cells = $line.Substring(1).Split('|').Trim()
        if ($cells.Count -ne $width + 1 -or $cells[-1]) { throw "Invalid impact row: $line" }
        [pscustomobject]@{
            Source = $cells[0]
            Consumers = if ($width -eq 6) { $cells[1] }
            Expected = $cells[-5]
            Actual = $cells[-4]
            Evidence = $cells[-3]
            Reason = $cells[-2]
        }
    }
}

function Assert-ImpactComparison {
    param($Row, [string] $Key, [bool] $NoForecast, [bool] $NotRun)
    if ($NoForecast) {
        if ($Row.Expected -ne 'unknown') { throw "$Key must use unknown without a forecast." }
    } elseif ($Row.Expected -notin 'modified','unchanged','unplanned') {
        throw "$Key requires Expected modified, unchanged or unplanned."
    }
    if ($Row.Actual -notin 'modified','verified-no-change','not-run') {
        throw "$Key requires Actual modified, verified-no-change or not-run."
    }
    if (-not (Test-ImpactEvidence $Row.Evidence)) { throw "$Key requires concrete evidence." }
    if ($Row.Actual -eq 'verified-no-change' -and
        ($NotRun -or $Row.Evidence -match '\b(?:not[- ]run|skipped|not executed)\b|未运行|未执行|未验证|未核查|未跑')) {
        throw "$Key cannot claim verified-no-change for an unexecuted check."
    }
    $matchesForecast = ($Row.Expected -eq 'modified' -and $Row.Actual -eq 'modified') -or
                       ($Row.Expected -eq 'unchanged' -and $Row.Actual -eq 'verified-no-change')
    if (($Row.Actual -eq 'not-run' -or (-not $NoForecast -and -not $matchesForecast)) -and
        -not (Test-ImpactEvidence $Row.Reason)) {
        throw "$Key requires a reason: $($Row.Expected) -> $($Row.Actual)."
    }
}

function Assert-CapabilityImpactAlignment {
    param([string] $Markdown, $Impact)
    $summary = Get-MarkdownSection $Markdown '## Capability Impact'
    $closure = Get-MarkdownSection $Markdown '## Propagation Closure'
    $forecast = [regex]::Matches($summary, '(?mi)^-\s*Forecast:[ \t]*(.*)$')
    $value = if ($forecast.Count -eq 1) { $forecast[0].Groups[1].Value.Trim() }
    $noForecast = $value -match '^none\s+-\s+(.+)$'
    if ($noForecast) {
        if (-not (Test-ImpactEvidence $Matches[1])) { throw 'Forecast: none requires a concrete reason.' }
    } elseif (-not $value -or $value -notmatch '(?:\bbrief\.md\b|https?://\S+|#\d+)') {
        throw 'Forecast must reference the original brief or use none - <reason>.'
    }
    $notRun = (Get-MarkdownSection $Markdown '## Verification') -match '(?m)^\s*-\s*\[x\]\s*Not run because:'
    $declared = @{}
    foreach ($row in (Read-ImpactTable $summary '| Responsibility | Expected | Actual | Evidence | Reason |')) {
        $owner = $row.Source
        if (-not $owner) { throw 'Missing responsibility name.' }
        if ($declared.ContainsKey($owner)) { throw "Duplicate responsibility: $owner" }
        $declared[$owner] = $true
        if ($owner -in $Impact.Responsibilities -and $row.Actual -ne 'modified') { throw "$owner must be modified according to the diff." }
        if ($owner -notin $Impact.Responsibilities -and $row.Actual -eq 'modified') { throw "No changed path for modified responsibility: $owner" }
        Assert-ImpactComparison $row $owner $noForecast $notRun
    }
    foreach ($owner in $Impact.Responsibilities) {
        if (-not $declared.ContainsKey($owner)) { throw "Missing direct responsibility: $owner" }
    }

    # 单独核对每一对，不根据消费者的直接修改推断传播核查已经发生。
    $reviewed = @{}
    foreach ($row in (Read-ImpactTable $closure '| Source | Consumers | Expected | Actual | Evidence | Reason |')) {
        foreach ($consumer in $row.Consumers.Split(',').Trim()) {
            $key = "$($row.Source) -> $consumer"
            if (-not $row.Source -or -not $consumer) { throw "Incomplete relation: $key" }
            if ($reviewed.ContainsKey($key)) { throw "Duplicate relation: $key" }
            $reviewed[$key] = $true
            if ($row.Actual -eq 'modified' -and $consumer -notin $Impact.Responsibilities) {
                throw "No changed consumer path for $key."
            }
            Assert-ImpactComparison $row $key $noForecast $notRun
        }
    }
    foreach ($relation in $Impact.Relations) {
        foreach ($consumer in $relation.Consumers) {
            $key = "$($relation.Source) -> $consumer"
            if (-not $reviewed.ContainsKey($key)) { throw "Missing consumer check: $key" }
        }
    }
}

function Assert-NoAuthorPlaceholders {
    param([string] $Markdown)
    foreach ($line in ($Markdown -split "\r?\n")) {
        $trimmed = $line.Trim()
        if (-not $trimmed -or $trimmed -match '^<!--' -or $trimmed -match '^Use ' -or $trimmed -match '^Allowed results:') { continue }
        if ($trimmed -eq '-') { throw 'PR body contains a standalone placeholder dash.' }
        if ($trimmed -match '(?i)\b(?:TBD|TODO)\b|<summary>|<reason>|\bExplain the\b|\bLink changed\b|N/A\s+-\s+explain why|^-?\s*(?:Name the descriptors|State cross-module|State what remains|Tell reviewers|If all changed paths)') {
            throw "PR body contains an unresolved author placeholder and requires concrete evidence: $trimmed"
        }
    }
}
function Assert-AgentReview {
    param([string] $TemplateMarkdown, [string] $Markdown)
    $options = @(Assert-TemplateCheckboxContract -TemplateMarkdown $TemplateMarkdown -BodyMarkdown $Markdown -Heading '## Agent Review')
    $checked = @($options | Where-Object Checked)
    if ($checked.Count -ne 1) { throw 'Agent Review must check exactly one option.' }
    if ($checked[0].TemplateLabel -ceq 'Not requested because:') {
        $reason = $checked[0].Label.Substring($checked[0].TemplateLabel.Length).Trim()
        if (-not $reason -or $reason -match '^(?:-|N/?A|None|TBD|TODO)$') { throw 'Agent Review "Not requested" must include a concrete reason after the colon.' }
    }
}
function Assert-Verification {
    param([string] $TemplateMarkdown, [string] $Markdown)
    $items = @(Assert-TemplateCheckboxContract -TemplateMarkdown $TemplateMarkdown -BodyMarkdown $Markdown -Heading '## Verification')
    $checked = @($items | Where-Object Checked)
    $notRun = @($checked | Where-Object { $_.TemplateLabel -ceq 'Not run because:' })
    $executed = @($checked | Where-Object { $_.TemplateLabel -cne 'Not run because:' })
    if ($executed.Count -gt 0 -and $notRun.Count -gt 0) { throw 'Verification cannot select executed checks and Not run because together.' }
    if ($executed.Count -gt 0) {
        foreach ($item in $executed) {
            if ($item.AllowsDetail -and [string]::IsNullOrWhiteSpace($item.Label.Substring($item.TemplateLabel.Length))) { throw "Checked Verification item requires concrete execution detail: $($item.Label)" }
        }
        return
    }
    if ($notRun.Count -ne 1) { throw 'Verification must check at least one executed item, or check Not run because with a concrete reason.' }
    $reason = $notRun[0].Label.Substring($notRun[0].TemplateLabel.Length).Trim()
    if (-not $reason -or $reason -match '^(?:-|N/?A|None|TBD|TODO)$') { throw 'Verification "Not run because" must include a concrete reason after the colon.' }
}

try {
    $templatePath = (Resolve-Path -LiteralPath $Template -ErrorAction Stop).Path
    $bodyPath = (Resolve-Path -LiteralPath $BodyFile -ErrorAction Stop).Path
    $templateText = Get-Content -LiteralPath $templatePath -Raw -Encoding UTF8
    $requiredHeadings = @($templateText -split "\r?\n" | Where-Object { $_ -match "^##\s+\S" } | ForEach-Object Trim)
    if ($requiredHeadings.Count -eq 0) { throw "Template has no level-2 headings: $templatePath" }

    $bodyText = Get-Content -LiteralPath $bodyPath -Raw -Encoding UTF8
    Assert-NoAuthorPlaceholders -Markdown $bodyText
    $missing = @($requiredHeadings | Where-Object { $bodyText -notmatch ("(?m)^" + [regex]::Escape($_) + "\s*$") })
    if ($missing.Count -gt 0) { throw "Missing required template heading: $($missing -join ', ')" }

    if ($Base) {
        $targetBranchLines = @(Assert-TemplateCheckboxContract -TemplateMarkdown $templateText -BodyMarkdown $bodyText -Heading '## Target Branch')
        $baseLabel = ([string][char]96) + $Base + ([string][char]96)
        $baseLine = @($targetBranchLines | Where-Object { $_.TemplateLabel -ceq $baseLabel })
        $checkedTargets = @($targetBranchLines | Where-Object Checked)
        if ($baseLine.Count -eq 0) { throw "Target Branch section does not list base branch: $Base" }
        if (-not $baseLine[0].Checked -or $checkedTargets.Count -ne 1) { throw "Target Branch selection must check exactly base branch: $Base" }
    }

    if ($RequireChangeType) {
        $changeTypes = @(Assert-TemplateCheckboxContract -TemplateMarkdown $templateText -BodyMarkdown $bodyText -Heading '## Change Type')
        if (@($changeTypes | Where-Object Checked).Count -eq 0) { throw 'Change Type section must check at least one item.' }
    }

    if ('## Issue Hierarchy' -in $requiredHeadings) {
        Assert-IssueHierarchy -Markdown $bodyText
        Assert-AcceptanceIds -Markdown $bodyText
        foreach ($heading in @('## Summary', '## Shared Contracts', '## Propagation Closure', '## Composition Evidence', '## Sibling Slice Responsibility', '## Audit Focus', '## Full Gradle Skip Reason', '## Related Spec Or Plan', '## Release Note')) {
            Assert-MeaningfulSection -Markdown $bodyText -Heading $heading
        }
        Assert-Verification -TemplateMarkdown $templateText -Markdown $bodyText
        Assert-AgentReview -TemplateMarkdown $templateText -Markdown $bodyText
        if ([string]::IsNullOrWhiteSpace($FactsFile) -xor [string]::IsNullOrWhiteSpace($ChangedFilesFile)) {
            throw 'FactsFile and ChangedFilesFile must be provided together for diff-aware capability impact validation.'
        }
        $analyze = Join-Path $PSScriptRoot 'analyze.ps1'
        $impact = if ($FactsFile) {
            & $analyze -FactsFile $FactsFile -ChangedFilesFile $ChangedFilesFile | ConvertFrom-Json
        } else {
            & $analyze | ConvertFrom-Json
        }
        Assert-CapabilityImpactAlignment -Markdown $bodyText -Impact $impact
    }

    Write-Output 'OK: PR body includes required headings and capability-governance evidence.'
    exit 0
}
catch {
    [Console]::Error.WriteLine("ERROR: $($_.Exception.Message)")
    exit 1
}
