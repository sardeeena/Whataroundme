# AI Travel Assistant (`AiTravelAssistantRepository`)

## Secure Gemini Integration

- **SDK**: Firebase AI Logic (`com.google.firebase:firebase-ai` via Firebase BoM `35.1.0`).
- **Authentication**: Protected by **Firebase App Check** (`configureAppCheck(this, intent)` called first in `MainActivity.onCreate()`, using `DebugAppCheckProviderFactory` in debug builds and `RecaptchaAppCheckProviderFactory` in release builds). **Zero Gemini API keys are stored in `.env` or packaged in the APK.**
- **Model Strategy & Failover**:
  - Primary model: `gemini-4-hydrogen` (`ThinkingLevel.LOW`)
  - Automatic failover on timeout (`25s`), `429`, `503`, `504`, `QuotaExceededException`, or `RequestTimeoutException`: `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`).

---

## Grounded Tool-Execution & Safety Pipeline

1. **Location Privacy & Request Controls (`TravelAssistantViewModel`)**:
   - Obeys `PreferencesRepository.allowForegroundLocation` before checking permission or querying `ForegroundLocationProvider`. When disabled or permission is denied, passes `currentLocation = null` without touching GPS.
   - Rejects blank prompts and prompts exceeding `MAX_PROMPT_LENGTH = 1000` characters in English & Arabic before making AI calls, and enforces a `2,000 ms` submission cooldown alongside `isBusy` concurrency protection.
2. **Bounded Structured Intent & Tool Planner (`plannerSchema`)**:
   - Streams structured JSON (`maxOutputTokens = 4096`) bounded at `16,384` characters (`MAX_PLANNER_JSON_CHARS`) to determine which real app tools to invoke (`searchPlaces`, `searchAccommodation`, `searchExperiences`, `calculateRoute`, `getTripSummary`, `calculateBudget`).
3. **Real Tool Execution**:
   - Runs real queries against `PlaceRepository`, `StayRepository`, `ExperienceRepository`, `OsrmRoutingProvider`, and `TripRepository`.
4. **Strict Itinerary Mutation Resolution (`buildPendingAction` & `executeConfirmedAction`)**:
   - Rejects empty, short (`< 3` chars), unknown, ambiguous (multiple matches), invalid-day, cross-trip, missing-direction, or boundary-no-op (`EARLIER`/`LATER` at list edges) mutations cleanly, feeding `"mutationValidationError"` back to synthesis rather than guessing with `firstOrNull()`/`lastOrNull()`.
   - Verifies post-execution Room state after `REMOVE_ITEM` and `REORDER_ITEM` confirmations.
5. **Transparent Trip Defaults & Pre-Save Editing (`CreateTripProposal`)**:
   - Tracks field-level `TripProposalFieldAssumptions` (`tripName`, `startDate`, `daysCount`, `budget`, `currency`, `adults`) and surfaces assumed defaults visually on the confirmation card.
   - Users can open **Edit Details** (`EditTripProposalDialog`) to review and modify dates, budget, currency, adults, and trip title before tapping **Confirm Action**.
6. **Bounded Streaming Synthesis & Graceful Degradation**:
   - Streams Gemini's bilingual response bounded at `32,768` characters (`MAX_AI_RESPONSE_CHARS`), grounded strictly in `TOOL_RESULTS` JSON with source labels (`[OpenStreetMap Data]`, `[Estimated]`, `[AI Suggestion]`, `[Partner Link Required]`). Timeouts/offline failures emit clear errors while keeping map search and offline Room trips unaffected.
