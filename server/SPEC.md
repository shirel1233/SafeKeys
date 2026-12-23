# System Specification: SafeKeys AI — Backend (`to-spec`)

**Triage Label:** `ready-for-agent`

**Source:** `SafeKeys_AI_Spec-v2.pdf` (historical). **Canonical spec for this repo:** this file ([`SPEC.md`](./SPEC.md)).

**Scope:** Backend only (`server/` — Python FastAPI + LangGraph + OpenAI)

## Problem Statement

The SafeKeys AI Android client performs fast local filtering and PII redaction on-device, but it requires a real-time, context-aware AI service to detect multi-step manipulation, grooming patterns, social exclusion, sarcasm/humor, and escalating risk across recent messages—without ever persisting personal message content to disk or a database. The backend must orchestrate specialized AI agents quickly (targeting 400–800 ms latency), return structured JSON responses, and feed anonymous real-time telemetry to the live judging dashboard. The client may send both **incoming** lines (from others) and **outgoing drafts** (from the keyboard); the backend labels speakers and scores each appropriately.

## Solution

A stateless **Python FastAPI + LangGraph** backend powered by **OpenAI (`gpt-4o-mini`)** that:

* **Maintains Volatile Short-Term Memory Only:** Holds up to the last **10 messages** per conversation strictly in volatile RAM (each line: anonymized text + speaker **role**), automatically purged after **15 minutes** of inactivity or via `POST /reset` (zero-data retention; zero database writes).

* **Runs a 3-Agent Conditional Graph (LangGraph):**

  * **Pattern Agent:** Evaluates a labeled transcript (**Peer** = someone else, **You** = the teenager’s draft). Scores harm directed at the user (peer lines) and harmful outgoing drafts (user lines). Outputs structured JSON with severity (`LOW`, `MEDIUM`, `HIGH`) and risk score (`0.0–1.0`).

  * **Co-Pilot Agent:** Runs on `MEDIUM` and `HIGH`. Returns exactly 3 short, natural, non-preachy alternatives in teen-friendly Hebrew: if the latest line is **You**, three softer **outgoing** phrasings; if **Peer**, three short **replies** the user could send back.

  * **Guardian Agent:** Runs on `HIGH` to confirm an emergency alert is required. The HTTP layer records anonymous telemetry after a successful analysis; Guardian does not write message text or telemetry directly.

* **Minimizes Latency & Cost:** Terminates the graph immediately (`END`) on `LOW` risk messages below `0.4`.

* **Exposes Clean HTTP Contracts:** Provides `/analyze`, `/telemetry`, and `/reset` endpoints with interactive Swagger documentation at `/docs`.

### Client expectations (implemented in the Android app, not this repo)

* Send `role: "peer"` for notification and screen-layer incoming messages; `role: "user"` for keyboard drafts. Omit `role` only when intended as `peer` (default).

* Use a stable hashed `conversation_id` per chat so incoming and outgoing lines share the same RAM window when the client can resolve the active conversation.

## User Stories

 1. As the Android client, I want to send an anonymized message payload to `/analyze` (with optional `role`), so the backend evaluates its risk level in the context of the recent conversation.

 2. As the Android client, I want the backend to retain the last 10 anonymized messages per conversation in RAM only (text and role per line), so multi-step escalation (e.g., flattery → isolation → secrecy → intrusive request) can be detected accurately across peer and user lines.

 3. As a privacy-conscious user, I want all in-memory conversation windows to be automatically purged after 15 minutes of inactivity or when the client calls `/reset`, with zero persistence to any database or disk.

 4. As the Android client, I want the `Pattern Agent` to return structured JSON containing a severity level (`LOW`, `MEDIUM`, `HIGH`) and a confidence score (`0.0–1.0`), so the client can reliably decide what UI to display.

 5. As a user joking or using sarcasm with friends, I want the `Pattern Agent` to distinguish between humor and genuine harm—while maintaining strict sensitivity for self-harm—to minimize false positives.

 6. As the system operator, I want the LangGraph workflow to terminate immediately (`END`) when the risk score is below `0.4` (`LOW`), so response times and OpenAI token costs stay low.

 7. As a user receiving or writing a `MEDIUM` risk message (`0.4–0.79`), I want the `Co-Pilot Agent` to generate 3 short, natural, non-preachy alternatives—replies when the latest line is from a peer, softer outgoing phrasings when I am drafting a message.

 8. As a user facing repeated minor insults, I want 3 `LOW` messages within 10 minutes in the same conversation to be flagged as an escalation and elevated to a more prominent alert.

 9. As a user facing a `HIGH` risk message (`0.8` and above: threat, extortion, sexual harassment, request for photos from a minor, or self-harm), I want both `Co-Pilot` and `Guardian` agents to execute, returning an emergency trigger for the client's full-screen danger UI (hotlines 105 / 1201 / 100 / 101).

