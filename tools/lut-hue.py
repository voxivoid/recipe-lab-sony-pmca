# hue.py <orig0.bin> <out.bin> <center_deg> <shift_deg> <width_deg>
# REF0 = 3 int8 planes x 405 (dY, dCb, dCr), node = y*81 + cb*9 + cr, Cb/Cr axis -128..128 step 32.
import sys, math
o = open(sys.argv[1], 'rb').read(); assert len(o) == 1215
c, sh, w = (float(a) for a in sys.argv[3:6])
s8 = lambda b: b - 256 if b > 127 else b
out = bytearray(o); clip = 0; moved = 0
for y in range(5):
    for i in range(9):
        for j in range(9):
            n = y * 81 + i * 9 + j
            cb0, cr0 = -128 + 32 * i, -128 + 32 * j
            cb, cr = cb0 + s8(o[405 + n]), cr0 + s8(o[810 + n])
            if cb == 0 and cr == 0: continue
            h = math.degrees(math.atan2(cr, cb))
            d = (h - c + 180) % 360 - 180
            a = math.radians(sh * math.exp(-0.5 * (d / w) ** 2))
            ncb = cb * math.cos(a) - cr * math.sin(a); ncr = cb * math.sin(a) + cr * math.cos(a)
            for pl, v, base in ((405, ncb, cb0), (810, ncr, cr0)):
                dv = round(v - base)
                if dv < -64 or dv > 63: clip += 1; dv = max(-64, min(63, dv))
                if dv != s8(o[pl + n]): moved += 1
                out[pl + n] = dv & 255
open(sys.argv[2], 'wb').write(out)
print('nodes changed', moved, 'clipped', clip)
