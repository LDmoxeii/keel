$ErrorActionPreference = 'Stop'
& '.agents/skills/keel-development/scripts/validate-local-markdown-links.ps1' -RepoRoot (Resolve-Path .).Path -Paths @('skill/keel-authoring') -Label 'Skill' | Out-Null
