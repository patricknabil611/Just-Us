const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";

const ALICE_UID = "alice_uid_001";
const ALICE_EMAIL = "alice@example.com";
const BOB_UID = "bob_uid_002";
const BOB_EMAIL = "bob@example.com";
const CHARLIE_UID = "charlie_uid_003";
const CHARLIE_EMAIL = "charlie@example.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

function futureDate(offsetMs = 60000) {
  return new Date(Date.now() + offsetMs);
}

function validUserPayload(uid, email, firstName, displayName, extra = {}) {
  const ts = pastDate(5000);
  return {
    uid,
    displayName,
    firstName,
    email,
    userColorId: "COBALT",
    onboardingCompleted: false,
    createdAt: ts,
    updatedAt: ts,
    ...extra,
  };
}

function validInvitePayload(fromUid, fromEmail, toEmail, extra = {}) {
  const ts = pastDate(5000);
  return {
    fromUid,
    fromEmail,
    fromDisplayName: "Alice Rivera",
    fromFirstName: "Alice",
    fromColorId: "COBALT",
    toEmail,
    status: "PENDING",
    createdAt: ts,
    updatedAt: ts,
    ...extra,
  };
}

function validCouplePayload(inviteId, extra = {}) {
  const ts = pastDate(3000);
  return {
    memberUids: [ALICE_UID, BOB_UID],
    partnerAUid: ALICE_UID,
    partnerBUid: BOB_UID,
    partnerAFirstName: "Alice",
    partnerADisplayName: "Alice Rivera",
    partnerAEmail: ALICE_EMAIL,
    partnerAColorId: "COBALT",
    partnerBFirstName: "Bob",
    partnerBDisplayName: "Bob Chen",
    partnerBEmail: BOB_EMAIL,
    partnerBColorId: "ROSE",
    inviteId,
    createdAt: ts,
    updatedAt: ts,
    ...extra,
  };
}

function validCategoryPayload(name = "Groceries", emoji = "🛒", color = "#1E9E6B", extra = {}) {
  const ts = pastDate(3000);
  return {
    name,
    emoji,
    color,
    sortOrder: 1,
    createdAt: ts,
    updatedAt: ts,
    ...extra,
  };
}

function validSharedListPayload(ownerUid, coupleId, memberUids, extra = {}) {
  const ts = pastDate(3000);
  const base = {
    title: "Weekend Groceries",
    icon: "🛒",
    colorHex: "#2F5BEA",
    category: "Groceries",
    isPrivate: false,
    ownerUid,
    memberUids,
    archived: false,
    pinned: false,
    createdAt: ts,
    updatedAt: ts,
    ...extra,
  };
  if (coupleId !== undefined && coupleId !== null) {
    base.coupleId = coupleId;
  }
  return base;
}

function validListItemPayload(createdByUid, assignedToUids = [ALICE_UID], extra = {}) {
  const ts = pastDate(2000);
  return {
    title: "Buy oat milk",
    notes: "Organic unsweetened",
    isDone: false,
    hasDueTime: false,
    createdByUid,
    assignedToUids,
    priority: "med",
    sortOrder: 1000,
    createdAt: ts,
    updatedAt: ts,
    ...extra,
  };
}

function authDb(uid, email, emailVerified = true) {
  return testEnv
    .authenticatedContext(uid, { email, email_verified: emailVerified })
    .firestore();
}

async function seedCouple(coupleId = "couple_1") {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("couples")
      .doc(coupleId)
      .set(validCouplePayload("inv_seeded"));
  });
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

// =============================================================================
// 1. Unauthenticated Denials
// =============================================================================

test("Unauthenticated user: denied on /users, /partnerInvites, /couples, /lists, and /items", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("partnerInvites").get());
  await assertFails(unauthDb.collection("couples").get());
  await assertFails(unauthDb.collection("lists").get());
  await assertFails(unauthDb.collection("lists").doc("list_1").collection("items").get());
});

// =============================================================================
// 2. /users/{uid}: Owner-only Read/Write & Personal Categories
// =============================================================================

test("/users/{uid}: owner can CRUD own doc and personal categories; cross-user denied", async () => {
  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL);
  const bobDb = authDb(BOB_UID, BOB_EMAIL);
  const aliceRef = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(aliceRef.get());
  await assertSucceeds(
    aliceRef.set(
      validUserPayload(ALICE_UID, ALICE_EMAIL, "Alice", "Alice Rivera", {
        photoUrl: "https://lh3.googleusercontent.com/a/alice-photo",
      })
    )
  );
  await assertSucceeds(
    aliceRef.update({
      userColorId: "ROSE",
      onboardingCompleted: true,
      updatedAt: pastDate(1000),
    })
  );

  // Personal category CRUD for owner
  const personalCatRef = aliceRef.collection("categories").doc("cat_home");
  await assertSucceeds(personalCatRef.set(validCategoryPayload("Home", "🏠", "#2F5BEA")));
  await assertSucceeds(aliceRef.collection("categories").get());
  await assertSucceeds(personalCatRef.update({ name: "Our Home", updatedAt: pastDate(500) }));

  // Bob denied on Alice's user doc and personal categories
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("categories").get());
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("categories")
      .doc("cat_home")
      .delete()
  );

  await assertSucceeds(personalCatRef.delete());
  await assertSucceeds(aliceRef.delete());
});

// =============================================================================
// 3. /partnerInvites & /couples (Phase 1 regression check)
// =============================================================================

test("/partnerInvites & /couples: atomic WriteBatch acceptance & two-member isolation", async () => {
  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL, true);
  const bobDb = authDb(BOB_UID, BOB_EMAIL, true);
  const charlieDb = authDb(CHARLIE_UID, CHARLIE_EMAIL, true);

  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(BOB_UID)
      .set(validUserPayload(BOB_UID, BOB_EMAIL, "Bob", "Bob Chen", { userColorId: "ROSE" }))
  );
  await assertSucceeds(
    aliceDb
      .collection("partnerInvites")
      .doc("inv_accept_1")
      .set(validInvitePayload(ALICE_UID, ALICE_EMAIL, BOB_EMAIL))
  );

  const batch = bobDb.batch();
  batch.set(bobDb.collection("couples").doc("couple_1"), validCouplePayload("inv_accept_1"));
  batch.update(bobDb.collection("partnerInvites").doc("inv_accept_1"), {
    status: "ACCEPTED",
    coupleId: "couple_1",
    updatedAt: pastDate(500),
  });
  batch.update(bobDb.collection("users").doc(BOB_UID), {
    coupleId: "couple_1",
    updatedAt: pastDate(500),
  });
  await assertSucceeds(batch.commit());

  await assertSucceeds(aliceDb.collection("couples").doc("couple_1").get());
  await assertFails(charlieDb.collection("couples").doc("couple_1").get());
});

// =============================================================================
// 4. /couples/{coupleId}/categories: Shared Category CRUD
// =============================================================================

test("/couples/{coupleId}/categories: both partners can CRUD; outsiders and invalid hex denied", async () => {
  await seedCouple("couple_1");

  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL);
  const bobDb = authDb(BOB_UID, BOB_EMAIL);
  const charlieDb = authDb(CHARLIE_UID, CHARLIE_EMAIL);

  const aliceCat = aliceDb.collection("couples").doc("couple_1").collection("categories").doc("cat_dates");
  const bobCat = bobDb.collection("couples").doc("couple_1").collection("categories").doc("cat_dates");

  // Alice creates a category; invalid hex color rejected
  await assertFails(
    aliceCat.set(validCategoryPayload("Dates", "💕", "not-a-hex"))
  );
  await assertSucceeds(
    aliceCat.set(validCategoryPayload("Dates", "💕", "#FF6FA5"))
  );

  // Bob reads, lists, renames, and deletes shared category
  await assertSucceeds(bobDb.collection("couples").doc("couple_1").collection("categories").get());
  await assertSucceeds(bobCat.update({ name: "Date Nights", updatedAt: pastDate(500) }));

  // Outsider Charlie denied all operations
  await assertFails(charlieDb.collection("couples").doc("couple_1").collection("categories").get());
  await assertFails(
    charlieDb
      .collection("couples")
      .doc("couple_1")
      .collection("categories")
      .doc("cat_hack")
      .set(validCategoryPayload("Hack", "💀", "#000000"))
  );
  await assertFails(
    charlieDb.collection("couples").doc("couple_1").collection("categories").doc("cat_dates").delete()
  );

  await assertSucceeds(bobCat.delete());
});

// =============================================================================
// 5. /lists/{listId}: Shared vs Private Enforcement & Owner-Only Privacy Toggle
// =============================================================================

