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
- Completed: 2026-12-13T19:22:21+08:00
- Summary: 独立只读复验 A12、A13 通过。候选仅新增 generator/examples/native-persistence 下 Company.kt、NativeTest.kt、catalog.model.yaml、company.peb、check.ps1。已核对正式目标、实现、构建日志和实际 SQL，复用有效证据，未修改工作树。

## Acceptance

| ID | Result | Source | Criterion | Reason |
| --- | --- | --- | --- | --- |
| A12 | passed | brief.md | 用公司模板一次补齐项目自有原生映射，业务模型不声明纯技术字段。证明父类属性可持久化、原生版本并发冲突有效、审计由项目负责且无重复赋值。仅显式选择共享表隔离的映射启用 Hibernate 租户区分，不额外启动 Keel 租户赋值器。 | 模型只声明身份和业务属性。公司模板选择审计父类或共享表父类，项目回调负责审计，Hibernate 独占版本及租户赋值。并发冲突后保留胜者数据，审计计数为2、版本为1。 |
| A13 | passed | brief.md | 在真实 JPA/H2 中用两个租户验证列表、条件、按 ID 直接读取及同租户写入，拒绝跨租户读改删、必需租户缺失、租户身份不符及错误会话复用。覆盖访客切换和异常还原；未覆盖的访问路径保留必要的显式限制。 | 双租户列表、条件、总数、直接查找及同租户写入通过；跨租户读改删、缺失或矛盾身份、伪造租户及错误会话复用均拒绝，访客异常后上下文恢复。改删限定事务内按ID加载，明确排除脱管合并、原生SQL和批量DML。 |

## Checks

| Agent-reported check | Result | Execution and evidence | Acceptance | Why it ran |
| --- | --- | --- | --- | --- |
| 公司模板生成与原生持久化 | passed | 复核 pwsh -NoProfile -File generator/examples/native-persistence/check.ps1 的 build/native-proof.log，两次构建成功。H2 建表仅 Ticket 含 tenant；父类审计回读、重复 flush、过期版本写入拒绝均通过。 | A12 | — |
| Hibernate 双租户隔离与事务上下文 | passed | 复核 :domain:test --tests '*NativeTest'，3 项通过，无失败或跳过。build/native-ea8700f3/domain/build/test-results/test/TEST-example.nativeproof.NativeTest.xml 第27–45行确认查询租户谓词及受控改删路径。 | A13 | — |
| 候选范围与证据一致性 | passed | git diff --check 77fb98c8 HEAD 返回0，git status --short --branch 干净。为确认既有证据适用，git diff --no-index --quiet 比对样例与实际运行项目的模型、Company.kt、NativeTest.kt，均一致。 | A12, A13 | — |

### Builder-reported evidence

These are Builder reports, not Runtime check receipts or independent verification results.


## Blockers

_None._

## Risks and skipped work

_None reported._

## Previous iterations

_No previous iterations._



## Conclusion

独立只读复验 A12、A13 通过。候选仅新增 generator/examples/native-persistence 下 Company.kt、NativeTest.kt、catalog.model.yaml、company.peb、check.ps1。已核对正式目标、实现、构建日志和实际 SQL，复用有效证据，未修改工作树。
