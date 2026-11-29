# Fails with a clear message if Java 25+ is not available (required by Paper 26.x).
$javaCmd = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME "bin/java" } else { "java" }

try {
  $versionLine = (& $javaCmd -version 2>&1 | Select-Object -First 1).ToString()
}
catch {
  $versionLine = ""
}

if ($versionLine -match '"(\d+)') {
  $major = [int]$Matches[1]
}
else {
  $major = 0
}

if ($major -lt 25) {
  Write-Host "Java 25 or newer is required (found: '$versionLine')." -ForegroundColor Red
  Write-Host "Install it from https://adoptium.net/ and set JAVA_HOME to its folder." -ForegroundColor Yellow
  exit 1
}

exit 0
