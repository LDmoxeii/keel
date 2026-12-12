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
- 完成时间: 2026-12-13T03:08:51+08:00
- 摘要: 已对照原始请求、确认的 Shape、完整目标规格和候选提交独立验收。A3 的根/owned 接纳合同保持通过；A4 的审计 Actor 数值 ID 与名称已由内置策略、生成目录 slot、Enricher 和真实 H2/JPA CREATE/UPDATE 写入闭合；A7 使用结构化 model 输入，退役 DB 注释不再被生成或文档入口解释，普通描述保留且旧标记文本不触发配置。qifu-website 与真实数据库未改；qifu 的隔离生成接入由父级 A6 最终验收覆盖。

## 验收

| 编号 | 结果 | 来源 | 验收项 | 原因 |
| --- | --- | --- | --- | --- |
| A3 | passed | brief.md | 根/owned 接纳时 ID、租户、组织可见；加载不重置，缺失或不匹配拒绝；不依赖根子隐式顺序。 | ManagedEntityAdmissionTest 独立强制重跑通过，覆盖 root/owned 接纳时的 ID 与租户/组织值、缺失和不匹配拒绝、有效显式值保留及不依赖 root-child 隐式接纳顺序；本轮候选未改动 A3 实现。 |
| A4 | passed | brief.md | 同一 Actor 供应数值 ID 和名称，实际 INSERT/UPDATE 写正确审计，匿名创建与认证更新、clean/child-only 证实无额外根写；重复 owner、类型不符或不可用时点拒绝；自定义 workspace 策略不改核心。 | 新增 BuiltInManagedFieldPolicies 的 created-by-id/created-by/updated-by-id/updated-by 定义与 slot；ManagedFieldPolicyResolverTest 验证四项解析及 INSERT/UPDATE 权限。既有合同测试覆盖重复 policy owner、目标类型和生命周期约束；JpaAuditActorPersistenceEnricherTest 验证单次 Actor 同时供数值 ID/name、必需 actor、创建槽不可用于 UPDATE 和数值/名称有效性。StrongIdUowRuntimeTest 通过真实 H2/JPA 查询断言认证 INSERT 四列，并覆盖匿名 INSERT、认证 UPDATE、clean 与 child-only。 |
| A7 | passed | brief.md | 用结构化 `managed`、`references` 和物理字段声明生成，策略优先级、引用、主键及约束映射不变；保留普通描述，不生成或解释 DB 机器注释，说明文字碰巧含旧标记时不影响行为；`qifu-website` 不为这项清理改已有模型就能生成。 | Canonical policy 选择来源为结构化 model field，references 来自模型；DDL/数据库 metadata 不定义模型输入。ModelSchemaProjectionTest 验证普通 description 原样保留且包含 @Managed/@RefAggregate/@RefId 文本不会改变结构化 managed/references。旧 DB 注释参考页已删除，活动 Public Docs 已迁至 model 字段声明且检索无旧语法；没有修改 qifu-website 模型。qifu 实际隔离生成与接入由父级 A6 验收。 |

## 检查

| Agent 报告的检查 | 结果 | 执行与证据 | 验收项 | 执行原因 |
| --- | --- | --- | --- | --- |
| ./gradlew.bat :generator:keel-generator-api:test :generator:source:keel-generator-source-model:test :generator:keel-generator-core:test --tests '*ManagedFieldPolicyResolverTest' --tests '*DefaultCanonicalAssemblerTest' :generator:plan:keel-generator-plan-aggregate:test --tests '*AggregateArtifactPlannerTest' --rerun-tasks | passed | Verifier 在候选 child worktree 强制重跑成功；BUILD SUCCESSFUL in 11s，46 actionable tasks executed。覆盖 actor ID/name key 与 slot、解析权限、结构化字段投影及生成计划。 | A4, A7 | A4/A7 的前次 Verify 曾发现 actor ID policy 缺项和旧注释文档残留；该重跑核验修复后的生成解析与模型投影合同。 |
| ./gradlew.bat :runtime:keel-runtime-core:test --tests 'com.only4.keel.ddd.core.domain.managed.ManagedEntityAdmissionTest' :runtime:keel-runtime-domain-repo-jpa:test --tests 'com.only4.keel.ddd.application.JpaAuditActorPersistenceEnricherTest' :runtime:starters:keel-runtime-jpa-starter:test --tests 'com.only4.keel.ddd.runtime.strongid.StrongIdUowRuntimeTest' --rerun-tasks | passed | Verifier 在候选 child worktree 强制重跑成功；BUILD SUCCESSFUL in 14s，25 actionable tasks executed。包含根/owned 接纳、同一 Actor 的 ID/name slot、匿名 CREATE、认证 CREATE/UPDATE、clean 与 child-only。 | A3, A4 | 复核接纳边界，并针对 A4 前次缺失的 policy slot 与认证 INSERT 物理行断言重跑运行时测试。 |
| rg -n '(@Managed=\|@RefAggregate=\|@RefId=\|@Type=\|@ParentRef\|@Parent=\|@Ignore\|@IdStrategy=\|@Inherited)' docs/public | passed | 无匹配；exit code 1 表示活动 Public Docs 中没有退役 DB 机器注释语法。 | A7 | A7 要求清理活动文档入口；另外对 generator/runtime/docs/public 直接链路搜索仅发现投影测试中刻意保留的说明文字样例。 |
| git diff --check | passed | 通过；候选提交后 child worktree clean。 | A3, A4, A7 | 确认当前提交无空白错误且没有未提交候选漂移。 |

### Builder 报告的证据

以下为 Builder 报告，不等同于 Runtime 检查凭据或独立验收结果。


## 阻塞项

_无。_

## 风险与跳过的工作

_未报告风险。_

## 之前的迭代

_没有之前的迭代。_



## 结论

已对照原始请求、确认的 Shape、完整目标规格和候选提交独立验收。A3 的根/owned 接纳合同保持通过；A4 的审计 Actor 数值 ID 与名称已由内置策略、生成目录 slot、Enricher 和真实 H2/JPA CREATE/UPDATE 写入闭合；A7 使用结构化 model 输入，退役 DB 注释不再被生成或文档入口解释，普通描述保留且旧标记文本不触发配置。qifu-website 与真实数据库未改；qifu 的隔离生成接入由父级 A6 最终验收覆盖。
