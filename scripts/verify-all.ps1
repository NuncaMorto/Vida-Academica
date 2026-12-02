<#
.SYNOPSIS
    Orquestrador único e change-aware de verificação local pós-prompt para o projeto Vida Acadêmica.
    Detecta automaticamente as áreas alteradas via Git e executa apenas os checks aplicáveis (ou tudo com -Full).
    Compatível com Windows PowerShell 5.1 e PowerShell 7+ (pwsh).
#>
param(
    [switch]$ChangedOnly,
    [switch]$Full,
    [string]$BaseRef = "",
    [switch]$SkipRust,
    [switch]$SkipAndroidTests,
    [switch]$StrictVersion,
    [switch]$VerifyUniffiBindings,
    [switch]$StrictNative,
    [switch]$Compact,
    [switch]$Json,
    [switch]$PlanOnly
)

$ErrorActionPreference = "Stop"

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$Results = [System.Collections.Generic.List[hashtable]]::new()
$SuppressConsole = [bool]$Json
$CaptureStepOutput = [bool]($Compact -or $Json)

function Test-IsGradleOfflineCacheFailure {
    param([string]$OutputText)
    if ([string]::IsNullOrWhiteSpace($OutputText)) { return $false }
    return ($OutputText -match '(?i)(No cached version|offline mode|Could not resolve|Could not download|not available in offline mode|Cannot download|No cached resource)')
}

function Get-FilteredFailureTail {
    param(
        [string[]]$Lines,
        [int]$MaxLines = 40
    )
    $ansiRx = [regex]::new('\x1b\[[0-9;]*[A-Za-z]')
    $noiseRx = [regex]::new('^(?:\s*>\s*Task\s+:.*(?:UP-TO-DATE|NO-SOURCE|FROM-CACHE)\s*|\s*(?:Compiling|Downloading|Checking|Fresh)\s+\S+.*)$')

    $cleaned = [System.Collections.Generic.List[string]]::new()
    foreach ($rawLine in $Lines) {
        if ($null -eq $rawLine) { continue }
        foreach ($sub in ($rawLine -split "`r?`n")) {
            $stripped = $ansiRx.Replace($sub, '').TrimEnd()
            if (-not [string]::IsNullOrWhiteSpace($stripped)) {
                $cleaned.Add($stripped)
            }
        }
    }

    $filtered = [System.Collections.Generic.List[string]]::new()
    foreach ($ln in $cleaned) {
        if (-not $noiseRx.IsMatch($ln)) {
            $filtered.Add($ln)
        }
    }
    $sourceList = $cleaned
    if ($filtered.Count -gt 0) {
        $sourceList = $filtered
    }
    if ($sourceList.Count -le $MaxLines) {
        return ,([string[]]$sourceList.ToArray())
    }
    $start = $sourceList.Count - $MaxLines
    return ,([string[]]($sourceList.GetRange($start, $MaxLines).ToArray()))
}

function Write-StepFailureLog {
    param(
        [string]$StepName,
        [string[]]$Lines
    )
    $logDir = Join-Path ([System.IO.Path]::GetTempPath()) "vida-academica-verify"
    New-Item -ItemType Directory -Force -Path $logDir | Out-Null
    $safeName = ([regex]::Replace($StepName.ToLowerInvariant(), '[^a-z0-9]+', '-')).Trim('-')
    if ([string]::IsNullOrWhiteSpace($safeName)) { $safeName = "step" }
    $stamp = (Get-Date).ToString("yyyyMMdd-HHmmss-fff")
    $logPath = Join-Path $logDir "fail-$stamp-$safeName.log"
    $utf8NoBom = [System.Text.UTF8Encoding]::new($false)
    $body = if ($Lines -and $Lines.Count -gt 0) { ($Lines -join [Environment]::NewLine) + [Environment]::NewLine } else { "" }
    [System.IO.File]::WriteAllText($logPath, $body, $utf8NoBom)
    return $logPath
}

function Add-StepResult {
    param(
        [string]$Name,
        [string]$Status,
        [long]$ElapsedMs,
        [string]$Detail = "",
        [string]$LogPath = $null,
        [string[]]$TailLines = $null
    )
    $entry = [ordered]@{
        name      = $Name
        status    = $Status
        elapsedMs = $ElapsedMs
        detail    = $Detail
    }
    if (-not [string]::IsNullOrWhiteSpace($LogPath)) {
        $entry["logPath"] = $LogPath
    }
    if ($null -ne $TailLines -and $TailLines.Count -gt 0) {
        $entry["tailLines"] = @($TailLines)
    }
    $Results.Add($entry)
}

