import { ANATOMY, FILL, INK, INK_DETAIL, STROKE } from '../../lib/theme.mjs';
import {
  add,
  anatomicalSegment,
  dot,
  evalProfileWidth,
  len,
  lerpPt,
  n,
  perp,
  pt,
  smoothClosedPath,
  smoothOpenPath,
  unit,
  vec,
  xform,
} from '../../lib/geom.mjs';

/**
 * Realistic sculpted human head & natural athletic neck (Loomis proportions).
 * Supports 'side' (anatomical profile) and 'front' (symmetric athletic head).
 */
export function headAndNeck(head, neckBase, strokeColor = INK) {
  const [cx, cy, scale = 1, rot = 0, view = 'front', facing = 1] = head;
  const f = facing >= 0 ? 1 : -1;
  const T = (lx, ly) => xform([cx, cy], rot, scale, lx, ly, f);
  const shapes = [];
  const details = [];

  if (view === 'side') {
    const pts = [
      T(-2, -22),
      T(9.5, -20),
      T(15, -11.5),
      T(14.5, -5.5),
      T(19.5, 1),
      T(15.5, 4),
      T(16.5, 8.5),
      T(15.5, 13.5),
      T(11, 17.5),
      T(2, 16),
      T(-3, 13),
      T(-10, 12.5),
      T(-17, 4),
      T(-19, -6),
      T(-13.5, -17),
    ];
    shapes.push(`<path d="${smoothClosedPath(pts)}"/>`);

    if (neckBase) {
      const throat = T(3.5, 14.5);
      const nape = T(-9.5, 11);
      const headFwd = unit(vec(T(0, 0), T(1, 0)));
      const neckDir = unit(vec([cx, cy], neckBase));
      const neckPerp = perp(neckDir);
      const sideSign = dot(neckPerp, headFwd) >= 0 ? 1 : -1;
      const fwdPerp = [neckPerp[0] * sideSign, neckPerp[1] * sideSign];
      const baseAnchor = add(neckBase, neckDir, 6 * scale);
      const antBase = add(baseAnchor, fwdPerp, 7.6 * scale);
      const postBase = add(baseAnchor, fwdPerp, -9.0 * scale);
      const trapMid = lerpPt(nape, postBase, 0.56);
      const throatMid = lerpPt(throat, antBase, 0.52);

      const neckPath = [
        `M ${pt(throat)}`,
        `Q ${pt(throatMid)} ${pt(antBase)}`,
        `L ${pt(postBase)}`,
        `Q ${pt(add(trapMid, fwdPerp, -1.5 * scale))} ${pt(nape)}`,
        'Z',
      ].join(' ');
      shapes.push(`<path d="${neckPath}"/>`);

      details.push(
        `<path d="M ${pt(T(-3, 8))} Q ${pt(lerpPt(T(-2, 13), antBase, 0.5))} ${pt(add(antBase, fwdPerp, -2.6 * scale))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.15" stroke-linecap="round" opacity="0.8"/>`,
      );
    }

    const ear = [T(-4.5, -2.5), T(-1.8, -1), T(-2.2, 5), T(-5, 6)];
    details.push(
      `<path d="${smoothOpenPath(ear)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.25" stroke-linecap="round"/>`,
      `<path d="M ${pt(T(-3, 11.5))} Q ${pt(T(4, 14.5))} ${pt(T(10.5, 15.5))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.15" stroke-linecap="round"/>`,
    );
  } else {
    const pts = [
      T(0, -23),
      T(11, -19),
      T(14.8, -8.5),
      T(14.4, 1.5),
      T(11.5, 11.5),
      T(4.2, 18.5),
      T(0, 19.5),
      T(-4.2, 18.5),
      T(-11.5, 11.5),
      T(-14.4, 1.5),
      T(-14.8, -8.5),
      T(-11, -19),
    ];
    shapes.push(`<path d="${smoothClosedPath(pts)}"/>`);

    shapes.push(
      `<path d="${smoothClosedPath([T(-14.2, -2.5), T(-16.6, -1), T(-16.2, 5), T(-13.4, 5.8)])}"/>`,
      `<path d="${smoothClosedPath([T(14.2, -2.5), T(16.6, -1), T(16.2, 5), T(13.4, 5.8)])}"/>`,
    );

    if (neckBase) {
      const neckL = T(-7.0, 11.5);
      const neckR = T(7.0, 11.5);
      const headRight = unit(vec(T(0, 0), T(1, 0)));
      const neckDir = unit(vec([cx, cy], neckBase));
      const neckPerp = perp(neckDir);
      const rSign = dot(neckPerp, headRight) >= 0 ? 1 : -1;
      const neckRight = [neckPerp[0] * rSign, neckPerp[1] * rSign];
      const baseAnchor = add(neckBase, neckDir, 10 * scale);
      const baseL = add(baseAnchor, neckRight, -8.8 * scale);
      const baseR = add(baseAnchor, neckRight, 8.8 * scale);
      const neckPath = [
        `M ${pt(neckL)}`,
        `Q ${pt(lerpPt(neckL, baseL, 0.55))} ${pt(baseL)}`,
        `L ${pt(baseR)}`,
        `Q ${pt(lerpPt(neckR, baseR, 0.55))} ${pt(neckR)}`,
        'Z',
      ].join(' ');
      shapes.push(`<path d="${neckPath}"/>`);

      details.push(
        `<path d="M ${pt(T(-10.5, 11))} Q ${pt(T(0, 20.5))} ${pt(T(10.5, 11))}" fill="none" stroke="${strokeColor}" stroke-width="1.5" stroke-linecap="round"/>`,
      );
    }
  }

  return { shapes, details };
}

