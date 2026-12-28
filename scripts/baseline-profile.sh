#!/usr/bin/env bash
# Genera el perfil de arranque y scroll (app/src/release/generated/baselineProfiles) y, con
# --measure, compara arranque y scroll con y sin él. Necesita un emulador o teléfono con capturas
# en DCIM/Screenshots. OJO: borra Shoebox de ese dispositivo (y su índice); úsalo solo en uno de prueba.
#
#   scripts/baseline-profile.sh emulator-5580 [--measure]
set -euo pipefail
cd "$(dirname "$0")/.."
[ $# -ge 1 ] || { sed -n '2,7p' "$0"; exit 1; }

export JAVA_HOME="${JAVA_HOME:-$(brew --prefix openjdk@21)/libexec/openjdk.jdk/Contents/Home}"
export ANDROID_HOME="${ANDROID_HOME:-$(brew --prefix)/share/android-commandlinetools}"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"
export ANDROID_SERIAL="$1"

adb uninstall dev.martinvergara.capturas >/dev/null 2>&1 || true
if [ "${2:-}" = "--measure" ]; then
  ./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest
else
  ./gradlew :app:generateReleaseBaselineProfile
fi
