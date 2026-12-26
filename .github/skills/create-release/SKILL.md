---
name: create-release
description: Create a stable Ki2 GitHub release (for example 17.0). Collects user-facing changes since the last stable release, writes short release notes, suggests the next version, creates a draft for human review, and publishes only after approval. Use when asked to create, cut, or publish a release. For preview releases use create-preview-release.
---

# Create a stable Ki2 release

A Ki2 release is a GitHub release in `valterc/ki2`. Publishing a release creates its git tag, and that tag push runs [`.github/workflows/android-release.yml`](../../workflows/android-release.yml). The workflow builds the APK, uploads `ki2-release.apk`, `icon.png` and `manifest.json`, and marks the release as **Latest**. The app downloads updates from the latest published release. Draft releases are ignored by the app.

The release notes are copied into `manifest.json` during the build and shown to users on the device. Get them right **before** publishing.

## Rules

- **Never publish without explicit human approval.** Always create a **draft** first and wait for the human to approve it.
- **Never pick the version on your own.** Suggest one and let the human confirm or change it.
- Never delete or edit existing published releases or tags unless the human asks you to.
- Ask questions with the ask-user / confirmation tool if one is available. Otherwise ask in chat and wait for the answer.

## Conventions (from release history)

- Tag = release title = version, format `MAJOR.MINOR` with no `v` prefix, for example `16.0`. Valid stable tags match `^[0-9]+\.[0-9]+$`.
- Each normal release bumps the major version: `14.0` → `15.0` → `16.0`. A minor bump such as `8.1` or `8.2` is only used for a small follow-up fix release.
- Releases target `main`.
- Preview tags look like `16.0-preview.1`. They are GitHub pre-releases and are never the baseline for a stable release.
- Ignore `0.8-karoo1` and the old `0.1`/`0.2` pre-releases. They are special or legacy releases and do not affect versions or notes.

## Steps

### 1. Check the repository state

```powershell
gh auth status
git fetch origin --tags
git status --short --branch
```

The release is built from `origin/main`. Write down the exact commit that will be released:

```powershell
git rev-parse origin/main
git --no-pager log -1 --format='%h %s (%cr)' origin/main
```

If local `main` is behind or ahead of `origin/main`, or there are uncommitted changes, tell the human. Unpushed local commits are **not** part of the release.

### 2. Find the last stable release

```powershell
gh release list --exclude-drafts --exclude-pre-releases --limit 20 --json tagName,publishedAt,isLatest
```

Use the newest tag that matches `^[0-9]+\.[0-9]+$` as `<last>`. Also check for an existing draft (`gh release list --limit 10`). If a draft for the next version already exists, ask the human whether to reuse it or replace it.

### 3. Collect the changes

```powershell
git --no-pager log <last>..origin/main --first-parent --format='%h %s'
```

Commits are usually squash merges named `Title (#123)`. If a title isn't clear enough, read the PR to see what users will notice:

```powershell
gh pr view 123 --json title,body,files --jq '{title, body, files: [.files[].path]}'
```

If there are no commits, stop and tell the human there is nothing to release.

### 4. Draft the release notes

Keep only changes a Ki2 user will notice. **Leave out**:

- README, docs, contribution guidance, license or notice updates
- CI, workflows, release process, signing, build, Gradle or dependency housekeeping with no user-visible effect
- Tests, mock or test devices, refactors, code cleanup, lint
- Changes that were added and then reverted within the same release

Write the notes in this style:

