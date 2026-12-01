// Shared functions. Everything is deterministic: the same files and the same version
// of sharp/libvips produce the same bytes.
import { createHash } from "node:crypto";
import { readFile } from "node:fs/promises";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import sharp from "sharp";

export const TOOL_DIR = resolve(dirname(fileURLToPath(import.meta.url)), "..");
export const REPO_DIR = resolve(TOOL_DIR, "..", "..");

export const readJson = async (path) => JSON.parse(await readFile(path, "utf8"));
export const digest = (algorithm, data) => createHash(algorithm).update(data).digest("hex");

export function argument(name, fallback) {
  const prefix = `--${name}=`;
  const found = process.argv.find((a) => a.startsWith(prefix));
  return found ? found.slice(prefix.length) : fallback;
}

export async function loadRecipe(deck) {
  const recipe = await readJson(join(TOOL_DIR, "recipes", `${deck}.json`));
  const sources = await readJson(join(TOOL_DIR, "references", "sources.json"));
  const source = sources[recipe.source];
  if (!source) throw new Error(`Unknown source: ${recipe.source}`);
  return { recipe, source };
}

/** The bytes of a source file, checked against the recorded digest. */
export async function loadBytes(source, name) {
  const entry = source.files[name];
  if (!entry) throw new Error(`Unknown source file: ${name}`);
  const folder = entry.download ? "downloads" : "files";
  const bytes = await readFile(join(TOOL_DIR, "references", folder, entry.file));
  const actual = digest("sha1", bytes);
  if (actual !== entry.sha1) throw new Error(`${entry.file}: sha1 ${actual}, expected ${entry.sha1}`);
  return bytes;
}

/** Loads a scan, checking its digest. */
export async function loadSheet(source, name) {
  const bytes = await loadBytes(source, name);
  const { data, info } = await sharp(bytes).removeAlpha().toColourspace("srgb").raw().toBuffer({ resolveWithObject: true });
  return { data, width: info.width, height: info.height };
}

/**
 * Renders an SVG enlarged by [scale] on a white background. Crop coordinates in the
 * recipes are those of the SVG at scale 1.
 */
export async function renderSvg(source, name, scale) {
  const bytes = await loadBytes(source, name);
  // With sizes in millimetres the density enlarges twice (units and rendering):
  // measure how much it really grows and choose the density accordingly.
  const widthAt = async (density) => (await sharp(bytes, { density, limitInputPixels: false }).metadata()).width;
  const exponent = Math.round(Math.log2((await widthAt(144)) / (await widthAt(72)))) || 1;
  const { data, info } = await sharp(bytes, { density: 72 * scale ** (1 / exponent), limitInputPixels: false })
    .flatten({ background: "#ffffff" })
    .toColourspace("srgb")
    .raw()
    .toBuffer({ resolveWithObject: true });
  return { data, width: info.width, height: info.height, channels: info.channels };
}

export async function svgSize(source, name) {
  const { width, height } = await sharp(await loadBytes(source, name), { limitInputPixels: false }).metadata();
  return { width, height };
}

// Bicubic sampling (Catmull-Rom), so that ink strokes do not get muddy.
const weight = (t) => {
  const x = Math.abs(t);
  if (x <= 1) return 1.5 * x * x * x - 2.5 * x * x + 1;
  if (x < 2) return -0.5 * x * x * x + 2.5 * x * x - 4 * x + 2;
  return 0;
};

function sample(sheet, x, y, out, offset) {
  const ix = Math.floor(x);
  const iy = Math.floor(y);
  const sum = [0, 0, 0];
  for (let dy = -1; dy <= 2; dy++) {
    const wy = weight(y - (iy + dy));
    const row = Math.min(sheet.height - 1, Math.max(0, iy + dy));
    for (let dx = -1; dx <= 2; dx++) {
      const w = wy * weight(x - (ix + dx));
      const column = Math.min(sheet.width - 1, Math.max(0, ix + dx));
      const p = (row * sheet.width + column) * 3;
      for (let c = 0; c < 3; c++) sum[c] += sheet.data[p + c] * w;
    }
  }
  for (let c = 0; c < 3; c++) out[offset + c] = Math.min(255, Math.max(0, Math.round(sum[c])));
}

/**
 * Straightens the quadrilateral `quad` of the scan into a rectangle, discarding
 * `insetPx` pixels of margin (scanner background and shadows).
 */
export function warp(sheet, quad, width, height, insetPx) {
  const [tl, tr, br, bl] = quad;
  const out = Buffer.alloc(width * height * 3);
  const sourceWidth = Math.hypot(tr[0] - tl[0], tr[1] - tl[1]);
  const sourceHeight = Math.hypot(bl[0] - tl[0], bl[1] - tl[1]);
  const mu = insetPx / sourceWidth;
  const mv = insetPx / sourceHeight;
  for (let j = 0; j < height; j++) {
    const v = mv + ((j + 0.5) / height) * (1 - 2 * mv);
    for (let i = 0; i < width; i++) {
      const u = mu + ((i + 0.5) / width) * (1 - 2 * mu);
      const a = (1 - u) * (1 - v);
      const b = u * (1 - v);
      const c = u * v;
      const d = (1 - u) * v;
      const x = a * tl[0] + b * tr[0] + c * br[0] + d * bl[0];
      const y = a * tl[1] + b * tr[1] + c * br[1] + d * bl[1];
      sample(sheet, x - 0.5, y - 0.5, out, (j * width + i) * 3);
    }
  }
  return out;
}

