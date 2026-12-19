import { EQUIP, EQUIPMENT, FILL, FILL_FAR, FLOOR, INK, INK_DETAIL } from '../../lib/theme.mjs';
import { add, len, lerpPt, n, perp, pt, smoothOpenPath, unit, vec } from '../../lib/geom.mjs';

function renderPlate(plate) {
  const [cx, cy, rx, ry, rot = 0, thickness = 7] = plate;
  const rad = (rot * Math.PI) / 180;
  const dx = Math.cos(rad) * thickness;
  const dy = Math.sin(rad) * thickness;
  return [
    `<g class="plate">`,
    `  <ellipse cx="${n(cx + dx)}" cy="${n(cy + dy)}" rx="${n(rx)}" ry="${n(ry)}" transform="rotate(${n(rot)} ${n(cx + dx)} ${n(cy + dy)})" fill="${FILL}" stroke="${EQUIP}" stroke-width="2"/>`,
    `  <ellipse cx="${n(cx)}" cy="${n(cy)}" rx="${n(rx)}" ry="${n(ry)}" transform="rotate(${n(rot)} ${n(cx)} ${n(cy)})" fill="${FILL}" stroke="${INK}" stroke-width="2.3"/>`,
    `  <ellipse cx="${n(cx)}" cy="${n(cy)}" rx="${n(rx * 0.46)}" ry="${n(ry * 0.46)}" transform="rotate(${n(rot)} ${n(cx)} ${n(cy)})" fill="none" stroke="${INK_DETAIL}" stroke-width="1.35"/>`,
    `  <ellipse cx="${n(cx)}" cy="${n(cy)}" rx="${n(Math.max(2.6, rx * 0.22))}" ry="${n(Math.max(4.5, ry * 0.14))}" transform="rotate(${n(rot)} ${n(cx)} ${n(cy)})" fill="${FILL}" stroke="${INK}" stroke-width="1.6"/>`,
    `</g>`,
  ].join('\n');
}

function renderBarSegment(a, b, barWidth, p, capA = true, capB = true) {
  const half = barWidth / 2;
  const aTop = add(a, p, half);
  const bTop = add(b, p, half);
  const bBot = add(b, p, -half);
  const aBot = add(a, p, -half);
  const poly = [aTop, bTop, bBot, aBot].map(pt).join(' ');
  const edges = [
    `<polygon points="${poly}" fill="${FILL}" stroke="none"/>`,
    `<line x1="${n(aTop[0])}" y1="${n(aTop[1])}" x2="${n(bTop[0])}" y2="${n(bTop[1])}" stroke="${INK}" stroke-width="2" stroke-linecap="round"/>`,
    `<line x1="${n(aBot[0])}" y1="${n(aBot[1])}" x2="${n(bBot[0])}" y2="${n(bBot[1])}" stroke="${INK}" stroke-width="2" stroke-linecap="round"/>`,
  ];
  if (capA) edges.push(`<line x1="${n(aTop[0])}" y1="${n(aTop[1])}" x2="${n(aBot[0])}" y2="${n(aBot[1])}" stroke="${INK}" stroke-width="2" stroke-linecap="round"/>`);
  if (capB) edges.push(`<line x1="${n(bTop[0])}" y1="${n(bTop[1])}" x2="${n(bBot[0])}" y2="${n(bBot[1])}" stroke="${INK}" stroke-width="2" stroke-linecap="round"/>`);
  return edges.join('\n');
}

