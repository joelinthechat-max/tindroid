# 6PIN CI/CD and AWS OIDC deployment

## Current repository facts

- Repository: joelinthechat-max/tindroid.
- Current repository visibility: **public**. It is a fork of the upstream Tinode Android client; it is not currently private.
- Production/release branch used by this automation: **6pin-v1**. GitHub reports that it is protected.
- The default repository branch is master; this setup intentionally does not change the default branch or merge into it.
- The Android client and Tinode SDK are present. The deployment workflow checks out the upstream Tinode server at a pinned commit during CI; the upstream server source is not vendored into 6pin-v1.
- The live Tinode server is installed separately on EC2. Its binary build metadata was inspected and matched to the exact upstream Tinode source revision recorded below.

Do not store credentials, server configuration containing secrets, Firebase production configuration, or Android signing material in this repository. The repository must be made private or migrated to a private canonical repository before confidential operational material is added. Because this repository is a fork, do not change its visibility blindly; first preserve the full history and branches in a private repository and verify all required branches and workflows there.

## Android CI

The workflow at .github/workflows/6pin-android-debug.yml runs on pull requests to 6pin-v1, pushes to 6pin-v1, and manual dispatch.

It performs:
1. Actionlint validation.
2. Java 17 and Android SDK setup.
3. Unit tests and Android lint.
4. Debug APK build.
5. Application ID, APK signature, and SHA-256 verification.
6. Upload of the 6PIN-debug-apk artifact.

The workflow does not call the live 6PIN HTTPS endpoint, start a Tinode connection, or run an emulator against production. Pull-request validation may use a compile-only Firebase placeholder when the repository Actions secret is absent. Push and manual builds from 6pin-v1 require the real GOOGLE_SERVICES_JSON secret; the placeholder must never be used for runtime services. Debug APK signing is not a Play Store/release signing process.

## Backend deployment architecture

The backend workflow builds the exact Tinode server source revision identified in the production binary's embedded Go build metadata. The verified production binary reports module github.com/tinode/chat at v0.25.5, source revision fd8801cdea3f2984008b0cdf38a253060515ce04, Go toolchain go1.26.10, and the postgres build tag. These values are recorded in backend/tinode-source.lock. The deployment workflow runs the source tests and builds the server with the same postgres tag.

- The workflow checks out tinode/chat at the exact pinned source commit into backend/tinode/ and verifies the checked-out revision, module path, and Go directive before building.
- The server is built from the actual executable package at ./server (not the repository root).
- Backend changes pushed to 6pin-v1 trigger tests, a Go build, and an immutable, SHA-256-verified release bundle that also records the upstream Tinode source revision.
- GitHub Actions uploads the bundle to a private S3 deployment bucket using temporary OIDC credentials.
- GitHub Actions invokes only the custom Systems Manager document named 6PIN-DeployBackend on the configured EC2 instance.
- EC2 downloads the exact release bundle through its instance profile, verifies the SHA-256 digest and commit SHA, and invokes the bundled apply script.
- The apply script preserves the existing Tinode configuration and PostgreSQL data, backs up the previous binary, restarts only the tinode systemd service, and restores the previous binary if the service does not become active.
- A manual host rollback script is provided at deployment/aws/rollback-tinode.sh.

**Deployment is not enabled yet; production has not been changed by this setup.** The exact upstream Tinode source is pinned and the release workflow can fetch it reproducibly. The production-PostgreSQL-tag unit tests and matching server build passed in the Vercel engineering environment.

AWS resources verified in the console on 2026-12-19:
- GitHub Actions OIDC provider exists: `token.actions.githubusercontent.com`, audience `sts.amazonaws.com`.
- Dedicated role `6PIN-GitHub-Deploy-Role` was created. Its console-displayed trust policy was inspected and confirms audience `sts.amazonaws.com` and exact subject `repo:joelinthechat-max@342053109/tindroid@1495496715:environment:production`. The role has one attached custom permissions policy.
- SSM command document `6PIN-DeployBackend` was created in `eu-north-1`.
- Private S3 bucket `6pin-tinode-deploy-088891618786-eu-north-1` exists in `eu-north-1`; versioning is Enabled, default encryption is SSE-S3, Block Public Access is On, and no bucket policy is present.
- Systems Manager node details confirm `6PIN-Server` has state `Running`, ping status `Online`, agent version `3.3.4793.0`, and instance profile `6PIN-EC2-SSM-Role`.
- EC2 role `6PIN-EC2-SSM-Role` has two attached permissions policies: AWS-managed `AmazonSSMManagedInstanceCore` and custom inline `6PIN-Tinode-Release-ReadOnly` (scoped to the Tinode release prefix).
- AWS CLI v2 is installed on EC2 at `/home/ubuntu/.local/bin/aws`.

Still pending:
- Verify that the EC2 role's S3 `GetObject` access succeeds against the private release prefix.
- Verify that the EC2 role includes the AWS-managed `AmazonSSMManagedInstanceCore` policy, even though the node currently reports Online.
- Add an S3 lifecycle rule for old release artifacts (recommended; no lifecycle rule has been confirmed).
- Create GitHub environment `production`, restrict it to branch `6pin-v1`, and add the three environment variables documented below.
- Read-only GitHub OIDC preflight passed on run `50493934098`, attempt 2 (OIDC, caller identity, SSM Online, and SSM document checks all succeeded).
- Review and approve a controlled first deployment and rollback test.

The EC2 host also has its existing Tinode configuration at `/etc/tinode/server.conf`; the deployment document checks the current binary, systemd service, and configuration through the guarded helper. The backend workflow is triggered only by backend/deployment changes, so Android-only commits do not restart the production server.

