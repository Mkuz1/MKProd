#!/bin/bash
# CI only: prints a screenshot as base64 notice annotations (≤60k chars each) so it can be read
# back through the check-runs API. usage: shot-notice.sh <jpg>
f=$1; n=$(basename "$f" .jpg)
base64 -i "$f" | tr -d '\n' | fold -w 60000 | nl -v0 | while read -r i chunk; do echo "::notice title=shot $n $i::$chunk"; done
