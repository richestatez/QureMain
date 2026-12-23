$ErrorActionPreference = 'Stop'
# Official Google Android Command-line Tools for Windows, version 15859902.
$SdkRoot = if ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } elseif ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$env:ANDROID_SDK_ROOT = $SdkRoot
$env:ANDROID_HOME = $SdkRoot
$ToolsDir = Join-Path $SdkRoot 'cmdline-tools\latest'
if (-not (Test-Path (Join-Path $ToolsDir 'bin\sdkmanager.bat'))) {
    New-Item -ItemType Directory -Force -Path (Join-Path $SdkRoot 'cmdline-tools') | Out-Null
    $Zip = Join-Path $env:TEMP 'android-commandlinetools.zip'
    $Url = 'https://dl.google.com/android/repository/commandlinetools-win-15859902_latest.zip'
    Invoke-WebRequest -Uri $Url -OutFile $Zip
    $Expected = '90ae805d20434428bffcb699c290860f19bb5f66a67e6b330067e3de801fb04a'
    $Actual = (Get-FileHash -Path $Zip -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($Actual -ne $Expected) { throw 'Android Command-line Tools checksum mismatch; refusing installation.' }
    $Extract = Join-Path $env:TEMP 'android-commandlinetools-extract'
    Remove-Item $Extract -Recurse -Force -ErrorAction SilentlyContinue
    Expand-Archive -Path $Zip -DestinationPath $Extract -Force
    Remove-Item $ToolsDir -Recurse -Force -ErrorAction SilentlyContinue
    Move-Item (Join-Path $Extract 'cmdline-tools') $ToolsDir
}
$SdkManager = Join-Path $ToolsDir 'bin\sdkmanager.bat'
& $SdkManager --sdk_root=$SdkRoot --licenses
& $SdkManager --sdk_root=$SdkRoot 'platform-tools' 'platforms;android-35' 'build-tools;35.0.0'
$UserPath = [Environment]::GetEnvironmentVariable('Path', 'User')
$Additions = @((Join-Path $SdkRoot 'cmdline-tools\latest\bin'), (Join-Path $SdkRoot 'platform-tools'))
foreach ($Entry in $Additions) { if (($UserPath -split ';') -notcontains $Entry) { $UserPath = "$UserPath;$Entry" } }
[Environment]::SetEnvironmentVariable('ANDROID_SDK_ROOT', $SdkRoot, 'User')
[Environment]::SetEnvironmentVariable('ANDROID_HOME', $SdkRoot, 'User')
[Environment]::SetEnvironmentVariable('Path', $UserPath, 'User')
$env:Path = "$($Additions -join ';');$env:Path"
Write-Host "Android SDK installed at $SdkRoot. ANDROID_SDK_ROOT and user PATH saved; open a new terminal."
