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
- 完成时间: 2026-12-15T22:45:09+08:00
- 摘要: 本地事务内查询不再污染后续写入，查询误写被识别并阻止。

## 验收

| 编号 | 结果 | 来源 | 验收项 | 原因 |
| --- | --- | --- | --- | --- |
| A4 | passed | brief.md | 合法写入：在真实 JPA 事务中重放事件处理器先读后写，分别覆盖不查询、命令预加载、Query 首载、异步工作线程和饱和回退。嵌套命令预占 70 且外层成功后，新 UoW 重读为 70，另一行也存在。核对实例状态、读取可见性、异常与最终提交，不因调度、首次加载顺序或默认只读标志改变结论。 | QueryIsolationJpaTest 先复现 14 例中 7 例失败，最终 18/18。五种路径分别核对线程、实例与实际重读，另一行及可靠登记存在，提交额度均 70。 |
| A5 | passed | brief.md | 查询边界：独立、同步嵌套及外层预加载后误调变更行为须可诊断，不能夹带提交或仅靠静默丢弃冒充正确；直接 Command 调 Query 仍拒绝，处理器合法查询仍可用。覆盖失败传播、外层回滚、作用域清理、单根及多根命令、事件稳定化与可靠登记；不引入公共 UoW 或跨线程共享 Session。 | 同线程和异步查询对误写、挂载事件和调用政策有诊断；未刷新合法写入保留；处理器失败后变更、另一行和可靠登记均回滚。414 项无跳过。 |

## 检查

| Agent 报告的检查 | 结果 | 执行与证据 | 验收项 | 执行原因 |
| --- | --- | --- | --- | --- |
| D:\code\only-workplace\keel\.worktrees\complete-keel-engineering-foundation-query-isolation \| gradlew.bat --max-workers=2 --console=plain :runtime:keel-runtime-core:test :runtime:keel-runtime-domain-repo-jpa:test :runtime:starters:keel-runtime-jpa-starter:test :runtime:starters:keel-runtime-core-starter:test :runtime:starters:keel-runtime-command-jpa-starter:test --tests "*ReliableCommandProductionPathIntegrationTest" :runtime:starters:keel-runtime-domain-event-jpa-starter:test --tests "*JpaEventCoordinatorCompositionIntegrationTest" | passed | 本树 build/qfull.log、build/qfinal.log、build/qc3.log 及各模块 build/test-results/test XML：core 200、repo-jpa 115、core-starter 12、jpa-starter 81、可靠命令生产路径 3、JPA 事件协调 3，合计 414 项，0 失败/错误/跳过。最终增量运行复用未变模块。 | A4, A5 | — |
| QueryIsolationJpaTest · H2/JPA 事务与独立重读 | passed | 子树 build/qred.log 修复前 14 例 7 失败，首载与饱和回退重读 0；最终 QueryIsolationJpaTest 18/18。无查询、预加载、Query 首载、异步工作线程、单工作线程加满队列回退：核对作用域、线程、事务、可见性及受管实例，嵌套返回和独立重读均 70，另一行与登记均存在。默认只读标志恢复且不污染后续命令。 | A4 | — |
| QueryIsolationJpaTest / StrongIdUowRuntimeTest / DefaultRepositorySupervisorTest · 查询误写、回滚与事件 | passed | 同一测试运行：独立、嵌套、预加载、已有未刷写修改、异步及回退误写显式失败；根/子/集合变更、事件挂载、捕获违规后回滚、非法直调、单根多根、监听器后续批次失败与登记同回滚、作用域清理均通过。组合夹具使用事务内登记测试提供方，另跑生产可靠命令和领域事件集成测试。 | A5 | — |
| analyze.ps1 -Base 0398b59480ef94ef6a23c5152c7c21a7fe13cb5e；validate-current-runtime-facts.ps1；validate-keel-skills.ps1；git diff --check 0398b594 HEAD | passed | 子树按基线核查 11 文件：直接影响 Runtime、Public Docs。生成与静态分析形态、AgentFacts 和 Skill 不依赖已变动的内部实现，调用政策与公开 API 未改变。运行时事实、技能校验和差异检查通过，提交后工作树干净。 | A4, A5 | — |
| 候选 ad0cadfb 独立复核 | passed | 复核 ad0cadfb 的 Hibernate 持久上下文快照与 dirty 比较、嵌套作用域恢复和写 UoW 观察边界，以及先读后写、已有未刷新写入与失败后的独立 Session 断言；git diff --check 通过。 | A4, A5 | — |

### Builder 报告的证据

以下为 Builder 报告，不等同于 Runtime 检查凭据或独立验收结果。


## 阻塞项

_无。_

## 风险与跳过的工作

_未报告风险。_

## 之前的迭代

_没有之前的迭代。_



## 结论

本地事务内查询不再污染后续写入，查询误写被识别并阻止。