test("/lists: shared lists readable/writable by memberUids; outsiders denied; non-owner cannot toggle privacy", async () => {
  await seedCouple("couple_1");

  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL);
  const bobDb = authDb(BOB_UID, BOB_EMAIL);
  const charlieDb = authDb(CHARLIE_UID, CHARLIE_EMAIL);

  const listRef = aliceDb.collection("lists").doc("list_shared_1");

  // Alice creates a shared list for the couple
  await assertSucceeds(
    listRef.set(validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID, BOB_UID]))
  );

  // Reject forging a list with Charlie in memberUids
  await assertFails(
    aliceDb
      .collection("lists")
      .doc("list_bad_members")
      .set(validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID, CHARLIE_UID]))
  );

  // Both Alice & Bob can query whereArrayContains('memberUids', uid)
  await assertSucceeds(
    aliceDb.collection("lists").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("lists").where("memberUids", "array-contains", BOB_UID).get()
  );

  // Unfiltered list query denied
  await assertFails(aliceDb.collection("lists").get());

  // Bob (member, non-owner) can edit title, pin, archive
  await assertSucceeds(
    bobDb.collection("lists").doc("list_shared_1").update({
      title: "Costco Groceries",
      pinned: true,
      updatedAt: pastDate(500),
    })
  );

  // Bob (non-owner) CANNOT toggle isPrivate or mutate memberUids
  await assertFails(
    bobDb.collection("lists").doc("list_shared_1").update({
      isPrivate: true,
      memberUids: [ALICE_UID],
      updatedAt: pastDate(400),
    })
  );

  // Charlie (outsider) denied get, update, delete
  await assertFails(charlieDb.collection("lists").doc("list_shared_1").get());
  await assertFails(
    charlieDb.collection("lists").doc("list_shared_1").update({
      title: "Hacked",
      updatedAt: pastDate(400),
    })
  );
  await assertFails(charlieDb.collection("lists").doc("list_shared_1").delete());

  // Alice (owner) CAN toggle shared -> private, hiding it from Bob
  await assertSucceeds(
    listRef.update({
      isPrivate: true,
      memberUids: [ALICE_UID],
      updatedAt: pastDate(300),
    })
  );

  // Now Bob is strictly denied reading or editing Alice's private list
  await assertFails(bobDb.collection("lists").doc("list_shared_1").get());
  await assertFails(
    bobDb.collection("lists").doc("list_shared_1").update({
      title: "Sneak edit",
      updatedAt: pastDate(200),
    })
  );

  // Alice (owner) can toggle private -> shared again, restoring Bob's access
  await assertSucceeds(
    listRef.update({
      isPrivate: false,
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(100),
    })
  );
  await assertSucceeds(bobDb.collection("lists").doc("list_shared_1").get());
});

test("/lists: private lists strictly owner-only (even partner is blocked) & memberUids must be [ownerUid]", async () => {
  await seedCouple("couple_1");

  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL);
  const bobDb = authDb(BOB_UID, BOB_EMAIL);

  // Private list with partner in memberUids MUST FAIL
  await assertFails(
    aliceDb
      .collection("lists")
      .doc("list_priv_bad")
      .set(
        validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID, BOB_UID], {
          title: "Surprise Gift Ideas",
          isPrivate: true,
        })
      )
  );

  // Valid private list (memberUids = [ALICE_UID]) SUCCEEDS
  await assertSucceeds(
    aliceDb
      .collection("lists")
      .doc("list_priv_1")
      .set(
        validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID], {
          title: "Surprise Gift Ideas",
          isPrivate: true,
        })
      )
  );

  // Partner Bob is denied reading, updating, or deleting Alice's private list
  await assertFails(bobDb.collection("lists").doc("list_priv_1").get());
  await assertFails(
    bobDb.collection("lists").doc("list_priv_1").update({
      title: "Peeked",
      updatedAt: pastDate(200),
    })
  );
  await assertFails(bobDb.collection("lists").doc("list_priv_1").delete());

  // Unpaired personal list (coupleId omitted) works cleanly too
  await assertSucceeds(
    bobDb
      .collection("lists")
      .doc("list_personal_bob")
      .set(validSharedListPayload(BOB_UID, null, [BOB_UID], { title: "Personal Reading" }))
  );
});

// =============================================================================
// 6. /lists/{listId}/items/{itemId}: Strict Parent List Inheritance & Batch Delete
// =============================================================================

test("/lists/{listId}/items: inherit parent list shared/private access, future dueDate allowed, batch delete works", async () => {
  await seedCouple("couple_1");

  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL);
  const bobDb = authDb(BOB_UID, BOB_EMAIL);
  const charlieDb = authDb(CHARLIE_UID, CHARLIE_EMAIL);

  // Seed one shared list and one private list owned by Alice
  await assertSucceeds(
    aliceDb
      .collection("lists")
      .doc("list_shared")
      .set(validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID, BOB_UID]))
  );
  await assertSucceeds(
    aliceDb
      .collection("lists")
      .doc("list_private")
      .set(
        validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID], {
          title: "Anniversary Surprise",
          isPrivate: true,
        })
      )
  );

  // Alice adds item with future dueDate + time to shared list
  const sharedItemRef = aliceDb.collection("lists").doc("list_shared").collection("items").doc("item_1");
  await assertSucceeds(
    sharedItemRef.set(
      validListItemPayload(ALICE_UID, [ALICE_UID, BOB_UID], {
        dueDate: futureDate(86400000),
        hasDueTime: true,
        priority: "high",
      })
    )
  );

  // Bob can read, mark done, reorder, and add items on shared list
  await assertSucceeds(bobDb.collection("lists").doc("list_shared").collection("items").get());
  await assertSucceeds(
    bobDb
      .collection("lists")
      .doc("list_shared")
      .collection("items")
      .doc("item_1")
      .update({
        isDone: true,
        doneByUid: BOB_UID,
        doneAt: pastDate(500),
        sortOrder: 2000,
        updatedAt: pastDate(500),
      })
  );
  await assertSucceeds(
    bobDb
      .collection("lists")
      .doc("list_shared")
      .collection("items")
      .doc("item_2")
      .set(validListItemPayload(BOB_UID, [BOB_UID]))
  );

  // Reject invalid priority enum and createdByUid spoofing
  await assertFails(
    bobDb
      .collection("lists")
      .doc("list_shared")
      .collection("items")
      .doc("item_bad_prio")
      .set(validListItemPayload(BOB_UID, [BOB_UID], { priority: "urgent" }))
  );
  await assertFails(
    bobDb
      .collection("lists")
      .doc("list_shared")
      .collection("items")
      .doc("item_spoof")
      .set(validListItemPayload(ALICE_UID, [BOB_UID]))
  );

  // Outsider Charlie denied on shared list items
  await assertFails(charlieDb.collection("lists").doc("list_shared").collection("items").get());
  await assertFails(
    charlieDb
      .collection("lists")
      .doc("list_shared")
      .collection("items")
      .doc("item_1")
      .delete()
  );

  // Private list items: Alice succeeds, Bob (partner!) is strictly denied
  const privItemRef = aliceDb.collection("lists").doc("list_private").collection("items").doc("p_item_1");
  await assertSucceeds(privItemRef.set(validListItemPayload(ALICE_UID, [ALICE_UID])));
  await assertFails(bobDb.collection("lists").doc("list_private").collection("items").get());
  await assertFails(
    bobDb
      .collection("lists")
      .doc("list_private")
      .collection("items")
      .doc("p_item_2")
      .set(validListItemPayload(BOB_UID, [BOB_UID]))
  );
  await assertFails(
    bobDb
      .collection("lists")
      .doc("list_private")
      .collection("items")
      .doc("p_item_1")
      .delete()
  );

  // Atomic batch delete of items + parent list succeeds
  const deleteBatch = aliceDb.batch();
  deleteBatch.delete(privItemRef);
  deleteBatch.delete(aliceDb.collection("lists").doc("list_private"));
  await assertSucceeds(deleteBatch.commit());
});

// =============================================================================
// 7. Phase 4: /approvals, Extra Collaborators, Immediate Removal, Notifications & Devices
// =============================================================================

function validApprovalPayload(listId, coupleId, requestedByUid, requestedByEmail, targetEmail, extra = {}) {
  const ts = pastDate(2000);
  return {
    type: "addMember",
    listId,
    coupleId,
    partnerUids: [ALICE_UID, BOB_UID],
    listTitle: "Weekend Groceries",
    listIcon: "🛒",
    listColorHex: "#2F5BEA",
    targetEmail,
    requestedByUid,
    requestedByName: requestedByUid === ALICE_UID ? "Alice Rivera" : "Bob Chen",
    requestedByEmail,
    status: "pending",
    approvedByUid: null,
    createdAt: ts,
    updatedAt: ts,
    ...extra,
  };
}

function validNotificationPayload(type, coupleId, listId, actorUid, extra = {}) {
  const ts = pastDate(2000);
  return {
    type,
    coupleId,
    listId,
    listTitle: "Weekend Groceries",
    actorUid,
    actorName: actorUid === ALICE_UID ? "Alice Rivera" : "Bob Chen",
    read: false,
    createdAt: ts,
    updatedAt: ts,
    ...extra,
  };
}

