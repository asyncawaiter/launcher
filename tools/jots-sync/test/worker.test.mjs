// Run with: node --test tools/jots-sync/test/
// Uses an in-memory SQLite in place of D1, and never talks to the real server.
import assert from "node:assert/strict";
import { execFile } from "node:child_process";
import { readFileSync } from "node:fs";
import { createServer } from "node:http";
import { DatabaseSync } from "node:sqlite";
import { test } from "node:test";
import { fileURLToPath } from "node:url";
import { promisify } from "node:util";
import worker from "../src/index.js";

const file = (path) => fileURLToPath(new URL(path, import.meta.url));
const sql = (path) => readFileSync(file(path), "utf8");

const OLD_SCHEMA = `
CREATE TABLE jots (
  id TEXT PRIMARY KEY, text TEXT NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL,
  bucket TEXT NOT NULL DEFAULT 'Now', pinned INTEGER NOT NULL DEFAULT 0, due_at INTEGER,
  alert_tier TEXT NOT NULL DEFAULT 'Passive', completed_at INTEGER, snooze_count INTEGER NOT NULL DEFAULT 0,
  source_city TEXT, source_zone_id TEXT, archived_at INTEGER, deleted_at INTEGER,
  origin TEXT NOT NULL DEFAULT 'phone'
);
CREATE TABLE devices (
  device_id TEXT PRIMARY KEY, fcm_token TEXT NOT NULL, platform TEXT NOT NULL DEFAULT 'android',
  updated_at INTEGER NOT NULL
);`;

function server(schema = sql("../schema.sql")) {
  const db = new DatabaseSync(":memory:");
  db.exec(schema);
  const prepare = (text, binds = []) => ({
    bind: (...values) => prepare(text, values),
    first: async () => db.prepare(text).get(...binds) ?? null,
    all: async () => ({ results: db.prepare(text).all(...binds) }),
    run: async () => db.prepare(text).run(...binds),
  });
  const env = { DB: { prepare }, JOTS_API_TOKEN: "test-token" };
  const handle = (request) => worker.fetch(request, env, { waitUntil: () => {} });
  const call = async (method, path, body) => {
    const response = await handle(
      new Request(`http://local${path}`, {
        method,
        headers: { authorization: "Bearer test-token" },
        body: body && JSON.stringify(body),
      })
    );
    return { status: response.status, ...(await response.json()) };
  };
  const sync = (...changes) => call("POST", "/v1/sync", { since: 0, deviceId: "phone", changes });
  return { db, handle, call, sync };
}

const HOUR = 3_600_000;
const DUE = 2_000_000_000_000;

/** What a client from before notes and checklists sends. */
const legacy = { id: "a", text: "Trip", createdAt: 1, updatedAt: 10, bucket: "Now", pinned: false, dueAt: DUE,
  alertTier: "Nudge", completedAt: null, snoozeCount: 0, sourceCity: null, sourceZoneId: null, archivedAt: null,
  deletedAt: null };
const rich = {
  ...legacy,
  note: "Line one\nhttps://example.com",
  checklist: [{ id: "i1", text: "Passport", done: true }, { id: "i2", text: "Tickets", done: false }],
  endAt: DUE + HOUR,
  allDay: false,
  remindBeforeMinutes: 30,
  repeat: { unit: "Month", interval: 2, weekdays: [], monthDay: 31 },
  snoozedUntil: DUE - HOUR,
};

test("every new field survives a round trip, and the worker says it stores them", async () => {
  const { sync } = server();
  const result = await sync(rich);
  assert.equal(result.schema, 2);
  assert.deepEqual(result.changes, [{ ...rich, origin: "phone" }]);
});

