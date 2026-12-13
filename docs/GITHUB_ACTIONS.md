# GitHub Actions Continuous Integration

## Workflow File

- **Path**: `.github/workflows/android-ci.yml`
- **Triggers**: `push` and `pull_request` on `main` / `master`, plus manual `workflow_dispatch`.
- **Execution Ownership**: The repository owner manages GitHub commits, secrets, and remote workflow runs outside AI Studio.

---

## Historical SDK Setup Fix (M8.1 / M8.1.1)

- **Run #1 Failure**: `android-actions/setup-android@v3` without explicit SDK `packages` requested the obsolete `tools` package.
- **Run #2/#3 Failure**: `android-actions/setup-android@v4` splits `packages` by spaces, so a YAML multiline block was parsed as one argument.
- **Current Workflow Configuration**: Uses `android-actions/setup-android@v4` with single-line `packages: 'platform-tools platforms;android-36.1 build-tools;36.0.0'`.

---

## Job Specification (`build-test-lint`)

Runs on `ubuntu-latest`:

1. `actions/checkout@v4`
2. `actions/setup-java@v4` (`temurin` JDK `21`)
3. `android-actions/setup-android@v4` (`packages: 'platform-tools platforms;android-36.1 build-tools;36.0.0'`)
4. **Provision and validate Firebase Android configuration (optional secret)**:
   - Reads `FIREBASE_GOOGLE_SERVICES_JSON_BASE64` strictly from an environment variable (never inside a GitHub Actions `if:` expression and never printed to logs).
   - When set, decodes and validates JSON syntax, `project_id` (`gen-lang-client-0012315062`), `project_number` (`138743188778`), Android `package_name` (`com.aistudio.whataroundme.kmtwqa`), and `mobilesdk_app_id` (`1:138743188778:android:3453c9641a96efc7c22253`) **before** writing `app/google-services.json`, failing immediately on any mismatch.
   - When unset, logs a clear notice that CI is continuing with debug-only configuration and Firebase-backed release verification will be skipped/blocked.
5. `chmod +x ./gradlew` and `gradle/actions/setup-gradle@v4`
6. `./gradlew :app:testDebugUnitTest --stacktrace` (JVM + Robolectric tests)
7. `./gradlew :app:lintDebug --stacktrace` (Android Lint)
8. Generate CI `debug.keystore` if absent, then `./gradlew :app:assembleDebug --stacktrace`
9. `./gradlew :app:compileDebugAndroidTestKotlin --stacktrace`
10. **Verify release Google Services & R8 (when `app/google-services.json` is present)**:
    - Runs `./gradlew :app:processReleaseGoogleServices :app:minifyReleaseWithR8 --stacktrace` when `app/google-services.json` exists; otherwise explicitly logs that Firebase-backed release verification was skipped/blocked.
11. **Cleanup (`if: always()`)**: Removes secret-derived `app/google-services.json` so generated credentials are never persisted or committed.
12. Artifact uploads (`actions/upload-artifact@v4`):
    - `test-results-debug` (`if: always()`)
    - `lint-report-debug` (`if: always()`)
    - `app-debug-apk` (`if: success()`)

---

## Secret & Firebase Rules for GitHub

- Keep `app/google-services.json` untracked in the public GitHub repository; supply it to CI via the `FIREBASE_GOOGLE_SERVICES_JSON_BASE64` Actions secret.
- **Never** commit `google-services.json`, service-account JSON files, `.env` secrets, App Check debug tokens, or production keystores.
- Release APK/AAB signing still requires owner-supplied `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` secrets outside debug CI.
