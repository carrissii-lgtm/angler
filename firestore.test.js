const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_angler_1";
const BOB_UID = "bob_angler_2";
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

function buildCatchPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    speciesName: "Largemouth Bass",
    weightLbs: 4.5,
    lengthIn: 19.5,
    locationName: "Clearwater North Cove",
    latitude: 38.9421,
    longitude: -120.0412,
    mapChartId: "clearwater_reservoir",
    relX: 0.35,
    relY: 0.42,
    rod: "7'2\" Med-Heavy Baitcaster",
    reel: "7.3:1 Low Profile",
    line: "15lb Fluorocarbon",
    lure: "Green Pumpkin Jig",
    deepWater: false,
    depthFt: 8,
    hasSeaweed: true,
    waterTempF: 68.5,
    waterClarity: "Stained",
    structureType: "Weed Bed",
    weatherCondition: "Partly Cloudy",
    airTempF: 72.0,
    windSpeedMph: 6.5,
    windDirection: "SW",
    pressureInHg: 30.08,
    pressureTrend: "Falling",
    moonPhase: "Waxing Gibbous",
    notes: "Hit right at weedline drop-off.",
    sharedToCommunity: true,
    caughtAtMillis: Date.now() - 5000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("catches").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("catches").doc("c1").set(buildCatchPayload(ALICE_UID))
  );
  await assertFails(unauthDb.collection("community_catches").where("visibility", "==", "public").get());
});

test("Owner can create, partial-update, list, and delete personal catch logs; ghost fields and cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const catchRef = aliceDb.collection("users").doc(ALICE_UID).collection("catches").doc("catch_1");
  await assertSucceeds(catchRef.set(buildCatchPayload(ALICE_UID)));

  // Empty & populated subcollection list works without existing() errors
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("catches").get());

  // Partial update preserving createdAt succeeds
  await assertSucceeds(
    catchRef.update({
      lure: "Black/Blue Swim Jig",
      notes: "Updated lure after dusk.",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost `id` field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("catches").doc("catch_bad").set(
      buildCatchPayload(ALICE_UID, { id: "catch_bad" })
    )
  );

  // Reject immutable createdAt overwrite
  await assertFails(
    catchRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("catches").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("catches").doc("catch_1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("catches").doc("catch_1").delete()
  );
});

test("Owner can manage waypoints (FISHED, WANT_TO_FISH, STRUCTURE), tackle, and guide trips", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("waypoints").doc("wp_1").set({
      userId: ALICE_UID,
      mapChartId: "clearwater_reservoir",
      name: "Granite Hump",
      waypointKind: "WANT_TO_FISH",
      structureType: "Rocky Reef",
      bottomComposition: "Rock & Gravel",
      depthFt: 24,
      deepWater: true,
      hasSeaweed: false,
      relX: 0.55,
      relY: 0.48,
      latitude: 38.9354,
      longitude: -120.0295,
      notes: "Target deep smallmouth next trip.",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("waypoints").doc("wp_1").update({
      waypointKind: "FISHED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tackle").doc("t_1").set({
      userId: ALICE_UID,
      name: "Chartreuse Spinnerbait",
      category: "Spinnerbait",
      colorPattern: "Chartreuse / White",
      weightOz: "3/8 oz",
      targetDepth: "SHALLOW",
      weedless: true,
      clarityMatch: "STAINED",
      quantity: 2,
      notes: "Great around submerged grass.",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("guide_trips").doc("g_1").set({
      userId: ALICE_UID,
      captainOrOutfitter: "Capt. Riley - Sierra Bass Guides",
      region: "Lake Tahoe / Clearwater",
      targetSpecies: "Smallmouth Bass",
      tripDateLabel: "2026-06-14",
      rating: 5,
      notes: "Learned deep dropshot sonar reads.",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Community catches: visibility filter enforced, optional photoBase64 validated, author create/delete, and any signed-in angler can like", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  const basePost = {
    authorId: ALICE_UID,
    anglerName: "Alice M.",
    visibility: "public",
    speciesName: "Smallmouth Bass",
    weightLbs: 4.1,
    lengthIn: 18.5,
    regionLabel: "Clearwater Basin (Fuzzed)",
    mapChartId: "clearwater_reservoir",
    relX: 0.52,
    relY: 0.44,
    fuzzedLat: 38.94,
    fuzzedLon: -120.03,
    coordinateFuzzed: true,
    verifiedCatch: false,
    rod: "7'0\" Med-Light",
    reel: "2500 Spin",
    line: "8lb Fluoro",
    lure: "Ned Rig",
    deepWater: true,
    hasSeaweed: false,
    weatherSummary: "61F • Rising 30.15 inHg",
    notes: "Holding off deep rocky reef.",
    caughtAtMillis: Date.now() - 3000,
    likesCount: 0,
    likedBy: [],
    createdAt: now,
    updatedAt: now,
  };

  // Post without photoBase64 succeeds
  await assertSucceeds(
    aliceDb.collection("community_catches").doc("post_1").set(basePost)
  );

  // Self-minted verifiedCatch == true fails
  await assertFails(
    aliceDb.collection("community_catches").doc("post_spoof_verified").set({
      ...basePost,
      verifiedCatch: true,
    })
  );

  // Post with EXIF-scrubbed photoBase64 thumbnail (<= 200,000 chars) succeeds
  await assertSucceeds(
    aliceDb.collection("community_catches").doc("post_with_photo").set({
      ...basePost,
      photoBase64: "/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAgGBgcGBQgHBwcJCQgKDBQNDAsLDBkSEw8UHRofHh0aHBwgJC4nICIsIxwcKDcpLDAxNDQ0Hyc5PTgyPC4zNDL/2Q==",
    })
  );

  // Oversized photoBase64 (> 200,000 chars) fails
  await assertFails(
    aliceDb.collection("community_catches").doc("post_oversized_photo").set({
      ...basePost,
      photoBase64: "A".repeat(200001),
    })
  );

  // Filtered public query succeeds; unfiltered query fails
  await assertSucceeds(
    bobDb.collection("community_catches").where("visibility", "==", "public").get()
  );
  await assertFails(bobDb.collection("community_catches").get());

  // Bob can like Alice's posts (both without and with photoBase64)
  await assertSucceeds(
    bobDb.collection("community_catches").doc("post_1").update({
      likesCount: 1,
      likedBy: [BOB_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    bobDb.collection("community_catches").doc("post_with_photo").update({
      likesCount: 1,
      likedBy: [BOB_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Post-hoc photoBase64 mutation fails even for author
  await assertFails(
    aliceDb.collection("community_catches").doc("post_with_photo").update({
      photoBase64: "swapped_after_likes",
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Bob cannot hijack or delete Alice's post
  await assertFails(
    bobDb.collection("community_catches").doc("post_1").update({
      notes: "Hijacked",
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(bobDb.collection("community_catches").doc("post_1").delete());

  // Alice can delete her own posts
  await assertSucceeds(aliceDb.collection("community_catches").doc("post_1").delete());
  await assertSucceeds(aliceDb.collection("community_catches").doc("post_with_photo").delete());
});
