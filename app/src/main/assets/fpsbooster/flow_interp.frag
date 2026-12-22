#version 300 es
// FPS Booster: bidirectional, occlusion-aware motion-compensated interpolation of the frame at time uT
// (0 = frame A, 1 = frame B).
//
// Two dense fields are used: uFw (A -> B) and uBw (B -> A), each carrying a forward-backward consistency
// error in .a. Every output pixel is built from up to two independent warps (one from each field); a warp
// is trusted only where its field is self-consistent AND the two warped samples show the same picture.
// Occluded / disoccluded areas fail one field's consistency test and are taken from the other warp.
// Where neither warp is trusted the plain blend of the two real frames is shown (on real film the unmoved nearest frame
// next to warped pixels tears the picture into patches) - unless a third,
// independent candidate explains the pixel: the dominant ("camera") motion of the whole picture (uGlobal, found
// on the GPU by global_motion.frag). It is used as a fill-in only where the per-pixel flow is untrusted, and only
// where the two frames really agree under that motion (colour check), so a moving object is never dragged along
// with the background. This removes most of the patchwork of unmoved frame on fast pans.
// Pixels that are identical in both frames and have no motion around them skip all of this (static early-out).
// A scene cut (uCut.b = 1) shows the nearest real frame everywhere; a sustained break (uCut.b = 2, a whip pan: see
// cut_detect.frag) shows the plain blend of the two real frames, like the motion blur of the real shot.
//
// ---- AI fusion (optional) -------------------------------------------------------------------------------------
// One source file, three programs (the loader prepends the #defines, see InterpShaderSource.kt):
//   (default)            hand-tuned trust logic above -> picture. This is the original behaviour, unchanged.
//   AI_FUSION 1          picture = per-pixel blend of up to six candidate colours, weights read from the fusion map.
//   FUSE_PASS 1          writes that fusion map: a small neural network (ai_fusion.glsl, trained offline by
//                        tools/fpsbooster_harness/ai) looks at the same evidence the hand-tuned logic uses - flow
//                        consistency, match cost, motion edges, colour agreement of the warps - plus a few more
//                        cues, and decides how much of each candidate to take. It runs at the motion-search size
//                        (not at screen size) once per generated frame, so its cost stays small on a phone GPU.
//   AI_DUMP 1 (+FUSE_PASS)  desktop harness only: writes the network inputs and candidate colours instead of weights,
//                        which is how the network is trained on exactly the numbers the shader sees.
// Candidates (K): 0 nearest real frame, 1 forward-flow warp and 2 backward-flow warp of the NEARER frame,
// 3 dominant-motion warp of the nearer frame, 4 / 5 the same two flow warps taken from the FARTHER frame (what a
// pixel uncovered by a moving object looks like: it exists only in the far frame).
// (Defaults for a strict preprocessor: an undefined name in #if is an error on some drivers.)
#ifndef AI_FUSION
#define AI_FUSION 0
#endif
#ifndef FUSE_PASS
#define FUSE_PASS 0
#endif
#ifndef AI_DUMP
#define AI_DUMP 0
#endif
// EDGE_AWARE 1 (default): at motion boundaries the motion vector of each output pixel is chosen among the vectors of
// the 4 surrounding flow blocks by how well each one makes the two real frames agree AT THAT PIXEL (see flowRefine).
// 0 reproduces the previous behaviour exactly (harness A/B only).
#ifndef EDGE_AWARE
#define EDGE_AWARE 1
#endif
precision highp float;
precision highp int;
precision highp sampler2D;
uniform sampler2D uA;        // RGBA8 frame A, LINEAR
uniform sampler2D uB;        // RGBA8 frame B, LINEAR
uniform sampler2D uFw;       // RGBA16F, LINEAR: rg = A->B flow (work px), b = match cost, a = fw/bw inconsistency (px)
uniform sampler2D uBw;       // RGBA16F, LINEAR: B->A
uniform sampler2D uCut;      // 1x1 RGBA16F: b = 1 on a scene cut, 2 on a sustained break (whip pan)
uniform sampler2D uRisk;     // RGBA16F, LINEAR, ~1 texel per 16 work px (risk_map.frag): r = how much the two flow fields disagree around here
uniform sampler2D uGlobal;   // 1x1 RGBA16F, NEAREST: rg = dominant A->B motion (work px), b = share of the picture that agrees
uniform sampler2D uFuse0;    // AI composite only: RGBA16F fusion map, LINEAR: weights of candidates 0..3
uniform sampler2D uFuse1;    // AI composite only: RGBA16F fusion map, LINEAR: weights of candidates 4, 5
uniform sampler2D uRife;     // HYBRID mode: RIFE AI synthesis texture (RGBA8, LINEAR)
uniform int uRifeValid;      // 1 if uRife is valid for the current pair, 0 otherwise
uniform float uT;
uniform int uWarp;           // 0: just show the nearest real frame (no previous frame / flow not valid)
uniform vec2 uWork;          // work resolution in pixels (flow vector unit)
uniform vec2 uFlowUv;        // work size / (flow grid * 4): uv scale into the flow textures
uniform vec3 uGrade;         // brightness, contrast, saturation (applied last, same as the legacy renderer)
uniform mat3 uColorDelta;    // hue + colour temperature matrix minus identity, column-major (zeros = off)
uniform float uConsLo;       // inconsistency (px) below which a warp is fully trusted
uniform float uConsHi;       // ... and above which it is rejected
uniform int uSharp;          // 1: keep generated frames as sharp as real ones (bicubic resample of one source frame)
uniform int uLite;           // 1: cheap, conservative draw for ambiguous (complex) motion or a loaded GPU: no edge-aware vector
                             //    refinement, no bicubic resample, no dominant-motion fill-in, earlier fade to the plain blend
#if AI_DUMP
uniform int uDumpPage;       // harness: which 4-float page of the training record to write
#endif
in vec2 vUv;
#if FUSE_PASS
layout(location = 0) out vec4 o0;
layout(location = 1) out vec4 o1;
#else
out vec4 o;
#endif

