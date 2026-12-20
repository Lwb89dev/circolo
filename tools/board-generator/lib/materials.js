// Procedural realistic material shaders for the 7 Circolo 40 board styles.
// Every pixel is computed mathematically in JS — zero imagegen, zero stock textures.

import { clamp, fbm2, hash2, hexRgb, lerp, mixRgb, ridgedFbm2, smoothstep, valueNoise2, voronoi2 } from "./noise.js";

export const BOARD_STYLES = [
  "endgrain_walnut_maple",
  "carrara_nero_marble",
  "verde_alpi_travertine",
  "mahogany_boxwood",
  "slate_alabaster",
  "ebony_olivewood",
  "leather_brass",
];

// ============================================================================
// 1. AMERICAN WALNUT & HARD MAPLE ENDGRAIN (Acero e Noce Americano Endgrain)
// ============================================================================
// Authentic end-grain woodworking: each glued block is cut across the tree trunk,
// showing curved concentric annual growth rings around an off-block pith center,
// fine radial medullary rays, ring-porous walnut earlywood vessels, and natural
// plank-to-plank heartwood color variation.
function sampleEndgrainWood(u, v, blockIdX, blockIdY, isDark) {
  const seed = isDark ? 701 : 307;
  const h0 = hash2(blockIdX, blockIdY, seed);
  const h1 = hash2(blockIdX, blockIdY, seed + 17);
  const h2 = hash2(blockIdX, blockIdY, seed + 53);
  const h3 = hash2(blockIdX, blockIdY, seed + 89);

  // Place tree pith outside the block in one of 4 quadrants for realistic sweeping arcs.
  const angle = h0 * Math.PI * 2;
  const dist = 0.85 + h1 * 1.45;
  const pithX = 0.5 + Math.cos(angle) * dist;
  const pithY = 0.5 + Math.sin(angle) * dist;

  const dx = u - pithX;
  const dy = v - pithY;
  const r = Math.hypot(dx, dy);
  const theta = Math.atan2(dy, dx);

  // Organic growth-ring wobble (trees do not grow in perfect circles).
  const warp = (fbm2(u * 3.1 + h2 * 13, v * 3.1 + h3 * 13, 3, seed + 5) - 0.5) * 0.14
    + Math.sin(theta * 3 + h0 * 6.28) * 0.025;

  // Ring frequency: maple has slightly tighter rings, walnut slightly broader & richer.
  const ringFreq = isDark ? (9.5 + h2 * 4.5) : (11.5 + h2 * 5.0);
  const ringPhase = (r + warp) * ringFreq;
  const frac = ringPhase - Math.floor(ringPhase);

  // Asymmetric ring profile: wide earlywood transitioning sharply into dense dark latewood.
  const latewood = smoothstep(0.62, 0.90, frac) * (1 - smoothstep(0.92, 1.0, frac));
  const softBand = smoothstep(0.35, 0.85, frac);

  // Medullary rays radiating outward from pith center (signature feature of end-grain wood!).
  const rayNoise = valueNoise2(theta * (isDark ? 34 : 44) + h1 * 50, r * 2.6 + h3 * 20, seed + 41);
  const rayStreak = smoothstep(0.68, 0.95, rayNoise);

  // End-grain open pores (American Black Walnut is semi-ring-porous: tiny dark vessel dots along earlywood).
  const poreGrid = valueNoise2(u * 48 + h0 * 30, v * 48 + h1 * 30, seed + 91);
  const earlyZone = 1 - smoothstep(0.18, 0.55, frac);
  const pore = isDark
    ? smoothstep(0.74, 0.92, poreGrid) * (0.45 + 0.55 * earlyZone)
    : smoothstep(0.84, 0.96, poreGrid) * 0.22;

  // Subtle heartwood tone variation per glued butcher-block cube.
  const blockTone = (h3 - 0.5) * 0.14;
  const microGrain = (fbm2(u * 26 + h2 * 10, v * 26 + h0 * 10, 2, seed + 113) - 0.5) * 0.06;

  let col;
  if (isDark) {
    // American Black Walnut endgrain: rich dark chocolate-espresso with warm umber rings.
    const earlyCol = hexRgb("#5C3D2B");
    const midCol = hexRgb("#42291C");
    const lateCol = hexRgb("#25150D");
    const rayCol = hexRgb("#704D37");
    col = mixRgb(earlyCol, midCol, softBand * 0.75);
    col = mixRgb(col, lateCol, latewood * 0.88);
    col = mixRgb(col, rayCol, rayStreak * 0.28);
    col = mixRgb(col, [18, 10, 6], pore * 0.55);
  } else {
    // Hard Maple endgrain: luminous creamy honey-blonde with warm caramel growth rings.
    const earlyCol = hexRgb("#EBD7B3");
    const midCol = hexRgb("#DFC394");
    const lateCol = hexRgb("#BC905B");
    const rayCol = hexRgb("#F4E5C8");
    col = mixRgb(earlyCol, midCol, softBand * 0.65);
    col = mixRgb(col, lateCol, latewood * 0.78);
    col = mixRgb(col, rayCol, rayStreak * 0.34);
    col = mixRgb(col, hexRgb("#B08856"), pore * 0.32);
  }

  const toneMult = 1 + blockTone + microGrain;
  const height = 0.5 - latewood * 0.08 - pore * (isDark ? 0.22 : 0.07) + rayStreak * 0.04;
  return {
    r: clamp(col[0] * toneMult, 0, 255),
    g: clamp(col[1] * toneMult, 0, 255),
    b: clamp(col[2] * toneMult, 0, 255),
    height,
    spec: isDark ? 0.22 : 0.20,
    rough: isDark ? 0.38 : 0.34,
  };
}

