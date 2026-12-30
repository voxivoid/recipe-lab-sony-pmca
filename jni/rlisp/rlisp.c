/*
 * rlisp - Recipe Lab's root helper for picture profiles on CXD90014 bodies (the A6000 family).
 *
 * RAM only. It writes the ISP's gamma table and colour matrix (MMIO SRAM) and stops the camera's own setters from
 * overwriting them by patching each setter's first instruction to `bx lr` in av-cam's code (DDR, through /dev/mem).
 * Nothing touches flash; a power cycle gives the stock camera back. The app starts it through the platform's
 * shell_exec_async (it runs as root, outside the Android chroot, so every path it gets carries the /android prefix).
 *
 *   rlisp ping    <dir>     write "RESULT PONG uid=<n>" to <dir>/log: is the root shell there?
 *   rlisp apply   <dir>     apply <dir>/profile.bin (written by IspProfiles.encode)
 *   rlisp reapply <dir>     like apply, but skip the write if gamma already matches (boot retries)
 *   rlisp off     <dir>     restore the setters; the camera puts its own look back at its next event
 *   rlisp status  <dir>     setter states, first gamma words, the matrix
 *   rlisp probe   <dir>     read only: which row of bodies.h this camera is, where av-cam sits, the live tables, and
 *                           the 3D LUT census in <dir>/lut (any body)
 *   rlisp lutmix <dir>      the colour mixer: the camera's own table + lut.bin into the 3D LUT
 *   rlisp lutprobe <dir>    read only, A6000 3.21: the 3D LUT's input tables, owners and output slots (research)
 *
 * <dir>/body holds "model\nfirmware\n" (IspBodies.bodyFile). The helper acts only on a body and firmware listed in
 * bodies.h, and only once the 32 bytes at both setters match that row (original, or patched by us). Anything else gets
 * "RESULT REFUSE ..." with nothing touched; a refusal that cannot change until the camera does also drops <dir>/stop,
 * which ends the boot loop (IspProfiles.bootCommand) after its first run.
 *
 * The log always ends with one "RESULT ..." line, which is what the app waits for.
 *
 * Approach (ISP tables written through /dev/mem by a freestanding helper) after ivica00/bionz-x-research's mods/arri_isp
 * (MIT, (c) 2026 ivica00, https://github.com/ivica00/bionz-x-research); the A6000 map and code here are our own.
 *
 * Freestanding (no libc): built by build.sh/build.cmd with the NDK's gcc and shipped as lib/armeabi/librlisp.so so
 * the installer unpacks it executable. Register map and evidence: docs/PICTURE-PROFILES.md.
 */
typedef unsigned long ul;
typedef unsigned char u8;

static long sc(long n, long a, long b, long c, long d, long e)
{
    register long r0 asm("r0") = a, r1 asm("r1") = b, r2 asm("r2") = c, r3 asm("r3") = d, r4 asm("r4") = e, r7 asm("r7") = n;
    asm volatile("svc 0" : "+r"(r0) : "r"(r1), "r"(r2), "r"(r3), "r"(r4), "r"(r7) : "memory");
    return r0;
}
static long sc6(long n, long a, long b, long c, long d, long e, long f)
{
    register long r0 asm("r0") = a, r1 asm("r1") = b, r2 asm("r2") = c, r3 asm("r3") = d, r4 asm("r4") = e, r5 asm("r5") = f,
                  r7 asm("r7") = n;
    asm volatile("svc 0" : "+r"(r0) : "r"(r1), "r"(r2), "r"(r3), "r"(r4), "r"(r5), "r"(r7) : "memory");
    return r0;
}
#define SYS_exit 1
#define SYS_read 3
#define SYS_write 4
#define SYS_open 5
#define SYS_close 6
#define SYS_rename 38
#define SYS_fsync 118
#define SYS_munmap 91
#define SYS_fchmod 94
#define SYS_llseek 140
#define SYS_nanosleep 162
#define SYS_mmap2 192
#define SYS_getuid32 199

/* the compiler may emit these for struct/array copies */
void *memcpy(void *d, const void *s, ul n) { u8 *a = d; const u8 *b = s; while (n--) *a++ = *b++; return d; }
void *memset(void *d, int c, ul n) { u8 *a = d; while (n--) *a++ = (u8)c; return d; }

#include "bodies.h"
#include "lutstock.h"

#define NG 96
#define NM 9
#define PAGE 0x1000UL
/* the gamma leaf's first 12 bytes (add.w r0,#0x15000; mov.w r2,#0x180; add.w r0,#0x300) and the matrix setter's first
 * 6 (push {r4-r6,lr}; mov r4,r1; mov r5,r0), 0x1cc bytes after it on most av-cams scanned (not the A6500 or RX100 V):
 * what probe looks for on a body that has no row yet */
static const u8 LEAF[12] = { 0x00, 0xf5, 0xa8, 0x30, 0x4f, 0xf4, 0xc0, 0x72, 0x00, 0xf5, 0x40, 0x70 };
static const u8 MSET[6] = { 0x70, 0xb5, 0x0c, 0x46, 0x05, 0x46 };
#define MSET_AFTER_LEAF 0x1cc

#define ST_ORIG 0
#define ST_PATCHED 1
#define ST_UNKNOWN 2

static ul slen(const char *s) { ul n = 0; while (s[n]) n++; return n; }
static int streq(const char *a, const char *b) { while (*a && *a == *b) a++, b++; return *a == *b; }
static int bytes_eq(const u8 *a, const u8 *b, ul n) { while (n--) if (*a++ != *b++) return 0; return 1; }

static long g_log = 1;
static void out(const char *s) { sc(SYS_write, g_log, (long)s, slen(s), 0, 0); }
static void outd(long v)
{
    char t[12], b[14]; int n = 0, k = 0; ul u = v < 0 ? (ul)-v : (ul)v;
    if (!u) t[n++] = '0';
    while (u) { t[n++] = '0' + u % 10; u /= 10; }
    if (v < 0) b[k++] = '-';
    while (n) b[k++] = t[--n];
    b[k] = 0; out(b);
}
static void outx(ul v, int digits)
{
    char b[9]; int i;
    for (i = digits - 1; i >= 0; i--) { b[i] = "0123456789abcdef"[v & 15]; v >>= 4; }
    b[digits] = 0; out(b);
}
static void outhex(const u8 *p, ul n) { while (n--) outx(*p++, 2); }

static const char *g_dir;
static char g_path[256];
static const char *path(const char *dir, const char *name)
{
    ul i = 0;
    while (*dir && i < 200) g_path[i++] = *dir++;
    g_path[i++] = '/';
    while (*name && i < 255) g_path[i++] = *name++;
    g_path[i] = 0; return g_path;
}

static long read_file(const char *p, void *buf, ul max)
{
    long fd = sc(SYS_open, (long)p, 0, 0, 0, 0), n = 0, r;
    if (fd < 0) return -1;
    while ((ul)n < max && (r = sc(SYS_read, fd, (long)((u8 *)buf + n), max - n, 0, 0)) > 0) n += r;
    sc(SYS_close, fd, 0, 0, 0, 0); return n;
}
static int write_file(const char *p, const void *buf, ul n)
{
    long fd = sc(SYS_open, (long)p, 1 | 0100 | 01000 /*O_WRONLY|O_CREAT|O_TRUNC*/, 0666, 0, 0);
    if (fd < 0) return -1;
    long w = n ? sc(SYS_write, fd, (long)buf, n, 0, 0) : 0;
    sc(SYS_fchmod, fd, 0666, 0, 0, 0);
    sc(SYS_close, fd, 0, 0, 0, 0);
    return w == (long)n ? 0 : -1;
}

/*
 * The app resends a command whose log does not show up within a second, and the shell may still run the first: two
 * probes, the second emptying the log and the lut the app is reading. The app writes a fresh token to <dir>/req for
 * each request; the probe copies it to <dir>/done before its RESULT, and a probe whose req is already done exits at
 * once, touching nothing.
 */
static u8 g_req[40]; static long g_nreq;
static int probe_answered(void)
{
    u8 done[40];
    g_nreq = read_file(path(g_dir, "req"), g_req, sizeof g_req);
    long nd = read_file(path(g_dir, "done"), done, sizeof done);
    return g_nreq > 0 && nd == g_nreq && bytes_eq(g_req, done, (ul)g_nreq);
}
static int g_sync;                             /* the probe's log goes to the card before an owner plugs in USB */
static void finish(const char *result, int code)
{
    if (g_sync && g_nreq > 0) write_file(path(g_dir, "done"), g_req, (ul)g_nreq);
    out("RESULT "); out(result); out("\n");
    if (g_log != 1) { if (g_sync) sc(SYS_fsync, g_log, 0, 0, 0, 0); sc(SYS_close, g_log, 0, 0, 0, 0); }
    sc(SYS_exit, code, 0, 0, 0, 0);
}
static void fail(const char *why) { char b[96]; ul i = 0; const char *p = "ERR "; while (*p) b[i++] = *p++; while (*why && i < 95) b[i++] = *why++; b[i] = 0; finish(b, 1); }
/* a refusal only a different camera or firmware can change: the boot loop must not try 60 more times */
static void refuse_for_good(const char *result)
{
    write_file(path(g_dir, "stop"), "", 0);
    finish(result, 2);
}

/* ---- which camera: <dir>/body, then its row ---- */
static char g_model[24], g_fw[16];
static void read_body(void)
{
    char b[64]; long n = read_file(path(g_dir, "body"), b, sizeof b - 1);
    ul i = 0, k = 0;
    g_model[0] = g_fw[0] = 0;
    if (n <= 0) return;
    b[n] = 0;
    while (b[i] && b[i] != '\n' && k < sizeof g_model - 1) g_model[k++] = b[i++];
    g_model[k] = 0; k = 0;
    while (b[i] && b[i] != '\n') i++;
    if (b[i]) i++;
    while (b[i] && b[i] != '\n' && k < sizeof g_fw - 1) g_fw[k++] = b[i++];
    g_fw[k] = 0;
}
/* the row for this body and firmware; null with *same_model set to a row of the same model when only the fw differs */
static const struct body *find_row(const struct body **same_model)
{
    *same_model = 0;
    for (ul i = 0; i < NBODIES; i++) {
        if (!streq(BODIES[i].model, g_model)) continue;
        if (streq(BODIES[i].fw, g_fw)) return &BODIES[i];
        *same_model = &BODIES[i];
    }
    return 0;
}

/* ---- System RAM ranges from /proc/iomem: /dev/mem is only read inside them ---- */
/* Adjacent ranges are merged: the A6000 lists three, the A5100 the same RAM in 8 MB pieces. A cap of 8 unmerged ranges
 * once hid everything past 0x937fffff from the base scan there, so av-cam was never found ("REFUSE sig"). What is left
 * out anyway is counted (g_ram_dropped, g_iomem_full) and printed by probe. */
#define MAXRAM 32
static ul g_ram[MAXRAM][2]; static int g_nram, g_ram_dropped, g_iomem_full;
static ul parse_hex(const char **s) { ul v = 0; for (;;) { char c = **s; int d = c >= '0' && c <= '9' ? c - '0' : c >= 'a' && c <= 'f' ? c - 'a' + 10 : -1; if (d < 0) return v; v = v * 16 + d; (*s)++; } }
static void add_ram(ul lo, ul hi)
{
    if (g_nram && g_ram[g_nram - 1][1] + 1 == lo) { g_ram[g_nram - 1][1] = hi; return; }
    if (g_nram == MAXRAM) { g_ram_dropped++; return; }
    g_ram[g_nram][0] = lo; g_ram[g_nram][1] = hi; g_nram++;
}
static void read_ram(void)
{
    static char b[16384];
    long n = read_file("/proc/iomem", b, sizeof b - 1);
    if (n <= 0) fail("read /proc/iomem");
    g_iomem_full = n == (long)sizeof b - 1;
    b[n] = 0;
    for (const char *s = b; *s;) {
        const char *line = s;
        while (*s && *s != '\n') s++;
        if (*s) s++;
        if (*line == ' ') continue;                         /* nested resources, not top level */
        const char *p = line; ul lo = parse_hex(&p);
        if (*p != '-') continue;
        p++; ul hi = parse_hex(&p);
        const char *q = p; while (q < s && *q != ':') q++;
        if (q + 12 <= s && bytes_eq((const u8 *)q, (const u8 *)": System RAM", 12)) add_ram(lo, hi);
    }
    if (!g_nram) fail("no System RAM in /proc/iomem");
}
static int in_ram(ul pa, ul n)
{
    for (int i = 0; i < g_nram; i++) if (pa >= g_ram[i][0] && pa + n - 1 <= g_ram[i][1]) return 1;
    return 0;
}

/* ---- av-cam code bytes (DDR) through /dev/mem read/write, inside System RAM only ---- */
static long g_mem = -1;
static void mem_at(ul pa)
{
    long off;
    if (g_mem < 0 && (g_mem = sc(SYS_open, (long)"/dev/mem", 2 /*O_RDWR*/, 0, 0, 0)) < 0) fail("open /dev/mem");
    if (sc(SYS_llseek, g_mem, 0, (long)pa, (long)&off, 0) < 0) fail("llseek /dev/mem");
}
static void mem_read(ul pa, void *b, ul n)
{
    if (!in_ram(pa, n)) fail("read outside System RAM");
    mem_at(pa);
    if (sc(SYS_read, g_mem, (long)b, n, 0, 0) != (long)n) fail("read /dev/mem");
}
/* the scans' read: a range the kernel keeps from /dev/mem is skipped, not fatal */
static int mem_try(ul pa, void *b, ul n)
{
    long off;
    if (!in_ram(pa, n)) return 0;
    if (g_mem < 0 && (g_mem = sc(SYS_open, (long)"/dev/mem", 2 /*O_RDWR*/, 0, 0, 0)) < 0) fail("open /dev/mem");
    if (sc(SYS_llseek, g_mem, 0, (long)pa, (long)&off, 0) < 0) return 0;
    return sc(SYS_read, g_mem, (long)b, n, 0, 0) == (long)n;
}

/* the bytes at pa against a row's signature: the camera's own, ours (bx lr + the rest), or neither */
static int sig_state(const u8 *b, const u8 *sig)
{
    if (bytes_eq(b, sig, SIG)) return ST_ORIG;
    if (b[0] == 0x70 && b[1] == 0x47 && bytes_eq(b + 2, sig + 2, SIG - 2)) return ST_PATCHED;
    return ST_UNKNOWN;
}
static int base_fits(const struct body *r, ul base)
{
    u8 b[SIG];
    for (int i = 0; i < 2; i++) {
        if (!mem_try(base + r->off[i], b, SIG) || sig_state(b, r->sig[i]) == ST_UNKNOWN) return 0;
    }
    return 1;
}
/* where av-cam is loaded: the row's base, else the cached one, else (with scan) the one page-aligned base where both
 * setters match */
static const char *g_base_how;
static ul find_base(const struct body *r, int scan)
{
    ul cached = 0, found = 0; int n = 0;
    if (r->base && base_fits(r, r->base)) { g_base_how = "row"; return r->base; }
    if (read_file(path(g_dir, "base"), &cached, sizeof cached) == (long)sizeof cached && cached && base_fits(r, cached)) {
        g_base_how = "cache"; return cached;
    }
    g_base_how = "none";
    if (!scan) return 0;
    for (int k = 0; k < g_nram; k++) {
        u8 b[SIG];
        for (ul base = (g_ram[k][0] + PAGE - 1) & ~(PAGE - 1); base + r->off[0] + SIG - 1 <= g_ram[k][1]; base += PAGE) {
            if (!mem_try(base + r->off[0], b, SIG) || sig_state(b, r->sig[0]) == ST_UNKNOWN || !base_fits(r, base)) continue;
            found = base; if (++n > 1) break;
        }
    }
    if (n != 1) { g_base_how = n ? "ambiguous" : "none"; return 0; }
    write_file(path(g_dir, "base"), &found, sizeof found);
    g_base_how = "scan";
    return found;
}

