# MK Prod for iPhone and iPad

A native SwiftUI app: the **same code as the Mac app** (`Sources/MKProd`), built for iPhone and
iPad (iOS 17 or newer). Same account, same end-to-end encrypted workspace, synced within seconds.
Project file in `ios/project.yml`, built by `.github/workflows/ios.yml`. The Mac App Store copy is
the same build through Mac Catalyst.

## Three ways to get it on an iPhone

Apple only lets an iPhone install apps that are signed by an Apple Developer account. That
decides which route works for you.

### 1. The website instead of the app

On the iPhone or iPad, open **https://mkprod.mk-uz02.workers.dev** in **Safari** →
**Share** → **Add to Home Screen**.

### 2. The native app for the whole team: TestFlight (recommended)

Needs the Apple Developer Program ($99/year, developer.apple.com/programs). One-time setup:

1. **App Store Connect → Apps → +** → New App: platform iOS, name *MK Prod*, bundle ID
   `com.mkoussa.mkprod` (register it under Certificates, Identifiers & Profiles → Identifiers if
   it isn't offered), SKU `mkprod`.
2. **Users and Access → Integrations → App Store Connect API → Team Keys → +**: name
   *GitHub*, access **App Manager**. Download the `.p8` file (once only) and note the **Key ID**
   and the **Issuer ID** shown above the list.
3. Your **Team ID**: developer.apple.com → Account → Membership details.
4. GitHub → repository → **Settings → Secrets and variables → Actions**, add:

| Secret | Value |
|---|---|
| `APPLE_TEAM_ID` | the Team ID (it may already exist from the Mac signing setup) |
| `ASC_KEY_ID` | the Key ID |
| `ASC_ISSUER_ID` | the Issuer ID |
| `ASC_KEY_P8_B64` | on a Mac: `base64 -i AuthKey_XXXX.p8 \| pbcopy`, then paste |

5. **Actions → iOS app → Run workflow.** The app is signed and uploaded; after Apple's
   automatic check (10–30 minutes) it appears in App Store Connect → TestFlight. Add the team
   under **Internal Testing** (up to 100 people, no review); they install it with Apple's
   **TestFlight** app and get every new version automatically.

From there, publishing to the App Store is a form in App Store Connect (screenshots, privacy
answers) and a review.

### 3. Without a paid account: sideload the .ipa

Each GitHub release has `MK-Prod-<version>-ios-unsigned.ipa`. Tools such as **Sideloadly** or
**AltStore** (on a Mac or PC) sign it with your own free Apple ID and install it over USB or
Wi-Fi. Apple limits this to 3 apps per device and the signature expires after 7 days, after
which the tool re-signs it. Fine for trying it out; use TestFlight for the team.

## How it is built

- One SwiftUI code base for Mac, iPhone and iPad. The few Mac-only pieces (menu bar extra, global
  quick-add hot key, the self-updater, the Settings window, File menu commands) sit behind
  `#if os(macOS)`. `Sources/MKProd/Platform.swift` gives iPhone and iPad their own versions of
  alerts, file export (share sheet → Save to Files, AirDrop, Mail, Teams), file import (Files
  picker), clipboard and opening links.
- Settings opens as a sheet from the sidebar. The sidebar is the first screen on iPhone; the task
  panel opens as a sheet. iPad shows the sidebar, page and task panel side by side and supports
  Split View and Slide Over.
- Encryption uses Apple's CryptoKit; keys and the session are in the iOS Keychain.
- `mkprod://…` links open a page in the app.
- Debug builds accept `-MKPreview <screen>` (home, list, task, orders, budgets, settings…) to open
  on sample data without signing in; the branch check (`native-check.yml`) uses it for
  simulator screenshots.

## Building it yourself

```bash
brew install xcodegen
cd ios && xcodegen generate && open MKProd.xcodeproj
```

The Xcode project is generated from `ios/project.yml`; don't commit `MKProd.xcodeproj`.
