// Pure-JS 3D SDF Raymarcher for Circolo 40 board game pieces:
// - 12 Staunton 3D Chess pieces (White & Black: K, Q, R, B, N, P)
// - 4 3D Dama pieces (White & Black: Man & Crowned Double-Tier King)
// - 2 3D Backgammon concave checkers (White & Black)
// - 6 3D Rounded-Cube Dice (1..6)

import { clamp, fbm2, hexRgb, lerp, mixRgb, smoothstep } from "./noise.js";

// --- 3D vector helpers ---
function vlen(x, y, z) { return Math.hypot(x, y, z); }
function vdot(ax, ay, az, bx, by, bz) { return ax * bx + ay * by + az * bz; }
function vnorm(x, y, z) {
  const l = Math.hypot(x, y, z) || 1;
  return [x / l, y / l, z / l];
}

// --- SDF primitives ---
function sdSphere(px, py, pz, cx, cy, cz, r) {
  return Math.hypot(px - cx, py - cy, pz - cz) - r;
}

function sdEllipsoid(px, py, pz, cx, cy, cz, rx, ry, rz) {
  const x = (px - cx) / rx;
  const y = (py - cy) / ry;
  const z = (pz - cz) / rz;
  const k0 = Math.hypot(x, y, z);
  if (k0 < 1e-6) return -Math.min(rx, ry, rz);
  const k1 = Math.hypot(x / rx, y / ry, z / rz);
  return k0 * (k0 - 1.0) / k1;
}

function sdCapsule(px, py, pz, ax, ay, az, bx, by, bz, r) {
  const pax = px - ax, pay = py - ay, paz = pz - az;
  const bax = bx - ax, bay = by - ay, baz = bz - az;
  const h = clamp((pax * bax + pay * bay + paz * baz) / (bax * bax + bay * bay + baz * baz + 1e-9), 0, 1);
  return Math.hypot(pax - bax * h, pay - bay * h, paz - baz * h) - r;
}

function sdTaperedCapsule(px, py, pz, ax, ay, az, bx, by, bz, ra, rb) {
  const pax = px - ax, pay = py - ay, paz = pz - az;
  const bax = bx - ax, bay = by - ay, baz = bz - az;
  const h = clamp((pax * bax + pay * bay + paz * baz) / (bax * bax + bay * bay + baz * baz + 1e-9), 0, 1);
  const r = lerp(ra, rb, h);
  return Math.hypot(pax - bax * h, pay - bay * h, paz - baz * h) - r;
}

function sdBox(px, py, pz, cx, cy, cz, bx, by, bz, r = 0) {
  const dx = Math.abs(px - cx) - bx;
  const dy = Math.abs(py - cy) - by;
  const dz = Math.abs(pz - cz) - bz;
  return Math.hypot(Math.max(dx, 0), Math.max(dy, 0), Math.max(dz, 0)) + Math.min(Math.max(dx, Math.max(dy, dz)), 0) - r;
}

function sdCylinder(px, py, pz, y0, y1, r, bevel = 0) {
  const dr = Math.hypot(px, pz) - (r - bevel);
  const cy = (y0 + y1) * 0.5;
  const hy = (y1 - y0) * 0.5 - bevel;
  const dy = Math.abs(py - cy) - hy;
  return Math.hypot(Math.max(dr, 0), Math.max(dy, 0)) + Math.min(Math.max(dr, dy), 0) - bevel;
}

function smin(a, b, k) {
  const h = clamp(0.5 + 0.5 * (b - a) / k, 0, 1);
  return lerp(b, a, h) - k * h * (1 - h);
}

function smax(a, b, k) {
  return -smin(-a, -b, k);
}

// Signed distance to a lathe surface of revolution defined by piecewise-linear profile [(y, radius), ...]
function sdLathe(px, py, pz, profile, round = 0.015) {
  const r = Math.hypot(px, pz);
  let minD2 = 1e9;
  let inside = false;
  const n = profile.length;
  for (let i = 0; i < n - 1; i++) {
    const y0 = profile[i][0], r0 = profile[i][1];
    const y1 = profile[i + 1][0], r1 = profile[i + 1][1];
    const dy = y1 - y0;
    const dr = r1 - r0;
    const t = clamp(((py - y0) * dy + (r - r0) * dr) / (dy * dy + dr * dr + 1e-9), 0, 1);
    const cy = y0 + dy * t;
    const cr = r0 + dr * t;
    const d2 = (py - cy) * (py - cy) + (r - cr) * (r - cr);
    if (d2 < minD2) minD2 = d2;

    if ((py >= y0 && py < y1) || (py >= y1 && py < y0)) {
      const rx = r0 + ((py - y0) / (y1 - y0)) * (r1 - r0);
      if (r < rx) inside = !inside;
    }
  }
  // Check top and bottom caps
  const yBot = profile[0][0], rBot = profile[0][1];
  const yTop = profile[n - 1][0], rTop = profile[n - 1][1];
  if (r <= rBot) {
    const d2 = (py - yBot) * (py - yBot);
    if (d2 < minD2) minD2 = d2;
  }
  if (r <= rTop) {
    const d2 = (py - yTop) * (py - yTop);
    if (d2 < minD2) minD2 = d2;
  }
  const dist = Math.sqrt(minD2);
  return (inside ? -dist : dist) - round;
}

