# GitHub Release Pipeline Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Pushing a `v*` Git tag (or a manual dispatch) builds signed, per-ABI split APKs and publishes a GitHub Release with auto-generated notes.

**Architecture:** A new `.github/workflows/release.yml` decodes a base64 keystore secret into a temp file, exports the `ANDROID_RELEASE_*` env vars (naming from `hanklzl/musicfree-android-signing`), and runs `assembleRelease` with the version injected from the tag via Gradle properties. `app/build.gradle.kts` gains a conditional release signing config (active only when the keystore is present), ABI splits, and version-from-property overrides — all with fallbacks so existing debug/contributor builds are unchanged.

**Tech Stack:** Gradle Kotlin DSL (AGP 9), GitHub Actions, `softprops/action-gh-release@v2`.

**Note on scope:** This is build/release infrastructure, outside the `core/` TDD scope. There are no pure-logic unit tests to write; each task is verified with build commands and file inspection instead of red-green tests. The spec's per-ABI `versionCode` offset is intentionally omitted (Play Store multi-APK is a non-goal; split APK filenames are already unambiguous).

**Reference:** Design spec at `docs/superpowers/specs/2026-05-30-github-release-pipeline-design.md`. Signing metadata (passwords — never copied here) at `github.com/hanklzl/musicfree-android-signing`.

---

## File Structure

- **Modify** `app/build.gradle.kts` — version-from-property overrides, conditional release signing config, ABI splits.
- **Create** `.github/workflows/release.yml` — the release workflow.
- **Modify** `.gitignore` — ignore keystores / `keystore.properties` (defense in depth).
- **Modify** `README.md` — add a "Releasing" section.
- **Modify** `AGENTS.md` — record build learnings (version override, split outputs, signing env vars).

---

## Task 1: Version-from-property overrides

Make `versionCode`/`versionName` overridable via Gradle properties so a release reflects the tag, with the current values as fallback.

**Files:**
- Modify: `app/build.gradle.kts:31` (insert before `android {`) and `app/build.gradle.kts:38-39`

- [ ] **Step 1: Add property-resolving locals before the `android {` block**

Insert immediately before the line `android {` (currently line 31):

```kotlin
// Release version is injected via -PversionName / -PversionCode (e.g. by the
// release workflow, derived from the git tag). Local/CI builds without these
// properties keep the historical 1 / "1.0" defaults.
val releaseVersionName = (project.findProperty("versionName") as String?) ?: "1.0"
val releaseVersionCode = (project.findProperty("versionCode") as String?)?.toInt() ?: 1

```

- [ ] **Step 2: Use the locals in `defaultConfig`**

Replace lines 38-39:

```kotlin
        versionCode = 1
        versionName = "1.0"
```

with:

```kotlin
        versionCode = releaseVersionCode
        versionName = releaseVersionName
```

- [ ] **Step 3: Verify the property override is wired correctly**

Run:
```bash
./gradlew :app:processDebugMainManifest --no-daemon -PversionName=9.9.9 -PversionCode=999 -Pabi=x86_64 -q && \
find app/build/intermediates -name AndroidManifest.xml -path "*debug*" | xargs grep -o 'versionName="[^"]*"' | head -1
```
Expected: build succeeds and output contains `versionName="9.9.9"`.

- [ ] **Step 4: Verify the fallback still works**

Run:
```bash
./gradlew :app:processDebugMainManifest --no-daemon -Pabi=x86_64 -q && \
find app/build/intermediates -name AndroidManifest.xml -path "*debug*" | xargs grep -o 'versionName="[^"]*"' | head -1
```
Expected: output contains `versionName="1.0"`.

- [ ] **Step 5: Commit**

```bash
git add app/build.gradle.kts
git commit -m "feat(build): allow versionName/versionCode override via gradle properties"
```

---

## Task 2: Conditional release signing config

Add a `release` signing config that activates only when the keystore file and passwords are available via the `ANDROID_RELEASE_*` env vars. Absent → unsigned release (current behavior).

**Files:**
- Modify: `app/build.gradle.kts` (extend the locals block from Task 1, and the `android { ... buildTypes { release { ... } } }` block at lines 49-54)

- [ ] **Step 1: Add signing-material detection to the locals block**

Immediately after the `releaseVersionCode` line added in Task 1, append:

