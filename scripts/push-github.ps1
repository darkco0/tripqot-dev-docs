. "$PSScriptRoot\gh-env.ps1"; Set-Location (Join-Path (Split-Path $PSScriptRoot -Parent) "app")
$hp='!f(){ test "$1" = get && echo username=x-access-token && echo "password=$GH_TOKEN"; }; f'
git -c credential.https://github.com.helper= -c "credential.https://github.com.helper=$hp" push github dev prod