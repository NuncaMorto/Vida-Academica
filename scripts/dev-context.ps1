<#
.SYNOPSIS
    Fast (<1s), bounded-output (<=30 lines) developer context helper for Vida-Academica.
    Compatible with Windows PowerShell 5.1 and PowerShell 7+ (pwsh).

.EXAMPLE
    .\scripts\dev-context.ps1 -Parity DynamicCurriculum
    .\scripts\dev-context.ps1 -Outline android-app/app/src/main/java/br/ufop/campus/ui/navigation/CampusNavigation.kt
    .\scripts\dev-context.ps1 -PreCommit
#>
param(
    [string]$Parity,
    [string]$Outline,
    [switch]$PreCommit
)

$ErrorActionPreference = "Stop"
$MaxOutputLines = 30
$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path

$ExcludedExact = @(
    "Cargo.lock",
    "android-app/app/src/main/java/br/ufop/campus/core/ffi/CampusOfficialSeeds.kt",
    "ios-app/CampusUFOP/CoreFFI/CampusStoreSeeds.swift",
    "ios-app/CampusUFOP/Core/Curriculum/UfopCatalogs.swift",
    "android-app/app/src/main/java/br/ufop/campus/core/uniffi/campus_core.kt"
)

function Test-IsExcludedPath {
    param([string]$RelPath, [switch]$AllowManifest)
    $p = $RelPath.Replace('\', '/').TrimStart('./')
    if ($AllowManifest -and $p -eq "rust-core/assets/map_data/maps/campus_manifest.json") {
        return $false
    }
    if ($ExcludedExact -contains $p) { return $true }
    if ($p.StartsWith("rust-core/assets/map_data/")) { return $true }
    if ($p.StartsWith("ios-app/CampusUFOP/CoreFFI/Generated/")) { return $true }
    if ($p -match '^android-app/app/src/main/assets/.*\.json$') { return $true }
    return $false
}

function Invoke-GitCapture {
    param([string[]]$GitArgs)
    $psi = [System.Diagnostics.ProcessStartInfo]::new()
    $psi.FileName = "git"
    $psi.WorkingDirectory = $RepoRoot
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $psi.UseShellExecute = $false
    $psi.StandardOutputEncoding = [System.Text.Encoding]::UTF8
    $psi.StandardErrorEncoding = [System.Text.Encoding]::UTF8
    $escaped = foreach ($a in $GitArgs) {
        if ($a -match '[\s"]') {
            '"' + ($a -replace '"', '\"') + '"'
        } else {
            $a
        }
    }
    $psi.Arguments = ($escaped -join ' ')
    $proc = [System.Diagnostics.Process]::Start($psi)
    $stdout = $proc.StandardOutput.ReadToEnd()
    $stderr = $proc.StandardError.ReadToEnd()
    $proc.WaitForExit()
    $lines = @()
    if (-not [string]::IsNullOrEmpty($stdout)) {
        $lines = @($stdout -split "`r?`n" | Where-Object { $_ -ne "" })
    }
    return [PSCustomObject]@{
        Code   = $proc.ExitCode
        Lines  = $lines
        Stderr = $stderr.Trim()
    }
}

function Write-Bounded {
    param([System.Collections.Generic.List[string]]$Lines)
    if ($Lines.Count -le $MaxOutputLines) {
        foreach ($l in $Lines) { Write-Output $l }
        return
    }
    for ($i = 0; $i -lt ($MaxOutputLines - 1); $i++) {
        Write-Output $Lines[$i]
    }
    $extra = $Lines.Count - ($MaxOutputLines - 1)
    Write-Output "... (+$extra line(s) truncated; narrow query)"
}

function Trim-Text {
    param([string]$Text, [int]$MaxLen = 96)
    $clean = ($Text -replace '\s+', ' ').Trim()
    if ($clean.Length -gt $MaxLen) {
        return $clean.Substring(0, $MaxLen - 3) + "..."
    }
    return $clean
}

$modeCount = 0
if (-not [string]::IsNullOrWhiteSpace($Parity)) { $modeCount++ }
if (-not [string]::IsNullOrWhiteSpace($Outline)) { $modeCount++ }
if ($PreCommit) { $modeCount++ }

if ($modeCount -ne 1) {
    Write-Output "Usage: .\scripts\dev-context.ps1 (-Parity <term> | -Outline <file> | -PreCommit)"
    exit 1
}

# ============================================================================
# MODE 1: -Parity <term>
# ============================================================================
if (-not [string]::IsNullOrWhiteSpace($Parity)) {
    $term = $Parity.Trim()
    $pathspecs = @(
        "rust-core/src",
        "android-app/app/src",
        "ios-app/CampusUFOP",
        ":!Cargo.lock",
        ":!rust-core/assets/map_data/**",
        ":!android-app/app/src/main/assets/*.json",
        ":!android-app/app/src/main/java/br/ufop/campus/core/ffi/CampusOfficialSeeds.kt",
        ":!ios-app/CampusUFOP/CoreFFI/CampusStoreSeeds.swift",
        ":!ios-app/CampusUFOP/Core/Curriculum/UfopCatalogs.swift",
        ":!android-app/app/src/main/java/br/ufop/campus/core/uniffi/campus_core.kt",
        ":!ios-app/CampusUFOP/CoreFFI/Generated/**"
    )

    $grepArgs = @("grep", "-n", "-I", "-i", "-F", "--", $term, "--") + $pathspecs
    $grep = Invoke-GitCapture -GitArgs $grepArgs

    $lsArgs = @("ls-files", "--") + $pathspecs
    $ls = Invoke-GitCapture -GitArgs $lsArgs

    $buckets = [ordered]@{
        Rust    = [ordered]@{}
        Android = [ordered]@{}
        iOS     = [ordered]@{}
    }

    foreach ($line in $grep.Lines) {
        if ($line -match '^([^:]+):(\d+):(.*)$') {
            $rel = $Matches[1]
            $ln = $Matches[2]
            $snippet = $Matches[3]
            if (Test-IsExcludedPath -RelPath $rel) { continue }
            $plat = if ($rel.StartsWith("rust-core/")) { "Rust" }
                    elseif ($rel.StartsWith("android-app/")) { "Android" }
                    elseif ($rel.StartsWith("ios-app/")) { "iOS" }
                    else { continue }
            if (-not $buckets[$plat].Contains($rel)) {
                $buckets[$plat][$rel] = [PSCustomObject]@{
                    Line    = $ln
                    Count   = 1
                    Snippet = Trim-Text -Text $snippet -MaxLen 52
                }
            } else {
                $buckets[$plat][$rel].Count++
            }
        }
    }

    foreach ($rel in $ls.Lines) {
        if ($rel.IndexOf($term, [System.StringComparison]::OrdinalIgnoreCase) -ge 0) {
            if (Test-IsExcludedPath -RelPath $rel) { continue }
            $plat = if ($rel.StartsWith("rust-core/")) { "Rust" }
                    elseif ($rel.StartsWith("android-app/")) { "Android" }
                    elseif ($rel.StartsWith("ios-app/")) { "iOS" }
                    else { continue }
            if (-not $buckets[$plat].Contains($rel)) {
                $buckets[$plat][$rel] = [PSCustomObject]@{
                    Line    = "1"
                    Count   = 0
                    Snippet = "(filename match)"
                }
            }
        }
    }

    $out = [System.Collections.Generic.List[string]]::new()
    $rCount = $buckets["Rust"].Count
    $aCount = $buckets["Android"].Count
    $iCount = $buckets["iOS"].Count
    $out.Add("[PARITY] '$term' -> Rust:$rCount | Android:$aCount | iOS:$iCount file(s)")

    if (($rCount + $aCount + $iCount) -eq 0) {
        $out.Add("No matches found outside generated/voluminous files.")
        Write-Bounded -Lines $out
        exit 0
    }

    # Reserve 1 summary + 1 header + up to 1 overflow line per active platform
    $active = @("Rust", "Android", "iOS") | Where-Object { $buckets[$_].Count -gt 0 }
    $budget = $MaxOutputLines - 1 - (2 * $active.Count)
    $perPlat = @{}
    foreach ($p in $active) { $perPlat[$p] = [Math]::Floor($budget / $active.Count) }
    $spare = $budget - ($perPlat.Values | Measure-Object -Sum).Sum
    foreach ($p in $active) {
        if ($buckets[$p].Count -le $perPlat[$p]) {
            $spare += ($perPlat[$p] - $buckets[$p].Count) + 1 # no overflow line needed
            $perPlat[$p] = $buckets[$p].Count
        }
    }
    foreach ($p in $active) {
        if ($spare -le 0) { break }
        $need = $buckets[$p].Count - $perPlat[$p]
        if ($need -gt 0) {
            $add = [Math]::Min($need, $spare)
            $perPlat[$p] += $add
            $spare -= $add
        }
    }

    foreach ($plat in @("Rust", "Android", "iOS")) {
        $map = $buckets[$plat]
        if ($map.Count -eq 0) { continue }
        $limit = $perPlat[$plat]
        $shown = 0
        $out.Add("--- $plat ($($map.Count)) ---")
        foreach ($entry in $map.GetEnumerator()) {
            if ($shown -ge $limit) { break }
            $info = $entry.Value
            $hits = if ($info.Count -gt 1) { " [$($info.Count)x]" } else { "" }
            $out.Add("  $($entry.Key):$($info.Line)$hits  $($info.Snippet)")
            $shown++
        }
        $hidden = $map.Count - $shown
        if ($hidden -gt 0) {
            $out.Add("  ... (+$hidden more $plat file(s))")
        }
    }

    Write-Bounded -Lines $out
    exit 0
}

# ============================================================================
# MODE 2: -Outline <file>
# ============================================================================
if (-not [string]::IsNullOrWhiteSpace($Outline)) {
    $rawPath = $Outline.Trim()
    $fullPath = if ([System.IO.Path]::IsPathRooted($rawPath)) {
        [System.IO.Path]::GetFullPath($rawPath)
    } else {
        [System.IO.Path]::GetFullPath((Join-Path $RepoRoot $rawPath))
    }

    if (-not (Test-Path -LiteralPath $fullPath -PathType Leaf)) {
        Write-Output "[OUTLINE] File not found: $rawPath"
        exit 1
    }

    $relPath = $fullPath
    if ($fullPath.StartsWith($RepoRoot, [System.StringComparison]::OrdinalIgnoreCase)) {
        $relPath = $fullPath.Substring($RepoRoot.Length).TrimStart('\', '/').Replace('\', '/')
    } else {
        $relPath = $fullPath.Replace('\', '/')
    }

    if (Test-IsExcludedPath -RelPath $relPath -AllowManifest) {
        Write-Output "[OUTLINE] Blocked by context hygiene (voluminous/generated file): $relPath"
        Write-Output "Use check-map-assets.ps1, sync-uniffi-bindings.ps1 -CheckOnly, or targeted git grep."
        exit 1
    }

    $ext = [System.IO.Path]::GetExtension($fullPath).ToLowerInvariant()
    $fileLines = [System.IO.File]::ReadAllLines($fullPath, [System.Text.Encoding]::UTF8)
    $symbols = [System.Collections.Generic.List[string]]::new()

    $pendingComposable = $false
    for ($i = 0; $i -lt $fileLines.Length; $i++) {
        $ln = $i + 1
        $raw = $fileLines[$i]
        $trimmed = $raw.Trim()
        if ([string]::IsNullOrWhiteSpace($trimmed)) { continue }
        if ($trimmed.StartsWith("//") -or $trimmed.StartsWith("/*") -or $trimmed.StartsWith("*")) { continue }

        $matched = $false
        $prefix = ""

        switch ($ext) {
            ".kt" {
                if ($trimmed -match '^@Composable\b') {
                    $pendingComposable = $true
                    if ($trimmed -match '\bfun\b') {
                        $matched = $true
                        $pendingComposable = $false
                    }
                    continue
                }
                if ($trimmed -match '^(?:(?:public|private|internal|protected|open|abstract|final|sealed|data|enum|value|inline|noinline|crossinline|override|suspend|operator|infix|tailrec|actual|expect|external|companion)\s+)*(class|interface|object|typealias|fun)\b') {
                    $matched = $true
                    if ($pendingComposable -and $Matches[1] -eq "fun") {
                        $prefix = "@Composable "
                    }
                    $pendingComposable = $false
                } elseif (-not $trimmed.StartsWith("@")) {
                    $pendingComposable = $false
                }
            }
            ".swift" {
                if ($trimmed -match '^(?:(?:public|private|fileprivate|internal|open|final|indirect|nonisolated|mutating|nonmutating|override|static|class|convenience|required|async|@\w+(?:\([^)]*\))?)\s+)*(class|struct|enum|protocol|actor|extension|typealias|func|init)\b') {
                    $matched = $true
                }
            }
            ".rs" {
                if ($trimmed -match '^(?:pub(?:\([^)]*\))?\s+)?(?:(?:async|unsafe|const|extern(?:\s+"[^"]+")?)\s+)?(fn|struct|enum|trait|type|mod|impl)\b') {
                    $matched = $true
                }
            }
            ".ps1" {
                if ($trimmed -match '^function\s+[A-Za-z0-9_-]+') { $matched = $true }
            }
            ".py" {
                if ($raw -match '^\s*(?:async\s+)?(def|class)\s+[A-Za-z_]') { $matched = $true }
            }
            { $_ -in @(".js", ".ts") } {
                if ($trimmed -match '^(?:export\s+(?:default\s+)?)?(?:async\s+)?(function|class)\s+[A-Za-z_]') { $matched = $true }
            }
            ".sh" {
                if ($trimmed -match '^(?:function\s+)?[A-Za-z_][A-Za-z0-9_]*\s*\(\s*\)') { $matched = $true }
            }
            default {
                if ($trimmed -match '^#{1,3}\s+') { $matched = $true }
            }
        }

        if ($matched) {
            $sig = ($trimmed -replace '\s*\{.*$', '').Trim()
            $sig = Trim-Text -Text ($prefix + $sig) -MaxLen 88
            $symbols.Add(("L{0,-5} {1}" -f $ln, $sig))
        }
    }

    $out = [System.Collections.Generic.List[string]]::new()
    $out.Add("[OUTLINE] $relPath ($($fileLines.Length) lines, $($symbols.Count) symbols)")
    if ($symbols.Count -eq 0) {
        $out.Add("No declarations matched for extension '$ext'.")
    } else {
        $maxSyms = $MaxOutputLines - 2
        $limit = [Math]::Min($symbols.Count, $maxSyms)
        for ($j = 0; $j -lt $limit; $j++) {
            $out.Add($symbols[$j])
        }
        if ($symbols.Count -gt $maxSyms) {
            $rest = $symbols.Count - $maxSyms
            $out.Add("... (+$rest more symbols; narrow with git grep or StartLine-EndLine)")
        }
    }

    Write-Bounded -Lines $out
    exit 0
}

# ============================================================================
# MODE 3: -PreCommit
# ============================================================================
$out = [System.Collections.Generic.List[string]]::new()
$failures = 0

$branchRes = Invoke-GitCapture -GitArgs @("branch", "--show-current")
$branch = if ($branchRes.Lines.Count -gt 0) { $branchRes.Lines[0] } else { "(detached)" }

$statusRes = Invoke-GitCapture -GitArgs @("status", "--short")
$statusLines = $statusRes.Lines
$out.Add("[GIT] branch=$branch | changed=$($statusLines.Count)")
$maxStatus = 8
for ($i = 0; $i -lt [Math]::Min($statusLines.Count, $maxStatus); $i++) {
    $out.Add("  $($statusLines[$i])")
}
if ($statusLines.Count -gt $maxStatus) {
    $out.Add("  ... (+$($statusLines.Count - $maxStatus) more status entries)")
}

# Blocked paths/extensions check on working tree changes
$blockedHits = [System.Collections.Generic.List[string]]::new()
foreach ($sl in $statusLines) {
    if ($sl.Length -lt 4) { continue }
    $filePart = $sl.Substring(3).Trim().Trim('"')
    if ($filePart -match ' -> (.+)$') { $filePart = $Matches[1].Trim('"') }
    $norm = $filePart.Replace('\', '/')
    if ($norm -match '^(dist/|android-app/app/src/main/jniLibs/|android-app/local\.properties$|\.env)' -or
        $norm -match '\.(apk|aab|so|a|xcframework|pdf|jks|keystore|p12|pem|key)$') {
        $blockedHits.Add($norm)
    }
}
if ($blockedHits.Count -eq 0) {
    $out.Add("[BLOCKED] PASS (0 blocked artifacts/secrets in status)")
} else {
    $failures++
    $sample = ($blockedHits | Select-Object -First 3) -join ", "
    $out.Add("[BLOCKED] FAIL ($($blockedHits.Count)): $sample")
}

# Privacy scan (concatenated regexes avoid self-matching CI git grep checks)
$TokenRx = '(gh' + '[pous]_[A-Za-z0-9]{20,}|' + 'AIza' + '[0-9A-Za-z_-]{30,})'
$EmailRx = '[A-Za-z0-9._%+-]+@(gmail|hotmail|outlook|yahoo|live|icloud|proton|protonmail|uol|bol|terra)\.(com|com\.br|net|org|me)\b'
$WinRx = '[A-Za-z]:' + '\\' + 'Users' + '\\' + '[^\\' + '[:space:]]+'
$MacRx = '/' + 'Users' + '/' + '[^/' + '[:space:]]+'
$LinRx = '/' + 'home' + '/' + '[^/' + '[:space:]]+'
$PathRx = "($WinRx|$MacRx|$LinRx)"

$privacyIssues = [System.Collections.Generic.List[string]]::new()
$tok = Invoke-GitCapture -GitArgs @("grep", "--untracked", "-n", "-E", $TokenRx, "--", ":!.github/workflows/ci-quality.yml")
if ($tok.Code -eq 0 -and $tok.Lines.Count -gt 0) { $privacyIssues.Add("token:$($tok.Lines.Count) ($($tok.Lines[0].Split(':')[0]))") }

$eml = Invoke-GitCapture -GitArgs @("grep", "--untracked", "-n", "-E", $EmailRx, "--", ":!.github/workflows/ci-quality.yml", ":!scripts/check-map-assets.ps1", ":!scripts/verify-all.ps1", ":!scripts/dev-context.ps1")
if ($eml.Code -eq 0 -and $eml.Lines.Count -gt 0) { $privacyIssues.Add("email:$($eml.Lines.Count) ($($eml.Lines[0].Split(':')[0]))") }

$pth = Invoke-GitCapture -GitArgs @("grep", "--untracked", "-n", "-E", $PathRx, "--", ":!.github/workflows/ci-quality.yml", ":!AGENTS.md", ":!scripts/build-apk.ps1")
if ($pth.Code -eq 0 -and $pth.Lines.Count -gt 0) { $privacyIssues.Add("local-path:$($pth.Lines.Count) ($($pth.Lines[0].Split(':')[0]))") }

if ($privacyIssues.Count -eq 0) {
    $out.Add("[PRIVACY] PASS (0 tokens, personal emails, or local user paths)")
} else {
    $failures++
    $out.Add("[PRIVACY] FAIL: " + ($privacyIssues -join "; "))
}

# Version sync check
$verIssues = [System.Collections.Generic.List[string]]::new()
$gradlePath = Join-Path $RepoRoot "android-app\app\build.gradle.kts"
$projectYmlPath = Join-Path $RepoRoot "ios-app\project.yml"
$docsJsPath = Join-Path $RepoRoot "docs\app.js"
$docsHtmlPath = Join-Path $RepoRoot "docs\index.html"
$changelogPath = Join-Path $RepoRoot "CHANGELOG.md"

$verName = ""
$verCode = ""
if (Test-Path -LiteralPath $gradlePath) {
    $gText = [System.IO.File]::ReadAllText($gradlePath, [System.Text.Encoding]::UTF8)
    if ($gText -match '\bversionName\s*=\s*"(\d+\.\d+\.\d+)"') { $verName = $Matches[1] }
    if ($gText -match '\bversionCode\s*=\s*(\d+)') { $verCode = $Matches[1] }
}
if (-not $verName -or -not $verCode) {
    $verIssues.Add("gradle:unreadable")
} else {
    $tag = "v$verName"
    if (Test-Path -LiteralPath $projectYmlPath) {
        $pText = [System.IO.File]::ReadAllText($projectYmlPath, [System.Text.Encoding]::UTF8)
        $mv = [regex]::Matches($pText, 'MARKETING_VERSION:\s*"([^"]+)"')
        $cv = [regex]::Matches($pText, 'CURRENT_PROJECT_VERSION:\s*"([^"]+)"')
        $badMv = @($mv | Where-Object { $_.Groups[1].Value -ne $verName })
        $badCv = @($cv | Where-Object { $_.Groups[1].Value -ne $verCode })
        if ($mv.Count -lt 2 -or $badMv.Count -gt 0) { $verIssues.Add("project.yml:MARKETING_VERSION") }
        if ($cv.Count -lt 2 -or $badCv.Count -gt 0) { $verIssues.Add("project.yml:CURRENT_PROJECT_VERSION") }
    }
    if (Test-Path -LiteralPath $docsJsPath) {
        $jText = [System.IO.File]::ReadAllText($docsJsPath, [System.Text.Encoding]::UTF8)
        if ($jText -notmatch ("const\s+FALLBACK_TAG\s*=\s*""" + [regex]::Escape($tag) + """")) { $verIssues.Add("docs/app.js:FALLBACK_TAG") }
        if ($jText -notmatch ("/releases/tag/" + [regex]::Escape($tag) + """")) { $verIssues.Add("docs/app.js:FALLBACK_URL") }
    }
    if (Test-Path -LiteralPath $docsHtmlPath) {
        $hText = [System.IO.File]::ReadAllText($docsHtmlPath, [System.Text.Encoding]::UTF8)
        if ($hText -notmatch ('id="ver-badge">' + [regex]::Escape($tag) + '\b')) { $verIssues.Add("docs/index.html:#ver-badge") }
        if ($hText -notmatch ('id="latest-release-tag">' + [regex]::Escape($tag) + '<')) { $verIssues.Add("docs/index.html:#latest-release-tag") }
    }
    if (Test-Path -LiteralPath $changelogPath) {
        $topLines = Get-Content -LiteralPath $changelogPath -TotalCount 60 -Encoding UTF8
        $topText = $topLines -join "`n"
        $firstHeading = [regex]::Match($topText, '(?m)^##\s+(?:\[?v?(\d+\.\d+\.\d+)\]?)')
        if (-not $firstHeading.Success -or $firstHeading.Groups[1].Value -ne $verName) {
            $verIssues.Add("CHANGELOG.md:top-version")
        }
        if ($topText -notmatch ("<!--\s*versionCode:\s*" + [regex]::Escape($verCode) + "\s*-->")) {
            $verIssues.Add("CHANGELOG.md:versionCode")
        }
    }
}

if ($verIssues.Count -eq 0) {
    $out.Add("[VERSION] PASS (v$verName / code $verCode aligned across gradle, project.yml, docs, CHANGELOG)")
} else {
    $failures++
    $out.Add("[VERSION] FAIL (v$verName/$verCode): " + ($verIssues -join ", "))
}

$statusWord = if ($failures -eq 0) { "READY" } else { "ACTION_REQUIRED ($failures check(s) failed)" }
$out.Add("[SUMMARY] $statusWord")

Write-Bounded -Lines $out
if ($failures -gt 0) { exit 1 }
exit 0
