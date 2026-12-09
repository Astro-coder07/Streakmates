# Streakmates iOS widget source (UNCOMPILED)

These are source files only. No Mac or Xcode is available, so this folder has **not been compiled, signed, or run** and does not contain an Xcode project. The PWA bridge that sends widget snapshots lives in [`../../index.html`](../../index.html).

## Add to an Xcode project on a Mac

1. Create a SwiftUI iOS App project (iOS 16 or newer). Add `App/StreakmatesApp.swift` and `App/WebsiteHostView.swift` to the app target; do not keep a second `@main` app declaration from the project template.
2. Add `Shared/WidgetPayload.swift` to both the app and widget-extension targets (Target Membership in File Inspector).
3. Add a Widget Extension target. Add `Widgets/StreakmatesWidgets.swift` to that extension target only. Keep its `@main` `WidgetBundle` as the extension entry point.
4. In Signing & Capabilities, add **App Groups** to both targets and enable exactly `group.com.streakmates.app`. Confirm the identifiers match the provisioning profiles.
5. Build and run the app, sign in, and add either widget from the iOS widget gallery. No app-side widget data is available until the web page posts the bridge payload.

## Bridge contract

The host registers `window.webkit.messageHandlers.streakmatesWidget`. The page must post a JSON object with this shape (goal `done` and `total` are integer counts):

```json
{
  "version": 1,
  "loggedIn": true,
  "username": "Alex",
  "groupName": "Team",
  "today": "2026-12-09",
  "month": "2026-12",
  "goals": [{"id":"g1","title":"Walk","date":"2026-12-09","done":1,"total":3,"type":"habit"}],
  "calendar": [{"date":"2026-12-09","title":"Planning","type":"event","complete":false}]
}
```

A post is accepted only from the HTTPS origin `tracker-37e6e.web.app`. Signed-in payload JSON is stored as `Data` in the App Group `UserDefaults` under `widget_payload`; a payload with `loggedIn: false` removes that key. Both paths reload WidgetKit timelines. The widget extension refreshes again hourly as a fallback.