const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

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

test("Unauthenticated user: cannot read api_keys", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("api_keys").get());
});

test("Authenticated user: can create, read, revoke, and cannot reactivate own api_key", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const keyRef = aliceDb.collection("users").doc(ALICE_UID).collection("api_keys").doc("key_1");
  await assertSucceeds(
    keyRef.set({
      userId: ALICE_UID,
      keyName: "AWS Prod Key",
      cloudProvider: "AWS",
      maskedKey: "AKIA...39FA",
      status: "ACTIVE",
      rotationDays: 30,
      createdAt: new Date(),
    })
  );
  await assertSucceeds(keyRef.get());
  await assertSucceeds(keyRef.update({ status: "REVOKED", updatedAt: new Date() }));
  await assertFails(keyRef.update({ status: "ACTIVE", updatedAt: new Date() }));
});

test("ApiKey validation: rejects extra schema fields and out-of-range rotationDays", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("api_keys").doc("key_extra").set({
      userId: ALICE_UID,
      keyName: "Bad Key",
      cloudProvider: "AWS",
      maskedKey: "AKIA...0000",
      status: "ACTIVE",
      isAdmin: true,
      createdAt: new Date(),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("api_keys").doc("key_rot").set({
      userId: ALICE_UID,
      keyName: "Bad Rotation",
      cloudProvider: "AWS",
      maskedKey: "AKIA...0000",
      status: "ACTIVE",
      rotationDays: 99999,
      createdAt: new Date(),
    })
  );
});

test("Cross-user isolation: Bob cannot read Alice's api_keys", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(ALICE_UID).collection("api_keys").doc("key_alice").set({
      userId: ALICE_UID,
      keyName: "Secret Key",
      cloudProvider: "GCP",
      maskedKey: "AIza...98",
      status: "ACTIVE",
      createdAt: new Date(),
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("api_keys").doc("key_alice").get());
});

test("Validation: rejects invalid cloud provider", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const keyRef = aliceDb.collection("users").doc(ALICE_UID).collection("api_keys").doc("key_invalid");
  await assertFails(
    keyRef.set({
      userId: ALICE_UID,
      keyName: "Invalid Provider Key",
      cloudProvider: "UNKNOWN_CLOUD",
      maskedKey: "XXXX",
      status: "ACTIVE",
      createdAt: new Date(),
    })
  );
});

test("StreamingActivity: allows append-only log with pointsEarned=0, blocks self-awarded points and edits", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const streamRef = aliceDb.collection("users").doc(ALICE_UID).collection("streaming_activities").doc("stream_1");
  await assertSucceeds(
    streamRef.set({
      userId: ALICE_UID,
      platform: "SPOTIFY",
      trackTitle: "Midnight City",
      artistName: "M83",
      durationSeconds: 240,
      pointsEarned: 0,
      createdAt: new Date(),
    })
  );
  await assertFails(streamRef.update({ durationSeconds: 999 }));
  await assertFails(streamRef.delete());
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("streaming_activities").doc("stream_cheat").set({
      userId: ALICE_UID,
      platform: "SPOTIFY",
      trackTitle: "Mint Points",
      artistName: "Self",
      durationSeconds: 240,
      pointsEarned: 15,
      createdAt: new Date(),
    })
  );
});

test("Rewards, Redemptions, and Contributions: owner can read seeded docs, client writes denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(ALICE_UID).collection("rewards").doc("summary").set({
      userId: ALICE_UID,
      pointsBalance: 450,
      tier: "SILVER",
      totalEarned: 600,
      totalRedeemed: 150,
      createdAt: new Date(),
    });
    await db.collection("users").doc(ALICE_UID).collection("redemptions").doc("red_1").set({
      userId: ALICE_UID,
      subscriptionTitle: "Spotify Premium",
      serviceName: "SPOTIFY_PREMIUM",
      pointsCost: 500,
      voucherCode: "VOUCH-123",
      status: "ACTIVE",
      createdAt: new Date(),
    });
    await db.collection("users").doc(ALICE_UID).collection("contributions").doc("contrib_1").set({
      userId: ALICE_UID,
      contributionType: "STREAM_NODE_VERIFY",
      details: "Verified relay",
      pointsAwarded: 25,
      createdAt: new Date(),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("rewards").doc("summary").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("redemptions").doc("red_1").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("contributions").doc("contrib_1").get());

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("rewards").doc("summary").update({
      pointsBalance: 999999,
      tier: "PLATINUM",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("redemptions").doc("red_free").set({
      userId: ALICE_UID,
      subscriptionTitle: "Free Sub",
      serviceName: "NETFLIX",
      pointsCost: 0,
      voucherCode: "FAKE-000",
      status: "ACTIVE",
      createdAt: new Date(),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("contributions").doc("contrib_fake").set({
      userId: ALICE_UID,
      contributionType: "STREAM_NODE_VERIFY",
      details: "Fake proof",
      pointsAwarded: 100000,
      createdAt: new Date(),
    })
  );
});
