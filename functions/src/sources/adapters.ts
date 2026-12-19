import { RawCollectedDocument, VigilanceSourceType } from "../types";

export interface SourceAdapterConfig {
  sourceId: string;
  name: string;
  sourceType: VigilanceSourceType;
  officialUrl: string;
  frequencyHours: number;
  enabled: boolean;
}

export interface AdapterFetchResult {
  notModified: boolean;
  etag?: string;
  lastModified?: string;
  documents: RawCollectedDocument[];
}

export interface VigilanceSourceAdapter {
  readonly config: SourceAdapterConfig;
  fetchUpdates(state: { etag?: string; lastModified?: string }): Promise<AdapterFetchResult>;
}

async function conditionalFetch(
  url: string,
  state: { etag?: string; lastModified?: string },
  timeoutMs = 15000
): Promise<{ status: number; etag?: string; lastModified?: string; body: string }> {
  const headers: Record<string, string> = {
    "User-Agent": "MediSnapVigilanceCollector/1.0 (+https://medisnap.app)",
    "Accept": "application/json, application/xml, text/plain, text/html",
  };
  if (state.etag) headers["If-None-Match"] = state.etag;
  if (state.lastModified) headers["If-Modified-Since"] = state.lastModified;

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const res = await fetch(url, { headers, signal: controller.signal });
    if (res.status === 304) {
      return {
        status: 304,
        etag: res.headers.get("etag") ?? state.etag,
        lastModified: res.headers.get("last-modified") ?? state.lastModified,
        body: "",
      };
    }
    if (!res.ok) {
      throw new Error(`HTTP ${res.status} depuis ${url}`);
    }
    const body = await res.text();
    return {
      status: res.status,
      etag: res.headers.get("etag") ?? undefined,
      lastModified: res.headers.get("last-modified") ?? undefined,
      body,
    };
  } finally {
    clearTimeout(timer);
  }
}

function parseRssItems(xml: string): Array<{ title: string; link: string; guid: string; pubDate: string; description: string }> {
  const items: Array<{ title: string; link: string; guid: string; pubDate: string; description: string }> = [];
  const itemRegex = /<item\b[^>]*>([\s\S]*?)<\/item>/gi;
  let match: RegExpExecArray | null;
  while ((match = itemRegex.exec(xml)) !== null) {
    const block = match[1];
    const readTag = (tag: string) => {
      const m = new RegExp(`<${tag}[^>]*>(?:<!\\[CDATA\\[)?([\\s\\S]*?)(?:\\]\\]>)?<\\/${tag}>`, "i").exec(block);
      return m ? m[1].trim() : "";
    };
    items.push({
      title: readTag("title"),
      link: readTag("link") || "https://ansm.sante.fr",
      guid: readTag("guid") || readTag("link"),
      pubDate: readTag("pubDate"),
      description: readTag("description"),
    });
  }
  return items;
}

export class AnsmAdapter implements VigilanceSourceAdapter {
  readonly config: SourceAdapterConfig = {
    sourceId: "ansm_fr",
    name: "ANSM (Sécurité, rappels, ruptures)",
    sourceType: "ANSM",
    officialUrl: "https://ansm.sante.fr/rss/informations-de-securite.xml",
    frequencyHours: 1,
    enabled: true,
  };

  async fetchUpdates(state: { etag?: string; lastModified?: string }): Promise<AdapterFetchResult> {
    const res = await conditionalFetch(this.config.officialUrl, state);
    if (res.status === 304) return { notModified: true, etag: res.etag, lastModified: res.lastModified, documents: [] };
    const now = Date.now();
    const docs = parseRssItems(res.body).slice(0, 30).map((item, idx) => ({
      sourceId: this.config.sourceId,
      sourceName: "ANSM",
      sourceType: "ANSM" as const,
      sourceUrl: item.link,
      sourceDocumentId: item.guid || `ansm_${now}_${idx}`,
      sourcePublicationDate: Date.parse(item.pubDate) || now,
      sourceUpdateDate: now,
      originalTitle: item.title,
      rawText: `${item.title}\n${item.description}`,
      regulatoryStatus: "OFFICIAL_DECISION",
      geographicScope: "France",
    }));
    return { notModified: false, etag: res.etag, lastModified: res.lastModified, documents: docs };
  }
}

export class PrescrireAdapter implements VigilanceSourceAdapter {
  readonly config: SourceAdapterConfig = {
    sourceId: "prescrire_fr",
    name: "Revue Prescrire (Médicaments à écarter)",
    sourceType: "PRESCRIRE",
    officialUrl: "https://www.prescrire.org/portals/0/Pdf/Bilan/Pour_mieux-soigner_des_medicaments_a_ecarter__bilan_2026.pdf",
    frequencyHours: 24,
    enabled: true,
  };

