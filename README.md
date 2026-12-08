# STREAKMATES

### Your goals. Your crew. Your momentum.

**Don't just make plans. Build streaks. Keep promises. Level up together.**

Streakmates is a group-powered goal tracking and study-planning platform built for people who refuse to learn alone. Bring your friends together, turn ambitions into daily missions, track your progress, and keep each other moving.

From coding challenges to study sessions, from YouTube learning paths to daily accountability — Streakmates turns *"we should do this"* into **"we actually did it."**

> **One crew. One mission. No more ghosting your goals.**

---

##  WHAT'S INSIDE THE STREAKMATES UNIVERSE?

### 🧑‍🤝‍🧑 Squad Goals & Accountability
Create your crew. Set shared goals. Assign deadlines. Track completions, build streaks, and submit proof of work.

Your progress is yours — but your squad makes sure you keep showing up.

### 💻 Your Coding Journey, Connected
Bring your competitive programming profiles into one place.

Connect your Codeforces, CodeChef, and LeetCode handles to track problem-solving activity and keep your coding journey moving.

### 🧠 AI-Powered Study Planner
Got a massive learning goal and no idea where to start?

Turn it into a structured daily study plan with learning tasks and related resources. Break the mountain into missions you can actually complete.

### ▶️ YouTube → Your Personal Learning Path
Found a playlist worth grinding through?

Import a public YouTube playlist into your study plan. Keep lessons connected to scheduled tasks instead of losing them in a sea of open tabs.

### 🎬 Watch. Track. Resume. Repeat.
Learn through the Streakmates player and pick up right where you left off.

Track watched portions, save your playback position, and resume later. Skipped portions aren't counted as watched.

### 🔐 Progress Is Personal
Your learning journey doesn't have to be public.

YouTube progress sharing is **OFF by default**. If you choose to enable it, your group can see your progress percentage — while detailed watch ranges and resume positions stay private.

### 💬 Your Squad's Command Center
Group chat and direct messages keep conversations, coordination, and accountability in one place.

No switching between five apps just to figure out who's doing what.

### 📅 Your Schedule, Your Flow
Connect Google Calendar and bring your events into Streakmates.

Your calendar events remain private to your connected account.

### 🔔 Never Lose the Momentum
Set daily reminders and receive supported browser or device notifications.

Background push delivery depends on the notification infrastructure being deployed and configured correctly, including the Cloudflare Worker.

---

## 🎯 THE PROGRESS RULES

### YouTube progress isn't fake productivity.

Streakmates tracks playback through its own player — not your YouTube account's watch history.

- Progress is based on playback in the Streakmates player.
- Skipped portions are not counted as watched.
- Videos reach completion at the configured **80% threshold**.
- Playback tracking is best-effort. It does not prove that someone watched attentively or understood the content.

**We track progress, not pretend mastery.**

---

##  BUILT WITH

| Layer | Technology |
|---|---|
| Android | Kotlin · Jetpack Compose |
| Web | HTML · CSS · JavaScript |
| Backend & data | Firebase |
| Push notifications | Firebase Cloud Messaging · Cloudflare Workers |
| Learning integrations | YouTube · Coding platforms |
| Calendar | Google Calendar API |

---

##  PROJECT ARCHITECTURE

```text
Streakmates/
│
├── Streakmates2/
│   └── Native Android application
│       └── Kotlin + Jetpack Compose
│
├── streakmates/
│   └── Web application
│       ├── index.html
│       ├── firebase.js
│       ├── aiService.js
│       ├── firestore.rules
│       ├── firebase.json
│       └── GOOGLE_CALENDAR_SETUP.md
│
├── cloudflare-worker/
│   └── Cloudflare Worker services
│       ├── worker.js
│       └── README.md
│
└── README.md
```

---

##  THE VISION

Streakmates isn't about making another checklist.

It's about creating an environment where your friends become your accountability system, your learning becomes a routine, and your goals stop being something you keep postponing.

**Because the hardest part of growth isn't knowing what to do. It's showing up tomorrow.**

### STAY IN THE GAME.

⚡ **Streakmates — Build habits. Build momentum. Build together.**
