#!/bin/bash
# Called with an encrypted mise environment containing HEIMDALL_P12 and HEIMDALL_PASS.
set -euo pipefail
umask 077
cd "$(dirname "$0")"
: "${HEIMDALL_PASS:?Missing signing password}" "${HEIMDALL_P12:?Missing certificate}"
tmp=$(mktemp -d)
trap 'rm -f "$tmp/key.p12"; rmdir "$tmp"' EXIT
printf %s "$HEIMDALL_P12" | openssl base64 -d -A > "$tmp/key.p12"
unset HEIMDALL_P12
signer="${ANDROID_HOME:?}/build-tools/36.0.0/apksigner"
apk=build/Heimdall.apk
"$signer" sign --ks "$tmp/key.p12" --ks-pass env:HEIMDALL_PASS --out "$apk" build/outputs/apk/release/*-unsigned.apk
"$signer" verify --verbose "$apk"
shasum -a 256 "$apk"
