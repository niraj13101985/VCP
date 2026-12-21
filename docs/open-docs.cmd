@echo off
rem Starts the local document server and opens the documents in the default browser.
rem Close this window to stop the server. Needs Node.js (already used by the project).
cd /d "%~dp0"
start "" "http://localhost:8088/"
node serve-docs.js 8088 127.0.0.1
