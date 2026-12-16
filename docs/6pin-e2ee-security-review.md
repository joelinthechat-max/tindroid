# 6PIN E2EE and security engineering review

The branch contains partial, tested security foundations. It does not claim production end-to-end encryption because the app has no Signal session layer, no prekey service, no encrypted database migration, and no backend relay contract for opaque ciphertext. Plaintext compatibility remains available only as an explicit legacy capability; the new policy model blocks sending when a conversation requires encryption but has no established session.

## Branch and base

- Repository: `joelinthechat-max/tindroid`
- Original branch: `6pin-v1-fixes`
- Original base commit: `ec7c0aa9c2f40bdf2cf8f288f74c52fad3d9a02e`
- New branch: `6pin-e2ee-security-integration`
- Base verification: both `fork/6pin-v1-fixes` and the new branch pointed to the base commit before changes.
- Prior uncommitted work: preserved in a local stash on `6pin-v1-fixes`; it was not applied to this branch.
- Production AWS: not modified.

## Files created

- `app/src/main/java/co/tinode/tindroid/security/AttachmentCrypto.java`
- `app/src/main/java/co/tinode/tindroid/security/E2eeSendGate.java`
- `app/src/main/java/co/tinode/tindroid/security/KeystoreKeyWrapper.java`
- `app/src/test/java/co/tinode/tindroid/security/AttachmentCryptoTest.java`
- `app/src/test/java/co/tinode/tindroid/security/E2eeSendGateTest.java`
- `docs/6pin-e2ee-security-review.md`
- `docs/aws-tinode-e2ee-checklist.md`

## Files modified

- `app/build.gradle`: Google Services processing is conditional when the environment-specific `google-services.json` is absent. This keeps clean-clone debug builds portable.
- `app/src/main/java/co/tinode/tindroid/services/FBaseMessagingService.java`: notification content is generic for message and subscription events, and FCM registration tokens and sender identifiers are no longer written to Logcat.

## Initial architecture audit

Authentication uses Tinode basic credentials, account tokens, and Android `AccountManager`. Password reset changes the account credential through Tinode. It does not restore E2EE state. This separation is retained and must remain explicit in the future recovery design.

The app publishes `Drafty` directly through `ComTopic.publish`. The current protocol path does not establish device-specific identity keys, prekeys, signed prekeys, ratchets, or encrypted envelopes. TLS protects the client-to-server transport, but Tinode and the backend can still process readable message content.

Messages and conversation metadata are cached in an ordinary SQLite database through `BaseDb` and `SqlStore`. The database is not SQLCipher-encrypted. Attachment upload uses Tinode's `LargeFileHelper` and currently sends readable files and previews to the configured backend. Remote references are stored in message content and are therefore not suitable for carrying secret file keys.

FCM processing previously parsed `rc` and `content` fields and rendered them in notification bodies. The previous implementation also logged values related to registration and sender state. This branch removes local notification previews and token logging. Backend payloads must still be changed so that plaintext content is not sent to FCM at all.

Profile discovery and public cards continue to use Tinode public metadata. Email and phone discovery paths exist in the current application and require a later privacy review on the deployed Tinode policy. No server-side privacy policy was changed here.

The repository has no existing Android Keystore key lifecycle, encrypted local database, encrypted backup, trusted-device approval, device listing, revocation flow, or E2EE recovery flow.

## Cryptographic library decision

The official Signal `libsignal` repository is maintained and contains the Signal Protocol implementation, including the Double Ratchet, with Java and Android artifacts. The repository states that use outside Signal is unsupported and that APIs may change without notice. It is licensed AGPL-3.0. Those facts make it unsuitable for unapproved inclusion in this app's production build without legal approval, a source-distribution decision, and an integration plan. The repository's Android build also requires Rust targets, native build tooling, and JDK 21, while this app currently builds with JDK 17.

Signal's published protocol documentation describes PQXDH, Double Ratchet, and Sesame for asynchronous multi-device operation. Those protocols must be consumed through a supported library. No protocol code was copied or reimplemented in this branch.

