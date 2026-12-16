[CmdletBinding()]
param(
    [Parameter(Mandatory)][string] $FactsFile,
    [string] $Lean = 'lean'
)

$ErrorActionPreference = 'Stop'
# 两个反例都应使 Lean 返回非零退出码。
$PSNativeCommandUseErrorActionPreference = $false
$proof = Join-Path $PSScriptRoot '../proofs/Impact.lean'
& $Lean --run $proof $FactsFile
if ($LASTEXITCODE) { throw 'Lean did not certify the exported impact graph' }

# 反例必须是语法有效的报告，不能用文件缺失造成的失败冒充校验生效。
$bad = [IO.Path]::GetTempFileName()
try {
    $facts = Get-Content -LiteralPath $FactsFile -Raw | ConvertFrom-Json -AsHashtable
    $seed = 'surface.regeneration'
    $targets = $facts.propagationClosure[$seed]
    foreach ($case in 'missing','extra') {
        $facts.propagationClosure[$seed] = if ($case -eq 'missing') {
            @($targets | Where-Object { $_ -ne 'tooling.cli' })
        } else {
            @($targets) + 'projection.unreachable-fixture'
        }
        $facts | ConvertTo-Json -Depth 70 | Set-Content -LiteralPath $bad -Encoding utf8NoBOM
        $report = & $Lean --run $proof $bad 2>&1
        if ($LASTEXITCODE -eq 0 -or "$report" -notlike "*inexact propagation closure: $seed*") {
            throw "Unexpected Lean result for $case targets: $report"
        }
    }
} finally {
    Remove-Item -LiteralPath $bad
}
Write-Host 'OK: omissions and spurious targets both rejected.'
exit 0