// ============================================================================
// CHESS PIECE 3D PROFILES & SDFs (y = 0 is board surface, height ~ 1.4 .. 2.35)
// ============================================================================
const PAWN_PROFILE = [
  [0.00, 0.56], [0.06, 0.57], [0.14, 0.52], [0.22, 0.44],
  [0.27, 0.47], [0.33, 0.36], [0.55, 0.25], [0.85, 0.19],
  [0.95, 0.29], [1.02, 0.30], [1.07, 0.20], [1.14, 0.24],
];

const ROOK_PROFILE = [
  [0.00, 0.62], [0.07, 0.63], [0.16, 0.56], [0.25, 0.47],
  [0.31, 0.50], [0.38, 0.39], [0.75, 0.31], [1.14, 0.28],
  [1.22, 0.38], [1.28, 0.42], [1.34, 0.45], [1.62, 0.46],
  [1.64, 0.26], [1.46, 0.25],
];

const BISHOP_PROFILE = [
  [0.00, 0.62], [0.07, 0.63], [0.16, 0.56], [0.24, 0.46],
  [0.30, 0.49], [0.37, 0.36], [0.74, 0.24], [1.08, 0.19],
  [1.16, 0.34], [1.23, 0.35], [1.28, 0.23], [1.45, 0.34],
  [1.65, 0.32], [1.82, 0.18], [1.91, 0.06],
];

const QUEEN_PROFILE = [
  [0.00, 0.66], [0.08, 0.67], [0.18, 0.59], [0.27, 0.49],
  [0.33, 0.53], [0.40, 0.39], [0.82, 0.26], [1.24, 0.21],
  [1.33, 0.37], [1.40, 0.39], [1.46, 0.26], [1.54, 0.32],
  [1.70, 0.38], [1.88, 0.46], [1.92, 0.28], [1.84, 0.02],
];

const KING_PROFILE = [
  [0.00, 0.68], [0.08, 0.69], [0.18, 0.61], [0.28, 0.51],
  [0.34, 0.55], [0.42, 0.41], [0.86, 0.27], [1.32, 0.22],
  [1.42, 0.39], [1.50, 0.41], [1.56, 0.28], [1.64, 0.34],
  [1.82, 0.42], [2.00, 0.44], [2.06, 0.34], [2.10, 0.14],
];

const KNIGHT_BASE_PROFILE = [
  [0.00, 0.62], [0.07, 0.63], [0.16, 0.56], [0.25, 0.46],
  [0.31, 0.49], [0.39, 0.42], [0.46, 0.40],
];

