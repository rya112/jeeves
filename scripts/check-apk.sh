#!/usr/bin/env bash
# Checks what goes into the APK, against closed lists: whatever a library brings in without
# notice fails here.
# - permissions: only the expected ones (no access to the device's calendar, contacts or accounts);
# - components other apps can reach: only the expected ones;
# - no cloud backup, HTTPS only, not debuggable (except the "debug" APK), signed.
# Also prints the certificate: the SHA-1 goes into the Google Cloud registration
# (docs/google-account.md).
#
#   check-apk.sh <apk> [debug]
set -euo pipefail

apk="$1"
kind="${2:-release}"
package=io.github.rya112.jeeves
aapt2="$(find "$ANDROID_HOME/build-tools" -maxdepth 2 -name aapt2 | sort -V | tail -1)"

fail() {
  echo "check-apk: $1"
  exit 1
}

# Prints the lines of the first list that are not in the second.
unexpected() {
  comm -23 <(sort -u <<<"$1") <(sort -u <<<"$2")
}

permissions="$("$aapt2" dump permissions "$apk" | sed -nE "s/^uses-permission[^:]*: name='([^']+)'.*/\1/p")"
expected_permissions="android.permission.INTERNET
android.permission.POST_NOTIFICATIONS
android.permission.RECEIVE_BOOT_COMPLETED
android.permission.SCHEDULE_EXACT_ALARM
$package.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
echo "permissions:"; echo "$permissions"
grep -q INTERNET <<<"$permissions" || fail "could not read the permissions"
extra="$(unexpected "$permissions" "$expected_permissions")"
[ -z "$extra" ] || fail "permission that should not be there: $extra"

manifest="$("$aapt2" dump xmltree --file AndroidManifest.xml "$apk")"
exported="$(awk '
  /E: / { inside = $0 ~ /E: (activity|activity-alias|service|receiver|provider) /; name = "" }
  inside && /android:name\(/ { split($0, part, "\""); name = part[2] }
  inside && /android:exported\(/ && /=true/ { print name }
' <<<"$manifest")"
# Besides the app's screen: the two from libraries, which only the system and Google Play
# Services can call (android:permission).
expected_exported="$package.MainActivity
androidx.profileinstaller.ProfileInstallReceiver
com.google.android.gms.auth.api.signin.RevocationBoundService"
echo "reachable by other apps:"; echo "$exported"
grep -q MainActivity <<<"$exported" || fail "could not read the components"
extra="$(unexpected "$exported" "$expected_exported")"
[ -z "$extra" ] || fail "component that should not be exported: $extra"

grep -q '=false' <<<"$(grep 'android:allowBackup(' <<<"$manifest")" || fail "Android's automatic backup is allowed"
grep -q 'android:networkSecurityConfig(' <<<"$manifest" || fail "without the app's network configuration (HTTPS only)"
if grep -q '=true' <<<"$(grep 'android:usesCleartextTraffic(' <<<"$manifest" || true)"; then fail "unencrypted traffic is allowed"; fi
if [ "$kind" != debug ] && grep -q '=true' <<<"$(grep 'android:debuggable(' <<<"$manifest" || true)"; then fail "debuggable"; fi

certificates="$("$(dirname "$aapt2")/apksigner" verify --print-certs "$apk")" || fail "invalid signature"
grep -E 'SHA-(1|256)' <<<"$certificates"
