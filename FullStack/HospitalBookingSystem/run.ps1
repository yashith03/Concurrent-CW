param(
    [int]$Port = 8082
)

$env:JAVA_HOME = "$HOME\.jdks\openjdk-23.0.2"
$jar = Join-Path $PSScriptRoot "target\HospitalBookingSystem-1.0-SNAPSHOT.jar"

if (-not (Test-Path $jar)) {
    Write-Host "JAR not found. Building with Maven..."
    Push-Location $PSScriptRoot
    & 'C:\Program Files\NetBeans-24\netbeans\java\maven\bin\mvn.cmd' clean package -q
    Pop-Location
}

$url = "http://127.0.0.1:$Port"
Write-Host "Starting HospitalBookingSystem at $url (Press Ctrl+C to stop)..."
Start-Process $url
& "$env:JAVA_HOME\bin\java.exe" -jar $jar "--port=$Port"
