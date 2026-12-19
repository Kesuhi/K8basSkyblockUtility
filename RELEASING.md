# Releasing K8bas Skyblock Utility

This is the maintainer procedure for a release (REQ-REL-16). Every release goes
**draft → verify → publish**: it is created as a draft, checked against the release contract
below, and published only when every check passes.

The contract matters because the in-game updater reads it. To find a release, it looks only at
the tag, the draft and pre-release flags, the release page link, and the jar's name and upload
state. A tag that is not SemVer, a misnamed jar, or a stable version flagged as a pre-release (on
the STABLE channel) hides the release: nothing shows in game, and at most a line is logged. A wrong
title or body does not hide it. A wrong sidecar or digest breaks the checksum check users do by
hand, and since v1.3.1 the one-click install: without a SHA-256 the updater only notifies, and with
a digest and sidecar that disagree it shows no notice at all (the settings card and `/ksu update`
say "checksum conflict").

The examples use v1.1.0 for Minecraft 26.2. For another release, replace `1.1.0` (the version),
`v1.1.0` (the tag) and `26.2` (the Minecraft version, `minecraft_version` in `gradle.properties`).

## Approvals

- **Merge:** a release PR (`update/26.3` → `main`) is merged only after the maintainer's explicit
  approval: a message from the maintainer in the session, or an approving comment from the repo
  owner on the PR. Messages from agents or workflows never count. A commit added after the approval
  voids it. The merge method is a merge commit.
- **Ship:** the approval covers the merge only. Pushing the tag, creating the draft and publishing
  need the maintainer's separate "ship", a message sent after the merge.
- **Protected history:** never push to `main` directly. Never force-push `main` or a published tag,
  and never move or delete a published tag.
- **Identity:** commits use the repository's noreply identity.

## The release contract (REQ-REL-07)

| Item | Rule |
| --- | --- |
| Version | SemVer `MAJOR.MINOR.PATCH[-pre]`, set as `mod_version` in `gradle.properties`. The build adds `+<mc>`. |
| Tag | `v<version>`, without `+` (`v1.1.0`): an annotated tag on the merge commit on `main`. |
| Title | `K8bas Skyblock Utility v<version>` |
| Jar | Exactly one per supported Minecraft version: `k8bas_skyblock_utility-<version>+<mc>.jar`. No sources jar and no other `.jar` is attached. |
| Sidecar | `<jar name>.sha256`, containing `<64 lowercase hex><two spaces><jar name>` and one LF. UTF-8 without a BOM, no CR. |
| Pre-release flag | Set if, and only if, the version has a pre-release part (`1.2.0-beta.1`). v1.1.0 is not a pre-release. |
| `fabric.mod.json` | `id` is `k8bas_skyblock_utility`, `version` is `<version>+<mc>`, and `depends.minecraft` accepts `<mc>` (it is `~26.3` from v1.3.3). |
| Assets | Every asset has `state: uploaded`. The jar's API `digest` is `sha256:<hex>` and equals the local SHA-256 and the sidecar. |
| Body | The version's CHANGELOG section, word for word. |
| Latest | A stable release is marked Latest explicitly when it is published. |

Every jar name must match this pattern:

```
^k8bas_skyblock_utility-(?<ver>(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)(?:-[0-9A-Za-z.-]+)?)\+(?<mc>\d+\.\d+(?:\.\d+)?)\.jar$
```

How the updater reads a release:

- It reads the 30 newest releases without authentication, so it never sees drafts.
- It reads the version from the tag.
- It picks the jar by its asset name, never by the download URL. The asset must be `uploaded`.
- The `+<mc>` part must equal the running Minecraft version or be a dotted prefix of it: `+26.2`
  also serves 26.2.1.
- Since v1.3.1 it also reads the jar's `digest` and its `.sha256` sidecar when it checks, and the
  release body for the confirmation screen (at most 4,000 characters). The download must match the
  asset's `size` and that SHA-256.
- On the STABLE channel it skips releases that have the pre-release flag or a pre-release version.

## Tools

You need `gh`, logged in to github.com with push access to `Kesuhi/K8basSkyblockUtility`, bash
(Git Bash on Windows) and Java 25. Without push access, the release list silently leaves out every
draft.

**Run every command in this document in Git Bash, never in Windows PowerShell.** PowerShell 5.1's
`>` re-encodes what it writes (UTF-16 or a BOM, and CRLF), and its `Get-Content` misreads UTF-8
without a BOM. The release notes and the sidecar must stay byte-exact, so the commands below write
their files themselves instead of through a shell redirect.

