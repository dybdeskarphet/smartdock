# Smart Dock Fork — Memory

## 1. Environment & Target Setup
- **Repo:** `git@github.com:dybdeskarphet/smartdock.git` (forked from `axel358/smartdock` at `517604a`, v1.15.0).
- **Stack:** Kotlin `1.9.20`, AGP `8.11.2`, Gradle `8.13`, `minSdk 30`, `compileSdk/targetSdk 36`, Shizuku `13.1.5`, `RestrictionBypass 2.2`, AIDL enabled. Deprecated `jcenter()` removed from `settings.gradle`.
- **Dev shell:** `flake.nix` provides `jdk17` + Android SDK (`platform 36`, `build-tools 35.0.0 & 36.0.0`) + NixOS `aapt2` override via `GRADLE_OPTS`.
- **Test stack:** JUnit 4, `androidx.test:core-ktx`, Robolectric `4.16` (pinned to `sdk=35` + `application=android.app.Application` in `app/src/test/resources/robolectric.properties` so tests run cleanly on JDK 17 locally and in CI), MockK, `kotlinx-coroutines-test`.
- **Target device:** Samsung Galaxy Tab S10 FE Wi-Fi (`SM-X520`). Declared in `../android/config/devices/SM-X520.yaml` with Shizuku, `WRITE_SECURE_SETTINGS`, `GET_USAGE_STATS`, `SYSTEM_ALERT_WINDOW`, and `NotificationService`.

## 2. Architecture Notes
- Single `:app` module, XML views, 1-table SQLite DB (`DBHelper`) for per-app launch modes.
- `utils/PinnedAppsRepository.kt`: Cached, deduplicating repository backing `pinned.lst`, `dock_pinned.lst`, and `desktop.lst` (`AppUtils` delegates to it).
- `utils/PinnedShortcutsRepository.kt` + `activities/PinShortcutActivity.kt`: Accepts `ACTION_CONFIRM_PIN_SHORTCUT` ("Add to Home screen") requests, stores shortcut metadata + cached fallback icons, and merges live `LauncherApps` pinned shortcuts into both `LauncherActivity` desktop and `DockService` App Menu.
- `utils/BackupManager.kt`: Complete JSON v2 backup/restore covering `SharedPreferences` (including `Set<String>`), pinned lists, `DBHelper` launch modes, and desktop shortcuts (with legacy `.sdp` fallback), plus persistable SAF URI linking and debounced background auto-sync on changes.
- `utils/AppMetadataCache.kt`: Bounded 128-entry `LruCache` for activity/app icons & labels, invalidated per-package or globally on package broadcasts and icon pack changes.
- `services/KeyboardShortcutHandler.kt`: Decoupled, unit-testable router for Alt/Alt+Shift/direct keyboard shortcuts (`Alt+Tab`/`Alt+Shift+Tab`, `Alt+F4`, `Alt+1..9`, `Esc` overlay dismissal, tiling/display moves) delegated from `DockService.onKeyEvent`.
- `services/DockService.kt`: `AccessibilityService` owning dock overlay, app menu, QS/notifications panel, power menu, hot corners, Shizuku wrappers, off-main-thread task polling & async icon pack/avatar loading, compact `36dp..70dp` dock scaling (`computeDockSizeMetrics`), tray scroll-wheel volume adjustment, and managed broadcasts/coroutines (`serviceJob`/`serviceScope`, `registeredReceivers`, `viewsInitialized`, `safeRemoveView`).
- `services/NotificationService.kt` + `components/NotificationLayout.kt` + `utils/NotificationActionRenderer.kt`: AIDL bridge (`INotificationServiceBridge` / `INotificationCallback`), with Binder callbacks marshaled to `dockHandler` (main looper) and shared safe action rendering.
- `wrappers/`: `ActivityManagerWrapper`, `WifiManagerWrapper`, `BluetoothManagerWrapper` wrapping system binders via `ShizukuBinderWrapper`, isolated and `runCatching`-guarded.
- `App.kt`: Installs a `DefaultUncaughtExceptionHandler` that schedules `DebugActivity` and kills the process (`Process.killProcess` / `exitProcess(2)`).

