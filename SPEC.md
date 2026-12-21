# Prompt: Connect the SafeKeys Android app to the SafeKeys AI backend

Paste everything below the line into Claude Code, with the working directory set to the Android project.

---

## Goal

SafeKeys (Android, Kotlin, Android Studio) currently detects abusive messages locally with a dictionary and rule engine (`RuleClassifier`). Replace that as the primary analyzer with our own FastAPI backend, which runs an LLM pipeline (Pattern, Co-Pilot, Guardian via LangGraph, model `gpt-4o-mini`). The app never talks to OpenAI directly and never holds an OpenAI key. Keep the local classifier as a fallback and as a safety net.

## Locations

- Android project: `C:\Users\cohen\Desktop\app write\SafeKeys` (package `app.safekeys`)
- Backend: `C:\Users\cohen\Desktop\safekeys-ai\backend` (FastAPI on port 8000, Swagger at `/docs`)
- Backend plan: `PLAN.md`. Skim it only for the contract. Do not study the backend deeply.

## Decisions already made (follow these, do not re-ask)

1. Send scope: when consent is on, send every message from monitored chats, because the server's "three LOWs in 10 minutes" rule needs the benign ones too. Use only a cheap client-side skip for text that is empty, emoji-only, a single character, or only redaction tokens.
2. Conflict rule: server HIGH opens the full-screen help flow. Local HIGH opens it immediately, without waiting for the server. In every other case show what the server decided. The server never downgrades a local HIGH.
3. Direction: the current server contract has no direction field. Until the backend adds one, send ONLY incoming messages (notifications and screen monitoring). Text typed in the keyboard stays local-only. Build the DTO so an optional `direction` field can be added later without a refactor.
4. Suggestions: the server's Hebrew suggestions replace `SoftenSuggestions` when present. If the server returns fewer than three, fill the rest from `SoftenSuggestions`. Never show blanks.
5. Category: ask the backend for an optional `category` field (backend change request). Until it exists, take categories from the local classifier.
6. Hosting: USB only (`adb reverse tcp:8000 tcp:8000`) for now, which is outside this build. Keep the client ready for a future auth token header, but do not implement auth or HTTPS now.
7. Idempotency: the app generates a `message_id` (hash of conversation id and redacted text) for deduplication on the client and sends it only if the backend schema accepts it. List it as a backend change request. Retry rules stay as written below.
8. Length limit: read the maximum text length from the backend schema and match it. This is a fact to check, not a decision.
9. Consent: sending is OFF by default. A switch in settings plus an explicit consent step in the existing `ConsentActivity`. Do not decide who gives the consent (child or parent): write neutral Hebrew wording and list this as an open item in the final report.
10. Redaction: only strong identifiers (phone, email, link, street address, Israeli ID number, long digit runs, handles). Do not try to remove personal names. Document this as a known limitation in the final report.
11. Reset: the app calls `/reset` for one conversation id only. It never calls reset-all.
12. Server unavailable: fall back to local silently. Show a small status line in settings only ("server connected" or "local mode"). No notifications about it.
13. Late responses: cancel them for keyboard typing. For incoming-message monitoring, still show a late response if the message is still relevant.
14. Escalation: show the normal MEDIUM alert plus one extra line in Hebrew saying this keeps happening. It is not an emergency.
15. Trusted adults: no new behavior. HIGH shows the existing help flow and the hotlines only.
16. Scope of changes: extending `Detection` with defaulted fields is allowed. Breaking existing tests or existing public behavior is not.
17. Dependency: use OkHttp (timeouts, interceptors, MockWebServer for tests).
18. Tests: automated unit tests with a fake server or MockWebServer, plus a manual checklist for one real end-to-end run. No automated test that calls the real OpenAI API.

## Backend contract (verify against `backend/schemas.py` and `/docs`; the code wins over this summary)

