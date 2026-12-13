# Reference

> 历史资料，不代表当前版本。请从 [Keel 使用入口](../../../public/index.md)查阅现行用法。

本章是查表入口，不重复 [Generator](../generator/index.md) 和 [Authoring](../authoring/index.md) 的流程说明。需要确认字段名、task output、JSON key、manifest shape、output ownership 或常见误用时，从这里进入。

## 查表入口

| 要查什么 | 入口 |
| --- | --- |
| Gradle plugin id、公开 task 名称、task output | [Gradle Plugin](../../../public/reference/gradle-plugin.md) |
| `keelAgentSnapshot`、manifest-first 分区、状态与失败语义 | [Agent API](../../../public/reference/agent-api.md) |
| `keel.yaml` 段、字段、最小配置片段 | [keel.yaml](../../../public/reference/keel-yaml.md) |
| 模型切片、操作与入口 | [模型输入](../../../public/reference/model-input.md) |
| Physical DB schema 与 structured model-field mapping | [DB Schema](../../../public/reference/db-schema.md) |
| `types.valueObjectManifests`、shared 与 aggregate-owned Value Object、JSON-backed value | [Value Object Manifest](../../../public/reference/value-object-manifest.md) |
| `types.enumManifests`、enum `items` shape、enum generation notes | [Enum Manifest](../../../public/reference/enum-manifest.md) |
| `plan.json`、`analysis-plan.json`、ownership review fields | [Plan JSON](../../../public/reference/plan-json.md) |
| `CHECKED_IN_SOURCE`、`GENERATED_SOURCE`、`GENERATED_RESOURCE`、`OUTPUT_ARTIFACT` 和输出根 | [Outputs](../../../public/reference/outputs.md) |
| `build/cap4k-code-analysis`、`nodes.json`、`rels.json`、Flow JSON、archify candidates、detail 子图 | [Analysis Outputs](../../../public/reference/analysis-outputs.md) |
| runtime SQL resource 与表用途 | [Runtime Database Schema](../../../public/reference/runtime-database-schema.md) |
| 生成器、设计输入、analysis、长流程编排、adapter/domain 边界误用 | [Common Mistakes](common-mistakes.md) |

## 按任务阅读

| 读者任务 | 最小阅读组合 |
| --- | --- |
| 接入 pipeline plugin | [Gradle Plugin](../../../public/reference/gradle-plugin.md), [keel.yaml](../../../public/reference/keel-yaml.md) |
| 让 agent 检查项目与 framework capability | [Agent API](../../../public/reference/agent-api.md), [Gradle Plugin](../../../public/reference/gradle-plugin.md) |
| 写 source generation 输入 | [keel.yaml](../../../public/reference/keel-yaml.md), [模型输入](../../../public/reference/model-input.md), [DB Schema](../../../public/reference/db-schema.md), [Value Object Manifest](../../../public/reference/value-object-manifest.md), [Enum Manifest](../../../public/reference/enum-manifest.md), [Agent API](../../../public/reference/agent-api.md), [Plan JSON](../../../public/reference/plan-json.md) |
| 审查 generation plan | [Plan JSON](../../../public/reference/plan-json.md), [Outputs](../../../public/reference/outputs.md), [Common Mistakes](common-mistakes.md) |
| 区分 checked-in skeleton 与 build-owned source/resource | [Outputs](../../../public/reference/outputs.md), [Plan JSON](../../../public/reference/plan-json.md) |
| 生成或提交 analysis evidence | [Analysis Outputs](../../../public/reference/analysis-outputs.md), [keel.yaml](../../../public/reference/keel-yaml.md) |
| 查 framework runtime table | [Runtime Database Schema](../../../public/reference/runtime-database-schema.md) |
| 排查文档或项目输入漂移 | [Common Mistakes](common-mistakes.md) |

## 回到叙事页

参考页主要给精确规则和查表信息。需要上下文时，回到这些叙事页：

- [Generation Tasks](../../../public/generator/generation-tasks.md)
- [Planning And Ownership Review](../generator/planning-and-ownership-review.md)
- [Analysis Evidence](../../../public/generator/analysis-evidence.md)
- [Generator Input Projection](../authoring/generator-input-projection.md)
- [Plan Review And Generation](../authoring/plan-review-and-generation.md)
- [Reference Content Studio](../examples/reference-content-studio.md)
- [Value Object And Type Inputs](../examples/value-object-and-type-inputs.md)
- [Generation And Analysis Evidence](../examples/generation-and-analysis-evidence.md)
