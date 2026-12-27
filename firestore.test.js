import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} from "@firebase/rules-unit-testing";

const PROJECT_ID = "gen-lang-client-0543446963";
const rules = fs.readFileSync("firestore.rules", "utf8");

let testEnv;

test.before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: "127.0.0.1",
      port: 8085,
    },
  });
});

test.after(async () => {
  if (testEnv) await testEnv.cleanup();
});

test.beforeEach(async () => {
  await testEnv.clearFirestore();
});

test("os_updates is readable publicly and rejects client writes", async () => {
  const anon = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(anon.collection("os_updates").doc("v140").get());
  await assertFails(
    anon.collection("os_updates").doc("v140").set({
      versionName: "Fake",
      versionCode: 999,
      channel: "stable",
      changelog: "Nope",
    })
  );
});

test("owner can create and read encrypted backup snapshot", async () => {
  const alice = testEnv.authenticatedContext("alice").firestore();
  const now = new Date(Date.now() - 1000);
  await assertSucceeds(
    alice.collection("users").doc("alice").collection("backups").doc("latest").set({
      userId: "alice",
      deviceName: "Pixel Tablet",
      appVersion: "1.4.0",
      payloadJson: "{\"notes\":[]}",
      itemCount: 3,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    alice.collection("users").doc("alice").collection("backups").doc("latest").get()
  );
});

test("cross-user and unauthenticated backup access denied", async () => {
  const alice = testEnv.authenticatedContext("alice").firestore();
  const bob = testEnv.authenticatedContext("bob").firestore();
  const anon = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await alice.collection("users").doc("alice").collection("backups").doc("latest").set({
    userId: "alice",
    deviceName: "iProda ARM64",
    appVersion: "1.4.0",
    payloadJson: "{\"notes\":[]}",
    itemCount: 1,
    createdAt: now,
    updatedAt: now,
  });

  await assertFails(
    bob.collection("users").doc("alice").collection("backups").doc("latest").get()
  );
  await assertFails(
    anon.collection("users").doc("alice").collection("backups").doc("latest").get()
  );
});

test("shadow field injection on backup create is denied", async () => {
  const alice = testEnv.authenticatedContext("alice").firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(
    alice.collection("users").doc("alice").collection("backups").doc("latest").set({
      userId: "alice",
      deviceName: "Tablet",
      appVersion: "1.4.0",
      payloadJson: "{}",
      itemCount: 0,
      isAdmin: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});