const float STATIC_DIFF = 0.008;      // max channel difference (0..1) between A and B below which a pixel is "unchanged"
const float STATIC_FLOW2 = 0.12;      // squared flow length (px^2) below which there is no motion around the pixel
const float REAL_SNAP = 0.04;        // output phase within this share of a source interval of a real frame: show that real frame untouched
const float AI_DOMINANT_PULL = 0.35;  // AI fusion: how far the average is pulled toward its strongest candidate (averaging misaligned samples softens detail)
const float AI_LITE_PULL = 0.65;      // AI fusion, lite draw: the candidates are averaged from cheap bilinear fetches, so lean harder on ONE bicubic candidate
const float AI_TEXT_PULL = 0.90;      // AI fusion, text / fine detail: never average letters, take the strongest candidate
// Fine-detail (text) guard, see textGuard(): Laplacian of the nearer real frame, in luma 0..1. A 1 px stroke of contrast c gives about 2c.
const float TEXT_LAP_LO = 0.12;
const float TEXT_LAP_HI = 0.34;
const float LINE_TAP = 3.0;           // frame texels along a line at which the line must carry on (both sides) to not count as text
// Colour disagreement between the two warps (RGB length) at which a warp is rejected on text; the normal gate is 0.03 .. 0.10.
const float TEXT_WARP_LO = 0.012;
const float TEXT_WARP_HI = 0.050;
const float LOW_MOTION_LO = 0.7;     // work px: flow speed below which a pair counts as (nearly) static
const float LOW_MOTION_HI = 1.6;     // ... and above which the warp is used in full
const float LOW_MOTION_BLEND = 1.0;  // how far the near-static pair is pulled to the plain blend
const float GLOBAL_MIN_SHARE = 0.30;  // dominant motion needs this share of the picture behind it (as in flow_search.frag)
const float GLOBAL_MIN_SPEED = 1.0;   // below this (px) the nearest frame is as good as a warp
// Regional safeguard (risk_map.frag): where the forward and the backward field predict different pictures over a whole
// neighbourhood, the vectors are wrong there, and per-pixel trust checks cannot see it (a flat or motion-blurred area
// matches under any shift). Fade to a plain blend of the two real frames in that region only, smoothly, so no hard
// patch borders appear and the rest of the picture keeps its motion compensation. Measured on a real action film
// (harness: eval_clip.py): hand-tuned 0.03..0.12, AI composite 0.12..0.32 (the learned weights are already more careful).
#if AI_FUSION
const float RISK_LO = 0.12;
const float RISK_HI = 0.32;
#else
const float RISK_LO = 0.03;
const float RISK_HI = 0.12;
#endif
// Lost-motion areas (risk_map.frag .g): where the vectors are simply wrong over a whole region, any warp tears it into patches
// and any cross-fade washes it out / doubles it. The nearest real frame is shown there instead: sharp, whole and aligned,
// exactly what playback without the booster shows. The map is bilinear at 16 work px, so the hand-over has no hard border.
const float LOST_LO = 0.10;
const float LOST_HI = 0.28;
// AI composite only, flat-area guard (see "Flat / motion-blurred area" in main). Where the regional risk is already above
// FLAT_RISK_LO (the two flow fields disagree somewhat) AND the picture has little detail, fade to the plain blend with the
// strictness of the hand-tuned path (0.03 .. 0.12) instead of the AI path's looser 0.12 .. 0.32. Detail below FLAT_LO is fully
// flat, above FLAT_HI fully detailed (textured content keeps the loose thresholds, so zooms / rotations / sharp film are untouched).
const float FLAT_RISK_LO = 0.03;
const float FLAT_RISK_HI = 0.12;
const float FLAT_LO = 0.040;
const float FLAT_HI = 0.110;
const float FLAT_TAP = 2.0;           // tap distance, work px
const float FLAT_BASE = 0.5;          // share of the flat-area blend that applies even where the regional risk is low
const float AI_MIN_WEIGHT = 0.02;     // a candidate with less weight than this is not fetched at all
// Hand-tuned path only: minimum weight of a warp for a pixel that moves against the picture's dominant motion (a walking
// person in a static shot). Plateau 0.35..0.40 on real pedestrian footage; 0.2 does nothing, 0.5 and above starts to smear.
const float SUBJECT_TRUST_FLOOR = 0.38;
const float FLOOR_INCONS_LO = 10.0;     // px of forward/backward inconsistency (scaled by speed) above which the subject floor starts to fade
const float FLOOR_INCONS_HI = 30.0;    // ... and is gone
const float FLOOR_BND_LO = 3.0;         // px of vector step between neighbouring flow cells above which the subject floor starts to fade
const float FLOOR_BND_HI = 9.0;         // ... and is gone (a motion boundary: do not trust a subject vector on the background side)

// Bilinear fetch of a flow field with the VECTOR weighted by how trustworthy each of the 4 neighbouring blocks
// is. Plain bilinear blends the vectors of two different objects at a motion edge into a third vector that
// matches neither (smeared / warped edges). Here an occluded or badly matched neighbour barely contributes to
// the vector; cost (.b) and inconsistency (.a) stay plain bilinear so an untrusted neighbour still lowers the
// confidence of the result.
vec4 blendBlocks(vec4 t00, vec4 t10, vec4 t01, vec4 t11, vec2 f) {
  float w00 = (1.0 - f.x) * (1.0 - f.y);
  float w10 = f.x * (1.0 - f.y);
  float w01 = (1.0 - f.x) * f.y;
  float w11 = f.x * f.y;
  float k00 = w00 * (0.05 + 1.0 - smoothstep(uConsLo, uConsHi, t00.a));
  float k10 = w10 * (0.05 + 1.0 - smoothstep(uConsLo, uConsHi, t10.a));
  float k01 = w01 * (0.05 + 1.0 - smoothstep(uConsLo, uConsHi, t01.a));
  float k11 = w11 * (0.05 + 1.0 - smoothstep(uConsLo, uConsHi, t11.a));
  vec2 v = (t00.xy * k00 + t10.xy * k10 + t01.xy * k01 + t11.xy * k11) / (k00 + k10 + k01 + k11);
  vec4 plain = t00 * w00 + t10 * w10 + t01 * w01 + t11 * w11;
  return vec4(v, plain.z, plain.w);
}

vec4 flowAt(sampler2D s, vec2 uv) {
  vec2 sz = vec2(textureSize(s, 0));
  vec2 g = uv * uFlowUv * sz - 0.5;
  vec2 gi = floor(g);
  vec2 f = g - gi;
  ivec2 i0 = ivec2(gi);
  ivec2 hi = ivec2(sz) - 1;
  vec4 t00 = texelFetch(s, clamp(i0, ivec2(0), hi), 0);
  vec4 t10 = texelFetch(s, clamp(i0 + ivec2(1, 0), ivec2(0), hi), 0);
  vec4 t01 = texelFetch(s, clamp(i0 + ivec2(0, 1), ivec2(0), hi), 0);
  vec4 t11 = texelFetch(s, clamp(i0 + ivec2(1, 1), ivec2(0), hi), 0);
  return blendBlocks(t00, t10, t01, t11, f);
}

