#!/usr/bin/env python3
"""Flow-search warm start: OFF (= old behaviour) vs ON on synthetic sequences with known motion.

Runs the real shaders through the harness engine and reports end-point error against the ground truth, the frame-to-frame
change of the field, and exact texture-fetch counts. Usage: python3 check_warm_start.py [substring of a sequence name]
"""
import sys, time
import os; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np, cv2
import new_engine as N
import count_fetches as CF

W, H = 1280, 720


def canvas(seed, w=2400, h=1400):
    rng = np.random.default_rng(seed)
    img = np.zeros((h, w), np.float32)
    for sigma, amp in ((1.0, 10), (2.5, 14), (6, 22), (16, 34), (40, 50)):
        n = cv2.GaussianBlur(rng.standard_normal((h, w)).astype(np.float32), (0, 0), sigma)
        img += amp * n / max(n.std(), 1e-6)
    img += 120
    # hard edges: flat rectangles and discs (like objects / UI), and a flat "sky" band with a gentle gradient
    for _ in range(60):
        x, y = int(rng.integers(0, w - 200)), int(rng.integers(0, h - 200))
        ww, hh = int(rng.integers(30, 200)), int(rng.integers(30, 200))
        cv2.rectangle(img, (x, y), (x + ww, y + hh), float(rng.integers(30, 220)), -1)
    for _ in range(40):
        cv2.circle(img, (int(rng.integers(0, w)), int(rng.integers(0, h))), int(rng.integers(15, 90)), float(rng.integers(30, 220)), -1)
    sky = np.linspace(170, 200, 300, dtype=np.float32)[:, None] * np.ones((1, w), np.float32)
    img[:300] = sky + cv2.GaussianBlur(rng.standard_normal((300, w)).astype(np.float32), (0, 0), 30) * 1.5
    img = np.clip(img, 0, 255)
    rgb = np.stack([img, np.roll(img, 3, axis=1) * 0.96 + 4, np.roll(img, -2, axis=0) * 0.9 + 10], axis=2)
    return np.clip(rgb, 0, 255).astype(np.uint8)


C1, C2 = canvas(11), canvas(23)


def render(cv, M, noise, seed):
    """M: 2x3 dst->src affine."""
    out = cv2.warpAffine(cv, M.astype(np.float64), (W, H), flags=cv2.INTER_CUBIC | cv2.WARP_INVERSE_MAP,
                         borderMode=cv2.BORDER_REFLECT_101).astype(np.float32)
    if noise > 0:
        out += np.random.default_rng(seed).standard_normal(out.shape).astype(np.float32) * noise
    return np.clip(out + 0.5, 0, 255).astype(np.uint8)


def trans(x, y=0.0):
    return np.array([[1, 0, 300 + x], [0, 1, 300 + y]], np.float64)


def affine_flow_gt(MA, MB, gw, gh):
    """GT flow A->B at block centres for dst->src affines MA, MB (px)."""
    xs = (np.arange(gw) + 0.5) * 4
    ys = (np.arange(gh) + 0.5) * 4
    X, Y = np.meshgrid(xs, ys)
    P = np.stack([X, Y, np.ones_like(X)], 0).reshape(3, -1)
    q = MA @ P                                  # source coords
    MB3 = np.vstack([MB, [0, 0, 1]])
    inv = np.linalg.inv(MB3)
    pB = (inv @ np.vstack([q, np.ones((1, q.shape[1]))]))[:2]
    return (pB - P[:2]).T.reshape(gh, gw, 2)


class Seq:
    def __init__(self, name, mats, cv=None, noise=2.0, note="", const=True, cut_at=None):
        self.name, self.mats, self.noise, self.note, self.const, self.cut_at = name, mats, noise, note, const, cut_at
        self.cv = cv if cv is not None else [C1] * len(mats)

    def frames(self):
        return [render(self.cv[i], M, self.noise, 1000 + i) for i, M in enumerate(self.mats)]


