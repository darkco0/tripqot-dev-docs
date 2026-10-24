. "$PSScriptRoot\aws-env.ps1"; Set-Location (Join-Path (Split-Path $PSScriptRoot -Parent) "app")
if((git rev-parse --abbrev-ref HEAD) -ne 'dev'){ throw "not on dev branch" }
if(git status --porcelain){ throw "working tree not clean" }
git fetch origin; git log --oneline origin/dev..dev
git push origin dev:dev   # triggers Amplify dev build (frontend + amplifyPush backend dev)