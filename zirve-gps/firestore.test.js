const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_zirve_123";
const BOB_UID = "bob_zirve_456";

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

function validTrackPayload(uid, timestamp = new Date(Date.now() - 1000)) {
  const started = Date.now() - 600000;
  return {
    userId: uid,
    title: "Uludag Zirve Yürüyüşü",
    startedAtMs: started,
    endedAtMs: started + 300000,
    distanceMeters: 2450.5,
    maxSpeedKmh: 12.4,
    avgSpeedKmh: 4.9,
    minAltitudeM: 1850.0,
    maxAltitudeM: 2140.5,
    elevationGainM: 310.0,
    pointCount: 42,
    encodedPoints: "40.07000,29.22000,1850.0;40.07500,29.22500,2140.5",
    createdAt: timestamp,
    updatedAt: timestamp,
  };
}

function validWaypointPayload(uid, includeNote = true, timestamp = new Date(Date.now() - 1000)) {
  const payload = {
    userId: uid,
    name: "Ana Kamp",
    category: "CAMP",
    latitude: 40.07123,
    longitude: 29.22145,
    altitudeM: 1920.0,
    createdAtMs: Date.now() - 5000,
    createdAt: timestamp,
    updatedAt: timestamp,
  };
  if (includeNote) {
    payload.note = "Rüzgardan korunaklı alan";
  }
  return payload;
}

// --- UNAUTHENTICATED DENIAL ---

test("Unauthenticated user cannot read or write tracks or waypoints", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("tracks").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tracks")
      .doc("trk_unauth1")
      .set(validTrackPayload(ALICE_UID))
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("waypoints").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("waypoints")
      .doc("wpt_unauth1")
      .set(validWaypointPayload(ALICE_UID))
  );
});

// --- TRACKS CRUD & SCHEMA PARITY ---

test("Owner can create, list, partial update, and delete own track", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const trackRef = aliceDb.collection("users").doc(ALICE_UID).collection("tracks").doc("trk_abc123");

  // Empty subcollection list succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("tracks").get());

  // Create matching ZirveRepository createPayload
  await assertSucceeds(trackRef.set(validTrackPayload(ALICE_UID)));

  // Get & List
  await assertSucceeds(trackRef.get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("tracks").get());

  // Partial update matching ZirveRepository updatePayload (createdAt preserved)
  await assertSucceeds(
    trackRef.update({
      title: "Uludag Güncellendi",
      distanceMeters: 2600.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    trackRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject shadow/ghost field or @DocumentId `id` field
  const badTrack = { ...validTrackPayload(ALICE_UID), id: "trk_bad" };
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tracks").doc("trk_bad").set(badTrack)
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tracks")
      .doc("trk_future")
      .set(validTrackPayload(ALICE_UID, new Date(Date.now() + 60000)))
  );

  // Delete succeeds
  await assertSucceeds(trackRef.delete());
});

// --- WAYPOINTS CRUD & OPTIONAL NOTE PARITY ---

test("Owner can create waypoints with and without optional note, update, and delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const wpWithNote = aliceDb.collection("users").doc(ALICE_UID).collection("waypoints").doc("wpt_01");
  const wpNoNote = aliceDb.collection("users").doc(ALICE_UID).collection("waypoints").doc("wpt_02");

  // Create with note
  await assertSucceeds(wpWithNote.set(validWaypointPayload(ALICE_UID, true)));
  // Create without note (matching .filterValues { it != null })
  await assertSucceeds(wpNoNote.set(validWaypointPayload(ALICE_UID, false)));

  // List subcollection
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("waypoints").get());

  // Partial update
  await assertSucceeds(
    wpNoNote.update({
      name: "Su Kaynağı",
      category: "WATER",
      note: "Temiz kaynak",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid category enum
  await assertFails(
    wpNoNote.update({
      category: "INVALID_CAT",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Reject out-of-range latitude
  const badLat = { ...validWaypointPayload(ALICE_UID, false), latitude: 95.5 };
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("waypoints").doc("wpt_badlat").set(badLat)
  );

  await assertSucceeds(wpWithNote.delete());
});

// --- CROSS-USER ISOLATION ---

test("Authenticated user cannot read, list, update, or delete another user's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("tracks")
      .doc("trk_bob1")
      .set(validTrackPayload(BOB_UID));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("waypoints")
      .doc("wpt_bob1")
      .set(validWaypointPayload(BOB_UID, true));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("tracks").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("tracks").doc("trk_bob1").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("tracks").doc("trk_bob1").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("tracks").doc("trk_bob1").delete());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("waypoints").get());
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("waypoints")
      .doc("wpt_bob2")
      .set(validWaypointPayload(BOB_UID, false))
  );
});
