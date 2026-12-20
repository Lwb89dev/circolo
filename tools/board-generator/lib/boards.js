// Renders the 7 realistic 8x8 square boards (Chess & Dama) and 7 realistic Backgammon boards
// into raw RGBA buffers with height-based bump lighting, mitered frames, bevel seams,
// recessed inner shadows, brass inlays/hinges, and studio specular highlights.

import { clamp, lerp, mixRgb, smoothstep } from "./noise.js";
import {
  sampleBackgammonField,
  sampleStyleFrame,
  sampleStyleSquare,
  styleAccentRgb,
} from "./materials.js";

// Shared exact geometry constants (mirrored in Kotlin UI!).
export const SQUARE_BOARD_SIZE = 1024;
export const SQUARE_BORDER = 64; // inner grid = 896x896, cell = 112x112

export const BG_W = 1280;
export const BG_H = 920;
export const BG_FRAME = 44;
export const BG_LEFT_X0 = 44;
export const BG_LEFT_X1 = 560;   // 6 points x 86 = 516
export const BG_BAR_X0 = 560;
export const BG_BAR_X1 = 644;    // bar width = 84
export const BG_RIGHT_X0 = 644;
export const BG_RIGHT_X1 = 1160; // 6 points x 86 = 516
export const BG_TRAY_DIV = 1176; // 16px divider
export const BG_TRAY_X1 = 1236;  // 60px bear-off tray
export const BG_POINT_W = 86;
export const BG_POINT_H = 364;

function applyBumpLighting(rgba, heightMap, specMap, roughMap, w, h, lightDir = [-0.42, -0.52, 0.74]) {
  const lx = lightDir[0];
  const ly = lightDir[1];
  const lz = lightDir[2];
  // Halfway vector for Blinn-Phong specular (view = [0, 0, 1])
  const hx = lx;
  const hy = ly;
  const hz = lz + 1;
  const hLen = Math.hypot(hx, hy, hz);
  const hnx = hx / hLen;
  const hny = hy / hLen;
  const hnz = hz / hLen;

  for (let y = 0; y < h; y++) {
    const ym = y > 0 ? y - 1 : 0;
    const yp = y < h - 1 ? y + 1 : h - 1;
    for (let x = 0; x < w; x++) {
      const xm = x > 0 ? x - 1 : 0;
      const xp = x < w - 1 ? x + 1 : w - 1;
      const idx = y * w + x;

      const dhdx = (heightMap[y * w + xp] - heightMap[y * w + xm]) * 2.4;
      const dhdy = (heightMap[yp * w + x] - heightMap[ym * w + x]) * 2.4;
      let nx = -dhdx;
      let ny = -dhdy;
      let nz = 1.0;
      const nLen = Math.hypot(nx, ny, nz);
      nx /= nLen;
      ny /= nLen;
      nz /= nLen;

      const ndotl = clamp(nx * lx + ny * ly + nz * lz, 0, 1);
      // Warm soft directional studio gradient across the whole board (top-left brighter, bottom-right gently shaded).
      const ux = x / w;
      const uy = y / h;
      const studioGrad = 1.07 - 0.14 * (ux * 0.55 + uy * 0.45);
      const vignette = 1 - 0.08 * Math.hypot((ux - 0.5) * 1.35, (uy - 0.5) * 1.35);

      const diff = (0.38 + 0.68 * ndotl) * studioGrad * vignette;
      const ndoth = clamp(nx * hnx + ny * hny + nz * hnz, 0, 1);
      const rough = roughMap[idx];
      const shininess = lerp(96, 8, rough);
      // Broad soft overhead reflection sheen across the board
      const sheen = Math.pow(clamp(1 - Math.hypot(ux - 0.28, uy - 0.22) * 1.15, 0, 1), 2.2) * 0.28;
      const spec = (Math.pow(ndoth, shininess) * 0.85 + sheen * (1 - rough * 0.7)) * specMap[idx] * 255;

      const o = idx * 4;
      rgba[o] = clamp(Math.round(rgba[o] * diff + spec * 1.0), 0, 255);
      rgba[o + 1] = clamp(Math.round(rgba[o + 1] * diff + spec * 0.96), 0, 255);
      rgba[o + 2] = clamp(Math.round(rgba[o + 2] * diff + spec * 0.88), 0, 255);
      rgba[o + 3] = 255;
    }
  }
}

