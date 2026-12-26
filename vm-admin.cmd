@echo off
setlocal
if defined JAVA_HOME set "PATH=%JAVA_HOME%\bin;%PATH%"
set "APP=%~dp0ESA390-0.82.0.jar"
if exist "%~dp0target\ESA390-0.82.0.jar" set "APP=%~dp0target\ESA390-0.82.0.jar"
java -Dfile.encoding=UTF-8 "-Desa.admin.home=%~dp0admin" -cp "%~dp0admin;%APP%" clojure.main -m esa390.admin.cli %*
exit /b %ERRORLEVEL%
