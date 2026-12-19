import { FILL, INK, STROKE } from './theme.mjs';

export const n = (v) => Number(v.toFixed(1));
export const pt = ([x, y]) => `${n(x)},${n(y)}`;

export function vec(a, b) {
  return [b[0] - a[0], b[1] - a[1]];
}

export function dot(a, b) {
  return a[0] * b[0] + a[1] * b[1];
}

export function len([x, y]) {
  return Math.hypot(x, y) || 1;
}

export function unit(v) {
  const l = len(v);
  return [v[0] / l, v[1] / l];
}

export function perp([x, y]) {
  return [-y, x];
}

export function add(a, b, s = 1) {
  return [a[0] + b[0] * s, a[1] + b[1] * s];
}

export function lerpPt(a, b, t) {
  return [a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t];
}

/** Rotates local (x, y) point around origin by deg, scales by s, translates by origin. */
export function xform(origin, deg, scale, lx, ly, flipX = 1) {
  const rad = (deg * Math.PI) / 180;
  const c = Math.cos(rad);
  const s = Math.sin(rad);
  const sx = lx * scale * flipX;
  const sy = ly * scale;
  return [origin[0] + sx * c - sy * s, origin[1] + sx * s + sy * c];
}

export function distToSegment(p, a, b) {
  const vx = b[0] - a[0];
  const vy = b[1] - a[1];
  const l2 = vx * vx + vy * vy;
  if (l2 === 0) return Math.hypot(p[0] - a[0], p[1] - a[1]);
  const t = Math.max(0, Math.min(1, ((p[0] - a[0]) * vx + (p[1] - a[1]) * vy) / l2));
  return Math.hypot(p[0] - (a[0] + t * vx), p[1] - (a[1] + t * vy));
}

export function projectParam(p, a, b) {
  const vx = b[0] - a[0];
  const vy = b[1] - a[1];
  const l2 = vx * vx + vy * vy;
  if (l2 === 0) return 0;
  return ((p[0] - a[0]) * vx + (p[1] - a[1]) * vy) / l2;
}

/** Catmull-Rom smooth closed path from control points. */
export function smoothClosedPath(pts) {
  const count = pts.length;
  const out = [];
  for (let i = 0; i < count; i++) {
    const p0 = pts[(i - 1 + count) % count];
    const p1 = pts[i];
    const p2 = pts[(i + 1) % count];
    const p3 = pts[(i + 2) % count];
    const c1 = [p1[0] + (p2[0] - p0[0]) / 6, p1[1] + (p2[1] - p0[1]) / 6];
    const c2 = [p2[0] - (p3[0] - p1[0]) / 6, p2[1] - (p3[1] - p1[1]) / 6];
    if (i === 0) out.push(`M ${pt(p1)}`);
    out.push(`C ${pt(c1)} ${pt(c2)} ${pt(p2)}`);
  }
  out.push('Z');
  return out.join(' ');
}

/** Smooth open polyline path. */
export function smoothOpenPath(pts) {
  if (pts.length < 2) return '';
  if (pts.length === 2) return `M ${pt(pts[0])} L ${pt(pts[1])}`;
  const out = [`M ${pt(pts[0])}`];
  for (let i = 0; i < pts.length - 1; i++) {
    const p0 = pts[Math.max(0, i - 1)];
    const p1 = pts[i];
    const p2 = pts[i + 1];
    const p3 = pts[Math.min(pts.length - 1, i + 2)];
    const c1 = [p1[0] + (p2[0] - p0[0]) / 6, p1[1] + (p2[1] - p0[1]) / 6];
    const c2 = [p2[0] - (p3[0] - p1[0]) / 6, p2[1] - (p3[1] - p1[1]) / 6];
    out.push(`C ${pt(c1)} ${pt(c2)} ${pt(p2)}`);
  }
  return out.join(' ');
}

/**
 * Dual-pass silhouette renderer: merges shape fragments with a crisp unified exterior stroke
 * and zero artificial joint seams, then layers subtle anatomical interior lines on top.
 */
export function dualPassSilhouette(shapeTags, detailTags = [], strokeW = STROKE, strokeColor = INK, fillColor = FILL) {
  const outlinePass = shapeTags
    .map((tag) =>
      tag.replace(
        '/>',
        ` fill="${strokeColor}" stroke="${strokeColor}" stroke-width="${n(strokeW * 2)}" stroke-linejoin="round" stroke-linecap="round"/>`,
      ),
    )
    .join('\n  ');
  const fillPass = shapeTags
    .map((tag) => tag.replace('/>', ` fill="${fillColor}" stroke="none"/>`))
    .join('\n  ');
  const details = detailTags.length ? `\n  ${detailTags.join('\n  ')}` : '';
  return `<g>\n  ${outlinePass}\n  ${fillPass}${details}\n</g>`;
}

/** Builds an anatomically sculpted muscle-profiled segment along axis a -> b. */
export function anatomicalSegment(a, b, leftProfile, rightProfile, capStart = 0.35, capEnd = 0.35) {
  const d = vec(a, b);
  const u = unit(d);
  const p = perp(u);

  const leftPts = leftProfile.map(([t, w]) => add(lerpPt(a, b, t), p, w));
  const rightPts = [...rightProfile].reverse().map(([t, w]) => add(lerpPt(a, b, t), p, -w));

  const endCap = capEnd > 0 ? [add(b, u, capEnd)] : [];
  const startCap = capStart > 0 ? [add(a, u, -capStart)] : [];

  return smoothClosedPath([...leftPts, ...endCap, ...rightPts, ...startCap]);
}

export function evalProfileWidth(profile, u) {
  const clamped = Math.max(0, Math.min(1, u));
  for (let i = 0; i < profile.length - 1; i++) {
    const [t0, w0] = profile[i];
    const [t1, w1] = profile[i + 1];
    if (clamped >= t0 && clamped <= t1) {
      const f = t1 === t0 ? 0 : (clamped - t0) / (t1 - t0);
      return w0 + (w1 - w0) * f;
    }
  }
  return profile[profile.length - 1][1];
}
