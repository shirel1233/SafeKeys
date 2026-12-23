# AUDIT: SafeKeys code vs SPEC.md

Method: read the code itself (Android app `SafeKeys/app/src`, backend `safekeys-ai/backend`, read only). PROGRESS.md was not used as evidence.
Nothing was changed in code. Tests were NOT re-run; "tests pass" rests on existing build artifacts (`app/build/test-results/testDebugUnitTest/*.xml`, 26 suites, 0 failures/errors, written 22:36-22:37; the debug APK is from 22:36; the newest source file is from 22:35).
Paths are relative to `SafeKeys/app/src/main/java/app/safekeys/` unless they start with `test/` or `backend/`.
Backend path: `C:\Users\cohen\Desktop\app write\safekeys-ai\backend` (SPEC says `Desktop\safekeys-ai\backend`, which does not exist; the backend sits one level deeper).

Status: DONE / PARTIAL / MISSING / UNVERIFIED.

## 1. Goal and decisions 1-18

| # | Requirement | Status | Evidence |
|---|---|---|---|
| G1 | Backend is the primary analyzer; app never talks to OpenAI, holds no key | DONE | Only `network/SafeKeysApiClient.kt:69-125` talks out, to `BuildConfig.SERVER_BASE_URL`; test `NoServerFromKeyboardTest.noSecretsInBuildConfigOrSource` |
| G2 | Local classifier kept as fallback and safety net | DONE | `detection/HybridClassifier.kt:70` (always runs local), `:88` fallback |
| D1 | Send every message from monitored chats when consent is on; client skip only for empty / emoji-only / single char / only tokens | DONE | `network/Redactor.kt:94-103` (`TextLimits.prepare`); test `RedactorTest.prepareSkipsEmptyShortEmojiAndTokenOnly` |
| D2a | Server HIGH opens full-screen help | DONE | `ServerMerge.kt:61-70`; `NotificationMonitorService.kt:75` and `ChatScreenMonitorService.kt:181-186` via `Escalation.isUrgent` (needs score >= 0.8, `ServerMerge.kt:63` forces it) |
| D2b | Local HIGH opens help immediately, without waiting for the server | DONE | `HybridClassifier.kt:72-78`; test `HybridClassifierTest.localHighReturnsEvenWhenServerIsSlow` |
| D2c | Server never downgrades a local HIGH | DONE | `ServerMerge.kt:51`; tests `ServerMergeTest.localHighIsNeverDowngraded`, `HybridClassifierTest.localHighIsNotDowngradedByServerLow` |
| D3a | Only incoming messages go to the server; keyboard text stays local | DONE | `keyboard/SafeKeysIme.kt:352` calls `classify()` only (local); `HybridClassifier.kt:48`; tests `NoServerFromKeyboardTest.keyboardPackageNeverTouchesTheNetworkLayer`, `HybridClassifierTest.keyboardClassifyNeverCallsTheServer` |
| D3b | DTO built so an optional `direction` field can be added later | PARTIAL | `network/VerdictParser.kt:19-22`: the DTO has only `conversation_id` and `text`. A nullable `direction` could be added without a refactor, but it is not prepared (no field, no comment) |
| D4 | Server Hebrew suggestions replace `SoftenSuggestions`; fill the rest from `SoftenSuggestions` up to 3; never blank | DONE | `ServerMerge.kt:94-102`; `alerts/AlertActivity.kt:148-157`; tests `ServerMergeTest.suggestionsAreFilledToThreeAndNeverBlank`, `suggestionsCappedAtThree` |
| D5 | Ask backend for optional `category`; until then use local categories | DONE | The field already exists on the backend (`backend/schemas.py:89` `threat_category`); the client parses it (`VerdictParser.kt:14`) and maps it (`ServerMerge.kt:28-36`), local categories as fallback (`:53`); test `ServerMergeTest.unknownServerCategoryKeepsLocalCategories` |
| D6 | USB only; client ready for a future auth token header; no auth or HTTPS now | DONE | `SafeKeysApiClient.kt:36` (`extraHeaders`); `app/build.gradle.kts` debug URL `http://localhost:8000`; test `SafeKeysApiClientTest.noExtraHeadersWithoutAuth` |
| D7a | Client creates `message_id` (hash of conversation id + redacted text) for client-side dedupe | PARTIAL | The hash exists but is called a key, not `message_id`: `network/ServerSupport.kt:132,141-144` (`RecentMessageGuard`). Behavior is right, name differs |
| D7b | Send `message_id` only if the backend schema accepts it | DONE | `backend/schemas.py:79-81` has no `message_id`; the client does not send it (`VerdictParser.kt:19-22`); test `SafeKeysApiClientTest.requestHasOnlyConversationIdAndText` |
| D7c | `message_id` listed as a backend change request | UNVERIFIED | Only `PROGRESS.md:15` mentions it. No final report file exists in the repo (see section 11) |
| D8 | Read the max text length from the backend schema and match it | PARTIAL | `backend/schemas.py:80` has no maximum (`min_length=1` only). The client uses its own 1000-character cap (`network/Redactor.kt:89`). Nothing to match, and the gap is only in a code comment |
| D9a | Sending OFF by default | DONE | `data/Entities.kt:30` (`serverAnalysisEnabled = false`), migration default 0 (`data/SafeKeysDatabase.kt:75`) |
| D9b | Settings switch plus explicit consent step in `ConsentActivity` | DONE | `settings/SettingsActivity.kt:137-153` (turning on opens `ConsentActivity` on the server page); `settings/ConsentActivity.kt:105-112` |
| D9c | Neutral Hebrew wording (child or parent not decided) | DONE | `settings/PrivacyTexts.kt:23-27` (feminine second person, but does not name who consents). The text is addressed to "את" |
| D9d | Open item "who gives consent" listed in the final report | UNVERIFIED | No final report in the repo |
| D10a | Redact only strong identifiers (phone, email, link, street, Israeli ID, long digit runs, handles) | DONE | `network/Redactor.kt:54-67`; tests `RedactorTest` (phones, emails, links, handles, streets, ID/card) |
| D10b | Do not remove personal names; documented as a known limitation | DONE | `Redactor.kt:11`; `PrivacyTexts.kt:14`; test `RedactorTest.namesAreNotRemoved_knownLimitation`. The listing in a final report is not verifiable |
| D11 | `/reset` for one conversation id only, never reset-all | DONE | `HybridClassifier.kt:93-102`, `SafeKeysApiClient.kt:51-58` (body always has `conversation_id`); tests `SafeKeysApiClientTest.resetSendsOnlyTheConversationId`, `HybridClassifierTest.resetClearsOnlyThatConversation` |
| D12a | Server unavailable: fall back to local silently, no notifications | DONE | `HybridClassifier.kt:87-88`; test `HybridClassifierTest.everyFailureTypeFallsBackToLocal` |
| D12b | Small status line in settings: "server connected" / "local mode" | DONE | `settings/SettingsActivity.kt:298-309` (`ServerStatusLine`), `network/ServerSupport.kt:76-84`. Note: starts as LOCAL_MODE until the first call, so right after the switch is turned on it says "local mode" |
| D13 | Late responses: cancel for keyboard typing; for incoming still show if still relevant | DONE | Keyboard never calls the server. Incoming: `ChatScreenMonitorService.kt:155,200` (still relevant check); `NotificationMonitorService.kt` has no relevance check, only shows |
| D14 | Escalation: normal MEDIUM alert plus one extra Hebrew line, not an emergency | DONE | `alerts/AlertActivity.kt:126`; `NotificationMonitorService.kt:73-74`, `ChatScreenMonitorService.kt:178-179` (louder, no full-screen) |
| D15 | Trusted adults: no new behavior | DONE | `grep` finds no server logic in `data/TrustedAdult.kt`, `settings/TrustedAdultsActivity.kt` |
| D16 | `Detection` extended only with defaulted fields; existing tests and public behavior not broken | DONE | `detection/Detection.kt:24-32` (all defaulted); existing suites in the test results all pass (artifact, not re-run) |
| D17 | OkHttp | DONE | `app/build.gradle.kts` (okhttp 4.12.0, mockwebserver 4.12.0) |
| D18 | Unit tests with fake server or MockWebServer; no test calls real OpenAI | DONE | `test/.../network/SafeKeysApiClientTest.kt` (MockWebServer), `test/.../detection/HybridClassifierTest.kt` (FakeApi) |

