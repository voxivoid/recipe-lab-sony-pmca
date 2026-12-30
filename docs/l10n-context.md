# Recipe Lab (camera app): translation context

For translators of `src/com/voxivoid/recipelab/Text*.java`. You see the English source (`TextEn.java`) and this file.
Every key of `TextEn.java` and every name key a translation adds (`recipe_*`, `group_*`, `style_*`, `effect_*`, `sub_*`,
`quality_*`, `row_*`) has a row below: where it is on the camera, how much room it has, and what it means.
Generated from the code on the `feat/i18n-11-languages` branch; rebuild it (or add rows by hand) when strings change.

## The app, in one paragraph

Recipe Lab runs **on Sony cameras** (A6000-era bodies with PlayMemories Camera Apps, Android 2.3). It stores "recipes"
(film-like looks: Creative Style + white balance + DRO + …) in the camera's own settings. The user drives it with the
camera's physical keys only — control wheel, four-way pad, centre button, **MENU**, **Fn**, **TRASH**, shutter — no touch.
The audience is photographers; terms should be the ones **Sony's own camera menus use in that language** (Creative
Style, Picture Effect, Picture Profile, DRO, white balance, exposure…): the user sees the camera's menus and this app on
the same screen. Check Sony's Help Guide for the A6000 in the target language (helpguide.sony.net) when unsure.

## Rules that are not about wording

- **Placeholders** `%1$s`, `%2$d` … must all be kept, may be reordered, and `%%` is a literal percent sign. `LangTest`
  fails a table whose placeholders differ from English. There are no plural rules: plurals are separate keys
  (`*_one` / `*_many`); for `_many` pick a form that reads right for any n ≥ 2 (or rephrase around the number).
- **Keep as is:** *RECIPE LAB*, *Recipe Lab*, *Recipe Lab Studio*, *OpenMemories-Tweak* and its menu path, *MENU*, *ENTER*,
  *Fn*, *RAW*, *JPEG*, *DRO*, *EV*, *QR Code*, *Wi-Fi*, *Wi-Fi Direct*, *YAML*, folder/file names (*RECIPES*, *LINKS.TXT*, *.YML*),
  URLs, the `  ·  ` separators (two spaces, middle dot, two spaces) and arrows `→`.
- **Files the app writes stay English**: `samples.txt`, the `RECIPLAB/LOGS` files (`LOG.TXT`, `DIFF.TXT`, `KEYS.TXT`,
  `LOCKS.TXT`) and the recipe files in `RECIPES/` are quoted in compatibility reports and traded between cameras, so the
  code writes them in English whatever the menu says (`Lang.use(Lang.EN)` around them). The only exception is
  `links_file_header`, a human-readable comment line at the top of `RECIPES/LINKS.TXT`. A custom recipe's *name* is the
  user's and is never translated; the default name *Untitled* is data, not UI text (not in the table).
- **Names a user can match elsewhere must be identical** to the same label in the other Recipe Lab products of the same
  language: the camera's menu rows and buttons are quoted by recipelab.io's instructions (`[cam:…]` tokens in the
  site's `i18n/locales/*.json`) and Recipe Lab Studio quotes "Transfer to phone"; the camera's Transfer/Sync instructions
  quote Studio's buttons (ARB keys `importButton`, `importFromWifi`, `wifiAlreadyOn`, `syncRecipes` in Studio's
  `lib/l10n/app_*.arb`). The recipe/brand names (`recipe_*`, `group_*`) are copied to recipelab.io by `pnpm sync`
  (`data/names.json`), so the website names every look the way the camera does.
- **Spelling of the English source is British** (colour, centre, favourite). Translate the meaning; don't copy that.
- **Portuguese is pt-PT** (Portugal), **Spanish is es-ES** (Spain).

## Fonts and scripts (what can be drawn)

