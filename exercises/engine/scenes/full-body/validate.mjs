import { ANATOMY, EQUIPMENT } from '../../lib/theme.mjs';
import { distToSegment, dot, projectParam, unit, vec, xform } from '../../lib/geom.mjs';
import { sampleArrow } from '../../lib/arrows.mjs';
import { canonicalAnchors } from './figure.mjs';
import { barbellSegments, dumbbellHandleSegments, ezBarPoints } from './equipment.mjs';

const VALID_GRIPS = new Set(['overhand', 'underhand', 'neutral']);
const FREE_GRIPS = new Set(['flat', 'open', 'fist']);

export function validateFullBodyFrame(frame, tag) {
  const fig = frame.figure;
  if (!fig) throw new Error(`${tag}: missing figure`);

  // Guardrail 0: Single canonical Overfit athlete proportions
  const anchors = canonicalAnchors(fig.torso ?? {});
  if (!anchors) {
    throw new Error(`${tag}: torso must use canonical "side" or "front" builder to guarantee consistent proportions`);
  }
  if (!fig.head || !fig.neck) throw new Error(`${tag}: missing head or neck`);
  const [hx, hy, hScale = 1, hRot = 0, hView = 'front', hFacing = 1] = fig.head;
  if (Math.abs(hScale - ANATOMY.headScale) > ANATOMY.headScaleTol) {
    throw new Error(`${tag}: head scale (${hScale}) must equal canonical ${ANATOMY.headScale}`);
  }
  if (Math.hypot(fig.neck[0] - fig.torso.neck[0], fig.neck[1] - fig.torso.neck[1]) > 1.5) {
    throw new Error(`${tag}: figure.neck (${fig.neck}) must match torso.neck (${fig.torso.neck}) to prevent neck seams`);
  }

  const neckDist = Math.hypot(fig.neck[0] - hx, fig.neck[1] - hy);
  if (neckDist < ANATOMY.neckMin || neckDist > ANATOMY.neckMax) {
    throw new Error(`${tag}: neck length (${neckDist.toFixed(1)}px) out of canonical bounds [${ANATOMY.neckMin}, ${ANATOMY.neckMax}]`);
  }
  const fSign = hFacing >= 0 ? 1 : -1;
  const T = (lx, ly) => xform([hx, hy], hRot, hScale, lx, ly, fSign);
  const headDown = unit(vec(T(0, 0), T(0, 1)));
  const headFwd = unit(vec(T(0, 0), T(1, 0)));
  const neckDir = unit(vec([hx, hy], fig.neck));
  const neckAngleDeg = (Math.acos(Math.max(-1, Math.min(1, dot(headDown, neckDir)))) * 180) / Math.PI;
  if (neckAngleDeg > ANATOMY.neckAngleMaxDeg) {
    throw new Error(`${tag}: neck twists ${neckAngleDeg.toFixed(1)}° from head axis (max ${ANATOMY.neckAngleMaxDeg}°)`);
  }
  if (anchors.isSide) {
    if (hView !== 'side') throw new Error(`${tag}: canonical side torso requires "side" head view (got ${hView})`);
    if (dot(headFwd, anchors.spineFwd) < 0.35) {
      throw new Error(`${tag}: side head facing direction disagrees with torso facing`);
    }
  } else {
    const spineHeadAngle = (Math.acos(Math.max(-1, Math.min(1, dot(headDown, anchors.spineDown)))) * 180) / Math.PI;
    if (spineHeadAngle > 32) {
      throw new Error(`${tag}: front head tilts ${spineHeadAngle.toFixed(1)}° away from torso spine (max 32°)`);
    }
  }

  if (anchors.spineLen < ANATOMY.torsoMin || anchors.spineLen > ANATOMY.torsoMax) {
    throw new Error(`${tag}: torso spine length (${anchors.spineLen.toFixed(1)}px) out of canonical bounds [${ANATOMY.torsoMin}, ${ANATOMY.torsoMax}]`);
  }

  // Guardrail 1: canonical athletic limb widths, bone lengths, and joint attachment
  for (const key of ['armL', 'armR']) {
    const arm = fig[key];
    if (!arm) continue;
    const isFar = anchors.isSide && key === 'armR';
    const uw = arm.upperW ?? (isFar ? ANATOMY.upperWFar : ANATOMY.upperW);
    const lw = arm.lowerW ?? (isFar ? ANATOMY.lowerWFar : ANATOMY.lowerW);
    const uwMin = isFar ? 9.6 : 10.2;
    const uwMax = isFar ? 10.6 : 11.0;
    const lwMin = isFar ? 7.2 : 7.6;
    const lwMax = isFar ? 8.2 : 8.4;
    if (uw < uwMin || uw > uwMax) throw new Error(`${tag}: ${key}.upperW (${uw}) out of canonical range [${uwMin}, ${uwMax}]`);
    if (lw < lwMin || lw > lwMax) throw new Error(`${tag}: ${key}.lowerW (${lw}) out of canonical range [${lwMin}, ${lwMax}]`);

    const uLen = Math.hypot(arm.elbow[0] - arm.shoulder[0], arm.elbow[1] - arm.shoulder[1]);
    const fLen = Math.hypot(arm.wrist[0] - arm.elbow[0], arm.wrist[1] - arm.elbow[1]);
    const uMin = arm.foreshortened ? 38 : ANATOMY.upperArmMin;
    const fMin = arm.towardViewer ? 18 : arm.foreshortened ? 40 : ANATOMY.forearmMin;
    if (uLen < uMin || uLen > ANATOMY.upperArmMax) {
      throw new Error(`${tag}: ${key} upper-arm length (${uLen.toFixed(1)}px) out of canonical bounds [${uMin}, ${ANATOMY.upperArmMax}]`);
    }
    if (fLen < fMin || fLen > ANATOMY.forearmMax) {
      throw new Error(`${tag}: ${key} forearm length (${fLen.toFixed(1)}px) out of canonical bounds [${fMin}, ${ANATOMY.forearmMax}]`);
    }
    const shAnchor = key === 'armL' ? anchors.shoulderL : anchors.shoulderR;
    const shDist = Math.hypot(arm.shoulder[0] - shAnchor[0], arm.shoulder[1] - shAnchor[1]);
    // Rule: the arm must grow out of the canonical shoulder socket. 22px let arms float off the deltoid.
    if (shDist > ANATOMY.shoulderAttachMax) {
      throw new Error(`${tag}: ${key}.shoulder is ${shDist.toFixed(1)}px detached from torso shoulder anchor (max ${ANATOMY.shoulderAttachMax}px)`);
    }
  }
  for (const key of ['legL', 'legR']) {
    const leg = fig[key];
    if (!leg) continue;
    const isFar = anchors.isSide && key === 'legR';
    const tw = leg.thighW ?? (isFar ? ANATOMY.thighWFar : ANATOMY.thighW);
    const cw = leg.calfW ?? (isFar ? ANATOMY.calfWFar : ANATOMY.calfW);
    const twMin = isFar ? 15.4 : 16.2;
    const twMax = isFar ? 16.8 : 17.4;
    const cwMin = isFar ? 9.8 : 10.4;
    const cwMax = isFar ? 10.8 : 11.2;
    if (tw < twMin || tw > twMax) throw new Error(`${tag}: ${key}.thighW (${tw}) out of canonical range [${twMin}, ${twMax}]`);
    if (cw < cwMin || cw > cwMax) throw new Error(`${tag}: ${key}.calfW (${cw}) out of canonical range [${cwMin}, ${cwMax}]`);

    const thLen = Math.hypot(leg.knee[0] - leg.hip[0], leg.knee[1] - leg.hip[1]);
    const caLen = Math.hypot(leg.ankle[0] - leg.knee[0], leg.ankle[1] - leg.knee[1]);
    const thMin = leg.foreshortened ? 36 : ANATOMY.thighMin;
    const caMin = leg.foreshortened ? 56 : ANATOMY.calfMin;
    if (thLen < thMin || thLen > ANATOMY.thighMax) {
      throw new Error(`${tag}: ${key} thigh length (${thLen.toFixed(1)}px) out of canonical bounds [${thMin}, ${ANATOMY.thighMax}]`);
    }
    if (caLen < caMin || caLen > ANATOMY.calfMax) {
      throw new Error(`${tag}: ${key} calf length (${caLen.toFixed(1)}px) out of canonical bounds [${caMin}, ${ANATOMY.calfMax}]`);
    }
    const hipAnchor = key === 'legL' ? anchors.hipL : anchors.hipR;
    const hipDist = Math.hypot(leg.hip[0] - hipAnchor[0], leg.hip[1] - hipAnchor[1]);
    if (hipDist > ANATOMY.hipAttachMax) {
      throw new Error(`${tag}: ${key}.hip is ${hipDist.toFixed(1)}px detached from torso hip anchor (max ${ANATOMY.hipAttachMax}px)`);
    }
  }

  // Guardrail 2: gripping hands must specify explicit grip and sit on the bar/dumbbell
  const gripEquipment = (frame.equipment ?? []).filter((e) => e.type === 'barbell' || e.type === 'dumbbell');
  if (gripEquipment.length) {
    const segs = gripEquipment.flatMap((e) => (e.type === 'barbell' ? barbellSegments(e) : dumbbellHandleSegments(e)));
    for (const key of ['armL', 'armR']) {
      const arm = fig[key];
      if (!arm || arm.free || FREE_GRIPS.has(arm.grip)) continue;
      if (!VALID_GRIPS.has(arm.grip)) {
        throw new Error(`${tag}: ${key}.grip must be "overhand", "underhand", or "neutral" (got ${JSON.stringify(arm.grip)})`);
      }
      const minDist = Math.min(...segs.map(([a, b]) => distToSegment(arm.wrist, a, b)));
      if (minDist > 5.5) {
        throw new Error(`${tag}: ${key}.wrist (${arm.wrist}) is ${minDist.toFixed(1)}px off the bar/dumbbell (max 5.5px)`);
      }
    }

    for (const key of ['armL', 'armR']) {
      const arm = fig[key];
      if (!arm || arm.gripAngle == null) continue;
      const forearmLen = Math.hypot(arm.wrist[0] - arm.elbow[0], arm.wrist[1] - arm.elbow[1]);
      if (forearmLen < 40) {
        throw new Error(`${tag}: ${key} forearm (${forearmLen.toFixed(1)}px) is too short for a clearly visible wrist (min 40px)`);
      }
      if (arm.elbow[1] > arm.wrist[1]) {
        const forearmDeg = (Math.atan2(arm.wrist[1] - arm.elbow[1], arm.wrist[0] - arm.elbow[0]) * 180) / Math.PI;
        const barNormalDeg = arm.gripAngle - 90;
        const wristDev = Math.abs((((forearmDeg - barNormalDeg) % 180) + 270) % 180 - 90);
        if (wristDev > 20) {
          throw new Error(`${tag}: ${key} wrist bends ${wristDev.toFixed(1)}° off neutral relative to bar (max 20° for safe form)`);
        }
      }
    }
    const shL = anchors.shoulderL;
    const shR = anchors.shoulderR;
    if (!anchors.isSide && shL && shR && Math.abs(shL[1] - shR[1]) <= 8) {
      for (const eq of gripEquipment) {
        if (eq.type === 'barbell' && eq.left && eq.right && !eq.plateSide) {
          const tilt = Math.abs(eq.left[1] - eq.right[1]);
          if (tilt > 24) {
            throw new Error(`${tag}: barbell tilts ${tilt.toFixed(0)}px across level shoulders (max 24px for safe symmetric wrist alignment)`);
          }
        }
      }
    }
    for (const eq of gripEquipment) {
      if (eq.type !== 'barbell' || !eq.ezBar) continue;
      const pts = ezBarPoints(eq.left, eq.right);
      const innerPairs = [['armL', pts[2], pts[3]], ['armR', pts[3], pts[4]]];
      for (const [key, a, b] of innerPairs) {
        const arm = fig[key];
        if (!arm) continue;
        const d = distToSegment(arm.wrist, a, b);
        const t = projectParam(arm.wrist, a, b);
        if (d > 4.5 || t < 0.18 || t > 0.82) {
          throw new Error(`${tag}: ${key}.wrist (${arm.wrist}) must sit on the inner W-bar grip (d=${d.toFixed(1)}px, t=${t.toFixed(2)})`);
        }
        if (arm.gripAngle != null) {
          const segDeg = (Math.atan2(b[1] - a[1], b[0] - a[0]) * 180) / Math.PI;
          const diff = Math.abs((((arm.gripAngle - segDeg) % 180) + 270) % 180 - 90);
          if (diff > 10) {
            throw new Error(`${tag}: ${key}.gripAngle (${arm.gripAngle}°) does not match inner W-bar slope (${segDeg.toFixed(1)}°)`);
          }
        }
      }
    }
  }

  // Guardrail 3: arrows must stay cleanly clear of plates, head, and limbs
  const MIN_CLEAR = 16;
  const arrows = frame.arrows ?? [];
  const plates = [];
  for (const eq of frame.equipment ?? []) {
    if (eq.type === 'barbell') {
      for (const p of [eq.plateL, eq.plateR, eq.plateBack]) {
        if (p) plates.push({ cx: p[0], cy: p[1], rx: p[2], ry: p[3], rot: (p[4] ?? 0) * Math.PI / 180 });
      }
      if (eq.plateSide) {
        plates.push({ cx: eq.plateSide[0], cy: eq.plateSide[1], rx: eq.plateSide[2], ry: eq.plateSide[2], rot: 0 });
      }
    } else if (eq.type === 'dumbbell') {
      const [cx, cy] = eq.center;
      const r = eq.radius ?? EQUIPMENT.dumbbellR;
      if (eq.view === 'end') {
        plates.push({ cx, cy, rx: r, ry: r, rot: 0 });
      } else {
        const halfW = (eq.spread ?? EQUIPMENT.dumbbellSpread) + (eq.plateW ?? EQUIPMENT.dumbbellPlateW) - 2;
        plates.push({ cx, cy, rx: halfW, ry: r, rot: (eq.rot ?? 0) * Math.PI / 180 });
      }
    }
  }
  const limbSegs = [];
  for (const key of ['armL', 'armR']) {
    const a = fig[key];
    if (a) limbSegs.push([a.shoulder, a.elbow, a.upperW ?? 10.8], [a.elbow, a.wrist, a.lowerW ?? 8.4]);
  }
  for (const key of ['legL', 'legR']) {
    const l = fig[key];
    if (l) limbSegs.push([l.hip, l.knee, l.thighW ?? 16.5], [l.knee, l.ankle, l.calfW ?? 11]);
  }

  for (let ai = 0; ai < arrows.length; ai++) {
    const pts = sampleArrow(arrows[ai]);
    for (const p of pts) {
      if (fig.head) {
        const dHead = Math.hypot(p[0] - fig.head[0], p[1] - fig.head[1]) - 22 * (fig.head[2] ?? 1);
        if (dHead < MIN_CLEAR) throw new Error(`${tag}: arrow[${ai}] is too close to head (${dHead.toFixed(1)}px)`);
      }
      for (const pl of plates) {
        const dx = p[0] - pl.cx;
        const dy = p[1] - pl.cy;
        const cos = Math.cos(-pl.rot);
        const sin = Math.sin(-pl.rot);
        const lx = dx * cos - dy * sin;
        const ly = dx * sin + dy * cos;
        const norm = Math.hypot(lx / (pl.rx + MIN_CLEAR), ly / (pl.ry + MIN_CLEAR));
        if (norm < 1.0) throw new Error(`${tag}: arrow[${ai}] overlaps or crowds barbell plate at (${pl.cx},${pl.cy})`);
      }
      if (arrows[ai].type !== 'rotate') {
        for (const [sa, sb, w] of limbSegs) {
          const d = distToSegment(p, sa, sb) - w;
          if (d < MIN_CLEAR) throw new Error(`${tag}: arrow[${ai}] is too close to limb (${d.toFixed(1)}px)`);
        }
      }
    }
  }

  // Guardrail 4: feet/shoes realistically proportioned
  for (const key of ['legL', 'legR']) {
    const l = fig[key];
    if (!l?.ankle || !l?.foot) continue;
    const mode = l.shoeMode ?? 'flat';
    const reach = mode === 'flat'
      ? Math.abs(l.foot[0] - l.ankle[0])
      : Math.hypot(l.foot[0] - l.ankle[0], l.foot[1] - l.ankle[1]);
    if (reach < 16 || reach > 44) {
      throw new Error(`${tag}: ${key} foot reach (${reach.toFixed(1)}px) out of natural athletic bounds [16, 44]`);
    }
  }

  // Guardrail 5: canonical equipment scale & 3D dumbbell orientation
  for (const eq of frame.equipment ?? []) {
    if (eq.type === 'dumbbell') {
      const r = eq.radius ?? EQUIPMENT.dumbbellR;
      if (r !== EQUIPMENT.dumbbellR) {
        throw new Error(`${tag}: dumbbell radius (${r}) must equal canonical ${EQUIPMENT.dumbbellR}`);
      }
      if (eq.view === 'end') {
        if (eq.layer !== 'front') {
          throw new Error(`${tag}: end-view dumbbell must use layer="front" so the near weight head sits cleanly in front of the gripping hand`);
        }
      } else {
        if (eq.layer !== 'mid') {
          throw new Error(`${tag}: side-view dumbbell must use layer="mid" so fingers wrap cleanly around the center handle`);
        }
        const spread = eq.spread ?? EQUIPMENT.dumbbellSpread;
        const plateW = eq.plateW ?? EQUIPMENT.dumbbellPlateW;
        if (spread !== EQUIPMENT.dumbbellSpread || plateW !== EQUIPMENT.dumbbellPlateW) {
          throw new Error(`${tag}: side dumbbell (spread=${spread}, plateW=${plateW}) must equal canonical (${EQUIPMENT.dumbbellSpread}, ${EQUIPMENT.dumbbellPlateW})`);
        }
      }

      const dbSegs = dumbbellHandleSegments(eq);
      const grippingArms = ['armL', 'armR']
        .map((k) => [k, fig[k]])
        .filter(([, a]) => a && !a.free && !FREE_GRIPS.has(a.grip))
        .filter(([, a]) => Math.min(...dbSegs.map(([sa, sb]) => distToSegment(a.wrist, sa, sb))) <= 5.5);
      if (!grippingArms.length) {
        throw new Error(`${tag}: dumbbell at (${eq.center}) is not held by any gripping arm`);
      }
      const [armKey, arm] = grippingArms[0];
      const fDx = arm.wrist[0] - arm.elbow[0];
      const fDy = arm.wrist[1] - arm.elbow[1];
      const forearmDeg = (Math.atan2(fDy, fDx) * 180) / Math.PI;
      const angleDiff180 = (a, b) => Math.abs((((a - b) % 180) + 270) % 180 - 90);
      const expectEnd = anchors.isSide
        ? (arm.grip === 'overhand' || arm.grip === 'underhand')
        : (arm.grip === 'neutral'
            ? !(arm.foreshortened && arm.flexed)
            : Math.abs(fDx) > Math.abs(fDy));

      if (expectEnd) {
        if (eq.view !== 'end') {
          throw new Error(`${tag}: dumbbell held by ${armKey} (${anchors.isSide ? 'side' : 'front'} view, grip="${arm.grip}") must use view="end" so the shaft runs into the camera axis`);
        }
      } else {
        if (eq.view === 'end') {
          throw new Error(`${tag}: dumbbell held by ${armKey} (${anchors.isSide ? 'side' : 'front'} view, grip="${arm.grip}") must use side-view (not view="end") perpendicular to the forearm`);
        }
        const expectedRot = (!anchors.isSide && arm.grip === 'neutral' && arm.foreshortened && arm.flexed)
          ? 90
          : (forearmDeg + 90);
        const rot = eq.rot ?? 0;
        const dev = angleDiff180(rot, expectedRot);
        if (dev > 18) {
          throw new Error(`${tag}: dumbbell held by ${armKey} has rot=${rot}° which deviates ${dev.toFixed(1)}° from perpendicular to forearm (expected ~${(((expectedRot % 180) + 180) % 180).toFixed(0)}°, max 18°)`);
        }
      }
    } else if (eq.type === 'barbell') {
      if (eq.translucent) {
        throw new Error(`${tag}: barbell plates must be opaque (remove translucent: true)`);
      }
      if (eq.plateSide && eq.plateSide[2] !== EQUIPMENT.barbellPlateR) {
        throw new Error(`${tag}: barbell plateSide radius (${eq.plateSide[2]}) must equal canonical ${EQUIPMENT.barbellPlateR}`);
      }
      for (const key of ['plateL', 'plateR', 'plateBack']) {
        const p = eq[key];
        if (!p) continue;
        if (p[2] !== EQUIPMENT.barbellPlateFrontRx || p[3] !== EQUIPMENT.barbellPlateFrontRy || Math.abs(p[5] ?? EQUIPMENT.barbellPlateFrontThickness) !== EQUIPMENT.barbellPlateFrontThickness) {
          throw new Error(`${tag}: barbell ${key} (${p[2]}x${p[3]}, t=${p[5]}) must equal canonical ${EQUIPMENT.barbellPlateFrontRx}x${EQUIPMENT.barbellPlateFrontRy}, t=±${EQUIPMENT.barbellPlateFrontThickness}`);
        }
      }
    } else if (eq.type === 'bench') {
      const h = eq.height ?? EQUIPMENT.benchPadThickness;
      const legH = eq.legH ?? EQUIPMENT.benchLegH;
      if (h !== EQUIPMENT.benchPadThickness || legH !== EQUIPMENT.benchLegH) {
        throw new Error(`${tag}: bench (height=${h}, legH=${legH}) must equal canonical (${EQUIPMENT.benchPadThickness}, ${EQUIPMENT.benchLegH})`);
      }
    } else if (eq.type === 'inclineBench') {
      const th = eq.thickness ?? EQUIPMENT.benchPadThickness;
      if (th !== EQUIPMENT.benchPadThickness) {
        throw new Error(`${tag}: inclineBench thickness (${th}) must equal canonical ${EQUIPMENT.benchPadThickness}`);
      }
      if (eq.backrest && eq.seat && eq.backrest[0][1] < eq.backrest[1][1] && eq.seat[1][1] > eq.seat[0][1] + 2) {
        throw new Error(`${tag}: inclineBench seat slopes downward toward knees (${eq.seat[0][1]} -> ${eq.seat[1][1]}); must sit flat or tilt upward to cradle hips`);
      }
      if (eq.style === 'declineAb') {
        const fY = eq.floorY ?? 456;
        if (!eq.spine || Math.abs(eq.spine[0][1] - (fY - EQUIPMENT.benchFootR)) > 10) {
          throw new Error(`${tag}: declineAb rear spine must rest on the floor (y ≈ ${fY - EQUIPMENT.benchFootR})`);
        }
        if (!eq.frontPost || Math.abs(eq.frontPost[1][1] - (fY - EQUIPMENT.benchFootR)) > 10) {
          throw new Error(`${tag}: declineAb frontPost must descend cleanly to the floor (y ≈ ${fY - EQUIPMENT.benchFootR})`);
        }
      } else if ((eq.rollerPads?.length ?? 0) > 0 && !eq.legHolder?.post) {
        throw new Error(`${tag}: inclineBench with rollerPads must define legHolder.post attaching the rollers to the bench`);
      }
      for (const rp of eq.rollerPads ?? []) {
        if ((rp[2] ?? EQUIPMENT.benchRollerR) !== EQUIPMENT.benchRollerR) {
          throw new Error(`${tag}: inclineBench rollerPad radius (${rp[2]}) must equal canonical ${EQUIPMENT.benchRollerR}`);
        }
      }
    }
  }

  // Guardrail 6: athlete body must rest ON bench cushions, never overlap/sink into them
  const MAX_PAD_COMPRESS = 4.0;
  const checkPadOverlap = (padLabel, segA, segB, halfT, outwardHint, points) => {
    const dx = segB[0] - segA[0];
    const dy = segB[1] - segA[1];
    const segLen = Math.hypot(dx, dy);
    if (segLen < 1) return;
    const ux = dx / segLen;
    const uy = dy / segLen;
    let nx = uy;
    let ny = -ux;
    if (nx * outwardHint[0] + ny * outwardHint[1] < 0) {
      nx = -nx;
      ny = -ny;
    }
    for (const [ptLabel, p] of points) {
      const rx = p[0] - segA[0];
      const ry = p[1] - segA[1];
      const proj = (rx * ux + ry * uy) / segLen;
      if (proj < -0.02 || proj > 1.02) continue;
      const signedDist = rx * nx + ry * ny;
      // Penetration into the cushion (surface is at +halfT; far side is at -halfT)
      if (signedDist < halfT - MAX_PAD_COMPRESS && signedDist > -halfT - 14) {
        const pen = halfT - signedDist;
        throw new Error(
          `${tag}: ${ptLabel} penetrates ${pen.toFixed(1)}px into ${padLabel} cushion (max ${MAX_PAD_COMPRESS}px); offset pad outward along normal`,
        );
      }
    }
  };

  if (anchors?.isSide) {
    const { neck, hip, spineBend = 0, gluteExtra = 0 } = fig.torso;
    const L = anchors.spineLen;
    const u = anchors.spineDown;
    const fwd = anchors.spineFwd;
    const S = (t, d) => [
      neck[0] + u[0] * (t * L) + fwd[0] * (d + 4 * t * (1 - t) * spineBend),
      neck[1] + u[1] * (t * L) + fwd[1] * (d + 4 * t * (1 - t) * spineBend),
    ];
    const backPts = [
      ['upperBack', S(0.28, -21.5)],
      ['midBack', S(0.64, -15.5)],
      ['glute', S(0.92, -21.5 - gluteExtra * 0.65)],
    ];
    const seatPts = [
      ['gluteBottom', [hip[0], hip[1] + 17.5 + gluteExtra * 0.45]],
    ];
    for (const key of ['legL', 'legR']) {
      const l = fig[key];
      if (!l?.hip || !l?.knee) continue;
      const tw = l.thighW ?? 16.5;
      const lx = l.knee[0] - l.hip[0];
      const ly = l.knee[1] - l.hip[1];
      const lLen = Math.hypot(lx, ly) || 1;
      let dnx = ly / lLen;
      let dny = -lx / lLen;
      if (dny < 0) { dnx = -dnx; dny = -dny; }
      seatPts.push([`${key}.thighUnder`, [
        l.hip[0] + lx * 0.35 + dnx * (tw * 0.92),
        l.hip[1] + ly * 0.35 + dny * (tw * 0.92),
      ]]);
    }

    for (const eq of frame.equipment ?? []) {
      if (eq.type === 'inclineBench') {
        const halfT = (eq.thickness ?? EQUIPMENT.benchPadThickness) / 2;
        if (eq.backrest) {
          checkPadOverlap('inclineBench.backrest', eq.backrest[0], eq.backrest[1], halfT, fwd, backPts);
        }
        if (eq.seat) {
          checkPadOverlap('inclineBench.seat', eq.seat[0], eq.seat[1], halfT, [0, -1], seatPts);
        }
      } else if (eq.type === 'bench') {
        const halfT = (eq.height ?? EQUIPMENT.benchPadThickness) / 2;
        const cy = eq.y + halfT;
        checkPadOverlap('bench', [eq.x, cy], [eq.x + eq.width, cy], halfT, [0, -1], backPts);
      }
    }
  }
}

