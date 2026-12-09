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

test("Unauthenticated user cannot read or write waterLogs", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ref = unauthDb.collection("users").doc(ALICE_UID).collection("waterLogs").doc("2026-12-08");
  await assertFails(ref.get());
  await assertFails(
    ref.set({
      date: "2026-12-08",
      glasses: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner can create, update, and read own daily waterLog", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("waterLogs").doc("2026-12-08");

  await assertSucceeds(
    ref.set({
      date: "2026-12-08",
      glasses: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    ref.set({
      date: "2026-12-08",
      glasses: 4,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(ref.get());
});

test("Invalid waterLog payloads are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("waterLogs");

  // Mismatched document ID and date field
  await assertFails(
    col.doc("2026-12-08").set({
      date: "2026-12-07",
      glasses: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Out-of-bounds glasses count
  await assertFails(
    col.doc("2026-12-08").set({
      date: "2026-12-08",
      glasses: 25,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Unexpected extra field
  await assertFails(
    col.doc("2026-12-08").set({
      date: "2026-12-08",
      glasses: 2,
      id: "2026-12-08",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Future tampered timestamp
  await assertFails(
    col.doc("2026-12-08").set({
      date: "2026-12-08",
      glasses: 2,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Authenticated user cannot access another user's waterLogs", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("waterLogs")
      .doc("2026-12-08")
      .set({
        date: "2026-12-08",
        glasses: 3,
        updatedAt: new Date(Date.now() - 1000),
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobRef = aliceDb.collection("users").doc(BOB_UID).collection("waterLogs").doc("2026-12-08");
  await assertFails(bobRef.get());
  await assertFails(
    bobRef.set({
      date: "2026-12-08",
      glasses: 5,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
