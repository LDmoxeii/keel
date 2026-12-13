$ErrorActionPreference = 'Stop'
$root = 'skill/keel-authoring'
$allowed = @('SKILL.md','routing.yaml','references/ownership-boundaries.md','references/runtime-analysis-boundaries.md','references/tactical-carriers.md')
$actual = @(Get-ChildItem -LiteralPath $root -Recurse -File | ForEach-Object { [IO.Path]::GetRelativePath((Resolve-Path $root), $_.FullName).Replace('\','/') })
$unexpected = @($actual | Where-Object { $_ -notin $allowed })
$missing = @($allowed | Where-Object { -not (Test-Path -LiteralPath (Join-Path $root $_) -PathType Leaf) })
if ($unexpected -or $missing) { throw "Thin skill structure mismatch. unexpected=$($unexpected -join ',') missing=$($missing -join ',')" }
$routing = Get-Content -LiteralPath "$root/routing.yaml" -Raw
$ids = @([regex]::Matches($routing, '(?m)^  - id: (\S+)\r?$') | ForEach-Object { $_.Groups[1].Value })
$expected = @('inspect-project','select-carrier-input','plan-generate','implement-owned-logic','inspect-analysis','verify-diagnose')
$actualRouteIds = (($ids | Sort-Object) -join ',')
$expectedRouteIds = (($expected | Sort-Object) -join ',')
if ($actualRouteIds -ne $expectedRouteIds) { throw "Unexpected route ids: $($ids -join ',')" }
if (($ids | Sort-Object -Unique).Count -ne $ids.Count) { throw 'Duplicate route id.' }
foreach ($forbidden in @('route_first:','then_chain:','workflow:','rollback_targets:','specialist_handoffs:','verification_mode:')) { if ($routing.Contains($forbidden)) { throw "Forbidden orchestration field: $forbidden" } }
$factsFile = $env:KEEL_CAPABILITY_CONTRACT_FACTS
if ([string]::IsNullOrWhiteSpace($factsFile) -or -not (Test-Path -LiteralPath $factsFile -PathType Leaf)) {
  throw 'KEEL_CAPABILITY_CONTRACT_FACTS must point to code-derived capability facts.'
}
$facts = Get-Content -LiteralPath $factsFile -Raw -Encoding UTF8 | ConvertFrom-Json
$sections = @($facts.agentSections | ForEach-Object id)
# 同一个分区也可能被其他路由使用。只检查全局并集，发现不了更新路径丢失归属指引。
foreach ($block in ($routing -split '(?m)^  - id: ' | Select-Object -Skip 1)) {
  $id = ($block -split '\r?\n', 2)[0]
  if ($block -cnotmatch '(?m)^    agent_sections: \[([^\]]+)\]\r?$') { throw "$id 缺少快照分区" }
  $selected = $Matches[1].Split(',').Trim()
  foreach ($section in $selected) {
    if ($section -cnotin $sections) { throw "Unknown Agent API section: $section ($id)" }
  }
  if ($block -cnotmatch '(?m)^    required_reads: \[([^\]]*)\]\r?$') { throw "$id 缺少阅读入口" }
  $reads = @($Matches[1].Split(',').Trim() | Where-Object { $_ })
  foreach ($read in $reads) {
    if ($read -cnotin $allowed) { throw "Missing required read: $read ($id)" }
  }
  if ($id -eq 'plan-generate' -and ('ownership' -cnotin $selected -or 'references/ownership-boundaries.md' -cnotin $reads)) {
    throw 'plan-generate 必须能读取当前工程的源码归属和更新冲突处理指引'
  }
}