// Canonical hand scale: real hands span ~1.1x the wrist width and ~1/3 of the forearm length.
const HS = ANATOMY.handScale;

/**
 * Lean athletic arm geometry with anatomically distinct gripping hands
 * (`overhand` | `underhand` | `neutral` | `flat` | `open` | `fist`).
 */
export function armGeometry(arm, strokeColor = INK, fillColor = FILL, armSide = 'L') {
  const {
    shoulder,
    elbow,
    wrist,
    upperW = 10.8,
    lowerW = 8.4,
    bicepsSide = 1,
    gripAngle,
    grip = 'overhand',
    gripFace,
    palmSide,
    flexed = false,
  } = arm;

  const s = bicepsSide >= 0 ? 1 : -1;
  const uW = upperW * 1.12;
  const lW = lowerW * 1.10;
  const bicepPeak = flexed ? 1.30 : 1.18;
  const tricepSweep = flexed ? 1.06 : 1.14;

  const upperL = [
    [0.0, uW * 0.96],
    [0.16, uW * (s > 0 ? 1.14 : 1.18)],
    [0.30, uW * 1.02],
    [0.50, uW * (s > 0 ? bicepPeak : tricepSweep)],
    [0.76, uW * 0.84],
    [1.0, uW * 0.64],
  ];
  const upperR = [
    [0.0, uW * 0.96],
    [0.16, uW * (s > 0 ? 1.18 : 1.14)],
    [0.30, uW * 1.02],
    [0.50, uW * (s > 0 ? tricepSweep : bicepPeak)],
    [0.76, uW * 0.82],
    [1.0, uW * 0.64],
  ];
  const upperPath = anatomicalSegment(shoulder, elbow, upperL, upperR, uW * 0.50, uW * 0.28);

  const fVec = vec(elbow, wrist);
  const fLen = Math.max(1, len(fVec));
  const fDir = [fVec[0] / fLen, fVec[1] / fLen];
  const fPerp = perp(fDir);

  const isGripAligned = gripAngle != null;
  const fromBelow = elbow[1] > wrist[1];

  const lowerL = [
    [0.0, lW * 0.94],
    [0.22, lW * (s > 0 ? 1.20 : 1.06)],
    [0.52, lW * 0.80],
    [0.78, lW * 0.50],
    [0.90, lW * 0.44],
    [1.0, lW * (isGripAligned && !fromBelow && grip === 'underhand' ? 0.64 : 0.48)],
  ];
  const lowerR = [
    [0.0, lW * 0.92],
    [0.22, lW * (s > 0 ? 1.06 : 1.20)],
    [0.52, lW * 0.78],
    [0.78, lW * 0.50],
    [0.90, lW * 0.44],
    [1.0, lW * (isGripAligned && !fromBelow && grip === 'underhand' ? 0.64 : 0.48)],
  ];
  const lowerPath = anatomicalSegment(elbow, wrist, lowerL, lowerR, lW * 0.3, lW * 0.10);

  let handShapePath = '';
  const overlayParts = [];
  const details = [];

  const uVec = vec(shoulder, elbow);
  const uLen = len(uVec);
  if (uLen >= 40) {
    const uDir = [uVec[0] / uLen, uVec[1] / uLen];
    const uPerp = perp(uDir);
    const U = (t, sideOff) => add(add(shoulder, uDir, uLen * t), uPerp, sideOff * s);
    details.push(
      `<path d="M ${pt(U(0.18, -uW * 0.62))} Q ${pt(U(0.28, -uW * 0.18))} ${pt(U(0.32, uW * 0.24))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.05" stroke-linecap="round" opacity="0.72"/>`,
      `<path d="M ${pt(U(0.38, uW * 0.10))} Q ${pt(U(0.56, uW * (flexed ? 0.26 : 0.16)))} ${pt(U(0.76, uW * 0.08))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.05" stroke-linecap="round" opacity="0.68"/>`,
    );
  }
  if (fLen >= 38) {
    const F = (t, sideOff) => add(add(elbow, fDir, fLen * t), fPerp, sideOff * s);
    details.push(
      `<path d="M ${pt(F(0.14, lW * 0.18))} Q ${pt(F(0.34, lW * 0.26))} ${pt(F(0.56, lW * 0.10))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.0" stroke-linecap="round" opacity="0.62"/>`,
    );
  }

  if (isGripAligned) {
    let barDir = [Math.cos((gripAngle * Math.PI) / 180), Math.sin((gripAngle * Math.PI) / 180)];
    if (barDir[0] < 0) barDir = [-barDir[0], -barDir[1]];
    const downDir = perp(barDir);
    const P = (u, v) => add(add(wrist, barDir, u), downDir, v);

    const dotL = fPerp[0] * barDir[0] + fPerp[1] * barDir[1];
    const rightEdgeDir = dotL >= 0 ? fPerp : [-fPerp[0], -fPerp[1]];
    const leftEdgeDir = [-rightEdgeDir[0], -rightEdgeDir[1]];
    const leftProf = dotL >= 0 ? lowerR : lowerL;
    const rightProf = dotL >= 0 ? lowerL : lowerR;

    const anchorDist = Math.min(16, fLen * 0.28);
    const wristDist = Math.min(11, fLen * 0.20);
    const uAnchor = Math.max(0, 1 - anchorDist / fLen);
    const wAnchorL = evalProfileWidth(leftProf, uAnchor);
    const wAnchorR = evalProfileWidth(rightProf, uAnchor);
    const wWrist = lowerW * 0.44;
    const wHeel = lowerW * 0.70;

    const medialSign = armSide === 'L' ? 1 : -1;
    const lateralSign = -medialSign;

    const along = lowerW * 1.08 * HS;
    const across = lowerW * 0.78 * HS;

    const w0L = add(add(wrist, fDir, -anchorDist), leftEdgeDir, wAnchorL);
    const w0R = add(add(wrist, fDir, -anchorDist), rightEdgeDir, wAnchorR);
    const w1L = add(add(wrist, fDir, -wristDist), leftEdgeDir, wWrist);
    const w1R = add(add(wrist, fDir, -wristDist), rightEdgeDir, wWrist);
    const heelL = add(add(wrist, fDir, -4.5), leftEdgeDir, wHeel);
    const heelR = add(add(wrist, fDir, -4.5), rightEdgeDir, wHeel);
    const wristCreaseL = add(add(wrist, fDir, -wristDist), leftEdgeDir, wWrist * 0.72);
    const wristCreaseR = add(add(wrist, fDir, -wristDist), rightEdgeDir, wWrist * 0.72);

    if (grip === 'underhand' && !fromBelow) {
      details.push(
        `<path d="M ${pt(wristCreaseL)} Q ${pt(add(wrist, fDir, -wristDist + 1.5))} ${pt(wristCreaseR)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.15" stroke-linecap="round" opacity="0.78"/>`,
      );
      const gripPts = [
        P(-along * 0.92, across * 0.30),
        P(-along * 0.84, -across * 0.56),
        P(-along * 0.60, -across * 0.70),
        P(-along * 0.38, -across * 0.52),
        P(-along * 0.16, -across * 0.74),
        P(0, -across * 0.54),
        P(along * 0.16, -across * 0.74),
        P(along * 0.38, -across * 0.52),
        P(along * 0.60, -across * 0.70),
        P(along * 0.84, -across * 0.54),
        P(along * 0.92, across * 0.30),
        P(along * 0.72, across * 0.96),
        P(0, across * 1.04),
        P(-along * 0.72, across * 0.96),
      ];
      handShapePath = smoothClosedPath(gripPts);
      overlayParts.push(
        `  <path d="${handShapePath}" fill="${fillColor}" stroke="${strokeColor}" stroke-width="${STROKE}" stroke-linejoin="round"/>`,
      );
      for (const frac of [-0.38, 0.0, 0.38]) {
        const fTop = P(along * frac, -across * 0.50);
        const fBot = P(along * frac, across * 0.36);
        overlayParts.push(
          `  <line x1="${n(fTop[0])}" y1="${n(fTop[1])}" x2="${n(fBot[0])}" y2="${n(fBot[1])}" stroke="${INK_DETAIL}" stroke-width="1.05" stroke-linecap="round"/>`,
        );
      }
      overlayParts.push(
        `  <path d="M ${pt(P(-along * 0.58, across * 0.56))} Q ${pt(P(0, across * 0.68))} ${pt(P(along * 0.58, across * 0.56))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.0" stroke-linecap="round"/>`,
      );
      const thBase = add(add(wrist, fDir, -wristDist * 0.62), lateralSign < 0 ? leftEdgeDir : rightEdgeDir, wWrist * 1.08);
      const thMid = P(along * 1.24 * lateralSign, -across * 0.12);
      const thTip = P(along * 0.72 * lateralSign, across * 0.44);
      overlayParts.push(
        `  <path d="M ${pt(thBase)} Q ${pt(thMid)} ${pt(thTip)}" fill="${fillColor}" stroke="${strokeColor}" stroke-width="1.95" stroke-linecap="round" stroke-linejoin="round"/>`,
      );
    } else if (grip === 'underhand') {
      const openPts = [
        w0L, w1L, heelL,
        P(-along * 0.92, across * 0.18),
        P(-along * 0.84, -across * 0.64),
        P(-along * 0.60, -across * 0.80),
        P(-along * 0.38, -across * 0.60),
        P(-along * 0.16, -across * 0.84),
        P(0, -across * 0.62),
        P(along * 0.16, -across * 0.84),
        P(along * 0.38, -across * 0.60),
        P(along * 0.60, -across * 0.78),
        P(along * 0.84, -across * 0.62),
        P(along * 0.92, across * 0.18),
        heelR, w1R, w0R,
      ];
      const contour = smoothOpenPath(openPts);
      handShapePath = `${contour} Z`;
      overlayParts.push(
        `  <path d="${handShapePath}" fill="${fillColor}" stroke="none"/>`,
        `  <path d="${contour}" fill="none" stroke="${strokeColor}" stroke-width="${STROKE}" stroke-linecap="round" stroke-linejoin="round"/>`,
        `  <path d="M ${pt(wristCreaseL)} Q ${pt(add(wrist, fDir, -wristDist + 1.4))} ${pt(wristCreaseR)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.1" stroke-linecap="round" opacity="0.72"/>`,
        `  <path d="M ${pt(P(-along * 0.64, across * 0.36))} Q ${pt(P(0, across * 0.50))} ${pt(P(along * 0.64, across * 0.36))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.05" stroke-linecap="round"/>`,
      );
      for (const frac of [-0.38, 0.0, 0.38]) {
        const fTop = P(along * frac, -across * 0.58);
        const fBot = P(along * frac, across * 0.30);
        overlayParts.push(
          `  <line x1="${n(fTop[0])}" y1="${n(fTop[1])}" x2="${n(fBot[0])}" y2="${n(fBot[1])}" stroke="${INK_DETAIL}" stroke-width="1.05" stroke-linecap="round"/>`,
        );
      }
      const thBase = lateralSign < 0 ? heelL : heelR;
      const thOuter = P(along * 1.24 * lateralSign, -across * 0.04);
      const thTip = P(along * 0.72 * lateralSign, -across * 0.46);
      overlayParts.push(
        `  <path d="M ${pt(thBase)} Q ${pt(thOuter)} ${pt(thTip)}" fill="${fillColor}" stroke="${strokeColor}" stroke-width="1.95" stroke-linecap="round" stroke-linejoin="round"/>`,
      );
    } else if (grip === 'neutral') {
      const nAlong = lowerW * 0.76 * HS;
      const nAcross = lowerW * 0.94 * HS;
      const outSign = fromBelow ? -1 : 1;
      const openPts = [
        w0L, w1L,
        P(-nAlong * 0.88, outSign * nAcross * 0.74),
        P(0, outSign * nAcross * 0.96),
        P(nAlong * 0.88, outSign * nAcross * 0.74),
        w1R, w0R,
      ];
      const contour = smoothOpenPath(openPts);
      handShapePath = `${contour} Z`;
      overlayParts.push(
        `  <path d="${handShapePath}" fill="${fillColor}" stroke="none"/>`,
        `  <path d="${contour}" fill="none" stroke="${strokeColor}" stroke-width="${STROKE}" stroke-linecap="round" stroke-linejoin="round"/>`,
        `  <path d="M ${pt(wristCreaseL)} Q ${pt(add(wrist, fDir, -wristDist + 1.2))} ${pt(wristCreaseR)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.05" stroke-linecap="round" opacity="0.72"/>`,
      );
      const thPath = [
        `M ${pt(P(-nAlong * 0.28 * medialSign, -outSign * nAcross * 0.68))}`,
        `Q ${pt(P(nAlong * 0.18 * medialSign, 0))} ${pt(P(-nAlong * 0.12 * medialSign, outSign * nAcross * 0.74))}`,
        `Q ${pt(P(nAlong * 0.44 * medialSign, outSign * nAcross * 0.70))} ${pt(P(nAlong * 0.48 * medialSign, -outSign * nAcross * 0.30))}`,
      ].join(' ');
      overlayParts.push(
        `  <path d="${thPath}" fill="none" stroke="${strokeColor}" stroke-width="1.5" stroke-linecap="round"/>`,
      );
    } else {
      const face = gripFace ?? (!fromBelow ? 'back' : 'palm');
      if (face === 'back') {
        const openPts = [
          w0L, w1L, heelL,
          P(-along * 0.92, -across * 0.18),
          P(-along * 0.86, across * 0.68),
          P(-along * 0.30, across * 0.78),
          P(along * 0.30, across * 0.78),
          P(along * 0.86, across * 0.68),
          P(along * 0.92, -across * 0.18),
          heelR, w1R, w0R,
        ];
        const contour = smoothOpenPath(openPts);
        handShapePath = `${contour} Z`;
        overlayParts.push(
          `  <path d="${handShapePath}" fill="${fillColor}" stroke="none"/>`,
          `  <path d="${contour}" fill="none" stroke="${strokeColor}" stroke-width="${STROKE}" stroke-linecap="round" stroke-linejoin="round"/>`,
          `  <path d="M ${pt(wristCreaseL)} Q ${pt(add(wrist, fDir, -wristDist + 1.2))} ${pt(wristCreaseR)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.05" stroke-linecap="round" opacity="0.72"/>`,
          `  <path d="M ${pt(P(-along * 0.70, across * 0.14))} Q ${pt(P(0, across * 0.28))} ${pt(P(along * 0.70, across * 0.14))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.15" stroke-linecap="round"/>`,
        );
      } else {
        const openPts = [
          w0L, w1L, heelL,
          P(-along * 0.92, across * 0.20),
          P(-along * 0.90, -across * 0.56),
          P(-along * 0.72, -across * 1.02),
          P(0, -across * 1.12),
          P(along * 0.72, -across * 1.02),
          P(along * 0.90, -across * 0.56),
          P(along * 0.92, across * 0.20),
          heelR, w1R, w0R,
        ];
        const contour = smoothOpenPath(openPts);
        handShapePath = `${contour} Z`;
        overlayParts.push(
          `  <path d="${handShapePath}" fill="${fillColor}" stroke="none"/>`,
          `  <path d="${contour}" fill="none" stroke="${strokeColor}" stroke-width="${STROKE}" stroke-linecap="round" stroke-linejoin="round"/>`,
          `  <path d="M ${pt(wristCreaseL)} Q ${pt(add(wrist, fDir, -wristDist + 1.4))} ${pt(wristCreaseR)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.1" stroke-linecap="round" opacity="0.72"/>`,
          `  <path d="M ${pt(P(-along * 0.62, -across * 0.60))} Q ${pt(P(0, -across * 0.74))} ${pt(P(along * 0.62, -across * 0.60))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.0" stroke-linecap="round"/>`,
          `  <path d="M ${pt(P(-along * 0.78, across * 0.24))} Q ${pt(P(-along * 0.58, across * 0.60))} ${pt(P(-along * 0.38, across * 0.36))} Q ${pt(P(-along * 0.18, across * 0.64))} ${pt(P(0, across * 0.38))} Q ${pt(P(along * 0.18, across * 0.64))} ${pt(P(along * 0.38, across * 0.36))} Q ${pt(P(along * 0.58, across * 0.60))} ${pt(P(along * 0.78, across * 0.24))}" fill="none" stroke="${strokeColor}" stroke-width="1.45" stroke-linecap="round" stroke-linejoin="round"/>`,
        );
        for (const frac of [-0.38, 0.0, 0.38]) {
          const fBot = P(along * frac, across * 0.36);
          const fTop = P(along * frac, -across * 0.38);
          overlayParts.push(
            `  <line x1="${n(fBot[0])}" y1="${n(fBot[1])}" x2="${n(fTop[0])}" y2="${n(fTop[1])}" stroke="${INK_DETAIL}" stroke-width="1.0" stroke-linecap="round"/>`,
          );
        }
        const thBase = medialSign > 0 ? heelR : heelL;
        const thMid = P(along * 0.62 * medialSign, across * 0.88);
        const thTip = P(along * 0.06 * medialSign, across * 0.44);
        overlayParts.push(
          `  <path d="M ${pt(thBase)} Q ${pt(thMid)} ${pt(thTip)}" fill="${fillColor}" stroke="${strokeColor}" stroke-width="1.95" stroke-linecap="round" stroke-linejoin="round"/>`,
        );
      }
    }
  } else if (grip === 'flat') {
    const dirX = arm.flatDir ?? (wrist[0] >= elbow[0] ? 1 : -1);
    const flatY = arm.flatY ?? (wrist[1] + 4);
    const anchorDist = Math.min(13, fLen * 0.24);
    const uAnchor = Math.max(0, 1 - anchorDist / fLen);
    const frontIsL = fPerp[0] * dirX >= 0;
    const frontDir = frontIsL ? fPerp : [-fPerp[0], -fPerp[1]];
    const backDir = [-frontDir[0], -frontDir[1]];
    const wFront = evalProfileWidth(frontIsL ? lowerL : lowerR, uAnchor);
    const wBack = evalProfileWidth(frontIsL ? lowerR : lowerL, uAnchor);
    const anchorBack = add(add(wrist, fDir, -anchorDist), backDir, wBack);
    const anchorFront = add(add(wrist, fDir, -anchorDist), frontDir, wFront);

    const heelX = wrist[0] - dirX * 4.5;
    const palmX = wrist[0] + dirX * 7.5 * HS;
    const tipX = wrist[0] + dirX * 21.5 * HS;
    const openPts = [
      anchorBack,
      [heelX - dirX * 0.6, flatY - 3.6],
      [heelX + dirX * 1.8, flatY],
      [palmX, flatY],
      [tipX - dirX * 1.8, flatY],
      [tipX, flatY - 1.5],
      [tipX - dirX * 5.0, flatY - 3.3],
      [wrist[0] + dirX * 8.5, flatY - 4.8],
      [wrist[0] + dirX * 3.8, flatY - 6.6],
      anchorFront,
    ];
    handShapePath = `${smoothOpenPath(openPts)} Z`;
    details.push(
      `<path d="M ${n(wrist[0] + dirX * 5.5)} ${n(flatY - 2.6)} L ${n(tipX - dirX * 4.2)} ${n(flatY - 1.8)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.05" stroke-linecap="round" opacity="0.72"/>`,
    );
  } else if (grip === 'open') {
    const pSign = palmSide ?? 1;
    const palmDir = [fPerp[0] * pSign, fPerp[1] * pSign];
    const P = (u, v) => add(add(wrist, fDir, u), palmDir, v);
    const anchorDist = Math.min(12, fLen * 0.24);
    const uAnchor = Math.max(0, 1 - anchorDist / fLen);
    const wBack = evalProfileWidth(pSign > 0 ? lowerR : lowerL, uAnchor);
    const wPalm = evalProfileWidth(pSign > 0 ? lowerL : lowerR, uAnchor);
    const openPts = [
      P(-anchorDist, -wBack),
      P(-1.5, -lowerW * 0.42),
      P(6.5 * HS, -lowerW * 0.50 * HS),
      P(13.5 * HS, -lowerW * 0.22 * HS),
      P(14.5 * HS, lowerW * 0.16 * HS),
      P(9.0 * HS, lowerW * 0.52 * HS),
      P(1.5, lowerW * 0.50),
      P(-anchorDist, wPalm),
    ];
    handShapePath = `${smoothOpenPath(openPts)} Z`;
    details.push(
      `<path d="M ${pt(P(2.5, lowerW * 0.20))} Q ${pt(P(7.5, lowerW * 0.22))} ${pt(P(11.0, 0))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.05" stroke-linecap="round" opacity="0.68"/>`,
    );
  } else {
    // Closed gripping fist centered symmetrically on `wrist` so bar/dumbbell shafts pass dead-center.
    const defaultPalm = grip === 'underhand' ? -1 : 1;
    const pSign = palmSide ?? defaultPalm;
    const palmDir = [fPerp[0] * pSign, fPerp[1] * pSign];
    const P = (u, v) => add(add(wrist, fDir, u), palmDir, v);

    const anchorDist = Math.min(18, fLen * 0.30);
    const wristBack = Math.min(10.5, fLen * 0.18);
    const uAnchor = Math.max(0, 1 - anchorDist / fLen);
    const wBack = evalProfileWidth(pSign > 0 ? lowerR : lowerL, uAnchor);
    const wPalm = evalProfileWidth(pSign > 0 ? lowerL : lowerR, uAnchor);
    const wWrist = lowerW * 0.45;
    const along = lowerW * 0.82 * HS;
    const across = lowerW * 0.88 * HS;

    const openPts = [
      P(-anchorDist, -wBack),
      P(-wristBack, -wWrist),
      P(-along * 0.55, -across * 0.72),
      P(along * 0.38, -across * 0.78),
      P(along * 0.84, -across * 0.24),
      P(along * 0.78, across * 0.52),
      P(along * 0.18, across * 0.86),
      P(-along * 0.56, across * 0.74),
      P(-wristBack, wWrist),
      P(-anchorDist, wPalm),
    ];
    const contour = smoothOpenPath(openPts);
    handShapePath = `${contour} Z`;
    overlayParts.push(
      `  <path d="${handShapePath}" fill="${fillColor}" stroke="none"/>`,
      `  <path d="${contour}" fill="none" stroke="${strokeColor}" stroke-width="${STROKE}" stroke-linecap="round" stroke-linejoin="round"/>`,
      `  <line x1="${n(P(-wristBack - 1.5, -wWrist * 0.8)[0])}" y1="${n(P(-wristBack - 1.5, -wWrist * 0.8)[1])}" x2="${n(P(-wristBack - 1.5, wWrist * 0.8)[0])}" y2="${n(P(-wristBack - 1.5, wWrist * 0.8)[1])}" stroke="${INK_DETAIL}" stroke-width="1.05" stroke-linecap="round" opacity="0.72"/>`,
      `  <path d="M ${pt(P(along * 0.24, -across * 0.18))} Q ${pt(P(along * 0.38, across * 0.44))} ${pt(P(-along * 0.14, across * 0.52))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.25" stroke-linecap="round"/>`,
      `  <path d="M ${pt(P(-along * 0.38, across * 0.50))} Q ${pt(P(along * 0.04, across * 0.76))} ${pt(P(along * 0.34, across * 0.24))}" fill="none" stroke="${strokeColor}" stroke-width="1.45" stroke-linecap="round"/>`,
    );
  }

  const handOverlay = overlayParts.length ? `<g class="hand">\n${overlayParts.join('\n')}\n</g>` : '';

  return {
    upperShape: `<path d="${upperPath}"/>`,
    lowerShape: `<path d="${lowerPath}"/>`,
    handShape: `<path d="${handShapePath}"/>`,
    shapes: [
      `<path d="${upperPath}"/>`,
      `<path d="${lowerPath}"/>`,
      ...(isGripAligned && !fromBelow && grip === 'underhand' ? [] : [`<path d="${handShapePath}"/>`]),
    ],
    details,
    handOverlay,
  };
}