- A plain Markdown bullet list with `* `. No headings, intro, or closing text.
- One short line per item. Start with `Add`, `Fix`, `Improve` or `Update`.
- Plain, everyday words a cyclist understands. No class names, code terms, internal jargon, or long sentences.
- **No** contributor names, `@mentions`, PR or issue numbers, links, commit hashes, or "Full Changelog".
- Group by feature, not by PR. See [Grouping related changes](#grouping-related-changes).
- Order: new features (`Add`), then improvements (`Improve`/`Update`), then fixes (`Fix`).
- Put several small user-visible tweaks under one `* General improvements` item instead of listing each.
- Aim for about 3–8 items.

#### Grouping related changes

Several PRs often belong to the same feature. Group them before writing any notes:

1. Sort the user-facing commits into groups, one group per feature or area (for example switch batteries, overlay, audio alerts).
2. For each group, check whether the feature already existed in `<last>`. Look at the release notes of `<last>` and earlier releases, or check whether the code existed at that tag (`git --no-pager log <last> --oneline -S <keyword>`).
3. Write the notes for each group:
   - **New feature** (not in `<last>`): write **one** note that only says the feature was added, for example `* Add support for wireless switch battery status`. Everything that comes with the new feature is part of that note. Don't list where it shows up (data fields, graphic views, overlay), its alerts or settings, or the PRs that build on it, polish it or fix it. For example, `Add support for wireless switch battery status`, `Switch batteries views`, `Add switch batteries to graphic views` and `Add wireless switch battery to overlay` become just `* Add support for wireless switch battery status`.
   - **Existing feature changed or improved**: write one note for that feature. Name the changes from the different PRs together if users will notice them, for example `* Improve overlay: new compact layout and better text size`. If the changes are too small to list, write `* Improve overlay`. A new feature appearing inside an existing one (for example switch battery shown in the overlay) is part of the new feature's note, not an overlay improvement.
   - **Fix for an existing feature**: write a `Fix` note. Several fixes for the same feature can share one note, for example `* Fix overlay position and size after screen off`.
4. Never write a `Fix` note for a bug in a feature that is new in this release.

Compare against the last **stable** release, not against previews. A feature that first shipped in a preview such as `17.0-preview.1` is still new for stable users, so it gets a single `Add` note in `17.0`.

If previews exist for the stable version being prepared, carry forward all notes from those previews into the stable release notes. Use the latest preview's cumulative notes as the starting point, then add any user-visible changes since that preview that are not already covered. Check the full changes since the last stable release to ensure nothing is missed or duplicated. Do not omit preview notes simply because their changes are no longer in the latest commit range.

Example (16.0):

```markdown
* Fix Front/Rear Gear Data Types not working
* Fix connection issues at startup - wait for ANT to be ready
* Add support for cassettes with 13 cogs
* Add option to record device info to FIT file (unrelated to shifting data)
* Add rear gear audio alerts
* Add overlay ride profile filter
* Add support for preview updates
```

Bad: `* Refactored ShiftingGearingHelper to support 13 cogs by @someone in #123`.

Write the notes to a temporary file outside the repository, for example `$env:TEMP\ki2-release-notes.md`.

### 5. Suggest and confirm the version

- Default suggestion: `<last major + 1>.0`, for example `16.0` → `17.0`.
- If the only changes are a few small fixes, also offer `<last major>.<last minor + 1>`, for example `16.1`.
- If previews exist for the next version (for example `17.0-preview.2`), the stable version is that base version (`17.0`).

Show the human the commit being released, the list of included changes, the list of omitted changes, and the draft notes. Then ask them to confirm or change the version. Check that the confirmed version matches `^[0-9]+\.[0-9]+$` and that the tag doesn't exist yet:

```powershell
git ls-remote --tags origin refs/tags/<version>
```

Empty output means the tag is free.

### 6. Create a draft release

Pin the target to the commit SHA from step 1 so nothing merged later slips into the release:

```powershell
gh release create <version> --draft --title <version> --target <sha> --notes-file $env:TEMP\ki2-release-notes.md
```

Get the draft URL (`gh release view <version> --json url --jq .url`).

### 7. Human review (required)

Send the human the draft URL, version, target commit and the final notes. Ask them to choose:

- **Publish**: go to step 8.
- **Change notes or version**: update the draft with `gh release edit <version> --notes-file <file>`. If the version changes, delete the draft (`gh release delete <version> --yes`) and create it again. Then ask again.
- **Cancel**: delete the draft with `gh release delete <version> --yes`. Do not touch any tags.

The human can also edit the draft directly on GitHub. Before publishing, read it again with `gh release view <version>` so you use their latest notes.

### 8. Publish

Only after the human explicitly approves:

```powershell
gh release edit <version> --draft=false --prerelease=false --latest
```

### 9. Monitor the release workflow

```powershell
gh run list --workflow android-release.yml --branch <version> --limit 1
gh run watch <run-id> --exit-status
gh release view <version> --json url,isLatest,assets --jq '{url, isLatest, assets: [.assets[].name]}'
```

The release is done when the run succeeds, the release is **Latest**, and the assets include `ki2-release.apk`, `icon.png` and `manifest.json`. If the workflow fails, show the human the failing step (`gh run view <run-id> --log-failed`). Don't delete the release or tag unless they ask.

Delete the temporary notes file when you are done.
