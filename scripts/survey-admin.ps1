<#
.SYNOPSIS
    Wrapper PowerShell para a CLI administrativa de Pesquisas da Comunidade (Cloudflare Workers + D1).

.DESCRIPTION
    Requer as variáveis de ambiente:
      $env:SURVEY_API_URL     = "https://<seu-worker>.workers.dev"
      $env:SURVEY_ADMIN_TOKEN = "<seu-ADMIN_API_TOKEN>"

.EXAMPLE
    .\scripts\survey-admin.ps1 list
    .\scripts\survey-admin.ps1 create --file .\cloudflare-surveys-worker\examples\sample-survey.json
    .\scripts\survey-admin.ps1 activate prioridades-app-2026-2
    .\scripts\survey-admin.ps1 results prioridades-app-2026-2
    .\scripts\survey-admin.ps1 export prioridades-app-2026-2 --format csv --out .\resultados.csv
#>
param(
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$CliArgs
)

$ErrorActionPreference = "Stop"
$scriptPath = Join-Path $PSScriptRoot "survey-admin.mjs"

if (-not (Get-Command node -ErrorAction SilentlyContinue)) {
    Write-Error "Node.js não encontrado no PATH. Instale Node.js 22+."
    exit 1
}

& node $scriptPath @CliArgs
exit $LASTEXITCODE
