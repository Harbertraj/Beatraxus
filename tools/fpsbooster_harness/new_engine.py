"""
Harness port of the new FPS Booster optical-flow engine (app/src/main/assets/fpsbooster/*.frag).

The shader files are loaded straight from the app's assets, so this exercises the exact GLSL that ships.
The orchestration here is mirrored 1:1 by fpsbooster/OpticalFlowRenderer.kt (and the pyramid rule by
fpsbooster/FlowPyramid.kt). Keep them in sync.
"""
from __future__ import annotations

import math
import os
from pathlib import Path

import numpy as np

import glrunner as G
from engines import Engine

ASSETS = Path(os.environ.get("FPSB_ASSETS") or Path(__file__).resolve().parents[2] / "app/src/main/assets/fpsbooster")
PITCH = 4
RISK_CELL = 16        # work px per texel of the risk map; keep in sync with OpticalFlowRenderer.RISK_CELL
COARSEST_EDGE = 40   # keep in sync with FlowPyramid.COARSEST_EDGE: the coarsest level is the one closest to this
MAX_LEVELS = 6       # ... and FlowPyramid.MAX_LEVELS
GLOBAL_SAMPLES = (12, 8)   # keep in sync with OpticalFlowRenderer.GLOBAL_SAMPLES_X / _Y
GLOBAL_MAX_COST = 0.08     # ... GLOBAL_MAX_COST
WARM_START = True          # keep in sync with OpticalFlowRenderer.WARM_START: previous pair's flow seeds the search
WARM_RATIO = (0.4, 2.5)    # ... WARM_MIN_RATIO / WARM_MAX_RATIO: allowed interval ratio between this pair and the previous one
FUSE_MAX_EDGE = 480        # keep in sync with InterpShaderSource.FUSE_MAX_EDGE: the AI fusion map is at most this wide
AI_NF = 22                 # network inputs   (flow_interp.frag, ai_fusion.glsl)
AI_NK = 6                  # candidates       (flow_interp.frag, ai_fusion.glsl)
DUMP_PAGES = 11            # 4 floats each: AI_NF inputs + 3 * AI_NK candidate colours + valid flag, padded to 44
AI_WEIGHTS = Path(os.environ.get("FPSB_AI_WEIGHTS") or ASSETS / "ai_fusion.glsl")

PRESETS = {  # work_edge, coarsest search range, sub-pixel refinement on the finest level
    "performance": dict(work_edge=640, range=10, subpel=0),
    "balanced": dict(work_edge=960, range=10, subpel=1),
    "quality": dict(work_edge=1280, range=10, subpel=1),
}