test("the migration keeps every existing row and gives it empty details", async () => {
  const { db, call, sync } = server(OLD_SCHEMA);
  db.exec(`INSERT INTO jots (id, text, created_at, updated_at, due_at, alert_tier, source_city)
           VALUES ('a', 'Old jot', 1, 5, ${DUE}, 'Alarm', 'Tokyo'), ('b', 'Plain', 2, 6, NULL, 'Passive', NULL)`);
  const before = db.prepare("SELECT * FROM jots ORDER BY id").all();
  db.exec(sql("../migrations/0002_rich_jots.sql"));
  const after = db.prepare("SELECT * FROM jots ORDER BY id").all();
  before.forEach((row, i) => assert.deepEqual({ ...after[i], ...row }, { ...after[i] }));

  const { jot } = await call("GET", "/v1/jots/a");
  assert.equal(jot.text, "Old jot");
  assert.deepEqual([jot.note, jot.checklist, jot.endAt, jot.allDay, jot.remindBeforeMinutes, jot.repeat, jot.snoozedUntil],
    [null, [], null, false, 0, null, null]);
  assert.equal((await sync({ ...rich, updatedAt: 20 })).applied, 1);
});

test("the migrated table has the same columns as a new one", () => {
  const columns = (db) => db.prepare("PRAGMA table_info(jots)").all()
    .map(({ name, type, notnull, dflt_value }) => `${name} ${type} ${notnull} ${dflt_value}`);
  const migrated = server(OLD_SCHEMA).db;
  migrated.exec(sql("../migrations/0002_rich_jots.sql"));
  assert.deepEqual(columns(migrated), columns(server().db));
});

test("an old client's record changes what it knows and keeps the rest", async () => {
  const { sync } = server();
  await sync(rich);
  const { changes } = await sync({ ...legacy, text: "Trip to Goa", pinned: true, updatedAt: 11 });
  assert.deepEqual(changes, [{ ...rich, text: "Trip to Goa", pinned: true, updatedAt: 11, origin: "phone" }]);
});

test("an old client moving the due time takes the schedule along", async () => {
  const { call, sync } = server();
  await sync(rich);
  const { jot } = await call("PATCH", "/v1/jots/a", { dueAt: DUE + 24 * HOUR });
  assert.equal(jot.endAt, DUE + 25 * HOUR);
  assert.equal(jot.snoozedUntil, null);
  assert.equal(jot.remindBeforeMinutes, 30);
  assert.deepEqual(jot.repeat, { unit: "Month", interval: 2, weekdays: [], monthDay: null });
  assert.equal(jot.checklist.length, 2);

  await sync({ ...rich, id: "b", allDay: true, updatedAt: 12 });
  const moved = (await call("PATCH", "/v1/jots/b", { dueAt: DUE + 5 * HOUR })).jot;
  assert.deepEqual([moved.allDay, moved.endAt], [false, null]);
});

test("clearing the due time clears the schedule but not the note", async () => {
  const { call, sync } = server();
  await sync(rich);
  const { jot } = await call("PATCH", "/v1/jots/a", { clearDue: true });
  assert.deepEqual([jot.dueAt, jot.endAt, jot.repeat, jot.snoozedUntil, jot.remindBeforeMinutes], [null, null, null, null, 0]);
  assert.equal(jot.note, rich.note);
});

test("null and [] clear on purpose", async () => {
  const { sync } = server();
  await sync(rich);
  const { changes } = await sync({ ...rich, updatedAt: 11, note: null, checklist: [], repeat: null, endAt: null });
  assert.deepEqual([changes[0].note, changes[0].checklist, changes[0].repeat, changes[0].endAt], [null, [], null, null]);
});

test("the newer write wins whichever client it came from", async () => {
  const { sync } = server();
  await sync({ ...rich, updatedAt: 20 });
  const { applied, changes } = await sync({ ...rich, updatedAt: 19, note: "stale" });
  assert.equal(applied, 0);
  assert.equal(changes[0].note, rich.note);
});

