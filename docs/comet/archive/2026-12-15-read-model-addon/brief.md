# read-model-addon

子任务归档: complete-keel-engineering-foundation

本归档仅覆盖以下已确认验收项。Spec 是 Parent 已确认内容的快照，不表示独立 Child Spec 变更或新增验收。

- A13: 独立读模型：移除核心对 AggregateProjection 的专用注册、模板、任务和依赖注入。用外置 Addon 通过公开接缝在 adapter 生成并编译读模型；核对未启用、启用、输入变化和停用时的依赖、计划、Agent 证据、旧产物处理及手写保护；不改变普通 Query、仓储和写聚合。

[Parent Spec](spec.md) · [来源与原始简报](archive-source.md) · [验收记录](verification.md)