def seqs():
    out = []
    out.append(Seq("pan 9.3 px/f, noise 2.0", [trans(9.3 * t) for t in range(8)], note="constant pan"))
    out.append(Seq("pan 9.3 px/f, noise 5.0", [trans(9.3 * t) for t in range(8)], noise=5.0, note="constant pan, noisy"))
    out.append(Seq("pan 38.6 px/f", [trans(38.6 * t) for t in range(8)], note="fast constant pan"))
    out.append(Seq("pan accelerating 6 -> 20 px/f", [trans(6 * t + 1.0 * t * t) for t in range(8)], const=False, note="velocity changes every frame"))
    out.append(Seq("pan diagonal 7.1,-4.6 px/f", [trans(7.1 * t, -4.6 * t) for t in range(8)], note="constant diagonal pan"))
    zr = []
    for t in range(8):
        s = 1.012 ** t; a = np.deg2rad(0.35 * t)
        R = np.array([[np.cos(a), -np.sin(a)], [np.sin(a), np.cos(a)]]) / s
        c = np.array([1200, 700]) - R @ np.array([W / 2, H / 2])
        zr.append(np.hstack([R, c[:, None]]))
    out.append(Seq("zoom 1.2%/f + rot 0.35deg/f", zr, const=False, note="non-translational flow"))
    out.append(Seq("static, noise only", [trans(0.0)] * 8, noise=3.0, note="should be zero flow; jitter test"))
    return out


def blocks_gt(seq, i, gw, gh):
    return affine_flow_gt(seq.mats[i], seq.mats[i + 1], gw, gh)


def run_quality(seq, warm, preset="quality"):
    eng = N.NewEngine(preset, warm=warm)
    fr = seq.frames()
    prev_flow = None
    rows = []
    for i, f in enumerate(fr):
        eng.push(f)
        if i == 0:
            continue
        eng._estimate(eng.prev, eng.cur)
        gw, gh = eng.grids[0]
        fl = eng.gl.read_rgba32f(eng.final["fw"], gw, gh)
        flow = fl[:, :, :2]
        gt = blocks_gt(seq, i - 1, gw, gh)
        # ignore a margin where reflected borders / leaving content make the truth ambiguous
        m = np.zeros((gh, gw), bool); m[12:-12, 20:-20] = True
        epe = np.linalg.norm(flow - gt, axis=2)[m]
        cutv = float(eng.gl.read_rgba32f(eng.cut, 1, 1)[0, 0, 2])
        step = None if prev_flow is None else float(np.linalg.norm(flow - prev_flow, axis=2)[m].mean())
        rows.append(dict(i=i, warm=eng.warm_used, epe=float(epe.mean()), p95=float(np.percentile(epe, 95)),
                         bad=float((epe > 1.5).mean()), step=step, cut=cutv))
        prev_flow = flow
    return rows


def count(seq, warm, preset="quality"):
    eng = CF.CountingEngine(preset, warm=warm)
    fr = seq.frames()
    per_pair = []
    for i, f in enumerate(fr):
        eng.push(f)
        if i == 0:
            continue
        before = eng.fetches
        eng._estimate(eng.prev, eng.cur)
        per_pair.append((eng.warm_used, eng.fetches - before))
    return per_pair


if __name__ == "__main__":
    only = sys.argv[1] if len(sys.argv) > 1 else ""
    for seq in seqs():
        if only and only not in seq.name:
            continue
        t0 = time.time()
        res = {w: run_quality(seq, w) for w in (False, True)}
        cnt = {w: count(seq, w) for w in (False, True)}
        print(f"\n== {seq.name}  ({seq.note})   [{time.time() - t0:.0f}s]")
        for w in (False, True):
            r = [x for x in res[w] if (x["warm"] or not w)]
            # compare over the pairs where warm start was actually active (pairs 2..), same pairs for cold
            rr = res[w][1:]
            steps = [x["step"] for x in rr if x["step"] is not None]
            print(f"  warm={w!s:5}  EPE mean {np.mean([x['epe'] for x in rr]):.3f}px  p95 {np.mean([x['p95'] for x in rr]):.2f}px  "
                  f"blocks>1.5px {100 * np.mean([x['bad'] for x in rr]):.2f}%  frame-to-frame change {np.mean(steps):.3f}px  "
                  f"warm pairs {sum(x['warm'] for x in res[w])}/{len(res[w])}")
        c0 = np.mean([n for _, n in cnt[False][1:]]); c1 = np.mean([n for _, n in cnt[True][1:]])
        print(f"  fetches/pair (pairs 2..): cold {c0 / 1e6:.2f} M  warm {c1 / 1e6:.2f} M  -> {100 * (c1 / c0 - 1):+.1f}%")
