# 6PIN offline UI preview

## UI direction

The preview uses an original 6PIN identity built around deep pine green, pale mint surfaces, soft rounded cards, restrained typography, and simple avatar initials. It takes general usability cues from familiar messaging apps without using their names, icons, or assets. A persistent “Preview” label and contextual offline banners distinguish demonstration data from a live account.

The mock is a separate native Java Activity in the existing Android project. It uses Android Views and existing project dependencies. The standard `debug` and `release` variants retain their current application identity, startup routing, dependencies, backend host, TLS default, and Tinode integration code.

## Screens and journeys

The offline preview opens to Chats and has bottom navigation for Chats, People, Calls, and Settings. It also includes individual conversations, message actions, topic details, topic editing, permissions, members, archived and blocked lists, attachments, forwarding, and a simulated call screen.

People retains the existing Find / Group / By ID entry points. The group form includes topic details, a channel toggle, and member selection. Settings retains the established General, Notifications, Security, Help, archive, and login-connection destinations. The account view includes personal profile fields and credential verification. The sign-in path includes login, registration, code verification, password recovery, branding setup, and pre-sign-in server/TLS controls.

The Android prototype source is in `app/src/mock/java/co/tinode/tindroid/MockPreviewActivity.java`. Sample entities and conversations are kept in `MockPreviewData.java`. The separate launcher label and manifest live in `app/src/mock/`.

## Mock behavior and backend boundary

All names, messages, contacts, presence, unread counts, trust badges, permissions, and call history come from local constants in `MockPreviewData`. Sent messages, switch changes, theme choice, and wallpaper selection stay in memory while the preview is open. Buttons show local confirmations or navigate between sample screens.

The mock build uses `MockPreviewApplication`, not `TindroidApp`. Its manifest removes Internet, network-state, camera, microphone, contacts, media, account-manager, phone, and notification permissions. The launcher routes directly to the preview Activity. Firebase auto-init and crash collection are disabled. A build-only placeholder in `app/src/mock/google-services.json` satisfies the project's existing Gradle plugin; it is not a valid runtime service configuration.

No Tinode client, database, authentication endpoint, Firebase service, remote wallpaper catalog, or media/call service is invoked by the preview. The regular application and backend source remain available for later integration after UI approval.

## Backend integration points after approval

| Preview surface | Existing app integration surface |
|---|---|
| Chat list and archive | `ChatsFragment`, `ChatsAdapter`, `ChatsActivity` |
| Messages, replies, edits and forwarding | `MessagesFragment`, `MessagesAdapter`, `MessageActivity`, `ForwardToFragment` |
| Find / Group / By ID | `FindFragment`, `CreateGroupFragment`, `AddByIDFragment`, `StartChatActivity` |
| Conversation details, profile and roles | `TopicInfoFragment`, `TopicGeneralFragment`, `TopicSecurityFragment`, `EditMembersFragment` |
| Account profile and preferences | `AccountInfoFragment`, `AccPersonalFragment`, `AccGeneralFragment`, `AccNotificationsFragment`, `AccSecurityFragment`, `AccHelpFragment` |
| Sign-in, registration and credential flows | `LoginActivity`, `LoginFragment`, `SignUpFragment`, `CredentialsFragment`, `PasswordResetFragment`, `LoginSettingsFragment`, `BrandingFragment` |
| Media and calls | `ImageViewFragment`, `VideoViewFragment`, `FilePreviewFragment`, `CallActivity` |

The preview code intentionally does not add repositories or API adapters. When integrating, replace `MockPreviewData` and the in-memory callbacks with the existing fragments, Tinode models, permissions, and lifecycle behavior. Keep the existing authentication requirement and connection settings in their current locations.

## Build and install

Requirements are JDK 17 and Android SDK Platform 36. Set the SDK variables to the local installation, then build the debuggable mock build type:

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/Android/Sdk
export ANDROID_SDK_ROOT="$ANDROID_HOME"
./gradlew --no-daemon :app:assembleMock
```

The APK is written to `app/build/outputs/apk/mock/app-mock.apk`. It has package ID `co.tinode.tindroidx.preview`, launcher label `6PIN Preview`, minimum Android API 27, target API 36, and is debuggable. Install and launch it with:

```bash
adb install -r app/build/outputs/apk/mock/app-mock.apk
adb shell monkey -p co.tinode.tindroidx.preview 1
```

The standard app build remains `./gradlew :app:assembleDebug`. As in the original project, that variant needs the developer's Firebase `app/google-services.json`; do not substitute the mock placeholder for production credentials. The existing `default_host_name` remains `6pinserver.duckdns.org` and was not changed.

## Verification and screenshot status

`:app:assembleMock` and `:app:assembleDebug` both completed successfully in this workspace. The mock APK's merged manifest was checked: its only remaining `uses-permission` entry is the AndroidX-generated `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. No Internet or device runtime permissions remain. The mock launcher, application ID, and label were also checked from the built APK.

This cloud host is ARM64, has no `/dev/kvm`, and Android's SDK manager did not provide an emulator package for the host. The PNGs in `screenshots/` are therefore deterministic design-reference renders from `ui-reference.html`, not screenshots captured from a running Android device. They show representative layouts and labels from the native preview implementation. Recreate them with `python3 scripts/capture_ui_reference.py` when Chromium and Playwright are available.
