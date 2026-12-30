# MK Prod in the Microsoft 365 store (Partner Center)

Publisher: **MK Apps Official** (legal entity ConsulPRO, verified 26 Dec 2026). Account:
Partner Center › account menu › "MK Apps Official" › Marketplace offers. Submitted with Mohamad's OK
(26 Dec 2026). Three offers, one per package:

| Offer type | Name (= manifest name) | Package |
|---|---|---|
| Microsoft 365 and Copilot App | MK Prod | `teams/` zip (Teams, Outlook and Microsoft 365 app) |
| Office add-in | MK Prod for Outlook | `web/public/office/outlook.xml` |
| Office add-in | MK Prod for Excel | `web/public/office/excel.xml` |

Common fields
- Support: https://mkprod.pages.dev/help (sign up, get started, help, contact) · Privacy: https://mkprod.pages.dev/privacy.html · Terms/EULA: https://mkprod.pages.dev/terms.html
- Categories: Productivity; Project management (Teams) / Productivity, Project Management (add-ins)
- Price: free, no in-app purchases. Markets: all.
- Screenshots: 1366x768 PNG under 1 MB, captions in the image (`store/microsoft365/screenshots/`).

## MK Prod (Teams app)

Short: Encrypted workspace in Microsoft Teams for tasks, budgets, orders and contracts.

Long:
MK Prod is a team workspace for project managers, procurement and operations teams that plan work and buy what it needs. Tasks with lists, boards, calendars and Gantt charts sit next to budgets, purchase orders with approval chains, and contracts with renewal reminders, so a task, the order it needs and the budget line that pays for it stay connected.

Workspaces are end-to-end encrypted: content is locked on your device before it is synced, so the MK Prod service cannot read it.

In Microsoft Teams:
- Pin MK Prod as a personal app (also in Outlook and the Microsoft 365 app) to see your tasks, approvals and orders.
- Add MK Prod as a tab to a channel, group chat or meeting so the whole team opens the same workspace.
- Share a task as a card from the message box (+ menu), or turn any message into a task with "Create MK Prod task".
- Workspace admins can post task and order updates to a channel through a Teams Workflows webhook.

Requirements and limits: every user needs their own MK Prod account (free; a Microsoft account is not used to sign in). A tab only opens a workspace for its members, whom the owner invites by email. Channel posts need a workspace admin to connect a channel once (Team & account › Microsoft Teams channel).

Sign up and get started: https://mkprod.pages.dev/help · Help: https://mkprod.pages.dev/help#help · Contact support: mkoussa1989@gmail.com MK Prod also has apps for Mac, Windows, iPhone, iPad and Android, and a web app, which sync with Teams.

## MK Prod for Outlook

Short: Turn an email into a task or a purchase order in your encrypted MK Prod workspace.

Long:
MK Prod for Outlook is for teams that receive requests, quotes and follow-ups by email. Open an email, press MK Prod, and choose ＋ Task or ＋ Purchase order. The task form is filled from the email: a clean title, a due date found in the wording ("by 20 Dec", "tomorrow", "end of week"), a priority from words such as urgent or ASAP, a checklist from bullet points and requests, and the newest message as the description. Review it and press Create task. A purchase order starts with the sender as the supplier.

The email is read in the pane on your device and is not sent to the MK Prod service; only the task or order you create is saved, end-to-end encrypted like everything in MK Prod.

Requirements: an MK Prod account (create one in the pane at no cost) and a workspace. Works in Outlook on the web, Windows and Mac.

## MK Prod for Excel

Short: Put MK Prod tasks, purchase orders and budget figures into a worksheet as a table.

Long:
MK Prod for Excel is for managers who report on projects and spending in Excel. Open MK Prod from the Home tab, sign in, pick a workspace and choose Tasks, Orders or Budgets: the add-in writes them into a new sheet as an Excel table you can filter, chart and share.

MK Prod workspaces are end-to-end encrypted. The add-in decrypts the data in the pane on your device and writes plain cells into your workbook; the workbook is then protected like any other file of yours.

Requirements: an MK Prod account (create one in the pane at no cost) and a workspace with data. Works in Excel on the web, Windows and Mac.

## Notes for certification (all three offers)

MK Prod needs an MK Prod account. Anyone can create one in the app at no cost (Create account › name, email, password › confirm the emailed code › save the recovery code). For a ready workspace use the test account below; it is valid until the app is listed and after.

Test account (all three offers): mkoussa1989+review@gmail.com, password: entered by the publisher in Partner Center. It owns the sample workspace "Green Valley Farms" (2 spaces, 3 lists, 14 tasks, a budget, 6 purchase orders including "Water recycling unit" pending approval, 3 contracts). The same account is owner (admin) of that workspace; a second, non-admin persona can be created with Create account and invited from Team & account › Invite.

Teams app:
1. Install the app, open the personal app: MK Prod sign-in appears. Sign in with the test account and choose Green Valley Farms. Sign out is the ⏻ button at the bottom of the sidebar (on a narrow window open the sidebar with the menu button) and only signs out of MK Prod.
2. Add MK Prod to a channel or chat: the setup page lists your workspaces; pick Green Valley Farms and save. The tab opens that workspace for everyone who is a member.
3. Message box › Apps › MK Prod › "Share an MK Prod task": pick a task; it is posted as a card with an Open link.
4. On any message › More actions › "Create MK Prod task": choose a list; the message becomes a task.
5. Optional, admin only: Team & account › Microsoft Teams channel › paste a Workflows "Post to a channel when a webhook request is received" URL › Send test.
There is no bot chat: the bot only serves the two message extension commands, so it has no commands or welcome message.

Outlook add-in: open any email › MK Prod (ribbon or ••• › Apps) › sign in › ＋ Task opens the task form filled from the email › Create task. ＋ Purchase order opens an order draft. If the workspace has no list, use ＋ New list.

Excel add-in: Home › MK Prod › sign in › choose Green Valley Farms › Tasks, Orders or Budgets › a new sheet with a table appears.

No single sign-on: MK Prod uses its own email and password sign-in (end-to-end encryption keys come from the password).

Partner Center logo: `store/microsoft365/logo-300.png` (same full-bleed art as `teams/color.png`).
