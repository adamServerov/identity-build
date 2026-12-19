@echo off
setlocal DisableDelayedExpansion
cd /d "%~dp0"
set "OUT=Sobran-Ultra-1.0.1-beta.apk"
if exist "%OUT%" (echo Output already exists & pause & exit /b 1)
if exist "%ProgramFiles%\Android\Android Studio\jbr\bin\java.exe" set "PATH=%ProgramFiles%\Android\Android Studio\jbr\bin;%PATH%"
java -version || goto fail
echo Drag your original sobran-release.jks here, then press Enter.
set /p "KS=Keystore path: "
set "KS=%KS:"=%"
if not exist "%KS%" goto fail
echo Enter the release password at the prompt. It will stay on this computer.
java -jar apksigner.jar sign --ks "%KS%" --ks-key-alias sobran --v4-signing-enabled false --out check.tmp unsigned.apk || goto fail
java -jar apksigner.jar verify --print-certs check.tmp > check.txt || goto fail
set /p "HASH="<cert.txt
if not defined HASH goto fail
findstr /i /x /c:"Signer #1 certificate SHA-256 digest: %HASH%" check.txt || goto fail
ren check.tmp "%OUT%" || goto fail
echo Verified. Upload %OUT% to RuStore beta testing.
pause
exit /b 0
:fail
echo Signing failed or release certificate mismatch. Do not upload.
pause
exit /b 1