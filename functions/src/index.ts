import { onSchedule } from "firebase-functions/v2/scheduler";
import { onCall, HttpsError } from "firebase-functions/v2/https";
import { defineSecret } from "firebase-functions/params";
import { initializeApp } from "firebase-admin/app";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";
import { ALL_SOURCE_ADAPTERS, VigilanceSourceAdapter } from "./sources/adapters";
import { analyzeDocumentWithGemini } from "./gemini/analyzer";
import {
  buildSnapshotPublicationPlan,
  calculateBackoffMinutes,
  checkQuotaAndCircuitBreaker,
} from "./core/vigilanceCore.mjs";

initializeApp();

const DATABASE_ID = "ai-studio-android-medisnap-0aa14cf1-b6a6-460b-b4fa-4724c4aec785";
const geminiApiKeySecret = defineSecret("GEMINI_API_KEY");

function getNamedDb() {
  return getFirestore(DATABASE_ID);
}

async function publishAtomicCatalogUpdate(
  db: ReturnType<typeof getNamedDb>,
  sourceId: string,
  nextAlerts: Array<Record<string, unknown>>,
  sourceUrl: string
): Promise<{ applied: boolean; reason?: string; diff?: { added: number; removed: number; scopeChanged: number } }> {
  const currentDocRef = db.collection("vigilance_documents").doc(`${sourceId}_snapshot_current`);
  const prevSnap = await currentDocRef.get();
  const prevSnapshot = prevSnap.exists ? (prevSnap.data() as { metadata?: { snapshotVersion?: string }; entries?: Array<Record<string, unknown>> }) : null;

  const plan = buildSnapshotPublicationPlan(prevSnapshot, nextAlerts, {
    sourceName: sourceId,
    sourceUrl,
    editionYear: 2026,
  });

  if (!plan.valid) {
    await db.collection("vigilance_sync_logs").add({
      sourceId,
      level: "ERROR",
      message: `Instantané rejeté avant publication (${plan.errors.join(", ")}) — dernière version valide conservée.`,
      createdAt: FieldValue.serverTimestamp(),
    });
    return { applied: false, reason: plan.errors.join(", ") };
  }

  const batch = db.batch();
  if (prevSnapshot?.metadata?.snapshotVersion) {
    const archiveRef = db.collection("vigilance_documents").doc(`${sourceId}_snapshot_${prevSnapshot.metadata.snapshotVersion}`);
    batch.set(archiveRef, {
      ...prevSnapshot,
      sourceId,
      sourceUrl,
      contentHash: String(prevSnapshot.metadata.snapshotVersion),
      geminiModelVersion: "snapshot-archive",
      extractionStatus: "PROCESSED",
      updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
  }

  batch.set(currentDocRef, {
    ...plan.snapshotDoc,
    sourceId,
    sourceUrl,
    contentHash: plan.snapshotDoc.metadata.snapshotVersion,
    geminiModelVersion: "snapshot-verified",
    extractionStatus: "PROCESSED",
    createdAt: prevSnap.exists ? prevSnap.get("createdAt") : FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  });

  for (const removedEntry of plan.diff.removed) {
    if (!removedEntry?.alertId) continue;
    const removedRef = db.collection("vigilance_alerts").doc(String(removedEntry.alertId));
    batch.set(removedRef, {
      isActive: false,
      prescrireStatusChange: String(removedEntry.prescrireStatusChange || "Retiré de l'édition (historique conservé)"),
      updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
  }

  await batch.commit();
  return {
    applied: true,
    diff: {
      added: plan.diff.added.length,
      removed: plan.diff.removed.length,
      scopeChanged: plan.diff.scopeChanged.length,
    },
  };
}

async function runCollectorCycle(adapters: VigilanceSourceAdapter[]): Promise<{
  processedSources: number;
  newAlerts: number;
  queuedForReview: number;
}> {
  const db = getNamedDb();
  const lockRef = db.collection("vigilance_configuration").doc("collector_lock");
  const cfgRef = db.collection("vigilance_configuration").doc("global");

  const acquired = await db.runTransaction(async (tx) => {
    const lockSnap = await tx.get(lockRef);
    const now = Date.now();
    if (lockSnap.exists) {
      const expiresAt = Number(lockSnap.get("expiresAtMs") || 0);
      if (expiresAt > now) {
        return false;
      }
    }
    tx.set(
      lockRef,
      {
        lockedAtMs: now,
        expiresAtMs: now + 10 * 60 * 1000,
      },
      { merge: true }
    );
    return true;
  });

  if (!acquired) {
    return { processedSources: 0, newAlerts: 0, queuedForReview: 0 };
  }

  let newAlerts = 0;
  let queuedForReview = 0;
  let healthyCount = 0;
  let degradedCount = 0;

  try {
    const cfgSnap = await cfgRef.get();
    const cfgData = cfgSnap.exists ? cfgSnap.data() : undefined;
    const apiKey = geminiApiKeySecret.value() || process.env.GEMINI_API_KEY;

    for (const adapter of adapters) {
      const sourceRef = db.collection("vigilance_sources").doc(adapter.config.sourceId);
      const sourceSnap = await sourceRef.get();
      const sourceData = sourceSnap.exists ? sourceSnap.data() : undefined;
      const enabled = sourceData?.enabled ?? adapter.config.enabled;

      if (!enabled) continue;

      const nextRetryAtMs = Number(sourceData?.nextRetryAtMs || 0);
      if (nextRetryAtMs > Date.now()) {
        degradedCount++;
        continue;
      }

      const startMs = Date.now();
      try {
        const result = await adapter.fetchUpdates({
          etag: sourceData?.etag,
          lastModified: sourceData?.lastModified,
        });

        await sourceRef.set(
          {
            name: adapter.config.name,
            sourceType: adapter.config.sourceType,
            officialUrl: adapter.config.officialUrl,
            enabled: true,
            frequencyHours: sourceData?.frequencyHours ?? adapter.config.frequencyHours,
            status: "HEALTHY",
            consecutiveFailures: 0,
            lastSuccessAtMs: Date.now(),
            etag: result.etag || sourceData?.etag || "",
            lastModified: result.lastModified || sourceData?.lastModified || "",
            createdAt: sourceData?.createdAt ?? FieldValue.serverTimestamp(),
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
        healthyCount++;

        if (result.notModified) continue;

        const preparedPrescrireAlerts: Array<Record<string, unknown>> = [];

        for (const rawDoc of result.documents) {
          const quotaCheck = checkQuotaAndCircuitBreaker(cfgData, 1200);
          const effectiveKey = quotaCheck.allowed ? apiKey : undefined;
          const outcome = await analyzeDocumentWithGemini(effectiveKey, rawDoc);

          if (outcome.injectionDetected) {
            await db.collection("vigilance_sync_logs").add({
              sourceId: adapter.config.sourceId,
              level: "ERROR",
              message: `Tentative d'injection de prompt bloquée sur ${rawDoc.sourceDocumentId}`,
              durationMs: Date.now() - startMs,
              createdAt: FieldValue.serverTimestamp(),
            });
            continue;
          }

          if (outcome.alert) {
            if (adapter.config.sourceType === "PRESCRIRE") {
              preparedPrescrireAlerts.push(outcome.alert as unknown as Record<string, unknown>);
            }

            const alertRef = db.collection("vigilance_alerts").doc(outcome.alert.alertId);
            const existingAlert = await alertRef.get();
            if (existingAlert.exists && existingAlert.get("contentHash") === outcome.alert.contentHash) {
              continue; // Déduplication
            }

            const revision = existingAlert.exists ? Number(existingAlert.get("revisionNumber") || 1) + 1 : 1;
            const alertPayload = {
              ...outcome.alert,
              revisionNumber: revision,
              createdAt: existingAlert.exists
                ? existingAlert.get("createdAt")
                : FieldValue.serverTimestamp(),
              updatedAt: FieldValue.serverTimestamp(),
            };
            delete (alertPayload as { alertId?: string }).alertId;

            await alertRef.set(alertPayload, { merge: true });

            if (outcome.requiresHumanReview) {
              await db.collection("vigilance_review_queue").doc(outcome.alert.alertId).set({
                alertId: outcome.alert.alertId,
                sourceId: outcome.alert.sourceId,
                title: outcome.alert.title,
                summary: outcome.alert.summary,
                category: outcome.alert.category,
                priority: outcome.alert.priority,
                cisCodes: outcome.alert.cisCodes,
                cip13Codes: outcome.alert.cip13Codes,
                activeIngredients: outcome.alert.activeIngredients,
                status: "PENDING_REVIEW",
                reason: outcome.errors.join(",") || "VALIDATION_CLINIQUE_REQUISE",
                createdAt: FieldValue.serverTimestamp(),
                updatedAt: FieldValue.serverTimestamp(),
              });
              queuedForReview++;
            } else {
              newAlerts++;
            }
          }
        }

        if (adapter.config.sourceType === "PRESCRIRE" && preparedPrescrireAlerts.length > 0) {
          await publishAtomicCatalogUpdate(
            db,
            adapter.config.sourceId,
            preparedPrescrireAlerts,
            adapter.config.officialUrl
          );
        }
      } catch (err) {
        degradedCount++;
        const failures = Number(sourceData?.consecutiveFailures || 0) + 1;
        const backoffMin = calculateBackoffMinutes(failures);
        const message = err instanceof Error ? err.message : String(err);

        await sourceRef.set(
          {
            name: adapter.config.name,
            sourceType: adapter.config.sourceType,
            officialUrl: adapter.config.officialUrl,
            enabled: true,
            frequencyHours: sourceData?.frequencyHours ?? adapter.config.frequencyHours,
            status: failures >= 3 ? "UNAVAILABLE" : "DEGRADED",
            consecutiveFailures: failures,
            lastErrorAtMs: Date.now(),
            lastErrorMessage: message.slice(0, 480),
            nextRetryAtMs: Date.now() + backoffMin * 60_000,
            createdAt: sourceData?.createdAt ?? FieldValue.serverTimestamp(),
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );

        await db.collection("vigilance_sync_logs").add({
          sourceId: adapter.config.sourceId,
          level: "ERROR",
          message: message.slice(0, 900),
          durationMs: Date.now() - startMs,
          createdAt: FieldValue.serverTimestamp(),
        });
      }
    }

    await db.collection("vigilance_sync_status").doc("global").set(
      {
        scope: "public",
        lastRunAtMs: Date.now(),
        status: degradedCount === 0 ? "OK" : healthyCount > 0 ? "DEGRADED" : "ERROR",
        sourcesHealthy: healthyCount,
        sourcesDegraded: degradedCount,
        activeAlertCount: newAlerts,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    if (newAlerts > 0) {
      // Signal FCM générique sans aucune donnée personnelle
      await getMessaging().send({
        topic: "medisnap_vigilance_public",
        data: {
          type: "VIGILANCE_SYNC",
          newAlertsCount: String(newAlerts),
          timestampMs: String(Date.now()),
        },
      });
    }

    return { processedSources: healthyCount + degradedCount, newAlerts, queuedForReview };
  } finally {
    await lockRef.set({ expiresAtMs: 0 }, { merge: true });
  }
}

export const collectAnsmHourly = onSchedule(
  { schedule: "every 60 minutes", region: "europe-west1", secrets: [geminiApiKeySecret] },
  async () => {
    await runCollectorCycle(ALL_SOURCE_ADAPTERS.filter((a) => a.config.sourceType === "ANSM"));
  }
);

export const collectEmaEvery6Hours = onSchedule(
  { schedule: "every 6 hours", region: "europe-west1", secrets: [geminiApiKeySecret] },
  async () => {
    await runCollectorCycle(ALL_SOURCE_ADAPTERS.filter((a) => a.config.sourceType === "EMA"));
  }
);

export const collectDailySources = onSchedule(
  { schedule: "every 24 hours", region: "europe-west1", secrets: [geminiApiKeySecret] },
  async () => {
    await runCollectorCycle(
      ALL_SOURCE_ADAPTERS.filter((a) =>
        ["PRESCRIRE", "BDPM", "HAS", "DATAGOUV", "VIDAL"].includes(a.config.sourceType)
      )
    );
  }
);

export const collectPubMedWeekly = onSchedule(
  { schedule: "every sunday 03:00", region: "europe-west1", secrets: [geminiApiKeySecret] },
  async () => {
    await runCollectorCycle(ALL_SOURCE_ADAPTERS.filter((a) => a.config.sourceType === "PUBMED"));
  }
);

export const triggerManualVigilanceCheck = onCall(
  { region: "europe-west1", secrets: [geminiApiKeySecret] },
  async (request) => {
    if (!request.auth || !request.auth.token.email_verified) {
      throw new HttpsError("permission-denied", "Authentification administrateur requise.");
    }
    const db = getNamedDb();
    const adminDoc = await db.collection("admins").doc(request.auth.uid).get();
    const isAdminEmail = request.auth.token.email === "drcomputer60290@gmail.com";
    if (!adminDoc.exists && !isAdminEmail) {
      throw new HttpsError("permission-denied", "Droits administrateur requis.");
    }
    return await runCollectorCycle(ALL_SOURCE_ADAPTERS);
  }
);

export const rollbackPrescrireCatalogSnapshot = onCall(
  { region: "europe-west1" },
  async (request) => {
    if (!request.auth || !request.auth.token.email_verified) {
      throw new HttpsError("permission-denied", "Authentification administrateur requise.");
    }
    const db = getNamedDb();
    const adminDoc = await db.collection("admins").doc(request.auth.uid).get();
    const isAdminEmail = request.auth.token.email === "drcomputer60290@gmail.com";
    if (!adminDoc.exists && !isAdminEmail) {
      throw new HttpsError("permission-denied", "Droits administrateur requis.");
    }

    const targetVersion = String(request.data?.targetVersion || "").trim();
    if (!targetVersion) {
      throw new HttpsError("invalid-argument", "targetVersion est obligatoire.");
    }

    const archiveRef = db.collection("vigilance_documents").doc(`prescrire_fr_snapshot_${targetVersion}`);
    const archiveSnap = await archiveRef.get();
    if (!archiveSnap.exists) {
      throw new HttpsError("not-found", `Instantané archivé introuvable : ${targetVersion}`);
    }

    const data = archiveSnap.data() as { entries?: Array<Record<string, unknown>>; metadata?: Record<string, unknown> };
    const entries = Array.isArray(data?.entries) ? data.entries : [];
    const currentRef = db.collection("vigilance_documents").doc("prescrire_fr_snapshot_current");
    const batch = db.batch();
    batch.set(currentRef, {
      ...data,
      updatedAt: FieldValue.serverTimestamp(),
    });
    for (const entry of entries) {
      if (!entry?.alertId) continue;
      batch.set(db.collection("vigilance_alerts").doc(String(entry.alertId)), {
        ...entry,
        isActive: entry.isActive !== false,
        updatedAt: FieldValue.serverTimestamp(),
      }, { merge: true });
    }
    await batch.commit();

    return { rolledBackTo: targetVersion, restoredEntries: entries.length };
  }
);
