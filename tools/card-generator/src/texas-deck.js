// Builds a Dal Negro / Texas Hold'em style Jumbo Index French deck:
//   - Large, legible serif corner indices + big corner suit pips (top-left and inverted bottom-right)
//   - Crisp inner rectangular frame enclosing all pips, Aces, and English-pattern court portraits
//   - Rich crimson / ink-black / royal-gold casino palette
//   - Classic crimson geometric lattice back with crisp white margin
import sharp from "sharp";

const WIDTH = 520;
const HEIGHT = 781;

// Inner rectangular frame ("riquadro interno"), mathematically symmetric around (260, 390.5).
const BOX_X = 116;
const BOX_Y = 112;
const BOX_W = 288;
const BOX_H = 557;
const CX = WIDTH / 2;
const CY = HEIGHT / 2;

const RED = "#C4161C";
const BLACK = "#141416";
const FRAME = "#1C1C20";

const SUIT_COLOR = {
  cups: RED,     // Hearts
  coins: RED,    // Diamonds
  swords: BLACK, // Spades
  clubs: BLACK,  // Clubs
};

const RANK_LABEL = {
  ace: "A",
  "2": "2",
  "3": "3",
  "4": "4",
  "5": "5",
  "6": "6",
  "7": "7",
  "8": "8",
  "9": "9",
  "10": "10",
  jack: "J",
  queen: "Q",
  king: "K",
};

// Classic casino suit silhouettes normalized around (0, 0) in roughly [-50, 50].
function suitPath(suit) {
  switch (suit) {
    case "swords": // Spade
      return "M 0,-49 C -14,-28 -44,-8 -44,14 C -44,30 -31,38 -19,38 C -10,38 -4,33 -1.5,27 C -3,38 -8,44 -16,49 L 16,49 C 8,44 3,38 1.5,27 C 4,33 10,38 19,38 C 31,38 44,30 44,14 C 44,-8 14,-28 0,-49 Z";
    case "cups": // Heart
      return "M 0,48 C -16,28 -44,6 -44,-16 C -44,-34 -31,-46 -17,-46 C -7,-46 -1,-39 0,-32 C 1,-39 7,-46 17,-46 C 31,-46 44,-34 44,-16 C 44,6 16,28 0,48 Z";
    case "coins": // Diamond (classic slightly concave casino diamond)
      return "M 0,-50 C 12,-27 25,-12 43,0 C 25,12 12,27 0,50 C -12,27 -25,12 -43,0 C -25,-12 -12,-27 0,-50 Z";
    case "clubs": // Club
      return [
        "M 0,-47 C -13,-47 -22,-37 -22,-25 C -22,-16 -17,-9 -10,-6",
        "C -14,-11 -20,-14 -27,-14 C -39,-14 -48,-4 -48,8 C -48,20 -39,29 -27,29 C -16,29 -7,22 -3,13",
        "C -4,28 -9,39 -17,48 L 17,48 C 9,39 4,28 3,13",
        "C 7,22 16,29 27,29 C 39,29 48,20 48,8 C 48,-4 39,-14 27,-14 C 20,-14 14,-11 10,-6",
        "C 17,-9 22,-16 22,-25 C 22,-37 13,-47 0,-47 Z",
      ].join(" ");
    default:
      throw new Error(`Unknown suit: ${suit}`);
  }
}

function pipMarkup(suit, x, y, scale, invert = false) {
  const color = SUIT_COLOR[suit];
  const rot = invert ? " rotate(180)" : "";
  return `<path d="${suitPath(suit)}" fill="${color}" transform="translate(${x.toFixed(1)},${y.toFixed(1)})${rot} scale(${scale.toFixed(4)})"/>`;
}

// Jumbo corner rank + large corner suit pip, placed in top-left and mirrored 180 deg to bottom-right.
function jumboIndices(suit, rank) {
  const color = SUIT_COLOR[suit];
  const label = RANK_LABEL[rank];
  const ix = 58;
  const rankSvg = rank === "10"
    ? `<g transform="translate(${ix},106) scale(0.76,1.02)">
         <text x="0" y="0" text-anchor="middle" font-family="Liberation Serif, Georgia, serif" font-weight="700" font-size="94" letter-spacing="-7" fill="${color}">10</text>
       </g>`
    : `<text x="${ix}" y="106" text-anchor="middle" font-family="Liberation Serif, Georgia, serif" font-weight="700" font-size="94" fill="${color}">${label}</text>`;
  const cornerPip = pipMarkup(suit, ix, 168, 0.80, false);
  const corner = `${rankSvg}\n${cornerPip}`;
  return `<g>${corner}</g>\n<g transform="rotate(180 ${CX} ${CY})">${corner}</g>`;
}

