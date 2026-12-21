# PROGRESS - server integration (branch feature/server-classifier)
`./gradlew -q testDebugUnitTest assembleDebug` passes (242 tests, 0 failures). SPEC.md.txt renamed to SPEC.md.
## Done
- network/: SafeKeysApiClient (OkHttp), ServerModels, VerdictParser, Redactor, ServerSupport (ServerGate, CircuitBreaker, RecentMessageGuard)
- detection/: HybridClassifier, ServerMerge, ClassifierProvider.hybrid(); Detection extended with defaulted fields
- Services call hybrid.analyzeIncoming; keyboard uses local classify() only
- Manifest INTERNET + network_security_config; consent page + settings switch; reset on mute/forget/incognito/consent off
- Unit tests added: ServerMergeTest (mapper, never downgrade local HIGH), VerdictParserTest, RedactorTest (+TextLimits), ServerSupportTest (breaker, dedupe, URL rules, gate: consent/incognito/mute), SafeKeysApiClientTest (MockWebServer: 429/4xx/5xx/malformed/oversize/read timeout/unreachable), HybridClassifierTest (gate closed sends nothing, keyboard never calls server, fallbacks per failure type, breaker, dedupe, reset), PrivacyTextsTest, NoServerFromKeyboardTest (source guards: keyboard has no network code, logs carry no text, no secrets)
- Hebrew privacy texts centralised in settings/PrivacyTexts.kt: say text goes to SafeKeys server AND OpenAI, held in temporary server memory; no "anonymous" / "not stored" claims (guarded by test). README updated to match.
## Still open
- Redaction-throws path is not unit-tested (Redactor.redactOrNull returns null; no injection point in HybridClassifier)
- Names are not redacted (known limitation, stated in the consent text)
- Not run: ConsentActivity flow on a device; AlertActivity/AlertPolicy vs new score scale; real end-to-end over USB (adb reverse tcp:8000 tcp:8000)
- MANUAL_TESTS.md only lightly updated
- Backend change requests: auth token header + HTTPS if reachable beyond localhost; max text length in schema; category/direction/message_id
