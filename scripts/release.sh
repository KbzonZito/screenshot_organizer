#!/usr/bin/env bash
# Publica una versión probada: fija la versión, fecha su sección del CHANGELOG, hace commit,
# etiqueta y sube. GitHub Actions compila el APK y crea la release.
#
#   scripts/release.sh 0.2.0
#   scripts/release.sh 0.2.0-rc.1   (de prueba: GitHub la marca como pre-release)
set -euo pipefail
cd "$(dirname "$0")/.."

VERSION="${1:?Uso: scripts/release.sh MAJOR.MINOR.PATCH[-rc.N]}"
[[ "$VERSION" =~ ^[0-9]+\.[0-9]{1,2}\.[0-9]{1,2}(-(alpha|beta|rc)\.[0-9]{1,2})?$ ]] || { echo "Versión inválida: $VERSION" >&2; exit 1; }
[ "$(git branch --show-current)" = main ] || { echo "Hay que estar en main" >&2; exit 1; }
[ -z "$(git status --porcelain)" ] || { echo "Hay cambios sin commitear" >&2; exit 1; }
git rev-parse "v$VERSION" >/dev/null 2>&1 && { echo "La versión v$VERSION ya existe" >&2; exit 1; }

# La sección [Unreleased] pasa a ser la nota de esta versión
notes() { awk '/^## \[Unreleased\]/{p=1; next} /^## /{p=0} p' "$1" | grep -c '^- ' || true; }
[ "$(notes CHANGELOG.md)" -gt 0 ] || { echo "CHANGELOG.md no tiene nada en [Unreleased]" >&2; exit 1; }
[ "$(notes CHANGELOG.md)" = "$(notes CHANGELOG.en.md)" ] || { echo "Los dos CHANGELOG no tienen las mismas novedades en [Unreleased]" >&2; exit 1; }

sed -i '' "s/^appVersion=.*/appVersion=$VERSION/" gradle.properties
TODAY=$(date +%Y-%m-%d)
for f in CHANGELOG.md CHANGELOG.en.md; do
  awk -v v="$VERSION" -v d="$TODAY" '
    /^## \[Unreleased\]/ { print; print ""; print "## [" v "] - " d; next }
    { print }
  ' "$f" > "$f.tmp" && mv "$f.tmp" "$f"
done

git add gradle.properties CHANGELOG.md CHANGELOG.en.md
git commit -m "Release v$VERSION"
git tag -a "v$VERSION" -m "Shoebox $VERSION"
git push origin main "v$VERSION"
echo "Publicado v$VERSION. GitHub Actions creará la release con el APK en unos minutos."