def level_sizes(w: int, h: int, coarsest: float = COARSEST_EDGE, max_levels: int = MAX_LEVELS) -> list[tuple[int, int]]:
    """Pyramid sizes: halve while that brings the longest edge closer to `coarsest` (in the log sense)."""
    stop = coarsest * math.sqrt(2.0)
    sizes = [(w, h)]
    while max(sizes[-1]) > stop and len(sizes) < max_levels:
        pw, ph = sizes[-1]
        sizes.append((max(8, (pw + 1) // 2), max(8, (ph + 1) // 2)))
    return sizes


def global_samples(gw: int, gh: int) -> tuple[int, int]:
    return max(1, min(GLOBAL_SAMPLES[0], gw)), max(1, min(GLOBAL_SAMPLES[1], gh))


def _src(name: str) -> str:
    return (ASSETS / name).read_text()


def fuse_size(work_w: int, work_h: int) -> tuple[int, int]:
    """Size of the AI fusion map: the motion-search size, capped at FUSE_MAX_EDGE on the long side."""
    sc = min(1.0, FUSE_MAX_EDGE / max(work_w, work_h))
    return max(16, int(round(work_w * sc))), max(16, int(round(work_h * sc)))


DUMP_STUB = f"""const int AI_NF = {AI_NF};
const int AI_NK = {AI_NK};
void aiNet(in float x[AI_NF], out float w[AI_NK]) {{ w[0] = 1.0; w[1] = 0.0; w[2] = 0.0; w[3] = 0.0; w[4] = 0.0; w[5] = 0.0; }}
"""


def interp_source(*, ai: bool = False, fuse: bool = False, dump: bool = False, weights: str | None = None) -> str:
    """Mirror of InterpShaderSource.build (Kotlin): prepend the #defines after the #version line, insert the weights."""
    src = _src("flow_interp.frag")
    head, rest = src.split("\n", 1)
    defs = f"#define AI_FUSION {int(ai)}\n#define FUSE_PASS {int(fuse)}\n#define AI_DUMP {int(dump)}\n"
    if os.environ.get("FPSB_EDGE") in ("0", "1"):      # harness A/B of the edge-aware vector selection (shader default: on)
        defs += f"#define EDGE_AWARE {os.environ['FPSB_EDGE']}\n"
    if fuse:
        rest = rest.replace("// @AI_FUSION_WEIGHTS@", weights if weights is not None else AI_WEIGHTS.read_text())
    return head + "\n" + defs + rest


class NewEngine(Engine):
    """`over` overrides preset / pipeline settings (used to reproduce the pre-fix behaviour as a baseline):
    stop (pyramid stop edge), range, subpel, work_edge, use_global (dominant-motion candidate)."""

    def __init__(self, preset: str = "balanced", lam: float = 0.003, cons=(1.0, 3.0), **over) -> None:
        self.name = f"new optical-flow [{preset}]"
        self.cfg = {**PRESETS[preset], "stop": COARSEST_EDGE * math.sqrt(2.0), "use_global": True,
                    "warm": WARM_START, **over}
        self.lam = lam
        self.cons = cons
        self.gl = G.get_gl()
        gl = self.gl
        self.p_luma = gl.program(_src("luma_work.frag"))
        self.p_down = gl.program(_src("pyramid_down.frag"))
        self.p_search = gl.program(_src("flow_search.frag"))
        self.p_cons = gl.program(_src("flow_consistency.frag"))
        self.p_cut = gl.program(_src("cut_detect.frag"))
        self.p_expo = gl.program(_src("exposure.frag"))
        self.p_risk = gl.program(_src("risk_map.frag"))
        self.ai = bool(self.cfg.get("ai", False))
        self.sharp = int(self.cfg.get("sharp", 1))      # the app ships with 1 (PRESERVE_SHARPNESS)
        if self.ai:
            self.p_interp = gl.program(interp_source(ai=True))
            self.p_fuse = gl.program(interp_source(fuse=True, weights=self.cfg.get("weights")))
        else:
            self.p_interp = gl.program(interp_source())
        self.p_dump = None
        gm = ASSETS / "global_motion.frag"
        self.p_glob = gl.program(gm.read_text()) if gm.exists() else None
        self.size = None
        self.slots: list[dict] = []
        self.reset()

    # ---- allocation ----
    def _level_sizes(self, w: int, h: int) -> list[tuple[int, int]]:
        sizes = [(w, h)]
        while max(sizes[-1]) > self.cfg["stop"] and len(sizes) < MAX_LEVELS:
            pw, ph = sizes[-1]
            sizes.append((max(8, (pw + 1) // 2), max(8, (ph + 1) // 2)))
        return sizes

    def _alloc(self, w: int, h: int) -> None:
        gl = self.gl
        self._free()
        edge = self.cfg["work_edge"]
        sc = min(1.0, edge / max(w, h))
        self.frameW, self.frameH = w & ~1, h & ~1
        self.workW = max(32, int(w * sc) & ~1)
        self.workH = max(32, int(h * sc) & ~1)
        self.sizes = self._level_sizes(self.workW, self.workH)
        self.grids = [((sw + PITCH - 1) // PITCH, (sh + PITCH - 1) // PITCH) for sw, sh in self.sizes]
        self.slots = []
        for _ in range(3):
            self.slots.append(dict(
                full=gl.texture(self.frameW, self.frameH, G.GL_RGBA8),
                luma=[gl.texture(sw, sh, G.GL_R8, G.GL_LINEAR) for sw, sh in self.sizes]))
        # per direction, per level: ping + pong flow textures; the backward direction has a third one that keeps the
        # finished pair's field for the next pair's warm start (the three rotate, see _flow_dir / _estimate)
        self.flow = {d: [[gl.texture(gw, gh, G.GL_RGBA16F, G.GL_NEAREST) for _ in range(3 if d == "bw" else 2)]
                         for gw, gh in self.grids] for d in ("fw", "bw")}
        g0 = self.grids[0]
        self.final = {d: gl.texture(g0[0], g0[1], G.GL_RGBA16F, G.GL_LINEAR) for d in ("fw", "bw")}
        # cut flag of this pair and of the previous one (ping-pong): a break that lasts is a whip pan, not a cut
        self.cuts = [gl.texture(1, 1, G.GL_RGBA16F, G.GL_NEAREST) for _ in range(2)]
        self.cut_idx = 0
        self.cut = self.cuts[0]
        self.riskW, self.riskH = (self.workW + RISK_CELL - 1) // RISK_CELL, (self.workH + RISK_CELL - 1) // RISK_CELL
        self.risk = gl.texture(self.riskW, self.riskH, G.GL_RGBA16F, G.GL_LINEAR)
        self.gcoarse = {d: gl.texture(1, 1, G.GL_RGBA16F, G.GL_NEAREST) for d in ("fw", "bw")}   # dominant motion, coarsest field
        self.gfinal = gl.texture(1, 1, G.GL_RGBA16F, G.GL_NEAREST)                                # dominant motion, final fw field
        self.expo = gl.texture(1, 1, G.GL_RGBA16F, G.GL_NEAREST)                                  # brightness fit (exposure.frag)
        self.out = gl.texture(self.frameW, self.frameH, G.GL_RGBA8)
        self.fuseW, self.fuseH = fuse_size(self.workW, self.workH)
        self.fuse = [gl.texture(self.fuseW, self.fuseH, G.GL_RGBA16F, G.GL_LINEAR) for _ in range(2)]
        self.dump_tex = [gl.texture(self.fuseW, self.fuseH, G.GL_RGBA32F, G.GL_NEAREST) for _ in range(2)]
        self.size = (w, h)

    def _free(self) -> None:
        if self.size is None:
            return
        gl = self.gl
        for s in self.slots:
            gl.delete_texture(s["full"])
            for t in s["luma"]:
                gl.delete_texture(t)
        for d in self.flow.values():
            for pair in d:
                for t in pair:
                    gl.delete_texture(t)
        for t in (*self.final.values(), *self.gcoarse.values(), *self.cuts, self.risk, self.gfinal, self.expo, self.out, *self.fuse, *self.dump_tex):
            gl.delete_texture(t)
        self.slots = []
        self.size = None

    def reset(self) -> None:
        self.cur = self.prev = self.flow_for = None
        self.gpu_passes = 0
        self.prev_pair_valid = False     # no estimate yet in this sequence: the "previous pair" does not exist
        self.warm_idx = 2                # which of the three backward textures holds the finished pair's field
        self.warm_B = None               # second frame of that pair (None: nothing to warm-start from)
        self.dt_ratio = 1.0              # this pair's frame interval over the previous pair's (the harness may set it)
        self.warm_used = False           # last _estimate: was the prior offered to the search?

    # ---- frame intake ----
    def push(self, frame: np.ndarray) -> None:
        h, w = frame.shape[:2]
        if self.size != (w, h):
            self._alloc(w, h)
            self.reset()
        gl = self.gl
        slot = next(s for s in self.slots if s is not self.cur and s is not self.prev)
        gl.upload_rgba8(slot["full"], frame)
        lw, lh = self.sizes[0]
        gl.bind_target(slot["luma"][0], lw, lh)
        self.p_luma.use().tex(0, "uSrc", slot["full"]).f2("uTexel", 1 / lw, 1 / lh)
        gl.draw()
        for i in range(1, len(self.sizes)):
            pw, ph = self.sizes[i - 1]
            sw, sh = self.sizes[i]
            gl.set_filter(slot["luma"][i - 1], G.GL_NEAREST)
            gl.bind_target(slot["luma"][i], sw, sh)
            self.p_down.use().tex(0, "uSrc", slot["luma"][i - 1]).i2("uSrcSize", pw, ph)
            gl.draw()
            gl.set_filter(slot["luma"][i - 1], G.GL_LINEAR)
        self.prev = self.cur
        self.cur = slot

    # ---- flow ----
    def _search(self, ref, tgt, parent, dst, lvl, mode, rng=0, subpel=0, parent_lvl=None,
                gtex=None, gscale=0.0, full_cost=0, prior=None, prior_scale=0.0, expo_dir=0) -> None:
        gl = self.gl
        sw, sh = self.sizes[lvl]
        gw, gh = self.grids[lvl]
        pg = self.grids[parent_lvl] if parent_lvl is not None else (gw, gh)
        ps = self.sizes[parent_lvl] if parent_lvl is not None else (sw, sh)
        gl.bind_target(dst, gw, gh)
        p = self.p_search.use().tex(0, "uRef", ref).tex(1, "uTgt", tgt).tex(2, "uParent", parent)
        p.tex(3, "uGlobal", gtex if gtex is not None else self.gfinal)
        p.i2("uSize", sw, sh).i2("uGrid", gw, gh).i2("uParentGrid", pg[0], pg[1])
        p.f2("uScale", sw / ps[0], sh / ps[1]).i1("uMode", mode).i1("uRange", rng).i1("uSubpel", subpel)
        p.f1("uGlobalScale", gscale).i1("uFullCost", full_cost)
        p.f1("uLambda", self.lam)
        p.tex(6, "uExposure", self.expo).i1("uExposureDir", expo_dir)
        # warm start: with no prior the sampler still gets a texture that is never this pass's target (scale 0 = unused)
        p.tex(4, "uPrior", prior if prior is not None else parent).tex(5, "uPriorCut", self.cut)
        p.f1("uPriorScale", prior_scale if prior is not None else 0.0)
        gl.draw()
        self.gpu_passes += 1

    def _global_motion(self, flow_tex: int, grid: tuple[int, int], dst: int) -> None:
        gl = self.gl
        sx, sy = global_samples(*grid)
        gl.bind_target(dst, 1, 1)
        self.p_glob.use().tex(0, "uFlow", flow_tex).i2("uGrid", grid[0], grid[1]).i2("uSamples", sx, sy)
        self.p_glob.f1("uMaxCost", GLOBAL_MAX_COST)
        gl.draw()
        self.gpu_passes += 1

    def _flow_dir(self, d: str, ref_slot: dict, tgt_slot: dict, warm: bool = False) -> int:
        """Hierarchical search; returns the texture holding the level-0 result."""
        n = len(self.sizes)
        tex = self.flow[d]
        result = None
        gtex = None
        edir = (1 if d == "fw" else -1) if self.cfg.get("exposure", True) else 0
        use_global = self.cfg["use_global"] and self.p_glob is not None and n > 1
        # warm start: the previous pair's backward field is the prior of both directions (forward: negated)
        pscale = (-self.dt_ratio if d == "fw" else self.dt_ratio) if warm else 0.0
        for lvl in range(n - 1, -1, -1):
            ref, tgt = ref_slot["luma"][lvl], tgt_slot["luma"][lvl]
            prior = self.flow["bw"][lvl][self.warm_idx] if warm else None
            if d == "bw":      # the two textures the previous pair's field is not in
                a, b = tex[lvl][(self.warm_idx + 1) % 3], tex[lvl][(self.warm_idx + 2) % 3]
            else:
                a, b = tex[lvl]
            sub = self.cfg["subpel"] if lvl == 0 else 0
            exact = 1 if (lvl == 0 or lvl == n - 1) else 0      # only these levels' costs are read later
            gscale = (self.sizes[lvl][0] / self.sizes[n - 1][0]) if (use_global and lvl < n - 1) else 0.0
            if lvl == n - 1:
                # parent is unused in mode 2; bind the *other* texture so it is never sampler + target at once
                self._search(ref, tgt, b, a, lvl, 2, rng=self.cfg["range"], prior=prior, prior_scale=pscale, expo_dir=edir)
            else:
                self._search(ref, tgt, result, a, lvl, 0, subpel=0, parent_lvl=lvl + 1, gtex=gtex, gscale=gscale,
                             prior=prior, prior_scale=pscale, expo_dir=edir)
            # one propagation pass, ping-pong a -> b
            self._search(ref, tgt, a, b, lvl, 1, subpel=sub, gtex=gtex, gscale=gscale, full_cost=exact,
                         prior=prior, prior_scale=pscale, expo_dir=edir)
            result = b
            if lvl == n - 1 and use_global:
                gtex = self.gcoarse[d]
                self._global_motion(b, self.grids[lvl], gtex)
        return result

    def _estimate(self, A: dict, B: dict) -> None:
        gl = self.gl
        # warm start only when A is the second frame of the pair that was estimated last (same sequence, nothing skipped)
        # and the two frame intervals are comparable; the previous pair's cut verdict is read by the shader (self.cut)
        warm = bool(self.cfg["warm"] and self.warm_B is A and self.prev_pair_valid
                    and WARM_RATIO[0] <= self.dt_ratio <= WARM_RATIO[1])
        self.warm_used = warm
        n = len(self.sizes)
        gl.bind_target(self.expo, 1, 1)
        self.p_expo.use().tex(0, "uLumaA", A["luma"][n - 1]).tex(1, "uLumaB", B["luma"][n - 1])
        gl.draw()
        fw0 = self._flow_dir("fw", A, B, warm)
        bw0 = self._flow_dir("bw", B, A, warm)
        gw, gh = self.grids[0]
        for dst, self_t, other_t in (("fw", fw0, bw0), ("bw", bw0, fw0)):
            gl.set_filter(other_t, G.GL_LINEAR)
            gl.bind_target(self.final[dst], gw, gh)
            self.p_cons.use().tex(0, "uSelf", self_t).tex(1, "uOther", other_t).i2("uGrid", gw, gh)
            gl.draw()
            gl.set_filter(other_t, G.GL_NEAREST)
        # dominant motion of the final forward field (fill-in warp of the interpolation shader)
        if self.p_glob is not None:
            self._global_motion(self.final["fw"], (gw, gh), self.gfinal)
        # cut detector reads the coarsest-level forward field
        n = len(self.sizes)
        cw, ch = self.grids[n - 1]
        prev_cut = self.cuts[self.cut_idx]
        self.cut_idx ^= 1
        self.cut = self.cuts[self.cut_idx]
        gl.bind_target(self.cut, 1, 1)
        self.p_cut.use().tex(0, "uFlow", self.flow["fw"][n - 1][1]).i2("uGrid", cw, ch)
        self.p_cut.tex(1, "uCons", self.final["fw"]).i2("uConsGrid", gw, gh)
        self.p_cut.tex(2, "uPrev", prev_cut).i1("uPrevValid", 1 if self.prev_pair_valid else 0)
        self.p_cut.f1("uMeanThresh", 0.12).f1("uPoorThresh", 0.10)
        self.p_cut.tex(3, "uLumaA", A["luma"][n - 1]).tex(4, "uLumaB", B["luma"][n - 1])
        gl.draw()
        self.prev_pair_valid = True
        self.warm_idx = (self.warm_idx + 2) % 3      # the texture the backward search just finished in is the next prior
        self.warm_B = B
        # regional risk map (where do the forward and the backward field predict different pictures?)
        gl.bind_target(self.risk, self.riskW, self.riskH)
        p = self.p_risk.use().tex(0, "uA", self.prev["full"]).tex(1, "uB", self.cur["full"])
        p.tex(2, "uFw", self.final["fw"]).tex(3, "uBw", self.final["bw"]).tex(4, "uGlobal", self.gfinal)
        p.f2("uWork", *self.sizes[0]).f2("uFlowUv", self.sizes[0][0] / (gw * PITCH), self.sizes[0][1] / (gh * PITCH))
        gl.draw()
        self.flow_for = self.cur

    def _bind_interp_inputs(self, p, A, B, t: float, warp: bool) -> None:
        gw, gh = self.grids[0]
        p.tex(0, "uA", A["full"]).tex(1, "uB", B["full"]).tex(2, "uFw", self.final["fw"]) \
            .tex(3, "uBw", self.final["bw"]).tex(4, "uCut", self.cut).tex(5, "uGlobal", self.gfinal).tex(8, "uRisk", self.risk).tex(9, "uExposure", self.expo)
        if warp:
            p.f1("uT", t).i1("uWarp", 1)
        else:  # nothing to interpolate with: show the only frame
            p.f1("uT", 1.0).i1("uWarp", 0)
        p.f2("uWork", *self.sizes[0]).f2("uFlowUv", self.sizes[0][0] / (gw * PITCH), self.sizes[0][1] / (gh * PITCH))
        p.f3("uGrade", 0.0, 1.0, 1.0).f1("uConsLo", self.cons[0]).f1("uConsHi", self.cons[1])
        p.i1("uSharp", self.sharp)
        p.i1("uLite", int(self.cfg.get("lite", 0)))      # the app sets 1 on complex motion / a loaded GPU (DrawDetailPolicy)

    def _prepare(self) -> tuple[dict, dict, bool]:
        A = self.prev if self.prev is not None else self.cur
        B = self.cur
        if self.prev is not None and self.flow_for is not self.cur:
            self._estimate(self.prev, self.cur)
        return A, B, self.prev is not None

    def fuse_pass(self, A, B, t: float, warp: bool) -> None:
        """Writes the AI fusion map (two RGBA16F attachments) at fuse size."""
        gl = self.gl
        gl.bind_targets(self.fuse[0], self.fuse[1], self.fuseW, self.fuseH)
        p = self.p_fuse.use()
        self._bind_interp_inputs(p, A, B, t, warp)
        gl.draw()
        self.gpu_passes += 1

    def interpolate(self, t: float) -> np.ndarray:
        gl = self.gl
        A, B, warp = self._prepare()
        if self.ai and warp:
            self.fuse_pass(A, B, t, warp)
        gl.bind_target(self.out, self.frameW, self.frameH)
        p = self.p_interp.use()
        self._bind_interp_inputs(p, A, B, t, warp)
        if self.ai:
            p.tex(6, "uFuse0", self.fuse[0]).tex(7, "uFuse1", self.fuse[1])
        gl.draw()
        return gl.read_rgba8(self.out, self.frameW, self.frameH)[:, :, :3]

    def dump(self, t: float) -> dict:
        """Training record at fuse size for the pair currently held: network inputs, six candidate colours (bilinear)
        and a valid flag per pixel (pixels the shader would not send through the network are invalid). Rows are top-first.
        Uses the weights-free stub network, so it is independent of the weights under training."""
        gl = self.gl
        if self.p_dump is None:
            self.p_dump = gl.program(interp_source(fuse=True, dump=True, weights=DUMP_STUB))
        A, B, warp = self._prepare()
        assert warp, "dump needs two frames"
        W, H = self.fuseW, self.fuseH
        rec = np.empty((H, W, DUMP_PAGES * 4), np.float32)
        for page in range(DUMP_PAGES):
            gl.bind_targets(self.dump_tex[0], self.dump_tex[1], W, H)
            p = self.p_dump.use()
            self._bind_interp_inputs(p, A, B, t, True)
            p.i1("uDumpPage", page)
            gl.draw()
            rec[:, :, page * 4:(page + 1) * 4] = gl.read_rgba32f(self.dump_tex[0], W, H)
        nf, nk = AI_NF, AI_NK
        return dict(x=rec[:, :, :nf], cand=rec[:, :, nf:nf + 3 * nk].reshape(H, W, nk, 3), valid=rec[:, :, nf + 3 * nk] > 0.5)
