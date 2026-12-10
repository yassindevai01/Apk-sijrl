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
const REVIEWER_UID = "head_reviewer_3";
const REVIEWER_EMAIL = "head@univ.edu";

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

function pastDate() {
  return new Date(Date.now() - 2000);
}

test("Unauthenticated users cannot read or write any teacher data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("classGroups").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("classGroups").doc("grp_1").set({
      teacherId: ALICE_UID,
      groupName: "المرحلة الأولى",
    })
  );
  await assertFails(unauthDb.collection("departmentReports").get());
});

test("Owner can create and partially update classGroups, students, lectures, and attendance", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("classGroups").doc("grp_1").set({
      teacherId: ALICE_UID,
      institutionId: "inst_1",
      universityName: "جامعة بغداد",
      collegeName: "كلية العلوم",
      departmentName: "قسم علوم الحاسوب",
      groupName: "المرحلة الأولى - أ",
      studyType: "صباحي",
      stage: 1,
      section: "أ",
      subjectName: "برمجة الحاسوب",
      teacherName: "د. علي",
      academicYear: "2026-2027",
      semester: "الأول",
      maxGrade: 20,
      plannedLectures: 30,
      excusedPolicy: "exclude",
      roundingMode: "two_decimals",
      warningThreshold: 10,
      pinned: false,
      archived: false,
      clientUpdatedAt: 1700000000000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Partial update on group
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("classGroups").doc("grp_1").update({
      pinned: true,
      clientUpdatedAt: 1700000005000,
      updatedAt: pastDate(),
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("classGroups").doc("grp_1").update({
      isAdmin: true,
      updatedAt: pastDate(),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("classGroups").doc("grp_1").update({
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Student create & update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("students").doc("stu_1").set({
      teacherId: ALICE_UID,
      classId: "grp_1",
      sequenceNumber: 1,
      fullName: "أحمد محمد علي",
      active: true,
      clientUpdatedAt: 1700000000000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Lecture create
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("lectures").doc("lec_1").set({
      teacherId: ALICE_UID,
      classId: "grp_1",
      lectureNumber: 1,
      lectureTitle: "مقدمة في البرمجة",
      lectureDate: "10/12/2026",
      notes: "",
      counted: true,
      clientUpdatedAt: 1700000000000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Attendance create & update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("attendance").doc("lec_1_stu_1").set({
      teacherId: ALICE_UID,
      classId: "grp_1",
      lectureId: "lec_1",
      studentId: "stu_1",
      status: "P",
      clientUpdatedAt: 1700000000000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("attendance").doc("lec_1_stu_1").update({
      status: "E",
      note: "إجازة مرضية",
      clientUpdatedAt: 1700000009000,
      updatedAt: pastDate(),
    })
  );

  // Invalid status rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("attendance").doc("lec_1_stu_1").update({
      status: "X",
      updatedAt: pastDate(),
    })
  );
});

test("Cross-user isolation: Bob cannot read or modify Alice's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).collection("students").doc("stu_1").set({
      teacherId: ALICE_UID,
      classId: "grp_1",
      sequenceNumber: 1,
      fullName: "علي حسن",
      active: true,
      clientUpdatedAt: 1700000000000,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("students").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("students").doc("stu_1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("students").doc("stu_1").update({
      fullName: "مخترق",
      updatedAt: pastDate(),
    })
  );
});

test("Department reports allow verified reviewer read-only access and block unverified/write access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(
    aliceDb.collection("departmentReports").doc("dept_grp_1").set({
      teacherId: ALICE_UID,
      teacherName: "د. علي",
      departmentName: "علوم الحاسوب",
      groupName: "المرحلة الأولى",
      subjectName: "برمجة",
      stage: 1,
      studyType: "صباحي",
      academicYear: "2026-2027",
      activeStudentsCount: 45,
      countedLecturesCount: 10,
      overallAttendancePercent: 88.5,
      overallAbsencePercent: 11.5,
      averageGrade: 17.7,
      warnedStudentsCount: 3,
      reviewerEmails: [REVIEWER_EMAIL],
      clientUpdatedAt: 1700000000000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Verified reviewer can list with matching array-contains filter and read, but CANNOT update/delete
  const verifiedReviewerDb = testEnv.authenticatedContext(REVIEWER_UID, {
    email: REVIEWER_EMAIL,
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    verifiedReviewerDb.collection("departmentReports").where("reviewerEmails", "array-contains", REVIEWER_EMAIL).get()
  );
  await assertSucceeds(verifiedReviewerDb.collection("departmentReports").doc("dept_grp_1").get());
  await assertFails(
    verifiedReviewerDb.collection("departmentReports").doc("dept_grp_1").update({
      averageGrade: 20,
      updatedAt: pastDate(),
    })
  );
  await assertFails(verifiedReviewerDb.collection("departmentReports").doc("dept_grp_1").delete());

  // Spoofed unverified email must be rejected
  const unverifiedReviewerDb = testEnv.authenticatedContext("spoof_uid", {
    email: REVIEWER_EMAIL,
    email_verified: false,
  }).firestore();
  await assertFails(unverifiedReviewerDb.collection("departmentReports").doc("dept_grp_1").get());

  // Unfiltered query on departmentReports must be rejected
  await assertFails(verifiedReviewerDb.collection("departmentReports").get());
});