// Long-grain solid walnut for endgrain board mitered outer frame.
function sampleLongGrainWood(x, y, darkHex, midHex, lightHex, seed, stretchX = 2.8, stretchY = 26) {
  const n = fbm2(x * stretchX, y * 1.6, 4, seed);
  const w = Math.sin((x * 48 + n * 4.2) * Math.PI);
  const grain = 0.5 + 0.5 * w;
  const fine = fbm2(x * 78, y * 5.5, 3, seed + 37);
  const pore = smoothstep(0.74, 0.93, valueNoise2(x * 110, y * 12, seed + 61));

  const cDark = hexRgb(darkHex);
  const cMid = hexRgb(midHex);
  const cLight = hexRgb(lightHex);
  let col = mixRgb(cDark, cMid, smoothstep(0.15, 0.78, grain));
  col = mixRgb(col, cLight, smoothstep(0.62, 0.98, grain) * 0.52 + (fine - 0.5) * 0.18);
  col = mixRgb(col, cDark, pore * 0.48);
  return {
    r: clamp(col[0], 0, 255),
    g: clamp(col[1], 0, 255),
    b: clamp(col[2], 0, 255),
    height: 0.5 - pore * 0.10 + (grain - 0.5) * 0.035,
    spec: 0.26,
    rough: 0.30,
  };
}

