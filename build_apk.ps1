param(
    [string]$VersionName = "1.18.1-widgets",
    [int]$VersionCode = 29
)
$ErrorActionPreference = "Stop"
$root = "C:\Users\Firebat\Doubao\chats\2026-12-28\new-chat\xingyu-launcher"
$jdk = "C:\Users\Firebat\android-sdk\jdk17"
$androidJar = "C:\Users\Firebat\android-sdk\platforms\android-32\android.jar"
$buildTools = "C:\Users\Firebat\android-sdk\build-tools\34.0.0"
$javac = "$jdk\bin\javac.exe"
$java = "$jdk\bin\java.exe"

# 0. 版本号
$yml = Join-Path $root "decomp\apktool.yml"
$y = Get-Content $yml -Raw
$y = [regex]::Replace($y, 'versionCode:\s*\d+', "versionCode: $VersionCode")
$y = [regex]::Replace($y, 'versionName:.*', "versionName: $VersionName")
Set-Content -Path $yml -Value $y -Encoding UTF8

# 1. 编译 stub
$stubSrc = Get-ChildItem (Join-Path $root "stubs") -Recurse -Filter *.java | ForEach-Object { $_.FullName }
& $javac -nowarn -encoding UTF-8 -source 8 -target 8 -bootclasspath $androidJar -d (Join-Path $root "build\stubcp") @stubSrc
if ($LASTEXITCODE -ne 0) { throw "stub javac failed" }
Push-Location (Join-Path $root "build\stubcp")
& "$jdk\bin\jar.exe" cf (Join-Path $root "build\stubs.jar") *
Pop-Location

# 2. 编译主源码
$mainSrc = Get-ChildItem (Join-Path $root "newsrc") -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$classes = Join-Path $root "build\classes"
Remove-Item $classes -Recurse -Force -ErrorAction SilentlyContinue
$shzCp = ($root + "\build\libs\x\api-13.1.5-classes.jar;" + $root + "\build\libs\x\shared-13.1.5-classes.jar;" + $root + "\build\libs\x\provider-13.1.5-classes.jar")
& $javac -nowarn -encoding UTF-8 -source 8 -target 8 -bootclasspath $androidJar -classpath ("$root\build\stubcp;$shzCp") -d $classes @mainSrc
if ($LASTEXITCODE -ne 0) { throw "main javac failed" }

# 3. d8
$dexInputs = Join-Path $root "build\dex_inputs.txt"
Get-ChildItem $classes -Recurse -Filter *.class | ForEach-Object { $_.FullName } | Set-Content $dexInputs -Encoding ASCII
$dexOut = Join-Path $root "build\dex"
Remove-Item $dexOut -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Path $dexOut | Out-Null
Push-Location $buildTools
& "$buildTools\d8.bat" --release --min-api 30 --lib $androidJar --lib (Join-Path $root "build\stubs.jar") --output $dexOut "@$dexInputs"
Pop-Location
Copy-Item (Join-Path $dexOut "classes.dex") (Join-Path $root "build\classes2.dex") -Force

# 3b. Shizuku 官方库单独打成额外 dex
$shzOut = Join-Path $root "build\dexshz"
Remove-Item $shzOut -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Path $shzOut -Force | Out-Null
Push-Location $buildTools
& "$buildTools\d8.bat" --release --min-api 30 --lib $androidJar --output $shzOut `
    (Join-Path $root "build\libs\x\api-13.1.5-classes.jar") `
    (Join-Path $root "build\libs\x\shared-13.1.5-classes.jar") `
    (Join-Path $root "build\libs\x\provider-13.1.5-classes.jar")
Pop-Location
if ($LASTEXITCODE -ne 0) { throw "shizuku dex failed" }

# 4. apktool b
& $java -jar (Join-Path $root "tools\apktool.jar") b (Join-Path $root "decomp") -o (Join-Path $root "build\out-unsigned.apk")
Copy-Item (Join-Path $root "build\out-unsigned.apk") (Join-Path $root "build\out-with-dex.apk") -Force

# 5. 注入 classes2.dex
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open((Join-Path $root "build\out-with-dex.apk"), "Update")
$old = $zip.Entries | Where-Object { $_.FullName -eq "classes2.dex" }
if ($old) { $old.Delete() }
[System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, (Join-Path $root "build\classes2.dex"), "classes2.dex", "Optimal") | Out-Null
# 3b 的 Shizuku dex 依次注入 classes3.dex / classes4.dex
$shzDex = Get-ChildItem (Join-Path $root "build\dexshz") -Filter "classes*.dex" | Sort-Object Name
$dexNo = 3
foreach ($d in $shzDex) {
    $name = "classes$dexNo.dex"
    $prev = $zip.Entries | Where-Object { $_.FullName -eq $name }
    if ($prev) { $prev.Delete() }
    [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, $d.FullName, $name, "Optimal") | Out-Null
    $dexNo++
}
$zip.Dispose()

# 6. zipalign + sign
& "$buildTools\zipalign.exe" -f 4 (Join-Path $root "build\out-with-dex.apk") (Join-Path $root "build\aligned.apk")
$apk = Join-Path $root ("build\XingyuLauncher-{0}.apk" -f $VersionName)
& "$buildTools\apksigner.bat" sign --ks (Join-Path $root "sign\xingyu.keystore") --ks-pass pass:$env:XINGYU_KS_PASS --key-pass pass:$env:XINGYU_KS_PASS --ks-key-alias xingyu --out $apk (Join-Path $root "build\aligned.apk")
"signed: $apk ({0} bytes)" -f (Get-Item $apk).Length
