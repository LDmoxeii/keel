# field-retirement

Archived Child: keel-domain-authoring

This archive covers only the confirmed acceptance below. The Spec is a snapshot of the confirmed Parent, not an independent Child Spec change or additional acceptance.

- A20: 从模型、配置、规范模型、扩展发现、生成计划与产物、运行时和 Starter 中移除通用字段策略、字段目录、初始化/增强 SPI 及专用接线，不留双轨或换名包装。旧 managed、managedFields 和字段策略贡献不得被接受或静默忽略。验证独立产物扩展、内置 Validator、模板隔离及实际生成项目仍可用。
- A3: 不依赖通用字段目录，生成与自定义工厂均能完成强类型身份接纳。验证根 onCreate 前、子挂接前 UUID7 可用、合法预填保留、无效或篡改拒绝，以及调用者指定和数据库分配时点。验证 UoW 干净读取、仅子变化、取消新建、异常回滚、上下文还原和事件协同，不依赖旧增强阶段。

[Parent Spec](spec.md) · [Sources and original brief](archive-source.md) · [Verification](verification.md)