/**
 * Rebuilds a frame band covered by a neighbouring card, mirroring the opposite one
 * of the same card. It only touches the frame, never the figure.
 */
export function repairBand(pixels, width, height, side, band) {
  const source = Buffer.from(pixels);
  const feather = 8;
  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      const depth = { top: y, bottom: height - 1 - y, left: x, right: width - 1 - x }[side];
      if (depth >= band) continue;
      const mx = side === "left" || side === "right" ? width - 1 - x : x;
      const my = side === "top" || side === "bottom" ? height - 1 - y : y;
      const mix = Math.min(1, (band - depth) / feather);
      const to = (y * width + x) * 3;
      const from = (my * width + mx) * 3;
      for (let c = 0; c < 3; c++) pixels[to + c] = Math.round(source[from + c] * mix + source[to + c] * (1 - mix));
    }
  }
}

/** Replaces an ellipse with the portion symmetrical by a 180° rotation. */
export function restoreBySymmetry(pixels, width, height, region) {
  const source = Buffer.from(pixels);
  const cx = region.cx * width;
  const cy = region.cy * height;
  const rx = region.rx * width;
  const ry = region.ry * height;
  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      const distance = Math.hypot((x - cx) / rx, (y - cy) / ry);
      if (distance >= 1.12) continue;
      const mix = Math.min(1, (1.12 - distance) / 0.12);
      const to = (y * width + x) * 3;
      const from = ((height - 1 - y) * width + (width - 1 - x)) * 3;
      for (let c = 0; c < 3; c++) pixels[to + c] = Math.round(source[from + c] * mix + source[to + c] * (1 - mix));
    }
  }
}

/**
 * Removes a library's red stamp inside the ellipse [region]: it is a mark of
 * ownership, not part of the card. Only the pixels of the stamp ink (and a 2 px halo)
 * are erased, filled by diffusion from their neighbours.
 */
export function removeStamp(pixels, width, height, region) {
  const cx = region.cx * width;
  const cy = region.cy * height;
  const rx = region.rx * width;
  const ry = region.ry * height;
  const inside = (x, y) => ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 <= 1;
  const mask = new Uint8Array(width * height);
  const x0 = Math.max(0, Math.floor(cx - rx));
  const x1 = Math.min(width - 1, Math.ceil(cx + rx));
  const y0 = Math.max(0, Math.floor(cy - ry));
  const y1 = Math.min(height - 1, Math.ceil(cy + ry));
  for (let y = y0; y <= y1; y++) {
    for (let x = x0; x <= x1; x++) {
      if (!inside(x, y)) continue;
      const p = (y * width + x) * 3;
      const [r, g, b] = [pixels[p], pixels[p + 1], pixels[p + 2]];
      // Orange-red of the stamp ink, even faded on the light background.
      if (r > 105 && r - g > region.minRedness && r - b > region.minRedness * 0.8) mask[y * width + x] = 1;
    }
  }
  const grown = Uint8Array.from(mask);
  const halo = region.halo ?? 2;
  for (let y = y0; y <= y1; y++) {
    for (let x = x0; x <= x1; x++) {
      if (!mask[y * width + x]) continue;
      for (let dy = -halo; dy <= halo; dy++) {
        for (let dx = -halo; dx <= halo; dx++) {
          const yy = y + dy;
          const xx = x + dx;
          if (yy >= 0 && yy < height && xx >= 0 && xx < width) grown[yy * width + xx] = 1;
        }
      }
    }
  }
  // Row by row: mirror what is just left and right of the hole and blend the two
  // copies. The horizontal fillets of the frame carry on and the grain of the paper
  // stays.
  const source = Buffer.from(pixels);
  const clean = (x, y) => {
    let xx = Math.min(width - 1, Math.max(0, x));
    while (xx > 0 && grown[y * width + xx]) xx--;
    return (y * width + xx) * 3;
  };
  for (let y = y0 - halo; y <= y1 + halo; y++) {
    if (y < 0 || y >= height) continue;
    let x = Math.max(0, x0 - halo);
    while (x <= Math.min(width - 1, x1 + halo)) {
      if (!grown[y * width + x]) {
        x++;
        continue;
      }
      let end = x;
      while (end + 1 < width && grown[y * width + end + 1]) end++;
      const left = x - 1;
      const right = end + 1;
      for (let i = x; i <= end; i++) {
        const a = clean(left - (i - x), y);
        const b = clean(right + (end - i), y);
        const t = (i - left) / (right - left);
        for (let c = 0; c < 3; c++) pixels[(y * width + i) * 3 + c] = Math.round(source[a + c] * (1 - t) + source[b + c] * t);
      }
      x = end + 1;
    }
  }
}

/** Paints [colour] (white if not given) whatever is outside a rectangle with corners of radius [radius]. */
export function whiteCorners(pixels, width, height, radius, colour = [255, 255, 255]) {
  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      const dx = Math.max(radius - (x + 0.5), x + 0.5 - (width - radius), 0);
      const dy = Math.max(radius - (y + 0.5), y + 0.5 - (height - radius), 0);
      if (dx > 0 && dy > 0 && Math.hypot(dx, dy) > radius) pixels.set(colour, (y * width + x) * 3);
    }
  }
}

/** Multiplies every pixel by a colour: white becomes that colour, black stays black. */
export function tint(pixels, colour) {
  for (let i = 0; i < pixels.length; i++) pixels[i] = Math.round((pixels[i] * colour[i % 3]) / 255);
}

export const image = (pixels, width, height) => sharp(pixels, { raw: { width, height, channels: 3 } });
