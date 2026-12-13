# 结构观测、核验与证据

## 按问题定位实现

| 问题 | 从哪里查 |
| --- | --- |
| 声明或实体映射与设计不一致 | `analyzer/keel-analyzer-verification` 负责比较受管声明。命令行工具接入实际工程与编译器中间表示（IR）；不能只凭项目自定义模板判断该模板生成的映射是否正确。 |
| 工程无法编译，仍需观察源码结构 | `analyzer/keel-analyzer-observe` 使用 `tree-sitter` 解析源码，不要求工程可以编译。 |
| 命令参数、退出码或构建接入异常 | 命令行入口在 `tooling/keel-cli`，Gradle 构建入口在 `tooling/keel-gradle-plugin`。 |
| 核验报告与智能体快照不一致 | `generator/keel-generator-agent` 负责把报告转换为快照中的分析分区。修改分区时补跑 `KeelAgentSnapshotFunctionalTest`。 |

仓库自身的变更传播规则位于本开发技能的 `impact/` 目录，不随产品发布，也不参与下游工程的结构核验。

## 区分模型与源码

[证据包](../../../../docs/comet/specs/evidence-pack/spec.md)中当前模型与锁定模型的摘要相同，只能说明两份模型一致，不能证明源码已经通过核验。回归时分别检查：只改模型但未执行 `keel update`、执行更新后、只改源码未改模型。
