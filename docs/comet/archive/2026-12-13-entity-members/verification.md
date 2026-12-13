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
- Completed: 2026-12-13T19:17:51+08:00
- Summary: 独立只读复核 A8、A9 均通过。候选移除默认 Behavior 规划，收紧实体 setter，调整反射回调和 IR 有效接收者解析。上轮脚手架设置污染、继承回调事件边缺失均已修复。HEAD 与候选一致，工作树干净，git diff --check 通过。官网迁移及最终投影按 children.yaml 由后续任务负责。

## Acceptance

| ID | Result | Source | Criterion | Reason |
| --- | --- | --- | --- | --- |
| A8 | passed | brief.md | 成员方法在重新生成后保留，且能修改实体私有状态。新聚合不再默认生成 Behavior.kt，也不强制提供空回调。已有手写扩展不丢失，实际迁移后没有重复实现。按实际访问需要收紧 setter，工厂、JPA、身份分配、关联和 OwnedEntityList 仍可用。 | 新聚合不再默认生成行为文件或空回调；迁移保留无关扩展，成员再生成后可修改私有状态，必要协作权限及真实 JPA 写入有效。 |
| A9 | passed | brief.md | 分别验证只有成员回调、只有扩展回调、两者都有、两者都没有及存在代理对象的场景。成员优先，有效回调只执行一次，异常向外传播。对支持的源码形式，分析器识别出的调用关系与运行时一致。 | 成员、扩展、并存、缺省及代理场景均有有效证据。成员优先且仅执行一次，异常原样传播；支持的继承与遮蔽场景中分析调用和事件关系与运行时一致。 |

## Checks

| Agent-reported check | Result | Execution and evidence | Acceptance | Why it ran |
| --- | --- | --- | --- | --- |
| 真实生成工程、扩展迁移与私有状态 | passed | 复核 pwsh -File generator/examples/first-web-jpa/check.ps1 脚本及 build/member-recheck3.log:617、621、740。两阶段 drift:[]，FirstSliceTest XML 2/2 通过；生成实体保留 private set 和唯一 onCreate，JDBC 断言 created:probe。 | A8, A9 | — |
| 脚手架设置隔离 | passed | 独立执行生成工程 first-slice 的 git diff --exit-code HEAD -- settings.gradle.kts 返回 0，git grep 未发现 file:、functional-repo 或 includeBuild。仅 IR 副本注入复合构建，原工程使用 -I candidate.gradle，脚本与基线一致。 | A8 | — |
| 继承回调事件可达性 | passed | 复核 :analyzer:keel-analyzer-compiler:test 的 build/member-ir.log:95 与 XML，15/15 通过。检查 callbackBody、callbackReceivers 和 LifecycleAnalysisTest，Child 正确连接 Created、Deleted，Sibling 覆盖及被遮蔽扩展不产生错误事件边。 | A9 | — |
| 复用未受影响的生成器与运行时证据 | passed | git diff c98b096c HEAD 确认生成器核心和 Runtime 未再修改。build/final-tests.log、extra.log、runtime.log 均成功；runtime-core XML 31/31 通过，其中反射回调 8 项。复核工厂、身份、关联及 OwnedEntityList 既有检查。 | A8, A9 | — |

### Builder-reported evidence

These are Builder reports, not Runtime check receipts or independent verification results.


## Blockers

_None._

## Risks and skipped work

_None reported._

## Previous iterations

_No previous iterations._



## Conclusion

独立只读复核 A8、A9 均通过。候选移除默认 Behavior 规划，收紧实体 setter，调整反射回调和 IR 有效接收者解析。上轮脚手架设置污染、继承回调事件边缺失均已修复。HEAD 与候选一致，工作树干净，git diff --check 通过。官网迁移及最终投影按 children.yaml 由后续任务负责。
