#!/bin/bash
# CI only: installs the simulator build on an iPhone and an iPad simulator and screenshots a few
# screens in preview mode (sample data). Writes shots/<device>-<screen>.jpg.
set -u
app=$(find build/Build/Products/Debug-iphonesimulator -maxdepth 1 -name "*.app" | head -1)
bid=$(/usr/libexec/PlistBuddy -c "Print CFBundleIdentifier" "$app/Info.plist")
mkdir -p shots
pick() { xcrun simctl list devices available -j | python3 -c "import json,sys;d=json.load(sys.stdin)['devices'];print(next(x['udid'] for k in sorted(d,reverse=True) if 'iOS' in k for x in d[k] if x['name'].startswith('$1')))"; }
for dev in iPhone iPad; do
  u=$(pick "$dev") || continue
  xcrun simctl boot "$u"; xcrun simctl bootstatus "$u" -b >/dev/null
  xcrun simctl install "$u" "$app"
  for s in onboarding home list task orders settings; do
    if [ "$s" = onboarding ]; then xcrun simctl launch "$u" "$bid" >/dev/null; else xcrun simctl launch "$u" "$bid" -MKPreview "$s" >/dev/null; fi
    sleep 7
    xcrun simctl io "$u" screenshot "shots/$dev-$s.png" >/dev/null 2>&1
    xcrun simctl terminate "$u" "$bid" >/dev/null 2>&1
    sips -s format jpeg -s formatOptions 45 -Z 1000 "shots/$dev-$s.png" --out "shots/$dev-$s.jpg" >/dev/null && rm "shots/$dev-$s.png"
  done
  xcrun simctl shutdown "$u"
done
ls -la shots
