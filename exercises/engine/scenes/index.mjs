import fullBody from './full-body/index.mjs';
import handGripper from './closeups/hand-gripper.mjs';
import armWrestling from './closeups/arm-wrestling.mjs';

export const SCENES = Object.freeze({
  [fullBody.id]: fullBody,
  [handGripper.id]: handGripper,
  [armWrestling.id]: armWrestling,
});

export function resolveScene(frame, tag = 'frame') {
  const id = frame?.scene ?? 'full-body';
  const scene = SCENES[id];
  if (!scene) {
    throw new Error(`${tag}: unknown scene '${id}' (available: ${Object.keys(SCENES).join(', ')})`);
  }
  return scene;
}
