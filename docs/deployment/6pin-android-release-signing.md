# 6PIN Android release signing

The signed release workflow is deliberately manual and gated by the repository variable `RELEASE_SIGNING_ENABLED=true`. It only builds and uploads an APK artifact; it does not publish to Google Play or deploy the backend.

## Required GitHub Actions secrets

Configure these in the `production` environment or repository Actions secrets:

- `GOOGLE_SERVICES_JSON`: complete Firebase Android config for project `pin-94470`, package `co.tinode.tindroidx`.
- `ANDROID_KEYSTORE_BASE64`: base64-encoded release keystore file.
- `ANDROID_KEYSTORE_PASSWORD`: keystore password.
- `ANDROID_KEY_ALIAS`: signing key alias.
- `ANDROID_KEY_PASSWORD`: signing key password.

The workflow validates the Firebase project/package before building, writes the signing material only to the ephemeral runner, verifies the APK signature/package, uploads `6PIN-release-apk`, then removes temporary signing and Firebase files.

## Signing-key custody

Generate the production signing key under the project owner's control. Keep an offline encrypted backup in a separate secure location before enabling the workflow. Do not commit the keystore, passwords, private keys, or `keystore.properties`. Do not reuse the Android debug signing key. Losing the release key may prevent updates to the published app.

## Activation

Keep `RELEASE_SIGNING_ENABLED` unset until the owner has safely backed up the keystore and configured all five secrets. The workflow has no automatic push trigger and cannot publish an app-store release.