A future selection must satisfy all of these conditions before integration: an approved license, maintained Android artifacts, stable bindings, an API for prekey bundles and session state, device-specific identity keys, out-of-order and duplicate handling, and a documented group strategy. The selection must be approved before adding a native dependency to the release build.

## Implemented attachment foundation

`AttachmentCrypto` uses the platform `AES/GCM/NoPadding` provider. It generates a fresh 256-bit file key through `SecureRandom` when requested. It encrypts the input stream in bounded chunks. Each chunk receives a fresh 96-bit nonce and an independent GCM tag. Chunk size and chunk index are authenticated as additional data. Decryption verifies each tag before writing plaintext to the destination.

The format does not include a readable key or secret URL. The caller must deliver the file key through an established encrypted session. The current Tinode upload worker is not yet wired to this container, because doing so without a recipient-key delivery protocol would create unusable ciphertext or encourage unsafe key transport.

Thumbnails and posters require the same treatment in the attachment integration phase. The current worker still uploads readable posters. That remains an outstanding high-severity integration issue for any E2EE-enabled conversation.

## Implemented Keystore foundation

`KeystoreKeyWrapper` creates a non-exportable AES-256 key in the Android Keystore and wraps short-lived application keys with AES-GCM. It uses hardware-backed protection when the device provides it through the normal Keystore provider. It does not require StrongBox. The wrapped value contains a random nonce and ciphertext, with the alias authenticated as associated data.

The wrapper is not yet connected to a persistent protocol-state database. A full implementation must add alias versioning, account/device scoping, deletion and rotation, migration handling, and a recovery policy. Raw private keys must not be placed in SharedPreferences or ordinary SQLite columns.

## Fail-closed policy

`E2eeSendGate` makes the downgrade decision explicit. An established session allows encrypted sending. A required-encryption conversation with no session returns `BLOCK_NO_SESSION`. Callers must show the failure to the user and must not publish the original `Drafty` object. A conversation not marked as requiring E2EE is reported as `ALLOW_LEGACY_PLAINTEXT`, making the compatibility state visible to the caller instead of disguising it as E2EE.

The existing message send path still publishes legacy Drafty messages because no session provider exists yet. Wiring `E2eeSendGate` into the send UI requires a per-topic policy and a real session/envelope adapter. That work is intentionally listed as an outstanding task rather than inserting a gate that cannot establish sessions.

## Notification privacy

For ordinary message and subscription events, the FCM service now shows a generic “New message” notification without message text, rich content, sender name, avatar, or attachment metadata. Registration tokens and FCM sender values are no longer logged.

This is a client-side display fix. FCM data can still contain fields supplied by the backend before the app receives them. The backend must send only an opaque topic/device wake-up identifier and must not include `content`, `rc`, readable attachment metadata, or keys.

Incoming-call signaling remains a separate real-time feature and is not converted into a generic message notification by this change.

## Message, group, and multi-device architecture still required

The target message architecture is device-specific identity keys, published prekey bundles, PQXDH or an approved equivalent for asynchronous setup, Double Ratchet sessions, durable encrypted session state, authenticated envelopes, replay/duplicate handling, and key-change warnings. Each device must have its own identity and revocation status.

The target group architecture must choose a vetted Sender Keys implementation or MLS after a licensing and maintenance review. Membership changes need authenticated control events, new sender-key epochs, no historical access for new members, and no future access for removed members. Offline devices and device changes require explicit resynchronization rules.

Neither architecture is implemented in this branch. Tinode's current `Drafty` publish and subscription model cannot be assumed to provide any of these properties.

## Local database, profile privacy, and recovery status

The current database is ordinary SQLite and contains cached messages, profile data, topic metadata, and attachment references. SQLCipher or an equivalent encrypted database migration is not implemented. Decrypted media should remain in app-private storage with restrictive permissions and should be deleted after use; the current attachment viewer and download paths require a separate review.