function chessSdf(kind, px, py, pz) {
  switch (kind) {
    case "p": {
      const body = sdLathe(px, py, pz, PAWN_PROFILE, 0.014);
      const head = sdSphere(px, py, pz, 0, 1.33, 0, 0.29);
      return { d: smin(body, head, 0.05), mat: 0 };
    }
    case "r": {
      let d = sdLathe(px, py, pz, ROOK_PROFILE, 0.012);
      // Carve 5 authentic battlements around the crown (y > 1.46)
      if (py > 1.42) {
        const ang = Math.atan2(pz, px);
        const seg = ((ang + Math.PI) / (2 * Math.PI)) * 5;
        const f = Math.abs((seg - Math.floor(seg)) - 0.5);
        const notchW = (0.20 - f) * Math.hypot(px, pz) * 1.25;
        const notchY = py - 1.47;
        const notch = Math.min(notchW, notchY);
        d = smax(d, notch, 0.018);
      }
      return { d, mat: 0 };
    }
    case "b": {
      let d = sdLathe(px, py, pz, BISHOP_PROFILE, 0.014);
      const finial = sdSphere(px, py, pz, 0, 1.98, 0, 0.11);
      d = smin(d, finial, 0.03);
      // Iconic diagonal Staunton mitre notch carved on right-front side
      const sx = (px - 0.12) * 0.72 + (py - 1.62) * 0.69;
      const sy = -(px - 0.12) * 0.69 + (py - 1.62) * 0.72;
      const slot = sdBox(sx, sy, pz, 0, 0, 0, 0.26, 0.048, 0.45, 0.01);
      d = smax(d, -slot, 0.02);
      return { d, mat: 0 };
    }
    case "q": {
      let d = sdLathe(px, py, pz, QUEEN_PROFILE, 0.012);
      // 8 scalloped royal coronet tips with pearl beads
      const ang = Math.atan2(pz, px);
      const r = Math.hypot(px, pz);
      const wave = Math.cos(ang * 8);
      if (py > 1.72 && r > 0.26) {
        const cut = (py - (1.84 + 0.095 * wave));
        d = smax(d, cut, 0.016);
      }
      // Crown dome + top orb finial
      const dome = sdEllipsoid(px, py, pz, 0, 1.88, 0, 0.30, 0.18, 0.30);
      const orb = sdSphere(px, py, pz, 0, 2.12, 0, 0.115);
      d = smin(d, dome, 0.04);
      d = smin(d, orb, 0.025);
      // Tiny pearl tips around coronet
      const idx = Math.round(ang / (Math.PI / 4));
      const pAng = idx * (Math.PI / 4);
      const pearl = sdSphere(px, py, pz, Math.cos(pAng) * 0.43, 1.96, Math.sin(pAng) * 0.43, 0.055);
      d = smin(d, pearl, 0.02);
      return { d, mat: 0 };
    }
    case "k": {
      let d = sdLathe(px, py, pz, KING_PROFILE, 0.012);
      const cap = sdEllipsoid(px, py, pz, 0, 2.04, 0, 0.36, 0.13, 0.36);
      d = smin(d, cap, 0.04);
      // Iconic 3D Staunton cross finial
      const vBar = sdBox(px, py, pz, 0, 2.31, 0, 0.062, 0.22, 0.062, 0.016);
      const hBar = sdBox(px, py, pz, 0, 2.35, 0, 0.18, 0.058, 0.062, 0.016);
      const cross = smin(vBar, hBar, 0.02);
      d = smin(d, cross, 0.03);
      return { d, mat: 0 };
    }
    case "n": {
      // Sculpted 3D Staunton Horse facing slightly left-front (-x, +z)
      const base = sdLathe(px, py, pz, KNIGHT_BASE_PROFILE, 0.015);
      // Rotate horse slightly (16 deg) for heroic 3/4 sculptural view
      const ca = Math.cos(0.24), sa = Math.sin(0.24);
      const hx = px * ca + pz * sa;
      const hz = -px * sa + pz * ca;
      const hy = py;

      // Arched muscular neck & chest
      const chest = sdEllipsoid(hx, hy, hz, -0.04, 0.72, 0.0, 0.36, 0.38, 0.27);
      const neckLower = sdTaperedCapsule(hx, hy, hz, 0.08, 0.52, 0, 0.14, 1.24, 0, 0.31, 0.24);
      const neckUpper = sdTaperedCapsule(hx, hy, hz, 0.14, 1.20, 0, -0.02, 1.56, 0, 0.24, 0.21);
      // Cranium & sculpted tapered muzzle pointing down-left
      const skull = sdEllipsoid(hx, hy, hz, -0.05, 1.52, 0, 0.24, 0.21, 0.18);
      const muzzle = sdTaperedCapsule(hx, hy, hz, -0.08, 1.48, 0, -0.49, 1.15, 0, 0.17, 0.115);
      const jaw = sdEllipsoid(hx, hy, hz, -0.14, 1.32, 0, 0.20, 0.14, 0.155);
      // Throat hollow cutout under jaw for crisp horse profile!
      const throatCut = sdSphere(hx, hy, hz, -0.36, 0.94, 0, 0.22);

      // Flowing carved mane crest along the back of the neck
      const mane1 = sdTaperedCapsule(hx, hy, hz, 0.36, 0.62, 0, 0.39, 1.25, 0, 0.14, 0.13);
      const mane2 = sdTaperedCapsule(hx, hy, hz, 0.38, 1.25, 0, 0.08, 1.68, 0, 0.13, 0.09);

      // Two pointed upright ears
      const earL = sdTaperedCapsule(hx, hy, hz, 0.02, 1.66, 0.09, 0.08, 1.89, 0.11, 0.068, 0.022);
      const earR = sdTaperedCapsule(hx, hy, hz, 0.02, 1.66, -0.09, 0.08, 1.89, -0.11, 0.068, 0.022);

      // Subtle brow & nostril detail
      const eyeL = sdSphere(hx, hy, hz, -0.15, 1.51, 0.165, 0.045);
      const eyeR = sdSphere(hx, hy, hz, -0.15, 1.51, -0.165, 0.045);
      const nostril = sdSphere(hx, hy, hz, -0.47, 1.19, 0.075, 0.036);

      let horse = smin(chest, neckLower, 0.12);
      horse = smin(horse, neckUpper, 0.10);
      horse = smin(horse, skull, 0.08);
      horse = smin(horse, muzzle, 0.07);
      horse = smin(horse, jaw, 0.07);
      horse = smin(horse, mane1, 0.08);
      horse = smin(horse, mane2, 0.08);
      horse = smin(horse, earL, 0.035);
      horse = smin(horse, earR, 0.035);
      horse = smax(horse, -throatCut, 0.06);
      horse = smax(horse, -eyeL, 0.015);
      horse = smax(horse, -eyeR, 0.015);
      horse = smax(horse, -nostril, 0.012);

      // Subtle mane ridges carved into back edge
      if (hx > 0.22 && hy > 0.60 && hy < 1.60) {
        horse += Math.sin(hy * 38) * 0.012 * smoothstep(0.22, 0.36, hx);
      }
      // Subtle cheek plane taper so the head looks carved rather than balloon-like
      horse = smin(base, horse, 0.06);
      return { d: horse, mat: 0 };
    }
    default:
      throw new Error(`Unknown chess piece: ${kind}`);
  }
}

