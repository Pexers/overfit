import { EQUIP, FILL, INK, INK_DETAIL, STROKE } from '../../lib/theme.mjs';
import { add, dualPassSilhouette, len, lerpPt, n, perp, pt, smoothClosedPath, unit, vec } from '../../lib/geom.mjs';

function renderGripper({ coil, handleA, handleB, handleW = 18 }) {
  const [cx, cy, cr = 24] = coil;
  const [ax, ay] = handleA;
  const [bx, by] = handleB;
  const drawHandle = (startPt, endPt) => {
    const d = vec(startPt, endPt);
    const l = len(d);
    const ang = (Math.atan2(d[1], d[0]) * 180) / Math.PI;
    const u = unit(d);
    const p = perp(u);
    const lines = [];
    for (const t of [0.34, 0.50, 0.66, 0.82]) {
      const m = lerpPt(startPt, endPt, t);
      const p1 = add(m, p, handleW * 0.38);
      const p2 = add(m, p, -handleW * 0.38);
      lines.push(`<line x1="${n(p1[0])}" y1="${n(p1[1])}" x2="${n(p2[0])}" y2="${n(p2[1])}" stroke="${INK_DETAIL}" stroke-width="1.15" stroke-linecap="round"/>`);
    }
    return [
      `<rect x="${n(startPt[0])}" y="${n(startPt[1] - handleW / 2)}" width="${n(l)}" height="${n(handleW)}" rx="5" transform="rotate(${n(ang)} ${n(startPt[0])} ${n(startPt[1])})" fill="${FILL}" stroke="${INK}" stroke-width="2.4"/>`,
      ...lines,
    ].join('\n');
  };
  const legStartA = [cx - cr * 0.65, cy + cr * 0.55];
  const legStartB = [cx + cr * 0.65, cy + cr * 0.55];
  const hStartA = lerpPt(legStartA, [ax, ay], 0.22);
  const hStartB = lerpPt(legStartB, [bx, by], 0.22);
  return [
    `<g class="gripper">`,
    `  <line x1="${n(legStartA[0])}" y1="${n(legStartA[1])}" x2="${n(hStartA[0])}" y2="${n(hStartA[1])}" stroke="${EQUIP}" stroke-width="6.5" stroke-linecap="round"/>`,
    `  <line x1="${n(legStartB[0])}" y1="${n(legStartB[1])}" x2="${n(hStartB[0])}" y2="${n(hStartB[1])}" stroke="${EQUIP}" stroke-width="6.5" stroke-linecap="round"/>`,
    drawHandle(hStartA, [ax, ay]),
    drawHandle(hStartB, [bx, by]),
    `  <circle cx="${n(cx)}" cy="${n(cy)}" r="${n(cr)}" fill="${FILL}" stroke="${INK}" stroke-width="2.6"/>`,
    `  <circle cx="${n(cx)}" cy="${n(cy)}" r="${n(cr * 0.66)}" fill="none" stroke="${EQUIP}" stroke-width="2.2"/>`,
    `  <circle cx="${n(cx)}" cy="${n(cy)}" r="${n(cr * 0.34)}" fill="${FILL}" stroke="${INK}" stroke-width="2"/>`,
    `</g>`,
  ].join('\n');
}