/*
 * The row of this body and firmware whose setters this camera has, and its base. One model and firmware may have several
 * rows: two A5100s on 3.10 run different av-cam builds (issue #186), so each build is a row of its own and the camera's
 * bytes pick one. Every row's quick bases (its own, the cache) are tried before any full scan, so the boot loop's
 * reapply never scans for a variant this camera is not. need_enabled skips rows that are off. 0 when none fits.
 */
static int g_variant;
static const struct body *pick_row(int need_enabled, ul *base)
{
    for (int scan = 0; scan < 2; scan++) {
        int v = 0;
        for (ul i = 0; i < NBODIES; i++) {
            const struct body *r = &BODIES[i];
            if (!streq(r->model, g_model) || !streq(r->fw, g_fw)) continue;
            v++;
            if (need_enabled && !r->enabled) continue;
            if ((*base = find_base(r, scan))) { g_variant = v; return r; }
        }
    }
    *base = 0; return 0;
}
static int any_enabled(void)
{
    for (ul i = 0; i < NBODIES; i++)
        if (streq(BODIES[i].model, g_model) && streq(BODIES[i].fw, g_fw) && BODIES[i].enabled) return 1;
    return 0;
}

/* ---- the setters of the row in use ---- */
static const struct body *g_row;
static ul g_set[2];
static int setter_state(int i)
{
    u8 b[SIG];
    mem_read(g_set[i], b, SIG);
    return sig_state(b, g_row->sig[i]);
}
static void setter_set(int i, int patch)
{
    u8 b[4] = { g_row->sig[i][0], g_row->sig[i][1], g_row->sig[i][2], g_row->sig[i][3] };
    if (patch) { b[0] = 0x70; b[1] = 0x47; }
    if (!in_ram(g_set[i], 4)) fail("setter outside System RAM");
    mem_at(g_set[i]);
    if (sc(SYS_write, g_mem, (long)b, 4, 0, 0) != 4) fail("write setter");
    if (setter_state(i) != (patch ? ST_PATCHED : ST_ORIG)) fail("setter readback");
}

/* ---- ISP registers (MMIO) through an mmap of /dev/mem: both tables sit in one page ---- */
static volatile ul *g_isp;
static int is_nex(void);
static ul nex_mmio(ul va);
/* the physical page of a row's tables: the row's own, except on the NEX, where the row has av-cam's virtual address */
static ul isp_page(ul page)
{
    if (!is_nex()) return page;
    ul pa = nex_mmio(page);
    if (!pa) finish("REFUSE map", 2);
    return pa;
}
static volatile ul *map_page(ul phys)
{
    long fd = sc(SYS_open, (long)"/dev/mem", 2 | 0x101000 /*O_RDWR|O_SYNC*/, 0, 0, 0);
    if (fd < 0) fail("open /dev/mem");
    long m = sc6(SYS_mmap2, 0, PAGE, 3, 1 /*MAP_SHARED*/, fd, (long)(phys >> 12));
    if ((ul)m > (ul)-4096) fail("mmap ISP");
    sc(SYS_close, fd, 0, 0, 0, 0);
    return (volatile ul *)m;
}
/*
 * The app puts <dir>/liveview next to a NEX's profile while its own live view runs: only then are the registers known to
 * answer (an owner's NEX-5R, 2026-12-30). The boot loop has no such file, and nobody has read them at power-on: an access
 * to a block with no clock can hang a camera, at every power-on from then on. So the loop's apply writes "1" to
 * <dir>/regtry before its first read and "0" after it; a "1" left there means the last try never came back, and the
 * registers are left alone until the app applies a profile again (it deletes the file).
 */
static int g_guard;                                /* this run is a loop's apply: the first to touch the registers */
static int in_app(void) { char c; return read_file(path(g_dir, "liveview"), &c, 1) >= 0; }
static void regtry(const char *v)
{
    long fd = sc(SYS_open, (long)path(g_dir, "regtry"), 1 | 0100 | 01000, 0666, 0, 0);
    if (fd < 0 || sc(SYS_write, fd, (long)v, 1, 0, 0) != 1 || sc(SYS_fsync, fd, 0, 0, 0, 0) < 0) fail("write regtry");
    sc(SYS_close, fd, 0, 0, 0, 0);
}
static volatile ul *isp(ul pa)
{
    ul page = g_row->gamma_pa & ~(PAGE - 1);
    if ((g_row->matrix_pa & ~(PAGE - 1)) != page || pa < page || pa >= page + PAGE) fail("ISP tables not in one page");
    if (!g_isp) {
        ul phys = isp_page(page);
        int guard = is_nex() && !in_app();
        if (guard) {
            char was = '0';
            if (read_file(path(g_dir, "regtry"), &was, 1) == 1 && was == '1') refuse_for_good("REFUSE regs");
            if (g_guard) regtry("1");
        }
        g_isp = map_page(phys);
        if (guard && g_guard) { (void)g_isp[(g_row->gamma_pa - page) >> 2]; regtry("0"); }
    }
    return g_isp + ((pa - page) >> 2);
}
static int s16(ul w) { w &= 0xFFFF; return w & 0x8000 ? (int)w - 65536 : (int)w; }

/*
 * For probe only, as information for a new body's owner: is every gamma word 10-bit? Never a reason to refuse a write;
 * before ISP init the A6000's own table reaches 1732 (docs/PICTURE-PROFILES.md, rule 8).
 */
static int isp_sane(void)
{
    volatile ul *g = isp(g_row->gamma_pa);
    for (int i = 0; i < NG; i++) if (g[i] & ~0x3FFUL) return 0;
    return 1;
}

static void print_tables(void);
static const char *state_name(int s) { return s == ST_ORIG ? "original" : s == ST_PATCHED ? "patched" : "UNKNOWN"; }
/* the row for this camera, its setters found and checked; refuses otherwise. Nothing is written before this passes */
static void check_body(int st[2], int need_enabled)
{
    const struct body *same;
    read_body();
    if (!g_model[0]) fail("no body file");
    g_row = find_row(&same);
    if (!g_row) {
        if (same) { char b[40] = "REFUSE fw "; ul i = 10; for (const char *p = same->fw; *p && i < 39; ) b[i++] = *p++; b[i] = 0; refuse_for_good(b); }
        refuse_for_good("REFUSE body");
    }
    if (need_enabled && !any_enabled()) refuse_for_good("REFUSE untested");
    read_ram();
    ul base;
    g_row = pick_row(need_enabled, &base);
    if (!g_row) refuse_for_good("REFUSE sig");
    for (int i = 0; i < 2; i++) {
        g_set[i] = base + g_row->off[i];
        st[i] = setter_state(i);
        out(i ? "SETTER matrix " : "SETTER gamma "); out(state_name(st[i])); out("\n");
    }
    if (st[0] == ST_UNKNOWN || st[1] == ST_UNKNOWN) refuse_for_good("REFUSE sig");
    /* No check of the live tables here: the A6000 shows a gamma word of 1732 before ISP init, and matrices whose rows sum
     * anywhere from -376 to 1950, all in normal use (docs/PICTURE-PROFILES.md, rule 8). The signatures above decide. */
}

/* ---- the profile the app wrote (IspProfiles.encode) ---- */
#define F_GAMMA 1
#define F_MATRIX 2
struct profile { u8 magic[4]; ul version, flags; ul gamma[NG]; long t[NM]; /* Q14 */ };
/* what apply remembers between runs: the stock matrix it built on, and the matrix it last wrote */
struct state { u8 magic[4]; long stock[NM], last[NM]; };

static long round_q14(long x) { return x >= 0 ? (x + 8192) >> 14 : -((-x + 8192) >> 14); }

/*
 * Is this a creative style's matrix? Every one seen sums to exactly 1024 per row (white stays white). The A6000 also
 * shows transient ones (1837 -17 -8 / -35 1341 -6 / -4 -2 1950, rows 1812/1300/1944) while a style settles; built on,
 * forcing the rows back to 1024 cuts the diagonal so far that a lower saturation swaps hues (orange <-> blue).
 */
#define STOCK_SLACK 16
/* the A6000's Standard creative style matrix: the stock when no clean one can be read (after Off the camera shows only
 * transients like the one above until its next style event). A guess on other bodies, still better than a transient */
static const long STD_MATRIX[NM] = { 1292, -180, -88, -44, 1340, -272, -24, -108, 1156 };
static int stock_ok(const long *s)
{
    for (int r = 0; r < 3; r++) {
        long sum = s[r * 3] + s[r * 3 + 1] + s[r * 3 + 2];
        if (sum < 1024 - STOCK_SLACK || sum > 1024 + STOCK_SLACK) return 0;
    }
    return 1;
}

/*
 * On the NEX the photo registers hold the identity until the first photo after power-on (an owner's NEX-5R, 2026-12-30):
 * no style's matrix, so never a stock there. Other bodies keep what they always did.
 */
static int stock_usable(const long *s)
{
    if (!stock_ok(s)) return 0;
    if (!is_nex()) return 1;
    for (int i = 0; i < NM; i++) if (s[i] != (i % 4 ? 0 : 1024)) return 1;
    return 0;
}
static int nex_live_matrix(long *m);
static void nex_live_try(const ul *gamma);
static void nex_live_back(void);
static void nex_live_print(void);

static void read_profile(struct profile *p)
{
    if (read_file(path(g_dir, "profile.bin"), p, sizeof *p) != (long)sizeof *p || p->magic[0] != 'R' || p->magic[1] != 'L'
        || p->magic[2] != 'P' || p->magic[3] != 'P' || p->version != 1)
        fail("profile.bin missing or not version 1");
}

static void cmd_apply(const struct profile *pp, const int st[2])
{
    const struct profile p = *pp;
    long live[NM], m[NM];
    for (int i = 0; i < NM; i++) live[i] = s16(isp(g_row->matrix_pa)[i]);
    if (p.flags & F_MATRIX) {
        /* The stock matrix is the creative style's own. It is only read clean while both setters are the camera's and
         * the register does not still hold what we wrote last (Off leaves our values until the camera's next event),
         * and only when it looks like a style's (stock_ok): a transient is never built on. A saved stock that fails
         * (one an older helper took) is dropped. With no good stock at all, Standard's is used. */
        static struct state s;
        int have = read_file(path(g_dir, "state.bin"), &s, sizeof s) == (long)sizeof s && s.magic[0] == 'R' && s.magic[3] == 'T';
        int ours = have;
        for (int i = 0; i < NM && ours; i++) if (live[i] != s.last[i]) ours = 0;
        int kept = have && stock_usable(s.stock);
        long lv[NM];
        if (nex_live_matrix(lv)) {
            for (int i = 0; i < NM; i++) s.stock[i] = lv[i];
            out("STOCK live view "); for (int i = 0; i < NM; i++) { outd(lv[i]); out(" "); } out("\n");
        } else if (kept && st[0] == ST_ORIG && st[1] == ST_ORIG) {
            out("STOCK kept\n");
        } else if (!ours && stock_usable(live)) {
            for (int i = 0; i < NM; i++) s.stock[i] = live[i];
            out(st[0] == ST_ORIG ? "STOCK captured\n" : "STOCK recaptured\n");
        } else if (kept) {
            out(ours ? "STOCK kept\n" : "STOCK kept, live not a style's\n");
        } else {
            print_tables();
            for (int i = 0; i < NM; i++) s.stock[i] = STD_MATRIX[i];
            out("STOCK standard, live not a style's\n");
        }
        for (int r = 0; r < 3; r++) {
            long sum = 0;
            for (int c = 0; c < 3; c++) {
                long acc = 0;
                for (int k = 0; k < 3; k++) acc += p.t[r * 3 + k] * s.stock[k * 3 + c];
                m[r * 3 + c] = round_q14(acc); sum += m[r * 3 + c];
            }
            m[r * 3 + r] += 1024 - sum;                       /* white stays white */
        }
        s.magic[0] = 'R'; s.magic[1] = 'L'; s.magic[2] = 'S'; s.magic[3] = 'T';
        for (int i = 0; i < NM; i++) s.last[i] = m[i];
        if (write_file(path(g_dir, "state.bin"), &s, sizeof s)) fail("write state.bin");
    }

    /* freeze first, then write: the camera's writer cannot race us afterwards */
    if ((p.flags & F_GAMMA) && st[0] != ST_PATCHED) setter_set(0, 1);
    if ((p.flags & F_MATRIX) && st[1] != ST_PATCHED) setter_set(1, 1);
    volatile ul *g = isp(g_row->gamma_pa), *mx = isp(g_row->matrix_pa);
    if (p.flags & F_GAMMA) for (int i = 0; i < NG; i++) g[i] = p.gamma[i] & 0x3FF;
    if (p.flags & F_MATRIX) for (int i = 0; i < NM; i++) mx[i] = (ul)m[i] & 0xFFFF;
    /* the NEX's live view has a gamma of its own: ours too while the app's live view runs, the camera's again after it */
    if ((p.flags & F_GAMMA) && in_app()) nex_live_try(p.gamma); else nex_live_back();

    int bad = 0;
    if (p.flags & F_GAMMA) for (int i = 0; i < NG; i++) if (g[i] != (p.gamma[i] & 0x3FF)) bad++;
    if (p.flags & F_MATRIX) for (int i = 0; i < NM; i++) if (s16(mx[i]) != m[i]) bad++;
    out("GAMMA "); for (int i = 0; i < 6; i++) { outd(g[i]); out(" "); } out("\n");
    out("MATRIX "); for (int i = 0; i < NM; i++) { outd(s16(mx[i])); out(" "); } out("\n");
    if (bad) { out("MISMATCH "); outd(bad); out("\n"); finish("MISMATCH", 3); }
    finish("OK", 0);
}

static void cmd_off(void)
{
    int st[2]; check_body(st, 0);
    for (int i = 0; i < 2; i++) if (st[i] == ST_PATCHED) setter_set(i, 0);
    nex_live_back();
    finish("OFF", 0);
}

static void cmd_reapply(const struct profile *p, const int st[2])
{
    if (p->flags & F_GAMMA) {
        volatile ul *g = isp(g_row->gamma_pa);
        int match = 1;
        for (int i = 0; i < NG && match; i++) if (g[i] != (p->gamma[i] & 0x3FF)) match = 0;
        if (match) {
            out("GAMMA "); for (int i = 0; i < 6; i++) { outd(g[i]); out(" "); } out("\n");
            finish("MATCH", 0);
        }
    }
    cmd_apply(p, st);
}

/*
 * ---- the developer menu's test: a profile on a row that is not enabled yet, and a sure way back ----
 * pptry keeps the camera's own two tables in pporig.bin while both setters are its own, then applies profile.bin.
 * status prints what the registers hold now. ppback writes the kept tables back and gives the setters back: unlike off,
 * the picture returns at once, without waiting for the camera to write the tables itself. Live view's own gamma on the NEX
 * comes and goes with apply and off (nex_live_try, nex_live_back).
 */
static void cmd_pptry(void)
{
    static struct profile p;
    static ul orig[NG + NM];
    int st[2];
    read_profile(&p);
    check_body(st, 0);
    print_tables();                                           /* maps the registers: refuses here, before any write */
    if (st[0] == ST_ORIG && st[1] == ST_ORIG) {
        for (int i = 0; i < NG; i++) orig[i] = isp(g_row->gamma_pa)[i];
        for (int i = 0; i < NM; i++) orig[NG + i] = isp(g_row->matrix_pa)[i];
        if (write_file(path(g_dir, "pporig.bin"), orig, sizeof orig)) fail("write pporig.bin");
    }
    cmd_apply(&p, st);
}

