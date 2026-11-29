# Runs every test: unit tests + integration tests on a simulated Paper server.
# Reports: target/surefire-reports/
& "$PSScriptRoot/java-check.ps1"; if ($LASTEXITCODE -ne 0) { exit 1 }
& "$PSScriptRoot/../mvnw.cmd" -B test
