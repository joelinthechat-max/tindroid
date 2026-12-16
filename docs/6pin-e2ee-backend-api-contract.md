# 6PIN E2EE backend API and storage contract

**Status: specification only — not implemented or deployed.** The connected GitHub account exposes the Android client repository, but no Tinode server, AWS API, database migration, object-storage worker, or FCM sender source. This contract describes the server work required before the client can claim end-to-end encryption. It does not imply that any endpoint below currently exists.

This document is deliberately protocol-opaque: the server transports and stores client-produced cryptographic messages. It must not implement a home-grown ratchet, derive user keys, decrypt envelopes, or hold a master decryption key.

## 1. Security boundaries

- Account authentication remains the existing Tinode account-authentication layer. It is not proof that a device is trusted to read historical encrypted content.
- Each app installation has an independent cryptographic device identity. Only that device holds its private identity key.
- A new installation starts in a pending/untrusted state. Normal username/password login must not grant historical E2EE access.
- The backend stores public identity keys, signed public prekeys, one-time public prekeys, opaque message envelopes, encrypted attachment bytes, and encrypted backup bytes.
- Private identity keys, ratchet state, MLS private state, attachment keys, backup keys and recovery secrets remain on clients.
- The backend may observe account/device/topic identifiers, sequence numbers, group epochs, object sizes, timestamps and delivery state. This metadata is not hidden by message encryption and must be minimized and access-controlled.
- Every client-to-server control-plane request uses authenticated HTTPS. Tinode WebSocket traffic must use WSS with normal certificate validation. Reject downgrade to cleartext transport.

## 2. Direct-message envelope

Use the existing Tinode topic transport, but publish a distinct MIME type for new encrypted messages:

`application/vnd.6pin.e2ee+json;v=1`

The outer JSON envelope is routing metadata plus an opaque protocol message. The `protocol_message` is a base64url encoding of the serialized message produced by the approved libsignal API. The server must store it byte-for-byte and must never parse or index the protocol message.

```json
{
  "v": 1,
  "kind": "direct",
  "protocol": "libsignal",
  "message_id": "client-generated-uuid",
  "conversation_id": "tinode-topic-id",
  "sender_device_id": "registered-device-uuid",
  "recipient_device_id": "registered-device-uuid",
  "protocol_message": "base64url(serialized-libsignal-message)"
}
```

The protocol library owns the internal prekey-message and Double Ratchet serialization. Do not invent additional ratchet fields or attempt server-side decryption. Tinode assigns its normal server sequence number and delivery/read state outside the envelope.

A topic configured as E2EE-required must reject every ordinary plaintext `pub` request, every missing/unknown MIME type, and every downgrade to legacy Drafty content. There is no plaintext fallback. Existing historical messages retain their legacy MIME type and must be labelled **Not end-to-end encrypted** in the client.

## 3. Device enrollment and trust

### 3.1 Challenge and enrollment

1. The client generates its device identity and private key locally, preferably in a vetted protocol library's identity store. The private key never leaves the device.
2. The authenticated account requests a server challenge:
   - `POST /v1/e2ee/device-challenges`
   - request: `{ "device_public_key": "<base64url>", "client_nonce": "<random>" }`
   - response: `{ "challenge_id": "<uuid>", "challenge": "<base64url>", "expires_at": "<RFC3339>" }`
3. The client signs the challenge, account UID, device public key and client nonce with its device identity key.
4. It registers:
   - `POST /v1/e2ee/devices`
   - body: `{ "challenge_id": "...", "device_public_key": "...", "signature": "...", "client_version": "...", "platform": "android" }`
5. The first account device may be designated the initial trusted device by an explicit account-bootstrap policy. Every later installation is `pending` until a currently trusted device approves it.

A challenge is single-use, short-lived, bound to the authenticated account and device public key, and consumed atomically. Replays return a conflict response.

### 3.2 Device management

- `GET /v1/e2ee/devices` lists only the authenticated account's devices and returns `device_id`, public-key fingerprint, label, status, created/last-seen timestamps and revocation state.
- `POST /v1/e2ee/devices/{device_id}/approval-challenges` creates a single-use approval nonce.
- `POST /v1/e2ee/devices/{device_id}/approve` accepts the approving device ID, nonce, target device ID, target public-key fingerprint and a signature over the complete approval statement. The server verifies that the approving device is currently trusted and not revoked.
- `POST /v1/e2ee/devices/{device_id}/revoke` revokes a device. Only the account owner through an approved device, or a separately authenticated recovery process, may invoke it.
- Revocation immediately disables login-token refresh for that device, prekey retrieval, new session setup, push-token delivery and future group delivery. The backend emits a device-revoked event to remaining trusted devices.
- Client-side session cleanup and group epoch updates are mandatory. Revocation cannot erase plaintext already copied by a previously authorized device.

