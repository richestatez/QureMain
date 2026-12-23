@echo off
setlocal
set ROOT=%~dp0
set VERSION=8.9
set GHOME=%USERPROFILE%\.gradle\sentinel\gradle-%VERSION%
if not exist "%GHOME%\bin\gradle.bat" (
  echo Downloading Gradle %VERSION%...
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference='Stop'; $d='%USERPROFILE%\.gradle\sentinel'; New-Item -ItemType Directory -Force $d ^| Out-Null; Invoke-WebRequest 'https://services.gradle.org/distributions/gradle-%VERSION%-bin.zip' -OutFile ($d+'\gradle.zip'); Expand-Archive -Force ($d+'\gradle.zip') $d; Remove-Item ($d+'\gradle.zip'); Move-Item ($d+'\gradle-%VERSION%') '%GHOME%'"
  if errorlevel 1 exit /b 1
)
call "%GHOME%\bin\gradle.bat" -p "%ROOT%" %*
