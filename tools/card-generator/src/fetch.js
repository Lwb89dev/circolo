// Usage: npm run fetch [-- --deck=piacentine]
//
// Downloads into references/downloads/ the scans that are not in the repository,
// checking their digest. Requests are slow on purpose.
import { mkdir, readFile, writeFile, access } from "node:fs/promises";
import { dirname, join } from "node:path";
import { TOOL_DIR, argument, digest, loadRecipe, readJson } from "./lib.js";

const deck = argument("deck", null);
const sources = await readJson(join(TOOL_DIR, "references", "sources.json"));
const wanted = deck ? [(await loadRecipe(deck)).recipe.source] : Object.keys(sources);
const pause = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

let fetched = 0;
for (const key of wanted) {
  for (const entry of Object.values(sources[key].files)) {
    if (!entry.download) continue;
    const path = join(TOOL_DIR, "references", "downloads", entry.file);
    try {
      await access(path);
      if (digest("sha1", await readFile(path)) === entry.sha1) continue;
    } catch {
      // missing: download it
    }
    await mkdir(dirname(path), { recursive: true });
    for (let attempt = 1; ; attempt++) {
      const response = await fetch(entry.url, { headers: { "User-Agent": "card-generator/1.0" } });
      if (response.ok) {
        const bytes = Buffer.from(await response.arrayBuffer());
        const actual = digest("sha1", bytes);
        if (actual !== entry.sha1) throw new Error(`${entry.file}: sha1 ${actual}, expected ${entry.sha1}`);
        await writeFile(path, bytes);
        fetched++;
        break;
      }
      if (attempt >= 8) throw new Error(`${entry.url}: HTTP ${response.status}`);
      // Wikimedia rate-limits close requests: wait as long as it asks.
      const retryAfter = Number(response.headers.get("retry-after")) || 0;
      await pause(Math.max(retryAfter * 1000, 15000 * attempt));
    }
    await pause(6000);
  }
}
console.log(`Downloaded ${fetched} files.`);
