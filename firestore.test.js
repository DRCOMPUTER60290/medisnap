const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const USER_UID = "patient_user_1";
const ADMIN_UID = "admin_user_drcomp";
const ADMIN_EMAIL = "drcomputer60290@gmail.com";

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

function adminContextVerified() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

function adminContextUnverifiedSpoof() {
  return testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  });
}

function sampleAlertPayload(ts) {
  return {
    sourceId: "ansm_fr",
    sourceName: "ANSM",
    sourceType: "ANSM",
    sourceUrl: "https://ansm.sante.fr/informations-de-securite/rappel-test",
    sourceDocumentId: "doc_ansm_2026_001",
    sourcePublicationDate: 1770000000000,
    sourceUpdateDate: 1770000000000,
    fetchedAt: 1770000100000,
    title: "Rappel de lot : Paracétamol 1000 mg comprimés",
    originalTitle: "Rappel de lot Paracétamol 1000 mg",
    summary: "L'ANSM procède au rappel du lot LOT2026A par mesure de précaution.",
    evidenceReferences: ["https://ansm.sante.fr/informations-de-securite/rappel-test"],
    category: "OFFICIAL_RECALL",
    priority: "CRITICAL",
    regulatoryStatus: "OFFICIAL_DECISION",
    medicationNames: ["Doliprane", "Paracétamol"],
    activeIngredients: ["Paracétamol"],
    substanceIds: ["sub_paracetamol"],
    cisCodes: ["60234100"],
    cip13Codes: ["3400935955838"],
    strengths: ["1000 mg"],
    pharmaceuticalForms: ["Comprimé"],
    administrationRoutes: ["Orale"],
    affectedBatchNumbers: ["LOT2026A"],
    affectedExpiryDates: ["2027-12"],
    affectedPopulations: ["Adulte"],
    reportedRisks: "Défaut qualité conditionnement",
    officialInstructions: "Vérifiez le numéro de lot sur la boîte et rapportez-la en pharmacie.",
    geographicScope: "France",
    verificationStatus: "OFFICIAL_VERIFIED",
    contentHash: "hash_ansm_001_sha256",
    revisionNumber: 1,
    isActive: true,
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated user: denied across public and admin collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("vigilance_alerts").where("isActive", "==", true).get());
  await assertFails(unauthDb.collection("vigilance_sources").where("enabled", "==", true).get());
  await assertFails(unauthDb.collection("vigilance_review_queue").get());
  await assertFails(unauthDb.collection("drug_reference").where("isActive", "==", true).get());
});

test("Email spoofing test: unverified admin email is rejected for admin writes and reads", async () => {
  const spoofDb = adminContextUnverifiedSpoof().firestore();
  const ts = new Date(Date.now() - 2000);
  await assertFails(
    spoofDb.collection("vigilance_alerts").doc("alert_spoof_1").set(sampleAlertPayload(ts))
  );
  await assertFails(spoofDb.collection("vigilance_review_queue").get());
  await assertFails(spoofDb.collection("vigilance_configuration").get());
});

