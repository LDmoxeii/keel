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
- 完成时间: 2026-12-15T23:53:45+08:00
- 摘要: 内置读模型专用链路退出，外部 Addon 通过公开机制在 adapter 生成可编译产物。

## 验收

| 编号 | 结果 | 来源 | 验收项 | 原因 |
| --- | --- | --- | --- | --- |
| A13 | passed | brief.md | 独立读模型：移除核心对 AggregateProjection 的专用注册、模板、任务和依赖注入。用外置 Addon 通过公开接缝在 adapter 生成并编译读模型；核对未启用、启用、输入变化和停用时的依赖、计划、Agent 证据、旧产物处理及手写保护；不改变普通 Query、仓储和写聚合。 | 检查独立 TestKit 消费夹具全生命周期。按文件证据清理，未知、已跟踪或被改动文件保留并提示；普通查询与写聚合无变化。旧参数明确失败。相关 531 项通过。 |

## 检查

| Agent 报告的检查 | 结果 | 执行与证据 | 验收项 | 执行原因 |
| --- | --- | --- | --- | --- |
| ./gradlew.bat --max-workers=2 --offline :tooling:keel-gradle-plugin:test --tests '*ReadModelAddonFunctionalTest' --tests '*PipelinePluginTest' --tests '*KeelRegenerationTest.sharedEntityMigratesFromGeneratedV2WithGradleAndCli' --tests '*AddonInputOwnershipFunctionalTest' --tests '*KeelAgentSnapshotFunctionalTest' --tests '*PipelineExtensionLoaderTest' --tests '*EndpointHandlerCompileFunctionalTest' | passed | Child 根目录，tooling/keel-gradle-plugin/build/test-results/test：70 通过、0 跳过。独立 TestKit 工程 tooling/keel-gradle-plugin/src/test/resources/functional/read-model-addon 通过 ServiceLoader、keelPipeline、内置公开 SPI 编译 adapter OrderCard；未启用→启用→未变 UP_TO_DATE→仅改 read-field.txt→停用。核对 class、源码集、编译依赖不变、计划、Agent 过期/刷新及能力、Query/Handler/仓储/写聚合原文、编辑/入库/未知文件保护、交错生成、旧配置 CLI 退出 2 和 Gradle/Agent 诊断、Windows 释放 JAR、历史重放/回滚、端点注册移除。 | A13 | — |
| ./gradlew.bat --max-workers=2 --offline :generator:keel-generator-core:test :generator:plan:keel-generator-plan-aggregate:test :generator:keel-generator-renderer-pebble:test :tooling:keel-cli:test --tests '*CliPluginLoadingTest' | passed | Child 根目录，相关模块 build/test-results/test：core 229、plan-aggregate 104、renderer-pebble 121、CLI 插件加载 7 全通过，0 跳过，含 Validator 和外置扩展渲染。 | A13 | — |
| ./gradlew.bat --max-workers=2 --offline :keel-development:exportCapabilityContractFacts -PcapabilityContractFactsOutput=build/keel/capability-contract-facts.json；analyze.ps1 -Base 1ce16ce84634209683f76bf9c325ca047bc0d4d4；validate-capability-contract.ps1、validate-current-runtime-facts.ps1、skill/scripts/validate-keel-skills.ps1 | passed | Child 根目录，以 build/keel/capability-contract-facts.json 为输入；能力、当前运行时和下游 Skill 校验通过。生产源码和导出事实无内置读投影 ID，直接影响 Generator、AgentFacts、Public Docs，复查 Analyzer、Skill。 | A13 | — |
| git diff --check 1ce16ce84634209683f76bf9c325ca047bc0d4d4 HEAD；git status --short --branch | passed | Child 根目录，候选差异检查通过，工作区干净。 | A13 | — |
| 候选 b6a3a246 独立复核 | passed | 核对 b6a3a246 的规划器、模板、任务及依赖注入删除，核对输入变化和停用后 class、Agent、依赖及保护断言；git diff --check 通过。手动搬入但无归属记录的旧源改为明确保留，不再默认按目录删除。 | A13 | — |

### Builder 报告的证据

以下为 Builder 报告，不等同于 Runtime 检查凭据或独立验收结果。


## 阻塞项

_无。_

## 风险与跳过的工作

_未报告风险。_

## 之前的迭代

_没有之前的迭代。_



## 结论

内置读模型专用链路退出，外部 Addon 通过公开机制在 adapter 生成可编译产物。
