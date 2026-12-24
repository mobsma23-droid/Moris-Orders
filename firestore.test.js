const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const SELLER_A = "seller_a_123";
const SELLER_B = "seller_b_456";
const CUSTOMER_1 = "cust_1_789";
const SHOP_A = "shop_a_001";
const SHOP_B = "shop_b_002";
const CODE_A = "GLOW-4821";
const CODE_B = "CHIC-9012";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

async function seedShop(shopId, ownerUid, code, shopName) {
  const ts = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("shops").doc(shopId).set({
      ownerUid,
      shopName,
      referenceCode: code,
      sellerPhone: "5712 3456",
      juiceNumber: "5712 3456",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("shopCodes").doc(code).set({
      shopId,
      ownerUid,
      shopName,
      createdAt: ts,
    });
    await db.collection("shops").doc(shopId).collection("settings").doc("profile").set({
      ownerUid,
      shopName,
      sellerPhone: "5712 3456",
      juiceNumber: "5712 3456",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(ownerUid).set({
      role: "SELLER",
      displayName: shopName,
      ownedShopId: shopId,
      followedShopIds: [],
      activeShopId: shopId,
      createdAt: ts,
      updatedAt: ts,
    });
  });
}

function validOrder(shopId, ownerUid, customerUid = "", overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    shopId,
    ownerUid,
    customerUid,
    customerName: "Priya Ramgoolam",
    phone: "5712 3456",
    address: "Royal Road, near Winners",
    area: "Quatre Bornes",
    items: "2x Linen Dress (M)",
    amountRs: 1800,
    amountPaidRs: 0,
    status: "NEW",
    paymentMethod: "COD",
    source: customerUid ? "CATALOGUE" : "WHATSAPP",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

test("Unauthenticated users are denied everywhere", async () => {
  await seedShop(SHOP_A, SELLER_A, CODE_A, "Island Glow");
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("shopCodes").doc(CODE_A).get());
  await assertFails(db.collection("shops").doc(SHOP_A).get());
  await assertFails(db.collection("shops").doc(SHOP_A).collection("items").get());
  await assertFails(db.collection("shops").doc(SHOP_A).collection("orders").get());
  await assertFails(db.collection("shops").doc(SHOP_A).collection("customers").get());
});

test("Seller creates shop, code, settings, and user doc in atomic batch", async () => {
  const sellerDb = testEnv.authenticatedContext(SELLER_A).firestore();
  const ts = new Date(Date.now() - 5000);
  const batch = sellerDb.batch();
  batch.set(sellerDb.collection("shops").doc(SHOP_A), {
    ownerUid: SELLER_A,
    shopName: "Island Glow",
    referenceCode: CODE_A,
    sellerPhone: "5712 3456",
    juiceNumber: "5712 3456",
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(sellerDb.collection("shopCodes").doc(CODE_A), {
    shopId: SHOP_A,
    ownerUid: SELLER_A,
    shopName: "Island Glow",
    createdAt: ts,
  });
  batch.set(sellerDb.collection("shops").doc(SHOP_A).collection("settings").doc("profile"), {
    ownerUid: SELLER_A,
    shopName: "Island Glow",
    sellerPhone: "5712 3456",
    juiceNumber: "5712 3456",
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(sellerDb.collection("users").doc(SELLER_A), {
    role: "SELLER",
    displayName: "Alice",
    ownedShopId: SHOP_A,
    followedShopIds: [],
    activeShopId: SHOP_A,
    createdAt: ts,
    updatedAt: ts,
  });
  await assertSucceeds(batch.commit());
});

test("Strict seller-to-seller isolation across shops, customers, items, orders, and settings", async () => {
  await seedShop(SHOP_A, SELLER_A, CODE_A, "Island Glow");
  await seedShop(SHOP_B, SELLER_B, CODE_B, "Chic Moris");

  const dbA = testEnv.authenticatedContext(SELLER_A).firestore();
  const ts = new Date(Date.now() - 3000);

  await assertSucceeds(
    dbA.collection("shops").doc(SHOP_A).collection("items").doc("item_1").set({
      ownerUid: SELLER_A,
      name: "Linen Dress",
      description: "Summer cotton linen",
      priceRs: 900,
      category: "Clothing",
      inStock: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    dbA.collection("shops").doc(SHOP_A).collection("orders").doc("ord_1").set(validOrder(SHOP_A, SELLER_A))
  );
  await assertSucceeds(
    dbA.collection("shops").doc(SHOP_A).collection("orders").where("ownerUid", "==", SELLER_A).get()
  );
  await assertSucceeds(dbA.collection("shops").doc(SHOP_A).collection("customers").get());

  // Seller B CANNOT access Seller A's data or scrape shopCodes
  const dbB = testEnv.authenticatedContext(SELLER_B).firestore();
  await assertFails(dbB.collection("shops").doc(SHOP_A).get());
  await assertFails(dbB.collection("shops").doc(SHOP_A).collection("items").get());
  await assertFails(dbB.collection("shops").doc(SHOP_A).collection("customers").get());
  await assertFails(
    dbB.collection("shops").doc(SHOP_A).collection("orders").where("ownerUid", "==", SELLER_A).get()
  );
  await assertFails(
    dbB.collection("shops").doc(SHOP_A).collection("settings").doc("profile").get()
  );
  await assertFails(dbB.collection("shopCodes").get());
});

test("Customer registers via referenceCode in customers/, reads items, orders, cannot access settings or others, and loses access when removed", async () => {
  await seedShop(SHOP_A, SELLER_A, CODE_A, "Island Glow");
  await seedShop(SHOP_B, SELLER_B, CODE_B, "Chic Moris");
  const ts = new Date(Date.now() - 4000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("shops").doc(SHOP_A).collection("items").doc("item_1").set({
      ownerUid: SELLER_A,
      name: "Beach Tote",
      priceRs: 650,
      category: "Bags",
      inStock: true,
      createdAt: ts,
      updatedAt: ts,
    });
    await adminDb.collection("shops").doc(SHOP_A).collection("orders").doc("other_order").set(
      validOrder(SHOP_A, SELLER_A, "other_customer_uid")
    );
  });

  const custDb = testEnv.authenticatedContext(CUSTOMER_1).firestore();

  // Before joining: blocked from reading shop/items or placing order
  await assertFails(custDb.collection("shops").doc(SHOP_A).get());
  await assertFails(custDb.collection("shops").doc(SHOP_A).collection("items").get());
  await assertFails(
    custDb.collection("shops").doc(SHOP_A).collection("orders").doc("c_ord_early").set(
      validOrder(SHOP_A, SELLER_A, CUSTOMER_1)
    )
  );

  // Supplying WRONG referenceCode (Shop B's code) to join Shop A is DENIED
  await assertFails(
    custDb.collection("shops").doc(SHOP_A).collection("customers").doc(CUSTOMER_1).set({
      customerUid: CUSTOMER_1,
      displayName: "Priya",
      referenceCode: CODE_B,
      joinedAt: ts,
    })
  );

  // Customer validates Shop A code via exact get & registers atomically in customers/ + users/
  await assertSucceeds(custDb.collection("shopCodes").doc(CODE_A).get());
  const joinBatch = custDb.batch();
  joinBatch.set(custDb.collection("shops").doc(SHOP_A).collection("customers").doc(CUSTOMER_1), {
    customerUid: CUSTOMER_1,
    displayName: "Priya",
    referenceCode: CODE_A,
    joinedAt: ts,
  });
  joinBatch.set(custDb.collection("users").doc(CUSTOMER_1), {
    role: "CUSTOMER",
    displayName: "Priya",
    followedShopIds: [SHOP_A],
    activeShopId: SHOP_A,
    createdAt: ts,
    updatedAt: ts,
  });
  await assertSucceeds(joinBatch.commit());

  // Joined customer CAN read shop info (with public Juice/phone) and catalogue items
  await assertSucceeds(custDb.collection("shops").doc(SHOP_A).get());
  await assertSucceeds(custDb.collection("shops").doc(SHOP_A).collection("items").get());

  // Joined customer CANNOT read private seller settings or list other customers
  await assertFails(custDb.collection("shops").doc(SHOP_A).collection("settings").doc("profile").get());
  await assertFails(custDb.collection("shops").doc(SHOP_A).collection("customers").get());

  // Customer CANNOT modify items
  await assertFails(
    custDb.collection("shops").doc(SHOP_A).collection("items").doc("item_1").update({
      priceRs: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Customer CAN create own NEW unpaid CATALOGUE order and list ONLY own orders
  await assertSucceeds(
    custDb.collection("shops").doc(SHOP_A).collection("orders").doc("c_ord_1").set(
      validOrder(SHOP_A, SELLER_A, CUSTOMER_1)
    )
  );
  await assertSucceeds(
    custDb.collection("shops").doc(SHOP_A).collection("orders").where("customerUid", "==", CUSTOMER_1).get()
  );

  // Customer CANNOT spoof paid status, read other customer's order, or update own order
  await assertFails(
    custDb.collection("shops").doc(SHOP_A).collection("orders").doc("c_ord_cheat").set(
      validOrder(SHOP_A, SELLER_A, CUSTOMER_1, { status: "PAID", amountPaidRs: 1800 })
    )
  );
  await assertFails(custDb.collection("shops").doc(SHOP_A).collection("orders").doc("other_order").get());
  await assertFails(
    custDb.collection("shops").doc(SHOP_A).collection("orders").doc("c_ord_1").update({
      status: "PAID",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Seller removes customer -> instant loss of access to shop items & orders!
  const sellerDb = testEnv.authenticatedContext(SELLER_A).firestore();
  await assertSucceeds(
    sellerDb.collection("shops").doc(SHOP_A).collection("customers").doc(CUSTOMER_1).delete()
  );
  await assertFails(custDb.collection("shops").doc(SHOP_A).collection("items").get());
  await assertFails(
    custDb.collection("shops").doc(SHOP_A).collection("orders").where("customerUid", "==", CUSTOMER_1).get()
  );
});

test("NotificationImports are strictly isolated to shop ownerUid", async () => {
  await seedShop(SHOP_A, SELLER_A, CODE_A, "Island Glow");
  await seedShop(SHOP_B, SELLER_B, CODE_B, "Chic Moris");
  const ts = new Date(Date.now() - 2000);

  const validImport = {
    shopId: SHOP_A,
    ownerUid: SELLER_A,
    sourcePackage: "com.whatsapp",
    dedupHash: "wa_0123456789abcdef0123456789abcdef",
    senderName: "Priya R.",
    rawMessage: "Hi order 2x linen dress Rs 1800 Curepipe 57123456",
    parsedPhone: "57123456",
    parsedArea: "Curepipe",
    parsedItems: "2x linen dress",
    parsedAmountRs: 1800,
    orderSignalScore: 85,
    signalReasons: ["order", "Rs amount", "Curepipe", "Phone"],
    status: "DRAFT_REVIEW",
    source: "whatsapp_notification",
    receivedAtMillis: Date.now() - 5000,
    createdAt: ts,
    updatedAt: ts,
  };

  const sellerADb = testEnv.authenticatedContext(SELLER_A).firestore();
  const sellerBDb = testEnv.authenticatedContext(SELLER_B).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_1).firestore();
  const importRef = sellerADb.collection("shops").doc(SHOP_A).collection("notificationImports").doc(validImport.dedupHash);

  // Seller A can create, list, read, update, and delete own notificationImports
  await assertSucceeds(importRef.set(validImport));
  await assertSucceeds(sellerADb.collection("shops").doc(SHOP_A).collection("notificationImports").get());
  await assertSucceeds(importRef.update({ status: "APPROVED", updatedAt: new Date(Date.now() - 1000) }));

  // Seller A cannot spoof source or invalid status
  await assertFails(
    sellerADb.collection("shops").doc(SHOP_A).collection("notificationImports").doc("wa_bad_src_12345").set({
      ...validImport,
      dedupHash: "wa_bad_src_12345",
      source: "fake_source",
    })
  );

  // Seller B and Customer CANNOT read, list, create, update, or delete Seller A's notificationImports
  await assertFails(sellerBDb.collection("shops").doc(SHOP_A).collection("notificationImports").get());
  await assertFails(sellerBDb.collection("shops").doc(SHOP_A).collection("notificationImports").doc(validImport.dedupHash).get());
  await assertFails(
    sellerBDb.collection("shops").doc(SHOP_A).collection("notificationImports").doc("wa_attack_123456").set({
      ...validImport,
      dedupHash: "wa_attack_123456",
    })
  );
  await assertFails(custDb.collection("shops").doc(SHOP_A).collection("notificationImports").get());
  await assertFails(custDb.collection("shops").doc(SHOP_A).collection("notificationImports").doc(validImport.dedupHash).get());
});

