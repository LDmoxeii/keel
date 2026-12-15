# module-boundaries

子任务归档: complete-keel-engineering-foundation

本归档仅覆盖以下已确认验收项。Spec 是 Parent 已确认内容的快照，不表示独立 Child Spec 变更或新增验收。

- A11: 模块根：比较 SchemaArtifactPlanner、DesignModuleRootResolver、ValueObjectArtifactPlanner，收敛相同规则，保留必要差异。验证单模块空根、多模块合法路径、缺角色、绝对与越界路径；同语义诊断一致，合法产物路径、归属和编译结果不变。
- A12: 契约边界：对照独立 contract、契约与实现混用、单模块、无契约产物、缺必要角色及反向依赖。普通生成和独立消费分开判断；核实 Gradle 依赖及独立消费端编译，不引入提供方实现，保留轻量 API。CLI、Gradle、Agent 对未验证项不得报通过。

[Parent Spec](spec.md) · [来源与原始简报](archive-source.md) · [验收记录](verification.md)
