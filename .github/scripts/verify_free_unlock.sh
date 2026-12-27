#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
ANDROID="$ROOT/android"
JAVA_DIR="$ANDROID/app/src/main/java"
BILLING_DIR="$JAVA_DIR/io/github/novimaksim/neopods/billing"
STRINGS="$ANDROID/app/src/main/res/values/strings.xml"

fail=0

fail_msg() {
  echo "FAIL: $*"
  fail=1
}

fail_if_exists() {
  if [[ -e "$1" ]]; then
    fail_msg "forbidden file exists: ${1#$ROOT/}"
  fi
}

fail_if_matches() {
  local pattern="$1"
  local path="$2"
  local matches
  if matches=$(grep -RInE -- "$pattern" "$path" 2>/dev/null); then
    fail_msg "forbidden pattern '$pattern' found:"
    echo "$matches"
  fi
}

require_match() {
  local pattern="$1"
  local file="$2"
  local description="$3"
  if [[ ! -f "$file" ]] || ! grep -qE -- "$pattern" "$file"; then
    fail_msg "missing $description in ${file#$ROOT/} (pattern: $pattern)"
  fi
}

# 1. Paid billing providers must stay removed.
fail_if_exists "$BILLING_DIR/PlayBillingProvider.kt"
fail_if_exists "$BILLING_DIR/FOSSBillingProvider.kt"
fail_if_exists "$BILLING_DIR/BillingProviderFactory.kt"

# 2. No traces of Play Billing / GitHub Sponsors payments in app code.
fail_if_matches "com\.android\.billingclient|BillingClient|PlayBillingProvider|FOSSBillingProvider|BillingProviderFactory" "$JAVA_DIR"
fail_if_matches "sponsors/kavishdevar|billing@kavish\.xyz" "$JAVA_DIR"
fail_if_matches "restorePurchases|queryPurchases|timeUntilFOSSPremiumExpiry|restore_purchases" "$JAVA_DIR"
fail_if_matches "fun purchase\(|\.purchase\(|\.price\b" "$JAVA_DIR"

# 3. No billing dependency in Gradle files.
if grep -qE "libs\.billing|com\.android\.billingclient|billing-ktx|^billing[[:space:]]*=" "$ANDROID/app/build.gradle.kts" "$ANDROID/gradle/libs.versions.toml"; then
  fail_msg "billing dependency found in Gradle config"
  grep -nE "libs\.billing|com\.android\.billingclient|billing-ktx|^billing[[:space:]]*=" "$ANDROID/app/build.gradle.kts" "$ANDROID/gradle/libs.versions.toml" || true
fi

# 4. Our free-unlock implementation must be present.
require_match "fun unlockAll\(\)" "$BILLING_DIR/BillingProvider.kt" "unlockAll() in BillingProvider"
require_match "all_features_unlocked" "$BILLING_DIR/LocalBillingProvider.kt" "persisted all_features_unlocked flag in LocalBillingProvider"
require_match "fun unlockAll\(\)" "$BILLING_DIR/LocalBillingProvider.kt" "unlockAll() in LocalBillingProvider"
require_match "LocalBillingProvider\(this\)" "$JAVA_DIR/io/github/novimaksim/neopods/NeoPodsApplication.kt" "LocalBillingProvider initialization"
require_match "viewModel\.unlockAll\(\)" "$JAVA_DIR/io/github/novimaksim/neopods/presentation/screens/PurchaseScreen.kt" "unlockAll() call in PurchaseScreen"
require_match "R\.string\.unlock_dialog_message" "$JAVA_DIR/io/github/novimaksim/neopods/presentation/screens/PurchaseScreen.kt" "unlock dialog in PurchaseScreen"
require_match "fun unlockAll\(\)" "$JAVA_DIR/io/github/novimaksim/neopods/presentation/viewmodel/PurchaseViewModel.kt" "unlockAll() in PurchaseViewModel"

# 5. Dialog strings must be present.
if [[ ! -f "$STRINGS" ]]; then
  fail_msg "missing default strings.xml"
else
  require_match 'name="unlock_dialog_message"' "$STRINGS" "unlock_dialog_message string"
  require_match 'Вы реально думали, что я буду брать с вас деньги\?' "$STRINGS" "unlock dialog message text"
  require_match 'name="unlock_dialog_confirm"' "$STRINGS" "unlock_dialog_confirm string"
  require_match 'name="buy_features"' "$STRINGS" "buy_features string"
fi

if [[ "$fail" -ne 0 ]]; then
  echo "Free-unlock verification failed. Refusing to build APK."
  exit 1
fi

echo "Free-unlock verification passed: paid billing is removed and free unlock is intact."
