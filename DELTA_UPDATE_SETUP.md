# Beatraxus automated releases and delta APK updates

> **Delta patches are temporarily off.** `release.yml` publishes full APKs and `update-manifest.json` with no patches. To turn them on again, uncomment the lines marked "temporarily off" in `.github/workflows/release.yml`.

This replaces the old release workflow with a release-only pipeline. It reuses the existing `:app:assembleRelease` task and current ABI splits from `app/build.gradle.kts`; it does not add variants or change the package/signing identity.

## GitHub settings

1. Open **Settings → Actions → General → Workflow permissions**.
2. Allow GitHub Actions to read and write repository contents. The release workflow needs this to create Releases and upload assets.
3. Keep the other workflows read-only. Existing `cloud-apk-build.yml` and `phase1-regression.yml` are intentionally preserved.
4. Protect release tags with repository rulesets if desired.

## Required Actions secrets

Create these under **Settings → Secrets and variables → Actions → Repository secrets**:

| Secret | Required | Purpose |
|---|---:|---|
| `KEYSTORE_BASE64` | Yes | Base64 encoding of the existing production keystore |
| `RELEASE_STORE_PASSWORD` | Yes | Keystore password |
| `RELEASE_KEY_ALIAS` | Yes | Existing signing alias |
| `RELEASE_KEY_PASSWORD` | Yes | Private key password |
| `GOOGLE_SERVICES_JSON_BASE64` | Recommended | Base64 encoding of `app/google-services.json` |
| `LASTFM_API_KEY`, `LASTFM_SECRET` | Optional | Last.fm integration |
| `TELEGRAM_API_ID`, `TELEGRAM_API_HASH` | Optional | Telegram integration |
| `PAXSENIX_API_KEY`, `DROPBOX_APP_KEY` | Optional | Corresponding integrations |
| `BOX_CLIENT_ID`, `BOX_CLIENT_SECRET` | Optional | Box integration |
| `GOOGLE_CLIENT_ID`, `GOOGLE_WEB_CLIENT_ID` | Optional | Google integrations |
| `TMDB_API_KEY`, `OPENSUBTITLES_API_KEY`, `JAMENDO_CLIENT_ID` | Optional | Corresponding integrations |
| `LLM_API_KEY`, `LLM_ENDPOINT`, `LLM_PROVIDER`, `LLM_MODEL` | Optional | LLM assistant integration |
| `SPEECH_API_KEY`, `SPEECH_ENDPOINT`, `SPEECH_MODEL` | Optional | Speech transcription integration |

Create the keystore secret value locally without committing the keystore:
```bash
base64 -w 0 release.jks
```
On macOS: `base64 < release.jks | tr -d '\n'`. Paste the output into `KEYSTORE_BASE64`. Never add signing files or passwords to Git.

For Firebase: `base64 -w 0 app/google-services.json`; store the output as `GOOGLE_SERVICES_JSON_BASE64`.

The workflow fails closed if any of the four signing secrets is absent. It does not publish debug-signed APKs.

## Publish a release

Increment `versionCode` and update `versionName` in `app/build.gradle.kts`. The numeric version prefix must match the tag (for example `versionName = "3.5.0-stable"` with tag `v3.5.0`).

```bash
git add .
git commit -m "Prepare Beatraxus 3.5.0 release"
git push origin main
git tag v3.5.0
git push origin v3.5.0
```

The workflow runs only when a `v*` tag is pushed or when it is started by hand (Actions > Run workflow). A manual run asks for nothing: the tag is `v` plus `versionName` from `app/build.gradle.kts` (for example `v3.4.3.7-beta`). If that tag does not exist yet it is created at the built commit; if it already exists it is moved to the built commit automatically. It does not publish a release for ordinary commits. If that tag already has a Release, the workflow replaces its notes, APKs, patches and manifest, and moves the tag to the built commit. The old Release is changed only after the new build and patches succeed.

Running it again for a version that is already released (same tag, same `versionCode`) replaces that release with the new build, and the update card offers it. See "Replacing a release of the same version" below.

## Replacing a release of the same version

Version numbers cannot tell a rebuilt release from the build a phone already runs, so for the release of the installed version the app compares files instead (`UpdateChecker.checkRebuild`):

1. The app hashes its own installed APK (SHA-256, kept until the file changes) and compares it with the APKs on the release: GitHub's own `digest` of each uploaded APK, or, when GitHub gives none, the hashes in `update-manifest.json` (the per-CPU APKs and `universalApkSha256`). A match means the phone already has the published build and nothing is shown.
2. No match shows the update card as "A new build of this version is ready". A manifest that disagrees with GitHub's digest (APKs swapped by hand, old manifest left behind) is ignored and only the full APK is offered, checked against the digest.
3. If the manifest has a patch whose source is the installed build, the card shows **Update now** with that patch, and **Download full APK** stays as the second choice. Android replaces an app with another of the same `versionCode` when the signing key is the same.
4. If the manifest lists `certificateSha256` and it is not the key of the installed app, nothing is offered (Android would refuse the install). A split install (not byte-comparable) is never offered a same-version update.
5. "Later" is remembered per build, so a second rebuild is shown again even after "Later" on the first.

