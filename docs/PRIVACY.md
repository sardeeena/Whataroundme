# Privacy Policy & Data Handling

## Principles

- **Local-First User Data**: Trips, itineraries, expenses, notes, favorites, search history, recent views, and user-reported booking references reside locally in Room SQLite (`what_around_me.db`). No forced sign-in or mandatory cloud sync in MVP.
- **Foreground Location Only**: Location coordinates are requested only in-foreground when the user grants permission and uses Explore/Assistant; no `ACCESS_BACKGROUND_LOCATION` permission is declared or used.
- **Permission-Declined Parity**: Declining location permission keeps manual destination selection, map panning, Stay, Experiences, and Trip Planner 100% operational.
- **User Control**: Users can toggle foreground location in Profile and clear search history or delete any trip/favorite/booking at any time.
- **No Card Storage**: Payment card details are never collected or stored.
- **Android Backup & Transfer Scope**: Explicit rules in `backup_rules.xml` and `data_extraction_rules.xml` include only `what_around_me.db` and DataStore preferences (`what_around_me_prefs`), excluding `sharedpref` (App Check debug token store) and `cache/` / MapLibre `files/mbgl-*` (see `docs/ANDROID_BACKUP_AND_PRIVACY.md`).
- **AI Prompt Scope**: Prompts sent to Gemini via Firebase AI Logic include only the user query, currency preference, active trip summary context, and discovered tool outputs—never sensitive device identifiers or background location trails.
