/**
 * Streakmates push relay (Cloudflare Worker).
 *
 * Settings -> Variables and Secrets:
 *   SERVICE_ACCOUNT_JSON  (Secret)  full contents of the Firebase service-account .json file
 *   PROJECT_ID            (Text)    tracker-37e6e
 *   GOOGLE_CLIENT_ID      (Text)    Google OAuth Web client ID
 *   GOOGLE_CLIENT_SECRET  (Secret)  Google OAuth Web client secret
 *   GOOGLE_TOKEN_ENCRYPTION_KEY (Secret) random secret used to encrypt refresh tokens
 *   APP_ORIGINS           (Text)    comma-separated allowed Streakmates origins
 * Bindings:
 *   GOOGLE_TOKENS         Workers KV namespace for encrypted Google refresh tokens
 */

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "Authorization, Content-Type, X-Requested-With",
  "Access-Control-Allow-Methods": "POST, GET, OPTIONS",
};

const J = (o, s = 200, origin = "*") =>
  new Response(JSON.stringify(o), {
    status: s,
    headers: { ...CORS, "Access-Control-Allow-Origin": origin, "Content-Type": "application/json" },
  });

function decodeXmlText(value) {
  return String(value || "")
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1")
    .replace(/&#x([0-9a-f]+);/gi, (_, hex) => {
      const codePoint = parseInt(hex, 16);
      return codePoint <= 0x10ffff ? String.fromCodePoint(codePoint) : "";
    })
    .replace(/&#(\d+);/g, (_, decimal) => {
      const codePoint = Number(decimal);
      return codePoint <= 0x10ffff ? String.fromCodePoint(codePoint) : "";
    })
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&quot;/g, '"')
    .replace(/&apos;/g, "'")
    .replace(/&amp;/g, "&")
    .trim();
}

function xmlElementText(xml, tagName) {
  const escapedTag = tagName.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
  const match = xml.match(new RegExp(`<${escapedTag}>([\\s\\S]*?)<\\/${escapedTag}>`, "i"));
  return match ? decodeXmlText(match[1]) : "";
}

async function getYouTubePlaylist(req) {
  const origin = req.headers.get("Origin") || "*";
  if (req.method !== "GET") return J({ error: "method_not_allowed" }, 405, origin);

  const playlistId = new URL(req.url).searchParams.get("list") || "";
  if (!/^[A-Za-z0-9_-]{10,}$/.test(playlistId)) {
    return J({ error: "invalid_playlist_id" }, 400, origin);
  }

  const feedUrl = `https://www.youtube.com/feeds/videos.xml?playlist_id=${encodeURIComponent(playlistId)}`;
  const response = await fetch(feedUrl);
  if (!response.ok) return J({ error: "youtube_playlist_unavailable" }, 502, origin);

  const xml = await response.text();
  if (xml.length > 1000000) return J({ error: "youtube_playlist_response_too_large" }, 502, origin);
  const title = xmlElementText(xml, "title");
  const entries = [...xml.matchAll(/<entry(?:\s[^>]*)?>([\s\S]*?)<\/entry>/gi)];
  const seen = new Set();
  const videos = entries
    .map((entry) => ({
      videoId: xmlElementText(entry[1], "yt:videoId"),
      title: xmlElementText(entry[1], "title").slice(0, 200),
    }))
    .filter((video) => {
      if (!/^[A-Za-z0-9_-]{11}$/.test(video.videoId) || !video.title || seen.has(video.videoId)) {
        return false;
      }
      seen.add(video.videoId);
      return true;
    })
    .slice(0, 80);

  if (!videos.length) return J({ error: "no_playlist_videos_found" }, 404, origin);
  return J({ playlistId, title, videos }, 200, origin);
}

const enc = (s) => new TextEncoder().encode(s);
const b64u = (b) =>
  btoa(String.fromCharCode(...new Uint8Array(b)))
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/, "");

function b64uToBytes(str) {
  const b64 = String(str || "").replace(/-/g, "+").replace(/_/g, "/");
  const pad = b64.length % 4 ? "=".repeat(4 - (b64.length % 4)) : "";
  return Uint8Array.from(atob(b64 + pad), (c) => c.charCodeAt(0));
}

async function encryptGoogleToken(token, secret) {
  if (!secret) throw new Error("Missing GOOGLE_TOKEN_ENCRYPTION_KEY secret");
  const keyMaterial = await crypto.subtle.digest("SHA-256", enc(secret));
  const key = await crypto.subtle.importKey(
    "raw",
    keyMaterial,
    { name: "AES-GCM" },
    false,
    ["encrypt"]
  );
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const ciphertext = new Uint8Array(
    await crypto.subtle.encrypt({ name: "AES-GCM", iv }, key, enc(token))
  );
  const packed = new Uint8Array(iv.length + ciphertext.length);
  packed.set(iv);
  packed.set(ciphertext, iv.length);
  return b64u(packed);
}

async function decryptGoogleToken(value, secret) {
  if (!secret) throw new Error("Missing GOOGLE_TOKEN_ENCRYPTION_KEY secret");
  const packed = b64uToBytes(value);
  if (packed.length <= 12) throw new Error("Encrypted Google token is invalid");
  const keyMaterial = await crypto.subtle.digest("SHA-256", enc(secret));
  const key = await crypto.subtle.importKey(
    "raw",
    keyMaterial,
    { name: "AES-GCM" },
    false,
    ["decrypt"]
  );
  const plaintext = await crypto.subtle.decrypt(
    { name: "AES-GCM", iv: packed.slice(0, 12) },
    key,
    packed.slice(12)
  );
  return new TextDecoder().decode(plaintext);
}

const FS = (projectId) =>
  `https://firestore.googleapis.com/v1/projects/${projectId}/databases/(default)/documents`;

function dec(v) {
  if (!v) return null;
  if ("stringValue" in v) return v.stringValue;
  if ("integerValue" in v) return Number(v.integerValue);
  if ("doubleValue" in v) return v.doubleValue;
  if ("booleanValue" in v) return v.booleanValue;
  if ("timestampValue" in v) return Date.parse(v.timestampValue);
  if ("arrayValue" in v) return (v.arrayValue.values || []).map(dec);
  if ("mapValue" in v) return decF(v.mapValue.fields);
  return null;
}

const decF = (f) =>
  Object.fromEntries(Object.entries(f || {}).map(([k, v]) => [k, dec(v)]));

