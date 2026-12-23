#!/usr/bin/env bash
# Creates a fixed debug key for the test APKs and registers it as a repository secret
# (JEEVES_DEBUG_KEYSTORE_B64). Runs only once.
#
#   bash scripts/create-debug-key.sh
#
# Without it, every CI run generates a new debug key: Android refuses to install one test APK
# over the previous one, and the SHA-1 registered in Google Cloud stops matching.
#
# It is a debug key: the password is Android's default ("android") and it does not sign the
# published versions (those use scripts/create-signing-key.sh). Even so it lives in a secret,
# not in the repository: whoever had the key could build an APK that Android would accept over
# the installed test app, with access to its data.
# The files are created in a temporary folder and deleted at the end.
set -euo pipefail

command -v openssl >/dev/null || { echo "openssl must be installed."; exit 1; }
command -v gh >/dev/null || { echo "gh (GitHub CLI) must be installed and logged in."; exit 1; }
secrets="$(gh secret list)"
if grep -q '^JEEVES_DEBUG_KEYSTORE_B64' <<<"$secrets"; then
  echo "JEEVES_DEBUG_KEYSTORE_B64 is already registered. Replacing it changes the SHA-1: nothing was done."
  exit 1
fi

folder="$(mktemp -d)"
trap 'rm -rf "$folder"' EXIT
cd "$folder"
MSYS_NO_PATHCONV=1 openssl req -x509 -newkey rsa:2048 -noenc -sha256 -days 10000 \
  -subj '/C=US/O=Android/CN=Android Debug' -keyout key.tmp -out cert.tmp 2>/dev/null
openssl pkcs12 -export -name androiddebugkey -inkey key.tmp -in cert.tmp \
  -passout pass:android -out debug.keystore
fingerprint="$(openssl x509 -in cert.tmp -noout -fingerprint -sha1)"
cd "$OLDPWD"

base64 -w0 "$folder/debug.keystore" | gh secret set JEEVES_DEBUG_KEYSTORE_B64
echo "Secret JEEVES_DEBUG_KEYSTORE_B64 registered. The next test APKs install over the previous one."
echo "SHA-1 for Google Cloud (docs/google-account.md): ${fingerprint#*=}"
