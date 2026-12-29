param(
    [switch]$SkipTests
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $root

# Resolve JAVA_HOME via mise if available
$mise = Get-Command mise -ErrorAction SilentlyContinue
if (-not $mise -and (Test-Path "$env:LOCALAPPDATA\Microsoft\WinGet\Links\mise.exe")) {
    $mise = Get-Command "$env:LOCALAPPDATA\Microsoft\WinGet\Links\mise.exe"
}
if ($mise) {
    $javaHome = & $mise.Source where java
    if ($LASTEXITCODE -eq 0 -and $javaHome) {
        $env:JAVA_HOME = $javaHome.Trim()
    }
}

Write-Host "Building native library with CMake (JAVA_HOME=$env:JAVA_HOME)..." -ForegroundColor Cyan

# Use vcvars64.bat + NMake Makefiles when cl.exe isn't already on PATH
if (-not (Get-Command cl.exe -ErrorAction SilentlyContinue)) {
    $vsBase = "${env:ProgramFiles(x86)}\Microsoft Visual Studio"
    $vcvars = Get-ChildItem -Path $vsBase -Filter 'vcvars64.bat' -Recurse -ErrorAction SilentlyContinue |
              Select-Object -First 1 -ExpandProperty FullName
    if ($vcvars) {
        $cmakeCmd = "call `"$vcvars`" && cmake -G `"NMake Makefiles`" -DCMAKE_BUILD_TYPE=Release -S `"$root`" -B `"$root\build\cmake`" && cmake --build `"$root\build\cmake`""
        cmd /c $cmakeCmd
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    } else {
        cmake -S $root -B "$root\build\cmake"
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        cmake --build "$root\build\cmake" --config Release
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }
} else {
    cmake -G "NMake Makefiles" -DCMAKE_BUILD_TYPE=Release -S $root -B "$root\build\cmake"
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    cmake --build "$root\build\cmake"
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

Write-Host "Building JMH fat JAR with Maven..." -ForegroundColor Cyan
$mvnArgs = @('clean', 'package')
if ($SkipTests) {
    $mvnArgs += '-DskipTests'
}

if ($mise) {
    & $mise.Source exec -- mvn @mvnArgs
} else {
    mvn @mvnArgs
}
exit $LASTEXITCODE
