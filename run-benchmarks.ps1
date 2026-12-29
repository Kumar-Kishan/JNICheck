param(
    [int]$WarmupIterations = 2,
    [int]$MeasurementIterations = 3,
    [int]$Forks = 1,
    [string]$Filter = "JniLocationBenchmark",
    [switch]$WithGcProfiler
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $root

$mise = Get-Command mise -ErrorAction SilentlyContinue
if (-not $mise -and (Test-Path "$env:LOCALAPPDATA\Microsoft\WinGet\Links\mise.exe")) {
    $mise = Get-Command "$env:LOCALAPPDATA\Microsoft\WinGet\Links\mise.exe"
}
if (-not $mise) {
    throw "mise not found on PATH. Install mise or run java -jar target\benchmarks.jar directly."
}

$jar = Join-Path $root 'target\benchmarks.jar'
if (-not (Test-Path $jar)) {
    throw "Benchmark JAR not found at $jar. Run .\build.ps1 first."
}

$resultsDir = Join-Path $root 'results'
New-Item -ItemType Directory -Path $resultsDir -Force | Out-Null

$jvms = @(
    @{ Name = 'hotspot-25'; Tool = 'java@temurin-25' },
    @{ Name = 'graalvm-25'; Tool = 'java@graalvm-community-25' }
)

foreach ($jvm in $jvms) {
    $outJson = Join-Path $resultsDir "$($jvm.Name).json"
    Write-Host "`n=== Running JMH on $($jvm.Name) ($($jvm.Tool)) ===" -ForegroundColor Green
    & $mise.Source exec $jvm.Tool -- java -version

    $jmhArgs = @(
        '-jar', $jar,
        $Filter,
        '-wi', $WarmupIterations,
        '-i', $MeasurementIterations,
        '-f', $Forks,
        '-rf', 'json',
        '-rff', $outJson
    )
    if ($WithGcProfiler) {
        $jmhArgs += @('-prof', 'gc')
    }

    & $mise.Source exec $jvm.Tool -- java @jmhArgs
    if ($LASTEXITCODE -ne 0) {
        throw "JMH run failed on $($jvm.Name) with exit code $LASTEXITCODE"
    }
}

Write-Host "`nAll benchmark runs completed. JSON results saved in $resultsDir" -ForegroundColor Cyan
