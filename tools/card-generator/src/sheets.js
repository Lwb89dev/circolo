// Uso: npm run sheets -- --deck=napoletane
// Scrive in docs/art/ la tavola di tutte le carte e il confronto affiancato
// fra scansione originale (ritaglio non corretto) e risultato.
import { mkdir } from "node:fs/promises";
import { join } from "node:path";
import sharp from "sharp";
import { REPO_DIR, TOOL_DIR, argument, loadRecipe } from "./lib.js";

const deck = argument("deck", "napoletane");
const { recipe, source } = await loadRecipe(deck);
const deckDir = join(REPO_DIR, "decks", deck, "cards");
const outDir = join(REPO_DIR, "docs", "art");
await mkdir(outDir, { recursive: true });

// Le celle seguono le proporzioni del mazzo.
const CELL = { width: 204, height: Math.round((204 * recipe.size.height) / recipe.size.width) };
const GAP = 14;
const background = { r: 41, g: 70, b: 55 };

async function grid(tiles, columns, file) {
  const rows = Math.ceil(tiles.length / columns);
  const composite = await Promise.all(tiles.map(async (tile, index) => ({
    input: await sharp(tile).resize(CELL.width, CELL.height, { fit: "contain", background }).png().toBuffer(),
    left: GAP + (index % columns) * (CELL.width + GAP),
    top: GAP + Math.floor(index / columns) * (CELL.height + GAP),
  })));
  await sharp({
    create: {
      width: GAP + columns * (CELL.width + GAP),
      height: GAP + rows * (CELL.height + GAP),
      channels: 3,
      background,
    },
  }).composite(composite).jpeg({ quality: 86 }).toFile(join(outDir, file));
}

const all = recipe.cards.map((card) => join(deckDir, `${card.face}.webp`));
if (recipe.back) all.push(join(deckDir, "back.webp"));
await grid(all, 10, `${deck}-tavola.jpg`);

// Confronto: asso, numerale semplice, numerale complesso, fante, cavallo, re, dorso.
const sample = ["coins_ace", "cups_2", "swords_7", "clubs_jack", "swords_knight", "coins_king"];
const pairs = [];
// Il confronto con l'originale ha senso per le scansioni, non per i disegni vettoriali.
for (const face of recipe.kind === "svg" ? [] : [...sample, ...(recipe.back ? ["back"] : [])]) {
  const spec = face === "back" ? recipe.back : recipe.cards.find((c) => c.face === face);
  const xs = spec.quad.map((p) => p[0]);
  const ys = spec.quad.map((p) => p[1]);
  const entry = source.files[spec.sheet];
  const original = sharp(join(TOOL_DIR, "references", entry.download ? "downloads" : "files", entry.file));
  const meta = await original.metadata();
  const left = Math.max(0, Math.min(...xs) - 14);
  const top = Math.max(0, Math.min(...ys) - 14);
  pairs.push({
    original: await original.extract({
      left,
      top,
      width: Math.min(meta.width - left, Math.max(...xs) - left + 14),
      height: Math.min(meta.height - top, Math.max(...ys) - top + 14),
    }).png().toBuffer(),
    result: join(deckDir, `${face}.webp`),
  });
}
if (pairs.length) {
  await grid([...pairs.map((p) => p.original), ...pairs.map((p) => p.result)], pairs.length, `${deck}-confronto.jpg`);
}
console.log(`Tavole scritte in docs/art/${deck}-*.jpg`);
