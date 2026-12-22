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
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function nowPast() {
  return new Date(Date.now() - 2000);
}

test("Unauthenticated users cannot access FinanTool user data", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("savingsGoals").get()
  );
});

test("User profile enforces FREE plan on create and blocks self-upgrade on update", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = nowPast();

  // Attempt to self-assign PREMIUM on create -> fail
  await assertFails(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Elena",
      monthlyIncomeEur: 3200,
      preferredRegion: "MADRID",
      planTier: "PREMIUM",
      emergencyFundMonths: 6,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid FREE profile create -> succeed
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Elena",
      email: "elena@example.es",
      monthlyIncomeEur: 3200,
      preferredRegion: "MADRID",
      planTier: "FREE",
      emergencyFundMonths: 6,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Partial update changing income/region -> succeed
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      monthlyIncomeEur: 3500,
      preferredRegion: "CATALUNYA",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Attempt to self-upgrade planTier -> fail
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      planTier: "HOMEBUYER_KIT",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read -> fail
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
});

test("Transactions enforce owner scope, valid amounts, categories, and no ghost id", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowPast();

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_1").set({
      userId: ALICE_UID,
      title: "Mercadona compra semanal",
      amountEur: 118.45,
      type: "EXPENSE",
      category: "GROCERIES",
      monthKey: "2026-12",
      note: "Weekly food",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject negative amount
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_bad").set({
      userId: ALICE_UID,
      title: "Negative",
      amountEur: -10,
      type: "EXPENSE",
      category: "GROCERIES",
      monthKey: "2026-12",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject @DocumentId 'id' inside document body
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_id").set({
      id: "tx_id",
      userId: ALICE_UID,
      title: "Extra id",
      amountEur: 10,
      type: "EXPENSE",
      category: "GROCERIES",
      monthKey: "2026-12",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject future timestamp
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_future").set({
      userId: ALICE_UID,
      title: "Future",
      amountEur: 10,
      type: "EXPENSE",
      category: "GROCERIES",
      monthKey: "2026-12",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Valid partial update
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_1").update({
      amountEur: 124.9,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // List owned subcollection succeeds
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("transactions").get()
  );

  // Bob cannot list or delete Alice's transactions
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_1").delete()
  );
});

