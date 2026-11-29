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

test("Unauthenticated user: cannot read or write profiles or food entries", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("foodEntries")
      .get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("foodEntries")
      .doc("entry_1")
      .set({
        userId: ALICE_UID,
        name: "Oatmeal",
        calories: 320,
        protein: 12.5,
        carbs: 54.0,
        fat: 6.0,
        date: "2026-11-28",
        mealType: "BREAKFAST",
        source: "MANUAL",
        createdAt: past,
        updatedAt: past,
      })
  );
});

test("Authenticated owner: valid UserProfile create, read, and partial update succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      dailyGoal: 2000,
      proteinGoal: 120,
      carbsGoal: 250,
      fatGoal: 65,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dailyGoal: 2200,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject out-of-bounds goal
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dailyGoal: 200,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Authenticated owner: foodEntries list on empty subcollection, create, update, delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Empty subcollection list must succeed (no existing() reference in allow list)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("foodEntries")
      .where("date", "==", "2026-11-28")
      .get()
  );

  // Create Kotlin-mirrored FoodEntry payload (no "id" field)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("foodEntries")
      .doc("entry_1")
      .set({
        userId: ALICE_UID,
        name: "Grilled Chicken Bowl",
        calories: 540,
        protein: 42.5,
        carbs: 48.0,
        fat: 16.5,
        date: "2026-11-28",
        mealType: "LUNCH",
        source: "AI_PHOTO",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Update mutable fields only; createdAt and source preserved
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("foodEntries")
      .doc("entry_1")
      .update({
        name: "Grilled Chicken Quinoa Bowl",
        calories: 580,
        protein: 44.0,
        carbs: 52.0,
        fat: 18.0,
        date: "2026-11-28",
        mealType: "LUNCH",
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Query by date succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("foodEntries")
      .where("date", "==", "2026-11-28")
      .get()
  );

  // Reject immutable source change
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("foodEntries")
      .doc("entry_1")
      .update({
        source: "MANUAL",
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Reject @DocumentId "id" key on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("foodEntries")
      .doc("entry_bad_id")
      .set({
        id: "entry_bad_id",
        userId: ALICE_UID,
        name: "Apple",
        calories: 95,
        protein: 0.5,
        carbs: 25.0,
        fat: 0.3,
        date: "2026-11-28",
        mealType: "SNACK",
        source: "MANUAL",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("foodEntries")
      .doc("entry_future")
      .set({
        userId: ALICE_UID,
        name: "Apple",
        calories: 95,
        protein: 0.5,
        carbs: 25.0,
        fat: 0.3,
        date: "2026-11-28",
        mealType: "SNACK",
        source: "MANUAL",
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );

  // Reject negative calories or invalid date format
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("foodEntries")
      .doc("entry_neg")
      .set({
        userId: ALICE_UID,
        name: "Apple",
        calories: -10,
        protein: 0,
        carbs: 25,
        fat: 0,
        date: "2026/11/28",
        mealType: "SNACK",
        source: "MANUAL",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Delete succeeds for owner
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("foodEntries")
      .doc("entry_1")
      .delete()
  );
});

test("Cross-user isolation: Alice cannot read or modify Bob's profile or food entries", async () => {
  const past = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      dailyGoal: 2400,
      proteinGoal: 150,
      carbsGoal: 260,
      fatGoal: 75,
      createdAt: past,
      updatedAt: past,
    });
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("foodEntries")
      .doc("bob_entry")
      .set({
        userId: BOB_UID,
        name: "Salmon Salad",
        calories: 480,
        protein: 38,
        carbs: 18,
        fat: 26,
        date: "2026-11-28",
        mealType: "DINNER",
        source: "MANUAL",
        createdAt: past,
        updatedAt: past,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).update({
      dailyGoal: 1000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("foodEntries")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("foodEntries")
      .doc("bob_entry")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("foodEntries")
      .doc("bob_entry")
      .delete()
  );
});
