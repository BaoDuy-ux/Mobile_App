#!/usr/bin/env bash
set -uo pipefail

STATIC_ONLY=false
SKIP_LINT=false
SKIP_ASSEMBLE=false

for arg in "$@"; do
  case "$arg" in
    --static-only) STATIC_ONLY=true ;;
    --skip-lint) SKIP_LINT=true ;;
    --skip-assemble) SKIP_ASSEMBLE=true ;;
    *)
      echo "Unknown option: $arg"
      echo "Usage: $0 [--static-only] [--skip-lint] [--skip-assemble]"
      exit 2
      ;;
  esac
done

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../../../.." && pwd)"
cd "$REPO_ROOT"

PASS_COUNT=0
WARN_COUNT=0
FAIL_COUNT=0

report() {
  local status="$1"
  local title="$2"
  local detail="${3:-}"
  case "$status" in
    PASS) PASS_COUNT=$((PASS_COUNT + 1)) ;;
    WARN) WARN_COUNT=$((WARN_COUNT + 1)) ;;
    FAIL) FAIL_COUNT=$((FAIL_COUNT + 1)) ;;
  esac
  if [ -n "$detail" ]; then
    echo "[$status] $title -- $detail"
  else
    echo "[$status] $title"
  fi
}

echo "============================================================"
echo " Nong San Xanh (Mobile_App) - Code Check & CI Verification"
echo " Repo: $REPO_ROOT"
echo "============================================================"
echo ""
echo "--- Phase 1: Static Code & Project Checks ---"

# 1.1 Git branch check
BRANCH="$(git rev-parse --abbrev-ref HEAD 2>/dev/null || true)"
if [ "$BRANCH" = "main" ] && [ "${GITHUB_ACTIONS:-}" != "true" ]; then
  report "WARN" "Git branch" "Dang o nhanh 'main'. Nen tach nhanh feat/... hoac fix/... truoc khi push."
elif [ -n "$BRANCH" ]; then
  report "PASS" "Git branch" "Nhanh hien tai: '$BRANCH'."
else
  report "WARN" "Git branch" "Khong xac dinh duoc nhanh Git."
fi

# 1.2 Required CI/CD & progress files
MISSING_FILES=()
for rel in ".github/workflows/android-ci.yml" ".github/workflows/android-cd.yml" "docs/TIEN-DO-VA-PHAN-CONG.md" "gradlew" "gradlew.bat"; do
  if [ ! -f "$rel" ]; then
    MISSING_FILES+=("$rel")
  fi
done
if [ "${#MISSING_FILES[@]}" -gt 0 ]; then
  report "FAIL" "CI/CD & project files" "Thieu tep: ${MISSING_FILES[*]}"
else
  report "PASS" "CI/CD & project files" "Du android-ci.yml, android-cd.yml, tien do va Gradle wrapper."
fi

# 1.3 Merge conflict markers
CONFLICTS="$(grep -rnE '^(<{7}|={7}|>{7})' \
  --include='*.kt' --include='*.kts' --include='*.xml' --include='*.yml' --include='*.yaml' --include='*.md' --include='*.properties' \
  --exclude-dir=.git --exclude-dir=build --exclude-dir=.gradle --exclude-dir=.idea --exclude-dir=check-code \
  . 2>/dev/null || true)"
if [ -n "$CONFLICTS" ]; then
  report "FAIL" "Merge conflict markers" "Phat hien dau xung dot Git:"
  echo "$CONFLICTS" | sed 's/^/       - /'
else
  report "PASS" "Merge conflict markers" "Khong co dau xung dot Git."
fi

# 1.4 Forbidden tracked files
FORBIDDEN="$(git ls-files 2>/dev/null | grep -E '(^|/)local\.properties$|\.(keystore|jks|p12)$|google-services\.json$' || true)"
if [ -n "$FORBIDDEN" ]; then
  report "FAIL" "Forbidden tracked files" "$FORBIDDEN"
else
  report "PASS" "Forbidden tracked files" "Khong commit local.properties hoac keystore."
fi

# 1.5 Secret scan
SECRETS="$(grep -rnE '(AIza[0-9A-Za-z_-]{35}|ghp_[0-9A-Za-z]{36}|-----BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY-----)' \
  --include='*.kt' --include='*.kts' --include='*.xml' --include='*.yml' --include='*.yaml' --include='*.properties' \
  --exclude-dir=.git --exclude-dir=build --exclude-dir=.gradle --exclude-dir=.idea --exclude-dir=check-code \
  . 2>/dev/null || true)"
if [ -n "$SECRETS" ]; then
  report "FAIL" "Secret scan" "Phat hien chuoi nghi van bi mat:"
  echo "$SECRETS" | sed 's/^/       - /'
else
  report "PASS" "Secret scan" "Khong phat hien API key/private key lo lot."
fi

# 1.6 Known project compile pitfalls
PITFALLS=""
add_pitfall() {
  local matches="$1"
  local msg="$2"
  if [ -n "$matches" ]; then
    while IFS= read -r line; do
      PITFALLS="${PITFALLS}       - ${line} (${msg})"$'\n'
    done <<< "$matches"
  fi
}

