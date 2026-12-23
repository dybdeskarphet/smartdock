# Smart Dock Fork — Memory

## 1. Environment & Target Setup
- **Repo:** `git@github.com:dybdeskarphet/smartdock.git` (forked from `axel358/smartdock` at `517604a`, v1.15.0).
- **Stack:** Kotlin `1.9.20`, AGP `8.11.2`, Gradle `8.13`, `minSdk 30`, `compileSdk/targetSdk 36`, Shizuku `13.1.5`, `RestrictionBypass 2.2`, AIDL enabled. Deprecated `jcenter()` removed from `settings.gradle`.
- **Dev shell:** `flake.nix` provides `jdk17` + Android SDK (`platform 36`, `build-tools 35.0.0 & 36.0.0`) + NixOS `aapt2` override via `GRADLE_OPTS`.
- **Test stack:** JUnit 4, `androidx.test:core-ktx`, Robolectric `4.16` (pinned to `sdk=35` + `application=android.app.Application` in `app/src/test/resources/robolectric.properties` so tests run cleanly on JDK 17 locally and in CI), MockK, `kotlinx-coroutines-test`.
- **Target device:** Samsung Galaxy Tab S10 FE Wi-Fi (`SM-X520`). Declared in `../android/config/devices/SM-X520.yaml` with Shizuku, `WRITE_SECURE_SETTINGS`, `GET_USAGE_STATS`, `SYSTEM_ALERT_WINDOW`, and `NotificationService`.

## 2. Architecture Notes
- ~7,800 lines across Kotlin/AIDL files; single `:app` module, XML views, flat files in `filesDir` for pinned lists (`pinned.lst`, `dock_pinned.lst`, `desktop.lst`), 1-table SQLite DB (`DBHelper`) for per-app launch modes.
- `services/DockService.kt`: `AccessibilityService` owning dock overlay, app menu, QS/notifications panel, power menu, hot corners, keyboard shortcuts, Shizuku wrappers, and managed broadcasts/coroutines (`serviceJob`/`serviceScope`, `registeredReceivers`, `viewsInitialized`, `safeRemoveView`).
- `services/NotificationService.kt` + `components/NotificationLayout.kt` + `utils/NotificationActionRenderer.kt`: AIDL bridge (`INotificationServiceBridge` / `INotificationCallback`), with Binder callbacks marshaled to `dockHandler` (main looper) and shared safe action rendering.
- `wrappers/`: `ActivityManagerWrapper`, `WifiManagerWrapper`, `BluetoothManagerWrapper` wrapping system binders via `ShizukuBinderWrapper`, isolated and `runCatching`-guarded.
- `App.kt`: Installs a `DefaultUncaughtExceptionHandler` that schedules `DebugActivity` and kills the process (`Process.killProcess` / `exitProcess(2)`).

## 3. Audit Checklist (Baseline `517604a`)
- [x] **DB cursor leaks:** Fixed `DBHelper.getLaunchMode` / `saveLaunchMode` using `Cursor.use{}`.
- [x] **Utils hardening:** Fixed recycled `Bitmap` access in `getCircularBitmap`, space-preserving `restorePreferences`, safe `solve`.
- [x] **NotificationService & BatteryStatsReceiver:** Guarded `activeNotifications` before listener connect; fixed inverted charging state and null-unsafe extras in `BatteryStatsReceiver`.
- [x] **LauncherActivity & Preferences:** Fixed `$app` -> `${app.packageName}` for App Info/Uninstall/Freeze, unregistered `LauncherActivity` receiver & pref listener, fixed `IconPackPreference` package/label deduplication index shift, fixed `NavActionChooserPreference` recycled switch listener.
- [x] **Windowing & tasks:** Fixed `AppUtils.computeLaunchBounds` (valid `fullscreen` bounds + consistent status-bar/dock offsets), null-safe `getRunningTasks` with cached reflection + single launcher lookup, Shizuku-first `AppUtils.resizeTask`.
- [x] **Dock context menu & hot corners:** Replaced localized string dispatch with typed `Action.id` (fixed Snap Left/Right colliding with Move Left/Right and Resize Fullscreen), wired Shizuku into keyboard resize shortcuts, fixed `HotCornersHoverListener` to check hovered `v`, removed leftover debug `Toast`.
- [x] **DockService lifecycle, threading & leaks:** Guarded `onConfigurationChanged`/`onSharedPreferenceChanged` before `viewsInitialized`, posted AIDL notification callbacks to `dockHandler`, tracked/unregistered all receivers, Shizuku listeners, network callback, and guarded `unbindService`, replaced ad-hoc `CoroutineScope` with `serviceScope`, wrapped `WindowManager.removeView` in `safeRemoveView`, hardened Shizuku wrappers.
- [x] **Performance & deduplication:** Added bounded `LruCache` for dominant icon colors in `ColorUtils` (cleared on icon pack change), switched `DockAppAdapter.updateApps` to `DiffUtil`, extracted `NotificationActionRenderer` (fixing missing-icon crash in `NotificationAdapter`), removed deprecated `jcenter()`.

## 4. Decisions & Log
- **2026-12-23:** Set up Nix devShell (`flake.nix`) + JVM/Robolectric/MockK test harness (`app/src/test/`).
- **2026-12-23:** Completed Waves 1–4 audit fixes & targeted refactors across 21 passing JVM/Robolectric tests and verified `assembleDebug`.

## 5. Active TODO & Next Candidates
- [ ] Optional on-device verification on Tab S10 FE (`SM-X520`) via `adb` (consider adding `applicationIdSuffix ".debug"` or backing up prefs before replacing F-Droid build).
- [ ] Future structural refactor (optional): split `DockService.kt` panels (Quick Settings, App Menu, Context Menus) into dedicated controller classes if adding major new features.
- [ ] User-requested features & One UI tweaks (next!).
