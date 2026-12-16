---
generated_from_state_version: 1
---

# 验证

## 当前结果

- 结果: **已归档**
- 验证情况: **已完成检查，验证结果已确认**
- 目标周期: 1
- 迭代: 1
- 验证器尝试次数: 1
- 完成时间: 2026-12-15T22:28:35+08:00
- 摘要: 声明文件参与增量、计划与历史基线，输出在渲染前检查唯一归属。

## 验收

| 编号 | 结果 | 来源 | 验收项 | 原因 |
| --- | --- | --- | --- | --- |
| A1 | passed | brief.md | 扩展本地输入：用真实消费夹具仅修改、移除和恢复已声明文件，核对 Gradle 任务、CLI 计划身份、旧计划与 Agent 新鲜度。变化不能误报最新，缺少必需输入须指出扩展和文件，未变输入保留增量收益。发现及只读检查不执行规划或访问在线服务。 | 真实扩展修改、移除、恢复 local.txt，增量命中与强制结果、CLI 身份、历史重放、Agent 新鲜度相互印证；缺失时定位 first/alpha 与文件。 |
| A2 | passed | brief.md | 确定性与唯一归属：用真实 ServiceLoader 对调扩展与贡献顺序，等价输入的有效计划、诊断及渲染不变。不同声明者命中同一规范化输出路径时，即使采用 OVERWRITE 也要在写盘前报告路径及双方身份；计划、执行、Agent 结论一致。保留已有显式顺序、SPI 版本、命名空间及重复 ID 检查。 | 真实双向 ServiceLoader 与贡献顺序对照计划、渲染和诊断；OVERWRITE 同路径不写入，Agent 拒绝旧冲突计划。SPI 与重复 ID 检查保留。 |

## 检查

| Agent 报告的检查 | 结果 | 执行与证据 | 验收项 | 执行原因 |
| --- | --- | --- | --- | --- |
| gradlew.bat --max-workers=2 --offline --console=plain :generator:keel-generator-api:test :generator:keel-generator-agent:test :generator:keel-generator-core:test --tests "*DefaultPipelineRunnerTest" --tests "*OnlyEngineValidatorAddonProviderTest" :regeneration:keel-regeneration:test --tests "*ModelAddonRegenerationTest" :tooling:keel-cli:test --tests "*CliPluginLoadingTest" --tests "*CliRenderTest" --tests "*CliDeterminismTest" :tooling:keel-gradle-plugin:test --tests "*AddonInputOwnershipFunctionalTest" --tests "*PipelineExtensionLoaderTest" --tests "*PipelinePluginTest" --tests "*KeelAgentSnapshotFunctionalTest" --tests "*LocalInputStateTest" --tests "*KeelGenerateParityTest" --tests "*KeelRegenerationTest.clean replay*" --tests "*KeelRegenerationTest.CLI and Gradle replay*" --tests "*KeelRegenerationTest.regeneration fixture*" --tests "*KeelRegenerationTest.render is deterministic*" --tests "*KeelRegenerationTest.preflight*" | passed | cwd=D:/code/only-workplace/keel/.worktrees/complete-keel-engineering-foundation-input-ownership。六模块 build/test-results/test/TEST-*.xml 合计 204 项，失败、错误、跳过均为 0。修复前真实消费夹具复现改文件仍 UP_TO_DATE、服务换序改变计划；修复后 AddonInputOwnershipFunctionalTest 4 项覆盖增量、缺失与恢复、禁止只读 plan、旧计划新鲜度、CLI render 与 GenerationInputs 指纹、拒绝错误 accept 和 HEAD 重放、真实 ServiceLoader 双向换序、OVERWRITE 规范化冲突、旧计划重复目标、Agent invalid/unknown。DefaultPipelineRunnerTest 覆盖变换后 SKIP 冲突和命名空间，PipelineExtensionLoaderTest 保留重复 ID、SPI 校验。 | A1, A2 | — |
| analyze.ps1; validate-capability-contract.ps1; validate-keel-skills.ps1; git diff --cached --check | passed | cwd=D:/code/only-workplace/keel/.worktrees/complete-keel-engineering-foundation-input-ownership。基于 build/keel/capability-contract-facts.json 检查 Generator、Analyzer、AgentFacts、Public Docs、Skill，无剩余传递项；能力契约、下游技能及候选差异检查通过。 | A1, A2 | — |
| 候选 72d82f6d 独立复核 | passed | 检查实际候选 19 文件差异和 git diff --check，复核 DefaultPipelineRunner 变换过滤后、渲染前的路径校验及 PlanInputs 与 CLI 本地输入采集、只读快照不调用 plan 的反例；对照六模块 204 项通过。 | A1, A2 | — |

### Builder 报告的证据

以下为 Builder 报告，不等同于 Runtime 检查凭据或独立验收结果。


## 阻塞项

_无。_

## 风险与跳过的工作

_未报告风险。_

## 之前的迭代

_没有之前的迭代。_



## 结论

声明文件参与增量、计划与历史基线，输出在渲染前检查唯一归属。
