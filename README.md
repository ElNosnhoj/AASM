# AAS Manager 0.30 experimental

Android prototype for parked testing with the Android Auto Desktop Head Unit. The app module generates separate launchers based on a modified copy of GitMag/AnyAuto (AAS 0.17.2, GPLv3, see LICENSE). Signing and APK packaging code is adapted from Android Auto Maker (AAM). The wrapper module builds the embedded template. Standalone mode leaves the target installed separately. Integrated mode is an experimental build option for imported APKs.

Modified by Nosnhoj on 2026-12-23. Distributed under [GPL-3.0-only](LICENSE).

## Changes in 0.30

Integrated wrappers now isolate AndroidX Collection to avoid collisions with optimized target libraries. When the target contains the Morphe branding ID, the merged app resource package follows the wrapper ID so Android can resolve the icon by name. Direct Touch keeps the per-wrapper names introduced in 0.29. Rebuild and install an updated wrapper to apply these changes.

## Try it

1. [Build AASM](#rebuild) and install `app/build/outputs/apk/debug/app-debug.apk` (debug build, Android 10+). Choose an installed app, import a single APK, or enter a package name. Standalone is the default and needs the original app installed. See Integrated mode below for the single-APK experiment.
2. Review label, icon, unique package and display settings. Generate APK and use Install or Export. Android may ask you to allow installation from the patcher.
3. Start Shizuku and open each launcher on the phone to grant access. Test with the DHU. Android Auto availability depends on the host and installation policy.
4. Select Rebuild on the saved wrapper and build an update to change its icon or settings. The package stays fixed for updates. Clearing patcher storage or uninstalling the patcher loses the signing key. Exported APKs do not back it up.

Direct launch, full screen, portrait stretching on supported devices, and car keyboard are on. New wrappers enable AAS overlays and the sidebar, with the sidebar initially collapsed. Build and Rebuild control these defaults, sidebar side and floating button location. Install a 0.27 wrapper to sync these settings. In an updated wrapper, turn off Show sidebar to collapse it. The screen-blanking toast is removed. Resolution follows the head unit. Keeping the phone screen on, pointer buttons and auto checks are off. Display blanking can leave the phone unlocked. Close exits the standalone session. Android Auto always opens the assigned app directly. A missing target shows installation guidance. The sidebar only has Keyboard, Close and Hide.

### Direct Touch and Legacy

Starting with 0.29, each Direct Touch wrapper gets a service name derived from its wrapper package ID. Rebuild and install existing wrappers once to use distinct names. Subsequent updates keep that identity. Legacy is unchanged.

Direct Touch is on by default for new standalone and integrated wrappers and profiles without a saved input choice. Rebuilds keep an explicit selection. For incompatible hosts, turn off **Direct Touch**, rebuild and install the update to use Legacy. Builds without the optional SDK automatically use Legacy. Installed wrappers keep their current mode until updated.

Direct uses a hosted SurfaceView and forwards the original pointer actions and positions to the virtual display. It uses the available surface, has no template action strip and places the optional sidebar opener at top right by default. Tap duration, scroll release and template pointer controls only apply in template mode. Enable Touch timing diagnostics for the AAS.Input log. Direct measures from the view callback to injection submission, excluding host input and rendering time.

The experimental variants depend on an unofficial SDK and may be unavailable on some hosts. The archive is excluded from Git. Local builds without it still produce both template modes. To include Direct, supply an authorized copy of [Fermata's aauto.aar](https://github.com/AndreyPavlenko/Fermata/tree/master/fermata/lib/auto) at `local-sdk/aauto.aar` before building. Tested SHA-256 `99337c3b591ac9670c12b508da38886aedba61dd494f39f5f166f02580ec584b`. Review third-party licensing before redistribution.

### Runtime controls in 0.23

Rebuild and update each installed launcher once. In Open settings, these options apply without rebuilding again.

- **Display → Force full surface** ignores stale dashboard bounds, using the full surface supplied by the host. It overrides Full screen in the car. A true split view may crop content. An expanded sidebar still reserves its own width.
- **Controls → Enable AAS overlays** defaults to on. Turn it off to remove the sidebar, floating opener, Back action and pointer controls together. Android Auto owns its system UI. This experimental layout uses an empty action strip via an internal Car App 1.7.0 constructor. If the host rejects it, turn overlays back on from the phone and reopen the car session.
- **Controls → Touch timing diagnostics** defaults to off. In a parked DHU session, use `adb logcat -s AAS.Input:I` to see queue, preparation, Binder and injection submission times for tap and drag starts. These times exclude recognition before the Android Auto callback and rendering after submission. Reset to defaults restores overlays and disables force mode and logging.

### Sidebar and touch timing

Rebuild and install each wrapper once, then use Open settings → Controls. Disable Enable sidebar to remove both the bar and its opener. With the sidebar enabled, Hide collapses it and restores the opener. Automatic uses the Android Auto action strip. The four manual locations draw the button inside the available full-width car surface. Android Auto requires an action in its strip, so Back can appear when the opener is absent and pointer buttons are off.

Tap duration sets the simulated press length (40 ms by default). Scroll release delay sets the wait after the last scroll movement (150 ms by default). Try 16 ms and 80 ms while parked. Increase the respective value if taps are missed or a swipe breaks into separate gestures. Runtime-only controls persist across in-place updates. Reset to defaults restores Automatic, enables the sidebar feature and restores both timing defaults. The installed profile determines initial expansion and side.

## Integrated mode (experimental)

For local testing with a trusted APK you are authorized to modify, choose **Import APK**, turn on **Integrated mode**, review the separate package ID and choose **Generate APK**. Install the generated APK. Open its settings and use **Open target** to check the embedded activity before testing on a parked DHU. Leave the toggle off to create a normal standalone launcher.

**Shared access:** the target and AAS run under the same Android UID. Authorizing the combined app in Shizuku gives the included code the same access. Use only trusted code. No Shizuku grant is needed to test Open target. The integrated APK has a new signature and separate private data. It does not inherit the original app's sign-in, updates, or store identity. AASM retains an extra private copy of the input APK for rebuilding. Do not distribute merged APKs without permission.

The integrated module uses resource package 0x80 and its own file prefix. The target keeps its Application, original DEX files and native libraries. An AAS provider initializes settings. The new launcher opens the original activity by its explicit component inside the same package. Duplicate library classes, package-specific providers, signature checks, split APKs and device-specific native libraries can prevent correct operation. A successful build does not verify all features or Android Auto compatibility.

For a small original test APK, run tests/fixture/build.ps1 with ANDROID_HOME set. Import tests/fixture/build/Probe.apk and use Integrated mode. Verify that Open target displays the probe, Car API 8, Car icon OK and Observer OK without installing Probe.apk separately. Version 0.18 restores the car library version resources required by the Android Auto handshake. Version 0.19 isolates the integrated template’s IconCompat class so a trimmed copy in the target cannot take precedence. Version 0.20 also isolates DefaultLifecycleObserver to prevent incompatible target libraries from disrupting Android Auto session callbacks. Rebuild and install integrated APKs generated with earlier versions. Run python tests/verify_integrated.py INPUT.apk OUTPUT.apk to check archive integrity and original code and resources.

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

## Remove a saved wrapper

The trash button appears at the top right of an uninstalled wrapper. Confirm removal to delete its generated APK, saved settings and any private Integrated mode input. AASM keeps signing keys and does not delete exported APKs or uninstall apps.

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
