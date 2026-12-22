const VALID_BUCKETS = new Set(["Now", "Today", "Morning"]);
const VALID_TIERS = new Set(["Passive", "Nudge", "Alarm"]);

let cachedAccessToken = null;
let cachedAccessTokenExp = 0;

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
    },
  });
}

function timingSafeEqual(a, b) {
  if (typeof a !== "string" || typeof b !== "string") return false;
  const enc = new TextEncoder();
  const ab = enc.encode(a);
  const bb = enc.encode(b);
  if (ab.length !== bb.length) return false;
  let diff = 0;
  for (let i = 0; i < ab.length; i++) diff |= ab[i] ^ bb[i];
  return diff === 0;
}

function authorize(request, env) {
  const expected = env.JOTS_API_TOKEN;
  if (!expected) return false;
  const header = request.headers.get("authorization") || "";
  if (!header.startsWith("Bearer ")) return false;
  return timingSafeEqual(header.slice(7).trim(), expected);
}

function rowToJot(row) {
  return {
    id: row.id,
    text: row.text,
    createdAt: row.created_at,
    updatedAt: row.updated_at,
    bucket: row.bucket,
    pinned: Boolean(row.pinned),
    dueAt: row.due_at ?? null,
    alertTier: row.alert_tier,
    completedAt: row.completed_at ?? null,
    snoozeCount: row.snooze_count ?? 0,
    sourceCity: row.source_city ?? null,
    sourceZoneId: row.source_zone_id ?? null,
    archivedAt: row.archived_at ?? null,
    deletedAt: row.deleted_at ?? null,
    origin: row.origin || "phone",
  };
}

function normalizeRecord(input, fallbackNow, defaultOrigin = "cli") {
  const now = fallbackNow;
  const id = typeof input.id === "string" && input.id.trim() ? input.id.trim() : crypto.randomUUID();
  const text = typeof input.text === "string" ? input.text.trim() : "";
  const createdAt = Number.isFinite(input.createdAt) ? Math.trunc(input.createdAt) : now;
  const updatedAt = Number.isFinite(input.updatedAt) ? Math.trunc(input.updatedAt) : now;
  const bucket = VALID_BUCKETS.has(input.bucket) ? input.bucket : "Now";
  const pinned = Boolean(input.pinned);
  const dueAt = Number.isFinite(input.dueAt) ? Math.trunc(input.dueAt) : null;
  let alertTier = VALID_TIERS.has(input.alertTier) ? input.alertTier : (dueAt != null ? "Nudge" : "Passive");
  if (dueAt == null) alertTier = "Passive";
  const completedAt = Number.isFinite(input.completedAt) ? Math.trunc(input.completedAt) : null;
  const snoozeCount = Number.isFinite(input.snoozeCount) ? Math.max(0, Math.trunc(input.snoozeCount)) : 0;
  const sourceCity = dueAt != null && typeof input.sourceCity === "string" && input.sourceCity.trim()
    ? input.sourceCity.trim()
    : null;
  const sourceZoneId = dueAt != null && typeof input.sourceZoneId === "string" && input.sourceZoneId.trim()
    ? input.sourceZoneId.trim()
    : null;
  const archivedAt = Number.isFinite(input.archivedAt) ? Math.trunc(input.archivedAt) : null;
  const deletedAt = Number.isFinite(input.deletedAt) ? Math.trunc(input.deletedAt) : null;
  const origin = typeof input.origin === "string" && input.origin.trim() ? input.origin.trim() : defaultOrigin;

  return {
    id,
    text,
    createdAt,
    updatedAt,
    bucket,
    pinned,
    dueAt,
    alertTier,
    completedAt,
    snoozeCount,
    sourceCity,
    sourceZoneId,
    archivedAt,
    deletedAt,
    origin,
  };
}