function brassSample(nx, ny) {
  const brush = Math.sin(nx * 240 + ny * 35) * 0.05 + Math.cos(ny * 190) * 0.03;
  const grad = 0.85 + 0.30 * Math.sin((nx + ny) * 9);
  return {
    r: clamp((206 + brush * 80) * grad, 0, 255),
    g: clamp((168 + brush * 70) * grad, 0, 255),
    b: clamp((94 + brush * 50) * grad, 0, 255),
    height: 0.72,
    spec: 0.78,
    rough: 0.16,
  };
}

export function renderSquareBoard(style) {
  const S = SQUARE_BOARD_SIZE;
  const B = SQUARE_BORDER;
  const INNER = S - 2 * B; // 896
  const CELL = INNER / 8;  // 112

  const rgba = new Uint8Array(S * S * 4);
  const heightMap = new Float32Array(S * S);
  const specMap = new Float32Array(S * S);
  const roughMap = new Float32Array(S * S);
  const accent = styleAccentRgb(style);

  for (let y = 0; y < S; y++) {
    const ny = y / S;
    for (let x = 0; x < S; x++) {
      const nx = x / S;
      const idx = y * S + x;

      const inField = x >= B && x < S - B && y >= B && y < S - B;
      let sample;

      if (inField) {
        const fx = x - B;
        const fy = y - B;
        const col = Math.floor(fx / CELL);
        const row = Math.floor(fy / CELL);
        const u = (fx - col * CELL) / CELL;
        const v = (fy - row * CELL) / CELL;
        const isDark = ((row + col) & 1) === 1;

        sample = sampleStyleSquare(style, u, v, col, row, isDark);

        // Micro-bevel glue/tile seam between adjacent squares for tactile realism!
        const edgeDist = Math.min(u, 1 - u, v, 1 - v) * CELL;
        if (edgeDist < 2.2) {
          const seam = smoothstep(0, 2.2, edgeDist);
          const grooveDark = style === "leather_brass" ? 0.55 : style === "carrara_nero_marble" ? 0.74 : 0.68;
          const mult = lerp(grooveDark, 1, seam);
          sample.r *= mult;
          sample.g *= mult;
          sample.b *= mult;
          sample.height -= (1 - seam) * 0.16;
        }

        // Gold blind-tooled line on leather squares
        if (style === "leather_brass" && edgeDist > 4.0 && edgeDist < 5.6) {
          const t = 1 - Math.abs(edgeDist - 4.8) / 0.8;
          sample.r = lerp(sample.r, accent[0], t * 0.55);
          sample.g = lerp(sample.g, accent[1], t * 0.55);
          sample.b = lerp(sample.b, accent[2], t * 0.55);
          sample.spec = lerp(sample.spec, 0.55, t * 0.55);
        }

        // Subtle recessed inner lip shadow from frame onto playing field
        const borderDist = Math.min(fx, INNER - 1 - fx, fy, INNER - 1 - fy);
        if (borderDist < 8) {
          const ao = lerp(0.74, 1, smoothstep(0, 8, borderDist));
          sample.r *= ao;
          sample.g *= ao;
          sample.b *= ao;
        }
      } else {
        // Outer mitered frame
        const distL = x;
        const distR = S - 1 - x;
        const distT = y;
        const distB = S - 1 - y;
        const minEdge = Math.min(distL, distR, distT, distB);
        const horizontal = Math.min(distT, distB) < Math.min(distL, distR);

        sample = sampleStyleFrame(style, nx, ny, horizontal);

        // Outer beveled lip (3D board thickness edge)
        if (minEdge < 10) {
          const bevel = smoothstep(0, 10, minEdge);
          sample.height = lerp(0.15, 0.72, bevel);
          const shade = lerp(0.62, 1.0, bevel);
          sample.r *= shade;
          sample.g *= shade;
          sample.b *= shade;
        } else {
          sample.height += 0.22; // raised frame relative to field
        }

        // Miter joint diagonal line at the 4 corners
        const cornerX = Math.min(distL, distR);
        const cornerY = Math.min(distT, distB);
        const miterDiff = Math.abs(cornerX - cornerY);
        if (miterDiff < 1.6 && cornerX < B) {
          const mt = smoothstep(0, 1.6, miterDiff);
          sample.r *= lerp(0.68, 1, mt);
          sample.g *= lerp(0.68, 1, mt);
          sample.b *= lerp(0.68, 1, mt);
          sample.height -= (1 - mt) * 0.08;
        }

        // Brass corner splines for Endgrain Walnut & Maple and Leather & Brass!
        if ((style === "endgrain_walnut_maple" || style === "leather_brass") && cornerX < 28 && cornerY < 28 && miterDiff < 4.5) {
          if (cornerX > 9 && cornerY > 9) {
            const b = brassSample(nx, ny);
            sample = b;
          }
        }

        // Decorative inlaid veneer pinstripe just outside the playing field
        const fromInner = Math.max(B - x, x - (S - 1 - B), B - y, y - (S - 1 - B));
        if (fromInner >= 3 && fromInner <= 7) {
          const line = 1 - Math.abs(fromInner - 5) / 2.2;
          const k = clamp(line, 0, 1);
          sample.r = lerp(sample.r, accent[0], k * 0.85);
          sample.g = lerp(sample.g, accent[1], k * 0.85);
          sample.b = lerp(sample.b, accent[2], k * 0.85);
          sample.spec = lerp(sample.spec, 0.55, k * 0.7);
          sample.height += k * 0.04;
        }
        // Thin dark groove right along field boundary
        if (fromInner < 3) {
          const g = smoothstep(0, 3, fromInner);
          sample.r *= lerp(0.42, 0.88, g);
          sample.g *= lerp(0.42, 0.88, g);
          sample.b *= lerp(0.42, 0.88, g);
          sample.height -= (1 - g) * 0.20;
        }

        // Authentic Florentine saddle-stitching around the leather frame!
        if (style === "leather_brass" && minEdge >= 16 && minEdge <= 20) {
          const along = horizontal ? x : y;
          const stitchCycle = along % 18;
          if (stitchCycle >= 3 && stitchCycle <= 12) {
            const st = 1 - Math.abs(minEdge - 18) / 2.0;
            const endT = Math.min(smoothstep(3, 5, stitchCycle), smoothstep(12, 10, stitchCycle));
            const k = clamp(st * endT, 0, 1);
            sample.r = lerp(sample.r, 232, k * 0.85);
            sample.g = lerp(sample.g, 204, k * 0.85);
            sample.b = lerp(sample.b, 148, k * 0.85);
            sample.height += k * 0.14;
          }
        }
      }

      const o = idx * 4;
      rgba[o] = clamp(Math.round(sample.r), 0, 255);
      rgba[o + 1] = clamp(Math.round(sample.g), 0, 255);
      rgba[o + 2] = clamp(Math.round(sample.b), 0, 255);
      rgba[o + 3] = 255;
      heightMap[idx] = sample.height;
      specMap[idx] = sample.spec;
      roughMap[idx] = sample.rough;
    }
  }

  applyBumpLighting(rgba, heightMap, specMap, roughMap, S, S);
  return { data: rgba, width: S, height: S };
}

