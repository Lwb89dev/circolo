// Uso: npm run generate -- --deck=napoletane [--card=coins_7]
//
// Produce:
//   output/<mazzo>/master/*.png        master senza perdita (non versionati)
//   ../../decks/<mazzo>/cards/*.webp   carte per l'app
//   ../../decks/<mazzo>/thumbs/*.webp  miniature
//   ../../decks/<mazzo>/checksums.json
import { mkdir, readFile, writeFile } from "node:fs/promises";
import { join } from "node:path";
import {
  REPO_DIR, TOOL_DIR, argument, digest, image, loadRecipe, loadSheet, readJson, repairBand, restoreBySymmetry, warp,
} from "./lib.js";

const deck = argument("deck", "napoletane");
const only = argument("card", null);
const { recipe, source } = await loadRecipe(deck);
const { width, height } = recipe.size;

const masterDir = join(TOOL_DIR, "output", deck, "master");
const deckDir = join(REPO_DIR, "decks", deck);
for (const dir of [masterDir, join(deckDir, "cards"), join(deckDir, "thumbs")]) {
  await mkdir(dir, { recursive: true });
}

const sheets = new Map();
const sheet = async (name) => {
  if (!sheets.has(name)) sheets.set(name, await loadSheet(source, name));
  return sheets.get(name);
};

let checksums = {};
try {
  checksums = await readJson(join(deckDir, "checksums.json"));
} catch (error) {
  if (error.code !== "ENOENT") throw error;
}

async function emit(name, spec) {
  const pixels = warp(await sheet(spec.sheet), spec.quad, width, height, recipe.insetPx);
  for (const side of spec.repair ?? []) repairBand(pixels, width, height, side, spec.repairBandPx ?? recipe.repairBandPx);
  for (const region of spec.restore ?? []) restoreBySymmetry(pixels, width, height, region);

  await image(pixels, width, height).png({ compressionLevel: 9 }).toFile(join(masterDir, `${name}.png`));
  const outputs = {
    [`cards/${name}.webp`]: image(pixels, width, height).webp({ quality: 84, effort: 6 }),
    [`thumbs/${name}.webp`]: image(pixels, width, height).resize({ height: recipe.thumbHeight }).webp({ quality: 80, effort: 6 }),
  };
  for (const [path, pipeline] of Object.entries(outputs)) {
    await pipeline.toFile(join(deckDir, path));
    checksums[path] = digest("sha256", await readFile(join(deckDir, path)));
  }
}

const cards = recipe.cards.filter((card) => !only || card.face === only);
for (const card of cards) await emit(card.face, card);
if (recipe.back && (!only || only === "back")) await emit("back", recipe.back);

const sorted = Object.fromEntries(Object.entries(checksums).sort(([a], [b]) => a.localeCompare(b)));
await writeFile(join(deckDir, "checksums.json"), `${JSON.stringify(sorted, null, 2)}\n`);
console.log(`${deck}: ${cards.length} carte${recipe.back && !only ? " + dorso" : ""} generate`);
