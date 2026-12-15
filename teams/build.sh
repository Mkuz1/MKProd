#!/usr/bin/env bash
# Builds the Microsoft Teams app package (upload it in Teams › Apps › Manage your apps ›
# Upload an app, or in the Teams Developer Portal / Teams admin center).
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p dist
VERSION=$(node -p "require('./manifest.json').version")
OUT="dist/MK-Prod-Teams-${VERSION}.zip"
rm -f "$OUT"
# The three files must sit at the root of the zip, not in a folder.
zip -X -j "$OUT" manifest.json color.png outline.png >/dev/null
echo "$OUT"
