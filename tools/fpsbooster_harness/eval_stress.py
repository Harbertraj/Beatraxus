#!/usr/bin/env python3
"""
Fast / complex motion benchmark with exact ground truth: fast camera motion plus 3-7 independent movers
(occlusion everywhere), rendered from HELD-OUT photos only (never used by ai/gen_data.py).

    python3 eval_stress.py                       # hand-tuned, AI
    python3 eval_stress.py --weights other.glsl  # AI with other weights
"""
from __future__ import annotations

import argparse
import sys
from pathlib import Path

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
sys.path.insert(0, str(HERE / "ai"))
import gen_data as G  # noqa: E402
import metrics as M  # noqa: E402
import new_engine as N  # noqa: E402

G.TRAIN_IMAGES = ["building.jpg", "fruits.jpg", "butterfly.jpg"]
G.STRESS = True


def run(engines: dict, n: int = 24, w: int = 960, h: int = 540, phases=(0.4, 0.6)) -> dict:
    res = {k: [] for k in engines}
    for i in range(n):
        rng = np.random.default_rng(1000 + i)
        sc = G.RandomScene(rng, w, h)
        a, b = sc.render(0.0, 1), sc.render(1.0, 2)
        gts = [sc.render(t, 3 + j) for j, t in enumerate(phases)]
        for k, e in engines.items():
            e.reset()
            e.push(a)
            e.push(b)
            for t, gt in zip(phases, gts):
                o = e.interpolate(t)
                res[k].append((M.psnr(o, gt), M.edge_psnr(o, gt, a, b), M.tear(o, gt)))
    return {k: np.mean(np.array(v), axis=0) for k, v in res.items()}


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--weights", default="", help="extra ai_fusion.glsl to compare")
    ap.add_argument("--n", type=int, default=24)
    args = ap.parse_args()
    engines = {"hand-tuned": N.NewEngine("balanced"), "AI": N.NewEngine("balanced", ai=True)}
    if args.weights:
        engines["AI (new)"] = N.NewEngine("balanced", ai=True, weights=Path(args.weights).read_text())
    for k, (p, ep, tr) in run(engines, args.n).items():
        print(f"{k:12s} PSNR {p:6.2f} dB   edge {ep:6.2f} dB   tear {tr:.3f}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
