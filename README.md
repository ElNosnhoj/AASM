# AAS Manager 0.15

Android prototype for parked testing with the Android Auto Desktop Head Unit. The app module generates separate launchers based on a modified copy of GitMag/AnyAuto (AAS 0.17.2, GPLv3, see LICENSE). Signing and APK packaging code is adapted from Android Auto Maker (AAM). The wrapper module builds the embedded template. No target APK is rewritten or bundled.

Modified by Nosnhoj on 2026-12-22. Distributed under [GPL-3.0-only](LICENSE).

## Try it

1. [Build AASM](#rebuild) and install `app/build/outputs/apk/debug/app-debug.apk` (debug build, Android 10+). Choose an installed app, import a single APK for metadata, or enter a package name. Keep the target installed separately.
2. Review label, icon, unique package and display settings. Generate APK and use Install or Export. Android may ask you to allow installation from the patcher.
3. Start Shizuku and open each launcher on the phone to grant access. Test with the DHU. Android Auto availability depends on the host and installation policy.
4. Select Rebuild on the saved wrapper and build an update to change its icon or settings. The package stays fixed for updates. Clearing patcher storage or uninstalling the patcher loses the signing key. Exported APKs do not back it up.

Direct launch, full screen, portrait stretching on supported devices, and car keyboard are on. New wrappers hide the sidebar. For an existing wrapper, turn off Show navigation bar and install the rebuilt update. The screen-blanking toast is removed. Resolution follows the head unit. Keeping the phone screen on, pointer buttons and auto checks are off. Display blanking can leave the phone unlocked. Close exits the standalone session. Android Auto always opens the assigned app directly. A missing target shows installation guidance. The sidebar only has Keyboard, Close and Hide.

## Rebuild and sync

Install a wrapper built with 0.11 or later once before using Sync from runtime. Opening Rebuild compares the draft against ten preferences (nine in older wrappers) exposed by the installed wrapper through a read-only provider protected by a signature permission. No Shizuku access is required to read settings. Only Sync from runtime copies those preferences into the draft. The icon and title remain unchanged. Cancel discards the draft. Build update saves it to the generated APK. Install the update to make it the new source of defaults.

Open settings > Reset to defaults asks before restoring phone launch, display, controls and session options from the currently installed APK. It does not read newer uninstalled builds or reset permissions.

## Wrapper settings

Rebuild and install the wrapper update to get the new settings screen. The header returns to AAS Manager or opens Help. Try requires a connected Shizuku service and an idle car display. Open target launches the assigned app on the phone. Display, Controls and Session preferences save immediately. Upstream update checks have been removed.

## On AA disconnect

Build and install a wrapper update to enable the option. Select the mode in the editor or the wrapper menu. New profiles default to Minimize app. Existing profiles default to Return to phone. Minimize leaves the task in Recents and shows Home only if the returned task is on top. Close removes the matching task from the virtual display and can interrupt playback or discard unsaved changes.

A session that saw Android Auto projection waits up to 1.8 seconds at teardown for disconnection confirmation. If the signal is missing it releases normally. This is best effort and requires a responsive Shizuku service. Test each mode on DHU, including a switch to Maps and back before disconnecting.

## Status

Cards refresh off the UI thread on resume and after a build. Wrapper and target installation are separate. Car install source reads the installer recorded for the wrapper, matching AnyAuto's Google Play check. It cannot confirm head-unit visibility. The Shizuku indicator reads Android's stored API_V23 permission. It does not test whether the service is running or show one-time grants. No wrapper launch or new permission request is needed to refresh.

## Wrapper actions

Install opens the system chooser with temporary read access to that APK. Only select trusted installers. Allow Shizuku opens the installed wrapper to request its own permission. Start Shizuku first and approve the system prompt yourself. Older wrappers open their settings instead. Tap Allow there or rebuild with 0.5. The original manager package ID is retained for updates and signing key continuity.

## Allow phone screen blanking

Enabled by default. The switch in both the editor and installed wrapper is the inverse of the legacy keep_phone_on setting. Disable it to keep the display lit. With a separate display group Android may sleep normally. With a shared group the panel can go dark while the phone stays unlocked. Using the phone keyboard or detecting flicker can prevent blanking.

## Full-screen recovery

Version 0.3 discards old layout bounds on surface destruction or recognized replacement and uses newer wide visible bounds to recover from a stale dashboard card. Rebuild and install the wrapper update with Full screen in the car enabled. On DHU switch from full view to dashboard and back, checking width and touch alignment. The AnyAuto log tag includes visible area, stable area and content dimensions.

## Phone launch

In Session, On phone launch selects Open wrapper settings (default), Open target app, or Open in Try mode. The choice applies on the next launch from the phone icon. Try requires an available display and Shizuku. AAS Manager > Open settings always opens settings. Android Auto always launches the target directly. Rebuild and install once with 0.13 for phone launch sync and reset. Older saved profiles retain their previous launch selection.

## Rebuild

Use JDK 17, Android SDK 36 and gradlew.bat :app:assembleDebug. Verify the template mipmap/ic_launcher path against ICON_PATH in Builder.kt if changing resources or Android build tools. The output is app/build/outputs/apk/debug/app-debug.apk.

## Smoke test

Import an APK, generate and install its launcher. Choose an installed app and generate a second launcher. Confirm both appear with distinct packages, then open the second target from its launcher. Edit the first and confirm Android accepts the update in place. On DHU verify direct launch, sidebar hit targets, Hide and restore, keyboard input and Close. Verify phone blanking independently for each device.