static void cmd_ppback(void)
{
    static ul orig[NG + NM];
    int st[2];
    check_body(st, 0);
    nex_live_back();
    if (st[0] == ST_PATCHED || st[1] == ST_PATCHED) {
        if (read_file(path(g_dir, "pporig.bin"), orig, sizeof orig) == (long)sizeof orig) {
            for (int i = 0; i < NG; i++) isp(g_row->gamma_pa)[i] = orig[i];
            for (int i = 0; i < NM; i++) isp(g_row->matrix_pa)[i] = orig[NG + i];
        } else out("no pporig.bin: the camera writes its own tables at its next event\n");
        for (int i = 0; i < 2; i++) if (st[i] == ST_PATCHED) setter_set(i, 0);
        print_tables();
    }
    finish("OFF", 0);
}

static void print_tables(void)
{
    volatile ul *g = isp(g_row->gamma_pa), *m = isp(g_row->matrix_pa);
    int mono = 1; ul max = 0;
    for (int i = 0; i < NG; i++) { if (i && g[i] < g[i - 1]) mono = 0; if (g[i] > max) max = g[i]; }
    out("GAMMA "); for (int i = 0; i < 6; i++) { outd(g[i]); out(" "); } out("max="); outd(max); out(" mono="); outd(mono); out("\n");
    out("MATRIX "); for (int i = 0; i < NM; i++) { outd(s16(m[i])); out(" "); }
    out("sums"); for (int r = 0; r < 3; r++) { out(" "); outd(s16(m[r * 3]) + s16(m[r * 3 + 1]) + s16(m[r * 3 + 2])); } out("\n");
}

static void cmd_status(void)
{
    int st[2]; check_body(st, 0);
    print_tables();
    nex_live_print();
    finish(st[0] == ST_PATCHED || st[1] == ST_PATCHED ? "STATUS on" : "STATUS off", 0);
}

/*
 * One read-only pass over all System RAM, run by probe whenever a camera has no usable row (none for this body, or
 * the row's setters not found). It prints everything a row of bodies.h needs, so one bug report settles a body:
 *   LEAF <pa> ...      each gamma leaf (up to 4), the 32 bytes there and at +0x1cc (the matrix setter on most av-cams);
 *                      with a row, also "row yes|no" (the bytes are the row's) and the base that leaf implies
 *   ROWSIG <which> <pa> base <pa>   the row's own 32 bytes wherever they sit (2-byte steps, up to 4 each): a match at
 *                      an unaligned base or at offsets other than the row's means the row's offsets are wrong
 *   SCAN <n> chunks <m> refused     64 KB chunks read; refused ones are RAM the kernel keeps from /dev/mem
 * docs/PICTURE-PROFILES.md ("Reading a probe") says what each outcome means.
 */
static void probe_scan(const struct body *r)
{
    static u8 buf[0x10000 + SIG];
    static const char *const which[2] = { "gamma", "matrix" };
    int leaves = 0, rows[2] = { 0, 0 }; ul chunks = 0, refused = 0;
    for (int k = 0; k < g_nram; k++) {
        for (ul pa = g_ram[k][0]; pa + 0x10000 - 1 <= g_ram[k][1]; pa += 0x10000) {
            ul n = pa + sizeof buf - 1 <= g_ram[k][1] ? sizeof buf : 0x10000;   /* the overlap catches a run across chunks */
            chunks++;
            if (!mem_try(pa, buf, n)) { refused++; continue; }
            for (ul i = 0; i < 0x10000 && i + SIG <= n; i += 2) {
                const u8 *b = buf + i; ul at = pa + i;
                if (leaves < 4 && b[0] == LEAF[0] && b[1] == LEAF[1] && bytes_eq(b, LEAF, sizeof LEAF)) {
                    u8 m[SIG]; int mok = mem_try(at + MSET_AFTER_LEAF, m, SIG);
                    leaves++;
                    out("LEAF "); outx(at, 8);
                    out(!mok ? " matrix+1cc unreadable" : bytes_eq(m, MSET, sizeof MSET) ? " matrix+1cc yes" : " matrix+1cc no");
                    if (r) {
                        out(sig_state(b, r->sig[0]) != ST_UNKNOWN ? " row yes base " : " row no base ");
                        outx(at - r->off[0], 8); if ((at - r->off[0]) & (PAGE - 1)) out(" unaligned");
                    }
                    out("\n  sig gamma  "); outhex(b, SIG); out("\n");
                    if (mok) { out("  sig matrix "); outhex(m, SIG); out("\n"); }
                }
                if (!r) continue;
                for (int s = 0; s < 2; s++) {
                    const u8 *g = r->sig[s];
                    if (rows[s] >= 4 || b[2] != g[2] || b[3] != g[3] || sig_state(b, g) == ST_UNKNOWN) continue;
                    rows[s]++;
                    out("ROWSIG "); out(which[s]); out(" "); outx(at, 8); out(" base "); outx(at - r->off[s], 8);
                    if ((at - r->off[s]) & (PAGE - 1)) out(" unaligned");
                    out(sig_state(b, g) == ST_PATCHED ? " patched\n" : "\n");
                }
            }
        }
    }
    out("LEAVES "); outd(leaves); out("\n");
    if (r) { out("ROWSIGS gamma "); outd(rows[0]); out(" matrix "); outd(rows[1]); out("\n"); }
    out("SCAN "); outd(chunks); out(" chunks "); outd(refused); out(" refused\n");
}

static void lut_census(ul base);
/* av-cam's load PA in every CXD90014 updater read (13 bodies): the census's base on a body with no row yet */
#define LUT_BASE_GUESS 0x83541000UL
static ul nex_base(void);
/* read only: never writes the setters or the ISP, never drops stop */
static void cmd_probe(void)
{
    const struct body *same;
    int ok = 0;
    g_sync = 1;
    read_body();
    out("BODY "); out(g_model[0] ? g_model : "?"); out(" "); out(g_fw[0] ? g_fw : "?"); out("\n");
    read_ram();
    out("RAM"); for (int i = 0; i < g_nram; i++) { out(" "); outx(g_ram[i][0], 8); out("-"); outx(g_ram[i][1], 8); } out("\n");
    if (g_ram_dropped || g_iomem_full) { out("RAM incomplete dropped "); outd(g_ram_dropped); out(g_iomem_full ? " iomem cut\n" : "\n"); }
    g_row = find_row(&same);
    if (!g_row) {
        out(same ? "ROW fw-differs want " : "ROW none\n"); if (same) { out(same->fw); out("\n"); }
        probe_scan(0);
        if (is_nex()) { ul nb = nex_base(); out("NEX base "); outx(nb, 8); out("\n"); if (nb) lut_census(nb); }
        else lut_census(LUT_BASE_GUESS);                  /* no row: the base every CXD90014 updater loads av-cam at */
        finish("PROBE fail", 0);
    }
    ul base;
    const struct body *fit = pick_row(0, &base);
    if (fit) g_row = fit;                                 /* none fits: the scan compares against the first row */
    if (fit) { out("ROW variant "); outd(g_variant); out("\n"); }
    out(g_row->enabled ? "ROW enabled\n" : "ROW disabled\n");
    out("ROW off "); outx(g_row->off[0], 6); out(" "); outx(g_row->off[1], 6); out(" guess "); outx(g_row->base, 8); out("\n");
    out("BASE "); outx(base, 8); out(" "); out(g_base_how); out("\n");
    if (!base) {
        probe_scan(g_row);
        ul nb = is_nex() ? nex_base() : g_row->base;          /* the row's guess; the NEX has none */
        if (nb) lut_census(nb);
        finish("PROBE fail", 0);
    }
    if (base) {
        int st[2];
        for (int i = 0; i < 2; i++) {
            u8 b[SIG];
            g_set[i] = base + g_row->off[i];
            mem_read(g_set[i], b, SIG);
            st[i] = sig_state(b, g_row->sig[i]);
            out(i ? "SETTER matrix " : "SETTER gamma "); out(state_name(st[i])); out(" "); outx(g_set[i], 8); out(" "); outhex(b, 16); out("\n");
        }
        if (is_nex()) {                                       /* where the registers are, not what they hold: pptry reads them */
            ok = st[0] != ST_UNKNOWN && st[1] != ST_UNKNOWN && nex_mmio(g_row->gamma_pa & ~(PAGE - 1)) != 0;
        } else if (st[0] != ST_UNKNOWN && st[1] != ST_UNKNOWN) {
            print_tables();
            ok = 1;                                       /* the signatures decide; the tables are information only */
            out(isp_sane() ? "ISP sane\n" : "ISP gamma over 10 bits (normal before ISP init)\n");
        }
        lut_census(base);                                 /* its own file, <dir>/lut, written before RESULT */
    }
    finish(ok ? "PROBE ok" : "PROBE fail", 0);
}

/*
 * ---- lutprobe: read only, the 3D LUT's inputs on the A6000 3.21 (research for docs/A6000_3D_LUT.md) ----
 *
 * av-cam's CC block builds the 5x9x9 YCbCr 3D LUT (Create3DLUT, VA 0x437a1d7c) from RefAdr, three int8 planes of 405
 * (dY, dCb, dCr). It scales them by Level, clamps them to [-64, 63], and writes one of two 0x654-byte output slots
 * (work+0x8c8 + 0x654*n), which the bank writer memcpys into the ISP banks. RefAdr is picked at VA 0x437a257c from one of
 * three 3D tables (or a 9x9 2D table, 0xa2 bytes per entry) whose addresses sit in av-cam's GOT. In the updater's image
 * those tables are all zero, so the camera fills them at run time. This command reads all of it and writes nothing but
 * its own files in <dir>:
 *   GOT <which> <va> [moved]                 the table each GOT slot points at (moved: not the image's address)
 *   REF <i> <va> Y|Cb|Cr nz min max, fnv     each 3D table's planes, also saved as ref<i>.bin (1215 bytes); ref2d.bin
 *   OWNER <pa> lutmode mode bufadr ...       each object whose RefAdr (+0xd4) holds one of those tables
 *   CTX <pa> ctrl work pingpong level ...    the object that owns it (+8): Level, the 6-axis bytes, the work state
 *   SLOT <n> <va> fnv                        both output slots, saved as slot<n>.bin
 *   BANK <n> <first word>                    the ISP banks' first words (MMIO, read only), and the enable register
 * Addresses and offsets are from a static reading of av-cam 3.21 (md5 ef2e3003...); the three code signatures below must
 * match before anything is read.
 */
#define AV_VA 0x43541000UL                     /* av-cam's link VA; PA = VA + (base - AV_VA) */
static const struct { ul va; u8 b[16]; } LUT_SIG[3] = {
    { 0x437a1d7c, { 0x83, 0x68, 0x2d, 0xe9, 0xf0, 0x4f, 0x04, 0x46, 0xdf, 0xf8, 0x2c, 0x57, 0x9d, 0xb0, 0x9b, 0x78 } },
    { 0x437a24fc, { 0x2d, 0xe9, 0xf7, 0x43, 0x04, 0x46, 0x87, 0x68, 0x03, 0x68, 0xac, 0x4d, 0x97, 0xf8, 0x7e, 0x90 } },
    { 0x437a2572, { 0x87, 0xf8, 0xd8, 0x20, 0x87, 0xf8, 0xd9, 0x00, 0x21, 0x68, 0xc7, 0xf8, 0xd4, 0x30, 0xcf, 0x78 } },
};
/* GOT slots of the three 3D tables and the 2D one, and where the updater's image points them */
static const struct { const char *name; ul slot, img; } LUT_GOT[4] = {
    { "3d0", 0x440227ec, 0x43f9943e }, { "3d1", 0x44021e30, 0x43f99cc2 }, { "3d2", 0x440253a4, 0x43f98d19 },
    { "2d", 0x44020a44, 0x43f98819 },
};
#define REF_BYTES (3 * 405)
#define SLOT_BYTES 0x654
#define D2_BYTES (3 * 0xa2)
#define LUT_WINDOW 0x4000000UL                 /* the scans stay within 64 MB from av-cam's base */

static ul g_off;                               /* base - the link VA (AV_VA; NEX_VA on the NEX) */
static ul va2pa(ul va) { return va + g_off; }
static ul pa2va(ul pa) { return pa - g_off; }
static ul rd32(ul va) { ul w = 0; if (!mem_try(va2pa(va), &w, 4)) return 0xffffffffUL; return w; }
static ul le32(const u8 *p) { return p[0] | p[1] << 8 | (ul)p[2] << 16 | (ul)p[3] << 24; }
static ul fnv(const u8 *p, ul n) { ul h = 2166136261UL; while (n--) { h ^= *p++; h *= 16777619UL; } return h; }

static void save(const char *name, const void *b, ul n) { if (write_file(path(g_dir, name), b, n)) out("  (save failed)\n"); }
static void out_planes(const u8 *b)
{
    static const char *const pl[3] = { " Y ", " Cb ", " Cr " };
    for (int p = 0; p < 3; p++) {
        int nz = 0, mn = 127, mx = -128;
        for (int i = 0; i < 405; i++) { int v = (signed char)b[p * 405 + i]; if (v) nz++; if (v < mn) mn = v; if (v > mx) mx = v; }
        out(pl[p]); outd(nz); out(" "); outd(mn); out(" "); outd(mx);
    }
    out(" fnv "); outx(fnv(b, REF_BYTES), 8); out("\n");
}

/* every 4-byte-aligned word in the window equal to one of want[0..n), or with n < 0 in [want[0], want[1]): up to max
 * hits (PAs) */
static ul g_window = 0x4000000UL;              /* the scans' reach from av-cam's base: LUT_WINDOW, the census less */
static int scan_words(const ul *want, int n, ul *hit, int max, ul base)
{
    static u8 buf[0x10000];
    int k = 0;
    for (int r = 0; r < g_nram && k < max; r++) {
        ul lo = g_ram[r][0] > base ? g_ram[r][0] : base, hi = g_ram[r][1] < base + g_window - 1 ? g_ram[r][1] : base + g_window - 1;
        for (ul pa = lo & ~0xffffUL; pa <= hi && k < max; pa += 0x10000) {
            if (pa < lo || pa + 0xffff > hi || !mem_try(pa, buf, 0x10000)) continue;
            for (ul i = 0; i < 0x10000 && k < max; i += 4) {
                ul w = le32(buf + i);
                if (n < 0) { if (w >= want[0] && w < want[1]) hit[k++] = pa + i; continue; }
                for (int j = 0; j < n; j++) if (w == want[j]) { hit[k++] = pa + i; break; }
            }
        }
    }
    return k;
}

/*
 * The NEX-5R, 5T and 6 (CXD4132, latest firmware 1.03, 1.01, 1.03) link av-cam at 0xc34b1000, not 0x43541000, and its
 * load address in RAM is not known from the updaters: it is found by the image's first 16 bytes (the same on all three)
 * at a page start, checked by the LUT change check's first 16 bytes at its offset in each build, and kept in <dir>/nexbase.
 * Their 3D LUT is the CXD90014's design (docs/A6000_3D_LUT.md, "The NEX"): owner RefAdr +0xa0, one work area per owner.
 */
#define NEX_VA 0xc34b1000UL
static const u8 NEX_HDR[16] = { 0x28, 0xf0, 0x8f, 0xe2, 0x4f, 0x52, 0x49, 0x4c, 0x04, 0x00, 0x00, 0x00, 0x50, 0x10, 0x4b, 0xc3 };
static const u8 NEX_CHK[16] = { 0xf0, 0xb5, 0x87, 0xb0, 0x04, 0x46, 0x01, 0x68, 0x00, 0x26, 0x07, 0x22, 0x06, 0x91, 0x05, 0x91 };
/*
 * No ctx to find by scan here: the NEX builds it on the stack for every frame, from templates in the image. The boot one
 * (tmpl) names the first live view owner at +8 and the work area at +12; the second owner is NEX_OWNER2 further on, the
 * camera swapping the two each frame (NEX-5R 1.03: file 0x33850 and 0x338a6; the owner report that showed it: 2026-12-30).
 */
