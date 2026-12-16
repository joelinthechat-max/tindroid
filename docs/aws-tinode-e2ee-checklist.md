# AWS and Tinode E2EE integration checklist

This checklist describes backend work required for a later authorised phase. No AWS infrastructure, production database, storage, DNS, security group, environment variable, or deployment was changed in the current branch.

## Tinode message relay

- [ ] Add a versioned opaque E2EE envelope content type. The envelope should carry protocol version, sender device identifier, recipient or group context, ratchet/session header, ciphertext, authentication data, and replay metadata.
- [ ] Ensure the relay treats the envelope as opaque bytes. It must not parse, index, preview, redact, transform, or log plaintext content.
- [ ] Preserve Tinode delivery acknowledgements and sequence numbers without using them as cryptographic keys.
- [ ] Define duplicate, replay, missing-sequence, out-of-order, edit, delete, reply, and forward behavior for encrypted envelopes.
- [ ] Define key-change events and delivery semantics for a device identity change.
- [ ] Confirm that server-side moderation, search, previews, analytics, and exports do not require plaintext.

## Device identity and prekeys

- [ ] Add authenticated device registration under a Tinode account.
- [ ] Store one device-specific identity public key per device. Keep the identity private key only on the device or in an approved encrypted backup.
- [ ] Publish signed prekeys and one-time prekeys through an authenticated, rate-limited endpoint.
- [ ] Never accept private keys, readable session state, or recovery secrets from a client request.
- [ ] Add device listing, last-seen metadata, explicit revocation, and revocation propagation.
- [ ] Reject new session setup for revoked devices.
- [ ] Define atomic prekey reservation and replenishment behavior for concurrent senders.
- [ ] Add audit records that contain device identifiers and event types, not keys or message content.

## Attachments and object storage

- [ ] Treat uploaded attachment objects as ciphertext with no server-readable file keys.
- [ ] Use opaque object identifiers rather than URLs containing file keys or tokens.
- [ ] Ensure signed URLs, access logs, CDN logs, analytics, and error reports never contain file keys.
- [ ] Store only ciphertext size, version, digest metadata, and opaque ownership references that are necessary for delivery.
- [ ] Ensure thumbnails and video posters are encrypted separately or included in the authenticated encrypted attachment format.
- [ ] Define authenticated range/chunk download behavior for large files.
- [ ] Ensure object lifecycle, backup, and replication policies preserve ciphertext without creating plaintext copies.

## Groups

- [ ] Select a vetted Sender Keys or MLS design after licensing and maintenance review.
- [ ] Add authenticated group membership epochs and membership-change events.
- [ ] Rotate group sender keys when a member is removed or a device is revoked.
- [ ] Prevent a newly added member from receiving historical epochs unless a user-controlled forward/share action explicitly provides access.
- [ ] Prevent removed members from receiving future epochs.
- [ ] Define offline delivery, device replacement, pending membership changes, and concurrent administration behavior.
- [ ] Protect group attachment keys with the same membership epoch rules.

## FCM

- [ ] Send only a generic wake-up event, opaque topic reference, and non-sensitive routing data.
- [ ] Remove plaintext `content` and rich-content fields such as `rc` from notification payloads.
- [ ] Do not send sender names, message previews, attachment names, attachment URLs, file keys, recovery data, or session data through FCM.
- [ ] Ensure notification provider logs and dead-letter queues do not retain private content.
- [ ] Use an authenticated Tinode fetch after wake-up. Decrypt only on the recipient device.
- [ ] Verify behavior when the app is closed, backgrounded, offline, or force-stopped.

## Encrypted backup and recovery

- [ ] Add an authenticated opaque backup object per user and device set.
- [ ] Encrypt the backup on the client with a fresh random data-encryption key.
- [ ] Protect that key with a user-controlled recovery secret processed through an approved memory-hard KDF with a unique salt and versioned parameters.
- [ ] Never send the readable recovery secret or derived backup key to AWS.
- [ ] Support backup versioning, corruption detection, revocation, deletion, and user-initiated replacement.
- [ ] Keep account password reset separate from E2EE-key recovery.
- [ ] Add trusted-device approval and a fresh device identity on new-phone recovery.
- [ ] Make loss of every device and the recovery secret permanently unrecoverable by the backend.

## Privacy and operations

- [ ] Separate public discovery fields from private profile fields in Tinode policy and storage.
- [ ] Minimize email and phone exposure in search responses.
- [ ] Review server logs, reverse-proxy logs, object-storage logs, crash reports, metrics, backups, and support tooling for plaintext or key leakage.
- [ ] Define retention and deletion rules for ciphertext, device records, revoked keys, and backups.
- [ ] Document which metadata remains visible to the backend, including account IDs, device IDs, topic IDs, timestamps, approximate sizes, delivery state, and IP/network metadata where applicable.
- [ ] Add alerting for abnormal prekey depletion, repeated session failures, device-revocation abuse, and backup brute-force attempts without recording secrets.
- [ ] Obtain independent review of the protocol integration, threat model, and operational controls.

## Acceptance tests for the authorised backend phase

- [ ] Two independent accounts establish sessions and exchange messages.
- [ ] Server operators cannot decrypt message or attachment ciphertext using stored backend data.
- [ ] Tampered, replayed, duplicated, and out-of-order envelopes are rejected or handled according to the protocol contract.
- [ ] Revoked devices cannot receive new sessions or future group epochs.
- [ ] New group members cannot decrypt earlier epochs.
- [ ] FCM payloads and logs contain no plaintext content or keys.
- [ ] Encrypted backup restores on a new device with the recovery secret and fails with a wrong secret or corrupted object.
- [ ] Password reset does not restore old E2EE state.
- [ ] Deletion, backup, replication, and incident-response procedures preserve the server-blind property.
