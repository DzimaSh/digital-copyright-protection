@echo off
java -Dfile.encoding=UTF-8 -jar "%~dp0build\lab3.jar" %*
exit /b %errorlevel%
