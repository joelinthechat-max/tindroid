# 6PIN V1 end-to-end encryption architecture

**Status:** 1:1 private text-message Olm integration and authenticated identity handling are implemented on this feature branch. Production acceptance remains incomplete: real two-device verification, atomic one-time-pre-key service, crash-atomic outbound outbox persistence, group/media encryption, deployment checks, and independent review are still required.  
**Branch:** `e2ee/vodozemac-architecture`  
**Scope:** Existing 6PIN V1 messaging only. No new user-facing product features.

## Decision

Preserve the repository's existing Apache-2.0 licence and integrate **Vodozemac** through a small Android JNI bridge. Do not add Signal's `libsignal` dependency without a separate licence decision: the current 6PIN repository is Apache-2.0, while Signal's library is AGPL-3.0-only. Vodozemac is Apache-2.0 and implements Olm (a Double Ratchet based 1:1 protocol) and Megolm (group messaging).

This is an explicit choice of Olm/Megolm, not a claim that 6PIN implements the Signal Protocol. The upstream project describes its library as a pure-Rust implementation of those ratchets and publishes it under Apache-2.0. Its current crate release reports one security audit with no significant findings. This does not replace an independent security review of 6PIN's integration.

References:
- https://github.com/matrix-org/vodozemac
- https://crates.io/crates/vodozemac
- https://matrix-org.github.io/vodozemac/vodozemac/

## Threat model and limits

The server, database, object storage, network observers, and push service are not trusted with message plaintext or attachment keys. They may observe account identifiers, conversation membership, sender/recipient routing, timestamps, message sizes, and traffic patterns. E2EE does not hide that metadata.

The initial V1 device model is **one active app installation per Tinode account**. A second device must not silently replace the account's encryption identity. Multi-device linking, key transfer, and encrypted backup/recovery are out of scope for V1 and must not be implied by the UI.

Public channels are not private conversations and must be clearly identified as not end-to-end encrypted. Private one-to-one and private group messages must never fall back to plaintext when keys, sessions, or decryption are unavailable.

## Protocol design

### Private one-to-one conversations

- Use one persistent Olm session per remote account/device identity.
- Establish sessions from a recipient's published, signed fallback pre-key bundle. Verify the Ed25519 signature before using the Curve25519 pre-key.
- Persist the local account and ratchet session state on-device only. Treat the first contact as trust-on-first-use and display a stable identity-verification code/QR. A changed identity blocks sending until the user acknowledges and re-verifies it.
- Encrypt the serialized Drafty payload before calling Tinode `Topic.publish`. The encrypted envelope—not plaintext Drafty—must enter Tinode's message store, local SQL cache, and offline retry queue.
- Include a sender-readable encrypted copy so a sender can decrypt their own sent-message history after reopening the app. Never preserve a plaintext copy in the Tinode message cache.

### Private group conversations

- Use one outbound Megolm group session per sender per group.
- Distribute each new Megolm session key to current members inside Olm-encrypted key-share envelopes carried over the existing group topic. Key-share control messages are processed but never shown as ordinary chat messages.
- Persist inbound group sessions by group and sender. Verify the Megolm signature and reject unknown session IDs, invalid messages, and replayed control messages.
- Before each group send, compare the current member/device roster with the roster for the active outbound session. If it changed, rotate the sender's group session and distribute the new key only to the current members. Old group keys must never be used for messages sent after a roster change.
- A newly added member receives the current key only; removed members receive no later keys. Historical access remains limited by the keys previously shared with them.

### Public key directory

- Use the existing Tinode user public-description data as the V1 directory; extend the app's public card model with a versioned `e2ee` field. It contains public identity keys, a device identifier, and signed public fallback-key material only.
- Never publish private account keys, private pre-keys, session state, or attachment keys.
- Keep the fallback-key lifetime/rotation explicit. Do not pretend an ordinary public profile update is an atomic one-time-pre-key claim service. V1 uses a signed fallback key and local replay/session checks; a future server-side atomic pre-key claim endpoint would be required before advertising one-time pre-key semantics.
- If the public bundle is missing, malformed, expired, or has a bad signature, fail closed. Do not send plaintext.

### Attachments

