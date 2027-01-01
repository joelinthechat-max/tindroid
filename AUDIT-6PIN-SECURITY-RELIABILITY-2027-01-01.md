# 6PIN Security & Reliability Audit
Date: 2027-01-01
Repository: joelinthechat-max/tindroid
Audited branch: 6pin-backend-build
Audited HEAD before this report: 59b4997e669b5d18f7b6ebeda3d2eaf95446c46e
Scope: branch workflow/build configuration and Android source visible in this repository. This is a static review, not a penetration test or a physical-device test.

## Executive summary

The current branch builds a debug APK successfully in GitHub Actions, including the live-server-key workflow. That proves the configured CI build path completed; it does not prove runtime correctness, production release readiness, or end-to-end encryption.

The most important release blockers are local database encryption, the incomplete E2EE architecture, and the privileged workflow path that reads a production Tinode API key. The Android app source is also delivered to the build as a separately downloaded ZIP plus compressed patch overlays, which makes the exact shipped source harder to review and reproduce.

## Findings

### 1. HIGH — Local message/account database is not encrypted at rest
Evidence: app/src/main/java/co/tinode/tindroid/db/BaseDb.java uses SQLiteOpenHelper and a normal base.db database. app/build.gradle does not declare SQLCipher or another encrypted database implementation. The manifest disables Android backup, but that does not encrypt the local database.
Risk: anyone who obtains an unlocked/rooted device or an extracted app data directory may be able to inspect cached messages, account metadata and other persisted content.
Required action: migrate message/account storage to a vetted encrypted database (or encrypt sensitive columns/files with keys protected by Android Keystore); define key rotation, migration and recovery behavior. Add tests that prove plaintext message bodies and attachment metadata are not present in the database files.

### 2. HIGH — Signal Protocol / E2EE is not implemented or demonstrated
Evidence: app/build.gradle dependencies shown on this branch do not include a Signal Protocol implementation. The reviewed source still uses Tinode SDK message and attachment flows; no verified PQXDH/Double Ratchet session lifecycle, device identity, pre-key management, group sender-key design, or encrypted backup implementation was found in the branch-visible code.
Risk: TLS protects transport, not server-side message confidentiality. Do not describe current chats or files as end-to-end encrypted.
Required action: implement and independently review the approved Signal-based design, including 1:1 and group sessions, multi-device, identity verification, attachment key delivery, lost-device revocation and encrypted recovery. Add interoperability and adversarial tests.

### 3. HIGH — Build workflow can obtain a production API key using OIDC/SSM
Evidence: .github/workflows/6pin-live-server-key-build.yml grants id-token: write, assumes the configured AWS role, publishes a new SSM document version and invokes the read-api-key operation. deployment/aws/6pin-deploy-backend-ssm-document.yaml reads /etc/tinode/server.conf and prints a derived Tinode client API key to command output; the workflow then stores it as a GitHub Actions step output (masked in logs).
Risk: compromise of the branch, workflow, GitHub environment, AWS role trust policy, or SSM document could expose a production credential. Masking protects ordinary log display; it is not a substitute for least privilege and does not prevent a compromised workflow from exfiltrating a value.
Required action: confirm the AWS role trust policy is restricted to this repository, exact branch and production environment; require environment approval; restrict SSM permissions to the one intended instance/document; audit CloudTrail and SSM command history; rotate the key if exposure is suspected. Prefer a non-production build credential or a server-side mechanism that does not put a production credential into the Android build. Treat any API key embedded in an APK as extractable.

### 4. HIGH — App source is assembled from an external ZIP and opaque compressed patches
Evidence: .github/workflows/6pin-live-server-key-build.yml downloads the fixed release asset 6PIN-backend-finished.zip, verifies a hard-coded SHA-256, then applies base64-encoded gzip patch files from 6pin-compose-overrides/. The latest media change adds another compressed patch rather than readable source diffs.
Risk: reviewers cannot easily inspect the actual final source from the Git diff alone; build provenance depends on an external release asset and patch application order. This weakens reviewability, reproducibility and incident response.
Required action: move the complete buildable Android source into this repository/branch (or pin a versioned source archive plus publish decoded, readable patch files and a generated final-source diff). Generate an SBOM and provenance attestation; verify patch hashes and source revision in CI.