## 2. Backend contract

| Requirement | Status | Evidence |
|---|---|---|
| `POST /analyze` takes `{conversation_id, text}`, text redacted by the client | DONE | `network/SafeKeysApiClient.kt:42-49`, `VerdictParser.kt:19-22`; `backend/schemas.py:79-81` |
| Parses severity, risk score, escalation, suggestions, emergency, hotlines | DONE | `network/VerdictParser.kt:8-16,33-50` |
| Server routing 0.4 / 0.8; three LOWs in 10 min promote to MEDIUM | DONE (server side, read only) | `backend/schemas.py:15-16`, `backend/main.py:199-201,243-248`. The app maps accordingly: `ServerMerge.kt:14-17` |
| Server memory 10 messages, 15 min, RAM | DONE (server side) | `backend/schemas.py:11-12`, `backend/memory.py:402-405` |
| `POST /reset` one or all | DONE | `backend/main.py:313-319`; the app calls it with an id only |
| `/telemetry` not used by the app | DONE | `grep telemetry` in the app finds nothing |
| Hotlines 105, 1201, 100, 101 | DONE | `network/VerdictParser.kt:27`, `ServerMerge.kt:20`, `detection/DangerGuide.kt:4-13` |

## 3. What the spec said about the app ("verify")

| Claim in SPEC | Status | Evidence |
|---|---|---|
| `Detection` / `AbuseClassifier` / `Severity` / `Category` as described | DONE | `detection/Detection.kt:9-49` |
| `ClassifierProvider.get(context)` is the entry point; callers in the 3 files | DONE | `detection/ClassifierProvider.kt:32`; callers now: `NotificationMonitorService.kt:44`, `ChatScreenMonitorService.kt:151`, `keyboard/SafeKeysIme.kt:352` |
| `ConversationIds` SHA-256 12-hex | DONE | `notifications/ConversationIds.kt:14-17` |
| Manifest had no INTERNET; no network libs | DONE (now changed) | `AndroidManifest.xml:19` |

