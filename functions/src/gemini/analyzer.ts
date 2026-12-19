import { GoogleGenAI, Type } from "@google/genai";
import { AlertCategory, AlertPriority, NormalizedVigilanceAlert, RawCollectedDocument } from "../types";
import {
  classifyPriority,
  computeContentHash,
  MEDICAL_DISCLAIMER_FR,
  sanitizeExternalDocumentText,
  validateGeminiExtraction,
} from "../core/vigilanceCore.mjs";

export const GEMINI_ANALYZER_MODEL = "gemini-2.5-flash";
export const PROMPT_VERSION = "vigilance-v1.0";

export interface GeminiAnalysisOutcome {
  alert: NormalizedVigilanceAlert | null;
  requiresHumanReview: boolean;
  injectionDetected: boolean;
  tokensEstimated: number;
  errors: string[];
  modelVersion: string;
}

export async function analyzeDocumentWithGemini(
  apiKey: string | undefined,
  doc: RawCollectedDocument
): Promise<GeminiAnalysisOutcome> {
  const { cleanText, injectionDetected } = sanitizeExternalDocumentText(doc.rawText);

  if (injectionDetected) {
    return {
      alert: null,
      requiresHumanReview: true,
      injectionDetected: true,
      tokensEstimated: 0,
      errors: ["PROMPT_INJECTION_DETECTED"],
      modelVersion: GEMINI_ANALYZER_MODEL,
    };
  }

  // Fallback déterministe sans appel LLM si pas de clé API (ou environnement test)
  if (!apiKey) {
    const category: AlertCategory = doc.categoryHint || "GENERAL_INFORMATION";
    const priority: AlertPriority = classifyPriority(
      category,
      doc.sourceType,
      doc.regulatoryStatus || "OFFICIAL_DECISION"
    ) as AlertPriority;
    const summary = `${cleanText.slice(0, 480) || doc.originalTitle}\n\n${MEDICAL_DISCLAIMER_FR}`;
    const alert: NormalizedVigilanceAlert = {
      alertId: doc.sourceDocumentId.replace(/[^a-zA-Z0-9_-]/g, "_").slice(0, 120),
      sourceId: doc.sourceId,
      sourceName: doc.sourceName,
      sourceType: doc.sourceType,
      sourceUrl: doc.sourceUrl,
      sourceDocumentId: doc.sourceDocumentId,
      sourcePublicationDate: doc.sourcePublicationDate,
      sourceUpdateDate: doc.sourceUpdateDate,
      fetchedAt: Date.now(),
      title: doc.originalTitle.slice(0, 280),
      originalTitle: doc.originalTitle,
      summary,
      evidenceReferences: [doc.sourceUrl],
      category,
      priority,
      regulatoryStatus: doc.regulatoryStatus || "OFFICIAL_DECISION",
      medicationNames: doc.medicationNames || [],
      activeIngredients: doc.activeIngredients || [],
      substanceIds: [],
      cisCodes: doc.cisCodes || [],
      cip13Codes: doc.cip13Codes || [],
      strengths: [],
      pharmaceuticalForms: [],
      administrationRoutes: doc.administrationRoutes || [],
      affectedBatchNumbers: doc.affectedBatchNumbers || [],
      affectedExpiryDates: [],
      affectedPopulations: [],
      reportedRisks: "Se référer au document source officiel.",
      officialInstructions: "Vérifiez votre boîte et demandez conseil à votre pharmacien ou médecin.",
      geographicScope: doc.geographicScope || "France",
      verificationStatus:
        doc.sourceType === "PUBMED" ? "GEMINI_EXTRACTED_PENDING_REVIEW" : "OFFICIAL_VERIFIED",
      contentHash: computeContentHash({
        sourceId: doc.sourceId,
        sourceDocumentId: doc.sourceDocumentId,
        originalTitle: doc.originalTitle,
        summary,
        category,
        cisCodes: doc.cisCodes,
        cip13Codes: doc.cip13Codes,
        affectedBatchNumbers: doc.affectedBatchNumbers,
      }),
      revisionNumber: 1,
      isActive: doc.sourceType !== "PUBMED",
      therapeuticDomain: doc.therapeuticDomain,
      prescrireYear: doc.prescrireYear,
      prescrireStatusChange: doc.prescrireStatusChange,
    };

    return {
      alert,
      requiresHumanReview: doc.sourceType === "PUBMED",
      injectionDetected: false,
      tokensEstimated: 0,
      errors: [],
      modelVersion: "deterministic-fallback",
    };
  }

  const ai = new GoogleGenAI({ apiKey });
  const response = await ai.models.generateContent({
    model: GEMINI_ANALYZER_MODEL,
    contents: [
      {
        role: "user",
        parts: [
          {
            text: [
              "Extrais en JSON structuré en français les informations factuelles de ce document réglementaire/scientifique.",
              "Règles strictes : n'invente jamais de médicament, CIP13, CIS ou lot absent du texte. Si une information manque, laisse la liste vide ou indique 'Non précisé'.",
              "Ne recommande JAMAIS d'arrêter ou de modifier un traitement sans avis médical/pharmaceutique.",
              `Source: ${doc.sourceName} (${doc.sourceType})`,
              `Titre original: ${doc.originalTitle}`,
              `Contenu: ${cleanText}`,
            ].join("\n"),
          },
        ],
      },
    ],
    config: {
      temperature: 0.1,
      responseMimeType: "application/json",
      responseSchema: {
        type: Type.OBJECT,
        properties: {
          title: { type: Type.STRING },
          summary: { type: Type.STRING },
          category: { type: Type.STRING },
          medicationNames: { type: Type.ARRAY, items: { type: Type.STRING } },
          activeIngredients: { type: Type.ARRAY, items: { type: Type.STRING } },
          cisCodes: { type: Type.ARRAY, items: { type: Type.STRING } },
          cip13Codes: { type: Type.ARRAY, items: { type: Type.STRING } },
          strengths: { type: Type.ARRAY, items: { type: Type.STRING } },
          pharmaceuticalForms: { type: Type.ARRAY, items: { type: Type.STRING } },
          administrationRoutes: { type: Type.ARRAY, items: { type: Type.STRING } },
          affectedBatchNumbers: { type: Type.ARRAY, items: { type: Type.STRING } },
          affectedPopulations: { type: Type.ARRAY, items: { type: Type.STRING } },
          reportedRisks: { type: Type.STRING },
          officialInstructions: { type: Type.STRING },
          isAmbiguous: { type: Type.BOOLEAN },
        },
        required: ["title", "summary", "category"],
      },
    },
  });

  const rawJsonText = response.text ?? "{}";
  const parsed = JSON.parse(rawJsonText);
  const validation = validateGeminiExtraction(parsed, doc);

  const category = (parsed.category || doc.categoryHint || "GENERAL_INFORMATION") as AlertCategory;
  const priority = classifyPriority(
    category,
    doc.sourceType,
    doc.regulatoryStatus || "OFFICIAL_DECISION"
  ) as AlertPriority;

  const summary = `${String(parsed.summary || doc.originalTitle).trim()}\n\n${MEDICAL_DISCLAIMER_FR}`;
  const alert: NormalizedVigilanceAlert = {
    alertId: doc.sourceDocumentId.replace(/[^a-zA-Z0-9_-]/g, "_").slice(0, 120),
    sourceId: doc.sourceId,
    sourceName: doc.sourceName,
    sourceType: doc.sourceType,
    sourceUrl: doc.sourceUrl,
    sourceDocumentId: doc.sourceDocumentId,
    sourcePublicationDate: doc.sourcePublicationDate,
    sourceUpdateDate: doc.sourceUpdateDate,
    fetchedAt: Date.now(),
    title: String(parsed.title || doc.originalTitle).slice(0, 280),
    originalTitle: doc.originalTitle,
    summary,
    evidenceReferences: [doc.sourceUrl],
    category,
    priority,
    regulatoryStatus: doc.regulatoryStatus || "OFFICIAL_DECISION",
    medicationNames: Array.isArray(parsed.medicationNames) ? parsed.medicationNames : doc.medicationNames || [],
    activeIngredients: Array.isArray(parsed.activeIngredients) ? parsed.activeIngredients : doc.activeIngredients || [],
    substanceIds: [],
    cisCodes: Array.isArray(parsed.cisCodes) ? parsed.cisCodes : doc.cisCodes || [],
    cip13Codes: Array.isArray(parsed.cip13Codes) ? parsed.cip13Codes : doc.cip13Codes || [],
    strengths: Array.isArray(parsed.strengths) ? parsed.strengths : [],
    pharmaceuticalForms: Array.isArray(parsed.pharmaceuticalForms) ? parsed.pharmaceuticalForms : [],
    administrationRoutes: Array.isArray(parsed.administrationRoutes) ? parsed.administrationRoutes : doc.administrationRoutes || [],
    affectedBatchNumbers: Array.isArray(parsed.affectedBatchNumbers) ? parsed.affectedBatchNumbers : doc.affectedBatchNumbers || [],
    affectedExpiryDates: [],
    affectedPopulations: Array.isArray(parsed.affectedPopulations) ? parsed.affectedPopulations : [],
    reportedRisks: String(parsed.reportedRisks || "Non précisé"),
    officialInstructions: String(parsed.officialInstructions || "Demandez conseil à votre pharmacien ou médecin."),
    geographicScope: doc.geographicScope || "France",
    verificationStatus: validation.requiresHumanReview
      ? "GEMINI_EXTRACTED_PENDING_REVIEW"
      : "OFFICIAL_VERIFIED",
    contentHash: computeContentHash({
      sourceId: doc.sourceId,
      sourceDocumentId: doc.sourceDocumentId,
      originalTitle: doc.originalTitle,
      summary,
      category,
      cisCodes: parsed.cisCodes,
      cip13Codes: parsed.cip13Codes,
      affectedBatchNumbers: parsed.affectedBatchNumbers,
    }),
    revisionNumber: 1,
    isActive: !validation.requiresHumanReview,
    therapeuticDomain: doc.therapeuticDomain,
    prescrireYear: doc.prescrireYear,
    prescrireStatusChange: doc.prescrireStatusChange,
  };

  const tokensEstimated = Math.ceil((cleanText.length + rawJsonText.length) / 4);
  return {
    alert,
    requiresHumanReview: validation.requiresHumanReview,
    injectionDetected: false,
    tokensEstimated,
    errors: validation.errors,
    modelVersion: GEMINI_ANALYZER_MODEL,
  };
}