// ============================================================================
// 2. CARRARA WHITE & NERO MARQUINA MARBLE
// ============================================================================
function sampleCarraraNero(u, v, bx, by, isDark) {
  const seed = isDark ? 911 : 419;
  const ox = hash2(bx, by, seed) * 19.3;
  const oy = hash2(bx, by, seed + 23) * 19.3;
  const px = u * 2.1 + ox;
  const py = v * 2.1 + oy;

  // Domain-warped marble coordinates for realistic geological veining.
  const qx = fbm2(px, py, 4, seed + 1);
  const qy = fbm2(px + 5.2, py + 1.3, 4, seed + 11);
  const wx = px + (qx - 0.5) * 2.3;
  const wy = py + (qy - 0.5) * 2.3;

  const baseNoise = fbm2(wx * 1.4, wy * 1.4, 4, seed + 29);

  if (isDark) {
    // Nero Marquina: deep obsidian black with crisp bright white calcite fissures.
    const ridge1 = ridgedFbm2(wx * 1.6 + wy * 0.9, wy * 1.5 - wx * 0.5, 4, seed + 43);
    const vein = smoothstep(0.84, 0.965, ridge1);
    const fineVein = smoothstep(0.87, 0.975, ridgedFbm2(wx * 3.1, wy * 3.1, 3, seed + 71));
    const base = mixRgb(hexRgb("#15171A"), hexRgb("#24282E"), baseNoise * 0.7);
    let col = mixRgb(base, hexRgb("#B4B8BE"), fineVein * 0.45);
    col = mixRgb(col, hexRgb("#ECEEF0"), vein * 0.86);
    return {
      r: col[0], g: col[1], b: col[2],
      height: 0.52 - vein * 0.03,
      spec: 0.52,
      rough: 0.14,
    };
  } else {
    // White Carrara: luminous cool ivory-white with feathery grey mineral veins.
    const cloud = fbm2(wx * 1.1, wy * 1.1, 4, seed + 59);
    const ridge = ridgedFbm2(wx * 1.3 + wy * 0.7, wy * 1.3 - wx * 0.4, 4, seed + 83);
    const softVein = smoothstep(0.68, 0.92, ridge);
    const darkVein = smoothstep(0.84, 0.96, ridge);
    let col = mixRgb(hexRgb("#F0EEE9"), hexRgb("#DEDCD6"), cloud * 0.75);
    col = mixRgb(col, hexRgb("#A8ACB2"), softVein * 0.45);
    col = mixRgb(col, hexRgb("#767B84"), darkVein * 0.55);
    return {
      r: col[0], g: col[1], b: col[2],
      height: 0.52 - darkVein * 0.02,
      spec: 0.48,
      rough: 0.16,
    };
  }
}

// ============================================================================
// 3. VERDE ALPI MARBLE & ROMAN TRAVERTINE
// ============================================================================
function sampleVerdeTravertine(u, v, bx, by, isDark) {
  const seed = isDark ? 1201 : 617;
  const ox = hash2(bx, by, seed) * 17.7;
  const oy = hash2(bx, by, seed + 31) * 17.7;

  if (isDark) {
    // Verde Alpi: deep Alpine serpentine emerald with dramatic jade & white veins.
    const px = u * 2.2 + ox;
    const py = v * 2.2 + oy;
    const qx = fbm2(px, py, 4, seed + 3);
    const qy = fbm2(px + 3.8, py + 2.1, 4, seed + 19);
    const wx = px + (qx - 0.5) * 2.6;
    const wy = py + (qy - 0.5) * 2.6;
    const body = fbm2(wx * 1.5, wy * 1.5, 4, seed + 41);
    const jadeRidge = ridgedFbm2(wx * 1.4, wy * 1.4, 4, seed + 67);
    const whiteVein = smoothstep(0.84, 0.96, jadeRidge);
    const jadeSwirl = smoothstep(0.55, 0.85, jadeRidge);

    let col = mixRgb(hexRgb("#0E291D"), hexRgb("#1F4B37"), body);
    col = mixRgb(col, hexRgb("#4C8266"), jadeSwirl * 0.52);
    col = mixRgb(col, hexRgb("#DCE5DD"), whiteVein * 0.82);
    return {
      r: col[0], g: col[1], b: col[2],
      height: 0.52 - whiteVein * 0.03,
      spec: 0.50,
      rough: 0.15,
    };
  } else {
    // Roman Travertine: warm limestone ivory with horizontal sedimentary strata & micro-pores.
    const px = u * 1.8 + ox;
    const py = v * 1.8 + oy;
    const warp = (fbm2(px * 1.2, py * 1.2, 3, seed + 9) - 0.5) * 0.35;
    const band = Math.sin((py * 5.2 + px * 0.8 + warp * 4.5) * Math.PI) * 0.5 + 0.5;
    const strata = fbm2(px * 0.9, py * 6.5, 4, seed + 27);
    const pore = smoothstep(0.79, 0.94, valueNoise2(px * 18, py * 55, seed + 53));

    let col = mixRgb(hexRgb("#ECE2CF"), hexRgb("#D8C6A7"), band * 0.55 + strata * 0.35);
    col = mixRgb(col, hexRgb("#BEA785"), pore * 0.52);
    return {
      r: col[0], g: col[1], b: col[2],
      height: 0.5 - pore * 0.12,
      spec: 0.30,
      rough: 0.28,
    };
  }
}

