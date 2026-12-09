importScripts(
  "https://www.gstatic.com/firebasejs/12.19.0/firebase-app-compat.js",
  "https://www.gstatic.com/firebasejs/12.19.0/firebase-messaging-compat.js"
);

firebase.initializeApp({
  apiKey: "AIzaSyAH_yHxSebYHCpDGODIl2fmdbACo1czids",
  authDomain: "tracker-37e6e.firebaseapp.com",
  projectId: "tracker-37e6e",
  storageBucket: "tracker-37e6e.firebasestorage.app",
  messagingSenderId: "1004636414490",
  appId: "1:1004636414490:web:951c035da59a6f7ca2e7a3",
  measurementId: "G-64QFDHK5CD"
});

const messaging = firebase.messaging();

/* ---------- Service worker lifecycle ---------- */
self.addEventListener("install", event => {
  event.waitUntil(self.skipWaiting());
});

self.addEventListener("activate", event => {
  event.waitUntil(self.clients.claim());
});

/* ---------- Offline fallback ---------- */
self.addEventListener("fetch", event => {
  if (
    event.request.method !== "GET" ||
    new URL(event.request.url).origin !== self.location.origin
  ) return;

  event.respondWith(
    fetch(event.request).catch(async () => {
      const cached = await caches.match(event.request);
      return cached || Response.error();
    })
  );
});

/* ---------- Firebase background push notifications ---------- */
messaging.onBackgroundMessage(payload => {
  if (payload.notification) return;

  const data = payload.data || {};
  const title = data.title || "Streakmates";
  const body = data.body || "You have a new notification.";
  const notificationData = {
    kind: data.kind || "group",
    peer: data.peer || "",
    uid: data.uid || "",
    group: data.group || ""
  };
  const tag = data.tag || (data.refId
    ? `${data.kind === "message" ? "m" : data.kind || "sm"}_${data.refId}`
    : data.id || "sm_" + Date.now());
  const url = new URL(
    "/?n=" + encodeURIComponent(JSON.stringify(notificationData)),
    self.location.origin
  ).href;

  return self.registration.showNotification(title, {
    body,
    icon: "/icon-192.png",
    badge: "/icon-192.png",
    vibrate: [200, 100, 200],
    tag,
    renotify: false,
    requireInteraction: true,
    silent: false,
    data: { ...notificationData, url }
  });
});

/* ---------- Notification click ---------- */
self.addEventListener("notificationclick", event => {
  event.notification.close();
  const envelope = event.notification.data || {};
  const fcmMessage = envelope.FCM_MSG || {};
  const data = fcmMessage.data || envelope;
  const targetUrl = data.url || new URL(
    "/?n=" + encodeURIComponent(JSON.stringify(data)),
    self.location.origin
  ).href;

  event.waitUntil((async () => {
    const windows = await self.clients.matchAll({
      type: "window",
      includeUncontrolled: true
    });

    for (const client of windows) {
      if (client.url.startsWith(self.location.origin) && "focus" in client) {
        await client.focus();
        client.postMessage({ type: "notif-click", data });
        return;
      }
    }

    if (self.clients.openWindow) await self.clients.openWindow(targetUrl);
  })());
});
