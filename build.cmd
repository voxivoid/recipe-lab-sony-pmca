@echo off
setlocal
cd /d %~dp0
REM ---- toolchain locations (override via environment) ----
if "%JAVA_HOME%"=="" set JAVA_HOME=C:\Users\%USERNAME%\.jdks\temurin-17.0.5
if "%ANDROID_SDK%"=="" set ANDROID_SDK=%LOCALAPPDATA%\Android\Sdk
if "%ANDROID_NDK%"=="" set ANDROID_NDK=C:\Users\%USERNAME%\pmca\ndk\android-ndk-r16b
if "%BUILD_TOOLS%"=="" set BUILD_TOOLS=30.0.3
if "%PLATFORM_JAR%"=="" set PLATFORM_JAR=%ANDROID_SDK%\platforms\android-28\android.jar
set JAVA=%JAVA_HOME%\bin
set BT=%ANDROID_SDK%\build-tools\%BUILD_TOOLS%
set AJ=%PLATFORM_JAR%

REM The platform's errno.h shim is for the libc-less updater build; it shadows the NDK's <errno.h>. Park it, and
REM restore it whatever the build ended with, as build.sh's EXIT trap does.
if exist jni\platform\errno.h ren jni\platform\errno.h errno.h.updater_only
call :build %*
set RC=%ERRORLEVEL%
if exist "%~dp0jni\platform\errno.h.updater_only" ren "%~dp0jni\platform\errno.h.updater_only" errno.h
exit /b %RC%

REM ---- the build itself; every exit /b below returns here, and the park above is undone ----
:build
REM -r passes -B to ndk-build: rebuild the native lib even when its stamps say nothing changed
REM (they miss a header-only touch); the rest of the steps always run.
set NDK_EXTRA=
if /i "%~1"=="-r" set NDK_EXTRA=-B
echo [0/7] ndk-build (armeabi, android-14 headers, runs on Android 2.3.7)
call "%ANDROID_NDK%\ndk-build.cmd" NDK_PROJECT_PATH="%~dp0." APP_BUILD_SCRIPT="%~dp0jni\Android.mk" NDK_APPLICATION_MK="%~dp0jni\Application.mk" NDK_LIBS_OUT="%~dp0out\libs" NDK_OUT="%~dp0out\obj" %NDK_EXTRA% -j4 || exit /b 1

rmdir /s /q out\gen out\classes out\dex out\apklib 2>nul
mkdir out\gen out\classes out\dex out\apklib\lib\armeabi
copy /Y out\libs\armeabi\librecipelab.so out\apklib\lib\armeabi\ >nul
REM The picture-profile root helper: a freestanding static executable (no libc, no linker), shipped as a "lib" so the
REM installer unpacks it executable. It runs as root outside Android's root, where bionic is not at hand.
echo       rlisp (picture-profile root helper)
"%ANDROID_NDK%\toolchains\arm-linux-androideabi-4.9\prebuilt\windows-x86_64\bin\arm-linux-androideabi-gcc.exe" -std=gnu11 -march=armv7-a -marm -O2 -Wall -Werror -nostdlib -static -ffreestanding -fno-builtin -fno-pic -fno-stack-protector -Wl,-Ttext-segment=0x10000 -Wl,-e,_start -s -o out\apklib\lib\armeabi\librlisp.so jni\rlisp\rlisp.c || exit /b 1

echo [1/7] aapt R.java
"%BT%\aapt.exe" package -f -m -J out\gen -M AndroidManifest.xml -S res -A assets -I "%AJ%" || exit /b 1
echo [2/7] javac
"%JAVA%\javac.exe" -encoding UTF-8 --release 8 -Xlint:-options -cp "%AJ%" -d out\classes out\gen\com\voxivoid\recipelab\R.java src\com\voxivoid\recipelab\*.java src\com\voxivoid\recipelab\transfer\*.java src\io\nayuki\qrcodegen\*.java src\com\google\zxing\*.java src\com\google\zxing\common\*.java src\com\google\zxing\common\detector\*.java src\com\google\zxing\common\reedsolomon\*.java src\com\google\zxing\qrcode\*.java src\com\google\zxing\qrcode\decoder\*.java src\com\google\zxing\qrcode\detector\*.java || exit /b 1
echo [3/7] d8
REM the class list goes through a file, as in build.sh: a few hundred paths do not fit one command line
dir /s /b out\classes\*.class > out\classes.txt
"%JAVA%\java.exe" -cp "%BT%\lib\d8.jar" com.android.tools.r8.D8 --release --min-api 10 --lib "%AJ%" --output out\dex @out\classes.txt || exit /b 1
echo [4/7] aapt package + dex + native lib
"%BT%\aapt.exe" package -f -M AndroidManifest.xml -S res -A assets -I "%AJ%" -F out\unaligned.apk || exit /b 1
pushd out\dex
"%BT%\aapt.exe" add ..\unaligned.apk classes.dex || exit /b 1
popd
pushd out\apklib
"%BT%\aapt.exe" add ..\unaligned.apk lib/armeabi/librecipelab.so lib/armeabi/librlisp.so || exit /b 1
popd
echo [5/7] zipalign
"%BT%\zipalign.exe" -f 4 out\unaligned.apk out\aligned.apk || exit /b 1
echo [6/7] sign (v1 only; any self-signed key works on the camera)
if not exist debug.keystore "%JAVA%\keytool.exe" -genkeypair -keystore debug.keystore -alias recipelab -keyalg RSA -keysize 2048 -validity 10000 -storepass android -keypass android -dname "CN=RecipeLab" || exit /b 1
call "%BT%\apksigner.bat" sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android --min-sdk-version 10 --v1-signing-enabled true --v2-signing-enabled false --v3-signing-enabled false --out RecipeLab.apk out\aligned.apk || exit /b 1
echo [7/7] verify
call "%BT%\apksigner.bat" verify --min-sdk-version 10 RecipeLab.apk || exit /b 1
if not exist dist mkdir dist
copy /Y RecipeLab.apk dist\RecipeLab.apk >nul
echo BUILD OK: %~dp0RecipeLab.apk (copied to dist\)
exit /b 0