// ============================================================================
// DAMA 3D PIECES (Man & Crowned Double-Tier King)
// ============================================================================
function damaSdf(isKing, px, py, pz) {
  const r = Math.hypot(px, pz);
  if (!isKing) {
    // Classic turned Italian wooden checker with concentric ridges
    let d = sdCylinder(px, py, pz, 0.0, 0.34, 0.86, 0.055);
    // Concentric lathe-turned grooves on the top surface
    if (py > 0.20) {
      const groove1 = Math.exp(-Math.pow((r - 0.64) / 0.055, 2)) * 0.048;
      const groove2 = Math.exp(-Math.pow((r - 0.45) / 0.050, 2)) * 0.042;
      const centerDish = smoothstep(0.34, 0.0, r) * 0.035;
      const topSurface = py - (0.34 - groove1 - groove2 - centerDish);
      d = smax(d, topSurface, 0.02);
    }
    // Subtle decorative horizontal turning groove around side cylinder
    const sideGroove = Math.exp(-Math.pow((py - 0.17) / 0.032, 2)) * 0.028;
    d += sideGroove * smoothstep(0.70, 0.85, r);
    return { d, mat: 0 };
  } else {
    // DAMA (King): Double-stacked 3D turned piece with brass/gold collar band & sculpted crown medallion!
    const tier1 = sdCylinder(px, py, pz, 0.00, 0.28, 0.87, 0.048);
    const goldBand = sdCylinder(px, py, pz, 0.25, 0.34, 0.84, 0.022);
    let tier2 = sdCylinder(px, py, pz, 0.31, 0.59, 0.83, 0.048);
    if (py > 0.46) {
      const outerGroove = Math.exp(-Math.pow((r - 0.63) / 0.052, 2)) * 0.045;
      const dish = smoothstep(0.54, 0.44, r) * 0.042;
      tier2 = smax(tier2, py - (0.59 - outerGroove - dish), 0.018);
    }

    // Embossed 3D golden royal crown sitting proudly inside the top recessed dish!
    let crown = 1e9;
    // Crown base bar
    crown = Math.min(crown, sdBox(px, py, pz, 0, 0.57, 0.17, 0.30, 0.045, 0.065, 0.018));
    // Three royal crown prongs radiating upward (toward -z on top face)
    crown = smin(crown, sdCapsule(px, py, pz, -0.25, 0.57, 0.16, -0.32, 0.585, -0.14, 0.048), 0.02);
    crown = smin(crown, sdCapsule(px, py, pz, 0.00, 0.57, 0.16, 0.00, 0.595, -0.22, 0.052), 0.02);
    crown = smin(crown, sdCapsule(px, py, pz, 0.25, 0.57, 0.16, 0.32, 0.585, -0.14, 0.048), 0.02);
    // Connecting crown valleys
    crown = smin(crown, sdCapsule(px, py, pz, -0.26, 0.57, 0.04, 0.26, 0.57, 0.04, 0.048), 0.02);
    // Crown jewel tips
    crown = smin(crown, sdSphere(px, py, pz, -0.32, 0.60, -0.16, 0.056), 0.015);
    crown = smin(crown, sdSphere(px, py, pz, 0.00, 0.615, -0.25, 0.062), 0.015);
    crown = smin(crown, sdSphere(px, py, pz, 0.32, 0.60, -0.16, 0.056), 0.015);

    const body = smin(tier1, tier2, 0.02);
    const gold = Math.min(goldBand, crown);
    if (gold < body) return { d: gold, mat: 1 }; // mat 1 = burnished 3D gold
    return { d: body, mat: 0 };
  }
}