function parseServiceAccount(raw) {
  if (!raw) throw new Error("Missing SERVICE_ACCOUNT_JSON secret");
  let sa;
  try {
    sa = typeof raw === "string" ? JSON.parse(raw) : raw;
    if (typeof sa === "string") sa = JSON.parse(sa);
  } catch (e) {
    throw new Error("SERVICE_ACCOUNT_JSON is not valid JSON: " + e.message);
  }
  if (!sa || typeof sa !== "object" || !sa.private_key || !sa.client_email) {
    const found =
      sa && typeof sa === "object" ? Object.keys(sa).join(", ") : typeof sa;
    throw new Error(
      `SERVICE_ACCOUNT_JSON is missing private_key/client_email (found keys: ${found}). Download the Service Account JSON from Firebase Console -> Project Settings -> Service accounts -> Generate new private key.`
    );
  }
  return sa;
}

let jwksCache = { keys: null, exp: 0 };
async function getFirebaseJwks() {
  if (jwksCache.keys && Date.now() < jwksCache.exp) return jwksCache.keys;
  const r = await fetch(
    "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com"
  );
  if (!r.ok) throw new Error("Failed to fetch Firebase public keys");
  const j = await r.json();
  jwksCache = { keys: j.keys || [], exp: Date.now() + 3600e3 };
  return jwksCache.keys;
}

async function verifyFirebaseIdToken(idToken, projectId) {
  const parts = String(idToken || "").split(".");
  if (parts.length !== 3) throw new Error("Malformed ID token");
  const [hB64, pB64, sB64] = parts;
  const header = JSON.parse(new TextDecoder().decode(b64uToBytes(hB64)));
  const payload = JSON.parse(new TextDecoder().decode(b64uToBytes(pB64)));
  if (header.alg !== "RS256" || !header.kid) {
    throw new Error("Invalid token header");
  }

  const now = Math.floor(Date.now() / 1000);
  if (payload.aud !== projectId) throw new Error("Token audience mismatch");
  if (payload.iss !== `https://securetoken.google.com/${projectId}`) {
    throw new Error("Token issuer mismatch");
  }
  if (!payload.sub || typeof payload.sub !== "string") {
    throw new Error("Missing subject");
  }
  if (payload.exp <= now) throw new Error("Token expired");
  if (payload.iat > now + 300) throw new Error("Token issued in future");

  const keys = await getFirebaseJwks();
  const jwk = keys.find((k) => k.kid === header.kid);
  if (!jwk) throw new Error("Matching public key not found");

  const cryptoKey = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"]
  );
  const ok = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5",
    cryptoKey,
    b64uToBytes(sB64),
    enc(`${hB64}.${pB64}`)
  );
  if (!ok) throw new Error("Invalid token signature");
  return payload.sub;
}

let tok = { v: "", exp: 0 };
async function accessToken(sa) {
  if (tok.v && Date.now() < tok.exp) return tok.v;
  const now = Math.floor(Date.now() / 1000);
  const head = b64u(enc(JSON.stringify({ alg: "RS256", typ: "JWT" })));
  const claim = b64u(
    enc(
      JSON.stringify({
        iss: sa.client_email,
        scope: "https://www.googleapis.com/auth/cloud-platform",
        aud: "https://oauth2.googleapis.com/token",
        iat: now,
        exp: now + 3600,
      })
    )
  );
  const pem = String(sa.private_key).replace(/\\n/g, "\n");
  const der = Uint8Array.from(
    atob(pem.replace(/-----[^-]+-----|\s/g, "")),
    (c) => c.charCodeAt(0)
  );
  const key = await crypto.subtle.importKey(
    "pkcs8",
    der,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const sig = b64u(
    await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, enc(head + "." + claim))
  );
  const r = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body:
      "grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=" +
      head +
      "." +
      claim +
      "." +
      sig,
  });
  const j = await r.json();
  if (!j.access_token) {
    throw new Error(
      "Service account token failed: " + (j.error_description || j.error)
    );
  }
  tok = { v: j.access_token, exp: Date.now() + 3300e3 };
  return tok.v;
}

const authH = (t) => ({
  Authorization: "Bearer " + t,
  "Content-Type": "application/json",
});

function firestoreValue(value) {
  if (value === null || value === undefined) return { nullValue: null };
  if (typeof value === "boolean") return { booleanValue: value };
  if (typeof value === "number") {
    return Number.isInteger(value)
      ? { integerValue: String(value) }
      : { doubleValue: value };
  }
  if (typeof value === "string") return { stringValue: value };
  if (Array.isArray(value)) {
    return { arrayValue: { values: value.map(firestoreValue) } };
  }
  return {
    mapValue: {
      fields: Object.fromEntries(
        Object.entries(value).map(([key, item]) => [key, firestoreValue(item)])
      ),
    },
  };
}

const firestoreFields = (value) =>
  Object.fromEntries(
    Object.entries(value).map(([key, item]) => [key, firestoreValue(item)])
  );

function workerOrigin(req, env) {
  const origin = req.headers.get("Origin") || "";
  const allowed = String(env.APP_ORIGINS || "")
    .split(",")
    .map((item) => item.trim().replace(/\/$/, ""))
    .filter(Boolean);
  return allowed.includes(origin) ? origin : "";
}

async function fsPatchFields(projectId, t, path, fields) {
  const url = new URL(FS(projectId) + "/" + path);
  Object.keys(fields).forEach((field) =>
    url.searchParams.append("updateMask.fieldPaths", field)
  );
  const response = await fetch(url, {
    method: "PATCH",
    headers: authH(t),
    body: JSON.stringify({ fields: firestoreFields(fields) }),
  });
  if (!response.ok) {
    throw new Error(`Could not update Firestore document ${path}: ${response.status}`);
  }
}

async function fsDeleteDocument(projectId, t, path) {
  const response = await fetch(FS(projectId) + "/" + path, {
    method: "DELETE",
    headers: authH(t),
  });
  if (!response.ok && response.status !== 404) {
    throw new Error(`Could not delete Firestore document ${path}: ${response.status}`);
  }
}

