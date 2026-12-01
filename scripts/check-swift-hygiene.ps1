param(
    [switch]$SkipSwiftc
)

$ErrorActionPreference = "Stop"

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$repoRootPrefix = $repoRoot.TrimEnd('\', '/') + [System.IO.Path]::DirectorySeparatorChar
$iosRoot = Join-Path (Join-Path $repoRoot "ios-app") "CampusUFOP"

if (-not (Test-Path -LiteralPath $iosRoot)) {
    Write-Error "iOS source directory not found: $iosRoot"
    exit 1
}

$swiftFiles = Get-ChildItem -Path $iosRoot -Filter "*.swift" -Recurse -File |
    Where-Object {
        $norm = $_.FullName.Replace('\', '/')
        $norm -notmatch '/CoreFFI/Generated/'
    } |
    Sort-Object FullName

if ($swiftFiles.Count -eq 0) {
    Write-Error "No Swift source files found under $iosRoot"
    exit 1
}

function Skip-SwiftStringLiteral {
    param(
        [string]$Source,
        [int]$StartIndex,
        [bool]$IsTriple,
        [int]$Hashes,
        [System.Text.StringBuilder]$Sb
    )
    $n = $Source.Length
    $i = $StartIndex
    $quotePart = if ($IsTriple) { '"""' } else { '"' }
    $hashPart = if ($Hashes -gt 0) { '#' * $Hashes } else { '' }
    $closeDelim = $quotePart + $hashPart
    $interpPrefix = '\' + $hashPart + '('

    while ($i -lt $n) {
        $ch = $Source[$i]

        # String interpolation: \(...) or \#(...)
        if (($i + $interpPrefix.Length) -le $n -and $Source.Substring($i, $interpPrefix.Length) -eq $interpPrefix) {
            [void]$Sb.Append('(')
            $i = Strip-SwiftCodeSegment -Source $Source -StartIndex ($i + $interpPrefix.Length) -StopAtCloseParen $true -Sb $Sb
            continue
        }

        # Escape sequences inside string literals
        if ($ch -eq '\') {
            if ($Hashes -eq 0) {
                if (($i + 1) -lt $n) {
                    if ($Source[$i + 1] -eq "`r" -and ($i + 2) -lt $n -and $Source[$i + 2] -eq "`n") {
                        [void]$Sb.Append("`n")
                        $i += 3
                    } else {
                        if ($Source[$i + 1] -eq "`n") {
                            [void]$Sb.Append("`n")
                        }
                        $i += 2
                    }
                    continue
                }
                $i++
                continue
            } else {
                if (($i + 1 + $Hashes) -le $n -and $Source.Substring($i + 1, $Hashes) -eq $hashPart) {
                    $afterEsc = $i + 1 + $Hashes
                    if ($afterEsc -lt $n) {
                        if ($Source[$afterEsc] -eq "`n") {
                            [void]$Sb.Append("`n")
                        }
                        $i = $afterEsc + 1
                    } else {
                        $i = $afterEsc
                    }
                    continue
                }
                $i++
                continue
            }
        }

        # Closing delimiter
        if (($i + $closeDelim.Length) -le $n -and $Source.Substring($i, $closeDelim.Length) -eq $closeDelim) {
            $i += $closeDelim.Length
            break
        }

        if ($ch -eq "`n") {
            [void]$Sb.Append("`n")
            $i++
            if (-not $IsTriple) {
                break
            }
            continue
        }

        $i++
    }

    return $i
}

function Strip-SwiftCodeSegment {
    param(
        [string]$Source,
        [int]$StartIndex,
        [bool]$StopAtCloseParen,
        [System.Text.StringBuilder]$Sb
    )
    $n = $Source.Length
    $i = $StartIndex
    $parenDepth = 0

    while ($i -lt $n) {
        $c = $Source[$i]

        # Line comment // ...
        if ($c -eq '/' -and ($i + 1) -lt $n -and $Source[$i + 1] -eq '/') {
            $i += 2
            while ($i -lt $n -and $Source[$i] -ne "`n") {
                $i++
            }
            continue
        }

        # Nested block comment /* ... */
        if ($c -eq '/' -and ($i + 1) -lt $n -and $Source[$i + 1] -eq '*') {
            $depth = 1
            $i += 2
            while ($i -lt $n -and $depth -gt 0) {
                if ($Source[$i] -eq '/' -and ($i + 1) -lt $n -and $Source[$i + 1] -eq '*') {
                    $depth++
                    $i += 2
                } elseif ($Source[$i] -eq '*' -and ($i + 1) -lt $n -and $Source[$i + 1] -eq '/') {
                    $depth--
                    $i += 2
                } else {
                    if ($Source[$i] -eq "`n") {
                        [void]$Sb.Append("`n")
                    }
                    $i++
                }
            }
            continue
        }

        # Raw strings #"..."# / #"""..."""#
        if ($c -eq '#') {
            $hashes = 0
            $j = $i
            while ($j -lt $n -and $Source[$j] -eq '#') {
                $hashes++
                $j++
            }
            if ($j -lt $n -and $Source[$j] -eq '"') {
                $isTriple = (($j + 2) -lt $n -and $Source[$j + 1] -eq '"' -and $Source[$j + 2] -eq '"')
                $litStart = $j + $(if ($isTriple) { 3 } else { 1 })
                $i = Skip-SwiftStringLiteral -Source $Source -StartIndex $litStart -IsTriple $isTriple -Hashes $hashes -Sb $Sb
                continue
            }
        }

        # Standard triple-quoted or single-line string literal
        if ($c -eq '"') {
            $isTriple = (($i + 2) -lt $n -and $Source[$i + 1] -eq '"' -and $Source[$i + 2] -eq '"')
            $litStart = $i + $(if ($isTriple) { 3 } else { 1 })
            $i = Skip-SwiftStringLiteral -Source $Source -StartIndex $litStart -IsTriple $isTriple -Hashes 0 -Sb $Sb
            continue
        }

        if ($StopAtCloseParen) {
            if ($c -eq '(') {
                $parenDepth++
            } elseif ($c -eq ')') {
                if ($parenDepth -eq 0) {
                    [void]$Sb.Append(')')
                    return ($i + 1)
                }
                $parenDepth--
            }
        }

        if ($c -ne "`r") {
            [void]$Sb.Append($c)
        }
        $i++
    }

    return $i
}

function Strip-SwiftCommentsAndStrings([string]$Source) {
    $sb = [System.Text.StringBuilder]::new($Source.Length)
    [void](Strip-SwiftCodeSegment -Source $Source -StartIndex 0 -StopAtCloseParen $false -Sb $sb)
    return $sb.ToString()
}

function Test-SwiftDelimitersBalanced {
    param(
        [string]$SanitizedCode,
        [string]$RelPath,
        [System.Collections.Generic.List[string]]$Violations
    )
    $stack = [System.Collections.Generic.List[hashtable]]::new()
    $lineNo = 1

    for ($idx = 0; $idx -lt $SanitizedCode.Length; $idx++) {
        $ch = $SanitizedCode[$idx]
        if ($ch -eq "`n") {
            $lineNo++
            continue
        }

        if ($ch -eq '{' -or $ch -eq '(' -or $ch -eq '[') {
            $expected = switch ($ch) {
                '{' { '}' }
                '(' { ')' }
                '[' { ']' }
            }
            $stack.Add(@{
                Char     = $ch
                Expected = $expected
                Line     = $lineNo
            })
        } elseif ($ch -eq '}' -or $ch -eq ')' -or $ch -eq ']') {
            if ($stack.Count -eq 0) {
                $Violations.Add("${RelPath}:${lineNo}: Unmatched closing '$ch' (delimiter stack underflow)")
                continue
            }

            $top = $stack[$stack.Count - 1]
            if ($top.Expected -eq $ch) {
                $stack.RemoveAt($stack.Count - 1)
                continue
            }

            # Look down the stack for a matching opener to report unclosed inner delimiters accurately
            $matchIdx = -1
            for ($k = $stack.Count - 2; $k -ge 0; $k--) {
                if ($stack[$k].Expected -eq $ch) {
                    $matchIdx = $k
                    break
                }
            }

            if ($matchIdx -ge 0) {
                while ($stack.Count - 1 -gt $matchIdx) {
                    $unclosed = $stack[$stack.Count - 1]
                    $stack.RemoveAt($stack.Count - 1)
                    $Violations.Add("${RelPath}:${lineNo}: Delimiter mismatch — expected '$($unclosed.Expected)' for '$($unclosed.Char)' opened at line $($unclosed.Line), found '$ch'")
                }
                $stack.RemoveAt($stack.Count - 1)
            } else {
                $Violations.Add("${RelPath}:${lineNo}: Delimiter mismatch — expected '$($top.Expected)' for '$($top.Char)' opened at line $($top.Line), found '$ch'")
            }
        }
    }

    for ($k = $stack.Count - 1; $k -ge 0; $k--) {
        $rem = $stack[$k]
        $Violations.Add("${RelPath}:$($rem.Line): Unclosed '$($rem.Char)' (expected '$($rem.Expected)' before end of file)")
    }
}

$kotlinRules = @(
    @{ Name = "Kotlin 'null'";         Pattern = '\bnull\b' }
    @{ Name = "Kotlin 'listOf('";      Pattern = '\blistOf\s*\(' }
    @{ Name = "Kotlin 'emptySet('";    Pattern = '\bemptySet\s*\(' }
    @{ Name = "Kotlin 'mutableSetOf('"; Pattern = '\bmutableSetOf\s*\(' }
    @{ Name = "Kotlin 'val' decl";     Pattern = '\bval\s+[A-Za-z_][A-Za-z0-9_]*\s*[:=]' }
    @{ Name = "Kotlin 'Boolean'";      Pattern = '\bBoolean\b' }
    @{ Name = "Kotlin 'Unit'";         Pattern = '\bUnit\b' }
)

function Resolve-PythonCommand {
    $isUnix = ($null -ne $IsLinux -and $IsLinux) -or ($null -ne $IsMacOS -and $IsMacOS)
    $candidates = if ($isUnix) {
        @(
            @{ Name = "python3"; PrefixArgs = @() }
            @{ Name = "python";  PrefixArgs = @() }
        )
    } else {
        @(
            @{ Name = "python";  PrefixArgs = @() }
            @{ Name = "python3"; PrefixArgs = @() }
            @{ Name = "py";      PrefixArgs = @("-3") }
        )
    }

    foreach ($cand in $candidates) {
        $cmd = Get-Command $cand.Name -ErrorAction SilentlyContinue
        if ($null -eq $cmd) { continue }
        $prevEap = $ErrorActionPreference
        $ErrorActionPreference = "Continue"
        try {
            $prefix = @($cand.PrefixArgs)
            & $cmd.Source @prefix --version 2>&1 | Out-Null
            if ($LASTEXITCODE -eq 0) {
                return @{
                    Source     = $cmd.Source
                    PrefixArgs = $prefix
                }
            }
        } catch {
            # Ignore broken OS aliases (e.g. Windows Store python3 stub)
        } finally {
            $ErrorActionPreference = $prevEap
        }
    }
    return $null
}

$violations = [System.Collections.Generic.List[string]]::new()
$swiftc = if (-not $SkipSwiftc) { Get-Command swiftc -ErrorAction SilentlyContinue } else { $null }

$coreMapCount = 0
$featuresMapCount = 0

foreach ($file in $swiftFiles) {
    $relPath = $file.FullName.Substring($repoRootPrefix.Length).Replace('\', '/')
    if ($relPath -match '/Core/Map/[^/]+\.swift$') { $coreMapCount++ }
    if ($relPath -match '/Features/Map/[^/]+\.swift$') { $featuresMapCount++ }

    $raw = [System.IO.File]::ReadAllText($file.FullName, [System.Text.Encoding]::UTF8)
    $sanitized = Strip-SwiftCommentsAndStrings $raw

    Test-SwiftDelimitersBalanced -SanitizedCode $sanitized -RelPath $relPath -Violations $violations

    # Check line-by-line for Kotlinisms
    $lines = $sanitized -split "`n"
    for ($ln = 0; $ln -lt $lines.Length; $ln++) {
        $lineText = $lines[$ln]
        if ([string]::IsNullOrWhiteSpace($lineText)) { continue }
        foreach ($rule in $kotlinRules) {
            if ($lineText -match $rule.Pattern) {
                $violations.Add("${relPath}:$($ln + 1): Detected $($rule.Name) -> $($lineText.Trim())")
            }
        }
    }
}

# Single-batch swiftc -parse invocation (1 process for all Swift files instead of N per-file calls)
if ($null -ne $swiftc) {
    $swiftPaths = @($swiftFiles | ForEach-Object { $_.FullName })
    $prevEap = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $swiftcOutput = & $swiftc.Source -parse @swiftPaths 2>&1
        $swiftcExit = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $prevEap
    }
    if ($swiftcExit -ne 0) {
        $detail = ($swiftcOutput | ForEach-Object { $_.ToString() }) -join "`n"
        if ([string]::IsNullOrWhiteSpace($detail)) {
            $violations.Add("swiftc -parse batch check ($($swiftPaths.Count) files) exited with code $swiftcExit")
        } else {
            $violations.Add("swiftc -parse batch check ($($swiftPaths.Count) files) exited with code ${swiftcExit}:`n$detail")
        }
    }
}

# Static Swift symbol / shift-left validator (always runs, including with -SkipSwiftc)
$symbolScript = Join-Path $PSScriptRoot "check-swift-symbols.py"
if (-not (Test-Path -LiteralPath $symbolScript)) {
    $violations.Add("Required Swift symbol checker not found: scripts/check-swift-symbols.py")
} else {
    $pyCmd = Resolve-PythonCommand
    if ($null -eq $pyCmd) {
        $violations.Add("Python 3 runtime not found in PATH; unable to run scripts/check-swift-symbols.py")
    } else {
        $prevEap = $ErrorActionPreference
        $ErrorActionPreference = "Continue"
        try {
            $pyArgs = @($pyCmd.PrefixArgs) + @($symbolScript, "--root", $repoRoot)
            $symbolOutput = & $pyCmd.Source @pyArgs 2>&1
            $symbolExit = $LASTEXITCODE
        } finally {
            $ErrorActionPreference = $prevEap
        }
        $symbolLines = @($symbolOutput | ForEach-Object { $_.ToString() } | Where-Object { -not [string]::IsNullOrWhiteSpace($_) })
        if ($symbolExit -ne 0) {
            foreach ($line in $symbolLines) {
                if ($line -notmatch '^\[FAIL\]') {
                    $violations.Add($line)
                }
            }
            if ($symbolLines.Count -eq 0) {
                $violations.Add("scripts/check-swift-symbols.py exited with code $symbolExit")
            }
        } else {
            foreach ($line in $symbolLines) {
                Write-Host $line
            }
        }
    }
}

if ($coreMapCount -le 0) {
    $violations.Add("Expected > 0 Swift files scanned under ios-app/CampusUFOP/Core/Map/, found $coreMapCount.")
}
if ($featuresMapCount -le 0) {
    $violations.Add("Expected > 0 Swift files scanned under ios-app/CampusUFOP/Features/Map/, found $featuresMapCount.")
}

Write-Host "Scanned $($swiftFiles.Count) Swift files under ios-app/CampusUFOP (excluding CoreFFI/Generated/; Core/Map=$coreMapCount, Features/Map=$featuresMapCount)."
if ($null -eq $swiftc) {
    Write-Host "[INFO] swiftc skipped or not found in PATH; executed lexical Swift hygiene, delimiter stack checks ({}, (), []), and static symbol/resource checks."
} else {
    Write-Host "[INFO] Verified native syntax via single-batch swiftc -parse ($($swiftFiles.Count) files)."
}

if ($violations.Count -gt 0) {
    foreach ($v in $violations) {
        Write-Host "[FAIL] $v" -ForegroundColor Red
    }
    Write-Error "Swift hygiene check failed with $($violations.Count) issue(s)."
    exit 1
}

Write-Host "[PASS] Swift hygiene check passed with 0 issues." -ForegroundColor Green
exit 0