// ============================================================================
// 4. TOURNAMENT MAHOGANY & BOXWOOD (Mogano e Bosso Classico)
// ============================================================================
function sampleMahoganyBoxwood(u, v, bx, by, isDark) {
  const seed = isDark ? 1511 : 809;
  const ox = hash2(bx, by, seed) * 23.1;
  const oy = hash2(bx, by, seed + 13) * 23.1;
  const tone = (hash2(bx, by, seed + 47) - 0.5) * 0.08;

  if (isDark) {
    // Honduras Mahogany: rich reddish-brown ribbon stripe & cathedral grain.
    const px = u * 1.2 + ox;
    const py = v * 1.2 + oy;
    const n = fbm2(px * 1.6, py * 0.5, 4, seed + 5);
    const ribbon = Math.sin((px * 9.5 + n * 3.8) * Math.PI) * 0.5 + 0.5;
    const fine = fbm2(px * 26, py * 3.5, 3, seed + 23);
    const pore = smoothstep(0.76, 0.95, valueNoise2(px * 60, py * 12, seed + 41));

    let col = mixRgb(hexRgb("#4B1A12"), hexRgb("#762E1F"), ribbon * 0.75 + fine * 0.25);
    col = mixRgb(col, hexRgb("#94422A"), smoothstep(0.68, 0.95, ribbon) * 0.38);
    col = mixRgb(col, hexRgb("#2A0D08"), pore * 0.48);
    return {
      r: clamp(col[0] * (1 + tone), 0, 255),
      g: clamp(col[1] * (1 + tone), 0, 255),
      b: clamp(col[2] * (1 + tone), 0, 255),
      height: 0.5 - pore * 0.09,
      spec: 0.36,
      rough: 0.24,
    };
  } else {
    // Satin Boxwood / Sycamore: warm golden-honey wood with delicate silky grain.
    const px = u * 1.2 + ox;
    const py = v * 1.2 + oy;
    const n = fbm2(px * 1.3, py * 0.45, 3, seed + 11);
    const stripe = Math.sin((px * 11 + n * 3.2) * Math.PI) * 0.5 + 0.5;
    const silky = fbm2(px * 20, py * 3.0, 2, seed + 31);
    let col = mixRgb(hexRgb("#D9B87D"), hexRgb("#EAD0A0"), stripe * 0.6 + silky * 0.4);
    return {
      r: clamp(col[0] * (1 + tone), 0, 255),
      g: clamp(col[1] * (1 + tone), 0, 255),
      b: clamp(col[2] * (1 + tone), 0, 255),
      height: 0.5 + (stripe - 0.5) * 0.03,
      spec: 0.32,
      rough: 0.26,
    };
  }
}

