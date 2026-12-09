Streakmates Android widgets
This standalone Android app hosts `https://tracker-37e6e.web.app/` in a WebView and provides home-screen calendar and today's-goals widgets. It does not include Firebase SDKs or native authentication; the PWA uses its normal WebView session.
Build and install (Windows)
Open this `android` folder in Android Studio and allow Gradle sync. Use JDK 17 and install Android SDK 35 if prompted.
Select the `app` run configuration and install it on a device with Android 8.0 (API 26) or newer. To build/install from a terminal with Gradle 8.7 and `adb` on `PATH`:
```powershell
   gradle :app:assembleDebug
   adb install -r app\\build\\outputs\\apk\\debug\\app-debug.apk
   ```
Add Streakmates calendar and Streakmates today’s goals from the launcher's widget picker. Tapping either widget opens the app.
PWA-to-widget bridge
The trusted page can publish a snapshot with:
```javascript
window.StreakmatesWidget.updateSnapshot(JSON.stringify({
  version: 1,
  loggedIn: true,
  username: "Alex",
  groupName: "Morning crew",
  today: "2026-12-09",
  month: "2026-12",
  goals: \[{ id: "read", title: "Read", date: "2026-12-09", done: 1, total: 3, type: "pages" }],
  calendar: \[{ date: "2026-12-09", title: "Reading", type: "habit", complete: false }]
}));
```
The bridge is exposed through AndroidX WebKit's origin-scoped message listener and accepts messages only from the main frame at `https://tracker-37e6e.web.app`. Other HTTP(S) links open outside the WebView; non-web and external frame navigations are blocked. The latest valid snapshot is stored in app-private preferences; publishing `loggedIn: false` clears it and refreshes both widgets.
