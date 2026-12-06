<#
Creates the key that signs Activity Logger release builds. Run it once, yourself, in a terminal:

    .\scripts\new-release-key.ps1

It asks for a password and writes three files to ~\.android-release (never into the project):

  activity-logger.jks                The signing key. Back it up with its password: phones only
                                     accept updates signed with the same key.
  activity-logger.properties         Where the key is and its password, for building on this PC.
  activity-logger-keystore.base64.txt  The key as text, to paste into the GitHub secret
                                     RELEASE_KEYSTORE_BASE64. Delete it once you've done that.
#>
$ErrorActionPreference = 'Stop'

$folder = Join-Path $HOME '.android-release'
$keystore = Join-Path $folder 'activity-logger.jks'
$properties = Join-Path $folder 'activity-logger.properties'
$base64 = Join-Path $folder 'activity-logger-keystore.base64.txt'
$alias = 'activity-logger'

if (Test-Path $keystore) {
    throw "$keystore already exists. Keep using it: a new key can't update apps signed with the old one."
}

$keytool = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\keytool.exe' } else { 'keytool' }
if ($env:JAVA_HOME -and -not (Test-Path $keytool)) { throw "keytool wasn't found at $keytool" }

function Read-Password([string]$prompt) {
    $secure = Read-Host -Prompt $prompt -AsSecureString
    [System.Net.NetworkCredential]::new('', $secure).Password
}

$password = Read-Password 'Password for the new signing key (at least 8 characters)'
if ($password.Length -lt 8) { throw 'The password needs at least 8 characters.' }
if ($password -ne (Read-Password 'Type it again')) { throw "The passwords don't match." }
if ($password -match '[\\\r\n]') { throw "Please use a password without backslashes or line breaks." }

New-Item -ItemType Directory -Force $folder | Out-Null

# keytool reads the password from an environment variable, so it never appears on a command line.
$env:ALOG_NEW_KEY_PASSWORD = $password
try {
    & $keytool -genkeypair -keystore $keystore -storetype PKCS12 -alias $alias `
        -keyalg RSA -keysize 4096 -validity 10000 -dname 'CN=Activity Logger' `
        -storepass:env ALOG_NEW_KEY_PASSWORD -keypass:env ALOG_NEW_KEY_PASSWORD
    if ($LASTEXITCODE -ne 0) { throw "keytool failed with exit code $LASTEXITCODE" }
}
finally {
    Remove-Item Env:\ALOG_NEW_KEY_PASSWORD
}

# Forward slashes: a backslash is an escape character in .properties files.
$storeFile = $keystore -replace '\\', '/'
@(
    "storeFile=$storeFile"
    "storePassword=$password"
    "keyAlias=$alias"
    "keyPassword=$password"
) | Set-Content -Encoding ascii $properties

[Convert]::ToBase64String([IO.File]::ReadAllBytes($keystore)) | Set-Content -Encoding ascii -NoNewline $base64

Write-Host ''
Write-Host "Created $keystore"
Write-Host ''
Write-Host 'Next:'
Write-Host '  1. Back up activity-logger.jks and its password somewhere safe (a password manager is ideal).'
Write-Host '     Without them, phones can''t install updates over the app.'
Write-Host '  2. On GitHub, open the repository''s Settings -> Secrets and variables -> Actions, and add:'
Write-Host "       RELEASE_KEYSTORE_BASE64    the contents of $base64"
Write-Host '       RELEASE_KEYSTORE_PASSWORD  the password you just typed'
Write-Host "  3. Delete $base64."
