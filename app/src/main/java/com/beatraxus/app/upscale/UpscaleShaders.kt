package com.beatraxus.app.upscale

/**
 * The three passes used when the upscaler enlarges an SDR picture: clean the small frame, enlarge it, sharpen it.
 *
 * [EASU] and [RCAS] are GLSL ES 1.00 ports of AMD FidelityFX Super Resolution 1.0 (ffx_fsr1.h).
 * Copyright (c) 2021 Advanced Micro Devices, Inc. All rights reserved. MIT licence, full text in ATTRIBUTION.md.
 */
internal object UpscaleShaders {

    private const val HEADER = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D uTexSampler;
uniform vec2 uInSize;
varying vec2 vTexSamplingCoords;
"""

    /**
     * Run at the source size: an edge-preserving blur that flattens noise and faint block steps before they get
     * enlarged. Differences much larger than the range width (real edges) are left alone.
     */
    const val CLEANUP = HEADER + """
uniform float uAmount; // 0..1

void main() {
    vec2 uv = vTexSamplingCoords;
    vec3 c = texture2D(uTexSampler, uv).rgb;
    float range = 0.025 + 0.045 * uAmount;
    vec3 sum = c;
    float total = 1.0;
    for (int y = -2; y <= 2; y++) {
        for (int x = -2; x <= 2; x++) {
            if (x == 0 && y == 0) continue;
            vec2 o = vec2(float(x), float(y));
            vec3 s = texture2D(uTexSampler, uv + o / uInSize).rgb;
            vec3 d = s - c;
            float w = exp(-dot(o, o) / 4.0 - dot(d, d) / (2.0 * range * range));
            sum += s * w;
            total += w;
        }
    }
    gl_FragColor = vec4(mix(c, sum / total, uAmount), 1.0);
}
"""

    /** Edge adaptive spatial upsampling: a 12 tap kernel stretched along the local edge. */
    const val EASU = HEADER + """
uniform int uMode; // 1 clean, 2 edge-smooth

float luma2(vec3 c) { return c.b * 0.5 + (c.r * 0.5 + c.g); }

void easuSet(inout vec2 dir, inout float len, float w, float a, float b, float c, float d, float e) {
    //   a
    // b c d
    //   e
    float lenX = max(abs(d - c), abs(c - b));
    float dirX = d - b;
    dir.x += dirX * w;
    lenX = clamp(abs(dirX) / max(lenX, 0.00001), 0.0, 1.0);
    len += lenX * lenX * w;
    float lenY = max(abs(e - c), abs(c - a));
    float dirY = e - a;
    dir.y += dirY * w;
    lenY = clamp(abs(dirY) / max(lenY, 0.00001), 0.0, 1.0);
    len += lenY * lenY * w;
}

void easuTap(inout vec3 sum, inout float total, vec2 off, vec2 dir, vec2 len, float lob, float clp, vec3 c) {
    vec2 v = vec2(dot(off, dir), dot(off, vec2(-dir.y, dir.x))) * len;
    float d2 = min(dot(v, v), clp);
    float wB = 0.4 * d2 - 1.0;
    float wA = lob * d2 - 1.0;
    wB *= wB;
    wA *= wA;
    wB = 1.5625 * wB - 0.5625;
    float w = wB * wA;
    sum += c * w;
    total += w;
}

void main() {
    vec2 uv = vTexSamplingCoords;
    vec2 pp = uv * uInSize - 0.5;
    vec2 fp = floor(pp);
    pp -= fp;
    #define AT(x, y) texture2D(uTexSampler, (fp + vec2(x, y) + 0.5) / uInSize).rgb
    vec3 b = AT(0.0, -1.0), c = AT(1.0, -1.0);
    vec3 e = AT(-1.0, 0.0), f = AT(0.0, 0.0), g = AT(1.0, 0.0), h = AT(2.0, 0.0);
    vec3 i = AT(-1.0, 1.0), j = AT(0.0, 1.0), k = AT(1.0, 1.0), l = AT(2.0, 1.0);
    vec3 n = AT(0.0, 2.0), o = AT(1.0, 2.0);

    float bL = luma2(b), cL = luma2(c), eL = luma2(e), fL = luma2(f), gL = luma2(g), hL = luma2(h);
    float iL = luma2(i), jL = luma2(j), kL = luma2(k), lL = luma2(l), nL = luma2(n), oL = luma2(o);

    vec2 dir = vec2(0.0);
    float len = 0.0;
    easuSet(dir, len, (1.0 - pp.x) * (1.0 - pp.y), bL, eL, fL, gL, jL);
    easuSet(dir, len, pp.x * (1.0 - pp.y), cL, fL, gL, hL, kL);
    easuSet(dir, len, (1.0 - pp.x) * pp.y, fL, iL, jL, kL, nL);
    easuSet(dir, len, pp.x * pp.y, gL, jL, kL, lL, oL);

    float dirR = dot(dir, dir);
    if (dirR < 1.0 / 32768.0) dir = vec2(1.0, 0.0);
    else dir *= inversesqrt(dirR);
    len = len * 0.5;
    len *= len;
    float stretch = dot(dir, dir) / max(abs(dir.x), abs(dir.y));
    vec2 len2 = vec2(1.0 + (stretch - 1.0) * len, 1.0 - 0.5 * len);
    float lob = 0.5 - 0.29 * len;
    float clp = 1.0 / lob;

    vec3 sum = vec3(0.0);
    float total = 0.0;
    easuTap(sum, total, vec2(0.0, -1.0) - pp, dir, len2, lob, clp, b);
    easuTap(sum, total, vec2(1.0, -1.0) - pp, dir, len2, lob, clp, c);
    easuTap(sum, total, vec2(-1.0, 1.0) - pp, dir, len2, lob, clp, i);
    easuTap(sum, total, vec2(0.0, 1.0) - pp, dir, len2, lob, clp, j);
    easuTap(sum, total, vec2(0.0, 0.0) - pp, dir, len2, lob, clp, f);
    easuTap(sum, total, vec2(-1.0, 0.0) - pp, dir, len2, lob, clp, e);
    easuTap(sum, total, vec2(1.0, 1.0) - pp, dir, len2, lob, clp, k);
    easuTap(sum, total, vec2(2.0, 1.0) - pp, dir, len2, lob, clp, l);
    easuTap(sum, total, vec2(2.0, 0.0) - pp, dir, len2, lob, clp, h);
    easuTap(sum, total, vec2(1.0, 0.0) - pp, dir, len2, lob, clp, g);
    easuTap(sum, total, vec2(1.0, 2.0) - pp, dir, len2, lob, clp, o);
    easuTap(sum, total, vec2(0.0, 2.0) - pp, dir, len2, lob, clp, n);

    // no ringing: stay between the four nearest source pixels
    vec3 lo = min(min(f, g), min(j, k));
    vec3 hi = max(max(f, g), max(j, k));
    vec3 rgb = clamp(sum / total, lo, hi);

    if (uMode == 2) {
        // Extra smoothing along edges for drawn lines.
        vec2 inTexel = 1.0 / uInSize;
        vec2 center = (floor(uv * uInSize) + 0.5) * inTexel;
        vec3 weights = vec3(0.299, 0.587, 0.114);
        vec2 grad = vec2(
            dot(texture2D(uTexSampler, center + vec2(inTexel.x, 0.0)).rgb - texture2D(uTexSampler, center - vec2(inTexel.x, 0.0)).rgb, weights),
            dot(texture2D(uTexSampler, center + vec2(0.0, inTexel.y)).rgb - texture2D(uTexSampler, center - vec2(0.0, inTexel.y)).rgb, weights));
        float mag = length(grad);
        float edge = smoothstep(0.03, 0.20, mag);
        if (edge > 0.0) {
            vec2 along = vec2(-grad.y, grad.x) / max(mag, 0.0001) * inTexel;
            vec3 a = texture2D(uTexSampler, uv - 0.75 * along).rgb * 0.2 + texture2D(uTexSampler, uv - 0.25 * along).rgb * 0.3
                   + texture2D(uTexSampler, uv + 0.25 * along).rgb * 0.3 + texture2D(uTexSampler, uv + 0.75 * along).rgb * 0.2;
            rgb = mix(rgb, a, edge * 0.5);
        }
    }
    gl_FragColor = vec4(rgb, 1.0);
}
"""

    /** The brightness of the picture, which is all the live-action network works on. */
    const val LUMA = HEADER + """
void main() {
    float y = dot(texture2D(uTexSampler, vTexSamplingCoords).rgb, vec3(0.299, 0.587, 0.114));
    gl_FragColor = vec4(y, y, y, 1.0);
}
"""

    /** Puts the network's brightness (twice the size, in uLuma) together with the colour of the source. */
    const val MERGE = HEADER + """
uniform sampler2D uLuma;
void main() {
    vec3 c = texture2D(uTexSampler, vTexSamplingCoords).rgb;
    float y = dot(c, vec3(0.299, 0.587, 0.114));
    gl_FragColor = vec4(clamp(c + (texture2D(uLuma, vTexSamplingCoords).r - y), 0.0, 1.0), 1.0);
}
"""

    /** A plain resize, for the network's output when it is already larger than the screen. */
    const val COPY = HEADER + """
void main() {
    gl_FragColor = vec4(texture2D(uTexSampler, vTexSamplingCoords).rgb, 1.0);
}
"""

    /** Robust contrast adaptive sharpening, run at the output size ([uInSize] is that size here), then gamma. */
    const val RCAS = HEADER + """
uniform float uSharp; // 0..1
uniform float uGamma;
uniform sampler2D uOriginal; // the untouched source frame
uniform int uCompare; // 1: left half plain, right half upscaled

void main() {
    vec2 uv = vTexSamplingCoords;
    vec2 t = 1.0 / uInSize;
    vec3 e = texture2D(uTexSampler, uv).rgb;
    vec3 b = texture2D(uTexSampler, uv - vec2(0.0, t.y)).rgb;
    vec3 d = texture2D(uTexSampler, uv - vec2(t.x, 0.0)).rgb;
    vec3 f = texture2D(uTexSampler, uv + vec2(t.x, 0.0)).rgb;
    vec3 h = texture2D(uTexSampler, uv + vec2(0.0, t.y)).rgb;
    vec3 mn = min(min(b, d), min(f, h));
    vec3 mx = max(max(b, d), max(f, h));
    vec3 hitMin = min(mn, e) / max(4.0 * mx, vec3(0.00001));
    vec3 hitMax = (1.0 - max(mx, e)) / min(4.0 * mn - 4.0, vec3(-0.00001));
    vec3 lobeRgb = max(-hitMin, hitMax);
    float lobe = max(-0.1875, min(max(lobeRgb.r, max(lobeRgb.g, lobeRgb.b)), 0.0)) * uSharp;
    vec3 rgb = (lobe * (b + d + f + h) + e) / (4.0 * lobe + 1.0);
    if (uCompare == 1) {
        if (uv.x < 0.5) rgb = texture2D(uOriginal, uv).rgb;
        if (abs(uv.x - 0.5) < 1.5 * t.x) rgb = vec3(1.0);
    }
    gl_FragColor = vec4(pow(clamp(rgb, 0.0, 1.0), vec3(1.0 / max(uGamma, 0.01))), 1.0);
}
"""
}
