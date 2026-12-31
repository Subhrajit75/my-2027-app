const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_1";
const BOB_UID = "bob_user_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validTaskPayload(userId, nowMs) {
  const ts = new Date(nowMs - 2000);
  return {
    userId,
    title: "GATE Mathematics",
    subject: "Mathematics",
    topic: "Linear Algebra",
    notes: "Revise eigenvalues",
    scheduledDate: "2026-12-31",
    startTimeMinutes: 600,
    endTimeMinutes: 690,
    plannedDurationMinutes: 90,
    actualSeconds: 0,
    priority: "HIGH",
    status: "UPCOMING",
    reminderMinutesBefore: 15,
    completedAtMillis: 0,
    createdAtMillis: nowMs - 2000,
    createdAt: ts,
    updatedAt: ts,
  };
}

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

test("Unauthenticated users are denied across all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").set(
      validTaskPayload(ALICE_UID, Date.now())
    )
  );
  await assertFails(db.collection("users").doc(ALICE_UID).collection("timerSessions").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("profile").doc("prefs").get());
});

test("Owner can create, list, partially update, and delete tasks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const nowMs = Date.now();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1");

  await assertSucceeds(ref.set(validTaskPayload(ALICE_UID, nowMs)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertSucceeds(
    ref.update({
      status: "COMPLETED",
      completedAtMillis: nowMs,
      actualSeconds: 1800,
      updatedAt: new Date(nowMs - 500),
    })
  );

  // Reject ghost field / shadow update
  await assertFails(ref.update({ isAdmin: true, updatedAt: new Date(nowMs - 200) }));

  // Reject immutable createdAt mutation
  await assertFails(
    ref.update({ createdAt: new Date(nowMs - 100), updatedAt: new Date(nowMs - 100) })
  );

  await assertSucceeds(ref.delete());
});

test("Cross-user access and forged payloads are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const nowMs = Date.now();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("alice_task").set(
      validTaskPayload(ALICE_UID, nowMs)
    )
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("tasks").doc("alice_task").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("tasks").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("tasks").doc("evil").set(
      validTaskPayload(BOB_UID, nowMs)
    )
  );

  // Reject @DocumentId 'id' inside written payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_id_err").set({
      ...validTaskPayload(ALICE_UID, nowMs),
      id: "task_id_err",
    })
  );

  // Reject invalid priority enum & future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_bad_enum").set({
      ...validTaskPayload(ALICE_UID, nowMs),
      priority: "SUPER",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_future").set({
      ...validTaskPayload(ALICE_UID, nowMs),
      updatedAt: new Date(nowMs + 120000),
    })
  );
});

test("Timer sessions, active timer, notifications, and preferences follow strict schemas", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const nowMs = Date.now();
  const ts = new Date(nowMs - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("timerSessions").doc("sess_1").set({
      userId: ALICE_UID,
      taskId: "task_1",
      taskTitle: "GATE Mathematics",
      subject: "Mathematics",
      dateKey: "2026-12-31",
      startedAtMillis: nowMs - 3600000,
      endedAtMillis: nowMs - 1800000,
      durationSeconds: 1800,
      pauseSegmentsCount: 1,
      createdAt: ts,
    })
  );

  // Sessions are append-only (no update)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("timerSessions").doc("sess_1").update({
      durationSeconds: 9999,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("activeTimer").doc("current").set({
      userId: ALICE_UID,
      taskId: "task_1",
      taskTitle: "GATE Mathematics",
      running: true,
      paused: false,
      sessionStartMillis: nowMs - 5000,
      segmentStartMillis: nowMs - 5000,
      accumulatedSeconds: 0,
      pauseCount: 0,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notificationHistory").doc("n_1").set({
      userId: ALICE_UID,
      taskId: "task_1",
      title: "Upcoming Task",
      body: "GATE Mathematics starts at 10:00 AM",
      type: "REMINDER",
      sentAtMillis: nowMs - 1000,
      actionTaken: "",
      createdAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("profile").doc("prefs").set({
      userId: ALICE_UID,
      themeMode: "SYSTEM",
      accentColor: "LAVENDER",
      notificationsEnabled: true,
      defaultReminderMinutes: 15,
      soundEnabled: true,
      dailyReminderEnabled: false,
      dailyReminderHour: 8,
      dailyReminderMinute: 0,
      overdueRemindersEnabled: true,
      completionNotificationsEnabled: true,
      use24HourFormat: false,
      dateFormat: "DD_MM_YYYY",
      weekStartDay: "MONDAY",
      timezoneId: "UTC",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});
