#!/usr/bin/env python3
"""Rebuild the fonts the APK bundles (four CJK and one Thai), from the text tables that use them.

The camera's firmware font has no Chinese, Japanese, Hangul or Thai glyphs, so the app carries its own: Noto Sans CJK SC,
TC, JP and KR and Noto Sans Thai, cut down to the characters their tables (src/.../TextZhHans.java, TextZhHant.java,
TextJa.java, TextKo.java, TextTh.java) actually use, plus printable ASCII and the English table's characters, which still appear on a translated
screen (recipe names, codes, error text). Run it after any change to a translation; LangTest fails a character a font
lacks.

    python3 tools/subset-font.py              # sources are fetched once into out/font-source/ (about 16 MB each)
    python3 tools/subset-font.py --source-dir <dir>

Needs fonttools (python3 -m pip install fonttools). The sources are pinned by commit and SHA-256, and are not committed.
Adapted from the tool in PR #50 by Cysita.
"""

from argparse import ArgumentParser
from hashlib import sha256
from pathlib import Path
from urllib.request import urlretrieve
import re
from tempfile import TemporaryDirectory

try:
    from fontTools import subset
    from fontTools.varLib.instancer import instantiateVariableFont
    from fontTools.merge import Merger
except ImportError as exc:
    raise SystemExit("fonttools is required: python3 -m pip install fonttools") from exc

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "src" / "com" / "voxivoid" / "recipelab"
OUTPUT = ROOT / "assets" / "fonts"
CJK = "https://raw.githubusercontent.com/notofonts/noto-cjk/f8d157532fbfaeda587e826d4cd5b21a49186f7c/"
NOTO = "https://raw.githubusercontent.com/notofonts/notofonts.github.io/fbe71b8489db71939ab646f91dd3fb6e8d9cdc82/"
FONTS = [
    # table, its sources (file, URL pinned by commit, SHA-256: the first draws what it can, each next one what is
    # left), output file, family name
    ("TextZhHans.java", [("NotoSansSC-VF.ttf", CJK + "Sans/Variable/TTF/Subset/NotoSansSC-VF.ttf",
      "d68bafcb48a2707749396aa12bbbd833cb70401f3a9a689fd2902c7e0d295964")], "RecipeLabCJKsc-Regular.ttf", "Recipe Lab CJK SC"),
    ("TextZhHant.java", [("NotoSansTC-VF.ttf", CJK + "Sans/Variable/TTF/Subset/NotoSansTC-VF.ttf",
      "ac091cc8cd19e848202afc8fe6d3809b4526c8fdbdb4be82da20c4f785949591")], "RecipeLabCJKtc-Regular.ttf", "Recipe Lab CJK TC"),
    ("TextJa.java", [("NotoSansJP-VF.ttf", CJK + "Sans/Variable/TTF/Subset/NotoSansJP-VF.ttf",
      "f4b373b226668ee33a6e54b02823dcd2d1209f17159f777421ae8c2275160369")], "RecipeLabCJKjp-Regular.ttf", "Recipe Lab CJK JP"),
    ("TextKo.java", [("NotoSansKR-VF.ttf", CJK + "Sans/Variable/TTF/Subset/NotoSansKR-VF.ttf",
      "9e1d729e7e2b36f9ef439da102f8c134c10aabe46f1c843bf0aca5c043b86f76")], "RecipeLabCJKkr-Regular.ttf", "Recipe Lab CJK KR"),
    # static, not variable. Its vowel and tone marks have no advance and sit back over the consonant, so a single mark
    # lands in place without the shaping Android 2.3 lacks; a vowel and a tone mark on one consonant may overlap
    # It has no Latin at all, which a Thai screen still shows (recipe names, codes): Noto Sans adds it, the Latin of the
    # Droid Sans family the camera draws English in, and Noto Sans Math the arrows neither has.
    ("TextTh.java", [
        ("NotoSansThai-Regular.ttf", NOTO + "fonts/NotoSansThai/hinted/ttf/NotoSansThai-Regular.ttf",
         "61cf814eec46b294d6ea4401ac295d0cecd5207bd2331dcc5a15e7301d30ee44"),
        ("NotoSans-Regular.ttf", NOTO + "fonts/NotoSans/hinted/ttf/NotoSans-Regular.ttf",
         "478c558ea716033cd60c03438f628dfa75694dcf6b5f6d505a2f05fd2b4f3823"),
        ("NotoSansMath-Regular.ttf", NOTO + "fonts/NotoSansMath/hinted/ttf/NotoSansMath-Regular.ttf",
         "d51afd5739c7ba6c44fcab35a88160e25dfb69a2d4ad0bd99533f8d894af1f96"),
     ], "RecipeLabThai-Regular.ttf", "Recipe Lab Thai"),
]
# The camera's own font, Droid Sans (2048 units per em): line ascent / descent and the glyph bounding box. A TextView
# sizes each line by these, so a font that reports more makes every line taller than it is in English.
CAMERA_UPM, CAMERA_ASCENT, CAMERA_DESCENT = 2048, 1900, -500
ROW = re.compile(r'\{\s*"([^"]+)",\s*"((?:[^"\\]|\\.)*)"\s*\}')


