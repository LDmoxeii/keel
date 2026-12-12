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
- 完成时间: 2026-12-13T04:17:19+08:00
- 摘要: 独立对照原始请求、brief、完整目标 Spec 与候选代码。A5 的 DELETE authority 独立于普通 UPDATE；UoW 只为受控聚合根 DELETE 暴露删除句柄，在同一事务先 flush 托管删除时间/操作者字段，再执行保留 id/version 条件的 Hibernate soft-delete SQL。H2/JPA 物理行证据覆盖墓碑、固定时间、actor ID/name、乐观锁冲突、flush 后回滚、pending 新实体取消和普通更新。version 由 @Version provider 管理；databaseGenerated 使用 insertable=false/updatable=false，创建后从数据库读回默认值且删除后物理值保持。完整 Spec 明确不承诺级联/孤儿、硬删、批量 JPQL、直接 EntityManager 或库外写入自动托管。

## 验收

| 编号 | 结果 | 来源 | 验收项 | 原因 |
| --- | --- | --- | --- | --- |
| A5 | passed | brief.md | 真实 JPA 查询物理行核对墓碑、操作者和时间；并发版本冲突与回滚不落审计；新建取消和普通更新不产生删除审计；证实版本和数据库生成值不被应用写入，回读边界可观察，绕过入口不算支持。 | 物理行查询确认受控根删除同事务写入墓碑、删除时间和 actor ID/name；并发 version 冲突时 retained row 无删除审计，事务在 flush 后回滚也无持久化副作用；pending create+delete 被取消且普通 UPDATE 不写删除字段。version 只由 @Version provider 更新。DB-generated 字段映射为 insertable=false/updatable=false，CREATE 后实体及物理行读取到数据库默认值，DELETE 后物理值仍保持。代码只在聚合根 DELETE 且 binding delete authority 为 MANAGED_HANDLER 时传递删除句柄；规格中未支持的旁路范围保持明确。 |

## 检查

| Agent 报告的检查 | 结果 | 执行与证据 | 验收项 | 执行原因 |
| --- | --- | --- | --- | --- |
| .\gradlew.bat :runtime:keel-runtime-domain-repo-jpa:test --tests '*JpaUnitOfWorkTest' --tests '*JpaAuditActorPersistenceEnricherTest' --tests '*JpaAuditTimePersistenceEnricherTest' :runtime:starters:keel-runtime-jpa-starter:test --tests '*ManagedDeleteProviderLifecycleH2RuntimeTest' --rerun-tasks | passed | Verifier session 独立重跑；BUILD SUCCESSFUL in 12s，22 actionable tasks executed。UoW、actor/time enrichers 与四个 H2/JPA 删除物理行场景全部通过。 | A5 | — |
| .\gradlew.bat :generator:keel-generator-core:test --tests '*ManagedFieldPolicyResolverTest' :generator:plan:keel-generator-plan-aggregate:test --tests '*ManagedFieldCatalogArtifactPlannerTest' :generator:keel-generator-renderer-pebble:test --tests '*PebbleArtifactRendererTest' --rerun-tasks | passed | Verifier session 独立重跑；BUILD SUCCESSFUL in 22s，57 actionable tasks executed。覆盖 DELETE authority 校验、JPA writable projection、managed-field catalog 规划与生成模板。 | A5 | — |
| git diff --check HEAD^ HEAD | passed | 候选提交差异无空白错误。 | A5 | — |
| git status --porcelain | passed | 候选 worktree clean；验证过程未修改文件。 | A5 | — |

### Builder 报告的证据

以下为 Builder 报告，不等同于 Runtime 检查凭据或独立验收结果。


## 阻塞项

_无。_

## 风险与跳过的工作

_未报告风险。_

## 之前的迭代

_没有之前的迭代。_



## 结论

独立对照原始请求、brief、完整目标 Spec 与候选代码。A5 的 DELETE authority 独立于普通 UPDATE；UoW 只为受控聚合根 DELETE 暴露删除句柄，在同一事务先 flush 托管删除时间/操作者字段，再执行保留 id/version 条件的 Hibernate soft-delete SQL。H2/JPA 物理行证据覆盖墓碑、固定时间、actor ID/name、乐观锁冲突、flush 后回滚、pending 新实体取消和普通更新。version 由 @Version provider 管理；databaseGenerated 使用 insertable=false/updatable=false，创建后从数据库读回默认值且删除后物理值保持。完整 Spec 明确不承诺级联/孤儿、硬删、批量 JPQL、直接 EntityManager 或库外写入自动托管。
