$ErrorActionPreference="Stop"
$tools=Join-Path $env:ANDROID_HOME "build-tools/34.0.0"
$platform=Join-Path $env:ANDROID_HOME "platforms/android-36/android.jar"
$out=Join-Path $PSScriptRoot "build"
New-Item -ItemType Directory -Force -Path $out | Out-Null
Push-Location $out
try {
    & "$tools/aapt2.exe" compile --dir ../res -o res.zip
    & "$tools/aapt2.exe" link -I $platform --manifest ../AndroidManifest.xml --java . -o Probe.apk res.zip
    javac -source 8 -target 8 -classpath $platform -d . ../Probe.java ../ProbeScreen.java ../IconCompat.java ../DefaultLifecycleObserver.java dev/aasm/fixture/R.java
    jar cf fixture.jar dev androidx
    & "$tools/d8.bat" --lib $platform --min-api 29 fixture.jar
    jar uf Probe.apk classes.dex
    if($LASTEXITCODE -ne 0){throw "Fixture build failed"}
} finally { Pop-Location }
