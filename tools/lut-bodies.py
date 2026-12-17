#!/usr/bin/env python3
"""
What the firmware alone says about the 3D LUT on each CXD90014 body: the colour mixer's static half.

For every body folder given (each holding a Sony updater's av-cam.bin and its 0110_backup/ presets, as fwtool unpacks
them), prints:
  stock   which stock REF0 the factory preset carries (Backup unit 0x00030004; its BK4 attribute, the av-cam load base
          in unit 0x00FA0076), and its FNV-1a, so rlisp's census can tell a stock table from ours
  ctrl    the LUT controller (found by the A6000's RefAdr-pick block), the GOT, and the four table addresses its literals
          give: 2D, REF0, REF1, REF2 (rlisp's LUT_STATIC holds the REF0 column)
  owner   the owner's RefAdr offset (str r3, [r7, #k]), so LutMode = k-0x56 and kind = k+4
  work    the work area's state byte (ldrb [work, #s] after ldr work, [ctx, #0xc]) and the output slot base (add #b, +8)

  tools/lut-bodies.py <A6000 av-cam.bin> <body dir>...

Needs capstone (pip install capstone). Reads the updater files as data only. Evidence: docs/A6000_3D_LUT.md, "Other bodies".
"""
import collections, os, re, struct, sys, glob

import capstone

LINK = 0x43541000          # av-cam's link VA on every body checked
PICK = 0x437a2572          # A6000 3.21: the RefAdr-pick block inside the LUT controller
MD = capstone.Cs(capstone.CS_ARCH_ARM, capstone.CS_MODE_THUMB)


def fnv(b):
    h = 2166136261
    for x in b:
        h = ((h ^ x) * 16777619) & 0xffffffff
    return h


def units(raw):
    """BK4 preset units: (id, attribute, size, data offset), as libbackup's Data_SearchId reads them"""
    if raw[12:16] != b'BK4\0':
        return
    ns, np_ = struct.unpack_from('<2I', raw, 0x10)
    st, pt = 0x100, 0x100 + ns * 6
    for s in range(ns):
        n, b = struct.unpack_from('<HI', raw, st + s * 6)
        for p in range(n):
            attr, val = struct.unpack_from('<HI', raw, pt + (b + p) * 6)
            if val == 0xffffffff:
                continue
            fl, off = val >> 24, val & 0xffffff
            if fl == 0:
                size, do = struct.unpack_from('<H', raw, off)[0], off + 4
            elif fl == 0xff:
                size, do = struct.unpack_from('<H', raw, off)[0], off + 2
            else:
                size, do = fl, off
            yield s << 16 | p, attr, size, do


def stock(body):
    presets = sorted(glob.glob(os.path.join(body, '0110_backup', '**', '*.bin'), recursive=True))
    for f in sorted(presets, key=lambda p: 'UC2' not in p):
        raw = open(f, 'rb').read()
        u = {k: (a, s, d) for k, a, s, d in units(raw)}
        if 0x30004 not in u:
            continue
        a, s, d = u[0x30004]
        t = raw[d:d + 1215]
        base = struct.unpack_from('<I', raw, u[0xfa0076][2])[0] if 0xfa0076 in u else 0
        nz = [sum(1 for x in t[i * 405:(i + 1) * 405] if x) for i in range(3)]
        return 'REF0 fnv %08x attr %04x nz %s base %08x (%s)' % (fnv(t), a, nz, base, os.path.basename(f))
    return 'no preset'


def best(d, pat):
    cand = collections.Counter()
    for i in range(0, len(pat) - 6, 2):
        for m in re.finditer(re.escape(pat[i:i + 6]), d):
            if m.start() >= i:
                cand[m.start() - i] += 1
    return max((sum(1 for j in range(len(pat)) if o + j < len(d) and d[o + j] == pat[j]), o) for o, _ in cand.most_common(30))


def static(ref, d):
    score, at = best(d, ref[PICK - LINK:PICK - LINK + 96])
    cs = next(k for k in range(at, at - 0x200, -2) if struct.unpack_from('<H', d, k)[0] == 0xe92d)
    ins = list(MD.disasm(d[cs:cs + 0x340], LINK + cs))
    got, tabs, refadr, state, slot = None, [], None, None, None
    for k, i in enumerate(ins):
        m = re.match(r'(r\d+), \[pc, #(0x[0-9a-f]+)\]', i.op_str)
        if i.mnemonic.startswith('ldr') and m:
            lit = struct.unpack_from('<I', d, ((i.address + 4) & ~3) + int(m.group(2), 16) - LINK)[0]
            if got is None and any(j.mnemonic == 'add' and j.op_str == m.group(1) + ', pc' for j in ins[k + 1:k + 4]):
                got = lit + next(j for j in ins[k + 1:k + 4] if j.op_str == m.group(1) + ', pc').address + 4
            elif got is not None and LINK <= got + lit < LINK + len(d):
                tabs.append(struct.unpack_from('<I', d, got + lit - LINK)[0])
        m = re.match(r'r3, \[r7, #(0x[0-9a-f]+)\]', i.op_str)
        if refadr is None and i.mnemonic == 'str.w' and m:
            refadr = int(m.group(1), 16)
        if state is None and i.mnemonic == 'ldr' and i.op_str == 'r3, [r4, #0xc]':
            m = re.match(r'r\d+, \[r3, #(0x[0-9a-f]+)\]', ins[k + 1].op_str)
            if ins[k + 1].mnemonic == 'ldrb.w' and m:
                state = int(m.group(1), 16)
        m = re.match(r'r2, r3, #(0x[0-9a-f]+)', i.op_str)
        if slot is None and i.mnemonic == 'add.w' and m and ins[k + 1].op_str == 'r2, #8':
            slot = int(m.group(1), 16) + 8
    names = ['2D', 'REF0', 'REF1', 'REF2']
    pick = [tabs[0], tabs[1], tabs[4], tabs[5]] if len(tabs) > 5 else tabs
    t = ' '.join('%s %08x' % (n, v) for n, v in zip(names, pick))
    h = lambda v: '%x' % v if v is not None else '?'
    return 'ctrl %08x (pick %d/96) GOT %08x %s | owner RefAdr +%s | work state +%s slot +%s' % (
        LINK + cs, score, got or 0, t, h(refadr), h(state), h(slot))


def main():
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    ref = open(sys.argv[1], 'rb').read()
    for body in sys.argv[2:]:
        av = os.path.join(body, 'av-cam.bin')
        print(os.path.basename(os.path.normpath(body)))
        print('  stock ', stock(body))
        print('  static', static(ref, open(av, 'rb').read()) if os.path.isfile(av) else 'no av-cam.bin')


if __name__ == '__main__':
    main()