A successful account login on an unknown device is not equivalent to device approval. Do not issue historical message keys or backup decryption material merely because password authentication succeeded.

## 4. Direct-message prekey service

Only public prekey material is uploaded.

- `PUT /v1/e2ee/devices/{device_id}/signed-prekey`
  - body: `{ "key_id": 1001, "public_key": "<base64url>", "signature": "<base64url>", "created_at": "<RFC3339>", "expires_at": "<RFC3339>", "protocol_version": "libsignal" }`
  - The server checks the device is active and trusted, checks that the signature is present and structurally valid, and binds the record to the registered identity public key. The client protocol library performs full cryptographic verification.
- `POST /v1/e2ee/devices/{device_id}/one-time-prekeys`
  - body: `{ "keys": [{ "key_id": 2001, "public_key": "<base64url>" }] }`
  - Enforce unique IDs, size/rate limits and active-device status.
- `GET /v1/e2ee/users/{account_uid}/prekey-bundles?device_id={device_id}`
  - returns the active recipient device identity public key, its signed prekey and at most one available one-time prekey.
  - Selecting and consuming a one-time prekey must happen in a single database transaction with row locking. Two concurrent callers must not receive the same one-time key.
  - If no one-time prekey remains, return an explicit `one_time_prekey_available:false`; do not fabricate one.
- `POST /v1/e2ee/devices/{device_id}/prekeys/refresh` may be used to request replenishment. The server never generates client private keys.

A client must validate identity signatures and the prekey bundle using the protocol library before creating a session. Invalid, expired, revoked or malformed bundles fail closed. Identity changes must be surfaced to the user.

## 5. Message relay and delivery

The existing Tinode `pub`/subscription lifecycle may remain the transport, but the server needs a distinct E2EE MIME allowlist and topic policy.

- Accept only the versioned encrypted envelope for topics marked E2EE-required.
- Check that the authenticated sender device is active, belongs to the sender account and is authorized for the topic.
- For one-to-one delivery, route to all active, approved recipient devices. Never silently add a newly logged-in device to the recipient set.
- Store only the opaque envelope, normal sequence number, sender/recipient device IDs, ciphertext length/hash and delivery metadata.
- Do not run full-text search, previews, content moderation, quote extraction, link unfurling, mention extraction, push-preview generation or attachment-name extraction on encrypted message bodies.
- Duplicate `message_id` values are idempotent: return the existing sequence/delivery result without inserting a second message.
- The server may order and acknowledge delivery but cannot verify the cryptographic plaintext. Each recipient validates authentication, protocol state and replay semantics locally.
- Do not convert an envelope to Drafty, plain text, or another legacy format if a client does not understand it. Return an explicit unsupported-version error.

Recommended Tinode control errors: `e2ee_required`, `unsupported_envelope_version`, `device_not_authorized`, `device_revoked`, `invalid_device_signature`, `prekey_unavailable`, `duplicate_message_id`, and `group_epoch_conflict`. Error payloads must not include message bodies or keys.

## 6. Group encryption choice and service contract

**Protocol choice: MLS 1.0 (RFC 9420), with OpenMLS as the leading implementation candidate.** MLS has a published IETF standard and explicit epoch-based group membership changes, forward secrecy and post-compromise security. OpenMLS is maintained and MIT-licensed. Its own README currently states that Android targets are built in CI but are unsupported and not tested; therefore OpenMLS is a candidate, not an accepted production dependency until an Android 9+ NDK/JNI integration and state-persistence test suite pass. It is not a replacement for the Signal one-to-one protocol.

Group control-plane interfaces:

- `POST /v1/e2ee/groups` creates a group record with creator device, opaque group ID and initial policy. The client creates the MLS group locally.
- `POST /v1/e2ee/groups/{group_id}/key-packages` uploads a signed, public MLS KeyPackage for an active device.
- `GET /v1/e2ee/groups/{group_id}/key-packages?device_id=...` returns one unused KeyPackage and consumes it atomically.
- `POST /v1/e2ee/groups/{group_id}/commits` submits an opaque authenticated MLS Commit, base epoch, target epoch, sender device ID, message ID and commit hash. Enforce monotonic epoch progression and idempotency; all receiving clients cryptographically validate the commit and group context.
- `POST /v1/e2ee/groups/{group_id}/welcomes` stores opaque Welcome data for a joining device. The backend must not receive the Welcome's private secrets.
- `POST /v1/e2ee/groups/{group_id}/messages` stores opaque MLS application ciphertext and the epoch, sender device and message ID. Reject stale epochs and devices which are no longer authorized by the server-side membership control record.
- `GET /v1/e2ee/groups/{group_id}/events?after_epoch=...` returns ordered opaque commits/welcomes needed for state catch-up.