async function fsListDocuments(projectId, t, path) {
  const documents = [];
  let pageToken = "";
  do {
    const url = new URL(FS(projectId) + "/" + path);
    url.searchParams.set("pageSize", "1000");
    if (pageToken) url.searchParams.set("pageToken", pageToken);
    const response = await fetch(url, { headers: authH(t) });
    if (response.status === 404) return documents;
    if (!response.ok) throw new Error(`Could not list Firestore documents ${path}: ${response.status}`);
    const result = await response.json();
    for (const document of result.documents || []) {
      documents.push({
        ...decF(document.fields),
        id: document.name.split("/").pop(),
      });
    }
    pageToken = result.nextPageToken || "";
  } while (pageToken);
  return documents;
}

async function fsGet(projectId, t, path) {
  const r = await fetch(FS(projectId) + "/" + path, { headers: authH(t) });
  return r.ok ? decF((await r.json()).fields) : null;
}

async function fsGetRetry(projectId, t, path, tries = 4) {
  for (let i = 0; i < tries; i++) {
    const item = await fsGet(projectId, t, path);
    if (item) return item;
    if (i < tries - 1) await new Promise((r) => setTimeout(r, 450));
  }
  return null;
}

async function fsUsers(projectId, t, field, op, val) {
  const r = await fetch(FS(projectId) + ":runQuery", {
    method: "POST",
    headers: authH(t),
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: "users" }],
        where: {
          fieldFilter: {
            field: { fieldPath: field },
            op,
            value: { stringValue: val },
          },
        },
      },
    }),
  });
  const a = await r.json();
  return (Array.isArray(a) ? a : [])
    .filter((x) => x.document)
    .map((x) => ({
      ...decF(x.document.fields),
      uid: x.document.name.split("/").pop(),
    }));
}

const dropToken = (projectId, t, uid, tk) =>
  fetch(FS(projectId) + ":commit", {
    method: "POST",
    headers: authH(t),
    body: JSON.stringify({
      writes: [
        {
          transform: {
            document: `projects/${projectId}/databases/(default)/documents/users/${uid}`,
            fieldTransforms: [
              {
                fieldPath: "pushTokens",
                removeAllFromArray: { values: [{ stringValue: tk }] },
              },
            ],
          },
        },
      ],
    }),
  });

async function fsDailyUsers(projectId, t) {
  const r = await fetch(FS(projectId) + ":runQuery", {
    method: "POST",
    headers: authH(t),
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: "users" }],
        where: {
          fieldFilter: {
            field: { fieldPath: "dailyReminder.enabled" },
            op: "EQUAL",
            value: { booleanValue: true },
          },
        },
      },
    }),
  });
  if (!r.ok) throw new Error("Could not query daily reminder users: " + r.status);
  const rows = await r.json();
  return (Array.isArray(rows) ? rows : [])
    .filter((x) => x.document)
    .map((x) => ({
      ...decF(x.document.fields),
      uid: x.document.name.split("/").pop(),
    }));
}

async function fsGroupTasks(projectId, t, gid, uid) {
  const r = await fetch(FS(projectId) + `/groups/${encodeURIComponent(gid)}:runQuery`, {
    method: "POST",
    headers: authH(t),
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: "tasks" }],
        where: {
          fieldFilter: {
            field: { fieldPath: "uid" },
            op: "EQUAL",
            value: { stringValue: uid },
          },
        },
      },
    }),
  });
  if (r.status === 404) return [];
  if (!r.ok) throw new Error(`Could not read tasks for group ${gid}: ${r.status}`);
  const rows = await r.json();
  return (Array.isArray(rows) ? rows : [])
    .filter((x) => x.document)
    .map((x) => ({
      ...decF(x.document.fields),
      id: x.document.name.split("/").pop(),
    }));
}

async function fsSchedules(projectId, t, uid) {
  const docs = [];
  let pageToken = "";
  do {
    const url = new URL(FS(projectId) + `/users/${encodeURIComponent(uid)}/schedules`);
    url.searchParams.set("pageSize", "1000");
    if (pageToken) url.searchParams.set("pageToken", pageToken);
    const r = await fetch(url, { headers: authH(t) });
    if (r.status === 404) return docs;
    if (!r.ok) throw new Error(`Could not read study schedules: ${r.status}`);
    const result = await r.json();
    for (const document of result.documents || []) {
      docs.push({
        ...decF(document.fields),
        id: document.name.split("/").pop(),
      });
    }
    pageToken = result.nextPageToken || "";
  } while (pageToken);
  return docs;
}

async function fsMarkDailySent(projectId, t, uid, date) {
  const url = new URL(FS(projectId) + `/users/${encodeURIComponent(uid)}`);
  url.searchParams.set("updateMask.fieldPaths", "dailyReminderLastSentDate");
  const r = await fetch(url, {
    method: "PATCH",
    headers: authH(t),
    body: JSON.stringify({
      fields: { dailyReminderLastSentDate: { stringValue: date } },
    }),
  });
  if (!r.ok) throw new Error(`Could not save daily reminder delivery state: ${r.status}`);
}

function zonedDateTime(date, timeZone) {
  const parts = Object.fromEntries(
    new Intl.DateTimeFormat("en-US", {
      timeZone,
      year: "numeric",
      month: "2-digit",
      day: "2-digit",
      hour: "2-digit",
      minute: "2-digit",
      hourCycle: "h23",
    })
      .formatToParts(date)
      .map((part) => [part.type, part.value])
  );
  return {
    date: `${parts.year}-${parts.month}-${parts.day}`,
    time: `${parts.hour}:${parts.minute}`,
  };
}

function addDateKeyDays(key, days) {
  const [year, month, day] = String(key).split("-").map(Number);
  const date = new Date(Date.UTC(year, month - 1, day + days));
  return `${date.getUTCFullYear()}-${String(date.getUTCMonth() + 1).padStart(2, "0")}-${String(date.getUTCDate()).padStart(2, "0")}`;
}

function formatDurationMinutes(value) {
  const total = Math.max(0, Math.round(Number(value) || 0));
  const hours = Math.floor(total / 60);
  const minutes = total % 60;
  return [
    hours ? `${hours} hr${hours === 1 ? "" : "s"}` : "",
    minutes ? `${minutes} min` : "",
  ]
    .filter(Boolean)
    .join(" ") || "0 min";
}