- Encrypt attachment bytes and previews before any in-band send or out-of-band upload using authenticated encryption (AES-256-GCM via the Android platform provider).
- Generate a fresh random content key and nonce per object. Put the key, nonce, original MIME type, file name, dimensions, and other private attachment metadata only inside the encrypted message payload.
- Upload only ciphertext. Downloaded bytes must authenticate and decrypt before being opened or rendered. Authentication failures must be treated as corrupt/untrusted content.
- Apply the same handling to images, video, posters, documents, and audio/voice messages. No plaintext thumbnail/poster uploads.

### Storage, notifications, and offline delivery

- Tinode server history, message queues, local SQL message rows, message previews, and logs contain ciphertext or generic placeholders only.
- Keep long-term account/session/group keys encrypted at rest with an Android Keystore-backed key. Exclude encryption secrets from Android backup and diagnostic/crash reports.
- Decrypt only in memory for rendering, quoting, editing, forwarding, copying, and local previews. Any text placed into a new message must be freshly encrypted before persistence or publication.
- FCM notifications stay generic (for example, “New message”); no sender names, body text, previews, filenames, keys, or ciphertext payloads. Fetch the message through authenticated Tinode sync and decrypt on-device.
- Tinode offline `syncAll`/`syncOne` must replay the exact encrypted envelope. It must never run a plaintext message through the SDK's retry path.

### Existing plaintext history

Messages created before E2EE activation are legacy plaintext. Identify them as **not end-to-end encrypted**; never silently relabel them as secure. New private-chat sends are blocked until the key exchange completes. No automatic migration can retroactively encrypt content already stored on the server or delivered to another device.

## Implemented Android cryptographic foundation

The Android app now contains `E2eeCryptoEngine` with:
- AES-256-GCM authenticated encryption/decryption using a versioned `6PE1` envelope and a fresh 96-bit nonce per encryption.
- Caller-supplied associated data so callers can bind ciphertext to topic/message context.
- Android Keystore-backed, non-exportable AES-256 wrapping keys for protecting serialized local session state.
- Fail-closed handling for malformed envelopes, authentication failures, and missing local wrapping keys.
- JVM unit tests for round-trip encryption, nonce freshness, AAD mismatch, tampering, truncation, and invalid key size.

The AES-GCM engine is one part of the implementation. This feature branch also includes Vodozemac accounts and Olm sessions, signed identity bundles, manual safety-number verification, the Tinode 1:1 private-text send/receive boundary, encrypted local display copies, encrypted SQLite message bodies, and fail-closed private-message handling. Megolm group integration and attachment encryption are not implemented. This branch is not production-ready and must not be advertised as a complete secure-messaging protocol.

## Required code integration points

1. Add a pinned Vodozemac Rust dependency and a narrow JNI wrapper for account, Olm, Megolm, and serialization operations. Build Android native libraries for every supported ABI in CI; do not use an in-memory-only protocol store.
2. Add an Android Keystore-backed key vault and durable encrypted storage for account, session, and group-session pickles, identity trust records, device ID, and replay/session identifiers.
3. Extend the versioned public card/key-directory model and implement signed bundle publication, retrieval, signature validation, identity-change detection, and a visible verification UI.
4. Add one encryption boundary above Tinode `Topic.publish` and a matching decryption boundary for live messages and history. Ensure `SqlStore` and SDK queued sends retain ciphertext only.
5. Update all message presentation paths (chat timeline, list previews, quotes, edit, forward, reply, pinned items, and any search surface) to use decrypted in-memory content; no generic storage getter may return plaintext to the SDK retry mechanism.
6. Encrypt attachment data and previews before upload, and authenticate/decrypt after download.
7. Add group-session key distribution, membership-change rotation, and fail-closed group sends.
8. Keep FCM content-free and prevent plaintext from reaching analytics, logs, crash reports, and exported diagnostics.
9. Mark legacy messages and public channels as not E2EE. Block plaintext fallback for private conversations.

## Acceptance criteria before enabling E2EE in a release

