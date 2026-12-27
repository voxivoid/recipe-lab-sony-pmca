Recipe Lab bundled CJK fonts
============================

Cut-down derivatives of Noto Sans CJK, holding only the glyphs the app's Chinese, Japanese and Korean text uses
(src/com/voxivoid/recipelab/TextZhHans.java, TextZhHant.java, TextJa.java and TextKo.java), plus printable ASCII and
the English table's characters. Renamed as the SIL Open Font License asks of a modified font.

Upstream:  https://github.com/notofonts/noto-cjk
Commit:    f8d157532fbfaeda587e826d4cd5b21a49186f7c
License:   SIL Open Font License 1.1 (OFL.txt, the upstream Sans/LICENSE)

Sources (not committed, about 16 MB each):
  Sans/Variable/TTF/Subset/NotoSansSC-VF.ttf
    SHA-256 d68bafcb48a2707749396aa12bbbd833cb70401f3a9a689fd2902c7e0d295964
  Sans/Variable/TTF/Subset/NotoSansTC-VF.ttf
    SHA-256 ac091cc8cd19e848202afc8fe6d3809b4526c8fdbdb4be82da20c4f785949591
  Sans/Variable/TTF/Subset/NotoSansJP-VF.ttf
    SHA-256 f4b373b226668ee33a6e54b02823dcd2d1209f17159f777421ae8c2275160369
  Sans/Variable/TTF/Subset/NotoSansKR-VF.ttf
    SHA-256 9e1d729e7e2b36f9ef439da102f8c134c10aabe46f1c843bf0aca5c043b86f76

Generated (Regular weight instanced, static TrueType for Android 2.3):
  RecipeLabCJKsc-Regular.ttf   family "Recipe Lab CJK SC"
  RecipeLabCJKtc-Regular.ttf   family "Recipe Lab CJK TC"
  RecipeLabCJKjp-Regular.ttf   family "Recipe Lab CJK JP"
  RecipeLabCJKkr-Regular.ttf   family "Recipe Lab CJK KR"

Recipe Lab bundled Thai font
============================

RecipeLabThai-Regular.ttf  family "Recipe Lab Thai": the Thai the app's Thai text uses (TextTh.java) from Noto Sans
Thai, joined with the printable ASCII and the English table's characters from Noto Sans (Latin) and the arrows from
Noto Sans Math, which Noto Sans Thai does not carry. Static TrueType, no hinting (the three cannot keep theirs once
joined), no OpenType layout.

Upstream:  https://github.com/notofonts/notofonts.github.io
Commit:    fbe71b8489db71939ab646f91dd3fb6e8d9cdc82
License:   SIL Open Font License 1.1 (OFL.txt)

Sources (not committed):
  fonts/NotoSansThai/hinted/ttf/NotoSansThai-Regular.ttf
    SHA-256 61cf814eec46b294d6ea4401ac295d0cecd5207bd2331dcc5a15e7301d30ee44
  fonts/NotoSans/hinted/ttf/NotoSans-Regular.ttf
    SHA-256 478c558ea716033cd60c03438f628dfa75694dcf6b5f6d505a2f05fd2b4f3823
  fonts/NotoSansMath/hinted/ttf/NotoSansMath-Regular.ttf
    SHA-256 d51afd5739c7ba6c44fcab35a88160e25dfb69a2d4ad0bd99533f8d894af1f96

No OpenType layout tables are kept (Android 2.3 shapes nothing), and the line metrics are
set to the camera font's proportions (Droid Sans: ascent 1900, descent 500 per 2048), so a
Chinese line is no taller than an English one.

Rebuild after any change to the Chinese text:

    python3 tools/subset-font.py

It prints each output's size and SHA-256. The files are not byte-for-byte reproducible
across fonttools versions; LangTest checks what matters, that each font maps every
character its table uses.

Recipe card fonts
=================

Share's card is drawn in Recipe Lab Studio's fonts, so it looks like Studio's card: static cuts of them, one per style
the card uses, holding Latin text only (ASCII, Latin-1, Latin Extended-A, Vietnamese, a few punctuation marks), with
Inter's tabular figures made its plain digits. Renamed as the SIL Open Font License asks of a modified font.

  CardInter-SemiBold650.ttf  Inter, wght 650           family "Recipe Lab Card Title"     (Inter-OFL.txt)
  CardInter-SemiBold.ttf     Inter, wght 600           family "Recipe Lab Card Value"
  CardInter-Medium.ttf       Inter, wght 500           family "Recipe Lab Card Label"
  CardArchivo-Wordmark.ttf   Archivo, wght 800 wdth 122, "RECIPE LAB" only
                                                       family "Recipe Lab Card Wordmark"  (Archivo-OFL.txt)
  CardSpaceMono-Bold.ttf     Space Mono Bold           family "Recipe Lab Card Plate"     (SpaceMono-OFL.txt)

Sources: ../recipe-lab-studio/assets/fonts (Inter.ttf, Archivo.ttf, SpaceMono-Bold.ttf). Rebuild with

    python3 tools/card-fonts.py