function dailyPlanSummary(tasks, schedules, date, timeZone) {
  const scheduleById = new Map(schedules.map((schedule) => [schedule.id, schedule]));
  const dueTasks = tasks.filter(
    (task) =>
      task.due &&
      task.due <= date &&
      Number(task.done || 0) < Number(task.total || 1)
  );
  const linkedScheduleIds = new Set(
    dueTasks.map((task) => task.sourceScheduleId).filter(Boolean)
  );
  const entries = dueTasks.map((task) => {
    const schedule = scheduleById.get(task.sourceScheduleId);
    return {
      title: String(task.title || "Untitled goal"),
      minutes: Number(schedule?.minutes) || 0,
      overdue: task.due < date,
    };
  });

  for (const schedule of schedules) {
    if (schedule.done || schedule.goalTaskId || linkedScheduleIds.has(schedule.id)) {
      continue;
    }
    const startDate =
      schedule.startDate ||
      (schedule.created
        ? zonedDateTime(new Date(schedule.created), timeZone).date
        : date);
    const scheduledDate =
      schedule.calendarDueDate ||
      addDateKeyDays(startDate, Math.max(0, (Number(schedule.day) || 1) - 1));
    if (scheduledDate > date) continue;
    entries.push({
      title: `Day ${schedule.day}: ${schedule.task || "Study task"}`,
      minutes: Number(schedule.minutes) || 0,
      overdue: scheduledDate < date,
    });
  }

  if (!entries.length) {
    return {
      title: "You are all caught up",
      body: "No unfinished goals or study-plan tasks are scheduled for today.",
    };
  }
  const totalMinutes = entries.reduce((sum, entry) => sum + entry.minutes, 0);
  const unestimated = entries.filter((entry) => !entry.minutes).length;
  const timeSummary = totalMinutes
    ? `${formatDurationMinutes(totalMinutes)} planned${unestimated ? ` · ${unestimated} task${unestimated === 1 ? "" : "s"} without an estimate` : ""}`
    : "Time estimates are not set";
  const taskSummary = entries
    .slice(0, 3)
    .map(
      (entry) =>
        `${entry.overdue ? "Overdue: " : ""}${entry.title} (${entry.minutes ? formatDurationMinutes(entry.minutes) : "time not set"})`
    )
    .join(" · ");
  const more = entries.length > 3 ? ` · +${entries.length - 3} more` : "";
  return {
    title: `${entries.length} task${entries.length === 1 ? "" : "s"} for today`,
    body: `${timeSummary} — ${taskSummary}${more}`.slice(0, 240),
  };
}

async function sendDailyReminders(env) {
  const sa = parseServiceAccount(env.SERVICE_ACCOUNT_JSON);
  const projectId = (env.PROJECT_ID || sa.project_id || "tracker-37e6e").trim();
  const t = await accessToken(sa);
  const users = await fsDailyUsers(projectId, t);
  let sentUsers = 0;
  let sentTokens = 0;

  for (const user of users) {
    try {
      const settings = user.dailyReminder || {};
      const timeZone = String(settings.timeZone || "Asia/Kolkata");
      const reminderTime = String(settings.time || "");
      if (!/^(?:[01]\d|2[0-3]):[0-5]\d$/.test(reminderTime)) continue;
      const local = zonedDateTime(new Date(), timeZone);
      if (local.time < reminderTime || user.dailyReminderLastSentDate === local.date) {
        continue;
      }

      const tokens = [...new Set((user.pushTokens || []).filter(Boolean))];
      if (!tokens.length) continue;
      const groupCodes = [
        ...new Set(
          [
            ...(Array.isArray(user.groupCodes) ? user.groupCodes : []),
            user.groupCode,
          ].filter(Boolean)
        ),
      ];
      const tasks = [];
      for (const gid of groupCodes) {
        tasks.push(...(await fsGroupTasks(projectId, t, gid, user.uid)));
      }
      const schedules = await fsSchedules(projectId, t, user.uid);
      const summary = dailyPlanSummary(tasks, schedules, local.date, timeZone);
      const data = {
        title: summary.title,
        body: summary.body,
        kind: "daily",
        uid: user.uid,
        peer: "",
        group: groupCodes[0] || "",
        tag: `daily_${local.date}`,
      };
      const results = await Promise.all(
        tokens.map(async (token) => {
          const response = await fetch(
            `https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`,
            {
              method: "POST",
              headers: authH(t),
              body: JSON.stringify({
                message: {
                  token,
                  data,
                  android: { priority: "high" },
                  webpush: {
                    headers: { Urgency: "high", TTL: "86400" },
                  },
                },
              }),
            }
          );
          if (response.ok) return true;
          const error = JSON.stringify(await response.json().catch(() => ({})));
          if (response.status === 404 || /UNREGISTERED|not a valid FCM/.test(error)) {
            await dropToken(projectId, t, user.uid, token);
          } else {
            console.error("Daily FCM error", response.status, error);
          }
          return false;
        })
      );
      const delivered = results.filter(Boolean).length;
      if (delivered) {
        await fsMarkDailySent(projectId, t, user.uid, local.date);
        sentUsers++;
        sentTokens += delivered;
      }
    } catch (e) {
      console.error("Daily reminder failed for user", user.uid, e);
    }
  }
  return { users: sentUsers, tokens: sentTokens };
}

async function firebaseCaller(req, env) {
  const bearer = (req.headers.get("Authorization") || "").replace(
    /^Bearer\s+/i,
    ""
  );
  if (!bearer) throw new Error("Missing Firebase authorization token");
  const sa = parseServiceAccount(env.SERVICE_ACCOUNT_JSON);
  const projectId = (env.PROJECT_ID || sa.project_id || "tracker-37e6e").trim();
  return {
    uid: await verifyFirebaseIdToken(bearer, projectId),
    projectId,
    sa,
    accessToken: await accessToken(sa),
  };
}

async function googleTokenRequest(form) {
  const response = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams(form),
  });
  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    throw new Error(
      `Google OAuth token request failed (${response.status}): ${payload.error_description || payload.error || "unknown error"}`
    );
  }
  return payload;
}

