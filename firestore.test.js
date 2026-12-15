const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const DONOR_UID = "donor_alice";
const NGO_UID = "ngo_hope";
const VOLUNTEER_1_UID = "volunteer_carol";
const VOLUNTEER_2_UID = "volunteer_dave";
const ORG_UID = "org_hope";
const ADMIN_EMAIL = "kboss8831@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

async function seedDonation(donorDb, donationId = "don_1") {
  const ts = pastDate();
  await assertSucceeds(
    donorDb.collection("donations").doc(donationId).set({
      donorId: DONOR_UID,
      donorName: "Alice Donor",
      itemName: "Fresh Rice Bags",
      category: "Food and Groceries",
      description: "Sealed 5kg basmati rice bags for families",
      quantityAvailable: 5,
      quantityReserved: 0,
      unit: "bags",
      condition: "BRAND_NEW",
      imageUrls: [],
      pickupCity: "Bengaluru",
      pickupDistrict: "Bengaluru Urban",
      pickupArea: "Indiranagar",
      pickupPinCode: "560038",
      pickupLocation: "Indiranagar, Bengaluru (560038)",
      donorConfirmedAccuracy: true,
      status: "AVAILABLE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    donorDb.collection("donations").doc(donationId).collection("privateDetails").doc("contact").set({
      donorId: DONOR_UID,
      exactPickupAddress: "42 12th Main, Indiranagar, Bengaluru",
      donorPhone: "+919876543210",
      updatedAt: ts,
    })
  );
}

test("Security: Unauthenticated access is denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("donations").where("status", "==", "AVAILABLE").get());
  await assertFails(unauth.collection("users").doc(DONOR_UID).get());
  await assertFails(unauth.collection("deliveries").where("deliveryStatus", "==", "AWAITING_VOLUNTEER").get());
});

