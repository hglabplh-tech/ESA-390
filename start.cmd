@echo off
setlocal
if defined JAVA_HOME set "PATH=%JAVA_HOME%\bin;%PATH%"
set "APP=%~dp0ESA390-0.83.8.jar"
if exist "%~dp0target\ESA390-0.83.8.jar" set "APP=%~dp0target\ESA390-0.83.8.jar"
set "ESA390_S48_ROOT=%~dp0"
if not defined ESA390_S48_USERS set "ESA390_S48_USERS=MAIN,HGLABPLH"
if defined ESA390_TCPIP_ALLOWED (set "ESA390_TCPIP_ALLOWED=%ESA390_TCPIP_ALLOWED%,127.0.0.1:7048") else (set "ESA390_TCPIP_ALLOWED=127.0.0.1:7048")
java -jar "%APP%" %*
exit /b %ERRORLEVEL%
