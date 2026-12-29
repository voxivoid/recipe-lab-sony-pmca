#!/usr/bin/env python3
"""Measures what the camera's 3D LUT works on: which Y/Cb/Cr its grid stands for, and what one step of a delta does.

The colour mixer (LutMix.java) takes the grid as BT.601 Y/Cb/Cr at gain 1. This checks it on a camera, without trusting
the chart, the screen or the lens: every number compares photos of the same patches under different tables.

  lut-chart.py chart <out.png>       the patch chart, to show full screen
  lut-chart.py tables <dir>          the tables to load, one per photo, and stock.bin
  lut-chart.py measure --corners x,y,x,y,x,y,x,y <photo.jpg> ...
                                     the photos in the order `tables` prints; the corners are the centres of the chart's
                                     four white squares in the photo's pixels: top left, top right, bottom right, bottom left

How it reads the grid: a table whose dY is a straight line in Cb (24 at the end of the axis) brightens a patch by an
amount that says which Cb the LUT looked it up at. dY = 24 everywhere gives the scale, patch by patch, so a tone curve
after the LUT cancels out. A straight line comes through linear interpolation unchanged, whatever its kind. The last
photo's table turns every hue and nothing is fitted to it: it says whether the answer predicts a real look.

Needs Pillow (python3 -m pip install pillow). Camera steps and results: docs/A6000_3D_LUT.md, "The colour model".
"""
import math
import os
import re
import sys

STEP = 24                       # the size of every test delta: large next to the noise, small enough not to clip a patch
PLANE = 405
COLS, ROWS = 9, 6
W, H, MARGIN, MARK = 1920, 1080, 120, 40


def turned(y, cb, cr):
    """every hue turned by 25 degrees, as far as a delta reaches"""
    a = math.radians(25)
    new = cb * math.cos(a) - cr * math.sin(a), cb * math.sin(a) + cr * math.cos(a)
    return (0,) + tuple(max(-64, min(63, round(n - o))) for n, o in zip(new, (cb, cr)))


def node_table(f):
    """1215 int8 bytes, planes dY dCb dCr, node = y*81 + cb*9 + cr"""
    planes = ([], [], [])
    for y in range(5):
        for i in range(9):
            for j in range(9):
                for plane, v in zip(planes, f(64 * y, 32 * i - 128, 32 * j - 128)):
                    assert v == int(v) and -64 <= v <= 63
                    plane.append(int(v))
    return bytes(v & 255 for plane in planes for v in plane)


TABLES = [
    ("zero", lambda y, cb, cr: (0, 0, 0)),
    ("y-flat", lambda y, cb, cr: (STEP, 0, 0)),
    ("y-ramp", lambda y, cb, cr: ((y - 128) * STEP / 128, 0, 0)),
    ("cb-ramp", lambda y, cb, cr: (cb * STEP / 128, 0, 0)),
    ("cr-ramp", lambda y, cb, cr: (cr * STEP / 128, 0, 0)),
    ("cb-flat", lambda y, cb, cr: (0, STEP, 0)),
    ("cr-flat", lambda y, cb, cr: (0, 0, STEP)),
]
SHOTS = [name for name, _ in TABLES] + ["zero-again", "turned"]