// Largest difference (px) between the motion vectors of the 4 blocks around uv: large right at a motion boundary
// (object edge, occlusion), ~0 inside one moving surface. Only the AI path uses it.
float flowEdge(sampler2D s, vec2 uv) {
  vec2 sz = vec2(textureSize(s, 0));
  vec2 g = uv * uFlowUv * sz - 0.5;
  ivec2 i0 = ivec2(floor(g));
  ivec2 hi = ivec2(sz) - 1;
  vec2 a = texelFetch(s, clamp(i0, ivec2(0), hi), 0).xy;
  vec2 b = texelFetch(s, clamp(i0 + ivec2(1, 0), ivec2(0), hi), 0).xy;
  vec2 c = texelFetch(s, clamp(i0 + ivec2(0, 1), ivec2(0), hi), 0).xy;
  vec2 d = texelFetch(s, clamp(i0 + ivec2(1, 1), ivec2(0), hi), 0).xy;
  return max(max(max(length(a - b), length(a - c)), max(length(a - d), length(b - c))),
             max(length(b - d), length(c - d)));
}

// Catmull-Rom (bicubic) fetch in 5 bilinear taps. A plain bilinear fetch at a fractional (motion-compensated)
// position low-passes the picture, so every generated frame came out softer than the real ones around it.
// Catmull-Rom keeps edges and fine detail at a sub-pixel shift.
vec3 sampleSharp(sampler2D s, vec2 uv) {
  vec2 sz = vec2(textureSize(s, 0));
  vec2 pos = uv * sz;
  vec2 c = floor(pos - 0.5) + 0.5;
  vec2 f = pos - c;
  vec2 w0 = f * (-0.5 + f * (1.0 - 0.5 * f));
  vec2 w1 = 1.0 + f * f * (-2.5 + 1.5 * f);
  vec2 w2 = f * (0.5 + f * (2.0 - 1.5 * f));
  vec2 w3 = f * f * (-0.5 + 0.5 * f);
  vec2 w12 = w1 + w2;
  vec2 t0 = (c - 1.0) / sz;
  vec2 t3 = (c + 2.0) / sz;
  vec2 t12 = (c + w2 / w12) / sz;
  vec3 r = texture(s, vec2(t12.x, t0.y)).rgb * (w12.x * w0.y)
         + texture(s, vec2(t0.x, t12.y)).rgb * (w0.x * w12.y)
         + texture(s, vec2(t12.x, t12.y)).rgb * (w12.x * w12.y)
         + texture(s, vec2(t3.x, t12.y)).rgb * (w3.x * w12.y)
         + texture(s, vec2(t12.x, t3.y)).rgb * (w12.x * w3.y);
  float wsum = w12.x * w0.y + w0.x * w12.y + w12.x * w12.y + w3.x * w12.y + w12.x * w3.y;
  return clamp(r / wsum, 0.0, 1.0);
}

// uLite: ONE hardware-filtered fetch of the flow field (the plain bilinear mix of the 4 blocks) instead of 4 texelFetch plus
// the trust weighting of flowAt. The lite draw only runs on complex motion or when the GPU is already late, where the extra
// precision at a motion edge is not worth the time: it halves the per-pixel cost of those frames (about 25 -> 13 fetches),
// and on the harness scenes the picture changes by 0.25 dB or less (layered fast motion) and not at all on the film-like clip.
// The flow textures are RGBA16F with LINEAR filtering (filterable in ES 3.0 core, like uRisk), and clamp-to-edge matches the
// clamp in flowAt.
vec4 fw(vec2 uv) { return (uLite == 1) ? texture(uFw, uv * uFlowUv) : flowAt(uFw, uv); }
vec4 bw(vec2 uv) { return (uLite == 1) ? texture(uBw, uv * uFlowUv) : flowAt(uBw, uv); }

#if EDGE_AWARE
// ---- Edge-aware vector selection ------------------------------------------------------------------------------------
// The flow lives on a 4 px grid of the (smaller) motion-search image, so right at an object edge the 4 blocks around a
// pixel hold the vectors of two different objects, and any interpolation of them (even the trust-weighted one in flowAt)
// puts the boundary a few pixels away from the real image edge: the foreground drags a halo of background along or
// the other way round. Where the 4 blocks disagree (a motion boundary) every output pixel instead scores each block's
// vector with the one thing that is known exactly at full resolution: do the two real frames show the same colour
// under that vector at THIS pixel? The vectors are weighted by that match (a soft arg-min), so the motion boundary snaps
// to the image edge. Inside a moving surface the 4 vectors agree, the branch is not taken and the cost is 4 fetches.
// Cost at a boundary pixel: 2 extra fetches per block, 8 in total, per field. Boundary pixels are a small share of
// the picture and neighbouring pixels take the same branch.
const float EDGE_MIN = 0.6;      // px (scaled by speed): vector spread between the 4 blocks around which a pixel starts to count as a boundary (ramp 0.5x..1.5x)
const float EDGE_SIGMA = 0.045;  // colour distance (0..1 per channel, RGB length) at which a vector's weight has fallen to 60 %

// kL: where the flow is looked up (uv + kL * v0): -t for the forward field, -(1-t) for the backward one.
// kA / kB: where frame A / frame B are read under a vector v (uv + kA * v, uv + kB * v).
vec4 flowRefine(sampler2D s, vec2 uv, vec2 v0, float kL, float kA, float kB) {
  vec2 inv = 1.0 / uWork;
  vec2 p = uv + kL * v0 * inv;
  vec2 sz = vec2(textureSize(s, 0));
  vec2 g = p * uFlowUv * sz - 0.5;
  vec2 gi = floor(g);
  vec2 f = g - gi;
  ivec2 i0 = ivec2(gi);
  ivec2 hi = ivec2(sz) - 1;
  vec4 t00 = texelFetch(s, clamp(i0, ivec2(0), hi), 0);
  vec4 t10 = texelFetch(s, clamp(i0 + ivec2(1, 0), ivec2(0), hi), 0);
  vec4 t01 = texelFetch(s, clamp(i0 + ivec2(0, 1), ivec2(0), hi), 0);
  vec4 t11 = texelFetch(s, clamp(i0 + ivec2(1, 1), ivec2(0), hi), 0);
  float spread = max(max(max(length(t00.xy - t10.xy), length(t00.xy - t01.xy)), max(length(t00.xy - t11.xy), length(t10.xy - t01.xy))),
                     max(length(t10.xy - t11.xy), length(t01.xy - t11.xy)));
  vec4 plain = blendBlocks(t00, t10, t01, t11, f);   // = flowAt(s, p) without fetching the 4 blocks twice
  // Smooth ramp, not a hard threshold: a pixel whose block spread hovers around the limit (noise, rotation, a slowly
  // changing phase t) must not pop between two different vectors from one generated frame to the next.
  float lim = EDGE_MIN * (1.0 + 0.02 * length(plain.xy));
  float amt = smoothstep(0.5 * lim, 1.5 * lim, spread);
  if (amt <= 0.0) return plain;

  // Spatial weight of each block: sqrt of its bilinear weight. It must fall to exactly 0 as the block leaves the 4-block
  // neighbourhood (a constant "prior" added here made the chosen vector jump at every flow-cell border), and sqrt keeps
  // the farther blocks competitive so the photometric match, not distance, decides at a boundary.
  vec4 w4 = sqrt(vec4((1.0 - f.x) * (1.0 - f.y), f.x * (1.0 - f.y), (1.0 - f.x) * f.y, f.x * f.y));
  vec4 blk[4];
  blk[0] = t00; blk[1] = t10; blk[2] = t01; blk[3] = t11;
  vec4 acc = vec4(0.0);
  float wsum = 0.0;
  for (int i = 0; i < 4; i++) {
    vec2 v = blk[i].xy;
    float e = length(texture(uA, uv + kA * v * inv).rgb - texture(uB, uv + kB * v * inv).rgb);
    float k = w4[i] * (0.05 + 1.0 - smoothstep(uConsLo, uConsHi, blk[i].a)) * (0.02 + exp(-(e * e) / (2.0 * EDGE_SIGMA * EDGE_SIGMA)));
    acc += k * blk[i];
    wsum += k;
  }
  return mix(plain, acc / wsum, amt);
}
// uLite: where the vectors are ambiguous the per-pixel photometric vote has nothing reliable to vote on (blur, dark or
// flat areas), so it only costs time (8 fetches per boundary pixel, per field) and invents edges. Use the plain
// trust-weighted block fetch instead.
vec4 fwR(vec2 uv, vec2 f0, float t) { if (uLite == 1) return fw(uv - t * f0 / uWork); return flowRefine(uFw, uv, f0, -t, -t, 1.0 - t); }
vec4 bwR(vec2 uv, vec2 b0, float t) { if (uLite == 1) return bw(uv - (1.0 - t) * b0 / uWork); return flowRefine(uBw, uv, b0, -(1.0 - t), t, -(1.0 - t)); }
#else
vec4 fwR(vec2 uv, vec2 f0, float t) { return fw(uv - t * f0 / uWork); }
vec4 bwR(vec2 uv, vec2 b0, float t) { return bw(uv - (1.0 - t) * b0 / uWork); }
#endif

