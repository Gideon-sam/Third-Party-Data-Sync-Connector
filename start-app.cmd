@echo off
rem Starts everything for development on Windows. Just double-click it.
rem Docker Desktop must be running. Each server gets its own window: close the window to stop it.
rem conhost = the classic console. Windows Terminal sometimes hangs here
cd /d "%~dp0"

docker compose up -d --wait mysql rabbitmq
if errorlevel 1 (
  echo MySQL and RabbitMQ did not start. Is Docker Desktop running?
  pause
  exit /b 1
)

start "" /min /d backend conhost cmd /k "title BACKEND 8081 & set LOGGING_FILE_NAME=logs/app.log& mvn spring-boot:run"
start "" /min conhost cmd /k "title FAKE PARTNER 9090 & node fake-partner/server.js"
start "" /min conhost cmd /k "title SALESFORCE BRIDGE 9091 & node --env-file=.env salesforce-bridge/server.js"
start "" /min /d frontend conhost cmd /k "title REACT 5173 & npm run dev"

echo The backend needs about 1 minute. Then open http://localhost:5173
pause