// ============================================================================
// BACKGAMMON 3D CONCAVE CHECKER
// ============================================================================
function backgammonCheckerSdf(px, py, pz) {
  const r = Math.hypot(px, pz);
  let d = sdCylinder(px, py, pz, 0.0, 0.28, 0.88, 0.075);
  // Smooth luxurious concave dimple in the center (classic competition backgammon stone!)
  if (py > 0.12) {
    const dimple = smoothstep(0.68, 0.0, r) * 0.095;
    const rimRing = Math.exp(-Math.pow((r - 0.72) / 0.04, 2)) * 0.016;
    const top = py - (0.28 - dimple - rimRing);
    d = smax(d, top, 0.028);
  }
  return { d, mat: 0 };
}

// ============================================================================
// 3D ROUNDED-CUBE DIE (faces 1..6)
// ============================================================================
const DIE_PIPS = {
  1: [[0, 0]],
  2: [[-0.38, -0.38], [0.38, 0.38]],
  3: [[-0.38, -0.38], [0, 0], [0.38, 0.38]],
  4: [[-0.38, -0.38], [0.38, -0.38], [-0.38, 0.38], [0.38, 0.38]],
  5: [[-0.38, -0.38], [0.38, -0.38], [0, 0], [-0.38, 0.38], [0.38, 0.38]],
  6: [[-0.38, -0.40], [0.38, -0.40], [-0.38, 0], [0.38, 0], [-0.38, 0.40], [0.38, 0.40]],
};

function dieSdf(value, px, py, pz) {
  // Slight organic tilt around Y so two side faces catch light naturally
  const a = 0.26;
  const ca = Math.cos(a), sa = Math.sin(a);
  const rx = px * ca + pz * sa;
  const rz = -px * sa + pz * ca;
  const ry = py - 0.56;

  // Rounded cube intersection with sphere for authentic casino/backgammon bevelled corners!
  const cube = sdBox(rx, ry, rz, 0, 0, 0, 0.45, 0.45, 0.45, 0.11);
  const sphere = Math.hypot(rx, ry, rz) - 0.80;
  let d = smax(cube, sphere, 0.04);

  // Carved concave pips on top face (+Y)
  let isPip = false;
  const pips = DIE_PIPS[value];
  let minPipD = 1e9;
  for (let i = 0; i < pips.length; i++) {
    const px0 = pips[i][0] * 0.72;
    const pz0 = pips[i][1] * 0.72;
    const pd = sdSphere(rx, ry, rz, px0, 0.60, pz0, 0.115);
    if (pd < minPipD) minPipD = pd;
  }
  // Also carve 1-2 decorative pips on the visible front/right side faces for 3D authenticity!
  const frontVal = value === 6 ? 2 : (value % 6) + 1;
  for (const p of DIE_PIPS[frontVal]) {
    const pd = sdSphere(rx, ry, rz, p[0] * 0.72, p[1] * 0.72, 0.60, 0.105);
    if (pd < minPipD) minPipD = pd;
  }
  const rightVal = ((value + 2) % 6) + 1;
  for (const p of DIE_PIPS[rightVal]) {
    const pd = sdSphere(rx, ry, rz, 0.60, p[1] * 0.72, p[0] * 0.72, 0.105);
    if (pd < minPipD) minPipD = pd;
  }

  const carved = smax(d, -minPipD, 0.015);
  if (minPipD < 0.025 && carved > d - 0.005) {
    isPip = true;
  }
  return { d: carved, mat: isPip ? 2 : 0 };
}

