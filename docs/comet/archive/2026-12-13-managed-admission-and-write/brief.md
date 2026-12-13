# managed-admission-and-write

子任务归档: keel-managed-field-lifecycle

本归档仅覆盖以下已确认验收项。Spec 是 Parent 已确认内容的快照，不表示独立 Child Spec 变更或新增验收。

- A3: 根/owned 接纳时 ID、租户、组织可见；加载不重置，缺失或不匹配拒绝；不依赖根子隐式顺序。
- A4: 同一 Actor 供应数值 ID 和名称，实际 INSERT/UPDATE 写正确审计，匿名创建与认证更新、clean/child-only 证实无额外根写；重复 owner、类型不符或不可用时点拒绝；自定义 workspace 策略不改核心。
- A7: 用结构化 `managed`、`references` 和物理字段声明生成，策略优先级、引用、主键及约束映射不变；保留普通描述，不生成或解释 DB 机器注释，说明文字碰巧含旧标记时不影响行为；`qifu-website` 不为这项清理改已有模型就能生成。

[Parent Spec](spec.md) · [来源与原始简报](archive-source.md) · [验收记录](verification.md)