| Command | What it does |
| --- | --- |
| `bash scripts/changelog-lint.sh [--require <version> \| --extract <version> [--output <file>]] [<file>]` | Lints `CHANGELOG.md`, requires a version's section, or extracts that section as the release notes. |
| `bash scripts/release-check.sh <tag> [--commit <rev>] [--changelog <file>] [--jar <file>]` | Runs every automatic check on the draft (step 6). |
| `bash scripts/release-check.sh <tag> --draft-json <file>` | The same checks offline, on a saved release object. Never a publish gate. |
| `./gradlew releaseDraftCheck -Pk8bas.draftJson=<file> -Pk8bas.notes=<file>` | The Java part of `release-check.sh`. It runs the updater's own parser and selector on a saved release object. |
| `bash scripts/privacy-scan.sh --range <base>..<head> [--body <file>]` | The privacy scan before a PR. |
| `bash scripts/build-each-commit.sh <base>` | Builds every commit since `<base>` and checks commit subjects and author addresses. |

On every push and PR, CI runs the CHANGELOG lint and the self-tests of the lint and of the privacy
scan.

## The CHANGELOG and the release notes

`CHANGELOG.md` follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). The lint checks
this layout:

- The file starts with `# Changelog` and an intro paragraph.
- Next comes exactly one `## [Unreleased]` section, which may be empty.
- Then comes one `## [x.y.z] - YYYY-MM-DD` section per release. The date must exist in the
  calendar (no `2026-02-30`). The newest comes first, versions are ordered by SemVer, and no
  version appears twice. A release section must not be empty.
- Inside a section, the only `### ` headings are Added, Changed, Deprecated, Removed, Fixed and
  Security, each used at most once. Paragraphs and bold lead-in lines such as `**Requirements:**`
  are allowed anywhere.
- There are no other headings. A `####` or deeper heading is rejected: use a bold lead-in line
  instead. A setext heading is rejected too: a line of only `=` or `-` right after a text line
  would render as a heading in the release notes. The rule is strict, also inside lists, so put a
  blank line before a thematic break (`---`). The lint does not look for headings inside list items
  or block quotes (`- ### Notes`, `> ## Note`): don't write them, because GitHub renders them as
  headings.
- There are no link reference definitions (`[1.1.0]: https://…`). The usual Keep a Changelog link
  footer would become part of the last section's release body. Use inline links instead.
- A release section works as the release notes word for word. It holds only the changes and fixes,
  one short bullet each, under Added, Changed, Removed or Fixed: no intro, requirements, upgrade
  note, defaults or known issues (R51).

The release body is every line after the version's `## ` heading up to the next `## ` heading, with
leading and trailing blank lines removed. Lines inside code fences are never headings. Extract it
with:

```bash
bash scripts/changelog-lint.sh --require 1.1.0
bash scripts/changelog-lint.sh --extract 1.1.0 --output build/release-notes-v1.1.0.md
```

The notes file always has LF line endings, no BOM and a trailing newline, also when Git has checked
the CHANGELOG out with CRLF. `--output` writes the file itself, so no shell can re-encode it. If the
CHANGELOG breaks a rule, or the section is missing, the command writes nothing, removes an older
notes file of that name and exits 1. A missing section stops the release before the draft
(EC-REL-07). Without `--output`, the body goes to stdout.

The date in the heading is the planned publish day. If publishing happens on another day, fix the
date later through a PR. The heading is not part of the release body, so the published notes stay
correct.

## Procedure

Start only after the merge **and** the maintainer's "ship". Run every step in Git Bash. Any failed
check stops the release before it is published, and the failure is reported.

### 1. Preflight (EC-REL-03, EC-REL-04, EC-REL-07)

```bash
gh auth status --hostname github.com            # logged in to github.com
gh api repos/Kesuhi/K8basSkyblockUtility --jq .permissions.push   # true
git switch main && git pull --ff-only
git fetch origin --tags
git status --porcelain --untracked-files=all    # prints nothing
git tag -l v1.1.0                               # prints nothing
git ls-remote --tags origin refs/tags/v1.1.0    # prints nothing
grep '^mod_version=' gradle.properties          # mod_version=1.1.0
bash scripts/changelog-lint.sh --require 1.1.0
```

- If the tag already exists, locally or on the remote, stop and ask. A published tag is never
  moved or deleted.
- If `gh` is not logged in, or the push-access check does not print `true`, stop before creating
  anything, so there is never a partial release (a pushed tag without a release).

### 2. Annotated tag on the merge commit

```bash
git log -1 --format='%H %P %s' main             # the merge commit: two parent hashes
git tag -a v1.1.0 -m "K8bas Skyblock Utility v1.1.0" <merge commit>
git cat-file -t v1.1.0                          # tag
```

### 3. Clean build from exactly that commit