function renderBarEmergingFromPlate(plate, barLeft, barRight, barWidth, dir, p, leftIsEnd, rightIsEnd) {
  const [cx, cy, rx, ry, rot = 0, thickness = 7] = plate;
  const rad = (rot * Math.PI) / 180;
  const backVec = [Math.cos(rad) * thickness, Math.sin(rad) * thickness];
  const toLeft = vec([cx, cy], barLeft);
  const toRight = vec([cx, cy], barRight);
  const dotLeft = toLeft[0] * backVec[0] + toLeft[1] * backVec[1];
  const dotRight = toRight[0] * backVec[0] + toRight[1] * backVec[1];

  const out = [];
  const collarRx = Math.max(2.4, rx * 0.22);
  const collarRy = Math.max(4.2, ry * 0.13);

  if (dotLeft < 0) {
    const start = add([cx, cy], dir, -1);
    out.push(renderBarSegment(start, barLeft, barWidth, p, false, leftIsEnd));
    out.push(
      `<ellipse cx="${n(cx)}" cy="${n(cy)}" rx="${n(collarRx)}" ry="${n(collarRy)}" transform="rotate(${n(rot)} ${n(cx)} ${n(cy)})" fill="none" stroke="${INK}" stroke-width="1.6"/>`,
    );
  } else if (dotRight < 0) {
    const start = add([cx, cy], dir, 1);
    out.push(renderBarSegment(start, barRight, barWidth, p, false, rightIsEnd));
    out.push(
      `<ellipse cx="${n(cx)}" cy="${n(cy)}" rx="${n(collarRx)}" ry="${n(collarRy)}" transform="rotate(${n(rot)} ${n(cx)} ${n(cy)})" fill="none" stroke="${INK}" stroke-width="1.6"/>`,
    );
  }
  return out.join('\n');
}

export function ezBarPoints(l, r) {
  const dir = unit(vec(l, r));
  const p = perp(dir);
  return [
    l,
    lerpPt(l, r, 0.21),
    add(lerpPt(l, r, 0.30), p, -11),
    add(lerpPt(l, r, 0.50), p, 10),
    add(lerpPt(l, r, 0.70), p, -11),
    lerpPt(l, r, 0.79),
    r,
  ];
}

export function barbellSegments(item) {
  if (item.plateSide) {
    const c = [item.plateSide[0], item.plateSide[1]];
    return [[c, c]];
  }
  const [l, r] = [item.left, item.right];
  if (item.ezBar) {
    const pts = ezBarPoints(l, r);
    const segs = [];
    for (let i = 0; i < pts.length - 1; i++) segs.push([pts[i], pts[i + 1]]);
    return segs;
  }
  return [[l, r]];
}

export function dumbbellHandleSegments(item) {
  const [cx, cy] = item.center;
  if (item.view === 'end') return [[[cx, cy], [cx, cy]]];
  const rad = ((item.rot ?? 0) * Math.PI) / 180;
  const half = item.spread ?? 20;
  const dx = Math.cos(rad) * half;
  const dy = Math.sin(rad) * half;
  return [[[cx - dx, cy - dy], [cx + dx, cy + dy]]];
}

