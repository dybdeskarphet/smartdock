# Smart Dock Fork — Agent Rules

## Context
- Personal fork of `axel358/smartdock` (`cu.axel.smartdock`), GPL-3.0, Kotlin + Gradle Android app (`minSdk 30`, `compileSdk/targetSdk 36`).
- Primary target device: Samsung Galaxy Tab S10 FE Wi-Fi (`SM-X520`) running One UI with Shizuku, `WRITE_SECURE_SETTINGS`, `GET_USAGE_STATS`, `SYSTEM_ALERT_WINDOW`, and `NotificationService` enabled.
- Always read `.agents/MEMORY.md` at session start to catch up on architecture notes, known issues, decisions, and active TODOs.

## Build & Test Environment
- NixOS host — run Gradle inside the flake devShell:
  ```sh
  nix develop --command ./gradlew testDebugUnitTest
  nix develop --command ./gradlew assembleDebug
  ```
  (Use `nix develop path:.` if `flake.nix` is untracked.)
- `flake.nix` sets `ANDROID_HOME`, `JAVA_HOME` (JDK 17), and `GRADLE_OPTS` (`android.aapt2FromMavenOverride`) so NixOS uses the Nix-packaged `aapt2`. Never hardcode Nix store paths into `gradle.properties`.
- Unit & behavioral tests live in `app/src/test/` using JUnit 4 + Robolectric (`sdk=35`, plain `android.app.Application` via `app/src/test/resources/robolectric.properties` so `App`'s crash-killer handler does not terminate the test JVM) + MockK + `kotlinx-coroutines-test`.
- On-device verification (when the Tab S10 FE is attached via `adb`): install debug APK, check `adb logcat`, and inspect `dumpsys activity activities` / `dumpsys window` / `dumpsys accessibility`.

## Engineering & Testing Rules
- Add or update unit/Robolectric tests for every bug fix or feature where behavior can be exercised on the JVM.
- Prefer small, testable seams (injecting Shizuku wrappers, executors, clocks, or extracting cohesive helpers from `DockService.kt`) rather than sweeping rewrites.
- Never weaken or bypass tests to make them pass; fix the underlying bug or update the test only when the intended behavior explicitly changed.
- Do not run `./gradlew` tests without verifying they pass 100% before committing.

## Atomic Git Workflow
- Keep commits small, single-purpose, and atomic. Commit each logical step before moving to the next.
- Use Conventional Commits (`feat:`, `fix:`, `refactor:`, `test:`, `chore:`, `docs:`) with a concise subject and a brief technical body explaining *why* and *how* when non-trivial.
- Keep `.agents/MEMORY.md` updated whenever architectural decisions, completed fixes, or new TODOs change.