The guarded helper checks the known 6PIN host paths before replacing anything: binary /usr/local/bin/tinode, service tinode, and configuration /etc/tinode/server.conf. It does not edit the Tinode configuration or PostgreSQL.

## OIDC trust relationship

Create the AWS IAM identity provider once per AWS account:

- Provider URL: https://token.actions.githubusercontent.com
- Audience: sts.amazonaws.com

A dedicated role named `6PIN-GitHub-Deploy-Role` has been created in account `088891618786`. Its role ARN is `arn:aws:iam::088891618786:role/6PIN-GitHub-Deploy-Role`. The trust condition must remain restricted to:

- Audience exactly sts.amazonaws.com.
- Subject exactly repo:joelinthechat-max@342053109/tindroid@1495496715:environment:production.

Because this uses an environment subject, configure the GitHub production environment so only the 6pin-v1 branch can deploy. Require reviewer approval where the GitHub plan supports it. Do not broaden the trust to every branch.

The dedicated GitHub role was created with a least-privilege policy scoped to the named deployment document, EC2 instance `i-0d7423e7942a423c8`, and release prefix `6pin/tinode/*`. The repository policy template now includes multipart-upload permissions for larger release archives. Do not grant EC2 administrator, database, or unrestricted SSM shell access.

No long-lived AWS access key is required in GitHub. Create a GitHub environment named `production` and restrict its deployment branches to the exact branch `6pin-v1`. In the repository, open **Settings → Environments → New environment**, enter `production`, save it, then set **Deployment branches and tags** to **Selected branches and tags** with the pattern `6pin-v1`. Add these as **environment variables** (not secrets):

- `AWS_DEPLOY_ROLE_ARN`: `arn:aws:iam::088891618786:role/6PIN-GitHub-Deploy-Role`.
- `AWS_INSTANCE_ID`: `i-0d7423e7942a423c8`.
- `AWS_DEPLOY_BUCKET`: `6pin-tinode-deploy-088891618786-eu-north-1`.
- `AWS_DEPLOY_ENABLED`: leave unset initially. Set to `true` only after the read-only OIDC preflight passes and the first controlled production deployment is approved.

Do not create an AWS access-key secret. GitHub obtains short-lived AWS credentials using OIDC only after the environment and branch restrictions match the role trust policy.

The OIDC preflight workflow is a manual, read-only test. It obtains temporary credentials, calls STS identity lookup, verifies the EC2 instance is Online in Systems Manager, and checks that 6PIN-DeployBackend exists. It sends no SSM command and changes no AWS resource.

## AWS-side prerequisites

Completed in AWS:
1. GitHub OIDC provider and restricted role `6PIN-GitHub-Deploy-Role` — created.
2. SSM command document `6PIN-DeployBackend` — created.
3. Private release bucket — created and verified with versioning Enabled, SSE-S3 default encryption, Block Public Access On, and no bucket policy.
4. EC2 Systems Manager registration — node `6PIN-Server` reports Running and PingStatus Online.
5. EC2 role `6PIN-EC2-SSM-Role` — scoped S3 GetObject policy `6PIN-Tinode-Release-ReadOnly` created.
6. AWS CLI v2 — installed at `/home/ubuntu/.local/bin/aws`.

Still required:
1. Test actual S3 read access for the release prefix from the EC2 role.
2. Optionally add an S3 lifecycle rule to expire old release artifacts after the agreed retention period.
3. Configure the GitHub `production` environment for branch `6pin-v1` and add the three environment variables listed in the OIDC section.
4. Run the manual, read-only OIDC preflight successfully.
5. Review and approve a controlled first deployment, verify HTTPS, and separately test the guarded rollback path.

The backend workflow downloads the exact deployed source from tinode/chat at `fd8801cdea3f2984008b0cdf38a253060515ce04` and checks it against `backend/tinode-source.lock`.

The EC2 instance role needs S3 read access only to `6pin/tinode/*`. Keep the bucket private. Do not put database passwords, SMTP passwords, `server.conf`, or user data in the release archive.

## E2EE and security status found during repository inspection

The separate 6pin-e2ee-security-integration branch is 41 commits ahead of 6pin-v1 and contains additional Android security foundations, unit tests, and backend/API review documents. It must not be treated as already included in 6pin-v1.

The security review on that branch explicitly classifies the app as **not production-ready as an E2EE messenger**. Current open work includes the approved one-to-one session protocol/library and device prekey service, opaque Tinode envelopes and backend relay, durable encrypted protocol-state storage, encrypted local-database migration, attachment and thumbnail encryption integration, group encryption protocol, trusted-device/recovery/revocation flows, backend FCM payload sanitization, and independent security review.

The attachment encryption and Android Keystore wrapper are foundations only. The send gate is not yet connected to a real session provider, and the current send path can still publish legacy Drafty messages. TLS alone does not provide server-blind end-to-end encryption.

Do not merge the 41-commit security branch as a single unreviewed change. Review and integrate the security changes in tested, bounded increments, with backend work coordinated against the documented API contract.

## Safety and deployment rules

- Never deploy from a pull request.
- Production backend deployment is tied to 6pin-v1 and the protected production environment.
- Do not run backend deployment for Android-only commits.
- Never change PostgreSQL schema or data as part of a binary deployment.
- Keep the current Tinode configuration outside the release bundle.
- Verify the immutable artifact digest before applying it.
- Keep a backup of the previously installed Tinode binary and restore it automatically if the service fails to start.
- Run the OIDC preflight before enabling the backend deployment workflow.
- The first backend release must be a controlled maintenance deployment after the server source/version and the preinstalled host prerequisites have been verified.