test("Profile & RBAC: Users cannot self-assign ADMIN/RECIPIENT or read another user's private PII", async () => {
  const donorDb = testEnv.authenticatedContext(DONOR_UID).firestore();
  const ngoDb = testEnv.authenticatedContext(NGO_UID).firestore();
  const ts = pastDate();

  // Reject ADMIN role on user creation
  await assertFails(
    donorDb.collection("users").doc(DONOR_UID).set({
      userId: DONOR_UID,
      fullName: "Alice",
      email: "alice@example.com",
      emailVerified: true,
      role: "ADMIN",
      suspended: false,
      verified: false,
      completedDeliveriesCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject removed RECIPIENT role on user creation
  await assertFails(
    ngoDb.collection("users").doc(NGO_UID).set({
      userId: NGO_UID,
      fullName: "Removed Role User",
      email: "ngo@example.com",
      emailVerified: true,
      role: "RECIPIENT",
      suspended: false,
      verified: false,
      completedDeliveriesCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid donor profile creation
  await assertSucceeds(
    donorDb.collection("users").doc(DONOR_UID).set({
      userId: DONOR_UID,
      fullName: "Alice Donor",
      email: "alice@example.com",
      emailVerified: true,
      role: "DONOR",
      mobileNumber: "+919876543210",
      completeAddress: "42 12th Main Indiranagar",
      city: "Bengaluru",
      suspended: false,
      verified: false,
      completedDeliveriesCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid NGO (ORGANIZATION) profile creation
  await assertSucceeds(
    ngoDb.collection("users").doc(NGO_UID).set({
      userId: NGO_UID,
      fullName: "Hope Care NGO",
      email: "ngo@example.com",
      emailVerified: true,
      role: "ORGANIZATION",
      mobileNumber: "+919900112233",
      completeAddress: "14 MG Road Bengaluru",
      city: "Bengaluru",
      suspended: false,
      verified: false,
      completedDeliveriesCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // NGO cannot read Alice's profile PII
  await assertFails(ngoDb.collection("users").doc(DONOR_UID).get());
  // NGO cannot list all users
  await assertFails(ngoDb.collection("users").get());
  // NGO cannot access admin logs
  await assertFails(ngoDb.collection("activityLogs").get());
});

test("Scenario A & F: Donation creation, atomic batch submission, private details isolation, and cross-user tamper denial", async () => {
  const donorDb = testEnv.authenticatedContext(DONOR_UID).firestore();
  const ngoDb = testEnv.authenticatedContext(NGO_UID).firestore();
  const ts = pastDate(2000);

  // Seed donor user doc (not suspended) to mirror real authenticated app session
  await assertSucceeds(
    donorDb.collection("users").doc(DONOR_UID).set({
      userId: DONOR_UID,
      fullName: "Alice Donor",
      email: "alice@example.com",
      emailVerified: true,
      role: "DONOR",
      suspended: false,
      verified: false,
      completedDeliveriesCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Atomic WriteBatch matching NeednestRepository.publishDonation()
  const batch = donorDb.batch();
  const batchDonRef = donorDb.collection("donations").doc("don_batch_1");
  batch.set(batchDonRef, {
    donorId: DONOR_UID,
    donorName: "Alice Donor",
    itemName: "Winter Blankets",
    category: "Clothing",
    description: "Clean warm wool blankets",
    quantityAvailable: 4,
    quantityReserved: 0,
    unit: "pcs",
    condition: "LIKE_NEW",
    imageUrls: [],
    pickupCity: "Bengaluru",
    pickupDistrict: "Bengaluru Urban",
    pickupArea: "Indiranagar",
    pickupPinCode: "560038",
    pickupLocation: "Indiranagar, Bengaluru, 560038",
    donorConfirmedAccuracy: true,
    status: "AVAILABLE",
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(batchDonRef.collection("privateDetails").doc("contact"), {
    donorId: DONOR_UID,
    exactPickupAddress: "42 12th Main, Indiranagar, Bengaluru",
    donorPhone: "+919876543210",
    updatedAt: ts,
  });
  batch.set(donorDb.collection("notifications").doc("notif_batch_1"), {
    recipientUserId: DONOR_UID,
    senderId: DONOR_UID,
    title: "Donation Published",
    message: "Your listing \"Winter Blankets\" is now live in the Neednest marketplace.",
    relatedId: "don_batch_1",
    type: "DONATION_PUBLISHED",
    read: false,
    timestamp: ts,
  });
  await assertSucceeds(batch.commit());

  await seedDonation(donorDb, "don_1");

  // NGO can list AVAILABLE donations
  await assertSucceeds(ngoDb.collection("donations").where("status", "==", "AVAILABLE").get());
  // Unfiltered list on donations is denied
  await assertFails(ngoDb.collection("donations").get());
  // NGO CANNOT read donor private address details
  await assertFails(ngoDb.collection("donations").doc("don_batch_1").collection("privateDetails").doc("contact").get());
  // NGO CANNOT overwrite donor private address details
  await assertFails(
    ngoDb.collection("donations").doc("don_batch_1").collection("privateDetails").doc("contact").set({
      donorId: NGO_UID,
      exactPickupAddress: "Hacked Address",
      donorPhone: "+910000000000",
      updatedAt: ts,
    })
  );
  // NGO CANNOT modify Alice's donation
  await assertFails(ngoDb.collection("donations").doc("don_1").update({ itemName: "Hacked", updatedAt: pastDate(1000) }));
});

test("Scenario B & F: Request quantity bounds, self-pickup approval, and over-quantity rejection", async () => {
  const donorDb = testEnv.authenticatedContext(DONOR_UID).firestore();
  const ngoDb = testEnv.authenticatedContext(NGO_UID).firestore();
  await seedDonation(donorDb, "don_1");
  const ts = pastDate(2000);

  // Reject requesting more than available (6 > 5)
  await assertFails(
    ngoDb.collection("donationRequests").doc("req_over").set({
      donationId: "don_1",
      donorId: DONOR_UID,
      donorName: "Alice Donor",
      recipientId: NGO_UID,
      recipientName: "Hope Care NGO",
      itemName: "Fresh Rice Bags",
      category: "Food and Groceries",
      requestedQuantity: 6,
      reason: "Community shelter food drive",
      requiredDate: "2026-12-15",
      deliveryMethod: "SELF_PICKUP",
      recipientAddress: "14 MG Road, Bengaluru",
      generalDeliveryArea: "MG Road, Bengaluru",
      recipientContact: "+919900112233",
      requestStatus: "PENDING",
      recipientConfirmed: false,
      donorConfirmed: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid request for 2 bags
  await assertSucceeds(
    ngoDb.collection("donationRequests").doc("req_1").set({
      donationId: "don_1",
      donorId: DONOR_UID,
      donorName: "Alice Donor",
      recipientId: NGO_UID,
      recipientName: "Hope Care NGO",
      itemName: "Fresh Rice Bags",
      category: "Food and Groceries",
      requestedQuantity: 2,
      reason: "Community shelter food drive",
      requiredDate: "2026-12-15",
      deliveryMethod: "SELF_PICKUP",
      recipientAddress: "14 MG Road, Bengaluru",
      generalDeliveryArea: "MG Road, Bengaluru",
      recipientContact: "+919900112233",
      requestStatus: "PENDING",
      recipientConfirmed: false,
      donorConfirmed: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Volunteer cannot read NGO's private request
  const volDb = testEnv.authenticatedContext(VOLUNTEER_1_UID).firestore();
  await assertFails(volDb.collection("donationRequests").doc("req_1").get());

  // Donor approves self-pickup and shares pickup address securely
  await assertSucceeds(
    donorDb.collection("donationRequests").doc("req_1").update({
      requestStatus: "APPROVED",
      approvedPickupAddress: "42 12th Main, Indiranagar, Bengaluru",
      approvedDonorContact: "+919876543210",
      updatedAt: pastDate(500),
    })
  );
});

test("Scenario C & F: Volunteer atomic acceptance, private address isolation, and milestone progression", async () => {
  const donorDb = testEnv.authenticatedContext(DONOR_UID).firestore();
  const ngoDb = testEnv.authenticatedContext(NGO_UID).firestore();
  const vol1Db = testEnv.authenticatedContext(VOLUNTEER_1_UID).firestore();
  const vol2Db = testEnv.authenticatedContext(VOLUNTEER_2_UID).firestore();

  await seedDonation(donorDb, "don_1");
  const ts = pastDate(3000);

  await assertSucceeds(
    ngoDb.collection("donationRequests").doc("req_del").set({
      donationId: "don_1",
      donorId: DONOR_UID,
      donorName: "Alice Donor",
      recipientId: NGO_UID,
      recipientName: "Hope Care NGO",
      itemName: "Fresh Rice Bags",
      category: "Food and Groceries",
      requestedQuantity: 2,
      reason: "Monthly community ration",
      requiredDate: "2026-12-15",
      deliveryMethod: "VOLUNTEER_DELIVERY",
      recipientAddress: "14 MG Road, Bengaluru",
      generalDeliveryArea: "MG Road, Bengaluru",
      recipientContact: "+919900112233",
      requestStatus: "PENDING",
      recipientConfirmed: false,
      donorConfirmed: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  const delBatch = donorDb.batch();
  const delRef = donorDb.collection("deliveries").doc("del_1");
  delBatch.set(delRef, {
    requestId: "req_del",
    donationId: "don_1",
    donorId: DONOR_UID,
    donorName: "Alice Donor",
    recipientId: NGO_UID,
    recipientName: "Hope Care NGO",
    volunteerId: "",
    volunteerName: "",
    itemName: "Fresh Rice Bags",
    category: "Food and Groceries",
    quantity: 2,
    pickupLocation: "Indiranagar, Bengaluru (560038)",
    deliveryLocation: "MG Road, Bengaluru",
    preferredDate: "2026-12-15",
    deliveryStatus: "AWAITING_VOLUNTEER",
    recipientConfirmed: false,
    createdAt: ts,
    updatedAt: ts,
  });
  delBatch.set(delRef.collection("authorizedAddresses").doc("route"), {
    donorId: DONOR_UID,
    recipientId: NGO_UID,
    exactPickupAddress: "42 12th Main, Indiranagar, Bengaluru",
    donorPhone: "+919876543210",
    exactDeliveryAddress: "14 MG Road, Bengaluru",
    recipientPhone: "+919900112233",
    updatedAt: ts,
  });
  await assertSucceeds(delBatch.commit());

  // Unassigned volunteer CAN list awaiting tasks, CANNOT read exact authorized addresses
  await assertSucceeds(vol1Db.collection("deliveries").where("deliveryStatus", "==", "AWAITING_VOLUNTEER").get());
  await assertFails(vol1Db.collection("deliveries").doc("del_1").collection("authorizedAddresses").doc("route").get());

  // Volunteer 1 accepts task
  await assertSucceeds(
    vol1Db.collection("deliveries").doc("del_1").update({
      volunteerId: VOLUNTEER_1_UID,
      volunteerName: "Carol Volunteer",
      deliveryStatus: "VOLUNTEER_ASSIGNED",
      acceptedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Volunteer 2 CANNOT accept already-assigned task or read authorized addresses
  await assertFails(
    vol2Db.collection("deliveries").doc("del_1").update({
      volunteerId: VOLUNTEER_2_UID,
      volunteerName: "Dave Volunteer",
      deliveryStatus: "VOLUNTEER_ASSIGNED",
      acceptedAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
  await assertFails(vol2Db.collection("deliveries").doc("del_1").collection("authorizedAddresses").doc("route").get());

  // Assigned Volunteer 1 CAN now read authorized addresses and mark delivered
  await assertSucceeds(vol1Db.collection("deliveries").doc("del_1").collection("authorizedAddresses").doc("route").get());
  await assertSucceeds(
    vol1Db.collection("deliveries").doc("del_1").update({
      deliveryStatus: "PICKED_UP",
      pickedUpAt: pastDate(800),
      updatedAt: pastDate(800),
    })
  );
  await assertSucceeds(
    vol1Db.collection("deliveries").doc("del_1").update({
      deliveryStatus: "DELIVERED",
      deliveredAt: pastDate(600),
      deliveryProofNote: "Handed over with confirmation",
      updatedAt: pastDate(600),
    })
  );

  // NGO confirms receipt -> COMPLETED (terminal state locked)
  await assertSucceeds(
    ngoDb.collection("deliveries").doc("del_1").update({
      deliveryStatus: "COMPLETED",
      recipientConfirmed: true,
      completedAt: pastDate(300),
      updatedAt: pastDate(300),
    })
  );
  await assertFails(
    vol1Db.collection("deliveries").doc("del_1").update({
      deliveryStatus: "CANCELLED",
      updatedAt: pastDate(100),
    })
  );
});

test("Scenario E & F: Organization verification only by authorized admin; email spoofing blocked", async () => {
  const orgDb = testEnv.authenticatedContext(ORG_UID).firestore();
  const spoofAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  const realAdminDb = testEnv.authenticatedContext("real_admin_uid", {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const ts = pastDate(2000);

  // Org cannot self-verify on create
  await assertFails(
    orgDb.collection("organizations").doc("org_1").set({
      ownerId: ORG_UID,
      organizationName: "Hope Care Foundation",
      officialEmail: "contact@hopecare.org",
      contactNumber: "+918022334455",
      address: "100 Residency Road, Bengaluru",
      organizationType: "NGO",
      authorizedRepresentative: "Priya Nair",
      verificationStatus: "VERIFIED",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    orgDb.collection("organizations").doc("org_1").set({
      ownerId: ORG_UID,
      organizationName: "Hope Care Foundation",
      officialEmail: "contact@hopecare.org",
      contactNumber: "+918022334455",
      address: "100 Residency Road, Bengaluru",
      organizationType: "NGO",
      authorizedRepresentative: "Priya Nair",
      verificationStatus: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Unverified email spoof CANNOT verify org
  await assertFails(
    spoofAdminDb.collection("organizations").doc("org_1").update({
      verificationStatus: "VERIFIED",
      updatedAt: pastDate(500),
    })
  );

  // Real verified admin CAN verify org
  await assertSucceeds(
    realAdminDb.collection("organizations").doc("org_1").update({
      verificationStatus: "VERIFIED",
      updatedAt: pastDate(500),
    })
  );
});

test("Notifications & Completion: NGO can mark donor-sent notification read and finalize reserved quantity", async () => {
  const donorDb = testEnv.authenticatedContext(DONOR_UID).firestore();
  const ngoDb = testEnv.authenticatedContext(NGO_UID).firestore();
  await seedDonation(donorDb, "don_1");
  const ts = pastDate(1000);

  await assertSucceeds(
    donorDb.collection("notifications").doc("notif_1").set({
      recipientUserId: NGO_UID,
      senderId: DONOR_UID,
      title: "Delivery Approved",
      message: "Your request was approved.",
      relatedId: "req_1",
      type: "REQUEST_APPROVED",
      read: false,
      timestamp: ts,
    })
  );

  // NGO can mark notification from Donor as read, but cannot spoof sender or delete others' notifications
  await assertSucceeds(ngoDb.collection("notifications").doc("notif_1").update({ read: true }));
  await assertFails(
    ngoDb.collection("notifications").doc("notif_1").update({ title: "Tampered" })
  );

  // Simulate donor reserving 5 bags, then NGO completing receipt with lastCompletedRefId
  await assertSucceeds(
    donorDb.collection("donations").doc("don_1").update({
      quantityAvailable: 0,
      quantityReserved: 5,
      status: "RESERVED",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    ngoDb.collection("donations").doc("don_1").update({
      quantityReserved: 0,
      status: "COMPLETED",
      lastCompletedRefId: "del_1",
      updatedAt: pastDate(200),
    })
  );
});
