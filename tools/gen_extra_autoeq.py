#!/usr/bin/env python3
"""Generates app/src/main/assets/autoeq_extra_profiles.json.

The bundled AutoEq list (autoeq_profiles.json) has no measurements for many popular budget earphones (boAt, Noise,
Boult, pTron, most Oppo / realme / Redmi / OnePlus models). This file adds ESTIMATED correction curves for them.

They are NOT lab measurements. Each product line is mapped to a tuning "family" that describes how that line
typically sounds (e.g. boAt Rockerz / Airdopes: heavy 60-120 Hz bass, recessed upper mids, peaky 6-8 kHz). The
correction is the inverse of that character, scaled per model. Every name carries an " (est.)" suffix so the app
and the user can tell them from real AutoEq measurements. Replace an entry with a real measurement whenever one exists.

Run:  python3 tools/gen_extra_autoeq.py
"""
import json
import os

OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "autoeq_extra_profiles.json")

# family -> list of (freq Hz, gain dB, Q, type)   type: "" peaking, "LS" low shelf, "HS" high shelf
FAMILIES = {
    # Bass-heavy V-shaped in-ears (boAt Airdopes / neckbands, pTron, Boult, Noise, budget TWS)
    "bass_v_iem": [(100, -4.5, 0.7, "LS"), (250, -1.0, 1.0, ""), (2500, 2.0, 1.0, ""), (6500, -2.5, 2.0, ""), (10000, 1.5, 0.7, "HS")],
    # Bass-heavy wired in-ears (boAt BassHeads)
    "bass_v_wired": [(100, -3.5, 0.7, "LS"), (300, -0.8, 1.0, ""), (3000, 2.0, 1.0, ""), (7000, -2.0, 2.0, "")],
    # Warm, fairly balanced TWS (Oppo Enco, realme Buds, Redmi, OnePlus Nord Buds)
    "warm_tws": [(90, -2.0, 0.7, "LS"), (3000, 1.2, 1.0, ""), (7000, -1.5, 2.0, "")],
    # Bass-heavy on-ear / over-ear Bluetooth headphones (boAt Rockerz 4xx/5xx, Bassheads 900)
    "bass_v_over": [(80, -4.0, 0.7, "LS"), (300, -1.0, 1.0, ""), (3000, 2.5, 1.0, ""), (6000, -2.0, 2.0, "")],
    # Bass-forward neckbands (Redmi SonicBass, OnePlus Bullets Wireless, Mi neckband, boAt Rockerz 2xx/3xx)
    "bass_neckband": [(100, -3.8, 0.7, "LS"), (250, -0.8, 1.0, ""), (2800, 1.8, 1.0, ""), (6500, -2.0, 2.0, "")],
}

