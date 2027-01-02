# 6PIN Admin API — integration contract

## What is in the repository today

The Tindroid repository contains the Android client and the dashboard frontend. The backend deployment notes identify Tinode as the messaging server and pin the production build to Tinode v0.25.5 at revision `fd8801cdea3f2984008b0cdf38a253060515ce04`. This is a source reference, not a copy of the server or a deployable admin API.

Tinode's public server API documents that only its `root` user may suspend another user's account. It also documents the `sys` topic as the route for user-submitted abuse reports. Those are privileged server operations; the browser must never receive the Tinode root credential or an unrestricted root session.

## Required architecture

1. **Dashboard (Vite/React):** browser UI only. It calls same-origin `/api/admin/*` endpoints. No Tinode root credentials, service-role keys, Gmail refresh tokens, or database credentials may be placed in `VITE_*` variables or shipped JavaScript.
2. **Admin API (server-side):** a separate, narrowly scoped service deployed beside or securely connected to the Tinode server. It owns authentication, sessions, MFA, RBAC, audit records, and the Tinode adapter. The API must never proxy arbitrary Tinode packets.
3. **Admin identity store:** a separate store for the five initial administrator identities and their role/MFA state. Do not repurpose Tinode end-user accounts as dashboard administrator accounts and do not assume Tinode's built-in root user is a human dashboard login.
4. **Tinode adapter:** server-to-server only. Keep the root credential in AWS Systems Manager Parameter Store or Secrets Manager. Expose only reviewed operations (for example, account status changes and permitted report metadata). Never expose message history, private topic content, attachment decryption keys, or E2EE key material.
5. **Support service:** one ticket store for in-app requests and email requests. Gmail for `6pinsupport@gmail.com` must be connected with Google OAuth. Store refresh tokens server-side, encrypt them at rest, and never request the mailbox password.
6. **Availability boundary:** dashboard or admin-service outages must not interrupt normal messaging. Keep admin services isolated from the messaging request path.

## Authentication and session requirements

- Invitation-only; no public administrator registration.
- Exactly five initial roles: Owner, Super Admin, Administrator, Security Admin, Moderator. The Owner may add further administrators later.
- Enforce roles on the server for every endpoint. Hiding a button in React is not authorization.
- Passwords must be stored using a current memory-hard password hash (Argon2id with unique salts and reviewed parameters).
- Require MFA before a session is established: TOTP and WebAuthn/passkeys. Use one-time recovery codes and a separately audited recovery procedure.
- Use opaque server-side sessions in `Secure; HttpOnly; SameSite=Strict` cookies. Apply CSRF protection to state-changing requests, strict origin checks, rate limits, brute-force lockouts, short idle expiry, absolute expiry, and re-authentication for high-risk actions.
- The Owner account is immutable: it cannot be deleted, demoted, or taken over by another administrator. Only the Owner can appoint or remove a Super Admin.
- Revoking an administrator must invalidate all of that administrator's sessions immediately.
- Recovery of dashboard login must never recover or replace a user's E2EE keys.

## Minimum endpoint contract

All endpoints are same-origin under `/api/admin`. Every non-public endpoint requires an authenticated, MFA-verified server session and server-side RBAC.

| Method | Endpoint | Purpose |
| --- | --- | --- |
| GET | `/session` | Return the current administrator session and an in-memory CSRF token; return 401 when unauthenticated. |
| POST | `/auth/sign-in` | Verify invitation status and password; create a short-lived MFA challenge, not a full session. |
| POST | `/auth/totp/verify` | Verify the TOTP challenge and establish a server-side session. |
| POST | `/auth/passkey/options` | Create a short-lived WebAuthn challenge. |
| POST | `/auth/passkey/verify` | Verify the WebAuthn assertion and establish a session. |
| DELETE | `/session` | Revoke the current server-side session. |
| GET | `/overview` | Return aggregate, privacy-safe operational counts only. |
| GET | `/users` | Search minimum necessary account metadata, with pagination and explicit role checks. |
| POST | `/users/:id/status` | Suspend/restore an account after permission and step-up checks. |
| GET | `/support/tickets` | Return tickets visible to the assigned agent or authorised supervisor. |
| POST | `/support/tickets/:id/replies` | Append a reply and send through the ticket's verified channel. |
| GET | `/audit/events` | Return append-only audit events visible to the caller's role. |

The client helper in `src/lib/adminApi.ts` implements the browser-side request boundary and does not store bearer tokens. The endpoints above are a contract; they must not be treated as live until the server-side service exists and passes integration tests.

## Role enforcement