#define NEX_OWNER2 0xeacUL
static const struct nex_build { const char *model, *fw; ul chk, tmpl, owner, work, live, flag; } NEX_BUILD[] = {
    { "NEX-6", "1.03", 0x3625f8, 0xc3972828, 0xc3aab0a4, 0xc3aacc4c, 0x28e1bc, 0xc3b7e224 },
    { "NEX-5R", "1.03", 0x366120, 0xc397640c, 0xc3aaef2c, 0xc3ab0ad4, 0x291cb8, 0xc3b821a4 },
    { "NEX-5T", "1.01", 0x3675b8, 0xc3977b64, 0xc3ab08fc, 0xc3ab24a4, 0x2928f0, 0xc3b83ca4 },
};
static const struct nex_build *nex_build(void)
{
    for (ul i = 0; i < sizeof NEX_BUILD / sizeof NEX_BUILD[0]; i++)
        if (streq(NEX_BUILD[i].model, g_model) && streq(NEX_BUILD[i].fw, g_fw)) return &NEX_BUILD[i];
    return 0;
}
static int is_nex(void) { return g_model[0] == 'N' && g_model[1] == 'E' && g_model[2] == 'X' && g_model[3] == '-'; }
static int nex_fits(ul base, ul chk)
{
    u8 b[16];
    return mem_try(base, b, 16) && bytes_eq(b, NEX_HDR, 16) && mem_try(base + chk, b, 16) && bytes_eq(b, NEX_CHK, 16);
}
static ul nex_base(void)
{
    const struct nex_build *nb = nex_build();
    ul cached = 0, found = 0; int n = 0;
    if (!nb) return 0;
    ul chk = nb->chk;
    if (read_file(path(g_dir, "nexbase"), &cached, sizeof cached) == (long)sizeof cached && cached && nex_fits(cached, chk))
        return cached;
    for (int k = 0; k < g_nram && n < 2; k++)
        for (ul pa = (g_ram[k][0] + PAGE - 1) & ~(PAGE - 1); pa + chk + 16 <= g_ram[k][1] && n < 2; pa += PAGE) {
            u8 b[16];
            if (!mem_try(pa, b, 16) || !bytes_eq(b, NEX_HDR, 16) || !nex_fits(pa, chk)) continue;
            found = pa; n++;
        }
    if (n != 1) return 0;
    write_file(path(g_dir, "nexbase"), &found, sizeof found);
    return found;
}
/*
 * What a page table at tab (an ARMv6/v7 first level table, 16 KB) maps va to; 0 when it does not. Sections, supersections
 * and coarse tables with large and small pages.
 */
static ul mmu_walk(ul tab, ul va)
{
    ul e;
    if (!mem_try(tab + ((va >> 20) << 2), &e, 4)) return 0;
    if ((e & 3) == 2) return e & (1UL << 18) ? (e & 0xff000000UL) | (va & 0xffffffUL) : (e & 0xfff00000UL) | (va & 0xfffffUL);
    if ((e & 3) != 1 || !mem_try((e & ~0x3ffUL) + ((va >> 12 & 0xff) << 2), &e, 4) || !(e & 3)) return 0;
    return (e & 3) == 1 ? (e & 0xffff0000UL) | (va & 0xffffUL) : (e & 0xfffff000UL) | (va & 0xfffUL);
}
/*
 * The physical address of a register page av-cam uses on the NEX. Nothing in the updaters says it, and a wrong register
 * access can hang a camera, so it is read from the page table in use: a 16 KB aligned table that maps av-cam's first 10 MB
 * to the RAM it was found in. Every such table that maps va must give the same page, outside System RAM; 0 otherwise.
 */
static ul nex_mmio(ul va)
{
    ul base = nex_base(), pa = 0; int n = 0, mapped = 0, bad = 0;
    if (!base) { out("MMU no base\n"); return 0; }
    for (int k = 0; k < g_nram; k++)
        for (ul t = (g_ram[k][0] + 0x3fff) & ~0x3fffUL; t + 0x3fff <= g_ram[k][1]; t += 0x4000) {
            int fit = 1;
            for (ul o = 0; o < 0xa00000UL && fit; o += 0x100000UL) fit = mmu_walk(t, NEX_VA + o) == base + o;
            if (!fit) continue;
            n++;
            ul p = mmu_walk(t, va);
            if (!p) continue;
            if (!mapped++) pa = p;
            else if (p != pa) bad = 1;
        }
    out("MMU tables "); outd(n); out(" mapped "); outd(mapped); out(" "); outx(va, 8); out(" -> "); outx(pa, 8);
    out(bad ? " differ\n" : pa && in_ram(pa, PAGE) ? " in RAM\n" : "\n");
    return bad || !pa || in_ram(pa, PAGE) ? 0 : pa;
}
/*
 * ---- the NEX's live view: a second image pipeline ----
 * While a mode byte is 9 (ctrl+0x81; the app's live view, by an owner's NEX-5R report of 2026-12-30: the photo came out in
 * the profile, live view did not change), av-cam feeds another block instead of the one bodies.h points at (NEX-5R 1.03
 * file 0xab154): the same 96 gamma words, packed two to a register with the first one high, at 0xF401C700 (writer: live
 * in NEX_BUILD), and the same 9 matrix values, 13 bits signed, at 0xF401C308.. (file 0x291a78). It has no 3D LUT.
 * The matrix is only read, as the style's stock. The gamma is written with the profile's, its writer frozen (an owner's NEX-5R
 * 1.03, 2026-12-30: live view turned flat, held through a photo and came back). Both need the app's live view to be
 * running (in_app). Once the app is left the writer goes back to the camera: these registers are not touched outside the
 * app, so nothing could fill them again after a sleep.
 */
#define NEX_LIVE 0xF401C000UL
#define NLG (NG / 2)
static const u8 NEX_LIVE_SIG[10] = { 0x10, 0xb5, 0x01, 0x68, 0x04, 0x46, 0x12, 0x48, 0xc0, 0x22 };
static volatile ul *nex_live(void)
{
    static volatile ul *pg; static int asked;
    if (!asked) {
        asked = 1;
        ul pa = is_nex() && in_app() ? nex_mmio(NEX_LIVE) : 0;
        if (pa) pg = map_page(pa);
    }
    return pg;
}
static long s13(ul w) { w &= 0x1fff; return w & 0x1000 ? (long)w - 0x2000 : (long)w; }
static void nex_live_unpack(volatile ul *pg, long *m)
{
    volatile ul *r = pg + (0x308 >> 2);
    m[0] = s13(r[0] >> 16); m[1] = s13(r[0]); m[2] = s13(r[1] >> 16);
    m[3] = s13(r[2] >> 16); m[4] = s13(r[2]); m[5] = s13(r[3] >> 16);
    m[6] = s13(r[4] >> 16); m[7] = s13(r[4]); m[8] = s13(r[5] >> 16);
}
/* the creative style's matrix as live view has it now; 0 when there is none to be had */
static int nex_live_matrix(long *m)
{
    volatile ul *pg = nex_live();
    if (!pg) return 0;
    nex_live_unpack(pg, m);
    return stock_usable(m);
}
static void nex_live_print(void)
{
    volatile ul *pg = nex_live(); long m[NM];
    if (!pg) return;
    volatile ul *g = pg + (0x700 >> 2);
    out("LIVE GAMMA "); for (int i = 0; i < 3; i++) { outd(g[i] >> 16); out(" "); outd(g[i] & 0xffff); out(" "); }
    out("last "); outd(g[NLG - 1] & 0xffff); out("\n");
    nex_live_unpack(pg, m);
    out("LIVE MATRIX "); for (int i = 0; i < NM; i++) { outd(m[i]); out(" "); } out("\n");
}
/* the gamma writer's address in RAM and its state; ST_UNKNOWN: not the code expected, leave it alone */
static int nex_live_writer(ul *pa)
{
    u8 b[sizeof NEX_LIVE_SIG]; ul base = nex_base(); const struct nex_build *nb = nex_build();
    if (!base || !nb || !mem_try(*pa = base + nb->live, b, sizeof b) || !bytes_eq(b + 2, NEX_LIVE_SIG + 2, sizeof b - 2)) return ST_UNKNOWN;
    return b[0] == 0x10 && b[1] == 0xb5 ? ST_ORIG : b[0] == 0x70 && b[1] == 0x47 ? ST_PATCHED : ST_UNKNOWN;
}
static void nex_live_freeze(ul pa, int on)
{
    u8 b[4] = { on ? 0x70 : 0x10, on ? 0x47 : 0xb5, 0x01, 0x68 };
    mem_at(pa);
    if (sc(SYS_write, g_mem, (long)b, 4, 0, 0) != 4) fail("write live view's gamma writer");
}
static void nex_live_try(const ul *gamma)
{
    volatile ul *pg = nex_live(); static ul orig[NLG]; ul pa; int bad = 0;
    if (!pg) { if (is_nex()) out("LIVE not mapped\n"); return; }
    int st = nex_live_writer(&pa);
    out("LIVE writer "); out(state_name(st)); out("\n");
    nex_live_print();
    if (st == ST_UNKNOWN) return;
    volatile ul *g = pg + (0x700 >> 2);
    if (st == ST_ORIG) {
        for (int i = 0; i < NLG; i++) orig[i] = g[i];
        if (write_file(path(g_dir, "pplive.bin"), orig, sizeof orig)) fail("write pplive.bin");
        nex_live_freeze(pa, 1);
    }
    for (int i = 0; i < NLG; i++) g[i] = (gamma[2 * i] & 0x3ff) << 16 | (gamma[2 * i + 1] & 0x3ff);
    for (int i = 0; i < NLG; i++) if (g[i] != ((gamma[2 * i] & 0x3ff) << 16 | (gamma[2 * i + 1] & 0x3ff))) bad++;
    out("LIVE wrote, differ "); outd(bad); out("\n");
    nex_live_print();
}
static void nex_live_back(void)
{
    static ul orig[NLG]; ul pa;
    if (!is_nex() || nex_live_writer(&pa) != ST_PATCHED) return;
    volatile ul *pg = nex_live();
    if (pg && read_file(path(g_dir, "pplive.bin"), orig, sizeof orig) == (long)sizeof orig)
        for (int i = 0; i < NLG; i++) pg[(0x700 >> 2) + i] = orig[i];
    nex_live_freeze(pa, 0);
    out("LIVE writer back\n");
    nex_live_print();
}
static ul lut_link(void) { return is_nex() ? NEX_VA : AV_VA; }

static volatile ul *mmio_ro(ul page)
{
    long fd = sc(SYS_open, (long)"/dev/mem", 0 | 0x101000 /*O_RDONLY|O_SYNC*/, 0, 0, 0);
    if (fd < 0) return 0;
    long m = sc6(SYS_mmap2, 0, PAGE, 1 /*PROT_READ*/, 1 /*MAP_SHARED*/, fd, (long)(page >> 12));
    sc(SYS_close, fd, 0, 0, 0, 0);
    return (ul)m > (ul)-4096 ? 0 : (volatile ul *)m;
}

static void cmd_lutprobe(void)
{
    static u8 b[SLOT_BYTES];
    read_body();
    out("BODY "); out(g_model[0] ? g_model : "?"); out(" "); out(g_fw[0] ? g_fw : "?"); out("\n");
    if (!streq(g_model, "ILCE-6000") || !streq(g_fw, "3.21")) finish("LUTPROBE REFUSE body", 2);
    read_ram();
    const struct body *same;
    g_row = find_row(&same);
    ul base = g_row ? find_base(g_row, 1) : 0;
    if (!g_row || !base) finish("LUTPROBE REFUSE sig", 2);
    g_off = base - AV_VA;
    out("BASE "); outx(base, 8); out(" "); out(g_base_how); out("\n");
    for (int i = 0; i < 3; i++) {
        u8 s[16];
        if (!mem_try(va2pa(LUT_SIG[i].va), s, 16) || !bytes_eq(s, LUT_SIG[i].b, 16)) {
            out("CODE "); outx(LUT_SIG[i].va, 8); out(" "); outhex(s, 16); out("\n");
            finish("LUTPROBE REFUSE build", 2);
        }
    }
    out("CODE ok\n");

    /* the tables the GOT points at */
    ul tab[4], want[8]; int nw = 0;
    for (int i = 0; i < 4; i++) {
        tab[i] = rd32(LUT_GOT[i].slot);
        out("GOT "); out(LUT_GOT[i].name); out(" "); outx(tab[i], 8); out(tab[i] != LUT_GOT[i].img ? " moved\n" : "\n");
    }
    static char name[] = "ref0.bin";
    for (int i = 0; i < 3; i++) {
        out("REF "); outd(i); out(" "); outx(tab[i], 8);
        if (!mem_try(va2pa(tab[i]), b, REF_BYTES)) { out(" unreadable\n"); continue; }
        out_planes(b);
        name[3] = '0' + i; save(name, b, REF_BYTES);
        want[nw++] = tab[i];
    }
    if (mem_try(va2pa(tab[3]), b, D2_BYTES)) { out("REF2D "); outx(tab[3], 8); out(" fnv "); outx(fnv(b, D2_BYTES), 8); out("\n"); save("ref2d.bin", b, D2_BYTES); }
    for (int k = 0; k < 3; k++) want[nw++] = tab[3] + k * 0xa2;

    /* who holds RefAdr: OWNER = r7 in Create3DLUT, its +0xd4 one of the tables */
    ul hit[8]; int nh = scan_words(want, nw, hit, 8, base), owners = 0;
    ul own[2], ownbuf[2]; int no = 0;
    for (int h = 0; h < nh; h++) {
        ul o = hit[h] - 0xd4, ov = pa2va(o); u8 f[0x100];
        if (!mem_try(o, f, sizeof f)) continue;
        owners++;
        ul ba = le32(f + 0x8c);
        out("OWNER "); outx(o, 8); out(" va "); outx(ov, 8);
        out(" refadr "); outx(le32(f + 0xd4), 8); out(" lutmode "); outx(f[0x7e], 2); out(" mode "); outd(f[0xd8]);
        out(" d9 "); outd(f[0xd9]); out(" bufadr "); outx(ba, 8); out(" n "); outd(f[0x90] | f[0x91] << 8); out(" 94 "); outd(f[0x94]); out("\n");
        /* a real one: mode 1 (3D) or 2 (2D), d9 a flag; pointer tables and the GOT around the slots fail this */
        if (no < 2 && (f[0xd8] == 1 || f[0xd8] == 2) && f[0xd9] <= 1) { own[no] = ov; ownbuf[no++] = ba; }
    }
    out("OWNERS "); outd(owners); out(" real "); outd(no); out("\n");

    /* the object that owns each: CTX = r4, +8 = OWNER, +0 = ctrl (Level at +0x23), +12 = work (output slots at +0x8c8) */
    for (int o = 0; o < no; o++) {
        ul ctx[6]; int nc = scan_words(&own[o], 1, ctx, 6, base), good = 0;
        for (int c = 0; c < nc; c++) {
            ul x = ctx[c] - 8, ctrl = rd32(pa2va(x)), work = rd32(pa2va(x + 12));
            u8 cb[0xa0], wb[0x10];
            out("CAND "); outd(o); out(" "); outx(x, 8); out(" ctrl "); outx(ctrl, 8); out(" +4 "); outx(rd32(pa2va(x + 4)), 8);
            out(" work "); outx(work, 8); out(" +16 "); outx(rd32(pa2va(x + 16)), 8); out(" +20 "); outx(rd32(pa2va(x + 20)), 8);
            int cok = mem_try(va2pa(ctrl), cb, sizeof cb), wok = mem_try(va2pa(work) + 0x8a0, wb, sizeof wb);
            out(cok ? "" : " ctrl-unreadable"); out(wok ? "\n" : " work-unreadable\n");
            if (!wok) continue;
            good++;
            out("CTX "); outd(o); out(" "); outx(x, 8);
            if (cok) {
                out(" pingpong "); outd(cb[1]); out(" c2 "); outd(cb[2]); out(" c3 "); outd(cb[3]); out(" level "); outd(cb[0x23]);
                out(" axis"); for (int i = 0x29; i <= 0x2f; i++) { out(" "); outd((signed char)cb[i]); }
                out(" c99 "); outd(cb[0x99]);
            } else out(" ctrl per call");
            out(" state "); outd(wb[0]);
            out(" blkofs"); for (int i = 0; i < 7; i++) { out(" "); outd((short)(wb[2 + 2 * i] | wb[3 + 2 * i] << 8)); } out("\n");
            static char sn[] = "slot00.bin";
            for (int s = 0; s < 2; s++) {
                ul sv = work + 0x8c8 + s * SLOT_BYTES;
                out("SLOT "); outd(o); out(" "); outd(s); out(" "); outx(sv, 8); out(sv == ownbuf[o] ? " current" : "");
                if (!mem_try(va2pa(sv), b, SLOT_BYTES)) { out(" unreadable\n"); continue; }
                out(" fnv "); outx(fnv(b, SLOT_BYTES), 8); out("\n");
                sn[4] = '0' + o; sn[5] = '0' + s; save(sn, b, SLOT_BYTES);
            }
            break;                                     /* the copies point at the same work */
        }
        if (!good) { out("CTX "); outd(o); out(" none of "); outd(nc); out("\n"); }
        if (good) {
            /* who points at the output slots (the bank writer's source, the per-frame descriptor): 32 bytes around each */
            ul sw[2] = { rd32(pa2va(ctx[0] - 8 + 12)) + 0x8c8, rd32(pa2va(ctx[0] - 8 + 12)) + 0x8c8 + 2 * SLOT_BYTES }, sh[16];
            int ns = scan_words(sw, -1, sh, 16, base);
            for (int i = 0; i < ns; i++) {
                u8 z[0x40];
                out("SLOTREF "); outx(sh[i], 8); out(" va "); outx(pa2va(sh[i]), 8); out(" -> "); outx(rd32(pa2va(sh[i])), 8);
                if (mem_try(sh[i] - 0x20, z, sizeof z)) { out(" ctx "); outhex(z, sizeof z); }
                out("\n");
            }
            out("SLOTREFS "); outd(ns); out("\n");
            /* copies of slot 0 elsewhere: its first 32 non-zero bytes, at any 4-byte-aligned place */
            static u8 sl[SLOT_BYTES], cb2[0x10000 + 64];
            ul so = 0, sva = sw[0];
            if (mem_try(va2pa(sva), sl, SLOT_BYTES)) {
                while (so + 32 <= SLOT_BYTES && !(sl[so] | sl[so + 1] | sl[so + 2])) so += 4;
                int nf = 0;
                for (int r = 0; r < g_nram && nf < 12; r++) {
                    ul lo = g_ram[r][0] > base ? g_ram[r][0] : base, hi = g_ram[r][1] < base + LUT_WINDOW - 1 ? g_ram[r][1] : base + LUT_WINDOW - 1;
                    for (ul pa = lo & ~0xffffUL; pa <= hi && nf < 12; pa += 0x10000) {
                        if (pa < lo || pa + 0x10000 + 31 > hi || !mem_try(pa, cb2, 0x10000 + 32)) continue;
                        for (ul i = 0; i < 0x10000 && nf < 12; i += 4) {
                            if (cb2[i] != sl[so] || !bytes_eq(cb2 + i, sl + so, 32)) continue;
                            ul at = pa + i - so;
                            u8 full[SLOT_BYTES]; int same = mem_try(at, full, SLOT_BYTES) && bytes_eq(full, sl, SLOT_BYTES);
                            out("COPY "); outx(at, 8); out(" va "); outx(pa2va(at), 8); out(same ? " full\n" : " partial\n"); nf++;
                        }
                    }
                }
                out("COPIES "); outd(nf); out(" at +"); outd(so); out("\n");
            }
        }
    }

    /* the ISP side, read only: the enable register and each bank's first word */
    volatile ul *e = mmio_ro(0xF3215000UL), *k = mmio_ro(0xF3217000UL);
    if (e) { out("BANK enable "); outx(e[0xd40 >> 2], 8); out("\n"); }
    if (k) {
        static const ul off[8] = { 0x000, 0x200, 0x300, 0x400, 0x500, 0x600, 0x700, 0x800 };
        for (int i = 0; i < 8; i++) { out("BANK "); outd(i); out(" "); outx(k[off[i] >> 2], 8); out(" "); outx(k[(off[i] >> 2) + 1], 8); out("\n"); }
    }
    finish(owners ? "LUTPROBE ok" : "LUTPROBE partial", 0);
}

