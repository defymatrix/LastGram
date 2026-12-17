# LastGram

LastGram is an independent Android Telegram client based on the open-source exteraGram Android codebase.

The project keeps Telegram's existing messaging infrastructure. LastGram does not operate a messaging server or require a LastGram backend.

## Project goals

- Reliable messaging and background notifications.
- A responsive, lightweight Android client.
- Useful customization without unnecessary background services.
- No LastGram-operated backend.
- Reproducible builds through GitHub Actions.
- APK distribution through GitHub Releases.

## Build

The supported build path is GitHub Actions. The workflow checks out the source and recursive submodules, installs the pinned Android toolchain, restores private configuration from repository Actions secrets, builds separate Lite ARMv7 and ARM64 APKs, verifies the application ID, upgrade-safe version codes, and signing certificate, and publishes tagged/manual releases. Release assets contain one APK for each ARM architecture plus a SHA-256 checksum file. Install the APK matching the device's CPU architecture.

Required repository secrets:

| Secret | Purpose |
| --- | --- |
| `APP_ID` | LastGram Telegram API ID |
| `APP_HASH` | LastGram Telegram API hash |
| `GOOGLE_SERVICES_JSON_BASE64` | Base64-encoded Firebase Android configuration for `com.lastgram.messenger` |
| `LASTGRAM_KEYSTORE_BASE64` | Base64-encoded LastGram signing keystore |
| `SIGNING_KEY_STORE_PASSWORD` | Keystore password |
| `SIGNING_KEY_ALIAS` | Signing key alias |
| `SIGNING_KEY_PASSWORD` | Signing key password |

The Firebase service-account JSON is configured in Telegram's FCM credentials page. It is not required by the Android build and must not be embedded in the APK or committed to this repository.

The `lastgram` branch is the default application branch; `main` is the untouched upstream reference. `supporters-registry` is the independently signed public registry. For a stable release, dispatch **Actions → LastGram Android** on `lastgram` or a `release/<version>` candidate, enable `publish_release`, set `prerelease` to false, and use the numeric application version as the tag. The workflow tests the updater policy, compiles and verifies both signed APKs, uploads a draft, verifies uploaded hashes, fast-forwards `lastgram` without force, publishes the stable release and removes the completed candidate branch. Preview releases use `prerelease: true` and never move the stable branch. Builds are manual to avoid duplicate CI runs.

LastGram checks GitHub’s latest stable release once per day in the foreground. Use **LastGram Preferences → Other → Check for updates** to check manually. Downloads use the installed ARM architecture, verify SHA-256, package identity, signing certificate and upgrade-safe version code, then open Android’s installer. No account identifier, GitHub token, or additional service is required.

## Source and licensing

LastGram is based on exteraGram and the Telegram Android source ecosystem. The upstream project notices, GPL license, and additional terms in this repository must be preserved. LastGram's modifications are distributed under the applicable terms; see [LICENSE](LICENSE) and [ADDITIONAL_TERMS.md](ADDITIONAL_TERMS.md).

LastGram is an unofficial third-party Telegram client and is not affiliated with Telegram.
