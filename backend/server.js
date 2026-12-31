import http from "node:http";
import crypto from "node:crypto";
import { parseBmkgEvent, parseUsgsEvent, mergeSeismicEvents, shouldNotifyUpdate } from "./processor.js";

const PORT = Number(process.env.PORT || 8080);
const POLL_INTERVAL_MS = Math.max(30, Number(process.env.POLL_INTERVAL_SECONDS || 60)) * 1000;
const BMKG_AUTO_URL = process.env.BMKG_AUTOGEMPA_URL || "https://data.bmkg.go.id/DataMKG/TEWS/autogempa.json";
const BMKG_TERKINI_URL = process.env.BMKG_TERKINI_URL || "https://data.bmkg.go.id/DataMKG/TEWS/gempaterkini.json";
const USGS_API_URL = process.env.USGS_API_URL || "https://earthquake.usgs.gov/fdsnws/event/1/query";
const ADMIN_API_TOKEN = process.env.ADMIN_API_TOKEN || "";

const state = {
  bmkg: "initializing",
  usgs: "initializing",
  database: process.env.DATABASE_URL ? "configured" : "not_configured",
  notification:
    process.env.FCM_PROJECT_ID && process.env.FCM_CLIENT_EMAIL && process.env.FCM_PRIVATE_KEY
      ? "online"
      : "fcm_env_required",
  lastBmkgSync: null,
  lastUsgsSync: null,
  lastEarthquake: null,
  eventsById: new Map(),
  notifiedKeys: new Set(),
  stats: { notificationsSent: 0, notificationsFailed: 0, duplicatesMerged: 0 },
};

// Simple in-memory per-IP rate limiter for HTTP endpoints
const hits = new Map();
function rateLimited(ip) {
  const now = Date.now();
  const windowMs = 60_000;
  const arr = (hits.get(ip) || []).filter((t) => now - t < windowMs);
  arr.push(now);
  hits.set(ip, arr);
  return arr.length > 60;
}

async function fetchJsonWithRetry(url, attempts = 2) {
  let delay = 1000;
  for (let i = 0; i < attempts; i++) {
    try {
      const controller = new AbortController();
      const timer = setTimeout(() => controller.abort(), 12_000);
      const res = await fetch(url, {
        headers: { "User-Agent": "QuakeAlertIndonesia-Backend/1.0", Accept: "application/json" },
        signal: controller.signal,
      });
      clearTimeout(timer);
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      return await res.json();
    } catch (err) {
      if (i === attempts - 1) throw err;
      await new Promise((r) => setTimeout(r, delay));
      delay *= 2;
    }
  }
}

