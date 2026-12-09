# Google Calendar setup

Streakmates uses Google's sign-in popup. Users enter their Google credentials
on Google's page; Streakmates never receives or stores their password. The
authorization code is exchanged by the Cloudflare Worker. Google refresh tokens
are encrypted with AES-GCM and stored in a Cloudflare Workers KV namespace, not
in Firebase or browser local storage. The Worker syncs linked goals and plans
about every 15 minutes, including when Streakmates is closed. **Sync now**
still performs an immediate foreground sync.

Browser local storage cannot support closed-app background sync: the browser
and app are not running to refresh credentials or call Calendar. Server-side
token storage in the Worker is required for this behavior.

## 1. Configure Google OAuth

1. In Google Cloud Console, select Firebase project `tracker-37e6e` and enable
   the **Google Calendar API**.
2. Configure the OAuth consent screen. Add your Google accounts as test users
   while the app is in testing mode. While an external OAuth app is in Testing,
   Google may expire refresh tokens after seven days for scopes beyond basic
   profile access, so test accounts may need to reconnect weekly. Public use may
   require Google's app verification for the Calendar events scope. In Google
   Auth Platform → Data Access, include both
   `https://www.googleapis.com/auth/calendar.events` and
   `https://www.googleapis.com/auth/calendar.calendarlist.readonly`.
3. Create an OAuth client ID with application type **Web application**.
   Add these under **Authorized JavaScript origins**:
   - `https://tracker-37e6e.web.app`
   - `https://tracker-37e6e.firebaseapp.com`
   - Your custom domain, if any

   This uses Google's popup authorization-code flow; no Worker callback URL is
   needed.
4. Copy the **client ID** into `GOOGLE_CALENDAR_CLIENT_ID` in `index.html`.
   The client ID is public. Do not put the client secret in the app.
5. In Google Auth Platform → Branding, use
   `https://tracker-37e6e.web.app/about.html` as the application home page and
   `https://tracker-37e6e.web.app/privacy.html` as the privacy policy URL. Both
   pages must load without signing in. Verify the domain in Search Console and
   allow time for Google's verification systems to update.

## 2. Configure the Cloudflare Worker

Keep the existing `PROJECT_ID` text variable and `SERVICE_ACCOUNT_JSON` secret.
Then add:

- `GOOGLE_CLIENT_ID` — Text; same OAuth client ID as the app.
- `GOOGLE_CLIENT_SECRET` — Secret; from the Google OAuth Web client.
- `GOOGLE_TOKEN_ENCRYPTION_KEY` — Secret; generate a random key locally, for
  example with `node -e "console.log(require('crypto').randomBytes(32).toString('base64'))"`.
  Save the value securely; changing it later makes existing stored tokens
  unreadable, so users would need to reconnect.
- `APP_ORIGINS` — Text; comma-separated exact origins, for example
  `https://tracker-37e6e.web.app,https://tracker-37e6e.firebaseapp.com`.
- `GOOGLE_TOKENS` — Bind a Workers KV namespace to this variable. Create a
  namespace such as `streakmates-google-tokens`.

The Worker encrypts refresh tokens before writing them to KV. Of the
Google-integration data, Firebase stores only connection status and small link
records used to match app goals/plans to Google events; it does not store Google
passwords, refresh tokens, or copies of calendar events. Your existing goals
and plans remain in Firebase. KV is separate from Firebase storage.
Cloudflare's Free plan currently includes 1 GB of KV storage and daily
operation limits; see
[Cloudflare KV pricing](https://developers.cloudflare.com/kv/platform/pricing/).

Deploy the Worker after adding these settings. Keep its existing Cron Trigger
at `* * * * *`: reminders run each minute, and Google Calendar sync runs every
15 minutes within that schedule.

## 3. Deploy the app and Firestore rules

From the Firebase hosting project folder:

```powershell
cd C:\Users\sanch\Downloads\streakmates\streakmates
firebase deploy --only hosting,firestore:rules --project tracker-37e6e
```

The app's `NOTIFY_URL` must point to the deployed Worker URL. The current app
already uses the Worker URL configured for push notifications.

## Sync behavior and verification

- Connect prompts users through Google; Streakmates never asks for their
  Google password.
- **Sync now** loads events for the displayed month from calendars available to
  the connected Google account, including birthdays when Google exposes them.
  Streakmates goals and planner items sync to the primary Google Calendar, and
  linked title/date changes sync in either direction about every 15 minutes.
  If both sides changed since the last sync, Google's value wins.
- Deleting a linked Google event unlinks it but keeps the Streakmates item.
  Deleting a linked Streakmates item deletes its Google event on the next sync.
  Google-only events are displayed after a foreground **Sync now** and are not
  copied into Firebase as Streakmates goals or plans.
- Disconnecting revokes the Google authorization and removes the encrypted
  refresh token from KV; existing mirrored events remain in Google Calendar.

To test, connect a test Google account, wait up to 15 minutes, then change a
linked item's title/date in either app and wait for the next sync. Confirm the
other side updates. Check **Cloudflare → Worker → Observability → Logs** for
`Google Calendar background sync complete`.