def patches():
    """row by row, sRGB: a grey column, then eight hues at three saturations and two brightnesses"""
    out = []
    for row in range(ROWS):
        out.append((60 + 26 * row,) * 3)
        sat, val = (0.3, 0.6, 0.95)[row % 3], (0.55, 0.8)[row // 3]
        for h in range(COLS - 1):
            # half a step round in every other row: sixteen hues in all
            hue = (h + 0.5 * (row % 2)) * 6 / (COLS - 1)
            rgb = [val * (1 - sat * max(0, min(1, min((hue + n) % 6, 4 - (hue + n) % 6)))) for n in (5, 3, 1)]
            out.append(tuple(round(255 * v) for v in rgb))
    return out


def centre(n):
    """a patch's centre on the chart"""
    cw, ch = (W - 2 * MARGIN) / COLS, (H - 2 * MARGIN) / ROWS
    return MARGIN + (n % COLS + 0.5) * cw, MARGIN + (n // COLS + 0.5) * ch, cw, ch


MARKS = [(60, 60), (W - 60, 60), (W - 60, H - 60), (60, H - 60)]


def pillow():
    try:
        from PIL import Image, ImageDraw, ImageStat
    except ImportError as exc:
        raise SystemExit("Pillow is required: python3 -m pip install pillow") from exc
    return Image, ImageDraw, ImageStat


def cmd_chart(path):
    Image, ImageDraw, _ = pillow()
    im = Image.new("RGB", (W, H), (70, 70, 70))
    d = ImageDraw.Draw(im)
    for x, y in MARKS:
        d.rectangle((x - MARK // 2, y - MARK // 2, x + MARK // 2, y + MARK // 2), fill=(255, 255, 255))
    for n, rgb in enumerate(patches()):
        x, y, cw, ch = centre(n)
        d.rectangle((x - cw * 0.45, y - ch * 0.45, x + cw * 0.45, y + ch * 0.45), fill=rgb)
    im.save(path)


def stock_table():
    """the camera's own table, as the root helper carries it"""
    src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "../jni/rlisp/lutstock.h")).read()
    src = re.sub(r"/\*.*?\*/", "", src, flags=re.S)
    body = re.search(r"LUT_ILCE\s*\[[^\]]*\]\s*=\s*\{(.*?)\}", src, re.S)
    if not body:
        raise SystemExit("no LUT_ILCE table in jni/rlisp/lutstock.h")
    vals = [int(v, 0) for v in re.findall(r"-?(?:0x[0-9a-fA-F]+|\d+)", body.group(1))]
    if len(vals) != 3 * PLANE:
        raise SystemExit("LUT_ILCE holds %d values, not %d" % (len(vals), 3 * PLANE))
    return bytes(v & 255 for v in vals)


def cmd_tables(out):
    os.makedirs(out, exist_ok=True)
    for name, f in TABLES:
        open(os.path.join(out, name + ".bin"), "wb").write(node_table(f))
    open(os.path.join(out, "turned.bin"), "wb").write(node_table(turned))
    open(os.path.join(out, "stock.bin"), "wb").write(stock_table())
    print("One photo per table, in this order:")
    for n, name in enumerate(SHOTS, 1):
        print("  %d. %s.bin" % (n, name.replace("-again", "")))
    print("Then load stock.bin: the camera saves whatever table is loaded when it powers off.")


# ---- least squares and the photo's geometry, small enough not to need numpy ----

def solve(a, b):
    n = len(b)
    m = [list(row) + [v] for row, v in zip(a, b)]
    for c in range(n):
        p = max(range(c, n), key=lambda r: abs(m[r][c]))
        if abs(m[p][c]) < 1e-9:
            raise SystemExit("the numbers do not settle an answer: check the corners and the photos' order")
        m[c], m[p] = m[p], m[c]
        for r in range(n):
            if r != c:
                k = m[r][c] / m[c][c]
                m[r] = [u - k * v for u, v in zip(m[r], m[c])]
    return [m[i][n] / m[i][i] for i in range(n)]


def lsq(rows, ys):
    n = len(rows[0])
    return solve([[sum(r[i] * r[j] for r in rows) for j in range(n)] for i in range(n)],
                 [sum(r[i] * y for r, y in zip(rows, ys)) for i in range(n)])


def homography(corners):
    a, b = [], []
    for (x, y), (u, v) in zip(MARKS, corners):
        a += [[x, y, 1, 0, 0, 0, -u * x, -u * y], [0, 0, 0, x, y, 1, -v * x, -v * y]]
        b += [u, v]
    h = solve(a, b) + [1]

    def at(x, y):
        w = h[6] * x + h[7] * y + h[8]
        return (h[0] * x + h[1] * y + h[2]) / w, (h[3] * x + h[4] * y + h[5]) / w
    return at


def read_photo(path, at):
    """every patch's mean (Y, Cb, Cr), Cb and Cr around 0, as the JPEG stores them"""
    Image, _, ImageStat = pillow()
    im = Image.open(path)
    im.draft("YCbCr", im.size)  # the stored values: going through RGB would clip saturated patches
    im.load()
    if im.mode != "YCbCr":
        raise SystemExit("%s is not a colour JPEG" % path)
    out = []
    for n in range(COLS * ROWS):
        x, y, cw, ch = centre(n)
        pts = [at(x + sx * cw * 0.25, y + sy * ch * 0.25) for sx in (-1, 1) for sy in (-1, 1)]
        box = [round(f(p[k] for p in pts)) for f in (min, max) for k in (0, 1)]
        if box[0] < 0 or box[1] < 0 or box[2] > im.width or box[3] > im.height:
            raise SystemExit("patch %d is outside %s: check the corners" % (n, path))
        m = ImageStat.Stat(im.crop(box)).mean
        out.append((m[0], m[1] - 128, m[2] - 128))
    return out


# ---- the models ----

def to_709(p):
    """a BT.601 colour (what a JPEG stores) as BT.709 Y/Cb/Cr"""
    y, cb, cr = p
    r, b = y + 1.402 * cr, y + 1.772 * cb
    g = (y - 0.299 * r - 0.114 * b) / 0.587
    y7 = 0.2126 * r + 0.7152 * g + 0.0722 * b
    return y7, (b - y7) / 1.8556, (r - y7) / 1.5748


def rms(vals):
    vals = list(vals)
    return math.sqrt(sum(v * v for v in vals) / len(vals))


def off(got, want):
    return rms(g[k] - w[k] for g, w in zip(got, want) for k in (1, 2))


def scaled(colours, g, p=1.0):
    """chroma times g, bent by the power p around chroma 64"""
    out = []
    for y, cb, cr in colours:
        c = math.hypot(cb, cr)
        k = g * (c / 64) ** (p - 1) if c > 1e-6 else g
        out.append((y, cb * k, cr * k))
    return out


def fit_gain(colours, want):
    num = sum(c[k] * w[k] for c, w in zip(colours, want) for k in (1, 2))
    return num / sum(c[k] ** 2 for c in colours for k in (1, 2))


def fit_power(colours, want):
    best = None
    for n in range(50, 151):
        p = n / 100
        bent = scaled(colours, 1, p)
        g = fit_gain(bent, want)
        e = off(scaled(colours, g, p), want)
        if best is None or e < best[0]:
            best = (e, g, p)
    return best


def lookup(table, p):
    """the table at a colour, trilinear"""
    pos = [(p[0] / 64, 4), ((p[1] + 128) / 32, 8), ((p[2] + 128) / 32, 8)]
    cell = []
    for v, top in pos:
        v = max(0, min(top, v))
        i = min(int(v), top - 1)
        cell.append((i, v - i))
    out = [0.0] * 3
    for corner in range(8):
        w, idx = 1.0, []
        for k, (i, f) in enumerate(cell):
            bit = corner >> k & 1
            w *= f if bit else 1 - f
            idx.append(i + bit)
        n = idx[0] * 81 + idx[1] * 9 + idx[2]
        for plane in range(3):
            v = table[plane * PLANE + n]
            out[plane] += w * (v - 256 if v > 127 else v)
    return out


def cmd_measure(args):
    corners = None
    photos = []
    it = iter(args)
    for a in it:
        if a == "--corners":
            v = [float(x) for x in next(it).split(",")]
            if len(v) != 8:
                raise SystemExit("--corners takes eight numbers")
            corners = list(zip(v[::2], v[1::2]))
        else:
            photos.append(a)
    if corners is None or len(photos) != len(SHOTS):
        raise SystemExit("measure needs --corners and %d photos, in this order: %s" % (len(SHOTS), ", ".join(SHOTS)))
    at = homography(corners)
    shot = {name: read_photo(p, at) for name, p in zip(SHOTS, photos)}

    # the light drifted between the first photo and the last: half of it is in every comparison
    noise = rms(a[k] - b[k] for a, b in zip(shot["zero"], shot["zero-again"]) for k in range(3))
    zero = [tuple((u + v) / 2 for u, v in zip(a, b)) for a, b in zip(shot["zero"], shot["zero-again"])]
    print("drift between the two zero photos: %.2f (of 255)%s" % (noise, "" if noise < 1 else "  TOO MUCH, shoot again"))

    def change(name, n, k):
        return shot[name][n][k] - zero[n][k]

    used, grid, dropped = [], [], 0
    for n in range(COLS * ROWS):
        flat = change("y-flat", n, 0)
        if flat < STEP / 3 or zero[n][0] + STEP * 1.5 > 250 or zero[n][0] < STEP * 1.5:
            dropped += 1
            continue
        used.append(n)
        grid.append((128 + 128 * change("y-ramp", n, 0) / flat, 128 * change("cb-ramp", n, 0) / flat,
                     128 * change("cr-ramp", n, 0) / flat))
    print("patches used: %d, too dark, too bright or unmoved: %d" % (len(used), dropped))
    if len(used) < COLS * ROWS // 2:
        raise SystemExit("too few patches: check the exposure, the corners and that every table was loaded")
    seen = [zero[n] for n in used]
    chroma = [math.hypot(c[1], c[2]) for c in seen]
    print("chroma of the patches in the photo: up to %.0f" % max(chroma))

    print("\nWhere the LUT looks a colour up, against the JPEG (rms error in Cb/Cr units;")
    # a photo's own noise is drift/sqrt(2), a change's is that times sqrt(1.5), and the ramps stretch it by 128/STEP
    print("the noise alone gives about %.1f, so a model near that fits):" % (noise * math.sqrt(0.75) * 128 / STEP))
    for label, colours in (("BT.601", seen), ("BT.709", [to_709(c) for c in seen])):
        g = fit_gain(colours, grid)
        e, pg, p = fit_power(colours, grid)
        print("  %s, gain 1           %6.2f" % (label, off(colours, grid)))
        print("  %s, gain %.3f       %6.2f" % (label, g, off(scaled(colours, g), grid)))
        print("  %s, %.3f, power %.2f %6.2f" % (label, pg, p, e))
    rows = [list(c) + [1] for c in seen]
    fits = [lsq(rows, [g[k] for g in grid]) for k in range(3)]
    free = [tuple(sum(m * v for m, v in zip(f, r)) for f in fits) for r in rows]
    print("  any 3x3 matrix          %6.2f" % off(free, grid))
    print("  that matrix (rows Y Cb Cr of the grid; columns Y Cb Cr of the JPEG, offset):")
    for f in fits:
        print("    " + " ".join("%8.3f" % v for v in f))

    print("\nWhat a delta of %d does to the JPEG, per unit (BT.601 at gain 1 is 1 on its own channel, 0 elsewhere):" % STEP)
    jac = []
    for name in ("y-flat", "cb-flat", "cr-flat"):
        vals = [[change(name, n, k) / STEP for n in used] for k in range(3)]
        mean = [sum(v) / len(v) for v in vals]
        jac.append(mean)
        spread = [rms(u - m for u in v) for v, m in zip(vals, mean)]
        print("  %-8s Y %6.3f Cb %6.3f Cr %6.3f   varies by %.3f %.3f %.3f" % tuple([name[:2]] + mean + spread))

    miss, moved = [], []
    table = node_table(turned)
    for n, g in zip(used, grid):
        d = lookup(table, g)
        for k in range(3):
            got = change("turned", n, k)
            moved.append(got)
            miss.append(got - sum(d[c] * jac[c][k] for c in range(3)))
    print("\nCheck: the turned hues move the patches by %.2f; the numbers above leave %.2f unexplained"
          % (rms(moved), rms(miss)))


def main():
    a = sys.argv[1:]
    if len(a) == 2 and a[0] == "chart":
        cmd_chart(a[1])
    elif len(a) == 2 and a[0] == "tables":
        cmd_tables(a[1])
    elif a and a[0] == "measure":
        cmd_measure(a[1:])
    else:
        raise SystemExit(__doc__)


if __name__ == "__main__":
    main()
