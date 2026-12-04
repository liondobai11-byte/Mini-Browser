@rem Gradle startup script for Windows
@echo off
set APP_HOME=%~dp0
set WRAPPER_JAR=%APP_HOME%gradle\wrapper\gradle-wrapper.jar

if not exist "%WRAPPER_JAR%" (
    where gradle >nul 2>nul
    if %errorlevel% equ 0 (
        gradle %*
        exit /b %errorlevel%
    )
    powershell -Command "Invoke-WebRequest -Uri 'https://raw.githubusercontent.com/gradle/gradle/v8.7.0/gradle/wrapper/gradle-wrapper.jar' -OutFile '%WRAPPER_JAR%'"
)

java -Xmx2048m -jar "%WRAPPER_JAR%" %*