/*
 * ---- lut census: read only, part of `rlisp probe` on every body (the colour mixer's data for bodies other than the A6000) ----
 *
 * Writes <dir>/lut, which the bug report carries as its LUT section. Every updater ships its stock REF0 in Backup unit
 * 0x00030004: one table on every ILCE body (A5000 to A7S II), another on the RX100 III/IV/V, all zeros on the HX60. The
 * census finds the camera's REF0 by a 16-byte run of a stock table and its hash, and also reads the address a static
 * reading of the body's updater av-cam gives (the LUT controller's second GOT literal), which is the only way on the HX60:
 *   STATIC <va> fnv <h> [stock]        the updater's REF0 address for this model and firmware
 *   REF <pa> va <va> fnv <h> [stock]   each hit; stock: all 1215 bytes are a stock table
 *   PTR <pa> va <va> +4 <kind> +5 <f>  every word in av-cam's first 20 MB pointing at a hit, 0x10 bytes before, 0x10 after
 * The anchor pass runs only when the static address holds no stock table: /dev/mem reads of av-cam's RAM are slow (on the
 * A6000 the first version, with three 64 MB passes, ran past the app's 60 s wait). Each stage prints its time in ms.
 *   OWNER <k> <pa> va <va> lutmode <m> kind <n>   a pointer at RefAdr offset k (0xbc, 0xc4, 0xd4, 0xdc or 0xe0, by
 *                                      av-cam build; kind sits at RefAdr+4, LutMode at RefAdr-0x56) whose owner start has
 *                                      a word pointing at it; the owner's 0x100 bytes follow as OBYTES
 *   CTX <pa> va <va> ctrl <c> work <w> the object pointing at that owner (+8), its +0..+0x20; then ctrl's first 0xb0 bytes
 *                                      and three windows of work (0x380, 0x880, 0xf80; the LUT state and cache bytes sit
 *                                      in one of them, by build)
 *   LIVE ...                           the same owner and work bytes 500 ms later: the offsets that changed
 * Nothing here reads MMIO: the ISP banks' addresses are only known on the A6000.
 */
/* the stock tables: where in the 1215 bytes the anchor sits, the anchor (unique in its table), the whole table's FNV-1a */
static const struct { ul at; u8 b[16]; ul fnv; } LUT_STOCK[2] = {
    { 1113, { 0x00, 0xfa, 0xea, 0x01, 0x03, 0x05, 0x04, 0x00, 0xfc, 0xf9, 0xf8, 0xf1, 0x06, 0x09, 0x0a, 0x07 }, 0x71e4ba3dUL },  /* ILCE */
    { 469, { 0x00, 0x00, 0x00, 0xfd, 0xf9, 0xed, 0xdf, 0x00, 0x00, 0x00, 0x00, 0xfe, 0xfb, 0xf6, 0xee, 0xe2 }, 0x4c5f7ff5UL },   /* RX100 III-V */
};
#define LUT_CENSUS_WINDOW 0x1400000UL     /* 20 MB: every updater's av-cam is under 13.3 MB; the A6000's LUT objects end by 11.2 MB */
#define LUT_ZERO_FNV 0xb3982747UL              /* 1215 zero bytes: the HX60's stock table */
/* REF0 in each updater's av-cam (VA at the A6000's link address): static, checked by reading it */
static const struct { const char *model, *fw; ul va; } LUT_STATIC[] = {
    { "ILCE-6000", "3.21", 0x43f9943e }, { "ILCE-5000", "1.10", 0x43e6a491 }, { "ILCE-5100", "3.10", 0x43f701a2 },
    { "ILCE-6300", "2.01", 0x44151dda }, { "ILCE-6500", "1.06", 0x441c9fce }, { "ILCE-7", "3.20", 0x43f1a172 },
    { "ILCE-7R", "3.20", 0x43efac59 }, { "ILCE-7S", "3.20", 0x43fa35e7 }, { "ILCE-7M2", "4.01", 0x440373a6 },
    { "ILCE-7RM2", "4.01", 0x4415d18b }, { "ILCE-7SM2", "3.01", 0x440fe1f5 }, { "DSC-RX100M3", "2.00", 0x43f215cf },
    { "DSC-RX100M4", "2.00", 0x440db978 }, { "DSC-RX100M5", "2.00", 0x441c01cc }, { "DSC-HX60V", "2.10", 0x43ea05f1 },
    { "DSC-HX60", "2.10", 0x43ea05f1 },
    { "NEX-6", "1.03", 0xc3a9b7c4 }, { "NEX-5R", "1.03", 0xc3a9f64c }, { "NEX-5T", "1.01", 0xc3aa101c },   /* .bss: Backup fills it */
};
static int lut_stock(ul h) { return h == LUT_STOCK[0].fnv || h == LUT_STOCK[1].fnv || h == LUT_ZERO_FNV; }
#define NREFADR 6
static const ul LUT_REFADR[NREFADR] = { 0xd4, 0xdc, 0xe0, 0xc4, 0xbc, 0xa0 };   /* 0xa0: the NEX-5R, 5T and 6 */
static const ul LUT_WORKWIN[3][2] = { { 0x380, 0x40 }, { 0x880, 0x60 }, { 0xf80, 0x60 } };

#define SYS_clock_gettime 263
static long now_ms(void) { long t[2] = { 0, 0 }; sc(SYS_clock_gettime, 1 /*CLOCK_MONOTONIC*/, (long)t, 0, 0, 0); return t[0] * 1000 + t[1] / 1000000; }
static void nap_ms(long ms) { long t[2] = { ms / 1000, (ms % 1000) * 1000000L }; sc(SYS_nanosleep, (long)t, 0, 0, 0, 0); }

struct census_obj { ul owner, ctx, work; u8 o[0x100], w[3][0x60]; };

static void census_dump(const char *tag, ul pa, ul n)
{
    u8 b[0x100];
    if (n > sizeof b) n = sizeof b;
    out(tag); outx(pa2va(pa), 8);
    if (mem_try(pa, b, n)) { out(" "); outhex(b, n); } else out(" unreadable");
    out("\n");
}
static void census_diff(const char *tag, ul at, const u8 *a, const u8 *b, ul n)
{
    int k = 0;
    out(tag); outx(at, 8);
    for (ul i = 0; i < n; i++) if (a[i] != b[i]) { if (k++ < 24) { out(" +"); outx(i, 3); out(":"); outx(a[i], 2); out(">"); outx(b[i], 2); } }
    if (k > 24) { out(" ... "); outd(k); }
    if (!k) out(" same");
    out("\n");
}
static void census_work(struct census_obj *c, int fill)
{
    for (int i = 0; i < 3; i++) {
        u8 *dst = c->w[i], tmp[0x60];
        if (!mem_try(va2pa(c->work + LUT_WORKWIN[i][0]), fill ? dst : tmp, LUT_WORKWIN[i][1])) {
            if (fill) for (ul j = 0; j < LUT_WORKWIN[i][1]; j++) dst[j] = 0;
            continue;
        }
        if (!fill) { out("LIVE work+"); outx(LUT_WORKWIN[i][0], 3); census_diff(" ", c->work + LUT_WORKWIN[i][0], dst, tmp, LUT_WORKWIN[i][1]); }
    }
}
/* the av-cam build the mixer writes to (lut_check's body and code signatures), g_off set: its REF0 at STATIC may be
 * mixed, so not stock there doesn't mean moved */
/*
 * Every body but the A6000: the mixer writes REF0 at the body's STATIC address (the updater's, LUT_STATIC) once it finds
 * the owner the camera builds its LUT from, the way the census does: a word pointing at REF0 with kind 1 (3D) at +4 is an
 * owner's RefAdr, at one of LUT_REFADR's offsets, and the owner is real when a ctx points at it (+8) and its LutMode
 * (RefAdr-0x56) is 00; the ctx's next word (+12) is the work area the rebuild triggers live in (LUT_TRIG). The owner,
 * RefAdr offset and work found are kept in <dir>/owner and checked again before each use, so the scan runs once.
 * A plain off/on is only a suspend and rebuilds nothing (A6300 report, dev.30); whether a cold start builds from a REF0
 * saved at power-off (Backup unit 0x00030004, seen on the A6000) is the LUT test's question.
 * Seen on the A6300 2.01 (owner report 2026-12-17): owner 4402ef20, RefAdr +e0, ctx 441bc1fc and 44260bfc.
 */
static ul lut_static(void)
{
    for (ul i = 0; i < sizeof LUT_STATIC / sizeof LUT_STATIC[0]; i++)
        if (streq(LUT_STATIC[i].model, g_model) && streq(LUT_STATIC[i].fw, g_fw)) return LUT_STATIC[i].va;
    return 0;
}
static int lut_owner_ok(ul owner, ul k, ul ref0)
{
    u8 o[0x100];
    if (k < 0x56 || k + 8 > sizeof o || !mem_try(va2pa(owner), o, sizeof o)) return 0;
    return le32(o + k) == ref0 && o[k + 4] == 1 && o[k - 0x56] == 0;
}
/*
 * The NEX's owner and work area: the build's own, once the template in RAM names the same two. Which table the owner
 * holds right now (RefAdr, kind, LutMode) is printed for the report and never a reason to refuse: REF0's address comes
 * from the Backup unit table, and the LUT test asks whether the picture is built from it.
 */
static ul nex_owner(ul ref0, ul *kk, ul *wk)
{
    const struct nex_build *nb = nex_build();
    if (!nb || rd32(nb->tmpl + 8) != nb->owner || rd32(nb->tmpl + 12) != nb->work) return 0;
    ul found = nb->owner;
    for (int i = 1; i >= 0; i--) {
        ul ow = nb->owner + (ul)i * NEX_OWNER2; u8 o[0xa8];
        out("NEX owner "); outx(ow, 8);
        if (!mem_try(va2pa(ow), o, sizeof o)) { out(" unreadable\n"); continue; }
        out(" ref "); outx(le32(o + 0xa0), 8); out(" kind "); outd(o[0xa4]); out(" mode "); outx(o[0x4a], 2);
        out(" type "); outd(o[2]); out(" pub "); outx(le32(o + 0x58), 8); out("\n");
        if (lut_owner_ok(ow, 0xa0, ref0)) found = ow;
    }
    *kk = 0xa0; *wk = nb->work;
    return found;
}
/*
 * the owner of REF0 at va ref0, or 0; *kk its RefAdr offset, *wk the work area of the ctx that points at it (the word
 * after the owner in the ctx: ctx+8 owner, ctx+12 work). keep: read and write <dir>/owner (needs g_off); a file of
 * another size (an older helper's, without the work area) is scanned again.
 */
