# GitHub Release Pipeline — Design

Date: 2026-05-30
Status: Approved (design)

## Goal

Pushing a Git tag like `v1.2.0` (or running the workflow manually) produces
**signed, per-ABI split APKs** and publishes a **GitHub Release** with
auto-generated release notes. The signing convention mirrors the existing
`hanklzl/musicfree-android-signing` repository, and the overall pipeline shape
is modeled on MusicFree's `build-beta.yml` (keystore-as-base64-secret, decode at
build time, conditional signing).

This is build/release infrastructure. It is outside the `core/` TDD scope; no
pure-logic unit tests are affected.

## Non-goals (YAGNI)

- Google Play Store publishing or AAB artifacts.
- F-Droid / other store distribution.
- Automatic version bumping committed back into source.
- Release signing key rotation tooling.

## Decisions (confirmed with user)

| Topic | Decision |
| --- | --- |
| Trigger | Git tag push `v*` **and** manual `workflow_dispatch` |
| Artifacts | Per-ABI split APKs (`arm64-v8a`, `x86_64`) |
| Signing | Base64 keystore secret, MusicFree-style; names from `musicfree-android-signing` |
| Release notes | GitHub auto-generated from commits/PRs since previous tag |

## Signing convention (from `musicfree-android-signing`)

The keystore already exists (`musicfree-release.jks`, alias `musicfree-release`,
RSA 4096). It is **not** committed to this repo. Naming follows that repo's
README exactly:

**Local build env vars**

- `ANDROID_RELEASE_KEYSTORE_PATH` — absolute path to the `.jks` file
- `ANDROID_RELEASE_STORE_PASSWORD`
- `ANDROID_RELEASE_KEY_ALIAS` (value: `musicfree-release`)
- `ANDROID_RELEASE_KEY_PASSWORD`

**CI secrets (GitHub Environment named `release`)**

- `ANDROID_RELEASE_KEYSTORE_BASE64` — the `.jks` file, base64-encoded
- `ANDROID_RELEASE_STORE_PASSWORD`
- `ANDROID_RELEASE_KEY_ALIAS`
- `ANDROID_RELEASE_KEY_PASSWORD`

> Security: the `musicfree-android-signing` README holds the plaintext
> passwords. They are **never** copied into this repository, the workflow file,
> commit messages, or CI logs. The workflow references secrets only. Setup is a
> manual one-time step performed by the maintainer.

The signing key is independent of `applicationId`; reusing the MusicFree
keystore to sign HappyJumping is intentional and valid.

## Component 1 — `app/build.gradle.kts`

### Version from tag (with safe fallback)

Replace the hardcoded `versionCode`/`versionName` reads with Gradle-property
overrides so a release reflects the tag, while local/CI builds without the
properties behave exactly as today:

- `versionName` ← project property `versionName`, fallback `"1.0"`
- `versionCode` ← project property `versionCode` (integer), fallback `1`

Passed by the workflow as `-PversionName=1.2.0 -PversionCode=<n>`.

### Release signing config

Add a `signingConfigs { create("release") { ... } }` that is wired **only when
signing material is available**, resolved in this precedence:

1. `ANDROID_RELEASE_KEYSTORE_PATH` env var (local builds), else
2. a keystore file decoded by CI to a known path (see workflow), via the same
   env var.

Passwords/alias come from `ANDROID_RELEASE_STORE_PASSWORD`,
`ANDROID_RELEASE_KEY_ALIAS`, `ANDROID_RELEASE_KEY_PASSWORD`.

The `release` build type uses this signing config **only if** the keystore file
exists and passwords are present; otherwise it stays unsigned (current
behavior), so debug builds and contributors without secrets are unaffected.

### Per-ABI split APKs

```kotlin
splits {
  abi {
    isEnable = true
    reset()
    include("arm64-v8a", "x86_64")
    isUniversalApk = false
  }
}
```