/** Fit athletic leg geometry: quad/hamstring contour, knee, gastrocnemius calf, and athletic shoe. */
/** Point on a thigh's outer (away-from-body-center) outline at femur param `tParam` (or at `refPt`'s height). */
export function thighOuterPoint(leg, refPt, centerX, tParam) {
  const { hip, knee, thighW = 16.5 } = leg;
  const tw = thighW * 0.97;
  const d = vec(hip, knee);
  const t = tParam ?? Math.max(0, Math.min(0.6, Math.abs(d[1]) > 1 ? (refPt[1] - hip[1]) / d[1] : 0));
  const prof = [[0, 0.98], [0.24, 1.06], [0.54, 0.98]];
  let w = prof[0][1];
  for (let i = 1; i < prof.length; i++) if (t >= prof[i - 1][0]) w = prof[i - 1][1] + (prof[i][1] - prof[i - 1][1]) * Math.min(1, (t - prof[i - 1][0]) / (prof[i][0] - prof[i - 1][0]));
  const c = lerpPt(hip, knee, t);
  let n = perp(unit(d));
  if ((c[0] + n[0] - centerX) * Math.sign(c[0] - centerX || 1) < (c[0] - centerX) * Math.sign(c[0] - centerX || 1)) n = [-n[0], -n[1]];
  return add(c, n, tw * w);
}

