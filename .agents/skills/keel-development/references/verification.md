# 核查变更影响

## 从实际差异确定审查范围

从仓库根目录运行 `./.agents/skills/keel-development/scripts/analyze.ps1`。默认从与 `origin/master` 的共同祖先检查暂存、未暂存和未跟踪文件。交付时用同一份事实和差异复现 CI 的范围：

```powershell
$dev = '.agents/skills/keel-development/scripts'
$facts = & "$dev/export-capability-contract-facts.ps1"
$diff = 'build/keel/changed-files.txt'
git -c core.quotePath=false diff --name-status --find-renames origin/master...HEAD | Set-Content $diff
& "$dev/analyze.ps1" -FactsFile $facts -ChangedFilesFile $diff
```

- `Matched` 标出路径首条命中的规则、归属及主题；`Tests` 单列模块测试。改名与复制检查两侧。未知生产路径应修正规则并补回归。随脚手架交付的测试模板是产品，不是框架自身的测试。
- `Responsibilities` 是实际职责名，`Direct` 是对应节点集合。Model、Contract、Generator、Regeneration、Runtime、Analyzer、CLI、Gradle 分别归属；AgentFacts、Public Docs、下游 Skill 与内部 Governance 分开。仅测试或变更回执不算产品修改。
- `Relations` 按来源列出沿依赖图可达的消费者，**包括自身也有改动的消费者**。逐项查实际语义，补上从源码、模板或使用说明发现的图外关系。影响图给出核查起点，不证明所有真实依赖或业务行为。

## 填写拉取请求

在 [PR 模板](../../../../.github/PULL_REQUEST_TEMPLATE.md) 的 `Forecast` 指向[设计预判](change.md)所在的 `brief.md`（归档后引用归档路径）或原始讨论链接。没有原判写 `none - 原因`，预计列用 `unknown`，不倒填。对照原文确认漏掉的预期修改；脚本不解析自然语言。

1. `Capability Impact` 按实际职责写摘要。直接命中填 `modified`；原先预计要改而最终没改的职责也保留，说明原因。其余不凑行。
2. `Propagation Closure` 用 `Source` 和 `Consumers` 对照具体变化。相同判断和依据的消费者可用英文逗号合并。一个来源有多项独立变化时，在证据中分别说明；已分主题的来源不能互相抵消。没有直接职责或关系时，对应表只留表头和分隔行，说明测试等实际范围。
3. 预计列用 `modified`、`unchanged` 或 `unplanned`（原判未覆盖）。实际列用 `modified`、`verified-no-change` 或 `not-run`。每项写变化及可定位证据；预计不改且核实无需改算命中。新增、减少、判断变化或未执行才需写原因。未执行写明缺口，不算已验证；偏差本身不阻断。
4. 本地 `validate-pr-body.ps1`、[创建脚本](../../../../scripts/create-pr.ps1) 与 CI 复用同一分析。显式输入需成对传 `-FactsFile $facts -ChangedFilesFile $diff`；省略时按当前工作树分析，不能代替其他分支。文本检查只验证覆盖和声明一致性，评审仍须核对预判、语义和验证记录。

例如 #245 的直接职责只有再生成，CLI 与 Gradle 变更的是消费测试。#253 的 Skill 已为值对象修改，不能因此省略实体创建对 Skill 的影响。以下是这两类关系的填写示意，不代表历史 PR 做过这些预判：

| Source | Consumers | Expected | Actual | Evidence | Reason |
| --- | --- | --- | --- | --- | --- |
| Regeneration | CLI, Gradle | unchanged | verified-no-change | 冲突返回契约不变；CliExitCodeTest、KeelRegenerationTest 通过 | |
| Generator/value-object | Skill | modified | modified | tactical-carriers.md 补充金额类型用法 | |
| Runtime/entity-creation | Skill | unchanged | not-run | 尚未核实实体接纳时机与使用说明 | 本次只核对了金额类型 |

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
