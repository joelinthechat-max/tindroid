# 6PIN AWS backend preflight

The workflow `.github/workflows/6pin-aws-backend-preflight.yml` is an **on-demand, read-only deployment discovery check**. It does not deploy, restart, modify, or reconfigure Tinode.

## Required GitHub Actions configuration

The workflow targets the GitHub Actions environment named `6pin-backend-build`. It accepts each value from either an Actions **variable** or an Actions **secret** (the secret is used when the matching variable is not set):

- `AWS_DEPLOY_ROLE_ARN`: IAM role ARN trusted for GitHub Actions OIDC. This is an identifier, not an AWS access key.
- `AWS_INSTANCE_ID`: EC2 instance ID for the 6PIN/Tinode host.

The values must be available to the `6pin-backend-build` environment or at repository scope. Do not create new credentials if the existing values are already configured as Actions secrets. The workflow never prints either value.

The workflow is fixed to AWS region `eu-north-1`, matching the recorded 6PIN deployment region. If the live host is elsewhere, change the workflow only after confirming the actual region.

## IAM permissions required

The assumed role needs only the following read/discovery permissions for this workflow:

- `sts:GetCallerIdentity`
- `ssm:DescribeInstanceInformation`
- `ssm:SendCommand` restricted to the target instance and `AWS-RunShellScript` document
- `ssm:GetCommandInvocation`
- `ssm:ListCommands` if required by the SSM waiter

The instance must be registered as an SSM managed node and have an appropriate instance profile and SSM Agent connectivity. Do not broaden the role to `ssm:*` or `ec2:*`.

## Run

1. Open GitHub Actions in the `joelinthechat-max/tindroid` repository.
2. Select **6PIN AWS backend preflight (read-only)**.
3. Select branch `6pin-backend-build`.
4. Choose **Run workflow**.

If the workflow fails, inspect the failed step. Do not paste AWS credentials, secret values, or unredacted environment dumps into chat.

## What the result tells us

- Whether GitHub OIDC can assume the configured role.
- Whether the selected EC2 instance is visible to Systems Manager and online.
- Whether Tinode appears as a systemd service, process, or Docker container, and basic OS metadata.

This is discovery only. It does not reveal or print Tinode configuration, database credentials, root credentials, SSM parameter values, user data, or message contents. It does not establish the active Tinode config or gRPC listener; those require a later, narrowly scoped inspection once the host and process layout are known.

## Safety boundary

No deployment is performed by this workflow. Do not add automatic deployment triggers. Any later deploy workflow must use a reviewed artifact, a maintenance-safe rollout, health checks, backups, and a tested rollback path. The messaging service must remain independent of the Admin API.