// Pip positions strictly inside the inner frame (BOX_X=116..404, BOX_Y=112..669).
function numberPips(suit, rank) {
  const lx = 188;
  const rx = 332;
  const top = 186;
  const bot = 595;
  const upMid = 288;
  const loMid = 493;

  // 4-row layout for 9 and 10
  const r1 = 178;
  const r2 = 319.5;
  const r3 = 461.5;
  const r4 = 603;

  const s = (rank === "9" || rank === "10") ? 0.68 : 0.78;
  const coords = {
    "2": [[CX, top, false], [CX, bot, true]],
    "3": [[CX, top, false], [CX, CY, false], [CX, bot, true]],
    "4": [[lx, top, false], [rx, top, false], [lx, bot, true], [rx, bot, true]],
    "5": [[lx, top, false], [rx, top, false], [CX, CY, false], [lx, bot, true], [rx, bot, true]],
    "6": [
      [lx, top, false], [rx, top, false],
      [lx, CY, false], [rx, CY, false],
      [lx, bot, true], [rx, bot, true],
    ],
    "7": [
      [lx, top, false], [rx, top, false],
      [CX, upMid, false],
      [lx, CY, false], [rx, CY, false],
      [lx, bot, true], [rx, bot, true],
    ],
    "8": [
      [lx, top, false], [rx, top, false],
      [CX, upMid, false],
      [lx, CY, false], [rx, CY, false],
      [CX, loMid, true],
      [lx, bot, true], [rx, bot, true],
    ],
    "9": [
      [lx, r1, false], [rx, r1, false],
      [lx, r2, false], [rx, r2, false],
      [CX, CY, false],
      [lx, r3, true], [rx, r3, true],
      [lx, r4, true], [rx, r4, true],
    ],
    "10": [
      [lx, r1, false], [rx, r1, false],
      [CX, (r1 + r2) / 2, false],
      [lx, r2, false], [rx, r2, false],
      [lx, r3, true], [rx, r3, true],
      [CX, (r3 + r4) / 2, true],
      [lx, r4, true], [rx, r4, true],
    ],
  }[rank];

  return coords.map(([x, y, inv]) => pipMarkup(suit, x, y, s, inv)).join("\n");
}

function aceCenter(suit) {
  if (suit !== "swords") {
    return pipMarkup(suit, CX, CY, 1.72, false);
  }
  // Ornate Ace of Spades centered inside the inner frame.
  const spadeBody = "M 0,-49 C -14,-28 -44,-8 -44,14 C -44,30 -31,38 -19,38 C -10,38 -4,33 0,25 C 4,33 10,38 19,38 C 31,38 44,30 44,14 C 44,-8 14,-28 0,-49 Z";
  return `
    <g transform="translate(${CX},${CY})">
      <circle cx="0" cy="-4" r="110" fill="none" stroke="#D4AF37" stroke-width="2" stroke-dasharray="5 5" opacity="0.72"/>
      <path d="${suitPath("swords")}" fill="${BLACK}" transform="scale(2.05)"/>
      <path d="${spadeBody}" fill="none" stroke="#F8F3E6" stroke-width="2.2" transform="scale(1.72)"/>
      <circle cx="0" cy="4" r="24" fill="#FFFFFF" stroke="#D4AF37" stroke-width="3"/>
      <path d="${suitPath("swords")}" fill="${BLACK}" transform="translate(0,4) scale(0.32)"/>
      <circle cx="0" cy="-54" r="5" fill="#D4AF37"/>
      <circle cx="-44" cy="24" r="5" fill="#D4AF37"/>
      <circle cx="44" cy="24" r="5" fill="#D4AF37"/>
    </g>
  `;
}

function innerFrameSvg() {
  return `<rect x="${BOX_X}" y="${BOX_Y}" width="${BOX_W}" height="${BOX_H}" fill="none" stroke="${FRAME}" stroke-width="2.6"/>`;
}

