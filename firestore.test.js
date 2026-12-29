const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_kelvin_1";
const BOB_UID = "bob_kelvin_2";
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

test("Unauthenticated user cannot read or write Kelvin user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 5000);
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/conversations`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_1").set({
      userId: ALICE_UID,
      title: "Blocked",
      mode: "CHAT",
      activeModelId: "local:test",
      separateTab: false,
      contextPooled: true,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Owner can create, list, partially update, and delete conversations & messages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_1").set({
      userId: ALICE_UID,
      title: "First chat",
      mode: "CHAT",
      activeModelId: "openai:gpt-4o-mini",
      separateTab: false,
      contextPooled: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/conversations`).get());

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_1").update({
      title: "Renamed chat",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_1").update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_2").set({
      id: "conv_2",
      userId: ALICE_UID,
      title: "Shadow id field",
      mode: "CHAT",
      activeModelId: "openai:gpt-4o-mini",
      separateTab: false,
      contextPooled: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/conversations/conv_1/messages`).doc("msg_1").set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "USER",
      content: "Hello Kelvin",
      modelLabel: "GPT-4o mini",
      executionMode: "COMMON",
      status: "SENT",
      createdAt: past,
    })
  );

  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/conversations/conv_1/messages`).doc("msg_future").set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "USER",
      content: "Tampered clock",
      modelLabel: "GPT-4o mini",
      executionMode: "COMMON",
      status: "SENT",
      createdAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/conversations/conv_1/messages`).doc("msg_1").delete()
  );
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_1").delete()
  );
});

test("Cross-user isolation blocks Bob from Alice's synced data", async () => {
  const past = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection(`users/${ALICE_UID}/memories`).doc("mem_1").set({
      userId: ALICE_UID,
      summary: "Prefers calm summaries",
      compressed: false,
      createdAt: past,
      updatedAt: past,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/memories`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/memories`).doc("mem_1").get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/memories`).doc("mem_1").update({
    summary: "Hijacked",
    updatedAt: new Date(Date.now() - 1000),
  }));
});

test("Preferences, adaptations, and avoid_list validate bounds cleanly", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/preferences`).doc("default").set({
      userId: ALICE_UID,
      defaultExecutionMode: "SAFE",
      progressVerbosity: "MINIMAL",
      contextPooled: true,
      storageThresholdPercent: 75,
      orchestratorModelId: "local:auto",
      autoModelUpdates: false,
      skipUnrestrictedConfirm: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/preferences`).doc("bad").set({
      userId: ALICE_UID,
      defaultExecutionMode: "SAFE",
      progressVerbosity: "MINIMAL",
      contextPooled: true,
      storageThresholdPercent: 5,
      orchestratorModelId: "local:auto",
      autoModelUpdates: false,
      skipUnrestrictedConfirm: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/adaptations`).doc("device_default").set({
      userId: ALICE_UID,
      phoneModelLabel: "Pixel 9",
      optimizationGoal: "BALANCED",
      layoutDensity: "AIRY",
      themePosture: "SYSTEM",
      notes: "Prefer warm readability",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/avoid_list`).doc("avoid_1").set({
      userId: ALICE_UID,
      mistakeSummary: "Ran large local download close to quota",
      cause: "Ignored free space headroom",
      resolution: "Check StatFs before starting download",
      createdAt: past,
    })
  );
});
