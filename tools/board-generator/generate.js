// Generates all realistic board textures (7 styles x square + backgammon)
// and 3D raymarched pieces (Chess, Dama, Backgammon, Dice) in pure JavaScript.
// Outputs directly into games/board/src/main/res/drawable-nodpi/*.webp.

import fs from "node:fs";
import path from "node:path";
import { createRequire } from "node:module";
import { fileURLToPath } from "node:url";
import { BOARD_STYLES } from "./lib/materials.js";
import { renderBackgammonBoard, renderSquareBoard } from "./lib/boards.js";
import {
  renderBackgammonChecker,
  renderChessPiece,
  renderDamaPiece,
  renderDie,
} from "./lib/pieces3d.js";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, "../..");
const req = createRequire(path.join(ROOT, "tools/card-generator/package.json"));
const sharp = req("sharp");

const OUT_DIR = path.join(ROOT, "games/board/src/main/res/drawable-nodpi");
fs.mkdirSync(OUT_DIR, { recursive: true });

async function saveWebp(raw, outPath, quality = 90) {
  await sharp(Buffer.from(raw.data), {
    raw: { width: raw.width, height: raw.height, channels: 4 },
  })
    .webp({ quality, alphaQuality: 95, effort: 5 })
    .toFile(outPath);
  const stat = fs.statSync(outPath);
  console.log(`  wrote ${path.relative(ROOT, outPath)} (${(stat.size / 1024).toFixed(1)} KB)`);
}

async function main() {
  const t0 = Date.now();
  const only = process.argv.find((a) => a.startsWith("--only="))?.slice(7);

  if (!only || only === "boards") {
    console.log("Generating 7 square boards (1024x1024)...");
    for (const style of BOARD_STYLES) {
      const img = renderSquareBoard(style);
      await saveWebp(img, path.join(OUT_DIR, `board_sq_${style}.webp`), 88);
    }

    console.log("Generating 7 Backgammon boards (1280x920)...");
    for (const style of BOARD_STYLES) {
      const img = renderBackgammonBoard(style);
      await saveWebp(img, path.join(OUT_DIR, `board_bg_${style}.webp`), 88);
    }
  }

  if (!only || only === "pieces") {
    console.log("Generating 12 3D Staunton chess pieces (256x256)...");
    for (const color of ["w", "b"]) {
      const isWhite = color === "w";
      for (const kind of ["k", "q", "r", "b", "n", "p"]) {
        const img = renderChessPiece(kind, isWhite, 256);
        await saveWebp(img, path.join(OUT_DIR, `board_chess_${color}_${kind}.webp`), 92);
      }
    }

    console.log("Generating 4 3D Dama pieces (256x256)...");
    for (const color of ["w", "b"]) {
      const isWhite = color === "w";
      await saveWebp(renderDamaPiece(false, isWhite, 256), path.join(OUT_DIR, `board_dama_${color}_man.webp`), 92);
      await saveWebp(renderDamaPiece(true, isWhite, 256), path.join(OUT_DIR, `board_dama_${color}_king.webp`), 92);
    }

    console.log("Generating 2 3D Backgammon checkers & 6 3D dice...");
    await saveWebp(renderBackgammonChecker(true, 192), path.join(OUT_DIR, "board_bg_checker_w.webp"), 92);
    await saveWebp(renderBackgammonChecker(false, 192), path.join(OUT_DIR, "board_bg_checker_b.webp"), 92);
    for (let v = 1; v <= 6; v++) {
      await saveWebp(renderDie(v, 160), path.join(OUT_DIR, `board_die_${v}.webp`), 92);
    }
  }

  console.log(`Done in ${((Date.now() - t0) / 1000).toFixed(1)}s.`);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
