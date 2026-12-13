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

在这个仓库中，开始处理需要改动或调查的任务前，如果可能存在活跃 Comet workflow，把当前用户请求传入只读探针：`comet resume-probe . --stdin --json`。

- 如果用户通过宿主明确调用任意 Comet Skill（例如 `@comet`、`/comet`、`@comet-native` 或 `/comet-hotfix`），显式调用优先于本恢复协议；不要运行 resume probe，直接进入被调用的 Skill。
- 如果用户通过宿主明确调用的是非 Comet 的 Skill 或斜杠命令，任务意图已由该调用明确：不要运行 resume probe，直接执行该 Skill。
- 如果你正在 Comet 流程内（包括正在等待用户回复你在流程中提出的问题），不要运行 resume probe；把这类回复（例如方案/选项选择）当作当前 change 的继续，直接按用户的选择推进。
- 选择工作流时，只信任返回的 `workflow`、`skill` 和 `entrySource`。不得扫描或切换另一套 workflow。
- 返回 `auto_resume` 时，简短说明选中的需求，进入 `nextCommand` 指向的永久入口，并沿用 `resume` 中的工作区和下一步。已有信息足够时直接使用，缺少当前动作详情时再查状态。
- 返回 `ask_user` 时，优先采用已有的 `resume.question` 和选项。提出一个具体问题后等待答复。
- `reasonCode: ambient-resume-confirmation-required` 表示发现了相关 change，但本会话尚未确认进入。展示名称和阶段，询问本次是否继续该流程；收到确认后直接加载返回的 `skill`，无需再次扫描。拒绝时按普通任务处理，保留原 change、selection、批准和阶段写入约束。
- 如果当前请求未明确调用 Comet Skill，且 probe 返回 `out_of_scope` 或 `none`，不要进入 Comet workflow。
- `out_of_scope` 或 `none` 只表示不要因为这个新请求进入 Comet workflow；它绝不表示要暂停或退出一个已在进行的 Comet 流程。
- 如果配置或状态无效且没有 `nextCommand`，停止并报告原因；不要猜测另一个 workflow。
- 不能只因为存在 active change 就把无关任务挂到该 change。Native 的未提交改动由 Native 入口检查，不由探针自动归因。
</comet-ambient-resume>