static ul lut_find_owner(ul ref0, ul base, ul *kk, ul *wk, int keep)
{
    ul c2[3];
    if (is_nex()) return nex_owner(ref0, kk, wk);
    if (keep && read_file(path(g_dir, "owner"), c2, sizeof c2) == sizeof c2 && lut_owner_ok(c2[0], c2[1], ref0)
        && rd32(c2[2]) != 0xffffffffUL) {
        *kk = c2[1]; *wk = c2[2]; return c2[0];
    }
    ul win = g_window, found = 0; g_window = LUT_CENSUS_WINDOW;
    ul ptr[16]; int np = scan_words(&ref0, 1, ptr, 16, base);
    ul cand[16 * NREFADR]; int nc = 0;
    for (int p = 0; p < np; p++) {
        u8 z[2];
        if (!mem_try(ptr[p] + 4, z, 2) || z[0] != 1 || z[1] > 1) continue;
        for (int k = 0; k < NREFADR; k++) cand[nc++] = pa2va(ptr[p]) - LUT_REFADR[k];
    }
    ul ctx[16]; int nx = nc ? scan_words(cand, nc, ctx, 16, base) : 0;
    for (int x = 0; x < nx && !found; x++) {
        ul ov = rd32(pa2va(ctx[x]));
        for (int c = 0; c < nc; c++)
            if (cand[c] == ov && lut_owner_ok(ov, LUT_REFADR[c % NREFADR], ref0)) {
                found = ov; *kk = LUT_REFADR[c % NREFADR]; *wk = rd32(pa2va(ctx[x]) + 4); break;
            }
    }
    g_window = win;
    if (found && keep) { c2[0] = found; c2[1] = *kk; c2[2] = *wk; write_file(path(g_dir, "owner"), c2, sizeof c2); }
    return found;
}
static int lut_mixer_build(void)
{
    if (!streq(g_model, "ILCE-6000") || !streq(g_fw, "3.21")) return 0;
    for (int i = 0; i < 3; i++) {
        u8 s[16];
        if (!mem_try(va2pa(LUT_SIG[i].va), s, 16) || !bytes_eq(s, LUT_SIG[i].b, 16)) return 0;
    }
    return 1;
}
static void lut_census(ul base)
{
    static u8 buf[0x10000 + 16], ref[REF_BYTES];
    static struct census_obj obj[4];
    ul hits[4]; int nh = 0, no = 0;

    /* written as lut.new and renamed when complete: a second probe (the app resends a command the shell seems to have
     * dropped) then never empties a finished lut while the app reads it */
    long fd = sc(SYS_open, (long)path(g_dir, "lut.new"), 1 | 0100 | 01000, 0666, 0, 0);
    if (fd < 0) { out("LUT census cannot write\n"); return; }
    long keep = g_log, t0 = now_ms(); g_log = fd; sc(SYS_fchmod, fd, 0666, 0, 0, 0);
    int have_static = 0;
    g_off = base - lut_link();
    g_window = LUT_CENSUS_WINDOW;
    out("LUT census base "); outx(base, 8); out(" off "); outx(g_off, 8); out(" window "); outx(g_window, 8); out("\n");

    /* the updater's address for it, read back */
    for (ul i = 0; i < sizeof LUT_STATIC / sizeof LUT_STATIC[0]; i++) {
        if (!streq(LUT_STATIC[i].model, g_model) || !streq(LUT_STATIC[i].fw, g_fw)) continue;
        ul va = LUT_STATIC[i].va;
        out("STATIC "); outx(va, 8);
        if (!mem_try(va2pa(va), ref, REF_BYTES)) { out(" unreadable\n"); break; }
        ul h = fnv(ref, REF_BYTES);
        out(" fnv "); outx(h, 8); out(lut_stock(h) ? " stock" : ""); out_planes(ref);
        ul k, w;
        hits[nh++] = va; have_static = lut_stock(h) || lut_mixer_build() || lut_find_owner(va, base, &k, &w, 0);
        break;
    }

    /* the camera's REF0 when the static address doesn't hold it: no address for this body, unreadable, or not stock on a
     * build the mixer doesn't know (another av-cam build moves the table). On the mixer's own build a REF0 that isn't
     * stock is the mix, so no scan: a report with MIX on stays fast. Else a stock table's anchor at any byte, then the
     * whole table read back and hashed (a byte-wise pass; /dev/mem reads of av-cam's RAM are slow, so only when needed) */
    for (int r = 0; r < g_nram && nh < 4 && !have_static; r++) {
        ul lo = g_ram[r][0] > base ? g_ram[r][0] : base, hi = g_ram[r][1] < base + g_window - 1 ? g_ram[r][1] : base + g_window - 1;
        for (ul pa = lo & ~0xffffUL; pa <= hi && nh < 4; pa += 0x10000) {
            if (pa < lo || pa + 0x10000 + 15 > hi || !mem_try(pa, buf, 0x10000 + 16)) continue;
            for (ul i = 0; i < 0x10000 && nh < 4; i++) {
                if (buf[i] || (buf[i + 1] != LUT_STOCK[0].b[1] && buf[i + 1] != LUT_STOCK[1].b[1])) continue;   /* both start 00 */
                int t = bytes_eq(buf + i, LUT_STOCK[0].b, 16) ? 0 : bytes_eq(buf + i, LUT_STOCK[1].b, 16) ? 1 : -1;
                if (t < 0) continue;
                ul at = pa + i - LUT_STOCK[t].at, dup = 0;
                for (int j = 0; j < nh; j++) if (hits[j] == pa2va(at)) dup = 1;
                if (dup || !mem_try(at, ref, REF_BYTES)) continue;
                ul h = fnv(ref, REF_BYTES);
                hits[nh++] = pa2va(at);
                out("REF "); outx(at, 8); out(" va "); outx(pa2va(at), 8); out(" fnv "); outx(h, 8); out(lut_stock(h) ? " stock" : "");
                out_planes(ref);
            }
        }
    }
    out("REFS "); outd(nh); out(" ms "); outd(now_ms() - t0); out("\n");
    if (!nh) goto done;

    /* who points at them: the GOT slot, the owners' RefAdr, anything else */
    ul ptr[16]; int np = scan_words(hits, nh, ptr, 16, base);
    ul cand[16 * NREFADR]; int nc = 0;
    for (int p = 0; p < np; p++) {
        u8 z[0x24];
        int ok = mem_try(ptr[p] - 0x10, z, sizeof z);
        out("PTR "); outx(ptr[p], 8); out(" va "); outx(pa2va(ptr[p]), 8);
        if (ok) { out(" +4 "); outd(z[0x14]); out(" +5 "); outd(z[0x15]); out(" around "); outhex(z, sizeof z); }
        out("\n");
        if (ok && (z[0x14] == 1 || z[0x14] == 2) && z[0x15] <= 1)            /* kind 1 (3D) or 2 (2D), then a flag */
            for (int k = 0; k < NREFADR && nc < (int)(sizeof cand / sizeof cand[0]); k++) cand[nc++] = pa2va(ptr[p]) - LUT_REFADR[k];
    }
    out("PTRS "); outd(np); out(" ms "); outd(now_ms() - t0); out("\n");

    /* the owners: an owner start some ctx points at (ctx+8), for whichever RefAdr offset this build uses */
    ul ctx[16]; int nx = nc ? scan_words(cand, nc, ctx, 16, base) : 0;
    for (int x = 0; x < nx && no < 4; x++) {
        ul ov = rd32(pa2va(ctx[x])), cpa = ctx[x] - 8, k = 0;
        for (int c = 0; c < nc; c++) if (cand[c] == ov) { k = LUT_REFADR[c % NREFADR]; break; }
        struct census_obj *c = &obj[no];
        if (!mem_try(va2pa(ov), c->o, sizeof c->o)) continue;
        c->owner = ov; c->ctx = pa2va(cpa); c->work = rd32(c->ctx + 12);
        no++;
        out("OWNER "); outx(k, 2); out(" "); outx(va2pa(ov), 8); out(" va "); outx(ov, 8);
        if (k) { out(" lutmode "); outx(c->o[k - 0x56], 2); out(" kind "); outd(c->o[k + 4]); }
        out("\n");
        out("OBYTES "); outhex(c->o, sizeof c->o); out("\n");
        out("CTX "); outx(cpa, 8); out(" va "); outx(c->ctx, 8); out(" ctrl "); outx(rd32(c->ctx), 8); out(" work "); outx(c->work, 8); out("\n");
        census_dump("CBYTES ", cpa, 0x20);
        census_dump("CTRL ", va2pa(rd32(c->ctx)), 0xb0);
        census_work(c, 1);
        for (int i = 0; i < 3; i++) { out("WORK+"); outx(LUT_WORKWIN[i][0], 3); out(" "); outhex(c->w[i], LUT_WORKWIN[i][1]); out("\n"); }
    }
    out("OWNERS "); outd(no); out(" of "); outd(nx); out(" ms "); outd(now_ms() - t0); out("\n");

    /* the same bytes half a second later: what live view moves */
    if (no) {
        nap_ms(500);
        for (int i = 0; i < no; i++) {
            u8 o2[0x100];
            if (mem_try(va2pa(obj[i].owner), o2, sizeof o2)) census_diff("LIVE owner ", obj[i].owner, obj[i].o, o2, sizeof o2);
            census_work(&obj[i], 0);
        }
    }
done:
    out("LUT census end ms "); outd(now_ms() - t0); out("\n");
    g_window = LUT_WINDOW;
    sc(SYS_fsync, fd, 0, 0, 0, 0);                    /* on the card before an owner plugs in USB */
    sc(SYS_close, fd, 0, 0, 0, 0);
    g_log = keep;
    static char from[256];
    const char *f = path(g_dir, "lut.new"); int i = 0;
    while (f[i] && i < 255) { from[i] = f[i]; i++; }
    from[i] = 0;
    long r = sc(SYS_rename, (long)from, (long)path(g_dir, "lut"), 0, 0, 0);
    out(r ? "LUT census rename failed\n" : "LUT census ok ms "); if (!r) { outd(now_ms() - t0); out("\n"); }
}


/*
 * ---- luttrig / lutload: the 3D LUT experiment on the A6000 3.21 (RAM only; writes, unlike lutprobe) ----
 *
 * The LUT controller (VA 0x437a24fc) moves on to Create3DLUT only when its change check (0x437a1a7c) finds a control
 * value that differs from the copy it cached in the work area. luttrig flips one cached byte (work+idx+0x8c4, the copy
 * of ctrl+0x30), so the camera's next pass sees a change, writes the cache back itself and rebuilds the LUT from REF0.
 * It then watches for 20 s and prints every change: the cache byte, the state (work+0x8a0), the owner's published slot
 * (+0x8c, +0x90, +0x94), both slots and a bank word. When the camera never writes the cache back, luttrig puts the
 * original byte back itself.
 *
 *   rlisp luttrig <dir>          trigger a rebuild with the tables as they are
 *   rlisp lutload <dir> <file>   write <dir>/<file> (1215 int8 bytes, planes Y Cb Cr, each in [-64, 63]) into REF0 as it
 *                                is, then make the camera rebuild the way lutmix does: OK within about 100 ms, or LUT
 *                                NOTRIGGER. The app's chart run (LutChart) loads its tables with it and reads the "LUT
 *                                loaded" line to know which one went in. The first lutload saves the camera's own table
 *                                to <dir>/orig0.bin, from the helper's copy and never from REF0, which may hold a mix or
 *                                a test table; "lutload <dir> orig0.bin" puts it back. A body whose own table we don't
 *                                carry is refused: nothing could undo the load.
 * Owner and work area are the ones lutprobe found (av-cam's .bss, fixed for this build); both are checked first.
 */
#define LUT_OWNER0 0x43ea0788UL
#define LUT_CTX0 0x43ff3760UL

/*
 * What makes each body rebuild its 3D LUT, from its updater's av-cam (tools/lut-bodies.py; docs/A6000_3D_LUT.md,
 * "The trigger on every body"). The LUT controller runs a state machine at work+state: in state 0 it calls the change
 * check, which compares control bytes with copies it caches at work+idx+c, work+idx+a, ... (idx = owner byte ib) and
 * starts a rebuild from REF0 when one differs. So a flipped cached copy (c, then a) makes the camera rebuild and write
 * the copy back, and so does setting the state to 1 (Create). The A6500's copies also move by 2*ctrl[0xe0], tried as
 * +step (the RX100 V's by 2*ctrl[0xe4]). Only the A6000's c is proven on a camera; luttry tries each one and the owner
 * says which shows.
 */
static const struct lut_trig { const char *model, *fw; unsigned short state, c, a; u8 ib, step; } LUT_TRIG[] = {
    { "ILCE-6000", "3.21", 0x8a0, 0x8c4, 0x8c2, 5, 0 }, { "ILCE-5100", "3.10", 0x8a0, 0x8c4, 0x8c2, 5, 0 },
    { "ILCE-7S", "3.20", 0x8a0, 0x8c4, 0x8c2, 5, 0 }, { "ILCE-7M2", "4.01", 0x8a0, 0x8c4, 0x8c2, 5, 0 },
    { "DSC-HX60V", "2.10", 0x8a0, 0x8c4, 0x8c2, 5, 0 }, { "DSC-HX60", "2.10", 0x8a0, 0x8c4, 0x8c2, 5, 0 },
    { "DSC-RX100M3", "2.00", 0x8a0, 0x8c4, 0x8c2, 5, 0 },
    { "ILCE-7", "3.20", 0x89c, 0x8c0, 0x8be, 5, 0 }, { "ILCE-7R", "3.20", 0x89c, 0x8c0, 0x8be, 5, 0 },
    { "ILCE-5000", "1.10", 0x89c, 0x8c0, 0x8be, 5, 0 },
    { "ILCE-6300", "2.01", 0xfac, 0xfd0, 0xfce, 5, 0 },
    { "ILCE-7RM2", "4.01", 0xf90, 0xfb4, 0xfb2, 5, 0 }, { "DSC-RX100M4", "2.00", 0xf90, 0xfb4, 0xfb2, 5, 0 },
    { "ILCE-7SM2", "3.01", 0xfa0, 0xfc4, 0xfc2, 5, 0 },
    { "ILCE-6500", "1.06", 0x1094, 0x10cc, 0x10c8, 6, 2 }, { "DSC-RX100M5", "2.00", 0x1094, 0x10cc, 0x10c8, 6, 2 },
    /* the NEX: one work area per owner (ib 0xff: no index), state +0x830, copies of ctrl+0x26 at +0x84a, ctrl+0x34 at +0x84b */
    { "NEX-6", "1.03", 0x830, 0x84a, 0x84b, 0xff, 0 }, { "NEX-5R", "1.03", 0x830, 0x84a, 0x84b, 0xff, 0 },
    { "NEX-5T", "1.01", 0x830, 0x84a, 0x84b, 0xff, 0 },
};
/* a body whose updater we haven't read (RX1R II, RX10 III, HX90, WX500 have none, or other firmware): lut_cand tries every layout */
static const struct lut_trig LUT_TRIG_GUESS = { "?", "?", 0x8a0, 0x8c4, 0x8c2, 5, 0 };
static const struct lut_trig *lut_trig(void)
{
    for (ul i = 0; i < sizeof LUT_TRIG / sizeof LUT_TRIG[0]; i++)
        if (streq(LUT_TRIG[i].model, g_model) && streq(LUT_TRIG[i].fw, g_fw)) return &LUT_TRIG[i];
    return &LUT_TRIG_GUESS;
}

static ul g_owner, g_work, g_ref0, g_idx;
/*
 * REF0 on a body with no updater address for it (RX1R II, RX10 III, HX90, WX500, other firmware): the census's anchor
 * scan for a stock table whose address an owner's RefAdr holds. Found once, while REF0 is still stock, and kept in
 * <dir>/ref0 with which table it was (0 ILCE, 1 RX100), since the mix no longer matches an anchor. An all-zero stock
 * table (the HX60's) has no anchor: such a body is refused.
 */
