# AI Travel Assistant (`AiTravelAssistantRepository`)

## Secure Gemini Integration

- **SDK**: Firebase AI Logic (`com.google.firebase:firebase-ai` via Firebase BoM `35.1.0`).
- **Authentication**: Protected by **Firebase App Check** (`configureAppCheck(this, intent)` called first in `MainActivity.onCreate()`, using `DebugAppCheckProviderFactory` in debug builds and `RecaptchaAppCheckProviderFactory` in release builds). **Zero Gemini API keys are stored in `.env` or packaged in the APK.**
- **Model Strategy & Failover**:
  - Primary model: `gemini-4-hydrogen` (`ThinkingLevel.LOW`)
  - Automatic failover on timeout (`25s`), `429`, `503`, `504`, `QuotaExceededException`, or `RequestTimeoutException`: `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`).

## Grounded Tool-Execution Pipeline

1. **Structured Intent & Tool Planner**: Uses `Schema.obj(...)` to determine which real app tools to invoke (`searchPlaces`, `searchAccommodation`, `searchExperiences`, `calculateRoute`, `getTripSummary`, `calculateBudget`).
2. **Real Tool Execution**: Runs real queries against `PlaceRepository`, `StayRepository`, `ExperienceRepository`, `OsrmRoutingProvider`, and `TripRepository`.
3. **Streaming Grounded Synthesis**: Streams Gemini's response grounded strictly in `TOOL_RESULTS` JSON with source labels (`[OpenStreetMap Data]`, `[Estimated]`, `[AI Suggestion]`, `[Partner Link Required]`).
4. **Confirmation-Gated Trip Mutations**: `CREATE_TRIP`, `ADD_ITEM`, `REMOVE_ITEM`, and `REORDER_ITEM` generate a `PendingAssistantAction` card requiring explicit user confirmation (`Confirm Action` / `Decline`) before `executeConfirmedAction()` writes to Room.
5. **Graceful Degradation**: Timeouts/offline failures emit clear errors while keeping map search and offline Room trips unaffected.