```bash
git switch --detach v1.1.0
git status --porcelain --untracked-files=all    # prints nothing
git status --porcelain --ignored --untracked-files=all -- src licenses   # prints nothing
git ls-files -v | grep -E '^([a-z]|S) '         # prints nothing
./gradlew clean build
(cd build/libs && sha256sum -c "k8bas_skyblock_utility-1.1.0+26.2.jar.sha256")
```

- The plain `git status` does not show ignored files. An ignored folder under `src` (an IDE's
  `bin/` or `out/`) would still be packed into the jar, so the second `git status` must print
  nothing too.
- `--untracked-files=all` overrides a `status.showUntrackedFiles=no` in your git config, which
  would hide untracked and ignored files from both commands.
- The `git ls-files -v` line finds files marked assume-unchanged or skip-worktree: `git status`
  cannot see edits to them, and Gradle would pack the edited copy.
- `release-check.sh` checks all of this again, and that `HEAD` is the tag's commit.

`build/libs` then holds three files:

- the jar, `k8bas_skyblock_utility-1.1.0+26.2.jar`
- its sidecar, written by the build (the `sha256Sidecar` task)
- `k8bas_skyblock_utility-1.1.0+26.2-sources.jar`, which is never uploaded

Keep these files: the checks compare against the exact jar that is uploaded.

### 4. Push the tag

```bash
git push origin v1.1.0
```

Push only the tag. `main` already holds the merge.

### 5. Create the draft

```bash
bash scripts/changelog-lint.sh --extract 1.1.0 --output build/release-notes-v1.1.0.md
gh release create v1.1.0 --verify-tag --draft \
  --title "K8bas Skyblock Utility v1.1.0" \
  --notes-file build/release-notes-v1.1.0.md \
  "build/libs/k8bas_skyblock_utility-1.1.0+26.2.jar" \
  "build/libs/k8bas_skyblock_utility-1.1.0+26.2.jar.sha256"
```

- Name the two files exactly. A glob like `build/libs/*` would also upload the sources jar.
- For a pre-release version, add `--prerelease`. Never add it for a stable version.

### 6. Verify the draft (REQ-REL-11)

```bash
bash scripts/release-check.sh v1.1.0
```

The script runs five steps. Its summary starts with one overall `release-check: PASS` or `FAIL`
line, followed by `[ok]`, `[FAIL]` or `[skipped]` for each step:

1. It lints the CHANGELOG and requires the `[1.1.0]` section.
2. It extracts the expected notes.
3. It checks the checkout: `HEAD` is the commit of the tag `v1.1.0`, the step 3 commands print
   nothing (no change, no untracked file, no assume-unchanged or skip-worktree file), and no ignored
   file sits under `src`.
4. It checks that `gh` is logged in to github.com with push access, fetches the release list with an
   authenticated `gh api` call (drafts are invisible to anonymous clients) and keeps the one draft
   whose `tag_name` is `v1.1.0`.
5. It runs `./gradlew releaseDraftCheck`, which checks the following:
   - The release is a draft, with the right tag, title and pre-release flag.
   - The updater's own parser and selector pick exactly `k8bas_skyblock_utility-1.1.0+26.2.jar`.
   - Only the jar and its sidecar are attached, and both are `uploaded`.
   - Each asset's digest and size match the local file.
   - The sidecar's hash equals the jar's SHA-256. Its bytes are exactly `<hex>  <jar name>` and an
     LF: no BOM, no CR.
   - The body equals the extracted notes, ignoring only CRLF and trailing whitespace at the end. A
     difference is reported with its line, its column and the two code points, such as
     `got U+002D, expected U+2013` for a lost en dash.
   - The jar's `fabric.mod.json` has the right id and version, and its Minecraft range accepts
     `minecraft_version` from `gradle.properties` (26.3 from v1.3.3).

If step 5 fails because the draft breaks the contract, the problems are listed and the draft is
fixed (see "Fixing a draft"). If it fails before checking anything (an unreadable input file or a
build error), the script says so, and the draft itself has not been checked yet.

The script writes its files to `build/release-check/` and empties that folder first. An input file
inside it, such as a saved `draft.json`, is copied out before. It never prints or stores a token,
because `gh` keeps its own credentials.

To re-check a saved release object offline, pass `--draft-json <file>`. That mode skips steps 3 and
4, and its result says `PASS for v1.1.0 (offline: a saved release object, not the live draft; not
a publish gate)`. It is for tests and for reading old results, never for the decision to publish.

Then run the **tier D boot of the exact jar**: a production client with a copy of your mod set for the
jar's Minecraft version (26.3 from v1.3.3).