Membership operations must be signed by an authorized current member/admin device and bound to the group ID, current epoch, target device, operation, commit hash and server challenge. The backend enforces one monotonic epoch transition per accepted commit and updates its delivery ACL in the same transaction. Clients verify the MLS commit and exclude removed members from future epoch secrets. A revoked device must not be given new KeyPackages, Welcome objects or future ciphertext delivery.

This service contract is not enough by itself to implement group E2EE: client MLS state, proposal/commit validation, credential issuance, identity binding and per-device authorization must be implemented and tested in the Android client.

## 7. Encrypted attachments

- `POST /v1/e2ee/attachments` reserves a random object ID and returns a short-lived upload authorization scoped to that object.
- `PUT /v1/e2ee/attachments/{object_id}` accepts only the encrypted `6PINAE2` byte stream. The object store receives ciphertext, not an original file, thumbnail or preview.
- `GET /v1/e2ee/attachments/{object_id}` is authorized by account/topic membership and returns ciphertext only.
- `DELETE /v1/e2ee/attachments/{object_id}` removes expired or orphaned ciphertext according to retention policy.

The client creates a fresh random 256-bit attachment key per object and encrypts the original, thumbnail and preview before upload. The attachment key and object metadata are delivered only inside an authenticated direct-message or current MLS group ciphertext. The server stores no attachment key. Group file references must carry a group/epoch authorization binding; removed members receive no future epoch keys. Temporary plaintext files must live only in app-private storage and be deleted on every exit path. Secure erasure on flash media is not guaranteed.

## 8. Encrypted backup and recovery

- `PUT /v1/e2ee/backups/{backup_id}` accepts a client-encrypted backup object and non-secret KDF metadata (format version, random salt, KDF identifier and work parameters).
- `GET /v1/e2ee/backups` lists backup IDs, format versions, encrypted sizes and timestamps only.
- `GET /v1/e2ee/backups/{backup_id}` returns ciphertext only.
- `DELETE /v1/e2ee/backups/{backup_id}` deletes the selected encrypted object.

The client generates the recovery secret locally, uses a memory-hard password KDF with a unique random salt and reviewed parameters, encrypts the backup locally with authenticated encryption, and verifies the backup locally before upload. Neither the recovery secret nor a derived backup key is sent to the server. Trusted-device recovery transfers keys through an authenticated encrypted device-to-device channel. Account password reset must not recover E2EE keys. If all trusted devices and the recovery secret are lost, old message history remains unrecoverable.

## 9. PostgreSQL schema (server-side public metadata only)

The following is a migration baseline, not a migration applied to production. Use the actual Tinode UID type if it differs from `TEXT`.

```sql
CREATE TABLE e2ee_devices (
    device_id UUID PRIMARY KEY,
    account_uid TEXT NOT NULL,
    identity_public_key BYTEA NOT NULL,
    public_key_fingerprint BYTEA NOT NULL,
    device_label TEXT,
    platform TEXT NOT NULL CHECK (platform = 'android'),
    status TEXT NOT NULL CHECK (status IN ('pending', 'active', 'revoked')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_seen_at TIMESTAMPTZ,
    approved_by_device_id UUID REFERENCES e2ee_devices(device_id),
    approved_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,
    UNIQUE (account_uid, device_id)
);

CREATE INDEX e2ee_devices_account_status
    ON e2ee_devices(account_uid, status);

CREATE TABLE e2ee_device_challenges (
    challenge_id UUID PRIMARY KEY,
    account_uid TEXT NOT NULL,
    device_public_key BYTEA NOT NULL,
    challenge_hash BYTEA NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE e2ee_signed_prekeys (
    device_id UUID NOT NULL REFERENCES e2ee_devices(device_id),
    key_id BIGINT NOT NULL,
    public_key BYTEA NOT NULL,
    signature BYTEA NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (device_id, key_id)
);

CREATE TABLE e2ee_one_time_prekeys (
    device_id UUID NOT NULL REFERENCES e2ee_devices(device_id),
    key_id BIGINT NOT NULL,
    public_key BYTEA NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    consumed_at TIMESTAMPTZ,
    PRIMARY KEY (device_id, key_id)
);

CREATE INDEX e2ee_one_time_prekeys_available
    ON e2ee_one_time_prekeys(device_id, key_id)
    WHERE consumed_at IS NULL;

CREATE TABLE e2ee_groups (
    group_id TEXT PRIMARY KEY,
    created_by_account_uid TEXT NOT NULL,
    epoch BIGINT NOT NULL DEFAULT 0,
    last_commit_hash BYTEA,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE e2ee_group_devices (
    group_id TEXT NOT NULL REFERENCES e2ee_groups(group_id),
    device_id UUID NOT NULL REFERENCES e2ee_devices(device_id),
    role TEXT NOT NULL CHECK (role IN ('member', 'admin')),
    joined_epoch BIGINT NOT NULL,
    removed_epoch BIGINT,
    PRIMARY KEY (group_id, device_id)
);

CREATE TABLE e2ee_backup_objects (
    backup_id UUID PRIMARY KEY,
    account_uid TEXT NOT NULL,
    object_storage_key TEXT NOT NULL UNIQUE,
    format_version INTEGER NOT NULL,
    kdf_id TEXT NOT NULL,
    kdf_salt BYTEA NOT NULL,
    encrypted_size BIGINT NOT NULL,
    ciphertext_sha256 BYTEA NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE e2ee_attachment_objects (
    object_id UUID PRIMARY KEY,
    owner_account_uid TEXT NOT NULL,
    object_storage_key TEXT NOT NULL UNIQUE,
    ciphertext_size BIGINT NOT NULL,
    ciphertext_sha256 BYTEA NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ
);
```

