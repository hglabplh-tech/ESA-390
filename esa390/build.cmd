@echo off
setlocal
pushd "%~dp0" || exit /b 1
if defined JAVA_HOME set "PATH=%JAVA_HOME%\bin;%PATH%"
java Build.java %*
set "RC=%ERRORLEVEL%"
popd
exit /b %RC%
