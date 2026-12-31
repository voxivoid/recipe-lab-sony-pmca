#!/usr/bin/env python3
"""Checks the photos of the camera app's self test (hold MENU, Developer tools, Self test): are the colours the ones asked for?

  selftest-check.py <card or folder> [--corners x,y,x,y,x,y,x,y]

Reads RECIPLAB/SELFTEST.TXT for the app's own checks, the photos' names and the table each was taken with. The first photo
has no look. What the colour model (LutModel.java) says its colours become under a table is compared with that table's photo;
the photos after the power cycles with the one before them, and the last with the first. The chart is found in the first photo
(tools/lut-chart.py). Exit code 0: everything passed.

Temporary, like the self test: docs/RELEASING.md, "Before the mixer release". Needs Pillow.
"""
import base64
import importlib.util
import os
import sys

FORMAT = 1
CURVE, GAIN = (0.2747, 0.0677, 0.1228), 0.765       # LutModel.java: C1, C2 * 100, C3 * 10000, and 32 / C_STEP
SAME = 1.5                      # rms two photos of one look may differ by, in JPEG levels
FAR, SHARE = 4.0, 0.4           # rms a look may be off its prediction, and that as a share of what the look changes
SHOTS = ["plain", "mixer", "grading", "lut", "all", "after-off", "after-battery", "plain-again"]

sys.dont_write_bytecode = True        # no tools/__pycache__
spec = importlib.util.spec_from_file_location("lut_chart", os.path.join(os.path.dirname(os.path.abspath(__file__)), "lut-chart.py"))
chart = importlib.util.module_from_spec(spec)
spec.loader.exec_module(chart)


def predicted(table, p):
    """a colour of the photo without a look, as it comes out under the table"""
    y, cb, cr = p
    a, b = chart.uncurve(cb, CURVE), chart.uncurve(cr, CURVE)
    d = chart.lookup(table, (y, a * GAIN, b * GAIN))
    return max(0, min(255, y + d[0])), chart.curve(a + d[1], CURVE), chart.curve(b + d[2], CURVE)


def apart(a, b):
    """rms over the patches: all three together, then Y, Cb, Cr"""
    each = [chart.rms(p[k] - q[k] for p, q in zip(a, b)) for k in range(3)]
    return [chart.rms(each)] + each


def find(root, path):
    p = os.path.join(root, *path.split("/"))
    if os.path.isfile(p):
        return p
    same = [os.path.join(d, n) for d, _, names in os.walk(root) for n in names if n.upper() == os.path.basename(path).upper()]
    if len(same) != 1:
        raise SystemExit("%s: %s %s" % (path, "not in" if not same else "more than one in", root))
    return same[0]


def main(args):
    corners = None
    if "--corners" in args:
        i = args.index("--corners")
        v = [float(x) for x in args[i + 1].split(",")]
        corners = list(zip(v[::2], v[1::2]))
        del args[i:i + 2]
    if len(args) != 1 or (corners is not None and len(corners) != 4):
        raise SystemExit(__doc__)
    root = args[0]
    lines = open(find(root, "RECIPLAB/SELFTEST.TXT"), encoding="utf-8", errors="replace").read().splitlines()
    version = int(lines[0].partition(": ")[2])
    if version != FORMAT:
        raise SystemExit("SELFTEST.TXT is in format %d, this script reads %d" % (version, FORMAT))
    print(lines[1])
    app_fails = [l for l in lines if l.startswith("FAIL")]
    print("\nThe app: %d passed, %d failed" % (sum(l.startswith("PASS") for l in lines), len(app_fails)))
    for l in lines:
        if l.startswith(("FAIL", "info")):
            print("  " + l)
    ended = [l for l in lines if l.startswith("ended")]
    print("  " + (ended[-1] if ended else "the test did not reach its end"))

    shots = {}
    for l in lines:
        if l.startswith("photo "):
            _, name, table, path = l.split(" ", 3)
            shots[name] = (base64.b64decode(table), find(root, path))
    if "plain" not in shots:
        raise SystemExit("\nNo photo without a look: nothing to compare the others with")
    print("\nThe photos: rms over the patches, in JPEG levels (Y / Cb / Cr)")
    warn = chart.exposure_problem([p for _, p in shots.values()])
    if warn:
        print("  WARNING " + warn)
    corners = corners or chart.find_corners(shots["plain"][1])
    moved = chart.moved_problem([p for _, p in shots.values()], corners)
    if moved:
        print("  WARNING " + moved)
    at = chart.homography(corners)
    seen = {n: chart.read_photo(p, at) for n, (_, p) in shots.items()}
    fails = 0

    def say(ok, name, text, e):
        nonlocal fails
        fails += not ok
        print("  %s %-14s %s %.2f  (%.2f / %.2f / %.2f)" % ("PASS" if ok else "FAIL", name, text, *e))

    for name in SHOTS:
        if name not in shots:
            fails += 1
            print("  FAIL %-14s no photo" % name)
            continue
        if name == "plain":
            continue
        if name == "plain-again" or name.startswith("after-"):
            against = "plain" if name == "plain-again" else "all"
            if against not in seen:
                continue
            e = apart(seen[name], seen[against])
            say(e[0] <= SAME, name, "off '%s' by" % against, e)
            continue
        want = [predicted(shots[name][0], p) for p in seen["plain"]]
        use = [i for i, (p, w) in enumerate(zip(seen["plain"], want)) if not chart.clipped(p) and not chart.clipped(w)]
        got, want, was = ([s[i] for i in use] for s in (seen[name], want, seen["plain"]))
        if len(use) < 20:
            fails += 1
            print("  FAIL %-14s only %d patches are inside the camera's range: expose less" % (name, len(use)))
            continue
        e, change = apart(got, want), apart(want, was)
        say(e[0] <= FAR and e[0] <= SHARE * change[0], name, "changes %.2f, off the model by" % change[0], e)
    print("\n" + ("Everything passed" if not fails and not app_fails and ended and "complete" in ended[-1] else "Not everything passed"))
    return 1 if fails or app_fails or not ended or "complete" not in ended[-1] else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