async function upsertJotLww(db, rec) {
  const existing = await db.prepare("SELECT updated_at FROM jots WHERE id = ?").bind(rec.id).first();
  if (existing && existing.updated_at > rec.updatedAt) {
    return false;
  }
  await db
    .prepare(
      `INSERT INTO jots (
         id, text, created_at, updated_at, bucket, pinned, due_at, alert_tier,
         completed_at, snooze_count, source_city, source_zone_id, archived_at, deleted_at, origin
       ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
       ON CONFLICT(id) DO UPDATE SET
         text = excluded.text,
         created_at = excluded.created_at,
         updated_at = excluded.updated_at,
         bucket = excluded.bucket,
         pinned = excluded.pinned,
         due_at = excluded.due_at,
         alert_tier = excluded.alert_tier,
         completed_at = excluded.completed_at,
         snooze_count = excluded.snooze_count,
         source_city = excluded.source_city,
         source_zone_id = excluded.source_zone_id,
         archived_at = excluded.archived_at,
         deleted_at = excluded.deleted_at,
         origin = excluded.origin`
    )
    .bind(
      rec.id,
      rec.text,
      rec.createdAt,
      rec.updatedAt,
      rec.bucket,
      rec.pinned ? 1 : 0,
      rec.dueAt,
      rec.alertTier,
      rec.completedAt,
      rec.snoozeCount,
      rec.sourceCity,
      rec.sourceZoneId,
      rec.archivedAt,
      rec.deletedAt,
      rec.origin
    )
    .run();
  return true;
}

// --- Firebase Cloud Messaging HTTP v1 (pure Web Crypto, zero deps) ---

function base64UrlEncodeBytes(bytes) {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) binary += String.fromCharCode(bytes[i]);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function base64UrlEncodeJson(obj) {
  return base64UrlEncodeBytes(new TextEncoder().encode(JSON.stringify(obj)));
}

function pemToArrayBuffer(pem) {
  const body = pem
    .replace(/-----BEGIN PRIVATE KEY-----/g, "")
    .replace(/-----END PRIVATE KEY-----/g, "")
    .replace(/\s+/g, "");
  const binary = atob(body);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes.buffer;
}

async function getFirebaseAccessToken(sa) {
  const nowSec = Math.floor(Date.now() / 1000);
  if (cachedAccessToken && nowSec < cachedAccessTokenExp - 120) {
    return cachedAccessToken;
  }
  const header = base64UrlEncodeJson({ alg: "RS256", typ: "JWT" });
  const claim = base64UrlEncodeJson({
    iss: sa.client_email,
    scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: sa.token_uri || "https://oauth2.googleapis.com/token",
    iat: nowSec,
    exp: nowSec + 3600,
  });
  const unsigned = `${header}.${claim}`;
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToArrayBuffer(sa.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const sig = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    key,
    new TextEncoder().encode(unsigned)
  );
  const assertion = `${unsigned}.${base64UrlEncodeBytes(new Uint8Array(sig))}`;

  const tokenResp = await fetch(sa.token_uri || "https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }),
  });
  if (!tokenResp.ok) {
    const errText = await tokenResp.text();
    throw new Error(`FCM OAuth token failed (${tokenResp.status}): ${errText}`);
  }
  const tokenJson = await tokenResp.json();
  cachedAccessToken = tokenJson.access_token;
  cachedAccessTokenExp = nowSec + (tokenJson.expires_in || 3600);
  return cachedAccessToken;
}

