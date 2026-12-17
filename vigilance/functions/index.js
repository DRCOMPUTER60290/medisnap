const { onSchedule } = require("firebase-functions/v2/scheduler");
const { onRequest } = require("firebase-functions/v2/https");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const Parser = require("rss-parser");
const { fromRss, reviewedPublication } = require("./publications");

initializeApp();
const db = getFirestore();
const snapshot = db.collection("vigilance_internal").doc("ema");
const parser = new Parser();
const feedUrl = "https://www.ema.europa.eu/en/news.xml";
const region = "europe-west1";

// Official news RSS; this is a documentary feed, not a verified list of recalls.
exports.collectVigilance = onSchedule({
  schedule: "every 6 hours", timeZone: "Europe/Paris", region,
  timeoutSeconds: 120, maxInstances: 1, retryCount: 1
}, async () => {
  const now = Date.now();
  try {
    const response = await fetch(feedUrl, {redirect: "error", signal: AbortSignal.timeout(20000)});
    if (!response.ok || !response.body) throw Error("RSS unavailable");
    const reader = response.body.getReader();
    const chunks = [];
    let bytes = 0;
    try {
      while (true) {
        const {done, value} = await reader.read();
        if (done) break;
        bytes += value.length;
        if (bytes > 2_000_000) throw Error("RSS too large");
        chunks.push(Buffer.from(value));
      }
    } finally { await reader.cancel().catch(() => {}); }
    const xml = Buffer.concat(chunks).toString("utf8");
    if (/<!DOCTYPE|<!ENTITY/i.test(xml)) throw Error("Unsupported XML");
    const parsed = await parser.parseString(xml);
    const publications = fromRss(parsed.items || [], "EMA");
    if (publications.length === 0) throw Error("No usable publications");
    await snapshot.set({ checkedAt: now, lastSuccessAt: now, sourceStatus: "ok", publications });
  } catch (error) {
    // Preserve the last successful snapshot; never clear it on network failure.
    await snapshot.set({ checkedAt: now, sourceStatus: "error" }, {merge: true});
    throw error;
  }
});

// Public read-only endpoint. Only explicitly projected public data leaves Firestore.
exports.vigilanceFeed = onRequest({region, maxInstances: 3, invoker: "public"}, async (req, res) => {
  if (req.method !== "GET") return res.status(405).set("Allow", "GET").end();
  try {
    const [feed, reviewed] = await Promise.all([
      snapshot.get(),
      db.collection("vigilance_reviewed").where("approved", "==", true).where("active", "==", true).limit(100).get()
    ]);
    const current = feed.data() || {};
    const publications = new Map();
    for (const item of reviewed.docs.map(doc => reviewedPublication(doc.data())).filter(Boolean)) publications.set(item.id, item);
    // Re-project news so internal fields cannot leak.
    for (const item of current.publications || []) {
      const row = fromRss([{link: item.url, title: item.title,
        isoDate: item.publishedAt ? new Date(item.publishedAt).toISOString() : undefined}], "EMA")[0];
      if (row) publications.set(row.id, row);
    }
    res.set("Cache-Control", "public, max-age=300").json({
      schemaVersion: 1, checkedAt: current.checkedAt || Date.now(),
      sourceStatus: current.sourceStatus || "not_checked", publications: [...publications.values()]
    });
  } catch {
    res.status(503).json({error: "feed_unavailable"});
  }
});