export function renderBackgammonBoard(style) {
  const W = BG_W;
  const H = BG_H;
  const F = BG_FRAME;
  const rgba = new Uint8Array(W * H * 4);
  const heightMap = new Float32Array(W * H);
  const specMap = new Float32Array(W * H);
  const roughMap = new Float32Array(W * H);
  const accent = styleAccentRgb(style);

  const innerY0 = F;
  const innerY1 = H - F;
  const innerH = innerY1 - innerY0; // 832

  for (let y = 0; y < H; y++) {
    const ny = y / H;
    for (let x = 0; x < W; x++) {
      const nx = x / W;
      const idx = y * W + x;

      const inLeftWell = x >= BG_LEFT_X0 && x < BG_LEFT_X1 && y >= innerY0 && y < innerY1;
      const inRightWell = x >= BG_RIGHT_X0 && x < BG_RIGHT_X1 && y >= innerY0 && y < innerY1;
      const inBar = x >= BG_BAR_X0 && x < BG_BAR_X1 && y >= innerY0 && y < innerY1;
      const inTray = x >= BG_TRAY_DIV && x < BG_TRAY_X1 && y >= innerY0 && y < innerY1;

      let sample;

      if (inLeftWell || inRightWell) {
        const wellX0 = inLeftWell ? BG_LEFT_X0 : BG_RIGHT_X0;
        const wellX1 = inLeftWell ? BG_LEFT_X1 : BG_RIGHT_X1;
        const localX = x - wellX0;
        const ptIdx = Math.floor(localX / BG_POINT_W); // 0..5
        const ptU = (localX - ptIdx * BG_POINT_W) / BG_POINT_W; // 0..1 across triangle base
        const halfDist = Math.abs(ptU - 0.5) * 2; // 0 at apex centerline, 1 at edges

        const fromTop = y - innerY0;
        const fromBot = innerY1 - 1 - y;
        const inTopTri = fromTop < BG_POINT_H && halfDist < (1 - fromTop / BG_POINT_H) * 0.94;
        const inBotTri = fromBot < BG_POINT_H && halfDist < (1 - fromBot / BG_POINT_H) * 0.94;

        // Global point parity so alternating dark/light points match classic backgammon
        const globalCol = (inLeftWell ? 0 : 6) + ptIdx;

        if (inTopTri || inBotTri) {
          const isTop = inTopTri;
          const triY = isTop ? fromTop / BG_POINT_H : fromBot / BG_POINT_H;
          const isDark = isTop ? ((globalCol & 1) === 0) : ((globalCol & 1) === 1);
          const bx = globalCol + (isTop ? 0 : 12);
          const by = isTop ? 0 : 1;

          sample = sampleStyleSquare(style, ptU, triY * 2.2, bx, by, isDark);

          // Crisp marquetry inlay border along triangle edges!
          const maxHalf = (1 - triY) * 0.94;
          const edgePx = (maxHalf - halfDist) * (BG_POINT_W * 0.5);
          if (edgePx < 2.4) {
            const k = 1 - smoothstep(0, 2.4, edgePx);
            sample.r = lerp(sample.r, accent[0] * 0.85, k * 0.65);
            sample.g = lerp(sample.g, accent[1] * 0.85, k * 0.65);
            sample.b = lerp(sample.b, accent[2] * 0.85, k * 0.65);
            sample.height -= k * 0.08;
          }
        } else {
          sample = sampleBackgammonField(style, nx, ny);
        }

        // Recessed shadow cast by the frame and central bar onto the playing field
        const distWall = Math.min(x - wellX0, wellX1 - 1 - x, fromTop, fromBot);
        if (distWall < 14) {
          const ao = lerp(0.64, 1.0, smoothstep(0, 14, distWall));
          sample.r *= ao;
          sample.g *= ao;
          sample.b *= ao;
        }
      } else if (inBar) {
        // Raised central wooden/stone bar with folding seam and 2 brass hinges!
        sample = sampleStyleFrame(style, nx, ny, false);
        const bx = (x - BG_BAR_X0) / (BG_BAR_X1 - BG_BAR_X0); // 0..1
        const barCenterDist = Math.abs(bx - 0.5) * (BG_BAR_X1 - BG_BAR_X0);
        // Chamfered side edges of bar
        const sideDist = Math.min(x - BG_BAR_X0, BG_BAR_X1 - 1 - x);
        sample.height = 0.72 + smoothstep(0, 10, sideDist) * 0.14;
        if (sideDist < 6) {
          const s = lerp(0.62, 1, smoothstep(0, 6, sideDist));
          sample.r *= s; sample.g *= s; sample.b *= s;
        }
        // Center folding groove
        if (barCenterDist < 2.2) {
          const g = smoothstep(0, 2.2, barCenterDist);
          sample.r *= lerp(0.32, 1, g);
          sample.g *= lerp(0.32, 1, g);
          sample.b *= lerp(0.32, 1, g);
          sample.height -= (1 - g) * 0.25;
        }
        // Two brushed brass hinges on the central bar (top & bottom)
        const yFromTop = y - innerY0;
        const yFromBot = innerY1 - 1 - y;
        const onHinge = (Math.abs(yFromTop - 76) < 26 || Math.abs(yFromBot - 76) < 26) && barCenterDist < 16;
        if (onHinge) {
          sample = brassSample(nx, ny);
          if (barCenterDist < 3.5) {
            // Hinge barrel cylinder highlight
            const cyl = Math.cos((barCenterDist / 3.5) * Math.PI * 0.5);
            sample.r = clamp(sample.r * (0.8 + 0.38 * cyl), 0, 255);
            sample.g = clamp(sample.g * (0.8 + 0.38 * cyl), 0, 255);
            sample.b = clamp(sample.b * (0.8 + 0.38 * cyl), 0, 255);
            sample.height = 0.92 + cyl * 0.12;
          }
        }
      } else if (inTray) {
        // Recessed bear-off tray divided into top (opponent) & bottom (player) pockets
        const midY = innerY0 + innerH / 2;
        if (Math.abs(y - midY) < 8) {
          sample = sampleStyleFrame(style, nx, ny, true);
          sample.height = 0.74;
        } else {
          sample = sampleBackgammonField(style, nx, ny);
          sample.r *= 0.78; sample.g *= 0.78; sample.b *= 0.78;
          const distTray = Math.min(x - BG_TRAY_DIV, BG_TRAY_X1 - 1 - x, Math.abs(y - innerY0), Math.abs(innerY1 - 1 - y), Math.abs(y - midY) - 8);
          if (distTray < 10) {
            const ao = lerp(0.62, 1, smoothstep(0, 10, distTray));
            sample.r *= ao; sample.g *= ao; sample.b *= ao;
          }
        }
      } else {
        // Outer frame & right divider wall
        const distL = x;
        const distR = W - 1 - x;
        const distT = y;
        const distB = H - 1 - y;
        const minEdge = Math.min(distL, distR, distT, distB);
        const horizontal = Math.min(distT, distB) < Math.min(distL, distR);
        sample = sampleStyleFrame(style, nx, ny, horizontal);
        sample.height = 0.78;
        if (minEdge < 10) {
          const bev = smoothstep(0, 10, minEdge);
          sample.height = lerp(0.20, 0.78, bev);
          const sh = lerp(0.60, 1.0, bev);
          sample.r *= sh; sample.g *= sh; sample.b *= sh;
        }
        // Subtle brass/accent inlay trim around inner perimeter
        const nearInner =
          (x >= F - 6 && x <= W - F + 6 && y >= F - 6 && y <= H - F + 6) &&
          !(x >= F && x < W - F && y >= F && y < H - F);
        if (nearInner) {
          const d = Math.max(F - x, x - (W - 1 - F), F - y, y - (H - 1 - F));
          if (d >= 2 && d <= 5) {
            const k = 1 - Math.abs(d - 3.5) / 1.8;
            sample.r = lerp(sample.r, accent[0], k * 0.8);
            sample.g = lerp(sample.g, accent[1], k * 0.8);
            sample.b = lerp(sample.b, accent[2], k * 0.8);
            sample.spec = lerp(sample.spec, 0.55, k * 0.7);
          }
        }
        // Saddle stitching on leather frame
        if (style === "leather_brass" && minEdge >= 13 && minEdge <= 16) {
          const along = horizontal ? x : y;
          const sc = along % 16;
          if (sc >= 3 && sc <= 11) {
            const k = (1 - Math.abs(minEdge - 14.5) / 1.8) * Math.min(smoothstep(3, 5, sc), smoothstep(11, 9, sc));
            sample.r = lerp(sample.r, 232, clamp(k, 0, 1) * 0.82);
            sample.g = lerp(sample.g, 204, clamp(k, 0, 1) * 0.82);
            sample.b = lerp(sample.b, 148, clamp(k, 0, 1) * 0.82);
            sample.height += clamp(k, 0, 1) * 0.12;
          }
        }
      }

      const o = idx * 4;
      rgba[o] = clamp(Math.round(sample.r), 0, 255);
      rgba[o + 1] = clamp(Math.round(sample.g), 0, 255);
      rgba[o + 2] = clamp(Math.round(sample.b), 0, 255);
      rgba[o + 3] = 255;
      heightMap[idx] = sample.height;
      specMap[idx] = sample.spec;
      roughMap[idx] = sample.rough;
    }
  }

  applyBumpLighting(rgba, heightMap, specMap, roughMap, W, H);
  return { data: rgba, width: W, height: H };
}