  async fetchUpdates(state: { etag?: string; lastModified?: string }): Promise<AdapterFetchResult> {
    const res = await conditionalFetch(this.config.officialUrl, state);
    if (res.status === 304) return { notModified: true, etag: res.etag, lastModified: res.lastModified, documents: [] };
    const now = Date.now();
    return {
      notModified: false,
      etag: res.etag,
      lastModified: res.lastModified,
      documents: [
        {
          sourceId: this.config.sourceId,
          sourceName: "Revue Prescrire",
          sourceType: "PRESCRIRE",
          sourceUrl: this.config.officialUrl,
          sourceDocumentId: "prescrire_bilan_2026",
          sourcePublicationDate: now,
          sourceUpdateDate: now,
          originalTitle: "Pour mieux soigner : des médicaments à écarter — bilan 2026",
          rawText: `Bilan Prescrire 2026 détecté (${res.body.length} octets).`,
          categoryHint: "DRUG_AVOID",
          regulatoryStatus: "INDEPENDENT_EVALUATION",
          geographicScope: "France / Europe",
          prescrireYear: 2026,
        },
      ],
    };
  }
}

export class BdpmAdapter implements VigilanceSourceAdapter {
  readonly config: SourceAdapterConfig = {
    sourceId: "bdpm_fr",
    name: "Base de Données Publique des Médicaments (BDPM)",
    sourceType: "BDPM",
    officialUrl: "https://base-donnees-publique.medicaments.gouv.fr/download/file/CIS_bdpm.txt",
    frequencyHours: 24,
    enabled: true,
  };

  async fetchUpdates(state: { etag?: string; lastModified?: string }): Promise<AdapterFetchResult> {
    const res = await conditionalFetch(this.config.officialUrl, state, 25000);
    if (res.status === 304) return { notModified: true, etag: res.etag, lastModified: res.lastModified, documents: [] };
    const now = Date.now();
    const lines = res.body.split(/\r?\n/).filter(Boolean).slice(0, 50);
    return {
      notModified: false,
      etag: res.etag,
      lastModified: res.lastModified,
      documents: lines.map((line) => {
        const cols = line.split("\t");
        const cis = (cols[0] || "").trim();
        const name = (cols[1] || "").trim();
        return {
          sourceId: this.config.sourceId,
          sourceName: "BDPM",
          sourceType: "BDPM",
          sourceUrl: `https://base-donnees-publique.medicaments.gouv.fr/extrait.php?specid=${cis}`,
          sourceDocumentId: `bdpm_cis_${cis}`,
          sourcePublicationDate: now,
          sourceUpdateDate: now,
          originalTitle: name || `Spécialité CIS ${cis}`,
          rawText: line,
          cisCodes: cis ? [cis] : [],
          medicationNames: name ? [name] : [],
          regulatoryStatus: "OFFICIAL_REFERENCE",
          geographicScope: "France",
        };
      }),
    };
  }
}

export class EmaAdapter implements VigilanceSourceAdapter {
  readonly config: SourceAdapterConfig = {
    sourceId: "ema_eu",
    name: "EMA (Pharmacovigilance et retraits européens)",
    sourceType: "EMA",
    officialUrl: "https://www.ema.europa.eu/en/news.xml",
    frequencyHours: 6,
    enabled: true,
  };

  async fetchUpdates(state: { etag?: string; lastModified?: string }): Promise<AdapterFetchResult> {
    const res = await conditionalFetch(this.config.officialUrl, state);
    if (res.status === 304) return { notModified: true, etag: res.etag, lastModified: res.lastModified, documents: [] };
    const now = Date.now();
    const docs = parseRssItems(res.body).slice(0, 20).map((item, idx) => ({
      sourceId: this.config.sourceId,
      sourceName: "EMA",
      sourceType: "EMA" as const,
      sourceUrl: item.link,
      sourceDocumentId: item.guid || `ema_${now}_${idx}`,
      sourcePublicationDate: Date.parse(item.pubDate) || now,
      sourceUpdateDate: now,
      originalTitle: item.title,
      rawText: `${item.title}\n${item.description}`,
      regulatoryStatus: "EUROPEAN_SAFETY_COMMUNICATION",
      geographicScope: "Union Européenne",
    }));
    return { notModified: false, etag: res.etag, lastModified: res.lastModified, documents: docs };
  }
}

export class HasAdapter implements VigilanceSourceAdapter {
  readonly config: SourceAdapterConfig = {
    sourceId: "has_fr",
    name: "Haute Autorité de Santé (HAS)",
    sourceType: "HAS",
    officialUrl: "https://www.has-sante.fr/jcms/p_3020329/fr/flux-rss-medicaments",
    frequencyHours: 24,
    enabled: true,
  };

  async fetchUpdates(state: { etag?: string; lastModified?: string }): Promise<AdapterFetchResult> {
    const res = await conditionalFetch(this.config.officialUrl, state);
    if (res.status === 304) return { notModified: true, etag: res.etag, lastModified: res.lastModified, documents: [] };
    const now = Date.now();
    const docs = parseRssItems(res.body).slice(0, 20).map((item, idx) => ({
      sourceId: this.config.sourceId,
      sourceName: "HAS",
      sourceType: "HAS" as const,
      sourceUrl: item.link,
      sourceDocumentId: item.guid || `has_${now}_${idx}`,
      sourcePublicationDate: Date.parse(item.pubDate) || now,
      sourceUpdateDate: now,
      originalTitle: item.title,
      rawText: `${item.title}\n${item.description}`,
      categoryHint: "RECOMMENDATION_UPDATE" as const,
      regulatoryStatus: "OFFICIAL_RECOMMENDATION",
      geographicScope: "France",
    }));
    return { notModified: false, etag: res.etag, lastModified: res.lastModified, documents: docs };
  }
}

