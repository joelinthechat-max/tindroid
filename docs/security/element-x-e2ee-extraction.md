# Element X E2EE extraction assessment for 6PIN

**Working branch:** `e2ee/element-vodozemac-extraction`  
**Base:** `6pin-redesign-e2ee-backup`  
**Status:** Source audit and safe integration baseline; not a production-ready E2EE release.

## Decision

Do not copy the complete Element X Android application or embed the complete `matrix-sdk-crypto` state machine as if it were backend-neutral.

Element X uses the Matrix Rust SDK. Its `matrix-sdk-crypto` crate performs no network I/O, but its state machine consumes and emits Matrix-specific sync events, device lists, user/device identifiers, and outgoing Matrix requests. Tinode is not a Matrix homeserver, so this crate is not a drop-in Tinode encryption module.

The reusable cryptographic engine underneath the Matrix SDK is **Vodozemac**. It implements the Olm and Megolm ratchets in Rust and is Apache-2.0 licensed. 6PIN already pins Vodozemac 0.12.0 in `app/src/main/rust/Cargo.toml`, so the existing 6PIN implementation already uses the same underlying crypto engine used by Element X.

## Source references

- Element X Android: https://github.com/element-hq/element-x-android
- Matrix Rust SDK: https://github.com/matrix-org/matrix-rust-sdk
- Matrix SDK crypto crate: https://github.com/matrix-org/matrix-rust-sdk/tree/main/crates/matrix-sdk-crypto
- Vodozemac: https://github.com/matrix-org/vodozemac

The Matrix Rust SDK repository is Apache-2.0. Element X Android is dual-licensed under AGPL-3.0-only or Element's commercial license. The Vodozemac crate is Apache-2.0. Keep the 6PIN integration based on the Apache-2.0 Vodozemac crate; do not copy Element X application code into 6PIN without a separate license review.

## Existing 6PIN implementation on this branch

The branch already contains:

- A pinned Vodozemac 0.12.0 Rust crate and Android JNI bridge.
- Olm account creation, signed identity bundles, private 1:1 session creation, encryption, decryption, and pickle restoration.
- Megolm group sessions, encrypted group-key sharing over Olm, inbound group sessions, and membership-triggered rotation.
- Android Keystore-backed protection for local protocol state.
- Tinode message-crypto integration for private text messages.
- Ciphertext-oriented SQL outbox/history handling and encrypted local rendering copies.
- Identity fingerprint verification and fail-closed handling for missing or changed peer identities.
- Rust, JVM, and Android instrumentation tests, including persistence and group integration test sources.

Relevant implementation paths:

- `app/src/main/rust/Cargo.toml`
- `app/src/main/rust/src/lib.rs`
- `app/src/main/java/co/tinode/tindroid/security/VodozemacBridge.java`
- `app/src/main/java/co/tinode/tindroid/security/E2eeOlmMessageCrypto.java`
- `app/src/main/java/co/tinode/tindroid/security/E2eeMegolmGroupManager.java`
- `app/src/main/java/co/tinode/tindroid/security/E2eeAccountRepository.java`
- `docs/security/6pin-v1-e2ee-architecture.md`

## Confirmed limitations — do not mark production-ready

The existing architecture document records these blockers:

1. The deployed Tinode server does not provide an atomic one-time-pre-key claim/rotation endpoint. The current signed fallback key is reusable and must not be described as a one-time key.
2. Outbound ratchet advancement and SQL outbox insertion are not one crash-atomic transaction.
3. Existing two-installation/group instrumentation tests do not prove two physical devices exchanging messages through the live Tinode server.
4. Attachment/file encryption and call signalling/media encryption are not implemented; those content types are blocked.
5. Live AWS/Tinode FCM configuration has not been verified from this repository.
6. Independent security review and real-device/live-server validation remain required.

The current CI workflow has Rust host tests, Android native-library builds, JVM tests, APK build checks, and Android emulator instrumentation steps. A successful source-level audit is not evidence that these jobs passed; check the branch's actual workflow runs before treating it as validated.

## Integration rule

Keep the AWS EC2 Tinode backend. Do not add Matrix homeserver dependencies, Matrix sync endpoints, Matrix room APIs, or Matrix account/device assumptions to the 6PIN runtime.

Use Vodozemac as the cryptographic primitive and keep 6PIN-owned adapters for:

- Tinode identity and signed public-key bundle publication/retrieval.
- Authenticated peer/device verification and identity-change handling.
- Tinode message envelope encoding/decoding.
- Durable, encrypted protocol-state persistence and crash-safe outbox coordination.
- Private group membership, key distribution, and key rotation.
- Fail-closed message, attachment, and call policies.

Do not enable or advertise E2EE in a release until the production blockers and the acceptance criteria in `6pin-v1-e2ee-architecture.md` have been completed and verified.