// ============================================================================
// CORE 3D RAYMARCHING & STUDIO SHADING ENGINE
// ============================================================================
function renderPiece3D({ size, sdf, camPos, camTarget, fovScale, palette, shadowStrength = 0.52, supersample = 2 }) {
  const rgba = new Uint8Array(size * size * 4);

  // Camera basis
  const fwd = vnorm(camTarget[0] - camPos[0], camTarget[1] - camPos[1], camTarget[2] - camPos[2]);
  // Right = normalize(cross(fwd, [0, 1, 0]))
  const right = vnorm(-fwd[2], 0, fwd[0]);
  // Up = cross(right, fwd)
  const up = [
    right[1] * fwd[2] - right[2] * fwd[1],
    right[2] * fwd[0] - right[0] * fwd[2],
    right[0] * fwd[1] - right[1] * fwd[0],
  ];

  // 3-point museum studio lighting
  const keyL = vnorm(-0.56, 0.76, 0.42);
  const fillL = vnorm(0.72, 0.42, 0.55);
  const rimL = vnorm(0.28, 0.55, -0.78);

  function estimateNormal(x, y, z) {
    const e = 0.0028;
    const dx = sdf(x + e, y, z).d - sdf(x - e, y, z).d;
    const dy = sdf(x, y + e, z).d - sdf(x, y - e, z).d;
    const dz = sdf(x, y, z + e).d - sdf(x, y, z - e).d;
    return vnorm(dx, dy, dz);
  }

  function calcAO(px, py, pz, nx, ny, nz) {
    let occ = 0;
    let sca = 1.0;
    for (let i = 1; i <= 4; i++) {
      const h = 0.03 + 0.075 * i;
      const d = sdf(px + nx * h, py + ny * h, pz + nz * h).d;
      occ += (h - d) * sca;
      sca *= 0.65;
    }
    return clamp(1.0 - 2.6 * occ, 0.18, 1.0);
  }

  function softShadow(ox, oy, oz, dx, dy, dz, maxT = 3.2) {
    let res = 1.0;
    let t = 0.04;
    for (let i = 0; i < 24; i++) {
      const h = sdf(ox + dx * t, oy + dy * t, oz + dz * t).d;
      if (h < 0.002) return 0.0;
      res = Math.min(res, 5.2 * h / t);
      t += clamp(h, 0.03, 0.25);
      if (t > maxT) break;
    }
    return clamp(res, 0.0, 1.0);
  }

  function tracePixel(sx, sy) {
    // Normalized screen coordinates [-1..1]
    const ndcX = (sx / size) * 2 - 1;
    const ndcY = 1 - (sy / size) * 2;

    // Slight perspective ray (gives rich 3D foreshortening without distorting grid alignment)
    const dir = vnorm(
      fwd[0] + right[0] * ndcX * fovScale + up[0] * ndcY * fovScale,
      fwd[1] + right[1] * ndcX * fovScale + up[1] * ndcY * fovScale,
      fwd[2] + right[2] * ndcX * fovScale + up[2] * ndcY * fovScale,
    );

    let t = 0.2;
    let hit = false;
    let hitMat = 0;
    let px = 0, py = 0, pz = 0;

    for (let step = 0; step < 76; step++) {
      px = camPos[0] + dir[0] * t;
      py = camPos[1] + dir[1] * t;
      pz = camPos[2] + dir[2] * t;
      const res = sdf(px, py, pz);
      if (res.d < 0.0022) {
        hit = true;
        hitMat = res.mat;
        break;
      }
      t += res.d * 0.92;
      if (t > 14.0) break;
    }

    if (hit) {
      const [nx, ny, nz] = estimateNormal(px, py, pz);
      const ao = calcAO(px, py, pz, nx, ny, nz);
      // Ground bounce AO near y = 0
      const groundAo = lerp(0.72, 1.0, smoothstep(0.0, 0.24, py));

      const viewX = -dir[0], viewY = -dir[1], viewZ = -dir[2];
      const ndotv = clamp(vdot(nx, ny, nz, viewX, viewY, viewZ), 0, 1);
      const fresnel = Math.pow(1 - ndotv, 3.0);

      // Subtle procedural turned wood / ivory / obsidian grain on the 3D surface!
      const grainVal = fbm2(px * 4.5 + pz * 2.2, py * 6.5, 3, palette.seed) - 0.5;
      const ringVal = Math.sin(Math.hypot(px, pz) * 22 + grainVal * 4) * 0.5 + 0.5;

      let baseCol;
      let specCol;
      let specPow;
      let specStr;
      let rimStr;

      if (hitMat === 1) {
        // Burnished 3D gold/brass (Dama King crown & ring)
        baseCol = mixRgb(hexRgb("#C89B3C"), hexRgb("#F0D078"), 0.45 + grainVal * 0.5);
        specCol = [255, 244, 200];
        specPow = 48;
        specStr = 0.95;
        rimStr = 0.55;
      } else if (hitMat === 2) {
        // Painted recessed pip on die
        baseCol = palette.pipRgb || hexRgb("#1A1718");
        specCol = [255, 255, 255];
        specPow = 24;
        specStr = 0.18;
        rimStr = 0.08;
      } else {
        baseCol = mixRgb(palette.baseRgb, palette.altRgb, clamp(0.45 + grainVal * 0.9 + (ringVal - 0.5) * 0.22, 0, 1));
        specCol = palette.specRgb;
        specPow = palette.specPow;
        specStr = palette.specStr;
        rimStr = palette.rimStr;
      }

      // Diffuse lighting
      const kDiff = clamp(vdot(nx, ny, nz, keyL[0], keyL[1], keyL[2]), 0, 1);
      const fDiff = clamp(vdot(nx, ny, nz, fillL[0], fillL[1], fillL[2]), 0, 1);
      const rDiff = clamp(vdot(nx, ny, nz, rimL[0], rimL[1], rimL[2]), 0, 1);
      const hemi = 0.5 + 0.5 * ny;

      // Key Blinn-Phong specular
      const [khx, khy, khz] = vnorm(keyL[0] + viewX, keyL[1] + viewY, keyL[2] + viewZ);
      const kSpec = Math.pow(clamp(vdot(nx, ny, nz, khx, khy, khz), 0, 1), specPow);

      // Fill broad specular (keeps dark ebony pieces vividly legible in 3D!)
      const [fhx, fhy, fhz] = vnorm(fillL[0] + viewX, fillL[1] + viewY, fillL[2] + viewZ);
      const fSpec = Math.pow(clamp(vdot(nx, ny, nz, fhx, fhy, fhz), 0, 1), specPow * 0.35);

      const lit = (palette.ambient * (0.65 + 0.35 * hemi) + kDiff * 0.88 + fDiff * 0.34) * ao * groundAo;
      const specTotal = (kSpec * specStr + fSpec * specStr * 0.38) * ao;
      const rimTotal = (fresnel * rimStr + Math.pow(rDiff, 2.2) * fresnel * 0.55) * groundAo;

      const r = clamp(baseCol[0] * lit + specCol[0] * specTotal + palette.rimRgb[0] * rimTotal, 0, 255);
      const g = clamp(baseCol[1] * lit + specCol[1] * specTotal + palette.rimRgb[1] * rimTotal, 0, 255);
      const b = clamp(baseCol[2] * lit + specCol[2] * specTotal + palette.rimRgb[2] * rimTotal, 0, 255);
      return [r, g, b, 255];
    }

    // Check ground plane y = 0 for realistic soft directional cast drop shadow & contact AO!
    if (dir[1] < -1e-4) {
      const tg = -camPos[1] / dir[1];
      if (tg > 0 && tg < 16) {
        const gx = camPos[0] + dir[0] * tg;
        const gz = camPos[2] + dir[2] * tg;
        if (Math.hypot(gx, gz) < 2.2) {
          const sh = softShadow(gx, 0.015, gz, keyL[0], keyL[1], keyL[2], 3.0);
          // Soft contact shadow directly under base
          const dBase = sdf(gx, 0.02, gz).d;
          const contact = 1 - smoothstep(0.0, 0.22, dBase);
          const alpha = clamp(((1 - sh) * shadowStrength + contact * 0.42) * smoothstep(2.1, 1.0, Math.hypot(gx, gz)), 0, 0.78);
          if (alpha > 0.005) {
            return [10, 8, 6, Math.round(alpha * 255)];
          }
        }
      }
    }

    return [0, 0, 0, 0];
  }

  const invSS = 1 / (supersample * supersample);
  for (let y = 0; y < size; y++) {
    for (let x = 0; x < size; x++) {
      let rAcc = 0, gAcc = 0, bAcc = 0, aAcc = 0;
      for (let sy = 0; sy < supersample; sy++) {
        for (let sx = 0; sx < supersample; sx++) {
          const ox = x + (sx + 0.5) / supersample;
          const oy = y + (sy + 0.5) / supersample;
          const [r, g, b, a] = tracePixel(ox, oy);
          const w = a / 255;
          rAcc += r * w;
          gAcc += g * w;
          bAcc += b * w;
          aAcc += a;
        }
      }
      const outA = aAcc * invSS;
      const o = (y * size + x) * 4;
      if (outA > 0.5) {
        const wSum = (aAcc / 255) || 1;
        rgba[o] = clamp(Math.round(rAcc / wSum), 0, 255);
        rgba[o + 1] = clamp(Math.round(gAcc / wSum), 0, 255);
        rgba[o + 2] = clamp(Math.round(bAcc / wSum), 0, 255);
        rgba[o + 3] = clamp(Math.round(outA), 0, 255);
      } else {
        rgba[o] = 0; rgba[o + 1] = 0; rgba[o + 2] = 0; rgba[o + 3] = 0;
      }
    }
  }
  return { data: rgba, width: size, height: size };
}