test("Phase 4: Private list CANNOT have collaborator approvals created server-side", async () => {
  await seedCouple("couple_1");
  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL);

  await assertSucceeds(
    aliceDb
      .collection("lists")
      .doc("list_priv_p4")
      .set(
        validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID], {
          title: "Secret Ideas",
          isPrivate: true,
        })
      )
  );

  // Attempting to create an addMember approval for a private list MUST FAIL
  await assertFails(
    aliceDb
      .collection("approvals")
      .doc("appr_priv_1")
      .set(validApprovalPayload("list_priv_p4", "couple_1", ALICE_UID, ALICE_EMAIL, CHARLIE_EMAIL))
  );
});

test("Phase 4: Full two-sided approval flow (no self-approve, atomic join, extra member restrictions, immediate partner removal)", async () => {
  await seedCouple("couple_1");
  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL);
  const bobDb = authDb(BOB_UID, BOB_EMAIL);
  const charlieDb = authDb(CHARLIE_UID, CHARLIE_EMAIL);
  const daveDb = authDb("dave_uid_004", "dave@example.com");

  const listRefAlice = aliceDb.collection("lists").doc("list_trip");
  await assertSucceeds(
    listRefAlice.set(
      validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID, BOB_UID], {
        title: "Road Trip",
      })
    )
  );

  // 1. Neither partner can unilaterally add Charlie directly to memberUids without approval
  await assertFails(
    listRefAlice.update({
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      extraMemberUids: [CHARLIE_UID],
      updatedAt: pastDate(1000),
    })
  );

  // 2. Partner A (Alice) creates a pending approval for Charlie
  const apprAlice = aliceDb.collection("approvals").doc("appr_charlie_1");
  await assertSucceeds(
    apprAlice.set(
      validApprovalPayload("list_trip", "couple_1", ALICE_UID, ALICE_EMAIL, CHARLIE_EMAIL, {
        listTitle: "Road Trip",
      })
    )
  );

  // 3. Charlie CANNOT read or list a pending approval before BOTH partners approve
  await assertFails(charlieDb.collection("approvals").doc("appr_charlie_1").get());
  await assertFails(
    charlieDb
      .collection("approvals")
      .where("targetEmail", "==", CHARLIE_EMAIL)
      .where("status", "in", ["pending", "approved"])
      .get()
  );

  // 4. Alice (requester) CANNOT approve or reject her own request
  await assertFails(
    apprAlice.update({
      status: "approved",
      approvedByUid: ALICE_UID,
      approvedByName: "Alice Rivera",
      updatedAt: pastDate(900),
    })
  );
  await assertFails(
    apprAlice.update({
      status: "rejected",
      approvedByName: "Alice Rivera",
      updatedAt: pastDate(900),
    })
  );

  // 5. Charlie CANNOT join the list while approval is still pending
  const badJoinBatch = charlieDb.batch();
  badJoinBatch.update(charlieDb.collection("approvals").doc("appr_charlie_1"), {
    status: "accepted",
    targetUid: CHARLIE_UID,
    targetDisplayName: "Charlie",
    updatedAt: pastDate(850),
  });
  badJoinBatch.update(charlieDb.collection("lists").doc("list_trip"), {
    memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
    extraMemberUids: [CHARLIE_UID],
    lastJoinedApprovalId: "appr_charlie_1",
    updatedAt: pastDate(850),
  });
  await assertFails(badJoinBatch.commit());

  // 6. Partner B (Bob) queries partner approvals and approves Alice's request
  await assertSucceeds(
    bobDb.collection("approvals").where("partnerUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("approvals").doc("appr_charlie_1").update({
      status: "approved",
      approvedByUid: BOB_UID,
      approvedByName: "Bob Chen",
      updatedAt: pastDate(800),
    })
  );

  // 7. Now Charlie CAN see the approved invitation (while stranger Dave is still denied)
  await assertSucceeds(
    charlieDb
      .collection("approvals")
      .where("targetEmail", "==", CHARLIE_EMAIL)
      .where("status", "in", ["approved", "accepted", "declined"])
      .get()
  );
  await assertFails(daveDb.collection("approvals").doc("appr_charlie_1").get());

  // 8. Stranger Dave CANNOT hijack Charlie's approval to join the list
  const daveHijack = daveDb.batch();
  daveHijack.update(daveDb.collection("approvals").doc("appr_charlie_1"), {
    status: "accepted",
    targetUid: "dave_uid_004",
    targetDisplayName: "Dave",
    updatedAt: pastDate(750),
  });
  daveHijack.update(daveDb.collection("lists").doc("list_trip"), {
    memberUids: [ALICE_UID, BOB_UID, "dave_uid_004"],
    extraMemberUids: ["dave_uid_004"],
    lastJoinedApprovalId: "appr_charlie_1",
    updatedAt: pastDate(750),
  });
  await assertFails(daveHijack.commit());

  // 9. Charlie atomically accepts invitation & joins /lists/list_trip
  const charlieJoinBatch = charlieDb.batch();
  charlieJoinBatch.update(charlieDb.collection("approvals").doc("appr_charlie_1"), {
    status: "accepted",
    targetUid: CHARLIE_UID,
    targetDisplayName: "Charlie Park",
    updatedAt: pastDate(700),
  });
  charlieJoinBatch.update(charlieDb.collection("lists").doc("list_trip"), {
    memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
    extraMemberUids: [CHARLIE_UID],
    [`extraMemberProfiles.${CHARLIE_UID}`]: {
      uid: CHARLIE_UID,
      displayName: "Charlie Park",
      firstName: "Charlie",
      email: CHARLIE_EMAIL,
      colorId: "TEAL",
    },
    lastJoinedApprovalId: "appr_charlie_1",
    updatedAt: pastDate(700),
  });
  await assertSucceeds(charlieJoinBatch.commit());

  // 10. Extra member Charlie CAN read list, touch updatedAt, and CRUD items
  await assertSucceeds(charlieDb.collection("lists").doc("list_trip").get());
  await assertSucceeds(
    charlieDb.collection("lists").where("memberUids", "array-contains", CHARLIE_UID).get()
  );
  const charlieItem = charlieDb.collection("lists").doc("list_trip").collection("items").doc("item_c1");
  await assertSucceeds(charlieItem.set(validListItemPayload(CHARLIE_UID, [CHARLIE_UID])));
  await assertSucceeds(
    charlieItem.update({
      title: "Bring portable charger",
      isDone: true,
      doneByUid: CHARLIE_UID,
      doneAt: pastDate(600),
      updatedAt: pastDate(600),
    })
  );
  await assertSucceeds(
    charlieDb.collection("lists").doc("list_trip").update({
      updatedAt: pastDate(550),
    })
  );

  // 11. Extra member Charlie CANNOT edit list settings, pin, archive, privacy, delete list, or add/remove people
  await assertFails(
    charlieDb.collection("lists").doc("list_trip").update({
      title: "Charlie's Trip",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    charlieDb.collection("lists").doc("list_trip").update({
      pinned: true,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    charlieDb.collection("lists").doc("list_trip").update({
      archived: true,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    charlieDb.collection("lists").doc("list_trip").update({
      isPrivate: true,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(charlieDb.collection("lists").doc("list_trip").delete());
  await assertFails(
    charlieDb
      .collection("approvals")
      .doc("appr_charlie_invite_dave")
      .set(validApprovalPayload("list_trip", "couple_1", CHARLIE_UID, CHARLIE_EMAIL, "dave@example.com"))
  );

  // 12. Partners can still edit list settings while extra member is present
  await assertSucceeds(
    bobDb.collection("lists").doc("list_trip").update({
      title: "Summer Road Trip",
      updatedAt: pastDate(450),
    })
  );

  // 13. Either partner (here Bob, the non-owner partner!) can IMMEDIATELY remove Charlie (no approval needed)
  await assertSucceeds(
    bobDb.collection("lists").doc("list_trip").update({
      memberUids: [ALICE_UID, BOB_UID],
      extraMemberUids: [],
      extraMemberProfiles: {},
      updatedAt: pastDate(400),
    })
  );

  // 14. Charlie immediately loses access to the list and its items
  await assertFails(charlieDb.collection("lists").doc("list_trip").get());
  await assertFails(charlieDb.collection("lists").doc("list_trip").collection("items").get());
  await assertFails(charlieItem.delete());
});

test("Phase 4: Partner rejection & requester cancellation transitions", async () => {
  await seedCouple("couple_1");
  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL);
  const bobDb = authDb(BOB_UID, BOB_EMAIL);
  const charlieDb = authDb(CHARLIE_UID, CHARLIE_EMAIL);

  await assertSucceeds(
    aliceDb
      .collection("lists")
      .doc("list_shared_rej")
      .set(validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID, BOB_UID]))
  );

  // Request 1: Bob rejects Alice's request
  await assertSucceeds(
    aliceDb
      .collection("approvals")
      .doc("appr_rej_1")
      .set(validApprovalPayload("list_shared_rej", "couple_1", ALICE_UID, ALICE_EMAIL, CHARLIE_EMAIL))
  );
  await assertSucceeds(
    bobDb.collection("approvals").doc("appr_rej_1").update({
      status: "rejected",
      approvedByName: "Bob Chen",
      updatedAt: pastDate(500),
    })
  );
  // Rejected request stays hidden from Charlie and cannot be deleted
  await assertFails(charlieDb.collection("approvals").doc("appr_rej_1").get());
  await assertFails(aliceDb.collection("approvals").doc("appr_rej_1").delete());

  // Request 2: Alice cancels her own pending request
  await assertSucceeds(
    aliceDb
      .collection("approvals")
      .doc("appr_cancel_1")
      .set(validApprovalPayload("list_shared_rej", "couple_1", ALICE_UID, ALICE_EMAIL, CHARLIE_EMAIL))
  );
  await assertSucceeds(
    aliceDb.collection("approvals").doc("appr_cancel_1").update({
      status: "cancelled",
      updatedAt: pastDate(400),
    })
  );
});

test("Phase 4: /notifications recipient isolation & /users/{uid}/devices owner-only FCM token storage", async () => {
  await seedCouple("couple_1");
  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL);
  const bobDb = authDb(BOB_UID, BOB_EMAIL);
  const charlieDb = authDb(CHARLIE_UID, CHARLIE_EMAIL);

  await assertSucceeds(
    aliceDb
      .collection("lists")
      .doc("list_notif")
      .set(validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID, BOB_UID]))
  );

  // Alice creates a notification for Bob (new request) and for Charlie (invitation by email)
  await assertSucceeds(
    aliceDb
      .collection("notifications")
      .doc("notif_bob")
      .set(
        validNotificationPayload("approval_requested", "couple_1", "list_notif", ALICE_UID, {
          recipientUid: BOB_UID,
          targetEmail: CHARLIE_EMAIL,
        })
      )
  );
  await assertSucceeds(
    bobDb
      .collection("notifications")
      .doc("notif_charlie")
      .set(
        validNotificationPayload("collaborator_invited", "couple_1", "list_notif", BOB_UID, {
          recipientEmail: CHARLIE_EMAIL,
          targetEmail: CHARLIE_EMAIL,
        })
      )
  );

  // Charlie (non-couple actor) CANNOT forge notifications
  await assertFails(
    charlieDb
      .collection("notifications")
      .doc("notif_fake")
      .set(
        validNotificationPayload("approval_approved", "couple_1", "list_notif", CHARLIE_UID, {
          recipientUid: ALICE_UID,
        })
      )
  );

  // Bob reads & marks own notification read; Charlie denied reading Bob's notification
  await assertSucceeds(
    bobDb.collection("notifications").where("recipientUid", "==", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("notifications").doc("notif_bob").update({
      read: true,
      updatedAt: pastDate(300),
    })
  );
  await assertFails(charlieDb.collection("notifications").doc("notif_bob").get());

  // Charlie reads & marks own email-targeted notification read
  await assertSucceeds(
    charlieDb.collection("notifications").where("recipientEmail", "==", CHARLIE_EMAIL).get()
  );
  await assertSucceeds(
    charlieDb.collection("notifications").doc("notif_charlie").update({
      read: true,
      updatedAt: pastDate(300),
    })
  );

  // /users/{uid}/devices FCM token storage is strictly owner-only
  const aliceDevRef = aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("android_dev_1");
  await assertSucceeds(
    aliceDevRef.set({
      token: "fcm_test_token_1234567890_abcdef",
      platform: "android",
      updatedAt: pastDate(300),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("devices").doc("android_dev_1").get()
  );
  await assertSucceeds(aliceDevRef.delete());
});

// =============================================================================
// 12. Phase 5: Item Reminders & Per-User Notification Preferences & Activity
// =============================================================================

test("Phase 5: /lists/{listId}/items/{itemId}/reminders and /users/{uid}/prefs security rules", async () => {
  await seedCouple("couple_1");
  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL);
  const bobDb = authDb(BOB_UID, BOB_EMAIL);
  const charlieDb = authDb(CHARLIE_UID, CHARLIE_EMAIL);

  // Seed shared list + private list + item
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("lists")
      .doc("shared_list_rem")
      .set(validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID, BOB_UID], {
        notifyOnActivity: true,
        activityNotifyUids: [ALICE_UID, BOB_UID],
      }));
    await db
      .collection("lists")
      .doc("shared_list_rem")
      .collection("items")
      .doc("item_rem_1")
      .set(validListItemPayload(ALICE_UID, [ALICE_UID, BOB_UID], {
        notifyOnActivity: true,
        activityNotifyUids: [ALICE_UID, BOB_UID],
        reminderCount: 0,
      }));
    await db
      .collection("lists")
      .doc("private_list_rem")
      .set(validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID], {
        isPrivate: true,
      }));
    await db
      .collection("lists")
      .doc("private_list_rem")
      .collection("items")
      .doc("item_priv_1")
      .set(validListItemPayload(ALICE_UID, [ALICE_UID]));
  });

  const remPayload = {
    remindAt: futureDate(3600000),
    repeat: "daily",
    customIntervalDays: 1,
    repeatUntil: futureDate(86400000 * 7),
    notifyUids: [ALICE_UID, BOB_UID],
    message: "Don't forget oat milk",
    channel: "urgent",
    snoozeMinutes: 10,
    status: "active",
    createdByUid: ALICE_UID,
    listId: "shared_list_rem",
    itemId: "item_rem_1",
    itemTitle: "Buy oat milk",
    listTitle: "Weekend Groceries",
    listIcon: "🛒",
    listColorHex: "#2F5BEA",
    createdAt: pastDate(1000),
    updatedAt: pastDate(1000),
  };

  // Alice creates a reminder on shared item
  const remRef = aliceDb
    .collection("lists")
    .doc("shared_list_rem")
    .collection("items")
    .doc("item_rem_1")
    .collection("reminders")
    .doc("rem_1");
  await assertSucceeds(remRef.set(remPayload));

  // Bob (partner) can read, snooze/update status, and add his own reminder
  const bobRemRef = bobDb
    .collection("lists")
    .doc("shared_list_rem")
    .collection("items")
    .doc("item_rem_1")
    .collection("reminders")
    .doc("rem_1");
  await assertSucceeds(bobRemRef.get());
  await assertSucceeds(
    bobRemRef.update({
      remindAt: futureDate(4200000),
      status: "active",
      updatedAt: pastDate(200),
    })
  );

  // Outsider Charlie CANNOT read or create reminders on shared_list_rem
  await assertFails(
    charlieDb
      .collection("lists")
      .doc("shared_list_rem")
      .collection("items")
      .doc("item_rem_1")
      .collection("reminders")
      .doc("rem_1")
      .get()
  );
  await assertFails(
    charlieDb
      .collection("lists")
      .doc("shared_list_rem")
      .collection("items")
      .doc("item_rem_1")
      .collection("reminders")
      .doc("rem_bad")
      .set({ ...remPayload, createdByUid: CHARLIE_UID })
  );

  // Private list reminder: Alice allowed, Bob DENIED
  await assertSucceeds(
    aliceDb
      .collection("lists")
      .doc("private_list_rem")
      .collection("items")
      .doc("item_priv_1")
      .collection("reminders")
      .doc("rem_priv")
      .set({
        ...remPayload,
        listId: "private_list_rem",
        itemId: "item_priv_1",
        notifyUids: [ALICE_UID],
      })
  );
  await assertFails(
    bobDb
      .collection("lists")
      .doc("private_list_rem")
      .collection("items")
      .doc("item_priv_1")
      .collection("reminders")
      .doc("rem_priv")
      .get()
  );

  // Invalid channel or empty notifyUids denied
  await assertFails(
    aliceDb
      .collection("lists")
      .doc("shared_list_rem")
      .collection("items")
      .doc("item_rem_1")
      .collection("reminders")
      .doc("rem_invalid")
      .set({ ...remPayload, channel: "loud", notifyUids: [] })
  );

  // Per-user notification preferences (/users/{uid}/prefs/notifications) are strictly owner-only
  const alicePrefsRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("prefs")
    .doc("notifications");
  await assertSucceeds(
    alicePrefsRef.set({
      soundEnabled: true,
      vibrationEnabled: true,
      quietHoursEnabled: true,
      quietHoursStartMinutes: 22 * 60,
      quietHoursEndMinutes: 7 * 60,
      allowUrgentInQuietHours: true,
      defaultSnoozeMinutes: 10,
      defaultReminderOffsetMinutes: 10,
      updatedAt: pastDate(200),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("prefs").doc("notifications").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("prefs")
      .doc("notifications")
      .update({ soundEnabled: false, updatedAt: pastDate(100) })
  );

  // Item activity notification created by Alice for Bob succeeds
  await assertSucceeds(
    aliceDb.collection("notifications").doc("notif_act_1").set({
      type: "item_completed",
      coupleId: "couple_1",
      listId: "shared_list_rem",
      listTitle: "Weekend Groceries",
      itemId: "item_rem_1",
      itemTitle: "Buy oat milk",
      actorUid: ALICE_UID,
      actorName: "Alice",
      recipientUid: BOB_UID,
      read: false,
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
});

// =============================================================================
// 9. Phase 6: Device Tokens with Timezone, Sign-Out Removal & Delivery/Seen Receipts
// =============================================================================

test("Phase 6: device tokens store timezone & delete on sign-out; reminder delivered/seen receipts work for members only", async () => {
  await seedCouple("couple_1");

  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL, true);
  const bobDb = authDb(BOB_UID, BOB_EMAIL, true);
  const charlieDb = authDb(CHARLIE_UID, CHARLIE_EMAIL, true);

  // Alice saves FCM token with timezone metadata under /users/{uid}/devices/{deviceId}
  const aliceDeviceRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("devices")
    .doc("android_device_a1");
  await assertSucceeds(
    aliceDeviceRef.set({
      token: "fcm_token_example_1234567890",
      platform: "android",
      timezoneId: "America/New_York",
      utcOffsetMinutes: -240,
      appVersion: "1.0",
      updatedAt: pastDate(500),
    })
  );

  // Bob cannot read or delete Alice's device token
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("devices").doc("android_device_a1").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("devices").doc("android_device_a1").delete()
  );

  // Alice can delete her own device token on sign-out
  await assertSucceeds(aliceDeviceRef.delete());

  // User notification prefs can include timezoneId for server-side quiet hours
  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(BOB_UID)
      .collection("prefs")
      .doc("notifications")
      .set({
        soundEnabled: true,
        vibrationEnabled: true,
        quietHoursEnabled: true,
        quietHoursStartMinutes: 22 * 60,
        quietHoursEndMinutes: 7 * 60,
        allowUrgentInQuietHours: true,
        defaultSnoozeMinutes: 10,
        defaultReminderOffsetMinutes: 10,
        timezoneId: "Europe/London",
        updatedAt: pastDate(500),
      })
  );

  // Seed shared list, item, and partner-only reminder created by Alice for Bob
  await assertSucceeds(
    aliceDb
      .collection("lists")
      .doc("shared_p6")
      .set(validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID, BOB_UID]))
  );
  await assertSucceeds(
    aliceDb
      .collection("lists")
      .doc("shared_p6")
      .collection("items")
      .doc("item_p6")
      .set(validListItemPayload(ALICE_UID, [BOB_UID]))
  );

  const aliceRemRef = aliceDb
    .collection("lists")
    .doc("shared_p6")
    .collection("items")
    .doc("item_p6")
    .collection("reminders")
    .doc("rem_for_bob");

  await assertSucceeds(
    aliceRemRef.set({
      remindAt: futureDate(60000),
      repeat: "none",
      notifyUids: [BOB_UID],
      message: "Grab flowers on the way home",
      channel: "normal",
      snoozeMinutes: 10,
      status: "active",
      createdByUid: ALICE_UID,
      listId: "shared_p6",
      itemId: "item_p6",
      itemTitle: "Buy flowers",
      listTitle: "Weekend Groceries",
      listIcon: "🛒",
      listColorHex: "#2F5BEA",
      deliveredToUids: [],
      seenByUids: [],
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Bob's device marks reminder delivered & seen
  const bobRemRef = bobDb
    .collection("lists")
    .doc("shared_p6")
    .collection("items")
    .doc("item_p6")
    .collection("reminders")
    .doc("rem_for_bob");

  await assertSucceeds(
    bobRemRef.update({
      deliveredToUids: [BOB_UID],
      deliveredAtByUid: { [BOB_UID]: pastDate(300) },
      seenByUids: [BOB_UID],
      seenAtByUid: { [BOB_UID]: pastDate(200) },
      lastFiredAt: pastDate(300),
      status: "fired",
      updatedAt: pastDate(200),
    })
  );

  // Outsider Charlie CANNOT forge delivery or seen receipts
  await assertFails(
    charlieDb
      .collection("lists")
      .doc("shared_p6")
      .collection("items")
      .doc("item_p6")
      .collection("reminders")
      .doc("rem_for_bob")
      .update({
        seenByUids: [CHARLIE_UID],
        updatedAt: pastDate(100),
      })
  );
});

// =============================================================================
// 10. Phase 8: /shareLinks/{listId} & Two-Sided accessRequest Deep-Link Flow
// =============================================================================

test("Phase 8: /shareLinks allows single-doc get for shared lists only, blocks private lists & enumeration", async () => {
  await seedCouple("couple_1");
  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL);
  const charlieDb = authDb(CHARLIE_UID, CHARLIE_EMAIL);
  const anonDb = testEnv.unauthenticatedContext().firestore();

  // Seed one shared list and one private list
  await assertSucceeds(
    aliceDb
      .collection("lists")
      .doc("list_share_ok")
      .set(validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID, BOB_UID], { title: "Beach Packing" }))
  );
  await assertSucceeds(
    aliceDb
      .collection("lists")
      .doc("list_share_priv")
      .set(
        validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID], {
          title: "Secret Journal",
          isPrivate: true,
        })
      )
  );

  // Partner creates shareLink metadata for SHARED list -> SUCCEEDS
  await assertSucceeds(
    aliceDb.collection("shareLinks").doc("list_share_ok").set({
      listId: "list_share_ok",
      ownerUid: ALICE_UID,
      ownerFirstName: "Alice",
      coupleId: "couple_1",
      partnerUids: [ALICE_UID, BOB_UID],
      listTitle: "Beach Packing",
      listIcon: "🏖️",
      listColorHex: "#2F5BEA",
      shareable: true,
      updatedAt: pastDate(1000),
    })
  );

  // Attempting to create shareLink metadata for a PRIVATE list -> FAILS
  await assertFails(
    aliceDb.collection("shareLinks").doc("list_share_priv").set({
      listId: "list_share_priv",
      ownerUid: ALICE_UID,
      ownerFirstName: "Alice",
      coupleId: "couple_1",
      partnerUids: [ALICE_UID, BOB_UID],
      listTitle: "Secret Journal",
      listIcon: "🔒",
      listColorHex: "#2F5BEA",
      shareable: true,
      updatedAt: pastDate(1000),
    })
  );

  // Unauthenticated caller cannot read /shareLinks
  await assertFails(anonDb.collection("shareLinks").doc("list_share_ok").get());

  // Signed-in non-member Charlie can get single shareLink doc (no items!), CANNOT list all shareLinks, and CANNOT read /lists
  await assertSucceeds(charlieDb.collection("shareLinks").doc("list_share_ok").get());
  await assertFails(charlieDb.collection("shareLinks").get());
  await assertFails(charlieDb.collection("lists").doc("list_share_ok").get());
  await assertFails(charlieDb.collection("lists").doc("list_share_ok").collection("items").get());

  // Outsider Charlie CANNOT forge or delete shareLinks
  await assertFails(charlieDb.collection("shareLinks").doc("list_share_ok").delete());

  // Partner Alice can delete shareLink (e.g., when switching list to Private)
  await assertSucceeds(aliceDb.collection("shareLinks").doc("list_share_ok").delete());
});

