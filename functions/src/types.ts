export type VigilanceSourceType =
  | "ANSM"
  | "PRESCRIRE"
  | "EMA"
  | "BDPM"
  | "HAS"
  | "PUBMED"
  | "VIDAL"
  | "DATAGOUV";

export type AlertCategory =
  | "OFFICIAL_RECALL"
  | "STOCK_SHORTAGE"
  | "SUPPLY_TENSION"
  | "DRUG_AVOID"
  | "SAFETY_WARNING"
  | "DOSAGE_CHANGE"
  | "CONTRAINDICATION_UPDATE"
  | "PREGNANCY_WARNING"
  | "PHARMACOVIGILANCE_SIGNAL"
  | "SCIENTIFIC_PUBLICATION"
  | "RECOMMENDATION_UPDATE"
  | "WITHDRAWAL_SUSPENSION"
  | "GENERAL_INFORMATION";

export type AlertPriority = "CRITICAL" | "WARNING" | "AVAILABILITY" | "INFORMATION";

export type VerificationStatus =
  | "OFFICIAL_VERIFIED"
  | "GEMINI_EXTRACTED_PENDING_REVIEW"
  | "HUMAN_REVIEWED"
  | "REJECTED";

export interface RawCollectedDocument {
  sourceId: string;
  sourceName: string;
  sourceType: VigilanceSourceType;
  sourceUrl: string;
  sourceDocumentId: string;
  sourcePublicationDate: number;
  sourceUpdateDate: number;
  originalTitle: string;
  rawText: string;
  cisCodes?: string[];
  cip13Codes?: string[];
  medicationNames?: string[];
  activeIngredients?: string[];
  affectedBatchNumbers?: string[];
  administrationRoutes?: string[];
  categoryHint?: AlertCategory;
  regulatoryStatus?: string;
  geographicScope?: string;
  therapeuticDomain?: string;
  prescrireYear?: number;
  prescrireStatusChange?: string;
}

export interface NormalizedVigilanceAlert {
  alertId: string;
  sourceId: string;
  sourceName: string;
  sourceType: VigilanceSourceType;
  sourceUrl: string;
  sourceDocumentId: string;
  sourcePublicationDate: number;
  sourceUpdateDate: number;
  fetchedAt: number;
  title: string;
  originalTitle: string;
  summary: string;
  evidenceReferences: string[];
  category: AlertCategory;
  priority: AlertPriority;
  regulatoryStatus: string;
  medicationNames: string[];
  activeIngredients: string[];
  substanceIds: string[];
  cisCodes: string[];
  cip13Codes: string[];
  strengths: string[];
  pharmaceuticalForms: string[];
  administrationRoutes: string[];
  affectedBatchNumbers: string[];
  affectedExpiryDates: string[];
  affectedPopulations: string[];
  reportedRisks: string;
  officialInstructions: string;
  geographicScope: string;
  verificationStatus: VerificationStatus;
  contentHash: string;
  revisionNumber: number;
  isActive: boolean;
  therapeuticDomain?: string;
  prescrireYear?: number;
  prescrireStatusChange?: string;
}
