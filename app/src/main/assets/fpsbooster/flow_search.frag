#version 300 es
// FPS Booster: one level of the hierarchical block-matching optical-flow search.
//
// One fragment = one 4x4 block (PITCH) matched with an overlapping 8x8 window (WIN) in the target luma.
// Output (RGBA16F): rg = displacement of the block from uRef to uTgt in pixels of THIS level,
//                   b  = matching cost (mean absolute luma difference of the 8x8 window, 0..1),
//                   a  = 0 (filled by flow_consistency).
//
// uMode 0: hierarchical - candidates come from the 4 nearest blocks of the coarser level (scaled up).
// uMode 1: propagation  - candidates come from the 4 neighbours of the same level (fixes outliers).
// uMode 2: coarsest     - full integer search of +-uRange pixels.
// Cost is regularised towards the coarse-level prediction so flat / noisy areas stay coherent.
//
// Extra candidate (modes 0 and 1): the dominant ("camera") motion of the whole picture, found once per pair by
// global_motion.frag on the coarsest field and passed in through uGlobal. A block whose own neighbourhood was
// matched wrongly at a coarse level (repetitive texture, motion beyond the window) gets a second chance with
// the vector most of the picture agrees on; it only wins when it really lowers the cost.
//
// Warm start (uPriorScale != 0): the motion of the PREVIOUS pair is a first guess for this one. Video motion is smooth
// from frame to frame, so the previous pair's field already points at most of the answer. The previous pair's backward
// field (B -> A, stored in B's coordinates) is exactly the forward guess for the new pair (B, C) - negate it - and it is
// a near guess for the new backward field (C -> B), so one field serves both directions; the renderer passes the sign
// and the ratio of the two frame intervals in uPriorScale. Where the guess still matches (cost below
// PRIOR_TRUST_COST) it is used three ways; where it does not, the block is searched exactly as without a prior:
//  - mode 2 (coarsest): only a +-PRIOR_WINDOW window around the guess is searched instead of the full +-uRange;
//  - modes 0 and 1: the guess is one more candidate, and when it agrees with the spatial prediction (a "settled" block:
//    two independent estimates say the same) the parent-neighbour / neighbour candidates and the second integer ring
//    are skipped;
//  - a small pull towards the guess breaks ties in favour of the previous motion, so vectors stop flickering between
//    near-equal matches in flat or noisy areas. It is far weaker than a real match difference.
// A prior that does not apply is ignored: the renderer sends uPriorScale = 0 when the pair is not the direct successor
// of the previous one, and the previous pair's own cut verdict (uPriorCut, from cut_detect.frag: a hard cut or a whip
// pan) is read here, because after either the old motion says nothing about the new one.
//
// Cost control (this shader is the GPU budget of the whole booster):
//  - the reference window is read once; both cost functions have literal loop bounds so the compiler can unroll
//    them and keep the window in registers instead of a dynamically indexed array;
//  - a block that already matches at zero motion (and was predicted static) returns immediately - letterbox
//    bars, static backgrounds and UI are typically most of a frame;
//  - the sub-pixel rings run on the 16-tap cost (the old one used the 64-tap cost, 4x the fetches), with one exact
//    64-tap evaluation of the final vector; the coarsest full search uses the exact cost (see totalExact).
precision highp float;
precision highp int;
precision highp sampler2D;
uniform sampler2D uRef;      // R8 luma, this level (LINEAR)
uniform sampler2D uTgt;      // R8 luma, this level (LINEAR)
uniform sampler2D uParent;   // RGBA16F flow (NEAREST): coarser level (mode 0) or this level (mode 1)
uniform sampler2D uGlobal;   // 1x1 RGBA16F: rg = dominant motion in coarsest-level px, b = share of the picture that agrees
uniform ivec2 uSize;         // this level size in pixels
uniform ivec2 uGrid;         // this level block grid
uniform ivec2 uParentGrid;   // grid of uParent
uniform vec2 uScale;         // this level size / parent size (per axis); (1,1) for mode 1
uniform float uGlobalScale;  // this level size / coarsest level size; 0 = do not use the dominant motion
uniform int uMode;
uniform int uRange;          // mode 2 only
uniform int uSubpel;         // 1: finish with a sub-pixel refinement
uniform int uFullCost;       // 1: report the exact 64-tap cost (levels whose cost is read later); 0: reuse the cheap one
uniform float uLambda;       // smoothness penalty per pixel of deviation from the prediction
uniform sampler2D uPrior;    // RGBA16F flow (fetched per block): the previous pair's BACKWARD field at THIS level (grid = uGrid)
uniform sampler2D uPriorCut; // 1x1: cut verdict of the pair that made uPrior (b >= 0.5: cut / sustained break -> ignore the prior)
uniform sampler2D uExposure; // 1x1 (exposure.frag): r = gain, g = offset (darker -> brighter), b = +1 / -1 / 0
uniform int uExposureDir;    // +1: uRef is frame A, -1: uRef is frame B, 0: off (the sampler is not read)
uniform float uPriorScale;   // 0 = no warm start; else prior * uPriorScale is the guess: -(dt ratio) forward, +(dt ratio) backward
out vec4 o;

