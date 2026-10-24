. "$PSScriptRoot\aws-env.ps1"; Set-Location (Join-Path (Split-Path $PSScriptRoot -Parent) "app")
if((git rev-parse --abbrev-ref HEAD) -ne 'prod'){ throw "not on prod branch" }
if(git status --porcelain){ throw "working tree not clean" }
git fetch origin; Write-Host "Commits to PRODUCTION (main / app.tripqot.com):" -ForegroundColor Red; git log --oneline origin/main..prod
Write-Host "Check amplify/ env params are prod (see DEV_PROD_DIFF.md)." -ForegroundColor Yellow
if((Read-Host "Type DEPLOY PROD to continue") -ne 'DEPLOY PROD'){ Write-Host "aborted"; exit 1 }
git push origin prod:main