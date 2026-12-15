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
- 完成时间: 2026-12-15T22:39:58+08:00
- 摘要: 聚合出生按写 UoW 和实例确定，重复接纳不触发第二次回调。

## 验收

| 编号 | 结果 | 来源 | 验收项 | 原因 |
| --- | --- | --- | --- | --- |
| A6 | passed | brief.md | 首次接纳：自定义工厂在一个写 UoW 内两次返回同一新根，验证身份分配、有效 onCreate、实际入库各一次。对照不同新根、同 ID 不同实例、可选回调、异常回滚、取消新建和重新加载，不用按 ID 全局去重，不把工厂调用当成业务出生。 | 实际 JPA 复现两次 onCreate，修复后跨嵌套查询同一实例分配、回调和行数都是 1；重新加载、不同根、同 ID 冲突、取消重登与异常回滚重试覆盖，六类 59 项无跳过。 |

## 检查

| Agent 报告的检查 | 结果 | 执行与证据 | 验收项 | 执行原因 |
| --- | --- | --- | --- | --- |
| A6 Runtime targeted regression | passed | D:/code/only-workplace/keel/.worktrees/complete-keel-engineering-foundation-root-admission : & 'D:/code/only-workplace/keel/.worktrees/complete-keel-engineering-foundation-root-admission/gradlew.bat' --max-workers=2 :runtime:starters:keel-runtime-jpa-starter:test --tests '*StrongIdUowRuntimeTest' --tests '*StrongIdJpaRuntimeTest' :runtime:keel-runtime-core:test --tests '*DefaultAggregateFactorySupervisorTest' --tests '*LifecycleInvokerTest' :runtime:keel-runtime-domain-repo-jpa:test --tests '*JpaUnitOfWorkTest' --tests '*DefaultRepositorySupervisorTest' ; BUILD SUCCESSFUL，6 类 59 项通过，0 跳过。报告见各模块 build/test-results/test/TEST-*.xml。基线复现回调 2 次，修复后嵌套查询前后同实例身份分配、有效回调、提交后行数各 1，覆盖回载、不同实例、同 ID 冲突、可选回调、异常回滚重试、取消及重新登记。 | A6 | — |
| Runtime impact and diff | passed | D:/code/only-workplace/keel/.worktrees/complete-keel-engineering-foundation-root-admission : .agents/skills/keel-development/scripts/analyze.ps1 -Base 95f60d9bb5c7b6e0a52d7bf566e9bbf4bb252ac0 ; git diff --cached --check 通过。直接影响 Runtime，内部登记返回值仅工厂消费，核对 Generator、Analyzer、AgentFacts、公开文档和 Skill 无需改动。 | A6 | — |
| 候选 602e6a42 独立复核 | passed | 核对 602e6a42 的 registerNew 接口和全部实现、回调调用点及强类型 ID 回归。登记历史独立于待写队列、随写 UoW 释放，保留冲突验证；git diff --check 通过。 | A6 | — |

### Builder 报告的证据

以下为 Builder 报告，不等同于 Runtime 检查凭据或独立验收结果。


## 阻塞项

_无。_

## 风险与跳过的工作

_未报告风险。_

## 之前的迭代

_没有之前的迭代。_



## 结论

聚合出生按写 UoW 和实例确定，重复接纳不触发第二次回调。
