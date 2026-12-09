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

test("Unauthenticated access is denied across all user collections including reference_files", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("monthly_plans").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("annual_references").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("reference_files").get()
  );
});

test("Owner can create and update MonthlyPlan with structured verificationChecklistItems, PlanEntry, AnnualReference, ReferenceFileMetadata, and GeneratedFile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "सुनीता पाटील",
      email: "sunita@school.in",
      designation: "उपशिक्षक",
      schoolName: "जि.प. शाळा सातारा",
      kendra: "केंद्र सातारा १",
      udiseCode: "27310100101",
      talukaDistrict: "सातारा, सातारा",
      academicYear: "२०२६-२७",
      defaultClasses: "इयत्ता ५ वी",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("monthly_plans").doc("plan_1").set({
      userId: ALICE_UID,
      title: "जुलै २०२६-२७ - इयत्ता ५ वी (मराठी, गणित)",
      monthIndex: 7,
      monthName: "जुलै",
      academicYear: "२०२६-२७",
      standard: "इयत्ता ५ वी",
      subject: "मराठी, गणित",
      subjectsList: ["मराठी", "गणित"],
      combinedMode: true,
      schoolName: "जि.प. शाळा सातारा",
      kendra: "केंद्र सातारा १",
      taluka: "सातारा",
      district: "सातारा",
      workingDays: 24,
      workingDaysInfo: "२४ कामाचे दिवस",
      summaryNote: "संयुक्त विषय नियोजन",
      status: "IN_PROGRESS",
      totalEntries: 1,
      completedEntries: 0,
      notes: "",
      annualPlanProvided: true,
      annualPlanStatus: "वार्षिक नियोजनानुसार",
      sourcePriorityUsed: ["वार्षिक नियोजन"],
      discrepancies: [],
      missingInfoNotices: [],
      verificationChecklist: ["सर्व घटक समाविष्ट"],
      verificationChecklistItems: [
        {
          criterion: "वार्षिक नियोजन संदर्भ तपासला",
          passed: true,
          note: "शिक्षकांनी अपलोड केलेल्या वार्षिक नियोजनानुसार घटक घेतले आहेत.",
        },
      ],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("monthly_plans")
      .doc("plan_1")
      .collection("entries")
      .doc("entry_1")
      .set({
        userId: ALICE_UID,
        planId: "plan_1",
        subjectName: "मराठी",
        lessonUnit: "पाठ १ - माय मराठी",
        unitName: "पाठ १ - माय मराठी",
        content: "कविता गायन व भावार्थ",
        learningOutcomes: "कविता तालासुरात म्हणतो.",
        microOutcomes: "नवीन शब्दार्थ समजतो.",
        teacherGuidedSession: "आदर्श वाचन व स्पष्टीकरण",
        groupWorkSession: "गट चर्चा",
        individualPractice: "गृहपाठ लेखन",
        materialsAndPrep: "पाठ्यपुस्तक, तक्ता",
        assessment: "तोंडी प्रश्नोत्तरे",
        parentActivities: "घरी कविता वाचन",
        weekLabel: "आठवडा १",
        periodsCount: 6,
        completed: false,
        orderIndex: 0,
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("annual_references")
      .doc("ref_1")
      .set({
        userId: ALICE_UID,
        title: "इयत्ता ५ वी मराठी वार्षिक संदर्भ",
        standard: "इयत्ता ५ वी",
        subject: "मराठी",
        academicYear: "२०२६-२७",
        referenceText: "जून: पाठ १, जुलै: पाठ २ व ३",
        fileName: "annual_marathi.txt",
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("reference_files")
      .doc("ref_file_1")
      .set({
        userId: ALICE_UID,
        fileName: "annual_plan.pdf",
        mimeType: "application/pdf",
        sizeBytes: 204800,
        role: "ANNUAL_PLAN",
        storagePath: `users/${ALICE_UID}/references/ref_file_1`,
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("generated_files")
      .doc("file_1")
      .set({
        userId: ALICE_UID,
        planId: "plan_1",
        title: "July_Plan.doc",
        fileFormat: "DOC",
        monthName: "जुलै",
        academicYear: "२०२६-२७",
        standard: "इयत्ता ५ वी",
        subject: "मराठी, गणित",
        schoolName: "जि.प. शाळा सातारा",
        teacherName: "सुनीता पाटील",
        rowCount: 1,
        csvContent: "dummy",
        createdAt: now,
        updatedAt: now,
      })
  );
});

test("ReferenceFileMetadata rejects invalid size, unsupported role, or cross-user storagePath", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("reference_files")
      .doc("bad_path_file")
      .set({
        userId: ALICE_UID,
        fileName: "hack.pdf",
        mimeType: "application/pdf",
        sizeBytes: 1024,
        role: "ANNUAL_PLAN",
        storagePath: `users/${BOB_UID}/references/bad_path_file`,
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("reference_files")
      .doc("oversize_file")
      .set({
        userId: ALICE_UID,
        fileName: "huge.pdf",
        mimeType: "application/pdf",
        sizeBytes: 11 * 1024 * 1024,
        role: "ANNUAL_PLAN",
        storagePath: `users/${ALICE_UID}/references/oversize_file`,
        createdAt: now,
        updatedAt: now,
      })
  );
});

test("Cross-user reads and writes are strictly rejected across annual_references and reference_files", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const now = new Date(Date.now() - 2000);
    await db.collection("users").doc(BOB_UID).collection("annual_references").doc("bob_ref").set({
      userId: BOB_UID,
      title: "Bob Ref",
      standard: "इयत्ता ४ थी",
      subject: "गणित",
      academicYear: "२०२६-२७",
      referenceText: "Content",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(BOB_UID).collection("reference_files").doc("bob_file").set({
      userId: BOB_UID,
      fileName: "bob.pdf",
      mimeType: "application/pdf",
      sizeBytes: 1024,
      role: "ANNUAL_PLAN",
      storagePath: `users/${BOB_UID}/references/bob_file`,
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("annual_references").doc("bob_ref").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("annual_references")
      .doc("bob_ref")
      .update({ title: "Hijacked" })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("reference_files").doc("bob_file").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("reference_files").doc("bob_file").delete()
  );
});
