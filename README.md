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

### Widgets *(New in v2.0)*
See what matters without opening the app. Streakmates widgets put your **upcoming calendar events** and **goals** right on your home screen, so your plans and progress are always in view.

- View today's events and upcoming schedule at a glance.
- Keep your active goals and streak status visible throughout the day.
- Available as Android home-screen widgets, with an iOS widgets shell for the web app.
- Calendar events remain private to the connected account.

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
Connect Google Calendar to view your events within Streakmates, and surface them in your widgets. Calendar events remain private to the connected account.

### Reminders & Notifications
Set daily reminders and receive supported browser or device notifications. On Android, reminders survive device restarts and can launch a full-screen alarm. Background push delivery requires the notification infrastructure, including the Cloudflare Worker, to be deployed and configured.

---

## YouTube Progress: How It Works

Streakmates tracks playback through its own player rather than relying on YouTube account watch history.

- Progress is based on playback within the Streakmates player.
- Skipped portions are not counted as watched.
- A video is marked complete at the configured 80% threshold.
- Playback tracking is best-effort and does not prove attention or understanding.

**Progress is measurable. Mastery takes effort.**

---

## Architecture

Streakmates is made up of a native Android app, a web app hosted inside a native WebView shell, a Cloudflare Worker for push and integrations, and Firebase for data and authentication.

<p align="center">
  <img src="docs/architecture.png" alt="Streakmates architecture diagram" width="100%">
</p>

| Layer | What it does |
|---|---|
| **Android UI** | Splash, auth and onboarding, and the home goals hub, built with Jetpack Compose |
| **Data & Accountability** | Central repository, accountability engine, AI study planner, and progress statistics |
| **Reminders & Widgets** | Alarm scheduling, boot rescheduling, full-screen alarms, and the Android streak widget |
| **Web & Native Shells** | Web AI planner, Firebase config, native WebView shell, local notifier, Android web widgets, and iOS widgets shell |
| **External Services** | Firestore and Auth, Cloudflare push worker, FCM, YouTube, Google Calendar, Codeforces, LeetCode, and CodeChef |

---

## Tech Stack

| Component | Technology |
|---|---|
| Android Application | Kotlin, Jetpack Compose |
| Native Web Shell | Java, Android WebView |
| Web Application | HTML, CSS, JavaScript |
| Widgets | Android home-screen widgets, iOS widgets shell |
| Backend & Database | Firebase (Firestore, Auth) |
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

**Streakmates — Build habits. Build momentum. Build together.**<img width="2400" height="1350" alt="architecture" src="https://github.com/user-attachments/assets/a3353088-8de1-4e04-bf59-3b598621c0b3" />
