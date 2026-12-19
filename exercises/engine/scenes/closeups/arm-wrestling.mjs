import { BG, EQUIP, EQUIPMENT, FILL, FILL_FAR, INK, INK_DETAIL, STROKE } from '../../lib/theme.mjs';
import { dualPassSilhouette, n, pt, smoothOpenPath } from '../../lib/geom.mjs';

const VALID_MODES = new Set(['rising', 'pronation']);

function beltRibbon(pts, width = 13.5, far = false) {
  if (pts.length < 2) return '';
  const d = smoothOpenPath(pts);
  const sColor = far ? EQUIP : INK;
  const fColor = far ? FILL_FAR : FILL;
  return [
    `<path d="${d}" fill="none" stroke="${sColor}" stroke-width="${n(width + 3.4)}" stroke-linecap="butt" stroke-linejoin="round"/>`,
    `<path d="${d}" fill="none" stroke="${fColor}" stroke-width="${n(width - 1.6)}" stroke-linecap="butt" stroke-linejoin="round"/>`,
    !far
      ? `<path d="${d}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.2" stroke-dasharray="4 4" stroke-linecap="round" opacity="0.72"/>`
      : '',
  ].join('\n');
}

function renderHangingPlates(beltX, plateY, plateR, plateCount) {
  const knotY = plateY - plateR - 14;
  const parts = [];
  if (plateCount >= 2) {
    const bx = beltX + 10;
    const by = plateY - 5;
    parts.push(
      `<circle cx="${n(bx)}" cy="${n(by)}" r="${n(plateR)}" fill="${FILL_FAR}" stroke="${EQUIP}" stroke-width="2.4"/>`,
      `<circle cx="${n(bx)}" cy="${n(by)}" r="${n(plateR * 0.64)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.3" opacity="0.65"/>`,
    );
  }
  parts.push(
    `<circle cx="${n(beltX)}" cy="${n(plateY)}" r="${n(plateR)}" fill="${FILL}" stroke="${INK}" stroke-width="${n(STROKE * 1.05)}"/>`,
    `<circle cx="${n(beltX)}" cy="${n(plateY)}" r="${n(plateR * 0.64)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.5"/>`,
    `<circle cx="${n(beltX)}" cy="${n(plateY)}" r="${n(plateR * 0.25)}" fill="${BG}" stroke="${INK}" stroke-width="2.1"/>`,
    `<rect x="${n(beltX - 5.4)}" y="${n(knotY)}" width="10.8" height="${n(plateY - knotY + 3)}" rx="2.5" fill="${FILL}" stroke="${INK}" stroke-width="2.2"/>`,
    `<line x1="${n(beltX)}" y1="${n(knotY + 4)}" x2="${n(beltX)}" y2="${n(plateY - 3)}" stroke="${INK_DETAIL}" stroke-width="1.15" stroke-dasharray="3.5 3.5" opacity="0.75"/>`,
    `<rect x="${n(beltX - 10.5)}" y="${n(knotY - 5)}" width="21" height="10.5" rx="4" fill="${FILL}" stroke="${INK}" stroke-width="2.2"/>`,
  );
  return parts.join('\n');
}

function vFinger(x0, x1, yTop, yBot) {
  const xMid = (x0 + x1) / 2;
  return [
    `M ${n(x0)} ${n(yBot - 5)}`,
    `C ${n(x0 - 1.5)} ${n(yTop + 4)}, ${n(x0 + 2)} ${n(yTop - 2)}, ${n(xMid)} ${n(yTop - 2)}`,
    `C ${n(x1 - 2)} ${n(yTop - 2)}, ${n(x1 + 1.5)} ${n(yTop + 4)}, ${n(x1)} ${n(yBot - 5)}`,
    `C ${n(x1 - 1)} ${n(yBot + 2)}, ${n(x0 + 1)} ${n(yBot + 2)}, ${n(x0)} ${n(yBot - 5)}`,
    `Z`,
  ].join(' ');
}