function wrapSvg(body) {
  return `<?xml version="1.0" encoding="UTF-8"?>
<svg xmlns="http://www.w3.org/2000/svg" width="${WIDTH}" height="${HEIGHT}" viewBox="0 0 ${WIDTH} ${HEIGHT}">
  <rect x="0" y="0" width="${WIDTH}" height="${HEIGHT}" fill="#FFFFFF"/>
  ${body}
</svg>`;
}

async function renderSvgBuffer(svg) {
  return sharp(Buffer.from(svg, "utf8"))
    .resize(WIDTH, HEIGHT)
    .flatten({ background: "#FFFFFF" })
    .removeAlpha()
    .toColourspace("srgb")
    .raw()
    .toBuffer();
}

/**
 * Harmonizes Fomin's bright coral/yellow/periwinkle court palette toward rich
 * casino crimson, royal gold, and deep navy while preserving crisp ink black and white.
 */
function harmonizeCourtPalette(pixels) {
  for (let i = 0; i < pixels.length; i += 3) {
    const r = pixels[i];
    const g = pixels[i + 1];
    const b = pixels[i + 2];
    // Pure white or near-white stays crisp white.
    if (r > 240 && g > 240 && b > 240) continue;
    // Bright coral red (e.g. ~255, 80, 80) -> deep casino crimson (~196, 22, 28)
    if (r > 180 && r - g > 65 && r - b > 65) {
      const t = Math.min(1, (r - Math.max(g, b)) / 180);
      pixels[i] = Math.round(r * (1 - 0.22 * t));
      pixels[i + 1] = Math.round(g * (1 - 0.72 * t));
      pixels[i + 2] = Math.round(b * (1 - 0.65 * t));
      continue;
    }
    // Neon lemon yellow (e.g. ~255, 255, 50) -> warm royal gold (~232, 184, 24)
    if (r > 190 && g > 180 && b < 130 && r - b > 80) {
      pixels[i] = Math.min(255, Math.round(r * 0.92));
      pixels[i + 1] = Math.round(g * 0.76);
      pixels[i + 2] = Math.round(b * 0.45);
      continue;
    }
    // Periwinkle / lavender-blue outlines & robes -> deeper royal navy
    if (b > 125 && b - r > 28 && b - g > 28) {
      pixels[i] = Math.round(r * 0.36);
      pixels[i + 1] = Math.round(g * 0.42);
      pixels[i + 2] = Math.round(b * 0.74);
    }
  }
}

/**
 * Renders a court card (J/Q/K) by taking Fomin's CC0 court illustration strictly inside
 * its frame, removing the tiny outer corner index cutouts, harmonizing the palette, and
 * placing it cleanly inside our Dal Negro inner frame with Jumbo Index corners.
 */
async function renderCourtCard(suit, rank, sourceCardPixels) {
  // In the 520x781 Fomin render, the blue outer frame sits at x=40..477, y=42..740.
  // Crop strictly inside it to exclude the blue border lines cleanly.
  const cropLeft = 45;
  const cropTop = 47;
  const cropW = 428;
  const cropH = 688;

  const interior = await sharp(sourceCardPixels, { raw: { width: WIDTH, height: HEIGHT, channels: 3 } })
    .extract({ left: cropLeft, top: cropTop, width: cropW, height: cropH })
    .raw()
    .toBuffer();

  // Wipe Fomin's old small top-left and bottom-right corner index cutouts (outside the figure).
  const wipeRect = (x0, y0, x1, y1) => {
    for (let y = y0; y < y1; y++) {
      for (let x = x0; x < x1; x++) {
        const p = (y * cropW + x) * 3;
        interior[p] = 255;
        interior[p + 1] = 255;
        interior[p + 2] = 255;
      }
    }
  };
  wipeRect(0, 0, 34, 168);
  wipeRect(cropW - 34, cropH - 168, cropW, cropH);

  harmonizeCourtPalette(interior);

  const innerW = BOX_W - 4;
  const innerH = BOX_H - 4;
  const fittedCourt = await sharp(interior, { raw: { width: cropW, height: cropH, channels: 3 } })
    .resize(innerW, innerH, { fit: "fill", kernel: sharp.kernel.lanczos3 })
    .png()
    .toBuffer();

  const overlaySvg = wrapSvg(`${jumboIndices(suit, rank)}\n${innerFrameSvg()}`);
  const basePng = await sharp(Buffer.from(overlaySvg, "utf8"))
    .resize(WIDTH, HEIGHT)
    .png()
    .toBuffer();

  // Draw court first inside white canvas, then crisp inner border + jumbo indices on top.
  const frameOnlySvg = `<?xml version="1.0" encoding="UTF-8"?>
<svg xmlns="http://www.w3.org/2000/svg" width="${WIDTH}" height="${HEIGHT}" viewBox="0 0 ${WIDTH} ${HEIGHT}">
  ${innerFrameSvg()}
</svg>`;
  const frameOverlay = await sharp(Buffer.from(frameOnlySvg, "utf8")).resize(WIDTH, HEIGHT).png().toBuffer();

  return sharp(basePng)
    .composite([
      { input: fittedCourt, left: BOX_X + 2, top: BOX_Y + 2 },
      { input: frameOverlay, left: 0, top: 0 },
    ])
    .flatten({ background: "#FFFFFF" })
    .removeAlpha()
    .toColourspace("srgb")
    .raw()
    .toBuffer();
}