function renderBench(item) {
  const parts = [];
  const railH = EQUIPMENT.benchRailH;
  const legW = EQUIPMENT.benchLegW;
  const footR = EQUIPMENT.benchFootR;
  const wheelR = EQUIPMENT.benchWheelR;

  const angledTube = (a, b, w = legW, stroke = EQUIP, rx = 2.5) => {
    const d = vec(a, b);
    const l = len(d);
    const ang = (Math.atan2(d[1], d[0]) * 180) / Math.PI;
    return `<rect x="${n(a[0])}" y="${n(a[1] - w / 2)}" width="${n(l)}" height="${n(w)}" rx="${n(rx)}" transform="rotate(${n(ang)} ${n(a[0])} ${n(a[1])})" fill="${FILL}" stroke="${stroke}" stroke-width="2"/>`;
  };
  const padRect = (a, b, th) => {
    const d = vec(a, b);
    const l = len(d);
    const ang = (Math.atan2(d[1], d[0]) * 180) / Math.PI;
    return `<rect x="${n(a[0])}" y="${n(a[1] - th / 2)}" width="${n(l)}" height="${n(th)}" rx="6" transform="rotate(${n(ang)} ${n(a[0])} ${n(a[1])})" fill="${FILL}" stroke="${INK}" stroke-width="2.3"/>`;
  };
  const footCap = (cx, fY) => [
    `<circle cx="${n(cx)}" cy="${n(fY - footR)}" r="${n(footR)}" fill="${FILL}" stroke="${EQUIP}" stroke-width="2.1"/>`,
    `<circle cx="${n(cx)}" cy="${n(fY - footR)}" r="${n(footR * 0.44)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.2"/>`,
  ].join('\n');
  const foamRoller = (cx, cy, rr = EQUIPMENT.benchRollerR) => [
    `<circle cx="${n(cx)}" cy="${n(cy)}" r="${n(rr)}" fill="${FILL}" stroke="${INK}" stroke-width="2.2"/>`,
    `<circle cx="${n(cx)}" cy="${n(cy)}" r="${n(rr * 0.62)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.15"/>`,
    `<circle cx="${n(cx)}" cy="${n(cy)}" r="${n(rr * 0.28)}" fill="${FILL}" stroke="${EQUIP}" stroke-width="1.4"/>`,
  ].join('\n');

  const renderFidChassis = (railLeftX, railRightX, fY, rearLegX, frontLegX, opts = {}) => {
    const rY = opts.railY ?? (fY - 76);
    const splay = 15;
    if (opts.rackX != null && opts.rackTopY != null) {
      parts.push(
        `<rect x="${n(opts.rackX - 6)}" y="${n(opts.rackTopY)}" width="12" height="${n(fY - opts.rackTopY)}" rx="3" fill="${FILL}" stroke="${EQUIP}" stroke-width="2"/>`,
        `<path d="M ${n(opts.rackX - 8)} ${n(opts.rackTopY + 16)} L ${n(opts.rackX + 16)} ${n(opts.rackTopY + 16)} L ${n(opts.rackX + 16)} ${n(opts.rackTopY + 7)}" fill="none" stroke="${EQUIP}" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/>`,
      );
    }
    parts.push(
      angledTube([rearLegX, rY + railH - 1], [rearLegX - splay, fY - footR], legW),
      angledTube([frontLegX, rY + railH - 1], [frontLegX + splay, fY - footR], legW),
      footCap(rearLegX - splay, fY),
      footCap(frontLegX + splay, fY),
    );
    const overhangLeft = railLeftX - 10;
    parts.push(
      `<rect x="${n(overhangLeft)}" y="${n(rY)}" width="${n(railRightX - overhangLeft)}" height="${n(railH)}" rx="3" fill="${FILL}" stroke="${EQUIP}" stroke-width="2"/>`,
      `<circle cx="${n(overhangLeft - 2)}" cy="${n(rY + railH / 2)}" r="${n(wheelR)}" fill="${FILL}" stroke="${EQUIP}" stroke-width="2"/>`,
      `<circle cx="${n(overhangLeft - 2)}" cy="${n(rY + railH / 2)}" r="2" fill="${INK_DETAIL}"/>`,
      `<circle cx="${n(rearLegX)}" cy="${n(rY + railH / 2)}" r="1.8" fill="${EQUIP}"/>`,
      `<circle cx="${n(frontLegX)}" cy="${n(rY + railH / 2)}" r="1.8" fill="${EQUIP}"/>`,
    );
    if (opts.notches) {
      for (const t of [0.24, 0.38, 0.52]) {
        const nx = railLeftX + (railRightX - railLeftX) * t;
        parts.push(`<path d="M ${n(nx - 3)} ${n(rY)} L ${n(nx)} ${n(rY - 3.5)} L ${n(nx + 3)} ${n(rY)}" fill="none" stroke="${EQUIP}" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"/>`);
      }
    }
  };

  if (item.type === 'bench' && item.view === 'front') {
    const { x, y, width, height = EQUIPMENT.benchPadThickness, legH = EQUIPMENT.benchLegH, backrestTopY } = item;
    const floorY = y + height + legH;
    const cx = x + width / 2;
    if (backrestTopY != null) {
      const bw = 72;
      parts.push(
        `<rect x="${n(cx - bw / 2)}" y="${n(backrestTopY)}" width="${n(bw)}" height="${n(y - backrestTopY + 8)}" rx="7" fill="${FILL}" stroke="${EQUIP}" stroke-width="2"/>`,
      );
    }
    parts.push(
      `<rect x="${n(cx - 5.5)}" y="${n(y + height)}" width="11" height="${n(legH - footR)}" rx="2" fill="${FILL}" stroke="${EQUIP}" stroke-width="2"/>`,
      `<rect x="${n(x + 8)}" y="${n(floorY - footR * 2 + 1)}" width="${n(width - 16)}" height="${n(footR * 2 - 2)}" rx="4" fill="${FILL}" stroke="${EQUIP}" stroke-width="2"/>`,
      `<rect x="${n(x + 2)}" y="${n(floorY - footR * 2)}" width="9" height="${n(footR * 2)}" rx="3" fill="${FILL}" stroke="${INK}" stroke-width="2"/>`,
      `<rect x="${n(x + width - 11)}" y="${n(floorY - footR * 2)}" width="9" height="${n(footR * 2)}" rx="3" fill="${FILL}" stroke="${INK}" stroke-width="2"/>`,
      `<rect x="${n(x)}" y="${n(y)}" width="${n(width)}" height="${n(height)}" rx="6" fill="${FILL}" stroke="${INK}" stroke-width="2.3"/>`,
    );
    return `<g class="bench">${parts.join('\n')}</g>`;
  }

  if (item.type === 'bench') {
    const { x, y, width, height = EQUIPMENT.benchPadThickness, legH = EQUIPMENT.benchLegH, rackX, rackTopY } = item;
    const floorY = y + height + legH;
    const railY = y + height + 2;
    const rearLegX = x + 36;
    const frontLegX = x + width - 36;
    renderFidChassis(x + 12, x + width - 8, floorY, rearLegX, frontLegX, { railY, rackX, rackTopY });
    const splitGap = 4;
    const backW = Math.round((width - splitGap) * 0.66);
    const seatW = width - splitGap - backW;
    parts.push(
      `<rect x="${n(x)}" y="${n(y)}" width="${n(backW)}" height="${n(height)}" rx="6" fill="${FILL}" stroke="${INK}" stroke-width="2.3"/>`,
      `<rect x="${n(x + backW + splitGap)}" y="${n(y)}" width="${n(seatW)}" height="${n(height)}" rx="6" fill="${FILL}" stroke="${INK}" stroke-width="2.3"/>`,
    );
    return `<g class="bench">${parts.join('\n')}</g>`;
  }

  if (item.style === 'declineAb') {
    const { backrest, spine, frontPost, hinge, legHolder, rollerPads = [], floorY = 456, thickness = EQUIPMENT.benchPadThickness } = item;
    if (spine) {
      parts.push(angledTube(spine[0], spine[1], railH, EQUIP, 3));
      parts.push(footCap(spine[0][0], floorY));
    }
    if (hinge) parts.push(angledTube(hinge[0], hinge[1], 8, EQUIP, 2));
    if (frontPost) {
      parts.push(angledTube(frontPost[0], frontPost[1], legW, EQUIP, 2.5));
      parts.push(footCap(frontPost[1][0], floorY));
    }
    if (legHolder?.stem) parts.push(angledTube(legHolder.stem[0], legHolder.stem[1], 8, EQUIP, 2));
    if (hinge) {
      parts.push(`<circle cx="${n(hinge[1][0])}" cy="${n(hinge[1][1])}" r="2.2" fill="${INK_DETAIL}" stroke="${EQUIP}" stroke-width="1.2"/>`);
    }
    if (backrest) parts.push(padRect(backrest[0], backrest[1], thickness));
    for (const [rx, ry, rr = EQUIPMENT.benchRollerR] of rollerPads) {
      parts.push(foamRoller(rx, ry, rr));
    }
    return `<g class="incline-bench decline-ab">${parts.join('\n')}</g>`;
  }

  const {
    seat,
    backrest,
    floorY = 456,
    thickness = EQUIPMENT.benchPadThickness,
    rail = [114, 326],
    legs = [144, 300],
    brace,
    seatStrut,
    elevationPosts = [],
    legHolder,
    rollerPads = [],
  } = item;
  const railY = floorY - 76;
  renderFidChassis(rail[0], rail[1], floorY, legs[0], legs[1], { railY, notches: Boolean(brace) });

  for (const [ea, eb] of elevationPosts) parts.push(angledTube(ea, eb, 8, EQUIP, 2));
  if (brace) parts.push(angledTube(brace[0], brace[1], 6, EQUIP, 2));
  if (seatStrut) parts.push(angledTube(seatStrut[0], seatStrut[1], 6, EQUIP, 2));
  if (legHolder) {
    if (legHolder.stem) parts.push(angledTube(legHolder.stem[0], legHolder.stem[1], 8.5, EQUIP, 2.5));
    if (legHolder.post) {
      parts.push(angledTube(legHolder.post[0], legHolder.post[1], 9, EQUIP, 2.5));
      const [jx, jy] = legHolder.stem ? legHolder.stem[1] : lerpPt(legHolder.post[0], legHolder.post[1], 0.35);
      parts.push(`<circle cx="${n(jx)}" cy="${n(jy)}" r="2.2" fill="${INK_DETAIL}" stroke="${EQUIP}" stroke-width="1.2"/>`);
    }
  }
  if (backrest) parts.push(padRect(backrest[0], backrest[1], thickness));
  if (seat) parts.push(padRect(seat[0], seat[1], thickness));
  for (const [rx, ry, rr = EQUIPMENT.benchRollerR] of rollerPads) {
    parts.push(foamRoller(rx, ry, rr));
  }
  return `<g class="incline-bench">${parts.join('\n')}</g>`;
}