function Invoke-TrackedStep {
    param(
        [string]$Name,
        [bool]$ShouldRun,
        [string]$SkipReason,
        [scriptblock]$Action
    )
    if (-not $ShouldRun) {
        if (-not $SuppressConsole) {
            if ($Compact) {
                Write-Host "[SKIP] $Name (0 ms) - $SkipReason" -ForegroundColor DarkGray
            } else {
                Write-Host "[SKIP] $Name ($SkipReason)" -ForegroundColor DarkGray
            }
        }
        Add-StepResult -Name $Name -Status "SKIP" -ElapsedMs 0 -Detail $SkipReason
        return $true
    }

    if ($PlanOnly) {
        if (-not $SuppressConsole) {
            Write-Host "[PLAN] $Name" -ForegroundColor Cyan
        }
        Add-StepResult -Name $Name -Status "PLAN" -ElapsedMs 0 -Detail "scheduled"
        return $true
    }

    if (-not $CaptureStepOutput) {
        Write-Host ""
        Write-Host "==> [$Name]" -ForegroundColor Cyan
    }

    $sw = [System.Diagnostics.Stopwatch]::StartNew()
    $ok = $true
    $detail = ""
    $logPath = $null
    $tailLines = $null

    if ($CaptureStepOutput) {
        $rawRecords = [System.Collections.Generic.List[string]]::new()
        $prevPref = $ErrorActionPreference
        try {
            $global:LASTEXITCODE = 0
            $ErrorActionPreference = "Continue"
            & $Action *>&1 | ForEach-Object {
                if ($_ -is [System.Management.Automation.InformationRecord]) {
                    $rawRecords.Add([string]$_.MessageData)
                } elseif ($_ -is [System.Management.Automation.WarningRecord]) {
                    $rawRecords.Add("WARNING: $($_.Message)")
                } elseif ($_ -is [System.Management.Automation.ErrorRecord]) {
                    $rawRecords.Add($_.ToString())
                } else {
                    $rawRecords.Add([string]$_)
                }
            }
            if ($LASTEXITCODE -ne 0) {
                $ok = $false
                $detail = "exit code $LASTEXITCODE"
            }
        } catch {
            $ok = $false
            $detail = $_.Exception.Message
            $rawRecords.Add($detail)
        } finally {
            $ErrorActionPreference = $prevPref
        }
        $sw.Stop()

        if (-not $ok) {
            $logPath = Write-StepFailureLog -StepName $Name -Lines $rawRecords.ToArray()
            $tailLines = Get-FilteredFailureTail -Lines $rawRecords.ToArray() -MaxLines 40
        }

        if (-not $SuppressConsole) {
            if ($ok) {
                Write-Host "[PASS] $Name ($($sw.ElapsedMilliseconds) ms)" -ForegroundColor Green
            } else {
                $detailSuffix = if ($detail) { " - $detail" } else { "" }
                Write-Host "[FAIL] $Name ($($sw.ElapsedMilliseconds) ms)$detailSuffix | log: $logPath" -ForegroundColor Red
                foreach ($tl in $tailLines) {
                    Write-Host "  | $tl" -ForegroundColor DarkRed
                }
            }
        }
    } else {
        try {
            $global:LASTEXITCODE = 0
            & $Action
            if ($LASTEXITCODE -ne 0) {
                $ok = $false
                $detail = "exit code $LASTEXITCODE"
            }
        } catch {
            $ok = $false
            $detail = $_.Exception.Message
            Write-Host "[FAIL] $Name -> $detail" -ForegroundColor Red
        }
        $sw.Stop()

        if ($ok) {
            Write-Host "[PASS] $Name ($($sw.ElapsedMilliseconds) ms)" -ForegroundColor Green
        } else {
            Write-Host "[FAIL] $Name ($($sw.ElapsedMilliseconds) ms)" -ForegroundColor Red
        }
    }

    if ($ok) {
        Add-StepResult -Name $Name -Status "PASS" -ElapsedMs $sw.ElapsedMilliseconds -Detail $detail
    } else {
        Add-StepResult -Name $Name -Status "FAIL" -ElapsedMs $sw.ElapsedMilliseconds -Detail $detail -LogPath $logPath -TailLines $tailLines
    }
    return $ok
}

function Invoke-ChildPowerShellScript {
    param(
        [Parameter(Mandatory = $true)][string]$ScriptPath,
        [string[]]$ScriptArgs = @(),
        [string]$FailureLabel = ""
    )
    $psExe = if ($PSVersionTable.PSEdition -eq "Core") { "pwsh" } else { "powershell.exe" }
    $callArgs = @("-NoProfile", "-ExecutionPolicy", "Bypass", "-File", $ScriptPath) + $ScriptArgs
    $prevPref = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        & $psExe @callArgs
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $prevPref
    }
    $global:LASTEXITCODE = $code
    if ($code -ne 0) {
        $label = if ($FailureLabel) { $FailureLabel } else { Split-Path $ScriptPath -Leaf }
        throw "$label falhou (código $code)."
    }
}

function Invoke-GitQuiet {
    param(
        [string[]]$GitArgs,
        [string]$Root = $RepoRoot
    )
    $prevPref = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $out = & git -C $Root @GitArgs 2>$null
        return @{
            Code   = $LASTEXITCODE
            Output = $out
        }
    } finally {
        $ErrorActionPreference = $prevPref
    }
}

