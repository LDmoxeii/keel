# 结构观测、核验与证据

## 按问题定位实现

| 问题 | 从哪里查 |
| --- | --- |
| 声明或实体映射与设计不一致 | `analyzer/keel-analyzer-verification` 负责比较受管声明。命令行工具接入实际工程与编译器中间表示（IR）；不能只凭项目自定义模板判断该模板生成的映射是否正确。 |
| 工程无法编译，仍需观察源码结构 | `analyzer/keel-analyzer-observe` 使用 `tree-sitter` 解析源码，不要求工程可以编译。 |
| 参数或输出目的地异常 | 先看[命令入口](../../../../tooling/keel-cli/src/main/kotlin/com/only4/keel/cli/KeelCli.kt)与[已有工程参数](../../../../tooling/keel-cli/src/main/kotlin/com/only4/keel/cli/ProjectArguments.kt)。确认无效输入返回 2 且未写文件。新建工程单独解析，因为目标目录可能尚不存在。 |
| 模型和锁一致但核验失败 | [证据包](../../../../tooling/keel-cli/src/main/kotlin/com/only4/keel/cli/KeelEvidence.kt)只比较模型与锁；[源码核验](../../../../tooling/keel-cli/src/main/kotlin/com/only4/keel/cli/KeelAnalysisCommands.kt)还检查配置、扩展和实际声明。改动前先跑对应的 `KeelEvidenceTest` 或 `KeelVerificationIrTest`。
| 核验报告与智能体快照不一致 | `generator/keel-generator-agent` 负责把报告转换为快照中的分析分区。修改分区时补跑 `KeelAgentSnapshotFunctionalTest`。 |

仓库自身的变更传播规则位于本开发技能的 `impact/` 目录，不随产品发布，也不参与下游工程的结构核验。

## 区分模型与源码

[证据包](../../../../docs/comet/specs/evidence-pack/spec.md)中当前模型与锁定模型的摘要相同，只能说明两份模型一致，不能证明源码已经通过核验。回归时分别检查：只改模型但未执行 `keel update`、执行更新后、只改源码未改模型。

如果 Gradle 更新后 CLI 只报 `generation` 漂移，先核对 `--plugin` 是否包含 Gradle 扩展类路径的全部 JAR（含传递依赖）。若核验提示构建位于临时检出之外，检查组合构建的路径来源。[临时检出逻辑](../../../../tooling/keel-cli/src/main/kotlin/com/only4/keel/cli/KeelVerificationIr.kt)会重定位字面量 `includeBuild`；环境变量或动态属性可能仍指向外部工程。用同一候选的独立检出复核，不要删锁或绕过隔离。
