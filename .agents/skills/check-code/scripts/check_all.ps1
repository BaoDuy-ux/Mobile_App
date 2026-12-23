param(
    [switch]$StaticOnly,
    [switch]$SkipLint,
    [switch]$SkipAssemble
)

$ErrorActionPreference = "Stop"

$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$repoRoot = (Resolve-Path (Join-Path $scriptDir "..\..\..\..")).Path
Set-Location $repoRoot

$script:PassCount = 0
$script:WarnCount = 0
$script:FailCount = 0

function Write-Result {
    param(
        [string]$Status,
        [string]$Title,
        [string]$Detail = ""
    )
    switch ($Status) {
        "PASS" { $script:PassCount++ }
        "WARN" { $script:WarnCount++ }
        "FAIL" { $script:FailCount++ }
    }
    if ($Detail) {
        Write-Host ("[{0}] {1} -- {2}" -f $Status, $Title, $Detail)
    } else {
        Write-Host ("[{0}] {1}" -f $Status, $Title)
    }
}

Write-Host "============================================================"
Write-Host " Nong San Xanh (Mobile_App) - Code Check & CI Verification"
Write-Host " Repo: $repoRoot"
Write-Host "============================================================"

# --- Phase 1: Git & Static Project Checks ---
Write-Host ""
Write-Host "--- Phase 1: Static Code & Project Checks ---"

# 1.1 Check current branch
$branch = ""
try {
    $branch = (git rev-parse --abbrev-ref HEAD 2>$null).Trim()
} catch {}
if ($branch -eq "main") {
    Write-Result "WARN" "Git branch" "Dang o nhanh 'main'. Nen tach nhanh feat/... hoac fix/... truoc khi push."
} elseif ($branch) {
    Write-Result "PASS" "Git branch" "Dang lam viec tren nhanh '$branch'."
} else {
    Write-Result "WARN" "Git branch" "Khong xac dinh duoc nhanh Git."
}

# 1.2 Check required CI/CD & Progress files
$requiredFiles = @(
    ".github\workflows\android-ci.yml",
    ".github\workflows\android-cd.yml",
    "docs\TIEN-DO-VA-PHAN-CONG.md",
    "gradlew",
    "gradlew.bat"
)
$missingFiles = @()
foreach ($rel in $requiredFiles) {
    if (-not (Test-Path (Join-Path $repoRoot $rel))) {
        $missingFiles += $rel
    }
}
if ($missingFiles.Count -gt 0) {
    Write-Result "FAIL" "CI/CD & project files" ("Thieu tep: " + ($missingFiles -join ", "))
} else {
    Write-Result "PASS" "CI/CD & project files" "Du android-ci.yml, android-cd.yml, tien do va Gradle wrapper."
}

# Gather Kotlin source files
$ktFiles = Get-ChildItem -Path (Join-Path $repoRoot "app\src") -Recurse -File -Include *.kt -ErrorAction SilentlyContinue
$allTextFiles = Get-ChildItem -Path $repoRoot -Recurse -File -Include *.kt,*.kts,*.xml,*.yml,*.yaml,*.md,*.properties -ErrorAction SilentlyContinue |
    Where-Object { $_.FullName -notmatch '\\\.git\\|\\build\\|\\\.gradle\\|\\\.idea\\|\\\.agents\\skills\\check-code\\' }

# 1.3 Merge conflict markers
$conflictHits = @()
foreach ($f in $allTextFiles) {
    $matches = Select-String -Path $f.FullName -Pattern '^(<{7}|={7}|>{7})' -ErrorAction SilentlyContinue
    foreach ($m in $matches) {
        $relPath = $f.FullName.Substring($repoRoot.Length + 1)
        $conflictHits += ("{0}:{1}" -f $relPath, $m.LineNumber)
    }
}
if ($conflictHits.Count -gt 0) {
    Write-Result "FAIL" "Merge conflict markers" ($conflictHits -join "; ")
} else {
    Write-Result "PASS" "Merge conflict markers" "Khong co dau xung dot Git."
}

