# Uploads the local 7.7.7.7 release keystore & credentials to GitHub Actions Secrets via GitHub CLI (`gh`).
$ErrorActionPreference = "Stop"

$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$propsPath = Join-Path $scriptDir "keystore.properties"
$b64Path   = Join-Path $scriptDir "7777-keystore.b64.txt"

if (-not (Test-Path $propsPath) -or -not (Test-Path $b64Path)) {
    Write-Error "Missing keystore.properties or 7777-keystore.b64.txt in $scriptDir"
    exit 1
}

$props = @{}
Get-Content $propsPath | ForEach-Object {
    if ($_ -match '^([^=]+)=(.*)$') {
        $props[$matches[1].Trim()] = $matches[2].Trim()
    }
}

$b64 = (Get-Content $b64Path -Raw).Trim()

Write-Host "Uploading GitHub Actions signing secrets..."
$b64 | gh secret set KEYSTORE_BASE64
$props["storePassword"] | gh secret set KEYSTORE_PASSWORD
$props["keyAlias"] | gh secret set KEY_ALIAS
$props["keyPassword"] | gh secret set KEY_PASSWORD

Write-Host "Done! All 4 signing secrets are configured for 7.7.7.7 auto-release."