## 3. Audit & Roadmap Checklist (Baseline `517604a`)
- [x] **Wave 1 (DB/Utils/Receivers/Prefs):** Cursor `.use{}` in `DBHelper`, recycled bitmap + space-preserving restore + safe `solve` in `Utils`, guarded `NotificationService`, fixed `BatteryStatsReceiver`, fixed `LauncherActivity` package intents & receiver leak, aligned `IconPackPreference` deduplication, cleared recycled switch listener in `NavActionChooserPreference`.
- [x] **Wave 2 (Windowing/Tasks/Dock Actions):** Consistent `AppUtils.computeLaunchBounds` (including `fullscreen`), null-safe `getRunningTasks` with cached reflection + hoisted launcher lookup, Shizuku-first `resizeTask`, typed `Action.id` fixing Snap Left/Right vs Move Left/Right, fixed `HotCornersHoverListener` for bottom-right corner, removed debug `Toast`.
- [x] **Wave 3 (Lifecycle/Threading/Leaks):** Guarded `onConfigurationChanged`/`onSharedPreferenceChanged` before `viewsInitialized`, posted AIDL notification callbacks to `dockHandler`, tracked/unregistered all receivers, Shizuku listeners, network callback, and guarded `unbindService`, managed `serviceScope`, `safeRemoveView`, hardened Shizuku wrappers.
- [x] **Wave 4 (Perf/Deduplication/Build):** Bounded `LruCache` for dominant icon colors in `ColorUtils`, `DiffUtil` in `DockAppAdapter`, shared `NotificationActionRenderer`, removed `jcenter()`.
- [x] **Wave 5 (Remaining Bugs & Key Extractions):** Fixed QS brightness slider (`max = 255`, `fromUser`, dialog on drag start), fixed QS `lock_landscape` default mismatch, fixed double-scaled `dpToPx(measuredHeight / 2)` context menu offset in `DockService` and `LauncherActivity`, fixed `AppAdapter` 1-char highlight stickiness & empty-query span allocation, avoided per-keystroke disk/IPC in app search + safe adapter cast, read `EXTRA_TITLE` as `CharSequence` + null-guarded `smallIcon`, removed `MainActivity` Shizuku listener leak, fixed `IconPackUtils` `<iconback img="..."/>` parsing, extracted `PinnedAppsRepository` and `KeyboardShortcutHandler`.
- [x] **Wave 6 (UI Polish & Notification UX):** Synced initial notification badge count on `NotificationService` bind, disabled/dimmed `cancel_all_n_btn` when 0 notifications are clearable + added empty state (`no_notifications`), properly hid/cleared non-clearable `X` buttons in `NotificationAdapter`, added `requestLayout()` on `DockAppAdapter` active indicator width changes, clamped centered `tasksGv` width between `nav_panel` and `system_tray`, made App Menu / QS / Power Menu mutually exclusive + improved outside-tap dismiss, clamped context/task popups to display bounds, centered Power Menu + unified 65dp buttons, fixed squished `task_count_badge`, switched `apps_menu` `RecyclerView` to `0dp` weight height.
- [x] **Efficiency & Laptop-Workstation Roadmap (`.agents/ROADMAP.md`, Phases 1–6):**
  - Phase 1: Trimmed `accessibility_service.xml` (`notificationTimeout=100`, dynamic `TYPE_NOTIFICATION_STATE_CHANGED`), zero-animation fast paths when `ANIMATOR_DURATION_SCALE == 0`.
  - Phase 2: `AppMetadataCache` + off-main-thread conflated `updateRunningTasks()` + package cache invalidation.
  - Phase 3: Cached installed apps & circular avatar bitmap, async `IconPackUtils` loading on `Dispatchers.IO`, `DiffUtil` in `AppAdapter` & `NotificationAdapter`.
  - Phase 4: Keyboard-first App Menu `Enter` (launch top match / copy calc result), `Shift+Enter` web search, `Esc` dismisses active overlay.
  - Phase 5: `Alt+Tab` / `Alt+Shift+Tab`, `Alt+F4`, `Alt+1..9` (preserving `Alt+Shift+1..4` display move).
  - Phase 6: Compact `36dp..70dp` dock scaling (`computeDockSizeMetrics`), `TooltipCompat` hover tooltips, middle-click new instance, tray scroll-wheel media volume adjustment.

## 4. Decisions & Log
- **2026-12-23:** Set up Nix devShell (`flake.nix`) + JVM/Robolectric/MockK test harness (`app/src/test/`).
- **2026-12-23:** Completed Waves 1–5 audit fixes & refactors (`assembleDebug` passing, live-verified on Tab S10 FE `SM-X520`).
- **2026-12-23:** Caught and fixed live lockscreen dock disappearance bug (`ACTION_USER_PRESENT` + `dockLayout` sync).
- **2026-12-23:** Completed Wave 6 UI polish & notification UX and Phases 1–6 of the Efficiency & Laptop-Workstation Roadmap (**43/43 tests passing** across 18 suites, installed on Tab S10 FE).
- **2026-12-23:** Added user-requested QoL features: desktop status bar visibility toggle (`hide_status_bar`), Set as default home screen chooser (`RoleManager.ROLE_HOME`), Restart UI / Dock button (`ACTION_RESTART_UI`), pinned home screen shortcuts (`PinShortcutActivity` + `PinnedShortcutsRepository` on desktop & App Menu), and complete JSON v2 backup/restore with debounced SAF auto-sync (**49/49 tests passing** across 20 suites, verified live on Tab S10 FE).
- **2026-12-24:** Fixed `PinShortcutActivity` task-affinity collision (`c777af1`) and completed sequential post-feature hardening pass (10 atomic commits `b251384`..`ea4aeb8`: safe backup link/truncate/validation, pin dialog leak & `accept()` guard, live shortcut preservation & SHA-256 profile-isolated icon keys, `AppMetadataCache` `.mutate()` + `@Volatile currentApp`, compact `36dp–44dp` tray scaling + safe `NotificationLayout` parsing/repositioning, `dock_height` slider commit-on-release, isolated `hideDockRunnable` + forced post-shortcut task refresh, expanded `NotificationAdapter` `DiffUtil`, `restartUI()` cache/job cleanup + `avatarLoadJob` guard, and `Alt+F4` `isAlive()` / search trim / `ACTION_DOWN` right-click fixes; **56/56 tests passing** across 20 suites).

## 5. Active TODO & Next Candidates
- [ ] Optional further decomposition of `DockService.kt` (`QuickSettingsController`, `AppMenuController`, `ContextMenuController`) only as we add features in those areas.
- [ ] User-requested features & One UI tweaks.