function Get-GitChangedFiles {
    param([string]$Root, [string]$ExplicitBase)

    $changed = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::Ordinal)

    $statusLines = & git -C $Root status --porcelain=v1 -uall
    if ($LASTEXITCODE -ne 0) {
        throw "Falha ao executar 'git status --porcelain=v1'."
    }
    foreach ($line in $statusLines) {
        if ([string]::IsNullOrEmpty($line) -or $line.Length -lt 4) { continue }
        $rawPath = $line.Substring(3)
        if ($rawPath -match '^.+ -> (.+)$') {
            $rawPath = $Matches[1]
        }
        $rawPath = $rawPath.Trim('"').Replace('\', '/')
        if (-not [string]::IsNullOrWhiteSpace($rawPath)) {
            [void]$changed.Add($rawPath)
        }
    }

    $resolvedBase = $ExplicitBase
    if ([string]::IsNullOrWhiteSpace($resolvedBase)) {
        $chk = Invoke-GitQuiet -Root $Root -GitArgs @("rev-parse", "--verify", "--quiet", "origin/develop")
        if ($chk.Code -eq 0) {
            $resolvedBase = "origin/develop"
        }
    } else {
        $chk = Invoke-GitQuiet -Root $Root -GitArgs @("rev-parse", "--verify", "--quiet", $ExplicitBase)
        if ($chk.Code -ne 0) {
            if (-not $SuppressConsole) {
                Write-Warning "BaseRef '$ExplicitBase' não encontrada no Git; usando apenas working tree/index."
            }
            $resolvedBase = ""
        }
    }

    if (-not [string]::IsNullOrWhiteSpace($resolvedBase)) {
        $diffRes = Invoke-GitQuiet -Root $Root -GitArgs @("diff", "--name-only", "$resolvedBase...HEAD")
        if ($diffRes.Code -eq 0) {
            foreach ($dl in $diffRes.Output) {
                $norm = ([string]$dl).Trim().Replace('\', '/')
                if (-not [string]::IsNullOrWhiteSpace($norm)) {
                    [void]$changed.Add($norm)
                }
            }
        }
    }

    $global:LASTEXITCODE = 0
    return ,$changed
}

function Resolve-NonWslBash {
    $gitCmd = Get-Command "git" -ErrorAction SilentlyContinue
    if ($null -ne $gitCmd) {
        $execPath = (& $gitCmd.Source --exec-path 2>$null | Out-String).Trim()
        if ($execPath -and (Test-Path -LiteralPath $execPath)) {
            $dir = Get-Item -LiteralPath $execPath
            for ($i = 0; $i -lt 4 -and $null -ne $dir; $i++) {
                foreach ($rel in @("bin\bash.exe", "usr\bin\bash.exe")) {
                    $cand = Join-Path $dir.FullName $rel
                    if (Test-Path -LiteralPath $cand -PathType Leaf) {
                        return $cand
                    }
                }
                $dir = $dir.Parent
            }
        }
    }

    $bashCmd = Get-Command "bash" -ErrorAction SilentlyContinue
    if ($null -ne $bashCmd) {
        $src = $bashCmd.Source
        if ($src -notmatch '(?i)\\System32\\bash\.exe$') {
            return $src
        }
    }
    return $null
}

$ModeLabel = if ($Full) { "FULL" } else { "CHANGE-AWARE" }
if ($PlanOnly) { $ModeLabel = "$ModeLabel (PLAN-ONLY)" }

$ChangedFiles = Get-GitChangedFiles -Root $RepoRoot -ExplicitBase $BaseRef

$Areas = @{
    Rust                = $false
    FfiOrModels         = $false
    MapAssets           = $false
    Android             = $false
    AndroidGraphicOnly  = $false
    Ios                 = $false
    Docs                = $false
    Version             = $false
    ShellScripts        = $false
    PythonScripts       = $false
    Workflows           = $false
}

foreach ($rel in $ChangedFiles) {
    if ($rel -match '^(rust-core/|Cargo\.(toml|lock)$|scripts/verify-core\.ps1$)') {
        $Areas.Rust = $true
    }
    if ($rel -match '^(rust-core/src/ffi/|rust-core/src/models\.rs$|rust-core/uniffi\.toml$|android-app/app/src/main/java/br/ufop/campus/core/uniffi/campus_core\.kt$|ios-app/CampusUFOP/CoreFFI/Generated/|scripts/sync-uniffi-bindings\.ps1$)') {
        $Areas.FfiOrModels = $true
    }
    if ($rel -match '^(rust-core/assets/map_data/|rust-core/src/domain/map/|scripts/check-map-assets\.ps1$)') {
        $Areas.MapAssets = $true
    }
    $isAndroidGraphicAsset = ($rel -match '^android-app/(?:.+/)?res/(?:drawable|mipmap)(?:-[^/]+)?/')
    if ($isAndroidGraphicAsset) {
        $Areas.AndroidGraphicOnly = $true
    } elseif ($rel -match '^(android-app/|scripts/build-apk\.ps1$)') {
        $Areas.Android = $true
    }
    if ($rel -match '^(ios-app/|scripts/check-swift-hygiene\.ps1$|scripts/build-ios-.*\.sh$)') {
        $Areas.Ios = $true
    }
    if ($rel -match '^docs/') {
        $Areas.Docs = $true
    }
    if ($rel -match '^(CHANGELOG\.md$|android-app/app/build\.gradle\.kts$|ios-app/project\.yml$|docs/app\.js$|docs/index\.html$|.*ReleaseNotes(Dialog\.kt|SheetView\.swift)$|scripts/(bump-version\.ps1|extract-release-notes\.py|publish-release\.ps1)$)') {
        $Areas.Version = $true
    }
    if ($rel -match '^scripts/.*\.sh$') {
        $Areas.ShellScripts = $true
    }
    if ($rel -match '^scripts/.*\.py$') {
        $Areas.PythonScripts = $true
    }
    if ($rel -match '^\.github/workflows/.*\.ya?ml$') {
        $Areas.Workflows = $true
    }
}

$ActiveAreas = @($Areas.Keys | Where-Object { $_ -ne "AndroidGraphicOnly" -and $Areas[$_] } | Sort-Object)
$AreaDisplay = if ($ActiveAreas.Count -gt 0) { $ActiveAreas -join ", " } else { "Geral" }

if (-not $SuppressConsole) {
    if ($Compact) {
        Write-Host "[verify-all] mode=$ModeLabel changed=$($ChangedFiles.Count) areas=[$AreaDisplay]" -ForegroundColor Cyan
    } else {
        Write-Host "=================================================================" -ForegroundColor Cyan
        Write-Host " Vida Acadêmica — Verificação Local ($ModeLabel)" -ForegroundColor Cyan
        Write-Host "=================================================================" -ForegroundColor Cyan
        if (-not $Full) {
            if ($ChangedFiles.Count -eq 0) {
                Write-Host "Arquivos alterados detectados: 0 (rodando apenas verificações globais de higiene e versão)." -ForegroundColor Yellow
            } else {
                Write-Host "Arquivos alterados ($($ChangedFiles.Count)): áreas [$AreaDisplay]" -ForegroundColor Cyan
            }
        }
    }
}

$WorkflowYamlValidatorPy = @'
import glob
import re
import sys
from pathlib import Path

files = sorted(set(glob.glob(".github/workflows/*.yml") + glob.glob(".github/workflows/*.yaml")))
if not files:
    print("Nenhum arquivo .github/workflows/*.yml encontrado.", file=sys.stderr)
    sys.exit(1)

try:
    import yaml  # type: ignore
except ImportError:
    yaml = None

if yaml is not None:
    for f in files:
        try:
            with open(f, "r", encoding="utf-8") as fh:
                doc = yaml.safe_load(fh)
        except Exception as exc:
            print(f"{f}: erro de sintaxe YAML: {exc}", file=sys.stderr)
            sys.exit(1)
        if not isinstance(doc, dict) or "jobs" not in doc:
            print(f"{f}: workflow YAML inválido (mapeamento raiz sem chave 'jobs').", file=sys.stderr)
            sys.exit(1)
    print(f"YAML OK via PyYAML ({len(files)} arquivo(s))")
    sys.exit(0)


def strip_inline_comment(s: str) -> str:
    in_sq = False
    in_dq = False
    i = 0
    while i < len(s):
        ch = s[i]
        if in_sq:
            if ch == "'":
                if i + 1 < len(s) and s[i + 1] == "'":
                    i += 2
                    continue
                in_sq = False
        elif in_dq:
            if ch == "\\":
                i += 2
                continue
            if ch == '"':
                in_dq = False
        else:
            if ch == "'":
                in_sq = True
            elif ch == '"':
                in_dq = True
            elif ch == "#" and (i == 0 or s[i - 1].isspace()):
                return s[:i].rstrip()
        i += 1
    return s.rstrip()


def check_quote_and_flow_balance(val: str) -> str | None:
    in_sq = False
    in_dq = False
    brack = 0
    brace = 0
    i = 0
    while i < len(val):
        ch = val[i]
        if in_sq:
            if ch == "'":
                if i + 1 < len(val) and val[i + 1] == "'":
                    i += 2
                    continue
                in_sq = False
        elif in_dq:
            if ch == "\\":
                i += 2
                continue
            if ch == '"':
                in_dq = False
        else:
            if ch == "'":
                in_sq = True
            elif ch == '"':
                in_dq = True
            elif ch == "[":
                brack += 1
            elif ch == "]":
                brack -= 1
                if brack < 0:
                    return "colchete ']' sem abertura correspondente"
            elif ch == "{":
                brace += 1
            elif ch == "}":
                brace -= 1
                if brace < 0:
                    return "chave '}' sem abertura correspondente"
        i += 1
    if in_sq:
        return "aspas simples (') não fechadas"
    if in_dq:
        return 'aspas duplas (") não fechadas'
    if brack != 0:
        return "colchete '[' não fechado"
    if brace != 0:
        return "chave '{' não fechada"
    return None


errors = []
block_header_rx = re.compile(r"(?::|\s*-)\s+[|>][+-]?\d*\s*$")
top_key_rx = re.compile(r'^([A-Za-z0-9_.-]+|"[A-Za-z0-9_.-]+"|\'[A-Za-z0-9_.-]+\')\s*:')
mapping_or_seq_rx = re.compile(r'^(?:-\s*|-\s*$|[^:\s][^:]*:\s*.*|\'[^\']+\'\s*:|"[^"]+"\s*:)')

for f in files:
    try:
        text = Path(f).read_text(encoding="utf-8")
    except Exception as exc:
        errors.append(f"{f}: falha ao ler UTF-8: {exc}")
        continue

    lines = text.splitlines()
    block_parent_indent = None
    top_keys = set()
    open_exprs = 0

    for lineno, raw in enumerate(lines, start=1):
        # Valida balanceamento de expressoes GitHub Actions ${{ ... }} em todo o arquivo
        idx = 0
        while True:
            pos_open = raw.find("${{", idx)
            pos_close = raw.find("}}", idx)
            if pos_open == -1 and pos_close == -1:
                break
            if pos_open != -1 and (pos_close == -1 or pos_open < pos_close):
                open_exprs += 1
                idx = pos_open + 3
            else:
                if open_exprs > 0:
                    open_exprs -= 1
                idx = pos_close + 2

        stripped = raw.strip()
        if not stripped:
            continue

        lead_len = len(raw) - len(raw.lstrip(" \t"))
        lead = raw[:lead_len]

        if block_parent_indent is not None:
            if lead_len > block_parent_indent:
                continue
            block_parent_indent = None

        if "\t" in lead:
            errors.append(f"{f}:{lineno}: caractere TAB usado na indentação (proibido em YAML)")
            continue

        if stripped.startswith("#") or stripped in ("---", "..."):
            continue

        indent = lead_len
        effective = strip_inline_comment(stripped)
        if not effective:
            continue

        if indent == 0:
            m_top = top_key_rx.match(effective)
            if not m_top:
                errors.append(f"{f}:{lineno}: chave de nível raiz inválida: {effective[:60]}")
            else:
                key_name = m_top.group(1).strip("'\"")
                if key_name in top_keys:
                    errors.append(f"{f}:{lineno}: chave raiz duplicada '{key_name}'")
                top_keys.add(key_name)

        if block_header_rx.search(effective):
            block_parent_indent = indent
            continue

        # Checagem de aspas e colchetes/chaves em escalares de linha única
        # (ignora linhas de continuação de escalar simples sem marcador)
        if effective.startswith(("-", "[", "{")) or ":" in effective:
            if ":" in effective and not effective.startswith(("-", "[", "{")):
                _, _, rhs = effective.partition(":")
                rhs_trim = rhs.strip()
                if rhs_trim:
                    err = check_quote_and_flow_balance(rhs_trim)
                    if err:
                        errors.append(f"{f}:{lineno}: {err}")
            else:
                err = check_quote_and_flow_balance(effective)
                if err:
                    errors.append(f"{f}:{lineno}: {err}")

    if open_exprs != 0:
        errors.append(f"{f}: expressão GitHub Actions '${{{{' não fechada com '}}}}'")
    if "jobs" not in top_keys:
        errors.append(f"{f}: chave raiz obrigatória 'jobs' ausente")
    if "on" not in top_keys:
        errors.append(f"{f}: chave raiz obrigatória 'on' ausente")

if errors:
    for e in errors:
        print(f"ERRO YAML: {e}", file=sys.stderr)
    print("Dica: instale PyYAML (pip install pyyaml) para validação YAML 1.1 completa.", file=sys.stderr)
    sys.exit(1)

print(f"YAML OK via validador Python stdlib ({len(files)} arquivo(s); instale PyYAML para parse YAML completo)")
sys.exit(0)
'@

Push-Location $RepoRoot
try {
    # 1. Auditoria de privacidade e arquivos bloqueados (SEMPRE)
    [void](Invoke-TrackedStep -Name "Privacy & Blocked Files" -ShouldRun $true -SkipReason "" -Action {
        $BlockedRx = '(\.(apk|aab|pdf|jks|keystore|p12|pem|key|so|a|xcframework)$|(^|/)jniLibs/|(^|/)local\.properties$|(^|/)\.env($|\..*))'
        $Tracked = & git ls-files
        $Staged = & git diff --cached --name-only
        $FilesToCheck = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::Ordinal)
        foreach ($f in $Tracked) { if ($f) { [void]$FilesToCheck.Add($f) } }
        foreach ($f in $Staged) { if ($f) { [void]$FilesToCheck.Add($f) } }
        foreach ($f in $ChangedFiles) { if ($f) { [void]$FilesToCheck.Add($f) } }

        $BlockedHits = [System.Collections.Generic.List[string]]::new()
        foreach ($f in $FilesToCheck) {
            if ($f -match $BlockedRx -and -not ($f -match '(^|/)\.env\.example$')) {
                $BlockedHits.Add($f)
            }
        }
        if ($BlockedHits.Count -gt 0) {
            throw "Arquivo sensível/binário proibido detectado: $($BlockedHits -join ', ')"
        }

        # Regexes concatenadas para evitar auto-correspondência no git grep
        # Lista completa de 11 domínios alinhada com scripts/check-map-assets.ps1
        $TokenRx = '(gh' + '[pous]_[A-Za-z0-9]{20,}|' + 'AIza' + '[0-9A-Za-z_-]{30,})'
        $EmailRx = '[A-Za-z0-9._%+-]+@(gmail|hotmail|outlook|yahoo|live|icloud|proton|protonmail|uol|bol|terra)\.(com|com\.br|net|org|me)([^A-Za-z0-9_]|$)'
        $WinRx = '[A-Za-z]:' + '\\' + 'Users' + '\\' + '[^\\' + '[:space:]]+'
        $MacRx = '/' + 'Users' + '/' + '[^/' + '[:space:]]+'
        $LinRx = '/' + 'home' + '/' + '[^/' + '[:space:]]+'
        $PathRx = "($WinRx|$MacRx|$LinRx)"

        $TokenRes = Invoke-GitQuiet -GitArgs @("grep", "--untracked", "-n", "-E", $TokenRx, "--", ":!.github/workflows/ci-quality.yml")
        if ($TokenRes.Code -eq 0 -and $TokenRes.Output) {
            throw "Possível token/chave encontrado:`n$($TokenRes.Output -join "`n")"
        }
        $EmailRes = Invoke-GitQuiet -GitArgs @("grep", "--untracked", "-n", "-E", $EmailRx, "--", ":!.github/workflows/ci-quality.yml")
        if ($EmailRes.Code -eq 0 -and $EmailRes.Output) {
            throw "E-mail pessoal encontrado em arquivo rastreado/novo:`n$($EmailRes.Output -join "`n")"
        }
        $PathRes = Invoke-GitQuiet -GitArgs @("grep", "--untracked", "-n", "-E", $PathRx, "--", ":!.github/workflows/ci-quality.yml", ":!AGENTS.md", ":!scripts/build-apk.ps1")
        if ($PathRes.Code -eq 0 -and $PathRes.Output) {
            throw "Caminho local com nome de usuário encontrado:`n$($PathRes.Output -join "`n")"
        }

        $GradlePath = Join-Path (Join-Path (Join-Path $RepoRoot "android-app") "app") "build.gradle.kts"
        $GradleContent = [System.IO.File]::ReadAllText($GradlePath, [System.Text.Encoding]::UTF8)
        if ($GradleContent -notmatch 'applicationId\s*=\s*"io\.github\.nuncamorto\.vidaacademica"') {
            throw "applicationId esperado não encontrado em android-app/app/build.gradle.kts"
        }
        $global:LASTEXITCODE = 0
        Write-Host "[PASS] Higiene de privacidade (11 domínios), arquivos bloqueados e applicationId OK." -ForegroundColor Green
    })

    # 2. Sincronismo de versão (SEMPRE)
    $UseStrictVer = $StrictVersion -or $Full -or $Areas.Version
    [void](Invoke-TrackedStep -Name "Version Sync Check" -ShouldRun $true -SkipReason "" -Action {
        $BumpScript = Join-Path $PSScriptRoot "bump-version.ps1"
        if ($UseStrictVer) {
            & $BumpScript -CheckOnly -Strict
        } else {
            & $BumpScript -CheckOnly
        }
        if ($LASTEXITCODE -ne 0) { throw "bump-version.ps1 -CheckOnly falhou." }
    })

    # 3. Extração estrita de Release Notes (CHANGELOG.md)
    $RunReleaseNotes = $Full -or $Areas.Version
    [void](Invoke-TrackedStep -Name "Release Notes Extraction (--strict)" -ShouldRun $RunReleaseNotes -SkipReason "sem alterações em versão/CHANGELOG" -Action {
        $PyCmd = Get-Command "python" -ErrorAction SilentlyContinue
        if (-not $PyCmd) { $PyCmd = Get-Command "python3" -ErrorAction SilentlyContinue }
        if ($null -eq $PyCmd) { throw "Python 3 não encontrado no PATH para validar scripts/extract-release-notes.py." }
        $ExtractScript = Join-Path $PSScriptRoot "extract-release-notes.py"
        $notesOut = & $PyCmd.Source $ExtractScript --strict
        if ($LASTEXITCODE -ne 0) { throw "extract-release-notes.py --strict falhou." }
        if ([string]::IsNullOrWhiteSpace(($notesOut -join ""))) {
            throw "extract-release-notes.py --strict retornou saída vazia."
        }
        Write-Host "[PASS] extract-release-notes.py --strict OK." -ForegroundColor Green
    })

    # 4. Núcleo Rust (processo filho PowerShell evita NativeCommandError de stderr do cargo no PS 5.1 e isola vcvars64)
    $RunRust = (-not $SkipRust) -and ($Full -or $Areas.Rust -or $Areas.FfiOrModels -or $Areas.MapAssets)
    $RustSkipMsg = if ($SkipRust) { "-SkipRust informado" } else { "sem alterações em Rust/FFI/Mapa" }
    [void](Invoke-TrackedStep -Name "Rust Core (fmt, clippy, test)" -ShouldRun $RunRust -SkipReason $RustSkipMsg -Action {
        $VerifyCore = Join-Path $PSScriptRoot "verify-core.ps1"
        $coreArgs = if ($Compact -or $Json) { @("-Quiet") } else { @() }
        Invoke-ChildPowerShellScript -ScriptPath $VerifyCore -ScriptArgs $coreArgs -FailureLabel "verify-core.ps1"
    })

    # 5. Assets do Mapa 2D & paridade estática UniFFI (privacidade já coberta com 11 domínios na etapa 1)
    $RunMapAssets = $Full -or $Areas.MapAssets -or $Areas.FfiOrModels
    [void](Invoke-TrackedStep -Name "Map Assets & UniFFI Static Check" -ShouldRun $RunMapAssets -SkipReason "sem alterações em Mapa/FFI" -Action {
        $MapCheck = Join-Path $PSScriptRoot "check-map-assets.ps1"
        if ($StrictNative) {
            & $MapCheck -StrictNative -SkipPrivacy
        } else {
            & $MapCheck -SkipPrivacy
        }
        if ($LASTEXITCODE -ne 0) { throw "check-map-assets.ps1 falhou." }
    })

    # 6. Drift determinístico UniFFI (processo filho PowerShell evita NativeCommandError de stderr do cargo sob *>&1 no PS 5.1)
    $RunUniffiSync = (-not $SkipRust) -and ($VerifyUniffiBindings -or $Full -or $Areas.FfiOrModels)
    $UniffiSkipMsg = if ($SkipRust) { "-SkipRust informado" } else { "sem alterações em FFI/models.rs (use -VerifyUniffiBindings para forçar)" }
    [void](Invoke-TrackedStep -Name "UniFFI Bindings Drift Check" -ShouldRun $RunUniffiSync -SkipReason $UniffiSkipMsg -Action {
        $SyncScript = Join-Path $PSScriptRoot "sync-uniffi-bindings.ps1"
        Invoke-ChildPowerShellScript -ScriptPath $SyncScript -ScriptArgs @("-CheckOnly") -FailureLabel "sync-uniffi-bindings.ps1 -CheckOnly"
    })

    # 7. Testes JVM Android
    $RunAndroid = (-not $SkipAndroidTests) -and ($Full -or $Areas.Android -or $Areas.FfiOrModels)
    $AndroidSkipMsg = if ($SkipAndroidTests) {
        "-SkipAndroidTests informado"
    } elseif ($Areas.AndroidGraphicOnly) {
        "apenas assets gráficos Android alterados (res/drawable, mipmap-*)"
    } else {
        "sem alterações em android-app/ ou FFI"
    }
    [void](Invoke-TrackedStep -Name "Android JVM Unit Tests" -ShouldRun $RunAndroid -SkipReason $AndroidSkipMsg -Action {
        $DefaultJavaHome = "C:\Program Files\Android\Android Studio\jbr"
        if (Test-Path -LiteralPath $DefaultJavaHome) {
            $env:JAVA_HOME = $DefaultJavaHome
        }
        if ($env:LOCALAPPDATA) {
            $DefaultAndroidHome = Join-Path $env:LOCALAPPDATA "Android\Sdk"
            if (Test-Path -LiteralPath $DefaultAndroidHome) {
                $env:ANDROID_HOME = $DefaultAndroidHome
                $env:ANDROID_SDK_ROOT = $DefaultAndroidHome
            }
        }
        $AndroidDir = Join-Path $RepoRoot "android-app"
        Push-Location $AndroidDir
        try {
            $gradleWrapper = if ($IsWindows -or ($env:OS -like "*Windows*")) { ".\gradlew.bat" } else { "./gradlew" }
            $offlineArgs = @(":app:testDebugUnitTest", "--no-daemon", "--offline", "--console=plain")
            $onlineArgs = @(":app:testDebugUnitTest", "--no-daemon", "--console=plain")

            $capturedGradle = [System.Collections.Generic.List[string]]::new()
            $prevPrefGradle = $ErrorActionPreference
            $ErrorActionPreference = "Continue"
            try {
                & $gradleWrapper @offlineArgs 2>&1 | ForEach-Object {
                    $ln = if ($_ -is [System.Management.Automation.ErrorRecord]) { $_.ToString() } else { [string]$_ }
                    $capturedGradle.Add($ln)
                    Write-Host $ln
                }
                $gradleCode = $LASTEXITCODE
            } finally {
                $ErrorActionPreference = $prevPrefGradle
            }

            if ($gradleCode -ne 0) {
                $joinedOut = ($capturedGradle -join "`n")
                if (Test-IsGradleOfflineCacheFailure -OutputText $joinedOut) {
                    Write-Warning "Gradle offline falhou por dependência/cache ausente (código $gradleCode); tentando sem --offline..."
                    $prevPrefGradle2 = $ErrorActionPreference
                    $ErrorActionPreference = "Continue"
                    try {
                        & $gradleWrapper @onlineArgs 2>&1 | ForEach-Object {
                            $ln = if ($_ -is [System.Management.Automation.ErrorRecord]) { $_.ToString() } else { [string]$_ }
                            Write-Host $ln
                        }
                        $gradleCode = $LASTEXITCODE
                    } finally {
                        $ErrorActionPreference = $prevPrefGradle2
                    }
                } else {
                    Write-Host "[INFO] Erro de compilação/teste no Gradle (código $gradleCode); fallback online não será executado." -ForegroundColor Yellow
                }
            }
            if ($gradleCode -ne 0) { throw "Gradle :app:testDebugUnitTest falhou (código $gradleCode)." }
        } finally {
            Pop-Location
        }
    })

    # 8. Higiene Swift iOS (processo filho PowerShell evita NativeCommandError de stderr de python/swiftc no PS 5.1)
    $RunIos = $Full -or $Areas.Ios -or $Areas.FfiOrModels
    [void](Invoke-TrackedStep -Name "iOS Swift Hygiene" -ShouldRun $RunIos -SkipReason "sem alterações em ios-app/ ou FFI" -Action {
        $SwiftHygiene = Join-Path $PSScriptRoot "check-swift-hygiene.ps1"
        Invoke-ChildPowerShellScript -ScriptPath $SwiftHygiene -FailureLabel "check-swift-hygiene.ps1"
    })

    # 9. Download Page & Docs Portal
    $RunDocs = $Full -or $Areas.Docs
    [void](Invoke-TrackedStep -Name "Docs JavaScript Check" -ShouldRun $RunDocs -SkipReason "sem alterações em docs/" -Action {
        $NodeCmd = Get-Command "node" -ErrorAction SilentlyContinue
        if ($null -eq $NodeCmd) { throw "'node' não encontrado no PATH." }

        $DocsDir = Join-Path $RepoRoot "docs"
        $DocsPortalDir = Join-Path $DocsDir "docs"

        $jsTargets = @(
            @{ Label = "docs/app.js"; Path = (Join-Path $DocsDir "app.js") },
            @{ Label = "docs/docs/markdown.js"; Path = (Join-Path $DocsPortalDir "markdown.js") },
            @{ Label = "docs/docs/docs.js"; Path = (Join-Path $DocsPortalDir "docs.js") }
        )
        foreach ($jt in $jsTargets) {
            if (-not (Test-Path -LiteralPath $jt.Path -PathType Leaf)) {
                throw "Arquivo JS não encontrado: $($jt.Label)"
            }
            & $NodeCmd.Source --check $jt.Path
            if ($LASTEXITCODE -ne 0) { throw "node --check $($jt.Label) falhou." }
            Write-Host "[PASS] $($jt.Label) válido." -ForegroundColor Green
        }

        $docsIndex = Join-Path $DocsPortalDir "index.html"
        if (-not (Test-Path -LiteralPath $docsIndex -PathType Leaf) -or ((Get-Item -LiteralPath $docsIndex).Length -le 0)) {
            throw "docs/docs/index.html ausente ou vazio."
        }

        $manifestPath = Join-Path $DocsPortalDir "manifest.json"
        if (-not (Test-Path -LiteralPath $manifestPath -PathType Leaf) -or ((Get-Item -LiteralPath $manifestPath).Length -le 0)) {
            throw "docs/docs/manifest.json ausente ou vazio."
        }

        $manifest = ([System.IO.File]::ReadAllText($manifestPath, [System.Text.Encoding]::UTF8)) | ConvertFrom-Json
        $sections = @($manifest.sections)
        if ($null -eq $manifest.sections -or $sections.Count -eq 0) {
            throw "docs/docs/manifest.json sem 'sections' não vazio."
        }

        $docsPortalFull = [System.IO.Path]::GetFullPath($DocsPortalDir)
        if (-not $docsPortalFull.EndsWith([string][System.IO.Path]::DirectorySeparatorChar)) {
            $docsPortalFull += [System.IO.Path]::DirectorySeparatorChar
        }

        $seenIds = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::Ordinal)
        $pageCount = 0
        foreach ($sec in $sections) {
            $pages = @($sec.pages)
            if ($null -eq $sec.pages -or $pages.Count -eq 0) {
                throw "Seção '$($sec.id)' sem 'pages' não vazio em docs/docs/manifest.json."
            }
            foreach ($page in $pages) {
                $pageId = [string]$page.id
                $pageTitle = [string]$page.title
                $pageFile = [string]$page.file
                if ([string]::IsNullOrWhiteSpace($pageId) -or [string]::IsNullOrWhiteSpace($pageTitle) -or [string]::IsNullOrWhiteSpace($pageFile)) {
                    throw "Página com id/title/file vazio em docs/docs/manifest.json."
                }
                if (-not $seenIds.Add($pageId)) {
                    throw "ID de página duplicado em docs/docs/manifest.json: $pageId"
                }

                $relWin = $pageFile.Trim() -replace '/', [string][System.IO.Path]::DirectorySeparatorChar
                $targetFull = [System.IO.Path]::GetFullPath((Join-Path $DocsPortalDir $relWin))
                if (-not $targetFull.StartsWith($docsPortalFull, [System.StringComparison]::OrdinalIgnoreCase)) {
                    throw "Arquivo '$pageFile' em manifest.json escapa de docs/docs/."
                }
                if (-not (Test-Path -LiteralPath $targetFull -PathType Leaf) -or ((Get-Item -LiteralPath $targetFull).Length -le 0)) {
                    throw "Arquivo Markdown ausente ou vazio: docs/docs/$pageFile"
                }
                $pageCount++
            }
        }

        $defaultPage = [string]$manifest.defaultPage
        if ([string]::IsNullOrWhiteSpace($defaultPage) -or (-not $seenIds.Contains($defaultPage))) {
            throw "defaultPage '$defaultPage' não encontrado nos IDs de docs/docs/manifest.json."
        }

        Write-Host "[PASS] Portal docs/docs validado ($($sections.Count) seções, $pageCount páginas)." -ForegroundColor Green
    })

    # 10. Shell scripts iOS (.sh)
    $RunShell = $Full -or $Areas.ShellScripts
    $GitBash = Resolve-NonWslBash
    if ($RunShell -and ($null -eq $GitBash)) {
        [void](Invoke-TrackedStep -Name "iOS Shell Scripts (bash -n)" -ShouldRun $false -SkipReason "bash (Git Bash) não encontrado" -Action {})
    } else {
        [void](Invoke-TrackedStep -Name "iOS Shell Scripts (bash -n)" -ShouldRun $RunShell -SkipReason "sem alterações em scripts/*.sh" -Action {
            & $GitBash -n "scripts/build-ios-xcframework.sh" "scripts/build-ios-ipa.sh"
            if ($LASTEXITCODE -ne 0) { throw "bash -n falhou." }
            Write-Host "[PASS] bash -n OK para scripts/build-ios-*.sh." -ForegroundColor Green
        })
    }

    # 11. Scripts Python (py_compile)
    $RunPython = $Full -or $Areas.PythonScripts
    [void](Invoke-TrackedStep -Name "Python Scripts Syntax" -ShouldRun $RunPython -SkipReason "sem alterações em scripts/*.py" -Action {
        $PyCmd = Get-Command "python" -ErrorAction SilentlyContinue
        if (-not $PyCmd) { $PyCmd = Get-Command "python3" -ErrorAction SilentlyContinue }
        if ($null -eq $PyCmd) { throw "Python 3 não encontrado no PATH." }
        $PyFiles = @(Get-ChildItem -LiteralPath (Join-Path $RepoRoot "scripts") -Filter "*.py" -File | Select-Object -ExpandProperty FullName)
        if ($PyFiles.Count -gt 0) {
            & $PyCmd.Source -m py_compile @PyFiles
            if ($LASTEXITCODE -ne 0) { throw "py_compile falhou." }
        }
        Write-Host "[PASS] py_compile OK ($($PyFiles.Count) arquivo(s))." -ForegroundColor Green
    })

    # 12. Workflows YAML (PyYAML com fallback estrutural em Python stdlib — sem skip silencioso)
    $RunWorkflows = $Full -or $Areas.Workflows
    [void](Invoke-TrackedStep -Name "Workflows YAML Syntax" -ShouldRun $RunWorkflows -SkipReason "sem alterações em .github/workflows/" -Action {
        $PyForYaml = Get-Command "python" -ErrorAction SilentlyContinue
        if (-not $PyForYaml) { $PyForYaml = Get-Command "python3" -ErrorAction SilentlyContinue }
        if ($null -eq $PyForYaml) {
            throw "Python 3 não encontrado no PATH para validar .github/workflows/*.yml. Instale Python 3 (e opcionalmente PyYAML)."
        }
        $WorkflowYamlValidatorPy | & $PyForYaml.Source -
        if ($LASTEXITCODE -ne 0) { throw "Falha ao validar sintaxe YAML dos workflows." }
    })
} finally {
    Pop-Location
}

