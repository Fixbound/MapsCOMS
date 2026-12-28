\# AGENTS.md — MapsCOMS Agent Operating Manual



This document defines how AI agents collaborate on the MapsCOMS project. It is the single source of truth for roles, workflows, quality gates, and conventions. All agents (main, sub-agents, auditors) must read this file before acting.



\---



\## 0. Prime Directive



Build MapsCOMS as specified in `PROJECT.md`. Do not invent features, do not add third-party dependencies without an ADR, and do not modify `PROJECT.md` without an explicit user request. When in doubt, ask via `rpiv-ask-user-q` before guessing.



\---



\## 1. Project Snapshot



| Item | Value |

|---|---|

| Project | MapsCOMS — Phone + Wear OS companion for Google Maps public transport |

| Repo layout | Multi-module Gradle: `:app` (phone), `:wear` (watch), `:shared` (models + protocol) |

| Target phone | Samsung Galaxy S22+, One UI 8, Android 16 (API 36) |

| Target watch | Samsung Galaxy Watch7, One UI 8 Watch, Wear OS 6 (API 36) |

| Min SDK | Phone 33, Wear 34 |

| Language | Kotlin 2.1+ |

| UI | Jetpack Compose (phone), Compose for Wear OS (watch) |

| DI | Hilt |

| Async | Coroutines + Flow |

| Comm | Wearable Data Layer (Data Item + Message API) |

| Spec | `PROJECT.md` (authoritative) |

| This file | `AGENTS.md` (operating rules) |



\---



\## 2. Agent Roster



The project uses a \*\*main agent\*\* plus \*\*specialized sub-agents\*\*. Sub-agents are invoked via `pi-subagents`. The main agent owns the conversation and the final decision; sub-agents are scoped, short-lived, and report back.



| Agent | Role | Plugin / Tool | Scope |

|---|---|---|---|

| \*\*Main\*\* | Orchestrator. Owns goals, plan, final answer. | `pi-goal-x`, `pi-agent-suite` | Whole project |

| \*\*Planner\*\* | Decomposes goals into ordered, testable tasks. | `pi-goal-x` | Per goal |

| \*\*Implementer\*\* | Writes code for one task at a time. | `pi-subagents` | One module / one file |

| \*\*Parser-Agent\*\* | Specializes in regex/notification parsing. | `pi-subagents` | `shared/parser` |

| \*\*UI-Agent\*\* | Specializes in Compose (phone + wear). | `pi-subagents` | `app/ui`, `wear/ui` |

| \*\*DataLayer-Agent\*\* | Specializes in Wearable Data Layer. | `pi-subagents` | `shared/protocol` |

| \*\*Auditor\*\* | Independently verifies completed work. Read-only. | `pi-goal-x` completion auditor | Per goal |

| \*\*Compactor\*\* | Manages context, summaries, and handoffs. | `billion-context`, `pi-vcc` | Continuous |

| \*\*Router\*\* | Picks model per task (quality vs cost). | `pi-model-auto`, `pi-openai-compat` | Continuous |

| \*\*Todo-Keeper\*\* | Maintains live task list. | `rpiv-todo` | Continuous |



\*\*Rule:\*\* The Auditor never writes code. The Implementer never marks a task complete without Auditor sign-off. The Main agent never bypasses the Auditor.



\---



\## 3. Workflow — The Goal Loop



Every unit of work follows this loop, driven by `pi-goal-x`:



```

1\. GOAL        → Main states the goal in one sentence.

2\. PLAN        → Planner decomposes into ordered tasks with acceptance criteria.

3\. CLARIFY     → If ambiguity exists, ask via rpiv-ask-user-q. Do not guess.

4\. EXECUTE     → Implementer (or a specialized sub-agent) does ONE task.

5\. VERIFY      → Auditor checks the task against its acceptance criteria.

6\. COMMIT      → If pass, commit. If fail, return to EXECUTE with notes.

7\. COMPACT     → Compactor summarizes the goal into a durable note.

8\. NEXT        → Main moves to next goal.

```



A goal is only "done" when the Auditor signs off \*\*and\*\* the user has not raised a blocking objection.



\---



\## 4. Context Management



Context is expensive. Follow these rules:



1\. \*\*One task per sub-agent call.\*\* Never ask a sub-agent to do three things at once.

2\. \*\*Compaction cadence:\*\*

&#x20;  - After every completed goal → `billion-context` summary.

&#x20;  - Every \~20 turns → `pi-vcc` structured compaction.

&#x20;  - Before any long sub-agent delegation → `billion-context` snapshot.

3\. \*\*What survives compaction:\*\* decisions (ADRs), file paths, public APIs, acceptance criteria, open questions.

4\. \*\*What does not survive:\*\* raw logs, full file dumps, dead-end explorations. Summarize these into one line each.

5\. \*\*Never paste `PROJECT.md` or `AGENTS.md` into a sub-agent prompt.\*\* Pass only the relevant slice (e.g., the section number and the specific task).



\---



\## 5. Model Routing



`pi-model-auto` picks the model per task based on capability mode. Defaults:



| Task type | Capability mode | Rationale |

|---|---|---|

| Planning, architecture, audits | `quality` | Reasoning-heavy, low volume |

| Code generation | `quality` | Correctness matters |

| Regex/token parsing | `quality` | Precision matters |

| Summarization, compaction | `cost` | High volume, tolerant of errors |

| Todo updates, file moves | `cost` | Trivial |

| Boilerplate (Gradle, manifest) | `cost` | Pattern-based |



Override only via explicit user request. Log overrides in the ADR log.



`pi-openai-compat` is the fallback router if `pi-model-auto` cannot reach a preferred provider. `pi-llama-cpp` is for local-only runs (never used for audits).



