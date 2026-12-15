# value-binding

子任务归档: complete-keel-engineering-foundation

本归档仅覆盖以下已确认验收项。Spec 是 Parent 已确认内容的快照，不表示独立 Child Spec 变更或新增验收。

- A10: 聚合值对象：保持 Bill.total 为 Money，显式选择独立的 JSON 持久化映射，单一领域定义贯通生成、编译、JPA 存取、DDL 视图与再生成。无映射时纯值对象仍可用；需要存储时准确指出缺少映射的使用位置，不能默认 JSON、退化为标量或覆盖手写行为。
- A9: 类型作用域：两个聚合分别拥有同名 Money，显式共享单一定义，已有手写或库类型可按确定身份引用且不被接管。验证装配和生成换序确定、歧义、越域和重复定义定位；计划、实际输出与证据一致。

[Parent Spec](spec.md) · [来源与原始简报](archive-source.md) · [验收记录](verification.md)