float lum(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }

// Second difference of the nearer real frame at uv across a line whose direction is perpendicular to `across`.
float lineAcross(bool nearA, vec2 uv, vec2 across) {
  float m = nearA ? lum(texture(uA, uv).rgb) : lum(texture(uB, uv).rgb);
  float p = nearA ? lum(texture(uA, uv + across).rgb) : lum(texture(uB, uv + across).rgb);
  float q = nearA ? lum(texture(uA, uv - across).rgb) : lum(texture(uB, uv - across).rgb);
  return abs(2.0 * m - p - q);
}

// 0..1: how much this pixel belongs to text, a logo, a thin line or other fine high-contrast detail. Interpolation damages
// exactly this content: a plain blend of two frames doubles every letter, and a vector that is half a pixel off makes a
// stroke wobble or smear. Measured on the NEARER real frame (the one a clean fallback would show) with a 4-tap Laplacian at
// frame-texel spacing; film grain stays below TEXT_LAP_LO. Used only where a pixel is not static.
float textGuard(vec3 centre) {
  vec2 px = 1.0 / vec2(textureSize(uA, 0));
  float c = lum(centre);
  float l = (uT < 0.5) ? lum(texture(uA, vUv - vec2(px.x, 0.0)).rgb) : lum(texture(uB, vUv - vec2(px.x, 0.0)).rgb);
  float r = (uT < 0.5) ? lum(texture(uA, vUv + vec2(px.x, 0.0)).rgb) : lum(texture(uB, vUv + vec2(px.x, 0.0)).rgb);
  float u = (uT < 0.5) ? lum(texture(uA, vUv - vec2(0.0, px.y)).rgb) : lum(texture(uB, vUv - vec2(0.0, px.y)).rgb);
  float d = (uT < 0.5) ? lum(texture(uA, vUv + vec2(0.0, px.y)).rgb) : lum(texture(uB, vUv + vec2(0.0, px.y)).rgb);
  float tg = smoothstep(TEXT_LAP_LO, TEXT_LAP_HI, abs(4.0 * c - l - r - u - d));
  if (tg <= 0.0) return 0.0;
  // Long straight lines are not text. Window blinds, shelves, door and table edges are thin, high-contrast and (almost) endless
  // in one direction, so the Laplacian above takes them for letter strokes: the plain-blend fallback then shows the nearest real
  // frame along every such line and the blend between them, and the lines break into wavy, torn contours (measured on a courtroom
  // clip with a bright blinds window). A letter stroke ends within a few pixels; a line carries on. So the pixel is exempt from the
  // guard when the same line signature (strong second difference across the line, none along it) also holds LINE_TAP pixels
  // further along the line on BOTH sides. Evaluated only for pixels that already look like fine detail.
  bool nearA = uT < 0.5;
  vec2 tapX = vec2(LINE_TAP * px.x, 0.0);
  vec2 tapY = vec2(0.0, LINE_TAP * px.y);
  float cy = abs(2.0 * c - u - d);
  float cx = abs(2.0 * c - l - r);
  float lineH = 0.0;
  float lineV = 0.0;
  if (cy > 1.5 * cx) {   // across-line second difference dominates: candidate horizontal line
    float yl = lineAcross(nearA, vUv - tapX, vec2(0.0, px.y));
    float yr = lineAcross(nearA, vUv + tapX, vec2(0.0, px.y));
    lineH = smoothstep(0.55, 0.85, min(yl, yr) / max(cy, 1e-3));
  } else if (cx > 1.5 * cy) {   // candidate vertical line
    float xl = lineAcross(nearA, vUv - tapY, vec2(px.x, 0.0));
    float xr = lineAcross(nearA, vUv + tapY, vec2(px.x, 0.0));
    lineV = smoothstep(0.55, 0.85, min(xl, xr) / max(cx, 1e-3));
  }
  return tg * (1.0 - max(lineH, lineV));
}

// Final colour grade shared by every path.
vec4 finish(vec3 rgb) {
  rgb += uGrade.x;
  rgb = (rgb - 0.5) * uGrade.y + 0.5;
  float l = dot(rgb, vec3(0.299, 0.587, 0.114));
  rgb = mix(vec3(l), rgb, uGrade.z);
  rgb += uColorDelta * rgb;
  return vec4(clamp(rgb, 0.0, 1.0), 1.0);
}

#if FUSE_PASS
// =====================================================================================================================
// Fusion map pass: network inputs -> six candidate weights.
// =====================================================================================================================
// @AI_FUSION_WEIGHTS@
// (the loader replaces the line above with ai_fusion.glsl: AI_NF inputs, AI_NK = 6 outputs and
//  `void aiNet(in float x[AI_NF], out float w[AI_NK])`)

float q4(float v) { return min(v, 4.0); }   // keeps every network input in a sane range

