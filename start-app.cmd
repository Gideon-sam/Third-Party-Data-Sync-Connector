@echo off
rem Starts everything for development on Windows. Just double-click it.
rem Docker Desktop must be running. Each server gets its own window: close the window to stop it.
cd /d "%~dp0"

docker compose up -d --wait mysql rabbitmq
if errorlevel 1 (
  echo MySQL and RabbitMQ did not start. Is Docker Desktop running?
  pause
  exit /b 1
)

start "BACKEND 8081" /min /d backend cmd /k mvn spring-boot:run
start "FAKE PARTNER 9090" /min cmd /k node fake-partner/server.js
start "SALESFORCE BRIDGE 9091" /min cmd /k node --env-file=.env salesforce-bridge/server.js
start "REACT 5173" /min /d frontend cmd /k npm run dev

echo The backend needs about 1 minute. Then open http://localhost:5173
pause