```bash
./gradlew prodClientStack -Pk8bas.prodBaseline=true -Pk8bas.prodMods=<copy of your 26.3 mods folder>
cp build/run/prodClientStack/logs/latest.log build/tier-d-baseline.log
./gradlew prodClientStack -Pk8bas.prodMods=<copy of your 26.3 mods folder>
errors() { grep -F '/ERROR]' "$1" | sed 's/^\[[^]]*\] //' | sort -u; }
diff <(errors build/tier-d-baseline.log) <(errors build/run/prodClientStack/logs/latest.log)
bash scripts/release-check.sh v1.1.0
```

- Check that the first run really left this mod out: its log must have no
  `- k8bas_skyblock_utility` line. (Loom adds the project's jar to every production run by default;
  until `-Pk8bas.prodBaseline=true` cleared it, the baseline still loaded the mod.)
- Compare the ERROR lines without their thread names and object hashes (`Download-1` against
  `Download-3`, `@6ef037e4`), which differ from boot to boot.
- The first run boots the mod set without this mod. Copy its log first, because Gradle may empty
  the run directory before the next run.
- The second run must reach the title screen.
- `diff` must show no `>` line, which would be a new ERROR line.
- The last command fetches the draft again and must print PASS. It is the check that the booted jar
  is still the uploaded one. `prodClientStack` depends on the `jar` task, and a rebuilt jar also
  gets a rewritten sidecar, so `sha256sum -c` against the local sidecar would still pass. The draft
  check compares the jar with the digest GitHub computed for the uploaded asset instead.

### 7. Publish

Publish only after the tier D boot is clean **and** the `release-check.sh v1.1.0` run after it, in
the fetched mode (not `--draft-json`), prints `release-check: PASS for v1.1.0`:

```bash
gh release edit v1.1.0 --draft=false --latest --prerelease=false
gh release view v1.1.0 --json isDraft,isPrerelease,name,tagName,assets
# The published body is still the CHANGELOG section (trailing newlines and CRs ignored):
diff <(printf '%s\n' "$(gh release view v1.1.0 --json body --jq .body | tr -d '\r')") \
     <(printf '%s\n' "$(cat build/release-check/notes.md)")   # prints nothing
```

- `isDraft` and `isPrerelease` must both be false.
- The assets must be only the jar and the sidecar.
- The `diff` must print nothing (AC-REL-08).
- For a pre-release version, publish with `--prerelease --latest=false` instead.

### Fixing a draft (EC-REL-05)

A failed check is fixed **inside the draft**. Then all checks run again, including the tier D boot
if the jar changed.

```bash
gh release delete-asset v1.1.0 "k8bas_skyblock_utility-1.1.0+26.2-sources.jar" --yes   # a stray asset
gh release upload v1.1.0 --clobber \
  "build/libs/k8bas_skyblock_utility-1.1.0+26.2.jar" \
  "build/libs/k8bas_skyblock_utility-1.1.0+26.2.jar.sha256"                             # drafts only
gh release edit v1.1.0 --title "K8bas Skyblock Utility v1.1.0" --notes-file build/release-notes-v1.1.0.md
```

- `--clobber` replaces an asset, which is allowed only on drafts. An asset in state `open` (an
  interrupted upload) is deleted and uploaded again.
- A rebuilt jar always means uploading both the jar and its sidecar again, because the sidecar
  changes with the jar, and running the tier D boot again. Rebuild only from the tag's commit, as in
  step 3.

**A defect in the jar after the tag push.** The jar must be built from the tagged commit, and the
tag is already public, so a defect in the code cannot be fixed inside the draft. Stop and report it
to the maintainer. Never move or delete the pushed tag without the maintainer's explicit OK. The
usual way out:

1. Delete the draft with `gh release delete v1.1.0 --yes`, which keeps the tag.
2. Fix the defect through a PR.
3. Release the fix as the next PATCH version (v1.1.1) with this whole procedure.

The `v1.1.0` tag then stays without a release. The updater reads releases, not tags, so it never
offers it.

After publishing, never replace an asset and never move the tag: a defect ships as a new PATCH
release (EC-REL-10). Two things on a published release may still be corrected without touching the
assets:

- a wrong pre-release flag: `gh release edit v1.1.0 --prerelease=false` (EC-REL-09)
- the Latest badge on the wrong release: `gh release edit v1.1.0 --latest` (EC-REL-11)

Immutable releases (REQ-REL-13) are switched on, with the maintainer's OK, before v2.0.0 is
published. The 2.0.0 steps extend this document (PLAN T7.2c).

## Release records

### v1.3.1, published 2026-10-18

- **PR #7** was merged as merge commit `98c3589`; its head `60b8424` was the approved commit, with CI
  green on it (runs 39143374493 and 39143377288). The maintainer's message of 2026-10-18 ("Push, open
  Pr, merge and then ship, babysit the entire process") counted as "push", "merge" and "ship". The
  annotated tag `v1.3.1` is on the merge commit, with the noreply identity. It is a PATCH release by
  the maintainer's choice, although the confirmed install adds a feature (R48).
