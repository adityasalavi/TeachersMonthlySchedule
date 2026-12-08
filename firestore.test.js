const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_teacher_1";
const BOB_UID = "bob_teacher_2";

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

test("Unauthenticated user cannot read or write profiles, plans, entries, or files", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("monthly_plans").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Snehal Kumbhar",
      email: "snehal@example.com",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Teacher profile: owner CRUD succeeds, ghost fields and cross-user reads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "स्नेहल कुंभार",
      email: "snehal@example.com",
      designation: "उपशिक्षक",
      schoolName: "जि.प. प्राथमिक शाळा, पुणे",
      academicYear: "२०२६-२७",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      schoolName: "जि.प. प्राथमिक शाळा, सातारा",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user PII read/write rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      fullName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Shadow update with ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Monthly plans, entries, and generated files: owner flows succeed and invalid payloads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 10000);

  // Empty list query on owner's monthly_plans must succeed
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("monthly_plans").get());

  // Create plan (no `id` key in body)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("monthly_plans").doc("plan_june").set({
      userId: ALICE_UID,
      title: "जून २०२६ - मराठी नियोजन",
      monthIndex: 6,
      monthName: "जून",
      academicYear: "२०२६-२७",
      standard: "इयत्ता ५ वी",
      subject: "मराठी",
      workingDays: 22,
      status: "IN_PROGRESS",
      totalEntries: 1,
      completedEntries: 0,
      notes: "प्रथम सत्र",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject `@DocumentId` `id` field in body
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("monthly_plans").doc("plan_bad").set({
      id: "plan_bad",
      userId: ALICE_UID,
      title: "अवैध",
      monthIndex: 6,
      monthName: "जून",
      academicYear: "२०२६-२७",
      standard: "इयत्ता ५ वी",
      subject: "मराठी",
      workingDays: 22,
      status: "DRAFT",
      totalEntries: 0,
      completedEntries: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Create entry referencing existing parent plan
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("monthly_plans")
      .doc("plan_june")
      .collection("entries")
      .doc("entry_1")
      .set({
        userId: ALICE_UID,
        planId: "plan_june",
        weekLabel: "आठवडा १",
        unitName: "१. माय मराठी",
        subUnit: "कविता गायन व अर्थ",
        learningOutcomes: "विद्यार्थी तालसुरात कविता म्हणतात.",
        teachingMethod: "गायन व चर्चा पद्धती",
        teachingAids: "पाठ्यपुस्तक, तक्ता",
        evaluationMethod: "तोंडी प्रश्नोत्तरे",
        homeworkActivity: "कविता पाठांतर",
        periodsCount: 4,
        completed: false,
        orderIndex: 0,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Update entry completion
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("monthly_plans")
      .doc("plan_june")
      .collection("entries")
      .doc("entry_1")
      .update({
        completed: true,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Save generated file snapshot
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("generated_files").doc("file_1").set({
      userId: ALICE_UID,
      planId: "plan_june",
      title: "जून_२०२६_इयत्ता_५_वी_मराठी.pdf",
      fileFormat: "PDF",
      monthName: "जून",
      academicYear: "२०२६-२७",
      standard: "इयत्ता ५ वी",
      subject: "मराठी",
      schoolName: "जि.प. शाळा",
      teacherName: "स्नेहल कुंभार",
      rowCount: 1,
      csvContent: "आठवडा,घटक\nआठवडा १,१. माय मराठी",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob cannot list or read Alice's plans or files
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("monthly_plans").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("generated_files").get());

  // Tampered future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("generated_files").doc("file_future").set({
      userId: ALICE_UID,
      planId: "plan_june",
      title: "Future",
      fileFormat: "CSV",
      monthName: "जून",
      academicYear: "२०२६-२७",
      standard: "इयत्ता ५ वी",
      subject: "मराठी",
      rowCount: 1,
      csvContent: "a,b",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});