async function connectGoogleCalendar(req, env, origin) {
  const requestOrigin = workerOrigin(req, env);
  if (!requestOrigin || requestOrigin !== origin) {
    return J({ error: "origin_not_allowed" }, 403, origin || "*");
  }
  if (req.headers.get("X-Requested-With") !== "XmlHttpRequest") {
    return J({ error: "invalid_request_header" }, 400, origin);
  }
  const { uid, projectId, accessToken: firebaseToken } = await firebaseCaller(req, env);
  const { code } = await req.json();
  if (typeof code !== "string" || !code) {
    return J({ error: "missing_authorization_code" }, 400, origin);
  }
  if (
    !env.GOOGLE_CLIENT_ID ||
    !env.GOOGLE_CLIENT_SECRET ||
    !env.GOOGLE_TOKEN_ENCRYPTION_KEY ||
    !env.GOOGLE_TOKENS
  ) {
    return J({ error: "google_oauth_not_configured" }, 503, origin);
  }
  const result = await googleTokenRequest({
    code,
    client_id: env.GOOGLE_CLIENT_ID,
    client_secret: env.GOOGLE_CLIENT_SECRET,
    redirect_uri: origin,
    grant_type: "authorization_code",
  });
  let refreshToken = result.refresh_token;
  if (!refreshToken) {
    const saved = await env.GOOGLE_TOKENS.get(uid, "json");
    refreshToken = saved?.refreshToken
      ? await decryptGoogleToken(saved.refreshToken, env.GOOGLE_TOKEN_ENCRYPTION_KEY)
      : "";
  }
  if (!refreshToken || !result.access_token) {
    return J(
      { error: "Google did not return offline access. Disconnect the app in Google Account settings and reconnect." },
      502,
      origin
    );
  }
  await env.GOOGLE_TOKENS.put(
    uid,
    JSON.stringify({
      refreshToken: await encryptGoogleToken(refreshToken, env.GOOGLE_TOKEN_ENCRYPTION_KEY),
      updatedAt: new Date().toISOString(),
    })
  );
  await fsPatchFields(projectId, firebaseToken, `users/${uid}`, {
    googleCalendarConnected: true,
    googleCalendarBackgroundConnected: true,
  });
  return J(
    { connected: true, access_token: result.access_token, expires_in: result.expires_in || 3600 },
    200,
    origin
  );
}

async function disconnectGoogleCalendar(req, env, origin) {
  const requestOrigin = workerOrigin(req, env);
  if (!requestOrigin || requestOrigin !== origin) {
    return J({ error: "origin_not_allowed" }, 403, origin || "*");
  }
  if (req.headers.get("X-Requested-With") !== "XmlHttpRequest") {
    return J({ error: "invalid_request_header" }, 400, origin);
  }
  const { uid, projectId, accessToken: firebaseToken } = await firebaseCaller(req, env);
  if (!env.GOOGLE_TOKENS) {
    return J({ error: "google_token_storage_not_configured" }, 503, origin);
  }
  const saved = await env.GOOGLE_TOKENS.get(uid, "json");
  if (saved?.refreshToken) {
    const refreshToken = await decryptGoogleToken(
      saved.refreshToken,
      env.GOOGLE_TOKEN_ENCRYPTION_KEY
    );
    const response = await fetch("https://oauth2.googleapis.com/revoke", {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({ token: refreshToken }),
    });
    if (!response.ok) {
      throw new Error(`Google token revocation failed (${response.status})`);
    }
  }
  await env.GOOGLE_TOKENS.delete(uid);
  await fsPatchFields(projectId, firebaseToken, `users/${uid}`, {
    googleCalendarConnected: false,
    googleCalendarBackgroundConnected: false,
  });
  return J({ connected: false }, 200, origin);
}

async function googleCalendarRequest(token, path, options = {}) {
  const response = await fetch(`https://www.googleapis.com/calendar/v3${path}`, {
    ...options,
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
      ...(options.headers || {}),
    },
  });
  if (response.status === 204) return null;
  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    const error = new Error(
      payload.error?.message || `Google Calendar request failed (${response.status})`
    );
    error.status = response.status;
    throw error;
  }
  return payload;
}

function googleEventDate(event) {
  if (event.start?.date) return event.start.date;
  return String(event.start?.dateTime || "").slice(0, 10);
}

async function listGoogleCalendarEvents(token, range) {
  const events = [];
  let pageToken = "";
  do {
    const params = new URLSearchParams({
      timeMin: range.timeMin,
      timeMax: range.timeMax,
      singleEvents: "true",
      showDeleted: "true",
      orderBy: "startTime",
      maxResults: "2500",
    });
    if (pageToken) params.set("pageToken", pageToken);
    const result = await googleCalendarRequest(
      token,
      `/calendars/primary/events?${params}`
    );
    events.push(...(result.items || []));
    pageToken = result.nextPageToken || "";
  } while (pageToken);
  return events;
}

function istCalendarMonthRange() {
  const parts = zonedDateTime(new Date(), "Asia/Kolkata").date.split("-");
  const first = `${parts[0]}-${parts[1]}-01`;
  const [year, month] = parts.map(Number);
  const next = month === 12 ? `${year + 1}-01-01` : `${year}-${String(month + 1).padStart(2, "0")}-01`;
  return {
    first,
    next,
    timeMin: `${first}T00:00:00+05:30`,
    timeMax: `${next}T00:00:00+05:30`,
  };
}

function calendarSyncItemsForUser(user, tasks, schedules) {
  const ownGoals = tasks
    .filter((task) => task.uid === user.uid)
    .map((task) => ({
      key: `goal_${task.groupCode}_${task.id}`,
      type: "goal",
      id: task.id,
      groupCode: task.groupCode,
      date: task.due || "",
      title: task.title || "",
      googleTitle: task.title || "",
      done: Number(task.done) || 0,
      total: Number(task.total) || 1,
      complete: Number(task.done || 0) >= Number(task.total || 1),
    }));
  const linkedScheduleIds = new Set(
    tasks
      .filter((task) => task.uid === user.uid)
      .map((task) => task.sourceScheduleId)
      .filter(Boolean)
  );
  const plannerDays = schedules
    .filter((schedule) => !schedule.goalTaskId && !linkedScheduleIds.has(schedule.id))
    .map((schedule) => {
      const start =
        schedule.startDate ||
        (schedule.created
          ? zonedDateTime(new Date(schedule.created), "Asia/Kolkata").date
          : zonedDateTime(new Date(), "Asia/Kolkata").date);
      const day = Math.max(1, Number(schedule.day) || 1);
      const task = String(schedule.task || "Study task");
      return {
        key: `plan_${schedule.id}`,
        type: "plan",
        id: schedule.id,
        date: schedule.calendarDueDate || addDateKeyDays(start, day - 1),
        title: `Day ${day}: ${task}`,
        googleTitle: task,
        complete: !!schedule.done,
        minutes: Number(schedule.minutes) || 60,
        day,
      };
    });
  return [...ownGoals, ...plannerDays];
}