test("Phase 8: Link-recipient accessRequest enforces strict two-distinct-partner approval before atomic join", async () => {
  await seedCouple("couple_1");
  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL);
  const bobDb = authDb(BOB_UID, BOB_EMAIL);
  const charlieDb = authDb(CHARLIE_UID, CHARLIE_EMAIL);

  await assertSucceeds(
    aliceDb
      .collection("lists")
      .doc("list_whatsapp_1")
      .set(validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID, BOB_UID], { title: "Camping Gear" }))
  );
  await assertSucceeds(
    aliceDb
      .collection("lists")
      .doc("list_priv_block")
      .set(
        validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID], {
          title: "Private Notes",
          isPrivate: true,
        })
      )
  );

  const ts = pastDate(2000);
  const accessReqPayload = (listId, extra = {}) => ({
    type: "accessRequest",
    listId,
    coupleId: "couple_1",
    partnerUids: [ALICE_UID, BOB_UID],
    listTitle: "Camping Gear",
    listIcon: "⛺",
    listColorHex: "#2F5BEA",
    targetEmail: CHARLIE_EMAIL,
    targetUid: CHARLIE_UID,
    targetDisplayName: "Charlie Guest",
    requestedByUid: CHARLIE_UID,
    requestedByName: "Charlie Guest",
    requestedByEmail: CHARLIE_EMAIL,
    status: "awaiting_partners",
    approvedByUid: null,
    createdAt: ts,
    updatedAt: ts,
    ...extra,
  });

  // 1. Access request for a PRIVATE list MUST FAIL
  await assertFails(
    charlieDb.collection("approvals").doc("acc_priv").set(accessReqPayload("list_priv_block"))
  );

  // 2. Access request for SHARED list SUCCEEDS in status="awaiting_partners"
  const charlieApprRef = charlieDb.collection("approvals").doc("acc_charlie_1");
  await assertSucceeds(charlieApprRef.set(accessReqPayload("list_whatsapp_1")));

  // 3. Charlie can read their own accessRequest status and notify both partners
  await assertSucceeds(charlieApprRef.get());
  await assertSucceeds(
    charlieDb.collection("notifications").doc("notif_acc_alice").set(
      validNotificationPayload("approval_requested", "couple_1", "list_whatsapp_1", CHARLIE_UID, {
        actorName: "Charlie Guest",
        recipientUid: ALICE_UID,
        approvalId: "acc_charlie_1",
        targetEmail: CHARLIE_EMAIL,
      })
    )
  );

  // 4. Partner A (Alice) gives 1st approval -> status becomes "pending" with firstApprovedByUid=ALICE_UID
  const aliceApprRef = aliceDb.collection("approvals").doc("acc_charlie_1");
  await assertSucceeds(
    aliceApprRef.update({
      status: "pending",
      firstApprovedByUid: ALICE_UID,
      firstApprovedByName: "Alice Rivera",
      updatedAt: pastDate(1200),
    })
  );

  // 5. Partner A (Alice) CANNOT give the 2nd approval herself (strict two-sided approval!)
  await assertFails(
    aliceApprRef.update({
      status: "approved",
      approvedByUid: ALICE_UID,
      approvedByName: "Alice Rivera",
      updatedAt: pastDate(1000),
    })
  );

  // 6. Charlie CANNOT join yet when only 1 partner has approved
  const prematureBatch = charlieDb.batch();
  prematureBatch.update(charlieApprRef, {
    status: "accepted",
    targetUid: CHARLIE_UID,
    targetDisplayName: "Charlie Guest",
    updatedAt: pastDate(900),
  });
  prematureBatch.update(charlieDb.collection("lists").doc("list_whatsapp_1"), {
    memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
    extraMemberUids: [CHARLIE_UID],
    lastJoinedApprovalId: "acc_charlie_1",
    updatedAt: pastDate(900),
  });
  await assertFails(prematureBatch.commit());

  // 7. Partner B (Bob) gives 2nd approval -> status becomes "approved"
  const bobApprRef = bobDb.collection("approvals").doc("acc_charlie_1");
  await assertSucceeds(
    bobApprRef.update({
      status: "approved",
      approvedByUid: BOB_UID,
      approvedByName: "Bob Chen",
      updatedAt: pastDate(800),
    })
  );

  // 8. Now Charlie accepts & atomically joins /lists/list_whatsapp_1
  const joinBatch = charlieDb.batch();
  joinBatch.update(charlieApprRef, {
    status: "accepted",
    targetUid: CHARLIE_UID,
    targetDisplayName: "Charlie Guest",
    updatedAt: pastDate(500),
  });
  joinBatch.update(charlieDb.collection("lists").doc("list_whatsapp_1"), {
    memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
    extraMemberUids: [CHARLIE_UID],
    extraMemberProfiles: {
      [CHARLIE_UID]: {
        uid: CHARLIE_UID,
        displayName: "Charlie Guest",
        firstName: "Charlie",
        email: CHARLIE_EMAIL,
        colorId: "TEAL",
      },
    },
    lastJoinedApprovalId: "acc_charlie_1",
    updatedAt: pastDate(500),
  });
  await assertSucceeds(joinBatch.commit());

  // 9. Charlie can now read the shared list
  await assertSucceeds(charlieDb.collection("lists").doc("list_whatsapp_1").get());
});