export function legGeometry(leg, { tuckHip = false } = {}) {
  const { hip, knee, ankle, foot, thighW = 16.5, calfW = 11, frontSide = 1, floorY } = leg;
  const s = frontSide >= 0 ? 1 : -1;
  const tw = thighW * 0.97;
  const cw = calfW * 0.98;

  const thighL = [
    [0.0, tw * (s > 0 ? 0.98 : 0.94)],
    [0.24, tw * (s > 0 ? 1.06 : 0.98)],
    [0.54, tw * (s > 0 ? 0.98 : 0.90)],
    [0.82, tw * 0.78],
    [1.0, tw * 0.68],
  ];
  const thighR = [
    [0.0, tw * (s > 0 ? 0.94 : 0.98)],
    [0.24, tw * (s > 0 ? 0.98 : 1.06)],
    [0.54, tw * (s > 0 ? 0.90 : 0.98)],
    [0.82, tw * 0.78],
    [1.0, tw * 0.68],
  ];
  if (tuckHip) {
    // Side view near leg: the hamstring emerges from *inside* the pelvis instead of capping out
    // behind it, so the engine hip bridge alone defines one smooth glute -> hamstring curve.
    const post = s > 0 ? thighR : thighL;
    post[0] = [0.0, tw * 0.30];
    post[1] = [0.24, tw * 0.86];
  }
  const thighPath = anatomicalSegment(hip, knee, thighL, thighR, tuckHip ? 0 : tw * 0.36, tw * 0.22);

  const calfL = [
    [0.0, cw * 0.92],
    [0.26, cw * (s > 0 ? 0.88 : 1.15)],
    [0.52, cw * (s > 0 ? 0.74 : 0.98)],
    [0.8, cw * (s > 0 ? 0.56 : 0.60)],
    [1.0, cw * 0.50],
  ];
  const calfR = [
    [0.0, cw * 0.92],
    [0.26, cw * (s > 0 ? 1.15 : 0.88)],
    [0.52, cw * (s > 0 ? 0.98 : 0.74)],
    [0.8, cw * (s > 0 ? 0.60 : 0.56)],
    [1.0, cw * 0.50],
  ];
  const calfPath = anatomicalSegment(knee, ankle, calfL, calfR, cw * 0.28, cw * 0.14);

  const shoeMode = leg.shoeMode ?? 'flat';
  const kDir = unit(vec(hip, knee));
  const kPerp = perp(kDir);
  const patellaA = add(lerpPt(hip, knee, 0.88), kPerp, tw * 0.32 * s);
  const patellaB = add(knee, kPerp, tw * 0.44 * s);
  const details = [
    `<path d="M ${pt(patellaA)} Q ${pt(patellaB)} ${pt(add(lerpPt(knee, ankle, 0.12), kPerp, cw * 0.36 * s))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.15" stroke-linecap="round" opacity="0.8"/>`,
  ];

  let shoePath = '';
  if (shoeMode === 'toePlant') {
    const soleY = floorY != null ? floorY : Math.max(ankle[1] + 24, foot[1]);
    const dirX = foot[0] >= ankle[0] ? 1 : -1;
    const toeX = foot[0];
    const shoePts = [
      [ankle[0] - dirX * 5.0, ankle[1] - 6.0],
      [ankle[0] + dirX * 5.5, ankle[1] - 2.0],
      [toeX + dirX * 6.0, soleY - 9.0],
      [toeX + dirX * 4.5, soleY],
      [toeX - dirX * 8.5, soleY],
      [ankle[0] - dirX * 9.0, ankle[1] + 10.0],
      [ankle[0] - dirX * 9.5, ankle[1] - 1.0],
    ];
    shoePath = smoothClosedPath(shoePts);
  } else if (shoeMode === 'floating') {
    const fVec = vec(ankle, foot);
    const fLen = Math.max(20, Math.min(34, len(fVec)));
    const fU = unit(fVec);
    const fP = perp(fU);
    const shinDir = unit(vec(knee, ankle));
    const soleSign = fP[0] * shinDir[0] + fP[1] * shinDir[1] >= 0 ? 1 : -1;
    const P = (u, v) => add(add(ankle, fU, u), fP, v * soleSign);
    const shoePts = [
      P(-6.5, -5.0),
      P(6.5, -4.5),
      P(fLen * 0.62, -2.5),
      P(fLen, 1.5),
      P(fLen - 1.5, 8.0),
      P(fLen * 0.35, 9.5),
      P(-8.0, 8.5),
      P(-9.5, 3.0),
    ];
    shoePath = smoothClosedPath(shoePts);
    details.push(
      `<line x1="${n(P(-6.5, 6.2)[0])}" y1="${n(P(-6.5, 6.2)[1])}" x2="${n(P(fLen - 2, 5.5)[0])}" y2="${n(P(fLen - 2, 5.5)[1])}" stroke="${INK_DETAIL}" stroke-width="1.15" stroke-linecap="round"/>`,
    );
  } else {
    const soleY = floorY != null ? floorY : Math.max(ankle[1] + 13, foot[1]);
    const dirX = foot[0] >= ankle[0] ? 1 : -1;
    const rawReach = Math.abs(foot[0] - ankle[0]);
    const heelBack = 8.8;
    const forefoot = Math.max(22, Math.min(34, rawReach * 0.86));
    const heelX = ankle[0] - dirX * heelBack;
    const toeX = ankle[0] + dirX * forefoot;
    const collarY = ankle[1] - 2.5;

    const shoePts = [
      [ankle[0] - dirX * 5.2, collarY],
      [ankle[0] + dirX * 5.8, collarY + 2],
      [ankle[0] + dirX * (forefoot * 0.48), soleY - 10.2],
      [toeX - dirX * 3.8, soleY - 7.0],
      [toeX, soleY - 2.8],
      [toeX - dirX * 2.8, soleY],
      [heelX + dirX * 2.0, soleY],
      [heelX - dirX * 1.2, soleY - 3.6],
      [heelX + dirX * 0.3, collarY + 4.8],
    ];
    shoePath = smoothClosedPath(shoePts);
    details.push(
      `<line x1="${n(heelX + dirX * 1.8)}" y1="${n(soleY - 3.1)}" x2="${n(toeX - dirX * 2.6)}" y2="${n(soleY - 3.1)}" stroke="${INK_DETAIL}" stroke-width="1.15" stroke-linecap="round"/>`,
    );
  }

  return {
    shapes: [`<path d="${thighPath}"/>`, `<path d="${calfPath}"/>`, `<path d="${shoePath}"/>`],
    details,
  };
}

