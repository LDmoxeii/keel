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
- 完成时间: 2026-12-16T00:03:16+08:00
- 摘要: 统一按需校验模块根；本地可生成与独立制品可消费分别取证。

## 验收

| 编号 | 结果 | 来源 | 验收项 | 原因 |
| --- | --- | --- | --- | --- |
| A11 | passed | brief.md | 模块根：比较 SchemaArtifactPlanner、DesignModuleRootResolver、ValueObjectArtifactPlanner，收敛相同规则，保留必要差异。验证单模块空根、多模块合法路径、缺角色、绝对与越界路径；同语义诊断一致，合法产物路径、归属和编译结果不变。 | 三个规划器族复用同一校验。单模块、缺角色、绝对和越界路径均有对照；正反斜杠与点段按实际输出路径比较，金额样例及结构漂移对照通过。 |
| A12 | passed | brief.md | 契约边界：对照独立 contract、契约与实现混用、单模块、无契约产物、缺必要角色及反向依赖。普通生成和独立消费分开判断；核实 Gradle 依赖及独立消费端编译，不引入提供方实现，保留轻量 API。CLI、Gradle、Agent 对未验证项不得报通过。 | 独立 TestKit 消费方编译并检查编译和运行类路径；提供方反向依赖、混用、隐藏轻量 API 和无契约场景对照通过。普通计划不冒充独立发布。 |

## 检查

| Agent 报告的检查 | 结果 | 执行与证据 | 验收项 | 执行原因 |
| --- | --- | --- | --- | --- |
| 子树根 ./gradlew.bat --max-workers=2 --console=plain :generator:plan:keel-generator-plan-aggregate:test :generator:plan:keel-generator-plan-types:test :generator:plan:keel-generator-plan-design:test :generator:keel-generator-config:test :generator:keel-generator-core:test :generator:keel-generator-agent:test :tooling:keel-cli:test --tests "*CliRenderTest" --tests "*CliExitCodeTest" --tests "*WebJpaScaffoldTest" :tooling:keel-gradle-plugin:test --tests "*ContractBoundaryFunctionalTest" --tests "*EndpointHandlerCompileFunctionalTest" --tests "*PipelinePluginTest" --tests "*KeelAgentSnapshotFunctionalTest" --continue | passed | BUILD SUCCESSFUL。三个规划器族、配置、核心、CLI、Agent 与 Gradle 入口。DefaultPipelineRunnerTest 直接传入异向分隔符、点段和相邻不同目录；CliRenderTest 核对合法输出及越界、缺角色和混用。插件四类 52 个测试无跳过，含 EndpointHandlerCompileFunctionalTest 契约和适配器编译。 | A11, A12 | — |
| 子树根 :tooling:keel-gradle-plugin:test --tests "*ContractBoundaryFunctionalTest"（上述 Gradle 执行中的 TestKit 检查） | passed | ContractBoundaryFunctionalTest 两例通过。keelPlan --check-contract-dependencies 按实际目录 nested/api 定位 :contract，检查 java-api/java-runtime；拒绝单模块、混用、未映射、隐藏轻量 API 以及 implementation/runtimeOnly 反向依赖，无契约不追加门槛。:contract:publish 仅写测试临时 Maven 仓库，tooling/keel-gradle-plugin/src/test/resources/functional/contract-consumer 单独 :compileKotlin 与 :checkConsumption 成功，编译、运行类路径含契约和 keel-contract-api，不含提供方实现。普通计划和 Agent 未报告独立消费通过。 | A12 | — |
| 子树根 generator/examples/value-binding/check.ps1 | passed | 通过。build/billing-d1e04c36 中 CLI 与 Gradle 计划及路径、值对象与聚合、转换器归属、:domain:compileKotlin、BillingTest、JPA、再生成和结构漂移对照通过。 | A11 | — |
| 子树根 ./gradlew.bat --max-workers=2 --console=plain :tooling:keel-cli:test --tests "*ContractVerificationTest" :tooling:keel-gradle-plugin:test --tests "*KeelRegenerationTest" --tests "*EndpointHttpBindingFlowFunctionalTest" --continue | passed | BUILD SUCCESSFUL。ContractVerificationTest；KeelRegenerationTest 48 项及 EndpointHttpBindingFlowFunctionalTest 1 项无跳过，核对再生成、HTTP 绑定运行和分析投影。 | A11, A12 | — |
| 子树根 .agents/skills/keel-development/scripts/{export-capability-contract-facts,analyze,validate-capability-contract}.ps1；skill/scripts/validate-keel-skills.ps1；git diff 5d672461 HEAD --check | passed | analyze -Base 5d6724611378b13d04097c3aba5eca384c078694，直接涉及 Generator、Analyzer、AgentFacts、Public Docs、Skill，无额外传递项。能力与技能验证、差异检查均通过。Runtime/Analyzer 逻辑未改，实际编译、HTTP 运行与 Flow 用例复核。 | A11, A12 | — |
| 候选 b5b9f8c0 独立复核 | passed | 检查 b5b9f8c0 模块根及角色映射、Gradle API/runtime 变体与独立消费测试，确认 nested/api 不是按模块目录名猜测。git diff --check 通过。实测 Windows 和测试 Maven 仓库。 | A11, A12 | — |

### Builder 报告的证据

以下为 Builder 报告，不等同于 Runtime 检查凭据或独立验收结果。


## 阻塞项

_无。_

## 风险与跳过的工作

_未报告风险。_

## 之前的迭代

_没有之前的迭代。_



## 结论

统一按需校验模块根；本地可生成与独立制品可消费分别取证。
