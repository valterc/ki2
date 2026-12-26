---
name: create-preview-release
description: Create a Ki2 preview release (GitHub pre-release such as 17.0-preview.1). Collects user-facing changes since the previous release, writes short release notes, suggests the next preview version, creates a draft for human review, and publishes only after approval. Use when asked to create, cut, or publish a preview, beta, or pre-release. For stable releases use create-release.
---

# Create a Ki2 preview release

A Ki2 preview is a GitHub **pre-release** in `valterc/ki2`. Publishing it creates its git tag, and that tag push runs [`.github/workflows/android-release.yml`](../../workflows/android-release.yml). The workflow sees the `-preview` suffix, keeps the release as a pre-release that is **not** Latest, builds the APK, and uploads `ki2-release.apk`, `icon.png` and `manifest.json`. Only users who turned on `Preview updates` in Ki2 get previews. Draft releases are ignored by the app.

The release notes are copied into `manifest.json` during the build and shown to users on the device. Get them right **before** publishing.

## Rules

- **Never publish without explicit human approval.** Always create a **draft** first and wait for the human to approve it.
- **Never pick the version on your own.** Suggest one and let the human confirm or change it.
- A preview must never become the **Latest** release. Always keep `--prerelease` and `--latest=false`.
- Never delete or edit existing published releases or tags unless the human asks you to.
- Ask questions with the ask-user / confirmation tool if one is available. Otherwise ask in chat and wait for the answer.

## Conventions

- Tag = release title = version, format `<MAJOR>.<MINOR>-preview.<N>` with no `v` prefix, for example `17.0-preview.1`. It must match `^[0-9]+\.[0-9]+-preview\.[0-9]+$`; the release workflow rejects other formats.
- `<MAJOR>.<MINOR>` is the **upcoming** stable version. After stable `16.0`, previews are `17.0-preview.1`, `17.0-preview.2`, … until `17.0` is released.
- Releases target `main` unless the human asks for another branch.
- Ignore `0.8-karoo1` and the old `0.1`/`0.2` pre-releases. They are special or legacy releases and do not affect versions or notes.

## Steps

### 1. Check the repository state

```powershell
gh auth status
git fetch origin --tags
git status --short --branch
```

The preview is built from `origin/main` by default. Write down the exact commit that will be released:

```powershell
git rev-parse origin/main
git --no-pager log -1 --format='%h %s (%cr)' origin/main
```

If local `main` is behind or ahead of `origin/main`, or there are uncommitted changes, tell the human. Unpushed local commits are **not** part of the release.

### 2. Find the previous releases

```powershell
gh release list --exclude-drafts --limit 30 --json tagName,isPrerelease,isLatest,publishedAt
```

From that list:

- `<stable>`: newest tag matching `^[0-9]+\.[0-9]+$`.
- `<base>`: the upcoming stable version, `<stable major + 1>.0`. If previews for a higher base version already exist, use that base instead.
- `<previews>`: tags matching `^<base>-preview\.[0-9]+$`.
- `<previous>`: the newest published release of either kind: the latest `<previews>` tag, or `<stable>` if there are none.

Also check for an existing draft. If a draft for the next preview already exists, ask the human whether to reuse it or replace it.
If previews already exist for `<base>`, read the latest preview's release notes; later previews must carry forward all notes from earlier previews of the same base version.

### 3. Collect the changes

The new changes to describe are those since the previous release (`<previous>`), so preview users see what changed since their last update. Preview notes are cumulative for the same base version: start with every note from the latest published preview, then add notes for new user-visible changes since that preview. For the first preview, start with the user-visible changes since the last stable release.