# 1.4 Sensitive / forbidden tracked files
$trackedForbidden = @()
try {
    $tracked = git ls-files 2>$null
    foreach ($t in $tracked) {
        if ($t -match '(^|/)local\.properties$|\.(keystore|jks|p12)$|google-services\.json$') {
            $trackedForbidden += $t
        }
    }
} catch {}
if ($trackedForbidden.Count -gt 0) {
    Write-Result "FAIL" "Forbidden tracked files" ($trackedForbidden -join ", ")
} else {
    Write-Result "PASS" "Forbidden tracked files" "Khong commit local.properties hoac keystore."
}

# 1.5 Secret patterns in source files
$secretHits = @()
foreach ($f in $allTextFiles) {
    $matches = Select-String -Path $f.FullName -Pattern '(AIza[0-9A-Za-z\-_]{35}|ghp_[0-9A-Za-z]{36}|-----BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY-----)' -ErrorAction SilentlyContinue
    foreach ($m in $matches) {
        $relPath = $f.FullName.Substring($repoRoot.Length + 1)
        $secretHits += ("{0}:{1}" -f $relPath, $m.LineNumber)
    }
}
if ($secretHits.Count -gt 0) {
    Write-Result "FAIL" "Secret scan" ("Phat hien chuoi nghi van bi mat: " + ($secretHits -join "; "))
} else {
    Write-Result "PASS" "Secret scan" "Khong phat hien API key/private key lo lot."
}

# 1.6 Known project compile pitfalls (AppClock.nowMillis, broken Text/Tif, ReminderRow.done, uncollected StateFlow)
$pitfallHits = @()
foreach ($f in $ktFiles) {
    $relPath = $f.FullName.Substring($repoRoot.Length + 1)
    $lines = Get-Content -Path $f.FullName -Encoding UTF8
    for ($i = 0; $i -lt $lines.Count; $i++) {
        $line = $lines[$i]
        $lineNo = $i + 1
        if ($line -match '\bclock\.nowMillis\s*\(') {
            $pitfallHits += ("{0}:{1} dung clock.nowMillis() (dung phai la clock.nowEpochMs())" -f $relPath, $lineNo)
        }
        if ($line -match '\bTif\s*\(' -or $line -match '\belse\s+ext\s*\(') {
            $pitfallHits += ("{0}:{1} loi cu phap Text/Tif" -f $relPath, $lineNo)
        }
        if ($line -match 'operationsViewModel\.uiState\s*$' -or ($line -match 'val\s+opsState\s*=\s*operationsViewModel\.uiState\b' -and $line -notmatch 'collectAsState')) {
            $pitfallHits += ("{0}:{1} opsState chua goi collectAsState()" -f $relPath, $lineNo)
        }
        if ($line -match 'toggleReminder\s*\([^)]*rem\.done') {
            $pitfallHits += ("{0}:{1} ReminderRow khong co thuoc tinh .done" -f $relPath, $lineNo)
        }
    }
}
if ($pitfallHits.Count -gt 0) {
    Write-Result "FAIL" "Known Kotlin/Compose compile pitfalls" ("Phat hien $($pitfallHits.Count) loi:")
    foreach ($hit in $pitfallHits) {
        Write-Host "       - $hit"
    }
} else {
    Write-Result "PASS" "Known Kotlin/Compose compile pitfalls" "Khong phat hien loi API/cu phap noi bo."
}

# 1.7 Non-blocking quality warnings (ERD status drift, hardcoded sale price 0L, nested withTransaction)
function Test-NestedWithTransaction {
    param([string]$SourceText)
    $txDepth = 0
    $braceDepth = 0
    $txBraceStack = New-Object System.Collections.Generic.Stack[int]
    $tokens = [regex]::Matches($SourceText, 'withTransaction\s*\{|\{|\}')
    foreach ($t in $tokens) {
        $val = $t.Value
        if ($val -match '^withTransaction') {
            if ($txDepth -gt 0) { return $true }
            $braceDepth++
            $txDepth++
            $txBraceStack.Push($braceDepth)
        } elseif ($val -eq '{') {
            $braceDepth++
        } elseif ($val -eq '}') {
            if ($txBraceStack.Count -gt 0 -and $txBraceStack.Peek() -eq $braceDepth) {
                [void]$txBraceStack.Pop()
                $txDepth--
            }
            if ($braceDepth -gt 0) { $braceDepth-- }
        }
    }
    return $false
}

