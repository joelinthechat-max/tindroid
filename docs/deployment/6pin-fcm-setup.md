# 6PIN Firebase Cloud Messaging (FCM) setup

FCM is part of the 6PIN V1 release checklist. The Android client and the Tinode server require **different** Firebase configuration files.

## Android client configuration

The supplied `google-services.json` belongs to Firebase project `pin-94470` and includes the Android package `co.tinode.tindroidx`, which matches the app's current `applicationId`.

Do not commit this file to the public repository. The Android CI workflow reads it from the repository Actions secret:

- Secret name: `GOOGLE_SERVICES_JSON`
- Value: the complete UTF-8 contents of the supplied Android `google-services.json` file.

Add it in GitHub → repository Settings → Secrets and variables → Actions → New repository secret. Do not paste the JSON or its API key into an issue, pull request, commit, or chat message.

The CI workflow permits a compile-only Firebase placeholder for pull-request validation when the secret is absent. A push or manual build from `6pin-v1` fails closed unless the real secret is present. A placeholder-built APK must never be used to test or release FCM.

## Android registration and permissions

The manifest enables Firebase Installation ID (FID) registration. `FBaseMessagingService` forwards registration changes to the Tinode SDK; the SDK synchronizes the FID with the authenticated account. Registration identifiers are not written to Logcat.

Android 13 and later require runtime notification permission. The existing `MessagesFragment` requests it when a conversation opens and notifications are disabled. FCM delivery and visible notification display must both be tested on a real device or a Play-services-enabled emulator.

## Tinode server credentials — still required

The Android `google-services.json` is **not** a server credential and cannot authorize Tinode to send FCM messages.

Tinode's FCM push adapter requires a Firebase service-account credentials JSON. Create this separately for the same Firebase project using Firebase Console → Project settings → Service accounts. Assign only the permissions required to send Firebase Cloud Messaging messages.

Install the downloaded service-account file on the EC2 server outside the Git repository and outside the Android app, for example at:

```text
/etc/tinode/firebase-admin.json
```

The file must be readable only by root and the Tinode service account (for example, root-owned with a dedicated service group and mode `0640`). Never place it in Git, an Android APK, `google-services.json`, a workflow log, or a chat message.

In `/etc/tinode/server.conf`, enable the Tinode `fcm` push adapter and configure its `project_id` and `credentials_file` path to the server-side file. For 6PIN, the relevant shape is:

```json
{
  "name": "fcm",
  "config": {
    "enabled": true,
    "project_id": "pin-94470",
    "credentials_file": "/etc/tinode/firebase-admin.json",
    "android": {
      "enabled": false
    }
  }
}
```

Keep `android.enabled` false: Tinode documents this as data-only delivery. Do not let the server send an FCM top-level `notification` payload containing message text or previews; Android may display those automatically while the app is backgrounded or terminated, before client-side sanitization runs. Preserve all existing PostgreSQL, SMTP, TLS, and authentication settings. Validate the config before restarting Tinode.

Official references:
- Tinode FCM setup: https://github.com/tinode/chat/blob/master/docs/faq.md
- Firebase Android FCM setup and FID registration: https://firebase.google.com/docs/cloud-messaging/android/get-started
- Firebase Admin SDK service-account setup: https://firebase.google.com/docs/admin/setup

## Acceptance checks before calling FCM complete

1. Build from `6pin-v1` with the real `GOOGLE_SERVICES_JSON` secret; verify the merged manifest contains the FCM service and notification permission.
2. Register two separate 6PIN accounts on two devices and confirm both device FIDs are associated with the correct authenticated accounts.
3. With the recipient app backgrounded, send a message and verify a notification appears when notification permission is granted.
4. Verify tapping the notification opens the correct conversation, and logout removes the device registration.
5. Confirm no Firebase service-account material or registration identifiers appear in Git history, Android artifacts, or application logs.

**Status at the time this file was added:** the Android client config has been supplied and its package name matches. The server-side Firebase service-account credentials have not yet been supplied or installed, and end-to-end delivery has not yet been verified.
