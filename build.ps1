# Builds CP24Live.apk without Gradle, using a JDK and Android SDK in .tools\
$ErrorActionPreference = 'Stop'
$root  = $PSScriptRoot
$tools = Join-Path $root '.tools'
$jdk   = Get-ChildItem (Join-Path $tools 'jdk') -Directory | Select-Object -First 1
$bt    = Get-ChildItem (Join-Path $tools 'sdk\build-tools') -Directory | Select-Object -First 1
$plat  = Get-ChildItem (Join-Path $tools 'sdk\platforms') -Directory | Select-Object -First 1
$androidJar = Join-Path $plat.FullName 'android.jar'
$env:JAVA_HOME = $jdk.FullName
$env:PATH = "$($jdk.FullName)\bin;$($bt.FullName);$env:PATH"

$out = Join-Path $root 'build'
if (Test-Path $out) { Remove-Item $out -Recurse -Force }
New-Item -ItemType Directory -Force "$out\gen","$out\classes","$out\dex" | Out-Null

function Invoke-Step($exe, [string[]]$a) {
  & $exe @a
  if ($LASTEXITCODE -ne 0) { throw "$exe failed ($LASTEXITCODE)" }
}

Write-Host '1/6 Compiling resources'
Invoke-Step aapt2 @('compile','--dir',"$root\res",'-o',"$out\res.zip")
Write-Host '2/6 Linking'
Invoke-Step aapt2 @('link','-o',"$out\unsigned.apk",'-I',$androidJar,'--manifest',"$root\AndroidManifest.xml",
  '--java',"$out\gen",'--min-sdk-version','21','--target-sdk-version','34',
  '--version-code','6','--version-name','1.5','-A',"$root\assets","$out\res.zip")
Write-Host '3/6 Compiling Java'
$src = @(Get-ChildItem "$root\src","$out\gen" -Recurse -Filter *.java | ForEach-Object FullName)
Invoke-Step javac (@('-source','8','-target','8','-nowarn','-Xlint:-options','-bootclasspath',$androidJar,'-d',"$out\classes") + $src)
Write-Host '4/6 Dexing'
$classes = @(Get-ChildItem "$out\classes" -Recurse -Filter *.class | ForEach-Object FullName)
Invoke-Step d8.bat (@('--release','--min-api','21','--lib',$androidJar,'--output',"$out\dex") + $classes)

Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open("$out\unsigned.apk",'Update')
[System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,"$out\dex\classes.dex",'classes.dex') | Out-Null
$zip.Dispose()

Write-Host '5/6 Aligning'
Invoke-Step zipalign @('-f','-p','4',"$out\unsigned.apk","$out\aligned.apk")

Write-Host '6/6 Signing'
$ks = Join-Path $root 'cp24tv.keystore'
if (-not (Test-Path $ks)) {
  Invoke-Step keytool @('-genkeypair','-keystore',$ks,'-alias','cp24tv','-keyalg','RSA','-keysize','2048',
    '-validity','10000','-storepass','cp24tvpass','-keypass','cp24tvpass','-dname','CN=CP24 TV')
}
Invoke-Step apksigner.bat @('sign','--ks',$ks,'--ks-pass','pass:cp24tvpass','--key-pass','pass:cp24tvpass',
  '--out',"$root\CP24Live.apk","$out\aligned.apk")
Invoke-Step apksigner.bat @('verify',"$root\CP24Live.apk")
Write-Host "Done: $root\CP24Live.apk"