static int g_stock_t = -1;
static ul lut_find_ref0(ul base)
{
    static u8 buf[0x10000 + 16], ref[REF_BYTES];
    ul c[2], k, w;
    if (read_file(path(g_dir, "ref0"), c, sizeof c) == (long)sizeof c && c[1] < 2 && lut_find_owner(c[0], base, &k, &w, 1)) {
        g_stock_t = (int)c[1]; return c[0];
    }
    ul win = g_window; g_window = LUT_CENSUS_WINDOW;
    for (int r = 0; r < g_nram; r++) {
        ul lo = g_ram[r][0] > base ? g_ram[r][0] : base, hi = g_ram[r][1] < base + g_window - 1 ? g_ram[r][1] : base + g_window - 1;
        for (ul pa = lo & ~0xffffUL; pa <= hi; pa += 0x10000) {
            if (pa < lo || pa + 0x10000 + 15 > hi || !mem_try(pa, buf, 0x10000 + 16)) continue;
            for (ul i = 0; i < 0x10000; i++) {
                if (buf[i] || (buf[i + 1] != LUT_STOCK[0].b[1] && buf[i + 1] != LUT_STOCK[1].b[1])) continue;
                int t = bytes_eq(buf + i, LUT_STOCK[0].b, 16) ? 0 : bytes_eq(buf + i, LUT_STOCK[1].b, 16) ? 1 : -1;
                if (t < 0) continue;
                ul at = pa + i - LUT_STOCK[t].at;
                if (!mem_try(at, ref, REF_BYTES) || fnv(ref, REF_BYTES) != LUT_STOCK[t].fnv) continue;
                if (!lut_find_owner(pa2va(at), base, &k, &w, 1)) continue;
                g_window = win; g_stock_t = t; c[0] = pa2va(at); c[1] = (ul)t;
                write_file(path(g_dir, "ref0"), c, sizeof c);
                return c[0];
            }
        }
    }
    g_window = win;
    return 0;
}
static void lut_check(void)
{
    read_body();
    int a6000 = streq(g_model, "ILCE-6000") && streq(g_fw, "3.21");
    ul ref0 = lut_static();
    read_ram();
    const struct body *same;
    g_row = find_row(&same);
    ul base = g_row && !is_nex() ? find_base(g_row, 1) : 0;   /* the NEX has its own search, below */
    if (a6000 && !base) finish("LUT REFUSE sig", 2);
    if (!base) base = g_row ? g_row->base : LUT_BASE_GUESS;   /* the owner pointing at REF0 decides below */
    if (is_nex() && !(base = nex_base())) finish("LUT REFUSE base", 2);
    g_off = base - lut_link();
    if (is_nex()) { out("NEX base "); outx(base, 8); out("\n"); }
    if (!a6000 && !ref0 && (is_nex() || !(ref0 = lut_find_ref0(base)))) finish("LUT REFUSE ref0", 2);
    if (!a6000) {                                      /* the owner and work found at run time; the trigger is luttry's question */
        ul k = 0, w = 0;
        g_owner = lut_find_owner(ref0, base, &k, &w, 1);
        if (!g_owner) finish("LUT REFUSE owner", 2);
        u8 o[0x10];
        u8 ib = lut_trig()->ib;
        g_ref0 = ref0; g_work = w; g_idx = ib < sizeof o && mem_try(va2pa(g_owner), o, sizeof o) ? o[ib] : 0;
        out("LUT owner "); outx(g_owner, 8); out(" refadr +"); outx(k, 2); out(" ref0 "); outx(g_ref0, 8);
        out(" work "); outx(g_work, 8); out(" idx "); outd((long)g_idx); out("\n");
        return;
    }
    for (int i = 0; i < 3; i++) {
        u8 s[16];
        if (!mem_try(va2pa(LUT_SIG[i].va), s, 16) || !bytes_eq(s, LUT_SIG[i].b, 16)) finish("LUT REFUSE build", 2);
    }
    g_ref0 = rd32(LUT_GOT[0].slot);
    g_owner = LUT_OWNER0;
    if (rd32(LUT_CTX0 + 8) != g_owner) finish("LUT REFUSE ctx", 2);
    g_work = rd32(LUT_CTX0 + 12);
    u8 o[0x100];
    if (!mem_try(va2pa(g_owner), o, sizeof o)) finish("LUT REFUSE owner", 2);
    if (le32(o + 0xd4) != g_ref0 || o[0xd8] != 1 || o[0x7e] != 0) finish("LUT REFUSE owner state", 2);
    g_idx = o[5];
    out("LUT owner "); outx(g_owner, 8); out(" work "); outx(g_work, 8); out(" ref0 "); outx(g_ref0, 8); out(" idx "); outd(g_idx); out("\n");
}
/*
 * Writes n bytes at pa. The bytes go through a stack buffer, 256 at a time: from the app, a write(2) of a static buffer
 * straight to REF0 came back EFAULT (-14), the kernel failing to read our own source, while the same write worked
 * before main's larger static buffers moved it. If a chunk still fails, the rest is stored through a cached mmap of the
 * pages instead. Every caller reads its bytes back.
 */
static void mem_put(ul pa, const void *b, ul n)
{
    if (!in_ram(pa, n)) fail("write outside System RAM");
    const u8 *s = b;
    ul done = 0; long r = 0;
    while (done < n) {
        volatile u8 c[256]; ul k = n - done < sizeof c ? n - done : sizeof c;
        for (ul i = 0; i < k; i++) c[i] = s[done + i];
        mem_at(pa + done);
        r = sc(SYS_write, g_mem, (long)c, k, 0, 0);
        if (r != (long)k) break;
        done += k;
    }
    if (done == n) return;
    out("WRITE pa "); outx(pa + done, 8); out(" n "); outd((long)(n - done)); out(" ret "); outd(r); out(", trying mmap\n");
    ul first = (pa + done) & ~(PAGE - 1), len = ((pa + n - 1) & ~(PAGE - 1)) - first + PAGE;
    long fd = sc(SYS_open, (long)"/dev/mem", 2 /*O_RDWR, cached*/, 0, 0, 0);
    long m = fd < 0 ? fd : sc6(SYS_mmap2, 0, (long)len, 3 /*PROT_READ|PROT_WRITE*/, 1 /*MAP_SHARED*/, fd, (long)(first >> 12));
    if (fd >= 0) sc(SYS_close, fd, 0, 0, 0, 0);
    if (fd >= 0 && (ul)m <= (ul)-4096) {
        volatile u8 *p = (volatile u8 *)m + (pa + done - first);
        for (ul i = done; i < n; i++) p[i - done] = s[i];
        sc(SYS_munmap, m, (long)len, 0, 0, 0);
        out("WRITE mmap ok\n");
        return;
    }
    out("WRITE mmap ret "); outd(m); out("\n");
    char e[48] = "write /dev/mem ret "; int i = 19; ul v = r < 0 ? (ul)-r : (ul)r; char t[12]; int k = 0;
    if (r < 0) e[i++] = '-';
    do { t[k++] = (char)('0' + v % 10); v /= 10; } while (v && k < 11);
    while (k) e[i++] = t[--k];
    e[i] = 0;
    fail(e);
}

struct lutsnap { ul cache, state, pub, n, p94, s0, s1, bank; };
static void lut_snap(struct lutsnap *z, volatile ul *bank)
{
    static u8 b[SLOT_BYTES]; u8 o[0x98], w[0x10];
    z->cache = mem_try(va2pa(g_work + g_idx + 0x8c4), w, 1) ? w[0] : 0xffff;
    z->state = mem_try(va2pa(g_work + 0x8a0), w, 1) ? w[0] : 0xffff;
    if (mem_try(va2pa(g_owner), o, sizeof o)) { z->pub = le32(o + 0x8c); z->n = o[0x90] | o[0x91] << 8; z->p94 = o[0x94]; }
    z->s0 = mem_try(va2pa(g_work + 0x8c8), b, SLOT_BYTES) ? fnv(b, SLOT_BYTES) : 0;
    z->s1 = mem_try(va2pa(g_work + 0x8c8 + SLOT_BYTES), b, SLOT_BYTES) ? fnv(b, SLOT_BYTES) : 0;
    z->bank = bank ? bank[0x200 >> 2] : 0;
}
static void lut_print(long ms, const struct lutsnap *z)
{
    out("T "); outd(ms); out(" cache "); outd(z->cache); out(" state "); outd(z->state); out(" pub "); outx(z->pub, 8);
    out(" n "); outd(z->n); out(" 94 "); outd(z->p94); out(" s0 "); outx(z->s0, 8); out(" s1 "); outx(z->s1, 8);
    out(" bank1 "); outx(z->bank, 8); out("\n");
}
static void lut_trigger(void)
{
    volatile ul *bank = mmio_ro(0xF3217000UL);
    struct lutsnap a, z;
    lut_snap(&a, bank); lut_print(0, &a);
    u8 orig = (u8)a.cache, flip = orig ^ 1;
    mem_put(va2pa(g_work + g_idx + 0x8c4), &flip, 1);
    out("POKE "); outd(orig); out(" -> "); outd(flip); out("\n");
    int restored = 0;
    for (long ms = 50; ms <= 20000; ms += 50) {
        nap_ms(50);
        lut_snap(&z, bank);
        if (z.cache != a.cache || z.state != a.state || z.pub != a.pub || z.n != a.n || z.p94 != a.p94 || z.s0 != a.s0
            || z.s1 != a.s1 || (z.bank | 1) != (a.bank | 1)) { lut_print(ms, &z); a = z; }   /* the readback flickers in bit 0 */
        if (z.cache == orig && !restored) { restored = 1; out("CACHE restored by the camera\n"); }
    }
    if (!restored) {
        u8 now; mem_try(va2pa(g_work + g_idx + 0x8c4), &now, 1);
        if (now == flip) { mem_put(va2pa(g_work + g_idx + 0x8c4), &orig, 1); out("CACHE put back by rlisp\n"); }
        finish("LUT NOTRIGGER", 3);
    }
    finish("LUT TRIGGERED", 0);
}
static void cmd_luttrig(void) { lut_check(); lut_trigger(); }
/*
 * lutmix <dir>: the app's colour mixer. Adds <dir>/lut.bin (1215 int8 deltas, planes Y Cb Cr) to the camera's own table,
 * which the helper carries (lutstock.h: the one table every ILCE body ships, the RX100 III-V's; the HX60's is all zeros), clamps each to
 * [-64, 63], writes the sum into REF0 and makes the camera rebuild its LUT from it, waiting only until it has (within
 * about 100 ms). An all-zero lut.bin puts the camera's own table back, whatever the card holds: Reset always works, even
 * on another card. The rebuild needs live view: without it the answer is LUT NOTRIGGER and REF0 is written anyway, so
 * the next rebuild shows it.
 *
 * How to make the camera rebuild is one of luttry's candidates (below): the A6000's is the first, proven; every other
 * body uses the one the LUT test (the app's developer menu) found, kept in <dir>/trigger as its number. With none, REF0
 * is written and the answer is LUT NOTRIGGER with "LUT stored, no trigger": what a cold start does with it is the test's
 * other question. A body whose own table we don't carry is refused before anything is written.
 */

/* the camera's own table for this body, or 0 when we don't carry it (the mixer stays off there) */
static const u8 *lut_own_table(void)
{
    static const u8 zero[REF_BYTES];
    if (g_model[0] == 'I' && g_model[1] == 'L' && g_model[2] == 'C' && g_model[3] == 'E') return LUT_ILCE;
    if (is_nex()) return LUT_ILCE;                       /* the NEX-5R, 5T and 6 presets carry the same table */
    if (streq(g_model, "DSC-HX60") || streq(g_model, "DSC-HX60V")) return zero;
    if (streq(g_model, "DSC-RX100M3") || streq(g_model, "DSC-RX100M4") || streq(g_model, "DSC-RX100M5")) return LUT_RX100;
    if (g_stock_t == 0) return LUT_ILCE;                 /* found by lut_find_ref0 (lut_check first) */
    if (g_stock_t == 1) return LUT_RX100;
    return 0;
}
/*
 * The rebuild candidates, in the order luttry tries them: the cached copy c, then a (each +step too), then the state;
 * *sva is the state the poke watches. A body whose layout we don't know (no updater to read) gets every CXD90014 layout's
 * copies in turn, each at its own index, and no state: a copy the camera doesn't write back is put back unseen, while a
 * state byte of the wrong layout would be some other field.
 */
static int lut_cand(int n, ul *va, int *is_state, ul *sva)
{
    const struct lut_trig *fam[sizeof LUT_TRIG / sizeof LUT_TRIG[0]]; int nf = 0, k = 0;
    int unknown = lut_trig() == &LUT_TRIG_GUESS;
    if (!unknown) fam[nf++] = lut_trig();
    else for (ul i = 0; i < sizeof LUT_TRIG / sizeof LUT_TRIG[0]; i++) {
        const struct lut_trig *t = &LUT_TRIG[i]; int dup = 0;
        if (t->ib == 0xff) continue;                     /* the NEX: all three are known */
        for (int j = 0; j < nf; j++)
            if (fam[j]->state == t->state && fam[j]->c == t->c && fam[j]->a == t->a && fam[j]->ib == t->ib && fam[j]->step == t->step) dup = 1;
        if (!dup) fam[nf++] = t;
    }
    u8 o[0x10]; int haveo = g_owner && mem_try(va2pa(g_owner), o, sizeof o);
    for (int f = 0; f < nf; f++) {
        const struct lut_trig *t = fam[f];
        ul idx = t->ib < sizeof o && haveo ? o[t->ib] : 0, offs[4]; int m = 0;
        offs[m++] = t->c; offs[m++] = t->a;
        if (t->step) { offs[m++] = t->c + t->step; offs[m++] = t->a + t->step; }
        for (int j = 0; j < m; j++, k++)
            if (k == n) { *va = g_work + idx + offs[j]; *is_state = 0; *sva = g_work + t->state; return 1; }
    }
    if (!unknown && k == n) { *va = *sva = g_work + fam[0]->state; *is_state = 1; return 1; }
    return 0;
}
/* the bodies whose trigger an owner's LUT test proved (took, undid, kept over a cold start): no test needed on them */
static const struct { const char *model, *fw; int n; } LUT_PROVEN[] = {
    { "ILCE-6000", "3.21", 0 },                          /* the user's camera, 2026-12-16 and dev.34 */
    { "ILCE-6300", "2.01", 0 },                          /* owner test, dev.35, 2026-12-18 */
    { "ILCE-7M2", "4.01", 0 },                           /* owner test, dev.38, 2026-12-20 */
    { "ILCE-6500", "1.06", 0 },                          /* owner test, dev.40, 2026-12-26 */
};
/* the candidate the test confirmed, or -1; a proven body's without a file */
static int lut_trigger_n(void)
{
    char b[8]; long n = read_file(path(g_dir, "trigger"), b, sizeof b - 1);
    if (n > 0) { int v = 0, i = 0; while (i < n && b[i] >= '0' && b[i] <= '9') v = v * 10 + (b[i++] - '0'); if (i) return v; }
    for (unsigned i = 0; i < sizeof LUT_PROVEN / sizeof LUT_PROVEN[0]; i++)
        if (streq(g_model, LUT_PROVEN[i].model) && streq(g_fw, LUT_PROVEN[i].fw)) return LUT_PROVEN[i].n;
    return -1;
}
/*
 * Pokes candidate n and watches the camera for up to 1.5 s. A cached copy is flipped: the camera rebuilds and writes it
 * back. The state is set to 1 from 0: the controller runs Create and moves on. Either is "taken"; a copy the camera
 * never wrote back is put back here, and so is a state still 1. verbose prints every change of the copy and the state.
 */
static int lut_poke(int n, int verbose)
{
    ul va, sva; int st;
    if (!g_work || !lut_cand(n, &va, &st, &sva)) return 0;
    u8 w[1], s0[1];
    if (!mem_try(va2pa(va), w, 1) || !mem_try(va2pa(sva), s0, 1)) { if (verbose) out("TRY unreadable\n"); return 0; }
    u8 orig = w[0], poke = st ? 1 : orig ^ 1;
    if (st && orig != 0) { if (verbose) { out("TRY state busy "); outd(orig); out("\n"); } return 0; }
    if (verbose) { out("TRY "); outd(n); out(st ? " state +" : " copy +"); outx(va - g_work, 3); out(" at "); outx(va, 8);
                   out(" was "); outd(orig); out(" state "); outd(s0[0]); out("\n"); }
    mem_put(va2pa(va), &poke, 1);
    u8 lw = poke, ls = s0[0]; int taken = 0;
    for (int ms = 20; ms <= 1500; ms += 20) {
        nap_ms(20);
        u8 c[1], z[1];
        if (!mem_try(va2pa(va), c, 1) || !mem_try(va2pa(sva), z, 1)) continue;
        if (verbose && (c[0] != lw || z[0] != ls)) { out("T "); outd(ms); out(" byte "); outd(c[0]); out(" state "); outd(z[0]); out("\n"); }
        lw = c[0]; ls = z[0];
        if (!st && c[0] == orig) { taken = 1; break; }
        if (st && c[0] != 1) { taken = 1; break; }
    }
    if (!taken) {
        u8 c[1];
        if (mem_try(va2pa(va), c, 1) && c[0] == poke) { mem_put(va2pa(va), &orig, 1); if (verbose) out("TRY put back\n"); }
        return 0;
    }
    nap_ms(150);                                       /* the camera publishes the new LUT right after */
    return 1;
}
/*
 * The NEX builds a photo's LUT only when its change check says so, and for a photo (owner type 2) that check compares one
 * thing: LutMode with the copy it cached at work+0x840 (+0x841 when the owner's index byte is 1). REF0 is not looked at, so
 * a new table is never picked up by itself (an owner's NEX-5R 1.03, 2026-12-30: REF0 held the mix, the photo did not). The
 * camera forgets a cached copy by writing 0xff there, and has a request byte (flag) that makes the check say yes
 * whatever the copies hold. Both are used. The next photo writes LutMode back over the 0xff, which lutread prints:
 * 00 means a photo's check ran. Read from the firmware of all three; not seen to work on a camera yet.
 */
