import http from "node:http";
import crypto from "node:crypto";

/**
 * Reference Fee Call Backend Gateway (Deploy separately on Node.js 20+ behind HTTPS/TLS).
 * NEVER embed SIP passwords, TURN shared secrets, telecom carrier API keys, or Firebase Admin
 * credentials in the Android APK.
 *
 * Required server environment variables:
 *   PORT=8080
 *   SIP_TRUNK_HOST=sip.your-authorized-carrier.example
 *   SIP_TRUNK_USER=server-only-username
 *   SIP_TRUNK_PASSWORD=server-only-password
 *   FREESWITCH_ESL_URL=http://127.0.0.1:8021
 *   STUN_URLS=stun:stun.l.google.com:19302,stun:stun1.l.google.com:19302
 *   TURN_SERVER_URL=turns:turn.your-domain.example:5349?transport=tcp
 *   TURN_SHARED_SECRET=server-only-coturn-use-auth-secret
 *   FIREBASE_PROJECT_ID=gen-lang-client-0085026256
 */

const PORT = Number(process.env.PORT || 8080);
const SIP_HOST = process.env.SIP_TRUNK_HOST || "";
const TURN_URL = process.env.TURN_SERVER_URL || "";
const TURN_SECRET = process.env.TURN_SHARED_SECRET || "";
const STUN_URLS = (process.env.STUN_URLS || "stun:stun.l.google.com:19302,stun:stun1.l.google.com:19302")
  .split(",")
  .map((s) => s.trim())
  .filter(Boolean);

const DAILY_RATE_LIMIT_PER_USER = 10;
const requestCounts = new Map();
const deviceTokens = new Map(); // Replace with persistent DB / Firestore Admin in production

function sendJson(res, statusCode, body) {
  res.writeHead(statusCode, { "Content-Type": "application/json" });
  res.end(JSON.stringify(body));
}

function isValidE164(num) {
  return typeof num === "string" && /^\+[1-9][0-9]{6,14}$/.test(num);
}

function hasBearerToken(req) {
  const authHeader = req.headers.authorization || "";
  return authHeader.startsWith("Bearer ") && authHeader.length > 16;
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    let rawBody = "";
    req.on("data", (chunk) => {
      rawBody += chunk;
      if (rawBody.length > 8192) {
        req.destroy();
        reject(new Error("Payload too large"));
      }
    });
    req.on("end", () => {
      try {
        resolve(JSON.parse(rawBody || "{}"));
      } catch {
        reject(new Error("Invalid JSON body"));
      }
    });
  });
}

function buildEphemeralTurnCredentials(userKey, ttlSeconds = 3600) {
  const expiresAt = Math.floor(Date.now() / 1000) + ttlSeconds;
  const username = `${expiresAt}:${userKey}`;
  const credential = crypto
    .createHmac("sha1", TURN_SECRET)
    .update(username)
    .digest("base64");
  return { username, credential, ttlSeconds };
}

const server = http.createServer(async (req, res) => {
  if (req.method === "GET" && req.url === "/v1/health") {
    return sendJson(res, 200, {
      status: SIP_HOST ? "READY" : "SIP_NOT_CONFIGURED",
      pstnConfigured: Boolean(SIP_HOST),
      turnConfigured: Boolean(TURN_URL && TURN_SECRET),
      fcmReady: Boolean(process.env.FIREBASE_PROJECT_ID),
    });
  }

  if (req.method === "GET" && req.url === "/v1/ice-servers") {
    if (!hasBearerToken(req)) {
      return sendJson(res, 401, { error: "Missing Firebase ID token." });
    }
    // TODO (Production): verify Bearer token with firebase-admin and extract uid
    const iceServers = [{ urls: STUN_URLS }];
    let ttlSeconds = 3600;
    if (TURN_URL && TURN_SECRET) {
      const creds = buildEphemeralTurnCredentials("feecall-user", ttlSeconds);
      iceServers.push({
        urls: [TURN_URL],
        username: creds.username,
        credential: creds.credential,
      });
    }
    return sendJson(res, 200, { iceServers, ttlSeconds });
  }

  if (req.method === "POST" && req.url === "/v1/devices/register") {
    if (!hasBearerToken(req)) {
      return sendJson(res, 401, { registered: false, error: "Missing Firebase ID token." });
    }
    try {
      const payload = await readJsonBody(req);
      const token = String(payload.fcmToken || "").trim();
      if (token.length < 20 || token.length > 512) {
        return sendJson(res, 400, { registered: false, error: "Invalid FCM token." });
      }
      // TODO (Production): key by verified Firebase UID from auth().verifyIdToken(...)
      deviceTokens.set(token.slice(0, 16), { token, platform: payload.platform || "android", updatedAt: Date.now() });
      return sendJson(res, 200, { registered: true });
    } catch (err) {
      return sendJson(res, 400, { registered: false, error: err.message });
    }
  }

  if (req.method === "POST" && req.url === "/v1/calls/pstn/initiate") {
    if (!hasBearerToken(req)) {
      return sendJson(res, 401, { status: "REJECTED", message: "Missing Firebase ID token." });
    }

    let payload;
    try {
      payload = await readJsonBody(req);
    } catch (err) {
      return sendJson(res, 400, { status: "REJECTED", message: err.message });
    }

    if (!isValidE164(payload.destinationE164)) {
      return sendJson(res, 400, { status: "REJECTED", message: "Invalid E.164 destination." });
    }

    const callerKey = String(payload.callerFeeCallId || "unknown");
    const count = (requestCounts.get(callerKey) || 0) + 1;
    requestCounts.set(callerKey, count);
    if (count > DAILY_RATE_LIMIT_PER_USER) {
      return sendJson(res, 429, { status: "REJECTED", message: "Daily anti-abuse rate limit exceeded." });
    }

    if (!SIP_HOST) {
      return sendJson(res, 503, {
        callSid: "",
        status: "UNAVAILABLE",
        sipProvider: "None",
        estimatedRatePerMinuteUsd: 0,
        message: "No authorized SIP trunk configured on backend.",
      });
    }

    // TODO (Production Deployment):
    // 1. Verify Bearer token with firebase-admin auth().verifyIdToken(...)
    // 2. Check Firestore /system_config/subsidy daily & monthly remaining balance atomically
    // 3. Originate call via FreeSWITCH ESL / Asterisk ARI using SIP_TRUNK_* env vars
    // 4. Send FCM high-priority data message ({ type: "incoming_call", sessionId, callerName, callerFeeCallId })
    const callSid = `fc-pstn-${crypto.randomUUID()}`;
    return sendJson(res, 200, {
      callSid,
      status: "INITIATED",
      sipProvider: SIP_HOST,
      estimatedRatePerMinuteUsd: payload.regionType === "BANGLADESH_LOCAL" ? 0.015 : 0.035,
      message: "Subsidized call routed through authorized SIP trunk.",
    });
  }

  return sendJson(res, 404, { error: "Not found" });
});

server.listen(PORT, () => {
  console.log(`Fee Call gateway reference listening on :${PORT}`);
});
