param(
    [string]$versionType = "hotfix"
)

function Update-Version {
    param (
        [string]$type
    )
    
    $pomPath = "pom.xml"
    [xml]$pom = Get-Content $pomPath
    
    $currentVersion = $pom.project.version
    Write-Host "Current version: $currentVersion" -ForegroundColor Cyan
    
    if ($type -eq "none") {
        Write-Host "Version will not be modified" -ForegroundColor Yellow
        return
    }
    
    $versionParts = $currentVersion -split '\.'
    $major = [int]$versionParts[0]
    $minor = [int]$versionParts[1]
    $patch = [int]$versionParts[2]
    
    switch ($type) {
        "major" {
            $major++
            $minor = 0
            $patch = 0
        }
        "minor" {
            $minor++
            $patch = 0
        }
        "patch" {
            $patch++
        }
    }
    
    $newVersion = "$major.$minor.$patch"
    $pom.project.version = $newVersion
    $pom.Save((Resolve-Path $pomPath))
    
    # plugin.yml gets the version from pom.xml at build time

    Write-Host "New version: $newVersion" -ForegroundColor Green
}

Update-Version -type $versionType

& "$PSScriptRoot/java-check.ps1"; if ($LASTEXITCODE -ne 0) { exit 1 }
& "$PSScriptRoot/../mvnw.cmd" -B clean package