$PassCount = 0
$FailCount = 0
$SkipCount = 0
$PlanCount = 0
$TotalElapsedMs = 0L

foreach ($r in $Results) {
    $TotalElapsedMs += [long]$r.elapsedMs
    switch ($r.status) {
        "PASS" { $PassCount++ }
        "FAIL" { $FailCount++ }
        "SKIP" { $SkipCount++ }
        "PLAN" { $PlanCount++ }
    }
}

if ($Json) {
    $payload = [ordered]@{
        mode              = $ModeLabel
        planOnly          = [bool]$PlanOnly
        changedFilesCount = $ChangedFiles.Count
        changedFiles      = @($ChangedFiles | Sort-Object)
        activeAreas       = @($ActiveAreas)
        passed            = ($FailCount -eq 0)
        summary           = [ordered]@{
            pass           = $PassCount
            fail           = $FailCount
            skip           = $SkipCount
            plan           = $PlanCount
            totalElapsedMs = $TotalElapsedMs
        }
        steps             = @($Results)
    }
    Write-Output ($payload | ConvertTo-Json -Depth 6)
    if ($FailCount -gt 0) { exit 1 }
    exit 0
}

if ($Compact) {
    if ($PlanOnly) {
        Write-Host "PLAN: scheduled=$PlanCount skipped=$SkipCount" -ForegroundColor Cyan
        exit 0
    }
    if ($FailCount -gt 0) {
        Write-Host "RESULT: FAIL (pass=$PassCount fail=$FailCount skip=$SkipCount total=${TotalElapsedMs}ms)" -ForegroundColor Red
        exit 1
    }
    Write-Host "RESULT: PASS (pass=$PassCount fail=0 skip=$SkipCount total=${TotalElapsedMs}ms)" -ForegroundColor Green
    exit 0
}

