# MK Prod: project status

_Source of truth for this app's claude.ai chat. As of 2026-12-15._

Team workspace for tasks, budgets, orders and contracts (project management + procurement), end-to-end encrypted, one data set on every platform.

## Current state

| | |
|---|---|
| Version | **1.5.0** on every platform (single `VERSION` file; `scripts/release.sh` bumps it) |
| Platforms | Mac (SwiftUI, universal), Windows (.exe, per user), Android (.apk, foldables), iPhone/iPad, Web |
| Downloads | GitHub releases in this repo, one tag per platform (`mac-v1.5.0`, `windows-v1.5.0`, `ios-v1.5.0`, …) |
| Web app + sync server | Cloudflare Worker + D1 at **https://mkprod.mk-uz02.workers.dev** (`web/`, deploys via `deploy.yml`) |
| Landing page | **https://mkprod.pages.dev** (`landing/`, deploys via `pages.yml` to Pages project `mkprod`) |
| App Store / Play | Not listed. iPhone is sideload IPA / TestFlight once Apple secrets are set |
| Microsoft Store | **In certification** (submitted 2026-12-15, 1.5.0 x64 appx, free, Productivity/Business, rated 12+ because team members chat): name "MK Prod" reserved, Store ID 9N4H7T6R6NVT, identity `MKOUSSA.MKProd`, publisher MKOUSSA. The direct Windows installer and portable exe stay |
| Outlook and Excel | Office add-ins (`web/public/office/outlook.xml`, `excel.xml`): install by uploading the manifest in Outlook/Excel ("Add-ins › My add-ins › Add a custom add-in"). Not in AppSource |
| Microsoft Teams | Teams app package in `teams/` (personal app, channel/chat/meeting tab, channel posts). Message extension (share a task, message to task). Not in the Teams Store; install by uploading the zip (GitHub release `teams-v1.1.1`) |

## Recent changes
- 2026-12-16: **Teams app 1.1.1: manifest 1.25 with `supportsChannelFeatures: tier1`.** Teams now refuses packages without it. With the fix the app was uploaded in the ConsulPRO tenant (Business Basic trial) and opens in a personal tab (sign-in screen shown). Message extension, bot and channel posts not tried yet.

- 2026-12-16: **OneDrive attachments.** Attachments (tasks, orders) get a ☁ OneDrive button: sign in with a work or personal Microsoft account in a popup (OAuth code + PKCE, Entra app "MK Apps OneDrive picker" `83d0d1f2-…3a03` on the ConsulPRO036 tenant, read-only `Files.Read`, no secret), browse or search, then **Attach copy** (downloaded in the browser, encrypted and uploaded like any file) or **Link**. Token stays in the tab (sessionStorage); the server never sees OneDrive. Callback page `/onedrive.html`; CSP `connect-src` allows login.microsoftonline.com, graph.microsoft.com and OneDrive download hosts. Tested with Playwright against wrangler dev with Microsoft mocked.

- 2026-12-15: **Teams message extension** (Teams app 1.1.0). "Share an MK Prod task" posts a chosen task as an Adaptive Card from the message box; "Create MK Prod task" turns a Teams message into a task. Backed by the free Teams-managed bot **MK Prod** (id `4933eda9-…2569`, made in the Teams Developer Portal on the ConsulPRO036 tenant) at `/api/teams/bot` (`worker/teamsbot.ts`): checks Bot Framework tokens, answers in the HTTP reply (no bot password), never sees workspace data (the dialog `/teams/dialog` decrypts and submits only the card fields; message text travels in the URL fragment). `?ws=<id>` now also works outside Teams (card links). New API suite `Tests/api/teams_bot.mjs`; all suites pass.

