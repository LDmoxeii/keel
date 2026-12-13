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
                $matched[$path] = [pscustomobject]@{ Pattern = [string]$rule.pattern; Seeds = $ruleSeeds; Classification = [string]$rule.classification }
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
    $seeds = @($resolved.SeedNodes)
    $impacted = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::Ordinal)
    foreach ($seed in $seeds) {
        [void]$impacted.Add($seed)
        $closureProperty = $Facts.propagationClosure.PSObject.Properties[$seed]
        if ($null -ne $closureProperty) {
            foreach ($target in @($closureProperty.Value)) { [void]$impacted.Add([string]$target) }
        }
    }

    $unclassified = @($ChangedPaths | Where-Object {
        $_ -match '/src/main/' -and -not $resolved.MatchedPaths.ContainsKey($_)
    })
    if ($unclassified.Count) { throw "Unclassified production paths: $($unclassified -join ', ')" }
    [pscustomobject]@{
        Direct = $seeds
        Review = @($Facts.surfaces.nodeId | Where-Object { $impacted.Contains($_) -and $_ -notin $seeds } | Sort-Object)
        Matched = $resolved.MatchedPaths
    }
}