// Museum-grade turned material palettes (ensuring crisp 3D contrast on ALL 7 boards!)
const WHITE_IVORY_PALETTE = {
  seed: 101,
  baseRgb: hexRgb("#F5EBD6"),
  altRgb: hexRgb("#DEC9A2"),
  specRgb: [255, 252, 242],
  rimRgb: [255, 245, 224],
  ambient: 0.42,
  specPow: 38,
  specStr: 0.58,
  rimStr: 0.26,
};

const BLACK_EBONY_PALETTE = {
  seed: 202,
  baseRgb: hexRgb("#2A2625"),
  altRgb: hexRgb("#3F3530"),
  specRgb: [238, 226, 212],
  rimRgb: [195, 184, 172], // crisp studio rim highlight so black pieces pop on Nero Marquina & Ebony boards!
  ambient: 0.36,
  specPow: 34,
  specStr: 0.72,
  rimStr: 0.42,
};

const DIE_IVORY_PALETTE = {
  seed: 303,
  baseRgb: hexRgb("#F7F0DF"),
  altRgb: hexRgb("#EAE0C8"),
  specRgb: [255, 255, 250],
  rimRgb: [255, 248, 232],
  pipRgb: hexRgb("#1E1818"),
  ambient: 0.46,
  specPow: 44,
  specStr: 0.62,
  rimStr: 0.20,
};

