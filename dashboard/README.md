# 6PIN Control Centre

A dedicated, responsive administration interface for the 6PIN platform.

## Run locally

```bash
npm install
npm run dev
```

## Build

```bash
npm run build
```

## Release boundary

This repository folder contains the dashboard interface and interaction prototype. It does not contain administrator credentials, backend secrets, encryption keys, or production account data.

Before real administrator use, connect the screens to the approved 6PIN administrative services and implement server-enforced authentication and permissions. The five initial administrator accounts, TOTP/passkey enrolment, owner + Security Admin recovery approval, support ticket routing, and Gmail OAuth synchronisation are requirements for that secure integration; the interface does not simulate those security controls as if they were live.

The support inbox currently uses clearly labelled sample conversations. Email synchronisation with 6pinsupport@gmail.com requires a separately authorised Gmail OAuth connection.

## Current integration status

The dashboard is a frontend preview. It does not authenticate administrators, read production member records, send support replies, or change Tinode accounts. The sample inbox and sample member rows are illustrative only.

The official support address is **6pinsupport@gmail.com**. Gmail access must be connected using Google OAuth; never use or store the mailbox password.

See [ADMIN_API_INTEGRATION.md](./ADMIN_API_INTEGRATION.md) for the server-side architecture and API contract required before this dashboard can be used operationally.