- Two independent accounts establish and retain Olm sessions across app restarts; each can decrypt the other's messages and the sender can read its own history.
- Private group conversations support multiple members, late joins, member removals, sender-specific sessions, key distribution, and membership-triggered rotation.
- Images, video, posters, audio, and files are ciphertext at upload/storage and decrypt only on authorized clients.
- SQL rows, Tinode payloads/history, WorkManager queued message content, FCM data, logs, and crash reports contain no message plaintext or attachment keys.
- Offline queued messages remain ciphertext on retries; no path can fall back to plaintext.
- Forged, modified, replayed, wrong-recipient, missing-key, and changed-identity cases fail closed and are clearly surfaced.
- Legacy plaintext history is visibly distinguished from encrypted history.
- Device keys and session state survive process death/restart but are inaccessible after app data/key removal; no unsupported recovery promise is shown.
- Automated unit/integration tests cover Olm, Megolm, attachments, storage, retries, membership changes, and identity changes; independent security review is completed before production claims.

## Rollout rule

Do not merge a partial encryption implementation as “E2EE complete” and do not turn on an E2EE-required flag until all acceptance criteria are implemented. Build and test on a dedicated branch first. Keep the existing `6pin-v1` branch and production deployment unchanged until reviewed and approved.


## Implementation status — Android native engine

The Android branch now includes a pinned Vodozemac 0.12.0 Rust crate built as an Android JNI shared library. The JNI surface exposes:
- Olm account creation, identity-key and one-time-key export, outbound session creation, inbound pre-key acceptance, encryption and decryption.
- Megolm outbound session creation, authenticated session-key export, inbound session creation, encryption and decryption.
- Serialization and restoration of Olm accounts, Olm sessions, outbound Megolm sessions and inbound Megolm sessions.
- A Keystore-backed Java state wrapper for protecting serialized pickle JSON before local persistence.

The CI workflow installs the Android NDK and Rust Android targets, runs native Rust tests, builds arm64-v8a and x86_64 JNI libraries, then runs the Android build and unit tests.

**Implemented in this branch:** the Vodozemac adapter is wired into Tinode's private 1:1 `Topic.publish` and receive/history path. Private text is encrypted before the local outbox and server request; incoming private text is decrypted only for in-memory rendering, while SQLite retains the ciphertext and a Keystore-sealed local rendering copy. Incoming ratchet progress has a write-ahead recovery journal, exact ciphertext redelivery is idempotent, and sends fail closed when a durable local outbox row cannot be created. Signed identity publication is triggered from the authenticated `me`-topic lifecycle and peer identity changes are blocked.

**Still incomplete:** the deployed server has no atomic one-time-pre-key claim/rotation endpoint, and the current signed fallback key is reusable. Outbound ratchet advancement and outbox insertion are not a single crash-atomic transaction. The current emulator test uses two independent identities in one test process, not two separate installations or real Tinode accounts. Private group sends/receives are blocked until Megolm is integrated. Attachments/media are blocked. The deployed FCM configuration has not been verified to be data-only. These gaps require real two-device tests, ciphertext inspection on the wire and in SQLite, offline/restart/retry tests, and independent review before production use.


## Authenticated public-key exchange and peer verification

The Android branch publishes a versioned `e2ee` field in the authenticated Tinode user's existing public card. The device's Ed25519 identity key signs a canonical, length-prefixed bundle containing the Tinode UID, stable installation ID, Curve25519 identity key, Ed25519 signing key, and the signed Olm fallback key. Recipients verify that signature natively before they pin or use the bundle.

The conversation security screen displays a shared 256-bit safety number derived from both signed account/device bundles. Both devices derive the same value regardless of which identity is local or remote. Each participant must compare that complete value over a separate trusted channel and enter the matching number before the peer's local trust record becomes verified. The message crypto provider accepts only the verified, unchanged fingerprint. Invalid signatures, missing bundles, and changed identities fail closed.

Publishing is also fail-closed: the app propagates publication errors, and it refuses to overwrite a different bundle already published for the account. Reinstallation or loss of the local Keystore/account key therefore requires an explicit identity-recovery process; it does not silently replace the identity contacts may have pinned.

**Deployment dependency:** the live Tinode FCM configuration must use data-only Android delivery (keep Android notification payload generation disabled) and must not add message text or previews to push data. This repository change does not inspect or modify the live AWS server configuration.

**Remaining protocol limitation:** V1 publishes a signed fallback key in the public profile because the current Tinode deployment does not expose an atomic one-time-pre-key claim API. The signed fallback key authenticates the initial Olm session but is reusable; this implementation must not describe it as an atomic one-time key. A future server-side claim/rotation service is required for one-time-key semantics and stronger replay/availability controls. The Android fingerprint confirmation is a manual out-of-band verification workflow, not a server-certified directory.
