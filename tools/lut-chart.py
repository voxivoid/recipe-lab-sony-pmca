#!/usr/bin/env python3
"""Measures what the camera's 3D LUT works on: which Y/Cb/Cr its grid stands for, and what one step of a delta does.

LutModel.java holds the answer the A6000 gave: Y as it stands, chroma through a curve after the LUT. This measures it on a
camera, without trusting the chart, the screen or the lens: every number compares photos of the same patches under
different tables.

  lut-chart.py chart <out.png>       the patch chart, to show full screen
  lut-chart.py tables <dir>          the tables to load, one per photo, and stock.bin
  lut-chart.py measure <card or folder> [--preview <out.jpg>]
                                     the photos the app took (hold MENU, Developer tools, Colour chart shots): it reads
                                     their names from RECIPLAB/CHART.TXT, on the card or in a folder the file and the
                                     photos were copied to
  lut-chart.py measure <photo.jpg> ...
                                     nine photos taken by hand, in the order `tables` prints
  lut-chart.py hashes                the tables' SHA-256, for the app's test (test/fixtures/lut-chart-tables.txt)

`measure` finds the chart in the first photo by its four white squares, and refuses when the patches do not lie where they
should. --corners x,y,x,y,x,y,x,y gives the squares' centres instead, in the photo's pixels: top left, top right, bottom
right, bottom left. --preview draws where it looked. --force measures although a check failed.

How it reads the grid: a table whose dY is a straight line in Cb (24 at the end of the axis) brightens a patch by an
amount that says which Cb the LUT looked it up at. dY = 24 everywhere gives the scale, patch by patch, so a tone curve
after the LUT cancels out. A straight line comes through linear interpolation unchanged, whatever its kind. The last
photo's table turns every hue and nothing is fitted to it: it says whether the answer predicts a real look.

The curve comes from the cb-flat and cr-flat photos: a delta of 24 moves the JPEG's chroma by the curve's rise over 24, at
every chroma a patch has. The grid's own scale comes from the ramps, once the curve is known.

Needs Pillow (python3 -m pip install pillow). Camera steps and results: docs/A6000_3D_LUT.md, "The colour model".
"""
import hashlib
import itertools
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


def shot_table(name):
    return node_table(turned if name == "turned" else dict(TABLES)[name.replace("-again", "")])


def tables_id():
    """FNV-1a over the nine tables: CHART.TXT carries the app's"""
    h = 2166136261
    for name in SHOTS:
        for b in shot_table(name):
            h = (h ^ b) * 16777619 & 0xffffffff
    return "%08x" % h


def cmd_hashes():
    print("# tools/lut-chart.py hashes: the nine tables in shot order, SHA-256, then the FNV-1a over all of them")
    for name in SHOTS:
        print(name, hashlib.sha256(shot_table(name)).hexdigest())
    print("tables", tables_id())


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


def curve(v, p):
    """a chroma after the LUT, in the units a delta has, to the JPEG's"""
    a = abs(v)
    return v * (p[0] + a * (p[1] / 100 + a * p[2] / 1e4))


def uncurve(v, p):
    """the inverse, by halving: true for any rising curve"""
    lo, hi = 0.0, 2000.0
    for _ in range(50):
        mid = (lo + hi) / 2
        lo, hi = (mid, hi) if curve(mid, p) < abs(v) else (lo, mid)
    return math.copysign(lo, v)


def clipped(p):
    """whether a JPEG colour lies at an edge of RGB, where the camera cuts off what a table does"""
    y, cb, cr = p
    rgb = (y + 1.402 * cr, y - 0.344 * cb - 0.714 * cr, y + 1.772 * cb)
    return max(rgb) > 250 or min(rgb) < 5


def fit_curve(pairs):
    """the curve under which a delta of STEP takes each first chroma to its second: (rms error, p), Gauss-Newton"""
    def errors(p):
        return [curve(uncurve(a, p) + STEP, p) - b for a, b in pairs]
    p = [0.4, 0.05, 0.05]
    best = rms(errors(p))
    damp = 1e-3
    for _ in range(60):
        e = errors(p)
        cols = []
        for i in range(3):
            q = list(p)
            q[i] += 1e-4
            cols.append([(u - v) / 1e-4 for u, v in zip(errors(q), e)])
        a = [[sum(x * y for x, y in zip(cols[i], cols[j])) * (1 + damp if i == j else 1) for j in range(3)] for i in range(3)]
        q = [v - d for v, d in zip(p, solve(a, [sum(x * y for x, y in zip(c, e)) for c in cols]))]
        # rising everywhere a chroma can be
        r = rms(errors(q)) if q[0] > 0.01 and all(q[0] + 2 * v * q[1] / 100 + 3 * v * v * q[2] / 1e4 > 0 for v in range(0, 400, 10)) else 1e9
        if r < best:
            done = best - r < 1e-6
            p, best, damp = q, r, damp / 5
            if done:
                break
        else:
            damp *= 8
            if damp > 1e9:
                break
    return best, p