// =============================================================================
// 11. Phase 12: Solo Mode, Member Roles (Editor/Viewer), Invites & Anti-Bypass
// =============================================================================

test("Phase 12: /users/{uid}.mode validates partner|solo and rejects invalid modes", async () => {
  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .set(validUserPayload(ALICE_UID, ALICE_EMAIL, "Alice", "Alice Rivera"))
  );

  // Switch to solo mode -> SUCCEEDS
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      mode: "solo",
      updatedAt: pastDate(500),
    })
  );

  // Switch back to partner mode -> SUCCEEDS
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      mode: "partner",
      updatedAt: pastDate(400),
    })
  );

  // Invalid mode value -> FAILS
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      mode: "admin",
      updatedAt: pastDate(300),
    })
  );
});

test("Phase 12: Direct member add allowed ONLY when coupleId == null AND owner mode == solo; anti-bypass blocks coupleId != null lists", async () => {
  await seedCouple("couple_1");
  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL);
  const bobDb = authDb(BOB_UID, BOB_EMAIL);
  const charlieDb = authDb(CHARLIE_UID, CHARLIE_EMAIL);

  // Alice starts in partner mode
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .set(
        validUserPayload(ALICE_UID, ALICE_EMAIL, "Alice", "Alice Rivera", {
          coupleId: "couple_1",
          mode: "partner",
        })
      )
  );

  // Create a Solo-style list (coupleId = null) and a Partner-shared list (coupleId = couple_1)
  const soloListPayload = {
    title: "My Personal Errands",
    icon: "📝",
    colorHex: "#2F5BEA",
    category: "Personal",
    isPrivate: false,
    ownerUid: ALICE_UID,
    coupleId: null,
    memberUids: [ALICE_UID],
    archived: false,
    pinned: false,
    createdAt: pastDate(2000),
    updatedAt: pastDate(2000),
  };
  await assertSucceeds(aliceDb.collection("lists").doc("solo_list_1").set(soloListPayload));
  await assertSucceeds(
    aliceDb
      .collection("lists")
      .doc("partner_list_1")
      .set(validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID, BOB_UID], { title: "Couple Bills" }))
  );

  // While Alice is in PARTNER mode, she CANNOT directly add Charlie to solo_list_1 without approval
  await assertFails(
    aliceDb.collection("lists").doc("solo_list_1").update({
      memberUids: [ALICE_UID, CHARLIE_UID],
      extraMemberUids: [CHARLIE_UID],
      memberRoles: { [CHARLIE_UID]: "editor" },
      updatedAt: pastDate(1500),
    })
  );

  // Alice switches Partner -> Solo (pairing is paused, couple_1 stays intact)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      mode: "solo",
      updatedAt: pastDate(1400),
    })
  );

  // Alice notifies Bob that she switched to Solo mode -> SUCCEEDS
  await assertSucceeds(
    aliceDb.collection("notifications").doc("notif_switch_solo").set({
      type: "partner_switched_solo",
      coupleId: "couple_1",
      listTitle: "Just Us",
      actorUid: ALICE_UID,
      actorName: "Alice",
      recipientUid: BOB_UID,
      read: false,
      createdAt: pastDate(1350),
      updatedAt: pastDate(1350),
    })
  );

  // Bob still has edit access on previously shared partner_list_1
  await assertSucceeds(
    bobDb
      .collection("lists")
      .doc("partner_list_1")
      .collection("items")
      .doc("bob_item_1")
      .set(validListItemPayload(BOB_UID, [BOB_UID]))
  );

  // CRITICAL ANTI-BYPASS: Even though Alice is now in Solo mode, she CANNOT directly add Charlie
  // to partner_list_1 (coupleId != null) or create a Solo invite on it!
  await assertFails(
    aliceDb.collection("lists").doc("partner_list_1").update({
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      extraMemberUids: [CHARLIE_UID],
      memberRoles: { [CHARLIE_UID]: "editor" },
      updatedAt: pastDate(1300),
    })
  );
  await assertFails(
    aliceDb.collection("lists").doc("partner_list_1").collection("invites").doc("inv_bypass").set({
      listId: "partner_list_1",
      listTitle: "Couple Bills",
      listIcon: "🛒",
      listColorHex: "#2F5BEA",
      ownerUid: ALICE_UID,
      ownerName: "Alice",
      email: CHARLIE_EMAIL,
      role: "editor",
      status: "pending",
      createdAt: pastDate(1300),
      updatedAt: pastDate(1300),
    })
  );

  // On solo_list_1 (coupleId == null && owner mode == 'solo'), Alice CAN directly add Charlie -> SUCCEEDS
  await assertSucceeds(
    aliceDb.collection("lists").doc("solo_list_1").update({
      memberUids: [ALICE_UID, CHARLIE_UID],
      extraMemberUids: [CHARLIE_UID],
      memberRoles: { [CHARLIE_UID]: "viewer" },
      updatedAt: pastDate(1200),
    })
  );

  // Invalid memberRoles value ('admin') MUST FAIL
  await assertFails(
    aliceDb.collection("lists").doc("solo_list_1").update({
      memberRoles: { [CHARLIE_UID]: "admin" },
      updatedAt: pastDate(1150),
    })
  );

  // Charlie (viewer) can READ solo_list_1 & items, CANNOT write items/reminders/settings
  await assertSucceeds(
    aliceDb
      .collection("lists")
      .doc("solo_list_1")
      .collection("items")
      .doc("solo_item_1")
      .set(validListItemPayload(ALICE_UID, [ALICE_UID]))
  );
  await assertSucceeds(charlieDb.collection("lists").doc("solo_list_1").get());
  await assertSucceeds(
    charlieDb.collection("lists").doc("solo_list_1").collection("items").doc("solo_item_1").get()
  );
  // Viewer DENIED creating, updating, deleting items, touching updatedAt, or editing settings
  await assertFails(
    charlieDb
      .collection("lists")
      .doc("solo_list_1")
      .collection("items")
      .doc("viewer_blocked")
      .set(validListItemPayload(CHARLIE_UID, [CHARLIE_UID]))
  );
  await assertFails(
    charlieDb
      .collection("lists")
      .doc("solo_list_1")
      .collection("items")
      .doc("solo_item_1")
      .update({ isDone: true, updatedAt: pastDate(1000) })
  );
  await assertFails(
    charlieDb.collection("lists").doc("solo_list_1").update({ updatedAt: pastDate(1000) })
  );

  // Alice upgrades Charlie's role from viewer -> editor and notifies Charlie -> SUCCEEDS
  await assertSucceeds(
    aliceDb.collection("lists").doc("solo_list_1").update({
      memberRoles: { [CHARLIE_UID]: "editor" },
      updatedAt: pastDate(900),
    })
  );
  await assertSucceeds(
    aliceDb.collection("notifications").doc("notif_role_changed").set({
      type: "member_role_changed",
      listId: "solo_list_1",
      listTitle: "My Personal Errands",
      memberRole: "editor",
      actorUid: ALICE_UID,
      actorName: "Alice",
      recipientUid: CHARLIE_UID,
      read: false,
      createdAt: pastDate(850),
      updatedAt: pastDate(850),
    })
  );

  // Now Charlie (editor) CAN create & edit items and touch updatedAt, but CANNOT edit settings or delete list
  await assertSucceeds(
    charlieDb
      .collection("lists")
      .doc("solo_list_1")
      .collection("items")
      .doc("editor_item_1")
      .set(validListItemPayload(CHARLIE_UID, [CHARLIE_UID]))
  );
  await assertSucceeds(
    charlieDb.collection("lists").doc("solo_list_1").update({ updatedAt: pastDate(800) })
  );
  await assertFails(
    charlieDb.collection("lists").doc("solo_list_1").update({
      title: "Hijacked Solo List",
      updatedAt: pastDate(750),
    })
  );
  await assertFails(charlieDb.collection("lists").doc("solo_list_1").delete());

  // Alice removes Charlie from solo_list_1 -> SUCCEEDS
  await assertSucceeds(
    aliceDb.collection("lists").doc("solo_list_1").update({
      memberUids: [ALICE_UID],
      extraMemberUids: [],
      memberRoles: {},
      updatedAt: pastDate(700),
    })
  );
  await assertFails(charlieDb.collection("lists").doc("solo_list_1").get());
});

