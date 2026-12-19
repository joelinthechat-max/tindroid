# 6PIN CI/CD and AWS OIDC deployment

## Current repository facts

- Repository: joelinthechat-max/tindroid.
- Current repository visibility: **public**. It is a fork of the upstream Tinode Android client; it is not currently private.
- Production/release branch used by this automation: **6pin-v1**. GitHub reports that it is protected.
- The default repository branch is master; this setup intentionally does not change the default branch or merge into it.
- The Android client and Tinode SDK are present. There is currently no backend/, server/, infra/, or deployment source tree on 6pin-v1.
- The live Tinode server was installed separately on EC2. Its exact deployed source revision and build provenance have not yet been captured in this repository.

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

The workflow does not call the live 6PIN HTTPS endpoint, start a Tinode connection, or run an emulator against production. The generated Firebase placeholder is compile-only and must never be used for runtime services. Debug APK signing is not a Play Store/release signing process.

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

**This is not active on AWS yet.** The exact upstream Tinode source is pinned and the release workflow can fetch it reproducibly. The backend test suite (production PostgreSQL build tag) and a matching release build passed in the Vercel engineering environment. AWS deployment is still inactive: the AWS OIDC provider/role, private S3 bucket, EC2 instance-profile S3 read policy, installed custom SSM document, GitHub production environment variables, and SSM Online status have not been verified. The EC2 host has an active Snap-managed SSM Agent and an instance profile named 6PIN-EC2-SSM-Role. The deployment SSM document expects AWS CLI v2 on the host; it checks PATH and /home/ubuntu/.local/bin/aws. The backend workflow is triggered only by changes under backend/**, so Android-only commits do not restart the production server.

The guarded helper checks the known 6PIN host paths before replacing anything: binary /usr/local/bin/tinode, service tinode, and configuration /etc/tinode/server.conf. It does not edit the Tinode configuration or PostgreSQL.

## OIDC trust relationship

Create the AWS IAM identity provider once per AWS account:

- Provider URL: https://token.actions.githubusercontent.com
- Audience: sts.amazonaws.com

Create a dedicated role for GitHub Actions, for example 6PIN-GitHub-Deploy, using deployment/aws/github-oidc-trust-policy.example.json as the trust-policy template. Replace only the account/instance/bucket placeholders with values from the AWS account. The trust condition requires:

- Audience exactly sts.amazonaws.com.
- Subject exactly repo:joelinthechat-max/tindroid:environment:production.

Because this uses an environment subject, configure the GitHub production environment so only the 6pin-v1 branch can deploy. Require reviewer approval where the GitHub plan supports it. Do not broaden the trust to every branch.

Attach the least-privilege role policy from deployment/aws/github-oidc-role-policy.example.json. Replace the account, instance, and bucket placeholders. The role can upload only the versioned Tinode release prefix and invoke only the named deployment document against the named EC2 instance. It does not receive EC2 administrator permissions, database permissions, or unrestricted SSM shell access.

No long-lived AWS access key is required in GitHub. Configure these as production environment variables, not secrets:

- AWS_DEPLOY_ROLE_ARN: ARN of the dedicated IAM role.
- AWS_INSTANCE_ID: target EC2 instance ID.
- AWS_DEPLOY_BUCKET: name of the private S3 release bucket.

The OIDC preflight workflow is a manual, read-only test. It obtains temporary credentials, calls STS identity lookup, verifies the EC2 instance is Online in Systems Manager, and checks that 6PIN-DeployBackend exists. It sends no SSM command and changes no AWS resource.

## AWS-side prerequisites

Before running the preflight or enabling backend deployment:

1. Create the OIDC provider and restricted IAM role.
2. Configure the GitHub production environment to allow only 6pin-v1.
3. Create a private S3 bucket in eu-north-1, enable Block Public Access and encryption, and apply a lifecycle policy to expire old release bundles.
4. Ensure the EC2 instance has the SSM Agent registered and Online.
5. Attach an instance profile with Systems Manager managed-instance permissions (for example, the AWS-managed AmazonSSMManagedInstanceCore policy) and the scoped S3 GetObject permission in deployment/aws/ec2-instance-deploy-policy.example.json.
6. Install the SSM document from deployment/aws/6pin-deploy-backend-ssm-document.yaml in the same AWS account and region.
7. Ensure AWS CLI v2 is executable by the SSM command user (the document checks PATH and /home/ubuntu/.local/bin/aws).
8. Verify that the current Tinode binary, systemd unit, and configuration paths match the guarded helper.
9. The backend workflow downloads the exact deployed source from tinode/chat at fd8801cdea3f2984008b0cdf38a253060515ce04 and verifies it against backend/tinode-source.lock. Confirm the CI build and tests pass before the first automated release.

The EC2 instance role needs S3 read access only to 6pin/tinode/*. Keep the bucket private. Do not put database passwords, SMTP passwords, server.conf, or user data in the release archive.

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
