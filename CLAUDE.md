# Recipe Lab — agent rules

A PlayMemories (PMCA) camera app for the Sony A6000: 76 film-look recipes, plus a factory reset, written straight into the
camera's settings store. Native lib (ndk-build, NDK r16b) + Java, no Gradle.

Read [docs/CONTRIBUTING.md](docs/CONTRIBUTING.md) and [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) before changing anything.
The rules below are the ones that break things when ignored.

## Branching

- **There is one long-lived branch: `main`.** Work branches are cut from it and squash-merged back.
  `main` is not "releases only" — it carries unreleased work between releases, and a release is a
  tag on it, not a branch of its own. Do not commit to it directly; go through a PR.
- Branch off `main`: `feat/<issue>-<slug>` or `feat/<slug>`, likewise `fix/`, and also
  `docs/ refactor/ chore/ build/ ci/ perf/ test/`.
- A GitHub issue is not required. If one exists, put its number in the branch name; otherwise drop the
  number and use `<type>/<slug>`. Never open an issue just to have one, and never invent a number.
- **Never open a PR unless asked.** Finish the change, commit, and stop there — pushing the branch
  and opening the PR is the user's call. `/commit-and-pr` is that ask; so is "open a PR".
- **Never merge a PR yourself.** Open it and leave the merge to a human.
- **Rebase onto `main` before asking for a merge.** A PR whose base has moved on should have its
  checks run against the tip. `git fetch origin && git rebase origin/main`, then
  `git push --force-with-lease`.
- There is no `release/*` branch and no `hotfix/*` branch. A hotfix is an ordinary `fix/` branch
  PR'd into `main`, released by running **create-release** when it lands.
- Only semantic-release writes to `main` without a PR: the tag, and the `chore(release): X.Y.Z
  [skip ci]` manifest bump. That is why `main` carries no required status checks — a release commit
  is created with `[skip ci]`, so no check could ever pass for it.

## Commits

```
type(scope): subject

Closes #123
```

- **A commit references its issue when there is one**, in a footer: `Closes #N` when it finishes the
  issue, `Refs #N` when it is one step of several. The number comes from the branch name. No issue → no
  footer; do not guess a number.

- Types: `feat fix docs refactor perf test build ci chore revert`.
- Scopes: `ui input browser recipes tools build ci docs deps release`. Optional.
- **Do not write the issue number in the subject.** It goes in the `Closes #N` footer and the branch name;
  GitHub appends the PR number to the subject itself on squash merge.
- Subject ≤ 72 chars, imperative, no trailing period.
- **The PR title decides the release.** A squash merge leaves only the title, so it is what semantic-release
  reads: `fix:` → patch, `feat:` → minor, `!` → major, `chore:`/`docs:` → no release at all.

## Versions

- `AndroidManifest.xml` `android:versionName` is the **only** version in the tree, and holds the *next target
  release* (`X.Y.Z`, never a `-dev` suffix).
- **Never hand-edit a version, and never pick one.** semantic-release derives it from the commits and calls
  `tools/bump-version.sh` itself.
- Never add a version string to `README.md`, `MainActivity.java` or anywhere else —
  `tools/check-version.sh` fails the build if one reappears.
- `versionCode = MAJOR*10_000_000 + MINOR*100_000 + PATCH*1_000 + P`, `P=999` for a release, `P=N` for a
  dev build. A build derives this itself; it never rewrites the checked-in manifest.

## Never commit

- APKs (`dist/` no longer holds one — releases carry the binaries)
- keystores, or anything decoded from `ANDROID_KEYSTORE_B64`
- `out/`, `jni/platform/errno.h.updater_only`

## Building

- Windows: `build.cmd`. Linux/WSL/CI: `./build.sh` (needs `ANDROID_NDK` pointing at **r16b** — later NDKs
  cannot build this target).
- Keep `build.cmd` and `build.sh` in step. A change to one needs the same change in the other.
- The `errno.h` park must stay reversible (`build.sh` does it from an `EXIT` trap). A build that leaves the
  submodule dirty is a bug.
- `./tools/test.sh` runs the unit tests: the `test` CI job, also run by `dev-build` and `create-release`; JDK 17 only, no SDK. Logic that needs no camera
  goes in `Params.java`, `Recipes.java`, `Favorites.java`, `DevTools.java`, `Keys.java`, `KeyProbe.java`, `Lang.java`,
  `CustomRecipes.java`, `CardLog.java`, `RecipeFormats.java` (and its `RecipeFormat*` versions), `Library.java`, `NameEntry.java`,
  `Dcf.java`, `TextFit.java`, `LutModel.java`, `LutMix.java`, `LutGrade.java`, `LutLook.java`, `LutOn.java`, `EditPage.java`, `LutChart.java`, `RecipeShareV3.java` (or another class `tools/test.sh` lists) **with a test**, never into `MainActivity`. All of them are compiled there **without** `android.jar`, so an `android.*` import
  in any of them breaks the job.