test("Phase 12: Solo pending invites (/lists/{listId}/invites) auto-activate with locked role & prevent role escalation", async () => {
  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL);
  const charlieDb = authDb(CHARLIE_UID, CHARLIE_EMAIL);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .set(validUserPayload(ALICE_UID, ALICE_EMAIL, "Alice", "Alice Rivera", { mode: "solo" }))
  );
  await assertSucceeds(
    aliceDb.collection("lists").doc("solo_inv_list").set({
      title: "Road Trip",
      icon: "🚗",
      colorHex: "#2F5BEA",
      category: "Travel",
      isPrivate: false,
      ownerUid: ALICE_UID,
      coupleId: null,
      memberUids: [ALICE_UID],
      archived: false,
      pinned: false,
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );

  // Alice creates a pending viewer invite for Charlie
  const aliceInvRef = aliceDb
    .collection("lists")
    .doc("solo_inv_list")
    .collection("invites")
    .doc("inv_charlie_1");
  await assertSucceeds(
    aliceInvRef.set({
      listId: "solo_inv_list",
      listTitle: "Road Trip",
      listIcon: "🚗",
      listColorHex: "#2F5BEA",
      ownerUid: ALICE_UID,
      ownerName: "Alice",
      email: CHARLIE_EMAIL,
      role: "viewer",
      status: "pending",
      createdAt: pastDate(1500),
      updatedAt: pastDate(1500),
    })
  );

  // Charlie can query collectionGroup("invites") for their verified email
  await assertSucceeds(
    charlieDb
      .collectionGroup("invites")
      .where("email", "==", CHARLIE_EMAIL)
      .where("status", "==", "pending")
      .get()
  );

  // Charlie CANNOT escalate a 'viewer' invite to 'editor' while accepting
  const escalateBatch = charlieDb.batch();
  escalateBatch.update(
    charlieDb.collection("lists").doc("solo_inv_list").collection("invites").doc("inv_charlie_1"),
    {
      status: "accepted",
      targetUid: CHARLIE_UID,
      targetDisplayName: "Charlie Guest",
      updatedAt: pastDate(1000),
    }
  );
  escalateBatch.update(charlieDb.collection("lists").doc("solo_inv_list"), {
    memberUids: [ALICE_UID, CHARLIE_UID],
    extraMemberUids: [CHARLIE_UID],
    memberRoles: { [CHARLIE_UID]: "editor" },
    lastJoinedInviteId: "inv_charlie_1",
    updatedAt: pastDate(1000),
  });
  await assertFails(escalateBatch.commit());

  // Charlie accepts with exact role='viewer' -> SUCCEEDS
  const validJoinBatch = charlieDb.batch();
  validJoinBatch.update(
    charlieDb.collection("lists").doc("solo_inv_list").collection("invites").doc("inv_charlie_1"),
    {
      status: "accepted",
      targetUid: CHARLIE_UID,
      targetDisplayName: "Charlie Guest",
      updatedAt: pastDate(900),
    }
  );
  validJoinBatch.update(charlieDb.collection("lists").doc("solo_inv_list"), {
    memberUids: [ALICE_UID, CHARLIE_UID],
    extraMemberUids: [CHARLIE_UID],
    memberRoles: { [CHARLIE_UID]: "viewer" },
    lastJoinedInviteId: "inv_charlie_1",
    updatedAt: pastDate(900),
  });
  await assertSucceeds(validJoinBatch.commit());

  // Charlie can now read the list, still denied writing items as viewer
  await assertSucceeds(charlieDb.collection("lists").doc("solo_inv_list").get());
  await assertFails(
    charlieDb
      .collection("lists")
      .doc("solo_inv_list")
      .collection("items")
      .doc("blocked_item")
      .set(validListItemPayload(CHARLIE_UID, [CHARLIE_UID]))
  );
});