Public profile data and private profile data are not yet represented as separate encrypted schemas. The backend still needs a policy that limits discovery results and avoids unnecessary email or phone exposure.

No encrypted backup or recovery secret flow is implemented. The required future design is an optional client-side encrypted backup with a unique salt and approved memory-hard KDF, authenticated backup records, recovery-secret handling that never reaches AWS, fresh identity registration on a replacement device, trusted-device approval, and device revocation. Password reset must remain separate from key recovery. Losing all devices and the recovery secret must make old ciphertext unrecoverable.

## Findings by severity

| Severity | Finding | Status |
|---|---|---|
| Critical | Current Tinode publish path is plaintext from the server's perspective. | Open; requires protocol and backend integration. |
| Critical | No recipient-key or device-prekey service exists in the inspected Android repository. | Open; requires Tinode/backend design. |
| High | Ordinary SQLite stores message and profile cache without database encryption. | Open; requires migration and testing. |
| High | Attachment worker uploads readable files and posters. | Attachment primitive added; worker integration open. |
| High | Existing FCM backend contract can carry readable previews. | Client display redacted; backend contract open. |
| High | No lost-phone recovery, trusted-device transfer, or device revocation. | Open. |
| Medium | Public/private profile visibility is not separated by an E2EE privacy model. | Open; requires product and backend policy. |
| Medium | Official libsignal license and support posture are not yet approved for this product. | Open; requires legal and architecture decision. |
| Low | Debug APK is signed with the standard debug key and is not a release artifact. | Expected for this environment. |
| Informational | The app uses TLS, which protects transport but does not provide server-blind E2EE. | Documented. |

## Build and test results

The following command succeeded on 2026-12-16:

```text
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-arm64 ANDROID_SDK_ROOT=/opt/android-sdk ./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon
```

The JVM test task ran 43 tests: 36 existing utility tests, 4 attachment tests, and 3 E2EE policy tests. All passed with zero failures and zero errors.

The debug APK was produced at `app/build/outputs/apk/debug/app-debug.apk`. SHA-256:

```text
9f80e3bafe0fb3a1a67e6f32bd085a897ea931fbe1e297a6b69473c8332808e3
```

`apksigner verify --verbose` confirmed APK Signature Scheme v2 verification with one signer. This is a debug-signed APK, not a release-signed production package.

AWS integration, two-account exchange, real Tinode relay, group membership, physical-device compatibility, Android 9 Keystore behavior, low-memory behavior, notification delivery while terminated, encrypted backup restoration, and multi-device revocation were **NOT RUN**. No simulated result is reported as an integration or production result.

## Readiness classification

**Partially implemented and tested in a development environment. Not ready for independent security review of the complete E2EE system, and not production-ready as an E2EE messenger.** The implemented code is suitable for review as a foundation. A release claiming E2EE must wait for the protocol/library decision, backend contracts, complete integration, migration testing, multi-device tests, and an independent security review.

## Required next steps

1. Obtain legal and product approval for the selected Signal-compatible implementation and its license.
2. Define Tinode opaque-envelope, prekey, device, revocation, and key-change message contracts.
3. Implement and test one-to-one sessions before enabling an E2EE-required topic.
4. Integrate encrypted message persistence with an encrypted database migration.
5. Wire streaming attachment encryption, encrypted thumbnails, key delivery, and integrity-checked local decryption.
6. Select and implement Sender Keys or MLS for groups.
7. Add device management, trusted-device recovery, optional encrypted backup, and explicit recovery limitations.
8. Remove readable FCM fields from the backend sender and verify logs, analytics, URLs, and storage paths.
9. Run real two-account, group, offline, replay, tamper, recovery, device, and Android 9 tests.
10. Obtain independent cryptographic and application security review before release.

## Sources

[1]: https://github.com/signalapp/libsignal "Signal libsignal repository"
[2]: https://github.com/signalapp/libsignal/blob/main/LICENSE "Signal libsignal AGPL-3.0 license"
[3]: https://signal.org/docs/ "Signal Protocol specifications"