# ---- finding the chart ----

def pearson(a, b):
    ma, mb = sum(a) / len(a), sum(b) / len(b)
    va, vb = sum((x - ma) ** 2 for x in a), sum((y - mb) ** 2 for y in b)
    return sum((x - ma) * (y - mb) for x, y in zip(a, b)) / math.sqrt(va * vb) if va > 1e-9 and vb > 1e-9 else 0.0


def expected():
    """every patch's BT.601 (Y, Cb, Cr) as the chart file has it"""
    out = []
    for r, g, b in patches():
        y = 0.299 * r + 0.587 * g + 0.114 * b
        out.append((y, (b - y) / 1.772, (r - y) / 1.402))
    return out


def small_photo(path, width=1500):
    """the photo as stored (Y, Cb, Cr), at least {width} wide unless it is smaller, and how many photo pixels one of its pixels is"""
    Image, _, _ = pillow()
    im = Image.open(path)
    full = im.width
    im.draft("YCbCr", (width, width * im.height // im.width))
    im.load()
    if im.mode != "YCbCr":
        raise SystemExit("%s is not a colour JPEG" % path)
    return im, full / im.width


def layout_problem(im, scale, corners):
    """why the patches are not where these corners (photo pixels) say, or None; and how well they agree (higher is better)"""
    _, _, ImageStat = pillow()
    try:
        at = homography([(x / scale, y / scale) for x, y in corners])
    except SystemExit:
        return "the corners are no rectangle", -1
    got, rough = [], 0
    for n in range(COLS * ROWS):
        x, y, cw, ch = centre(n)
        try:
            pts = [at(x + sx * cw * 0.25, y + sy * ch * 0.25) for sx in (-1, 1) for sy in (-1, 1)]
        except ZeroDivisionError:
            return "the corners are no rectangle", -1
        box = [round(f(p[k] for p in pts)) for f in (min, max) for k in (0, 1)]
        if box[0] < 0 or box[1] < 0 or box[2] > im.width or box[3] > im.height or box[2] <= box[0] or box[3] <= box[1]:
            return "patch %d is outside the photo" % n, -1
        st = ImageStat.Stat(im.crop(box))
        got.append((st.mean[0], st.mean[1] - 128, st.mean[2] - 128))
        rough += max(st.stddev) > 14
    want = expected()
    agree = [pearson([g[k] for g in got], [w[k] for w in want]) for k in range(3)]
    score = sum(agree) - rough / 10
    greys = [got[row * COLS][0] for row in range(ROWS)]
    if any(b - a < 2 for a, b in zip(greys, greys[1:])):
        return "the grey column does not get brighter from top to bottom", score
    if min(agree) < 0.85:
        return "the patches' colours do not match the chart's (Y %.2f, Cb %.2f, Cr %.2f)" % tuple(agree), score
    if rough > 3:
        return "%d patches are not even: the boxes lie across edges, or something reflects in the screen" % rough, score
    return None, score


def bright_spots(y):
    """small bright blobs of a Y image as (x, y, side), at any of several levels: the white squares are among them"""
    w, h = y.size
    data = y.tobytes()
    top = sorted(data)[-max(1, len(data) // 5000)]
    spots = []
    for k in range(12):
        level = top * (0.95 - 0.06 * k)
        if level < 24:
            break
        mask = data.translate(bytes(1 if v > level else 0 for v in range(256)))
        blobs, parent, above = [], [], []       # blobs: area, sum x, sum y, x0, y0, x1, y1; above: the last row's runs

        def root(i):
            while parent[i] != i:
                i = parent[i]
            return i

        for row in range(h):
            line, runs, x = mask[row * w:(row + 1) * w], [], 0
            while (x := line.find(1, x)) >= 0:
                e = line.find(0, x)
                e = w if e < 0 else e
                me = len(blobs)
                blobs.append([e - x, (e - x) * (x + e - 1) / 2, (e - x) * row, x, row, e, row + 1])
                parent.append(me)
                for a, b, i in above:
                    i = root(i)
                    if a < e and b > x and i != me:
                        n, o = blobs[me], blobs[i]
                        blobs[me] = [n[0] + o[0], n[1] + o[1], n[2] + o[2], min(n[3], o[3]), min(n[4], o[4]),
                                     max(n[5], o[5]), max(n[6], o[6])]
                        parent[i] = me
                runs.append((x, e, me))
                x = e
            above = runs
        for i, (n, sx, sy, x0, y0, x1, y1) in enumerate(blobs):
            if parent[i] != i:
                continue
            bw, bh = x1 - x0, y1 - y0
            if n < 6 or max(bw, bh) > w / 12 or not 0.5 <= bw / bh <= 2 or n < 0.55 * bw * bh:
                continue
            spot = (sx / n + 0.5, sy / n + 0.5, math.sqrt(n))
            if all(math.hypot(spot[0] - o[0], spot[1] - o[1]) > max(2, o[2] / 2) for o in spots):
                spots.append(spot)
    return spots


def refine(y, x, cy, side):
    """a white square's centre in a Y image, from a guess: the middle of what is brighter than halfway up from its surroundings"""
    for _ in range(4):
        r = side * 1.4
        box = [max(0, round(x - r)), max(0, round(cy - r)), min(y.width, round(x + r) + 1), min(y.height, round(cy + r) + 1)]
        if box[2] - box[0] < 4 or box[3] - box[1] < 4:
            return None
        part = y.crop(box)
        px, w = part.tobytes(), part.width
        order = sorted(px)
        low, high = order[len(order) // 5], order[-max(1, len(order) // 50)]
        if high - low < 12:
            return None
        half = (low + high) / 2
        lit = [(i % w, i // w, v - half) for i, v in enumerate(px) if v > half]
        t = sum(v for _, _, v in lit)
        nx, ny = box[0] + 0.5 + sum(a * v for a, _, v in lit) / t, box[1] + 0.5 + sum(b * v for _, b, v in lit) / t
        moved = math.hypot(nx - x, ny - cy)
        x, cy = nx, ny
        if moved < 0.05:
            break
    return x, cy


def find_corners(path):
    """the centres of the chart's white squares in the photo's pixels, checked against the patches; refuses when unsure"""
    Image, _, _ = pillow()
    im, scale = small_photo(path)
    y = im.getchannel(0)
    k = max(1, y.width / 900)
    low = y.resize((round(y.width / k), round(y.height / k)), Image.BOX)
    spots = bright_spots(low)
    best, reason = None, "%d small bright spots, no four of them placed like the chart's white squares" % len(spots)
    for four in itertools.combinations(spots[:48], 4):
        sides = [s for _, _, s in four]
        if max(sides) > 2 * min(sides):
            continue
        mx, my = sum(p[0] for p in four) / 4, sum(p[1] for p in four) / 4
        ring = sorted(four, key=lambda p: math.atan2(p[1] - my, p[0] - mx))     # clockwise in the photo, from the left's upper half on
        d = [math.hypot(ring[i][0] - ring[(i + 1) % 4][0], ring[i][1] - ring[(i + 1) % 4][1]) for i in range(4)]
        if min(d) < 1:
            continue
        turns = [(ring[(i + 1) % 4][0] - ring[i][0]) * (ring[(i + 2) % 4][1] - ring[(i + 1) % 4][1])
                 - (ring[(i + 1) % 4][1] - ring[i][1]) * (ring[(i + 2) % 4][0] - ring[(i + 1) % 4][0]) for i in range(4)]
        if min(turns) <= 0:
            continue
        for first in range(4):                  # the camera may have stood on its side, or on its head
            a, b, c, e = (d[(first + i) % 4] for i in range(4))
            if not (0.55 < a / c < 1.8 and 0.55 < b / e < 1.8 and 1.2 < (a + c) / (b + e) < 2.9):
                continue
            if not 0.4 < sum(sides) / 4 * (W - 120) / MARK / ((a + c) / 2) < 2:
                continue
            try_ = [ring[(first + i) % 4] for i in range(4)]
            corners = [refine(y, px * k, py * k, s * k) for px, py, s in try_]
            if None in corners:
                continue
            corners = [(u * scale, v * scale) for u, v in corners]
            why, score = layout_problem(im, scale, corners)
            if best is None or (why is None, score) > best[0]:
                best = (why is None, score), corners
                reason = why
    if best is None or not best[0][0]:
        raise SystemExit("could not find the chart in %s: %s.\nGive its white squares with --corners, or shoot again with the whole "
                         "chart in the frame, a dark room and nothing reflecting in the screen" % (path, reason))
    return best[1]


def draw_preview(path, corners, out):
    Image, ImageDraw, _ = pillow()
    im = Image.open(path)
    full = im.width
    im.draft("RGB", (1500, 1500 * im.height // im.width))
    im = im.convert("RGB")
    k = im.width / full
    d, at = ImageDraw.Draw(im), homography(corners)
    for x, y in corners:
        d.ellipse((x * k - 9, y * k - 9, x * k + 9, y * k + 9), outline=(255, 0, 0), width=3)
    for n in range(COLS * ROWS):
        x, y, cw, ch = centre(n)
        pts = [at(x + sx * cw * 0.25, y + sy * ch * 0.25) for sx in (-1, 1) for sy in (-1, 1)]
        d.rectangle([f(p[i] for p in pts) * k for f in (min, max) for i in (0, 1)], outline=(255, 255, 255), width=2)
        d.text((pts[0][0] * k + 4, pts[0][1] * k + 2), str(n), fill=(255, 255, 255))
    im.save(out, quality=90)


# ---- which photos: CHART.TXT, by its format ----

def list_v1(fields):
    """format 1: shot-1 .. shot-9 as "<table> <path from the card's root>", tables (tables_id), ended (complete, or why not)"""
    if fields.get("ended") != "complete":
        raise SystemExit("the app's run did not finish (%s): run Colour chart shots again" % fields.get("ended", "no reason given"))
    if fields.get("tables") != tables_id():
        raise SystemExit("the app loaded other tables (%s) than this script knows (%s): use the script of the app's version"
                         % (fields.get("tables"), tables_id()))
    shots = [fields.get("shot-%d" % (i + 1), "").partition(" ")[::2] for i in range(len(SHOTS))]
    if [name for name, _ in shots] != SHOTS or not all(p for _, p in shots):
        raise SystemExit("CHART.TXT does not list the nine shots in order")
    return [p for _, p in shots]


LISTS = {1: list_v1}


def listed_photos(where):
    """the nine photos RECIPLAB/CHART.TXT names, found on the card or in the folder it was copied to with them"""
    files = {}
    if os.path.isfile(where):
        lists, root = [where], os.path.dirname(os.path.abspath(where))
        if os.path.basename(root).upper() == "RECIPLAB":
            root = os.path.dirname(root)
    else:
        root = where
        lists = [os.path.join(d, f) for d in (os.path.join(root, "RECIPLAB"), root) if os.path.isdir(d)
                 for f in os.listdir(d) if f.upper() == "CHART.TXT"]
        if not lists:
            raise SystemExit("no RECIPLAB/CHART.TXT in %s: run Colour chart shots on the camera, or name the nine photos" % where)
    text = open(lists[0], encoding="utf-8").read()
    fields = {k.strip(): v.strip() for k, sep, v in (line.partition(":") for line in text.splitlines()) if sep}
    try:
        version = int(fields.get("format", "1"))
    except ValueError:
        raise SystemExit("%s: format %r is no number" % (lists[0], fields["format"])) from None
    if version > max(LISTS):
        raise SystemExit("%s is in format %d, newer than this script: update it" % (lists[0], version))
    if version not in LISTS:
        raise SystemExit("%s: there is no format %d" % (lists[0], version))
    wanted = LISTS[version](fields)
    print("%s: %s, firmware %s, app %s, %s, ISO %s, %s s" % tuple([lists[0]] + [fields.get(k, "?") for k in (
        "model", "firmware", "app", "mode", "iso", "shutter")]))
    out = []
    for p in wanted:
        path = os.path.join(root, *p.split("/"))
        if not os.path.isfile(path):            # not a card: the same name anywhere in the folder
            if not files:
                for d, _, names in os.walk(root):
                    for n in names:
                        files.setdefault(n.upper(), []).append(os.path.join(d, n))
            same = files.get(os.path.basename(p).upper(), [])
            if len(same) != 1:
                raise SystemExit("%s: %s" % (p, "not in %s" % root if not same else "more than one in %s" % root))
            path = same[0]
        out.append(path)
    return out


def exposure_problem(photos):
    """why the nine photos do not compare, by their Exif, or None"""
    Image, _, _ = pillow()
    names = {33434: "shutter speed", 33437: "aperture", 34855: "ISO", 41987: "white balance", 40961: "colour space"}
    first, size = None, None
    for path in photos:
        im = Image.open(path)
        exif = im.getexif().get_ifd(0x8769)
        if size is not None and im.size != size:
            return "%s has another size than the first photo" % path
        if first is None:
            first, size = exif, im.size
        for tag, name in names.items():
            if exif.get(tag) != first.get(tag):
                return "%s has another %s (%s) than the first photo (%s)" % (path, name, exif.get(tag), first.get(tag))
    return None


def moved_problem(photos, corners):
    """whether the chart stayed where it was, by the white squares in each photo, or None"""
    side = math.hypot(corners[1][0] - corners[0][0], corners[1][1] - corners[0][1]) * MARK / (W - 120)
    where = []
    for path in photos:
        im, scale = small_photo(path)
        y = im.getchannel(0)
        where.append([refine(y, a / scale, b / scale, side / scale) for a, b in corners])
        for now, then in zip(where[-1], where[0]):
            if then is None:
                continue
            if now is None or math.hypot(now[0] - then[0], now[1] - then[1]) * scale > side / 2:
                return "the chart moved in %s" % path
    return None


def cmd_measure(args):
    corners, preview, force = None, None, False
    photos = []
    it = iter(args)
    for a in it:
        if a == "--corners":
            v = [float(x) for x in next(it, "").split(",") if x]
            if len(v) != 8:
                raise SystemExit("--corners takes eight numbers")
            corners = list(zip(v[::2], v[1::2]))
        elif a == "--preview":
            preview = next(it, None)
            if preview is None:
                raise SystemExit("--preview takes a file name")
        elif a == "--force":
            force = True
        elif a.startswith("--"):
            raise SystemExit("unknown option " + a)
        else:
            photos.append(a)
    if len(photos) == 1:
        photos = listed_photos(photos[0])
    if len(photos) != len(SHOTS):
        raise SystemExit("measure needs the card, or %d photos in this order: %s" % (len(SHOTS), ", ".join(SHOTS)))
    given = corners is not None
    if not given:
        corners = find_corners(photos[0])
        print("chart found, white squares at " + ",".join("%.0f" % v for c in corners for v in c))
    if preview:
        draw_preview(photos[0], corners, preview)
        print("sample boxes drawn in " + preview)
    why = layout_problem(*small_photo(photos[0]), corners)[0] if given else None
    why = why or exposure_problem(photos) or moved_problem(photos, corners)
    if why:
        if not force:
            raise SystemExit("not measured: %s. --force measures anyway" % why)
        print("WARNING: %s" % why)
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

    print("\nChroma through a curve after the LUT (LutModel.java): C1 v + C2 v|v| + C3 v^3")
    inside = [n for n in used if not clipped(zero[n])]
    pairs = {k: [(zero[n][k], shot[name][n][k]) for n in inside if not clipped(shot[name][n])] for k, name in ((1, "cb-flat"), (2, "cr-flat"))}
    for label, some in (("Cb", pairs[1]), ("Cr", pairs[2]), ("both", pairs[1] + pairs[2])):
        e, p = fit_curve(some)
        print("  %-5s C1 %.4f  C2 %.4fe-2  C3 %.4fe-4   leaves %.2f of the flat photos" % (label, p[0], p[1], p[2], e))
    signal = {n: (zero[n][0], uncurve(zero[n][1], p), uncurve(zero[n][2], p)) for n in inside}
    where = [g for n, g in zip(used, grid) if n in signal]
    gain = fit_gain(list(signal.values()), where)
    print("  grid position = %.3f of it, leaving %.2f of the ramps" % (gain, off(scaled(signal.values(), gain), where)))
    miss, moved = [], []
    for n, s in signal.items():
        if clipped(shot["turned"][n]):
            continue
        d = lookup(table, (s[0], s[1] * gain, s[2] * gain))
        miss += [curve(s[k] + d[k], p) - shot["turned"][n][k] for k in (1, 2)]
        moved += [change("turned", n, k) for k in (1, 2)]
    print("  Check: it leaves %.2f of the turned photo's chroma, which moved by %.2f"
          % (rms(miss), rms(moved)))


def main():
    a = sys.argv[1:]
    if len(a) == 2 and a[0] == "chart":
        cmd_chart(a[1])
    elif len(a) == 2 and a[0] == "tables":
        cmd_tables(a[1])
    elif a == ["hashes"]:
        cmd_hashes()
    elif a and a[0] == "measure":
        cmd_measure(a[1:])
    else:
        raise SystemExit(__doc__)


if __name__ == "__main__":
    main()
