# MK Prod for Microsoft Teams

A Teams app (manifest 1.24) that brings the MK Prod web app into Teams, Outlook and the
Microsoft 365 app. No bot and no Azure resources: everything runs on the existing Worker at
`https://mkprod.mk-uz02.workers.dev`.

## What it adds

| Where | What people get |
|---|---|
| Personal app (left rail in Teams; also Outlook and the Microsoft 365 app) | The full MK Prod web app, signed in with their own MK Prod account |
| Channel, group chat or meeting tab (incl. the meeting side panel) | A tab that opens one chosen workspace (`/teams/config` picks it). People who aren't members see their own workspaces |
| Message extension: **Share an MK Prod task** (message box ⋯ / Apps) | Pick a task in a small MK Prod window; it is posted as a card (title, list, status, due date, assignees, priority, Open in MK Prod link) |
| Message extension: **Create MK Prod task** (a message's ⋯ › More actions) | The message becomes a task in the list you choose (sender and message link in the details) |
| Channel posts (workspace setting, admins) | New tasks, completed tasks, status changes, assignments, comments and order status changes as Adaptive Cards, through a Teams **Workflows** webhook |

Workspaces stay end-to-end encrypted. Teams only stores the tab address. Channel posts say only
who did what kind of thing ("Sara completed a task") unless an admin turns on **Include task and
order titles**; then titles go to Teams in plain text (readable by Microsoft and the channel).

## How it works

- `web/public/_headers`: `frame-ancestors` lets Teams, Outlook and Microsoft 365 frame the app
  (Microsoft's list, incl. `*.cloud.microsoft`). The supplier share page stays unframeable.
- `web/src/teams.ts`: on `?host=teams` the page loads TeamsJS (bundled, no CDN) and calls
  `app.initialize()`. `?ws=<id>` opens that workspace.
- `web/src/sync.ts`: inside a frame the browser drops the `SameSite=Strict` cookie, so the app
  asks for a bearer token at sign-in and keeps it in the frame's own storage.
- `web/worker/teams.ts` + migration `0008_teams_channel.sql`: webhook URL per workspace (never
  returned by the API), `/api/workspaces/<id>/teams` (GET/PUT, admins) and `/teams/test`. The
  browser that made a change writes the post text (like the email notices); the server de-dupes and forwards.
- Message extension: Teams-managed bot **MK Prod** (Teams Developer Portal, ConsulPRO036 tenant), bot id
  `4933eda9-ea17-422d-aebd-ce1fbe0c2569`, endpoint `https://mkprod.mk-uz02.workers.dev/api/teams/bot`
  (`web/worker/teamsbot.ts`). It checks Microsoft's Bot Framework token and answers in the HTTP reply,
  so it has no bot password and never calls Microsoft. It never sees workspace data: the dialog
  (`/teams/dialog`, `web/src/pages/TeamsDialog.tsx`) decrypts the task and submits only the fields of
  the card; for "Create task" the message text goes to the dialog in the URL fragment and the task is
  encrypted in the dialog. `Tests/api/teams_bot.mjs` covers the token checks and both commands.
- The old Office 365 "Incoming webhook" connectors are retired by Microsoft, so only Workflows
  (Power Automate) URLs are accepted.

## Build and install

```bash
teams/build.sh                       # → teams/dist/MK-Prod-Teams-<version>.zip
```

The `teams.yml` workflow validates the manifest against Microsoft's schema on every change and
publishes the zip as GitHub release `teams-v<version>` on main.

- **For yourself:** Teams › Apps › Manage your apps › Upload an app › Upload a custom app
  (needs custom app upload allowed in the tenant; the ConsulPRO036 tenant admin can turn it on in
  the Teams admin center › Teams apps › Setup policies).
- **For a whole organisation:** a Teams admin uploads the zip in Teams admin center › Teams apps ›
  Manage apps › Upload new app, or in the Teams Developer Portal (dev.teams.microsoft.com).
- **Channel posts:** in the channel › ⋯ › Workflows › "Post to a channel when a webhook request is
  received", copy the URL, then in MK Prod › Team & account › Microsoft Teams channel › Connect.

## Teams Store (not done, needs Mohamad)

Listing in the public Teams Store / Microsoft Marketplace goes through Partner Center's
**Microsoft 365 and Copilot** program, which needs a work (Entra) account and business
verification. The current Partner Center account is an individual Windows developer account, which
does not cover it. The package is otherwise Store-shaped (privacy/terms URLs, icons, descriptions).
`developer.name` is `MKOUSSA` to match the Partner Center publisher name.

## Test checklist (real Teams client)

1. Upload the zip, open the personal app: MK Prod sign-in shows, sign in, workspace opens.
2. Reload the tab: still signed in (bearer token kept in the tab's storage).
3. Add to a channel: the config page lists your workspaces; save; the tab opens that workspace.
4. Add to a meeting: side panel shows the app at 320 px width.
5. Connect a Workflows URL, press "Send test message", then complete a task: a card appears.
6. Outlook on the web › More apps › MK Prod: the same personal app.
7. In a chat, Apps (＋) › MK Prod › Share an MK Prod task: pick a task, the card appears in the message box; send it, Open in MK Prod opens the task.
8. On any message: ⋯ › More actions › Create MK Prod task: the window shows the message, Create task adds it to the list and Teams confirms.
