const test = require("node:test");
const assert = require("node:assert/strict");
const {sourceUrl, fromRss, reviewedPublication} = require("./publications");

test("accepts official HTTPS URLs only", () => {
  assert.ok(sourceUrl("https://www.ema.europa.eu/en/news", "EMA"));
  assert.equal(sourceUrl("https://ema.europa.eu.example.org/news", "EMA"), null);
  assert.equal(sourceUrl("http://ema.europa.eu/news", "EMA"), null);
  assert.equal(sourceUrl("https://user@ema.europa.eu/news", "EMA"), null);
});
test("deduplicates news and does not invent a safety status", () => {
  const entry = {title:"Synthetic test publication", link:"https://www.ema.europa.eu/test"};
  const result = fromRss([entry, entry, {...entry, link:"https://example.org"}], "EMA");
  assert.equal(result.length, 1);
  assert.equal(result[0].category, "GENERAL_INFORMATION");
  assert.equal(result[0].publishedAt, null);
  assert.deepEqual(result[0].medicationNames, []);
});
test("unapproved entries never reach the public feed", () => {
  const data = {source:"Prescrire", title:"Synthetic test", url:"https://www.prescrire.org/test",
    scope:"Example only", medicationNames:["Example"], active:true, reviewedAt:1};
  assert.equal(reviewedPublication(data), null);
  assert.equal(reviewedPublication({...data, approved:true, active:false}), null);
  assert.equal(reviewedPublication({...data, approved:true}).category, "INDEPENDENT_REVIEW");
});