async function sendFcmWake(env, reason, jotId = "", excludeDeviceId = null) {
  if (!env.FIREBASE_SERVICE_ACCOUNT_JSON) {
    return { sent: 0, skipped: "no_fcm_secret" };
  }
  const sa = JSON.parse(env.FIREBASE_SERVICE_ACCOUNT_JSON);
  const { results: devices } = await env.DB.prepare(
    "SELECT device_id, fcm_token FROM devices"
  ).all();
  const targets = (devices || []).filter((d) => d.device_id !== excludeDeviceId && d.fcm_token);
  if (targets.length === 0) {
    return { sent: 0, skipped: "no_registered_devices" };
  }

  const accessToken = await getFirebaseAccessToken(sa);
  const endpoint = `https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`;
  const results = [];

  for (const device of targets) {
    const resp = await fetch(endpoint, {
      method: "POST",
      headers: {
        authorization: `Bearer ${accessToken}`,
        "content-type": "application/json",
      },
      body: JSON.stringify({
        message: {
          token: device.fcm_token,
          data: {
            type: "jots_sync",
            reason: String(reason),
            jotId: String(jotId || ""),
            ts: String(Date.now()),
          },
          android: {
            priority: "HIGH",
            ttl: "3600s",
          },
        },
      }),
    });
    const text = await resp.text();
    if (resp.ok) {
      results.push({ deviceId: device.device_id, ok: true, response: JSON.parse(text) });
    } else {
      if (resp.status === 404 || text.includes("UNREGISTERED")) {
        await env.DB.prepare("DELETE FROM devices WHERE device_id = ?").bind(device.device_id).run();
      }
      results.push({ deviceId: device.device_id, ok: false, status: resp.status, error: text });
    }
  }
  return { sent: results.filter((r) => r.ok).length, results };
}

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    const path = url.pathname.replace(/\/+$/, "") || "/";

    if (path === "/health" && request.method === "GET") {
      return json({ ok: true, service: "jots-sync", fcmConfigured: Boolean(env.FIREBASE_SERVICE_ACCOUNT_JSON) });
    }

    if (!authorize(request, env)) {
      return json({ error: "unauthorized" }, 401);
    }

    // --- Device registration & test ping ---
    if (path === "/v1/devices/register" && request.method === "POST") {
      const body = await request.json().catch(() => null);
      if (!body || !body.deviceId || !body.fcmToken) {
        return json({ error: "deviceId and fcmToken are required" }, 400);
      }
      const now = Date.now();
      await env.DB.prepare(
        `INSERT INTO devices (device_id, fcm_token, platform, updated_at)
         VALUES (?, ?, ?, ?)
         ON CONFLICT(device_id) DO UPDATE SET
           fcm_token = excluded.fcm_token,
           platform = excluded.platform,
           updated_at = excluded.updated_at`
      )
        .bind(String(body.deviceId), String(body.fcmToken), String(body.platform || "android"), now)
        .run();
      return json({ ok: true, deviceId: body.deviceId, updatedAt: now });
    }

    if (path === "/v1/devices" && request.method === "GET") {
      const { results } = await env.DB.prepare(
        "SELECT device_id, platform, updated_at FROM devices ORDER BY updated_at DESC"
      ).all();
      return json({ devices: results || [] });
    }

    if (path === "/v1/devices/ping" && request.method === "POST") {
      try {
        const result = await sendFcmWake(env, "manual_ping");
        return json({ ok: true, ...result });
      } catch (err) {
        return json({ ok: false, error: String(err.message || err) }, 500);
      }
    }

    // --- Two-way delta sync for Android launcher ---
    if (path === "/v1/sync" && request.method === "POST") {
      const body = await request.json().catch(() => null);
      if (!body) return json({ error: "invalid json" }, 400);
      const now = Date.now();
      const since = Number.isFinite(body.since) ? Math.trunc(body.since) : 0;
      const deviceId = typeof body.deviceId === "string" ? body.deviceId : null;
      const incoming = Array.isArray(body.changes) ? body.changes : [];

      let applied = 0;
      for (const item of incoming) {
        if (!item || typeof item.id !== "string") continue;
        const rec = normalizeRecord(item, now, "phone");
        const wrote = await upsertJotLww(env.DB, rec);
        if (wrote) applied++;
      }

      const stmt = since > 0
        ? env.DB.prepare("SELECT * FROM jots WHERE updated_at > ? ORDER BY updated_at ASC").bind(since)
        : env.DB.prepare("SELECT * FROM jots ORDER BY updated_at ASC");
      const { results } = await stmt.all();

      return json({
        serverTime: now,
        applied,
        deviceId,
        changes: (results || []).map(rowToJot),
      });
    }

    // --- REST CRUD for OpenBot / CLI ---
    if (path === "/v1/jots" && request.method === "GET") {
      const include = url.searchParams.get("include") || "active";
      const since = Number(url.searchParams.get("since") || "0");
      const clauses = [];
      const binds = [];

      if (Number.isFinite(since) && since > 0) {
        clauses.push("updated_at > ?");
        binds.push(Math.trunc(since));
      }
      if (include === "active") {
        clauses.push("deleted_at IS NULL AND archived_at IS NULL AND completed_at IS NULL");
      } else if (include === "archived") {
        clauses.push("deleted_at IS NULL AND archived_at IS NOT NULL");
      } else if (include === "done") {
        clauses.push("deleted_at IS NULL AND completed_at IS NOT NULL");
      } else if (include === "nondeleted") {
        clauses.push("deleted_at IS NULL");
      }

      const where = clauses.length ? `WHERE ${clauses.join(" AND ")}` : "";
      const sql = `SELECT * FROM jots ${where} ORDER BY pinned DESC, COALESCE(due_at, 9223372036854775807) ASC, created_at DESC`;
      const { results } = await env.DB.prepare(sql).bind(...binds).all();
      return json({ serverTime: Date.now(), jots: (results || []).map(rowToJot) });
    }

    if (path === "/v1/jots" && request.method === "POST") {
      const body = await request.json().catch(() => null);
      if (!body || typeof body.text !== "string" || !body.text.trim()) {
        return json({ error: "text is required" }, 400);
      }
      const now = Date.now();
      const rec = normalizeRecord(
        {
          ...body,
          createdAt: body.createdAt ?? now,
          updatedAt: now,
        },
        now,
        body.origin || "openbot"
      );
      await upsertJotLww(env.DB, rec);
      ctx.waitUntil(sendFcmWake(env, "jot_created", rec.id).catch(() => {}));
      return json({ ok: true, jot: rec }, 201);
    }

    const match = path.match(/^\/v1\/jots\/([^/]+)$/);
    if (match) {
      const id = decodeURIComponent(match[1]);

      if (request.method === "GET") {
        const row = await env.DB.prepare("SELECT * FROM jots WHERE id = ?").bind(id).first();
        if (!row) return json({ error: "not_found" }, 404);
        return json({ jot: rowToJot(row) });
      }

      if (request.method === "PATCH") {
        const existingRow = await env.DB.prepare("SELECT * FROM jots WHERE id = ?").bind(id).first();
        if (!existingRow) return json({ error: "not_found" }, 404);
        const body = await request.json().catch(() => null);
        if (!body) return json({ error: "invalid json" }, 400);
        const cur = rowToJot(existingRow);
        const now = Date.now();

        let nextDueAt = cur.dueAt;
        if (body.clearDue === true || body.dueAt === null) {
          nextDueAt = null;
        } else if (Number.isFinite(body.dueAt)) {
          nextDueAt = Math.trunc(body.dueAt);
        }

        let nextTier = cur.alertTier;
        if (nextDueAt == null) {
          nextTier = "Passive";
        } else if (VALID_TIERS.has(body.alertTier)) {
          nextTier = body.alertTier;
        } else if (cur.dueAt == null && nextDueAt != null) {
          nextTier = "Nudge";
        }

        let nextCompletedAt = cur.completedAt;
        if (body.completed === true) nextCompletedAt = cur.completedAt ?? now;
        else if (body.completed === false || body.completedAt === null) nextCompletedAt = null;
        else if (Number.isFinite(body.completedAt)) nextCompletedAt = Math.trunc(body.completedAt);

        let nextArchivedAt = cur.archivedAt;
        if (body.archived === true) nextArchivedAt = cur.archivedAt ?? now;
        else if (body.archived === false || body.archivedAt === null) nextArchivedAt = null;
        else if (Number.isFinite(body.archivedAt)) nextArchivedAt = Math.trunc(body.archivedAt);

        let nextDeletedAt = cur.deletedAt;
        if (body.deleted === false || body.deletedAt === null) nextDeletedAt = null;
        else if (body.deleted === true) nextDeletedAt = cur.deletedAt ?? now;

        const rec = normalizeRecord(
          {
            ...cur,
            id,
            text: typeof body.text === "string" && body.text.trim() ? body.text.trim() : cur.text,
            bucket: VALID_BUCKETS.has(body.bucket) ? body.bucket : cur.bucket,
            pinned: typeof body.pinned === "boolean" ? body.pinned : (nextArchivedAt != null ? false : cur.pinned),
            dueAt: nextDueAt,
            alertTier: nextTier,
            completedAt: nextCompletedAt,
            archivedAt: nextArchivedAt,
            deletedAt: nextDeletedAt,
            sourceCity: body.sourceCity !== undefined ? body.sourceCity : cur.sourceCity,
            sourceZoneId: body.sourceZoneId !== undefined ? body.sourceZoneId : cur.sourceZoneId,
            updatedAt: now,
            origin: body.origin || "openbot",
          },
          now,
          "openbot"
        );
        await upsertJotLww(env.DB, rec);
        ctx.waitUntil(sendFcmWake(env, "jot_updated", rec.id).catch(() => {}));
        return json({ ok: true, jot: rec });
      }

      if (request.method === "DELETE") {
        const existingRow = await env.DB.prepare("SELECT * FROM jots WHERE id = ?").bind(id).first();
        if (!existingRow) return json({ error: "not_found" }, 404);
        const now = Date.now();
        await env.DB.prepare(
          "UPDATE jots SET deleted_at = ?, updated_at = ?, origin = ? WHERE id = ?"
        )
          .bind(now, now, "openbot", id)
          .run();
        ctx.waitUntil(sendFcmWake(env, "jot_deleted", id).catch(() => {}));
        return json({ ok: true, id, deletedAt: now });
      }
    }

    return json({ error: "not_found" }, 404);
  },
};