// ============================================================================
// 5. LIGURIAN SLATE & ALABASTER (Ardesia e Alabastro)
// ============================================================================
function sampleSlateAlabaster(u, v, bx, by, isDark) {
  const seed = isDark ? 1823 : 1013;
  const ox = hash2(bx, by, seed) * 15.1;
  const oy = hash2(bx, by, seed + 29) * 15.1;

  if (isDark) {
    // Honed blue-charcoal Ligurian slate with subtle natural cleft layers.
    const px = u * 2.5 + ox;
    const py = v * 2.5 + oy;
    const cleft = fbm2(px * 1.6, py * 2.4, 4, seed + 7);
    const micro = fbm2(px * 9, py * 9, 3, seed + 19);
    const fleck = smoothstep(0.87, 0.98, valueNoise2(px * 28, py * 28, seed + 43));

    let col = mixRgb(hexRgb("#202831"), hexRgb("#33404D"), cleft * 0.72 + micro * 0.28);
    col = mixRgb(col, hexRgb("#566675"), fleck * 0.35);
    return {
      r: col[0], g: col[1], b: col[2],
      height: 0.45 + cleft * 0.18 + micro * 0.06,
      spec: 0.14,
      rough: 0.52,
    };
  } else {
    // Milky translucent Alabaster: cool luminous pearl-stone with cloudy inner depth.
    const px = u * 2.0 + ox;
    const py = v * 2.0 + oy;
    const qx = fbm2(px, py, 3, seed + 13);
    const qy = fbm2(px + 2.7, py + 4.1, 3, seed + 37);
    const cloud = fbm2(px + qx * 1.4, py + qy * 1.4, 4, seed + 59);
    const wisp = smoothstep(0.62, 0.88, fbm2(px * 2.5 + qx, py * 2.5 + qy, 3, seed + 71));

    let col = mixRgb(hexRgb("#C9D3DC"), hexRgb("#E5EBF0"), cloud);
    col = mixRgb(col, hexRgb("#F5F8FA"), wisp * 0.42);
    return {
      r: col[0], g: col[1], b: col[2],
      height: 0.51 + (cloud - 0.5) * 0.03,
      spec: 0.38,
      rough: 0.22,
    };
  }
}

// ============================================================================
// 6. MACASSAR EBONY & MEDITERRANEAN OLIVEWOOD (Ebano e Ulivo Mediterraneo)
// ============================================================================
function sampleEbonyOlivewood(u, v, bx, by, isDark) {
  const seed = isDark ? 2111 : 1319;
  const ox = hash2(bx, by, seed) * 21.4;
  const oy = hash2(bx, by, seed + 17) * 21.4;

  if (isDark) {
    // Macassar Ebony: dense silky near-black with faint espresso-bronze streaks.
    const px = u * 1.4 + ox;
    const py = v * 1.4 + oy;
    const n = fbm2(px * 2.0, py * 0.5, 3, seed + 3);
    const streak = smoothstep(0.62, 0.90, Math.sin((px * 13 + n * 4.5) * Math.PI) * 0.5 + 0.5);
    const fine = fbm2(px * 30, py * 4, 2, seed + 29);

    let col = mixRgb(hexRgb("#151211"), hexRgb("#28201B"), fine * 0.65);
    col = mixRgb(col, hexRgb("#463125"), streak * 0.52);
    return {
      r: col[0], g: col[1], b: col[2],
      height: 0.51 + (fine - 0.5) * 0.03,
      spec: 0.34,
      rough: 0.24,
    };
  } else {
    // Italian Olivewood: wild swirling golden-amber figure with dark umber marbling!
    const px = u * 1.9 + ox;
    const py = v * 1.9 + oy;
    const qx = fbm2(px * 1.1, py * 1.1, 4, seed + 7);
    const qy = fbm2(px * 1.1 + 4.3, py * 1.1 + 2.9, 4, seed + 23);
    const swirl = Math.sin(((px + qx * 2.1) * 5.5 + (py + qy * 2.1) * 2.2) * Math.PI) * 0.5 + 0.5;
    const figure = smoothstep(0.66, 0.92, swirl);
    const deepBand = smoothstep(0.83, 0.97, swirl);

    let col = mixRgb(hexRgb("#DFB66E"), hexRgb("#C69348"), fbm2(px * 2, py * 2, 3, seed + 41));
    col = mixRgb(col, hexRgb("#7A4D22"), figure * 0.68);
    col = mixRgb(col, hexRgb("#4B2B11"), deepBand * 0.60);
    return {
      r: col[0], g: col[1], b: col[2],
      height: 0.5 - deepBand * 0.05,
      spec: 0.32,
      rough: 0.26,
    };
  }
}

