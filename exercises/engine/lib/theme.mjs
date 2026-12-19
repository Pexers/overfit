export const SIZE = 512;
export const VALID_CATEGORIES = new Set(['chest', 'back', 'shoulders', 'arms', 'legs', 'core']);
export const ID_RE = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;

// Overfit dark slate-charcoal illustration palette (crisp ivory + Warm Gold arrows).
export const BG = '#151817';
export const FILL = '#151817';
export const FILL_FAR = '#1A1E1C';
export const INK = '#F2EFE7';
export const INK_FAR = '#A3A8A0';
export const INK_DETAIL = '#7B8179';
export const EQUIP = '#D5D2C8';
export const FLOOR = '#2E3430';
export const ARROW = '#EBB338';
export const STROKE = 2.15;

/**
 * Canonical Overfit athlete specification (single lean 1.80m athlete on 512x512 canvas).
 * Every full-body exercise uses these exact proportions so every head, neck, torso, arm,
 * leg, and foot matches across the entire catalog and across both movement frames.
 */
export const ANATOMY = {
  // Max distance between a limb root and its canonical torso anchor (shoulder socket / hip joint).
  shoulderAttachMax: 12,
  hipAttachMax: 8,
  // Uniform multiplier for every hand shape (fist, bar grip, neutral, open, flat). 1.0 read as child-sized.
  handScale: 1.3,
  headScale: 0.96,
  headScaleTol: 0.01,
  neckLen: 28,
  neckMin: 22,
  neckMax: 35,
  neckAngleMaxDeg: 48,
  torsoLen: 124,
  torsoMin: 112,
  torsoMax: 136,
  shoulderHalf: 39,
  waistHalf: 26,
  hipHalf: 31,
  upperArmLen: 66,
  upperArmMin: 54,
  upperArmMax: 74,
  forearmLen: 62,
  forearmMin: 50,
  forearmMax: 70,
  thighLen: 82,
  thighMin: 72,
  thighMax: 92,
  calfLen: 78,
  calfMin: 68,
  calfMax: 88,
  soleH: 14,
  upperW: 10.6,
  upperWFar: 10.0,
  lowerW: 8.0,
  lowerWFar: 7.5,
  thighW: 16.8,
  thighWFar: 16.0,
  calfW: 10.8,
  calfWFar: 10.2,
  frameDeltaMax: 8.5,
};

/**
 * Canonical Overfit equipment specification so every dumbbell, barbell plate,
 * close-up plate, and gym bench shares identical scale across all exercises.
 */
export const EQUIPMENT = {
  barbellPlateR: 40,
  barbellPlateFrontRx: 13,
  barbellPlateFrontRy: 40,
  barbellPlateFrontThickness: 8,
  dumbbellR: 20,
  dumbbellSpread: 18,
  dumbbellPlateW: 12.5,
  closeupPlateR: 38,
  benchPadThickness: 18,
  benchLegH: 78,
  benchRailH: 9,
  benchLegW: 9.5,
  benchFootR: 6.5,
  benchWheelR: 5.5,
  benchRollerR: 11,
};
