# Streakmates Cloudflare Worker

This folder contains the push relay and the Google Calendar OAuth/background
sync endpoints. It keeps the existing `/notify` endpoint and daily reminder,
and provides a public YouTube playlist-feed endpoint for Streakmates' study
planner.

## YouTube playlist import

`GET /youtube/playlist?list=PLAYLIST_ID` reads the public YouTube Atom feed and
returns the playlist title plus available lesson titles and video IDs. It does
not access a YouTube account or watch history. The endpoint accepts only a
playlist ID and fetches from YouTube's fixed feed URL.

## Deploy

1. Replace the code in the existing Cloudflare Worker with `worker.js`.
2. Keep the existing `SERVICE_ACCOUNT_JSON` secret and `PROJECT_ID` variable.
3. Add a Workers KV namespace binding named `GOOGLE_TOKENS`.
4. Add these variables/secrets:
   - `GOOGLE_CLIENT_ID` (Text): Google OAuth Web client ID.
   - `GOOGLE_CLIENT_SECRET` (Secret): Google OAuth Web client secret.
   - `GOOGLE_TOKEN_ENCRYPTION_KEY` (Secret): random key used to encrypt refresh
     tokens before storing them in KV.
   - `APP_ORIGINS` (Text): exact comma-separated app origins, e.g.
     `https://tracker-37e6e.web.app,https://tracker-37e6e.firebaseapp.com`.
5. Deploy the Worker.
6. Keep/add the Cron Trigger `* * * * *`.
7. In Streakmates, users can connect Google Calendar using Google's sign-in
   popup. Enable **Goals → Daily task reminder** separately for push reminders.

Refresh tokens are encrypted and stored in Cloudflare KV, not Firebase or
browser storage. For the Google integration, Firebase keeps only link metadata
and connection status; it does not store passwords, refresh tokens, or copies
of Google events. Changing `GOOGLE_TOKEN_ENCRYPTION_KEY` requires users to
connect Google Calendar again.

The Worker runs each minute. It sends at most one daily reminder per user after
their configured IST time, and runs Google Calendar synchronization every 15
minutes. Calendar changes can take up to 15 minutes to appear when the app is
closed.

## Verify the cron

In Cloudflare, open the Worker and check **Observability → Logs**:

- `Daily reminders delivered` appears after the daily reminder job runs.
- `Google Calendar background sync complete` appears every 15 minutes.

For a closed-app Calendar test, connect a Google account, edit a linked
Streakmates goal or plan, close the app, and verify its Google event updates
within about 15 minutes. For push, set a reminder a few minutes ahead, allow
notifications, close the app, and check the device after that time. A reminder
already sent today will not be sent again that IST day.