```kotlin

// Release signing material is supplied via environment variables (names match
// the hanklzl/musicfree-android-signing convention). When the keystore file and
// passwords are absent (debug builds, contributors), the release build stays
// unsigned — exactly as before.
val releaseKeystorePath = System.getenv("ANDROID_RELEASE_KEYSTORE_PATH")
val releaseKeystoreFile = releaseKeystorePath?.let { file(it) }
val hasReleaseSigning = releaseKeystoreFile?.exists() == true &&
  System.getenv("ANDROID_RELEASE_STORE_PASSWORD") != null &&
  System.getenv("ANDROID_RELEASE_KEY_PASSWORD") != null
```

- [ ] **Step 2: Add a `signingConfigs` block inside `android {`**

Insert directly after the `defaultConfig { ... }` closing brace (currently line 47, before `buildTypes`):

```kotlin

    signingConfigs {
      if (hasReleaseSigning) {
        create("release") {
          storeFile = releaseKeystoreFile
          storePassword = System.getenv("ANDROID_RELEASE_STORE_PASSWORD")
          keyAlias = System.getenv("ANDROID_RELEASE_KEY_ALIAS") ?: "musicfree-release"
          keyPassword = System.getenv("ANDROID_RELEASE_KEY_PASSWORD")
        }
      }
    }
```

- [ ] **Step 3: Wire the signing config into the `release` build type**

Replace the `release { ... }` block (lines 50-53):

```kotlin
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
```

with:

```kotlin
        release {
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
```

- [ ] **Step 4: Verify the project still configures (no signing env set)**

Run:
```bash
./gradlew :app:tasks --no-daemon -q >/dev/null && echo "CONFIG OK"
```
Expected: prints `CONFIG OK` (no Kotlin DSL evaluation error; signing block is skipped because env vars are absent).

- [ ] **Step 5: Commit**

```bash
git add app/build.gradle.kts
git commit -m "feat(build): conditional release signing from ANDROID_RELEASE_* env"
```

---

## Task 3: Per-ABI split APKs

Produce one APK per shipped ABI instead of a single multi-ABI APK.

**Files:**
- Modify: `app/build.gradle.kts` (add a `splits` block inside `android {`)

- [ ] **Step 1: Add the `splits` block**

Insert inside `android {`, directly after the `buildTypes { ... }` closing brace (before `compileOptions`):

```kotlin

    // Per-ABI split APKs: smaller downloads, one file per architecture.
    // Kept in sync with defaultConfig.ndk.abiFilters above.
    splits {
      abi {
        isEnable = true
        reset()
        include("arm64-v8a", "x86_64")
        isUniversalApk = false
      }
    }
```

- [ ] **Step 2: Build a release and confirm split APKs are produced**

Run (this downloads the pose model on first run and may take a few minutes):
```bash
./gradlew :app:assembleRelease --no-daemon -PversionName=9.9.9 -PversionCode=999 && \
ls -1 app/build/outputs/apk/release/*.apk
```
Expected: build succeeds and lists exactly two APKs:
```
app/build/outputs/apk/release/app-arm64-v8a-release.apk
app/build/outputs/apk/release/app-x86_64-release.apk
```
(They will be `-unsigned` named or unsigned since no keystore is set locally — that is expected here.)

- [ ] **Step 3: Confirm the injected version landed in the APK**

Run:
```bash
find app/build/intermediates -name AndroidManifest.xml -path "*release*" | xargs grep -o 'versionName="[^"]*"' | head -1
```
Expected: output contains `versionName="9.9.9"`.

- [ ] **Step 4: Commit**

```bash
git add app/build.gradle.kts
git commit -m "feat(build): emit per-ABI split release APKs"
```

---

## Task 4: Keystore safety in `.gitignore`

Ensure signing material can never be committed.

**Files:**
- Modify: `.gitignore`

- [ ] **Step 1: Append keystore ignore rules**

Add these lines to the end of `.gitignore`:

```gitignore

# Release signing material — never commit keystores or their passwords.
*.jks
*.keystore
keystore.properties
release.keystore
```

- [ ] **Step 2: Verify a stray keystore would be ignored**

Run:
```bash
touch app/release.keystore /tmp/probe.jks && \
git check-ignore app/release.keystore && \
rm -f app/release.keystore /tmp/probe.jks && echo "IGNORED OK"
```
Expected: prints `app/release.keystore` then `IGNORED OK`.

