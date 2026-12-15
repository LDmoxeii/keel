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
- 完成时间: 2026-12-15T23:22:35+08:00
- 摘要: 作用域、领域值与显式技术映射已贯通生成、持久化和受管结构核验。

## 验收

| 编号 | 结果 | 来源 | 验收项 | 原因 |
| --- | --- | --- | --- | --- |
| A10 | passed | brief.md | 聚合值对象：保持 Bill.total 为 Money，显式选择独立的 JSON 持久化映射，单一领域定义贯通生成、编译、JPA 存取、DDL 视图与再生成。无映射时纯值对象仍可用；需要存储时准确指出缺少映射的使用位置，不能默认 JSON、退化为标量或覆盖手写行为。 | 核对 Bill::Money、Refund::Money、shared::Money 分离，手写与库类型按全名引用；切片换序和生成物对照一致，非法越域、重复、歧义和错绑同名类型分别诊断。 |
| A9 | passed | brief.md | 类型作用域：两个聚合分别拥有同名 Money，显式共享单一定义，已有手写或库类型可按确定身份引用且不被接管。验证装配和生成换序确定、歧义、越域和重复定义定位；计划、实际输出与证据一致。 | 真实消费样例分离 storage 切片，缺映射定位到 Bill.total，不默认 JSON。DDL 建表、Hibernate 验证、跨事务读回和带手写行为再生成均通过。 |

## 检查

| Agent 报告的检查 | 结果 | 执行与证据 | 验收项 | 执行原因 |
| --- | --- | --- | --- | --- |
| 受影响模块回归 | passed | 子树根目录：./gradlew.bat --max-workers=2 --offline --no-configuration-cache :model:keel-model-schema:test :model:keel-model-loader:test :model:keel-model-view:test :generator:source:keel-generator-source-model:test :generator:keel-generator-core:test :generator:plan:keel-generator-plan-types:test :tooling:keel-cli:test --tests '*KeelEvidenceTest' --tests '*KeelVerificationIrTest' :generator:plan:keel-generator-plan-aggregate:test :generator:keel-generator-renderer-pebble:test :generator:keel-generator-api:test :generator:keel-generator-agent:test --tests '*AgentSnapshotCodecTest' --tests '*AgentSnapshotServiceTest' --tests '*AgentHashingIdentityTest' :analyzer:keel-analyzer-verification:test。BUILD SUCCESSFUL；12 模块 build/test-results/test/*.xml 共 604 项，失败、错误、跳过均为 0。TypeScopeTest、ModelValueBindingTest 覆盖换序与重放、歧义及来源、越域、重复定义与路径冲突、FQN 冒用、映射缺失与旧共享声明。日志 build/final-tests.log。 | A9, A10 | — |
| 独立消费工程：同名类型、计划和源码核验 | passed | 子树根目录：pwsh -File generator/examples/value-binding/check.ps1。两个局部 Money 与一份共享 Money 同时使用；切片互换后 CLI 路径及字节一致，Gradle keelPlan 与实物、CLI L2 证据对照；原生 Discount 与 Instant 仅引用。keel verify 无漂移；故意将 Quote.price 改用另一同名 Money，退出 5 并明确报告两个 FQN，随后还原。日志 build/billing.log；本次样例 build/billing-a83ec021，计划 build/billing-a83ec021/build/keel/plan.json。 | A9 | — |
| 独立消费工程：显式 JSON、再生成和 JPA 存取 | passed | 同一脚本 generator/examples/value-binding/check.ps1 以 billing.model.yaml 和 storage.model.yaml 分离声明和绑定。缺映射 render 退出 2，定位 aggregates.Bill.fields.total.type 与 persistence.Bill::Money；纯 Quote 无转换器。增加 memo 后保留手写 Money.label 和 Discount，重复更新稳定。独立工程执行 keelPlan :domain:test --tests '*BillingTest'，Kotlin 编译成功，使用 CLI DDL 建 H2 表，Hibernate validate，写入后检查 JSON 列并跨事务重读 BigDecimal、共享值及可空字段。build/billing-a83ec021/domain/build/test-results/test/TEST-example.billing.BillingTest.xml：1 项通过。仅验证显式 JSON 和 H2；相邻行竞争修改仍需显式处理合并冲突。 | A10 | — |
| 影响核查与差异检查 | passed | 子树根目录：git diff --cached --name-status > build/c6-files.txt；./.agents/skills/keel-development/scripts/analyze.ps1 -ChangedFilesFile build/c6-files.txt。直接影响 Generator、Public Docs、Skill，复核 Analyzer 和 AgentFacts，见 build/c6-impact.json。git diff --check 21a8920d50d747baa9ecbdf81f5ab926031ac102 HEAD 通过，子分支工作区干净。 | A9, A10 | — |
| 候选 24053633 独立复核 | passed | 核对类型解析、证据与映射调用链及 604 项回归，git diff --check 通过。独立演进试验从 Long 经冲突处理变为 BigDecimal，再显式选择 JSON 映射 Money，手写 ledgerRef 保留，实际 Spring/H2 另开事务读回 CNY 17.99，verify 无漂移。 | A10, A9 | — |

### Builder 报告的证据

以下为 Builder 报告，不等同于 Runtime 检查凭据或独立验收结果。


## 阻塞项

_无。_

## 风险与跳过的工作

_未报告风险。_

## 之前的迭代

_没有之前的迭代。_



## 结论

作用域、领域值与显式技术映射已贯通生成、持久化和受管结构核验。
