#!/usr/bin/env bash
# Uso local o en CI: bash verificar-apk.sh <archivo.apk> [versión esperada]
# Verifica el APK sin instalarlo ni enviarlo a ningún servicio.
set -euo pipefail
export LC_ALL=C
package='com.lumacontrol.cine'
# Certificado público del APK de la versión cine-v3.7.5. Una rotación se revisa por separado.
expected='b3b0a321872fb55e58818e39f03f8e855f2c42827e7220a8aff0d1d737976913'
fail() { printf 'NO VALIDADO. %s\n' "$1" >&2; exit 1; }
if [[ $# -lt 1 || $# -gt 2 || ! -f $1 ]]; then
  printf 'Uso: bash verificar-apk.sh <archivo.apk> [versión esperada]\n' >&2
  exit 2
fi
apk=$1
[[ "$apk" = /* ]] || apk="$PWD/$apk"
sdk=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-"$HOME/Library/Android/sdk"}}
if [[ ! -d "$sdk/build-tools" && -d "$HOME/Android/Sdk" ]]; then sdk="$HOME/Android/Sdk"; fi
tools=${LUMA_BUILD_TOOLS:-}
if [[ -z "$tools" ]]; then
  for dir in "$sdk"/build-tools/*; do
    if [[ -x "$dir/apksigner" && -x "$dir/aapt" ]]; then tools="$dir"; fi
  done
fi
if [[ -n "$tools" ]]; then export PATH="$tools:$PATH"; fi
command -v apksigner >/dev/null && command -v aapt >/dev/null || fail 'Faltan apksigner y aapt de Android SDK Build Tools.'
signature=$(apksigner verify --verbose --print-certs "$apk") || fail 'Android no ha podido verificar la firma del archivo.'
grep -qx 'Number of signers: 1' <<<"$signature" || fail 'Se esperaba un único firmante.'
fingerprint=$(sed -n 's/^Signer #1 certificate SHA-256 digest: //p' <<<"$signature")
[[ "$fingerprint" == "$expected" ]] || fail 'La firma no coincide con la de Luma Cine 3.7.5. Las versiones de prueba usan otra firma.'
meta=$(aapt dump badging "$apk") || fail 'No se ha podido leer el manifiesto.'
actual=$(sed -n "s/^package: name='\\([^']*\\)'.*/\\1/p" <<<"$meta")
[[ "$actual" == "$package" ]] || fail 'Identificador de aplicación inesperado.'
if grep -q '^application-debuggable' <<<"$meta"; then fail 'Esta compilación permite depuración.'; fi
version=$(sed -n "s/^package: .*versionName='\\([^']*\\)'.*/\\1/p" <<<"$meta")
[[ "$version" =~ ^[0-9]+(\.[0-9]+){1,2}$ ]] || fail 'La versión no corresponde al formato de publicación.'
[[ $# -lt 2 || "$version" == "$2" ]] || fail 'La versión del APK no coincide con la esperada.'
printf 'Firma válida de Luma Cine %s (%s)\nCertificado SHA-256: %s\n' "$version" "$actual" "$fingerprint"