```powershell
git --no-pager log <previous>..origin/main --first-parent --format='%h %s'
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
- Changes that were added and then reverted since the previous release

Write the notes in this style:

- A plain Markdown bullet list with `* `. No headings, intro, or closing text.
- One short line per item. Start with `Add`, `Fix`, `Improve` or `Update`.
- Plain, everyday words a cyclist understands. No class names, code terms, internal jargon, or long sentences.
- **No** contributor names, `@mentions`, PR or issue numbers, links, commit hashes, or "Full Changelog".
- Group by feature, not by PR. See [Grouping related changes](#grouping-related-changes).
- Order: new features (`Add`), then improvements (`Improve`/`Update`), then fixes (`Fix`).
- Put several small user-visible tweaks under one `* General improvements` item instead of listing each.
- Aim for about 2–8 items.

#### Grouping related changes

Several PRs often belong to the same feature. Group them before writing any notes:

1. Sort the user-facing commits into groups, one group per feature or area (for example switch batteries, overlay, audio alerts).
2. For each group, check whether the feature already existed in `<previous>`. Look at the release notes of `<previous>` and earlier releases, or check whether the code existed at that tag (`git --no-pager log <previous> --oneline -S <keyword>`).
3. Write the notes for each group:
   - **New feature** (not in `<previous>`): write **one** note that only says the feature was added, for example `* Add support for wireless switch battery status`. Everything that comes with the new feature is part of that note. Don't list where it shows up (data fields, graphic views, overlay), its alerts or settings, or the PRs that build on it, polish it or fix it. For example, `Add support for wireless switch battery status`, `Switch batteries views`, `Add switch batteries to graphic views` and `Add wireless switch battery to overlay` become just `* Add support for wireless switch battery status`.
   - **Existing feature changed or improved**: write one note for that feature. Name the changes from the different PRs together if users will notice them, for example `* Improve overlay: new compact layout and better text size`. If the changes are too small to list, write `* Improve overlay`. A new feature appearing inside an existing one (for example switch battery shown in the overlay) is part of the new feature's note, not an overlay improvement.
   - **Fix for an existing feature**: write a `Fix` note. Several fixes for the same feature can share one note, for example `* Fix overlay position and size after screen off`.
4. Never write a `Fix` note for a bug in a feature that is new in this release.

A feature that appeared in an earlier preview of the same version already exists for preview users. Keep its original note in every later preview; describe any subsequent change to it with an additional improvement or fix note as appropriate. Do not drop earlier notes just because their changes are not in the latest commit range.

Example:

```markdown
* Add support for wireless switch battery status
* Add Spanish and Portuguese translations
* Fix connection issues at startup
```

Bad: `* Refactored ShiftingGearingHelper to support 13 cogs by @someone in #123`.

Write the notes to a temporary file outside the repository, for example `$env:TEMP\ki2-preview-notes.md`.

### 5. Suggest and confirm the version

- If `<previews>` is empty, suggest `<base>-preview.1`, for example `17.0-preview.1`.
- Otherwise suggest `<base>-preview.<highest N + 1>`, for example `17.0-preview.2` → `17.0-preview.3`.

Show the human the commit being released, `<previous>`, the list of included changes, the list of omitted changes, and the draft notes. Then ask them to confirm or change the version. Check that the confirmed version matches `^[0-9]+\.[0-9]+-preview\.[0-9]+$` and that the tag doesn't exist yet:

```powershell
git ls-remote --tags origin refs/tags/<version>
```

Empty output means the tag is free.

### 6. Create a draft pre-release

Pin the target to the commit SHA from step 1 so nothing merged later slips into the release:

```powershell
gh release create <version> --draft --prerelease --latest=false --title <version> --target <sha> --notes-file $env:TEMP\ki2-preview-notes.md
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
gh release edit <version> --draft=false --prerelease --latest=false
```

### 9. Monitor the release workflow

```powershell
gh run list --workflow android-release.yml --branch <version> --limit 1
gh run watch <run-id> --exit-status
gh release view <version> --json url,isPrerelease,assets --jq '{url, isPrerelease, assets: [.assets[].name]}'
gh release view --json tagName --jq .tagName
```

The preview is done when the run succeeds, the release is still a pre-release, the assets include `ki2-release.apk`, `icon.png` and `manifest.json`, and the last command still returns the previous stable version as Latest. If the workflow fails, show the human the failing step (`gh run view <run-id> --log-failed`). Don't delete the release or tag unless they ask.

Delete the temporary notes file when you are done.