// ============================================================================
// 7. FLORENTINE COGNAC LEATHER & ANTIQUE BRASS (Cuoio Cognac e Ottone)
// ============================================================================
function sampleLeatherBrass(u, v, bx, by, isDark) {
  const seed = isDark ? 2417 : 1613;
  const px = u * 18 + bx * 17.3;
  const py = v * 18 + by * 17.3;

  // Voronoi cellular pebbles for authentic full-grain Florentine leather!
  const [f1, edge] = voronoi2(px, py, seed);
  const pebble = smoothstep(0.03, 0.22, edge); // dome height of each leather pebble
  const crease = 1 - pebble;
  const patina = fbm2(u * 2.5 + bx * 3.1, v * 2.5 + by * 3.1, 3, seed + 31);

  if (isDark) {
    // Deep oxblood / espresso leather.
    let col = mixRgb(hexRgb("#321215"), hexRgb("#4E1E22"), patina * 0.75 + pebble * 0.25);
    col = mixRgb(col, hexRgb("#1B080A"), crease * 0.62);
    return {
      r: col[0], g: col[1], b: col[2],
      height: 0.35 + pebble * 0.32 - f1 * 0.08,
      spec: 0.24,
      rough: 0.38,
    };
  } else {
    // Warm Florentine cognac saddle leather.
    let col = mixRgb(hexRgb("#B9743E"), hexRgb("#D18D52"), patina * 0.65 + pebble * 0.35);
    col = mixRgb(col, hexRgb("#75421D"), crease * 0.55);
    return {
      r: col[0], g: col[1], b: col[2],
      height: 0.35 + pebble * 0.32 - f1 * 0.08,
      spec: 0.22,
      rough: 0.40,
    };
  }
}

export function sampleStyleSquare(style, u, v, bx, by, isDark) {
  switch (style) {
    case "endgrain_walnut_maple": return sampleEndgrainWood(u, v, bx, by, isDark);
    case "carrara_nero_marble": return sampleCarraraNero(u, v, bx, by, isDark);
    case "verde_alpi_travertine": return sampleVerdeTravertine(u, v, bx, by, isDark);
    case "mahogany_boxwood": return sampleMahoganyBoxwood(u, v, bx, by, isDark);
    case "slate_alabaster": return sampleSlateAlabaster(u, v, bx, by, isDark);
    case "ebony_olivewood": return sampleEbonyOlivewood(u, v, bx, by, isDark);
    case "leather_brass": return sampleLeatherBrass(u, v, bx, by, isDark);
    default: throw new Error(`Unknown style: ${style}`);
  }
}

export function sampleStyleFrame(style, nx, ny, horizontal) {
  // nx, ny in [0..1] across board; orient wood grain along the frame bar.
  const gx = horizontal ? ny : nx;
  const gy = horizontal ? nx : ny;
  switch (style) {
    case "endgrain_walnut_maple":
      return sampleLongGrainWood(gx, gy, "#24140C", "#3F2619", "#5B3B28", 5001);
    case "carrara_nero_marble":
      return sampleCarraraNero(nx * 2.5, ny * 2.5, 9, 9, true);
    case "verde_alpi_travertine":
      return sampleLongGrainWood(gx, gy, "#1D1A15", "#352D23", "#4F4232", 5003);
    case "mahogany_boxwood":
      return sampleLongGrainWood(gx, gy, "#300F0A", "#521D14", "#712B1E", 5005);
    case "slate_alabaster": {
      const s = sampleSlateAlabaster(nx * 2, ny * 2, 7, 7, true);
      return { ...s, r: s.r * 0.78, g: s.g * 0.80, b: s.b * 0.84 };
    }
    case "ebony_olivewood":
      return sampleLongGrainWood(gx, gy, "#100D0C", "#1D1714", "#33251D", 5009);
    case "leather_brass": {
      const l = sampleLeatherBrass(nx * 4, ny * 4, 3, 3, true);
      return { ...l, r: l.r * 0.75, g: l.g * 0.72, b: l.b * 0.72 };
    }
    default:
      throw new Error(`Unknown style: ${style}`);
  }
}

