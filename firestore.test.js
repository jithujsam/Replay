const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write profiles, events, or live state", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("listening_events").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Guest",
      qualifiedPlayThresholdMs: 30000,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("User profile: owner create, partial update, immutable createdAt & ghost-field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Jasmin",
      spotifyDisplayName: "jasmin.fm",
      qualifiedPlayThresholdMs: 30000,
      lastSyncedAtMs: 1700000000000,
      totalSyncedEvents: 42,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      qualifiedPlayThresholdMs: 45000,
      totalSyncedEvents: 55,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field / role escalation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject cross-user read or write
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Listening events: owner CRUD, upgrade update, query list & negative bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  const eventPayload = {
    userId: ALICE_UID,
    trackName: "Midnight Telemetry",
    artistName: "Solstice Radio",
    albumName: "Neon Frequencies",
    spotifyTrackUri: "spotify:track:demo001",
    playedAtEpochMs: 1744450000000,
    exactDurationMs: 0,
    estimatedDurationMs: 224000,
    durationIsExact: false,
    source: "SPOTIFY_API",
    skipped: false,
    dedupKey: "ev_abc123",
    createdAt: created,
    updatedAt: created,
  };

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("listening_events")
      .doc("ev_abc123")
      .set(eventPayload)
  );

  // Kotlin list query on user subcollection
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("listening_events")
      .orderBy("playedAtEpochMs", "desc")
      .get()
  );

  // Upgrade API estimate to exact imported ms_played
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("listening_events")
      .doc("ev_abc123")
      .update({
        exactDurationMs: 219000,
        durationIsExact: true,
        source: "IMPORTED_HISTORY",
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Reject extra @DocumentId 'id' field on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("listening_events")
      .doc("ev_bad_id")
      .set({ ...eventPayload, id: "ev_bad_id", dedupKey: "ev_bad_id" })
  );

  // Reject invalid source enum
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("listening_events")
      .doc("ev_bad_src")
      .set({ ...eventPayload, source: "UNKNOWN_SOURCE", dedupKey: "ev_bad_src" })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("listening_events")
      .doc("ev_future")
      .set({ ...eventPayload, createdAt: new Date(Date.now() + 60000), dedupKey: "ev_future" })
  );

  // Reject cross-user list/read/delete
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("listening_events").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("listening_events")
      .doc("ev_abc123")
      .delete()
  );

  // Owner delete succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("listening_events")
      .doc("ev_abc123")
      .delete()
  );
});

test("Live playback state: owner create, update, read & cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("live_state")
      .doc("current")
      .set({
        userId: ALICE_UID,
        playing: true,
        trackName: "Paper Satellites",
        artistName: "Kora Vance",
        albumName: "Glass Architecture",
        progressMs: 120000,
        durationMs: 215000,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("live_state")
      .doc("current")
      .update({
        progressMs: 145000,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("live_state").doc("current").get()
  );
});
