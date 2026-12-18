// Sammelt die Icons der Senderwebseiten in logos.js (die App darf fremde Seiten nicht selbst lesen).
// Aufruf: node logos-erzeugen.mjs
import { writeFileSync } from "node:fs";
const get = (url, ms = 8000) => fetch(url, { signal: AbortSignal.timeout(ms), headers: { "User-Agent": "Mozilla/5.0" } });
const stations = await (await get("https://de1.api.radio-browser.info/json/stations/bycountrycodeexact/DE?order=clickcount&reverse=true&limit=2500&hidebroken=true", 30000)).json();
const shared = /(^|\.)(facebook|instagram|youtube|twitter|radio|laut|zeno|tunein)\.(com|de|net|fm)$/;
const pages = new Map();
for (const s of stations) {
  try { const u = new URL(s.homepage); if (!shared.test(u.hostname) && !pages.has(u.hostname)) pages.set(u.hostname, u.href); } catch {}
}
async function icon(page) {
  const response = await get(page);
  const html = (await response.text()).slice(0, 400000);
  const icons = [...html.matchAll(/<link\b[^>]*>/gi)].map(([tag]) => {
    const a = Object.fromEntries([...tag.matchAll(/([a-z-]+)\s*=\s*(?:"([^"]*)"|'([^']*)')/gi)].map(m => [m[1].toLowerCase(), m[2] ?? m[3]]));
    const rel = (a.rel || "").toLowerCase();
    if (!a.href || !rel.includes("icon") || rel.includes("mask")) return null;
    const size = +(/(\d+)x\d+/.exec(a.sizes || "")?.[1] ?? (rel.includes("apple-touch") ? 180 : 16));
    return { url: new URL(a.href.replaceAll("&amp;", "&"), response.url).href, size };
  }).filter(i => i && i.url.startsWith("http")).sort((a, b) => b.size - a.size);
  for (const { url } of icons.slice(0, 3)) {
    const r = await get(url);
    if (r.ok && (r.headers.get("content-type") || "").startsWith("image/")) return url;
  }
  return null;
}
const found = {}, queue = [...pages];
await Promise.all(Array.from({ length: 24 }, async () => {
  for (let next; (next = queue.pop());) {
    try { const url = await icon(next[1]); if (url) found[next[0].replace(/^www\./, "")] = url; } catch {}
  }
}));
writeFileSync(new URL("logos.js", import.meta.url), "const SITE_LOGOS = " + JSON.stringify(found) + ";\n");
console.log(pages.size, "Webseiten,", Object.keys(found).length, "Icons");