export function styleAccentRgb(style) {
  switch (style) {
    case "endgrain_walnut_maple": return hexRgb("#D8B474"); // brass / maple fillet
    case "carrara_nero_marble": return hexRgb("#C9A962");   // antique gold pinstripe
    case "verde_alpi_travertine": return hexRgb("#C5A467"); // burnished bronze-gold
    case "mahogany_boxwood": return hexRgb("#DFBE84");      // boxwood marquetry inlay
    case "slate_alabaster": return hexRgb("#8F9DAA");       // brushed pewter
    case "ebony_olivewood": return hexRgb("#CFA058");       // olivewood fillet
    case "leather_brass": return hexRgb("#D3AC5F");         // gold tooling & brass
    default: return hexRgb("#C9A962");
  }
}

// Backgammon field bed material (neutral-rich surface so both light & dark points pop).
export function sampleBackgammonField(style, nx, ny) {
  switch (style) {
    case "endgrain_walnut_maple": {
      // Subtle quilted / butcher-block medium warm walnut-maple tone bed (honey oak/butternut)
      // so both cream maple points and deep American walnut points have gorgeous contrast!
      const bx = Math.floor(nx * 12);
      const by = Math.floor(ny * 8);
      const u = (nx * 12) - bx;
      const v = (ny * 8) - by;
      const s = sampleEndgrainWood(u, v, bx + 40, by + 40, false);
      // Warm toasted amber-walnut midtone endgrain bed
      return {
        r: clamp(s.r * 0.62, 0, 255),
        g: clamp(s.g * 0.56, 0, 255),
        b: clamp(s.b * 0.49, 0, 255),
        height: s.height,
        spec: 0.18,
        rough: 0.42,
      };
    }
    case "carrara_nero_marble": {
      const s = sampleCarraraNero(nx * 3.5, ny * 2.5, 13, 5, false);
      return { r: s.r * 0.56, g: s.g * 0.57, b: s.b * 0.59, height: s.height, spec: 0.36, rough: 0.22 };
    }
    case "verde_alpi_travertine": {
      const s = sampleVerdeTravertine(nx * 2.8, ny * 2.2, 21, 7, false);
      return { r: s.r * 0.58, g: s.g * 0.57, b: s.b * 0.52, height: s.height, spec: 0.24, rough: 0.34 };
    }
    case "mahogany_boxwood": {
      // Traditional club baize green felt with warm weave inside mahogany frame!
      const weave = (Math.sin(nx * 640) * Math.sin(ny * 480)) * 0.03 + (fbm2(nx * 40, ny * 30, 3, 777) - 0.5) * 0.08;
      const c = hexRgb("#1F4B38");
      return {
        r: clamp(c[0] * (1 + weave), 0, 255),
        g: clamp(c[1] * (1 + weave), 0, 255),
        b: clamp(c[2] * (1 + weave), 0, 255),
        height: 0.45 + weave,
        spec: 0.06,
        rough: 0.85,
      };
    }
    case "slate_alabaster": {
      const s = sampleSlateAlabaster(nx * 3, ny * 2.2, 31, 11, true);
      return { r: s.r * 1.45, g: s.g * 1.45, b: s.b * 1.48, height: s.height, spec: 0.16, rough: 0.48 };
    }
    case "ebony_olivewood": {
      const s = sampleLongGrainWood(ny, nx, "#3E2A1A", "#573D26", "#6D4F32", 6011);
      return { ...s, spec: 0.22, rough: 0.36 };
    }
    case "leather_brass": {
      // Deep emerald-forest / charcoal-espresso pebbled Florentine leather bed!
      const [f1, edge] = voronoi2(nx * 140, ny * 105, 8821);
      const peb = smoothstep(0.03, 0.22, edge);
      const pat = fbm2(nx * 6, ny * 5, 3, 8831);
      let col = mixRgb(hexRgb("#26352E"), hexRgb("#374C42"), pat * 0.7 + peb * 0.3);
      col = mixRgb(col, hexRgb("#151E1A"), (1 - peb) * 0.55);
      return { r: col[0], g: col[1], b: col[2], height: 0.35 + peb * 0.25 - f1 * 0.06, spec: 0.18, rough: 0.45 };
    }
    default:
      throw new Error(`Unknown style: ${style}`);
  }
}
