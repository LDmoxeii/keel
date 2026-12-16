## Summary

-

## Target Branch

- [ ] `master`

## Change Type

- [ ] Code, build, scripts, workflow, tests, fixtures, or templates
- [ ] Documentation-only
- [ ] Repository governance or GitHub configuration

## Issue Hierarchy

- Parent: N/A - explain why this is a standalone change
- Direct issue: N/A - explain why no Child/Standalone Issue owns this PR or write `#124`
- Closing target: N/A - explain why no issue is closed or write `Closes #124`

Use `Parent: #123` and `Direct issue: #124` for a child PR. Use `Closing target: Closes #124` only when this PR completes that Direct issue. Intermediate PRs keep the same Direct issue, use a reasoned closing `N/A`, and may write `Refs #124` elsewhere.

## Acceptance IDs

- A1

Use acceptance IDs from the Parent/Child Issue or spec. If none apply, write `N/A - <reason>`.

## Capability Impact

<!-- 引用确认时的 brief；未留原判写 none - 原因，不能按最终差异倒填。 -->
- Forecast:

<!-- 只填实际涉及或原先预计会改的职责。预计 modified / unchanged / unplanned；没有原判用 unknown。 -->
| Responsibility | Expected | Actual | Evidence | Reason |
| --- | --- | --- | --- | --- |

## Shared Contracts

- Name the descriptors, registries, canonical models, schemas, tasks, artifacts, or governance contracts touched. Use `N/A - <reason>` only when no shared contract applies.

## Propagation Closure

<!-- 逐来源核查 analyze.ps1 的 Relations，结论和证据相同的消费者可用逗号合并。 -->
<!-- 实际 modified / verified-no-change / not-run。注明具体变化和依据；预判有出入时说明原因。 -->
| Source | Consumers | Expected | Actual | Evidence | Reason |
| --- | --- | --- | --- | --- | --- |

## Composition Evidence

- State cross-module/cross-slice checks and the accepted `origin/master` lineage evidence. For an isolated PR, use `N/A - <reason>`.

## Sibling Slice Responsibility

- State what remains in sibling Child Issues/PRs. For a standalone change, use `N/A - standalone change because <reason>`.

## Audit Focus

- Tell reviewers which assumptions, boundaries, negative cases, and compatibility claims require independent scrutiny.

## Verification

- [ ] Full Gradle check: `./gradlew check`
- [ ] Focused tests:
- [ ] Capability contract validation: `./.agents/skills/keel-development/scripts/validate-capability-contract.ps1`
- [ ] Static validation:
- [ ] Not run because:

## Full Gradle Skip Reason

If all changed paths are documentation, repository governance, or Skill-only paths, list the paths that allow CI to skip the full Gradle check. Otherwise use `N/A - full Gradle required`.

-

## Related Spec Or Plan

-

## Agent Review

- [ ] Requested as non-blocking advisory review
- [ ] Not requested because:

## Release Note

-
