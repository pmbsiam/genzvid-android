# GEN Z VID — Native Kotlin Android

This branch is the native Android rebuild track for package `com.pmbsiam.genzvid`.

## Architecture
- Kotlin + Jetpack Compose UI. No WebView and no Cordova runtime.
- Native Android permission centre. Permissions are requested only when the user starts the matching feature.
- Android Photo Picker and Storage Access Framework for user-selected media/files.
- Existing GEN Z VID website and backend remain separate and unchanged.

## Current native foundation
- Native app shell and navigation covering Home, Explore, Subscriptions, Shorts, Community, Status, Inbox, Friends, calls, Live, Upload, Creator Studio, channel, history, playlists, downloads and Settings.
- Permission centre for camera, microphone, location, notifications, Bluetooth, contacts, calendar, media picker, file picker and NFC settings.
- Debug APK CI workflow: `.github/workflows/native-kotlin.yml`.

## Important
The current commit is the native UI/permission foundation, not a completed backend-connected release. Authentication, feed, upload/storage, chat, calling, group calling, Live/SFU, notifications, creator analytics and settings must be connected to the existing GEN Z VID services and verified feature-by-feature before production release.

Sensitive permissions that are not core to this social app (such as SMS inbox and call-log access) are intentionally excluded. Android system pickers are used instead of broad storage access.
