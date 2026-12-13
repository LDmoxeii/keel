# 需求跟踪与正式变更

## 在哪里记录什么

| 载体 | 记录内容 |
| --- | --- |
| GitHub 议题（Issue） | 需要长期跟踪的需求意图、优先级、依赖、负责人和处理状态。目标完整且已获授权的变更可以直接实施，无需先建议题。 |
| 父议题 | 总体目标、验收项编号、子议题清单、依赖关系和整体验收进度。 |
| 子议题或独立议题 | 可单独审查、合并的工作。进入实施后，通常对应一次 Comet 变更和一个实现该变更的拉取请求（PR）。 |
| 当前 Comet 变更 | 在设计阶段（`Shape`）明确本次目标、详细规格与验收方式，执行中记录验证证据。不要把整份变更规格再抄进议题。 |
| 已归档变更与 `docs/superpowers/` | 保留设计背景和历史证据，不作为待办清单。 |

父议题通常通过多个短期变更完成。跨 PR 的依赖由父议题跟踪，不用一个长期运行的 Comet 变更替代。关闭父议题前，确认所有必需子项都已完成，并在同一条已接受的 `origin/master` 提交历史上验证组合结果。

## 区分目标、实现与验收

- `docs/comet/changes/<change>/specs/**` 描述当前变更的完整目标行为。归档（`Archive`）后，以 `docs/comet/specs/**` 中已接受的能力契约为准。
- 正式契约可以先于实现。未决想法留在议题中；目标已接受但暂缓实施时，保留议题跟踪优先级和状态。判断当前版本实际支持什么，要核对生产代码导出的事实、测试、`AgentFacts` 和公开文档。
- 只读审计可在 `master` 上进行。需要保存审计记录或 Comet 产物时，从最新 `origin/master` 创建独立工作树，使用短期 `docs/*` 分支。
- 审计要区分已核实的现状、已接受的目标、实现进度和可独立执行的工作项。只有变更简报和验证记录都明确写出本次只确认规格、实现尚有何差距时，才可先归档规格。
- 通过 PR 将已接受的审计结论和正式契约合入 `master`。不要把审计分支留作后续集成分支，也不要在公开文档、`AgentFacts` 或下游开发技能中把未实现目标写成现有能力。
- 每项可独立合并的实现都从最新 `origin/master` 开始，使用自己的 Comet 变更。只有契约本身变化时才修改规格；实施（`Build`）、验证（`Verify`）、归档后，代码和证据一起合入。

## 查找历史决策与验收证据

查源码归属、事务或交付取舍时，从[历史资料索引](../../../../docs/history/README.md)定位设计动机和验收证据。换机后先从 Git 恢复这些依据；本机项目记忆可帮助检索，但不会随工程克隆恢复。

检索已有结论时，先按能力和问题查找同一条记录。新证据推翻旧判断时，修正原记录并指向依据，不追加相互矛盾的结论。团队需要继承的决定写在对应契约或开发指南，记忆只保留检索线索。个人偏好和其他项目的私有背景不写入仓库。

不能用当前变更列表代替 Git 归档清单。Comet 0.5.9 的 `native status` 在本仓库只列出第四版归档，直接查询第三版时即便退出码为零也可能返回 `phase: invalid`。查不到历史结论时，按变更名运行[归档检查脚本](../scripts/inspect-archive.ps1)，再读对应目录的 `brief.md` 和 `verification.md`，不要启动旧变更。

默认只读 `HEAD`，也可用 `-Revision` 指定快照。#240 起，归档的 `runtime/` 不再跟踪。克隆仓库可以获得已提交的简报和验收报告，不能据此断言报告引用的回执也在当前版本。

```powershell
$inspect = './.agents/skills/keel-development/scripts/inspect-archive.ps1'
$archives = @(& $inspect)
$archives | Where-Object { $_.MissingDocuments.Count }
$archives | Where-Object { $_.MissingReceipts.Count } | Select-Object Name, MissingReceipts

# 对同一归档分别检查当前树和 #240 之前的树，不把旧证据计入当前版本。
$name = 'issue-115-generator-semantics-refresh'
& $inspect -Name $name
$old = & $inspect -Revision 36198f84 -Name $name
$old.TrackedReceipts | ForEach-Object { git show "36198f84:$_" }
```

- `MissingDocuments` 表示简报或验收报告缺失。`ReceiptReferences` 是报告直接引用的回执路径；其中仅 `TrackedReceipts` 随所选快照保存，`MissingReceipts` 未随该快照保存。`Missing` 汇总两类缺失。
- 只有本机文件、或仅旧版本有回执时，都不能声称当前快照有回执。浅克隆缺少历史提交时应明确说明无法核查。文件存在也不代表验收可重放，更不证明未完成的归档事务可以恢复。

## 换机或更换工作树

随 Git 保存项目配置、受管技能、规则和路由运行文件。记忆操作见[按需使用与记录记忆](../../comet/reference/memory.md)。`.codex/hooks.json` 含当前检出的绝对路径，只在本机生成。进入目标工作树后先运行 `comet doctor . --scope project --json`，检查 Codex 技能、规则、路由版本和受管 Hook，不能只看退出码。

已获项目更新授权时可在目标工作树运行以下命令，再检查 Git 差异和诊断结果。不要把另一个工作树的 Hook、个人记忆或运行目录复制进仓库。

```powershell
comet update . --scope project --platform codex --current-project --skip-self-update --yes
comet doctor . --scope project --json
```

## 恢复工作

- **继续原主线**：优先核对用户点名的议题或变更；否则结合实时议题、当前变更、正式契约和最新 `origin/master` 确认要继续的工作，不依赖静态清单。
- **开始或恢复实施**：有目标议题时先重读，再对照当前契约和主线进入或恢复 `Shape`。仓库现状或用户新决策改变了范围时，先更新设计。不要直接执行历史计划或归档变更。
- **排除实际项目的接入障碍**：先读对应接入契约，不能把单个项目的临时解决办法直接变成框架通用规则。
- **初始化项目**：使用 `keel new` 或手动建立工程结构。不要恢复已退役的 `bootstrap`。
