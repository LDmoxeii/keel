# Keel Agent Guide

Keel 是面向人机协作的工程开发框架。先明确当前任务是**开发框架**还是**使用框架**。

## Entry

- 开发、维护、审查本仓库：打开 [keel-development](.agents/skills/keel-development/SKILL.md)，按 [routing.yaml](.agents/skills/keel-development/routing.yaml) 选择本次任务最小路由。只读咨询不创建分支、Change 或交付物。
- 下游业务项目才使用 [keel-authoring](skill/keel-authoring/SKILL.md)，按其 [操作路由](skill/keel-authoring/routing.yaml) 读取 manifest 和所需 section；不把业务项目流程套到框架上。
- 仅在实际操作 Issue 时加载 [issue-governance](.agents/skills/issue-governance/SKILL.md)。正式变更使用 Comet Native；不得接手无关 Run。恢复当前工作以最新主线、相关 Issue、当前 Change 和 [已接受契约](docs/comet/specs/) 为准，不执行归档计划。
- 产品取舍见 [PRD](docs/keel/keel-product-family-positioning.md)。Spec 可先于实现；对外支持范围只以当前生产行为、事实与验证为据。

## 写入前

1. 运行 `git status --short --branch` 和 `git branch --show-current`，包括提交、推送和创建 PR 前。保护已有更改；master 仅只读。
2. 新建隔离工作树：从当前 `origin/master` 使用 `./.agents/skills/keel-development/scripts/prepare.ps1 -NewBranch fix/<name> -Worktree <path>`；可用 `-WhatIf` 预检。已有分支运行同一脚本不带参数。脚本与 PR 共享分支白名单，优先于宿主默认前缀。文档和审计也不例外。
3. 变更按 [影响核查](.agents/skills/keel-development/references/verification.md) 检查直接和传递影响。仅在授权交付时经 [scripts/create-pr.ps1](scripts/create-pr.ps1) 向 master 创建 PR，不绕过仓库脚本。

<comet-ambient-resume>
<!-- Managed by Comet. Edits inside this block may be replaced by comet init/update. -->
<!-- Contract: comet.resume_probe.v2 -->

## Comet Ambient Resume

In this repository, before starting work that may need code changes or investigation, pass the current user request to the read-only probe when a Comet workflow may already be active: `comet resume-probe . --stdin --json`.

- If the user explicitly invokes any Comet Skill through the host (for example, `@comet`, `/comet`, `@comet-native`, or `/comet-hotfix`), that explicit invocation takes precedence over this resume protocol; do not run the resume probe, and enter the invoked Skill directly.
- If the user explicitly invokes a non-Comet skill or slash command through the host, the task intent is already explicit in that invocation: do not run the resume probe, and execute the invoked skill directly.
- If you are already inside a Comet flow (including while waiting for the user to answer a question you asked in that flow), do not run the resume probe; treat replies such as option picks as continuation of the current change and proceed directly with the chosen option.
- Trust only the returned `workflow`, `skill`, and `entrySource` when choosing the workflow. Do not scan or switch to the other workflow.
- For `auto_resume`, name the selected change and enter the permanent entry in `nextCommand`. Use the worktree and next step in `resume`. Query status if you need more detail about the current action.
- For `ask_user`, use `resume.question` and its choices when available. Ask one concrete question and wait for the reply.
- `reasonCode: ambient-resume-confirmation-required` means a related change was found, but this session has not confirmed entry. Show its name and phase and ask whether this request should continue that workflow. After confirmation, load the returned `skill` directly without scanning again. If declined, handle the ordinary request while preserving the original change, selection, approvals, and phase write constraints.
- If the current request did not explicitly invoke a Comet Skill and the probe returns `out_of_scope` or `none`, do not enter the Comet workflow.
- An `out_of_scope` or `none` result only means do not enter the Comet workflow for this new request; it never pauses or exits a Comet flow that is already in progress.
- If configuration or state is invalid and `nextCommand` is absent, stop and report the reason; do not guess another workflow.
- Never attach unrelated work merely because an active change exists. The Native entry inspects uncommitted work; the probe does not attribute it automatically.
</comet-ambient-resume>
