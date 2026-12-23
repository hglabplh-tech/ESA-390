@echo off
setlocal
if defined JAVA_HOME set "PATH=%JAVA_HOME%\bin;%PATH%"
set "APP=%~dp0ESA390-0.80.3.jar"
if exist "%~dp0target\ESA390-0.80.3.jar" set "APP=%~dp0target\ESA390-0.80.3.jar"
java -jar "%APP%" %*
exit /b %ERRORLEVEL%
