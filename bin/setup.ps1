# Automation Script: Setup Test Server
Write-Host "Setting up UHC Test Server..." -ForegroundColor Cyan

# Versions (keep in sync with pom.xml)
$paperVersion = "26.3"
$tabVersion = "6.2.1"
$skinsRestorerVersion = "15.12.6"
$placeholderApiVersion = "2.12.3"

$serverDir = "test-server"
$pluginsDir = "$serverDir/plugins"

# Create directories if they don't exist
if (!(Test-Path $pluginsDir)) {
  New-Item -ItemType Directory -Force -Path $pluginsDir | Out-Null
}

# 1. Download PaperMC (Fill API v3) and verify its checksum
Write-Host "Fetching latest stable Paper build for $paperVersion..."
try {
  $build = Invoke-RestMethod -Uri "https://fill.papermc.io/v3/projects/paper/versions/$paperVersion/builds/latest"
  $download = $build.downloads.'server:default'

  Write-Host "Downloading $($download.name)..." -ForegroundColor Green
  Invoke-WebRequest -Uri $download.url -OutFile "$serverDir/paper.jar"

  $hash = (Get-FileHash -Algorithm SHA256 "$serverDir/paper.jar").Hash.ToLower()
  if ($hash -ne $download.checksums.sha256) {
    Remove-Item "$serverDir/paper.jar"
    throw "Checksum mismatch for $($download.name)"
  }
}
catch {
  Write-Error "Failed to download Paper: $_"
}

# 2. Download dependency plugins (all optional for the UHC plugin)
Write-Host "Downloading dependency plugins..."
$plugins = @(
  @{ Name = "TAB"; File = "TAB.jar"; Url = "https://github.com/NEZNAMY/TAB/releases/download/$tabVersion/TAB.v$tabVersion.jar" },
  @{ Name = "SkinsRestorer"; File = "SkinsRestorer.jar"; Url = "https://github.com/SkinsRestorer/SkinsRestorer/releases/download/$skinsRestorerVersion/SkinsRestorer.jar" },
  @{ Name = "PlaceholderAPI"; File = "PlaceholderAPI.jar"; Url = "https://github.com/PlaceholderAPI/PlaceholderAPI/releases/download/$placeholderApiVersion/PlaceholderAPI-$placeholderApiVersion.jar" }
)

foreach ($plugin in $plugins) {
  try {
    Write-Host "Downloading $($plugin.Name)..." -ForegroundColor Green
    Invoke-WebRequest -Uri $plugin.Url -OutFile "$pluginsDir/$($plugin.File)"
  }
  catch {
    Write-Warning "Could not download $($plugin.Name) plugin."
  }
}

# 3. Accept EULA
Set-Content -Path "$serverDir/eula.txt" -Value "eula=true"

Write-Host "Server setup complete! Run run.ps1 to start the server (requires Java 25)." -ForegroundColor Cyan