- [ ] **Step 3: Commit**

```bash
git add .gitignore
git commit -m "chore: gitignore release signing material"
```

---

## Task 5: Release workflow

Create the tag-driven + manual release workflow.

**Files:**
- Create: `.github/workflows/release.yml`

- [ ] **Step 1: Write the workflow file**

Create `.github/workflows/release.yml` with exactly:

```yaml
name: Release

on:
  push:
    tags: ['v*']
  workflow_dispatch:
    inputs:
      version:
        description: 'Version to build (e.g. 1.2.0). Required for manual runs.'
        required: false

jobs:
  release:
    runs-on: ubuntu-latest
    environment: release
    permissions:
      contents: write
    steps:
      - name: Checkout
        uses: actions/checkout@v4

      - name: Set up JDK 17
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'

      - name: Set up Gradle
        uses: gradle/actions/setup-gradle@v4

      - name: Derive version
        id: version
        run: |
          if [ "${{ github.event_name }}" = "push" ]; then
            VERSION="${GITHUB_REF_NAME#v}"
            TAG="${GITHUB_REF_NAME}"
          else
            VERSION="${{ github.event.inputs.version }}"
            TAG="v${VERSION}"
          fi
          if [ -z "$VERSION" ]; then
            echo "::error::No version provided. Push a v* tag or pass the 'version' input."
            exit 1
          fi
          echo "version=$VERSION" >> "$GITHUB_OUTPUT"
          echo "tag=$TAG" >> "$GITHUB_OUTPUT"
          if echo "$VERSION" | grep -q '-'; then
            echo "prerelease=true" >> "$GITHUB_OUTPUT"
          else
            echo "prerelease=false" >> "$GITHUB_OUTPUT"
          fi
          echo "Building version $VERSION (tag $TAG)"

      - name: Verify signing secret present
        env:
          KEYSTORE_B64: ${{ secrets.ANDROID_RELEASE_KEYSTORE_BASE64 }}
        run: |
          if [ -z "$KEYSTORE_B64" ]; then
            echo "::error::ANDROID_RELEASE_KEYSTORE_BASE64 is not set in the 'release' environment. A published release must be signed."
            exit 1
          fi

      - name: Decode keystore
        env:
          KEYSTORE_B64: ${{ secrets.ANDROID_RELEASE_KEYSTORE_BASE64 }}
        run: |
          echo "$KEYSTORE_B64" | base64 -d > "$RUNNER_TEMP/release.jks"
          chmod 600 "$RUNNER_TEMP/release.jks"

      - name: Build signed split APKs
        env:
          ANDROID_RELEASE_KEYSTORE_PATH: ${{ runner.temp }}/release.jks
          ANDROID_RELEASE_STORE_PASSWORD: ${{ secrets.ANDROID_RELEASE_STORE_PASSWORD }}
          ANDROID_RELEASE_KEY_ALIAS: ${{ secrets.ANDROID_RELEASE_KEY_ALIAS }}
          ANDROID_RELEASE_KEY_PASSWORD: ${{ secrets.ANDROID_RELEASE_KEY_PASSWORD }}
        run: |
          ./gradlew :app:assembleRelease --no-daemon \
            -PversionName="${{ steps.version.outputs.version }}" \
            -PversionCode="${{ github.run_number }}"

      - name: List generated APKs
        run: find app/build/outputs/apk/release -name "*.apk" -exec ls -lh {} \;

      - name: Publish GitHub Release
        uses: softprops/action-gh-release@v2
        env:
          GITHUB_TOKEN: ${{ secrets.GITHUB_TOKEN }}
        with:
          tag_name: ${{ steps.version.outputs.tag }}
          name: HappyJumping ${{ steps.version.outputs.version }}
          generate_release_notes: true
          prerelease: ${{ steps.version.outputs.prerelease }}
          files: app/build/outputs/apk/release/*.apk
```

- [ ] **Step 2: Validate the workflow YAML parses**

Run:
```bash
python3 -c "import yaml,sys; yaml.safe_load(open('.github/workflows/release.yml')); print('YAML OK')"
```
Expected: prints `YAML OK`.

- [ ] **Step 3: Commit**