/** Computes canonical anatomical anchors for a parametric 'side' or 'front' torso. */
export function canonicalAnchors(torso) {
  if (torso.canonical === 'side') {
    const { neck, hip, facing = 1, spineBend = 0 } = torso;
    const spine = vec(neck, hip);
    const L = len(spine);
    const u = unit(spine);
    const fwd = facing >= 0 ? [u[1], -u[0]] : [-u[1], u[0]];
    const S = (t, d) => add(add(neck, u, t * L), fwd, d + 4 * t * (1 - t) * spineBend);
    return {
      isSide: true,
      spineLen: L,
      spineDown: u,
      spineFwd: fwd,
      shoulderL: S(0.16, -2),
      shoulderR: S(0.15, 3),
      hipL: hip,
      hipR: hip,
    };
  }
  if (torso.canonical === 'front') {
    const { neck, hip, shrugLift = 0 } = torso;
    const spine = vec(neck, hip);
    const L = len(spine);
    const u = unit(spine);
    const r = [u[1], -u[0]];
    const P = (x, y) => add(add(neck, r, x), u, y);
    const shY = 16 - shrugLift;
    return {
      isSide: false,
      spineLen: L,
      spineDown: u,
      spineRight: r,
      shoulderL: P(-ANATOMY.shoulderHalf, shY),
      shoulderR: P(ANATOMY.shoulderHalf, shY),
      hipL: P(-22, L),
      hipR: P(22, L),
    };
  }
  return null;
}

