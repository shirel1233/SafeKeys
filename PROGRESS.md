# PROGRESS - server integration (branch feature/server-classifier)
WIP. `./gradlew -q assembleDebug` passes (exit 0). Unit tests were NOT run.
## Done (exists and compiles)
- network/: SafeKeysApiClient (OkHttp), ServerModels, VerdictParser, Redactor, ServerSupport
- detection/: HybridClassifier, ServerMerge, ClassifierProvider.hybrid(); Detection extended with defaulted fields
- ChatScreenMonitorService and NotificationMonitorService call hybrid.analyzeIncoming
- Manifest INTERNET + network_security_config; BuildConfig SERVER_BASE_URL; okhttp + mockwebserver deps
- Consent: server page + switch in ConsentActivity, Hebrew privacy text, settings switch + status line
- /reset per conversation on mute/forget, incognito, consent off, delete-all
## Half done / needs checking
- ConsentActivity looks complete but was the last edit: verify the flow on a device (decline, alreadyAccepted)
- AlertActivity / AlertPolicy: escalation line and sensitivity vs the new score scale
- SafeKeysIme was edited: confirm the keyboard never calls the server
- README.md / MANUAL_TESTS.md only lightly updated
## Missing
- No new unit tests (network/, Redactor, HybridClassifier, ServerMerge, VerdictParser); existing tests not re-run
- Real end-to-end run over USB (adb reverse tcp:8000 tcp:8000)
- Final report items: backend requests (category, direction, message_id, auth/HTTPS), who consents, names not redacted
- Not verified: circuit breaker, dedupe window, max text length vs backend schema