if [ -d "app/src" ]; then
  add_pitfall "$(grep -rnE '(^|[^A-Za-z0-9_])clock\.nowMillis[[:space:]]*\(' app/src --include='*.kt' 2>/dev/null || true)" "dung clock.nowEpochMs()"
  add_pitfall "$(grep -rnE '(^|[^A-Za-z0-9_])Tif[[:space:]]*\(|(^|[^A-Za-z0-9_])else[[:space:]]+ext[[:space:]]*\(' app/src --include='*.kt' 2>/dev/null || true)" "loi cu phap Text/Tif"
  add_pitfall "$(grep -rnE 'val[[:space:]]+opsState[[:space:]]*=[[:space:]]*operationsViewModel\.uiState([[:space:]]|$)' app/src --include='*.kt' 2>/dev/null | grep -v 'collectAsState' || true)" "thieu collectAsState()"
  add_pitfall "$(grep -rnE 'toggleReminder[[:space:]]*\([^)]*rem\.done' app/src --include='*.kt' 2>/dev/null || true)" "ReminderRow khong co .done"
fi

if [ -n "$PITFALLS" ]; then
  report "FAIL" "Known Kotlin/Compose compile pitfalls" "Phat hien loi API/cu phap noi bo:"
  printf "%s" "$PITFALLS"
else
  report "PASS" "Known Kotlin/Compose compile pitfalls" "Khong phat hien loi API/cu phap noi bo."
fi

# 1.7 Domain & architecture warnings (non-blocking)
WARNINGS=""
if [ -d "app/src" ]; then
  if grep -rnE 'recordSale\([^)]*totalAmountVnd[[:space:]]*=[[:space:]]*0L' app/src --include='*.kt' >/dev/null 2>&1; then
    WARNINGS="${WARNINGS}       - ActivityScreens.kt dang truyen totalAmountVnd = 0L (can o nhap gia ban)"$'\n'
  fi
  for repo_file in \
    "app/src/main/java/com/example/agriculture_management/data/local/FarmFullDataLayer.kt" \
    "app/src/main/java/com/example/agriculture_management/data/repository/FarmOperationsRepository.kt" \
    "app/src/main/java/com/example/agriculture_management/data/repository/FarmBackupManager.kt"; do
    if [ -f "$repo_file" ] && grep -qE "status[[:space:]]*=[[:space:]]*['\"](COMPLETED|PAID|VOIDED)['\"]" "$repo_file"; then
      WARNINGS="${WARNINGS}       - $(basename "$repo_file") dung status COMPLETED/PAID/VOIDED lech ERD (POSTED/VOID/DONE)"$'\n'
    fi
  done
fi

if [ -n "$WARNINGS" ]; then
  report "WARN" "Domain & architecture warnings" "Co canh bao ky thuat:"
  printf "%s" "$WARNINGS"
else
  report "PASS" "Domain & architecture warnings" "Khong co canh bao nghiep vu."
fi

# --- Phase 2: Gradle CI Mirror ---
if [ "$STATIC_ONLY" = true ]; then
  echo ""
  echo "--- Phase 2: Gradle CI Mirror (SKIPPED via --static-only) ---"
else
  echo ""
  echo "--- Phase 2: Gradle CI Mirror (Compile + Test + Lint + APK) ---"
  chmod +x ./gradlew

  run_gradle() {
    local title="$1"
    shift
    echo ""
    echo ">> Running: ./gradlew $*"
    if ./gradlew "$@" --no-daemon --console=plain; then
      report "PASS" "$title"
      return 0
    else
      report "FAIL" "$title" "Gradle command failed"
      return 1
    fi
  }

  if run_gradle "Gradle Compile (main + unitTest + androidTest)" \
      :app:compileDebugKotlin :app:compileDebugUnitTestKotlin :app:compileDebugAndroidTestKotlin; then
    run_gradle "Gradle JVM Unit Tests (:app:testDebugUnitTest)" :app:testDebugUnitTest || true
    if [ "$SKIP_LINT" = false ]; then
      run_gradle "Gradle Android Lint (:app:lintDebug)" :app:lintDebug || true
    fi
    if [ "$SKIP_ASSEMBLE" = false ]; then
      run_gradle "Gradle Assemble Debug APK (:app:assembleDebug)" :app:assembleDebug || true
    fi
  else
    report "WARN" "Remaining Gradle steps" "Bo qua test/lint/assemble vi buoc compile da FAIL."
  fi
fi

echo ""
echo "============================================================"
echo " SUMMARY: PASS=${PASS_COUNT} | WARN=${WARN_COUNT} | FAIL=${FAIL_COUNT}"
echo "============================================================"

if [ "$FAIL_COUNT" -gt 0 ]; then
  echo "KET QUA: CHUA DAT - Can sua cac muc [FAIL] truoc khi push/PR."
  exit 1
else
  echo "KET QUA: DAT - San sang push/PR va kiem tra GitHub Actions CI."
  exit 0
fi
