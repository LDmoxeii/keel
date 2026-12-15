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
- 完成时间: 2026-12-15T23:15:21+08:00
- 摘要: 渲染错误有定位且不回显正文，捕获到的写盘故障保留上一轮有效状态。

## 验收

| 编号 | 结果 | 来源 | 验收项 | 原因 |
| --- | --- | --- | --- | --- |
| A7 | passed | brief.md | 模板诊断：在内置及扩展模板的解析、导入收集和最终求值环节构造失败，定位到可得的操作、来源、模板、模块角色、产物及原因，不回显模板正文、敏感值或无关绝对路径。明确必填值缺失不得静默生成残缺源码；可选缺省与 use(FQN) 仍正常。 | 内置与扩展的解析、导入收集及最终求值均有正反测试，空必填拒绝，正常可选和 use 保持可用。 |
| A8 | passed | brief.md | 可恢复写入：规划、渲染或边界检查失败不先清除上轮有效结果。注入中途写盘失败，核对产物、清单、锁和诊断；同输入恢复重试等价于正常执行，变更输入或手写代码后不把半成品当基线。保留显式合并冲突、路径保护及手写内容，失败不误推进锁。 | 以清单和锁被占用触发真实中途失败，与规划、路径失败分别核验产物、pending 指针与锁；同输入、改输入和手写保护、冲突与历史重放通过。五组 500 项无跳过。 |

## 检查

| Agent 报告的检查 | 结果 | 执行与证据 | 验收项 | 执行原因 |
| --- | --- | --- | --- | --- |
| ./gradlew.bat --max-workers=2 --offline :generator:keel-generator-renderer-pebble:test :generator:keel-generator-core:test :regeneration:keel-regeneration:test | passed | 子树根目录；各模块 build/test-results/test/：123 + 229 + 16，0 失败、0 跳过。RenderFailureTest 在基线上两项失败，候选覆盖 design 与 addons 模板语法、use 导入、第二遍求值、脱敏、必填与可选；FilesystemArtifactExporterTest 及 ModelAddonRegenerationTest 覆盖预检、实际 I/O 故障、增删改与清单回滚、保留并发手改、旧纯基线恢复和输入/手写变化后重试。 | A7, A8 | — |
| ./gradlew.bat --max-workers=2 --offline :tooling:keel-cli:test --tests "*Cli*Test" --tests "*TemplateOverrideTest" --tests "*ScaffoldTest" | passed | 子树根目录；tooling/keel-cli/build/test-results/test/：28 项通过，0 跳过。parity 覆盖 --verbose 诊断和退出码、缺类名不落盘、普通文件阻断 views 和目录占用 schema.sql、换模板重试与干净生成哈希一致，未创建锁。 | A7, A8 | — |
| ./gradlew.bat --max-workers=2 --offline :tooling:keel-gradle-plugin:test --tests "*PipelinePluginTest" --tests "*KeelRegenerationTest" --tests "*KeelGenerateParityTest" --tests "*AddonInputOwnershipFunctionalTest" --tests "*KeelAgentSnapshotFunctionalTest" --tests "*EndpointHandlerCompileFunctionalTest.model route changes*" | passed | 子树根目录；tooling/keel-gradle-plugin/build/test-results/test/：104 项通过，0 跳过。复用 C1 AddonInputOwnershipFunctionalTest：规划与模板失败不清除前次结果，Agent 失败计划不报 fresh；Windows 拒绝替换受管根清单和 keel.lock，核对产物、清单、pending 指针、锁字节不变，解除占用后 CLI、Gradle、Agent 与 update 成功。覆盖显式冲突/接纳、路径保护、重放和过期路由清理。 | A7, A8 | — |
| 子树根目录：:keel-development:exportCapabilityContractFacts；.agents/skills/keel-development/scripts/analyze.ps1 -Base 2f5866d533552cf9f0b8d310170a1f131359758b 与 validate-capability-contract.ps1；git diff --check 2f5866d533552cf9f0b8d310170a1f131359758b HEAD | passed | build/keel/capability-contract-facts.json 校验通过。Generator、AgentFacts 和公开文档已同步；分析计划复用渲染诊断，不改变分析器语义及下游 Skill 操作。差异检查通过，子树干净。 | A7, A8 | — |
| 候选 c43cb6c8 独立复核 | passed | 核对 c43cb6c8，检查 OutputBatch 的预检、暂存、逆序恢复和保留修改，Pending 与 lock 的发布顺序、Gradle 旧目录延迟处理及 Pebble 异常投影，git diff --check 通过。不承诺强杀、断电时的跨目录原子性。 | A7, A8 | — |

### Builder 报告的证据

以下为 Builder 报告，不等同于 Runtime 检查凭据或独立验收结果。


## 阻塞项

_无。_

## 风险与跳过的工作

_未报告风险。_

## 之前的迭代

_没有之前的迭代。_



## 结论

渲染错误有定位且不回显正文，捕获到的写盘故障保留上一轮有效状态。
