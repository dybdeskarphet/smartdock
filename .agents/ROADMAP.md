# Smart Dock Efficiency & Laptop-Workstation Roadmap

Living roadmap for making this fork fast, low-overhead, and genuinely budget-laptop-friendly on Samsung Galaxy Tab S10 FE (`SM-X520`) without introducing regressions.

## Safety Guardrails (Apply to Every Phase)
1. Preserve existing behavior across work profiles, multi-display, Shizuku + non-Shizuku fallback, and lockscreen recovery.
2. Add or update JVM/Robolectric tests for every behavioral change before committing.
3. Verify `./gradlew testDebugUnitTest assembleDebug` passes 100% before each atomic commit.
4. Reiterate or adjust phases here whenever live testing on the Tab S10 FE reveals better trade-offs.

---

## Phase 1 — Accessibility & Animation Efficiency
- [x] Drop unused `typeWindowStateChanged` from `accessibility_service.xml`, set `notificationTimeout="100"`, and toggle `TYPE_NOTIFICATION_STATE_CHANGED` dynamically via `serviceInfo` only when `custom_toasts` is enabled.
- [x] Add `DeviceUtils.areAnimationsEnabled(context)` (`ANIMATOR_DURATION_SCALE > 0f`) and skip view animations/fades in `DockService.showDock()`, `hideDock()`, and `NotificationLayout` when animations are disabled.
- [x] Unit/Robolectric tests for event-type filtering and zero-animation dock/notification visibility.

## Phase 2 — Metadata Cache & Off-Main-Thread Task Polling
- [x] Create `AppMetadataCache` (bounded `LruCache` for activity/app icons & labels, invalidated on package changes and icon pack updates).
- [x] Move `DockService.updateRunningTasks()` task/PM fetching onto a conflated `Dispatchers.Default` coroutine job so rapid `TYPE_WINDOWS_CHANGED` bursts never block the main thread.
- [x] Unit/coroutine tests for cache hit/invalidation and latest-wins conflation.

## Phase 3 — Instant App Menu & Async Icon Pack
- [x] Cache installed apps list, favorite apps list, and circular user avatar bitmap in memory; listen for `ACTION_PACKAGE_ADDED`/`CHANGED`/`REPLACED`/`REMOVED` to invalidate.
- [x] Load `IconPackUtils` off the main thread (`Dispatchers.IO`) so `DockService.onCreate()` never stalls on large icon packs.
- [x] Switch `AppAdapter` and `NotificationAdapter` to `DiffUtil`.
- [x] Robolectric tests for `AppAdapter`/`NotificationAdapter` diff updates and cache invalidation.

## Phase 4 — Keyboard-First App Launcher (Spotlight / rofi UX)
- [x] In App Menu search, `Enter` launches the top matched app (or copies calculator result); `Shift+Enter` or clicking the bottom row performs web search.
- [x] Pressing `Esc` dismisses the active overlay (`AppMenu`, `QuickSettingsPanel`, or `PowerMenu`).
- [x] Robolectric tests for `Enter`, `Shift+Enter`, calculator `Enter`, and `Esc` dismissal.

## Phase 5 — Laptop Window Management Shortcuts (Shizuku)
- [x] `Alt+Tab` / `Alt+Shift+Tab` to cycle/switch recent running tasks via `moveTaskToFront`.
- [x] `Alt+F4` to close the focused running task via `ActivityManagerWrapper.removeTask`.
- [x] `Alt+1..9` to focus/launch the N-th dock item.
- [x] Unit tests in `KeyboardShortcutHandlerTest` covering all new shortcuts and edge cases.

## Phase 6 — Compact Laptop Taskbar & Mouse/Trackpad Ergonomics
- [ ] Lower `dock_height` minimum from `50dp` to `36dp` in `AdvancedPreferences` and scale dock icon/nav dimensions cleanly when `dock_height < 48dp`.
- [ ] Add hover tooltips (`TooltipCompat`) on dock icons showing app names.
- [ ] Scroll wheel over dock volume/status area adjusts media volume; middle-click on dock icon launches a new instance.
- [ ] Unit tests for compact dock scaling math and pointer/scroll routing.
