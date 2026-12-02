# Reference build script (PowerShell). Review and adapt paths before use.
# Requires: Android SDK build-tools + platform android.jar, JDK (javac), zipalign, apksigner.

$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$ANDROID_SDK = if ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } elseif ($env:LOCALAPPDATA) { "$env:LOCALAPPDATA\Android\Sdk" } else { "" }
$BUILD_TOOLS = "$ANDROID_SDK\build-tools\35.0.0"
$PLATFORM = "$ANDROID_SDK\platforms\android-35\android.jar"
$AAPT2 = "$BUILD_TOOLS\aapt2.exe"
$ZIPALIGN = "$BUILD_TOOLS\zipalign.exe"
$APKSIGNER = "$BUILD_TOOLS\apksigner.bat"
$D8 = "$BUILD_TOOLS\d8.bat"

# Provide your own debug/release keystore
$KEYSTORE = "$root\debug.keystore"
$KS_ALIAS = "androiddebugkey"
$KS_PASS = "android"
$KEY_PASS = "android"

$src = "$root\app\src\main"
$build = "$root\app\build"
$gen = "$build\gen"
$out = "$root\nav-gesture-fix.apk"

Remove-Item $build -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $build, $gen, "$build\classes", "$build\dex", "$build\res-compiled" | Out-Null

& $AAPT2 compile --dir "$src\res" -o "$build\res-compiled\res.zip"
& $AAPT2 link -I $PLATFORM --manifest "$src\AndroidManifest.xml" -R "$build\res-compiled\res.zip" --auto-add-overlay --java $gen -o "$build\base.apk"

$sources = @(Get-ChildItem "$src\java" -Recurse -Filter *.java | ForEach-Object FullName)
$sources += @(Get-ChildItem $gen -Recurse -Filter *.java -ErrorAction SilentlyContinue | ForEach-Object FullName)
javac -source 8 -target 8 -Xlint:-options -bootclasspath $PLATFORM -classpath $PLATFORM -d "$build\classes" @sources
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

$classes = @(Get-ChildItem "$build\classes" -Recurse -Filter *.class | ForEach-Object FullName)
& $D8 --lib $PLATFORM --min-api 29 --output "$build\dex" @classes
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Copy-Item "$build\base.apk" "$build\unsigned.apk" -Force
Add-Type -AssemblyName System.IO.Compression.FileSystem
$apk = [System.IO.Compression.ZipFile]::Open("$build\unsigned.apk", 'Update')
try {
  $entry = $apk.GetEntry('classes.dex')
  if ($entry) { $entry.Delete() }
  [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($apk, "$build\dex\classes.dex", 'classes.dex') | Out-Null
} finally { $apk.Dispose() }

& $ZIPALIGN -f -p 4 "$build\unsigned.apk" "$build\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

if (!(Test-Path $KEYSTORE)) {
  Write-Warning "Keystore not found at $KEYSTORE. Create one with keytool, then re-run sign."
  Write-Host "Unsigned aligned APK: $build\aligned.apk"
  exit 0
}

& $APKSIGNER sign --ks $KEYSTORE --ks-key-alias $KS_ALIAS --ks-pass pass:$KS_PASS --key-pass pass:$KEY_PASS --out $out "$build\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }
& $APKSIGNER verify $out
Write-Host "BUILT: $out"
