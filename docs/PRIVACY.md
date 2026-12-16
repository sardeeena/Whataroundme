# Privacy Policy & Data Handling

## In-App & Architectural Privacy Principles

- **Local-First User Data**: Trips, itineraries, companions, expenses, notes, favorites, search history, recent views, and user-reported booking references reside locally in Room SQLite (`what_around_me.db`). No user accounts, forced sign-in, or mandatory cloud sync are active in MVP.
- **Foreground Location Only**: Location coordinates are requested only in-foreground when the user grants permission (`ACCESS_COARSE_LOCATION` / `ACCESS_FINE_LOCATION`); no `ACCESS_BACKGROUND_LOCATION`, `CAMERA`, `READ_MEDIA_*`, `READ_CONTACTS`, or `RECORD_AUDIO` permissions are declared or used.
- **Profile Location Toggle Across All Features**: Turning off **Allow Foreground Location** in **Profile** prevents both **Explore** and **Travel Assistant** from querying device GPS coordinates (`ForegroundLocationProvider`).
- **Permission-Declined Parity**: Declining location permission keeps manual destination selection, map panning, Stay, Experiences, and Trip Planner 100% operational.
- **User Control & Deletion**: Users can toggle foreground location in **Profile**, clear search history, remove favorites, and delete any trip, note, companion, expense, or booking record at any time (or uninstall/clear app storage to erase all local data).
- **No Card Storage & No Ad Trackers**: Payment card details are never collected or stored, and no advertising or cross-app analytics SDKs are bundled.
- **Android Backup & Transfer Scope**: Explicit rules in `backup_rules.xml` and `data_extraction_rules.xml` include only `what_around_me.db` and DataStore preferences (`what_around_me_prefs`), excluding `sharedpref` (App Check debug token store) and `cache/` / MapLibre `files/mbgl-*` (see `docs/ANDROID_BACKUP_AND_PRIVACY.md`).
- **AI Prompt Scope**: Prompts sent to Gemini via Firebase AI Logic include only the user query, currency preference, active trip summary context, optional foreground location (only if enabled & granted), and discovered OpenStreetMap/OSRM tool outputs—never background location trails or payment information.
- **In-App Disclosure**: Users can read the bilingual English (LTR) / Arabic (RTL) **Privacy Policy & Data Handling** summary directly inside **Profile → Location & Privacy → Privacy Policy & Data Handling**.

---

## Public Privacy Policy Publishing Checklist (Required Before Play Console Release)

Google Play Store listings and Data Safety submissions require a publicly accessible, non-authenticated HTTPS Privacy Policy URL maintained by the app owner (do **not** use placeholder or unverified URLs in Play Console):

1. **Choose Hosting Location**: Publish an HTML/Markdown Privacy Policy page using owner-controlled hosting (for example, GitHub Pages for `sardeeena/Whataroundme` or the owner's HTTPS domain) and verify the published URL returns `HTTP 200 OK` without sign-in.
2. **Mirror In-App Policy Content**: Ensure the hosted document accurately reflects:
   - Local-first Room storage (`what_around_me.db`) & DataStore preferences.
   - Optional foreground-only location used strictly for nearby discovery & routing/assistant context when enabled.
   - Ephemeral transmission of user-submitted AI prompts (plus active trip summary & optional coordinates) to Google Firebase AI Logic (Gemini API) protected by Firebase App Check when the user invokes **Travel Assistant**.
   - Public geospatial/routing queries sent to OpenFreeMap / OpenStreetMap (Photon, Overpass, Nominatim) / OSRM, plus user-initiated external links (`tel:`, `wa.me`, `https://`, Booking.com, GetYourGuide).
   - How users delete local data (in-app delete controls, Clear History, or Android app uninstall/clear data) and a monitored owner contact email.
3. **Align Google Play Console Submissions**:
   - Paste the verified live HTTPS URL into **Play Console → App content → Privacy policy**.
   - Fill out **Play Console → App content → Data safety** consistently with the above data flows (Location optional/ephemeral; App interactions/AI prompts submitted to Firebase AI Logic when Travel Assistant is used; no financial data; no third-party advertising).
