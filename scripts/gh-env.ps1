# dot-source: loads GitHub token from ..\.env into $env:GH_TOKEN (prints nothing)
$t=Get-Content (Join-Path (Split-Path $PSScriptRoot -Parent) ".env") -Raw
$env:GH_TOKEN=([regex]'(github_pat_[A-Za-z0-9_]+|gh[pousr]_[A-Za-z0-9]+)').Match($t).Groups[1].Value