const DIE_RED_PIP_PALETTE = {
  ...DIE_IVORY_PALETTE,
  pipRgb: hexRgb("#A81F24"), // classic crimson ace pip!
};

export function renderChessPiece(kind, isWhite, size = 256) {
  const targetY = { p: 0.80, r: 0.86, n: 0.94, b: 1.00, q: 1.06, k: 1.22 }[kind];
  const fov = { p: 0.30, r: 0.32, n: 0.35, b: 0.36, q: 0.38, k: 0.41 }[kind];
  return renderPiece3D({
    size,
    sdf: (x, y, z) => chessSdf(kind, x, y, z),
    camPos: [0.0, 2.55, 4.35],
    camTarget: [0.0, targetY, 0.0],
    fovScale: fov,
    palette: isWhite ? WHITE_IVORY_PALETTE : BLACK_EBONY_PALETTE,
    shadowStrength: 0.56,
    supersample: 2,
  });
}

export function renderDamaPiece(isKing, isWhite, size = 256) {
  return renderPiece3D({
    size,
    sdf: (x, y, z) => damaSdf(isKing, x, y, z),
    camPos: [0.0, 3.10, 3.15],
    camTarget: [0.0, isKing ? 0.25 : 0.14, 0.0],
    fovScale: isKing ? 0.34 : 0.32,
    palette: isWhite ? WHITE_IVORY_PALETTE : BLACK_EBONY_PALETTE,
    shadowStrength: 0.56,
    supersample: 2,
  });
}

export function renderBackgammonChecker(isWhite, size = 192) {
  const pal = isWhite
    ? { ...WHITE_IVORY_PALETTE, baseRgb: hexRgb("#EFE0C0"), altRgb: hexRgb("#D1B585"), ambient: 0.32, specStr: 0.44 }
    : BLACK_EBONY_PALETTE;
  return renderPiece3D({
    size,
    sdf: (x, y, z) => backgammonCheckerSdf(x, y, z),
    camPos: [0.0, 3.40, 2.55],
    camTarget: [0.0, 0.11, 0.0],
    fovScale: 0.31,
    palette: pal,
    shadowStrength: 0.52,
    supersample: 2,
  });
}

export function renderDie(value, size = 160) {
  return renderPiece3D({
    size,
    sdf: (x, y, z) => dieSdf(value, x, y, z),
    camPos: [0.0, 3.35, 1.95],
    camTarget: [0.0, 0.50, 0.0],
    fovScale: 0.30,
    palette: value === 1 ? DIE_RED_PIP_PALETTE : DIE_IVORY_PALETTE,
    shadowStrength: 0.48,
    supersample: 2,
  });
}