test("Phase 12: Solo deep-link soloAccessRequest approved by owner alone & Solo->Partner privacy lock", async () => {
  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL);
  const charlieDb = authDb(CHARLIE_UID, CHARLIE_EMAIL);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .set(validUserPayload(ALICE_UID, ALICE_EMAIL, "Alice", "Alice Rivera", { mode: "solo" }))
  );
  await assertSucceeds(
    aliceDb.collection("lists").doc("solo_link_list").set({
      title: "Book Club",
      icon: "📚",
      colorHex: "#2F5BEA",
      category: "Personal",
      isPrivate: false,
      ownerUid: ALICE_UID,
      coupleId: null,
      memberUids: [ALICE_UID],
      archived: false,
      pinned: false,
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );

  // Alice creates shareLink metadata with ownerMode='solo'
  await assertSucceeds(
    aliceDb.collection("shareLinks").doc("solo_link_list").set({
      listId: "solo_link_list",
      ownerUid: ALICE_UID,
      ownerFirstName: "Alice",
      ownerMode: "solo",
      listTitle: "Book Club",
      listIcon: "📚",
      listColorHex: "#2F5BEA",
      shareable: true,
      updatedAt: pastDate(1900),
    })
  );

  // Charlie submits a soloAccessRequest straight to owner Alice
  const charlieReqRef = charlieDb.collection("approvals").doc("solo_acc_1");
  await assertSucceeds(
    charlieReqRef.set({
      type: "soloAccessRequest",
      listId: "solo_link_list",
      ownerUid: ALICE_UID,
      partnerUids: [ALICE_UID],
      listTitle: "Book Club",
      listIcon: "📚",
      listColorHex: "#2F5BEA",
      targetEmail: CHARLIE_EMAIL,
      targetUid: CHARLIE_UID,
      targetDisplayName: "Charlie Guest",
      requestedByUid: CHARLIE_UID,
      requestedByName: "Charlie Guest",
      requestedByEmail: CHARLIE_EMAIL,
      status: "pending",
      approvedByUid: null,
      createdAt: pastDate(1500),
      updatedAt: pastDate(1500),
    })
  );

  // Charlie notifies Alice via solo_access_requested -> SUCCEEDS
  await assertSucceeds(
    charlieDb.collection("notifications").doc("notif_solo_req_1").set({
      type: "solo_access_requested",
      listId: "solo_link_list",
      listTitle: "Book Club",
      approvalId: "solo_acc_1",
      actorUid: CHARLIE_UID,
      actorName: "Charlie Guest",
      recipientUid: ALICE_UID,
      targetEmail: CHARLIE_EMAIL,
      read: false,
      createdAt: pastDate(1450),
      updatedAt: pastDate(1450),
    })
  );

  // Alice approves alone with grantedRole='editor' -> SUCCEEDS
  await assertSucceeds(
    aliceDb.collection("approvals").doc("solo_acc_1").update({
      status: "approved",
      approvedByUid: ALICE_UID,
      approvedByName: "Alice",
      grantedRole: "editor",
      updatedAt: pastDate(1200),
    })
  );

  // Charlie atomically joins with role='editor' -> SUCCEEDS
  const joinBatch = charlieDb.batch();
  joinBatch.update(charlieReqRef, {
    status: "accepted",
    targetUid: CHARLIE_UID,
    targetDisplayName: "Charlie Guest",
    updatedAt: pastDate(1000),
  });
  joinBatch.update(charlieDb.collection("lists").doc("solo_link_list"), {
    memberUids: [ALICE_UID, CHARLIE_UID],
    extraMemberUids: [CHARLIE_UID],
    memberRoles: { [CHARLIE_UID]: "editor" },
    lastJoinedApprovalId: "solo_acc_1",
    updatedAt: pastDate(1000),
  });
  await assertSucceeds(joinBatch.commit());

  // Solo -> Partner switch: Alice sets personal list to Private (clearing extra members & roles)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      mode: "partner",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("lists").doc("solo_link_list").update({
      isPrivate: true,
      memberUids: [ALICE_UID],
      extraMemberUids: [],
      memberRoles: {},
      updatedAt: pastDate(400),
    })
  );
  await assertFails(charlieDb.collection("lists").doc("solo_link_list").get());
});

