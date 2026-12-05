# Streakmates: remaining steps (hand this to the agent)

Project: single-file web app (index.html) using Firebase Auth (Email/Password) + Firestore + Hosting, all on the free Spark plan. Code is finished. Only setup and deploy remain.
Do not change app logic. Only fill the `firebaseConfig` block near the top of index.html.

## Steps (confirm to the user after each one)
1. Install Firebase CLI: `npm i -g firebase-tools`, then `firebase login`.
2. Create a project: `firebase projects:create streakmates-<random>` (stay on Spark plan, no billing).
3. Create a web app: `firebase apps:create web Streakmates --project <id>`, then
   `firebase apps:sdkconfig web <appId> --project <id>`.
4. Paste apiKey, authDomain, projectId, appId into `firebaseConfig` in index.html (replace the "PASTE" values).
5. Enable Email/Password sign-in (browser step, the CLI cannot do it):
   Firebase Console > Authentication > Get started > Sign-in method > Email/Password > Enable > Save.
6. Create Firestore (production mode): Console > Firestore Database > Create database,
   or `firebase firestore:databases:create "(default)" --location=asia-south1 --project <id>`.
7. Deploy hosting and rules: `firebase deploy --only hosting,firestore:rules --project <id>`
   (firebase.json and firestore.rules are already in this folder).
8. Open the hosting URL (https://<id>.web.app) and test:
   - Create group: a code appears in the header.
   - Second browser/incognito: Join group with that code, new username and password.
   - Add a task, press +1, check the Board updates live on the other browser.
   - Send a chat message, give a punishment, mark it done.
   - Open a member with a Codeforces handle and press Load platform stats.
9. Give the user the final public link.

## Known limits
- LeetCode and CodeChef stats use free third-party APIs (see LC_API and CC_API at the top of the script). They may be slow or down; Codeforces uses the official API.
- Usernames are global (one per person across all groups).