- **Owner:** final ownership, administrator provisioning, Super Admin appointment/removal, system-wide policy approval.
- **Super Admin:** broad operational administration, excluding Owner ownership transfer or takeover.
- **Administrator:** routine account and platform operations explicitly granted by policy.
- **Security Admin:** security events, account/device security actions, incident handling, and dual-control recovery approval.
- **Moderator:** assigned reports and voluntarily submitted evidence only; no private chat access.

Use capability checks, not role-name checks scattered through route handlers. Deny by default. Require two-person approval for MFA recovery and any operation designated as dual-control.

## Audit and privacy

Every login, failed login, MFA challenge, passkey change, session revocation, account status change, report action, ticket assignment, support reply, role change, and settings change must be audited with actor, target, timestamp, outcome, reason, request ID, and approval references. Audit events must be append-only and tamper-evident. Never log passwords, session cookies, MFA codes, private message content, or secret values.

Moderation is based on reports and evidence voluntarily submitted by users. The dashboard is not a facility for browsing encrypted conversations. Analytics must be aggregated and must not expose private conversation content.

## Gmail integration

Connect `6pinsupport@gmail.com` using Google OAuth with the minimum Gmail scopes needed to read support mail and send replies. Link incoming messages to a ticket, deduplicate by provider message ID, detect spoofing and malicious attachments, and preserve the original thread reference. Do not mark the mailbox as connected until OAuth, inbound processing, and an outbound reply have all passed a live test.

## Deployment and acceptance gates

Before production use:

- Deploy the Admin API next to the Tinode backend, or establish a private, authenticated service-to-service path.
- Configure production secrets directly in AWS Systems Manager/Secrets Manager; do not commit them or expose them in Vercel client variables.
- Provision the immutable Owner and the four other administrator invitations out-of-band.
- Complete TOTP and passkey enrolment for all five accounts.
- Test authorization for every role, including negative tests proving moderators cannot read users' private data and no admin role can read E2EE messages or keys.
- Test session revocation, CSRF rejection, origin rejection, rate limits, recovery dual-control, and append-only audit integrity.
- Connect Gmail OAuth and verify inbound and outbound ticket processing.
- Verify that dashboard/API failure does not affect message delivery.

Until those gates pass, this dashboard remains a protected preview and must not be represented as the operational control plane.


## Verified Tinode source audit (2027-01-02)

The production source lock was checked against the upstream repository at the exact pinned revision. The pinned source is available at [tinode/chat@fd8801c](https://github.com/tinode/chat/tree/fd8801cdea3f2984008b0cdf38a253060515ce04).

Findings from that revision:

- The module is `github.com/tinode/chat`, version `v0.25.5`, with Go toolchain `1.26.10`.
- The server exposes the documented client API over WebSocket/long-poll and gRPC. The HTTP API is not a general-purpose admin REST API.
- The documented `root` auth level is available over gRPC; the API documentation describes root's ability to send messages on behalf of users and delete users. Account suspension is guarded by a root-level check in the server.
- The `sys` topic is a user-report intake route. It is not a substitute for a ticketing or case-management database.
- The Android client README explicitly lists end-to-end encryption as not implemented. Transport TLS is not E2EE. Therefore, the dashboard must not claim that existing Tinode message bodies are end-to-end encrypted, and it must not expose message bodies to administrators.

### Implementation decision

Do not add dashboard routes directly to the public Tinode listener and do not give the browser a Tinode root credential. Keep the Admin API as a separate server-side service with its own admin identity/session store. Its Tinode adapter should use the narrowest available protocol operations and enforce a local allow-list; any operation requiring root privilege must be explicitly reviewed, step-up authenticated, audited, and unavailable to Moderator by default.

The pinned source contains gRPC support, so a private gRPC adapter is the preferred integration candidate, subject to confirming the live AWS deployment's gRPC listener, TLS/mTLS configuration, network reachability, and root credential provisioning. Do not infer those deployment settings from the source code.

### Deployment facts still requiring verification

The GitHub repository and source lock do not establish which AWS instance, container, service unit, database adapter, or configuration file is currently running. Before deploying the Admin API or changing Tinode, verify the live instance identity, deployment mechanism, active Tinode binary build info, gRPC listener, database type, backup/restore readiness, and existing SSM/Secrets Manager parameter names. Never print secret values in logs or chat.

### E2EE boundary

This admin integration is not the E2EE implementation. A separate client-and-server E2EE project is required (Signal Protocol sessions, device identity/prekeys, encrypted attachment key delivery, local encrypted storage, and recovery/revocation). Until that work is implemented and independently tested, label 6PIN encryption claims accurately as transport encryption rather than end-to-end encryption.
