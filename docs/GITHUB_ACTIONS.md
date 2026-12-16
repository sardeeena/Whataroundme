# GitHub Actions CI & Release Workflows

## Workflow Files

- **Continuous Integration**: `.github/workflows/android-ci.yml` (`push` & `pull_request` on `main`/`master`, plus `workflow_dispatch`).
- **Manual Signed Release**: `.github/workflows/android-release.yml` (`workflow_dispatch` with `artifact_format`: `aab_and_apk`, `aab`, or `apk`).
- **Execution Ownership**: The repository owner manages GitHub commits, repository secrets, branch protection, and remote workflow runs outside AI Studio.

---

## Security Hardening (M8.5)

- **Least-Privilege `GITHUB_TOKEN`**: Both workflows explicitly set `permissions: contents: read` at both workflow and job levels.
- **Full Commit-SHA Action Pinning**: Third-party and official actions (`actions/checkout`, `actions/setup-java`, `android-actions/setup-android`, `gradle/actions/setup-gradle`, `actions/upload-artifact`) are pinned to immutable 40-character commit SHAs instead of floating tags. Keep SHAs reviewed/updated periodically when maintaining the repository.
- **Automated OSV Dependency Vulnerability Scan**: `android-ci.yml` resolves `:app:dependencies --configuration releaseRuntimeClasspath` and queries `https://api.osv.dev/v1/querybatch`, failing the build if known Maven CVEs are reported and uploading `dependency-security-audit` (`release-dependencies.txt` + `osv-report.json`). If the OSV endpoint is unreachable due to transient network outage, the step records `skipped_network` with a workflow warning without hiding build logs.
- **No Secret Leakage**: Secret values (`FIREBASE_GOOGLE_SERVICES_JSON_BASE64`, `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`) are passed only via `env:`, decoded with `set +x`, validated without echoing contents, and cleaned up in `if: always()` steps.

---

## Historical SDK Setup Fix (M8.1 / M8.1.1)

- **Run #1 Failure**: `android-actions/setup-android@v3` without explicit SDK `packages` requested the obsolete `tools` package.
- **Run #2/#3 Failure**: `android-actions/setup-android@v4` splits `packages` by spaces, so a YAML multiline block was parsed as one argument.
- **Current Configuration**: Uses `android-actions/setup-android` (`v4.0.4` SHA) with single-line `packages: 'platform-tools platforms;android-36.1 build-tools;36.0.0'`.

---

## CI Job Specification (`.github/workflows/android-ci.yml`)

Runs on `ubuntu-latest`:
1. Checkout, JDK 21 (`temurin`), and Android SDK setup (SHA-pinned).
2. Optional `FIREBASE_GOOGLE_SERVICES_JSON_BASE64` validation (`project_id = gen-lang-client-0012315062`, `project_number = 138743188778`, `package_name = com.aistudio.whataroundme.kmtwqa`, `mobilesdk_app_id = 1:138743188778:android:3453c9641a96efc7c22253`); debug CI proceeds cleanly with a notice if unset.
3. `./gradlew :app:testDebugUnitTest --stacktrace`, `:app:lintDebug --stacktrace`, CI `debug.keystore` creation if absent, `:app:assembleDebug --stacktrace`, and `:app:compileDebugAndroidTestKotlin --stacktrace`.
4. OSV Maven CVE scan on `releaseRuntimeClasspath`.
5. `:app:processReleaseGoogleServices :app:minifyReleaseWithR8 --stacktrace` when `app/google-services.json` is provisioned.
6. `if: always()` cleanup of secret-derived `app/google-services.json` and artifact uploads (`test-results-debug`, `lint-report-debug`, `dependency-security-audit`, `app-debug-apk`).

---

## Signed Release Workflow (`.github/workflows/android-release.yml`)

Manual `workflow_dispatch` workflow designed to fail closed:
1. **Immediate Secret Gate**: Fails immediately unless all four owner secrets exist:
   - `FIREBASE_GOOGLE_SERVICES_JSON_BASE64`
   - `RELEASE_KEYSTORE_BASE64`
   - `STORE_PASSWORD`
   - `KEY_PASSWORD`
2. **Firebase & Keystore Validation**: Validates Firebase identity and decodes `RELEASE_KEYSTORE_BASE64` into `$RUNNER_TEMP/release-upload-key.jks` (`chmod 600`, outside the repo workspace), verifies alias `"upload"` with `keytool -list`, and sets `KEYSTORE_PATH` for Gradle (`app/build.gradle.kts` `signingConfigs.release`).
3. **Pre-Release Gates**: Runs `./gradlew :app:testDebugUnitTest :app:lintDebug` before building `:app:bundleRelease` and/or `:app:assembleRelease`.
4. **Signature Verification & Cleanup**: Runs `apksigner verify --print-certs` on built release APKs, deletes temporary keystore and `app/google-services.json` in `if: always()`, and uploads signed `.aab`/`.apk` + R8 `mapping.txt` artifacts (`retention-days: 14`).
