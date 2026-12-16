. (Join-Path $PSScriptRoot 'changed-paths.ps1')

function Convert-GlobToRegex {
    param([string] $Pattern)
    $builder = [System.Text.StringBuilder]::new('^')
    for ($index = 0; $index -lt $Pattern.Length; $index++) {
        $character = $Pattern[$index]
        if ($character -eq '*') {
            if ($index + 1 -lt $Pattern.Length -and $Pattern[$index + 1] -eq '*') {
                [void]$builder.Append('.*')
                $index++
            } else {
                [void]$builder.Append('[^/]*')
            }
        } elseif ($character -eq '?') {
            [void]$builder.Append('[^/]')
        } else {
            [void]$builder.Append([regex]::Escape([string]$character))
        }
    }
    [void]$builder.Append('$')
    return $builder.ToString()
}

function Resolve-ChangedContractSeeds {
    param([string[]] $ChangedPaths, [object[]] $PathRules)
    $seeds = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::Ordinal)
    $matched = @{}
    $rules = foreach ($rule in $PathRules) {
        [pscustomobject]@{ Rule = $rule; Pattern = Convert-GlobToRegex $rule.pattern }
    }
    foreach ($path in $ChangedPaths) {
        foreach ($entry in $rules) {
            if ($path -match $entry.Pattern) {
                $rule = $entry.Rule
                $ruleSeeds = @($rule.seedNodes)
                foreach ($seed in $ruleSeeds) { [void]$seeds.Add([string]$seed) }
                $matched[$path] = [pscustomobject]@{
                    Pattern = $rule.pattern
                    Seeds = $ruleSeeds
                    Classification = $rule.classification
                    Topic = $rule.topic
                }
                break
            }
        }
    }
    return [pscustomobject]@{ SeedNodes = @($seeds | Sort-Object); MatchedPaths = $matched }
}

function Get-KeelImpact {
    param([string[]] $ChangedPaths, [object] $Facts)
    if ($Facts.schema -ne 'keel.capability-contract-facts.v3') { throw "Capability impact alignment requires facts schema keel.capability-contract-facts.v3; got $($Facts.schema)." }
    if ([string]$Facts.pathMatchPolicy -ne 'first_match') { throw "Unsupported capability path match policy: $($Facts.pathMatchPolicy)" }
    $resolved = Resolve-ChangedContractSeeds -ChangedPaths $ChangedPaths -PathRules @($Facts.pathRules)
    $unclassified = @($ChangedPaths | Where-Object {
        $_ -match '(^|/)src/main/' -and -not $resolved.MatchedPaths.ContainsKey($_)
    })
    if ($unclassified.Count) { throw "Unclassified production paths: $($unclassified -join ', ')" }
    $names = @{}
    foreach ($surface in $Facts.surfaces) { $names[$surface.nodeId] = $surface.name }

    # 只在单一来源内去重。消费者自身也有差异时，仍保留其他来源到它的核查。
    $sources = @{}
    $tests = @()
    foreach ($entry in $resolved.MatchedPaths.GetEnumerator()) {
        $match = $entry.Value
        if ($match.Classification -eq 'support' -and $entry.Key.Contains('/src/test/')) {
            $tests += $entry.Key
        }
        foreach ($seed in $match.Seeds) {
            $source = $names[$seed]
            if ($match.Topic) { $source += '/' + $match.Topic }
            $sources[$source] = $seed
        }
    }
    $relations = foreach ($source in ($sources.Keys | Sort-Object)) {
        $seed = $sources[$source]
        $targets = $Facts.propagationClosure.$seed
        $consumers = @($targets | Where-Object { $_ -in $names.Keys } | ForEach-Object { $names[$_] } | Sort-Object)
        if ($consumers.Count) {
            [pscustomobject]@{ Source = $source; Consumers = $consumers }
        }
    }
    [pscustomobject]@{
        Direct = $resolved.SeedNodes
        Responsibilities = @($resolved.SeedNodes | ForEach-Object { $names[$_] } | Sort-Object)
        Relations = @($relations)
        Tests = @($tests | Sort-Object)
        Matched = $resolved.MatchedPaths
    }
}