test("malformed details are cleaned, not stored", async () => {
  const { sync } = server();
  const { changes } = await sync({
    ...rich, note: 7, checklist: [null, { text: "  " }, { text: " Milk ", done: "yes" }], endAt: DUE - 1,
    remindBeforeMinutes: -5, repeat: { unit: "Week", interval: 0, weekdays: [9, 3, 1, 3, "2"], monthDay: 40 },
  });
  const [jot] = changes;
  assert.equal(jot.note, null);
  assert.deepEqual(jot.checklist.map(({ text, done }) => [text, done]), [["Milk", false]]);
  assert.ok(jot.checklist[0].id);
  assert.deepEqual([jot.endAt, jot.remindBeforeMinutes], [null, 0]);
  assert.deepEqual(jot.repeat, { unit: "Week", interval: 1, weekdays: [1, 3], monthDay: null });
  const bad = await sync({ ...rich, id: "z", repeat: { unit: "Fortnight" } });
  assert.equal(bad.changes.find((j) => j.id === "z").repeat, null);
});

test("requests without the token are refused", async () => {
  const response = await server().handle(new Request("http://local/v1/jots"));
  assert.equal(response.status, 401);
});

test("the CLI works end to end, old commands and new", async (t) => {
  const { handle, call } = server();
  const http = createServer(async (req, res) => {
    const chunks = [];
    for await (const chunk of req) chunks.push(chunk);
    const response = await handle(new Request(`http://local${req.url}`, {
      method: req.method,
      headers: { authorization: req.headers.authorization },
      body: chunks.length ? Buffer.concat(chunks) : undefined,
    }));
    res.writeHead(response.status).end(await response.text());
  });
  await new Promise((done) => http.listen(0, "127.0.0.1", done));
  t.after(() => http.close());
  const env = { PATH: process.env.PATH, TZ: "America/Toronto", HOME: "/nonexistent",
    JOTS_SYNC_URL: `http://127.0.0.1:${http.address().port}`, JOTS_SYNC_TOKEN: "test-token" };
  const jots = async (...args) => (await promisify(execFile)("python3", [file("../cli/jots"), ...args], { env })).stdout;
  const latest = async () => (await call("GET", "/v1/jots?include=nondeleted")).jots[0];

  await jots("add", "Plain", "--due", "2030-01-10 14:00", "--alarm", "--pin");
  const plain = await latest();
  assert.deepEqual([plain.text, plain.alertTier, plain.pinned, plain.checklist], ["Plain", "Alarm", true, []]);
  await jots("edit", plain.id, "--text", "Renamed", "--unpin");
  assert.match(await jots("list"), /Renamed \[ALARM:Jan 10 14:00\]/);
  await jots("delete", plain.id);

  await jots("add", "Standup", "--due", "2030-01-10 14:00", "--end", "15:30", "--remind", "1h", "--repeat", "mon,wed",
    "--note", "Bring notes", "--check", "One", "--check", "Two");
  let jot = await latest();
  assert.equal(jot.endAt - jot.dueAt, 1.5 * HOUR);
  assert.equal(jot.remindBeforeMinutes, 60);
  assert.deepEqual(jot.repeat, { unit: "Week", interval: 1, weekdays: [1, 3], monthDay: null });
  await jots("check", jot.id, "2");
  assert.match(await jots("show", jot.id), /Bring notes\n\n +1\. \[ ] One\n +2\. \[x] Two/);
  assert.match(await jots("list"), /every week on Mon, Wed \| NOTE \| 1\/2/);

  await jots("edit", jot.id, "--check", "Three", "--clear-note", "--no-repeat", "--clear-end");
  jot = await latest();
  assert.deepEqual([jot.note, jot.repeat, jot.endAt, jot.checklist.map((i) => i.text)], [null, null, null, ["One", "Two", "Three"]]);

  await jots("edit", jot.id, "--all-day", "--end", "2030-01-12");
  jot = await latest();
  assert.equal(jot.allDay, true);
  assert.equal(jot.endAt - jot.dueAt, 48 * HOUR);
  assert.match(await jots("list"), /Jan 10 to Jan 12/);
  await assert.rejects(jots("add", "No time", "--repeat", "daily"), /need a due time/);
});