const int PITCH = 4;
const int WIN = 8;
const float STATIC_COST = 0.006;     // mean luma error (0..1) below which "no motion" is already a perfect match ...
const float STATIC_CONTRAST = 0.3;   // ... but never more than this share of the window's own contrast: in dark, low-contrast
const float STATIC_FLOOR = 0.001;    // footage a real pan changes the luma by less than STATIC_COST and was read as standing still
const float GLOBAL_MIN_SHARE = 0.30; // dominant motion is only trusted when this share of the picture agrees
const float PRIOR_TRUST_COST = 0.012; // the prior is used only where it still matches this well (the cut detector's "poor match")
const float PRIOR_PULL = 0.001;      // temporal tie-break per pixel of deviation from the prior (a third of the usual uLambda)
const float PRIOR_AGREE = 1.0;       // px of this level: prior and spatial prediction closer than this = a settled block
const int PRIOR_WINDOW = 2;          // coarsest level: half size of the window searched around the prior
float a[64];
ivec2 wo;                    // window origin (this level px)
vec2 invSize;

vec2 tgtFit = vec2(1.0, 0.0);   // gain, offset applied to the target (flash / fade only, see main)
float tgt(vec2 px) { return clamp(texture(uTgt, (px + 0.5) * invSize).r * tgtFit.x + tgtFit.y, 0.0, 1.0); }

// mean abs diff between the reference window and the target window displaced by v: every 2nd texel (16 taps)
float sad16(vec2 v) {
  float s = 0.0;
  vec2 base = vec2(wo) + v;
  for (int j = 0; j < 8; j += 2) {
    for (int i = 0; i < 8; i += 2) {
      s += abs(a[j * 8 + i] - tgt(base + vec2(float(i), float(j))));
    }
  }
  return s * 0.0625;
}

// the same over all 64 texels
float sad64(vec2 v) {
  float s = 0.0;
  vec2 base = vec2(wo) + v;
  for (int j = 0; j < 8; j++) {
    for (int i = 0; i < 8; i++) {
      s += abs(a[j * 8 + i] - tgt(base + vec2(float(i), float(j))));
    }
  }
  return s * 0.015625;
}

vec2 pred;                   // smooth prediction for the regulariser
vec2 pv = vec2(0.0);         // warm-start guess of this block (px of this level); only meaningful while pullW > 0
float pullW = 0.0;           // weight of the pull towards pv: PRIOR_PULL once the guess has been verified, else 0
float total(vec2 v) { return sad16(v) + uLambda * length(v - pred) + pullW * length(v - pv); }
// coarsest level only: the image is tiny (a few dozen blocks), so the exact cost is affordable there and avoids
// the false matches that a 16-tap cost finds in aliased, low-detail pictures when the search range is wide
// Its smoothness penalty is COARSE_LAMBDA times stronger: repeating lines shrink to a few pixels at this level and match
// every period alike, so without it the search jumps one or more stripes and every finer level inherits the wrong vector.
const float COARSE_LAMBDA = 6.0;
float totalExact(vec2 v) { return sad64(v) + COARSE_LAMBDA * uLambda * length(v - pred) + pullW * length(v - pv); }

// Exact branch-and-bound for coarsest candidates. SAD is a sum of non-negative terms, so after each complete
// row its partial value is a lower bound on the final 64-tap SAD. If that lower bound plus the fixed regularisation
// penalty cannot beat the best exact candidate, stop sampling this candidate. Returning the current limit is safe:
// callers only accept strictly smaller costs. The selected vector and its final SAD64 value are therefore unchanged.
float totalExactBounded(vec2 v, float limit) {
  float penalty = COARSE_LAMBDA * uLambda * length(v - pred) + pullW * length(v - pv);
  float sadLimit = limit - penalty;
  if (sadLimit <= 0.0) return limit;
  float s = 0.0;
  vec2 base = vec2(wo) + v;
  for (int j = 0; j < 8; j++) {
    for (int i = 0; i < 8; i++) {
      s += abs(a[j * 8 + i] - tgt(base + vec2(float(i), float(j))));
    }
    // Use the same normalization as sad64(); all remaining samples are non-negative.
    if (s * 0.015625 >= sadLimit) return limit;
  }
  return s * 0.015625 + penalty;
}

