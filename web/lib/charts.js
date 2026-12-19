// Crisp responsive SVG charts for Statistics (PR progression & workout frequency).
import { convertFromKg, weightNumberText } from '../core/overfit.mjs';

const NS = 'http://www.w3.org/2000/svg';

function el(tag, attrs = {}, text = null) {
  const node = document.createElementNS(NS, tag);
  for (const [k, v] of Object.entries(attrs)) node.setAttribute(k, String(v));
  if (text !== null) node.textContent = text;
  return node;
}

function shortDate(iso) {
  const months = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
  const [, m, d] = iso.split('-');
  return `${months[Number(m) - 1]} ${Number(d)}`;
}

/**
 * Renders an exercise progression line + area chart with highlighted PR peaks.
 * metric: 'maxWeight' | 'est1Rm' | 'volume' (when weightless: Max Reps / Total Reps)
 */
export function renderProgressChart(container, points, { unit, metric, weightless = false, onSelect }) {
  container.replaceChildren();
  if (!points || !points.length) {
    const empty = document.createElement('p');
    empty.className = 'chart-empty';
    empty.textContent = 'Log workouts with this exercise to chart progress and PRs.';
    container.append(empty);
    return;
  }

  const isRepsMode = weightless || points.every((p) => (p.maxWeightKg || 0) <= 0);
  const values = points.map((p) => {
    if (isRepsMode) {
      return metric === 'volume' ? (p.totalReps || p.bestRepsAtMax || 0) : (p.bestRepsAtMax || 0);
    }
    const kg = metric === 'est1Rm' ? p.est1RmKg : metric === 'volume' ? p.volumeKg : p.maxWeightKg;
    return convertFromKg(kg, unit);
  });

  const W = 680;
  const H = 240;
  const padL = 56;
  const padR = 20;
  const padT = 22;
  const padB = 34;
  const plotW = W - padL - padR;
  const plotH = H - padT - padB;

  const rawMin = Math.min(...values);
  const rawMax = Math.max(...values);
  const span = rawMax - rawMin || Math.max(rawMax * 0.2, 10);
  const minV = Math.max(0, rawMin - span * 0.15);
  const maxV = rawMax + span * 0.15;

  const xAt = (i) => (points.length === 1 ? padL + plotW / 2 : padL + (i / (points.length - 1)) * plotW);
  const yAt = (v) => padT + plotH - ((v - minV) / (maxV - minV || 1)) * plotH;

  const svg = el('svg', { viewBox: `0 0 ${W} ${H}`, class: 'chart-svg', role: 'img', 'aria-label': 'Exercise progress chart' });

  // Horizontal grid lines & Y axis labels
  const ticks = 4;
  for (let t = 0; t <= ticks; t++) {
    const ratio = t / ticks;
    const v = minV + (maxV - minV) * ratio;
    const y = yAt(v);
    svg.append(el('line', { x1: padL, y1: y.toFixed(1), x2: W - padR, y2: y.toFixed(1), class: 'chart-grid' }));
    const label = v >= 1000 ? `${(v / 1000).toFixed(1)}k` : String(isRepsMode ? Math.round(v) : Math.round(v * 10) / 10);
    svg.append(el('text', { x: padL - 10, y: (y + 4).toFixed(1), 'text-anchor': 'end', class: 'chart-axis' }, label));
  }

  // X axis labels (up to 6 evenly spaced dates)
  const xStep = Math.max(1, Math.ceil(points.length / 6));
  for (let i = 0; i < points.length; i += xStep) {
    svg.append(el('text', { x: xAt(i).toFixed(1), y: H - 10, 'text-anchor': 'middle', class: 'chart-axis' }, shortDate(points[i].date)));
  }
  if (points.length > 1 && (points.length - 1) % xStep !== 0) {
    const last = points.length - 1;
    svg.append(el('text', { x: xAt(last).toFixed(1), y: H - 10, 'text-anchor': 'end', class: 'chart-axis' }, shortDate(points[last].date)));
  }

  // Area fill + Line path
  if (points.length > 1) {
    const lineCoords = points.map((_, i) => `${xAt(i).toFixed(1)},${yAt(values[i]).toFixed(1)}`);
    const areaD = `M ${xAt(0).toFixed(1)},${(padT + plotH).toFixed(1)} L ${lineCoords.join(' L ')} L ${xAt(points.length - 1).toFixed(1)},${(padT + plotH).toFixed(1)} Z`;
    svg.append(el('path', { d: areaD, class: 'chart-area' }));
    svg.append(el('path', { d: `M ${lineCoords.join(' L ')}`, class: 'chart-line' }));
  }

  // Data points with PR emphasis
  const tooltip = document.createElement('div');
  tooltip.className = 'chart-readout';

  const setReadout = (p, v) => {
    if (isRepsMode) {
      const prFlag = metric !== 'volume' && Boolean(p.isRepsPr);
      tooltip.textContent = `${p.date} · ${Math.round(v)} reps (${p.sets} ${p.sets === 1 ? 'set' : 'sets'})${prFlag ? ' ★ PR' : ''}`;
      return;
    }
    const kg = metric === 'est1Rm' ? p.est1RmKg : metric === 'volume' ? p.volumeKg : p.maxWeightKg;
    const valStr = metric === 'volume' ? `${Math.round(v)} ${unit}` : `${weightNumberText(kg, unit)} ${unit}`;
    const prFlag = (metric === 'est1Rm' ? p.is1RmPr : metric === 'maxWeight' ? p.isWeightPr : false);
    tooltip.textContent = `${p.date} · ${valStr} (${p.sets} ${p.sets === 1 ? 'set' : 'sets'}${metric === 'maxWeight' ? ` · ${p.bestRepsAtMax} reps` : ''})${prFlag ? ' ★ PR' : ''}`;
  };

  points.forEach((p, i) => {
    const cx = xAt(i);
    const cy = yAt(values[i]);
    const isPr = isRepsMode
      ? (metric !== 'volume' && Boolean(p.isRepsPr))
      : (metric === 'est1Rm' ? p.is1RmPr : metric === 'maxWeight' ? p.isWeightPr : false);
    const dot = el('circle', {
      cx: cx.toFixed(1),
      cy: cy.toFixed(1),
      r: isPr ? 5.5 : 4,
      class: isPr ? 'chart-dot pr' : 'chart-dot',
      tabindex: '0',
    });
    const show = () => {
      setReadout(p, values[i]);
      if (onSelect) onSelect(p);
    };
    dot.addEventListener('mouseenter', show);
    dot.addEventListener('focus', show);
    dot.addEventListener('click', show);
    svg.append(dot);
  });

  setReadout(points[points.length - 1], values[values.length - 1]);
  container.append(svg, tooltip);
}