export function validateFullBodyPair(frame0, frame1, filename) {
  const f0 = frame0.figure;
  const f1 = frame1.figure;
  const a0 = canonicalAnchors(f0.torso);
  const a1 = canonicalAnchors(f1.torso);
  if (Math.abs(a0.spineLen - a1.spineLen) > ANATOMY.frameDeltaMax) {
    throw new Error(`${filename}: torso spine length changes ${a0.spineLen.toFixed(1)} -> ${a1.spineLen.toFixed(1)}px across frames (max delta ${ANATOMY.frameDeltaMax}px)`);
  }
  const segLen = (p, q) => Math.hypot(q[0] - p[0], q[1] - p[1]);
  for (const key of ['armL', 'armR']) {
    const m0 = f0[key];
    const m1 = f1[key];
    if (!m0 || !m1 || m0.foreshortened || m1.foreshortened) continue;
    const du = Math.abs(segLen(m0.shoulder, m0.elbow) - segLen(m1.shoulder, m1.elbow));
    const df = Math.abs(segLen(m0.elbow, m0.wrist) - segLen(m1.elbow, m1.wrist));
    if (du > ANATOMY.frameDeltaMax) {
      throw new Error(`${filename}: ${key} upper-arm length changes by ${du.toFixed(1)}px across frames (max ${ANATOMY.frameDeltaMax}px)`);
    }
    if (df > ANATOMY.frameDeltaMax) {
      throw new Error(`${filename}: ${key} forearm length changes by ${df.toFixed(1)}px across frames (max ${ANATOMY.frameDeltaMax}px)`);
    }
  }
  for (const key of ['legL', 'legR']) {
    const l0 = f0[key];
    const l1 = f1[key];
    if (!l0 || !l1 || l0.foreshortened || l1.foreshortened) continue;
    const dth = Math.abs(segLen(l0.hip, l0.knee) - segLen(l1.hip, l1.knee));
    const dca = Math.abs(segLen(l0.knee, l0.ankle) - segLen(l1.knee, l1.ankle));
    if (dth > ANATOMY.frameDeltaMax) {
      throw new Error(`${filename}: ${key} thigh length changes by ${dth.toFixed(1)}px across frames (max ${ANATOMY.frameDeltaMax}px)`);
    }
    if (dca > ANATOMY.frameDeltaMax) {
      throw new Error(`${filename}: ${key} calf length changes by ${dca.toFixed(1)}px across frames (max ${ANATOMY.frameDeltaMax}px)`);
    }
  }
}
