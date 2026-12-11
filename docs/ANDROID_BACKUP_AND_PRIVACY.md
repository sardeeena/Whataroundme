# Android Backup & Privacy Configuration

## Overview

`app/src/main/AndroidManifest.xml` declares `android:allowBackup="true"` wired to explicit M8 rules:

- **API 24–30 (`android:fullBackupContent`)**: `app/src/main/res/xml/backup_rules.xml`
- **API 31+ (`android:dataExtractionRules`)**: `app/src/main/res/xml/data_extraction_rules.xml` (both `<cloud-backup>` and `<device-transfer>`)

---

## What Is Included vs. Excluded

| Data Store / Path | Included in Backup & Transfer? | Rationale |
|---|---|---|
| `domain="database" path="."` (`what_around_me.db` + `-wal`/`-shm`) | **Included** | Preserves user-authored trips, destinations, days, itinerary items, notes, expenses, user-reported bookings, and favorites. Backing up `path="."` keeps SQLite WAL/SHM journal files consistent with the main database file. |
| `domain="file" path="datastore"` (`what_around_me_prefs`) | **Included** | Preserves user language (English/Arabic), theme mode, currency preference, distance units, and location usage toggle. |
| `domain="sharedpref"` (`com.google.firebase.appcheck.debug.store.*`) | **Excluded (omitted from allowlist)** | Firebase App Check debug tokens and device-bound secrets must never transfer across devices or cloud backups. |
| `cache/` & MapLibre ambient tile stores (`files/mbgl-*`) | **Excluded (omitted from allowlist)** | Ephemeral map tiles and HTTP/image caches can be re-fetched and would unnecessarily bloat backups. |

---

## Privacy & Least-Privilege Guarantees

- **Zero Background Location**: `AndroidManifest.xml` declares only `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_COARSE_LOCATION`, and `ACCESS_FINE_LOCATION`. No `ACCESS_BACKGROUND_LOCATION`, `CAMERA`, `READ_MEDIA_*`, `READ_CONTACTS`, or `RECORD_AUDIO` permissions exist.
- **No Sensitive Secrets in Backup or Logs**:
  - `SecurityValidators.redactPhoneForLog` masks contact numbers.
  - No payment cards, passwords, or Gemini API keys are stored on device.
  - AI Assistant prompts share only query context, preferred currency, active trip summary, and discovered tool results.
- **Database Cache Co-Location Note**: `cached_places`, `search_history`, and `recent_views` currently share `what_around_me.db` with user trips, so they are backed up with the database domain. `cached_places` is bounded by a 7-day TTL purge (`PlaceRepository`), and search history can be cleared manually by the user in Profile/Explore.