- **Every word on screen goes through `Lang`** (`Lang.t` with a key in `TextEn`, or `Lang.label` for names whose English
  is canonical data). A new or changed string needs every language's table too (context for each key in
  `docs/l10n-context.md`), then `tools/subset-font.py` so the CJK and Thai fonts have the glyphs — `LangTest` fails a missing key or glyph. Files the app writes
  (samples.txt, locks.txt, keys.txt, the RECIPLAB logs, the RECIPES recipe files) stay English, and so do the key logger and the self test. See [docs/LOCALIZATION.md](docs/LOCALIZATION.md).
- **Every function needs a route on keys every body has** (wheel, four-way, centre, MENU, shutter, TRASH). A new
  function becomes a row of the app menu (hold MENU), not a new key. Fn is the one shortcut; AEL, C1 and DISP are not
  bound (issue #18). The legend names Fn only when `KeyProbe` reports the key — never a per-model table.

## Files the app writes: versioned, every version readable

Every file the app writes for itself or for another app to read (recipe files, `PROFILES.TXT`, the transfer
protocol's JSON, anything new) carries a version (`format: N` line, `version` field, protocol number) from its first
release, and a reader per version.
- **A writer writes the newest version only; a reader reads every version ever released.** Model new formats on
  `RecipeFormats` (one class per version, the `format` line picks it), not on a single parser with `if`s.
- **Bump the version for any change an older reader would get wrong**: a key renamed, removed or given another
  meaning, a new required value, a new layout. A key an older reader already passes over, with a default that keeps
  the old meaning when absent, may join the current version (e.g. `clip=` in `PROFILES.TXT` format 1): say so in the
  format's docs and add a test that the released reader still reads it.
- **A version above the known one is newer, never broken**: leave the file alone (never rewrite it), and say "update
  the app" where a person sees it. A file with no version is the first one.
- Upgrading a file to a new version keeps what it holds (rewrite it in the new version), never drops it silently.
- A format shared with Recipe Lab Studio changes here first, with its vectors regenerated (`RECIPELAB_WRITE_GOLDEN=1`)
  and copied to Studio in the same change, whose reader covers the old and the new version.

## What CI cannot check

Nothing about recipes, settings-store IDs, live preview or key handling can be validated by a build. The unit
tests prove which bytes and parameters the app *sends*, not what the camera *does* with them. Those changes
need a real A6000, exercised **and power-cycled** — a look that vanishes after a power cycle was never stored.
Say so plainly rather than implying a green build or a green `test` means the change works.

## Release notes: check them on every commit

`release-notes/next.md` is what camera owners read at the top of the next GitHub release (and of the `dev`
prerelease). It is written by hand with `/release-notes` and shipped as it stands, so a wrong or stale line goes
out to users. Before every `git commit`:

1. Read `release-notes/next.md` (if it does not exist and the commit is user-facing, create it with `/release-notes`).
2. Make it match the code after this commit:
   - add a line if the commit changes what a user can do or see, or fixes a bug a user would notice;
   - edit or drop lines this commit makes wrong (a feature changed, renamed, reverted, or fixed before release);
   - drop lines for things no longer in the code.
3. Include the notes change in the same commit, or say in the commit's summary to the user that the notes were
   checked and need no change. Do not skip the check because the commit is "only" a refactor, fix or docs: those are
   where stale lines come from.

What belongs in the notes: only changes that affect how the app is used, and bugs that affect the user. Leave out
anything internal: docs, compatibility-table updates, refactors, tests, CI/build/release tooling, dependency bumps,
code structure, and fixes to bugs that never reached a release. No commit prefixes, hashes, slot IDs, file or class
names, or jargon. Never claim a change works on a body nobody tried. Details: `.claude/skills/release-notes/SKILL.md`.

## Releasing

Run the **create-release** workflow (`gh workflow run create-release.yml`, or `-f dry_run=true` to preview).
It releases whatever is on `main` at that moment, so releasing is a decision about timing, not about
merging anything. Full runbook in [docs/RELEASING.md](docs/RELEASING.md);
the `/create-release` skill walks it, notes first.
