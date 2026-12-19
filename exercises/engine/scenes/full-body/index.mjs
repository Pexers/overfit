import { FILL, FILL_FAR, INK, INK_DETAIL, INK_FAR, STROKE } from '../../lib/theme.mjs';
import { add, dot, dualPassSilhouette, len, lerpPt, perp, pt, smoothClosedPath, smoothOpenPath, unit, vec } from '../../lib/geom.mjs';
import { armGeometry, thighOuterPoint, headAndNeck, legGeometry, torsoGeometry } from './figure.mjs';
import { renderEquipmentItem } from './equipment.mjs';
import { validateFullBodyFrame, validateFullBodyPair } from './validate.mjs';


export default {
  id: 'full-body',
  validate: validateFullBodyFrame,
  validatePair: validateFullBodyPair,
  render(frame) {
    const { figure = {}, equipment = [] } = frame;
    const eqBehind = equipment.filter((e) => (e.layer ?? 'behind') === 'behind');
    const eqMid = equipment.filter((e) => e.layer === 'mid');
    const eqFront = equipment.filter((e) => e.layer === 'front');

    const layers = [...eqBehind.map(renderEquipmentItem)];

    const isSide = figure.torso.canonical === 'side';
    const torso = torsoGeometry(figure.torso, INK);
    const head = headAndNeck(figure.head, figure.neck, INK);

    const farStroke = isSide ? INK_FAR : INK;
    const farFill = isSide ? FILL_FAR : FILL;

    const legR = figure.legR ? legGeometry(figure.legR) : null;
    const legL = figure.legL ? legGeometry(figure.legL, { tuckHip: figure.torso.canonical === 'side' }) : null;
    const armR = figure.armR ? armGeometry(figure.armR, farStroke, farFill, 'R') : null;
    const armL = figure.armL ? armGeometry(figure.armL, INK, FILL, 'L') : null;

    if (isSide) {
      if (armR) layers.push(dualPassSilhouette(armR.shapes, [], STROKE * 0.9, farStroke, farFill));
      if (legR) layers.push(dualPassSilhouette(legR.shapes, [], STROKE * 0.9, farStroke, farFill));

      const hipBridgeShapes = [];
      if (figure.legL) {
        const a = torso.anchors;
        const leg = figure.legL;
        const thDir = unit(vec(leg.hip, leg.knee));
        const thPerp = perp(thDir);
        const legS = (leg.frontSide ?? 1) >= 0 ? 1 : -1;
        // Exact posterior (hamstring) normal of legL, matching legGeometry's frontSide convention
        const backDir = [-thPerp[0] * legS, -thPerp[1] * legS];
        const tw = (leg.thighW ?? 16.5) * 0.97;
        const gExtra = figure.torso.gluteExtra ?? 0;
        const spineBend = figure.torso.spineBend ?? 0;
        const S = (t, d) =>
          add(add(figure.torso.neck, a.spineDown, a.spineLen * t), a.spineFwd, d + 4 * t * (1 - t) * spineBend);

        // One continuous posterior curve: lower back -> glute apex -> rounds down onto the
        // hamstring line (tangent to it), so the glute always lands level with the thigh.
        // Rides just inside the thigh's hamstring outline so the union edge hands over tangentially (no step).
        const backAt = (t, k = 0.88) => add(lerpPt(leg.hip, leg.knee, t), backDir, tw * k);
        const L = len(vec(leg.hip, leg.knee));
        const g1 = S(0.64, -15.5);
        const g2 = S(0.90, -(21.5 + gExtra * 0.65));
        // Posterior hamstring line: P(u) = backAt(0) + thDir*u. Corner C = where the
        // glute's downward tangent (spineDown from g2) meets that line.
        const h0 = backAt(0);
        const dx = h0[0] - g2[0], dy = h0[1] - g2[1];
        const det = a.spineDown[0] * -thDir[1] - a.spineDown[1] * -thDir[0];
        let outer;
        let tEnd = 0.6;
        const sDown = Math.abs(det) > 0.2 ? (dx * -thDir[1] - dy * -thDir[0]) / det : 0;
        // Only round the corner when it lies below the glute apex; otherwise fall back to a plain spline.
        if (Math.abs(det) > 0.2 && sDown > 0) {
          const uLine = (a.spineDown[0] * dy - a.spineDown[1] * dx) / det;
          const C = add(g2, a.spineDown, sDown);
          // Large, circular corner (radius ~ the full glute drop) so the buttock reads round, never pointed.
          const r = Math.max(14, Math.min(sDown, 0.45 * L, 42));
          const p0 = add(C, a.spineDown, -r);
          const p3 = add(C, thDir, r);
          const tP3 = Math.max(0, (uLine + r) / L);
          tEnd = Math.min(0.8, tP3 + 0.25);
          const k = 0.5523 * r; // cubic approximation of a circular arc
          // g1 -> p0 is one cubic whose end tangent is spineDown, so the arc starts with no kink.
          const lead = Math.max(6, len(vec(g1, p0)) * 0.4);
          const lowBackTan = unit(vec(S(0.64, -15.5), S(0.92, -(21.5 + gExtra * 0.65))));
          outer = `M ${pt(g1)} C ${pt(add(g1, lowBackTan, lead))} ${pt(add(p0, a.spineDown, -lead))} ${pt(p0)} C ${pt(add(p0, a.spineDown, k))} ${pt(add(p3, thDir, -k))} ${pt(p3)} L ${pt(backAt(tEnd, 0.6))}`;
        } else {
          outer = smoothOpenPath([g1, g2, backAt(0.3), backAt(tEnd)]);
        }
        const thighIn = lerpPt(leg.hip, leg.knee, tEnd);
        const hipIn = add(leg.hip, a.spineFwd, 4);
        const coreIn = S(0.70, 0);
        const bridgePath = `${outer} L ${pt(thighIn)} L ${pt(hipIn)} L ${pt(coreIn)} Z`;
        hipBridgeShapes.push(`<path d="${bridgePath}"/>`);
      }

      const coreShapes = [...torso.shapes, ...hipBridgeShapes, ...head.shapes, ...(legL ? legL.shapes : [])];
      const coreDetails = [...torso.details, ...head.details, ...(legL ? legL.details : [])];
      if (figure.legL && figure.torso.showShorts !== false) {
        // Side-view shorts leg opening: a cuff straight across the near thigh (front -> back outline).
        const lg = figure.legL;
        const tw = (lg.thighW ?? 16.5) * 0.97;
        const t = 0.34;
        const c = lerpPt(lg.hip, lg.knee, t);
        const nrm = perp(unit(vec(lg.hip, lg.knee)));
        // Curved like fabric wrapping a cylinder: the middle dips toward the knee.
        const dn = unit(vec(lg.hip, lg.knee));
        coreDetails.push(`<path d="M ${pt(add(c, nrm, tw * 1.05))} Q ${pt(add(c, dn, tw * 0.45))} ${pt(add(c, nrm, -tw * 1.05))}" fill="none" stroke="${INK}" stroke-width="1.9" stroke-linecap="round"/>`);
      }
      layers.push(dualPassSilhouette(coreShapes, coreDetails, STROKE, INK, FILL));
      if (eqMid.length) layers.push(...eqMid.map(renderEquipmentItem));
      if (armL) {
        layers.push(dualPassSilhouette(armL.shapes, armL.details, STROKE, INK, FILL));
        layers.push(armL.handOverlay);
      }
    } else {
      const coreShapes = [
        ...(legR ? legR.shapes : []),
        ...(legL ? legL.shapes : []),
        ...torso.shapes,
        ...head.shapes,
        ...(armR && !figure.armROverlay ? (figure.forearmsInFront ? [armR.upperShape] : armR.shapes) : []),
        ...(armL ? (figure.forearmsInFront ? [armL.upperShape] : armL.shapes) : []),
      ];
      const coreDetails = [
        ...(legR ? legR.details : []),
        ...(legL ? legL.details : []),
        ...torso.details,
        ...head.details,
        ...(!figure.forearmsInFront && !figure.armROverlay && armR ? armR.details : []),
        ...(!figure.forearmsInFront && armL ? armL.details : []),
      ];

      const sL = torso.anchors?.shoulderL;
      const sR = torso.anchors?.shoulderR;
      const sDown = torso.anchors?.spineDown ?? [0, 1];
      const sRight = torso.anchors?.spineRight ?? [1, 0];
      if (sL && sR && !figure.noArmpitCreases) {
        if (!figure.armL || dot(vec(figure.armL.shoulder, figure.armL.elbow), sDown) > 0) {
          const a1 = add(add(sL, sRight, 6), sDown, 22);
          const a2 = add(add(sL, sRight, 9), sDown, 13);
          const a3 = add(add(sL, sRight, 6), sDown, 4);
          coreDetails.push(`<path d="M ${pt(a1)} Q ${pt(a2)} ${pt(a3)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.3" stroke-linecap="round"/>`);
        }
        if (!figure.armR || dot(vec(figure.armR.shoulder, figure.armR.elbow), sDown) > 0) {
          const b1 = add(add(sR, sRight, -6), sDown, 22);
          const b2 = add(add(sR, sRight, -9), sDown, 13);
          const b3 = add(add(sR, sRight, -6), sDown, 4);
          coreDetails.push(`<path d="M ${pt(b1)} Q ${pt(b2)} ${pt(b3)}" fill="none" stroke="${INK_DETAIL}" stroke-width="1.3" stroke-linecap="round"/>`);
        }
      }

      if (torso.shorts) {
        // Shorts hem wraps each thigh: a cuff line straight across the thigh (outer outline -> inner
        // outline, perpendicular to the femur) joined through the crotch. Works standing or seated.
        const { hemL, hemR, crotch, strokeColor } = torso.shorts;
        const cx = (hemL[0] + hemR[0]) / 2;
        const cuff = (leg, hem) => {
          const d = vec(leg.hip, leg.knee);
          const vertical = Math.abs(d[1]) >= Math.abs(d[0]) * 1.5;
          const t = vertical ? Math.max(0.1, Math.min(0.45, (hem[1] - leg.hip[1]) / d[1])) : 0.32;
          const outer = thighOuterPoint(leg, lerpPt(leg.hip, leg.knee, t), cx, t);
          const c = lerpPt(leg.hip, leg.knee, t);
          return { outer, inner: [c[0] + (c[0] - outer[0]) * 0.92, c[1] + (c[1] - outer[1]) * 0.92] };
        };
        const legs = [figure.legL, figure.legR].filter(Boolean).sort((a, b) => a.hip[0] - b.hip[0]);
        if (legs.length === 2) {
          const l = cuff(legs[0], hemL);
          const r = cuff(legs[1], hemR);
          // Each leg opening is a rounded cuff (dips toward the knee), joined up through the crotch.
          const sag = (o, i, leg) => add(lerpPt(o, i, 0.5), unit(vec(leg.hip, leg.knee)), 5);
          coreDetails.push(`<path d="M ${pt(l.outer)} Q ${pt(sag(l.outer, l.inner, legs[0]))} ${pt(l.inner)} L ${pt(crotch)} L ${pt(r.inner)} Q ${pt(sag(r.inner, r.outer, legs[1]))} ${pt(r.outer)}" fill="none" stroke="${strokeColor}" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"/>`);
        } else {
          const { midL, midR } = torso.shorts;
          coreDetails.push(`<path d="M ${pt(hemL)} L ${pt(midL)} L ${pt(crotch)} L ${pt(midR)} L ${pt(hemR)}" fill="none" stroke="${strokeColor}" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"/>`);
        }
      }
      layers.push(dualPassSilhouette(coreShapes, coreDetails, STROKE, INK, FILL));
      if (figure.forearmsInFront) {
        if (armR) layers.push(dualPassSilhouette([armR.lowerShape], armR.details, STROKE, INK, FILL));
        if (armL) layers.push(dualPassSilhouette([armL.lowerShape], armL.details, STROKE, INK, FILL));
      }
      if (figure.armROverlay && armR) {
        layers.push(dualPassSilhouette(armR.shapes, armR.details, STROKE, INK, FILL));
      }
      if (eqMid.length) layers.push(...eqMid.map(renderEquipmentItem));
      if (figure.handsOverBar !== false) {
        if (armR) layers.push(armR.handOverlay);
        if (armL) layers.push(armL.handOverlay);
      }
    }

    layers.push(...eqFront.map(renderEquipmentItem));
    return layers;
  },
};
