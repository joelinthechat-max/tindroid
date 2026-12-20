# 6PIN feature and settings preservation checklist

## Production app preservation

The redesign preview is isolated in the `mock` build type. The regular application remains on its existing Activities, Fragments, Tinode SDK, backend settings, and account startup path.

- [x] Original production application ID remains `co.tinode.tindroidx`.
- [x] Native Android project structure, Java language, Android Views, modules, and Gradle dependencies remain in use.
- [x] Existing `debug` and `release` build types and launcher behavior remain unchanged.
- [x] Existing login, registration, credential verification, password recovery, connection settings, server/TLS settings, and branding routes remain in production source.
- [x] Existing account preferences and their destinations remain in production source: general, notifications, security, help, profile, blocked users, archive, and topic settings.
- [x] Existing backend host and Tinode/authentication integration were not edited.
- [x] No production screen or backend feature was removed or replaced by the preview.
- [x] No network or device permission is present in the mock APK; its package ID is separate from the production app.

## Existing feature coverage in the preview

“Sample UI” means the preview offers a local screen or route. It does not imply that the operation connects to an account or executes a production action.

| Existing product area | Production source | Offline preview representation |
|---|---|---|
| One-to-one, group and channel conversations | Unchanged | Sample chat list, conversation and group/channel details; message input is local only |
| Message states, replies, edits, forwarding and attachments | Unchanged | Local labels and sample action routes; no server delivery, file upload, or voice recording |
| Find, contact discovery, invites and By ID | Unchanged | People list plus Find, Group and By ID screens; sample entries only |
| Group members, topic details, permissions and security | Unchanged | Local member/detail/permission views; no membership or permission mutation on a server |
| Calls and call history | Unchanged | Sample call history and call preview; no microphone, camera, signaling, or audio/video session |
| Archive, pin, mute, blocked list and notifications | Unchanged | Local sample entries and simulated controls; no persistent account changes |
| Themes, wallpaper, Send on Enter, incognito, read receipts and typing notifications | Unchanged | Preview controls use local UI state; they do not change production preferences |
| Authentication and credential requirements | Unchanged | Login, registration, verification and recovery screens are navigation demos; credentials are not submitted or saved |
| Profile and credential verification | Unchanged | Sample profile and confirmation views; no credential or profile update occurs |

## Review before backend integration

- [ ] Review the prototype screens and navigation with the product owner.
- [ ] Confirm final visual styling and screen behavior before applying it to the production Activities and Fragments.
- [ ] Map approved mock UI components to existing app fragments and Tinode models, as listed in `6PIN_UI_REDESIGN.md`.
- [ ] Restore real lifecycle, validation, permissions, offline handling, and error states from the production implementation during integration.
- [ ] Validate the integrated interface with a developer Firebase configuration and approved test account only after integration is authorized.