export default {
  id: 'hand-gripper',

  validate(frame, tag) {
    const p = frame.params;
    if (!p || typeof p !== 'object') throw new Error(`${tag}: hand-gripper scene requires params object`);
    if (!Array.isArray(p.coil) || p.coil.length < 2) throw new Error(`${tag}: hand-gripper params.coil must be [x, y, r?]`);
    if (!Array.isArray(p.handleA) || p.handleA.length !== 2) throw new Error(`${tag}: hand-gripper params.handleA must be [x, y]`);
    if (!Array.isArray(p.handleB) || p.handleB.length !== 2) throw new Error(`${tag}: hand-gripper params.handleB must be [x, y]`);
    if (typeof p.openness !== 'number' || p.openness < 0 || p.openness > 1) {
      throw new Error(`${tag}: hand-gripper params.openness must be a number in [0, 1]`);
    }
  },

  render(frame) {
    const item = frame.params;
    const [cx, cy, cr = 24] = item.coil;
    const handleA = item.handleA;
    const handleB = item.handleB;
    const hw = item.handleW ?? 18;
    const openness = item.openness ?? 0;

    const legStartA = [cx - cr * 0.65, cy + cr * 0.55];
    const legStartB = [cx + cr * 0.65, cy + cr * 0.55];
    const hStartA = lerpPt(legStartA, handleA, 0.22);
    const hStartB = lerpPt(legStartB, handleB, 0.22);

    const uA = unit(vec(hStartA, handleA));
    const pA = [uA[1], -uA[0]];
    const uB = unit(vec(hStartB, handleB));
    const pB = [uB[1], -uB[0]];

    const HA = (t, across) => add(lerpPt(hStartA, handleA, t), pA, across);
    const HB = (t, across) => add(lerpPt(hStartB, handleB, t), pB, across);

    const wx = cx - 8;
    const wy = 402;

    const forearmPath = `M ${n(wx - 33)} 478 Q ${n(wx - 30)} ${n(wy + 34)} ${n(wx - 27)} ${n(wy)} L ${n(wx + 27)} ${n(wy)} Q ${n(wx + 30)} ${n(wy + 34)} ${n(wx + 33)} 478 Z`;
    const topMid = lerpPt(HA(0.14, 14), HB(0.12, -10), 0.5);
    const palmPts = [
      [wx - 27, wy + 2],
      HA(0.84, -20),
      HA(0.56, -24),
      HA(0.26, -8),
      HA(0.14, 12),
      add(topMid, [0, -6]),
      HB(0.12, 10),
      HB(0.38, 13),
      HB(0.68, 12),
      HB(0.88, 6),
      [wx + 27, wy + 2],
    ];
    const palmDetails = [
      ...(openness > 0.25 ? [
        `<path d="M ${pt(HA(0.76, 12))} Q ${pt(HA(0.54, 24))} ${pt(HA(0.30, 16))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.2" stroke-linecap="round" opacity="0.68"/>`,
      ] : []),
    ];
    const palmLayer = dualPassSilhouette(
      [`<path d="${forearmPath}"/>`, `<path d="${smoothClosedPath(palmPts)}"/>`],
      palmDetails,
      STROKE * 1.05,
      INK,
      FILL,
    );

    const gripperLayer = renderGripper({ coil: item.coil, handleA, handleB, handleW: hw });

    const thReach = 13 + (1 - openness) * 5;
    const thumbPts = [
      HA(0.82, -20),
      HA(0.62, -28),
      HA(0.40, -26),
      HA(0.25, -13),
      HA(0.24, thReach - 4),
      HA(0.31, thReach + 2),
      HA(0.39, thReach - 2),
      HA(0.44, 4),
      HA(0.59, -5),
      HA(0.76, -9),
    ];
    const thumbDetail = [
      `<path d="M ${pt(HA(0.28, 3))} Q ${pt(HA(0.33, 5))} ${pt(HA(0.38, 2))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.2" stroke-linecap="round"/>`,
      `<path d="M ${pt(HA(0.74, -11))} Q ${pt(HA(0.60, -13))} ${pt(HA(0.47, -11))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.15" stroke-linecap="round" opacity="0.72"/>`,
    ];
    const thumbSvg = [
      `<path d="${smoothClosedPath(thumbPts)}" fill="${FILL}" stroke="${INK}" stroke-width="${n(STROKE * 1.05)}" stroke-linejoin="round" stroke-linecap="round"/>`,
      ...thumbDetail,
    ].join('\n');

    const fingerSpecs = [
      ['index',  0.22, 0.068, -14, -34, 20],
      ['middle', 0.39, 0.072, -17, -39, 23],
      ['ring',   0.56, 0.067, -15, -35, 21],
      ['pinky',  0.72, 0.056, -11, -28, 17],
    ];

    const fingersSvg = fingerSpecs.map(([, tc, ht, openReach, closedReach, outerK]) => {
      const tipX = closedReach + (openReach - closedReach) * openness;
      const outX = outerK + openness * 1.5;
      const pts = [
        HB(tc - ht * 0.88, outX - 5),
        HB(tc - ht * 0.96, 4),
        HB(tc - ht * 0.84, tipX + 7),
        HB(tc - ht * 0.35, tipX),
        HB(tc + ht * 0.35, tipX),
        HB(tc + ht * 0.84, tipX + 7),
        HB(tc + ht * 0.96, 4),
        HB(tc + ht * 0.88, outX - 5),
        HB(tc + ht * 0.42, outX + 1.5),
        HB(tc - ht * 0.42, outX + 1.5),
      ];
      const dipX = tipX + 11;
      const pipX = outX - 9;
      return [
        `<path d="${smoothClosedPath(pts)}" fill="${FILL}" stroke="${INK}" stroke-width="${n(STROKE * 1.05)}" stroke-linejoin="round" stroke-linecap="round"/>`,
        `<path d="M ${pt(HB(tc - ht * 0.52, dipX))} Q ${pt(HB(tc, dipX - 1.5))} ${pt(HB(tc + ht * 0.52, dipX))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.1" stroke-linecap="round" opacity="0.8"/>`,
        `<path d="M ${pt(HB(tc - ht * 0.45, pipX))} Q ${pt(HB(tc, pipX + 1.5))} ${pt(HB(tc + ht * 0.45, pipX))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.05" stroke-linecap="round" opacity="0.65"/>`,
      ].join('\n');
    }).join('\n');

    return [`<g class="hand-gripper-scene">\n${palmLayer}\n${gripperLayer}\n${thumbSvg}\n${fingersSvg}\n</g>`];
  },
};