/** Parametric canonical athlete torso ('side' or 'front'). */
export function torsoGeometry(torso, strokeColor = INK) {
  if (torso.canonical === 'side') {
    const {
      neck,
      hip,
      facing = 1,
      spineBend = 0,
      gluteExtra = 0,
      showShorts = true,
      showRibs = true,
    } = torso;
    const spine = vec(neck, hip);
    const L = len(spine);
    const u = unit(spine);
    const fwd = facing >= 0 ? [u[1], -u[0]] : [-u[1], u[0]];
    const S = (t, d) => add(add(neck, u, t * L), fwd, d + 4 * t * (1 - t) * spineBend);

    const profile = [
      S(0.00, 7.2),
      S(0.18, 22.5),
      S(0.42, 21.0),
      S(0.70, 16.0),
      S(0.95, 17.0),
      S(1.06, 7.5),
      S(1.05, -15.5 - gluteExtra * 0.45),
      S(0.92, -21.5 - gluteExtra * 0.65),
      S(0.64, -15.5),
      S(0.28, -21.5),
      S(0.01, -9.0),
    ];

    const details = [];
    if (showShorts) {
      details.push(
        `<path d="M ${pt(S(0.76, -17.0))} Q ${pt(S(0.78, 0))} ${pt(S(0.76, 16.5))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.4" stroke-linecap="round"/>`,
      );
    }
    if (showRibs) {
      const ribPts = [S(0.26, 8.5), S(0.46, 7.0), S(0.63, 5.5)];
      details.push(
        `<path d="${smoothOpenPath(ribPts)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.2" stroke-linecap="round" opacity="0.78"/>`,
      );
    }
    return {
      shapes: [`<path d="${smoothClosedPath(profile)}"/>`],
      details,
      anchors: canonicalAnchors(torso),
    };
  }

  const { neck, hip, shrugLift = 0, seated = false, pecs = true, turnX = 0 } = torso;
  const spine = vec(neck, hip);
  const L = len(spine);
  const u = unit(spine);
  const r = [u[1], -u[0]];
  const P = (x, y) => add(add(neck, r, x), u, y);

  const shY = 16 - shrugLift;
  const trapL = P(-9, -1 - shrugLift * 0.45);
  const trapR = P(9, -1 - shrugLift * 0.45);
  const midTrapL = P(-23, shY * 0.42 - shrugLift * 0.35);
  const midTrapR = P(23, shY * 0.42 - shrugLift * 0.35);
  const latL = P(-33, shY + 42);
  const latR = P(33, shY + 42);
  const waistY = L * 0.75;
  const waistL = P(-ANATOMY.waistHalf, waistY);
  const waistR = P(ANATOMY.waistHalf, waistY);
  const hipL = P(-34.5, L - 8);
  const hipR = P(34.5, L - 8);
  const hemExt = seated ? 13 : 20;
  const hemL = P(-37.5, L + hemExt);
  const hemR = P(37.5, L + hemExt);
  const crotch = P(turnX * 0.35, L + 12);
  const midL = P(-16, L + (seated ? 15 : 21));
  const midR = P(16, L + (seated ? 15 : 21));

  const bodyPts = [
    trapL, trapR, midTrapR,
    P(ANATOMY.shoulderHalf + 1, shY + 2),
    P(ANATOMY.shoulderHalf + 1, shY + 15),
    latR, waistR, hipR, hemR, midR, crotch, midL, hemL, hipL, waistL, latL,
    P(-(ANATOMY.shoulderHalf + 1), shY + 15),
    P(-(ANATOMY.shoulderHalf + 1), shY + 2),
    midTrapL,
  ];

  const details = [
    `<path d="M ${pt(waistL)} Q ${pt(P(turnX * 0.2, waistY + 3.5))} ${pt(waistR)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.5" stroke-linecap="round"/>`,
  ];
  // Shorts hem is drawn in index.mjs so its ends land exactly on each thigh's outer outline.
  const shorts = { hemL, hemR, midL, midR, crotch, strokeColor };

  if (pecs) {
    const span = ANATOMY.shoulderHalf * 0.74;
    const clavY = shY - 1;
    const pecY = clavY + (waistY - shY) * 0.34;
    const absY1 = pecY + (waistY - pecY) * 0.34;
    const absY2 = pecY + (waistY - pecY) * 0.72;
    details.push(
      `<path d="M ${pt(P(turnX - span * 0.85, clavY + 1))} Q ${pt(P(turnX - span * 0.35, clavY + 4))} ${pt(P(turnX - 3, clavY + 2.5))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.2" stroke-linecap="round" opacity="0.85"/>`,
      `<path d="M ${pt(P(turnX + 3, clavY + 2.5))} Q ${pt(P(turnX + span * 0.35, clavY + 4))} ${pt(P(turnX + span * 0.85, clavY + 1))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.2" stroke-linecap="round" opacity="0.85"/>`,
      `<path d="M ${pt(P(turnX - span * 0.92, pecY - 3))} Q ${pt(P(turnX - span * 0.44, pecY + 6))} ${pt(P(turnX - 2.5, pecY + 1.5))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.35" stroke-linecap="round"/>`,
      `<path d="M ${pt(P(turnX + 2.5, pecY + 1.5))} Q ${pt(P(turnX + span * 0.44, pecY + 6))} ${pt(P(turnX + span * 0.88, pecY - 3))}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.35" stroke-linecap="round"/>`,
      `<line x1="${n(P(turnX, absY1)[0])}" y1="${n(P(turnX, absY1)[1])}" x2="${n(P(turnX, absY2)[0])}" y2="${n(P(turnX, absY2)[1])}" stroke="${INK_DETAIL}" stroke-width="1.1" stroke-linecap="round" opacity="0.55"/>`,
    );
  }

  return {
    shapes: [`<path d="${smoothClosedPath(bodyPts)}"/>`],
    details,
    shorts,
    anchors: canonicalAnchors(torso),
  };
}
