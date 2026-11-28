[CmdletBinding()]
param(
    [string]$SdkRoot,
    [string]$JdkRoot,
    [string]$WorkRoot,
    [string]$OutputPath = (Join-Path $PSScriptRoot '水波壁纸.apk')
)

$ErrorActionPreference = 'Stop'
$codexData = 'D:/CodexData'
$config = Join-Path $codexData 'environment.json'
if (Test-Path -LiteralPath $config) {
    $settings = Get-Content -LiteralPath $config -Raw | ConvertFrom-Json
    foreach ($item in $settings.PSObject.Properties) {
        [Environment]::SetEnvironmentVariable($item.Name, [string]$item.Value, 'Process')
    }
    $env:TEMP = $env:TMP = Join-Path $codexData 'temp'
}

if (-not $SdkRoot) {
    $SdkRoot = $env:ANDROID_HOME
}
if (-not $SdkRoot) {
    $SdkRoot = $env:ANDROID_SDK_ROOT
}
if (-not $SdkRoot) {
    $SdkRoot = Join-Path $codexData 'android-sdk'
}
if (-not $JdkRoot) {
    $JdkRoot = $env:JAVA_HOME
}
if (-not $JdkRoot) {
    $JdkRoot = (Get-ChildItem -Path "$SdkRoot/jdk/*/bin/javac.exe" -ErrorAction SilentlyContinue |
        Select-Object -First 1).Directory.Parent.FullName
}
if (-not $WorkRoot) {
    $WorkRoot = Join-Path $env:TEMP 'ripple-wallpaper-build'
}

$javaBin = Join-Path $JdkRoot 'bin'
$buildTools = (Get-ChildItem -Path "$SdkRoot/build-tools/*/aapt2.exe" |
    Sort-Object FullName -Descending | Select-Object -First 1).Directory.FullName
$platform = (Get-ChildItem -Path "$SdkRoot/platforms/android-35*/android.jar" |
    Select-Object -First 1).FullName
if (-not $buildTools -or -not $platform -or -not (Test-Path -LiteralPath (Join-Path $javaBin 'javac.exe'))) {
    throw 'Install JDK 17, Android SDK Platform 35, and Build Tools 35.0.1 before building.'
}
$env:JAVA_HOME = $JdkRoot

function Invoke-BuildTool {
    param([string]$Executable, [string[]]$Arguments)
    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "$(Split-Path -Leaf $Executable) exited with code $LASTEXITCODE"
    }
}

$project = New-Item -ItemType Directory -Force -Path $WorkRoot
foreach ($part in 'res','src','AndroidManifest.xml') {
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot $part) -Destination $project.FullName -Recurse -Force
}
$build = New-Item -ItemType Directory -Force -Path (Join-Path $project.FullName 'build')
$javaOut = New-Item -ItemType Directory -Force -Path (Join-Path $build.FullName 'classes')
$dexOut = New-Item -ItemType Directory -Force -Path (Join-Path $build.FullName 'dex')
$resources = Join-Path $build.FullName 'compiled-res.zip'
$unsigned = Join-Path $build.FullName 'unsigned.apk'
$aligned = Join-Path $build.FullName 'aligned.apk'
$signed = Join-Path $build.FullName 'ripple-wallpaper.apk'
$aapt = Join-Path $buildTools 'aapt2.exe'
$keepRules = Join-Path $build.FullName 'manifest-keep.pro'
$mapping = Join-Path $build.FullName 'mapping.txt'
$r8 = Join-Path $buildTools 'lib/d8.jar'

Invoke-BuildTool $aapt @('compile','--dir',(Join-Path $project.FullName 'res'),'-o',$resources)
Invoke-BuildTool $aapt @('link','-o',$unsigned,'--manifest',(Join-Path $project.FullName 'AndroidManifest.xml'),'-I',$platform,'--proguard',$keepRules,$resources)
Get-ChildItem -LiteralPath $javaOut.FullName -Filter '*.class' -File -Recurse | Remove-Item -Force
$sources = @(Get-ChildItem -LiteralPath (Join-Path $project.FullName 'src') -Filter '*.java' | Select-Object -ExpandProperty FullName)
Invoke-BuildTool (Join-Path $javaBin 'javac.exe') (@('-encoding','UTF-8','--release','17','-classpath',$platform,'-d',$javaOut.FullName) + $sources)
$classes = @(Get-ChildItem -LiteralPath $javaOut.FullName -Filter '*.class' -Recurse | Select-Object -ExpandProperty FullName)
Invoke-BuildTool (Join-Path $javaBin 'java.exe') (@('-cp',$r8,'com.android.tools.r8.R8',
    '--release','--min-api','33','--lib',$platform,'--pg-conf',$keepRules,
    '--pg-map-output',$mapping,'--output',$dexOut.FullName) + $classes)
Invoke-BuildTool (Join-Path $javaBin 'jar.exe') @('uf',$unsigned,'-C',$dexOut.FullName,'classes.dex')
Invoke-BuildTool (Join-Path $buildTools 'zipalign.exe') @('-f','4',$unsigned,$aligned)

$keystore = Join-Path $project.FullName 'wallpaper-local-debug.jks'
if (-not (Test-Path -LiteralPath $keystore)) {
    Invoke-BuildTool (Join-Path $javaBin 'keytool.exe') @('-genkeypair','-keystore',$keystore,
        '-alias','wallpaper-local-debug','-storepass','android','-keypass','android',
        '-keyalg','RSA','-keysize','2048','-validity','3650','-dname','CN=Local Wallpaper Test')
}
Invoke-BuildTool (Join-Path $buildTools 'apksigner.bat') @('sign','--ks',$keystore,
        '--ks-pass','pass:android','--v1-signing-enabled','false','--v4-signing-enabled','false',
    '--out',$signed,$aligned)
Invoke-BuildTool (Join-Path $buildTools 'apksigner.bat') @('verify','--verbose',$signed)
$deliverable = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputPath)
Copy-Item -LiteralPath $signed -Destination $deliverable -Force
Get-Item -LiteralPath $deliverable | Select-Object FullName,Length
