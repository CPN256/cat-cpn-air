$ErrorActionPreference = "Stop"

$project = Join-Path $PSScriptRoot "CAT.Windows\CAT.Windows.csproj"
$output = Join-Path $PSScriptRoot "publish\win-x64"

if (-not (Get-Command dotnet -ErrorAction SilentlyContinue)) {
    throw ".NET SDK was not found. Install the .NET 10 SDK, then reopen PowerShell."
}

$version = (& dotnet --version).Trim()
if (-not $version.StartsWith("10.")) {
    Write-Warning "CAT targets .NET 10. Detected SDK version: $version"
}

Write-Host "Publishing CAT Windows for 64-bit Windows..." -ForegroundColor Green
dotnet publish $project --configuration Release --runtime win-x64 --self-contained true --output $output

Write-Host ""
Write-Host "CAT publish complete: $output" -ForegroundColor Green
Write-Host "Run CAT.exe from that folder."