# (name, family, scale, category)   scale multiplies every gain: 1.0 = typical for the family
IEM, OVER = "in-ear", "over-ear"
MODELS = [
    # boAt TWS
    *[(f"boAt Airdopes {n}", "bass_v_iem", s, IEM) for n, s in
      [("121", 1.0), ("131", 1.0), ("141", 1.0), ("161", 0.95), ("181", 0.95), ("201", 0.95),
       ("311", 0.9), ("381", 0.95), ("441", 1.0), ("451", 0.95)]],
    ("boAt Nirvana Ion", "warm_tws", 1.0, IEM),
    # boAt neckbands
    *[(f"boAt Rockerz {n}", "bass_neckband", s, IEM) for n, s in
      [("235 V2", 1.0), ("255", 1.0), ("255 Pro+", 0.9), ("255 Max", 0.9), ("330", 1.0), ("333", 0.95),
       ("335", 0.95), ("360", 0.95), ("330 ANC", 0.95), ("333 ANC", 0.95), ("333 Pro", 0.95)]],
    # boAt headphones (on/over-ear)
    *[(f"boAt Rockerz {n}", "bass_v_over", s, OVER) for n, s in
      [("370", 1.0), ("400", 1.0), ("410", 1.0), ("450", 1.0), ("450 Pro", 0.9), ("510", 0.95), ("550", 0.95), ("558", 0.9)]],
    ("boAt BassHeads 900", "bass_v_over", 1.0, OVER),
    # boAt wired
    *[(f"boAt BassHeads {n}", "bass_v_wired", 1.0, IEM) for n in ["100", "102", "103", "110", "225", "242"]],
    # Oppo
    *[(f"OPPO Enco {n}", "warm_tws", s, IEM) for n, s in
      [("Buds", 1.0), ("Buds2", 1.0), ("Air", 0.9), ("Air2", 0.9), ("Air2 Pro", 0.9), ("Air3", 0.9), ("Air3 Pro", 0.9),
       ("Free", 0.9), ("Free2", 0.9)]],
    *[(f"OPPO Enco {n}", "warm_tws", 1.0, IEM) for n in ["W31", "W51"]],
    *[(f"OPPO Enco {n}", "bass_neckband", 0.8, IEM) for n in ["M31", "M32"]],
    # realme
    *[(f"realme Buds {n}", "warm_tws", s, IEM) for n, s in
      [("Air 3", 1.0), ("Air 5", 0.9), ("T100", 1.0), ("T110", 1.0), ("T300", 0.9), ("Q2", 1.0), ("Q2s", 1.0)]],
    *[(f"realme Buds Wireless {n}", "bass_neckband", 0.9, IEM) for n in ["2", "2 Neo", "3"]],
    # Xiaomi / Redmi
    *[(f"Redmi Buds {n}", "warm_tws", 1.0, IEM) for n in ["3 Lite", "4 Active", "4 Lite", "4 Pro", "5", "5C"]],
    ("Redmi Earbuds 2C", "warm_tws", 1.1, IEM),
    ("Redmi Earbuds S", "warm_tws", 1.1, IEM),
    ("Redmi SonicBass Wireless", "bass_neckband", 1.0, IEM),
    ("Mi Neckband Bluetooth Earphones Pro", "bass_neckband", 0.9, IEM),
    # OnePlus
    *[(f"OnePlus Bullets Wireless {n}", "bass_neckband", s, IEM) for n, s in
      [("Z", 1.0), ("Z2", 0.9), ("Z2 ANC", 0.9)]],
    *[(f"OnePlus Nord Buds{n}", "warm_tws", 1.0, IEM) for n in ["", " 2", " 2r", " 3"]],
    ("OnePlus Buds N", "warm_tws", 1.0, IEM),
    # Noise
    *[(f"Noise Buds {n}", "bass_v_iem", 0.9, IEM) for n in ["VS102", "VS103", "VS104", "N1"]],
    ("Noise Air Buds", "bass_v_iem", 1.0, IEM),
    ("Noise Air Buds Pro", "bass_v_iem", 0.9, IEM),
    ("Noise Master Buds", "warm_tws", 1.0, IEM),
    ("Noise Pop Buds", "bass_v_iem", 1.0, IEM),
    # Boult
    ("Boult Audio Z40", "bass_v_iem", 0.9, IEM),
    ("Boult Audio W20", "bass_v_iem", 1.0, IEM),
    ("Boult Audio ProBass Curve", "bass_neckband", 1.0, IEM),
    # pTron
    ("pTron Bassbuds Duo", "bass_v_iem", 1.0, IEM),
    ("pTron Tangent Duo", "bass_neckband", 1.0, IEM),
    ("pTron Tangent Sport", "bass_neckband", 1.0, IEM),
]


def build():
    seen = set()
    out = []
    for name, family, scale, cat in MODELS:
        full = f"{name} (est.)"
        key = full.lower()
        if key in seen:
            raise SystemExit(f"duplicate model: {full}")
        seen.add(key)
        bands = []
        for freq, gain, q, typ in FAMILIES[family]:
            b = {"freq": freq, "gain": round(gain * scale, 1), "q": q}
            if typ:
                b["type"] = typ
            bands.append(b)
        preamp = -round(max([0.0] + [b["gain"] for b in bands]), 1)
        out.append({"name": full, "preampDb": preamp, "cat": cat, "bands": bands})
    return out


if __name__ == "__main__":
    data = build()
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump(data, f, separators=(",", ":"), ensure_ascii=False)
    print(f"wrote {len(data)} profiles to {os.path.normpath(OUT)}")