void main() {
  vec2 inv = 1.0 / uWork;
  vec3 pa = texture(uA, vUv).rgb;
  vec3 pb = texture(uB, vUv).rgb;
  bool nearA = uT < 0.5;

  float w[AI_NK];
  w[0] = 1.0; w[1] = 0.0; w[2] = 0.0; w[3] = 0.0; w[4] = 0.0; w[5] = 0.0;
#if AI_DUMP
  float x[AI_NF];
  for (int i = 0; i < AI_NF; i++) x[i] = 0.0;
  vec3 cand[AI_NK];
  cand[0] = nearA ? pa : pb;
  for (int i = 1; i < AI_NK; i++) cand[i] = cand[0];
  float valid = 0.0;
#endif

  if (uWarp == 1 && texture(uCut, vec2(0.5)).b < 0.5) {
    vec4 f0 = fw(vUv);
    vec3 dab = abs(pa - pb);
    bool isStatic = max(dab.r, max(dab.g, dab.b)) < STATIC_DIFF && dot(f0.xy, f0.xy) < STATIC_FLOW2;
    if (!isStatic) {
      vec4 f = fwR(vUv, f0.xy, uT);
      vec3 fa = texture(uA, vUv - uT * f.xy * inv).rgb;
      vec3 fb = texture(uB, vUv + (1.0 - uT) * f.xy * inv).rgb;
      vec4 b0 = bw(vUv);
      vec4 b = bwR(vUv, b0.xy, uT);
      vec3 ba = texture(uA, vUv + uT * b.xy * inv).rgb;
      vec3 bb = texture(uB, vUv - (1.0 - uT) * b.xy * inv).rgb;
      vec4 g4 = texelFetch(uGlobal, ivec2(0), 0);
      vec3 ga = texture(uA, vUv - uT * g4.xy * inv).rgb;
      vec3 gb = texture(uB, vUv + (1.0 - uT) * g4.xy * inv).rgb;
      float edgeF = flowEdge(uFw, vUv - uT * f0.xy * inv);
      float edgeB = flowEdge(uBw, vUv - (1.0 - uT) * b0.xy * inv);
      float sf = 1.0 + 0.02 * length(f.xy);
      float sb = 1.0 + 0.02 * length(b.xy);

      float x2[AI_NF];
      x2[0] = uT;
      x2[1] = q4(0.25 * f.a / sf);                   // forward/backward inconsistency of the forward field
      x2[2] = q4(f.b);                               // match cost of the forward field
      x2[3] = q4(0.25 * length(f.xy - f0.xy) / sf);  // refined vector vs first vector
      x2[4] = 0.2 * log2(1.0 + length(f.xy));        // forward speed
      x2[5] = q4(length(fa - fb));                   // do A and B agree under the forward motion?
      x2[6] = q4(0.25 * b.a / sb);
      x2[7] = q4(b.b);
      x2[8] = q4(0.25 * length(b.xy - b0.xy) / sb);
      x2[9] = 0.2 * log2(1.0 + length(b.xy));
      x2[10] = q4(length(ba - bb));
      x2[11] = q4(length(mix(fa, fb, uT) - mix(ba, bb, uT)));   // do the two flow fields tell the same picture?
      x2[12] = q4(0.1 * length(f.xy + b.xy));        // A->B and B->A should be opposite
      x2[13] = g4.z;                                 // share of the picture behind the dominant motion
      x2[14] = 0.2 * log2(1.0 + length(g4.xy));
      x2[15] = q4(length(ga - gb));
      x2[16] = q4(length(pa - pb));                  // change without any motion compensation
      x2[17] = q4(0.1 * length(f.xy - g4.xy));       // local motion vs dominant motion
      x2[18] = q4(length(fa - ba));
      x2[19] = q4(length(fb - bb));
      x2[20] = q4(0.25 * edgeF);                     // motion boundary in the forward field
      x2[21] = q4(0.25 * edgeB);
      aiNet(x2, w);
#if AI_DUMP
      for (int i = 0; i < AI_NF; i++) x[i] = x2[i];
      cand[0] = nearA ? pa : pb;
      cand[1] = nearA ? fa : fb;
      cand[2] = nearA ? ba : bb;
      cand[3] = nearA ? ga : gb;
      cand[4] = nearA ? fb : fa;
      cand[5] = nearA ? bb : ba;
      valid = 1.0;
#endif
    }
  }

#if AI_DUMP
  // training record: AI_NF inputs, then six candidate colours (rgb each), then the valid flag; 4 floats per page
  float rec[48];
  for (int i = 0; i < 48; i++) rec[i] = 0.0;
  for (int i = 0; i < AI_NF; i++) rec[i] = x[i];
  for (int k = 0; k < AI_NK; k++) {
    rec[AI_NF + 3 * k + 0] = cand[k].r;
    rec[AI_NF + 3 * k + 1] = cand[k].g;
    rec[AI_NF + 3 * k + 2] = cand[k].b;
  }
  rec[AI_NF + 3 * AI_NK] = valid;
  int p = uDumpPage * 4;
  o0 = vec4(rec[p], rec[p + 1], rec[p + 2], rec[p + 3]);
  o1 = vec4(w[0], w[1], w[2], w[3]);
#else
  o0 = vec4(w[0], w[1], w[2], w[3]);
  o1 = vec4(w[4], w[5], 0.0, 1.0);
#endif
}

#else
// =====================================================================================================================
// Picture pass
// =====================================================================================================================
// The real frame nearest in time, resampled like every other pixel of the picture. Evaluated ONLY where a branch below
// actually shows it: with uSharp this is a 5-tap bicubic fetch, and the previous code paid it for every pixel of every
// frame, including all the pixels of a generated frame whose result replaced it a few lines later (the hand-tuned
// warp path never reads it). Same value as before, fewer fetches per pixel on exactly the frames that are heaviest.
vec3 nearestReal(vec3 pa, vec3 pb, bool sharp) {
  if (sharp) return (uT < 0.5) ? sampleSharp(uA, vUv) : sampleSharp(uB, vUv);
  return (uT < 0.5) ? pa : pb;
}

