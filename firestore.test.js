const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE = "alice_uid_123";
const BOB = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(db.collection("users").doc(ALICE).collection("pins").get());
  await assertFails(db.collection("users").doc(ALICE).collection("cars").doc("primary").get());
  await assertFails(
    db.collection("users").doc(ALICE).collection("pins").doc("pin1").set({
      userId: ALICE,
      name: "روضة خريم",
      icon: "tent",
      lat: 25.38,
      lng: 47.28,
      recordedAt: Date.now(),
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Owner can create, update, list, and delete SavedPins; rejects ghost fields & future timestamps", async () => {
  const db = testEnv.authenticatedContext(ALICE).firestore();
  const created = new Date(Date.now() - 10000);
  const pinRef = db.collection("users").doc(ALICE).collection("pins").doc("pin_1");

  await assertSucceeds(
    pinRef.set({
      userId: ALICE,
      name: "فيضة التنهات",
      icon: "tent",
      lat: 26.07,
      lng: 46.51,
      recordedAt: Date.now() - 10000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(db.collection("users").doc(ALICE).collection("pins").get());

  // Partial update of icon succeeds
  await assertSucceeds(
    pinRef.update({
      icon: "fire",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable createdAt mutation fails
  await assertFails(
    pinRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Shadow/ghost field fails
  await assertFails(
    db.collection("users").doc(ALICE).collection("pins").doc("pin_ghost").set({
      userId: ALICE,
      name: "Ghost",
      icon: "pin",
      lat: 24.7,
      lng: 46.7,
      recordedAt: Date.now(),
      createdAt: created,
      updatedAt: created,
      isAdmin: true,
    })
  );

  // Future timestamp fails
  await assertFails(
    db.collection("users").doc(ALICE).collection("pins").doc("pin_future").set({
      userId: ALICE,
      name: "Future",
      icon: "pin",
      lat: 24.7,
      lng: 46.7,
      recordedAt: Date.now(),
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(pinRef.delete());
});

test("Owner can create and update CarState, LookSettings, and TrailPoint", async () => {
  const db = testEnv.authenticatedContext(ALICE).firestore();
  const created = new Date(Date.now() - 5000);

  const carRef = db.collection("users").doc(ALICE).collection("cars").doc("primary");
  await assertSucceeds(
    carRef.set({
      userId: ALICE,
      carName: "باترول",
      lat: 24.7136,
      lng: 46.6753,
      spd: 60,
      acc: 5,
      hdg: 180,
      recordedAt: Date.now(),
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    carRef.update({
      lat: 24.715,
      lng: 46.676,
      spd: 65,
      acc: 4,
      hdg: 182,
      ignition: "on",
      engineStartedAt: Date.now() - 2000,
      parkedAt: 0,
      motionAlertAt: 0,
      recordedAt: Date.now(),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Invalid ignition enum must be denied
  await assertFails(
    carRef.update({
      ignition: "hacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  const lookRef = db.collection("users").doc(ALICE).collection("settings").doc("look");
  await assertSucceeds(
    lookRef.set({
      userId: ALICE,
      modelId: "suv",
      colorHex: "#F97316",
      size: 1.2,
      rotateCar: true,
      showCone: true,
      opacity: 0.9,
      tone: 0.2,
      createdAt: created,
      updatedAt: created,
    })
  );

  const trailRef = db.collection("users").doc(ALICE).collection("trail").doc("pt_1");
  await assertSucceeds(
    trailRef.set({
      userId: ALICE,
      lat: 24.7136,
      lng: 46.6753,
      spd: 60,
      recordedAt: Date.now(),
      createdAt: created,
    })
  );
});

test("Cross-user isolation: Bob cannot read or write Alice's car, pins, settings, or trail", async () => {
  const created = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("users").doc(ALICE).collection("cars").doc("primary").set({
      userId: ALICE,
      carName: "سيارتي",
      lat: 24.7,
      lng: 46.6,
      spd: 0,
      acc: 5,
      hdg: 0,
      recordedAt: Date.now(),
      createdAt: created,
      updatedAt: created,
    });
    await adminDb.collection("users").doc(ALICE).collection("pins").doc("pin_1").set({
      userId: ALICE,
      name: "سري",
      icon: "tent",
      lat: 24.7,
      lng: 46.6,
      recordedAt: Date.now(),
      createdAt: created,
      updatedAt: created,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE).collection("cars").doc("primary").get());
  await assertFails(bobDb.collection("users").doc(ALICE).collection("pins").get());
  await assertFails(bobDb.collection("users").doc(ALICE).collection("pins").doc("pin_1").delete());
  await assertFails(
    bobDb.collection("users").doc(ALICE).collection("cars").doc("primary").update({
      carName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Crowd-sourced BLE Mesh (/mesh_sightings): allows anonymous helper relay and exact-hash get, blocks list/delete/spoofing", async () => {
  const validTag = "a1b2c3d4e5f60718293a";
  const now = new Date(Date.now() - 1000);
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();

  // Unauthenticated cannot read or write mesh sightings
  await assertFails(unauthDb.collection("mesh_sightings").doc(validTag).get());
  await assertFails(
    unauthDb.collection("mesh_sightings").doc(validTag).set({
      tagId: validTag,
      lat: 24.7136,
      lng: 46.6753,
      spd: 0,
      rssi: -68,
      reportedAt: Date.now(),
      reporterUid: BOB,
      updatedAt: now,
    })
  );

  // Bob (passing Sayarati helper) relays anonymous sighting for Alice's car tag
  await assertSucceeds(
    bobDb.collection("mesh_sightings").doc(validTag).set({
      tagId: validTag,
      lat: 24.7136,
      lng: 46.6753,
      spd: 45,
      rssi: -68,
      reportedAt: Date.now(),
      reporterUid: BOB,
      updatedAt: now,
    })
  );

  // Alice (owner who knows validTag) reads the sighting directly
  await assertSucceeds(aliceDb.collection("mesh_sightings").doc(validTag).get());

  // Enumeration / list is strictly forbidden for everyone
  await assertFails(bobDb.collection("mesh_sightings").get());
  await assertFails(aliceDb.collection("mesh_sightings").get());

  // Delete is forbidden (prevents griefing)
  await assertFails(bobDb.collection("mesh_sightings").doc(validTag).delete());

  // Spoofed reporterUid or malformed tagId or ghost field fails
  await assertFails(
    bobDb.collection("mesh_sightings").doc(validTag).set({
      tagId: validTag,
      lat: 24.7136,
      lng: 46.6753,
      spd: 0,
      rssi: -68,
      reportedAt: Date.now(),
      reporterUid: ALICE, // Spoofed!
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("mesh_sightings").doc("short_bad_tag").set({
      tagId: "short_bad_tag",
      lat: 24.7136,
      lng: 46.6753,
      spd: 0,
      rssi: -68,
      reportedAt: Date.now(),
      reporterUid: BOB,
      updatedAt: now,
    })
  );
});

test("Convoy rooms (/convoys/{code}): enforces 6-char code, zero top-level list, self-only member writes, and valid status enum", async () => {
  const code = "K7M4P2";
  const created = new Date(Date.now() - 5000);
  const now = new Date(Date.now() - 1000);
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();

  // Unauthenticated cannot read or create convoy
  await assertFails(unauthDb.collection("convoys").doc(code).get());
  await assertFails(unauthDb.collection("convoys").get());

  // Top-level listing is forbidden for everyone
  await assertFails(aliceDb.collection("convoys").get());

  // Alice creates convoy room
  await assertSucceeds(
    aliceDb.collection("convoys").doc(code).set({
      code,
      name: "كشتة الصمان",
      creatorUid: ALICE,
      memberUids: [ALICE],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Alice writes her own live position & status
  await assertSucceeds(
    aliceDb.collection("convoys").doc(code).collection("members").doc(ALICE).set({
      uid: ALICE,
      convoyCode: code,
      displayName: "أبو فهد",
      lat: 26.25,
      lng: 47.12,
      spd: 45,
      hdg: 90,
      status: "ok",
      statusNote: "",
      recordedAt: Date.now(),
      updatedAt: now,
    })
  );

  // Bob joins convoy by exact 6-char code and updates memberUids + writes his own member doc
  await assertSucceeds(bobDb.collection("convoys").doc(code).get());
  await assertSucceeds(
    bobDb.collection("convoys").doc(code).update({
      memberUids: [ALICE, BOB],
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("convoys").doc(code).collection("members").doc(BOB).set({
      uid: BOB,
      convoyCode: code,
      displayName: "خالد",
      lat: 26.26,
      lng: 47.13,
      spd: 0,
      hdg: -1,
      status: "stuck",
      statusNote: "غراز في الرمل",
      recordedAt: Date.now(),
      updatedAt: now,
    })
  );

  // Both members can list convoy members inside the specific room
  await assertSucceeds(aliceDb.collection("convoys").doc(code).collection("members").get());
  await assertSucceeds(bobDb.collection("convoys").doc(code).collection("members").get());

  // Bob CANNOT overwrite Alice's member document or delete Alice's room or rename it
  await assertFails(
    bobDb.collection("convoys").doc(code).collection("members").doc(ALICE).set({
      uid: ALICE,
      convoyCode: code,
      displayName: "Hijacked",
      lat: 26.25,
      lng: 47.12,
      spd: 0,
      hdg: 0,
      status: "ok",
      statusNote: "",
      recordedAt: Date.now(),
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("convoys").doc(code).delete());
  await assertFails(
    bobDb.collection("convoys").doc(code).update({
      name: "Hijacked Name",
      updatedAt: now,
    })
  );

  // Invalid status enum fails
  await assertFails(
    bobDb.collection("convoys").doc(code).collection("members").doc(BOB).set({
      uid: BOB,
      convoyCode: code,
      displayName: "خالد",
      lat: 26.26,
      lng: 47.13,
      spd: 0,
      hdg: -1,
      status: "invalid_status",
      statusNote: "",
      recordedAt: Date.now(),
      updatedAt: now,
    })
  );

  // Bob leaves cleanly by deleting his own member doc
  await assertSucceeds(bobDb.collection("convoys").doc(code).collection("members").doc(BOB).delete());
});
