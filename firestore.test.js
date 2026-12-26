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
const ADMIN_UID = "admin_789";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users are completely blocked", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("feecall_ids").doc("FC-12345678").get());
  await assertFails(db.collection("system_config").doc("subsidy").get());
  await assertFails(db.collection("calls").get());
});

test("User registration reserves unique Fee Call ID and isolates PII", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("feecall_ids").doc("FC-82749163").set({
      ownerUid: ALICE_UID,
      feeCallId: "FC-82749163",
      displayName: "Alice",
      onlineStatus: "ONLINE",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      feeCallId: "FC-82749163",
      onlineStatus: "ONLINE",
      verifiedPhoneStatus: "NONE",
      callForwardingEnabled: false,
      callWaitingEnabled: true,
      hdAudioEnabled: true,
      dailyPstnMinutesUsed: 0,
      preferredTheme: "SYSTEM",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can look up Alice's non-PII Fee Call ID directory doc
  await assertSucceeds(bobDb.collection("feecall_ids").doc("FC-82749163").get());
  // Bob CANNOT read Alice's private user profile or list users
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());
  // Alice CANNOT change her immutable feeCallId or createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      feeCallId: "FC-99999999",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Shadow field injection rejected
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      feeCallId: "FC-39472851",
      onlineStatus: "ONLINE",
      isAdmin: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Contacts, call logs, and blocked users are strictly owner-scoped", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contacts").doc("c1").set({
      userId: ALICE_UID,
      displayName: "Karim",
      feeCallId: "FC-61829574",
      favorite: true,
      contactType: "FEE_CALL",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contacts").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("contacts").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("call_logs").doc("log1").set({
      userId: ALICE_UID,
      peerName: "Dhaka Mobile",
      peerTarget: "+8801711000000",
      callMode: "PSTN_LOCAL",
      direction: "OUTGOING",
      outcome: "SUBSIDY_UNAVAILABLE",
      durationSeconds: 0,
      qualityLabel: "N/A",
      subsidyCostUsd: 0,
      createdAt: now,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("call_logs").get()
  );
});

test("WebRTC call signaling restricts reads/writes to participants and locks ended calls", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext("eve_999").firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").set({
      callerUid: ALICE_UID,
      calleeUid: BOB_UID,
      callerFeeCallId: "FC-82749163",
      calleeFeeCallId: "FC-39472851",
      callerName: "Alice",
      calleeName: "Bob",
      participantUids: [ALICE_UID, BOB_UID],
      callMode: "APP_TO_APP",
      status: "RINGING",
      offerSdp: "v=0",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered participant query succeeds
  await assertSucceeds(
    bobDb.collection("calls").where("participantUids", "array-contains", BOB_UID).get()
  );
  // Eve cannot view or alter the call
  await assertFails(eveDb.collection("calls").doc("call_1").get());
  await assertFails(eveDb.collection("calls").get());

  // Bob accepts, then ends the call
  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").update({
      status: "ACCEPTED",
      answerSdp: "v=0",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").update({
      status: "ENDED",
      durationSeconds: 42,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  // Terminal state lock: cannot reopen an ENDED call
  await assertFails(
    bobDb.collection("calls").doc("call_1").update({
      status: "ACCEPTED",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Subsidy config is readable by signed-in users but writable only by verified admins", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const spoofedAdminDb = testEnv.authenticatedContext("spoof_1", {
    email: "horayra211@gmail.com",
    email_verified: false,
  }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "horayra211@gmail.com",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  const payload = {
    pstnEnabled: false,
    internationalEnabled: false,
    dailyBudgetUsd: 50,
    dailySpentUsd: 0,
    monthlyBudgetUsd: 1000,
    monthlySpentUsd: 0,
    perUserDailyMinuteCap: 15,
    activeProviderName: "Unconfigured SIP Trunk",
    gatewayStatus: "NOT_CONFIGURED",
    fraudProtectionActive: true,
    updatedAt: now,
  };

  await assertFails(aliceDb.collection("system_config").doc("subsidy").set(payload));
  await assertFails(spoofedAdminDb.collection("system_config").doc("subsidy").set(payload));
  await assertSucceeds(adminDb.collection("system_config").doc("subsidy").set(payload));
  await assertSucceeds(aliceDb.collection("system_config").doc("subsidy").get());
  await assertFails(aliceDb.collection("sponsors").get());
  await assertSucceeds(adminDb.collection("sponsors").get());
});
