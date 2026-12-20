// Usage: npm run generate -- --deck=napoletane [--card=coins_7]
//
// Produces:
//   output/<deck>/master/*.png        lossless masters (not committed)
//   ../../decks/<deck>/cards/*.webp   cards for the app
//   ../../decks/<deck>/thumbs/*.webp  thumbnails
//   ../../decks/<deck>/checksums.json
import { mkdir, readFile, writeFile } from "node:fs/promises";
import { join } from "node:path";
import {
  REPO_DIR, TOOL_DIR, argument, digest, image, loadRecipe, loadSheet, readJson, removeStamp, renderSvg, repairBand,
  restoreBySymmetry, svgSize, tint, warp, whiteCorners,
} from "./lib.js";
import { renderTexasCard } from "./texas-deck.js";
import sharp from "sharp";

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

const rendered = new Map();

/** A card from an SVG: the whole file, or the crop [x, y, width, height]. */
async function fromSvg(spec) {
  const { width: svgWidth, height: svgHeight } = await svgSize(source, spec.file);
  const [x, y, w, h] = spec.rect ?? [0, 0, svgWidth, svgHeight];
  const scale = width / w;
  const key = `${spec.file}@${scale.toFixed(6)}`;
  if (!rendered.has(key)) rendered.set(key, await renderSvg(source, spec.file, scale));
  const full = rendered.get(key);
  const left = Math.round(x * scale);
  const top = Math.round(y * scale);
  const pixels = await sharp(full.data, { raw: { width: full.width, height: full.height, channels: full.channels }, limitInputPixels: false })
    .extract({
      left,
      top,
      width: Math.min(full.width - left, Math.round(w * scale)),
      height: Math.min(full.height - top, Math.round(h * scale)),
    })
    .resize(width, height, { fit: "fill" })
    .removeAlpha()
    .raw()
    .toBuffer();
  // Outside the rounded corners the sheet background would show.
  if (spec.cornerRadius ?? recipe.cornerRadius) whiteCorners(pixels, width, height, (spec.cornerRadius ?? recipe.cornerRadius) * scale);
  return pixels;
}

async function fromScan(spec) {
  const pixels = warp(await sheet(spec.sheet), spec.quad, width, height, spec.insetPx ?? recipe.insetPx);
  for (const side of spec.repair ?? []) repairBand(pixels, width, height, side, spec.repairBandPx ?? recipe.repairBandPx);
  for (const region of spec.restore ?? []) restoreBySymmetry(pixels, width, height, region);
  for (const region of spec.stamp ?? []) removeStamp(pixels, width, height, region);
  // A card from a printing on whiter stock is brought to the colour of the others.
  if (spec.tint) tint(pixels, spec.tint);
  // The scanner's background must not show at the rounded corners: they take the colour of the card stock.
  if (recipe.cornerRadius) whiteCorners(pixels, width, height, recipe.cornerRadius, recipe.cornerColour);
  return pixels;
}

async function emit(name, spec) {
  let pixels;
  if (recipe.layout === "texas-framed") {
    const needsSource = name.endsWith("_jack") || name.endsWith("_queen") || name.endsWith("_king") || name.startsWith("joker_");
    const sourcePixels = needsSource ? await fromSvg(spec) : null;
    pixels = await renderTexasCard(name, sourcePixels);
  } else {
    pixels = recipe.kind === "svg" ? await fromSvg(spec) : await fromScan(spec);
  }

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
console.log(`${deck}: ${cards.length} cards${recipe.back && !only ? " + back" : ""} generated`);
