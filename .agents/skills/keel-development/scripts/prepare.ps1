[CmdletBinding(DefaultParameterSetName='Here', SupportsShouldProcess)]
param(
    [Parameter(Mandatory, ParameterSetName='New')][string] $NewBranch,
    [Parameter(Mandatory, ParameterSetName='New')][string] $Worktree
)

$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'branch-policy.ps1')
$repo = (Resolve-Path (Join-Path $PSScriptRoot '../../../..')).Path
git -C $repo status --short --branch
if ($LASTEXITCODE) { throw "Cannot inspect $repo" }
$current = git -C $repo branch --show-current
if ($LASTEXITCODE) { throw "Cannot resolve branch in $repo" }
if ($PSCmdlet.ParameterSetName -eq 'Here') {
    if (-not $current) { throw 'Detached HEAD: use -NewBranch and -Worktree before editing.' }
    Assert-PrBranchPolicy -BaseBranch master -HeadBranch $current
    return
}

Assert-PrBranchPolicy -BaseBranch master -HeadBranch $NewBranch
$base = git -C $repo rev-parse --verify 'refs/remotes/origin/master^{commit}'
if ($LASTEXITCODE) { throw 'Cannot resolve origin/master.' }
$target = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Worktree)
if ($PSCmdlet.ShouldProcess($target, "Create $NewBranch from origin/master ($base)")) {
    git -C $repo worktree add --no-track -b $NewBranch $target $base
    if ($LASTEXITCODE) { throw "Cannot create $NewBranch at $target." }
}