async function renderJokerCard(face, sourceCardPixels) {
  const isColor = face === "joker_1";
  const accent = isColor ? RED : BLACK;

  // Crop central jester figure from Fomin's joker, excluding outer margins and corner text.
  const cropLeft = 82;
  const cropTop = 86;
  const cropW = 372;
  const cropH = 610;
  const interior = await sharp(sourceCardPixels, { raw: { width: WIDTH, height: HEIGHT, channels: 3 } })
    .extract({ left: cropLeft, top: cropTop, width: cropW, height: cropH })
    .raw()
    .toBuffer();
  // Clean any corner JOKER letters that enter the bottom-right corner of the wider crop.
  for (let y = cropH - 220; y < cropH; y++) {
    for (let x = cropW - 36; x < cropW; x++) {
      const p = (y * cropW + x) * 3;
      interior[p] = 255;
      interior[p + 1] = 255;
      interior[p + 2] = 255;
    }
  }
  if (isColor) harmonizeCourtPalette(interior);

  const innerW = BOX_W - 18;
  const innerH = BOX_H - 18;
  const fitted = await sharp(interior, { raw: { width: cropW, height: cropH, channels: 3 } })
    .resize(innerW, innerH, { fit: "contain", background: { r: 255, g: 255, b: 255 } })
    .png()
    .toBuffer();

  const letters = ["J", "O", "K", "E", "R"]
    .map((ch, idx) => `<text x="58" y="${96 + idx * 54}" text-anchor="middle" font-family="Liberation Serif, Georgia, serif" font-weight="700" font-size="52" fill="${accent}">${ch}</text>`)
    .join("\n");
  const corner = `${letters}`;
  const baseSvg = wrapSvg(`
    <g>${corner}</g>
    <g transform="rotate(180 ${CX} ${CY})">${corner}</g>
    ${innerFrameSvg()}
  `);
  const frameOnlySvg = `<?xml version="1.0" encoding="UTF-8"?>
<svg xmlns="http://www.w3.org/2000/svg" width="${WIDTH}" height="${HEIGHT}" viewBox="0 0 ${WIDTH} ${HEIGHT}">
  ${innerFrameSvg()}
</svg>`;

  return sharp(Buffer.from(baseSvg, "utf8"))
    .resize(WIDTH, HEIGHT)
    .composite([
      { input: fitted, left: BOX_X + 9, top: BOX_Y + 9 },
      { input: await sharp(Buffer.from(frameOnlySvg, "utf8")).resize(WIDTH, HEIGHT).png().toBuffer(), left: 0, top: 0 },
    ])
    .flatten({ background: "#FFFFFF" })
    .removeAlpha()
    .toColourspace("srgb")
    .raw()
    .toBuffer();
}