Do not add columns for private keys, attachment keys, backup keys, recovery secrets, decrypted message text, plaintext profile values or plaintext previews. Store large ciphertext in private object storage and only metadata in PostgreSQL. Every query must be scoped by authenticated account/device and use parameterized SQL. Add foreign keys/cascading policy only after validating data-retention requirements.

## 10. FCM sender contract

Send **data-only** high-priority Android pushes. Never send an FCM `notification` block: Firebase may auto-display it in the background before app code can sanitize it.

Example permitted data map:

```json
{
  "message": {
    "android": { "priority": "high" },
    "data": {
      "what": "msg",
      "topic": "opaque-tinode-topic",
      "seq": "12345"
    }
  }
}
```

The optional `xfrom` routing identifier is allowed only on event types that require it for existing Tinode synchronization; omit it for ordinary new-message notifications wherever possible. Do not include message text, sender display name, decrypted preview, attachment name, private profile fields, cryptographic material or recovery data. Do not log FCM request bodies or provider responses. Verify foreground, background and terminated behavior with a packet-capture/log review on Android 9+.

## 11. Authorization, retention and observability

- Validate the Tinode account session on every route and bind it to the authenticated account UID.
- Require an active device signature for device, prekey, group membership, backup and attachment operations.
- Revoked/pending devices cannot publish, consume prekeys, download attachments, restore backups or receive future encrypted delivery.
- Apply per-account and per-device rate limits; bound JSON sizes, number of prekeys, attachment sizes, backup sizes and concurrent requests.
- Use unique request IDs and idempotency keys. Never put message bodies, key bytes, recovery material, tokens or raw FCM payloads in logs, analytics or crash reports.
- Log only event type, opaque IDs, status code, server-assigned sequence/epoch, timing and byte counts; restrict log access and retention.
- Audit object-store IAM so only the upload/download service can access ciphertext objects. No public bucket, object listing or broad presigned URL.
- Maintain key rotation, device revocation and group epoch transition audit events without recording key material.

## 12. Required backend acceptance tests

1. A plaintext publish to an E2EE-required topic is rejected.
2. Server storage contains only the opaque envelope; a seeded canary plaintext string is absent from rows, indexes, logs and analytics.
3. Prekey bundles verify against the registered public identity; one-time prekeys are consumed exactly once under concurrent requests.
4. Pending and revoked devices cannot fetch prekeys, publish, fetch encrypted history or receive future delivery.
5. Device approval requires a valid signature from an already trusted active device and cannot be replayed.
6. Group epochs increase monotonically; removed devices cannot fetch future messages, welcomes or key packages.
7. An attachment object store contains only authenticated ciphertext; a plaintext canary is absent from storage and logs.
8. A backup object store contains only client ciphertext and non-secret KDF metadata; no endpoint returns a recovery secret.
9. FCM requests contain no top-level `notification` object and no message/profile/attachment content.
10. Raw request/response payloads are absent from app logs, Tinode server logs, reverse-proxy logs and observability exports.

## 13. Integration blocker

No server repository or deployment source was returned by the connected GitHub repository search for `tinode` or `6pin`; only the Android client and a separate legacy Android repository were discoverable. No production infrastructure was changed. To implement this contract, the backend owner must provide the Tinode server repository (including the deployed version/configuration), database migration project, object-storage service source and FCM worker source. The corresponding work must be reviewed and deployed separately after staging integration tests; this document does not authorize or perform production changes.
