# AGENTS.md

Voice is a modular Android audiobook player.

## Work in the cloud

Do not install a JDK, the Android SDK, Gradle or an emulator on the local machine. Do not run a build, a test or a format check locally. All development, tests and builds stay in the cloud:

- **Codespace** for editing and for short checks. Open one with `gh codespace create -R anik-amd/Voice` or `gh codespace code`. Run Gradle in it with `gh codespace ssh -c <name> -- "cd /workspaces/Voice && ./gradlew ..."`.
- **GitHub Actions** for the full checks. Push a branch, or run the [Cloud Build workflow](.github/workflows/cloud_build.yml):

  ```sh
  gh workflow run cloud_build.yml --ref <branch> -f task=all
  ```

  It runs formatting, unit tests and lint, and it uploads a debug APK. Another workflow can call it with `workflow_call`.
- Devices stay remote too. Follow the emulator skill, which leases a cloud emulator.
- A local build exists only to install on a phone that is already connected. Do not use it to check code.

- Build the app: `./gradlew :app:assembleFossDebug`.
- If installing a debug build fails with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, the installed app was signed with a different key. Never uninstall it to get around this, as that wipes the user's library. Ask the user instead.
- Local builds take a version code from the clock, above every release so far. If an install still fails with `INSTALL_FAILED_VERSION_DOWNGRADE`, `adb install -r -d` works over an installed debug build. Otherwise ask the user, never uninstall.
- Write new scripts in TypeScript, in `scripts/` or in the `scripts/` folder of a skill. They run directly on Node 24.2+.
  After `npm ci`, `npm run typecheck` checks them with `artwork/` and `website/`. Only a few lines of CI glue, the git
  hooks and the ffmpeg commands next to test files stay in shell.
- Only write code comments when absolutely necessary, to explain a non-obvious *why*. Don't restate what the code does or describe the change you made. This includes KDoc.
- Start each comment with the marker of its reason: `platform:`, `order:`, `format:`, `guard:`, `perf:`, `compat:`, `mirror:`, `ux:`, `a11y:` or `product:`. For example, `// guard: a second tap would add the folder twice`. A `mirror:` comment names the other place, like `[BookSearch]` or a file path. If no marker fits, delete the comment. The commit hook and CI check this, and `scripts/check_comment_reasons.ts` says what each marker means.
- Keep complexity low, as every line of code is maintained for years. Build the simplest version that solves the problem listeners actually have. If an edge case would add a lot of code, stored data or a migration, leave it out and name it in the pull request, or ask first.
- In the Play build, logs from `Logger.d` up go to Crashlytics. Never log names, titles, URIs, ids, server addresses, what the listener typed or whole objects. Log counts, positions and types instead. Pass exceptions as the throwable, don't put them in the message. Use `Logger.nonFatal` only for what should never happen.

## Releases

This fork stays on `upstream/main` while the Room DB version there is at least as high as the version the maintainer has installed. That keeps the phone's data safe. When an official upstream release includes the same DB version, the base can return to the newest official release. Never release a build with a lower Room DB version than the previous fork release, because Android crashes on startup with `A migration from X to Y was required but not found`.

- Tag and version name: `<official version>-patch-<N>`, for example `26.12.5-patch-1`. `<official version>` is the newest official release of upstream (`PaulWoitaschek/Voice`), not a commit on upstream main and not the current date.
- `N` counts the patches of this fork on that official version. It starts at `1` and goes up by one for each release.
- With 2 patches done on `26.12.5`, the next release is `26.12.5-patch-3`.
- When upstream publishes a newer version, the count starts again at `1`, for example `26.12.6-patch-1`.
- `scripts/determine_release_tag.ts` computes the name from the newest upstream release and the existing fork tags and drafts. Never choose the name by hand.
- The script also refuses a release whose commit does not contain the previous fork release tag (`git merge-base --is-ancestor`) or whose Room DB version (`AppDb.VERSION`) is lower than the previous fork release.
- The version code stays the minute code from `docs/development.md`. It does not depend on the name.
- Start a release with `gh workflow run release.yml`. Run it from the default branch only. CI, including the smoke test for that commit, must pass first.
- The fork has no Play account. Without the Play secrets, the workflow builds the FOSS APK and skips Play.
- Upload the FOSS APK alone first, then the optional Play APK.
- Publish the draft release when the APK is on GitHub.
- Delete broken releases and their draft tags. Never leave a broken build as Latest.
- Say the full tag in the release notes and in the pull request.

## Fork workflow

- `main` is the only long-lived branch. It is the release branch and follows `upstream/main` until an official release includes the current DB version.
- Never rebase or force-push `main` after publishing it. Merge `upstream/main` into `main` instead.
- Add features in short-lived `feat/<name>` branches, open a pull request, wait for CI, merge, and delete the branch. Prefix fork-only commits with `fork:`.
- Keep fork features in their own files or modules where possible, so upstream merges stay small. Upstream files stay unchanged when possible.
- Let `sync_upstream.yml` merge `upstream/main` into `main` weekly or on demand. If it reports a conflict, resolve the conflict in the codespace and push `main`.
- Fork-only code is `git log main --not upstream/main`.

## Ownership

Before reporting or fixing a playback or sync bug, check [accepted limits](docs/accepted-limits.md).
Compare the trigger, allowed effect and counterexample. Investigate any additional harm or uncertain match.

If you know the next step and have permission, take it.
Verify your work under realistic conditions whenever possible.
Before your final reply, always check whether anything slowed your work.
If so, use the `voice-feedback` skill once. Skip it if the skill is unavailable.

## Work for the maintainer

Start with the `voice` skill, even if the maintainer does not name it.
For edits to an existing pull request's title or description alone, use `voice-pr` directly.

Use `voice-ship` when the maintainer asks you to implement a change, fix a bug or open a pull request.
This includes direct requests without a ticket. Use the conversation as the brief.

Before opening each pull request, follow the checklist in `voice-pr`.
If the maintainer skills are unavailable, run `council` and resolve all open high and medium findings.
Make sure the applicable tests pass. Include before and after screenshots for visible changes.
If a check is blocked, report the reason and wait to publish.

## Writing style

Write replies to the user, comments, commit messages, pull requests, issues and docs in ASD-STE100 Simplified Technical English: active voice, simple tenses, one word per meaning, noun clusters of three words or fewer, and sentences of 20 words or fewer. UI strings and the store listing follow the translate-strings skill instead.

Keep pull requests, commit messages and issues short. Describe what changes for listeners.
For a bug fix, the pull request also explains the trigger, the cause, and how the fix works.
For internal work, the pull request describes the technical effect.

## Pull requests from contributors

Voice only accepts pull requests the maintainer (PaulWoitaschek) asked for, see [CONTRIBUTING.md](CONTRIBUTING.md). Unless you are working for the maintainer, only open one when they asked for it in an issue or discussion, and link to that request. Otherwise, help the user open an issue instead:

- For a bug, write a bug report with clear steps to reproduce: https://github.com/PaulWoitaschek/Voice/issues/new?template=bug.yml
- For anything else, write a feature request that describes the problem: https://github.com/PaulWoitaschek/Voice/discussions/new?category=ideas
