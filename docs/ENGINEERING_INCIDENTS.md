# Engineering incident log

## 2026-12-21 — execution and reporting defects

Owner of corrective actions: reporting assistant, not the implementation agent.

| Observed defect | Corrective rule | Verification |
| --- | --- | --- |
| Repository write access reported unavailable without a fresh tool check | Discover tools and verify access before claiming a blocker; distinguish permissions from actual successful writes | Record tool result or exact error |
| Repeated plans/status reports substituted for implementation when implementation was authorized | Complete a bounded change when assigned; do not duplicate another executor's work | Commit and relevant test result, or precise blocker |
| Automation reconfiguration remained unexecuted | Never report a task as enabled, disabled or created without authoritative confirmation | Actual automation IDs and states; otherwise unknown |
| Absence of new commits attributed to organizational causes without evidence | Report observed repository state separately from executor state and root cause | Commit history and CI; unknown causes remain unknown |
| Implementation, compilation, tests and operational readiness blurred | Distinguish implemented, built, tested, released, production-verified | Evidence for each status and its exact commit |
| Reporting responsibility shifted toward another executor | Own errors explicitly; do not infer another executor's activity from silence | Correct inaccurate prior reports and preserve clear assignment boundaries |

The corrective rules are process requirements, not evidence that execution problems have been resolved. Do not create a separate service, agent, queue, scheduler or mandatory approval gate for this log. Update it only for meaningful verified incidents. No application code is changed by this entry.