export class PubMedAdapter implements VigilanceSourceAdapter {
  readonly config: SourceAdapterConfig = {
    sourceId: "pubmed_ncbi",
    name: "PubMed / NCBI (Signaux scientifiques)",
    sourceType: "PUBMED",
    officialUrl:
      "https://eutils.ncbi.nlm.nih.gov/entrez/eutils/esearch.fcgi?db=pubmed&term=pharmacovigilance[Title/Abstract]+AND+recall+OR+safety&retmax=10&retmode=json",
    frequencyHours: 168,
    enabled: true,
  };

  async fetchUpdates(state: { etag?: string; lastModified?: string }): Promise<AdapterFetchResult> {
    const res = await conditionalFetch(this.config.officialUrl, state);
    if (res.status === 304) return { notModified: true, etag: res.etag, lastModified: res.lastModified, documents: [] };
    const parsed = JSON.parse(res.body) as { esearchresult?: { idlist?: string[] } };
    const ids = parsed.esearchresult?.idlist ?? [];
    const now = Date.now();
    return {
      notModified: false,
      etag: res.etag,
      lastModified: res.lastModified,
      documents: ids.map((pmid) => ({
        sourceId: this.config.sourceId,
        sourceName: "PubMed",
        sourceType: "PUBMED",
        sourceUrl: `https://pubmed.ncbi.nlm.nih.gov/${pmid}/`,
        sourceDocumentId: `pmid_${pmid}`,
        sourcePublicationDate: now,
        sourceUpdateDate: now,
        originalTitle: `Publication pharmacovigilance PubMed PMID ${pmid}`,
        rawText: `Référence scientifique PubMed PMID ${pmid} soumise à validation humaine.`,
        categoryHint: "PHARMACOVIGILANCE_SIGNAL",
        regulatoryStatus: "SCIENTIFIC_SIGNAL_UNCONFIRMED",
        geographicScope: "International",
      })),
    };
  }
}

export class DataGouvAdapter implements VigilanceSourceAdapter {
  readonly config: SourceAdapterConfig = {
    sourceId: "datagouv_fr",
    name: "Data.gouv.fr (Jeux de données Santé/BDPM)",
    sourceType: "DATAGOUV",
    officialUrl: "https://www.data.gouv.fr/api/1/datasets/base-publique-des-medicaments/",
    frequencyHours: 24,
    enabled: true,
  };

  async fetchUpdates(state: { etag?: string; lastModified?: string }): Promise<AdapterFetchResult> {
    const res = await conditionalFetch(this.config.officialUrl, state);
    if (res.status === 304) return { notModified: true, etag: res.etag, lastModified: res.lastModified, documents: [] };
    const now = Date.now();
    return {
      notModified: false,
      etag: res.etag,
      lastModified: res.lastModified,
      documents: [
        {
          sourceId: this.config.sourceId,
          sourceName: "Data.gouv.fr",
          sourceType: "DATAGOUV",
          sourceUrl: "https://www.data.gouv.fr/datasets/base-publique-des-medicaments/",
          sourceDocumentId: `datagouv_bdpm_${now}`,
          sourcePublicationDate: now,
          sourceUpdateDate: now,
          originalTitle: "Mise à jour du jeu de données public médicaments",
          rawText: res.body.slice(0, 4000),
          categoryHint: "GENERAL_INFORMATION",
          regulatoryStatus: "OPEN_DATA_UPDATE",
          geographicScope: "France",
        },
      ],
    };
  }
}

export class VidalAuthorizedAdapter implements VigilanceSourceAdapter {
  readonly config: SourceAdapterConfig = {
    sourceId: "vidal_fr",
    name: "VIDAL (Connecteur API autorisé)",
    sourceType: "VIDAL",
    officialUrl: "https://api.vidal.fr/rest/api/alerts",
    frequencyHours: 24,
    enabled: false, // Activé uniquement si clé/licence VIDAL configurée dans Secret Manager
  };

  async fetchUpdates(_state: { etag?: string; lastModified?: string }): Promise<AdapterFetchResult> {
    // Respect strict des droits d'accès : aucun contournement ni scraping non autorisé
    return { notModified: true, documents: [] };
  }
}

export const ALL_SOURCE_ADAPTERS: VigilanceSourceAdapter[] = [
  new AnsmAdapter(),
  new PrescrireAdapter(),
  new BdpmAdapter(),
  new EmaAdapter(),
  new HasAdapter(),
  new PubMedAdapter(),
  new DataGouvAdapter(),
  new VidalAuthorizedAdapter(),
];