- `POST /analyze` takes `{conversation_id, text}`. The text must already be redacted by the client. It returns severity `LOW | MEDIUM | HIGH`, a risk score 0.0–1.0, an escalation flag, up to 3 Hebrew suggested replies (MEDIUM/HIGH only) and an emergency flag plus hotlines (HIGH only).
- Server routing: score < 0.4 is LOW and ends immediately. 0.4–0.79 is MEDIUM. 0.8 and above is HIGH.
- Server rule: three LOW results in the same conversation within 10 minutes promote that turn to MEDIUM and set the escalation flag.
- Server memory: the last 10 messages per conversation, kept in RAM, dropped 15 minutes after last activity.
- `POST /reset` clears one conversation (by id) or all.
- `GET /telemetry` is for the dashboard. The app does not use it.
- Hotlines: 105, 1201, 100, 101.

## What I already know about the app (verify, do not assume)

- `detection/Detection.kt` defines `AbuseClassifier { fun classify(text): Detection }` (synchronous). It also defines `Severity {NONE, LOW, MEDIUM, HIGH}`, `Category {INSULT, HUMILIATION, PRESSURE, THREAT, EXTORTION, SEXUAL, SELF_HARM}` and `Detection(severity, confidence, categories, matchedTerms)`.
- `ClassifierProvider.get(context)` is the single entry point. The callers are `ChatScreenMonitorService` (about line 121), `NotificationMonitorService` (about line 33) and `SafeKeysIme` (about line 331).
- Suggested replies currently come from `SoftenSuggestions`. Help and alert UI is in `alerts/` and `notifications/`.
- `notifications/ConversationIds.kt` produces a SHA-256 based 12-hex conversation id from package and contact name.
- `AndroidManifest.xml` currently declares that there is NO INTERNET permission, and the product promise is "nothing leaves the device". There are no networking libraries in `app/build.gradle.kts`.
- There are `incognito/`, `MutedConversations`, `ConsentActivity` and `MonitoringRules`. Existing unit tests in `app/src/test` must keep passing.

## Work method

1. Explore first and keep it short. Read the three call sites, `Detection.kt`, `ClassifierProvider.kt`, `SoftenSuggestions.kt`, `ConversationRegistry`, `AlertPolicy`, `ConsentActivity`, the manifest and `build.gradle.kts`. Do not read the whole repo.
2. Post a short plan (files to add or change). Then implement without waiting for approval, following the decisions above.
3. Work on a new git branch. Make small, reviewable commits.
4. Do not modify the backend. If something in the backend blocks the integration, list it as a "backend change request" at the end instead of editing it. The one expected request is under "Category" below.

## Architecture to build

- A new `ServerClassifier` (or similar) in `detection/` behind a repository or client class. Put networking in a new `network/` package with a small `SafeKeysApi` (analyze, reset), DTOs, and a mapper.
- Keep `AbuseClassifier` stable. If the UI needs more than `Detection` carries (suggestions, emergency flag, hotlines, escalation), extend `Detection` with optional fields that default to empty, so existing code and tests compile unchanged.
- Add `HybridClassifier` as the new `ClassifierProvider.get()` result:
  - It runs the local classifier immediately (it costs nothing and works offline).
  - If the local result is already HIGH, show it right away without waiting for the server (self-harm and threats must never wait on the network).
  - It asks the server in parallel and merges the answers. Safety rule: never let a server answer downgrade a local HIGH, and the final severity is the maximum of the two for HIGH-category content.
  - If the server is unreachable or too slow, the local result stands. The user must never see an error, a spinner that hangs, or a blocked keyboard.
- Use coroutines or another off-main-thread mechanism. `classify()` is synchronous today, so add a suspend or callback variant and migrate the three call sites. The IME must never block the UI thread.
- Use OkHttp for networking (decision 17). Keep other new dependencies to a minimum, and explain each one you add to Gradle.
- Base URL comes from `BuildConfig` (debug and release values), not from a hard-coded string in code. Add a hidden or debug-only way to change it.

## Mapping rules (important, the two systems use different scales)

