#version 300 es
// FPS Booster: brightness change between the two frames of a pair (lightning, muzzle flash, fade), written to a 1x1 texture.
// Block matching compares brightness, so when the whole picture brightens or darkens nothing matches and the pair used to be
// drawn as a plain cross-fade: moving things doubled and motion stuttered for as long as the light changed. This pass fits
// B = gain * A + offset to the mean and spread of the coarsest luma level. flow_search.frag applies the fit to its reference
// window, so motion is found through the flash, and flow_interp.frag applies it to its colour check.
// r = gain, g = offset mapping the DARKER frame to the brighter one, b = +1 (B is brighter), -1 (A is brighter) or
// 0 (change too small to compensate).
precision highp float;
precision highp int;
precision highp sampler2D;
uniform sampler2D uLumaA;    // R8 coarsest luma level of frame A
uniform sampler2D uLumaB;    // R8 coarsest luma level of frame B
out vec4 o;

const float FADE_SHIFT = 0.025;  // keep in sync with cut_detect.frag
const float Q_LOW = 0.15;
const float Q_HIGH = 0.60;
const float CLIPPED = 0.96;
const float GAIN_MIN = 0.4;
const float GAIN_MAX = 2.5;

// Brightness below which the share p of the lattice points lies (bisection, 1/128 precise).
float quantile(sampler2D s, float p) {
  ivec2 sz = textureSize(s, 0);
  float lo = 0.0;
  float hi = 1.0;
  for (int it = 0; it < 7; it++) {
    float mid = 0.5 * (lo + hi);
    float below = 0.0;
    for (int j = 0; j < 18; j++) {
      for (int i = 0; i < 32; i++) {
        ivec2 q = ivec2((vec2(float(i), float(j)) + 0.5) / vec2(32.0, 18.0) * vec2(sz));
        if (texelFetch(s, clamp(q, ivec2(0), sz - 1), 0).r <= mid) below += 1.0;
      }
    }
    if (below < p * 576.0) lo = mid; else hi = mid;
  }
  return 0.5 * (lo + hi);
}

float meanLuma(sampler2D s) {
  ivec2 sz = textureSize(s, 0);
  float acc = 0.0;
  for (int j = 0; j < 18; j++) {
    for (int i = 0; i < 32; i++) {
      ivec2 q = ivec2((vec2(float(i), float(j)) + 0.5) / vec2(32.0, 18.0) * vec2(sz));
      acc += texelFetch(s, clamp(q, ivec2(0), sz - 1), 0).r;
    }
  }
  return acc / 576.0;
}

void main() {
  float shift = meanLuma(uLumaB) - meanLuma(uLumaA);
  if (abs(shift) <= FADE_SHIFT) {
    o = vec4(1.0, 0.0, 0.0, 0.0);
    return;
  }
  // Always fit darker -> brighter: brightening (and clipping) the darker picture is exact, undoing a clip is not.
  // The fit uses two quantiles of each picture from the dark-to-middle range: highlights that a flash blows out to
  // white do not move them, so they do not distort the gain (a mean / spread fit is distorted by clipping).
  float dir = shift > 0.0 ? 1.0 : -1.0;
  float a0 = quantile(uLumaA, Q_LOW);
  float a1 = quantile(uLumaA, Q_HIGH);
  float b0 = quantile(uLumaB, Q_LOW);
  float b1 = quantile(uLumaB, Q_HIGH);
  if ((dir > 0.0 ? b1 : a1) > CLIPPED) {   // even the middle tones blew out: fit on the darker part only
    a0 = quantile(uLumaA, 0.5 * Q_LOW);
    a1 = quantile(uLumaA, 0.5 * Q_HIGH);
    b0 = quantile(uLumaB, 0.5 * Q_LOW);
    b1 = quantile(uLumaB, 0.5 * Q_HIGH);
  }
  float d0 = dir > 0.0 ? a0 : b0;
  float d1 = dir > 0.0 ? a1 : b1;
  float l0 = dir > 0.0 ? b0 : a0;
  float l1 = dir > 0.0 ? b1 : a1;
  // a nearly flat picture has no spread to fit a gain to: treat the change as a pure offset
  float gain = (d1 - d0 > 0.04 && l1 - l0 > 0.04) ? clamp((l1 - l0) / (d1 - d0), GAIN_MIN, GAIN_MAX) : 1.0;
  o = vec4(gain, 0.5 * (l0 + l1) - gain * 0.5 * (d0 + d1), dir, 0.0);
}
