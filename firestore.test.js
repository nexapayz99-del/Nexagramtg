const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_nexagram_123";
const BOB_UID = "bob_nexagram_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

function validUserProfile(uid, ts = pastDate()) {
  return {
    userId: uid,
    displayName: "Alice Nexagram",
    email: "alice@example.com",
    photoUrl: "https://example.com/avatar.png",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validVaultItem(uid, ts = pastDate()) {
  return {
    userId: uid,
    senderName: "Security Notice",
    senderHandle: "@security_bot",
    senderTelegramId: "777000",
    chatTitle: "Important Chat",
    messageBody: "Archived tamper-evident message text.",
    originalTimestampMillis: 1730000000000,
    category: "IMPORTANT",
    sourceType: "PRIVATE_CHAT",
    evidenceNotes: "Verified record",
    contentHashSha256: "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validChatFolder(uid, ts = pastDate()) {
  return {
    userId: uid,
    name: "Work",
    filterType: "CUSTOM",
    sortOrder: 4,
    systemDefault: false,
    includeMuted: true,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validPreferences(uid, ts = pastDate()) {
  return {
    userId: uid,
    themeMode: "ROYAL_BLUE",
    fontProfile: "ROYAL_OUTFIT",
    fontSizeScale: "STANDARD",
    chatBubbleStyle: "MODERN",
    chatBackgroundPreset: "ROYAL_LATTICE",
    chatListDensity: "STANDARD",
    navigationAppearance: "LABELED",
    voiceEffectMode: "NORMAL",
    ghostHoldReadReceipts: true,
    ghostSuppressTyping: true,
    ghostSuppressOnline: false,
    ghostAutoArchiveBeforeDelete: true,
    screenSecurityEnabled: true,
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

// --- UNAUTHENTICATED ACCESS DENIAL ---

test("Unauthenticated users cannot read or write any NEXAGRAM collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("vaultItems").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vaultItems")
      .doc("vault_1")
      .set(validVaultItem(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("chatFolders").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("preferences")
      .get()
  );
});

// --- USER PROFILE (PII ISOLATION + SCHEMA + IMMUTABILITY) ---

test("User profile: owner can create, read, update allowed fields; listing & cross-user access denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID, created))
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Valid partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Updated",
      updatedAt: pastDate(1000),
    })
  );

  // Listing all users must be denied (PII protection)
  await assertFails(aliceDb.collection("users").get());

  // Cross-user read/write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: pastDate(500),
    })
  );

  // Reject ghost field (shadow update)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(200),
      updatedAt: pastDate(200),
    })
  );
});

// --- VAULT ITEMS (KOTLIN-MIRRORED CREATE/LIST/UPDATE/DELETE + SECURITY BOUNDS) ---

test("Vault items: owner CRUD succeeds; cross-user, ghost fields, future timestamps, and invalid enums fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  const vaultCol = aliceDb.collection("users").doc(ALICE_UID).collection("vaultItems");

  // Empty subcollection list must succeed (never inspect existing() in allow list)
  await assertSucceeds(vaultCol.get());

  // Create valid Kotlin payload (NO 'id' key)
  await assertSucceeds(
    vaultCol.doc("vault_e3b0c44298fc1c14").set(validVaultItem(ALICE_UID, created))
  );

  // Read & list succeed
  await assertSucceeds(vaultCol.doc("vault_e3b0c44298fc1c14").get());
  await assertSucceeds(vaultCol.get());

  // Partial update of evidenceNotes + category succeeds
  await assertSucceeds(
    vaultCol.doc("vault_e3b0c44298fc1c14").update({
      evidenceNotes: "Updated note",
      category: "SCAM_EVIDENCE",
      updatedAt: pastDate(1000),
    })
  );

  // Reject mutating contentHashSha256 (tamper-evident invariant)
  await assertFails(
    vaultCol.doc("vault_e3b0c44298fc1c14").update({
      contentHashSha256: "tampered_hash",
      updatedAt: pastDate(500),
    })
  );

  // Reject extra @DocumentId 'id' field on create
  await assertFails(
    vaultCol.doc("vault_extra_id").set({
      ...validVaultItem(ALICE_UID, created),
      id: "vault_extra_id",
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    vaultCol.doc("vault_future").set(
      validVaultItem(ALICE_UID, new Date(Date.now() + 60000))
    )
  );

  // Reject invalid enum category
  await assertFails(
    vaultCol.doc("vault_bad_enum").set({
      ...validVaultItem(ALICE_UID, created),
      category: "INVALID_CATEGORY",
    })
  );

  // Reject identity spoofing (owner UID mismatch)
  await assertFails(
    vaultCol.doc("vault_spoof").set(validVaultItem(BOB_UID, created))
  );

  // Cross-user isolation
  const bobViewOfAlice = bobDb.collection("users").doc(ALICE_UID).collection("vaultItems");
  await assertFails(bobViewOfAlice.get());
  await assertFails(bobViewOfAlice.doc("vault_e3b0c44298fc1c14").get());
  await assertFails(bobViewOfAlice.doc("vault_e3b0c44298fc1c14").delete());

  // Owner delete succeeds
  await assertSucceeds(vaultCol.doc("vault_e3b0c44298fc1c14").delete());
});

// --- CHAT FOLDERS ---

test("Chat folders: owner CRUD succeeds; oversized names and cross-user writes fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);
  const folderCol = aliceDb.collection("users").doc(ALICE_UID).collection("chatFolders");

  await assertSucceeds(folderCol.get());
  await assertSucceeds(folderCol.doc("folder_work").set(validChatFolder(ALICE_UID, created)));
  await assertSucceeds(
    folderCol.doc("folder_work").update({
      name: "Engineering",
      includeMuted: false,
      updatedAt: pastDate(1000),
    })
  );

  // Oversized folder name (> 40 chars) fails
  await assertFails(
    folderCol.doc("folder_long").set({
      ...validChatFolder(ALICE_UID, created),
      name: "A".repeat(41),
    })
  );

  // Cross-user access fails
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("chatFolders").get()
  );

  await assertSucceeds(folderCol.doc("folder_work").delete());
});

// --- CLOUD PREFERENCES ---

test("Cloud preferences: owner can sync preferences doc; arbitrary setting IDs and shadow fields denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);
  const settingsCol = aliceDb.collection("users").doc(ALICE_UID).collection("settings");

  await assertSucceeds(
    settingsCol.doc("preferences").set(validPreferences(ALICE_UID, created))
  );
  await assertSucceeds(settingsCol.doc("preferences").get());
  await assertSucceeds(
    settingsCol.doc("preferences").update({
      themeMode: "AMOLED_BLACK",
      voiceEffectMode: "ROBOT",
      updatedAt: pastDate(1000),
    })
  );

  // Arbitrary document ID other than 'preferences' rejected
  await assertFails(
    settingsCol.doc("other_doc").set(validPreferences(ALICE_UID, created))
  );

  // Ghost field rejected
  await assertFails(
    settingsCol.doc("preferences").update({
      premiumUnlocked: true,
      updatedAt: pastDate(500),
    })
  );

  // Cross-user read rejected
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("preferences")
      .get()
  );
});