// =============================================================================
// 12. Atomic Single-Transaction Import (New List + ShareLink + Items) & Exact Undo
// =============================================================================

test("Import: Partner-mode atomic transaction creates shared list + shareLink + items and syncs to partner; Undo cleans up", async () => {
  await seedCouple("couple_1");
  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL);
  const bobDb = authDb(BOB_UID, BOB_EMAIL);
  const charlieDb = authDb(CHARLIE_UID, CHARLIE_EMAIL);

  const listRef = aliceDb.collection("lists").doc("imp_partner_1");
  const shareRef = aliceDb.collection("shareLinks").doc("imp_partner_1");
  const item1Ref = listRef.collection("items").doc("imp_item_1");
  const item2Ref = listRef.collection("items").doc("imp_item_2");

  const batch = aliceDb.batch();
  batch.set(
    listRef,
    validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID, BOB_UID], {
      title: "Imported Groceries",
      icon: "📥",
    })
  );
  batch.set(shareRef, {
    listId: "imp_partner_1",
    ownerUid: ALICE_UID,
    ownerFirstName: "Alice",
    ownerMode: "partner",
    coupleId: "couple_1",
    partnerUids: [ALICE_UID, BOB_UID],
    listTitle: "Imported Groceries",
    listIcon: "📥",
    listColorHex: "#2F5BEA",
    shareable: true,
    updatedAt: pastDate(1000),
  });
  batch.set(item1Ref, validListItemPayload(ALICE_UID, [ALICE_UID], { title: "Milk" }));
  batch.set(item2Ref, validListItemPayload(ALICE_UID, [BOB_UID], { title: "Bread", isDone: true, doneByUid: ALICE_UID, doneAt: pastDate(1000) }));
  await assertSucceeds(batch.commit());

  // Partner (Bob) immediately sees the imported list & items; outsider (Charlie) is denied
  await assertSucceeds(bobDb.collection("lists").doc("imp_partner_1").get());
  await assertSucceeds(bobDb.collection("lists").doc("imp_partner_1").collection("items").doc("imp_item_1").get());
  await assertFails(charlieDb.collection("lists").doc("imp_partner_1").get());
  await assertFails(charlieDb.collection("lists").doc("imp_partner_1").collection("items").doc("imp_item_1").get());

  // Undo import: delete shareLink first, then items + list in one batch
  await assertSucceeds(shareRef.delete());
  const undoBatch = aliceDb.batch();
  undoBatch.delete(item1Ref);
  undoBatch.delete(item2Ref);
  undoBatch.delete(listRef);
  await assertSucceeds(undoBatch.commit());
});

test("Import: Private list atomic transaction creates list + items but DENIES shareLink creation", async () => {
  await seedCouple("couple_1");
  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL);
  const bobDb = authDb(BOB_UID, BOB_EMAIL);

  // Valid private import transaction (no shareLink) -> SUCCEEDS
  const privListRef = aliceDb.collection("lists").doc("imp_priv_1");
  const privItemRef = privListRef.collection("items").doc("imp_priv_item_1");
  const okBatch = aliceDb.batch();
  okBatch.set(
    privListRef,
    validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID], {
      title: "Private Journal",
      isPrivate: true,
    })
  );
  okBatch.set(privItemRef, validListItemPayload(ALICE_UID, [ALICE_UID], { title: "Secret note" }));
  await assertSucceeds(okBatch.commit());

  // Partner CANNOT see private imported list or its items
  await assertFails(bobDb.collection("lists").doc("imp_priv_1").get());
  await assertFails(bobDb.collection("lists").doc("imp_priv_1").collection("items").doc("imp_priv_item_1").get());

  // Attempting to attach a /shareLinks doc to a Private list in the same transaction -> FAILS
  const badPrivRef = aliceDb.collection("lists").doc("imp_priv_bad");
  const badBatch = aliceDb.batch();
  badBatch.set(
    badPrivRef,
    validSharedListPayload(ALICE_UID, "couple_1", [ALICE_UID], {
      title: "Leak Attempt",
      isPrivate: true,
    })
  );
  badBatch.set(aliceDb.collection("shareLinks").doc("imp_priv_bad"), {
    listId: "imp_priv_bad",
    ownerUid: ALICE_UID,
    ownerFirstName: "Alice",
    ownerMode: "partner",
    coupleId: "couple_1",
    partnerUids: [ALICE_UID, BOB_UID],
    listTitle: "Leak Attempt",
    listIcon: "📥",
    listColorHex: "#2F5BEA",
    shareable: true,
    updatedAt: pastDate(1000),
  });
  await assertFails(badBatch.commit());
});

test("Import: Solo-mode atomic transaction creates coupleId-less list + shareLink + items and DENIES orphan items", async () => {
  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL);

  const soloRef = aliceDb.collection("lists").doc("imp_solo_1");
  const soloShareRef = aliceDb.collection("shareLinks").doc("imp_solo_1");
  const soloItemRef = soloRef.collection("items").doc("imp_solo_item_1");

  const soloBatch = aliceDb.batch();
  soloBatch.set(soloRef, {
    title: "Solo Packing",
    icon: "📥",
    colorHex: "#2F5BEA",
    category: "Other",
    isPrivate: false,
    ownerUid: ALICE_UID,
    memberUids: [ALICE_UID],
    notifyOnActivity: false,
    activityNotifyUids: [],
    archived: false,
    pinned: false,
    createdAt: pastDate(1000),
    updatedAt: pastDate(1000),
  });
  soloBatch.set(soloShareRef, {
    listId: "imp_solo_1",
    ownerUid: ALICE_UID,
    ownerFirstName: "Alice",
    ownerMode: "solo",
    listTitle: "Solo Packing",
    listIcon: "📥",
    listColorHex: "#2F5BEA",
    shareable: true,
    updatedAt: pastDate(1000),
  });
  soloBatch.set(soloItemRef, validListItemPayload(ALICE_UID, [ALICE_UID], { title: "Passport" }));
  await assertSucceeds(soloBatch.commit());

  // Orphan item under a non-existent list MUST STILL FAIL
  await assertFails(
    aliceDb
      .collection("lists")
      .doc("nonexistent_list")
      .collection("items")
      .doc("orphan_1")
      .set(validListItemPayload(ALICE_UID, [ALICE_UID]))
  );
});