def digest(path):
    h = sha256()
    with path.open("rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            h.update(block)
    return h.hexdigest()


def source(source_dir, name, url, expected):
    path = source_dir / name
    if not path.is_file():
        source_dir.mkdir(parents=True, exist_ok=True)
        print("fetching %s" % url)
        urlretrieve(url, path)
    if digest(path) != expected:
        raise SystemExit("%s does not match its pinned SHA-256" % path)
    return path


def table_chars(java):
    """every character of every text in a table: the values of its { "key", "text" } rows"""
    rows = ROW.findall((SRC / java).read_text(encoding="utf-8"))
    if not rows:
        raise SystemExit("no rows found in %s" % java)
    chars = set()
    for _, text in rows:
        chars.update(text.replace('\\"', '"').replace("\\\\", "\\"))
    return chars


def options():
    options = subset.Options()
    # no OpenType layout: Android 2.3 shapes nothing, and the alternates the features pull in (a 2.9 em tall bracket
    # among them) only inflate the bounding box every line is padded to
    options.layout_features = []
    options.name_IDs = ["*"]
    options.name_legacy = True
    options.name_languages = ["*"]
    options.notdef_glyph = True
    options.notdef_outline = True
    options.recommended_glyphs = True
    options.hinting = True
    options.recalc_bounds = True   # the bounding box of what is left, not of the whole source
    return options


def cut(src, chars, hinting):
    """the source cut down to those of the characters it has, as a static TrueType font"""
    opts = options()
    opts.hinting = hinting
    opts.drop_tables += ["MATH"]   # the math font's layout, which nothing here reads and the merger cannot join
    font = subset.load_font(str(src), opts)
    if "fvar" in font:
        instantiateVariableFont(font, {"wght": 400}, inplace=True)   # Android 2.3 reads static TrueType only
    worker = subset.Subsetter(options=opts)
    worker.populate(text="".join(sorted(c for c in chars if ord(c) in font.getBestCmap())))
    worker.subset(font)
    return font


def build(srcs, output, family, chars):
    fonts, left = [], set(chars)
    for src in srcs:
        if not left:
            break
        # fonts merged into one cannot keep each one's hinting programs
        part = cut(src, left, hinting=len(srcs) == 1)
        left -= {c for c in left if ord(c) in part.getBestCmap()}
        fonts.append(part)
    if len(fonts) == 1:
        font = fonts[0]
    else:
        with TemporaryDirectory() as tmp:
            paths = []
            for i, part in enumerate(fonts):
                paths.append(str(Path(tmp) / ("%d.ttf" % i)))
                part.save(paths[-1])
            font = Merger().merge(paths)

    # line metrics in the camera font's proportions, so a Chinese line is as tall as an English one
    upm = font["head"].unitsPerEm
    ascent, descent = round(CAMERA_ASCENT * upm / CAMERA_UPM), round(CAMERA_DESCENT * upm / CAMERA_UPM)
    font["hhea"].ascent, font["hhea"].descent, font["hhea"].lineGap = ascent, descent, 0
    os2 = font["OS/2"]
    os2.sTypoAscender, os2.sTypoDescender, os2.sTypoLineGap = ascent, descent, 0
    os2.usWinAscent, os2.usWinDescent = ascent, -descent

    # a modified OFL font may not carry the upstream name
    postscript = family.replace(" ", "") + "-Regular"
    for name_id, value in {1: family, 2: "Regular", 3: family + " Regular", 4: family + " Regular", 6: postscript, 16: family, 17: "Regular"}.items():
        font["name"].setName(value, name_id, 3, 1, 0x409)
        font["name"].setName(value, name_id, 1, 0, 0)

    cmap = font.getBestCmap()
    missing = sorted(ord(c) for c in chars if ord(c) not in cmap)
    if missing:
        raise SystemExit("%s lacks: %s" % (src.name, " ".join("U+%04X" % c for c in missing)))
    out = OUTPUT / output
    font.save(str(out), reorderTables=True)
    print("%s  %d glyphs requested  %d bytes  SHA-256 %s" % (out.relative_to(ROOT), len(chars), out.stat().st_size, digest(out)))


def main():
    parser = ArgumentParser()
    parser.add_argument("--source-dir", type=Path, default=ROOT / "out" / "font-source")
    parser.add_argument("--table", action="append", help="rebuild only the font of this table (e.g. TextTh.java)")
    args = parser.parse_args()
    OUTPUT.mkdir(parents=True, exist_ok=True)
    common = set(chr(c) for c in range(0x20, 0x7f)) | table_chars("TextEn.java")
    for java, sources, output, family in FONTS:
        if args.table and java not in args.table:
            continue
        build([source(args.source_dir, *s) for s in sources], output, family, common | table_chars(java))


if __name__ == "__main__":
    main()