10. As the Android client, I want to call `/reset` to immediately clear a conversation's volatile RAM window when needed (e.g., demo reset or chat close).

11. As the live judging Web dashboard, I want to consume anonymous data from `/telemetry` showing real-time risk escalation graphs, threat classifications, and proof of PII redaction without exposing any personal text.

12. As a developer testing the backend, I want Swagger UI enabled at `http://127.0.0.1:8000/docs`, so I can test the full agent graph end-to-end without running the Android app.

## Implementation Decisions

### Tech Stack & Runtime

* **Language & Framework:** Python 3.11+, FastAPI, Uvicorn (`uvicorn main:app --reload --port 8000` from `server/`).

* **AI Orchestration:** `langgraph`, `langchain-openai`, OpenAI `gpt-4o-mini` via `OPENAI_API_KEY` loaded from `.env`.

* **No Database:** Strict Zero-Data Retention. All conversation state lives in volatile RAM only.

### Module Structure (`server/`)

* `main.py` — FastAPI app initialization and HTTP endpoints (`/analyze`, `/telemetry`, `/reset`); telemetry recording after successful analysis.

* `agents.py` — LangGraph Pattern, Co-Pilot, and Guardian; system prompts; conditional routing; labeled transcript formatting.

* `schemas.py` — Frozen HTTP request/response models, enums (`Severity`, `MessageRole`, `ThreatCategory`), thresholds, graph I/O types.

* `memory.py` — Thread-safe RAM conversation windows (10-message cap, 15-minute TTL, escalation LOW timestamps).

* `telemetry.py` — In-memory anonymous aggregates for `/telemetry` (no message text APIs).

* `requirements.txt` — Python dependencies.

* `.env` — Stores `OPENAI_API_KEY` (not committed).

### API Contracts

* **`POST /analyze`**

  * Accepts JSON: `conversation_id` (string), `text` (anonymized; PII tokens such as `[PHONE]`, `[LOCATION]`), optional `role` (`peer` | `user`, default `peer`).

  * Runs the LangGraph pipeline on the stored window plus the new line and returns structured JSON: severity (`LOW` | `MEDIUM` | `HIGH`), risk score (`0.0–1.0`), escalation status, threat category, and—when `MEDIUM` or `HIGH`—up to 3 suggested responses/alternatives plus emergency flag and hotlines on `HIGH`.

* **`GET /telemetry`**

  * Serves anonymous telemetry to the live Web dashboard: risk escalation timeline, threat category counts, and PII redaction proof logs (no raw message content).

* **`POST /reset`**

  * Clears the volatile RAM message buffer for one `conversation_id` or all active buffers.

### Agent Architecture & Conditional Routing (LangGraph)

