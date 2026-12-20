// SVG -> şeffaf PNG (Chrome). Kullanım: node render.mjs <svg> <png> <genişlik> <yükseklik>
import { Browser } from "../.claude/skills/design-taste-frontend/scripts/lib/cdp.mjs";
import { readFileSync, writeFileSync } from "fs";
const jobs = JSON.parse(readFileSync(process.argv[2], "utf8")); // [[svg, png, w, h], ...]
const b = await Browser.launch({ width: 800, height: 800 });
try {
  const p = await b.newPage({ width: 800, height: 800 });
  await p.send("Emulation.setDefaultBackgroundColorOverride", { color: { r: 0, g: 0, b: 0, a: 0 } });
  for (const [svg, png, w, h] of jobs) {
    await p.setViewport({ width: w, height: h });
    const src = readFileSync(svg, "utf8").replace("<svg ", `<svg width="${w}" height="${h}" `);
    await p.goto("data:text/html;charset=utf-8," + encodeURIComponent(`<html><body style="margin:0;background:transparent">${src}</body></html>`), { settleMs: 150 });
    const { data } = await p.send("Page.captureScreenshot", { format: "png", clip: { x: 0, y: 0, width: w, height: h, scale: 1 } });
    writeFileSync(png, Buffer.from(data, "base64"));
  }
} finally { await b.close(); }
console.log("ok", jobs.length);
