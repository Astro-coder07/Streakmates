# Streakmates
# Streakmates

**Set goals with your group. Everyone sees who did the work.**

Streakmates is a social accountability and goal-tracking platform built for friend groups and study buddies. Create or join private groups, track daily goals and coding progress, keep your streak alive, and hold each other accountable with real-time updates and AI-assisted study planning.

---

## Features

- **Group Accountability:** Create a new group or join an existing one using a 6-character invite code, with support for switching across multiple groups.
- **Shared Goals & Streaks:** Set numerical goals with due dates, track group-wide completion percentages, maintain daily streaks, and earn freeze tokens.
- **Coding Platform Handles:** Link Codeforces, CodeChef, and LeetCode usernames to track problem-solving progress alongside group tasks.
- **Punishment & Proof System:** Assign custom punishments when deadlines are missed, submit proof of completion, and verify group members' submissions.
- **AI Study Planner & Weekly Recaps:** Break down multi-day study goals into daily schedules, rebalance unfinished tasks, and generate group weekly recaps powered by Gemini via Firebase AI Logic.
- **Real-Time Group Chat & Reminders:** Coordinate directly inside group chat, broadcast your current focus task, and receive local deadline alarms plus Android home screen widget updates.

---

## Repository Structure

```text
Streakmates/
├── Streakmates2/          # Native Android application (Kotlin & Jetpack Compose)
├── streakmates/           # Web application & Firebase configuration
│   ├── index.html         # Web UI
│   ├── firebase.js        # Firebase & Gemini AI initialization
│   ├── aiService.js       # Client-side AI helper logic
│   ├── firestore.rules    # Cloud Firestore security rules
│   └── firebase.json      # Firebase Hosting configuration
└── README.md
```

---

## Tech Stack

- **Android (`Streakmates2`):** Kotlin, Jetpack Compose, Material 3, Coroutines & StateFlow, AlarmManager, AppWidgets
- **Web (`streakmates`):** HTML5, CSS3, ES Modules JavaScript
- **Backend & AI:** Firebase Authentication, Cloud Firestore, Firebase Hosting, Firebase AI Logic (Gemini)

---

## Getting Started

### 1. Clone the Repository

```bash
git clone [https://github.com/Astro-coder07/Streakmates.git](https://github.com/Astro-coder07/Streakmates.git)
cd Streakmates
```

### 2. Android App Setup (`Streakmates2`)

> **Note:** `google-services.json` and `local.properties` are excluded from version control for security.

1. Open [Firebase Console](https://console.firebase.google.com/) and create (or select) your Firebase project with **Authentication (Email/Password)**, **Cloud Firestore**, and **Firebase AI Logic** enabled.
2. Register an Android app with package name `com.sanchit.streakmates` and download `google-services.json`.
3. Place the file at:
   ```text
   Streakmates2/app/google-services.json
   ```
4. Open the `Streakmates2` folder in **Android Studio**, allow Gradle to sync, and run the app on an emulator or physical device (or generate an APK via **Build > Build Bundle(s) / APK(s) > Build APK(s)**).

### 3. Web App Setup (`streakmates`)

1. Update `firebaseConfig` in `streakmates/firebase.js` with your Firebase Web App credentials if using your own Firebase project.
2. Serve locally or deploy with the Firebase CLI:
   ```bash
   cd streakmates
   firebase deploy
   ```
