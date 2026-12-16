# ir.py <orig0.bin> <out.bin>: faux infrared (Aerochrome-style blue foliage) on top of REF0.
# Foliage hue band (BT.601 Cb/Cr angle ~196-232 deg, yellow-green..green) rotated ~+115 deg to cyan-blue (~320 deg),
# saturation and luma lifted inside the band; warm hues (orange 139, red 109, skin) untouched.
import sys, math
o = open(sys.argv[1], 'rb').read(); assert len(o) == 1215
s8 = lambda b: b - 256 if b > 127 else b
cl = lambda v: max(-64, min(63, round(v)))
C, SH, W = 212.0, 115.0, 30.0
out = bytearray(1215); clip = 0; moved = 0
for y in range(5):
    for i in range(9):
        for j in range(9):
            n = y * 81 + i * 9 + j
            Y0, cb0, cr0 = 64 * y, -128 + 32 * i, -128 + 32 * j
            Y, cb, cr = Y0 + s8(o[n]), cb0 + s8(o[405 + n]), cr0 + s8(o[810 + n])
            h = math.degrees(math.atan2(cr, cb)) % 360
            d = (h - C + 180) % 360 - 180
            k = math.exp(-0.5 * (d / W) ** 2) if (cb or cr) else 0.0
            a = math.radians(SH * k)
            g = 1 + 0.35 * k
            ncb = g * (cb * math.cos(a) - cr * math.sin(a)); ncr = g * (cb * math.sin(a) + cr * math.cos(a))
            nY = Y + 24 * k * min(1.0, math.hypot(cb, cr) / 48)   # leaves glow, grey stays
            for pl, want, base in ((0, nY, Y0), (405, ncb, cb0), (810, ncr, cr0)):
                dv = want - base
                if cl(dv) != round(dv): clip += 1
                v = cl(dv)
                if v != s8(o[pl + n]): moved += 1
                out[pl + n] = v & 255
open(sys.argv[2], 'wb').write(out)
print('changed', moved, 'clipped', clip, 'of 1215')