test("Budgets, savings goals, mortgage scenarios, and AI messages enforce schema", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = nowPast();

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("budgets").doc("2026-12_GROCERIES").set({
      userId: ALICE_UID,
      category: "GROCERIES",
      monthKey: "2026-12",
      limitEur: 450,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("savingsGoals").doc("goal_1").set({
      userId: ALICE_UID,
      name: "Entrada piso Madrid",
      goalType: "HOME_DEPOSIT",
      targetEur: 60000,
      currentEur: 18500,
      monthlyContributionEur: 900,
      expectedAnnualReturnPct: 3.0,
      targetMonths: 48,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("mortgageScenarios").doc("sc_1").set({
      userId: ALICE_UID,
      label: "Fixed 3.1% Madrid",
      propertyPriceEur: 280000,
      downPaymentEur: 56000,
      annualInterestPct: 3.1,
      durationYears: 30,
      rateType: "FIXED",
      region: "MADRID",
      propertyCondition: "RESALE",
      monthlyIncomeEur: 3600,
      existingDebtEur: 150,
      youngBuyerDiscount: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Down payment exceeding property price fails
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("mortgageScenarios").doc("sc_bad").set({
      userId: ALICE_UID,
      label: "Bad DP",
      propertyPriceEur: 200000,
      downPaymentEur: 250000,
      annualInterestPct: 3.0,
      durationYears: 25,
      rateType: "FIXED",
      region: "MADRID",
      propertyCondition: "RESALE",
      monthlyIncomeEur: 3600,
      existingDebtEur: 0,
      youngBuyerDiscount: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("aiMessages").doc("msg_1").set({
      userId: ALICE_UID,
      role: "USER",
      content: "Compare fixed vs variable mortgage in Spain.",
      contextTag: "MORTGAGE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // AI messages cannot be updated after creation
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("aiMessages").doc("msg_1").update({
      content: "Tampered",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

const ALL_19_REGIONS = [
  "MADRID", "CATALUNYA", "ANDALUCIA", "VALENCIA", "PAIS_VASCO",
  "GALICIA", "CASTILLA_LEON", "CASTILLA_LA_MANCHA", "CANARIAS",
  "BALEARES", "ARAGON", "ASTURIAS", "MURCIA", "NAVARRA",
  "CANTABRIA", "EXTREMADURA", "LA_RIOJA", "CEUTA", "MELILLA",
];

test("All 19 Spanish jurisdictions (including CEUTA & MELILLA) are allowed; invalid regions rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = nowPast();

  // Create base profile with CEUTA
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Carlos",
      monthlyIncomeEur: 2800,
      preferredRegion: "CEUTA",
      planTier: "FREE",
      emergencyFundMonths: 6,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Update profile and create scenario for every valid region
  for (const region of ALL_19_REGIONS) {
    await assertSucceeds(
      alice.collection("users").doc(ALICE_UID).update({
        preferredRegion: region,
        updatedAt: new Date(Date.now() - 300),
      })
    );
    await assertSucceeds(
      alice.collection("users").doc(ALICE_UID).collection("mortgageScenarios").doc(`sc_${region}`).set({
        userId: ALICE_UID,
        label: `Scenario ${region}`,
        propertyPriceEur: 220000,
        downPaymentEur: 44000,
        annualInterestPct: 3.0,
        durationYears: 30,
        rateType: "FIXED",
        region,
        propertyCondition: "RESALE",
        monthlyIncomeEur: 3200,
        existingDebtEur: 0,
        youngBuyerDiscount: false,
        createdAt: ts,
        updatedAt: ts,
      })
    );
  }

  // Invalid regions rejected on both profile and mortgage scenario
  for (const badRegion of ["UNKNOWN", "GIBRALTAR", "ceuta", ""]) {
    await assertFails(
      alice.collection("users").doc(ALICE_UID).update({
        preferredRegion: badRegion,
        updatedAt: new Date(Date.now() - 200),
      })
    );
    await assertFails(
      alice.collection("users").doc(ALICE_UID).collection("mortgageScenarios").doc("sc_bad_region").set({
        userId: ALICE_UID,
        label: "Bad region",
        propertyPriceEur: 200000,
        downPaymentEur: 40000,
        annualInterestPct: 3.0,
        durationYears: 25,
        rateType: "FIXED",
        region: badRegion,
        propertyCondition: "RESALE",
        monthlyIncomeEur: 3000,
        existingDebtEur: 0,
        youngBuyerDiscount: false,
        createdAt: ts,
        updatedAt: ts,
      })
    );
  }
});

test("monthKey accepts only months 01..12 and rejects 00, 13, 99, malformed values", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = nowPast();

  // Valid months 01..12
  for (let m = 1; m <= 12; m++) {
    const mk = `2026-${String(m).padStart(2, "0")}`;
    await assertSucceeds(
      alice.collection("users").doc(ALICE_UID).collection("transactions").doc(`tx_m_${m}`).set({
        userId: ALICE_UID,
        title: `Entry ${mk}`,
        amountEur: 50,
        type: "EXPENSE",
        category: "GROCERIES",
        monthKey: mk,
        createdAt: ts,
        updatedAt: ts,
      })
    );
    await assertSucceeds(
      alice.collection("users").doc(ALICE_UID).collection("budgets").doc(`${mk}_GROCERIES`).set({
        userId: ALICE_UID,
        category: "GROCERIES",
        monthKey: mk,
        limitEur: 300,
        createdAt: ts,
        updatedAt: ts,
      })
    );
  }

  // Invalid months
  for (const badMonth of ["2026-00", "2026-13", "2026-99", "2026-1", "26-05", "abcd-ef"]) {
    await assertFails(
      alice.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_bad_month").set({
        userId: ALICE_UID,
        title: "Invalid month",
        amountEur: 25,
        type: "EXPENSE",
        category: "GROCERIES",
        monthKey: badMonth,
        createdAt: ts,
        updatedAt: ts,
      })
    );
    await assertFails(
      alice.collection("users").doc(ALICE_UID).collection("budgets").doc("bad_budget").set({
        userId: ALICE_UID,
        category: "GROCERIES",
        monthKey: badMonth,
        limitEur: 200,
        createdAt: ts,
        updatedAt: ts,
      })
    );
  }
});