- 2026-12-15: **Microsoft Store**: `windows-store.yml` builds the desktop app as an MSIX (`npm run dist:store` in `desktop/`, appx settings in `desktop/package.json`, tiles from `tools/winstore_assets.py`; the Store copy keeps its package identity for notifications) and puts it with the Store screenshots on branch `winstore-<version>` for upload (delete after). Submission 1 (1.5.0) sent for certification 2026-12-15 from Partner Center, with testing notes saying reviewers can create a free account in the app; it publishes automatically once certified (https://apps.microsoft.com/detail/9N4H7T6R6NVT). Captioned 2880x1800 screenshots (EN/AR/FR captions, English UI) from a local test copy with a sample workspace: raw captures + capture/seed scripts in `store/winstore/raw/`, framed by `tools/winstore_screens.py`. Listing text `store/winstore/listing.json`. `tools/msstore_submit.py` + the workflow's `submit` input send later versions through the Store API (MSSTORE_* secrets added 2026-12-15).
- 2026-12-15: Privacy and terms pages (`landing/privacy.html`, `landing/terms.html`) no longer show `{{…}}` placeholders: provider MK Apps (Mohamad Koussa, Sharjah, UAE), contact mohamad@koussa.org, plain availability terms. The Microsoft Store listing links the privacy page.
- 2026-12-16: **Outlook add-in fix**: in Outlook for Mac (work account) the pane said "Open an email" with an email open, so "＋ Task" never showed. Office.js is now loaded in the page head on `/office/*` (`public/office-boot.js`) before the app starts, as Microsoft requires, with a 30 s wait, an 8 s cap on reading the body, the reason shown in the pane, and a Try again button. Still timed out in Outlook for Mac, so the pane now also shows a one-line diagnosis (head script loaded, host info, host type, CSP blocks) and replays DOMContentLoaded when Office.js is added late.
- 2026-12-15: **Outlook and Excel add-ins** (`web/public/office/`, XML manifests, no backend change). Outlook: a pane next to an email turns it into a task (subject, sender, date, text) or a purchase-order draft (supplier from the sender). Excel: writes Tasks, Orders or Budgets of the open workspace into a new sheet as a table (decrypted in the pane, written as plain cells, the pane says so). The app runs at `/office/outlook` and `/office/excel` with a collapsible dock (`OfficePanel.tsx`, `office.ts`); `/office/*` allows Office's script host and any https frame parent. `teams.yml` now also validates the two manifests.
- 2026-12-15: **Microsoft Teams app** (`teams/`, manifest 1.24, no bot or Azure needed). Personal app in Teams, Outlook and the Microsoft 365 app; channel, group chat and meeting tabs that open a chosen workspace (`/teams/config`); admins can post task and order updates to a Teams channel through a Teams **Workflows** webhook (Team & account › Microsoft Teams channel). Posts say only who did what kind of thing unless the admin allows titles (E2E data). Web changes: `frame-ancestors` now allows Teams/Outlook/Microsoft 365 (X-Frame-Options removed from the app, kept on supplier links), bearer-token sign-in inside frames, TeamsJS bundled, migration `0008_teams_channel.sql`. API tests: new `Tests/api/teams_channel.mjs`; all suites pass. `teams.yml` validates the manifest and publishes the zip as release `teams-v<version>` on main.
- 2026-12-13: New workflow `keep-latest-build.yml`: after each build it deletes older copies of the build files (GitHub Actions artifacts) and keeps only the newest of each, so the account's artifact storage quota doesn't fill up again (it was full on 2026-12-13 and blocked uploads; 803 old artifacts, about 22 GB, were deleted across all repos). Also runs weekly and by hand. GitHub releases are not affected.
- 2026-12-07: **Follow MK Apps** row on the website: icon buttons for the official MK Apps Instagram, Facebook, Threads and TikTok (the accounts connected in MK Publish), under the "More free apps by MK" box; the same links added as `sameAs` on the MK Apps organization in the JSON-LD.
- 2026-11-27: **Security fixes** from the MK Apps security review. Admin password reset is now limited: only when this workspace is the person's only one, admins can't reset other admins (owner only), nobody resets the owner, two-factor stays on, it is rate-limited and the person gets an email. Windows shell opens only `https:`/`mailto:` links and compares origins exactly. All update/download links now point at `Mkuz1/MKProd` (the Mac updater too).
- 2026-12-02: **Email works again** on the new server: `SMTP_PASS` repository secret holds a Gmail App Password for mkoussa1989@gmail.com; test email sent successfully after redeploy (PR #10 merged).
- 2026-12-02: Agent task log: a task can be moved to another staff member (PATCH `agent`), so MKStaff can hand a task over instead of making copies. HR's private tasks cannot be moved.
- 2026-12-02: Agents page knows the 7 new MKStaff staff (QA, Translation, Keys audit, ASO, Religious content, Partnerships, Video), so their tasks get their own filter button.
- 2026-12-02: **Sign-in / sign-up fix.** Cause 1: the site's "Get the apps", the landing page and the Mac updater still pointed at the old `mohamdbeam-star/MKProd` releases, whose apps open the **old** server (`mkprod.mohamd-beam.workers.dev`, still live, separate accounts). An account made there does not exist on the new server. All links now use `Mkuz1/MKProd` (its 1.5.0 apps were rebuilt for the new server on 2026-11-26). Cause 2: on the new server the Gmail SMTP login fails (test email returns an error), so no verification code arrives. "Send again" and "Send test email" now show the mail server's reply, and the deploy workflow copies a `SMTP_PASS` repository secret to the Worker. **Decision (Mohamad): emails go out from mkoussa1989@gmail.com only; no connection to the old beam Gmail.**
- 2026-12-02: **Agent task log** for the MK Apps AI staff: table `agent_tasks` (migration 0007), API `/api/agent-tasks` (GET list, POST, PATCH, DELETE for viewers) and an **Agents** page in the sidebar. MKStaff (the private 3D staff office) writes to it with the `AGENT_LOG_TOKEN` Worker secret; the page shows only for signed-in emails listed in the `AGENT_VIEWERS` Worker secret (no emails in this public repo).
- 2026-12-01: koussa.net "Open web app" link for MK Prod now points to `https://mkprod.mk-uz02.workers.dev` (was the old `mohamd-beam` Worker), MK-APPS PR. MK Prod Instagram/Facebook post can go out once it is merged.
- 2026-11-26: **Moved to the main Cloudflare account** (PR #4). The app now runs at `mkprod.mk-uz02.workers.dev` and **started with no data**; the old data stays in the `mohamd-beam` Cloudflare account. Uses the Workers token (D1 + R2).
- 2026-11-26: Landing page on main with auto-deploy (PR #2), koussa.net invite (PR #3), SEO/share previews (PR #5), recon notes and feature list (PR #1).
- 2026-11-09: Release 1.5.0 (saved views, task types and IDs, close warnings, rescheduling, threads and reactions, Team and Activity views).

## Open items

- Microsoft Store: once live, add the Microsoft Store badge on mkprod.pages.dev and koussa.net (keep the direct Windows download).
- **Office add-ins:** after merge and deploy, sideload `https://mkprod.mk-uz02.workers.dev/office/outlook.xml` and `/office/excel.xml` and test in real Outlook/Excel (only tested with a stubbed Office.js so far). AppSource listing needs the Microsoft 365 and Copilot program (in progress with ConsulPRO).
- **Teams app:** after merge and deploy, upload `MK-Prod-Teams-1.0.0.zip` in Teams (custom app upload must be allowed in the tenant) and run the test checklist in `teams/README.md`. Listing in the Teams Store needs Partner Center's Microsoft 365 and Copilot program (work account + business verification); the current individual Windows developer account doesn't cover it. Mohamad decides.
- Ship a Mac release so installed copies pick up the new update URL (old ones rely on GitHub's redirect from `mohamdbeam-star/MKProd`; keep that GitHub account so nobody claims the name).
- Later: sign release files (Ed25519) and verify them in the Mac updater before installing.
- Old Worker `mkprod.mohamd-beam.workers.dev` is still live: retire it (or redirect) in the `mohamd-beam` Cloudflare account.
- `AGENT_LOG_TOKEN` and `AGENT_VIEWERS` are set (deploy of 2026-12-02 copied both). If the Agents page does not show, check that `AGENT_VIEWERS` holds the exact sign-in email and that `AGENT_LOG_TOKEN` equals MKStaff's `MKPROD_AGENT_TOKEN`.
- R2 storage may still need enabling on the main Cloudflare account (attachments).
- Existing users must be told the server moved and their old data is not on the new one.
- Set repository secret `SMTP_PASS` (a Gmail App Password for mkoussa1989@gmail.com) and re-run Deploy site, so verification emails work.

## Rules for every MK app (decided in the MK APPS project)

- **This file is the hand-off to the app's own Claude chat.** That chat reads it from GitHub through Project knowledge. Every change to this app (code, release, store, website, decision) must also update this file in the same PR or commit.
- **Nothing local-only.** Every asset, store file and site file lives in the app's GitHub repo. Signing keys and passwords are the only exception and are never committed (they stay in `~/keys` on the Mac).
- **Websites deploy themselves** to Cloudflare Pages from GitHub Actions on push (secrets `CLOUDFLARE_API_TOKEN` / `CLOUDFLARE_ACCOUNT_ID` are set on the repo). No manual or terminal deploys.
- **Every app site invites visitors to https://www.koussa.net** (the MK Apps showcase, source in `Mkuz1/MK-APPS`, served by Cloudflare project `mkuzapps`). Keep that card when editing the site, and update the app's row in `MK-APPS/build.py` when platforms, versions or store links change.
- **SEO and share previews (done 2026-11-26):** keep the OG + Twitter tags with an absolute 1200x630 image under 300 KB, canonical, favicon.ico + 192/512 icons + 180 px touch icon, web manifest, robots.txt, sitemap.xml and SoftwareApplication JSON-LD. When replacing a share image, give it a new file name so WhatsApp refreshes its cache.
- **Store badges only for what is really live.** Re-check the App Store / Play page before adding a badge.
- **Mohamad merges pull requests himself** (Claude Code's auto mode on the Mac blocks `gh pr merge`).

---
_Last updated 2026-12-15. Update this file with every change to the app._
