<#
.SYNOPSIS
    Verifica formatação, lint (clippy) e suíte de testes do núcleo Rust (`campus_core`).
    Configura automaticamente o ambiente MSVC (vcvars64.bat) no Windows se link.exe não estiver no PATH.
.PARAMETER Quiet
    Modo silencioso/compacto: suprime saída verbosa do Cargo quando tudo passa e imprime apenas o resumo (ou erro detalhado em caso de falha).
#>
param(
    [switch]$Quiet
)

$ErrorActionPreference = "Stop"

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path

function Invoke-CargoStep {
    param(
        [string]$Label,
        [string[]]$CargoArgs,
        [switch]$QuietMode
    )
    $sw = [System.Diagnostics.Stopwatch]::StartNew()
    if (-not $QuietMode) {
        Write-Host "==> $Label" -ForegroundColor Cyan
        & cargo @CargoArgs | Out-Host
        $code = $LASTEXITCODE
        $sw.Stop()
        if ($code -ne 0) {
            $exitCode = if ($code -ne 0) { $code } else { 1 }
            Write-Host "ERRO: Falha em '$Label'. Código de saída: $exitCode" -ForegroundColor Red
            exit $exitCode
        }
        return $sw.ElapsedMilliseconds
    }

    $prevPref = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $captured = & cargo @CargoArgs 2>&1
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $prevPref
    }
    $sw.Stop()

    if ($code -ne 0) {
        $exitCode = if ($code -ne 0) { $code } else { 1 }
        Write-Host "[FAIL] $Label ($($sw.ElapsedMilliseconds) ms, exit $exitCode)" -ForegroundColor Red
        $lines = foreach ($item in $captured) {
            if ($item -is [System.Management.Automation.ErrorRecord]) {
                $item.ToString()
            } else {
                [string]$item
            }
        }
        $nonEmpty = @($lines | Where-Object { -not [string]::IsNullOrWhiteSpace($_) })
        $tail = if ($nonEmpty.Count -gt 40) { $nonEmpty[($nonEmpty.Count - 40)..($nonEmpty.Count - 1)] } else { $nonEmpty }
        foreach ($l in $tail) {
            Write-Host "  $l"
        }
        exit $exitCode
    }
    return $sw.ElapsedMilliseconds
}

# 1. Configurar ambiente MSVC se link.exe não estiver disponível no PATH (Windows)
if ($IsWindows -or ($env:OS -like "*Windows*")) {
    if (-not (Get-Command "link.exe" -ErrorAction SilentlyContinue)) {
        $KnownVcvars = @(
            "C:\Program Files (x86)\Microsoft Visual Studio\2019\BuildTools\VC\Auxiliary\Build\vcvars64.bat",
            "C:\Program Files\Microsoft Visual Studio\2022\BuildTools\VC\Auxiliary\Build\vcvars64.bat",
            "C:\Program Files (x86)\Microsoft Visual Studio\2019\Community\VC\Auxiliary\Build\vcvars64.bat",
            "C:\Program Files\Microsoft Visual Studio\2022\Community\VC\Auxiliary\Build\vcvars64.bat"
        )

        $VcvarsBat = $null
        foreach ($Candidate in $KnownVcvars) {
            if (Test-Path $Candidate) {
                $VcvarsBat = $Candidate
                break
            }
        }

        if ($VcvarsBat) {
            if (-not $Quiet) {
                Write-Host "==> link.exe não encontrado no PATH. Configurando ambiente MSVC via: $VcvarsBat" -ForegroundColor Yellow
            }
            $EnvOutput = & cmd.exe /c "call `"$VcvarsBat`" >nul 2>&1 && set"
            foreach ($Line in $EnvOutput) {
                if ($Line -match '^(.*?)=(.*)$') {
                    Set-Item -Path "env:\$($matches[1])" -Value $matches[2]
                }
            }
        } else {
            Write-Warning "link.exe não está no PATH e vcvars64.bat não foi localizado em caminhos conhecidos."
        }
    }
}

if (-not (Get-Command "cargo" -ErrorAction SilentlyContinue)) {
    Write-Host "ERRO: Ferramenta 'cargo' não encontrada no PATH." -ForegroundColor Red
    exit 1
}

$totalMs = 0L
Push-Location $RepoRoot
try {
    $totalMs += Invoke-CargoStep -Label "1/3 cargo fmt --all -- --check" -CargoArgs @("fmt", "--all", "--", "--check") -QuietMode:$Quiet
    $totalMs += Invoke-CargoStep -Label "2/3 cargo clippy --workspace --all-targets -- -D warnings" -CargoArgs @("clippy", "--workspace", "--all-targets", "--", "-D", "warnings") -QuietMode:$Quiet
    $totalMs += Invoke-CargoStep -Label "3/3 cargo test --workspace" -CargoArgs @("test", "--workspace") -QuietMode:$Quiet
} finally {
    Pop-Location
}

if ($Quiet) {
    Write-Host "[PASS] Rust Core (fmt, clippy, test) ($totalMs ms)" -ForegroundColor Green
} else {
    Write-Host "==> Tudo verificado com sucesso!" -ForegroundColor Green
}
exit 0
