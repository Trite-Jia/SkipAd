$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')
$apkDir = 'app/build/outputs/apk/release'
$metadata = Get-Content "$apkDir/output-metadata.json" -Raw | ConvertFrom-Json
if ($metadata.applicationId -ne 'io.github.tritejia.skipad' -or $metadata.elements.Count -ne 1) {
    throw 'Unexpected release metadata'
}
$release = $metadata.elements[0]
$apk = Join-Path $apkDir $release.outputFile
$sdk = $env:ANDROID_HOME
if (!$sdk) { $sdk = "$HOME/AppData/Local/Android/Sdk" }
$signer = Get-ChildItem "$sdk/build-tools/*/apksigner.bat" | Sort-Object FullName -Descending | Select-Object -First 1
if (!$signer) { throw 'Set ANDROID_HOME to your SDK path' }
& $signer.FullName verify --verbose --print-certs $apk
if ($LASTEXITCODE -ne 0) { throw 'Signature verification failed' }
New-Item -ItemType Directory -Force downloads | Out-Null
Copy-Item -LiteralPath $apk -Destination 'downloads/SkipAd.apk'
[ordered]@{
    versionCode = $release.versionCode
    versionName = $release.versionName
    sha256 = (Get-FileHash $apk -Algorithm SHA256).Hash.ToLowerInvariant()
} | ConvertTo-Json | Set-Content -Encoding ascii 'downloads/latest.json'
Get-Content 'downloads/latest.json'
