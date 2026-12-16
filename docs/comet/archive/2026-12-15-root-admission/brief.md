# root-admission

子任务归档: complete-keel-engineering-foundation

本归档仅覆盖以下已确认验收项。Spec 是 Parent 已确认内容的快照，不表示独立 Child Spec 变更或新增验收。

- A6: 首次接纳：自定义工厂在一个写 UoW 内两次返回同一新根，验证身份分配、有效 onCreate、实际入库各一次。对照不同新根、同 ID 不同实例、可选回调、异常回滚、取消新建和重新加载，不用按 ID 全局去重，不把工厂调用当成业务出生。

[Parent Spec](spec.md) · [来源与原始简报](archive-source.md) · [验收记录](verification.md)