async function updateCalendarItemFromGoogle(projectId, firebaseToken, item, title, date) {
  const safeTitle = String(title || item.googleTitle).trim().slice(0, 200) || item.googleTitle;
  const safeDate = /^\d{4}-\d{2}-\d{2}$/.test(date) ? date : item.date;
  const fields = {};
  if (item.type === "goal") {
    if (safeTitle !== item.googleTitle) fields.title = safeTitle;
    if (safeDate && safeDate !== item.date) fields.due = safeDate;
    if (Object.keys(fields).length) {
      await fsPatchFields(
        projectId,
        firebaseToken,
        `groups/${encodeURIComponent(item.groupCode)}/tasks/${encodeURIComponent(item.id)}`,
        fields
      );
    }
  } else {
    if (safeTitle !== item.googleTitle) fields.task = safeTitle;
    if (safeDate && safeDate !== item.date) fields.calendarDueDate = safeDate;
    if (Object.keys(fields).length) {
      await fsPatchFields(
        projectId,
        firebaseToken,
        `users/${encodeURIComponent(item.uid)}/schedules/${encodeURIComponent(item.id)}`,
        fields
      );
    }
  }
  item.googleTitle = safeTitle;
  item.date = safeDate;
}

function googleEventBody(uid, item) {
  return {
    summary: item.googleTitle,
    description:
      item.type === "plan"
        ? `Streakmates study plan · ${formatDurationMinutes(item.minutes)} planned · ${item.complete ? "Completed" : "Not completed"}`
        : `Streakmates goal · ${Math.min(item.done, item.total)}/${item.total} complete`,
    start: { date: item.date },
    end: { date: addDateKeyDays(item.date, 1) },
    extendedProperties: {
      private: {
        sm_uid: uid,
        sm_item_key: item.key,
        sm_item_type: item.type,
      },
    },
  };
}

async function syncGoogleCalendarUser(projectId, firebaseToken, clientId, clientSecret, user, savedToken) {
  const tokenResult = await googleTokenRequest({
    client_id: clientId,
    client_secret: clientSecret,
    refresh_token: savedToken.refreshToken,
    grant_type: "refresh_token",
  });
  const token = tokenResult.access_token;
  if (!token) throw new Error("Google did not return an access token");

  const groupCodes = [
    ...new Set(
      [...(Array.isArray(user.groupCodes) ? user.groupCodes : []), user.groupCode].filter(Boolean)
    ),
  ];
  const tasks = [];
  for (const groupCode of groupCodes) {
    const groupTasks = await fsGroupTasks(projectId, firebaseToken, groupCode, user.uid);
    tasks.push(...groupTasks.map((task) => ({ ...task, groupCode })));
  }
  const schedules = await fsSchedules(projectId, firebaseToken, user.uid);
  const items = calendarSyncItemsForUser(user, tasks, schedules);
  items.forEach((item) => {
    item.uid = user.uid;
  });
  const itemsByKey = new Map(items.map((item) => [item.key, item]));
  const linksPath = `users/${encodeURIComponent(user.uid)}/googleCalendarLinks`;
  const links = new Map(
    (await fsListDocuments(projectId, firebaseToken, linksPath)).map((link) => [
      link.id,
      { ...link, key: link.id },
    ])
  );
  const range = istCalendarMonthRange();
  const listedEvents = await listGoogleCalendarEvents(token, range);
  const eventsById = new Map(listedEvents.map((event) => [event.id, event]));
  const eventsByKey = new Map();
  for (const event of listedEvents) {
    const privateData = event.extendedProperties?.private;
    if (privateData?.sm_uid === user.uid && itemsByKey.has(privateData.sm_item_key)) {
      eventsByKey.set(privateData.sm_item_key, event);
      if (!links.has(privateData.sm_item_key)) {
        const item = itemsByKey.get(privateData.sm_item_key);
        const link = {
          key: privateData.sm_item_key,
          eventId: event.id,
          itemType: item.type,
          groupCode: item.groupCode || "",
          title: event.summary || "",
          date: googleEventDate(event),
          disabled: false,
        };
        await fsPatchFields(projectId, firebaseToken, `${linksPath}/${encodeURIComponent(link.key)}`, link);
        links.set(link.key, link);
      }
    }
  }

  for (const [key, link] of [...links]) {
    if (link.itemType === "goal" && link.groupCode && !groupCodes.includes(link.groupCode)) {
      continue;
    }
    if (itemsByKey.has(key)) continue;
    if (link.eventId) {
      try {
        await googleCalendarRequest(
          token,
          `/calendars/primary/events/${encodeURIComponent(link.eventId)}`,
          { method: "DELETE" }
        );
      } catch (error) {
        if (error.status !== 404 && error.status !== 410) throw error;
      }
    }
    await fsDeleteDocument(projectId, firebaseToken, `${linksPath}/${encodeURIComponent(key)}`);
    links.delete(key);
  }

  const syncKeys = new Set(
    items
      .filter((item) => item.date && item.date >= range.first && item.date < range.next)
      .map((item) => item.key)
  );
  links.forEach((link, key) => {
    const item = itemsByKey.get(key);
    if (item && (!item.date || (item.date >= range.first && item.date < range.next))) {
      syncKeys.add(key);
    }
  });
  eventsByKey.forEach((_event, key) => syncKeys.add(key));

  for (const key of syncKeys) {
    const item = itemsByKey.get(key);
    if (!item) continue;
    const link = links.get(key);
    if (link?.disabled) continue;
    if (!item.date) {
      if (link?.eventId) {
        try {
          await googleCalendarRequest(
            token,
            `/calendars/primary/events/${encodeURIComponent(link.eventId)}`,
            { method: "DELETE" }
          );
        } catch (error) {
          if (error.status !== 404 && error.status !== 410) throw error;
        }
      }
      await fsDeleteDocument(projectId, firebaseToken, `${linksPath}/${encodeURIComponent(key)}`);
      links.delete(key);
      continue;
    }
    let event = link?.eventId ? eventsById.get(link.eventId) || null : eventsByKey.get(key) || null;
    if (link?.eventId && !event) {
      try {
        event = await googleCalendarRequest(
          token,
          `/calendars/primary/events/${encodeURIComponent(link.eventId)}`
        );
      } catch (error) {
        if (error.status === 404 || error.status === 410) {
          const disabledLink = { ...link, eventId: "", disabled: true };
          await fsPatchFields(
            projectId,
            firebaseToken,
            `${linksPath}/${encodeURIComponent(key)}`,
            disabledLink
          );
          links.set(key, disabledLink);
          continue;
        }
        throw error;
      }
    }
    if (event?.status === "cancelled") {
      const disabledLink = { ...link, eventId: "", disabled: true };
      await fsPatchFields(
        projectId,
        firebaseToken,
        `${linksPath}/${encodeURIComponent(key)}`,
        disabledLink
      );
      links.set(key, disabledLink);
      continue;
    }
    if (!event) {
      if (!(item.date >= range.first && item.date < range.next)) continue;
      event = await googleCalendarRequest(token, "/calendars/primary/events", {
        method: "POST",
        body: JSON.stringify(googleEventBody(user.uid, item)),
      });
      const newLink = {
        eventId: event.id,
        itemType: item.type,
        groupCode: item.groupCode || "",
        title: event.summary || item.googleTitle,
        date: googleEventDate(event),
        disabled: false,
      };
      await fsPatchFields(projectId, firebaseToken, `${linksPath}/${encodeURIComponent(key)}`, newLink);
      links.set(key, { ...newLink, key });
      continue;
    }

    const baselineTitle = String(link?.title ?? event.summary ?? "");
    const baselineDate = String(link?.date ?? googleEventDate(event));
    const remoteTitle = String(event.summary || item.googleTitle);
    const remoteDate = googleEventDate(event) || item.date;
    const remoteTitleChanged = remoteTitle !== baselineTitle;
    const localTitleChanged = item.googleTitle !== baselineTitle;
    const remoteDateChanged = remoteDate !== baselineDate;
    const localDateChanged = item.date !== baselineDate;
    const patch = {};
    if (remoteTitleChanged) {
      await updateCalendarItemFromGoogle(projectId, firebaseToken, item, remoteTitle, item.date);
    } else if (localTitleChanged) {
      patch.summary = item.googleTitle;
    }
    if (remoteDateChanged) {
      await updateCalendarItemFromGoogle(projectId, firebaseToken, item, item.googleTitle, remoteDate);
    } else if (localDateChanged) {
      patch.start = { date: item.date };
      patch.end = { date: addDateKeyDays(item.date, 1) };
    }
    if (Object.keys(patch).length) {
      event = await googleCalendarRequest(
        token,
        `/calendars/primary/events/${encodeURIComponent(event.id)}`,
        { method: "PATCH", body: JSON.stringify(patch) }
      );
    }
    const updatedLink = {
      eventId: event.id,
      itemType: item.type,
      groupCode: item.groupCode || "",
      title: event.summary || item.googleTitle,
      date: googleEventDate(event) || item.date,
      disabled: false,
    };
    if (
      !link ||
      link.eventId !== updatedLink.eventId ||
      link.itemType !== updatedLink.itemType ||
      (link.groupCode || "") !== updatedLink.groupCode ||
      link.title !== updatedLink.title ||
      link.date !== updatedLink.date ||
      link.disabled !== updatedLink.disabled
    ) {
      await fsPatchFields(
        projectId,
        firebaseToken,
        `${linksPath}/${encodeURIComponent(key)}`,
        updatedLink
      );
    }
    links.set(key, { ...updatedLink, key });
  }
}