Write-Host ""
Write-Host "================ Resumo da Verificação ================" -ForegroundColor Cyan
foreach ($r in $Results) {
    $color = switch ($r.status) {
        "PASS" { "Green" }
        "FAIL" { "Red" }
        "PLAN" { "Cyan" }
        default { "DarkGray" }
    }
    $timeStr = if ($r.status -eq "SKIP" -or $r.status -eq "PLAN") { "-" } else { "$($r.elapsedMs) ms" }
    $line = ("{0,-36} {1,-6} {2,10}" -f $r.name, $r.status, $timeStr)
    if ($r.detail -and $r.status -ne "PASS" -and $r.status -ne "PLAN") {
        $line += "  ($($r.detail))"
    }
    Write-Host $line -ForegroundColor $color
}
Write-Host "=======================================================" -ForegroundColor Cyan

if ($PlanOnly) {
    Write-Host "PLANO: $PlanCount etapa(s) agendada(s), $SkipCount ignorada(s)." -ForegroundColor Cyan
    exit 0
}

if ($FailCount -gt 0) {
    Write-Host "RESULTADO: FALHA ($FailCount verificação(ões) reprovada(s))." -ForegroundColor Red
    exit 1
}

Write-Host "RESULTADO: SUCESSO!" -ForegroundColor Green
exit 0
