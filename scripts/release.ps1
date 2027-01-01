#requires -Version 7.0
<#
.SYNOPSIS
Build a signed APK and SHA-256 file under release-out.
.PARAMETER Publish
Push main and publish a GitHub release after verifying both uploaded files.
.PARAMETER Offline
Use Gradle's dependency cache. Publishing still needs a network connection.
#>
[CmdletBinding()]
param([switch]$Publish, [switch]$Offline)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
$repo = 'Kcorena/Northstar'
$signing = Join-Path $HOME '.android/northstar-signing'
$tools = Join-Path $env:ANDROID_HOME 'build-tools/37.0.0'
$signer = Join-Path $tools 'apksigner.bat'

Push-Location (Join-Path $PSScriptRoot '..')
try {
    if ($Publish) {
        if ((git remote get-url origin) -ne "https://github.com/$repo.git" -or
            (git branch --show-current) -ne 'main' -or (git status --porcelain)) {
            throw 'Publish from a clean main branch with the canonical origin.'
        }
        $commit = git rev-parse HEAD
    }

    $flags = @('--console=plain')
    if ($Offline) { $flags += '--offline' }
    & .\gradlew.bat @flags :android-app:testDebugUnitTest :android-app:assembleRelease
    if ($LASTEXITCODE) { throw 'Gradle failed' }

    $dir = 'android-app/build/outputs/apk/release'
    $metadata = Get-Content "$dir/output-metadata.json" -Raw | ConvertFrom-Json
    $build = $metadata.elements[0]
    $version = $build.versionName
    if ($metadata.applicationId -ne 'com.kcorena.gpsjoystick' -or
        $version -notmatch '^\d+\.\d+\.\d+$' -or $metadata.elements.Count -ne 1) {
        throw 'Unexpected package or version'
    }
    $tag = "v$version"
    $notes = "docs/releases/$tag.md"
    if (!(Test-Path $notes)) { throw "Missing $notes" }
    $out = 'release-out'
    New-Item -ItemType Directory -Path $out -Force | Out-Null
    $name = "Northstar-$version-arm64.apk"
    $apk = "$out/$name"
    $secure = Get-Content "$signing/password.dpapi" | ConvertTo-SecureString
    try {
        $env:NS_STORE_PASS = [Net.NetworkCredential]::new('', $secure).Password
        & $signer sign --ks "$signing/northstar.p12" --ks-key-alias northstar --ks-pass env:NS_STORE_PASS --out $apk "$dir/$($build.outputFile)"
        if ($LASTEXITCODE) { throw 'Signing failed' }
    } finally {
        Remove-Item Env:NS_STORE_PASS -ErrorAction SilentlyContinue
        $secure.Dispose()
    }
    & $signer verify --print-certs $apk
    if ($LASTEXITCODE) { throw 'Invalid signature' }
    & "$tools/zipalign.exe" -c 4 $apk
    if ($LASTEXITCODE) { throw 'APK not aligned' }
    $digest = (Get-FileHash $apk -Algorithm SHA256).Hash.ToLowerInvariant()
    "$digest  $name" | Set-Content "$apk.sha256" -Encoding ascii
    Write-Host "$name  $digest"
    if (!$Publish) { return }

    if ((git status --porcelain) -or (git rev-parse HEAD) -ne $commit) { throw 'Source changed during build' }
    $tags = git ls-remote --tags origin "refs/tags/$tag"
    if ($tags) { throw "Tag $tag exists. Increment the version instead of overwriting." }
    git push -u origin main
    if ($LASTEXITCODE) { throw 'Push failed' }
    gh release create $tag $apk "$apk.sha256" --repo $repo --target $commit --title "Northstar $version" --notes-file $notes --draft
    if ($LASTEXITCODE) { throw 'Release draft failed' }
    $release = gh release view $tag --repo $repo --json assets,isDraft | ConvertFrom-Json
    foreach ($file in @($apk, "$apk.sha256")) {
        $asset = $release.assets | Where-Object name -eq (Split-Path $file -Leaf)
        if (!$release.isDraft -or $asset.digest -ne "sha256:$((Get-FileHash $file).Hash)") {
            throw 'Unexpected draft or upload checksum. Review draft before publishing.'
        }
    }
    gh release edit $tag --repo $repo --draft=false --latest
    if ($LASTEXITCODE) { throw 'Publish failed' }
    gh release view $tag --repo $repo --json url,isDraft,assets
} finally {
    Pop-Location
}
