@echo off
setlocal EnableExtensions DisableDelayedExpansion
cd /d "%~dp0" || goto fail
set "JAVAC=javac.exe"
set "JAVA=java.exe"
set "JAR=jar.exe"
if not defined JAVA_HOME goto checkjdk
if not exist "%JAVA_HOME%\bin\javac.exe" goto checkjdk
set "JAVAC=%JAVA_HOME%\bin\javac.exe"
set "JAVA=%JAVA_HOME%\bin\java.exe"
set "JAR=%JAVA_HOME%\bin\jar.exe"
:checkjdk
set "JDK_VERSION="
for /f "tokens=2 delims= ." %%V in ('"%JAVAC%" -version 2^>^&1') do set "JDK_VERSION=%%V"
if not defined JDK_VERSION goto missingjdk
for /f "delims=0123456789" %%V in ("%JDK_VERSION%") do goto missingjdk
if %JDK_VERSION% LSS 25 goto missingjdk
if not exist "libs\L2ClientDat-source\java\" goto fail
if not exist "build\engine\" mkdir "build\engine" || goto fail
if not exist "build\editor\" mkdir "build\editor" || goto fail
> "build\engine-sources.txt" (for /r "libs\L2ClientDat-source\java" %%F in (*.java) do call :source "%%F")
"%JAVAC%" -encoding UTF-8 -d build/engine @build/engine-sources.txt || goto fail
"%JAR%" --create --file libs/L2ClientDat.jar --main-class org.l2jmobius.L2ClientDat -C build/engine . || goto fail
> "build\editor-sources.txt" (for %%F in (src\*.java) do call :source "%%F")
"%JAVAC%" -encoding UTF-8 -cp "libs/L2ClientDat.jar" -d build/editor @build/editor-sources.txt || goto fail
"%JAVA%" -Dfile.encoding=UTF-8 -cp "libs/L2ClientDat.jar;build/editor" L2SpreadsheetEditor || goto fail
exit /b 0
:missingjdk
echo JDK 25 or newer is required. Install JDK 25 and set JAVA_HOME or PATH.
pause
exit /b 1
:fail
echo Build or launch failed. Place run.bat next to run.sh in the extracted project.
pause
exit /b 1
:source
set "SOURCE=%~1"
echo "%SOURCE:\=/%"
exit /b 0
