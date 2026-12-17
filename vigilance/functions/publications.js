const { createHash } = require("node:crypto");
const DOMAINS = { EMA: "ema.europa.eu", ANSM: "ansm.sante.fr", Prescrire: "prescrire.org" };
function sourceUrl(value, source) {
  try {
    const url = new URL(value);
    const domain = DOMAINS[source];
    if (!domain || url.protocol !== "https:" || url.username || url.password ||
        !(url.hostname === domain || url.hostname.endsWith("." + domain))) return null;
    url.hash = "";
    return url.href;
  } catch { return null; }
}
const idFor = value => createHash("sha256").update(value).digest("hex");
function fromRss(items, source) {
  const unique = new Map();
  for (const item of items) {
    const url = sourceUrl(item.link, source);
    const title = typeof item.title === "string" ? item.title.trim().slice(0, 500) : "";
    if (!url || !title) continue;
    const date = Date.parse(item.isoDate || item.pubDate || "");
    const id = idFor(url + "\n" + title);
    unique.set(url, {id, title, url, source,
      publishedAt: Number.isFinite(date) ? date : null,
      category: "GENERAL_INFORMATION", medicationNames: [], scope: ""});
  }
  return [...unique.values()].slice(0, 100);
}
// Reviewed entries are separately curated. No user or patient data is accepted here.
function reviewedPublication(data) {
  if (data.approved !== true || data.active !== true || typeof data.reviewedAt !== "number" ||
      !Number.isFinite(data.reviewedAt) || data.reviewedAt <= 0 ||
      !Array.isArray(data.medicationNames) || !data.medicationNames.every(n => typeof n === "string") ||
      typeof data.title !== "string" || !data.title.trim() ||
      typeof data.scope !== "string" || !data.scope.trim()) return null;
  const url = sourceUrl(data.url, data.source);
  if (!url) return null;
  const names = data.medicationNames.slice(0, 40).map(n => n.trim().slice(0, 100)).filter(Boolean);
  return { id: idFor(JSON.stringify([url, data.title, data.scope, names, data.reviewedAt])),
    title: data.title.slice(0, 500), source: data.source, url,
    publishedAt: Number.isFinite(data.publishedAt) ? data.publishedAt : null,
    category: data.source === "Prescrire" ? "INDEPENDENT_REVIEW" : "GENERAL_INFORMATION",
    medicationNames: names, scope: data.scope.slice(0, 1000) };
}
module.exports = {sourceUrl, fromRss, reviewedPublication};
