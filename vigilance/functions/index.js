const { onSchedule } = require("firebase-functions/v2/scheduler");
const { onRequest } = require("firebase-functions/v2/https");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const Parser = require("rss-parser");
const { fromRss, reviewedPublication } = require("./publications");

initializeApp();
const db = getFirestore();
const collection = db.collection("vigilance_internal");
const feeds = { EMA: "https://www.ema.europa.eu/en/news.xml", ANSM: "https://ansm.sante.fr/rss/actualites" };
const parser = new Parser();

const region = "europe-west1";

// Official news RSS; this is a documentary feed, not a verified list of recalls.
exports.collectVigilance = onSchedule({
  schedule: "every 6 hours", timeZone: "Europe/Paris", region,
  timeoutSeconds: 120, maxInstances: 1, retryCount: 1
}, async () => {
  await Promise.all(Object.entries(feeds).map(async ([name, feedUrl]) => {
  const snapshot = collection.doc(name.toLowerCase());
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
    const publications = fromRss(parsed.items || [], name);
    if (publications.length === 0) throw Error("No usable publications");
    await snapshot.set({ checkedAt: now, lastSuccessAt: now, sourceStatus: "ok", publications });
  } catch (error) {
    // Preserve the last successful snapshot; never clear it on network failure.
    await snapshot.set({ checkedAt: now, sourceStatus: "error" }, {merge: true});
    console.warn("Source unavailable", name);
  }
  }));
});

// Public read-only endpoint. Only explicitly projected public data leaves Firestore.
exports.vigilanceFeed = onRequest({region, maxInstances: 3, invoker: "public"}, async (req, res) => {
  if (req.method !== "GET") return res.status(405).set("Allow", "GET").end();
  try {
    const [ema, ansm, reviewed] = await Promise.all([
      collection.doc("ema").get(), collection.doc("ansm").get(),
      db.collection("vigilance_reviewed").where("approved", "==", true).where("active", "==", true).limit(100).get()
    ]);
    const snapshots = [ema.data() || {}, ansm.data() || {}];
    const sources = { EMA: snapshots[0].sourceStatus || "not_checked", ANSM: snapshots[1].sourceStatus || "not_checked" };
    const publications = new Map();
    for (const item of reviewed.docs.map(doc => reviewedPublication(doc.data())).filter(Boolean)) publications.set(item.id, item);
    // Re-project news so internal fields cannot leak.
    for (const item of snapshots.flatMap(s => s.publications || [])) {
      const row = fromRss([{link: item.url, title: item.title,
        isoDate: item.publishedAt ? new Date(item.publishedAt).toISOString() : undefined}], item.source)[0];
      if (row) publications.set(row.id, row);
    }
    res.set("Cache-Control", "public, max-age=300").json({
      schemaVersion: 1, checkedAt: Math.max(...snapshots.map(s => s.checkedAt || 0)) || Date.now(),
      sourceStatus: Object.values(sources).every(s => s === "ok") ? "ok" : "error", sources,
      publications: [...publications.values()].slice(0, 250)
    });
  } catch {
    res.status(503).json({error: "feed_unavailable"});
  }
});
