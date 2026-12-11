# GitHub Actions Continuous Integration

## Workflow File

- **Path**: `.github/workflows/android-ci.yml`
- **Triggers**: `push` and `pull_request` on `main` / `master`, plus manual `workflow_dispatch`.
- **Execution Ownership**: The repository owner handles GitHub commits and pushes manually outside AI Studio. **This workflow has NOT executed automatically from AI Studio**—it runs on GitHub Actions only after the owner exports/downloads this project and manually pushes the files to GitHub.

---

## M8.1 Root Cause & Fix (`Failed to find package 'tools'`)

- **Failure Observed in Repo Run**: The initial workflow used `android-actions/setup-android@v3` without explicit SDK `packages`, causing the SDK manager to request the obsolete legacy `tools` package and fail with `"Failed to find package 'tools'"` before Gradle ran.
- **M8.1 Correction**:
  - Upgraded to `android-actions/setup-android@v4` (which uses `cmdline-tools` rather than deprecated `tools`).
  - Explicitly installed the exact packages required by `app/build.gradle.kts` (`compileSdk { version = release(36) { minorApiLevel = 1 } }`):
    - `platform-tools`
    - `platforms;android-36.1`
    - `build-tools;36.0.0`

---

## Job Specification (`build-test-lint`)

Runs on `ubuntu-latest` with zero required private GitHub Secrets:

1. `actions/checkout@v4`
2. `actions/setup-java@v4` (`temurin` JDK `21`)
3. `android-actions/setup-android@v4` (`platform-tools`, `platforms;android-36.1`, `build-tools;36.0.0`)
4. `chmod +x ./gradlew`
5. `gradle/actions/setup-gradle@v4`
6. `./gradlew :app:testDebugUnitTest --stacktrace` (JVM + Robolectric tests)
7. `./gradlew :app:lintDebug --stacktrace` (Android Lint)
8. `./gradlew :app:assembleDebug --stacktrace` (Debug APK assembly)
9. Artifact uploads (`actions/upload-artifact@v4`):
   - `test-results-debug` (`if: always()` — preserves failure logs)
   - `lint-report-debug` (`if: always()` — preserves lint HTML report)
   - `app-debug-apk` (`if: success()` — uploaded only when tests, lint, and debug assembly all succeed)

---

## Secret & Firebase Considerations for Manual Owner Push

- Ensure `app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml` from the exported AI Studio archive are included when committing to GitHub (`/.gitignore` does **not** ignore them).
- Even in offline/derivative forks lacking `app/google-services.json`, debug CI tasks (`testDebugUnitTest`, `lintDebug`, `assembleDebug`) succeed cleanly with `MissingGoogleServicesStrategy.WARN`, whereas release/bundle builds intentionally fail fast (`MissingGoogleServicesStrategy.ERROR`).
- Release signing secrets (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) are not required for debug CI (`assembleDebug` uses `debug.keystore`).