/** Renders a clean workouts-per-period bar chart. */
export function renderFrequencyChart(container, periods) {
  container.replaceChildren();
  if (!periods || !periods.length) {
    const empty = document.createElement('p');
    empty.className = 'chart-empty';
    empty.textContent = 'No workouts recorded in this time range.';
    container.append(empty);
    return;
  }

  const W = 520;
  const H = 180;
  const padL = 32;
  const padR = 12;
  const padT = 18;
  const padB = 30;
  const plotW = W - padL - padR;
  const plotH = H - padT - padB;
  const maxC = Math.max(...periods.map((p) => p.count), 1);

  const svg = el('svg', { viewBox: `0 0 ${W} ${H}`, class: 'chart-svg', role: 'img', 'aria-label': 'Workout frequency chart' });
  const slotW = plotW / periods.length;
  const barW = Math.min(32, Math.max(10, slotW * 0.58));

  const yTicks = maxC === 1 ? [0, 1] : [0, Math.round(maxC / 2), maxC];
  for (const v of yTicks) {
    const y = padT + plotH - (v / maxC) * plotH;
    svg.append(el('line', { x1: padL, y1: y.toFixed(1), x2: W - padR, y2: y.toFixed(1), class: 'chart-grid' }));
    svg.append(el('text', { x: padL - 8, y: (y + 4).toFixed(1), 'text-anchor': 'end', class: 'chart-axis' }, String(v)));
  }

  const labelEvery = periods.length > 8 ? 2 : 1;
  periods.forEach((p, i) => {
    const h = (p.count / maxC) * plotH;
    const x = padL + i * slotW + (slotW - barW) / 2;
    const y = padT + plotH - h;
    svg.append(el('rect', { x: x.toFixed(1), y: y.toFixed(1), width: barW.toFixed(1), height: Math.max(2, h).toFixed(1), rx: 4, class: 'chart-bar' }));
    if (i % labelEvery === 0 || i === periods.length - 1) {
      svg.append(el('text', { x: (x + barW / 2).toFixed(1), y: H - 8, 'text-anchor': 'middle', class: 'chart-axis' }, p.label));
    }
  });

  container.append(svg);
}
