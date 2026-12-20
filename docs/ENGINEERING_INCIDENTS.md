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

## 2026-12-21 — incomplete repository audit

The reporting assistant inspected only the default branch and incorrectly treated the absence of SQLite changes there as absence of implementation. PR #2 was opened on 2026-12-20 at 21:40:34 UTC (2026-12-21 02:40:34 UTC+05:00). Branch `microcore/g1-2-sqlite`, head `4695c490467e3f7e938ad95e486f88b4f49dfb41`. CI run `50683594840` completed successfully. The raw pull request endpoint reports open, unmerged, mergeable, clean. A separate metadata wrapper returned a conflicting mergeable flag; do not silently ignore inconsistent evidence. The earlier statement that the implementation agent had produced no results is withdrawn.

Corrective audit procedure: inspect default branch, working branches, open pull requests, exact head SHAs and associated CI before assessing progress. Distinguish implemented in a branch, tested, merged and deployed. Report unknown executor activity as unknown, not as failure. No merge or source-code change performed by this correction.

## 2026-12-21 — corrective audit and rule revision 1.1

Scope: development and reporting process, repository branches, open PRs, CI and existing engineering documentation. Not a full security or source-code review.

Evidence:
- main before this audit: 465a6b7fcfb813e01d8f2ec3d7543e3910c, CI 50684294157 successful.
- G1.2 implementation: microcore/g1-2-sqlite, 4695c490467e3f7e938ad95e486f88b4f49dfb41, PR #2 open, CI 50683594840 (PR) and 50683591966 (push) successful. Eight changed files including storage implementation, tests and Cargo.lock. No merge or real two-node execution demonstrated.
- Legacy draft PR #1 and branch test/scion-manifest-bootstrap-p13-20261020 remain from 2026-10-20. Their failed run 39475474368 does not describe MicroCore readiness. Previous claim of complete repository cleanup was therefore too broad; main was cleaned, not the entire repository.
- PR #2 mergeability reports varied: earlier clean/true versus unknown/null during this audit; metadata wrapper also previously returned false. Current integration readiness remains unconfirmed until checked against current target head. Do not infer conflict or no conflict.
- Main architecture document still carries its original planning-status sentence. PR #2 already modifies that document; do not introduce competing edits.
- Initial process rules required verification in principle but omitted a concrete all-branch/PR audit, evidence scope, and separate merge state. Reporting assistant failed to apply even the original verification requirement.

Action: AGENTS.md revision 1.1 committed as aafa26c9ffc4257d11c072e9f134d5c8a1d3af2b. Adds rules 13–20 and minimal reporting format. Corrective changes are documentation-only. The owner of reporting defects remains the reporting assistant.

Open items: verify adoption by active executor; verify actual automation states with the authoritative task manager when available; resolve legacy PR/branch separately; check PR #2 integration against current main when authorized; test two independent nodes after storage integration. No new agents, schedules, code changes or merge performed. Exact times of earlier chat errors are not independently available; do not fabricate them. Corrective rules implemented in repository; sustained compliance not yet demonstrated.

## 2026-12-21 — owner model not persisted

The reporting assistant repeatedly returned proposed architecture text and a handoff draft instead of updating the authorized architecture contract. The owner challenged this. Corrective action: ARCHITECTURE.md commit fe6d28e817cf5d9540a7efb09057531b91520d27 and ECOSYSTEM.md commit 447464294a7860f230296596d360877a1c4b4f95 preserve the owner block/chain model, P0 order and comparative research. Future approved documentation changes require actual write and readback, not a draft described as completed. No implementation branch was modified; executor adoption is not confirmed. Do not infer that a repository document was delivered as a message to the executor.