#define NEX_MODE_COPY 0x840
static void nex_lut_state(void)
{
    u8 c[2], f; const struct nex_build *nb = nex_build();
    if (!nb || !mem_try(va2pa(nb->work + NEX_MODE_COPY), c, 2) || !mem_try(va2pa(nb->flag), &f, 1)) { out("NEX photo LUT unreadable\n"); return; }
    out("NEX photo LUT copies "); outx(c[0], 2); out(" "); outx(c[1], 2); out(" request "); outd(f); out("\n");
}
static void nex_lut_request(void)
{
    static const u8 forget[2] = { 0xff, 0xff }, one = 1; const struct nex_build *nb = nex_build();
    if (!nb) return;
    nex_lut_state();
    mem_put(va2pa(nb->work + NEX_MODE_COPY), forget, 2);
    mem_put(va2pa(nb->flag), &one, 1);
    nex_lut_state();
}
/* REF0 = the camera's own table + <dir>/lut.bin, clamped; returns whether it is the camera's own table */
static int lut_write_mix(void)
{
    static u8 cur[REF_BYTES], d[REF_BYTES + 1], nw[REF_BYTES];
    const u8 *base = lut_own_table();
    if (read_file(path(g_dir, "lut.bin"), d, sizeof d) != REF_BYTES) fail("lut.bin missing or not 1215 bytes");
    for (int i = 0; i < REF_BYTES; i++) {
        int v = (signed char)base[i] + (signed char)d[i];
        nw[i] = (u8)(v < -64 ? -64 : v > 63 ? 63 : v);
    }
    mem_put(va2pa(g_ref0), nw, REF_BYTES);
    if (!mem_try(va2pa(g_ref0), cur, REF_BYTES) || !bytes_eq(cur, nw, REF_BYTES)) fail("REF0 readback");
    int own = fnv(nw, REF_BYTES) == fnv(base, REF_BYTES);
    out(own ? "LUT camera's own table\n" : "LUT mix\n");
    return own;
}
static void cmd_lutmix(void)
{
    lut_check();
    if (!lut_own_table()) finish("LUT REFUSE no stock table", 2);   /* before any write: Reset must always be able to put it back */
    lut_write_mix();
    if (is_nex()) nex_lut_request();
    int n = lut_trigger_n();
    if (n < 0) { out("LUT stored, no trigger\n"); finish("LUT NOTRIGGER", 3); }
    if (lut_poke(n, 0)) finish("OK", 0);
    finish("LUT NOTRIGGER", 3);
}
/* lutload <dir> <file>: a whole table into REF0, nothing added (see luttrig / lutload above) */
static void cmd_lutload(const char *name)
{
    static u8 cur[REF_BYTES], nw[REF_BYTES + 1];
    lut_check();
    const u8 *own = lut_own_table();
    if (!own) finish("LUT REFUSE no stock table", 2);
    if (!mem_try(va2pa(g_ref0), cur, REF_BYTES)) fail("read REF0");
    out("REF0 now"); out_planes(cur);
    if (read_file(path(g_dir, "orig0.bin"), nw, sizeof nw) != REF_BYTES) {
        if (write_file(path(g_dir, "orig0.bin"), own, REF_BYTES)) fail("save orig0.bin");
        out("SAVED orig0.bin\n");
    }
    if (read_file(path(g_dir, name), nw, sizeof nw) != REF_BYTES) fail("table file missing or not 1215 bytes");
    for (int i = 0; i < REF_BYTES; i++) { int v = (signed char)nw[i]; if (v < -64 || v > 63) fail("table value outside [-64, 63]"); }
    mem_put(va2pa(g_ref0), nw, REF_BYTES);
    if (!mem_try(va2pa(g_ref0), cur, REF_BYTES) || !bytes_eq(cur, nw, REF_BYTES)) fail("REF0 readback");
    out("LUT loaded fnv "); outx(fnv(cur, REF_BYTES), 8); out("\n");
    int n = lut_trigger_n();
    if (n >= 0 && lut_poke(n, 0)) finish("OK", 0);
    finish("LUT NOTRIGGER", 3);
}
/*
 * luttry <dir> <n>: the LUT test's step. Writes the mix (as lutmix) and pokes candidate n, printing what the camera
 * does: LUT TRIGGERED when it took it, LUT NOTRIGGER when not, LUT TRY END past the last candidate (then nothing is
 * poked; the mix is still written, so the test's last step can put the camera's own table back the same way).
 */
static void cmd_luttry(const char *arg)
{
    int n = 0; for (const char *p = arg; *p >= '0' && *p <= '9'; p++) n = n * 10 + (*p - '0');
    lut_check();
    if (!lut_own_table()) finish("LUT REFUSE no stock table", 2);
    const struct lut_trig *t = lut_trig();
    out("LUT layout "); out(t == &LUT_TRIG_GUESS ? "unknown, every layout's copies" : "updater"); out(" state +"); outx(t->state, 3);
    out(" c +"); outx(t->c, 3); out(" a +"); outx(t->a, 3); out(" ib "); outd(t->ib); out(" step "); outd(t->step); out("\n");
    lut_write_mix();
    ul va, sva; int st;
    if (!lut_cand(n, &va, &st, &sva)) finish("LUT TRY END", 4);
    finish(lut_poke(n, 1) ? "LUT TRIGGERED" : "LUT NOTRIGGER", 3);
}
/*
 * lutread <dir>: what REF0 holds now: the camera's own table, the mix in <dir>/lut.bin, or something else. The LUT test
 * asks it after a cold start, to tell "REF0 not kept at power-off" from "kept, but not what the picture is built from".
 */
static void cmd_lutread(void)
{
    static u8 cur[REF_BYTES], d[REF_BYTES + 1], nw[REF_BYTES];
    lut_check();
    const u8 *base = lut_own_table();
    if (!base) finish("LUT REFUSE no stock table", 2);
    if (!mem_try(va2pa(g_ref0), cur, REF_BYTES)) fail("read REF0");
    int mix = 0;
    if (read_file(path(g_dir, "lut.bin"), d, sizeof d) == REF_BYTES) {
        for (int i = 0; i < REF_BYTES; i++) { int v = (signed char)base[i] + (signed char)d[i]; nw[i] = (u8)(v < -64 ? -64 : v > 63 ? 63 : v); }
        mix = bytes_eq(cur, nw, REF_BYTES);
    }
    out("REF0 fnv "); outx(fnv(cur, REF_BYTES), 8); out("\n");
    if (is_nex()) nex_lut_state();
    finish(bytes_eq(cur, base, REF_BYTES) ? "LUT READ stock" : mix ? "LUT READ mix" : "LUT READ other", 0);
}

/*
 * ---- matprobe: read only, the Creative Style base matrices (A6000 3.21) ----
 * Backup.bin holds ten 3x3 Q10 matrices, 0x12 bytes each, Standard first (1292 -180 -88 / -44 1340 -272 / -24 -108
 * 1156). matprobe finds the RAM copies by the first two entries, prints all ten, and the live ISP matrix.
 */
static const short MAT_HEAD[18] = { 1292, -180, -88, -44, 1340, -272, -24, -108, 1156,
                                    1292, -180, -88, -44, 1400, -332, -24, -108, 1156 };
static void cmd_matprobe(void)
{
    static u8 buf[0x10000 + 64];
    read_body();
    if (!streq(g_model, "ILCE-6000") || !streq(g_fw, "3.21")) finish("MAT REFUSE body", 2);
    read_ram();
    const struct body *same;
    g_row = find_row(&same);
    ul base = g_row ? find_base(g_row, 1) : 0;
    if (!g_row || !base) finish("MAT REFUSE sig", 2);
    g_off = base - AV_VA;
    int nf = 0;
    for (int r = 0; r < g_nram && nf < 8; r++) {
        ul lo = g_ram[r][0] > base ? g_ram[r][0] : base, hi = g_ram[r][1] < base + LUT_WINDOW - 1 ? g_ram[r][1] : base + LUT_WINDOW - 1;
        for (ul pa = lo & ~0xffffUL; pa <= hi && nf < 8; pa += 0x10000) {
            if (pa < lo || pa + 0x10000 + 63 > hi || !mem_try(pa, buf, 0x10000 + 36)) continue;
            for (ul i = 0; i < 0x10000 && nf < 8; i += 2) {
                if (!bytes_eq(buf + i, (const u8 *)MAT_HEAD, 36)) continue;
                ul at = pa + i; u8 t[10 * 0x12];
                nf++;
                out("MATTAB "); outx(at, 8); out(" va "); outx(pa2va(at), 8); out("\n");
                if (!mem_try(at, t, sizeof t)) continue;
                for (int k = 0; k < 10; k++) {
                    out("  "); outd(k);
                    for (int j = 0; j < 9; j++) { out(" "); outd((short)(t[k * 0x12 + 2 * j] | t[k * 0x12 + 2 * j + 1] << 8)); }
                    out("\n");
                }
            }
        }
    }
    out("MATTABS "); outd(nf); out("\n");
    u8 f[10 * 0x12];
    if (mem_try(va2pa(0x43f78e1aUL), f, sizeof f))
        for (int k = 0; k < 10; k++) {
            out("FIX "); outd(k);
            for (int j = 0; j < 9; j++) { out(" "); outd((short)(f[k * 0x12 + 2 * j] | f[k * 0x12 + 2 * j + 1] << 8)); }
            out("\n");
        }
    volatile ul *e = mmio_ro(0xF3215000UL);
    if (e) { out("ISP matrix"); for (int i = 0; i < 9; i++) { out(" "); outd(s16(e[(0x50c >> 2) + i])); } out("\n"); }
    finish("MATPROBE ok", 0);
}

/*
 * matload <dir> <file>: write <dir>/<file> (10 entries x 9 s16 = 180 bytes, each row summing to 1024 +-16) over the RAM
 * copy of the Creative Style base matrices; the first matload saves the camera's own to <dir>/matorig.bin. The camera
 * picks the new entry up at its next style event (a style round trip) and saves the table to Backup.bin at power-off:
 * "matload <dir> matorig.bin", a style round trip and a normal power-off put the camera's own back.
 */
#define MAT_BYTES (10 * 0x12)
static void cmd_matload(const char *name)
{
    static u8 cur[MAT_BYTES], nw[MAT_BYTES + 1];
    read_body();
    if (!streq(g_model, "ILCE-6000") || !streq(g_fw, "3.21")) finish("MAT REFUSE body", 2);
    read_ram();
    const struct body *same;
    g_row = find_row(&same);
    ul base = g_row ? find_base(g_row, 1) : 0;
    if (!g_row || !base) finish("MAT REFUSE sig", 2);
    g_off = base - AV_VA;
    ul pa = va2pa(0x43f78e1aUL);
    if (!mem_try(pa, cur, MAT_BYTES)) fail("read table");
    /* the table is where matprobe found it: entry 0 Standard's own, or ours from an earlier matload */
    static u8 saved[MAT_BYTES + 1];
    int have = read_file(path(g_dir, "matorig.bin"), saved, sizeof saved) == MAT_BYTES;
    if (!bytes_eq(cur + 0x12, (const u8 *)MAT_HEAD + 0x12, 0x12) || (!have && !bytes_eq(cur, (const u8 *)MAT_HEAD, 0x12)))
        finish("MAT REFUSE table", 2);
    if (!have) { if (write_file(path(g_dir, "matorig.bin"), cur, MAT_BYTES)) fail("save matorig.bin"); out("SAVED matorig.bin\n"); }
    if (read_file(path(g_dir, name), nw, sizeof nw) != MAT_BYTES) fail("table file missing or not 180 bytes");
    for (int k = 0; k < 10; k++)
        for (int r = 0; r < 3; r++) {
            long sum = 0;
            for (int c = 0; c < 3; c++) { short v = (short)(nw[k * 0x12 + 6 * r + 2 * c] | nw[k * 0x12 + 6 * r + 2 * c + 1] << 8); if (v < -4096 || v > 4096) fail("coefficient out of range"); sum += v; }
            if (sum < 1024 - STOCK_SLACK || sum > 1024 + STOCK_SLACK) fail("a row does not sum to 1024");
        }
    mem_put(pa, nw, MAT_BYTES);
    if (!mem_try(pa, cur, MAT_BYTES) || !bytes_eq(cur, nw, MAT_BYTES)) fail("table readback");
    out("MAT 0"); for (int j = 0; j < 9; j++) { out(" "); outd((short)(cur[2 * j] | cur[2 * j + 1] << 8)); } out("\n");
    finish("MATLOAD ok", 0);
}

void cmain(int argc, char **argv)
{
    if (argc < 3) { out("usage: rlisp ping|apply|reapply|off|status|pptry|ppback|probe|lutprobe|lutmix|lutread <dir>, luttry <dir> <n>\n"); sc(SYS_exit, 64, 0, 0, 0, 0); }
    const char *op = argv[1];
    g_dir = argv[2];
    if (streq(op, "probe") && probe_answered()) sc(SYS_exit, 0, 0, 0, 0, 0);   /* a resend of a request already answered */
    long fd = sc(SYS_open, (long)path(g_dir, "log"), 1 | 0100 | 01000, 0666, 0, 0);
    if (fd >= 0) { g_log = fd; sc(SYS_fchmod, fd, 0666, 0, 0, 0); }
    out("RLISP 2 "); out(op); out("\n");
    if (streq(op, "ping")) { out("RESULT PONG uid="); outd(sc(SYS_getuid32, 0, 0, 0, 0, 0)); out("\n"); sc(SYS_exit, 0, 0, 0, 0, 0); }
    else if (streq(op, "apply") || streq(op, "reapply")) {
        static struct profile p;
        int st[2];
        read_profile(&p);
        check_body(st, 1);
        g_guard = streq(op, "apply");
        if (streq(op, "apply")) cmd_apply(&p, st); else cmd_reapply(&p, st);
    }
    else if (streq(op, "off")) cmd_off();
    else if (streq(op, "pptry")) cmd_pptry();
    else if (streq(op, "ppback")) cmd_ppback();
    else if (streq(op, "status")) cmd_status();
    else if (streq(op, "probe")) cmd_probe();
    else if (streq(op, "lutprobe")) cmd_lutprobe();
    else if (streq(op, "luttrig")) cmd_luttrig();
    else if (streq(op, "matprobe")) cmd_matprobe();
    else if (streq(op, "matload") && argc > 3) cmd_matload(argv[3]);
    else if (streq(op, "lutload") && argc > 3) cmd_lutload(argv[3]);
    else if (streq(op, "lutmix")) cmd_lutmix();
    else if (streq(op, "luttry") && argc > 3) cmd_luttry(argv[3]);
    else if (streq(op, "lutread")) cmd_lutread();
    fail("unknown command");
}

__attribute__((naked, section(".text.start"))) void _start(void)
{
    asm volatile("ldr r0, [sp]\n add r1, sp, #4\n bl cmain\n b .");
}
