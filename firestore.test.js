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

test("Unauthenticated user cannot read or write wallpapers, favorites, or settings", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("wallpapers").where("visibility", "==", "public").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("favorites").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("settings").doc("preferences").get());
  await assertFails(
    unauthDb.collection("wallpapers").doc("wall_1").set({
      uploaderId: ALICE_UID,
      title: "Rogue Wall",
      artist: "Anon",
      category: "Abstract",
      imageUrl: "https://example.com/wall.jpg",
      paletteHex: "#10141B",
      resolution: "2160 x 3840",
      aspectRatio: 0.5625,
      visibility: "public",
      trending: true,
      downloadsCount: 0,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Wallpapers: valid owner create, partial update, public query, and negative bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Public wallpaper created by Alice (NO @DocumentId id field)
  await assertSucceeds(
    aliceDb.collection("wallpapers").doc("wall_public_1").set({
      uploaderId: ALICE_UID,
      title: "Solaris Glass",
      artist: "Studio Prism",
      category: "Abstract",
      imageUrl: "https://images.unsplash.com/photo-1618005182384-a83a8bd57fbe?w=1440",
      paletteHex: "#E88D67",
      resolution: "2160 x 3840",
      aspectRatio: 0.5625,
      visibility: "public",
      trending: true,
      downloadsCount: 42,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Private wallpaper created by Bob
  await assertSucceeds(
    bobDb.collection("wallpapers").doc("wall_private_bob").set({
      uploaderId: BOB_UID,
      title: "Bob Private",
      artist: "Bob",
      category: "Minimal",
      imageUrl: "https://example.com/bob.jpg",
      paletteHex: "#222222",
      resolution: "1440 x 3200",
      aspectRatio: 0.5625,
      visibility: "private",
      trending: false,
      downloadsCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Filtered query matching Kotlin repository succeeds
  await assertSucceeds(aliceDb.collection("wallpapers").where("visibility", "==", "public").get());
  await assertSucceeds(aliceDb.collection("wallpapers").where("uploaderId", "==", ALICE_UID).get());

  // Unfiltered query on wallpapers fails because private docs exist/visibility is enforced
  await assertFails(aliceDb.collection("wallpapers").get());

  // Cross-user read of Bob's private wallpaper fails
  await assertFails(aliceDb.collection("wallpapers").doc("wall_private_bob").get());

  // Cross-user update of Alice's public wallpaper fails
  await assertFails(
    bobDb.collection("wallpapers").doc("wall_public_1").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice partial update succeeds
  await assertSucceeds(
    aliceDb.collection("wallpapers").doc("wall_public_1").update({
      title: "Solaris Glass II",
      trending: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field / @DocumentId id injection / future timestamp / invalid category
  await assertFails(
    aliceDb.collection("wallpapers").doc("wall_bad_id").set({
      id: "wall_bad_id",
      uploaderId: ALICE_UID,
      title: "Bad",
      artist: "Alice",
      category: "Abstract",
      imageUrl: "https://example.com/a.jpg",
      paletteHex: "#111111",
      resolution: "2160 x 3840",
      aspectRatio: 0.5625,
      visibility: "public",
      trending: false,
      downloadsCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(
    aliceDb.collection("wallpapers").doc("wall_public_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    aliceDb.collection("wallpapers").doc("wall_bad_cat").set({
      uploaderId: ALICE_UID,
      title: "Bad Category",
      artist: "Alice",
      category: "InvalidCategory",
      imageUrl: "https://example.com/a.jpg",
      paletteHex: "#111111",
      resolution: "2160 x 3840",
      aspectRatio: 0.5625,
      visibility: "public",
      trending: false,
      downloadsCount: 0,
      createdAt: created,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("User favorites and settings: owner isolation, empty list, and schema checks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Empty collection list succeeds for owner
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("favorites").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("favorites").get());

  // Create favorite
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorites").doc("aurora_fjord").set({
      wallpaperId: "aurora_fjord",
      title: "Aurora Fjord",
      artist: "Lumina Studio",
      category: "Nature",
      imageUrl: "",
      drawableKey: "img_wall_aurora_1796581939544",
      paletteHex: "#2AD39B",
      resolution: "2160 x 3840",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user favorite read/write fails
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("favorites").doc("aurora_fjord").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("favorites").doc("aurora_fjord").delete());

  // Preferences create & update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("preferences").set({
      themeMode: "DARK",
      autoRotateEnabled: true,
      autoRotateHours: 12,
      trendingAlertsEnabled: true,
      featuredWallpaperId: "aurora_fjord",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("preferences").update({
      themeMode: "SYSTEM",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field or cross-user read on settings
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("settings").doc("preferences").get());
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("preferences").update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