export function renderEquipmentItem(item) {
  switch (item.type) {
    case 'floor': {
      const { y, x1 = 52, x2 = 460 } = item;
      return `<line x1="${n(x1)}" y1="${n(y)}" x2="${n(x2)}" y2="${n(y)}" stroke="${FLOOR}" stroke-width="2" stroke-linecap="round"/>`;
    }
    case 'barbell': {
      const parts = [];
      const [l, r] = [item.left, item.right];
      const barWidth = item.barWidth ?? 5.5;
      const dir = unit(vec(l, r));
      const p = perp(dir);

      const renderShaft = () => {
        if (item.ezBar) {
          const pts = ezBarPoints(l, r);
          const dPath = `M ${pt(pts[0])} ${pts.slice(1).map((q) => `L ${pt(q)}`).join(' ')}`;
          return [
            `<path d="${dPath}" fill="none" stroke="${FILL}" stroke-width="${barWidth + 3}" stroke-linecap="round" stroke-linejoin="round"/>`,
            `<path d="${dPath}" fill="none" stroke="${INK}" stroke-width="${barWidth}" stroke-linecap="round" stroke-linejoin="round"/>`,
            `<path d="${dPath}" fill="none" stroke="${FILL}" stroke-width="${barWidth - 3}" stroke-linecap="round" stroke-linejoin="round"/>`,
          ].join('\n');
        }
        return renderBarSegment(l, r, barWidth, p);
      };

      if (item.plateBack) parts.push(renderPlate(item.plateBack));
      if (!item.plateSide) parts.push(renderShaft());
      if (item.plateL) parts.push(renderPlate(item.plateL));
      if (item.plateR) parts.push(renderPlate(item.plateR));
      if (!item.plateSide) {
        const innerTargetL = item.plateR ? [item.plateR[0], item.plateR[1]] : r;
        const innerTargetR = item.plateL ? [item.plateL[0], item.plateL[1]] : l;
        if (item.plateL) {
          const rightEnd = item.ezBar ? ezBarPoints(l, r)[1] : lerpPt([item.plateL[0], item.plateL[1]], innerTargetL, 0.45);
          parts.push(renderBarEmergingFromPlate(item.plateL, l, rightEnd, barWidth, dir, p, true, false));
        }
        if (item.plateR) {
          const leftEnd = item.ezBar ? ezBarPoints(l, r)[5] : lerpPt([item.plateR[0], item.plateR[1]], innerTargetR, 0.45);
          parts.push(renderBarEmergingFromPlate(item.plateR, leftEnd, r, barWidth, dir, p, false, true));
        }
      }
      if (item.plateSide) {
        const [cx, cy, rad] = item.plateSide;
        parts.push(
          `<g class="plate-side">`,
          `  <circle cx="${n(cx)}" cy="${n(cy)}" r="${n(rad)}" fill="${FILL}" stroke="${INK}" stroke-width="2.5"/>`,
          `  <circle cx="${n(cx)}" cy="${n(cy)}" r="${n(rad * 0.72)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.4"/>`,
          `  <circle cx="${n(cx)}" cy="${n(cy)}" r="${n(Math.max(5.5, rad * 0.16))}" fill="${FILL}" stroke="${INK}" stroke-width="2.0"/>`,
          `  <circle cx="${n(cx)}" cy="${n(cy)}" r="${n(Math.max(2.0, rad * 0.06))}" fill="${INK_DETAIL}"/>`,
          `</g>`,
        );
      }
      return `<g class="barbell">${parts.join('\n')}</g>`;
    }
    case 'bench':
    case 'inclineBench':
      return renderBench(item);
    case 'dumbbell': {
      const [cx, cy] = item.center;
      const rot = item.rot ?? 0;
      const r = item.radius ?? EQUIPMENT.dumbbellR;
      const spread = item.spread ?? EQUIPMENT.dumbbellSpread;
      if (item.view === 'end') {
        return [
          `<g class="dumbbell-end">`,
          `  <circle cx="${n(cx)}" cy="${n(cy)}" r="${n(r)}" fill="${FILL}" fill-opacity="1" stroke="${INK}" stroke-width="2.3"/>`,
          `  <circle cx="${n(cx)}" cy="${n(cy)}" r="${n(r * 0.62)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.3"/>`,
          `  <circle cx="${n(cx)}" cy="${n(cy)}" r="${n(Math.max(3.4, r * 0.22))}" fill="${FILL}" stroke="${INK}" stroke-width="1.75"/>`,
          `</g>`,
        ].join('\n');
      }
      const plateW = item.plateW ?? EQUIPMENT.dumbbellPlateW;
      const leftX = cx - spread - plateW + 2;
      const rightX = cx + spread - 2;
      return [
        `<g transform="rotate(${n(rot)} ${n(cx)} ${n(cy)})">`,
        `  <rect x="${n(cx - spread)}" y="${n(cy - 3.9)}" width="${n(spread * 2)}" height="7.8" rx="3" fill="${FILL}" stroke="${INK}" stroke-width="2.1"/>`,
        `  <rect x="${n(leftX)}" y="${n(cy - r)}" width="${n(plateW)}" height="${n(r * 2)}" rx="3.8" fill="${FILL}" stroke="${INK}" stroke-width="2.3"/>`,
        `  <line x1="${n(leftX + plateW * 0.42)}" y1="${n(cy - r + 4)}" x2="${n(leftX + plateW * 0.42)}" y2="${n(cy + r - 4)}" stroke="${INK_DETAIL}" stroke-width="1.15" stroke-linecap="round"/>`,
        `  <rect x="${n(rightX)}" y="${n(cy - r)}" width="${n(plateW)}" height="${n(r * 2)}" rx="3.8" fill="${FILL}" stroke="${INK}" stroke-width="2.3"/>`,
        `  <line x1="${n(rightX + plateW * 0.58)}" y1="${n(cy - r + 4)}" x2="${n(rightX + plateW * 0.58)}" y2="${n(cy + r - 4)}" stroke="${INK_DETAIL}" stroke-width="1.15" stroke-linecap="round"/>`,
        `</g>`,
      ].join('\n');
    }
    case 'wall': {
      const { x, topY = 58, bottomY = 432, side = 'left' } = item;
      const dir = side === 'left' ? -1 : 1;
      const parts = [
        `<line x1="${n(x)}" y1="${n(topY)}" x2="${n(x)}" y2="${n(bottomY)}" stroke="${EQUIP}" stroke-width="2.8" stroke-linecap="round"/>`,
      ];
      for (let y = topY + 12; y <= bottomY - 12; y += 22) {
        parts.push(`<line x1="${n(x)}" y1="${n(y)}" x2="${n(x + dir * 13)}" y2="${n(y + 11)}" stroke="${FLOOR}" stroke-width="1.6" stroke-linecap="round"/>`);
      }
      return `<g class="wall">${parts.join('\n')}</g>`;
    }
    case 'band': {
      const { points = [], topEdge, botEdge, tails = [], width = 10, backBand = false } = item;
      const parts = [];
      const strokeC = backBand ? EQUIP : INK;
      const fillC = backBand ? FILL_FAR : FILL;

      if (topEdge && botEdge && topEdge.length >= 2 && botEdge.length >= 2) {
        const topD = smoothOpenPath(topEdge);
        const revBot = [...botEdge].reverse();
        const botD = smoothOpenPath(revBot);
        const polyD = `${topD} L ${pt(revBot[0])} ${botD.replace(/^M\s+[^\s]+\s+[^\s]+/, '')} Z`;
        parts.push(
          `<path d="${polyD}" fill="${fillC}" stroke="${strokeC}" stroke-width="2.0" stroke-linecap="round" stroke-linejoin="round"/>`,
        );
        const midPts = topEdge.map((p, i) => {
          const j = Math.min(botEdge.length - 1, Math.round((i * (botEdge.length - 1)) / Math.max(1, topEdge.length - 1)));
          return lerpPt(p, botEdge[j], 0.5);
        });
        parts.push(
          `<path d="${smoothOpenPath(midPts)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.05" stroke-linecap="round" opacity="0.72"/>`,
        );
      } else if (points.length >= 2) {
        const d = smoothOpenPath(points);
        parts.push(
          `<path d="${d}" fill="none" stroke="${strokeC}" stroke-width="${n(width)}" stroke-linecap="round" stroke-linejoin="round"/>`,
          `<path d="${d}" fill="none" stroke="${fillC}" stroke-width="${n(Math.max(2.5, width - 4.2))}" stroke-linecap="round" stroke-linejoin="round"/>`,
        );
      }

      for (const tail of tails) {
        if (!tail || tail.length < 2) continue;
        const td = smoothOpenPath(tail);
        parts.push(
          `<path d="${td}" fill="none" stroke="${strokeC}" stroke-width="${n(Math.max(5.5, width * 0.62))}" stroke-linecap="round" stroke-linejoin="round"/>`,
          `<path d="${td}" fill="none" stroke="${fillC}" stroke-width="${n(Math.max(2.2, width * 0.62 - 3.6))}" stroke-linecap="round" stroke-linejoin="round"/>`,
        );
      }
      return `<g class="band">${parts.join('\n')}</g>`;
    }
    default:
      throw new Error(`Unknown full-body equipment type: ${item.type}`);
  }
}