```bash
git add .github/workflows/release.yml
git commit -m "ci: add tag-driven signed release workflow"
```

---

## Task 6: Documentation

Document how to cut a release and the new build behaviors.

**Files:**
- Modify: `README.md` (insert a "Releasing" section after the "Build" section, after line 46)
- Modify: `AGENTS.md` (under "Build learnings")

- [ ] **Step 1: Add a "Releasing" section to README.md**

Insert after line 46 (`Requires JDK 17 and the Android SDK (compile SDK 36).`):

```markdown

## Releasing

Releases are produced by `.github/workflows/release.yml`. Push a version tag:

```bash
git tag v1.2.0
git push origin v1.2.0
```

This builds **signed, per-ABI split APKs** (`arm64-v8a`, `x86_64`) and publishes
a GitHub Release with auto-generated notes. You can also trigger it manually
from the **Actions** tab (provide the version, e.g. `1.2.0`). Tags containing a
hyphen (e.g. `v1.2.0-beta`) are published as pre-releases.

Signing uses the keystore from the private `hanklzl/musicfree-android-signing`
repository. The four signing values must be set as **secrets in the GitHub
Environment named `release`** (never committed here):

- `ANDROID_RELEASE_KEYSTORE_BASE64` — `base64 -i musicfree-release.jks`
- `ANDROID_RELEASE_STORE_PASSWORD`
- `ANDROID_RELEASE_KEY_ALIAS` (`musicfree-release`)
- `ANDROID_RELEASE_KEY_PASSWORD`

To build a signed release locally, export the `ANDROID_RELEASE_KEYSTORE_PATH`
plus the password/alias env vars (see the signing repo's README) and run
`./gradlew :app:assembleRelease`.
```

- [ ] **Step 2: Add build learnings to AGENTS.md**

Under the "## Build learnings (keep current)" section, append these bullets:

```markdown
- **Release versioning:** `versionName`/`versionCode` are overridable via
  `-PversionName=` / `-PversionCode=` (the release workflow injects them from the
  git tag / run number); they fall back to `"1.0"` / `1` for local/CI builds.
- **Release outputs are per-ABI split APKs** (`app-arm64-v8a-release.apk`,
  `app-x86_64-release.apk`) under `app/build/outputs/apk/release/`. No universal
  APK is produced. Keep the `splits.abi` include list in sync with
  `defaultConfig.ndk.abiFilters`.
- **Release signing is conditional:** it activates only when
  `ANDROID_RELEASE_KEYSTORE_PATH` (+ `ANDROID_RELEASE_STORE_PASSWORD` /
  `ANDROID_RELEASE_KEY_PASSWORD`) are set; otherwise the release build is
  unsigned. Secrets live in the GitHub `release` Environment; the keystore comes
  from the `hanklzl/musicfree-android-signing` repo and is never committed.
```

- [ ] **Step 3: Verify docs reference real names (no typos in env var names)**

Run:
```bash
grep -c "ANDROID_RELEASE_KEYSTORE_BASE64" README.md && \
grep -c "ANDROID_RELEASE_KEYSTORE_PATH" AGENTS.md && echo "DOCS OK"
```
Expected: prints `1`, `1`, then `DOCS OK`.

- [ ] **Step 4: Commit**

```bash
git add README.md AGENTS.md
git commit -m "docs: document the GitHub release process and build learnings"
```

---

## Final verification

- [ ] **Quality gates green:**

```bash
./gradlew testDebugUnitTest lintDebug --no-daemon
```
Expected: BUILD SUCCESSFUL (release infra does not touch `core/` logic).

- [ ] **Unsigned release still assembles for contributors (no env set):**

```bash
unset ANDROID_RELEASE_KEYSTORE_PATH; ./gradlew :app:assembleRelease --no-daemon && \
ls app/build/outputs/apk/release/*.apk
```
Expected: two split APKs listed, build succeeds.

- [ ] **One-time maintainer setup (manual, documented — not a code step):** in
  GitHub repo settings, create an Environment named `release` and add the four
  `ANDROID_RELEASE_*` secrets using the values from `hanklzl/musicfree-android-signing`.

- [ ] **End-to-end dry run (after secrets are set):** push `v0.0.1-test`,
  confirm the workflow publishes a **pre-release** with both APKs attached, then
  delete the test release and tag.