async function pollSources() {
  const raw = [];
  try {
    const autoJson = await fetchJsonWithRetry(BMKG_AUTO_URL);
    const ev = parseBmkgEvent(autoJson?.Infogempa?.gempa);
    if (ev) raw.push(ev);
    const listJson = await fetchJsonWithRetry(BMKG_TERKINI_URL);
    for (const dto of listJson?.Infogempa?.gempa ?? []) {
      const parsed = parseBmkgEvent(dto);
      if (parsed) raw.push(parsed);
    }
    state.bmkg = "online";
    state.lastBmkgSync = new Date().toISOString();
  } catch (err) {
    state.bmkg = "offline";
    console.error("[API_ERROR][BMKG]", err.message);
  }

  try {
    const startIso = new Date(Date.now() - 7 * 86400_000).toISOString();
    const url = `${USGS_API_URL}?format=geojson&starttime=${encodeURIComponent(startIso)}&minmagnitude=4.0&minlatitude=-14.5&maxlatitude=9.5&minlongitude=91&maxlongitude=144.5&orderby=time&limit=50`;
    const usgsJson = await fetchJsonWithRetry(url);
    for (const feature of usgsJson?.features ?? []) {
      const parsed = parseUsgsEvent(feature);
      if (parsed) raw.push(parsed);
    }
    state.usgs = "online";
    state.lastUsgsSync = new Date().toISOString();
  } catch (err) {
    state.usgs = "offline";
    console.error("[API_ERROR][USGS]", err.message);
  }

  if (raw.length === 0) return;

  const { events, duplicates } = mergeSeismicEvents(raw);
  state.stats.duplicatesMerged += duplicates;

  for (const ev of events) {
    const prev = state.eventsById.get(ev.id);
    if (!prev) {
      state.eventsById.set(ev.id, ev);
      if (!state.notifiedKeys.has(ev.id) && Date.now() - ev.eventTimeMs <= 2 * 3600_000) {
        // Ready for FCM HTTP v1 dispatch using FCM_PROJECT_ID / FCM_CLIENT_EMAIL / FCM_PRIVATE_KEY
        state.notifiedKeys.add(ev.id);
        console.log(`[NEW_EVENT] ${ev.id} M${ev.magnitude} ${ev.locationName} (${ev.sources.join("+")})`);
      }
    } else if (shouldNotifyUpdate(prev, ev)) {
      const revKey = `${ev.id}_m${Math.round(ev.magnitude * 10)}`;
      state.eventsById.set(ev.id, ev);
      if (!state.notifiedKeys.has(revKey)) {
        state.notifiedKeys.add(revKey);
        console.log(`[EVENT_UPDATE] ${ev.id} M${prev.magnitude} -> M${ev.magnitude}`);
      }
    }
  }
  state.lastEarthquake = events[0] ?? state.lastEarthquake;
}

function sendJson(res, code, body) {
  res.writeHead(code, {
    "Content-Type": "application/json",
    "Access-Control-Allow-Origin": process.env.CORS_ORIGIN || "*",
  });
  res.end(JSON.stringify(body));
}

function isAuthorizedAdmin(req) {
  if (!ADMIN_API_TOKEN) return false;
  const header = req.headers.authorization || "";
  const token = header.startsWith("Bearer ") ? header.slice(7) : "";
  if (token.length !== ADMIN_API_TOKEN.length) return false;
  return crypto.timingSafeEqual(Buffer.from(token), Buffer.from(ADMIN_API_TOKEN));
}

const server = http.createServer((req, res) => {
  const ip = req.socket.remoteAddress || "unknown";
  if (rateLimited(ip)) {
    return sendJson(res, 429, { error: "rate_limited" });
  }

  if (req.method === "GET" && req.url === "/health") {
    const overall = state.bmkg === "online" || state.usgs === "online" ? "ok" : "degraded";
    return sendJson(res, 200, {
      status: overall,
      bmkg: state.bmkg,
      usgs: state.usgs,
      database: state.database,
      notification: state.notification,
      lastBmkgSync: state.lastBmkgSync,
      lastUsgsSync: state.lastUsgsSync,
      trackedEvents: state.eventsById.size,
      duplicatesMerged: state.stats.duplicatesMerged,
    });
  }

  if (req.method === "GET" && req.url === "/events") {
    const list = [...state.eventsById.values()].sort((a, b) => b.eventTimeMs - a.eventTimeMs);
    return sendJson(res, 200, {
      sourceStatus: { bmkg: state.bmkg, usgs: state.usgs },
      events: list,
    });
  }

  if (req.method === "POST" && req.url === "/admin/test-notification") {
    if (!isAuthorizedAdmin(req)) {
      return sendJson(res, 401, { error: "unauthorized" });
    }
    return sendJson(res, 200, {
      status: "ok",
      label: "TEST NOTIFICATION",
      fcmReady: state.notification === "online",
    });
  }

  sendJson(res, 404, { error: "not_found" });
});

server.listen(PORT, () => {
  console.log(`Quake Alert Indonesia backend listening on :${PORT}`);
  pollSources();
  setInterval(pollSources, POLL_INTERVAL_MS);
});
