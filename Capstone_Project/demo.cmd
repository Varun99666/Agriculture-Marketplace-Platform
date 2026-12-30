@echo off
setlocal
cd /d "%~dp0"
if not exist Backend\target\fieldcart-1.jar (
  cd Frontend
  call npm ci || exit /b 1
  call npm run build || exit /b 1
  cd ..\Backend
  if exist ..\..\apache-maven-3.9.9\bin\mvn.cmd (
    call ..\..\apache-maven-3.9.9\bin\mvn.cmd package || exit /b 1
  ) else (
    call mvn package || exit /b 1
  )
  cd ..
)
cd Backend
echo Visit http://127.0.0.1:8080 after Spring starts
java -jar target\fieldcart-1.jar --server.address=127.0.0.1
