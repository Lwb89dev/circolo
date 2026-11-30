// Uso: npm run validate
// Controlla ogni mazzo che dichiara asset nel manifest: carte mancanti o
// duplicate, dimensioni, proporzioni, impronte e immagini identiche.
import { readFile, readdir } from "node:fs/promises";
import { join } from "node:path";
import sharp from "sharp";
import { REPO_DIR, digest, readJson } from "./lib.js";

const decksDir = join(REPO_DIR, "decks");
const problems = [];
let checked = 0;

for (const deck of (await readdir(decksDir)).sort()) {
  const dir = join(decksDir, deck);
  const manifest = await readJson(join(dir, "manifest.json"));
  const fail = (message) => problems.push(`${deck}: ${message}`);
  if (manifest.id !== deck) fail(`id del manifest diverso dalla cartella (${manifest.id})`);
  const assets = manifest.assets;
  if (!assets) continue;

  const names = [...assets.faces, ...(assets.back ? [assets.back] : [])];
  if (new Set(names).size !== names.length) fail("facce ripetute nel manifest");
  const checksums = await readJson(join(dir, "checksums.json"));
  const contents = new Map();

  for (const folder of ["cards", "thumbs"]) {
    const present = (await readdir(join(dir, folder))).sort();
    for (const file of present) {
      if (!names.includes(file.replace(/\.webp$/, ""))) fail(`file non dichiarato: ${folder}/${file}`);
    }
    for (const name of names) {
      const path = `${folder}/${name}.webp`;
      let bytes;
      try {
        bytes = await readFile(join(dir, path));
      } catch {
        fail(`manca ${path}`);
        continue;
      }
      checked++;
      const sha = digest("sha256", bytes);
      if (checksums[path] !== sha) fail(`impronta diversa per ${path}`);
      if (contents.has(sha)) fail(`${path} è identica a ${contents.get(sha)}`);
      contents.set(sha, path);

      const { width, height } = await sharp(bytes).metadata();
      if (folder === "cards") {
        if (width !== assets.widthPx || height !== assets.heightPx) fail(`${path}: ${width}x${height}`);
        if (manifest.sizeMm && !assets.exemplarRatioDiffers) {
          const expected = manifest.sizeMm.width / manifest.sizeMm.height;
          if (Math.abs(width / height - expected) / expected > 0.03) fail(`${path}: proporzioni ${(width / height).toFixed(3)}, attese ${expected.toFixed(3)}`);
        }
      }
    }
  }
}

if (problems.length) {
  console.error(problems.join("\n"));
  process.exit(1);
}
console.log(`Tutto in ordine: ${checked} file verificati.`);
