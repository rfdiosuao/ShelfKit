param([switch]$Release)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$b = "$env:ANDROID_HOME/build-tools/35.0.0"
$jar = "$env:ANDROID_HOME/platforms/android-35/android.jar"
function Invoke-BuildStep {
    $exe,$rest = $args
    & $exe @rest
    if ($LASTEXITCODE) { throw "$exe exited with $LASTEXITCODE" }
}
New-Item -ItemType Directory -Force out/classes,out/dex | Out-Null
$manifest = 'AndroidManifest.xml'
if ($Release) {
    if (!$env:SHELFKIT_KEYSTORE -or !$env:SHELFKIT_STORE_PASS) { throw 'Set SHELFKIT_KEYSTORE and SHELFKIT_STORE_PASS first.' }
    $key = $env:SHELFKIT_KEYSTORE
    $pass = 'env:SHELFKIT_STORE_PASS'
    $apk = 'ShelfKit.apk'
} else {
    $manifest = 'out/AndroidManifest.xml'
    (Get-Content AndroidManifest.xml -Raw -Encoding utf8).Replace('cn.shelfkit.app','cn.shelfkit.scan') | Set-Content $manifest -Encoding utf8
    $key = "$HOME/.android/debug.keystore"
    $pass = 'pass:android'
    $apk = 'ShelfKit-debug.apk'
    if (!(Test-Path $key)) {
        New-Item -ItemType Directory -Force "$HOME/.android" | Out-Null
        Invoke-BuildStep keytool -genkeypair -keystore $key -storepass android -keypass android -alias androiddebugkey -keyalg RSA -validity 10000 -dname CN=AndroidDebug
    }
}
Invoke-BuildStep "$b/aapt.exe" package -f -M $manifest -S res -A assets -I $jar -F out/base.apk
Invoke-BuildStep javac -encoding UTF-8 --release 8 -classpath $jar -d out/classes Main.java Shutter.java StarKey.java Updates.java PhotoQueue.java PhotoJobs.java
Invoke-BuildStep jar cf out/code.jar -C out/classes .
Invoke-BuildStep "$b/d8.bat" --min-api 29 --lib $jar --output out/dex out/code.jar
Push-Location out/dex
try { Invoke-BuildStep "$b/aapt.exe" add ../base.apk classes.dex } finally { Pop-Location }
Invoke-BuildStep "$b/zipalign.exe" -f 4 out/base.apk out/app.apk
Invoke-BuildStep "$b/apksigner.bat" sign --ks $key --ks-pass $pass --out $apk out/app.apk
Invoke-BuildStep "$b/apksigner.bat" verify --verbose $apk