- Server `LOW` means benign and the server already ended the graph. It is NOT the app's old `LOW` ("curse, quiet notification"). Map server `LOW` to `Severity.NONE` (no alert), unless the escalation flag promoted the turn, in which case the server already returns MEDIUM.
- Server `MEDIUM` maps to `Severity.MEDIUM`: prominent alert plus the server's Hebrew suggestions. Server `HIGH` maps to `Severity.HIGH`: full-screen help, with the hotlines from the response.
- Confidence comes from the server's risk score. Re-check `AlertPolicy` and the sensitivity threshold logic (`SensitivityLevel`) so the user's sensitivity setting still means something with the new scores. Do not silently break it.
- Category: the backend response may not include a threat category, while the alert and help screens (`HelpCards`, `DangerGuide`) choose their content by `Category`. If the response lacks it, use the local classifier's categories as a stopgap and add a backend change request for an optional `category` field. Do not invent categories from the Hebrew suggestions.
- Suggestions: use the server's up to 3 suggestions when present. If there are none or fewer than 3, fall back to `SoftenSuggestions`. Never show an empty suggestion list or blank strings.

## Privacy rules (non-negotiable)

- The manifest will now need the INTERNET permission. Update the manifest comment, `ConsentActivity` text, the settings screen text and any in-app wording that claims "nothing leaves the device". The new wording must say clearly, in Hebrew, that anonymized text is sent to our server for analysis and is not stored. Do not leave a stale privacy claim.
- Sending to the server is opt-in. Require a consent flag. Without consent, run local-only exactly as today. Make it a switch in settings that can be turned off at any time.
- Incognito mode, muted conversations and any app or conversation that `MonitoringRules` excludes send NOTHING to the server.
- Redact on the device before sending, because the backend assumes pre-redacted input. Replace phone numbers, emails, URLs, street addresses, Israeli ID numbers, card-like digit runs, and handles with tokens such as `[PHONE]`, `[EMAIL]`, `[LINK]`, `[LOCATION]`, `[ID]`. Reuse `TextNormalizer` where it helps, and cover Hebrew, English and mixed RTL text, digits written with spaces or separators, and Hebrew-letter obfuscation. Names of contacts and the conversation title are never sent. If redaction fails or throws, send nothing for that message and use the local result.
- The conversation id sent is only the existing hashed id. Never send the package name, contact name, notification title or raw key.
- Never log message text, redacted text, server responses containing suggestions, or request bodies. Logs may carry only status codes, durations and counts. Remove any debug logging that prints text. No analytics SDKs.
- No OpenAI key, backend secret or `.env` content in the app, in BuildConfig, or in the repo.
- If the server will be reachable beyond localhost, flag it: the app will need an auth mechanism (a simple per-install token header agreed with the backend) and HTTPS. Do not invent it silently. List it under backend change requests.

## Edge cases and collisions to handle explicitly

Network and server
- Offline, airplane mode, DNS failure, connection refused (server not running), timeout, TLS errors, HTTP 4xx, 5xx, 429, a malformed or partial JSON body, an unexpected severity string, a risk score outside 0–1, missing optional fields, and extra unknown fields. All of these fall back to the local result without crashing.
- Timeouts: connect about 2 s. Read about 4 s for interactive (keyboard) use and up to about 8 s for background monitoring. The server's 400–800 ms target is optimistic for a live LLM call, so the design must stay usable at 3–5 s.
- A circuit breaker: after N consecutive failures, stop calling the server for a short back-off period, so the app does not drain battery or add latency to every keystroke, then probe again. Reset the breaker on success.
- Do NOT blindly retry `/analyze`. Each successful call adds the message to the server's window and can count as a LOW. Retry at most once, and only when the connection failed before the request was sent. Never retry after a read timeout.
- Cancellation: when the user keeps typing or the screen changes, cancel the stale in-flight request and ignore its late response (no alert for text that is no longer on screen).

Duplicate and double counting
- The same incoming message can arrive both through `NotificationMonitorService` and `ChatScreenMonitorService` (and through `NewMessageTracker`). Deduplicate by a hash of the redacted text plus conversation id inside a short window, so a single message cannot count as three LOWs on the server and trigger a false escalation.
- Outgoing keyboard text and incoming messages must never be mixed into one server window. Per decision 3, only incoming messages go to the server; keyboard text is classified locally. Verify in the code that no keyboard path calls the server.
- The same sentence edited while typing: analyze only on a committed sentence (as `SafeKeysIme` already does at about line 331), not on every character. Add debounce.
- Re-delivered or updated notifications, edited messages, and message groups: be careful not to re-send.