/** Classic Dal Negro-inspired crimson geometric rosette lattice card back. */
export async function renderTexasBack() {
  const m = 42;
  const bw = WIDTH - m * 2;
  const bh = HEIGHT - m * 2;
  const crimson = "#A41921";
  const deepCrimson = "#7C1017";
  const ivory = "#FBF8F3";

  const svg = `<?xml version="1.0" encoding="UTF-8"?>
<svg xmlns="http://www.w3.org/2000/svg" width="${WIDTH}" height="${HEIGHT}" viewBox="0 0 ${WIDTH} ${HEIGHT}">
  <defs>
    <pattern id="dalNegroLattice" width="36" height="36" patternUnits="userSpaceOnUse">
      <rect width="36" height="36" fill="${crimson}"/>
      <!-- Interlaced quatrefoil / diamond rosette motif -->
      <path d="M 18,0 L 36,18 L 18,36 L 0,18 Z" fill="none" stroke="${ivory}" stroke-width="1.4" opacity="0.92"/>
      <path d="M 18,5 L 31,18 L 18,31 L 5,18 Z" fill="none" stroke="${ivory}" stroke-width="1.0" opacity="0.8"/>
      <circle cx="18" cy="18" r="5.5" fill="none" stroke="${ivory}" stroke-width="1.2" opacity="0.92"/>
      <circle cx="18" cy="18" r="2.1" fill="${ivory}" opacity="0.92"/>
      <circle cx="0" cy="0" r="5.5" fill="none" stroke="${ivory}" stroke-width="1.2" opacity="0.85"/>
      <circle cx="36" cy="0" r="5.5" fill="none" stroke="${ivory}" stroke-width="1.2" opacity="0.85"/>
      <circle cx="0" cy="36" r="5.5" fill="none" stroke="${ivory}" stroke-width="1.2" opacity="0.85"/>
      <circle cx="36" cy="36" r="5.5" fill="none" stroke="${ivory}" stroke-width="1.2" opacity="0.85"/>
      <circle cx="0" cy="0" r="2" fill="${ivory}" opacity="0.85"/>
      <circle cx="36" cy="0" r="2" fill="${ivory}" opacity="0.85"/>
      <circle cx="0" cy="36" r="2" fill="${ivory}" opacity="0.85"/>
      <circle cx="36" cy="36" r="2" fill="${ivory}" opacity="0.85"/>
      <!-- Petal arcs -->
      <path d="M 18,0 Q 22,9 18,18 Q 14,9 18,0 Z" fill="none" stroke="${ivory}" stroke-width="0.9" opacity="0.72"/>
      <path d="M 18,36 Q 22,27 18,18 Q 14,27 18,36 Z" fill="none" stroke="${ivory}" stroke-width="0.9" opacity="0.72"/>
      <path d="M 0,18 Q 9,22 18,18 Q 9,14 0,18 Z" fill="none" stroke="${ivory}" stroke-width="0.9" opacity="0.72"/>
      <path d="M 36,18 Q 27,22 18,18 Q 27,14 36,18 Z" fill="none" stroke="${ivory}" stroke-width="0.9" opacity="0.72"/>
    </pattern>
  </defs>
  <rect x="0" y="0" width="${WIDTH}" height="${HEIGHT}" fill="#FFFFFF"/>
  <!-- Crisp outer border line -->
  <rect x="${m}" y="${m}" width="${bw}" height="${bh}" rx="12" fill="${crimson}" stroke="${deepCrimson}" stroke-width="3"/>
  <rect x="${m + 7}" y="${m + 7}" width="${bw - 14}" height="${bh - 14}" rx="7" fill="url(#dalNegroLattice)" stroke="${ivory}" stroke-width="2.2"/>
  <rect x="${m + 14}" y="${m + 14}" width="${bw - 28}" height="${bh - 28}" rx="4" fill="none" stroke="${ivory}" stroke-width="1.2" opacity="0.85"/>
</svg>`;
  return renderSvgBuffer(svg);
}

/**
 * Generates one face of the Texas Hold'em Jumbo Index framed deck.
 * For court cards and jokers, [sourcePixels] provides the CC0 Fomin card render (520x781 RGB).
 */
export async function renderTexasCard(face, sourcePixels) {
  if (face === "back") return renderTexasBack();
  if (face === "joker_0" || face === "joker_1") return renderJokerCard(face, sourcePixels);

  const [suit, rank] = face.split("_");
  if (rank === "jack" || rank === "queen" || rank === "king") {
    return renderCourtCard(suit, rank, sourcePixels);
  }

  const center = rank === "ace" ? aceCenter(suit) : numberPips(suit, rank);
  const svg = wrapSvg(`
    ${jumboIndices(suit, rank)}
    ${innerFrameSvg()}
    ${center}
  `);
  return renderSvgBuffer(svg);
}