| Agent | Trigger Condition | Responsibility |
| ----- | ----- | ----- |
| **Pattern Agent** | Every `/analyze` call | Analyzes up to 10 labeled lines in RAM (**Peer** / **You**). Detects multi-step escalation, bullying, shaming, sarcasm/jokes (strict self-harm sensitivity), peer- vs user-authored harm. Outputs severity and risk score (`0.0–1.0`). |
| **Co-Pilot Agent** | `MEDIUM` (`0.4–0.79`) and `HIGH` (`≥ 0.8`) | Exactly 3 Hebrew alternatives: outgoing phrasings when latest is **You**; reply suggestions when latest is **Peer**. |
| **Guardian Agent** | `HIGH` (`≥ 0.8`) only | Confirms emergency handling; response includes emergency flag and hotlines. Anonymous `/telemetry` event is written by the HTTP layer, not by Guardian. |

### Severity Thresholds & Escalation Logic

* **LOW (`< 0.4`):** LangGraph immediately routes to `END` (early termination to save latency and tokens).

* **Escalation Rule:** 3 `LOW` Pattern outcomes from the same conversation within 10 minutes promote that turn to `MEDIUM` with escalation flag and Co-Pilot suggestions (does not force `HIGH`).

* **MEDIUM (`0.4–0.79`):** Routes to `Co-Pilot Agent`.

* **HIGH (`≥ 0.8`):** Routes to `Co-Pilot Agent` and `Guardian Agent` in parallel. Returns emergency alert flag (for client hotlines 105 / 1201 / 100 / 101).

* **Target Latency:** 400–800 ms per request (achieved via `gpt-4o-mini` and early graph termination).

### Security & Privacy Constraints

* **Stateless / Zero-Data Retention:** No message content is written to disk, logs, or databases.

* **Volatile Memory TTL:** Conversation window capped at 10 messages per conversation and automatically purged after 15 minutes of inactivity or on `/reset`.

* **PII Assumption:** Input text is pre-redacted on the client (`[PHONE]`, `[LOCATION]`, etc.); the backend must still avoid storing or echoing raw sensitive data in telemetry.

## Testing Decisions

Guiding principle: Verify external API and agent graph behavior end-to-end (E2E) through HTTP contracts rather than internal implementation details.

1. **Swagger / HTTP API seam (`http://127.0.0.1:8000/docs`) and automated tests:**

   * Verify `LOW` benign messages trigger immediate early termination (`END`) without invoking `Co-Pilot` or `Guardian`.

   * Verify `MEDIUM` messages invoke `Co-Pilot` and return 3 short, non-preachy alternatives.

   * Verify `HIGH` messages invoke both `Co-Pilot` and `Guardian`, flag the emergency trigger, and appear anonymously in `/telemetry`.

   * Verify **escalation detection**: sending 3 `LOW` messages within 10 minutes in the same conversation triggers escalation.

   * Verify **memory reset & TTL**: calling `/reset` clears the conversation window immediately; windows expire after 15 minutes.

   * Verify **PII redaction integrity**: tokenized inputs (`[PHONE]`, `[LOCATION]`) stay out of `/telemetry` payloads.

   * Verify **`role`**: omitted `role` defaults to `peer`; explicit `"user"` is stored and passed to the graph; mixed peer/user windows on one `conversation_id`.

## Out of Scope

* **Android mobile client:** Kotlin IME, accessibility screen reader, notification listener, on-device redaction (`Redactor`), settings/consent UI, and full-screen danger UI. (Client behavior is specified only under “Client expectations” above.)

* **Live Web dashboard UI:** Frontend rendering of the judges' analytics dashboard (only the `/telemetry` backend contract is in scope).

* **Database / persistent storage:** Zero database integration (no PostgreSQL, SQLite, or cloud persistence for messages).

* **Media processing:** Text-only analysis; no image, audio, or video processing.

* **External social network integrations:** No direct webhooks or scraping for WhatsApp, SMS, Telegram, Instagram, or TikTok.

## Further Notes

* **Local USB demo connectivity:** When testing against a physical Android device over USB, run `adb reverse tcp:8000 tcp:8000` so the device can reach `http://localhost:8000`.

* **Environment setup:** Ensure `OPENAI_API_KEY` is configured in `server/.env` before starting Uvicorn.