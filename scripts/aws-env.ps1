# dot-source: . .\scripts\aws-env.ps1  (loads creds from ..\.env into this session, prints nothing)
$t=Get-Content (Join-Path (Split-Path $PSScriptRoot -Parent) ".env") -Raw
$env:AWS_ACCESS_KEY_ID=([regex]'"access_key":\s*"([^"]+)"').Match($t).Groups[1].Value
$env:AWS_SECRET_ACCESS_KEY=([regex]'"secret_key":\s*"([^"]+)"').Match($t).Groups[1].Value
$env:AWS_DEFAULT_REGION="ap-northeast-1"