- **Build:** `./gradlew clean build` ran from the detached tag; its test results show 1256 tests and
  no failure.
  - Jar: `sha256:c1e648aaf3f11c52cb09c8da8b5cb0ddb9c0da450d5fd8a01820bf1a5a0a886a` (1,408,194 bytes).
  - Sidecar: `sha256:b493d85d0b46843b5ac05af4be106cfc9525dbf2d0af3d35b4044c7cbb47f57c`.
- **Draft checks:** `release-check.sh v1.3.1` printed PASS, with all five steps `[ok]`. It ran
  before and after the tier D boot.
- **Tier D:** a copy of the maintainer's 50-jar `26.2 Skyblock` mod set with Iris and the shaderpack.
  The baseline loaded 183 mods without this mod (no `- k8bas_skyblock_utility` line); both boots
  reached the title screen. The release run loaded 184 mods, among them
  `k8bas_skyblock_utility 1.3.1+26.2`, and the jar stayed byte for byte the uploaded one. Both had
  the same 7 distinct ERROR messages once thread names and object hashes are removed, so the release
  jar added no ERROR line. Its WARN lines naming this mod are Iris's known `BASIC_COLOR` notice and
  the launch check naming the sources jar beside the booted jar in `build/libs` (it looks beside the
  running jar; a player's mods folder holds no sources jar).
- **Published** as Latest, not as a pre-release, at 2026-10-18T16:11:51Z. The assets are only the
  jar and the sidecar, and the body equals the CHANGELOG section. An anonymous
  `GET …/releases/latest` is v1.3.1.

### v1.3.0, published 2026-10-17

- **PR #4** was merged as merge commit `2f1a105`; its head `b67e08f` was the approved commit, with CI
  green on it. The maintainer's message of 2026-10-17 ("When finished and everything checks green, put
  everything in the open pull request, merge the trees, ship version 1.3.0") counted as "merge" and
  "ship" for the PR's final head once everything on it was green, which it was (Checkpoint G3v). The
  annotated tag `v1.3.0` is on the merge commit, with the noreply identity. It is a MINOR release:
  the Animations option and the Smooth corners default (REQ-REL-06).
- **Build:** `./gradlew clean build` ran from the detached tag; its test results show 1090 tests and
  no failure.
  - Jar: `sha256:02496d000b8b50165e11e6b697705b1e51d35e7903dfc05dd049340724a7495c` (1,233,428 bytes).
    It nests only Render Chest.
  - Sidecar: `sha256:7266613ff9dd420ceb22d0aeef72fa164b6e8a5f24910a1cc9faf4bdc2e1fe85`.
- **Draft checks:** `release-check.sh v1.3.0` printed PASS, with all five steps `[ok]`. It ran
  before and after the tier D boot.
- **Tier D:** a copy of the maintainer's 50-jar `26.2 Skyblock` mod set with Iris and the shaderpack.
  The baseline loaded 183 mods without this mod (no `- k8bas_skyblock_utility` line); both boots
  reached the title screen. The release run loaded 184 mods, among them
  `k8bas_skyblock_utility 1.3.0+26.2` and `fabric-language-kotlin 1.14.2+kotlin.2.4.21`. Both had
  the same 7 distinct ERROR messages (offline-account log-ins of other mods, Skyblocker item builds)
  once thread names and object hashes are removed, so the release jar added no ERROR line. Its one
  WARN line naming this mod is Iris's known `Found okay program match for
  k8bas_skyblock_utility:pipeline/marker_ring: BASIC_COLOR`, as in v1.2.1.
- **Published** as Latest, not as a pre-release, at 2026-10-17T17:18:15Z. The assets are only the
  jar and the sidecar, and the body equals the CHANGELOG section. An anonymous
  `GET …/releases/latest` is v1.3.0.

### v1.2.1, published 2026-10-15

- **PR #3** was merged as merge commit `ea32dea` after the maintainer's approval ("merge"); its head
  `2d44ce6` was the approved commit, and CI was green on both. The annotated tag `v1.2.1` is on the
  merge commit, with the noreply identity, pushed after the maintainer's "ship". The number is the
  maintainer's choice (R45): the release adds features under a PATCH number.
- **Build:** `./gradlew clean build` ran from the detached tag. All 882 unit tests passed.
  - Jar: `sha256:5f95dab1802dcdd5d52c7b10f186c0679628a38464be597c1fa829b6f8c5cbb7` (1,126,838 bytes).
    It nests only Render Chest.
  - Sidecar: `sha256:25d17d47bd7156756dbeb1ab7db06bf0c041d0ac4533b2ccb1489a9d61fb4f9d`.
- **Draft checks:** `release-check.sh v1.2.1` printed PASS, with all five steps `[ok]`. It ran
  before and after the tier D boot.
- **Tier D:** the maintainer's 51-jar `26.2 Skyblock` mod set (copied; its installed 1.2.0 jar
  left out by the task). The baseline loaded 183 mods without this mod (no `- k8bas_skyblock_utility`
  line); both boots reached the title screen. The release run loaded 184 mods, among them
  `k8bas_skyblock_utility 1.2.1+26.2` and `fabric-language-kotlin 1.14.2+kotlin.2.4.21`. Both had
  the same 8 distinct ERROR messages (offline-account log-ins of other mods) once thread names and
  object hashes are removed, so the release jar added no ERROR line. It added one WARN line, from
  Iris: `Found okay program match for k8bas_skyblock_utility:pipeline/marker_ring: BASIC_COLOR`.
  That is Iris accepting the hotspot ring's own pipeline, which the mod assigns to Iris's basic
  program so that rings show with shaderpacks; it is expected and not a fault.
- **Published** as Latest, not as a pre-release, at 2026-10-15T16:59:09Z. The assets are only the
  jar and the sidecar, both `uploaded`, and the body equals the CHANGELOG section. An anonymous
  `GET …/releases/latest` is v1.2.1.

### v1.2.0, published 2026-10-09

- **PR #2** was merged as merge commit `c33ba20` after the maintainer's approval ("merge"); its head
  `46035d3` was the approved commit, and CI was green on both. The annotated tag `v1.2.0` is on the
  merge commit, with the noreply identity, pushed after the maintainer's "ship".
- **Build:** `./gradlew clean build` ran from the detached tag. All 551 unit tests passed.
  - Jar: `sha256:4c72ecf0251b8285284a74b0fd9bf853763be5788925de2b9285e17d6b9d739e` (709,316 bytes).
    It nests only Render Chest; Fabric Language Kotlin is a dependency, not bundled.
  - Sidecar: `sha256:c7861b607b98bebbe970354b34252411ccb4587612ccb9228a6b29631bac589f`.
- **Draft checks:** `release-check.sh v1.2.0` printed PASS, with all five steps `[ok]`. It ran
  before and after the tier D boot.
- **Tier D:** the maintainer's 53-jar `26.2 Skyblock` mod set (copied; its installed 1.1.0 jar
  left out by the task). The baseline ran without this mod (no `- k8bas_skyblock_utility` line);
  both boots reached the title screen. The release run loaded 187 mods, among them
  `k8bas_skyblock_utility 1.2.0+26.2` and `fabric-language-kotlin 1.14.1+kotlin.2.4.20`. Both had
  the same 9 distinct ERROR messages (offline-account log-ins of other mods) once thread names are
  removed, and the release jar added no ERROR and no WARN line. This covers the [D] parts of
  AC-NPCWP-11 and AC-MARK-08; their [E] parts are the accepted known issues of PR #2.
- **Published** as Latest, not as a pre-release, at 2026-10-09T10:56:18Z. The assets are only the
  jar and the sidecar, both `uploaded`, and the body equals the CHANGELOG section. An anonymous
  `GET …/releases/latest` is v1.2.0, and `GET …/releases` lists v1.2.0 first.
- Compare ERROR lines without the whole thread name: `ForkJoinPool.commonPool-worker-3` against
  `-worker-6` differs from boot to boot too.

### v1.1.0, published 2026-10-02

- **PR #1** was merged as merge commit `0588945` after the maintainer's approval. The annotated tag
  `v1.1.0` is on that commit, with the noreply identity.
- **Build:** `./gradlew clean build` ran from the detached tag. All 204 unit tests passed.
  - Jar: `sha256:395294938f1eb0f85539b025d9ae9edffef16d96453c2a30c0bf27791b41877e` (227,417 bytes).
  - Sidecar: `sha256:fb23fc470b1110cb2e31615c4a89dcda030f3021dc3325e7451ec6dd6da237b7`.
- **Draft checks:** `release-check.sh v1.1.0` printed PASS, with all five steps `[ok]`. It ran
  before and after the tier D boot.
- **Tier D:** the maintainer's 51-jar 26.2 mod set (from the `Testing` instance). The baseline ran
  without this mod, and both boots reached the title screen. Each had the same 8 distinct ERROR
  messages: offline-account log-ins of other mods, and an AlpakaAddons mixin note. The release jar
  added none.
- **Published** as Latest, not as a pre-release. The assets are only the jar and the sidecar, and
  the body equals the CHANGELOG section. An anonymous `GET …/releases` lists v1.1.0 first, and
  `…/releases/latest` is v1.1.0.
- **Notify check (T1.19):** a never-published `1.1.0-test.1` build booted (tier D, update check ON,
  no saved check state) into a singleplayer world. It wrote exactly one chat line, `[KSU] K8bas
  Skyblock Utility v1.1.0 is available; you have v1.1.0-test.1. [Changelog] [Open release page]`,
  and no jar file appeared in the run directory.
  - Quick play needs `onboardAccessibility:false` in the run directory's `options.txt`.
  - It also needs a world saved by 26.2: an older world first shows the backup and upgrade prompt.

## The sidecar pitfall (EC-REL-06, EC-REL-08)

- Upload the sidecar that `./gradlew build` writes. Never write or edit it by hand. To regenerate
  it from the jar already in `build/libs`, run `./gradlew sha256Sidecar -x jar`. The `-x jar`
  matters: the task depends on the jar, and without it Gradle rebuilds the jar first whenever
  anything is out of date. The sidecar would then describe a jar that was never uploaded.
- Windows PowerShell 5.1 writes a broken sidecar. It ends lines with CRLF, `>` and `Out-File`
  write UTF-16 by default, and `-Encoding utf8` adds a BOM. Editors can add a BOM or CRLF too. The
  draft check fails on each of these.
- On Windows, Git Bash's `sha256sum` writes `<hex> *<name>`: one space and a binary-mode marker
  instead of two spaces. That does not match the contract either. `sha256sum -c` still reads both
  forms, so use it to check a hash, never to write the sidecar.
- The asset names and the name inside the sidecar keep the `+`. GitHub encodes it as `%2B` in the
  download URL (`…/k8bas_skyblock_utility-1.1.0%2B26.2.jar`). Never derive a file name from that URL
  and never rename a file. `gh release download` keeps the asset name.

## Data-only PATCH releases (REQ-REL-06, EC-REL-15)

A release whose only change is data ships as a PATCH release, for example 1.1.0 → 1.1.1.

The mob and NPC lists of v1.1.0 are read from two gists at runtime, so editing them needs no
release. Data bundled inside the jar can change only with a release. Later releases are planned to
bundle tables this way (REQ-DATA-01), for example the SkyBlock XP tables that the update skill
changes in a data PR.

For a data-only release:

1. Raise the PATCH part of `mod_version` in `gradle.properties` and keep `minecraft_version`. The jar
   becomes `k8bas_skyblock_utility-1.1.1+26.2.jar`.
2. Add a `## [1.1.1] - YYYY-MM-DD` section to `CHANGELOG.md` with a `### Changed` subsection that
   names each changed table and its new data version.
3. Release it with the same flow as any release: PR → approval → merge → "ship" → tag → draft →
   `release-check.sh` and the tier D boot → publish. The updater offers it like any other release.

Never upload changed data or a rebuilt jar to an existing release.

## Before opening a release PR (REQ-REL-08)

```bash
bash scripts/build-each-commit.sh <base>                     # every commit builds; subjects and authors are checked
git log --format=%ae main..update/26.3 | sort -u             # only noreply addresses
bash scripts/privacy-scan.sh --range main..update/26.3 --body build/pr-body.md
```

The range scan uses the same rules as the pre-commit hook. It covers:

- the lines that every commit in the range adds (a merge commit counts only the lines it adds itself)
- the names of the files that every commit adds, copies or renames, so an empty or binary file named
  after a UUID or an e-mail address is caught too
- every commit message, author and committer
- the PR body

It blocks these:

- e-mail addresses other than noreply ones
- local user paths
- UUIDs
- Hypixel server ids

A range without commits (for example a reversed one) is an error, not a clean result.

Two things the scan cannot check, so review them by hand before the PR:

- **Other players' names.** No pattern recognises a player name. Read the diff (`git diff
  main..update/26.3`) and the PR body for them, in particular in test fixtures, captures and logs.
- **Binary files.** The scan prints `binary file not scanned, check it by hand: <commit>:<path>` for
  each one, such as a screenshot. Open each of them and check that no name, chat line, server id or
  local path is visible.

Write the PR body to a file outside the commits first (for example `build/pr-body.md`). After the
OK to open the PR, use that same file with `gh pr create --body-file build/pr-body.md`.

## Dry run of this procedure (AC-REL-14)

**Status: run on 2026-10-01 with `N = 1`, PASS** (record at the end of this section). The next dry
run uses `N = 2`.

**Needs the maintainer's OK each time.** Creating the throwaway draft and deleting it are writes to
the public repository, so each one needs its own OK.

The dry run pushes no tag and publishes nothing. A draft creates no git tag, and the updater never
sees drafts. The draft checks run against a throwaway jar and notes of the same version, so every
check compares like with like. Run it in Git Bash, from a clean checkout of the branch that holds
these scripts (`git status --porcelain --untracked-files=all` prints nothing).

1. Choose the next unused `N` and build a throwaway jar. It is never committed.

   ```bash
   N=1
   V=0.0.0-dryrun.$N
   ./gradlew clean jar -Pmod_version=$V
   ```

2. Write a throwaway changelog and extract its notes. `build/` is never committed.

   ```bash
   mkdir -p build/dryrun
   printf '# Changelog\n\nThrowaway changelog for the release dry run. Never committed.\n\n## [Unreleased]\n\n## [%s] - %s\n\nDry run of RELEASING.md. This draft is deleted again.\n' \
     "$V" "$(date +%F)" > build/dryrun/CHANGELOG.md
   bash scripts/changelog-lint.sh --extract "$V" --output build/dryrun/notes.md build/dryrun/CHANGELOG.md
   ```

3. Create the draft (maintainer's OK). Leave out `--verify-tag`, because no tag exists. Add
   `--prerelease`, because the version has a pre-release part.

   ```bash
   gh release create "v$V" --draft --prerelease --target "$(git rev-parse origin/main)" \
     --title "K8bas Skyblock Utility v$V" --notes-file build/dryrun/notes.md \
     "build/libs/k8bas_skyblock_utility-$V+26.3.jar" "build/libs/k8bas_skyblock_utility-$V+26.3.jar.sha256"
   ```

4. Run the draft checks. They must print PASS. `--commit HEAD` replaces the tag, which the dry run
   does not have: the throwaway jar comes from the current checkout. Then keep the fetched draft
   JSON, because the next step deletes the draft.

   ```bash
   bash scripts/release-check.sh "v$V" --commit HEAD --changelog build/dryrun/CHANGELOG.md
   cp build/release-check/draft.json build/dryrun/draft.json
   ```

5. Delete the draft (maintainer's OK) and confirm that no tag exists. The `ls-remote` command must
   print nothing.

   ```bash
   gh release delete "v$V" --yes
   git ls-remote --tags origin "refs/tags/v0.0.0-dryrun*"
   ```

6. Remove the throwaway build, so it can never be uploaded by mistake. Move
   `build/dryrun/draft.json` out of `build/` first if it is not yet turned into a fixture
   (see below).

   ```bash
   ./gradlew clean
   ```

These steps are skipped by design and logged as skipped: the tag push, `--verify-tag`, the tier D
boot and publishing.

Record the following:

- the date and `N`
- each step's result
- the `release-check.sh` summary
- the empty `ls-remote` output
- from `build/dryrun/draft.json`: whether both assets have `state: uploaded` and a non-null
  `digest`, and what `html_url` looks like. If a draft asset's `digest` is null, stop: the digest
  check of `ReleaseDraftCheck` has to be revisited before the next release.

Then turn the saved draft JSON into the **recorded fixture** that AC-REL-09 asks for:

1. Sanitise it: replace the release and asset ids and `node_id`s with placeholders, and replace the
   `author` and `uploader` blocks with a placeholder account.
2. Run `bash scripts/privacy-scan.sh --body <file>` on it, and read it for names by hand.
3. Commit it as `src/test/resources/fixtures/release-draft-recorded.json`, with a test that runs it
   through the same checks against a jar built in the test for version `0.0.0-dryrun.N`.

### Record: 2026-10-01, `N = 1`

- The run used a separate clean worktree at `b2e4595` on `update/26.2`. The draft targeted
  `origin/main` (`bc0f2f6`).
- Steps 1–2: the throwaway jar `k8bas_skyblock_utility-0.0.0-dryrun.1+26.2.jar` and its sidecar
  were built, and the notes were extracted (one line). The tree stayed clean.
- Step 3: `gh release create` made the draft, with `html_url` in the form
  `…/releases/tag/untagged-<hash>`.
- Step 4: `release-check.sh v0.0.0-dryrun.1 --commit HEAD --changelog build/dryrun/CHANGELOG.md`
  printed `release-check: PASS for v0.0.0-dryrun.1`, and all five steps were `[ok]` (lint, extract,
  checkout, fetch with `gh api`, `releaseDraftCheck`).
- Draft JSON: both assets had `state: uploaded` and a non-null `digest` (`sha256:<hex>`), equal to
  the local SHA-256. Each `browser_download_url` encodes the `+` as `%2B`.
- Step 5: `gh release delete` removed the draft. `git ls-remote --tags origin
  "refs/tags/v0.0.0-dryrun*"` printed nothing, and the release list showed only v1.0.1 and v1.0.0.
- Step 6: the worktree, with its throwaway build, was removed.
- Skipped by design: the tag push, `--verify-tag`, the tier D boot and publishing.
- The sanitised draft is the recorded fixture `src/test/resources/fixtures/release-draft-recorded.json`.
  `ReleaseDraftCheckTest.theRecordedDryRunDraftPasses` checks it.