test("Standard signed-in user: filtered queries succeed, unfiltered queries and writes fail", async () => {
  const pastTs = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("vigilance_alerts").doc("alert_active").set(sampleAlertPayload(pastTs));
    await db.collection("vigilance_alerts").doc("alert_inactive").set({
      ...sampleAlertPayload(pastTs),
      isActive: false,
      contentHash: "hash_inactive",
    });
    await db.collection("vigilance_sources").doc("ansm_fr").set({
      name: "ANSM",
      sourceType: "ANSM",
      officialUrl: "https://ansm.sante.fr",
      enabled: true,
      frequencyHours: 1,
      status: "HEALTHY",
      consecutiveFailures: 0,
      createdAt: pastTs,
      updatedAt: pastTs,
    });
    await db.collection("vigilance_sync_status").doc("global").set({
      scope: "public",
      lastRunAtMs: 1770000000000,
      status: "OK",
      sourcesHealthy: 6,
      sourcesDegraded: 0,
      activeAlertCount: 1,
      createdAt: pastTs,
      updatedAt: pastTs,
    });
    await db.collection("drug_reference").doc("60234100").set({
      cisCode: "60234100",
      commercialName: "Doliprane 1000 mg",
      activeIngredient: "Paracétamol",
      substanceIds: ["sub_paracetamol"],
      pharmaceuticalForm: "Comprimé",
      administrationRoute: "Orale",
      isActive: true,
      createdAt: pastTs,
      updatedAt: pastTs,
    });
  });

  const userDb = testEnv.authenticatedContext(USER_UID).firestore();

  // Filtered queries aligned with rules succeed
  await assertSucceeds(userDb.collection("vigilance_alerts").where("isActive", "==", true).get());
  await assertSucceeds(userDb.collection("vigilance_sources").where("enabled", "==", true).get());
  await assertSucceeds(userDb.collection("vigilance_sync_status").where("scope", "==", "public").get());
  await assertSucceeds(userDb.collection("drug_reference").where("isActive", "==", true).get());
  await assertSucceeds(userDb.collection("vigilance_alerts").doc("alert_active").get());

  // Inactive document and unfiltered list queries fail
  await assertFails(userDb.collection("vigilance_alerts").doc("alert_inactive").get());
  await assertFails(userDb.collection("vigilance_alerts").get());
  await assertFails(userDb.collection("vigilance_sources").get());

  // Admin-only collections fail for regular users
  await assertFails(userDb.collection("vigilance_review_queue").get());
  await assertFails(userDb.collection("vigilance_sync_logs").get());
  await assertFails(userDb.collection("vigilance_documents").get());
  await assertFails(userDb.collection("vigilance_configuration").get());

  // Privilege escalation & public data writes fail for regular users
  await assertFails(
    userDb.collection("admins").doc(USER_UID).set({
      uid: USER_UID,
      role: "ADMIN",
      createdAt: pastTs,
    })
  );
  await assertFails(
    userDb.collection("vigilance_alerts").doc("alert_user_write").set(sampleAlertPayload(pastTs))
  );
});

test("Verified admin: create, partial update, review queue, and validation boundaries", async () => {
  const adminDb = adminContextVerified().firestore();
  const pastTs = new Date(Date.now() - 5000);

  // Valid alert creation
  await assertSucceeds(
    adminDb.collection("vigilance_alerts").doc("alert_001").set(sampleAlertPayload(pastTs))
  );

  // Valid partial update preserving createdAt
  await assertSucceeds(
    adminDb.collection("vigilance_alerts").doc("alert_001").update({
      verificationStatus: "HUMAN_REVIEWED",
      reviewedBy: ADMIN_EMAIL,
      reviewedAtMs: Date.now(),
      revisionNumber: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Tampered future timestamp rejected
  await assertFails(
    adminDb.collection("vigilance_alerts").doc("alert_future").set(
      sampleAlertPayload(new Date(Date.now() + 120000))
    )
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    adminDb.collection("vigilance_alerts").doc("alert_001").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Ghost field rejected (Shadow Update Test)
  await assertFails(
    adminDb.collection("vigilance_alerts").doc("alert_001").update({
      ghostPrivilege: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Review queue CRUD
  await assertSucceeds(
    adminDb.collection("vigilance_review_queue").doc("rev_001").set({
      alertId: "alert_001",
      sourceId: "pubmed_ncbi",
      title: "Signal pharmacovigilance à valider",
      summary: "Extraction Gemini nécessitant validation humaine.",
      category: "PHARMACOVIGILANCE_SIGNAL",
      priority: "WARNING",
      cisCodes: ["60234100"],
      cip13Codes: [],
      activeIngredients: ["Paracétamol"],
      status: "PENDING_REVIEW",
      reason: "Signal issu de littérature scientifique",
      createdAt: pastTs,
      updatedAt: pastTs,
    })
  );

  await assertSucceeds(
    adminDb.collection("vigilance_review_queue").doc("rev_001").update({
      status: "APPROVED",
      reviewedBy: ADMIN_EMAIL,
      reviewNote: "Confirmé par revue clinique",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Source update
  await assertSucceeds(
    adminDb.collection("vigilance_sources").doc("prescrire_fr").set({
      name: "Revue Prescrire",
      sourceType: "PRESCRIRE",
      officialUrl: "https://www.prescrire.org/portals/0/Pdf/Bilan/Pour_mieux-soigner_des_medicaments_a_ecarter__bilan_2026.pdf",
      enabled: true,
      frequencyHours: 24,
      status: "HEALTHY",
      consecutiveFailures: 0,
      createdAt: pastTs,
      updatedAt: pastTs,
    })
  );

  await assertSucceeds(
    adminDb.collection("vigilance_sources").doc("prescrire_fr").update({
      frequencyHours: 12,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
