const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_creator_1";
const BOB_UID = "bob_creator_2";
const SUPER_ADMIN_UID = "super_admin_uid";
const PAY_ADMIN_UID = "pay_admin_uid";
const SUB_ADMIN_UID = "sub_admin_uid";
const SUP_ADMIN_UID = "sup_admin_uid";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

function futureDate(offsetMs = 86400000 * 30) {
  return new Date(Date.now() + offsetMs);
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("subscription_plans").get());
  await assertFails(unauthDb.collection("payments").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      emailVerified: true,
      accountStatus: "ACTIVE",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Users: owner create/update works; cross-user read and self-suspension fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();

  const now = pastDate(5000);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice Studio",
      emailVerified: true,
      accountStatus: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner updates displayName
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Pro Studio",
      updatedAt: pastDate(1000),
    })
  );

  // Owner cannot mutate createdAt or add ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isSuperAdmin: true,
      updatedAt: pastDate(500),
    })
  );

  // Cross-user PII read/list denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());
});

test("Subscriptions: users can only create FREE baseline and CANNOT self-upgrade", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastDate(5000);

  // Valid FREE baseline initialization succeeds
  await assertSucceeds(
    aliceDb.collection("subscriptions").doc(ALICE_UID).set({
      userId: ALICE_UID,
      planId: "free",
      planName: "Free Starter",
      status: "FREE",
      aiMonthlyLimit: 5,
      analyticsHistoryDays: 7,
      startsAt: now,
      expiresAt: futureDate(),
      updatedByUid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Self-upgrade attempt via update MUST fail
  await assertFails(
    aliceDb.collection("subscriptions").doc(ALICE_UID).update({
      planId: "premium",
      planName: "Premium",
      status: "ACTIVE",
      aiMonthlyLimit: 9999,
      analyticsHistoryDays: 365,
      updatedByUid: ALICE_UID,
      updatedAt: pastDate(1000),
    })
  );

  // Self-creating PRO subscription on another doc MUST fail
  await assertFails(
    aliceDb.collection("subscriptions").doc(BOB_UID).set({
      userId: BOB_UID,
      planId: "pro",
      planName: "Pro",
      status: "ACTIVE",
      aiMonthlyLimit: 100,
      analyticsHistoryDays: 90,
      startsAt: now,
      expiresAt: futureDate(),
      updatedByUid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Payments & Admin Verification: UPI QR + UTR claim uniqueness; Payment Admin confirms; terminal lock holds", async () => {
  // Seed Payment Admin role
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admin_roles").doc(PAY_ADMIN_UID).set({
      targetUid: PAY_ADMIN_UID,
      email: "pay@analytube.io",
      displayName: "Pay Admin",
      role: "PAYMENT_ADMIN",
      active: true,
      assignedByUid: SUPER_ADMIN_UID,
      createdAt: pastDate(20000),
      updatedAt: pastDate(20000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const payAdminDb = testEnv.authenticatedContext(PAY_ADMIN_UID).firestore();
  const now = pastDate(5000);

  // User claims UTR and creates PENDING UPI payment targeting 8817245878@fam
  await assertSucceeds(
    aliceDb.collection("utr_claims").doc("UTR434412345678").set({
      utrKey: "UTR434412345678",
      paymentId: "pay_001",
      userId: ALICE_UID,
      createdAt: now,
    })
  );

  // Duplicate UTR claim from same or another user MUST fail
  await assertFails(
    bobDb.collection("utr_claims").doc("UTR434412345678").set({
      utrKey: "UTR434412345678",
      paymentId: "pay_dup",
      userId: BOB_UID,
      createdAt: now,
    })
  );

  // Unlisted utr_claims enumeration MUST fail
  await assertFails(aliceDb.collection("utr_claims").get());

  // UPI payment MUST target official merchantUpiId 8817245878@fam
  await assertFails(
    aliceDb.collection("payments").doc("pay_spoof_upi").set({
      userId: ALICE_UID,
      userEmail: "alice@example.com",
      planId: "pro",
      planName: "Pro Creator",
      amountUsd: 19.0,
      amountInr: 1596.0,
      currency: "INR",
      merchantUpiId: "attacker@upi",
      paymentMethod: "UPI",
      paymentReference: "ATB-PRO-999999",
      utrNumber: "998877665544",
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("payments").doc("pay_001").set({
      userId: ALICE_UID,
      userEmail: "alice@example.com",
      planId: "pro",
      planName: "Pro Creator",
      amountUsd: 19.0,
      amountInr: 1596.0,
      currency: "INR",
      merchantUpiId: "8817245878@fam",
      paymentMethod: "UPI",
      paymentReference: "ATB-PRO-8A4F2C",
      utrNumber: "434412345678",
      qrPayload: "upi://pay?pa=8817245878@fam&pn=ANALYTYUBE&tr=ATB-PRO-8A4F2C&am=1596.00&cu=INR",
      status: "PENDING",
      userNotes: "Paid via UPI QR",
      createdAt: now,
      updatedAt: now,
    })
  );

  // User CANNOT forge CONFIRMED status or decision on create
  await assertFails(
    aliceDb.collection("payments").doc("pay_002").set({
      userId: ALICE_UID,
      userEmail: "alice@example.com",
      planId: "pro",
      planName: "Pro Creator",
      amountUsd: 19.0,
      amountInr: 1596.0,
      currency: "INR",
      merchantUpiId: "8817245878@fam",
      paymentMethod: "UPI",
      paymentReference: "ATB-PRO-FORGED",
      utrNumber: "112233445566",
      status: "CONFIRMED",
      decision: "CONFIRMED",
      createdAt: now,
      updatedAt: now,
    })
  );

  // User CANNOT confirm their own payment
  await assertFails(
    aliceDb.collection("payments").doc("pay_001").update({
      status: "CONFIRMED",
      decision: "CONFIRMED",
      reviewedByUid: ALICE_UID,
      reviewedByEmail: "alice@example.com",
      reviewedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Filtered user query succeeds; unfiltered list fails for non-admin
  await assertSucceeds(
    aliceDb.collection("payments").where("userId", "==", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("payments").get());

  // Payment Admin can list all payments and confirm PENDING payment
  await assertSucceeds(payAdminDb.collection("payments").get());
  await assertSucceeds(
    payAdminDb.collection("payments").doc("pay_001").update({
      status: "CONFIRMED",
      decision: "CONFIRMED",
      adminNotes: "Verified UTR 434412345678 in 8817245878@fam statement",
      reviewedByUid: PAY_ADMIN_UID,
      reviewedByEmail: "pay@analytube.io",
      reviewedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Terminal State Locking: CONFIRMED payment cannot be altered or re-approved
  await assertFails(
    payAdminDb.collection("payments").doc("pay_001").update({
      status: "DECLINED",
      decision: "DECLINED",
      adminNotes: "Reverted",
      reviewedByUid: PAY_ADMIN_UID,
      reviewedByEmail: "pay@analytube.io",
      reviewedAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Payment Admin can activate subscription after confirming payment
  await assertSucceeds(
    payAdminDb.collection("subscriptions").doc(ALICE_UID).set({
      userId: ALICE_UID,
      planId: "pro",
      planName: "Pro Creator",
      status: "ACTIVE",
      aiMonthlyLimit: 100,
      analyticsHistoryDays: 90,
      startsAt: pastDate(1000),
      expiresAt: futureDate(),
      lastPaymentId: "pay_001",
      updatedByUid: PAY_ADMIN_UID,
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
});

test("RBAC & Bootstrapped Super Admin: email_verified required; non-super admins isolated", async () => {
  const spoofedDb = testEnv.authenticatedContext("spoof_uid", {
    email: "rajmahal12340@gmail.com",
    email_verified: false,
  }).firestore();

  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, {
    email: "rajmahal12340@gmail.com",
    email_verified: true,
  }).firestore();

  const now = pastDate(5000);

  // Spoofed unverified email cannot assign roles or edit plans
  await assertFails(
    spoofedDb.collection("admin_roles").doc(PAY_ADMIN_UID).set({
      targetUid: PAY_ADMIN_UID,
      email: "pay@analytube.io",
      displayName: "Pay Admin",
      role: "PAYMENT_ADMIN",
      active: true,
      assignedByUid: "spoof_uid",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Verified Super Admin assigns Support Admin role & creates plan & logs audit
  await assertSucceeds(
    superDb.collection("admin_roles").doc(SUP_ADMIN_UID).set({
      targetUid: SUP_ADMIN_UID,
      email: "support@analytube.io",
      displayName: "Support Lead",
      role: "SUPPORT_ADMIN",
      active: true,
      assignedByUid: SUPER_ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    superDb.collection("subscription_plans").doc("pro").set({
      planKey: "PRO",
      name: "Pro Creator",
      tagline: "Full YouTube Analytics + 100 Gemini AI runs/mo",
      priceUsd: 19.0,
      durationDays: 30,
      aiMonthlyLimit: 100,
      analyticsHistoryDays: 90,
      features: ["90-day analytics", "100 AI prompts/mo", "Thumbnail Lab"],
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    superDb.collection("admin_activity_logs").doc("log_1").set({
      actorUid: SUPER_ADMIN_UID,
      actorEmail: "rajmahal12340@gmail.com",
      actorRole: "SUPER_ADMIN",
      actionType: "ASSIGN_ROLE",
      targetCollection: "admin_roles",
      targetId: SUP_ADMIN_UID,
      summary: "Assigned SUPPORT_ADMIN to support@analytube.io",
      createdAt: now,
    })
  );

  // Audit logs are immutable (no update/delete even by Super Admin)
  await assertFails(
    superDb.collection("admin_activity_logs").doc("log_1").update({
      summary: "Tampered",
    })
  );
  await assertFails(
    superDb.collection("admin_activity_logs").doc("log_1").delete()
  );

  // Support Admin can handle support tickets, but CANNOT assign roles or edit plans
  const supDb = testEnv.authenticatedContext(SUP_ADMIN_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("support_requests").doc("ticket_1").set({
      userId: ALICE_UID,
      userEmail: "alice@example.com",
      subject: "OAuth scope question",
      category: "YOUTUBE_OAUTH",
      message: "How do I connect my brand channel?",
      status: "OPEN",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    supDb.collection("support_requests").doc("ticket_1").update({
      status: "RESOLVED",
      adminReply: "Select your brand Google account during OAuth consent.",
      handledByUid: SUP_ADMIN_UID,
      handledByEmail: "support@analytube.io",
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(
    supDb.collection("admin_roles").doc(BOB_UID).set({
      targetUid: BOB_UID,
      email: "bob@example.com",
      displayName: "Bob",
      role: "SUPER_ADMIN",
      active: true,
      assignedByUid: SUP_ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("YouTube Channels, Analytics, and AI Usage: strict user ownership and query alignment", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("youtube_channels").doc(ALICE_UID).set({
      userId: ALICE_UID,
      channelId: "UC1234567890",
      channelTitle: "Alice Tech",
      customUrl: "@alicetech",
      description: "Tech reviews and tutorials",
      thumbnailUrl: "https://example.com/thumb.jpg",
      subscriberCount: 45200,
      viewCount: 3120400,
      videoCount: 142,
      dataSource: "YOUTUBE_API",
      connectedEmail: "alice@example.com",
      lastSyncedAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("youtube_analytics").doc(`${ALICE_UID}_28d`).set({
      userId: ALICE_UID,
      channelId: "UC1234567890",
      rangeDays: 28,
      totalViews: 148000,
      watchTimeMinutes: 520000,
      avgViewDurationSec: 210,
      subscribersGained: 1250,
      subscribersLost: 110,
      dataSource: "YOUTUBE_API",
      dailySeries: [{ date: "2026-12-01", views: 5200, watchMinutes: 18500 }],
      topVideos: [{ videoId: "vid1", title: "Gemini 4 Review", views: 42000 }],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("ai_usage").doc("ai_1").set({
      userId: ALICE_UID,
      featureType: "CHANNEL_AUDIT",
      promptSummary: "Audit 28-day retention",
      responsePreview: "Focus on stronger 15s hooks.",
      modelName: "gemini-4-hydrogen",
      monthKey: "2026-12",
      createdAt: now,
    })
  );

  // Scoped queries succeed
  await assertSucceeds(
    aliceDb.collection("youtube_analytics").where("userId", "==", ALICE_UID).get()
  );
  await assertSucceeds(
    aliceDb.collection("ai_usage").where("userId", "==", ALICE_UID).get()
  );

  // Unfiltered list & cross-user read denied
  await assertFails(bobDb.collection("youtube_analytics").get());
  await assertFails(bobDb.collection("youtube_channels").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("ai_usage").where("userId", "==", ALICE_UID).get());
});
