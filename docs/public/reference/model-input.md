# 模型输入

从 `keel new` 创建的项目开始。在 [keel.yaml](keel-yaml.md) 选定模型目录后，用 `*.model.yaml` 按上下文拆分结构，加载器将所有切片装配为一份模型。不要把数据库脚本、生成结果或业务方法体当成第二份输入。

- [聚合与操作示例](../../../model/examples/website-demand.model.yaml)：聚合字段、跨聚合引用、操作输入输出。领域行为可直接写在入库实体中。
- [入口示例](../../../model/examples/website-demand.api.model.yaml)：HTTP 方法、路径与入站事件。入口和业务操作不是同一个元素。
- [共享定义](../../../model/examples/_shared.model.yaml)：与其它切片一起装配。类型清单与技术映射分别见 [配置](keel-yaml.md) 和 [原生映射](db-schema.md)。

修改后检查生成计划和 [源码归属](outputs.md)，用 `keel update --project .` 更新。冲突解决后显式接纳。用 [verify](../commands/verify.md) 核验声明，用项目测试验证行为；[evidence](../commands/evidence.md) 展示设计与基线而非测试结论。
