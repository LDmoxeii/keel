function Assert-PrBranchPolicy {
    param(
        [Parameter(Mandatory = $true)]
        [string] $BaseBranch,

        [Parameter(Mandatory = $true)]
        [string] $HeadBranch
    )

    if ($BaseBranch -cne "master") {
        throw "Unsupported base branch '$BaseBranch'. Allowed base: master."
    }

    if ($HeadBranch -match '[:~^?*\[\\\s]' -or $HeadBranch.StartsWith('-') -or $HeadBranch.EndsWith('.') -or $HeadBranch.Contains('..') -or $HeadBranch.Contains('@{')) {
        throw "Working branch pull requests to master must use an unqualified same-repository head branch, not '$HeadBranch'."
    }

    if ($HeadBranch -cnotmatch '^(feature|fix|docs)/[^/]+(?:/[^/]+)*$') {
        throw "Working branch pull requests to master must use a short-lived feature/*, fix/*, or docs/* head branch, not '$HeadBranch'."
    }
    git check-ref-format "refs/heads/$HeadBranch"
    if ($LASTEXITCODE -ne 0) { throw "Invalid Git branch name: $HeadBranch." }
}