When the workflow replaces a release it also builds one patch from the APK it is replacing to the new build (`<version>-previous-build-to-<version>-<abi>.patch`, listed last in `patches`), in addition to the patch from the previous version. A phone that is two rebuilds behind gets the full APK.

Phones need an app build that contains this check once, installed normally. Before that, a same-version rebuild still cannot be seen by them.

## Patch generation and verification

The workflow checks out and builds the Apache-2.0 SmartAppUpdates host CLI from source. It generates BSDIFF40 APK patches per ABI. A beta release gets one, from the previous Release (for example 3.4.1.1-beta to 3.4.1.2-beta). A stable release gets two: from the last beta and from the last stable. Older versions update with the full APK. A release is treated as beta when its tag contains `beta` or it is marked as a pre-release; the app shows betas only when **Settings → About → Beta tester** is on. A source APK is eligible only when package name, ABI, increasing versionCode and signing certificate match. The patch is applied to the exact source APK. It is retained only when the reconstructed file's SHA-256 and signing certificate exactly match the target APK.

Full APKs are always published as fallback. Missing old assets, first release, different signing identity or patch errors simply skip that patch; the full APK release can still proceed. Patch size is not guaranteed to be smaller. This is an APK-targeted byte-exact BSDIFF patch, and it requires the exact source APK.

## In-app patch update

The update card in the app uses these patches (`util/UpdateChecker.kt`, `util/UpdateInstaller.kt`, `util/patch/BsPatch.java`):

1. It reads `update-manifest.json` from the latest release and looks for a patch whose `sourceVersionCode` is the installed version and whose `sourceApkSha256` equals the SHA-256 of the installed APK, for one of the phone's CPU types.
2. If found, the card shows **Update now · <patch size>** and keeps **Download full APK** as a second choice. If not (older install, universal or split install, different signing, no manifest), only the full APK is offered, as before.
3. Update now downloads the patch, rebuilds the new APK from the installed one (pure Java BSDIFF40 + bzip2, no native code), checks that its SHA-256 equals `targetApkSha256` and that it is a Beatraxus package with the new version code, then opens Android's installer. Android still refuses it unless the signature matches the installed app.
4. Any failure shows a message and the full APK stays available.
5. **Download full APK** also runs inside the app (progress bar, size and SHA-256 check, then Android's installer) instead of opening the browser, whose download manager can stall at 100%.
6. The card's "What's new" combines the notes of every published release newer than the installed version (for example 3.4.0 to 3.4.1.1 shows 3.4.1.1 and 3.4.1), newest first, under one title with a small version label per release. Headings and the standard "Which APK / Install / Beta notice" sections are dropped, and repeated lines are shown once.

Android asks once for "Install unknown apps" for Beatraxus (`REQUEST_INSTALL_PACKAGES`). Builds before this feature have no in-app patching, so users need one normal full update first.

## Release assets and manifest

Each release contains:
- `Beatraxus-<versionName>-arm64-v8a-release.apk`
- `Beatraxus-<versionName>-armeabi-v7a-release.apk`
- `Beatraxus-<versionName>-universal-release.apk`
- zero or more `<source>-to-<target>-<abi>.patch` files
- `update-manifest.json`
- `SHA256SUMS.txt`

The manifest includes package, version code/name, supported ABIs, full APK URLs/sizes/hashes (plus the universal APK hash and the signing certificate hash), release notes and per-source patch URLs/sizes/source and target hashes. URLs are generated from the actual tag and asset names.

## Test reconstruction

Using the same SmartAppUpdates CLI:
```bash
java -jar ApkPatchLibraryServer-2.0-all.jar patch old.apk rebuilt.apk update.patch
sha256sum rebuilt.apk target.apk
cmp target.apk rebuilt.apk
apksigner verify --print-certs rebuilt.apk
```
The reconstructed and target APK hashes must match exactly.

## Troubleshooting

- **Signing secret missing:** Configure all four required secrets. The release job intentionally fails rather than falling back to the debug key.
- **Tag/version mismatch:** Align the tag numeric prefix with Gradle `versionName`.
- **No patch generated:** Confirm the previous Release has the correct ABI APK, package, lower versionCode and identical signing certificate. Full APK fallback remains.
- **Patch CLI/network failure:** The job fails before release publication; retry after resolving the dependency/network issue.
- **Rate limit/download issue:** The workflow uses the repository-scoped `GITHUB_TOKEN`; retry after GitHub's limit resets. Other releases are not deleted or modified.
- **Unexpected APK output:** Exactly one release split APK for each ABI is expected, matching the current Gradle ABI split and output naming configuration.
- **Firebase features:** Add `GOOGLE_SERVICES_JSON_BASE64` for the real Firebase project config.

