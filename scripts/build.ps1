#Requires -Version 7
<#
.SYNOPSIS
Builds the mod, runs the tests and prints the path of the finished jar.
#>
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent

# Full path on purpose: a bare "gradlew.bat" is not always found in the current directory.
& (Join-Path $root 'gradlew.bat') -p $root build
if ($LASTEXITCODE -ne 0) {
    $code = $LASTEXITCODE
    $Host.UI.WriteErrorLine("Build failed (exit code $code).")
    exit $code
}

$version = (Get-Content -LiteralPath (Join-Path $root 'gradle.properties') -Raw | ConvertFrom-StringData).version
$jar = Join-Path $root "build\libs\consolecrafting-$version.jar"
if (-not (Test-Path -LiteralPath $jar)) {
    $Host.UI.WriteErrorLine("The build passed but did not produce $jar")
    exit 1
}
Write-Output $jar
exit 0
