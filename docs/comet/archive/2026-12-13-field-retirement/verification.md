---
generated_from_state_version: 1
---

# Verification

## Current result

- Result: **Archived**
- Verification status: **Checks completed; result confirmed**
- Goal cycle: 1
- Iteration: 1
- Verifier attempt: 1
- Completed: 2026-12-13T18:04:36+08:00
- Summary: 独立复核 field-retirement，A20、A3 均通过。已对照父 brief、children.yaml、身份与扩展及 UoW 完整目标，核查候选相对基线的 103 个文件变更范围。候选删除通用字段机制，保留主键专属接纳、独立产物扩展与事务生命周期；本轮修复覆盖非 UUID7 主键引用和应用消息。后续映射、源码归属、官网迁移与总集成不计入本子任务。未修改工作树。

## Acceptance

| ID | Result | Source | Criterion | Reason |
| --- | --- | --- | --- | --- |
| A20 | passed | brief.md | 从模型、配置、规范模型、扩展发现、生成计划与产物、运行时和 Starter 中移除通用字段策略、字段目录、初始化/增强 SPI 及专用接线，不留双轨或换名包装。旧 managed、managedFields 和字段策略贡献不得被接受或静默忽略。验证独立产物扩展、内置 Validator、模板隔离及实际生成项目仍可用。 | 通用字段目录、策略、初始化和写前增强接线已移除，未发现替代通用机制。旧模型、配置与扩展均明确失败，独立扩展、Validator、模板隔离及实际生成项目仍有效。 |
| A3 | passed | brief.md | 不依赖通用字段目录，生成与自定义工厂均能完成强类型身份接纳。验证根 onCreate 前、子挂接前 UUID7 可用、合法预填保留、无效或篡改拒绝，以及调用者指定和数据库分配时点。验证 UoW 干净读取、仅子变化、取消新建、异常回滚、上下文还原和事件协同，不依赖旧增强阶段。 | 生成与自定义工厂共用身份接纳边界，根登记与回调前、子集合变更前完成接纳；合法预填保留，无效、缺失或篡改拒绝，写前仅校验。指定和数据库分配主键的引用与消息已由真实生成项目验证。UoW 覆盖干净读取、仅子变化、取消新建并丢弃事件、回滚、上下文还原和多轮事件排空。 |

## Checks

| Agent-reported check | Result | Execution and evidence | Acceptance | Why it ran |
| --- | --- | --- | --- | --- |
| 原生主键引用与规范模型回归 | passed | 复核 git diff d249308a HEAD 及 build/field-retirement-logs/ref3.log，离线 generator-core、source-model 测试成功。规范模型按聚合名解析主键，非 UUID7 引用校验 JDBC 和 Kotlin 存储类型。Assembler 的 13 项跳过未计为通过。 | A3, A20 | — |
| 真实生成项目编译与 JPA/H2 使用 | passed | 核查 first-web-jpa 的 IdentityCommands.kt、FirstSliceTest.kt 及 fresh.log、ref-proof.log。离线 :start:test --tests '*FirstSliceTest' 成功，build/ref-fresh/start/build/test-results/test 下 XML 为 1 项通过。实际验证 UUID7、指定 17L、数据库分配前为空及落库后引用、命令与查询。 | A3, A20 | — |
| 流水线扩展发现与 Validator | passed | 复核 ref-extension.log 和 CliPluginLoadingTest、PipelineExtensionLoaderTest XML，4+12 项全部通过，覆盖独立插件渲染、Validator、私有模板输入隔离、未知贡献与退役字段提供者拒绝。 | A20 | — |
| 复用字段退役及身份生命周期回归 | passed | 核查 verification.log、test-counts.json、reject-managed.log、reject-managedFields.log，1528 项零失败零错误，13 项跳过。旧键均按路径拒绝。核对 IdentityAdmissionTest、DefaultAggregateFactorySupervisorTest、OwnedEntityListTest、StrongIdUowRuntimeTest、JpaUnitOfWorkTest 和 ExecutionContextTest XML，均无失败或跳过；本轮修复未改 Runtime 或 Starter。 | A3, A20 | — |
| 提交与工作树检查 | passed | git rev-parse HEAD 与候选一致，git merge-base 2e5133ec HEAD 为指定基线，git diff --check 2e5133ec HEAD 返回 0，git status --short --branch 显示独立分支干净。 | A3, A20 | — |

### Builder-reported evidence

These are Builder reports, not Runtime check receipts or independent verification results.


## Blockers

_None._

## Risks and skipped work

_None reported._

## Previous iterations

_No previous iterations._



## Conclusion

独立复核 field-retirement，A20、A3 均通过。已对照父 brief、children.yaml、身份与扩展及 UoW 完整目标，核查候选相对基线的 103 个文件变更范围。候选删除通用字段机制，保留主键专属接纳、独立产物扩展与事务生命周期；本轮修复覆盖非 UUID7 主键引用和应用消息。后续映射、源码归属、官网迁移与总集成不计入本子任务。未修改工作树。