export default {
  id: 'arm-wrestling',

  validate(frame, tag) {
    const p = frame.params;
    if (!p || typeof p !== 'object') throw new Error(`${tag}: arm-wrestling scene requires params object`);
    if (!VALID_MODES.has(p.mode)) {
      throw new Error(`${tag}: arm-wrestling params.mode must be "rising" or "pronation" (got ${JSON.stringify(p.mode)})`);
    }
    const plateR = p.plateR ?? EQUIPMENT.closeupPlateR;
    if (plateR !== EQUIPMENT.closeupPlateR) {
      throw new Error(`${tag}: arm-wrestling params.plateR (${plateR}) must equal canonical ${EQUIPMENT.closeupPlateR}`);
    }
    if (p.mode === 'rising' && (typeof p.wristDeg !== 'number' || Math.abs(p.wristDeg) > 45)) {
      throw new Error(`${tag}: arm-wrestling rising params.wristDeg must be a number in [-45, 45]`);
    }
    if (p.mode === 'pronation' && typeof p.pronated !== 'boolean') {
      throw new Error(`${tag}: arm-wrestling pronation params.pronated must be a boolean`);
    }
  },

  validatePair(frame0, frame1, filename) {
    if (frame0.params.mode !== frame1.params.mode) {
      throw new Error(`${filename}: arm-wrestling mode must match across both frames (${frame0.params.mode} vs ${frame1.params.mode})`);
    }
  },

  render(frame) {
    const item = frame.params;
    const mode = item.mode;
    const wristDeg = item.wristDeg ?? 0;
    const pronated = Boolean(item.pronated);
    const plateY = item.plateY ?? 428;
    const plateR = item.plateR ?? EQUIPMENT.closeupPlateR;
    const plateCount = item.plateCount ?? 2;
    const wristLift = mode === 'pronation' && pronated ? -8 : 0;

    const wx = 300;
    const wy = 212 + wristLift;
    const rad = (wristDeg * Math.PI) / 180;
    const cosA = Math.cos(rad);
    const sinA = Math.sin(rad);
    const H = (lx, ly) => [wx + lx * cosA - ly * sinA, wy + lx * sinA + ly * cosA];

    const fingerPill = (u0, u1, vTop, vBot, bulgeFront = 6.0, bulgeBack = 2.0) => {
      const vMid = (vTop + vBot) / 2;
      return [
        `M ${pt(H(u0, vTop))}`,
        `C ${pt(H(u0 + (u1 - u0) * 0.45, vTop - 1.4))}, ${pt(H(u1 - 3, vTop - 1.4))}, ${pt(H(u1, vTop + 3.2))}`,
        `C ${pt(H(u1 + bulgeFront, vMid - 2.8))}, ${pt(H(u1 + bulgeFront, vMid + 2.8))}, ${pt(H(u1, vBot - 3.2))}`,
        `C ${pt(H(u1 - 3, vBot + 1.4))}, ${pt(H(u0 + (u1 - u0) * 0.45, vBot + 1.4))}, ${pt(H(u0, vBot))}`,
        `C ${pt(H(u0 - bulgeBack, vMid + 2.0))}, ${pt(H(u0 - bulgeBack, vMid - 2.0))}, ${pt(H(u0, vTop))}`,
        `Z`,
      ].join(' ');
    };

    const armOutlinePath = [
      `M 78 48`,
      `L 152 54`,
      `C 168 88, 170 124, 158 152`,
      `C 154 162, 150 169, 146 174`,
      `C 170 160, 206 160, 238 ${n(176 + wristLift * 0.5)}`,
      `C 264 ${n(188 + wristLift * 0.8)}, 284 ${n(194 + wristLift * 0.95)}, ${n(wx + 4)} ${n(wy - 16)}`,
      `L ${n(wx + 12)} ${n(wy - 14)}`,
      `L ${n(wx + 12)} ${n(wy + 14)}`,
      `L ${n(wx + 4)} ${n(wy + 16)}`,
      `C 282 ${n(231 + wristLift * 0.85)}, 256 ${n(238 + wristLift * 0.6)}, 222 ${n(246 + wristLift * 0.3)}`,
      `C 186 255, 146 258, 112 252`,
      `C 92 248, 76 242, 70 228`,
      `C 65 216, 68 202, 73 188`,
      `C 66 158, 60 122, 68 86`,
      `C 72 68, 75 56, 78 48`,
      `Z`,
    ].join(' ');

    const armDetails = [
      `<path d="M 106 62 C 104 106, 100 148, 96 188" fill="none" stroke="${INK_DETAIL}" stroke-width="1.45" stroke-linecap="round" opacity="0.72"/>`,
      `<path d="M 136 74 C 148 108, 148 138, 134 166" fill="none" stroke="${INK_DETAIL}" stroke-width="1.35" stroke-linecap="round" opacity="0.68"/>`,
      `<path d="M 146 174 C 138 184, 130 193, 122 200" fill="none" stroke="${INK}" stroke-width="1.75" stroke-linecap="round" opacity="0.78"/>`,
      `<path d="M 80 214 C 81 228, 90 237, 104 240" fill="none" stroke="${INK_DETAIL}" stroke-width="1.3" stroke-linecap="round" opacity="0.68"/>`,
    ];

    if (mode === 'rising') {
      armDetails.push(
        `<path d="M 136 186 C 176 182, 228 190, 286 200" fill="none" stroke="${INK_DETAIL}" stroke-width="1.55" stroke-linecap="round" opacity="0.86"/>`,
        `<path d="M 126 236 C 178 238, 232 230, 282 220" fill="none" stroke="${INK_DETAIL}" stroke-width="1.4" stroke-linecap="round" opacity="0.72"/>`,
        `<path d="M 276 208 L 294 208" fill="none" stroke="${INK_DETAIL}" stroke-width="1.15" stroke-linecap="round" opacity="0.6"/>`,
        `<path d="M 284 222 C 288 225, 293 225, 296 223" fill="none" stroke="${INK_DETAIL}" stroke-width="1.2" stroke-linecap="round" opacity="0.7"/>`,
      );

      const fistCorePath = [
        `M ${n(wx - 4)} ${n(wy - 16)}`,
        `C ${pt(H(12, -21))}, ${pt(H(32, -34))}, ${pt(H(54, -35))}`,
        `C ${pt(H(68, -35))}, ${pt(H(78, -29))}, ${pt(H(80, -19))}`,
        `L ${pt(H(78, 25))}`,
        `C ${pt(H(70, 36))}, ${pt(H(48, 38))}, ${pt(H(30, 33))}`,
        `C ${pt(H(14, 28))}, ${pt(H(4, 20))}, ${n(wx - 4)} ${n(wy + 16)}`,
        `Z`,
      ].join(' ');

      const fIndex = fingerPill(48, 81, -33, -15, 6.2, 2.0);
      const fMiddle = fingerPill(49, 86, -16, 2, 6.5, 2.0);
      const fRing = fingerPill(48, 82, 1, 19, 5.8, 2.0);
      const fPinky = fingerPill(46, 74, 18, 34, 5.0, 2.0);

      const thumbPath = [
        `M ${pt(H(8, -9))}`,
        `C ${pt(H(22, -25))}, ${pt(H(42, -33))}, ${pt(H(61, -31))}`,
        `C ${pt(H(72, -29))}, ${pt(H(75, -20))}, ${pt(H(68, -13))}`,
        `C ${pt(H(58, -9))}, ${pt(H(44, -10))}, ${pt(H(32, -3))}`,
        `C ${pt(H(22, 4))}, ${pt(H(10, 4))}, ${pt(H(8, -9))}`,
        `Z`,
      ].join(' ');

      const saddleU = wristDeg >= 0 ? 25 : 44;
      const topAnchor = H(saddleU, wristDeg >= 0 ? -29 : -34);
      const beltX = Math.round(topAnchor[0]);
      const knotY = plateY - plateR - 14;
      const behindBelt = beltRibbon([H(saddleU, wristDeg >= 0 ? -28 : -33), [beltX + 3, H(saddleU, 4)[1]], [beltX, H(saddleU, 26)[1]]], 13.5, true);

      const handDetails = [
        `<path d="M ${pt(H(14, 14))} C ${pt(H(25, 20))}, ${pt(H(36, 22))}, ${pt(H(43, 16))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.3" stroke-linecap="round" opacity="0.65"/>`,
        `<path d="${fPinky}" fill="${FILL}" stroke="${INK}" stroke-width="${n(STROKE * 0.96)}" stroke-linejoin="round"/>`,
        `<path d="${fRing}" fill="${FILL}" stroke="${INK}" stroke-width="${n(STROKE * 0.96)}" stroke-linejoin="round"/>`,
        `<path d="${fMiddle}" fill="${FILL}" stroke="${INK}" stroke-width="${n(STROKE * 0.96)}" stroke-linejoin="round"/>`,
        `<path d="${fIndex}" fill="${FILL}" stroke="${INK}" stroke-width="${n(STROKE * 0.96)}" stroke-linejoin="round"/>`,
        `<path d="M ${pt(H(67, -28))} Q ${pt(H(70, -24))} ${pt(H(67, -19))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.2" stroke-linecap="round"/>`,
        `<path d="M ${pt(H(71, -11))} Q ${pt(H(74, -6))} ${pt(H(71, -1))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.2" stroke-linecap="round"/>`,
        `<path d="M ${pt(H(68, 6))} Q ${pt(H(71, 10))} ${pt(H(68, 14))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.2" stroke-linecap="round"/>`,
        `<path d="${thumbPath}" fill="${FILL}" stroke="${INK}" stroke-width="${n(STROKE * 0.98)}" stroke-linejoin="round"/>`,
        `<path d="M ${pt(H(46, -28))} Q ${pt(H(49, -21))} ${pt(H(45, -14))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.25" stroke-linecap="round"/>`,
        `<path d="M ${pt(H(61, -27))} Q ${pt(H(67, -23))} ${pt(H(63, -17))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.1" stroke-linecap="round" opacity="0.72"/>`,
      ];
      const armAndFist = dualPassSilhouette(
        [`<path d="${armOutlinePath}"/>`, `<path d="${fistCorePath}"/>`],
        [...armDetails, ...handDetails],
        STROKE * 1.05,
        INK,
        FILL,
      );

      const topY = Math.round(topAnchor[1]);
      const frontBelt = [
        `<path d="M ${n(beltX - 7.2)} ${n(topY + 2)} Q ${n(beltX)} ${n(topY - 4)} ${n(beltX + 7.2)} ${n(topY + 2)} L ${n(beltX + 7.2)} ${n(knotY + 2)} L ${n(beltX - 7.2)} ${n(knotY + 2)} Z" fill="${FILL}" stroke="${INK}" stroke-width="2.4" stroke-linejoin="round"/>`,
        `<line x1="${n(beltX)}" y1="${n(topY + 3)}" x2="${n(beltX)}" y2="${n(knotY - 3)}" stroke="${INK_DETAIL}" stroke-width="1.2" stroke-dasharray="4 4" opacity="0.72"/>`,
        renderHangingPlates(beltX, plateY, plateR, plateCount),
      ].join('\n');

      return [`<g class="arm-wrestling-rising">\n${behindBelt}\n${armAndFist}\n${frontBelt}\n</g>`];
    }

    if (!pronated) {
      armDetails.push(
        `<path d="M 136 186 C 176 182, 228 190, 286 200" fill="none" stroke="${INK_DETAIL}" stroke-width="1.5" stroke-linecap="round" opacity="0.82"/>`,
        `<path d="M 130 236 C 184 236, 236 228, 286 218" fill="none" stroke="${INK_DETAIL}" stroke-width="1.4" stroke-linecap="round" opacity="0.72"/>`,
        `<path d="M 244 207 L 294 208" fill="none" stroke="${INK_DETAIL}" stroke-width="1.15" stroke-linecap="round" opacity="0.72"/>`,
        `<path d="M 250 216 L 294 215" fill="none" stroke="${INK_DETAIL}" stroke-width="1.15" stroke-linecap="round" opacity="0.65"/>`,
        `<path d="M 297 ${n(wy - 14)} C 300 ${n(wy - 5)}, 300 ${n(wy + 5)}, 297 ${n(wy + 14)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.3" stroke-linecap="round" opacity="0.75"/>`,
      );

      const supFistPath = [
        `M 296 ${n(wy - 16)}`,
        `C 312 ${n(wy - 24)}, 326 ${n(wy - 33)}, 344 ${n(wy - 35)}`,
        `L 382 ${n(wy - 31)}`,
        `C 394 ${n(wy - 27)}, 398 ${n(wy - 13)}, 396 ${n(wy + 3)}`,
        `C 393 ${n(wy + 23)}, 378 ${n(wy + 34)}, 356 ${n(wy + 35)}`,
        `C 332 ${n(wy + 35)}, 312 ${n(wy + 27)}, 296 ${n(wy + 16)}`,
        `Z`,
      ].join(' ');

      const sf1 = vFinger(320, 340, wy - 42, wy - 5);
      const sf2 = vFinger(339, 360, wy - 44, wy - 4);
      const sf3 = vFinger(359, 378, wy - 41, wy - 4);
      const sf4 = vFinger(377, 393, wy - 34, wy - 2);

      const supThumbPath = [
        `M 304 ${n(wy + 10)}`,
        `C 316 ${n(wy + 1)}, 334 ${n(wy - 5)}, 354 ${n(wy - 4)}`,
        `C 368 ${n(wy - 3)}, 376 ${n(wy + 4)}, 374 ${n(wy + 13)}`,
        `C 371 ${n(wy + 21)}, 356 ${n(wy + 24)}, 338 ${n(wy + 22)}`,
        `C 322 ${n(wy + 20)}, 312 ${n(wy + 16)}, 304 ${n(wy + 10)}`,
        `Z`,
      ].join(' ');

      const beltX = 350;
      const knotY = plateY - plateR - 14;
      const behindBelt = beltRibbon([[348, wy - 40], [352, wy - 3], [beltX, wy + 26]], 13.5, true);

      const supHandDetails = [
        `<path d="M 318 ${n(wy - 3)} C 344 ${n(wy + 3)}, 370 ${n(wy + 3)}, 391 ${n(wy - 3)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.4" stroke-linecap="round"/>`,
        `<path d="${sf4}" fill="${FILL}" stroke="${INK}" stroke-width="${n(STROKE * 0.94)}" stroke-linejoin="round"/>`,
        `<path d="${sf3}" fill="${FILL}" stroke="${INK}" stroke-width="${n(STROKE * 0.94)}" stroke-linejoin="round"/>`,
        `<path d="${sf2}" fill="${FILL}" stroke="${INK}" stroke-width="${n(STROKE * 0.94)}" stroke-linejoin="round"/>`,
        `<path d="${sf1}" fill="${FILL}" stroke="${INK}" stroke-width="${n(STROKE * 0.94)}" stroke-linejoin="round"/>`,
        `<path d="M 325 ${n(wy - 26)} Q 330 ${n(wy - 23)} 335 ${n(wy - 26)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.15" stroke-linecap="round"/>`,
        `<path d="M 344 ${n(wy - 27)} Q 350 ${n(wy - 24)} 355 ${n(wy - 27)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.15" stroke-linecap="round"/>`,
        `<path d="M 363 ${n(wy - 25)} Q 368 ${n(wy - 22)} 373 ${n(wy - 25)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.15" stroke-linecap="round"/>`,
        `<path d="${supThumbPath}" fill="${FILL}" stroke="${INK}" stroke-width="${n(STROKE * 0.98)}" stroke-linejoin="round"/>`,
        `<path d="M 339 ${n(wy - 1)} Q 343 ${n(wy + 8)} 338 ${n(wy + 18)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.25" stroke-linecap="round"/>`,
        `<path d="M 358 ${n(wy + 1)} Q 365 ${n(wy + 7)} 361 ${n(wy + 15)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.1" stroke-linecap="round" opacity="0.7"/>`,
      ];
      const armAndFist = dualPassSilhouette(
        [`<path d="${armOutlinePath}"/>`, `<path d="${supFistPath}"/>`],
        [...armDetails, ...supHandDetails],
        STROKE * 1.05,
        INK,
        FILL,
      );

      const frontBelt = [
        `<path d="M ${n(beltX - 7.2)} ${n(wy - 3)} Q ${n(beltX)} ${n(wy - 8)} ${n(beltX + 7.2)} ${n(wy - 2)} L ${n(beltX + 7.2)} ${n(knotY + 2)} L ${n(beltX - 7.2)} ${n(knotY + 2)} Z" fill="${FILL}" stroke="${INK}" stroke-width="2.4" stroke-linejoin="round"/>`,
        `<line x1="${n(beltX)}" y1="${n(wy)}" x2="${n(beltX)}" y2="${n(knotY - 3)}" stroke="${INK_DETAIL}" stroke-width="1.2" stroke-dasharray="4 4" opacity="0.72"/>`,
        renderHangingPlates(beltX, plateY, plateR, plateCount),
      ].join('\n');

      return [`<g class="arm-wrestling-pronation-start">\n${behindBelt}\n${armAndFist}\n${frontBelt}\n</g>`];
    }

    armDetails.push(
      `<path d="M 136 186 C 186 196, 240 ${n(208 + wristLift * 0.6)}, 294 ${n(wy + 10)}" fill="none" stroke="${INK}" stroke-width="1.8" stroke-linecap="round" opacity="0.76"/>`,
      `<path d="M 172 168 C 218 180, 258 ${n(192 + wristLift * 0.6)}, 296 ${n(wy - 6)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.5" stroke-linecap="round" opacity="0.86"/>`,
      `<path d="M 130 238 C 176 238, 218 232, 256 ${n(226 + wristLift * 0.4)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.35" stroke-linecap="round" opacity="0.65"/>`,
      `<path d="M 284 ${n(wy + 11)} C 289 ${n(wy + 14)}, 294 ${n(wy + 13)}, 297 ${n(wy + 10)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.35" stroke-linecap="round" opacity="0.8"/>`,
    );

    const pronFistPath = [
      `M 296 ${n(wy - 16)}`,
      `C 320 ${n(wy - 28)}, 352 ${n(wy - 32)}, 378 ${n(wy - 27)}`,
      `C 392 ${n(wy - 23)}, 398 ${n(wy - 13)}, 396 ${n(wy + 3)}`,
      `C 394 ${n(wy + 17)}, 386 ${n(wy + 29)}, 372 ${n(wy + 34)}`,
      `C 350 ${n(wy + 38)}, 320 ${n(wy + 31)}, 296 ${n(wy + 16)}`,
      `Z`,
    ].join(' ');

    const pf1 = vFinger(332, 352, wy + 18, wy + 43);
    const pf2 = vFinger(351, 370, wy + 19, wy + 45);
    const pf3 = vFinger(369, 386, wy + 15, wy + 40);

    const pronThumbPath = [
      `M 304 ${n(wy - 16)}`,
      `C 318 ${n(wy - 35)}, 342 ${n(wy - 40)}, 362 ${n(wy - 35)}`,
      `C 372 ${n(wy - 32)}, 373 ${n(wy - 21)}, 366 ${n(wy - 14)}`,
      `C 356 ${n(wy - 8)}, 336 ${n(wy - 8)}, 320 ${n(wy - 10)}`,
      `C 310 ${n(wy - 11)}, 304 ${n(wy - 13)}, 304 ${n(wy - 16)}`,
      `Z`,
    ].join(' ');

    const beltX = 352;
    const knotY = plateY - plateR - 14;
    const behindBelt = beltRibbon([[346, wy - 36], [352, wy - 3], [beltX, wy + 30]], 13.5, true);

    const underFingers = [
      `<path d="${pf3}" fill="${FILL_FAR}" stroke="${INK}" stroke-width="${n(STROKE * 0.92)}" stroke-linejoin="round"/>`,
      `<path d="${pf2}" fill="${FILL_FAR}" stroke="${INK}" stroke-width="${n(STROKE * 0.92)}" stroke-linejoin="round"/>`,
      `<path d="${pf1}" fill="${FILL_FAR}" stroke="${INK}" stroke-width="${n(STROKE * 0.92)}" stroke-linejoin="round"/>`,
    ].join('\n');

    const pronHandDetails = [
      `<path d="M 306 ${n(wy - 8)} C 332 ${n(wy - 12)}, 358 ${n(wy - 14)}, 378 ${n(wy - 13)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.25" stroke-linecap="round" opacity="0.76"/>`,
      `<path d="M 308 ${n(wy + 2)} C 334 ${n(wy + 1)}, 358 ${n(wy + 1)}, 379 ${n(wy + 3)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.25" stroke-linecap="round" opacity="0.74"/>`,
      `<path d="M 310 ${n(wy + 11)} C 332 ${n(wy + 13)}, 354 ${n(wy + 14)}, 372 ${n(wy + 16)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.15" stroke-linecap="round" opacity="0.65"/>`,
      `<path d="M 378 ${n(wy - 20)} C 388 ${n(wy - 16)}, 390 ${n(wy - 7)}, 386 ${n(wy - 1)}" fill="none" stroke="${INK}" stroke-width="1.9" stroke-linecap="round"/>`,
      `<path d="M 380 ${n(wy)} C 388 ${n(wy + 5)}, 387 ${n(wy + 14)}, 380 ${n(wy + 20)}" fill="none" stroke="${INK}" stroke-width="1.9" stroke-linecap="round"/>`,
      `<path d="${pronThumbPath}" fill="${FILL}" stroke="${INK}" stroke-width="${n(STROKE * 0.98)}" stroke-linejoin="round"/>`,
      `<path d="M 338 ${n(wy - 35)} Q 342 ${n(wy - 25)} 338 ${n(wy - 15)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.25" stroke-linecap="round"/>`,
    ];
    const pronArmAndFist = dualPassSilhouette(
      [`<path d="${armOutlinePath}"/>`, `<path d="${pronFistPath}"/>`],
      [...armDetails, ...pronHandDetails],
      STROKE * 1.05,
      INK,
      FILL,
    );

    const pronFrontBelt = [
      `<path d="M ${n(beltX - 10)} ${n(wy - 36)} Q ${n(beltX - 2)} ${n(wy - 41)} ${n(beltX + 5.5)} ${n(wy - 35)} Q ${n(beltX + 7.2)} ${n(wy - 5)} ${n(beltX + 7.2)} ${n(wy + 37)} L ${n(beltX + 7.2)} ${n(knotY + 2)} L ${n(beltX - 7.2)} ${n(knotY + 2)} L ${n(beltX - 7.2)} ${n(wy + 37)} Q ${n(beltX - 7.2)} ${n(wy - 5)} ${n(beltX - 10)} ${n(wy - 36)} Z" fill="${FILL}" stroke="${INK}" stroke-width="2.4" stroke-linejoin="round"/>`,
      `<path d="M ${n(beltX - 2)} ${n(wy - 34)} Q ${n(beltX)} ${n(wy - 5)} ${n(beltX)} ${n(knotY - 3)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.2" stroke-dasharray="4 4" opacity="0.72"/>`,
      renderHangingPlates(beltX, plateY, plateR, plateCount),
    ].join('\n');

    return [`<g class="arm-wrestling-pronation-end">\n${behindBelt}\n${underFingers}\n${pronArmAndFist}\n${pronFrontBelt}\n</g>`];
  },
};