void main() {
  vec2 inv = 1.0 / uWork;
  // Bicubic resampling is 5 fetches per sample and up to 4 samples per pixel: dropped in lite mode (a plain bilinear
  // fetch is a little softer, but a late frame is worse than a slightly soft one).
  // sharpReal: real frames, static pixels and the nearest-frame fallback are ALWAYS resampled bicubically, also in lite mode
  // (a bilinear copy made 65 % of the frames visibly softer than normal playback). sharp: the full bicubic path for warps;
  // in lite mode only ONE bicubic sample per pixel is taken (the better-trusted warp), not up to four.
  bool sharpReal = (uSharp == 1);
  bool sharp = sharpReal && (uLite == 0);
  vec3 pa = texture(uA, vUv).rgb;
  vec3 pb = texture(uB, vUv).rgb;
  // The real frame is drawn at the (usually larger) screen size. A bilinear fetch here made every static or
  // untrusted pixel soft while only the motion-compensated pixels were bicubic, so picture detail changed from
  // pixel to pixel and was visibly softer than normal playback. Use the same bicubic resample everywhere
  // (identical to a plain copy when the frame and the screen have the same size): see nearestReal().
  vec3 rgb;

  // A phase this close to a real frame needs no generated picture: show the real frame itself (no warp, no fusion, no
  // blend), so it is as sharp as normal playback. The time error is under REAL_SNAP of one source interval.
  if (min(uT, 1.0 - uT) < REAL_SNAP) { o = finish(nearestReal(pa, pb, sharpReal)); return; }

  if (uWarp == 1 && texture(uCut, vec2(0.5)).b < 0.5) {
    vec4 f0 = fw(vUv);
    vec3 dab = abs(pa - pb);
    if (max(dab.r, max(dab.g, dab.b)) < STATIC_DIFF && dot(f0.xy, f0.xy) < STATIC_FLOW2) {
      // static pixel: A == B and nothing moves around it. Either frame is the answer; skip the 6 warp fetches.
      rgb = nearestReal(pa, pb, sharpReal);
    } else {
      float tg = textGuard((uT < 0.5) ? pa : pb);
      // What an untrusted pixel falls back to: the blend of the two real frames, but never on text (it would double the
      // letters): there the nearest real frame is shown instead (a little judder beats a ghost).
      vec3 plainBlend = mix(pa, pb, uT);
      if (tg > 0.0) plainBlend = mix(plainBlend, nearestReal(pa, pb, sharpReal), tg);
#if AI_FUSION
      // --- learned fusion: blend the candidates the fusion map asks for -------------------------------------------
      vec4 f = fwR(vUv, f0.xy, uT);
      vec4 b0 = bw(vUv);
      vec4 b = bwR(vUv, b0.xy, uT);
      vec4 g4 = texelFetch(uGlobal, ivec2(0), 0);
      vec4 q0 = texture(uFuse0, vUv);
      vec4 q1 = texture(uFuse1, vUv);
      // sampling positions: A is read at vUv + oA*, B at vUv + oB*
      vec2 oFa = -uT * f.xy * inv;
      vec2 oFb = (1.0 - uT) * f.xy * inv;
      vec2 oBa = uT * b.xy * inv;
      vec2 oBb = -(1.0 - uT) * b.xy * inv;
      vec2 oGa = -uT * g4.xy * inv;
      vec2 oGb = (1.0 - uT) * g4.xy * inv;
      bool nearA = uT < 0.5;
      vec3 acc = vec3(0.0);
      float wsum = 0.0;
      vec3 bestC = vec3(0.0);
      float bestW = 0.0;
      vec2 bestUv = vUv;          // where / in which frame the strongest candidate was read (to re-read it bicubically in lite mode)
      bool bestFromB = !nearA;
      // 0: nearest real frame (fetched only when the fusion map asks for it)
      if (q0.x > AI_MIN_WEIGHT) {
        vec3 nearest = nearestReal(pa, pb, sharpReal);
        acc += q0.x * nearest; wsum += q0.x;
        if (q0.x > bestW) { bestW = q0.x; bestC = nearest; bestUv = vUv; bestFromB = !nearA; }
      }
      // 1: forward-flow warp of the nearer frame
      if (q0.y > AI_MIN_WEIGHT) {
        vec3 c = (sharp) ? (nearA ? sampleSharp(uA, vUv + oFa) : sampleSharp(uB, vUv + oFb))
                               : (nearA ? texture(uA, vUv + oFa).rgb : texture(uB, vUv + oFb).rgb);
        acc += q0.y * c; wsum += q0.y;
        if (q0.y > bestW) { bestW = q0.y; bestC = c; bestUv = nearA ? vUv + oFa : vUv + oFb; bestFromB = !nearA; }
      }
      // 2: backward-flow warp of the nearer frame
      if (q0.z > AI_MIN_WEIGHT) {
        vec3 c = (sharp) ? (nearA ? sampleSharp(uA, vUv + oBa) : sampleSharp(uB, vUv + oBb))
                               : (nearA ? texture(uA, vUv + oBa).rgb : texture(uB, vUv + oBb).rgb);
        acc += q0.z * c; wsum += q0.z;
        if (q0.z > bestW) { bestW = q0.z; bestC = c; bestUv = nearA ? vUv + oBa : vUv + oBb; bestFromB = !nearA; }
      }
      // 3: dominant-motion warp of the nearer frame
      if (q0.w > AI_MIN_WEIGHT) {
        vec3 c = (sharp) ? (nearA ? sampleSharp(uA, vUv + oGa) : sampleSharp(uB, vUv + oGb))
                               : (nearA ? texture(uA, vUv + oGa).rgb : texture(uB, vUv + oGb).rgb);
        acc += q0.w * c; wsum += q0.w;
        if (q0.w > bestW) { bestW = q0.w; bestC = c; bestUv = nearA ? vUv + oGa : vUv + oGb; bestFromB = !nearA; }
      }
      // 4: forward-flow warp of the FARTHER frame (content that only the far frame shows)
      if (q1.x > AI_MIN_WEIGHT) {
        vec3 c = (sharp) ? (nearA ? sampleSharp(uB, vUv + oFb) : sampleSharp(uA, vUv + oFa))
                               : (nearA ? texture(uB, vUv + oFb).rgb : texture(uA, vUv + oFa).rgb);
        acc += q1.x * c; wsum += q1.x;
        if (q1.x > bestW) { bestW = q1.x; bestC = c; bestUv = nearA ? vUv + oFb : vUv + oFa; bestFromB = nearA; }
      }
      // 5: backward-flow warp of the farther frame
      if (q1.y > AI_MIN_WEIGHT) {
        vec3 c = (sharp) ? (nearA ? sampleSharp(uB, vUv + oBb) : sampleSharp(uA, vUv + oBa))
                               : (nearA ? texture(uB, vUv + oBb).rgb : texture(uA, vUv + oBa).rgb);
        acc += q1.y * c; wsum += q1.y;
        if (q1.y > bestW) { bestW = q1.y; bestC = c; bestUv = nearA ? vUv + oBb : vUv + oBa; bestFromB = nearA; }
      }
      rgb = acc / max(wsum, 1e-4);
      // No candidate passed the minimum weight: the strongest one is the nearest real frame (as before).
      if (bestW == 0.0) bestC = nearestReal(pa, pb, sharpReal);
      // Lite draw averaged bilinear fetches above: re-read the strongest candidate with ONE bicubic fetch so the frame keeps its edges.
      bool liteSharp = (uLite == 1) && sharpReal && bestW > 0.0;
      if (liteSharp) bestC = bestFromB ? sampleSharp(uB, bestUv) : sampleSharp(uA, bestUv);
      // Averaging candidates that sit a fraction of a pixel apart is a low-pass: pull toward the strongest one to keep detail.
      // Text is never averaged.
      float pull = liteSharp ? AI_LITE_PULL : AI_DOMINANT_PULL;
      rgb = mix(rgb, bestC, mix(pull, AI_TEXT_PULL, tg));
#else
      // --- forward-field warp: refine the vector where the content was at time t ---
      vec4 f = fwR(vUv, f0.xy, uT);
      vec3 fa = texture(uA, vUv - uT * f.xy * inv).rgb;
      vec3 fb = texture(uB, vUv + (1.0 - uT) * f.xy * inv).rgb;
      // --- backward-field warp ---
      vec4 b0 = bw(vUv);
      vec4 b = bwR(vUv, b0.xy, uT);
      vec3 ba = texture(uA, vUv + uT * b.xy * inv).rgb;
      vec3 bb = texture(uB, vUv - (1.0 - uT) * b.xy * inv).rgb;

      // Fast motion: vector estimates, the forward/backward check and the refined-vs-first vector are all
      // off by roughly a fixed share of the speed, so the tolerances grow with it.
      // Strict color check (0.03 to 0.10): if the warped prediction differs significantly in color, it's a wrong match
      // (e.g., stretching background into foreground/body parts). Fall back to clean nearest frame instead of distorting.
      float sf = 1.0 + 0.02 * length(f.xy);
      float sb = 1.0 + 0.02 * length(b.xy);
      float wf = (1.0 - smoothstep(uConsLo * sf, uConsHi * sf, f.a))
               * (1.0 - smoothstep(0.03, 0.10, length(fa - fb)))
               * (1.0 - smoothstep(0.25, 0.50, f.b))
               * (1.0 - smoothstep(1.0 * sf, 3.5 * sf, length(f.xy - f0.xy)));
      float wb = (1.0 - smoothstep(uConsLo * sb, uConsHi * sb, b.a))
               * (1.0 - smoothstep(0.03, 0.10, length(ba - bb)))
               * (1.0 - smoothstep(0.25, 0.50, b.b))
               * (1.0 - smoothstep(1.0 * sb, 3.5 * sb, length(b.xy - b0.xy)));

      // A subject moving against the dominant (camera) motion keeps a minimum trust in its own vectors. Without it a
      // moving person whose vectors fail the strict checks above is drawn as a double exposure (cross-fade of both
      // frames), with speckled holes where single pixels pass the checks and their neighbours do not. Measured on real
      // pedestrian footage (tools/fpsbooster_harness, vtest.avi): +1.0 dB and about 3x less tearing in the moving regions.
      // Off on rigid camera pans: per-pixel vectors are unreliable at very large motion and the dominant-motion
      // fill-in below handles those pans exactly (check_regression.py "interior pan 140/200/60,30" guards this).
      vec4 gDom = texelFetch(uGlobal, ivec2(0), 0);
      vec2 gRef = gDom.xy * smoothstep(GLOBAL_MIN_SHARE, GLOBAL_MIN_SHARE + 0.25, gDom.z);
      float subjMove = smoothstep(0.8, 2.5, max(length(f0.xy - gRef), length(b0.xy + gRef)));
      subjMove *= 1.0 - smoothstep(0.50, 0.75, gDom.z) * smoothstep(2.0, 6.0, length(gDom.xy));
      // The floor is for vectors that are real but fail the strict checks. A vector whose forward and backward fields disagree by tens
      // of pixels is not a moving subject, it is a failed search (repeating or blown-out texture such as window blinds, where any shift
      // matches): it "moves against the camera" more than any real subject, so the floor trusted exactly the worst vectors and drew them
      // as wavy torn lines. A real subject is consistent apart from occlusion edges, so the floor fades out between FLOOR_INCONS_LO and HI px.
      // Motion boundary: a flow cell next to a much faster / slower one straddles a subject edge, so a pixel there may carry the
      // SUBJECT's vector although it is background (disocclusion). Trusting it drags a hard-edged chunk of glass / wall along with
      // the face or hand ("pasted patch" beside the moving subject). The floor therefore fades out at strong flow discontinuities
      // and those pixels fall back to the strict checks / the plain blend. Subject interiors have uniform vectors, so they keep it.
      float bnd = max(flowEdge(uFw, vUv - uT * f0.xy * inv), flowEdge(uBw, vUv - (1.0 - uT) * b0.xy * inv));
      float floorK = SUBJECT_TRUST_FLOOR * subjMove * (1.0 - smoothstep(FLOOR_BND_LO, FLOOR_BND_HI, bnd));
      float floorF = floorK * (1.0 - smoothstep(FLOOR_INCONS_LO * sf, FLOOR_INCONS_HI * sf, f.a));
      float floorB = floorK * (1.0 - smoothstep(FLOOR_INCONS_LO * sb, FLOOR_INCONS_HI * sb, b.a));
      wf = max(wf, floorF);
      wb = max(wb, floorB);
      // Text and fine detail: a warp is accepted only where both warps show (almost) the same letter pixels. This applies after
      // the subject floor on purpose: a moving subject may keep a minimum trust, a stroke of text may not.
      wf *= 1.0 - tg * smoothstep(TEXT_WARP_LO, TEXT_WARP_HI, length(fa - fb));
      wb *= 1.0 - tg * smoothstep(TEXT_WARP_LO, TEXT_WARP_HI, length(ba - bb));
      // Averaging two resampled frames (A and B) blurs anything the flow did not match to the pixel. With uSharp
      // the colour comes from ONE frame, the one nearer in time, resampled bicubically; fa/fb/ba/bb above are only
      // used for the trust checks.
      vec3 wFw = mix(fa, fb, uT);
      vec3 wBw = mix(ba, bb, uT);
      if (sharp) {
        bool nearA = uT < 0.5;
        if (wf > 0.001) {
          wFw = nearA ? sampleSharp(uA, vUv - uT * f.xy * inv)
                      : sampleSharp(uB, vUv + (1.0 - uT) * f.xy * inv);
        }
        if (wb > 0.001) {
          wBw = nearA ? sampleSharp(uA, vUv + uT * b.xy * inv)
                      : sampleSharp(uB, vUv - (1.0 - uT) * b.xy * inv);
        }
      }
      else if (sharpReal && (wf > 0.001 || wb > 0.001)) {
        // lite: ONE bicubic sample, from the better-trusted field, instead of two bilinear ones
        bool nearA = uT < 0.5;
        vec3 one = (wf >= wb)
          ? (nearA ? sampleSharp(uA, vUv - uT * f.xy * inv) : sampleSharp(uB, vUv + (1.0 - uT) * f.xy * inv))
          : (nearA ? sampleSharp(uA, vUv + uT * b.xy * inv) : sampleSharp(uB, vUv - (1.0 - uT) * b.xy * inv));
        wFw = one; wBw = one;
      }
      float wsum = wf + wb;
      vec3 warped = (wf * wFw + wb * wBw) / max(wsum, 1e-4);
      // both warps agreeing is stronger evidence than one
      float conf = clamp(max(wf, wb) + 0.25 * min(wf, wb), 0.0, 1.0);
      // A half-trusted warp blended over the nearest frame is a visible double image (ghost): make the
      // transition decisive so a pixel is either motion-compensated or a clean real frame.
      conf = smoothstep(0.25, 0.60, conf);
      // Where the warp is not trusted, show the blend of both real frames, not the unmoved nearest frame: the nearest
      // frame next to warped pixels tears the picture into crisp patches (hard borders), the blend only ghosts.
      rgb = mix(plainBlend, warped, conf);

      // --- fill-in with the dominant motion where the per-pixel flow is not trusted ---
      if (conf < 0.95 && uLite == 0) {
        vec4 g4 = texelFetch(uGlobal, ivec2(0), 0);
        float gTrust = smoothstep(GLOBAL_MIN_SHARE, GLOBAL_MIN_SHARE + 0.25, g4.z)
                     * smoothstep(0.5 * GLOBAL_MIN_SPEED, GLOBAL_MIN_SPEED, length(g4.xy));
        if (gTrust > 0.0) {
          vec3 ga = texture(uA, vUv - uT * g4.xy * inv).rgb;
          vec3 gb = texture(uB, vUv + (1.0 - uT) * g4.xy * inv).rgb;
          // stricter than the per-pixel check: here the colour agreement is the only evidence
          float wg = gTrust * (1.0 - smoothstep(0.04, 0.12, length(ga - gb))) * (1.0 - conf);
          vec3 gSrc = mix(ga, gb, uT);
          if (sharp && wg > 0.001) {
            gSrc = (uT < 0.5) ? sampleSharp(uA, vUv - uT * g4.xy * inv)
                              : sampleSharp(uB, vUv + (1.0 - uT) * g4.xy * inv);
          }
          rgb = mix(rgb, gSrc, wg);
        }
      }
#endif
      // flow unreliable around here: soft blend of the two real frames instead of patchwork
      // Lite: fade to the plain blend earlier, so an unreliable region shows two real frames mixed rather than a wrong warp.
      // Near-static pair: when both flow fields move the picture by about a pixel or less, a plain blend of the two real frames
      // is visually exact (the offset is below the blur of the picture), while any warp mostly resamples codec noise and grain
      // (dark scenes, slow pans) and makes the generated frames noisier and softer than the real ones around them.
#if !AI_FUSION
      // (hand-tuned path only: the learned fusion already weighs the nearest-frame candidate for these pixels, and a forced blend
      // measured 0.1 dB worse there on the test clips)
      float lowSpeed = max(length(f.xy), length(b.xy));
      rgb = mix(rgb, plainBlend, (1.0 - smoothstep(LOW_MOTION_LO, LOW_MOTION_HI, lowSpeed)) * LOW_MOTION_BLEND);
#endif
      float riskLo = (uLite == 1) ? RISK_LO * 0.6 : RISK_LO;
      float riskHi = (uLite == 1) ? RISK_HI * 0.8 : RISK_HI;
      float riskRaw = texture(uRisk, vUv).r;
      float risk = smoothstep(riskLo, riskHi, riskRaw);
      rgb = mix(rgb, plainBlend, risk);
      // Flat / motion-blurred area (both paths): no detail to anchor a motion vector (any shift matches), so the vectors there are
      // arbitrary and neighbouring patches take different ones: the picture breaks into smeared "peeling paint" patches
      // with hard borders (rain-streaked car glass, out-of-focus walls, smoke). Where the picture has (almost) no detail around this
      // pixel in BOTH real frames, a blend of the two is visually exact (nothing to ghost), so show it. Detail = largest luma step
      // to the 4 neighbours FLAT_TAP work px away, in A and in B (the larger of the two: a pixel that is an edge in either frame is
      // NOT flat, so moving edges keep their warp). The guard is strict where the regional risk shows the two flow fields disagree
      // and still active (FLAT_BASE) where they do not, because the risk map alone missed these patches (it is a 16 px average).
      // Cost guard (runs for every pixel of every output frame): the mix below can only change a pixel that differs from the plain
      // blend, so near-static / already blended pixels skip the 8 taps, and an edge in A (detail >= FLAT_HI) skips the 4 taps of B
      // (the result is the same: max(dA, dB) >= FLAT_HI means "not flat").
      if (length(rgb - plainBlend) > 0.004) {
        vec2 st = FLAT_TAP * inv;
        float la = lum(pa), lb = lum(pb);
        float detail = max(max(abs(la - lum(texture(uA, vUv - vec2(st.x, 0.0)).rgb)), abs(la - lum(texture(uA, vUv + vec2(st.x, 0.0)).rgb))),
                           max(abs(la - lum(texture(uA, vUv - vec2(0.0, st.y)).rgb)), abs(la - lum(texture(uA, vUv + vec2(0.0, st.y)).rgb))));
        if (detail < FLAT_HI) {
          float dB = max(max(abs(lb - lum(texture(uB, vUv - vec2(st.x, 0.0)).rgb)), abs(lb - lum(texture(uB, vUv + vec2(st.x, 0.0)).rgb))),
                         max(abs(lb - lum(texture(uB, vUv - vec2(0.0, st.y)).rgb)), abs(lb - lum(texture(uB, vUv + vec2(0.0, st.y)).rgb))));
          detail = max(detail, dB);
        }
        float flatAmt = 1.0 - smoothstep(FLAT_LO, FLAT_HI, detail);
        float flatRisk = mix(FLAT_BASE, 1.0, smoothstep(FLAT_RISK_LO, FLAT_RISK_HI, riskRaw));
        rgb = mix(rgb, plainBlend, flatAmt * flatRisk);
      }

      float lost = smoothstep(LOST_LO, LOST_HI, texture(uRisk, vUv).g);
      if (lost > 0.0) rgb = mix(rgb, nearestReal(pa, pb, sharpReal), lost);

      if (uRifeValid == 1) {
        vec3 rifeRgb = texture(uRife, vUv).rgb;
        vec3 minVal = min(pa, pb) - vec3(0.02);
        vec3 maxVal = max(pa, pb) + vec3(0.02);
        vec3 err = max(vec3(0.0), minVal - rifeRgb) + max(vec3(0.0), rifeRgb - maxVal);
        float maxErr = max(err.r, max(err.g, err.b));
        float rifeConf = 1.0 - smoothstep(0.0, 0.08, maxErr);
        rgb = mix(rgb, rifeRgb, rifeConf);
      }
    }
  } else if (uWarp == 1 && texture(uCut, vec2(0.5)).b > 1.5) {
    rgb = mix(pa, pb, uT);   // whip pan: a cross-fade, not a frozen frame
  } else {
    rgb = nearestReal(pa, pb, sharpReal);   // no flow for this pair, or a hard scene cut: the nearest real frame
  }

  o = finish(rgb);
}
#endif