async function syncGoogleCalendars(env) {
  if (
    !env.GOOGLE_CLIENT_ID ||
    !env.GOOGLE_CLIENT_SECRET ||
    !env.GOOGLE_TOKEN_ENCRYPTION_KEY ||
    !env.GOOGLE_TOKENS
  ) {
    console.log("Google Calendar background sync skipped: OAuth credentials are not configured.");
    return { users: 0 };
  }
  const sa = parseServiceAccount(env.SERVICE_ACCOUNT_JSON);
  const projectId = (env.PROJECT_ID || sa.project_id || "tracker-37e6e").trim();
  const firebaseToken = await accessToken(sa);
  let synced = 0;
  let cursor;
  do {
    const page = await env.GOOGLE_TOKENS.list({ cursor, limit: 1000 });
    for (const key of page.keys || []) {
      const uid = key.name;
      try {
        const stored = await env.GOOGLE_TOKENS.get(uid, "json");
        if (!stored?.refreshToken) continue;
        const refreshToken = await decryptGoogleToken(
          stored.refreshToken,
          env.GOOGLE_TOKEN_ENCRYPTION_KEY
        );
        const user = await fsGet(projectId, firebaseToken, `users/${encodeURIComponent(uid)}`);
        if (!user) continue;
        await syncGoogleCalendarUser(
          projectId,
          firebaseToken,
          env.GOOGLE_CLIENT_ID,
          env.GOOGLE_CLIENT_SECRET,
          { ...user, uid },
          { refreshToken }
        );
        synced++;
      } catch (error) {
        console.error("Google Calendar background sync failed for user", uid, error.message);
        if (/invalid_grant|token has been expired or revoked/i.test(error.message || "")) {
          await env.GOOGLE_TOKENS.delete(uid);
          await fsPatchFields(projectId, firebaseToken, `users/${encodeURIComponent(uid)}`, {
            googleCalendarConnected: false,
            googleCalendarBackgroundConnected: false,
          });
        }
      }
    }
    cursor = page.list_complete ? undefined : page.cursor;
  } while (cursor);
  return { users: synced };
}