### 5. MEDIUM — Release signing is conditional and the successful APK is a debug build
Evidence: .github/workflows/6pin-android-release.yml only runs when vars.RELEASE_SIGNING_ENABLED == 'true' and requires release keystore secrets. The latest successful workflow is named “Build 6PIN APK using the live Tinode server key”, and its artifact is a debug APK.
Risk: a successful debug build can be mistaken for a production-ready, update-compatible release. Debug signing is not a substitute for a protected release signing key.
Required action: enable and validate the protected signed-release workflow; verify apksigner output, package ID, version code, Firebase configuration, install/upgrade behavior and artifact checksum before distribution.

### 6. MEDIUM — FCM privacy hardening is only partially proven
Evidence: FBaseMessagingService routes a sanitized subset (what, topic, seq, xfrom) to Tinode.oobNotification and the message/subscription notification branch uses generic text. However the service still retains access to the original unfiltered FCM map for legacy event handling, including fields such as rc and webrtc.
Risk: future changes or less common event paths could accidentally surface message previews or sensitive metadata in notifications/logs.
Required action: enforce an allowlist at the FCM boundary; explicitly validate each supported event type and ensure notification title/body never contain message text, attachment names, tokens or keys. Add tests for all event types, including call and subscription notifications.

### 7. MEDIUM — User-visible runtime behavior is not covered by the current CI evidence
Evidence: the branch contains a small number of JVM/instrumentation tests (for example UtilsStringTest, FcmPayloadSanitizerTest and ChatsActivityTest). The latest GitHub workflows passed, but no evidence was found of automated tests that exercise actual authenticated message send/receive after process restart, media download/playback, account creation, password reset, online/last-seen presence, user discovery or group membership on a live test server.
Risk: CI can be green while the exact problems reported on devices still exist.
Required action: add deterministic integration tests against an isolated Tinode test server and Android UI tests for:
- send/receive text; verify server acknowledgement and persistence after app restart/re-login;
- image/video thumbnails, full-screen playback and download;
- voice note playback, pause, seek, completion and interrupted/invalid media;
- signup, email verification, login, logout, password reset and expired credentials;
- online/offline/last-seen presence across two devices;
- username lookup and group create/add/remove member flows;
- reconnect/offline queue and duplicate-send behavior.

### 8. MEDIUM — Account and contact privacy surface is broad
Evidence: AndroidManifest.xml requests READ_CONTACTS, WRITE_CONTACTS, READ_PROFILE and several account-management/sync permissions. These may be needed by inherited Tinode contact sync, but the reviewed manifest alone does not demonstrate that each permission is still essential to 6PIN.
Risk: unnecessary contact/account access increases privacy impact and store-review burden.
Required action: map each permission to an active user-facing feature, request it only at point of use, and remove unused legacy permissions and contact sync behavior.

### 9. LOW — Network security config only explicitly permits cleartext for emulator host
Evidence: app/src/main/res/xml/network_security_config.xml permits cleartext only for 10.0.2.2; TindroidApp.getDefaultTLS() returns true.
Assessment: positive control in the reviewed configuration. Verify the merged release manifest and runtime endpoint configuration to ensure no other cleartext exception is introduced by a build overlay.

## Positive controls observed

- Main manifest sets android:allowBackup="false".
- Default app connection is configured to use TLS.
- FCM sanitization helper has a unit test proving private message text, rich preview, attachment filename and key fields are excluded from the routing map.
- The Tinode deployment SSM document validates release SHA-256 and commit revision, rejects unsafe archive paths, and has a verify-only operation.
- Release workflow checks Firebase project/package pairing and verifies the signed APK with apksigner when enabled.
- Latest branch CI runs for commit 59b4997e669b5d18f7b6ebeda3d2eaf95446c46e completed successfully for both source packaging and debug APK build.

## Audit limitations / not verified

- No live-server penetration test or independent infrastructure configuration review was performed.
- AWS IAM role trust policy, SSM command permissions, S3 bucket policy, GitHub environment protection and repository branch protection were not independently verified.
- No physical-device test was performed.
- The compressed media patch was verified by CI checksum/application and successful build, but its decoded source diff was not independently reviewed in this static pass.
- No claim is made that signup, password reset, message persistence, presence, user search, group membership, media rendering, downloads or audio playback are now working end-to-end.
- This audit is not a certification or a guarantee that the app has no vulnerabilities.

## Recommended remediation order

1. Reduce production credential exposure in CI and verify AWS/GitHub trust boundaries.
2. Implement encrypted local storage and document the actual security guarantees.
3. Make all build source and patches reviewable/reproducible in the branch.
4. Complete E2EE architecture and implementation before claiming secure messaging.
5. Add live-server integration and Android UI regression coverage for every reported workflow.
6. Enable signed release pipeline and perform physical-device acceptance testing before public distribution.