- The camera's firmware font is **Droid Sans: Latin, Latin Extended, Greek, Cyrillic and the Vietnamese letters**. No
  arrows, symbols or emoji (the app draws those). de, es, fr, id, it, ms, nl, pl, pt-PT and tr need no font of their own:
  `LangTest` checks every character of a Latin table is in the ranges that font draws (U+0000–U+024F, U+1EA0–U+1EF9,
  U+2000–U+206F, U+2190–U+21FF). Use real typographic characters freely within those (… – — « » „ " ' ¿ ¡), nothing else.
- Chinese, Japanese and Korean are drawn in **bundled subset fonts** (Noto Sans CJK SC/TC/JP/KR in `assets/fonts/`, cut
  down to the characters their tables use by `tools/subset-font.py`); `LangTest` reads each font's cmap and fails on a
  character the table uses that the font lacks. **Thai** has no glyphs in the camera font either, so it gets a bundled
  subset font the same way. Android 2.3's Canvas does no complex shaping: Thai above/below marks (vowels, tone marks)
  may sit in the wrong place on older bodies, so prefer plain, common spellings and short strings; this must be checked
  on a real A6000.
- The **recipe card image** (Share → Save image) is drawn with Recipe Lab Studio's card fonts, which cover ASCII,
  Latin-1, Latin Extended-A, Vietnamese and a few punctuation marks (`RecipeCardLayout.latin`); a line with any other
  character (Thai, CJK, some Latin Extended-B) falls back to the language's own font. Card text in pl/tr is covered
  (ą ę ł ś ź ż ć ń ó, ğ ı ş İ are all Latin Extended-A).
- Uppercasing: some strings are shown in capitals by the code (`picker_brand` header, brand header, name editor
  title, card group titles, `card_heading`) using English rules (`toUpperCase(Locale.US)` on the card): ß → SS, and
  Turkish i → I (not İ). Strings already written in capitals in English (`PREVIEW`, `ACTIVE`, `EDITED`, `BRAND`,
  `ABOUT`, `DEV TOOLS`, `TRANSFER TO PHONE`, `SYNC RECIPES`) should be written in capitals in the translation too.

## The screen, and how much room each surface has

The A6000 draws into a **640 × 480** buffer (stretched to its 16:9 panel); the layouts below assume 1 dp ≈ 1 px (not
measured on every body). Character counts are for average Latin text in the camera font (≈ 0.5 em per character,
≈ 0.55 em bold) — a string of narrow letters fits more, capitals and *m/w* fewer. **The English length is the safest
guide: where a row says ≤ N chars, treat N as a hard ceiling and the English as the target.**

**`ScreenFitTest` measures every string** in the font the camera draws it in (Droid Sans for Latin, the bundled font for
CJK and Thai) against the room its layout gives (`ScreenBudget`, in `test/`), in every language; `tools/test.sh` runs it.
The character counts below are only a guide. What the code does on its own
when a string is too long:

| surface | where | size | what happens when too long |
|---|---|---|---|
| **toast** | top centre over the live view | 12 sp | wraps, no line limit (~90 chars a line). Each extra line hides more of the image. Aim ≤ 1.2× English. |
| **prompt title / body** | centred modal box, ≤ 360 dp wide | title 15 dp bold (~38 chars/line), body 12 dp (~55 chars/line) | both wrap; the box grows taller. Keep titles ≤ 2 lines, bodies ≤ ~5 lines (~250 chars). |
| **pill** (prompt options) | one row of buttons under the prompt | 13 dp bold | every option of a prompt shares ~340 dp: at full size ≤ ~36 chars together for 2 options, ~27 for 4 (Rename/Share/Delete/Cancel). Longer: all pills shrink, down to 60 %, then overflow. |
| **prompt note** | under the pills | 10 dp, one line | shrinks to 7 dp, then overflows. ≤ ~60 chars. |
| **menu title** | app / developer menu rows | 13 dp bold, one line | **not cut**: runs under the value / off the screen. ≤ ~32 chars; ≤ ~24 on rows that show a value at the right (Panel visibility, Language, Settle delay). |
| **menu detail** | grey line under a menu title | 10 dp, one line | **not cut**. ≤ ~70 chars; ≤ ~50 on rows with a value. |
| **menu value** | right edge of a row, between drawn ◂ ▸ arrows | 13 dp bold | box is at least as wide as "English"; wider values push into the title/detail. ≤ ~10–12 chars. |
| **chip label / value** | strip of setting chips in the bottom panel (scrolls sideways) | label 9 sp, value 13 sp bold, one line | the chip grows to its longest text; the strip scrolls, so nothing is cut, but long labels mean fewer chips on screen. English uses 2–7 letter abbreviations in capitals (SAT, CON, KELVIN): aim ≤ ~8 chars. |
| **badge / tag** | after the recipe name (panel) | 10 sp bold / 9 sp bold | the recipe name (21 sp, one line) is cut with … to make room, so long badges eat the name. ≤ ~9 chars. |
| **edit button** | row under the chips (Save · Apply · Save as new · Discard) | 12 sp bold, one line | no wrapping; the row is cut at the panel edge. All four together ≤ ~48 chars. |
| **legend** | key hints at the bottom of every screen, each after a drawn key cap | 10 dp | a row that does not fit wraps onto another line (less room for the screen above); only a single item wider than the whole line shrinks. ≤ ~10 chars (≤ ~14 for the "(hold)" ones). |
| **brand row** | brand list, left column (30 % of the width) | 13 dp, bold when highlighted | **not cut**; the count sits at the right of the column: ≤ ~14–16 chars. |
| **recipe row / name** | brand list right column; panel name | 13 dp / 21 sp bold | list row not cut (≤ ~40 chars before the tag and star); panel name cut with … (≈ 36 chars beside its badges). |
| **page label** | About page, name column | 10 dp bold | column is as wide as the widest label; values follow. ≤ ~12 chars. |
| **header** | screen titles, top left | 9 dp bold, capitals | not cut (Transfer page title is cut with … before its status chip). |
| **card** | Share → Save image (a 1080 px wide JPEG) | labels ~24–26 px | every line is cut with … to its cell: labels ≤ ~16 chars, group titles ≤ ~18. |
| **Transfer page** | Transfer to phone / Sync recipes | 9–11 dp | problem line and footer cut with …; instruction wraps to at most 3 lines, the last cut with …. |

What the existing tables do to stay short (use them as length evidence, not as wording): Japanese and Chinese are
naturally compact; Vietnamese (Latin script, similar to most of the new languages) mostly keeps the chip labels short
but already has long ones (`row_c_sat` "Độ bão hòa màu", `effect_rough_mono` "Đơn sắc tương phản"), which make the chip
strip scroll more. Where a row below quotes the Vietnamese, it is only to show what a Latin-script translation needed.


## Strings in `TextEn.java`

Columns: **key** · **English** · **where on the camera** · **room** (see the surfaces table) · **meaning / notes**.


### The Language row

| key | English | where | room | notes |
|---|---|---|---|---|
| `lang_name` | English | App menu → Language row value (when this language is chosen), drawn in the language's own font | menu value; ≤ ~16 chars (vi: «Tiếng Việt») | The language's name **in its own language and script**, as a speaker would look for it (e.g. Deutsch, Español, Français, Bahasa Indonesia, Italiano, Bahasa Melayu, Nederlands, Polski, Português, ไทย, Türkçe). Someone who landed in a language they can't read looks through the list of these names to find theirs, so never translate it into another language. A name wider than "English" widens the value box towards the row title (the language page has room to spare); *Bahasa Indonesia* (16) is the widest that still clears the short title 'Language'. |
| `lang_auto` | Auto | App menu → Language row value meaning "follow the camera's own language" | menu value; ≤ ~10 chars (vi: «Tự động») | Short adjective/noun for automatic (not "automatically"). |

### Values on the chips and in the HUD

| key | English | where | room | notes |
|---|---|---|---|---|
| `value_auto` | auto | Chip value (WB row: auto white balance; DRO row: auto level) | chip value; ≤ ~8 chars (vi: «tự động») | Lower case in English because chip values are terse readouts. 'Automatic' — the camera's own abbreviation in that language is ideal (e.g. AUTO/Auto). |
| `value_off` | off | Chip value (DRO off, Picture Profile gamma off, knee off) | chip value / menu value; ≤ ~6 chars (vi: «tắt») | Switched off. |
| `value_on` | on | Chip value of the PP row (a Sony Picture Profile is on) | chip value; ≤ ~6 chars (vi: «bật») | Switched on. |
| `value_kelvin` | kelvin | Chip value of the WB row when white balance is set by colour temperature | chip value; ≤ ~8 chars | The unit name *kelvin* (white balance by colour temperature). Usually unchanged or the language's spelling (e.g. Kelvin). |
| `value_style` | style | Chip value of the LOOK row: the recipe's look is a Creative Style | chip value; ≤ ~9 chars (vi: «kiểu») | Short for Sony's *Creative Style* (the camera's colour preset). Not 'fashion style'. |
| `value_effect` | effect | Chip value of the LOOK row: the look is a Picture Effect | chip value; ≤ ~9 chars (vi: «hiệu ứng») | Short for Sony's *Picture Effect* (toy camera, posterization…). |
| `value_level` | Lv%1$d | Chip value of DRO (Dynamic Range Optimizer) level 1–5, e.g. Lv3 | chip value; ≤ ~5 chars incl. digit (vi: «Mức %1$d») | Abbreviation of 'level' as Sony's own menus write it (Lv). Keep %1$d. |
| `value_seconds` | %1$s s | Developer menu → Settle delay value, e.g. '0.8 s' | menu value; ≤ ~8 chars | Seconds. %1$s is already a formatted number (dot decimal); only the unit is translatable. |
| `value_unknown` | unknown | About page values the camera did not report (firmware, platform…) | page value; ≤ ~12 chars | Lower case 'unknown' value. |

### The panel, the pill and the line under the recipe name

| key | English | where | room | notes |
|---|---|---|---|---|
| `state_preview` | PREVIEW | Badge after the recipe name on the panel: what you see is staged, not yet written to the camera | badge; ≤ ~9 chars (CAPITALS) (vi: «XEM TRƯỚC») | Written in capitals on purpose (it's a status badge). Means 'preview only, not stored yet' — contrast with ACTIVE. The recipe name to its left is ellipsized when badges + name don't fit, so a long badge eats the name. |
| `state_active` | ACTIVE | Badge after the recipe name: the camera has this recipe stored | badge; ≤ ~9 chars (CAPITALS) (vi: «ĐANG DÙNG») | Means 'in effect / applied to the camera', not 'busy'. |
| `state_edited` | EDITED | Badge beside ACTIVE/PREVIEW: the recipe's values were changed from the recipe as shipped | badge; ≤ ~9 chars (CAPITALS) (vi: «ĐÃ SỬA») | Past participle: 'modified'. |
| `tag_jpeg_only` | JPEG only | Small tag after the name (panel), at the start of the pill, and in the brand list beside each Picture Effect recipe | tag (9 dp bold); ≤ ~12 chars (vi: «chỉ JPEG») | This look applies to JPEG files only (Picture Effects are dropped from RAW). Keep 'JPEG'. |
| `mini_preview` | preview | Pill (minimal overlay), after the recipe name: '· preview' | pill; ≤ ~10 chars (vi: «xem trước») | Same meaning as PREVIEW badge, lower case. |
| `mini_active` | active | Pill, after the recipe name: '· active' | pill; ≤ ~10 chars (vi: «dùng») | Same meaning as ACTIVE badge, lower case. |
| `mini_quality` | quality → %1$s | Pill, when the recipe will change image quality: 'quality → JPEG Fine' | pill; ≤ ~14 chars + value (vi: «chất lượng → %1$s») | %1$s = a quality label (RAW+JPEG, JPEG Fine…). Keep the arrow →. |
| `meta_raw_effect_ignored` | RAW is on: effect ignored | Line under the recipe name (panel, 11 sp, up to 3 lines) | panel line; ≤ ~60 chars | Warning: quality includes RAW, so the Picture Effect will be ignored. 'RAW' stays. |
| `meta_no_preview` | no live preview: %1$s | Line under the recipe name when the camera refused the live preview | panel line; ≤ ~40 chars + error | %1$s = a technical error from the camera (English). |

### The two questions

| key | English | where | room | notes |
|---|---|---|---|---|
| `quality_prompt_title` | Quality: %1$s  →  %2$s | Prompt title before a recipe changes image quality: 'Quality: RAW → RAW+JPEG' | prompt title | %1$s = current quality, %2$s = new one. Keep the arrow and both placeholders. |
| `quality_prompt_effect` | JPEG is needed to apply this recipe. | Prompt body (quality question), when the recipe is a Picture Effect | prompt body |  |
| `quality_prompt_style` | Creative Style recipes use the Factory recipe's quality. | Prompt body (quality question), for Creative Style recipes | prompt body | 'Factory recipe' = the recipe named FACTORY (ST), the camera's own default look. |
| `quality_prompt_raw` | RAW alone keeps no JPEG to carry the look. | Prompt body (quality question) when the camera is on RAW alone | prompt body | 'carry the look': the look lives only in the JPEG. |
| `quality_slot_note` | quality slot not located yet — live view only | Small note under the prompt's buttons (one line, shrinks to fit) | prompt note; ≤ ~60 chars | Technical: the app hasn't found where this camera stores quality, so the change only affects the live view. 'slot' = a setting's storage location. |
| `reset_title` | Reset to factory settings? | Prompt title: hold TRASH or App menu → Reset settings | prompt title | Factory settings = the camera's own default look (not a full camera reset). |
| `reset_body` | Stores Standard 0 / 0 / 0, auto white balance, no effect, in place of the current look | Prompt body under reset_title | prompt body | 'Standard 0 / 0 / 0' = Creative Style Standard with contrast/saturation/sharpness 0 — keep that token as is. |
| `button_accept` | Accept | Prompt option pill (quality question) | pill (vi: «Đồng ý») | Verb: accept/confirm (switch the quality). |
| `button_reset` | Reset | Prompt option pill (reset question) | pill (vi: «Đặt lại») | Verb. |
| `button_cancel` | Cancel | Prompt option pill in every question (reset, discard, options, delete, add, quality) | pill (vi: «Hủy») | Verb. With 4-option prompts (Rename/Share/Delete/Cancel) the four share one row. |

### Writing the store

| key | English | where | room | notes |
|---|---|---|---|---|
| `locked_one` | Not written — the camera holds this setting read-only: %1$s. | toast (long, 6+ s) when a recipe can't be written | toast | %1$s = a setting name (chip row name, e.g. SAT, DRO). Followed by unlock_hint in the same toast. |
| `locked_many` | Not written — the camera holds these settings read-only: %1$s. | toast — plural of locked_one | toast | %1$s = comma-separated setting names. |
| `unlock_hint` | Unlock the settings store with OpenMemories-Tweak (Protection → Unlock protected settings), then pick the recipe again. | toast, appended after locked_one/locked_many | toast; ≤ ~1.2× EN | **Keep 'OpenMemories-Tweak' and its menu path '(Protection → Unlock protected settings)' in English**: that third-party app is English-only and those are its literal labels. |
| `write_failed_none` | WRITE FAILED on %1$s (%2$s): %3$s — nothing was written | toast (stays up): the camera rejected a write | toast | %1$s setting name, %2$s hex id, %3$s error (English). Keep 'WRITE FAILED' prominent (capitals) — the website's troubleshooting quotes it; translating it is fine but keep it in capitals. |
| `write_failed_one` | WRITE FAILED on %1$s (%2$s): %3$s — %4$d byte written before it stopped | toast — 1 byte written | toast | Singular form; %4$d is always 1. |
| `write_failed_many` | WRITE FAILED on %1$s (%2$s): %3$s — %4$d bytes written before it stopped | toast — n bytes written | toast | Plural form; %4$d ≥ 2 (or 0 handled by _none). |
| `lock_report_none` | %1$d recipe slots checked  ·  none read-only | Developer → Read-only check result, as a toast | toast | On screen it is translated; the copy written to locks.txt is always English (the code switches language for the file). |
| `lock_report_some` | %1$d recipe slots checked  ·  %2$d read-only: %3$s | Same, when some slots are read-only | toast | %3$s = setting names. |
| `lock_report_unreadable` |   ·  %1$d would not answer | Appended to the lock report | toast | Starts with two spaces and a middle dot: keep them. |

### Favorites and the brand list

| key | English | where | room | notes |
|---|---|---|---|---|
| `group_all` | All | Brand list (left column, 30 % of the screen) first row: every recipe | brand row; ≤ ~14 chars (vi: «Tất cả») | Also uppercased as the right column's header ('ALL · 76'). |
| `group_favorites` | Favorites | Brand list row: the user's starred recipes | brand row; ≤ ~14 chars (vi: «Yêu thích») | Uppercased in the header. Use the usual UI word for favourites. |
| `favorite_added` | %1$s added to Favorites | toast after holding the centre button on a recipe | toast | %1$s = recipe name. |
| `favorite_removed` | %1$s removed from Favorites | toast | toast | %1$s = recipe name. |
| `favorite_empty_title` | No favorites yet | Brand list, right column, when Favorites is empty | list text (13 dp); ≤ ~45 chars | One line, not cut. |
| `favorite_empty_hint` | Hold the centre button on a recipe to keep it here | Under favorite_empty_title (10 dp) | ≤ ~75 chars, one line, not cut | 'centre button' = the camera's centre/OK button of the control wheel. |
| `picker_brand` | BRAND | Brand list header over the left column | header (9 dp, CAPITALS); ≤ ~14 chars | Means the camera/film brand (Sony, Kodak…) the recipes are grouped by. Capitals. |

### Custom recipes (CustomRecipes): the Custom group, the questions, the name editor, the messages

| key | English | where | room | notes |
|---|---|---|---|---|
| `group_custom` | Custom | Brand list row and header for the user's own recipes | brand row; ≤ ~14 chars (vi: «Tùy chỉnh») | 'Custom' = made by the user (noun/adjective as UI label). |
| `custom_empty_title` | No custom recipes yet | Brand list, right column, Custom group empty | ≤ ~45 chars |  |
| `custom_empty_hint` | Hold MENU → New recipe, or change a recipe and press Save as new | Under custom_empty_title (10 dp, one line) | ≤ ~75 chars, not cut | **References other UI labels: 'MENU' (camera key, keep), 'New recipe' = menu_new, 'Save as new' = button_save_new — use exactly your translations of those.** |
| `custom_no_card` | No memory card — custom recipes are kept on it, in RECIPES | Brand list, Custom group, no memory card | ≤ ~60 chars | 'RECIPES' is a folder name on the card: keep it. |
| `custom_options_body` | Custom recipe, on the memory card as %1$s | Prompt body after holding MENU on a custom recipe (options Rename/Share/Delete/Cancel) | prompt body | %1$s = file path on the card (RECIPES/NAME.YML). |
| `custom_delete_title` | Delete %1$s? | Prompt title before deleting a custom recipe | prompt title | %1$s = recipe name (up to 24 chars). |
| `custom_delete_body` | Removes %1$s from the camera and the memory card. This cannot be undone. | Prompt body under it | prompt body | %1$s = file path. |
| `button_save` | Save | Edit button under the chips (12 sp bold, in a row of up to 4: Save / Apply / Save as new / Discard) | edit button; ≤ ~10 chars (vi: «Lưu») | Verb: save changes into this custom recipe. |
| `button_apply` | Apply | Edit button under the chips | edit button; ≤ ~10 chars (vi: «Áp dụng») | Verb: write the edited values to the camera without saving them to the recipe. |
| `button_save_new` | Save as new | Edit button under the chips | edit button; ≤ ~14 chars (vi: «Lưu thành mới») | Save the edits as a new custom recipe (≈ 'Save as copy'). Referenced by custom_empty_hint and the website — keep wording in sync. |
| `button_discard` | Discard | Edit button under the chips; prompt pill (discard question) | edit button / pill; ≤ ~10 chars (vi: «Bỏ») | Verb: throw away the edits. |
| `custom_discard_title` | Discard edits to %1$s? | Prompt title when leaving an edited recipe | prompt title | %1$s = recipe name. |
| `custom_discard_body` | Your changes are not saved anywhere. Discarding brings back the recipe's own values. | Prompt body | prompt body |  |
| `button_rename` | Rename | Prompt pill (custom recipe options; 4 pills share one row) | pill; ≤ ~8 chars (vi: «Đổi tên») | Verb. |
| `button_delete` | Delete | Prompt pill (options; delete question) | pill; ≤ ~8 chars (vi: «Xóa») | Verb. |
| `action_shape` | shape | Legend label on the Share screen: left/right changes the card's shape | legend; ≤ ~10 chars (vi: «khung») | Noun/verb 'shape' = card format (portrait/square/story). |
| `card_heading` | Shared recipe | Recipe card image (Share → Save image): small header under RECIPE LAB, printed in CAPITALS (uppercased with English rules) | card; ≤ ~20 chars | This text is baked into a JPEG people post online. Uppercased with Locale.US: avoid ß and Turkish dotted/dotless i pitfalls (write it so plain A–Z uppercasing reads correctly). |
| `card_scan` | Scan to add | Recipe card image: under the QR code, followed by ' · recipelab.io' | card; ≤ ~20 chars | Imperative: scan (this code) to add (the recipe). |
| `card_keep` | As set | Recipe card value for White balance when the recipe leaves it as the camera has it | card value; ≤ ~14 chars (vi: «Giữ như máy») | 'As set' = unchanged / whatever the camera is set to. Same meaning as Studio's card and recipelab.io (sharedRecipe.values.keep). |
| `card_auto` | Auto | Recipe card value (WB auto, DRO auto) | card value; ≤ ~10 chars (vi: «Tự động») |  |
| `card_off` | Off | Recipe card value (DRO off, knee off) | card value; ≤ ~8 chars (vi: «Tắt») |  |
| `card_level` | Level %1$d | Recipe card value: DRO level | card value; ≤ ~10 chars (vi: «Mức %1$d») | Spelled out ('Level 3'), unlike the chip's Lv3. |
| `card_style` | Creative Style | Recipe card label | card label; ≤ ~16 chars | **Sony feature name 'Creative Style'**: use the name Sony's own camera menus/Help Guide use in that language (helpguide.sony.net, A6000, same language); keep the English only if Sony does. Must match recipelab.io sharedRecipe.settings.style and Studio's card. |
| `card_effect` | Picture Effect | Recipe card label | card label; ≤ ~16 chars | **Sony feature name 'Picture Effect'** — the name Sony's localized A6000 menus/Help Guide use; match recipelab.io sharedRecipe.settings.effect and Studio. |
| `card_saturation` | Saturation | Recipe card label | card label; ≤ ~16 chars (vi: «Bão hòa») | Card labels are ellipsized with '…' past ~16–20 chars. |
| `card_contrast` | Contrast | Recipe card label | card label; ≤ ~16 chars (vi: «Tương phản») |  |
| `card_sharpness` | Sharpness | Recipe card label | card label; ≤ ~16 chars (vi: «Độ sắc nét») |  |
| `card_dro` | DRO | Recipe card label | card label | Sony abbreviation (Dynamic Range Optimizer): keep 'DRO'. |
| `card_white_balance` | White balance | Recipe card label and group title (group title in CAPITALS) | card label; ≤ ~16 chars (vi: «Cân bằng trắng») |  |
| `card_exposure` | Exposure | Recipe card label and group title | card label; ≤ ~16 chars (vi: «Phơi sáng») | Exposure compensation (value shown as '+0.7 EV'). |
| `card_gamma` | Gamma | Recipe card label (Picture Profile group) | card label; ≤ ~16 chars | Sony PP parameter: Gamma. Use Sony's localized PP menu term. |
| `card_color_mode` | Colour mode | Recipe card label (Picture Profile) | card label; ≤ ~16 chars (vi: «Chế độ màu») | Sony PP parameter 'Color Mode' (S-Gamut, Cinema…). British spelling in the English source. |
| `card_black_level` | Black level | Recipe card label (Picture Profile) | card label; ≤ ~16 chars (vi: «Mức đen») | Sony PP parameter. |
| `card_black_gamma` | Black gamma | Recipe card label (Picture Profile) | card label; ≤ ~16 chars (vi: «Gamma vùng tối») | Sony PP parameter. |
| `card_knee` | Knee | Recipe card label (Picture Profile) | card label | Sony PP parameter 'Knee' (highlight compression). Usually kept as Knee. |
| `card_color_saturation` | Colour saturation | Recipe card label (Picture Profile) | card label; ≤ ~18 chars (vi: «Độ bão hòa màu») | Sony PP parameter 'Color Depth'/'Saturation' — distinct from card_saturation (Creative Style). |
| `card_color_phase` | Colour phase | Recipe card label (Picture Profile) | card label; ≤ ~16 chars (vi: «Pha màu») | Sony PP parameter 'Color Phase' (hue rotation). |
| `card_s_curve` | S-curve | Recipe card label (Picture Profile) | card label (vi: «Đường cong S») | Contrast S-curve. |
| `card_look` | Look | Recipe card group title (CAPITALS) | card title; ≤ ~16 chars | 'Look' = the recipe's visual style group (Creative Style or Picture Effect). Match recipelab.io sharedRecipe.groups.look. |
| `card_picture_profile` | Picture Profile | Recipe card group title (CAPITALS) | card title; ≤ ~18 chars | **Sony feature name 'Picture Profile'** — the name Sony's localized menus/Help Guide use; match recipelab.io sharedRecipe.groups.pictureProfile. |
| `share_shape` | Shape | Share screen, first row (left/right steps the value '4:5', '1:1', '9:16' drawn at its right) | share row; ≤ ~16 chars | Card shape/format. |
| `share_save` | Save image | Share screen row: save the card picture into the camera's playback | share row; ≤ ~24 chars | The website instructions quote this label as [cam:Save image] — keep them identical. |
| `share_show_qr` | Show QR code | Share screen row: show the QR code full screen | share row; ≤ ~24 chars | Website quotes it as [cam:Show QR code]. |
| `share_saving` | Saving the picture to playback… | Spinner screen text while the card is saved | ≤ ~50 chars, wraps | 'playback' = the camera's playback (image review) mode. |
| `share_saved` | Saved to playback as %1$s | toast | toast | %1$s = file name (DSC01234.JPG). |
| `share_save_failed` | The picture was not saved: %1$s | toast | toast | %1$s = error (English). |
| `share_need_photo` | Take a photo first: the camera makes the picture from one of its own | toast | toast | The camera builds the card picture from a photo already on the card. |
| `button_share` | Share | Prompt pill (custom recipe options, 4 pills share one row) | pill; ≤ ~9 chars (vi: «Chia sẻ») | Verb. Website quotes it as [cam:Share]. |
| `button_add` | Add | Prompt pill (add a recipe read from a QR code) | pill (vi: «Thêm») | Verb. |
| `menu_read_qr` | Read Recipe QR Code | App menu row title | menu title | Website quotes it as [cam:Read Recipe QR Code] and qr_share_hint names it — keep identical. 'QR Code' stays. |
| `menu_read_qr_detail` | Adds a recipe from a QR code on a phone or another camera | App menu row detail | menu detail |  |
| `qr_share_hint` | Scan with a phone camera to add it in Recipe Lab Studio, or with Read Recipe QR Code on another camera | Text beside the full-screen QR code (narrow column ~175 dp, wraps) | ≤ ~150 chars | Names two other labels: the app *Recipe Lab Studio* (brand, keep) and menu_read_qr (use your translation). |
| `qr_share_failed` | %1$s cannot be shared: %2$s | toast | toast | %1$s recipe name, %2$s reason. |
| `qr_share_lut` | A recipe with a LUT is too big for a QR code. Its link is in RECIPES/LINKS.TXT on the card, or send it with Sync recipes | toast | toast | Shown instead of the QR code when sharing a recipe that holds a LUT. LUT and the file name stay as they are; *Sync recipes* is the app menu entry `menu_sync`, worded as there. |
| `qr_scan_title` | Read Recipe QR Code | Scanner screen title (16 dp bold, one line, not cut); also the spinner title | ≤ ~40 chars | Same text as menu_read_qr — keep identical. |
| `qr_scan_live` | Point the camera at the code. Half-press to focus. | Scanner body under the frame (wraps) | ≤ ~100 chars | 'Half-press' = pressing the shutter button half-way (autofocus) — use the usual photography term. |
| `qr_scan_shutter` | Point the camera at the code and press the shutter. | Scanner body on bodies without live scanning | ≤ ~100 chars |  |
| `qr_scan_reading` | Reading QR Code… | Spinner text while decoding | ≤ ~40 chars | Ends with an ellipsis character … |
| `qr_not_recipe` | That code is not a Recipe Lab recipe | toast | toast |  |
| `qr_newer` | Made by a newer Recipe Lab: update the app to read this recipe | toast | toast | Rule of the project: a newer version is never 'invalid' — say 'update the app'. |
| `qr_unreadable` | That recipe cannot be read: its code is damaged or incomplete | toast | toast |  |
| `qr_no_code` | No code found in the photo. Try again closer, with the code filling the frame | toast | toast |  |
| `qr_no_photo` | The photo could not be read: %1$s | toast | toast | %1$s = error (English). |
| `qr_add_title` | Add %1$s? | Prompt title before adding a scanned recipe | prompt title | %1$s = recipe name. |
| `qr_already` | %1$s is already in your recipes | toast | toast | %1$s = recipe name. |
| `qr_added` | %1$s added to your recipes | toast | toast | %1$s = recipe name. |
| `name_title_new` | Name the new recipe | Name editor (on-screen keyboard) title, uppercased | header (9 dp, CAPITALS); ≤ ~40 chars | Uppercased by toUpperCase() — fine for every language here (de ß becomes SS). |
| `name_title_rename` | Rename %1$s | Name editor title, uppercased | ≤ ~40 chars | %1$s = current name. |
| `key_space` | space | On-screen keyboard: the space bar key (one of 8 keys on the last row) | key cap; ≤ ~7 chars (vi: «cách») | The keyboard only types A–Z, 0–9 and - . ' ( ) & + : the label may use any letter, the typed names can't. |
| `key_ok` | OK | On-screen keyboard: confirm key (one of 8 on the last row) | key cap; ≤ ~5 chars | Usually 'OK' everywhere. |
| `name_empty` | Type a name first | Error line under the name field (10 dp, one line) | ≤ ~60 chars |  |
| `name_too_long` | At most %1$d characters | Error line under the name field | ≤ ~60 chars | %1$d = 24. |
| `name_bad_chars` | Only letters, digits, spaces and - . ' ( ) & + | Error line under the name field | ≤ ~70 chars | **Keep the list '- . ' ( ) & +' exactly** (those are the only punctuation keys). 'letters' here means A–Z only. |
| `name_taken` | %1$s is already a custom recipe | Error line under the name field | ≤ ~60 chars | %1$s = existing name. |
| `custom_bad_value` | %1$s: %2$s is not allowed | Reason a recipe file on the card was skipped (inside custom_skipped_*) | toast part | %1$s = YAML key (English, e.g. saturation), %2$s = value. Technical audience. |
| `custom_twice` | %1$s is set twice | Reason a recipe file was skipped | toast part | %1$s = YAML key. |
| `custom_not_yaml` | line %1$d is not a YAML key: value | Reason a recipe file was skipped | toast part | Keep 'YAML' and 'key: value' as is (file syntax). |
| `custom_newer` | made by a newer Recipe Lab (format %1$d): update the app | Reason a recipe file was skipped | toast part | %1$d = file format number. 'update the app'. |
| `custom_no_family` | family: missing | Reason a recipe file was skipped | toast part | 'family:' is a literal key in the file — keep it. |
| `custom_other_family` | made for other cameras (%1$s) | Reason a recipe file was skipped | toast part | %1$s = camera family code. |
| `custom_too_large` | too large to be a recipe | Reason a recipe file was skipped | toast part |  |
| `custom_unreadable` | cannot be read: %1$s | Reason a recipe file was skipped | toast part | %1$s = error (English). |
| `custom_duplicate` | %1$s is already the name in %2$s | Reason a recipe file was skipped | toast part | %1$s recipe name, %2$s other file name. |
| `custom_skipped_one` | Skipped %1$s | toast after loading recipes from the card | toast | %1$s = 'FILE.YML: reason'. |
| `custom_skipped_many` | Skipped %1$d files — first %2$s | toast | toast | %1$d count (≥ 2), %2$s first 'FILE.YML: reason'. |
| `custom_created` | %1$s saved to the memory card as %2$s | toast | toast | %1$s name, %2$s file path. |
| `custom_saved` | %1$s saved | toast | toast | %1$s name. |
| `custom_renamed` | Renamed to %1$s | toast | toast | %1$s new name. |
| `custom_deleted` | %1$s deleted | toast | toast | %1$s name. |
| `custom_restored` | Custom recipes put back on the memory card: %1$d | toast | toast | %1$d count; number at the end on purpose (no plural form needed). |
| `custom_save_failed` | Could not save to the memory card: %1$s | toast | toast | %1$s error (English). |
| `custom_delete_failed` | Could not delete %1$s: %2$s | toast | toast |  |
| `custom_need_card` | No memory card — insert one to keep custom recipes | toast | toast |  |
| `card_no_files` | This camera cannot create files on this card. Recipes are kept in the camera | toast (6 s) when the card can't be written — note: 'card' here is the **memory card**, not the recipe card image | toast | Unrelated to the card_* labels above despite the key prefix. |
| `links_file_header` | Recipe Lab: the link of each custom recipe on this card. Open one on a phone with Recipe Lab Studio to add the recipe, or send it to someone. The camera rewrites this file when its recipes change. | **Written into a file**: first line of RECIPES/LINKS.TXT on the memory card, after '# ' | one line; no length limit | The one file text that follows the display language (it's a human-readable comment). Must stay a **single line** (no line breaks). Names Recipe Lab Studio (keep). |
| `custom_capture_failed` | The camera's settings cannot be kept as a recipe: %1$s | toast | toast | %1$s error. |

### The legend

| key | English | where | room | notes |
|---|---|---|---|---|
| `action_pick` | pick | Legend (centre key): store the recipe in the camera | legend; ≤ ~10 chars (vi: «chọn») | Lower-case imperative verb. 'Pick' = apply/store this recipe, not 'choose from a list'. |
| `action_browse` | browse | Legend (Fn key): open the brand list | legend; ≤ ~10 chars (vi: «duyệt») |  |
| `action_favorite_hold` | fav (hold) | Legend (centre key, held): star/unstar the recipe | legend; ≤ ~14 chars (vi: «thích (giữ)») | 'fav' is an abbreviation of favourite; '(hold)' = long-press. Keep the '(hold)' pattern consistent across the *_hold keys. |
| `action_menu_hold` | menu (hold) | Legend (MENU, held): open the app menu | legend; ≤ ~14 chars (vi: «menu (giữ)») |  |
| `action_hide` | hide | Legend (TRASH key): hide the panel | legend; ≤ ~10 chars (vi: «ẩn») |  |
| `action_exit` | exit | Legend (MENU): leave the app/screen | legend; ≤ ~10 chars (vi: «thoát») |  |
| `action_exit_hold` | exit (hold) | Legend on the key logger page | legend; ≤ ~14 chars (vi: «thoát (giữ)») |  |
| `action_edit` | edit | Legend (centre) on the chip strip: edit the value | legend; ≤ ~10 chars (vi: «sửa») |  |
| `action_done` | done | Legend (centre) while editing a value | legend; ≤ ~10 chars (vi: «xong») |  |
| `action_recipes` | recipes | Legend (centre) in the brand column: go to the recipes | legend; ≤ ~10 chars (vi: «công thức») | Noun: 'recipes'. |
| `action_close` | close | Legend (MENU): close the list/menu | legend; ≤ ~10 chars (vi: «đóng») |  |
| `action_back` | back | Legend (MENU): back to the previous screen | legend; ≤ ~10 chars (vi: «lùi») |  |
| `action_move` | move | Legend (up/down or left/right arrows): move the highlight | legend; ≤ ~10 chars (vi: «dời») |  |
| `action_select` | select | Legend (centre): select/activate | legend; ≤ ~10 chars (vi: «chọn») |  |
| `action_change` | change | Legend (left/right): change a row's value | legend; ≤ ~10 chars (vi: «đổi») |  |
| `action_color` | colour | Legend (left/right) on the mixer page: pick a colour (red, orange … tone) | legend; the page's five labels share one line; ≤ ~10 chars |  |
| `action_range` | range | Legend (left/right) on the grading page: pick shadows, midtones, highlights … | legend; as above |  |
| `action_setting` | setting | Legend (up/down) on both pages: pick hue, saturation, luminance … | legend; as above | Noun: one of the values on the page. |
| `action_default` | default | Legend (trash) on both pages: put the value back at its default | legend; as above |  |
| `lut_red` … `lut_magenta` | Red, Orange, Yellow, Green, Aqua, Blue, Purple, Magenta | Tabs of the mixer page | 9 px, ≤ 64 px wide | The names photo apps use for the eight bands of a colour mixer; same as Studio's. |
| `lut_tone` | Tone | The mixer page's last tab: brightness by tone | 9 px, ≤ 64 px wide |  |
| `lut_hue`, `lut_saturation`, `lut_luminance` | Hue, Saturation, Luminance | Value names on both pages | 11 px, ≤ 112 px wide |  |
| `lut_blacks` … `lut_whites` | Blacks, Shadows, Midtones, Highlights, Whites | Value names on the Tone tab; the middle three are also tabs of the grading page | 11 px, ≤ 112 px wide | Tonal ranges, not colours. |
| `lut_global` | Global | Tab of the grading page: tints the whole picture | 9 px, ≤ 119 px wide |  |
| `lut_blending`, `lut_balance` | Blending, Balance | Last tab of the grading page and its two values: how far the ranges reach into each other; more to the shadows or to the highlights | 11 px, ≤ 112 px wide |  |
| `lut_unseen` | Live view does not show this yet | Note at the top right of both pages, when the camera did not take the change | 9 px, one line beside the title |  |
| `action_cancel` | cancel | Legend (MENU) in the name editor | legend; ≤ ~10 chars (vi: «hủy») |  |
| `action_options_hold` | options (hold) | Legend (MENU, held) on a custom recipe | legend; ≤ ~16 chars (vi: «tùy chọn (giữ)») |  |
| `action_type` | type | Legend (centre) in the name editor: type the highlighted key | legend; ≤ ~10 chars (vi: «nhập») | Verb 'type' (keyboard), not noun 'type/kind'. |
| `action_delete_char` | delete | Legend (TRASH) in the name editor: delete a character | legend; ≤ ~10 chars (vi: «xóa») | Backspace. |
| `keys_notice` | Hold MENU for the menu  ·  trash hides the panel  ·  hold trash to reset | toast (8 s), shown once on the first launch of a version where the keys moved | toast; ≤ ~110 chars | 'MENU' is the key's printed name — keep. 'trash' = the camera's TRASH/delete key (🗑). Keep the '  ·  ' separators. |

### Toasts

| key | English | where | room | notes |
|---|---|---|---|---|
| `status_read_failed` | Read failed: %1$s | toast | toast | %1$s error. |
| `status_already_picked` | Already picked — nothing to write | toast | toast | 'Picked' = this recipe is already stored in the camera. |
| `status_picked_one` | Picked — %1$d value written | toast after storing a recipe — 1 value | toast | Singular; %1$d = 1. |
| `status_picked_many` | Picked — %1$d values written | toast — n values | toast | Plural; %1$d ≥ 2. Languages with several plural forms (pl): choose a form that reads fine for any n ≥ 2, or rephrase ('values written: %1$d'). |
| `status_not_picked` | Not picked | toast | toast |  |
| `pp_title` | Picture Profile is on | Prompt title on opening the app with a Sony Picture Profile on | prompt title | Picture Profile = Sony feature name (use Sony's localized term). |
| `pp_body` | Recipes have no effect while a Picture Profile is on. Turn it off? | Prompt body | prompt body |  |
| `button_turn_off` | Turn off | Prompt pill | pill; ≤ ~12 chars (vi: «Tắt») |  |
| `button_keep_on` | Keep on | Prompt pill | pill; ≤ ~12 chars (vi: «Giữ bật») | Keep the Picture Profile switched on. |
| `status_pp_off` | Picture Profile turned off | toast | toast |  |
| `status_pp_kept` | Picture Profile still on — recipes will not show | toast | toast |  |
| `status_not_reset` | Not reset | toast | toast |  |
| `status_quality_pick` | Quality: %1$s  — ENTER to pick | toast | toast | %1$s quality label. 'ENTER' = the centre button; keep in capitals. |
| `status_quality_live` | Quality: %1$s  (live view only until the slot is known) | toast | toast | 'slot' = where the camera stores quality (technical). |
| `status_recipe_previewed` | %1$s previewed — ENTER to pick | toast | toast | %1$s recipe name; ENTER = centre button. |
| `status_snapshot_taken` | Snapshot of %1$d settings taken. Change a menu setting, reopen, run Settings diff. | Developer tools toast | toast | 'Settings diff' names dev_settings_diff — use your translation. |
| `status_diff_changed` | %1$d changed  %2$s | Developer tools toast | toast | %1$d count, %2$s list of setting ids. |
| `status_snapshot_error` | snapshot error: %1$s | Developer tools toast | toast |  |
| `status_snapshot_newer` | snapshot from a newer version: update the app | Developer tools toast | toast |  |
| `status_file_failed` | %1$s failed: %2$s | toast | toast | %1$s file name, %2$s error. |
| `status_logger_stopped` | Key logger stopped — events are in %1$s | Developer tools toast | toast | %1$s file path. |

### The app menu

| key | English | where | room | notes |
|---|---|---|---|---|
| `menu_browse` | Browse recipes | App menu row (hold MENU) | menu title | Website's camera notes quote 'hold MENU → Browse recipes'. |
| `menu_browse_detail` | Brands and favorites | App menu row detail | menu detail |  |
| `menu_new` | New recipe | App menu row | menu title | Website quotes it as [cam:New recipe]; custom_empty_hint names it. |
| `menu_new_detail` | Saves the camera's current settings as a custom recipe | App menu row detail | menu detail |  |
| `menu_transfer` | Transfer to phone | App menu row | menu title | Website quotes it as [cam:Transfer to phone]; transfer_hint_retry names it; Studio's app also mentions it. Keep identical everywhere. |
| `menu_transfer_detail` | Send photos and videos to Recipe Lab Studio over Wi-Fi | App menu row detail | menu detail | Recipe Lab Studio = brand. Wi-Fi stays. |
| `menu_sync` | Sync recipes | App menu row | menu title | Studio has a matching 'Sync recipes' (ARB key syncRecipes) — use the same words. |
| `menu_sync_detail` | Exchange custom recipes with Recipe Lab Studio over Wi-Fi | App menu row detail | menu detail |  |
| `menu_panel` | Panel visibility | App menu row; its value (Full/No keys/Label/Hidden) sits at the right | menu title with value; ≤ ~24 chars | How much of the overlay panel is shown over the live view. |
| `menu_panel_detail` | What stays over the live image | App menu row detail | menu detail with value; ≤ ~50 chars |  |
| `menu_language` | Language | App menu row; value = language name | menu title with value; ≤ ~20 chars | Someone lost in a foreign language looks for this row: keep it the plain everyday word. |
| `menu_language_detail` | Menus and messages — Auto follows the camera | App menu row detail | menu detail with value; ≤ ~50 chars | 'Auto' = lang_auto (use the same word). |
| `isp_update_fw` | Picture profiles need camera firmware %1$s — update the camera to use them | toast when a Picture Profile recipe can't run | toast | %1$s = firmware version (e.g. 3.21). recipelab.io says the same (cameraPage.firmware.profiles). |
| `isp_not_yet` | Picture profiles do not work on this camera yet | toast | toast | 'picture profiles' = Sony Picture Profiles feature. |
| `isp_untested` | Picture profiles are not confirmed on this camera yet — save a bug report (hold MENU) and send it to help switch them on | toast | toast; ≤ ~1.2× EN | Names menu_report ('save a bug report') and 'hold MENU'. |
| `isp_not_ready` | The camera's image processor is not ready yet — try again in a moment | toast | toast | 'image processor' = the camera's imaging chip. |
| `report_probing` | Checking the camera for picture profiles… | Spinner text while checking | ≤ ~50 chars |  |
| `isp_mismatch` | The profile did not hold — try again | toast | toast |  |
| `isp_no_root` | No answer from the camera's system shell | toast | toast | 'system shell' = technical (root shell). |
| `isp_error` | Picture profile failed: %1$s | toast | toast | %1$s error. |
| `isp_range_narrow` | Narrow | Recipe card value of Black gamma range (after ' · ') | card value; ≤ ~10 chars (vi: «Hẹp») | Sony PP Black Gamma *Range*: Narrow / Middle / Wide. Use Sony's localized PP menu words if known; match recipelab.io sharedRecipe.ranges. |
| `isp_range_middle` | Middle | Recipe card value | card value; ≤ ~10 chars (vi: «Vừa») |  |
| `isp_range_wide` | Wide | Recipe card value | card value; ≤ ~10 chars (vi: «Rộng») |  |
| `menu_reset` | Reset settings | App menu row | menu title |  |
| `menu_reset_detail` | Back to the camera's factory look | App menu row detail | menu detail | 'factory look' = the camera's default look (not a full camera reset). |
| `menu_about` | About | App menu row | menu title |  |
| `menu_about_detail` | Version, camera, platform | App menu row detail | menu detail | 'platform' = the camera's PlayMemories platform version. |
| `menu_report` | Save a bug report | App menu row | menu title | isp_untested names it. |
| `menu_report_detail` | One file on the card to attach to an issue | App menu row detail | menu detail | 'issue' = a GitHub issue (bug ticket). |
| `report_saved` | Report saved as %1$s — connect the camera to a computer and attach that file to your issue | toast (long) | toast; ≤ ~1.2× EN | %1$s file path. |
| `report_failed` | Report not saved: %1$s | toast | toast |  |
| `report_need_card` | No memory card — insert one to save a report | toast | toast |  |
| `menu_dev` | Developer  > | App menu row opening the developer submenu; ends with '  >' | menu title | Keep the trailing '  >' (submenu marker). |
| `menu_dev_detail` | Settings snapshot, read-only check, samples, key logger, colour mixer test | App menu row detail | menu detail | Developer jargon; audience is technical. |
| `panel_full` | Full | App menu → Panel visibility value | menu value; ≤ ~10 chars (vi: «Đầy đủ») | The whole panel with key legend. |
| `panel_no_keys` | No keys | Panel visibility value | menu value; ≤ ~10 chars (vi: «Không phím») | Panel without the key legend. |
| `panel_label` | Label | Panel visibility value | menu value; ≤ ~10 chars (vi: «Nhãn») | Only a one-line label (the pill) with the recipe name. |
| `panel_hidden` | Hidden | Panel visibility value | menu value; ≤ ~10 chars (vi: «Ẩn») |  |
| `about_title` | ABOUT | About page title (9 dp, CAPITALS) | header | Capitals. |
| `about_version` | version | About page line label (10 dp bold); value beside it | page label; ≤ ~12 chars (vi: «phiên bản») | Lower case in English (spec-sheet style). |
| `about_camera` | camera | About page line label | page label; ≤ ~12 chars (vi: «máy») |  |
| `about_firmware` | firmware | About page line label | page label; ≤ ~12 chars |  |
| `about_platform` | platform | About page line label | page label; ≤ ~12 chars (vi: «nền tảng») |  |
| `about_source` | source | About page line label; value is a GitHub URL | page label; ≤ ~12 chars (vi: «mã nguồn») | 'source' = source code. |
| `about_love` | Love this app? Leave a tip! | About page footer (after a drawn heart) **and** the small line at the top of the live view (9 dp, followed by '  ko-fi.com/voxivoid') | ≤ ~32 chars | Friendly sponsor ask; 'tip' = a small donation. Over the live view, keep it short. |

### The developer menu and the sample run

| key | English | where | room | notes |
|---|---|---|---|---|
| `dev_title` | DEV TOOLS | Developer menu title (CAPITALS) | header |  |
| `dev_settings_snapshot` | Settings snapshot | Developer menu row | menu title | Technical tool names; audience: developers/testers. |
| `dev_settings_diff` | Settings diff | Developer menu row (after a snapshot) | menu title |  |
| `dev_read_only_check` | Read-only check — %1$d slots | Developer menu row | menu title | %1$d number of slots. |
| `dev_shoot_samples` | Shoot samples — %1$d recipes | Developer menu row | menu title | %1$d number of recipes. |
| `dev_settle_delay` | Settle delay | Developer menu row; value = seconds | menu title with value |  |
| `dev_key_logger` | Key logger | Developer menu row | menu title |  |
| `dev_snapshot_store` | Store the value of every settings id | Developer menu detail | menu detail | 'settings id' = numeric id of a camera setting. |
| `dev_snapshot_compare` | Compare every settings id against the snapshot | Developer menu detail | menu detail |  |
| `dev_locks_detail` | Test every slot a recipe writes for the read-only flag | Developer menu detail | menu detail |  |
| `dev_samples_detail` | One JPEG per recipe, in table order — MENU stops the run | Developer menu detail | menu detail | MENU = key. |
| `dev_settle_detail` | Wait after applying a recipe before the shutter fires | Developer menu detail | menu detail |  |
| `dev_keys_detail` | Show every key's scan code — hold MENU to leave | Developer menu detail | menu detail | 'scan code' = hardware key code. |
| `dev_lut_test` | Colour mixer test | Developer menu row | menu title | 'Colour mixer': the chips that change the hue, saturation and brightness of eight colours. |
| `dev_lut_test_detail` | Find how this camera takes the colour mixer — a few questions | Developer menu detail | menu detail |  |
| `lut_test_title` | Colour mixer test | Title over every question of the test | one line | Same as dev_lut_test. |
| `lut_test_intro` | Point the camera at something blue and keep it there. The app changes the blue in live view a few times and asks what you see. About two minutes; MENU stops it at any time. | Colour mixer test question (first) | strip at the bottom of live view; ≤ 1/3 of the screen high | MENU = key. |
| `lut_test_ask_changed` | Try %1$d: did the blue in live view just turn clearly less vivid? (It stays blue.) | Colour mixer test question | strip at the bottom of live view; ≤ 1/3 of the screen high | %1$d number of the try. The blue fades but never turns grey. |
| `lut_test_ask_back` | Is the blue back to how it was at the start? | Colour mixer test question | strip at the bottom of live view; ≤ 1/3 of the screen high |  |
| `lut_test_ask_profile` | Did live view just turn flat and pale, with weak contrast? The app takes one photo after your answer. | Colour mixer test question, on bodies whose picture profile is tried too | strip at the bottom of live view; ≤ 1/3 of the screen high | A log picture: low contrast, weak colours. |
| `lut_test_ask_profile_back` | Does live view look normal again, like at the start? | Colour mixer test question | strip at the bottom of live view; ≤ 1/3 of the screen high |  |
| `lut_test_photo` | Send the photo it took too: the last one on the card. | Sentence after lut_test_done | strip at the bottom of live view; ≤ 1/3 of the screen high | 'It' is the test. |
| `lut_test_slept` | The camera only went to sleep: the battery has to come out. | Sentence before lut_test_power / lut_test_power_restore | strip at the bottom of live view; ≤ 1/3 of the screen high | The camera was only suspended, not cold-started. |
| `lut_test_again` | The camera came back with its own colours: the battery may have come out while it was still saving. Once more, please. | Sentence before lut_test_power, on the second try | strip at the bottom of live view; ≤ 1/3 of the screen high |  |
| `lut_test_power` | Nothing to press here. Now a cold start. 1) Turn the camera off and wait for the screen to go dark, then 10 seconds more: the camera is still saving. 2) Take the battery out for 10 seconds and put it back. 3) Turn it on, open Recipe Lab and point at the blue object again. Change no settings in between. | Instructions for a cold start | strip at the bottom of live view; ≤ 1/3 of the screen high | The only button there cancels the test, hence the first sentence. |
| `lut_test_ask_power` | Look at the blue object: is it still clearly less vivid in live view? (It stays blue.) | Colour mixer test question (after the cold start) | strip at the bottom of live view; ≤ 1/3 of the screen high |  |
| `lut_test_power_restore` | Nothing to press here. One more cold start puts the camera's own colours back: turn it off, wait 10 seconds after the screen goes dark, take the battery out for 10 seconds, put it back, then turn it on and open Recipe Lab. | Instructions for the last cold start | strip at the bottom of live view; ≤ 1/3 of the screen high |  |
| `lut_test_failed` | The test could not go on (%1$s). | Sentence before lut_test_done | strip at the bottom of live view; ≤ 1/3 of the screen high | %1$s error, in English. |
| `lut_test_done` | Test finished, thank you. Please send %1$s. | End of the test | strip at the bottom of live view; ≤ 1/3 of the screen high | %1$s file path (RECIPLAB/REPORT.TXT). |
| `lut_test_working` | Testing — keep the camera on the blue object | toast (stays up while the helper works) | toast |  |
| `lut_test_start` | Start | Button of the first question | pill | Verb. |
| `lut_test_stop` | Cancel test | Button of the cold start instructions | pill | Verb. |
| `lut_test_stopped` | Colour mixer test stopped | toast | toast |  |
| `lut_test_newer` | A colour mixer test from a newer Recipe Lab is waiting — update the app | toast | toast |  |
| `lut_test_no_preview` | No live view — the colour mixer test needs the camera | toast | toast |  |
| `dev_chart` | Colour chart shots | Developer menu row | menu title | The app photographs a printed or on-screen colour chart (a grid of colour patches) nine times. |
| `dev_chart_detail` | Nine test photos of a colour chart, by itself — MENU stops | Developer menu detail | menu detail | MENU = key. |
| `chart_intro` | Fill the frame with the chart, camera on a tripod, manual focus slightly blurred. Set mode M, a fixed ISO and a shutter speed at which no white is blown out. The app takes %1$d photos by itself, in about two minutes. MENU stops and puts the colours back. | Question before the run | strip at the bottom of live view; ≤ 1/3 of the screen high | %1$d number of photos. 'Mode M' = the dial's manual exposure. MENU = key. |
| `chart_unfit` | Set mode M, a fixed ISO and single shooting first (now: %1$s) | toast, instead of starting | toast | %1$s what is wrong now, in English (mode program-auto, ISO AUTO). |
| `chart_failed` | Chart shots stopped: %1$s  ·  %2$d of %3$d photos taken | toast | toast | %1$s reason, in English; %2$d photos taken, %3$d wanted. |
| `chart_done` | Chart shots done, the camera's colours are back. Photos listed in %1$s | toast (end of the run) | toast | %1$s file path (RECIPLAB/CHART.TXT). 'Colours' = the camera's own colour rendering. |
| `chart_restoring` | Putting the camera's colours back — keep it on | toast (stays up a moment after the run) | toast | 'keep it on' = do not switch the camera off. |
| `chart_restored` | A chart run was cut short: the camera's colours are back now | toast, on opening the app | toast | The app or camera stopped in the middle of the run last time. |
| `chart_not_restored` | Test colours may still be in the camera. Open Recipe Lab again before taking photos | toast | toast | A warning: photos would come out with wrong colours. |
| `chart_newer` | %1$s is from a newer Recipe Lab — update the app | toast | toast | %1$s file name (CHART.TXT). |
| `lut_look_newer` | The stored colour look is from a newer Recipe Lab — update the app | toast on opening | toast | The colour mixer, grading and LUT values kept on the memory card were written by a newer version of this app. |
| `button_yes` | Yes | Answer to a colour mixer test question | pill |  |
| `button_no` | No | Answer to a colour mixer test question | pill |  |
| `button_ok` | OK | Closes the end of the colour mixer test | pill |  |
| `dev_no_preview` | No live preview — the sample run needs the camera | toast | toast |  |
| `dev_progress` | Shooting %1$d / %2$d  ·  %3$s   —   MENU stops | toast (stays up during the sample run) | toast | %1$d frame, %2$d total, %3$s recipe name. |
| `dev_done` | Samples done — %1$d of %2$d frames shot, listed in %3$s | toast | toast | %3$s file name. |
| `dev_stopped_none` | Sample run stopped before the first frame | toast | toast |  |
| `dev_stopped` | Sample run stopped — %1$d of %2$d frames shot, listed in %3$s | toast | toast |  |
| `dev_shoot_failed` | Shutter failed on frame %1$d: %2$s  —  %3$d frames shot, listed in %4$s | toast | toast | Note the order: %1$d frame, %2$s error, %3$d frames shot, %4$s file. |

### Transfer to phone (the page, its status lines and its legend)

| key | English | where | room | notes |
|---|---|---|---|---|
| `transfer_title` | TRANSFER TO PHONE | Transfer to phone page title (9 dp bold CAPITALS, cut with … before the status chip) | header; ≤ ~28 chars | Capitals. Same meaning as menu_transfer. |
| `transfer_chip_starting` | Starting… | Status chip at the top right of the Transfer page | chip (9.5 dp bold); ≤ ~12 chars (vi: «Đang khởi động…») | Ends with … |
| `transfer_chip_ready` | Ready | Status chip (green) | chip; ≤ ~12 chars (vi: «Sẵn sàng») | The phone can join now. |
| `transfer_chip_error` | Error | Status chip (red) | chip; ≤ ~12 chars (vi: «Lỗi») |  |
| `transfer_network` | Network | Small label above the Wi-Fi network name in the card | label (9 dp); ≤ ~20 chars | Wi-Fi network (SSID). |
| `transfer_password` | Password | Small label above the Wi-Fi password | label; ≤ ~20 chars |  |
| `transfer_instruction` | On your phone: join this Wi-Fi, then in Recipe Lab Studio: Import → From camera (Wi-Fi) → Already on the camera's Wi-Fi | Transfer page instruction (11 dp, wraps, at most 3 lines; the 3rd is cut with …) | ≤ ~280 chars | **Quotes Recipe Lab Studio's own UI labels**: 'Import → From camera (Wi-Fi) → Already on the camera's Wi-Fi'. Use **exactly** Studio's translations of ARB keys `importButton`, `importFromWifi`, `wifiAlreadyOn` for the same language. Keep the arrows →. |
| `sync_title` | SYNC RECIPES | Sync recipes page title (CAPITALS) | header; ≤ ~28 chars | Same meaning as menu_sync. |
| `sync_instruction` | On your phone: join this Wi-Fi, then in Recipe Lab Studio: Import → Sync recipes → Already on the camera's Wi-Fi | Sync page instruction (wraps, ≤ 3 lines) | ≤ ~280 chars | Quotes Studio's labels `importButton` → `syncRecipes` → `wifiAlreadyOn` — use Studio's translations exactly. |
| `transfer_hint_retry` | Is Airplane Mode on? Press MENU, then open Transfer to phone again | Transfer page instruction after a failure | ≤ ~280 chars | Names menu_transfer. 'Airplane Mode' = the camera's own setting; use the term Sony's menu uses. |
| `transfer_hotspot_unavailable` | This camera has no Wi-Fi Direct mode | Transfer page red problem line (11 dp bold, one line, cut with …) | ≤ ~90 chars | 'Wi-Fi Direct' is a standard name — keep. |
| `transfer_hotspot_refused` | The camera's Wi-Fi could not be turned on | Problem line | ≤ ~90 chars |  |
| `transfer_hotspot_no_config` | The camera has no Wi-Fi Direct network set up | Problem line | ≤ ~90 chars |  |
| `transfer_hotspot_error` | Camera Wi-Fi error: %1$s | Problem line | ≤ ~70 chars + error | %1$s error. |
| `transfer_hotspot_failed` | The camera's Wi-Fi failed (error %1$s) | Problem line | ≤ ~70 chars + code | %1$s error code. |
| `transfer_hotspot_timeout` | The camera's Wi-Fi did not start | Problem line | ≤ ~90 chars |  |
| `transfer_no_card` | No memory card (%1$s) | Problem line | ≤ ~70 chars | %1$s detail. |
| `transfer_port_failed` | Cannot serve on port %1$s: %2$s | Problem line | ≤ ~70 chars | %1$s port number, %2$s error. 'serve' = run the server. |
| `transfer_waiting` | Waiting for the phone… | Footer line after the address (9.5 dp, cut with …) | ≤ ~60 chars | Ends with … |
| `transfer_phone_joined` | A phone joined the camera's Wi-Fi | Footer line | ≤ ~60 chars |  |
| `transfer_phone_left` | The phone left the camera's Wi-Fi | Footer line | ≤ ~60 chars |  |
| `transfer_totals` | %1$d requests  ·  %2$s  ·  %3$s | Footer totals line (cut with …) | ≤ ~90 chars | %1$d requests, %2$s megabytes sent (e.g. '12.3 MB'), %3$s rate ('1.2 MB/s'). Keep '  ·  '. 'requests' = HTTP requests. |
| `transfer_totals_active` | %1$d requests  ·  %2$s  ·  %3$s  ·  %4$d active | Footer totals line while downloads run | ≤ ~90 chars | %4$d active (in-progress) requests. |
| `action_stop` | stop | Legend (MENU) on the Transfer/Sync page | legend; ≤ ~10 chars (vi: «dừng») | Stop the transfer (closes the page). |

## Name keys (not in `TextEn.java`)

A translation adds these under keys made from the canonical English with `Lang.slug` (lower case, every run of other
characters one `_`). English itself never has them: the canonical data in `Recipes.java` / `Params.java` is the English
and the fallback, so **a key you leave out shows the English**, and a translation equal to the English shows nothing
extra. The list is the full set, as `TextVi.java` has it; `LangTest` names any one a table is missing.


### Chip labels (`row_*`)

The small label over each chip in the bottom panel (9 sp), and the setting's name inside the "Not written — …: SAT, DRO" and "WRITE FAILED on …" toasts. English uses camera-style abbreviations in capitals; translations may use the term Sony's menu uses in that language, abbreviated. **chip label: aim ≤ ~8 chars, hard ceiling ~12** (the strip scrolls, so it never cuts, but every long label pushes the other chips off screen).

| key | English (canonical) | meaning | vi (length reference) |
|---|---|---|---|
| `row_recipe` | RECIPE | the recipe line (name) | Công thức |
| `row_style` | STYLE | Creative Style | Kiểu |
| `row_sat` | SAT | saturation | Bão hòa |
| `row_con` | CON | contrast | Tương phản |
| `row_sharp` | SHARP | sharpness | Sắc nét |
| `row_pp` | PP | Picture Profile on/off | PP |
| `row_effect` | EFFECT | Picture Effect | Hiệu ứng |
| `row_sub` | SUB | the effect's sub-option (tint/tone/colour) | Phụ |
| `row_wb` | WB | white balance mode | WB |
| `row_kelvin` | KELVIN | colour temperature | Kelvin |
| `row_a_b` | A-B | WB fine-tune amber–blue axis | Hổ phách–Lam |
| `row_g_m` | G-M | WB fine-tune green–magenta axis | Lục–Tím |
| `row_ev` | EV | exposure compensation | Bù sáng |
| `row_dro` | DRO | Dynamic Range Optimizer | DRO |
| `row_quality` | QUALITY | image quality (RAW/JPEG) | Chất lượng |
| `row_gamma` | GAMMA | Picture Profile gamma | Gamma |
| `row_color` | COLOR | Picture Profile colour mode | Chế độ màu |
| `row_black` | BLACK | PP black level | Mức đen |
| `row_b_gamma` | B.GAMMA | PP black gamma | Gamma đen |
| `row_b_range` | B.RANGE | PP black gamma range | Dải gamma đen |
| `row_knee` | KNEE | PP knee point | Knee |
| `row_slope` | SLOPE | PP knee slope | Độ dốc knee |
| `row_c_sat` | C.SAT | PP colour saturation (colour depth) | Độ bão hòa màu |
| `row_phase` | PHASE | PP colour phase | Pha màu |
| `row_s_curve` | S-CURVE | PP S-curve contrast | Đường cong S |
| `row_look` | LOOK | Style or Effect switch | Diện mạo |
| `row_mixer` | MIXER | Opens the colour mixer page; value on / off. Also the page's title | Trộn màu |
| `row_grade` | GRADE | Opens the colour grading page (tints for shadows, midtones, highlights); value on / off. Also the page's title | Phân màu |
| `row_lut` | LUT | The .cube look a recipe brings, its name and strength | LUT |

The values behind MIXER and GRADE (RED HUE, BLACKS, SHADOWS LUM …; `LutMix`, `LutGrade`) have canonical English names in
the logs and no `row_*` keys: on screen the pages name them with `lut_*`.

### Creative Styles (`style_*`)

The STYLE chip's value (13 sp bold) and the recipe card's Creative Style value. These are **Sony's Creative Style names: use exactly the names a Sony A6000 menu shows in that language** (Help Guide → Creative Style). Note `mono` is shown as *B&W* and `red-leaves` as *Autumn* (Sony: *Autumn Leaves*). **≤ ~12 chars.**

| key | English (canonical) | meaning | vi (length reference) |
|---|---|---|---|
| `style_standard` | Standard | runtime name `standard` | Chuẩn |
| `style_vivid` | Vivid | runtime name `vivid` | Sống động |
| `style_neutral` | Neutral | runtime name `neutral` | Trung tính |
| `style_portrait` | Portrait | runtime name `portrait` | Chân dung |
| `style_landscape` | Landscape | runtime name `landscape` | Phong cảnh |
| `style_mono` | B&W | runtime name `mono` | Đơn sắc |
| `style_clear` | Clear | runtime name `clear` | Trong |
| `style_deep` | Deep | runtime name `deep` | Đậm |
| `style_light` | Light | runtime name `light` | Nhạt |
| `style_sunset` | Sunset | runtime name `sunset` | Hoàng hôn |
| `style_night` | Night | runtime name `night` | Đêm |
| `style_red_leaves` | Autumn | runtime name `red-leaves` | Lá đỏ |
| `style_sepia` | Sepia | runtime name `sepia` | Sepia |

### Picture Effects (`effect_*`)

**One key, two places:** the EFFECT chip's value (English uses a short form, e.g. *Toy*, *Watercol*) and the recipe card / brand-list detail (full name, e.g. *Toy camera*, *Watercolour*). Write one name that works in both: the full Sony name if it is short, otherwise a recognisable short form. Use the names Sony's localized Picture Effect menu uses. **≤ ~14 chars.**

| key | English (canonical) | meaning | vi (length reference) |
|---|---|---|---|
| `effect_off` | chip: off · card: Off | runtime key `off` | Tắt |
| `effect_toy_camera` | chip: Toy · card: Toy camera | runtime key `toy-camera` | Đồ chơi |
| `effect_pop_color` | chip: Pop · card: Pop colour | runtime key `pop-color` | Màu pop |
| `effect_posterization` | chip: Poster · card: Posterization | runtime key `posterization` | Poster hóa |
| `effect_retro_photo` | chip: Retro · card: Retro | runtime key `retro-photo` | Ảnh cổ điển |
| `effect_soft_high_key` | chip: High-key · card: Soft high-key | runtime key `soft-high-key` | Sáng mịn |
| `effect_part_color` | chip: Part col · card: Part colour | runtime key `part-color` | Màu một phần |
| `effect_rough_mono` | chip: HC mono · card: HC mono | runtime key `rough-mono` | Đơn sắc tương phản |
| `effect_soft_focus` | chip: Soft foc · card: Soft focus | runtime key `soft-focus` | Lấy nét mềm |
| `effect_hdr_art` | chip: HDR art · card: HDR art | runtime key `hdr-art` | HDR nghệ thuật |
| `effect_richtone_mono` | chip: Rich mono · card: Rich-tone mono | runtime key `richtone-mono` | Đơn sắc nhiều tông |
| `effect_miniature` | chip: Miniature · card: Miniature | runtime key `miniature` | Thu nhỏ |
| `effect_illust` | chip: Illust · card: Illustration | runtime key `illust` | Minh họa |
| `effect_watercolor` | chip: Watercol · card: Watercolour | runtime key `watercolor` | Màu nước |

### Effect options (`sub_*`)

The SUB chip's value and, on the card, after the effect ("Toy camera · Warm"). Colour/tint names of Sony's Picture Effect options. **≤ ~10 chars.**

| key | English (canonical) | meaning | vi (length reference) |
|---|---|---|---|
| `sub_blue` | chip: blue · card: Blue | option of Soft high-key (tint), Part colour (colour kept) | Xanh dương |
| `sub_pink` | chip: pink · card: Pink | option of Soft high-key | Hồng |
| `sub_green` | chip: green · card: Green | option of Soft high-key, Toy camera, Part colour | Xanh lá |
| `sub_normal` | chip: normal · card: Normal | option of Toy camera | Thường |
| `sub_cool` | chip: cool · card: Cool | option of Toy camera | Mát |
| `sub_warm` | chip: warm · card: Warm | option of Toy camera | Ấm |
| `sub_magenta` | chip: magenta · card: Magenta | option of Toy camera | Đỏ tím |
| `sub_red` | chip: red · card: Red | option of Part colour | Đỏ |
| `sub_yellow` | chip: yellow · card: Yellow | option of Part colour | Vàng |
| `sub_posterization_color` | chip: color · card: Colour | option of Posterization | Màu |
| `sub_posterization_bw` | chip: bw · card: B&W | option of Posterization | Đen trắng |

### Image quality (`quality_*`)

The QUALITY chip value, the quality prompt ("Quality: RAW → RAW+JPEG") and the pill. Sony's quality names (RAW, RAW & JPEG, Fine, Standard). Keep RAW/JPEG; translate Fine/Std only as Sony does. **≤ ~12 chars.**

| key | English (canonical) | meaning | vi (length reference) |
|---|---|---|---|
| `quality_raw` | RAW |  | RAW |
| `quality_raw_jpg` | RAW+JPG |  | RAW+JPEG |
| `quality_jpg_fine` | JPG Fine |  | JPEG tinh |
| `quality_jpg_std` | JPG Std |  | JPEG chuẩn |

### Brands (`group_*`)

Rows of the brand list's left column (13 dp, **≤ ~14–16 chars**, not cut), the header over the recipes (in CAPITALS), the panel's brand line, and recipelab.io's brand filter. Brand names stay; only the descriptive ones (*Cine*, *Other Stocks*, *Pic Profiles*, *Fuji Sim*) are words.

| key | English (canonical) | meaning | vi (length reference) |
|---|---|---|---|
| `group_sony` | Sony |  | Sony |
| `group_fuji_sim` | Fuji Sim |  | Fuji Film Sim |
| `group_fuji_film` | Fuji Film |  | Fujifilm |
| `group_kodak` | Kodak |  | Kodak |
| `group_cine` | Cine |  | Điện ảnh |
| `group_ricoh_gr` | Ricoh GR |  | Ricoh GR |
| `group_leica` | Leica |  | Leica |
| `group_hasselblad` | Hasselblad |  | Hasselblad |
| `group_canon_nikon` | Canon / Nikon |  | Canon / Nikon |
| `group_pana_olympus` | Pana / Olympus |  | Panasonic / Olympus |
| `group_other_stocks` | Other Stocks |  | Film khác |
| `group_ilford` | Ilford |  | Ilford |
| `group_pic_profiles` | Pic Profiles |  | Picture Profile |

### Recipes (`recipe_*`)

The recipe's display name: panel (21 sp bold, cut with … beyond ~36 chars), pill, brand list (13 dp, ≤ ~40 chars), toasts, and recipelab.io (via `data/names.json`). **Film, camera and brand names are proper nouns: never translate them** (Portra, Velvia, Classic Chrome, Tri-X, Cinestill, Ilford HP5, S-Log3…). Translate only descriptive words — parentheses like *(portrait)*, *(yellow filter)*, *(daylight)*, *(pushed)*, *(flat-ish)*, and descriptive names like *Classic Cinema*, *Factory (ST)*. Fujifilm simulations: if Fujifilm's own cameras show a localized descriptor in that language (PROVIA/Standard…) follow it, else keep the English. Sony picture-profile gammas (S-Log2, Cine1, ITU709, HLG, Movie, Still) are Sony's names: keep them. A translated name shows the canonical English in small type under it on the panel, so a name identical to English is fine and common.

| key | English (canonical) | meaning | vi (length reference) |
|---|---|---|---|
| `recipe_factory_st` | FACTORY (ST) |  | Factory Standard |
| `recipe_sony_pt_portrait` | Sony PT (portrait) |  | Sony PT (Chân dung) |
| `recipe_sony_nt_neutral` | Sony NT (neutral) |  | Sony NT (Trung tính) |
| `recipe_sony_vv_vivid` | Sony VV (vivid) |  | Sony VV (Sống động) |
| `recipe_sony_vv2` | Sony VV2 |  | Sony VV2 |
| `recipe_sony_fl_film_like` | Sony FL (film-like) |  | Sony FL (Giống phim) |
| `recipe_sony_in_instant` | Sony IN (instant) |  | Sony IN (Tức thì) |
| `recipe_sony_sh_soft_high_key` | Sony SH (soft high-key) |  | Sony SH (Sáng mịn) |
| `recipe_provia` | Provia |  | PROVIA Chuẩn |
| `recipe_velvia` | Velvia |  | Velvia Sống động |
| `recipe_astia` | Astia |  | ASTIA Mềm |
| `recipe_classic_chrome` | Classic Chrome |  | Classic Chrome |
| `recipe_classic_negative` | Classic Negative |  | Classic Negative |
| `recipe_nostalgic_neg` | Nostalgic Neg |  | Nostalgic Neg. |
| `recipe_reala_ace` | Reala Ace |  | REALA ACE |
| `recipe_pro_neg_std` | Pro Neg Std |  | PRO Neg. Chuẩn |
| `recipe_pro_neg_hi` | Pro Neg Hi |  | PRO Neg. Cao |
| `recipe_eterna` | Eterna |  | ETERNA Điện ảnh |
| `recipe_eterna_bleach_bypass` | Eterna Bleach Bypass |  | ETERNA Bleach Bypass |
| `recipe_acros` | Acros |  | ACROS |
| `recipe_acros_ye_yellow_filter` | Acros +Ye (yellow filter) |  | ACROS +Ye (Kính vàng) |
| `recipe_acros_r_red_filter` | Acros +R (red filter) |  | ACROS +R (Kính đỏ) |
| `recipe_acros_g_green_filter` | Acros +G (green filter) |  | ACROS +G (Kính xanh lá) |
| `recipe_sepia` | Sepia |  | Sepia |
| `recipe_fuji_pro_400h` | Fuji Pro 400H |  | Fuji Pro 400H |
| `recipe_fuji_fortia_50` | Fuji Fortia 50 |  | Fuji Fortia 50 |
| `recipe_fuji_superia_400` | Fuji Superia 400 |  | Fuji Superia 400 |
| `recipe_fuji_c200` | Fuji C200 |  | Fuji C200 |
| `recipe_fuji_natura_1600` | Fuji Natura 1600 |  | Fuji Natura 1600 |
| `recipe_kodak_portra_160` | Kodak Portra 160 |  | Kodak Portra 160 |
| `recipe_kodak_portra_400` | Kodak Portra 400 |  | Kodak Portra 400 |
| `recipe_kodak_portra_800` | Kodak Portra 800 |  | Kodak Portra 800 |
| `recipe_kodak_gold_200` | Kodak Gold 200 |  | Kodak Gold 200 |
| `recipe_kodak_ultra_max_400` | Kodak Ultra Max 400 |  | Kodak Ultra Max 400 |
| `recipe_kodak_color_plus_200` | Kodak Color Plus 200 |  | Kodak Color Plus 200 |
| `recipe_kodak_ektar_100` | Kodak Ektar 100 |  | Kodak Ektar 100 |
| `recipe_kodak_ektachrome_e100` | Kodak Ektachrome E100 |  | Kodak Ektachrome E100 |
| `recipe_kodachrome_64` | Kodachrome 64 |  | Kodachrome 64 |
| `recipe_kodak_vision3_500t_daylight` | Kodak Vision3 500T (daylight) |  | Kodak Vision3 500T (Daylight) |
| `recipe_kodak_vision_200t_asteroid_city` | Kodak Vision 200T (Asteroid City) |  | Kodak Vision 200T (Asteroid City) |
| `recipe_kodak_tri_x_400` | Kodak Tri-X 400 |  | Kodak Tri-X 400 |
| `recipe_kodak_t_max` | Kodak T-Max |  | Kodak T-Max |
| `recipe_kodak_tri_x_1600_pushed` | Kodak Tri-X 1600 (pushed) |  | Kodak Tri-X 1600 (Push) |
| `recipe_cinestill_50d_blue_velvet` | Cinestill 50D (Blue Velvet) |  | CineStill 50D (Blue Velvet) |
| `recipe_cinestill_800t` | Cinestill 800T |  | CineStill 800T |
| `recipe_classic_cinema` | Classic Cinema |  | Điện ảnh cổ điển |
| `recipe_rec709_video_flat_ish` | Rec709 Video (flat-ish) |  | Video Rec.709 (phẳng) |
| `recipe_gr_positive_film` | GR Positive Film |  | GR Positive Film |
| `recipe_gr_negative_film` | GR Negative Film |  | GR Negative Film |
| `recipe_gr_bleach_bypass` | GR Bleach Bypass |  | GR Bleach Bypass |
| `recipe_gr_retro` | GR Retro |  | GR Retro |
| `recipe_gr_cross_process` | GR Cross Process |  | GR Cross Process |
| `recipe_gr_hi_contrast_b_w` | GR Hi-Contrast B&W |  | GR Đen trắng tương phản |
| `recipe_gr_hard_monotone` | GR Hard Monotone |  | GR Đơn sắc cứng |
| `recipe_gr_soft_monotone` | GR Soft Monotone |  | GR Đơn sắc mềm |
| `recipe_leica_contemporary` | Leica Contemporary |  | Leica Contemporary |
| `recipe_leica_classic` | Leica Classic |  | Leica Classic |
| `recipe_leica_eternal` | Leica Eternal |  | Leica Eternal |
| `recipe_leica_monochrom` | Leica Monochrom |  | Leica Monochrom |
| `recipe_hasselblad_hncs_natural` | Hasselblad HNCS Natural |  | Hasselblad HNCS Tự nhiên |
| `recipe_canon_standard` | Canon Standard |  | Canon Chuẩn |
| `recipe_canon_portrait` | Canon Portrait |  | Canon Chân dung |
| `recipe_canon_faithful` | Canon Faithful |  | Canon Trung thực |
| `recipe_nikon_flat` | Nikon Flat |  | Nikon Phẳng |
| `recipe_nikon_vivid` | Nikon Vivid |  | Nikon Sống động |
| `recipe_pana_l_monochrome_d` | Pana L.Monochrome D |  | Panasonic L.Monochrome D |
| `recipe_pana_l_classicneo` | Pana L.ClassicNeo |  | Panasonic L.Classic Neo |
| `recipe_olympus_pop_art` | Olympus Pop Art |  | Olympus Pop Art |
| `recipe_olympus_pale_light` | Olympus Pale & Light |  | Olympus Nhạt sáng |
| `recipe_agfa_vista_200` | Agfa Vista 200 |  | Agfa Vista 200 |
| `recipe_agfa_ultra_100` | Agfa Ultra 100 |  | Agfa Ultra 100 |
| `recipe_polaroid_instax` | Polaroid / Instax |  | Polaroid / instax |
| `recipe_ilford_hp5` | Ilford HP5 |  | Ilford HP5 |
| `recipe_ilford_fp4` | Ilford FP4 |  | Ilford FP4 |
| `recipe_ilford_delta_100` | Ilford Delta 100 |  | Ilford Delta 100 |
| `recipe_ilford_delta_3200` | Ilford Delta 3200 |  | Ilford Delta 3200 |
| `recipe_ilford_pan_f_50` | Ilford Pan F 50 |  | Ilford Pan F 50 |
| `recipe_s_log2` | S-Log2 |  | S-Log2 |
| `recipe_s_log3_cine` | S-Log3 Cine |  | S-Log3 Cine |
| `recipe_s_log3` | S-Log3 |  | S-Log3 |
| `recipe_itu709` | ITU709 |  | ITU709 |
| `recipe_hlg` | HLG |  | HLG |
| `recipe_movie` | Movie |  | Movie |
| `recipe_still` | Still |  | Still |
| `recipe_cine1` | Cine1 |  | Cine1 |
| `recipe_cine2` | Cine2 |  | Cine2 |
| `recipe_cine3` | Cine3 |  | Cine3 |
| `recipe_cine4` | Cine4 |  | Cine4 |
| `recipe_itu709_800` | ITU709(800%) |  | ITU709(800%) |

## Risky strings (check these on a camera first)

- Menu titles and details are **never cut**: a long `menu_*` / `dev_*` string runs off the screen. Longest English
  details: `menu_dev_detail`, `menu_transfer_detail`, `menu_sync_detail`, `dev_samples_detail` (~55 chars).
- The 4-pill prompt (`button_rename`, `button_share`, `button_delete`, `button_cancel`) is the tightest row of buttons.
- `lang_name` values *Bahasa Indonesia* / *Bahasa Melayu* are the widest language names in the Language row.
- Long English toasts already wrap to 2–3 lines: `unlock_hint` (+ `locked_*`), `isp_untested`, `report_saved`,
  `write_failed_*`, `dev_shoot_failed`.
- `effect_*` must work both as a short chip value and as the full name on the card.
- Thai: mark placement on Android 2.3 (see Fonts), and the card falls back from Studio's font to the Thai one.