## 4. Work method

| Requirement | Status | Evidence |
|---|---|---|
| Work on a new git branch | DONE | `git branch`: `feature/server-classifier` (checked out) |
| Small, reviewable commits | PARTIAL | `git log`: only 2 commits for the whole integration (`1704e49 WIP: partial server integration`, `5879d38`). The WIP commit is large |
| Do not modify the backend | UNVERIFIED | The backend folder is not a git repo here (no history to diff). File times are all 21:20 (`ls -la`), earlier than the app work |
| Backend blockers listed as change requests | PARTIAL | `PROGRESS.md:15` only; no final report (see section 11) |

## 5. Architecture

| Requirement | Status | Evidence |
|---|---|---|
| New `ServerClassifier` in `detection/` behind a client; `network/` package with `SafeKeysApi`, DTOs, mapper | DONE | `network/ServerModels.kt:45-51`, `VerdictParser.kt`, `detection/ServerMerge.kt` (mapper), `detection/HybridClassifier.kt`. No class literally named `ServerClassifier` (the spec allowed "or similar") |
| `AbuseClassifier` stable; extra data via defaulted `Detection` fields | DONE | `Detection.kt:24-32,47-49` |
| `HybridClassifier` is the `ClassifierProvider.get()` result | DONE | `ClassifierProvider.kt:32` |
| Runs local immediately | DONE | `HybridClassifier.kt:70` |
| Local HIGH shown right away, server asked in parallel | DONE | `HybridClassifier.kt:72-78` (server told in the background, answer ignored) |
| Final severity is max of the two for HIGH-category content | DONE | `ServerMerge.kt:55-56` (safety categories: THREAT, EXTORTION, SEXUAL, SELF_HARM); test `ServerMergeTest.safetyCategoryKeepsStrongerLocalSeverity` |
| Server unreachable or slow: local stands; no error, hanging spinner or blocked keyboard | DONE | `HybridClassifier.kt:85-89`; no UI element for server errors exists |
| Off-main-thread mechanism; migrate the three call sites; IME never blocks | DONE | Coroutines: `HybridClassifier.kt:70,111`, `SafeKeysApiClient.kt:69`; IME `SafeKeysIme.kt:350-352` runs `classify` in `Dispatchers.Default` |
| OkHttp; other deps minimal and explained | DONE | `app/build.gradle.kts`: gson added with a comment explaining it |
| Base URL from `BuildConfig` (debug and release), not hard-coded | DONE | `app/build.gradle.kts` (both build types), `network/ServerSupport.kt:19-26` |
| Hidden or debug-only way to change the URL | DONE | `settings/SettingsActivity.kt:298-345` (long-press, `BuildConfig.DEBUG` only), `ServerSupport.kt:29-39` |

## 6. Mapping rules