async function notify(req, env) {
  const bearer = (req.headers.get("Authorization") || "").replace(
    /^Bearer\s+/i,
    ""
  );
  const { gid, kind, refId } = await req.json().catch(() => ({}));
  if (!bearer || !gid || !kind || !refId) return J({ error: "bad_request" }, 400);

  const sa = parseServiceAccount(env.SERVICE_ACCOUNT_JSON);
  const projectId = (env.PROJECT_ID || sa.project_id || "tracker-37e6e").trim();

  let caller;
  try {
    caller = await verifyFirebaseIdToken(bearer, projectId);
  } catch (e) {
    return J({ error: "auth_failed: " + (e.message || "invalid token") }, 401);
  }

  const t = await accessToken(sa);
  const me = await fsGet(projectId, t, "users/" + caller);
  if (!me || !(me.groupCodes?.includes(gid) || me.groupCode === gid)) {
    return J({ error: "not_a_member" }, 403);
  }

  const gname = (await fsGet(projectId, t, "groups/" + gid))?.name || "Group";
  const myName = me.username || "A member";

  let data,
    to = null;

  if (kind === "test") {
    data = {
      title: "Streakmates test",
      body: "Background push works.",
      kind: "group",
      uid: caller,
      peer: caller,
      group: gid,
      tag: "test",
    };
    to = [caller];
  } else if (kind === "message" || kind === "dm") {
    const dm = kind === "dm";
    const message = dm
      ? await fsGetRetry(projectId, t, `groups/${gid}/privateMessages/${refId}`)
      : await fsGetRetry(projectId, t, `groups/${gid}/messages/${refId}`);
    if (
      !message ||
      (message.fromUid || message.uid) !== caller ||
      (dm && (message.type !== "dm" || message.groupCode !== gid)) ||
      (!dm && message.type !== "group")
    ) {
      return J({ error: "bad_message" }, 403);
    }
    let body = message.text || "";
    if (message.bundle) {
      body = `Shared "${message.bundle.title}"${body ? " — " + body : ""}`;
    } else if (message.img) {
      body = body ? "📷 " + body : "📷 Sent a photo";
    }
    data = {
      title: dm ? myName : `${myName} · ${gname}`,
      body: body.slice(0, 140),
      kind: dm ? "dm" : "group",
      peer: caller,
      uid: caller,
      group: gid,
      tag: "m_" + refId,
    };
    if (dm) to = message.toUids || [];
  } else if (kind === "goal_added" || kind === "goal_done") {
    const g = await fsGetRetry(projectId, t, `groups/${gid}/tasks/${refId}`);
    if (!g || g.uid !== caller) return J({ error: "bad_goal" }, 403);
    if (kind === "goal_done" && !(g.done >= g.total)) {
      return J({ sent: 0, tokens: 0, note: "goal not complete" });
    }
    data = {
      title:
        kind === "goal_added"
          ? `${myName} added a goal`
          : `${myName} completed a goal 🎉`,
      body: String(g.title || "").slice(0, 140),
      kind: "goal",
      uid: caller,
      peer: caller,
      group: gid,
      tag: "goal_" + refId,
    };
  } else {
    return J({ error: "bad_kind" }, 400);
  }

  const [a, b] = await Promise.all([
    fsUsers(projectId, t, "groupCodes", "ARRAY_CONTAINS", gid),
    fsUsers(projectId, t, "groupCode", "EQUAL", gid),
  ]);
  const map = new Map();
  [...a, ...b].forEach((u) => map.set(u.uid, u));

  const owner = new Map();
  [...map.values()]
    .filter((u) => (to ? to.includes(u.uid) && u.uid !== undefined : u.uid !== caller))
    .forEach((u) =>
      [...new Set(u.pushTokens || [])].forEach((tk) => owner.set(tk, u.uid))
    );

  const res = await Promise.all(
    [...owner.keys()].map(async (tk) => {
      const r = await fetch(
        `https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`,
        {
          method: "POST",
          headers: authH(t),
          body: JSON.stringify({
            message: {
              token: tk,
              data,
              android: { priority: "high" },
              webpush: { headers: { Urgency: "high", TTL: "86400" } },
            },
          }),
        }
      );
      if (r.ok) return true;
      const e = JSON.stringify(await r.json().catch(() => ({})));
      if (r.status === 404 || /UNREGISTERED|not a valid FCM/.test(e)) {
        await dropToken(projectId, t, owner.get(tk), tk);
      } else {
        console.error("FCM error", r.status, e);
      }
      return false;
    })
  );

  return J({ sent: res.filter(Boolean).length, tokens: owner.size });
}

export default {
  async scheduled(controller, env, ctx) {
    ctx.waitUntil(
      (async () => {
        const scheduledAt = Number(controller.scheduledTime) || Date.now();
        const jobs = [
          sendDailyReminders(env)
            .then((result) => console.log("Daily reminders delivered:", result))
            .catch((error) => console.error("Daily reminder cron failed:", error)),
        ];
        if (new Date(scheduledAt).getUTCMinutes() % 15 === 0) {
          jobs.push(
            syncGoogleCalendars(env)
              .then((result) => console.log("Google Calendar background sync complete:", result))
              .catch((error) => console.error("Google Calendar background sync cron failed:", error))
          );
        }
        await Promise.all(jobs);
      })()
    );
  },
  async fetch(req, env) {
    if (req.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS });
    }
    if (new URL(req.url).pathname === "/youtube/playlist") {
      try {
        return await getYouTubePlaylist(req);
      } catch (e) {
        console.error("YouTube playlist import failed:", e.message);
        return J({ error: "youtube_playlist_import_failed" }, 502, req.headers.get("Origin") || "*");
      }
    }
    if (req.method === "GET") {
      let hasValidSA = false;
      let saError = null;
      try {
        parseServiceAccount(env.SERVICE_ACCOUNT_JSON);
        hasValidSA = true;
      } catch (e) {
        saError = e.message;
      }
      return J({
        ok: hasValidSA,
        SERVICE_ACCOUNT_JSON_VALID: hasValidSA,
        ...(saError ? { saError } : {}),
        PROJECT_ID: (env.PROJECT_ID || "tracker-37e6e").trim(),
        GOOGLE_CALENDAR_CONFIGURED: Boolean(
          env.GOOGLE_CLIENT_ID &&
            env.GOOGLE_CLIENT_SECRET &&
            env.GOOGLE_TOKEN_ENCRYPTION_KEY &&
            env.GOOGLE_TOKENS &&
            String(env.APP_ORIGINS || "").trim()
        ),
      });
    }
    const path = new URL(req.url).pathname;
    if (path === "/google/connect" || path === "/google/disconnect") {
      const origin = req.headers.get("Origin") || "";
      try {
        if (req.method !== "POST") {
          return J({ error: "method_not_allowed" }, 405, origin || "*");
        }
        return path === "/google/connect"
          ? await connectGoogleCalendar(req, env, origin)
          : await disconnectGoogleCalendar(req, env, origin);
      } catch (e) {
        console.error("Google Calendar OAuth request failed:", e.message);
        return J({ error: e.message || "Google Calendar request failed" }, 500, origin || "*");
      }
    }
    if (path !== "/notify") {
      return J({ error: "not_found" }, 404);
    }
    try {
      return await notify(req, env);
    } catch (e) {
      console.error("Worker error:", e);
      return J({ error: String(e.message || e) }, 500);
    }
  },
};