Each ABI produces a distinctly named APK under
`app/build/outputs/apk/release/`. A per-ABI `versionCode` offset (e.g.
`base + abiOffset`) keeps the outputs unambiguous; the offset is applied via the
variant output API and never lowers the base code.

The existing `ndk { abiFilters }` and the `splits` ABI list stay in sync
(`arm64-v8a`, `x86_64`).

## Component 2 — `.github/workflows/release.yml`

New workflow, separate from `ci.yml` (which keeps running on push/PR).

**Triggers**

```yaml
on:
  push:
    tags: ['v*']
  workflow_dispatch:
    inputs:
      version:
        description: 'Version to build (e.g. 1.2.0). Defaults to tag.'
        required: false
```

**Job `release`** (`runs-on: ubuntu-latest`, `environment: release`,
`permissions: contents: write`)

1. `actions/checkout@v4`
2. `actions/setup-java@v4` (temurin, 17, gradle cache)
3. `gradle/actions/setup-gradle@v4`
4. **Derive version**: from `github.ref_name` (strip leading `v`) for tag pushes,
   or from the `version` input for manual runs. Compute an integer
   `versionCode` from the run (e.g. `github.run_number`) with a sane base.
5. **Guard**: if `ANDROID_RELEASE_KEYSTORE_BASE64` is empty, fail with a clear
   message — a published release must be signed.
6. **Decode keystore**: write `ANDROID_RELEASE_KEYSTORE_BASE64` to a temp file
   (e.g. `$RUNNER_TEMP/release.jks`), `chmod 600`; export
   `ANDROID_RELEASE_KEYSTORE_PATH` to that path and the three password/alias
   env vars from secrets.
7. **Build**:
   `./gradlew :app:assembleRelease --no-daemon -PversionName=$VERSION -PversionCode=$VERSION_CODE`
   (the existing `downloadPoseModel` task runs in `preBuild`; CI has network to
   fetch the model).
8. **Collect APKs**: list `app/build/outputs/apk/release/*.apk`.
9. **Publish**: `softprops/action-gh-release` with `files:` = the split APKs,
   `generate_release_notes: true`, `tag_name` = the tag (manual runs create the
   tag from the version input or attach to an existing one). Uses the built-in
   `GITHUB_TOKEN`.

## Component 3 — Documentation

- **README.md**: add a "Releasing" section — how to cut a release (push a `v*`
  tag), what artifacts are produced, and that signing secrets live in the
  GitHub `release` Environment (pointing to `musicfree-android-signing` for the
  values, not embedding them).
- **AGENTS.md** "Build learnings": note the version-from-property override and
  the split-APK output layout, so future agents don't re-hardcode versions.
- **.gitignore**: ensure `keystore.properties` and `*.jks` are ignored (defense
  in depth; the keystore is never committed).

## Error handling

- Missing signing secret → explicit fail-fast step (no silently-unsigned
  release).
- Pose model download failure in CI → build fails naturally at `preBuild`;
  acceptable (network is required to assemble).
- Manual dispatch without a `version` input and not on a tag → fail with a clear
  message requiring a version.

## Verification plan

- `./gradlew :app:assembleRelease` locally **without** signing env vars still
  succeeds (unsigned), proving no regression for contributors.
- `./gradlew :app:assembleRelease` locally **with** the `ANDROID_RELEASE_*` env
  vars produces signed per-ABI APKs; verify with `apksigner verify`.
- End-to-end dry run: push a throwaway tag (e.g. `v0.0.1-test`) and confirm the
  workflow publishes a draft/prerelease with both APKs attached; delete after.
- No `core/` unit tests are affected; `./gradlew testDebugUnitTest lintDebug`
  must remain green.

## Files touched

- `app/build.gradle.kts` (version properties, signing config, ABI splits)
- `.github/workflows/release.yml` (new)
- `README.md` (Releasing section)
- `AGENTS.md` (build learnings)
- `.gitignore` (keystore safety)
