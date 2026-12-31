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

function sampleSettings(uid, now) {
  return {
    userId: uid,
    notificationsEnabled: true,
    nearQuakeAlert: true,
    majorQuakeAlert: true,
    allQuakesAlert: false,
    soundEnabled: true,
    vibrationEnabled: true,
    minimumMagnitude: 5.0,
    alertRadiusKm: 300,
    locationMode: "MANUAL",
    userLat: -6.2088,
    userLon: 106.8456,
    userLocationLabel: "Jakarta",
    pollingIntervalSec: 60,
    deviceToken: "local-worker-token-abc",
    createdAt: now,
    updatedAt: now,
  };
}

function sampleEarthquake(uid, now) {
  return {
    userId: uid,
    externalId: "bmkg_20261230120000",
    sources: ["BMKG"],
    magnitude: 5.8,
    latitude: -7.45,
    longitude: 107.12,
    depthKm: 12.0,
    locationName: "120 km Barat Daya Garut",
    eventTimeMs: Date.now() - 60000,
    tsunamiStatus: "NONE",
    tsunamiMessage: "Tidak berpotensi tsunami",
    feltReport: "III-IV Garut, II-III Bandung",
    shakemapUrl: "https://data.bmkg.go.id/DataMKG/TEWS/20261230.mmi.jpg",
    bmkgRefId: "bmkg_20261230120000",
    inIndonesia: true,
    riskLevel: 2,
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("settings").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("earthquakes").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("alert_prefs")
      .set(sampleSettings(ALICE_UID, now))
  );
});

test("Owner can create, read, list, and partially update settings; cross-user blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  const ref = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("settings")
    .doc("alert_prefs");
  await assertSucceeds(ref.set(sampleSettings(ALICE_UID, created)));
  await assertSucceeds(ref.get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").get()
  );

  // Partial update succeeds
  await assertSucceeds(
    ref.update({
      minimumMagnitude: 4.5,
      alertRadiusKm: 400,
      updatedAt: updated,
    })
  );

  // Cross-user read & write blocked (PII location privacy)
  const bobRef = bobDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("settings")
    .doc("alert_prefs");
  await assertFails(bobRef.get());
  await assertFails(bobRef.update({ minimumMagnitude: 3.0, updatedAt: updated }));

  // Immutable createdAt violation blocked
  await assertFails(ref.update({ createdAt: updated, updatedAt: updated }));

  // Future timestamp blocked
  await assertFails(
    ref.update({
      minimumMagnitude: 5.5,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Shadow/ghost field blocked
  await assertFails(
    ref.update({ isAdmin: true, updatedAt: updated })
  );
});

test("Earthquake record create, merge update, validation, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  const col = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("earthquakes");

  // Empty list succeeds
  await assertSucceeds(col.get());

  // Valid create
  await assertSucceeds(
    col.doc("eq_bmkg_001").set(sampleEarthquake(ALICE_UID, created))
  );

  // Merge USGS source into existing BMKG event
  await assertSucceeds(
    col.doc("eq_bmkg_001").update({
      sources: ["BMKG", "USGS"],
      usgsRefId: "us7000abc",
      riskLevel: 3,
      updatedAt: updated,
    })
  );

  // Reject @DocumentId `id` field inside document payload
  await assertFails(
    col.doc("eq_bmkg_002").set({
      ...sampleEarthquake(ALICE_UID, created),
      id: "eq_bmkg_002",
    })
  );

  // Reject invalid source enum
  await assertFails(
    col.doc("eq_bad_source").set({
      ...sampleEarthquake(ALICE_UID, created),
      sources: ["FAKE_API"],
    })
  );

  // Reject invalid risk level
  await assertFails(
    col.doc("eq_bad_risk").set({
      ...sampleEarthquake(ALICE_UID, created),
      riskLevel: 9,
    })
  );

  // Reject cross-user read
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("earthquakes")
      .doc("eq_bmkg_001")
      .get()
  );
});

test("Notification logs and system logs are append-only for owner", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  const notifRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("notification_logs")
    .doc("log_1");

  await assertSucceeds(
    notifRef.set({
      userId: ALICE_UID,
      earthquakeId: "eq_bmkg_001",
      title: "PERINGATAN GEMPA",
      body: "M5.8 — 120 km Barat Daya Garut | Kedalaman 12 km",
      magnitude: 5.8,
      depthKm: 12.0,
      distanceKm: 142.5,
      riskLevel: 2,
      source: "BMKG",
      status: "SENT",
      testNotification: false,
      sentAt: now,
    })
  );

  // Immutable notification logs cannot be updated
  await assertFails(notifRef.update({ status: "FAILED" }));

  const sysRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("system_logs")
    .doc("sys_1");

  await assertSucceeds(
    sysRef.set({
      userId: ALICE_UID,
      category: "API_FETCH",
      source: "BMKG",
      message: "Fetched 15 felt events successfully",
      severity: "INFO",
      createdAt: now,
    })
  );
  await assertFails(sysRef.update({ severity: "ERROR" }));
});
