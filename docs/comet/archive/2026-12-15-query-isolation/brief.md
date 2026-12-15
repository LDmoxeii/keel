# query-isolation

子任务归档: complete-keel-engineering-foundation

本归档仅覆盖以下已确认验收项。Spec 是 Parent 已确认内容的快照，不表示独立 Child Spec 变更或新增验收。

- A4: 合法写入：在真实 JPA 事务中重放事件处理器先读后写，分别覆盖不查询、命令预加载、Query 首载、异步工作线程和饱和回退。嵌套命令预占 70 且外层成功后，新 UoW 重读为 70，另一行也存在。核对实例状态、读取可见性、异常与最终提交，不因调度、首次加载顺序或默认只读标志改变结论。
- A5: 查询边界：独立、同步嵌套及外层预加载后误调变更行为须可诊断，不能夹带提交或仅靠静默丢弃冒充正确；直接 Command 调 Query 仍拒绝，处理器合法查询仍可用。覆盖失败传播、外层回滚、作用域清理、单根及多根命令、事件稳定化与可靠登记；不引入公共 UoW 或跨线程共享 Session。

[Parent Spec](spec.md) · [来源与原始简报](archive-source.md) · [验收记录](verification.md)