| Requirement | Status | Evidence |
|---|---|---|
| Server LOW -> `Severity.NONE` (no alert) | DONE | `ServerMerge.kt:38-42,80-86`; test `ServerMergeTest.severityMapping_serverLowIsBenign` |
| Server MEDIUM -> MEDIUM with suggestions; HIGH -> HIGH full-screen with hotlines from the response | PARTIAL | MEDIUM and HIGH map correctly (`ServerMerge.kt:61-79`). But `Detection.hotlines` and `Detection.emergency` are never read by any UI: `grep hotlines` finds them only in `ServerMerge.kt`, `Detection.kt`, `network/`. `DangerActivity` shows hotlines chosen by category from `DangerGuide.kt:34-89` (a fixed set, not the response's list) |
| Confidence from the server's risk score | DONE | `ServerMerge.kt:58` |
| Re-check `AlertPolicy` / `SensitivityLevel` so sensitivity still means something | PARTIAL | `detection/DangerGuide.kt:106-107`: for server MEDIUM the threshold is `min(userThreshold, 0.4)`, so "less alerts" (0.7) and "normal" (0.5) have no effect on server MEDIUM (every MEDIUM score is >= 0.4), and "more" (0.3) has no effect either. The code comment says "only raises the bar", but `minOf` does the opposite. No test covers it. Sensitivity still works only for local results |
| Category from local classifier when the response lacks it; do not invent from suggestions | DONE | `ServerMerge.kt:53`; `categoriesFrom` never reads suggestions |
| Suggestions fallback to `SoftenSuggestions`; never empty or blank | DONE | `ServerMerge.kt:94-102`; `VerdictParser.kt:68-73` |

## 7. Privacy rules

| Requirement | Status | Evidence |
|---|---|---|
| INTERNET permission added; manifest comment updated | DONE | `AndroidManifest.xml:13-20` |
| `ConsentActivity`, settings text, in-app wording updated; no stale "nothing leaves the device" | DONE | `settings/PrivacyTexts.kt`, `ConsentActivity.kt:72-85`, `res/values/strings.xml:7`; grep for stale claims finds none; test `PrivacyTextsTest.neverClaimsNothingLeavesTheDevice` |
| New wording says: anonymized text sent to our server, "not stored" | PARTIAL (deliberate deviation) | The wording says text goes to our server **and to OpenAI**, held in temporary memory, and forbids "anonymous" and "not stored" (`PrivacyTexts.kt:3-6`, test `PrivacyTextsTest.neverClaimsAnonymousOrNotStored`). This contradicts the literal SPEC line, but matches the backend (`backend/memory.py`: RAM, 15 min). The wording was chosen by the implementation, not by the spec |
| Opt-in; consent flag; without consent local only; switch off any time | DONE | `network/ServerSupport.kt:62-72` (`ServerGate`), `SettingsActivity.kt:137-153`; tests `ServerSupportTest.gateClosedWhenServerSwitchOff`, `gateClosedWithoutAppConsent` |
| Incognito, muted, `MonitoringRules` exclusions send nothing | DONE | `ServerSupport.kt:70-72` uses `MonitoringRules.isActive` + mute; tests `gateClosedInIncognito`, `gateClosedForMutedConversation`, `gateClosedForUnmonitoredAppOrLayer`, `HybridClassifierTest.gateClosed_localHigh_stillNothingSent` |
| Redact on device: phone, email, URL, street, ID, card-like digit runs, handles; tokens `[PHONE]` etc. | DONE | `Redactor.kt:54-67`. Note: it also emits `[HANDLE]` and `[LINK]`; the backend allow-list for telemetry (`backend/schemas.py:19-33`) knows `URL` but not `LINK` or `HANDLE`, so those two are silently ignored in telemetry (harmless) |
| Cover Hebrew, English, mixed RTL, digits with spaces or separators | DONE | `RedactorTest.obfuscatedPhoneWithSpacesAndDots`, `mixedRtlAndInvisibleMarks`, `fullWidthDigitsNormalised` |
| Cover Hebrew-letter obfuscation | MISSING | `Redactor.kt:11-12` states number words and letter-for-digit tricks are not caught; no test |
| Reuse `TextNormalizer` where it helps | PARTIAL | `Redactor` uses `java.text.Normalizer` and does not use `detection/TextNormalizer.kt` (the spec says "where it helps", so acceptable) |
| Contact names and conversation title never sent | DONE | `HybridClassifier.Incoming` carries `text`, hashed `conversationId`, layer, appKey; the request body has two fields only (`SafeKeysApiClientTest.requestHasOnlyConversationIdAndText`) |
| If redaction fails or throws, send nothing and use the local result | PARTIAL | Code does it: `Redactor.kt:48-52`, `HybridClassifier.kt:111-114,83`. No test for the throwing path (the project's own notes admit it; there is no injection point) |
| Conversation id is only the hashed id; no package, contact name, title, raw key | DONE | `notifications/ConversationIds.kt:14-17`; `NotificationMonitorService.kt:40`; `ChatScreenMonitorService.kt:117` |
| Never log message text, redacted text, responses, bodies | DONE | Only log call in the app: `SafeKeysApiClient.kt:84` (`path status ms`). Test `NoServerFromKeyboardTest.onlyTheApiClientLogsAndItLogsNoTextOrBodies`. Full text-to-disk scan in section 12 |
| No analytics SDKs | DONE | `app/build.gradle.kts` dependencies; `grep -i analytics\|firebase\|crashlytics` finds nothing |
| No OpenAI key, backend secret, `.env` content in app, BuildConfig or repo | DONE | Test `NoServerFromKeyboardTest.noSecretsInBuildConfigOrSource`; `backend/.gitignore` exists. I did not scan the git history for secrets |
| If the server will be reachable beyond localhost: flag it (auth token, HTTPS) as backend change request | UNVERIFIED | Only `PROGRESS.md:15`; no final report |

## 8. Edge cases

### Network and server

| Requirement | Status | Evidence |
|---|---|---|
| Offline, DNS failure, refused, timeout, TLS, 4xx, 5xx, 429, malformed JSON, unknown severity, out-of-range score, missing and extra fields all fall back without a crash | DONE | `SafeKeysApiClient.kt:81-124`; `VerdictParser.kt:33-61`; tests `SafeKeysApiClientTest` (okResponse, 429, 4xx, 5xx, malformed, oversize, read timeout, unreachable), `VerdictParserTest` (unknown severity, out-of-range, garbage, unknown fields), `HybridClassifierTest.everyFailureTypeFallsBackToLocal`. TLS error has no dedicated test (it is covered only through the generic loop over `FailureReason`) |
| Timeouts: connect ~2 s; read ~4 s interactive, up to ~8 s background | PARTIAL | `SafeKeysApiClient.kt:129-131`: connect 2 s, read 8 s, call 10 s. There is no 4 s interactive profile. It is not needed today because the keyboard never calls the server |
| Stays usable at 3-5 s | DONE | `HybridClassifier.kt:87` (waits up to 8 s, then local); test `HybridClassifierTest.slowServerFallsBackAfterTheWait` |
| Circuit breaker: back-off after N failures, probe, reset on success | DONE | `ServerSupport.kt:90-114` (3 failures, 30 s); tests `ServerSupportTest.breakerOpensAfterThreeFailuresAndProbesAfterBackoff`, `breakerSuccessResetsTheCount`, `breakerFailedProbeReopens`. Note: after the back-off, concurrent calls are not limited to one probe |
| No blind retry; at most once, only when the connection failed before sending; never after a read timeout | DONE | `SafeKeysApiClient.kt:60-67,139` (`retryOnConnectionFailure(false)`); tests `unreachableServerRetriesOnceThenFails`, `readTimeoutIsNotRetried`, `http5xxIsNotRetried` |
| Cancellation: cancel stale in-flight request and ignore its late response when the screen changes | PARTIAL | Request is cancelled when the coroutine is cancelled (`SafeKeysApiClient.kt:76-77`, services `onDestroy`). On a screen change in the screen layer nothing cancels the in-flight request, and the late answer is still used (allowed by decision 13, and `ChatScreenMonitorService.kt:200` re-checks the package). Keyboard: no server path |

### Duplicates and double counting

| Requirement | Status | Evidence |
|---|---|---|
| Dedupe by hash of redacted text + conversation id in a short window across notification, screen and `NewMessageTracker` | DONE | `ServerSupport.kt:121-144` (60 s window); `HybridClassifier.kt:84,106`; test `HybridClassifierTest.sameMessageFromTwoLayersIsSentOnce`, `ServerSupportTest.guard*` |
| Local HIGH of the same message arriving through both layers | PARTIAL | The server gets it once, but both layers return `Source.LOCAL_HIGH` (not `DUPLICATE`, `HybridClassifier.kt:77`), so the same message can be alerted twice locally (only `AlertPolicy` cooldown softens it) |
| Keyboard and incoming never mixed in one server window; verify no keyboard path calls the server | DONE | `NoServerFromKeyboardTest`; `SafeKeysIme.kt:352` |
| Analyze only on a committed sentence, with debounce | DONE (local only) | `keyboard/SafeKeysIme.kt:565-598` (sentence-based; the previous job is cancelled). A time-based debounce does not exist in the IME (only `ChatScreenMonitorService.kt:216` `DEBOUNCE_MS = 400`); irrelevant for the server since the keyboard does not send |
| Re-delivered notifications, edits, groups not re-sent | DONE | `NotificationMonitorService.kt:86-90` (fingerprint), `accessibility/NewMessageTracker.kt`, `RecentMessageGuard` |

### Conversation identity

| Requirement | Status | Evidence |
|---|---|---|
| Id stable across both services for the same chat | DONE | Same key format `package|title` in both (`IncomingMessage.kt:56-58`, `ChatScreenMonitorService.kt:117`) |
| Group chat and private chat with the same title must not collide | MISSING | `ConversationIds.kt:11-12` builds the key from package + title only; no group/private flag, no test |
| After mute: call `/reset` | DONE | `notifications/Alerts.kt:24-30` |
| After incognito on: call `/reset` | DONE | `incognito/Incognito.kt:44` |
| After withdrawing consent / switching server off: call `/reset` | DONE | `SettingsActivity.kt:149-151`, `ConsentActivity.kt:57` |
| After delete or "forget" a conversation: call `/reset` | MISSING | No "forget conversation" or delete action exists in the app (`grep forget\|delete` finds nothing; only `AppState.clearMuted()` and `clearStats()`, neither resets the server) |
| "Delete all data" in settings resets each known id (never reset-all) | MISSING | There is no "delete all data" in settings. The closest is `resetAllKnown()` (`HybridClassifier.kt:100-102`), used for incognito/switch off |
| Resets are best effort, fire and forget, never blocking | DONE | `HybridClassifier.kt:93-97` (`scope.launch`) |
| Reset reaches every id the app sent | PARTIAL | The known ids are an in-memory set (`HybridClassifier.kt:45`); after a process restart earlier ids are not reset (the server drops them after 15 min anyway) |
| Do not rely on server memory for correctness | DONE | Local result always computed; `ServerMerge.kt` uses only the current answer |

### Input

| Requirement | Status | Evidence |
|---|---|---|
| Empty, whitespace, emoji-only, single char skipped | DONE | `Redactor.kt:94-103`; test `RedactorTest.prepareSkipsEmptyShortEmojiAndTokenOnly` |
| Long text: truncate on a word boundary, keep the end, match the server max | PARTIAL | End kept, word boundary, surrogate-safe (`Redactor.kt:106-113`; tests `prepareKeepsTheEndOfLongText`, `truncateNeverSplitsSurrogatePair`). The max is the client's own 1000 (the server has none) |
| UTF-8, RTL/LTR marks, niqqud, mixed languages, newlines round-trip and do not break JSON | PARTIAL | UTF-8 and Gson with `disableHtmlEscaping` (`SafeKeysApiClient.kt:39,40`), RTL marks removed (`Redactor.kt:18`, test `mixedRtlAndInvisibleMarks`). No test for niqqud or newlines in the body |
| Skip messages with only tokens after redaction | DONE | `Redactor.kt:101`; test `HybridClassifierTest.messagesWithNothingToAnalyseAreNotSent` |

### Android platform

| Requirement | Status | Evidence |
|---|---|---|
| Emulator 10.0.2.2; USB `adb reverse` + localhost; both via debug base URL | DONE | `app/build.gradle.kts` debug URL; `SettingsActivity.kt:522` text; `ServerSupport.kt:47` |
| Release requires HTTPS | DONE | `ServerSupport.kt:48-52`; test `ServerSupportTest.releaseAcceptsHttpsOnly` |
| `network_security_config`: cleartext only for localhost, 10.0.2.2 (and debug) | DONE | `res/xml/network_security_config.xml` (also 127.0.0.1). The file is shared by debug and release builds (there is no debug-only config), so a release APK would allow cleartext to those three hosts; the code blocks it in `validateBaseUrl` |
| No network on main thread; no leaked scopes; cancel in `onDestroy`; no wake locks | PARTIAL | Services cancel their scopes (`NotificationMonitorService.kt:81-84`, `ChatScreenMonitorService.kt:207-213`, `SafeKeysIme.kt:156-158`). `HybridClassifier.scope` (`HybridClassifier.kt:41`) is a process-wide scope that is never cancelled (it is a singleton). No wake locks found |
| A response after the keyboard closed must not touch dead views | DONE | Keyboard does not use the server; local jobs are cancelled in `SafeKeysIme.kt:157` |
| Room stores settings and anonymous counts only | DONE | `data/Entities.kt` (settings, hashed mute ids, daily counts); no text field |

### Product behavior

| Requirement | Status | Evidence |
|---|---|---|
| Reuse `AlertPolicy` throttling | DONE | `NotificationMonitorService.kt:51`, `ChatScreenMonitorService.kt:159` |
| Escalated MEDIUM: stronger alert, not an emergency | DONE | `NotificationMonitorService.kt:73-74`, `ChatScreenMonitorService.kt:178-188` |
| HIGH self-harm: no humor, hotlines first, existing help flow; server suggestions never replace the help flow | DONE | `ServerMerge.kt:65-69` (HIGH carries no suggestions); `detection/DangerGuide.kt:68-77` (ERAN 1201 first); `ChatScreenMonitorService.kt:186` |
| Co-Pilot suggestions in Hebrew as returned; no rewrite, no preface | DONE | `ServerMerge.kt:95` (trim only); `AlertActivity.kt:148-157` ("ניסוח N" is only a card title) |
| Honest status in settings, no message data | DONE | `SettingsActivity.kt:298-309` |

## 9. Tests and verification

| Requirement | Status | Evidence |
|---|---|---|
| Unit test: severity and score mapper | DONE | `test/.../detection/ServerMergeTest.kt` (`severityMapping_serverLowIsBenign`, `serverMediumUsesServerScoreAndSuggestions`) |
| Unit test: unknown-value handling | DONE | `VerdictParserTest.unknownSeverityRejected`, `outOfRangeOrMissingScoreRejected`, `ServerMergeTest.unknownCategoriesGiveNothing` |
| Unit test: redactor (Hebrew, English, mixed, obfuscated phones and emails, long text) | PARTIAL | `RedactorTest` covers them, obfuscated email `(at)`/`(dot)` is tested (`RedactorTest.kt:27`); Hebrew-letter obfuscation is not covered |
| Unit test: deduplicator | DONE | `ServerSupportTest.guard*` |
| Unit test: circuit breaker | DONE | `ServerSupportTest.breaker*` |
| Unit test: never downgrade a local HIGH | DONE | `ServerMergeTest.localHighIsNeverDowngraded` |
| Unit test: fallback for each failure type (offline/DNS, refused, timeout, TLS, 4xx, 5xx, 429, malformed, unexpected severity, score out of range, missing/extra fields) | PARTIAL | Via the `FailureReason` loop and `SafeKeysApiClientTest`; no real TLS-failure test and no real DNS-failure test (only generic `OTHER`/`UNREACHABLE` paths) |
| Fake `SafeKeysApi`; local mock web server | DONE | `HybridClassifierTest.kt:30-35` (FakeApi); `SafeKeysApiClientTest.kt:19` (MockWebServer) |
| Existing tests still pass | DONE (from artifacts) | `app/build/test-results/testDebugUnitTest/*.xml`: `RuleClassifierTest` 27, `Stage4DetectionTest` 21, `Stage5HebrewTest` 22, `IncomingAdvisorTest` 7, `AlertPolicyTest` 12, 0 failures. Not re-run by me |
| `./gradlew testDebugUnitTest` and `assembleDebug` run and pass | UNVERIFIED (artifacts only) | Results XML and `app/build/outputs/apk/debug/app-debug.apk` are newer than the newest source file, so they probably reflect the current code. I did not run Gradle |
| Anything not run is reported | PARTIAL | `PROGRESS.md` lists the gaps, but no final report |
| Manual test checklist written at the end (backend start, `adb reverse`, benign, MEDIUM insult, HIGH threat, three mild insults / escalation, server off mid-use, airplane mode, incognito, consent off, reset) | MISSING | `MANUAL_TESTS.md` has no server scenarios: only 13.1 (INTERNET permission) and 16.5 (airplane mode, which says "everything works"). No `uvicorn`, `adb reverse`, escalation or reset steps (grep) |

## 10. Definition of done

| # | Item | Status | Evidence |
|---|---|---|---|
| 1 | With server and consent on, alerts, suggestions and emergency flow come from its response | PARTIAL | Code path exists and is unit-tested with fakes. Emergency flow uses the server's severity but the local `DangerGuide` content, not the response's hotlines (section 6). Never run end to end (`PROGRESS.md` says so; I cannot verify it) |
| 2 | Server off / consent off / incognito / muted: local-only or sends nothing | DONE | Tests listed in section 7 |
| 3a | No message text in logs | DONE | Section 12 |
| 3b | No message text in Room or any file | DONE | `data/Entities.kt`; `ConversationRegistry.kt` is in memory only; scan in section 12 |
| 3c | Privacy texts match what the app does | PARTIAL | Match the code and backend; they differ from the SPEC sentence ("not stored"), see section 7. Also `PrivacyTexts.kt:17-18` says the server does not write to disk, which I verified for the backend code only (not for uvicorn or OpenAI) |
| 4 | All unit tests pass and the debug build assembles | UNVERIFIED (artifacts only) | See section 9 |
| 5 | Final report with: files added/changed; extra decisions; open items; backend change requests; what was not verified | MISSING | No final report file exists. `PROGRESS.md` has a short list (not a report): no list of files, no extra decisions, no consent open item |

## 11. Backend change requests listed

| Item | Status | Evidence |
|---|---|---|
| `category` field | DONE (already exists) | `backend/schemas.py:89` |
| `direction` | UNVERIFIED | `PROGRESS.md:15` only |
| `message_id` | UNVERIFIED | `PROGRESS.md:15` only |
| Auth token and HTTPS for future hosting | UNVERIFIED | `PROGRESS.md:15` only |
| Max text length in the schema | UNVERIFIED | `PROGRESS.md:15` only |

## 12. Read-only scan: does anything write message text to disk, logs or telemetry?

### Android app (`app/src/main`)

| Place | Result | Evidence |
|---|---|---|
| Logs | Clean | The only `Log.` call: `network/SafeKeysApiClient.kt:84` prints path, status and ms. No `println`, `printStackTrace`, Timber, Logger |
| Files | Clean | The only `File` use: reading the optional `dictionary_extra.txt` (`detection/ClassifierProvider.kt:63-90`); no write to disk |
| Room | Clean | `data/Entities.kt`: settings, hashed muted ids, daily counts. No text |
| SharedPreferences | Clean | Only the debug server URL (`network/ServerSupport.kt:29-39`) and legacy mute ids (`data/AppState.kt:122-129`) |
| Memory only | OK | `ConversationRegistry.kt` keeps `suggestions` (server text, not the incoming message) in RAM; `RecentMessageGuard` keeps only hashes |
| Clipboard / share | By user action | `alerts/HelpActions.kt:34-38,26-33`: copies a suggested reply when the user taps. Not the incoming message |
| `Detection.matchedTerms` | Clean | `detection/RuleClassifier.kt:102` fills it with dictionary labels (`hits.map { it.label }`), per the comment at `Detection.kt:15-17`; I did not trace what `label` can contain for pattern hits |
| Crash/analytics SDKs | None | `app/build.gradle.kts` |
| Android system | Outside scope | The a11y/notification services read text from other apps in memory; nothing persists it |

### Backend (`safekeys-ai/backend`, read only)

| Place | Result | Evidence |
|---|---|---|
| App logs | Clean | `main.py:291-296` logs `conversation_id`, severity, escalation; `main.py:318` logs id and count; `agents.py:131,139` log only the exception class name |
| Disk / DB | Clean | `grep open(\|write\|sqlite\|pickle\|json.dump` finds nothing outside tests; `memory.py:1-4` RAM only |
| Telemetry | Clean | `telemetry.py:4-5`; `TelemetryStore.record_event` has no text parameter; tokens go through an allow-list (`schemas.py:19-33,67-76`); `RedactionProof.message_text_stored` must be false (`schemas.py:117-119`) |
| In-memory text | Held (by design) | `memory.py:386-405,476-501`: up to 10 texts per conversation, 15 min TTL, until reset |
| Text leaves the machine | Yes, to OpenAI | `agents.py:213-253` sends the transcript to `gpt-4o-mini` via `ChatOpenAI`. The OpenAI side retention is outside this code (the app's texts say so) |
| Possible indirect leaks (not proven) | UNVERIFIED | (a) If the environment sets LangSmith/LangChain tracing variables, LangChain would send prompts to a third party; the code has no guard (`grep tracing\|langsmith` finds nothing). (b) An unhandled exception inside `/analyze` (`main.py:281-290` re-raises) prints a server traceback via uvicorn; I could not verify whether exception messages from the LLM libraries can include prompt text. (c) uvicorn's default access log carries only the request line. (d) The `/analyze` request validation error (HTTP 422) echoes the input in the response body, not in logs |
| `Claude outputs/` folder | Not code | `SafeKeys_server_integration_prompt.md`, `SafeKeys_server_integration_summary.docx` (not opened) |

## Summary of what is not DONE

- MISSING: group vs private conversation id collision handling; reset on "forget/delete conversation" and a "delete all data" action (neither exists); Hebrew-letter obfuscation in redaction; the server section of the manual test checklist; the final report.
- PARTIAL: hotlines/emergency fields from the response are not used by the UI; sensitivity setting has no effect on server MEDIUM; `direction` not prepared in the DTO; 4 s interactive timeout; message_id naming; max length is the client's own; privacy wording differs from the SPEC sentence; redaction-failure path untested; niqqud/newline/TLS/DNS tests; duplicate local-HIGH alerts across layers; single probe after breaker back-off; known-ids reset limited to the current process; cleartext config shared with release; the process-wide scope in `HybridClassifier`; few commits.
- UNVERIFIED: that the backend was not modified; test/build results (artifact timestamps only, not re-run); backend change requests as an actual report; backend indirect leak paths.
