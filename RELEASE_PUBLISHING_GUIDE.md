# Just Us — Signing & GitHub Release Publishing Guide

Android requires every update of **Just Us** (`com.justus.app`) to be signed with the **exact same release keystore** as the version already installed on your phones. Otherwise Android rejects the update (and Just Us's built-in signature check will also warn you before install).

---

## 1. Configure Your GitHub Repository

Open `app/src/main/java/com/example/updater/UpdaterConfig.kt` and set your repository owner and name:

```kotlin
const val GITHUB_OWNER = "your-github-username"
const val GITHUB_REPO = "just-us"
```

- **Public repo:** No token is needed.
- **Private repo:** Create a fine-grained GitHub Personal Access Token scoped **only** to this repository with **Contents: Read-only** permission, then add `GITHUB_RELEASES_TOKEN` in the **Secrets panel in AI Studio** (never commit tokens to git).

---

## 2. Create & Safely Back Up Your Permanent Release Keystore (One-Time Setup)

Run this once on your machine to create your permanent signing key:

```bash
keytool -genkeypair -v \
  -keystore just-us-release.jks \
  -alias upload \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000
```

**Keep this keystore safe forever:**
- Store `just-us-release.jks` AND its passwords (`STORE_PASSWORD` and `KEY_PASSWORD`) in a password manager (e.g., Bitwarden, 1Password, or Google Password Manager) plus an encrypted offline backup.
- **Never commit `.jks` files or passwords to GitHub.**
- If you lose the keystore, you will have to uninstall and reinstall Just Us on both phones to install future builds.

Also record its SHA-256 certificate fingerprint (useful for Firebase Auth & Android App Links `assetlinks.json`):

```bash
keytool -list -v -keystore just-us-release.jks -alias upload | grep SHA256
```

---

## 3. Build & Sign a Release APK

`app/build.gradle.kts` already reads signing credentials from environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`, alias `upload`):

```bash
export KEYSTORE_PATH="/path/to/just-us-release.jks"
export STORE_PASSWORD="your-store-password"
export KEY_PASSWORD="your-key-password"

# Build the signed release APK
./gradlew :app:assembleRelease
```

The signed APK will be generated at:
`app/build/outputs/apk/release/app-release.apk`

Rename it cleanly with the version and generate its SHA-256 checksum file (optional, automatically verified by Just Us during download!):

```bash
VERSION="1.2"
cp app/build/outputs/apk/release/app-release.apk "just-us-v${VERSION}.apk"
sha256sum "just-us-v${VERSION}.apk" > "just-us-v${VERSION}.apk.sha256"
```

Verify the APK signature locally before uploading:

```bash
apksigner verify --print-certs "just-us-v${VERSION}.apk"
```

---

## 4. Publish a GitHub Release

1. Ensure `versionName` and `versionCode` in `app/build.gradle.kts` are bumped (and `RELEASE_NOTES.md` + `app/src/main/assets/release_notes.json` have the matching top entry so the "What's new" sheet appears on first open after updating).
2. Create a GitHub Release with a **tag matching `versionName`** (for example, `v1.2` or `v1.2.0` when `versionName = "1.2"` or `"1.2.0"`).
3. Paste the plain-language release notes into the GitHub Release description (Just Us displays this directly in the "Update available" card).
4. Attach both files as release assets:
   - `just-us-v1.2.apk`
   - `just-us-v1.2.apk.sha256` (optional, enables automatic SHA-256 verification)
5. Click **Publish release** (make sure it is **not** marked as a Draft or Pre-release, since `/releases/latest` returns the latest published non-prerelease).

Or publish directly with the GitHub CLI (`gh`):

```bash
gh release create "v${VERSION}" \
  "just-us-v${VERSION}.apk" \
  "just-us-v${VERSION}.apk.sha256" \
  --title "Just Us v${VERSION}" \
  --notes-file RELEASE_NOTES.md
```
