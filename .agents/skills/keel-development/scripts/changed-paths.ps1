function Normalize-RepositoryPath {
    param([string] $Path)
    return $Path.Trim().Replace('\', '/')
}

function Get-ChangedPaths {
    [CmdletBinding(DefaultParameterSetName='File')]
    param(
        [Parameter(Mandatory, ParameterSetName='File')][string] $Path,
        [Parameter(Mandatory, ParameterSetName='Diff')][AllowEmptyCollection()][string[]] $Lines
    )
    if ($PSCmdlet.ParameterSetName -eq 'File') { $Lines = Get-Content -LiteralPath $Path -Encoding UTF8 }
    $paths = [System.Collections.Generic.List[string]]::new()

    foreach ($line in $Lines) {
        if ([string]::IsNullOrWhiteSpace($line)) { continue }
        $parts = $line -split "`t"
        if ($parts.Count -eq 1) {
            $paths.Add((Normalize-RepositoryPath -Path $parts[0]))
            continue
        }

        $status = $parts[0]
        if ($status -match '^[RC][0-9]*$' -and $parts.Count -ge 3) {
            $paths.Add((Normalize-RepositoryPath -Path $parts[1]))
            $paths.Add((Normalize-RepositoryPath -Path $parts[2]))
        } elseif ($parts.Count -ge 2) {
            $paths.Add((Normalize-RepositoryPath -Path $parts[1]))
        } else {
            throw "Malformed git diff --name-status line: $line"
        }
    }

    return @($paths | Sort-Object -Unique)
}
