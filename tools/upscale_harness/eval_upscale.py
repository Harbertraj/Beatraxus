"""
Measures the video upscaler's real GLSL (read from the Kotlin sources) on CC0 / public-domain photos from
scikit-image, shrunk and JPEG compressed to stand in for low-resolution video.

Run from the repository root:  python3 tools/upscale_harness/eval_upscale.py [fsrcnnx_shader_folder]
The optional folder holds the passes of the live-action network, written by DumpShaders.kt (compile it together with
upscale/Anime4kShader.kt and run it with the .glsl file and the folder).
Needs numpy, pillow, scikit-image and an OpenGL ES 3 driver (Mesa is enough). Says nothing about speed on a phone.
"""
import io
import pathlib
import re
import sys

import numpy as np
from PIL import Image
from skimage import data
from skimage.metrics import peak_signal_noise_ratio as psnr, structural_similarity as ssim

ROOT = pathlib.Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools" / "fpsbooster_harness"))
import glrunner  # noqa: E402

SRC = (ROOT / "app/src/main/java/com/beatraxus/app/upscale/UpscaleShaders.kt").read_text()
HEADER = re.search(r'HEADER = """(.*?)"""', SRC, re.S).group(1)


def kotlin_shader(name):
    return HEADER + re.search(r'const val %s = HEADER \+ """(.*?)"""' % name, SRC, re.S).group(1)


# the app's passes are GLSL ES 1.00; give them a matching vertex shader
VERTEX_100 = """attribute float aDummy;
varying vec2 vTexSamplingCoords;
uniform vec4 uQuad;
void main() { gl_Position = vec4(0.0); }"""


def to_es3(fragment):
    body = fragment.replace("varying vec2 vTexSamplingCoords;", "in vec2 vUv;\nout vec4 oColor;\n#define vTexSamplingCoords vUv")
    return "#version 300 es\n" + body.replace("texture2D(", "texture(").replace("gl_FragColor", "oColor")


gl = glrunner.get_gl()


def run(fragment, inputs, w, h, floats=(), ints=()):
    out = gl.texture(w, h)
    program = gl.program(fragment).use()
    for unit, (name, tex) in enumerate(inputs.items()):
        program.tex(unit, name, tex)
    for name, value in floats:
        (program.f2(name, *value) if isinstance(value, tuple) else program.f1(name, value))
    for name, value in ints:
        program.i1(name, value)
    gl.bind_target(out, w, h)
    gl.draw()
    return out


def upload(img):
    tex = gl.texture(img.shape[1], img.shape[0])
    gl.upload_rgba8(tex, img)
    return tex


def fsr(low, size, amount, sharp):
    """Clean-up, EASU, RCAS: the same three passes as the app's Clean upscale."""
    h, w = low.shape[:2]
    W, H = size
    source = upload(low)
    if amount > 0:
        source = run(to_es3(kotlin_shader("CLEANUP")), {"uTexSampler": source}, w, h,
                     floats=[("uInSize", (w, h)), ("uAmount", amount)])
    big = run(to_es3(kotlin_shader("EASU")), {"uTexSampler": source}, W, H, floats=[("uInSize", (w, h))], ints=[("uMode", 1)])
    return finish(big, W, H, sharp)


def finish(big, W, H, sharp):
    out = run(to_es3(kotlin_shader("RCAS")), {"uTexSampler": big}, W, H,
              floats=[("uInSize", (W, H)), ("uSharp", sharp), ("uGamma", 1.0)])
    return gl.read_rgba8(out, W, H)[..., :3]


def luma(img):
    return img.astype(np.float64) @ [0.299, 0.587, 0.114]


def score(truth, out):
    return psnr(luma(truth), luma(out), data_range=255), ssim(luma(truth), luma(out), data_range=255)


def samples(quality=80):
    for name in ("astronaut", "coffee", "chelsea", "rocket"):
        truth = getattr(data, name)()
        truth = truth[: truth.shape[0] // 4 * 4, : truth.shape[1] // 4 * 4]
        h, w = truth.shape[:2]
        small = Image.fromarray(truth).resize((w // 2, h // 2), Image.BICUBIC)
        buf = io.BytesIO()
        small.save(buf, "JPEG", quality=quality)
        yield name, truth, np.asarray(Image.open(buf).convert("RGB"))


def report(methods, quality=80):
    totals = {k: np.zeros(3) for k in methods}
    count = 0
    for _, truth, low in samples(quality):
        size = (truth.shape[1], truth.shape[0])
        plain = np.asarray(Image.fromarray(low).resize(size, Image.BILINEAR))
        count += 1
        for key, method in methods.items():
            out = plain if method is None else method(low, size)
            change = np.abs(out.astype(float) - plain.astype(float)).mean()
            totals[key] += (*score(truth, out), change)
    print(f"--- JPEG quality {quality}")
    print(f"{'method':34s} PSNR dB   SSIM   mean change from plain (0..255)")
    for key, total in totals.items():
        p, s, c = total / count
        print(f"{key:34s} {p:6.2f}  {s:.4f}  {c:5.2f}")


BASE_METHODS = {"plain screen scaling (upscaler off)": None}
for amount, sharp in ((1.0, 0.5), (0.7, 0.5), (0.4, 0.5), (0.0, 0.5), (0.0, 0.8), (0.4, 0.8), (0.0, 1.0), (0.7, 0.8)):
    BASE_METHODS[f"FSR clean={amount} sharp={sharp}"] = lambda low, size, a=amount, s=sharp: fsr(low, size, a, s)

def network(low, folder):
    """Runs the passes the app's own parser produced from an mpv shader, on the luma, and returns the 2x RGB picture."""
    h, w = low.shape[:2]
    source = upload(low)
    pictures = {"LUMA": (run(to_es3(kotlin_shader("LUMA")), {"uTexSampler": source}, w, h), w, h)}
    for path in sorted(pathlib.Path(folder).glob("*.frag")):
        _, save, size_of, scale, binds = path.stem.split("_", 4)
        _, bw, bh = pictures[size_of]
        W, H = bw * int(scale), bh * int(scale)
        out = gl.texture(W, H, glrunner.GL_RGBA16F if save != "LUMA" else glrunner.GL_RGBA8)
        program = gl.program(path.read_text()).use()
        for unit, name in enumerate(binds.split("-")):
            program.tex(unit, name, pictures[name][0])
        gl.bind_target(out, W, H)
        gl.draw()
        pictures[save] = (out, W, H)
    tex, W, H = pictures["LUMA"]
    merged = run(to_es3(kotlin_shader("MERGE")), {"uTexSampler": source, "uLuma": tex}, W, H)
    return merged, W, H


def live(low, size, sharp, folder):
    h, w = low.shape[:2]
    # the app halves the clean-up in front of a network
    t = run(to_es3(kotlin_shader("CLEANUP")), {"uTexSampler": upload(low)}, w, h,
            floats=[("uInSize", (w, h)), ("uAmount", 0.25)])
    tex, W, H = network(gl.read_rgba8(t, w, h)[..., :3], folder)
    return finish(tex, W, H, sharp)


if __name__ == "__main__":
    methods = dict(BASE_METHODS)
    if len(sys.argv) > 1:  # folder written by DumpShaders.kt from the FSRCNNX file
        for sharp in (0.0, 0.2, 0.5):
            methods[f"FSRCNNX sharp={sharp}"] = lambda low, size, s=sharp: live(low, size, s, sys.argv[1])
    for q in (90, 60, 35):
        report(methods, q)
