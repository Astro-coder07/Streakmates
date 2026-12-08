# Streakmates

**Set goals with your group. Stay accountable and see your progress.**

Streakmates is a goal-tracking and study-planning app for friend groups. Create or join a group, set goals, track streaks, and plan learning tasks on Android or the web.

## Features

- **Groups and goals:** Create or join groups, set shared goals and deadlines, track completion, maintain streaks, and submit proof of work.
- **Coding progress:** Add Codeforces, CodeChef, and LeetCode handles to track problem-solving activity.
- **AI study planner:** Turn a learning goal into a daily schedule and get related learning resources.
- **YouTube playlists:** Import a public playlist into a study plan and access its lessons alongside scheduled tasks.
- **Video progress and resume:** Track watched portions in the Streakmates player and resume from a saved position. Skipped portions are not counted as watched.
- **Progress privacy:** YouTube progress sharing is off by default. When enabled, group members can see progress percentages; detailed watch ranges and resume positions remain private.
- **Group chat and direct messages:** Coordinate with group members in the app.
- **Calendar:** Connect Google Calendar to view events in Streakmates. Calendar events are private to the connected account.
- **Reminders:** Set daily reminders and receive supported browser or device notifications. Background delivery requires the Cloudflare Worker to be deployed and configured.

### YouTube progress notes

Progress is based on playback in the Streakmates player, not YouTube account watch history. It is best-effort playback tracking and does not prove that a person watched or understood a video. A video is marked complete at the configured 80% threshold.

## Repository structure

```text
Streakmates/
├── Streakmates2/          # Native Android app (Kotlin and Jetpack Compose)
├── streakmates/           # Web app and Firebase configuration
│   ├── index.html
│   ├── firebase.js
│   ├── aiService.js
│   ├── firestore.rules
│   ├── firebase.json
│   └── GOOGLE_CALENDAR_SETUP.md
├── cloudflare-worker/     # Push, playlist, and Calendar Worker
│   ├── worker.js
│   └── README.md
└── README.md