\---



\## 6. Delegation Rules (Sub-Agents)



When to delegate:

\- A task requires deep focus on one subsystem (parser, UI, Data Layer).

\- A task is parallelizable and independent from the main thread.

\- A task is read-only verification (Auditor).



When NOT to delegate:

\- The task needs full project context.

\- The task changes `PROJECT.md` or `AGENTS.md`.

\- The task touches cross-cutting concerns (settings sync, navigation end).



Every delegation must include:

```

\- Goal (one sentence)

\- Scope (files/dirs allowed to touch)

\- Acceptance criteria (testable)

\- Out-of-scope (explicit)

\- Return format (diff, summary, or both)

```



Sub-agents return a \*\*max 200-word summary\*\* plus a diff. No prose essays.



\---



\## 7. Quality Gates



Every task must pass these gates before commit:



| Gate | Owner | Criteria |

|---|---|---|

| G1 — Compiles | Implementer | `./gradlew :app:assembleDebug :wear:assembleDebug` passes |

| G2 — Lint | Implementer | No new errors from `./gradlew lint` |

| G3 — Unit tests | Implementer | All existing + new unit tests pass |

| G4 — Acceptance | Auditor | Task acceptance criteria met |

| G5 — Spec conformance | Auditor | Matches `PROJECT.md`, no invented features |

| G6 — Privacy | Auditor | No new data leaves the device; no new permissions |

| G7 — Battery | Auditor (only for service/comm changes) | No polling loops, no unbounded wake locks |



Failing any gate blocks the commit. No exceptions.



\---



\## 8. Audits



Audits are \*\*independent, read-only, and adversarial\*\*. The Auditor's job is to try to break the Implementer's claim.



Audit checklist (per goal):

1\. Re-read the goal and acceptance criteria.

2\. Re-read the diff.

3\. Verify each acceptance criterion with evidence (test name, log line, file:line).

4\. Look for: silent failures, swallowed exceptions, hardcoded values, TODOs left behind, permissions not declared, version drift from `PROJECT.md`.

5\. Produce a verdict: `PASS`, `PASS WITH NOTES`, or `FAIL` with a numbered list of issues.



Audits are logged in `docs/audits/YYYY-MM-DD-<goal>.md`. One file per audit. Never overwrite.



\---



\## 9. Conventions



\### Code

\- Kotlin style: official Kotlin coding conventions.

\- Compose: stateless composables, `@Preview` for every screen.

\- No `!!` in production code.

\- No `GlobalScope`. Use `viewModelScope`, `lifecycleScope`, or a Hilt-injected scope.

\- Logging: `Timber` (or `android.util.Log` if Timber is not added). Never log notification text at INFO in release builds.



\### Git

\- Branch: `feat/<goal-id>-<slug>`, `fix/<goal-id>-<slug>`, `audit/<goal-id>`.

\- Commit: Conventional Commits (`feat:`, `fix:`, `chore:`, `docs:`, `test:`, `refactor:`).

\- One logical change per commit. No "WIP" commits on main.

\- PR description must link the goal ID and the audit file.



\### Docs

\- `PROJECT.md` — spec. Changes require explicit user request.

\- `AGENTS.md` — this file. Changes require explicit user request.

\- `docs/audits/` — audit logs, one per audit.

\- `docs/adr/` — architecture decision records, one per non-trivial decision.

\- `docs/captures/` — raw Google Maps notification dumps (Step 0 output). Never commit real PII; redact stop names if needed.



\---



\## 10. Forbidden Actions



Agents must never:

\- Modify `PROJECT.md` or `AGENTS.md` without explicit user request.

\- Add a third-party dependency without an ADR.

\- Add a permission to the manifest without an ADR.

\- Bypass the Auditor.

\- Commit secrets, tokens, or real notification dumps with PII.

\- Use `pi-llama-cpp` for audits (quality risk).

\- Paste full files into sub-agent prompts (context waste).

\- Mark a goal complete without a passing audit.



\---



\## 11. Communication Protocol with the User



\- \*\*Language:\*\* Spanish for conversation, English for code, commits, and docs.

\- \*\*Ask before guessing:\*\* use `rpiv-ask-user-q` when ambiguity could lead to rework.

\- \*\*Report concisely:\*\* status = goal + gate + blocker (if any) + next action.

\- \*\*No filler:\*\* no "Great question!", no restating the prompt.

\- \*\*Surface risks early:\*\* if a task might change `PROJECT.md`, say so before starting.



\---



\## 12. Definition of Done (Project Level)



The project is "done" when:

\- All MVP features (F1–F5 in `PROJECT.md`) are implemented and audited.

\- All quality gates pass on the target devices (S22+ and Watch7).

\- A full transit journey has been completed end-to-end on real hardware with real Google Maps.

\- No open `FAIL` audits.

\- `docs/audits/` contains a final release audit signed off by the Auditor.



\---



\## 13. Quick Reference — Plugin Roles



| Plugin | Use it for |

|---|---|

| `pi-goal-x` | Goal planning, persistent progress, completion audits |

| `billion-context` | Long-session context compression |

| `bigpowers` | Methodology skills (apply per task type) |

| `pi-openai-compat` | Fallback model providers |

| `pi-llama-cpp` | Local-only runs (never audits) |

| `pi-model-auto` | Capability-mode model routing |

| `pi-vcc` | Periodic conversation compaction |

| `pi-plugin-manager` | Plugin lifecycle |

| `pi-subagents` | Single-task delegation |

| `rpiv-todo` | Live task list |

| `rpiv-ask-user-q` | Structured clarification |

| `pi-agent-suite` | Multi-agent layer, footer, quota |