$warnHits = @()
foreach ($f in $ktFiles) {
    $relPath = $f.FullName.Substring($repoRoot.Length + 1)
    $raw = Get-Content -Path $f.FullName -Raw -Encoding UTF8
    if (Test-NestedWithTransaction -SourceText $raw) {
        $warnHits += ("{0} co dau hieu long database.withTransaction thua" -f $relPath)
    }
    if ($raw -match 'recordSale\([^)]*totalAmountVnd\s*=\s*0L') {
        $warnHits += ("{0} dang truyen totalAmountVnd = 0L (can o nhap gia ban)" -f $relPath)
    }
    if ($relPath -match '(FarmFullDataLayer|FarmOperationsRepository|FarmBackupManager)\.kt$' -and $raw -match "status\s*=\s*['""](COMPLETED|PAID|VOIDED)['""]") {
        $warnHits += ("{0} dung status COMPLETED/PAID/VOIDED lech ERD (POSTED/VOID/DONE)" -f $relPath)
    }
}
if ($warnHits.Count -gt 0) {
    Write-Result "WARN" "Domain & architecture warnings" ("Co $($warnHits.Count) canh bao ky thuat:")
    foreach ($w in $warnHits) {
        Write-Host "       - $w"
    }
} else {
    Write-Result "PASS" "Domain & architecture warnings" "Khong co canh bao nghiep vu."
}

# --- Phase 2: Gradle CI Mirror ---
if ($StaticOnly) {
    Write-Host ""
    Write-Host "--- Phase 2: Gradle CI Mirror (SKIPPED via -StaticOnly) ---"
} else {
    Write-Host ""
    Write-Host "--- Phase 2: Gradle CI Mirror (Compile + Test + Lint + APK) ---"

    # Resolve Android SDK if not set in env
    if (-not $env:ANDROID_HOME -and -not $env:ANDROID_SDK_ROOT) {
        $defaultSdk = Join-Path $env:LOCALAPPDATA "Android\Sdk"
        if (Test-Path $defaultSdk) {
            $env:ANDROID_HOME = $defaultSdk
            Write-Host "Auto-detected ANDROID_HOME=$defaultSdk"
        }
    }

    function Invoke-GradleStep {
        param(
            [string]$StepName,
            [string[]]$GradleArgs
        )
        Write-Host ""
        Write-Host (">> Running: .\gradlew.bat " + ($GradleArgs -join " "))
        $prevErrorAction = $ErrorActionPreference
        $ErrorActionPreference = "Continue"
        & ".\gradlew.bat" @GradleArgs --no-daemon --console=plain
        $exitCode = $LASTEXITCODE
        $ErrorActionPreference = $prevErrorAction
        if ($exitCode -eq 0) {
            Write-Result "PASS" $StepName
            return $true
        } else {
            Write-Result "FAIL" $StepName ("Gradle exited with code $exitCode")
            return $false
        }
    }

    $compiled = Invoke-GradleStep "Gradle Compile (main + unitTest + androidTest)" @(
        ":app:compileDebugKotlin",
        ":app:compileDebugUnitTestKotlin",
        ":app:compileDebugAndroidTestKotlin"
    )

    if ($compiled) {
        Invoke-GradleStep "Gradle JVM Unit Tests (:app:testDebugUnitTest)" @(":app:testDebugUnitTest") | Out-Null
        if (-not $SkipLint) {
            Invoke-GradleStep "Gradle Android Lint (:app:lintDebug)" @(":app:lintDebug") | Out-Null
        }
        if (-not $SkipAssemble) {
            Invoke-GradleStep "Gradle Assemble Debug APK (:app:assembleDebug)" @(":app:assembleDebug") | Out-Null
        }
    } else {
        Write-Result "WARN" "Remaining Gradle steps" "Bo qua test/lint/assemble vi buoc compile da FAIL."
    }
}

Write-Host ""
Write-Host "============================================================"
Write-Host (" SUMMARY: PASS={0} | WARN={1} | FAIL={2}" -f $script:PassCount, $script:WarnCount, $script:FailCount)
Write-Host "============================================================"

if ($script:FailCount -gt 0) {
    Write-Host "KET QUA: CHUA DAT - Can sua cac muc [FAIL] truoc khi push/PR."
    exit 1
} else {
    Write-Host "KET QUA: DAT - San sang push/PR va kiem tra GitHub Actions CI."
    exit 0
}
