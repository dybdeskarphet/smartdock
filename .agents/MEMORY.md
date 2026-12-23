# Smart Dock Fork — Memory

## 1. Environment & Target Setup
- **Repo:** `git@github.com:dybdeskarphet/smartdock.git` (forked from `axel358/smartdock` at `517604a`, v1.15.0).
- **Stack:** Kotlin `1.9.20`, AGP `8.11.2`, Gradle `8.13`, `minSdk 30`, `compileSdk/targetSdk 36`, Shizuku `13.1.5`, `RestrictionBypass 2.2`, AIDL enabled.
- **Dev shell:** `flake.nix` provides `jdk17` + Android SDK (`platform 36`, `build-tools 35.0.0 & 36.0.0`) + NixOS `aapt2` override via `GRADLE_OPTS`.
- **Test stack:** JUnit 4, `androidx.test:core-ktx`, Robolectric `4.16` (pinned to `sdk=35` + `application=android.app.Application` in `app/src/test/resources/robolectric.properties` so tests run cleanly on JDK 17 locally and in CI), MockK, `kotlinx-coroutines-test`.
- **Target device:** Samsung Galaxy Tab S10 FE Wi-Fi (`SM-X520`). Declared in `../android/config/devices/SM-X520.yaml` with Shizuku, `WRITE_SECURE_SETTINGS`, `GET_USAGE_STATS`, `SYSTEM_ALERT_WINDOW`, and `NotificationService`.

## 2. Architecture Notes
- ~7,700 lines across 65 Kotlin/AIDL files; single `:app` module, XML views, flat files in `filesDir` for pinned lists (`pinned.lst`, `dock_pinned.lst`, `desktop.lst`), 1-table SQLite DB (`DBHelper`) for per-app launch modes.
- `services/DockService.kt` (~2,587 lines): `AccessibilityService` owning dock overlay, app menu, QS/notifications panel, power menu, hot corners, keyboard shortcuts, Shizuku wrappers, and broadcasts.
- `services/NotificationService.kt` + `components/NotificationLayout.kt`: AIDL bridge (`INotificationServiceBridge` / `INotificationCallback`).
- `wrappers/`: `ActivityManagerWrapper`, `WifiManagerWrapper`, `BluetoothManagerWrapper` wrapping system binders via `ShizukuBinderWrapper`.
- `App.kt`: Installs a `DefaultUncaughtExceptionHandler` that schedules `DebugActivity` and kills the process (`Process.killProcess` / `exitProcess(2)`).

## 3. Known Bugs & Rough Edges (Audit from upstream `517604a`)
- [ ] **Dock context menu snap left/right collision:** `DockService.kt` matches localized strings (`R.string.left`/`right`) to `AppUtils.moveApp(...)`, shadowing snap-left/snap-right.
- [ ] **Dock context menu resize → Fullscreen:** Passes `AppUtils.makeLaunchBounds(..., "fullscreen", ...)` which returns `Rect(0, 0, 0, 0)`.
- [ ] **Keyboard resize shortcuts ignore Shizuku:** `Alt+F3` / `Alt+Arrows` call `AppUtils.resizeTask(...)` (`runAsRoot("am task resize ...")`) instead of `activityManagerWrapper?.resizeTask(...)`.
- [ ] **Binder-thread UI mutations:** `INotificationCallback.Stub()` in `DockService.kt` calls UI/WindowManager methods directly without posting to the main looper.
- [ ] **Lifecycle & leaks in `DockService.kt`:**
  - `onConfigurationChanged` can fire before `onServiceConnected` initializes `context`/views.
  - Anonymous `BroadcastReceiver`s registered in `onServiceConnected` are never unregistered in `onDestroy`.
  - Unmanaged `CoroutineScope(...)` launches aren't cancelled on destroy; `unbindService` isn't guarded.
- [ ] **Hot corners bug:** `HotCornersHoverListener` always checks `topRightCorner!!.isHovered`, even for `bottomRightCorner`.
- [ ] **Desktop context menu interpolation bug:** `LauncherActivity.kt` interpolates `$app` (label) instead of `${app.packageName}` for app info, uninstall, and freeze.
- [ ] **Misc:**
  - `Utils.getCircularBitmap` reads `bitmap.width` after `bitmap.recycle()`.
  - `DBHelper.getLaunchMode` leaks cursor when no row matches.
  - `AppUtils.getRunningTasks` calls `getCurrentLauncher` per task inside the loop and uses `!!` on `baseActivity`/`topActivity`.
  - Leftover debug `Toast` showing `ignoredApps.toString()` in `DockService.kt`.
  - `makeLaunchBounds` has inconsistent `dockHeight`/`statusBarHeight` offsets across modes.
  - `DockAppAdapter` / `AppAdapter` / `NotificationAdapter` use `notifyDataSetChanged()` instead of `DiffUtil`.
  - `settings.gradle` still references deprecated `jcenter()`.

## 4. Decisions & Log
- **2026-12-23:** Set up Nix devShell (`flake.nix`) + JVM/Robolectric/MockK test harness (`app/src/test/`) for headless behavioral verification, paired with direct `adb` testing on Tab S10 FE when One UI / Shizuku verification is needed.

## 5. Active TODO
- [x] Verify initial Nix devShell + `./gradlew testDebugUnitTest assembleDebug` and commit setup atomically (5/5 Robolectric tests passed; `CloseGuard` also confirmed the `DBHelper.getLaunchMode` cursor leak on missing rows).
- [ ] Pick first bug fixes / features with user.
