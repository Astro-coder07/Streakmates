# STREAKMATES

### Your goals. Your crew. Your momentum.

**Turn ambition into action. Build habits. Stay accountable. Grow together.**

Streakmates is a group-powered goal tracking and study-planning platform designed for people who want to make consistent progress with their friends.

Create your crew, set meaningful goals, organize your learning, track your progress, and stay accountable. Whether you're preparing for coding contests, mastering a new skill, or building better daily habits, Streakmates helps you turn plans into progress.

**One crew. Shared goals. Real momentum.**

---

## Features

### Groups & Goal Tracking
Create or join groups, set shared goals, define deadlines, track completion, maintain streaks, and submit proof of work. Stay accountable to yourself and your squad.

### Competitive Programming Progress
Connect your Codeforces, CodeChef, and LeetCode handles to track problem-solving activity and bring your coding journey into one place.

### AI Study Planner
Transform a learning goal into a structured daily schedule. Break complex objectives into manageable tasks and discover relevant learning resources.

### YouTube Learning Paths
Import public YouTube playlists into your study plans. Keep lessons organized alongside scheduled tasks and learning milestones.

### Video Progress & Resume
Track watched portions through the Streakmates player and resume from your saved playback position. Skipped portions are not counted as watched.

### Privacy-First Progress Sharing
YouTube progress sharing is disabled by default. When enabled, group members can view progress percentages, while detailed watch ranges and resume positions remain private.

### Group Chat & Direct Messages
Stay connected with your group through integrated conversations. Coordinate tasks, discuss progress, and keep communication close to your goals.

### Google Calendar Integration
Connect Google Calendar to view your events within Streakmates. Calendar events remain private to the connected account.

### Reminders & Notifications
Set daily reminders and receive supported browser or device notifications. Background push delivery requires the notification infrastructure, including the Cloudflare Worker, to be deployed and configured.

---

## YouTube Progress: How It Works

Streakmates tracks playback through its own player rather than relying on YouTube account watch history.

- Progress is based on playback within the Streakmates player.
- Skipped portions are not counted as watched.
- A video is marked complete at the configured 80% threshold.
- Playback tracking is best-effort and does not prove attention or understanding.

**Progress is measurable. Mastery takes effort.**

---

## Tech Stack

| Component | Technology |
|---|---|
| Android Application | Kotlin, Jetpack Compose |
| Web Application | HTML, CSS, JavaScript |
| Backend & Database | Firebase |
| Push Notifications | Firebase Cloud Messaging, Cloudflare Workers |
| Learning Integrations | YouTube, Coding Platforms |
| Calendar Integration | Google Calendar API |

---

## Repository Structure

```text
Streakmates/
├── Streakmates2/          # Native Android app
│   └── Kotlin + Jetpack Compose
│
├── streakmates/           # Web app and Firebase configuration
│   ├── index.html
│   ├── firebase.js
│   ├── aiService.js
│   ├── firestore.rules
│   ├── firebase.json
│   └── GOOGLE_CALENDAR_SETUP.md
│
├── cloudflare-worker/     # Push, playlist, and Calendar Worker
│   ├── worker.js
│   └── README.md
│
└── README.md
```

---

## The Idea Behind Streakmates

Streakmates is built around a simple belief:

**Consistency becomes easier when you don't have to do it alone.**

Your friends become your accountability partners. Your learning becomes a routine. Your goals become part of your everyday life.

Stop postponing the things you want to achieve.

**Streakmates — Build habits. Build momentum. Build together.**
