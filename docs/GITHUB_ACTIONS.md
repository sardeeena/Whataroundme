# GitHub Actions Continuous Integration

## Workflow File

- **Path**: `.github/workflows/android-ci.yml`
- **Triggers**: `push` and `pull_request` on `main` / `master`, plus manual `workflow_dispatch`.
- **Execution Ownership**: The repository owner handles GitHub commits and pushes manually outside AI Studio. **This workflow has NOT executed automatically from AI Studio**—it will run on GitHub Actions only after the owner exports/downloads this project and pushes the files to GitHub.

---

## Job Specification (`build-test-lint`)

Runs on `ubuntu-latest` with zero required private GitHub Secrets:

1. `actions/checkout@v4`
2. `actions/setup-java@v4` (`temurin` JDK `21`)
3. `android-actions/setup-android@v3`
4. `chmod +x ./gradlew`
5. `gradle/actions/setup-gradle@v4`
6. `./gradlew :app:testDebugUnitTest --stacktrace` (JVM + Robolectric tests)
7. `./gradlew :app:lintDebug --stacktrace` (Android Lint)
8. `./gradlew :app:assembleDebug --stacktrace` (Debug APK assembly)
9. Uploads artifacts (`test-results-debug`, `lint-report-debug`, `app-debug-apk`) via `actions/upload-artifact@v4`.

---

## Why No Secrets Are Needed for CI

- `app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml` are tracked configuration files (no private keys or Gemini API keys).
- `app/build.gradle.kts` configures `googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }` and `gradle.properties` sets `googleServices.missing.passthrough=true`.
- `debug` builds sign with `debug.keystore` (auto-provisioned/standard debug config); release signing (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) is not invoked by `assembleDebug`.
