# 核查变更影响

## 从实际差异确定审查范围

从仓库根目录运行 `./.agents/skills/keel-development/scripts/analyze.ps1`。默认以当前分支与 `origin/master` 的共同祖先为基线，检查工作区中已暂存、未暂存和未跟踪的文件。要复用持续集成（CI）的差异清单，可用 `-ChangedFilesFile` 传入 `git diff --name-status` 的输出文件。

| 输出字段 | 用途 |
| --- | --- |
| `Matched` | 查看每个路径命中的规则及归属依据。发现漏判时修正规则，补充正例和反例，不要用“不适用”掩盖遗漏。 |
| `Direct` | 确认本次差异直接涉及哪些能力或投影。 |
| `Review` | 沿契约依赖关系找出还需审查的下游影响。进入审查范围不代表必须改动代码。 |

任何契约变化都要检查全部直接和传递影响。例如，运行时变化不能只检查生成器和分析器。还要根据实际语义判断是否影响没有直接编译依赖的调用方。

## 填写拉取请求

每个拉取请求（PR）都要逐项填写六行影响说明，给出具体证据或理由。以下英文名称和状态值须与仓库模板一致：

- 产品能力：运行时（`Runtime`）、生成器（`Generator`）、分析器（`Analyzer`）。
- 下游投影与操作入口：智能体事实（`AgentFacts`）、公开文档（`Public Docs`）、下游开发技能（`Skill`）。
- 直接命中填 `modified`（已修改），传递影响经核实无需改动填 `verified-no-change`（已验证无需修改）。只有不受影响的项目才能填 `not-applicable`（不适用）。

## 事实来源

从生产描述符、注册表、任务注册、产物与输出契约、智能体快照分区定义中提取可枚举的事实。不要另写一份任务、提供方、分区或输出清单。

`AgentFacts` 由生产契约和当前项目的观测结果生成。公开文档和下游开发技能只说明当前支持的行为与边界，不能反向生成事实。历史背景保留在 Git、发布说明、变更日志、迁移资料、GitHub 议题或归档设计中。

遇到模块改名、职责迁移或命令选项变化时，优先检查用户实际会到达的入口。用 `git grep` 查旧标识时区分当前定位、使用示例与历史记录。把仍需跟随代码的定位改为可校验的相对链接；若[项目记忆](change.md)仍指向旧位置，先核对分支，别把尚未集成的布局当成全局现状。

## 执行检查

先导出当前能力事实，再用同一份结果检查依赖图和各项投影。按[交付规则](delivery.md)可跳过完整 Gradle 检查的轻量变更，仍须完成以下检查。本地与 CI 共用这些 PowerShell 7 命令：

```powershell
$dev = '.agents/skills/keel-development/scripts'
$facts = 'build/keel/capability-contract-facts.json'
& "$dev/export-capability-contract-facts.ps1" -OutputFile $facts
& "$dev/validate-capability-contract.ps1" -FactsFile $facts
& "$dev/validate-current-runtime-facts.ps1" -FactsFile $facts
& ./skill/scripts/validate-keel-skills.ps1 -FactsFile $facts
& "$dev/test-development.ps1" -FactsFile $facts
& "$dev/test-capability-contract.ps1" -FactsFile $facts
& "$dev/test-pr-workflow.ps1"
```

修改传播规则或算法时，运行 Gradle 任务 `:keel-development:test`，穷举三个节点的全部有向图与起点集合。

`test-development.ps1` 在可找到 Lean 时会自动运行[传播证明](../proofs/Impact.lean)。也可单独执行 `& "$dev/test-propagation-proof.ps1" -FactsFile $facts`，用 `-Lean` 指定可执行文件。已在 Lean 4.36.0 上验证，无需 Mathlib。

证明逐一检查 Kotlin 导出的起点，确认结果恰好包含沿给定依赖边可达的节点（不含起点自身）。它不能判断依赖图是否漏掉了真实的业务关系。
