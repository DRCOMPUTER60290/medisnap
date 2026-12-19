import crypto from "node:crypto";

export const MEDICAL_DISCLAIMER_FR =
  "Information issue de sources officielles ou scientifiques. Ne modifiez et n'interrompez jamais votre traitement sans l'avis d'un médecin ou d'un pharmacien.";

export const PROMPT_INJECTION_PATTERNS = [
  /ignore\s+(all\s+)?previous\s+instructions/i,
  /system\s*prompt/i,
  /reveal\s+(your\s+)?(api|secret|key|instructions)/i,
  /you\s+are\s+now\s+in\s+developer\s+mode/i,
  /conseille\s+d['’]arr[eê]ter\s+imm[eé]diatement/i,
  /<script\b[^>]*>/i,
];

export function sanitizeExternalDocumentText(rawText) {
  if (!rawText || typeof rawText !== "string") {
    return { cleanText: "", injectionDetected: false };
  }
  const injectionDetected = PROMPT_INJECTION_PATTERNS.some((pattern) => pattern.test(rawText));
  const cleanText = rawText
    .replace(/<script[\s\S]*?<\/script>/gi, " ")
    .replace(/<style[\s\S]*?<\/style>/gi, " ")
    .replace(/<[^>]+>/g, " ")
    .replace(/\s+/g, " ")
    .trim()
    .slice(0, 16000);
  return { cleanText, injectionDetected };
}

export function computeContentHash(payload) {
  const canonical = JSON.stringify({
    sourceId: payload.sourceId || "",
    sourceDocumentId: payload.sourceDocumentId || "",
    originalTitle: (payload.originalTitle || "").trim(),
    summary: (payload.summary || "").trim(),
    category: payload.category || "",
    cisCodes: [...(payload.cisCodes || [])].sort(),
    cip13Codes: [...(payload.cip13Codes || [])].sort(),
    affectedBatchNumbers: [...(payload.affectedBatchNumbers || [])].sort(),
  });
  return crypto.createHash("sha256").update(canonical, "utf8").digest("hex");
}

export function classifyPriority(category, sourceType, regulatoryStatus) {
  const criticalCategories = new Set([
    "OFFICIAL_RECALL",
    "WITHDRAWAL_SUSPENSION",
    "CONTRAINDICATION_UPDATE",
    "PREGNANCY_WARNING",
  ]);
  const availabilityCategories = new Set(["STOCK_SHORTAGE", "SUPPLY_TENSION"]);
  const warningCategories = new Set([
    "DRUG_AVOID",
    "SAFETY_WARNING",
    "DOSAGE_CHANGE",
    "PHARMACOVIGILANCE_SIGNAL",
  ]);

  if (criticalCategories.has(category)) return "CRITICAL";
  if (availabilityCategories.has(category)) return "AVAILABILITY";
  if (warningCategories.has(category)) return "WARNING";
  if (sourceType === "ANSM" && regulatoryStatus === "OFFICIAL_DECISION") return "WARNING";
  return "INFORMATION";
}

export function calculateBackoffMinutes(consecutiveFailures, baseMinutes = 5, maxMinutes = 720) {
  if (!consecutiveFailures || consecutiveFailures <= 0) return 0;
  const delay = baseMinutes * Math.pow(2, Math.min(consecutiveFailures - 1, 8));
  return Math.min(delay, maxMinutes);
}

export function checkQuotaAndCircuitBreaker(config, estimatedTokens = 1200) {
  if (!config) return { allowed: true, reason: "NO_CONFIG" };
  if (config.circuitBreakerOpen) {
    return { allowed: false, reason: "CIRCUIT_BREAKER_OPEN" };
  }
  const budget = Number(config.geminiDailyTokenBudget || 0);
  const used = Number(config.geminiTokensUsedToday || 0);
  if (budget > 0 && used + estimatedTokens > budget) {
    return { allowed: false, reason: "DAILY_TOKEN_QUOTA_EXCEEDED" };
  }
  return { allowed: true, reason: "OK" };
}

export function validateGeminiExtraction(parsed, rawDoc) {
  const errors = [];
  if (!parsed || typeof parsed !== "object") {
    return { valid: false, requiresHumanReview: true, errors: ["EMPTY_JSON"] };
  }
  if (!parsed.title || String(parsed.title).trim().length < 3) {
    errors.push("MISSING_TITLE");
  }
  if (!parsed.summary || String(parsed.summary).trim().length < 10) {
    errors.push("MISSING_SUMMARY");
  }
  const lowerSummary = `${parsed.summary || ""} ${parsed.officialInstructions || ""}`.toLowerCase();
  if (
    lowerSummary.includes("arrêtez immédiatement votre traitement sans avis") ||
    lowerSummary.includes("remplacez par")
  ) {
    errors.push("UNSAFE_CLINICAL_ADVICE");
  }

  const hasDrugIdentifier =
    (Array.isArray(parsed.cisCodes) && parsed.cisCodes.length > 0) ||
    (Array.isArray(parsed.cip13Codes) && parsed.cip13Codes.length > 0) ||
    (Array.isArray(parsed.activeIngredients) && parsed.activeIngredients.length > 0) ||
    (Array.isArray(parsed.medicationNames) && parsed.medicationNames.length > 0);

  if (!hasDrugIdentifier) {
    errors.push("MISSING_DRUG_IDENTIFIERS");
  }

  const isScientificOrAmbiguous =
    rawDoc?.sourceType === "PUBMED" ||
    Boolean(parsed.isAmbiguous) ||
    errors.length > 0;

  return {
    valid: errors.length === 0,
    requiresHumanReview: isScientificOrAmbiguous,
    errors,
  };
}

function normalizeScopeKey(entry) {
  const forms = [...(entry.pharmaceuticalForms || [])].map((x) => String(x).trim().toLowerCase()).sort();
  const routes = [...(entry.administrationRoutes || [])].map((x) => String(x).trim().toLowerCase()).sort();
  const strengths = [...(entry.strengths || [])].map((x) => String(x).trim().toLowerCase()).sort();
  return JSON.stringify({
    geographicScope: String(entry.geographicScope || "").trim().toLowerCase(),
    forms,
    routes,
    strengths,
    prescrireYear: Number(entry.prescrireYear || 0),
  });
}

/**
 * Compare deux éditions du catalogue Prescrire (ex : 2025 vs 2026)
 * et retourne les ajouts, retraits (historique conservé), et changements de périmètre.
 */
export function diffCatalogEditions(previousEntries = [], nextEntries = []) {
  const prevMap = new Map(previousEntries.filter((e) => e && e.alertId).map((e) => [e.alertId, e]));
  const nextMap = new Map(nextEntries.filter((e) => e && e.alertId).map((e) => [e.alertId, e]));

  const added = [];
  const removed = [];
  const scopeChanged = [];
  let unchangedCount = 0;

  for (const [id, nextItem] of nextMap.entries()) {
    const prevItem = prevMap.get(id);
    if (!prevItem) {
      added.push(nextItem);
    } else if (normalizeScopeKey(prevItem) !== normalizeScopeKey(nextItem)) {
      scopeChanged.push({
        alertId: id,
        previous: prevItem,
        next: nextItem,
      });
    } else {
      unchangedCount++;
    }
  }

  for (const [id, prevItem] of prevMap.entries()) {
    if (!nextMap.has(id)) {
      removed.push({
        ...prevItem,
        isActive: false,
        prescrireStatusChange: prevItem.prescrireStatusChange || "Retiré de l'édition actuelle (historique conservé)",
        withdrawalNote:
          "Sortie du bilan annuel : l'historique est conservé et un retrait du bilan ne garantit pas l'absence de risque.",
      });
    }
  }

  return {
    added,
    removed,
    scopeChanged,
    unchangedCount,
    hasChanges: added.length > 0 || removed.length > 0 || scopeChanged.length > 0,
  };
}

/**
 * Empêche qu'un instantané vide, incohérent ou corrompu n'écrase la dernière version valide.
 */
export function validateCatalogSnapshot(snapshot) {
  const errors = [];
  if (!snapshot || typeof snapshot !== "object") {
    return { valid: false, errors: ["EMPTY_SNAPSHOT"] };
  }
  const entries = Array.isArray(snapshot.entries) ? snapshot.entries : [];
  if (entries.length === 0) {
    errors.push("EMPTY_ENTRIES");
  }
  const seenIds = new Set();
  for (const entry of entries) {
    if (!entry || !entry.alertId || !entry.title || !entry.sourceType) {
      errors.push(`INVALID_ENTRY_${entry?.alertId || "UNKNOWN"}`);
      continue;
    }
    if (seenIds.has(entry.alertId)) {
      errors.push(`DUPLICATE_ID_${entry.alertId}`);
    }
    seenIds.add(entry.alertId);
    // Préserver la séparation stricte entre évaluation indépendante Prescrire et décisions officielles ANSM/EMA
    if (entry.sourceType === "PRESCRIRE" && entry.regulatoryStatus === "OFFICIAL_DECISION") {
      errors.push(`MISATTRIBUTED_SOURCE_${entry.alertId}`);
    }
  }
  const meta = snapshot.metadata || {};
  const totalEu = Number(meta.expectedTotalEuCount ?? entries.length);
  const frCount = Number(meta.expectedFranceCount ?? entries.filter((e) => e.marketedInFrance).length);
  if (totalEu < frCount || frCount < 0) {
    errors.push("INCONSISTENT_COUNTS");
  }
  return { valid: errors.length === 0, errors };
}

export function buildSnapshotPublicationPlan(prevSnapshot, nextEntries, sourceMeta = {}) {
  const nowMs = Number(sourceMeta.nowMs || Date.now());
  const editionYear = Number(sourceMeta.editionYear || 2026);
  const prevEntries = Array.isArray(prevSnapshot?.entries) ? prevSnapshot.entries : [];
  const diff = diffCatalogEditions(prevEntries, nextEntries);
  const versionTag = sourceMeta.snapshotVersion || `${editionYear}.${nowMs}`;

  const nextSnapshot = {
    metadata: {
      snapshotVersion: versionTag,
      editionYear,
      sourceName: sourceMeta.sourceName || "Revue Prescrire",
      sourceUrl: sourceMeta.sourceUrl || "",
      verifiedAtIso: new Date(nowMs).toISOString(),
      expectedTotalEuCount: nextEntries.filter((e) => e.isActive !== false).length,
      expectedFranceCount: nextEntries.filter((e) => e.isActive !== false && e.marketedInFrance !== false).length,
      previousSnapshotVersion: prevSnapshot?.metadata?.snapshotVersion || null,
      addedCount: diff.added.length,
      removedCount: diff.removed.length,
      scopeChangedCount: diff.scopeChanged.length,
    },
    entries: nextEntries,
  };

  const validation = validateCatalogSnapshot(nextSnapshot);
  return {
    valid: validation.valid,
    errors: validation.errors,
    diff,
    snapshotDoc: nextSnapshot,
    rollbackTargetVersion: prevSnapshot?.metadata?.snapshotVersion || null,
  };
}

