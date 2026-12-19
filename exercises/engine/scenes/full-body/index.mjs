import { FILL, FILL_FAR, INK, INK_DETAIL, INK_FAR, STROKE } from '../../lib/theme.mjs';
import { add, dot, dualPassSilhouette, lerpPt, perp, pt, smoothClosedPath, unit, vec } from '../../lib/geom.mjs';
import { armGeometry, headAndNeck, legGeometry, torsoGeometry } from './figure.mjs';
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
    const legL = figure.legL ? legGeometry(figure.legL) : null;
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
        const backDir = dot(thPerp, a.spineFwd) <= 0 ? thPerp : [-thPerp[0], -thPerp[1]];
        const thW = leg.thighW ?? 16.5;
        const gExtra = figure.torso.gluteExtra ?? 0;
        const gluteApex = add(add(figure.torso.neck, a.spineDown, a.spineLen * 0.90), a.spineFwd, -(20.5 + gExtra * 0.6));
        const hamTop = add(lerpPt(leg.hip, leg.knee, 0.26), backDir, thW * 0.98);
        const bridgeMid = add(lerpPt(gluteApex, hamTop, 0.48), unit(add(backDir, [-a.spineFwd[0], -a.spineFwd[1]])), 3.2);
        const hipIn = add(leg.hip, a.spineFwd, 4);
        const thighIn = lerpPt(leg.hip, leg.knee, 0.30);
        hipBridgeShapes.push(`<path d="${smoothClosedPath([gluteApex, bridgeMid, hamTop, thighIn, hipIn])}"/>`);
      }

      const coreShapes = [...torso.shapes, ...hipBridgeShapes, ...head.shapes, ...(legL ? legL.shapes : [])];
      const coreDetails = [...torso.details, ...head.details, ...(legL ? legL.details : [])];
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
