#version 300 es
// FPS Booster: forward-backward consistency of a flow field (occlusion / unreliable-vector detector).
// For a block with vector v the opposite-direction field sampled where the block lands should read -v.
// a = |v + w| in pixels of this level. Large values mean the block has no counterpart (occluded) or a bad match.
// Repair: a failed block surrounded by blocks that all agree on one motion takes that motion. Repeating texture
// (rows of stadium seats, balustrades, window grids) matches one period off, which drew smudges. a keeps the
// original error, so the picture pass still trusts such a block less.
precision highp float;
precision highp int;
precision highp sampler2D;
uniform sampler2D uSelf;     // RGBA16F, NEAREST
uniform sampler2D uOther;    // RGBA16F, LINEAR (opposite direction)
uniform ivec2 uGrid;
out vec4 o;
const float PITCH = 4.0;
float errAt(ivec2 p) {
  vec4 s = texelFetch(uSelf, clamp(p, ivec2(0), uGrid - 1), 0);
  return length(s.xy + texture(uOther, (vec2(p) + 0.5 + s.xy / PITCH) / vec2(uGrid)).xy);
}
void main() {
  ivec2 blk = ivec2(gl_FragCoord.xy);
  vec4 s = texelFetch(uSelf, blk, 0);
  float err = errAt(blk);
  vec2 v = s.xy;
  if (err > 2.0) {
    // Repair only where the consistent blocks all around tell ONE motion (an isolated failed match inside a
    // moving surface). Next to an object edge they disagree (two motions) and the vector is left alone.
    vec2 sum = vec2(0.0), lo = vec2(1e4), hi = vec2(-1e4); float n = 0.0;
    for (int r = 4; r <= 16; r *= 2) {
      for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
        if (x == 0 && y == 0) continue;
        ivec2 p = blk + ivec2(x, y) * r;
        if (errAt(p) < 1.0) { vec2 q = texelFetch(uSelf, clamp(p, ivec2(0), uGrid - 1), 0).xy; sum += q; lo = min(lo, q); hi = max(hi, q); n += 1.0; }
      }
    }
    if (n >= 8.0 && length(hi - lo) < 1.5) v = sum / n;
  }
  o = vec4(v, s.z, err);
}
