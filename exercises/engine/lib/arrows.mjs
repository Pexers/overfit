import { ARROW, BG } from './theme.mjs';
import { add, lerpPt, n, perp, pt, unit, vec } from './geom.mjs';

function arrowHead(tip, fromDir, size = 11.5) {
  const u = unit(fromDir);
  const p = perp(u);
  const base = add(tip, u, -size);
  const left = add(base, p, size * 0.54);
  const right = add(base, p, -size * 0.54);
  return `<polygon points="${pt(tip)} ${pt(left)} ${pt(right)}" fill="${ARROW}"/>`;
}

export function renderArrow(arrow) {
  const { type = 'straight', from, to, control, doubleEnded = false, dashed = false } = arrow;
  const dashAttr = dashed ? ' stroke-dasharray="6 5"' : '';
  if (type === 'rotate') {
    const [cx, cy] = arrow.center;
    const rx = arrow.rx ?? 14;
    const ry = arrow.ry ?? 30;
    const rotDeg = arrow.rot ?? 0;
    const startDeg = arrow.startDeg ?? 115;
    const endDeg = arrow.endDeg ?? -115;
    const steps = 20;
    const rotRad = (rotDeg * Math.PI) / 180;
    const cosR = Math.cos(rotRad);
    const sinR = Math.sin(rotRad);
    const evalPt = (deg) => {
      const a = (deg * Math.PI) / 180;
      const lx = Math.cos(a) * rx;
      const ly = Math.sin(a) * ry;
      return [cx + lx * cosR - ly * sinR, cy + lx * sinR + ly * cosR];
    };
    const pts = [];
    for (let i = 0; i <= steps; i++) {
      const deg = startDeg + ((endDeg - startDeg) * i) / steps;
      pts.push(evalPt(deg));
    }
    const tip = pts[pts.length - 1];
    const prev = pts[pts.length - 2];
    const tang = vec(prev, tip);
    const bodyPts = [...pts.slice(0, -1), add(tip, unit(tang), -5)];
    const d = `M ${pt(bodyPts[0])} ` + bodyPts.slice(1).map((p) => `L ${pt(p)}`).join(' ');
    return [
      `<g class="movement-arrow">`,
      `  <path d="${d}" fill="none" stroke="${BG}" stroke-width="6.5" stroke-linecap="round" opacity="0.88"/>`,
      `  <path d="${d}" fill="none" stroke="${ARROW}" stroke-width="3.1" stroke-linecap="round"${dashAttr}/>`,
      `  ${arrowHead(tip, tang, 11.5)}`,
      `</g>`,
    ].join('\n');
  }
  if (type === 'arc' && control) {
    const endTangent = vec(control, to);
    const startTangent = vec(control, from);
    const tipEnd = add(to, unit(endTangent), -6);
    const tipStart = doubleEnded ? add(from, unit(startTangent), -6) : from;
    return [
      `<g class="movement-arrow">`,
      `  <path d="M ${pt(tipStart)} Q ${pt(control)} ${pt(tipEnd)}" fill="none" stroke="${ARROW}" stroke-width="3" stroke-linecap="round"${dashAttr}/>`,
      `  ${arrowHead(to, endTangent, 11.5)}`,
      doubleEnded ? `  ${arrowHead(from, startTangent, 11.5)}` : '',
      `</g>`,
    ].join('\n');
  }
  const d = vec(from, to);
  const u = unit(d);
  const lineEnd = add(to, u, -7);
  const lineStart = doubleEnded ? add(from, u, 7) : from;
  return [
    `<g class="movement-arrow">`,
    `  <line x1="${n(lineStart[0])}" y1="${n(lineStart[1])}" x2="${n(lineEnd[0])}" y2="${n(lineEnd[1])}" stroke="${ARROW}" stroke-width="3" stroke-linecap="round"${dashAttr}/>`,
    `  ${arrowHead(to, d, 11.5)}`,
    doubleEnded ? `  ${arrowHead(from, [-d[0], -d[1]], 11.5)}` : '',
    `</g>`,
  ].join('\n');
}

export function sampleArrow(arrow) {
  if (arrow.type === 'rotate') {
    const [cx, cy] = arrow.center;
    const rx = arrow.rx ?? 14;
    const ry = arrow.ry ?? 30;
    const startDeg = arrow.startDeg ?? 115;
    const endDeg = arrow.endDeg ?? -115;
    const pts = [];
    for (let i = 0; i <= 12; i++) {
      const a = ((startDeg + ((endDeg - startDeg) * i) / 12) * Math.PI) / 180;
      pts.push([cx + Math.cos(a) * rx, cy + Math.sin(a) * ry]);
    }
    return pts;
  }
  const pts = [];
  for (let i = 0; i <= 12; i++) {
    const t = i / 12;
    if (arrow.type === 'arc' && arrow.control) {
      const mt = 1 - t;
      pts.push([
        mt * mt * arrow.from[0] + 2 * mt * t * arrow.control[0] + t * t * arrow.to[0],
        mt * mt * arrow.from[1] + 2 * mt * t * arrow.control[1] + t * t * arrow.to[1],
      ]);
    } else {
      pts.push(lerpPt(arrow.from, arrow.to, t));
    }
  }
  return pts;
}
