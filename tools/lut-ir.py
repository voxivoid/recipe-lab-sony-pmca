# ir3.py <orig0.bin> <out.bin>: infrared look. Layout (camera-verified): node=y*81+i*9+j, Cb=-128+32i, Cr=-128+32j.
# Foliage band (BT.601 Cb/Cr angle ~238 deg) -> cyan, much brighter. Blue band (~290 deg) -> darker, deeper navy.
import sys, math
o = open(sys.argv[1], 'rb').read(); assert len(o) == 1215
s8 = lambda b: b - 256 if b > 127 else b
cl = lambda v: max(-64, min(63, round(v)))
FOL, FSH, FW, FLIFT = 215.0, 105.0, 32.0, 52     # foliage: centre, rotation, width, brightness lift
BLU, BW, BDARK = 322.0, 36.0, 64
g = lambda d, w: math.exp(-0.5 * (d / w) ** 2)
out = bytearray(1215); clip = 0; moved = 0
for y in range(5):
    for i in range(9):
        for j in range(9):
            n = y * 81 + i * 9 + j
            Y0, cb0, cr0 = 64 * y, -128 + 32 * i, -128 + 32 * j
            Y, cb, cr = Y0 + s8(o[n]), cb0 + s8(o[405 + n]), cr0 + s8(o[810 + n])
            c = math.hypot(cb, cr); h = math.degrees(math.atan2(cr, cb)) % 360
            kf = g((h - FOL + 180) % 360 - 180, FW) if c > 1 else 0.0
            kb = g((h - BLU + 180) % 360 - 180, BW) if c > 1 else 0.0
            a = math.radians(FSH * kf)
            ncb = cb * math.cos(a) - cr * math.sin(a); ncr = cb * math.sin(a) + cr * math.cos(a)
            sat = min(1.0, c / 40)
            nY = Y + FLIFT * kf * sat * (1 - Y / 300) - BDARK * kb * sat
            if kb > 0.05:                         # navy: pull chroma in a little as it darkens
                ncb *= 1 - 0.25 * kb; ncr *= 1 - 0.25 * kb
            for pl, want, base in ((0, nY, Y0), (405, ncb, cb0), (810, ncr, cr0)):
                dv = want - base
                if cl(dv) != round(dv): clip += 1
                v = cl(dv)
                if v != s8(o[pl + n]): moved += 1
                out[pl + n] = v & 255
open(sys.argv[2], 'wb').write(out)
print('changed', moved, 'clipped', clip, 'of 1215')