Conversation identity
- Make sure the id is stable across both services for the same chat, and different for different chats. A group chat versus a private chat with the same title must not collide. Check how `ConversationRegistry` derives the key.
- After the user mutes, deletes or "forgets" a conversation, or turns on incognito, or withdraws consent, call `/reset` for that id (best effort, fire and forget, never blocking). "Delete all data" in settings calls `/reset` once for each conversation id the app knows about, never reset-all (decision 11).
- Server memory expiry is 15 minutes, while the app may keep a conversation longer. The app must not assume the server remembers old context. Never rely on server memory for correctness.

Input
- Empty, whitespace-only, emoji-only, single-character and very long text: skip or truncate. Match the server's maximum length from the schema, truncate on a sentence or word boundary, and keep the end of the text, since the latest content matters most.
- UTF-8, RTL and LTR marks, Hebrew niqqud, mixed languages, and text with newlines must round-trip correctly and not break JSON.
- Skip messages that carry only tokens after redaction.

Android platform
- The emulator reaches the host at `10.0.2.2`. A physical device over USB uses `adb reverse tcp:8000 tcp:8000` and `http://localhost:8000`. Support both through a debug base URL. Release builds require HTTPS.
- Cleartext HTTP is blocked by default on modern Android. Add a `network_security_config` that permits cleartext only for localhost, 10.0.2.2 and debug builds. Do not enable cleartext globally.
- Services, the IME and background restrictions: do not hold the network on the main thread, do not leak coroutine scopes in services, and cancel work in `onDestroy`. Respect Doze and battery limits and avoid wake locks.
- Process death and the IME lifecycle: a response arriving after the keyboard closed must not touch dead views.
- The Room database stores settings and anonymous counts only. Do not store message text, suggestions or server responses there.

Product behavior
- Alert fatigue: reuse `AlertPolicy` throttling so a burst of server results does not spam notifications. An escalated MEDIUM (from three LOWs) should show a stronger alert but is not an emergency.
- HIGH self-harm content stays strictly sensitive. No humor, no casual suggestions, hotlines first (105, 1201, 100, 101), and the existing help flow. Never let the server's suggestion list replace the help flow for HIGH.
- Show the Co-Pilot suggestions in Hebrew as returned. Do not rewrite them. Do not add prefaces.
- A small, honest status in settings: "server connected / unavailable (local mode)". It must contain no message data.

## Tests and verification

- Unit tests (JUnit, matching the existing style) for: the severity and score mapper, the unknown-value handling, the redactor (Hebrew, English, mixed, obfuscated phone numbers and emails, long text), the deduplicator, the circuit breaker, the merge rule "never downgrade a local HIGH", and the fallback paths for each failure type above. Use a fake `SafeKeysApi`, and a local mock web server if you add OkHttp.
- Existing tests (`RuleClassifierTest`, `Stage4DetectionTest`, `Stage5HebrewTest`, `IncomingAdvisorTest`, `AlertPolicyTest`, and others) must still pass.
- Run `./gradlew testDebugUnitTest` and `./gradlew assembleDebug`, and fix what fails. Report anything you could not run.
- Manual test checklist for me to run (write it at the end): start the backend (`uvicorn main:app --port 8000`), run `adb reverse tcp:8000 tcp:8000`, send a benign message, a MEDIUM insult, a HIGH threat, three mild insults inside 10 minutes (escalation), turn the server off mid-use (fallback), airplane mode, incognito, consent off, and a reset.

## Definition of done

1. With the server running and consent on, messages are analyzed by the backend, and alerts, suggestions and the emergency flow come from its response.
2. With the server off, consent off, incognito on, or the conversation muted, the app behaves safely: either local-only as before, or sends nothing.
3. No message text appears in logs, Room or any file. The privacy texts match what the app really does.
4. All unit tests pass and the debug build assembles.
5. The final report lists: files added and changed, any decision you had to make beyond those listed above, open items (who gives consent, child or parent; personal names are not redacted), backend change requests (`category` field in the response, `direction` field, `message_id` for idempotency, auth token and HTTPS for future hosting), and anything you did not verify.