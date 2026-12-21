const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";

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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write profiles or creations", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("creations").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Sneaky",
      email: "sneaky@example.com",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Owner can create, update, and read their profile; cross-user access denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Director",
      email: "alice@example.com",
      photoUrl: "https://example.com/alice.png",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update keeping createdAt immutable
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      guestIdMigrated: "guest_123456",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hijacked", updatedAt: new Date(Date.now() - 1000) }));

  // Shadow/extra field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Tampered future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Future Alice",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Owner can migrate and list creations; cross-user and invalid payloads rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 4000);

  // Valid creation mirroring UserAccountRepository payload (no @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("creations").doc("clip_001").set({
      userId: ALICE_UID,
      title: "Neon Rain Shot",
      prompt: "Rainy neon alley dolly shot",
      modelName: "Lufash Cloud",
      providerName: "Guest Migration",
      aspectRatio: "16:9",
      resolution: "1080p",
      durationSeconds: 5,
      source: "guest_migration",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner list query on subcollection succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("creations").get());

  // Cross-user read/list/delete denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("creations").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("creations").doc("clip_001").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("creations").doc("clip_001").delete());

  // Reject unexpected @DocumentId `id` key on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("creations").doc("clip_002").set({
      id: "clip_002",
      userId: ALICE_UID,
      title: "Bad ID",
      prompt: "Prompt",
      modelName: "Model",
      providerName: "Provider",
      aspectRatio: "16:9",
      resolution: "720p",
      durationSeconds: 5,
      source: "cloud",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid enum source
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("creations").doc("clip_003").set({
      userId: ALICE_UID,
      title: "Bad Source",
      prompt: "Prompt",
      modelName: "Model",
      providerName: "Provider",
      aspectRatio: "16:9",
      resolution: "720p",
      durationSeconds: 5,
      source: "unknown_source",
      createdAt: created,
      updatedAt: created,
    })
  );
});
