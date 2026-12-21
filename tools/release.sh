#!/bin/bash
# Puts the version in gradle.properties on GitHub: the code on main, and the built jar as release v<version>.
# Run after every build: tools/release.sh "What changed"
set -euo pipefail
cd "$(dirname "$0")/.."
v=$(grep '^mod_version=' gradle.properties | cut -d= -f2 | tr -d '[:space:]')
jar="build/libs/wishes-$v.jar"
[ -f "$jar" ] || { echo "No $jar yet. Build it first."; exit 1; }
git add -A
if ! git diff --cached --quiet; then
  git commit -q -m "Wishes $v${1:+: $1}" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
fi
git push -q origin main
# Same version built again: the jar is replaced, the release stays.
if gh release view "v$v" >/dev/null 2>&1; then
  gh release upload "v$v" "$jar" --clobber
else
  gh release create "v$v" "$jar" --title "Wishes $v" --notes "" --target main
fi
gh release view "v$v" --json url -q .url
