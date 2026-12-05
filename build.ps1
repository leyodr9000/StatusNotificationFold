param(
    [string]$Sdk = $env:ANDROID_HOME,
    [string]$ApiJar
)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
if (-not $Sdk) { $Sdk = Join-Path $env:LOCALAPPDATA 'Android/Sdk' }
$android = Join-Path $Sdk 'platforms/android-37.0/android.jar'
$tools = Join-Path $Sdk 'build-tools/37.0.0'
if (-not $ApiJar) {
    $ApiJar = Get-ChildItem (Join-Path $env:USERPROFILE '.gradle/caches') -Recurse -File -Filter 'api-102.0.0-api.jar' |
        Select-Object -First 1 -ExpandProperty FullName
}
if (-not $ApiJar) { throw 'Pass -ApiJar with libxposed API 102 classes.' }
$jdk = Join-Path $env:JAVA_HOME 'bin'
$build = Join-Path $PSScriptRoot 'build'
$classes = Join-Path $build 'classes'
$testClasses = Join-Path $build 'test-classes'
New-Item -ItemType Directory -Force -Path $classes, $testClasses | Out-Null

$sources = @(Get-ChildItem (Join-Path $PSScriptRoot 'src') -Recurse -Filter '*.java' | ForEach-Object FullName)
$keySource = Join-Path $PSScriptRoot 'src/dev/pixelos/statusfold/ChannelKey.java'
$keyTest = Join-Path $PSScriptRoot 'test/dev/pixelos/statusfold/ChannelKeyTest.java'
& (Join-Path $jdk 'javac.exe') --release 17 -d $testClasses $keySource $keyTest
& (Join-Path $jdk 'java.exe') -cp $testClasses dev.pixelos.statusfold.ChannelKeyTest
& (Join-Path $jdk 'javac.exe') --release 17 -encoding UTF-8 -cp "$android;$ApiJar" -d $classes $sources

$dex = Join-Path $build 'dex'
New-Item -ItemType Directory -Force -Path $dex | Out-Null
$compiled = @(Get-ChildItem $classes -Recurse -Filter '*.class' | ForEach-Object FullName)
& (Join-Path $tools 'd8.bat') --min-api 36 --lib $android --classpath $ApiJar --output $dex $compiled
$unsigned = Join-Path $build 'status-notification-fold-unsigned.apk'
$aapt = Join-Path $tools 'aapt2.exe'
$resources = Join-Path $build 'compiled-resources.zip'
& $aapt compile --dir (Join-Path $PSScriptRoot 'res') -o $resources
& $aapt link -I $android --manifest (Join-Path $PSScriptRoot 'AndroidManifest.xml') -o $unsigned -R $resources

Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [IO.Compression.ZipFile]::Open($unsigned, [IO.Compression.ZipArchiveMode]::Update)
try {
    [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive, (Join-Path $dex 'classes.dex'), 'classes.dex') | Out-Null
    foreach ($entry in 'module.prop', 'java_init.list', 'scope.list') {
        $name = "META-INF/xposed/$entry"
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive, (Join-Path $PSScriptRoot "resources/$name"), $name) | Out-Null
    }
    $license = 'META-INF/LICENSE-MATERIAL-SYMBOLS'
    [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive, (Join-Path $PSScriptRoot "resources/$license"), $license) | Out-Null
} finally {
    $archive.Dispose()
}

$aligned = Join-Path $build 'status-notification-fold-aligned.apk'
& (Join-Path $tools 'zipalign.exe') -f -P 16 4 $unsigned $aligned
$key = Join-Path $build 'status-notification-fold-local.p12'
if (-not (Test-Path -LiteralPath $key)) {
    & (Join-Path $jdk 'keytool.exe') -genkeypair -keystore $key -storetype PKCS12 -storepass android `
        -alias statusfold -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=PixelOS Status Notification Fold'
}
$apk = Join-Path $build 'StatusNotificationFold.apk'
$signer = Join-Path $tools 'apksigner.bat'
& $signer sign --ks $key --ks-key-alias statusfold --ks-pass pass:android --out $apk $aligned
& $signer verify --verbose $apk
Get-Item -LiteralPath $apk
