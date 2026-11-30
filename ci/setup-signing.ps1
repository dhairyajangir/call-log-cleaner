# One-time setup: creates the app's permanent signing key on this PC, stores it in the
# repository's encrypted GitHub secrets, and starts a build that publishes a signed release.
# Safe to run again: an existing key is reused, never replaced.
param(
    [string]$KeyDir = (Join-Path $HOME 'call-log-cleaner-signing'),
    [string]$Repo = 'dhairyajangir/call-log-cleaner',
    [switch]$SkipUpload
)
$ErrorActionPreference = 'Stop'

function Assert-LastCommand([string]$What) {
    if ($LASTEXITCODE -ne 0) { throw "$What failed (exit code $LASTEXITCODE)." }
}

$keystore = Join-Path $KeyDir 'release.keystore'
$passwordFile = Join-Path $KeyDir 'password.txt'

if (Test-Path $keystore) {
    if (-not (Test-Path $passwordFile)) { throw "Found $keystore but no password.txt next to it." }
    Write-Host "Reusing the existing key in $KeyDir"
} else {
    New-Item -ItemType Directory -Force $KeyDir | Out-Null
    $bytes = New-Object byte[] 24
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    $generated = [Convert]::ToBase64String($bytes) -replace '[+/=]', 'x'
    Set-Content -Path $passwordFile -Value $generated -Encoding ascii -NoNewline
    $env:SIGNING_PASSWORD = $generated
    try {
        keytool -genkeypair -keystore $keystore -storetype PKCS12 -alias calllogcleaner `
            -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=Call Log Cleaner' `
            -storepass:env SIGNING_PASSWORD
        Assert-LastCommand 'Creating the key'
    } finally {
        Remove-Item Env:SIGNING_PASSWORD
    }
    Write-Host "Created a new key in $KeyDir"
}

if ($SkipUpload) { return }

$password = (Get-Content $passwordFile -Raw).Trim()
[Convert]::ToBase64String([IO.File]::ReadAllBytes($keystore)) | gh secret set SIGNING_KEYSTORE --repo $Repo
Assert-LastCommand 'Saving the key to GitHub'
$password | gh secret set SIGNING_PASSWORD --repo $Repo
Assert-LastCommand 'Saving the password to GitHub'
gh workflow run build.yml --repo $Repo --ref main
Assert-LastCommand 'Starting the build'

Write-Host ''
Write-Host 'Done. A signed release is being built (about 10 minutes).'
Write-Host "BACK UP this folder somewhere safe: $KeyDir"
Write-Host 'If it is lost, future versions cannot update the installed app.'