void main() {
  ivec2 blk = ivec2(gl_FragCoord.xy);
  invSize = 1.0 / vec2(uSize);
  wo = blk * PITCH - (WIN - PITCH) / 2;
  for (int j = 0; j < 8; j++) {
    for (int i = 0; i < 8; i++) {
      a[j * 8 + i] = texelFetch(uRef, clamp(wo + ivec2(i, j), ivec2(0), uSize - 1), 0).r;
    }
  }

  // Flash / fade: brighten whichever side is the darker frame, so blocks still match through the change.
  if (uExposureDir != 0) {
    vec4 ex = texelFetch(uExposure, ivec2(0), 0);
    if (abs(ex.b) > 0.5) {
      if (ex.b * float(uExposureDir) > 0.0) {   // uRef is the darker frame
        for (int k = 0; k < 64; k++) a[k] = clamp(a[k] * ex.r + ex.g, 0.0, 1.0);
      } else {
        tgtFit = ex.rg;
      }
    }
  }

  // contrast of the window (16 of the texels already held): scales the "nothing moved" shortcut below
  float mu = 0.0, dev = 0.0;
  for (int j = 0; j < 8; j += 2) for (int i = 0; i < 8; i += 2) mu += a[j * 8 + i];
  mu *= 0.0625;
  for (int j = 0; j < 8; j += 2) for (int i = 0; i < 8; i += 2) dev += abs(a[j * 8 + i] - mu);
  float staticCost = clamp(dev * 0.0625 * STATIC_CONTRAST, STATIC_FLOOR, STATIC_COST);

  vec2 best = vec2(0.0);
  pred = vec2(0.0);
  float bestC;

  // dominant motion of the picture, in this level's pixels (zero when unknown / not wanted)
  vec4 g4 = texelFetch(uGlobal, ivec2(0), 0);
  bool haveGlobal = uGlobalScale > 0.0 && g4.z >= GLOBAL_MIN_SHARE;
  vec2 gv = g4.xy * uGlobalScale;

  // warm start: the previous pair's motion for this block (see the header). Ignored after a cut / whip pan.
  bool havePrior = uPriorScale != 0.0 && texelFetch(uPriorCut, ivec2(0), 0).b < 0.5;
  vec2 priorV = havePrior ? texelFetch(uPrior, blk, 0).xy * uPriorScale : vec2(0.0);
  bool settled = false;        // prior and spatial prediction agree: skip the extra candidates and the second ring

  if (uMode == 2) {
    bestC = totalExact(vec2(0.0));
    if (bestC < staticCost) {
      o = vec4(0.0, 0.0, bestC, 0.0);
      return;
    }
    bool windowed = false;
    if (havePrior) {
      vec2 p0 = clamp(floor(priorV + 0.5), vec2(-float(uRange)), vec2(float(uRange)));
      float cp = sad64(p0);
      if (cp < PRIOR_TRUST_COST) {
        // the old motion still matches: search a small window around it, not the whole range
        pv = p0;
        pullW = PRIOR_PULL;
        windowed = true;
        bestC += pullW * length(best - pv);              // the zero vector's cost, now with the pull
        float c = cp + uLambda * length(p0 - pred);
        if (c < bestC) { bestC = c; best = p0; }
      }
    }
    if (windowed) {
      for (int dy = -PRIOR_WINDOW; dy <= PRIOR_WINDOW; dy++) {
        for (int dx = -PRIOR_WINDOW; dx <= PRIOR_WINDOW; dx++) {
          if (dx == 0 && dy == 0) continue;              // the guess itself is already measured
          vec2 v = pv + vec2(float(dx), float(dy));
          if (abs(v.x) > float(uRange) || abs(v.y) > float(uRange)) continue;
          float c = totalExactBounded(v, bestC);
          if (c < bestC) { bestC = c; best = v; }
        }
      }
    } else {
      for (int dy = -uRange; dy <= uRange; dy++) {
        for (int dx = -uRange; dx <= uRange; dx++) {
          vec2 v = vec2(float(dx), float(dy));
          float c = totalExactBounded(v, bestC);
          if (c < bestC) { bestC = c; best = v; }
        }
      }
    }
  } else if (uMode == 0) {
    vec2 ctr = (vec2(blk) + 0.5) * float(PITCH);
    vec2 g = ctr / uScale / float(PITCH) - 0.5;
    ivec2 i0 = ivec2(floor(g));
    vec2 f = g - vec2(i0);
    ivec2 hi = uParentGrid - 1;
    vec2 v00 = texelFetch(uParent, clamp(i0, ivec2(0), hi), 0).xy * uScale;
    vec2 v10 = texelFetch(uParent, clamp(i0 + ivec2(1, 0), ivec2(0), hi), 0).xy * uScale;
    vec2 v01 = texelFetch(uParent, clamp(i0 + ivec2(0, 1), ivec2(0), hi), 0).xy * uScale;
    vec2 v11 = texelFetch(uParent, clamp(i0 + ivec2(1, 1), ivec2(0), hi), 0).xy * uScale;
    pred = mix(mix(v00, v10, f.x), mix(v01, v11, f.x), f.y);
    best = vec2(0.0);
    bestC = total(best);
    if (bestC < staticCost && dot(pred, pred) < 0.5625) {
      o = vec4(0.0, 0.0, bestC, 0.0);
      return;
    }
    if (havePrior) {
      float cp = sad16(priorV);
      if (cp < PRIOR_TRUST_COST) {
        pv = priorV;
        pullW = PRIOR_PULL;
        bestC += pullW * length(best - pv);              // the zero vector's cost, now with the pull
        float c = cp + uLambda * length(pv - pred);
        if (c < bestC) { bestC = c; best = pv; }
        settled = length(pv - pred) < PRIOR_AGREE;
      }
    }
    if (settled) {
      float c = total(pred);
      if (c < bestC) { bestC = c; best = pred; }
    } else {
      vec2 cand[5] = vec2[5](pred, v00, v10, v01, v11);
      for (int k = 0; k < 5; k++) {
        float c = total(cand[k]);
        if (c < bestC) { bestC = c; best = cand[k]; }
      }
      if (haveGlobal) {
        float c = total(gv);
        if (c < bestC) { bestC = c; best = gv; }
      }
    }
  } else {
    vec2 own = texelFetch(uParent, blk, 0).xy;
    pred = own;
    best = own;
    bestC = total(own);
    if (bestC < staticCost && dot(own, own) < 0.0001) {
      o = vec4(0.0, 0.0, bestC, 0.0);
      return;
    }
    if (havePrior) {
      float cp = sad16(priorV);
      if (cp < PRIOR_TRUST_COST) {
        pv = priorV;
        pullW = PRIOR_PULL;
        bestC += pullW * length(best - pv);              // the own vector's cost, now with the pull
        float c = cp + uLambda * length(pv - pred);
        if (c < bestC) { bestC = c; best = pv; }
        settled = length(pv - own) < PRIOR_AGREE;
      }
    }
    if (!settled) {
      ivec2 hi = uGrid - 1;
      ivec2 nb[4] = ivec2[4](ivec2(-1, 0), ivec2(1, 0), ivec2(0, -1), ivec2(0, 1));
      for (int k = 0; k < 4; k++) {
        vec2 v = texelFetch(uParent, clamp(blk + nb[k], ivec2(0), hi), 0).xy;
        float c = total(v);
        if (c < bestC) { bestC = c; best = v; }
      }
      if (haveGlobal) {
        float c = total(gv);
        if (c < bestC) { bestC = c; best = gv; }
      }
    }
  }

  // local refinement: two integer rings (one when the block is settled)
  for (int pass = 0; pass < 2; pass++) {
    if (pass == 1 && settled) break;
    vec2 c0 = best;
    for (int dy = -1; dy <= 1; dy++) {
      for (int dx = -1; dx <= 1; dx++) {
        if (dx == 0 && dy == 0) continue;
        vec2 v = c0 + vec2(float(dx), float(dy));
        float c = total(v);
        if (c < bestC) { bestC = c; best = v; }
      }
    }
  }

  float cost = bestC;
  if (uSubpel == 1) {
    // sub-pixel: a half-pixel ring, then a quarter-pixel ring, both on the cheap 16-tap cost. Fitting a parabola
    // through the integer costs was tried and rejected: SAD is V-shaped around its minimum, a parabola (and even
    // a V fit) recovers only part of the offset and cost 2-4 dB on slow pans.
    float cc = bestC;
    for (int pass = 0; pass < 2; pass++) {
      float step = (pass == 0) ? 0.5 : 0.25;
      vec2 c0 = best;
      for (int dy = -1; dy <= 1; dy++) {
        for (int dx = -1; dx <= 1; dx++) {
          if (dx == 0 && dy == 0) continue;
          vec2 v = c0 + vec2(float(dx), float(dy)) * step;
          float c = total(v);
          if (c < cc) { cc = c; best = v; }
        }
      }
    }
    cost = sad64(best);                                       // exact cost of the final vector
  } else if (uFullCost == 1) {
    cost = sad64(best);
  } else {
    cost = sad16(best);
  }
  o = vec4(best, cost, 0.0);
}
