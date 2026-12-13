# Keel

[![CI](https://github.com/LDmoxeii/keel/actions/workflows/ci.yml/badge.svg)](https://github.com/LDmoxeii/keel/actions/workflows/ci.yml)
[![Maven Central](https://img.shields.io/maven-central/v/io.github.ldmoxeii/keel-runtime-core)](https://central.sonatype.com/artifact/io.github.ldmoxeii/keel-runtime-core)
[![GitHub Release](https://img.shields.io/github/v/release/LDmoxeii/keel)](https://github.com/LDmoxeii/keel/releases)
[![GitHub license](https://img.shields.io/badge/license-MIT-blue.svg)](https://github.com/LDmoxeii/keel/blob/master/LICENSE)
[![Ask DeepWiki](https://deepwiki.com/badge.svg)](https://deepwiki.com/LDmoxeii/keel)

用 [`keel new`](docs/public/commands/new.md) 创建新项目。

Keel 是面向人机协作的工程开发框架。以 Kotlin/JVM、Spring Web、DDD 与 Clean Architecture 为当前实践，让已有业务工程在多轮模型变更中保留手写逻辑，暴露冲突，并能核验实现。

## 它解决什么问题

很多后端项目知道自己需要 DDD、分层架构和可维护边界，但真正落地时容易退回到“一个 service 包办写入、读取、外部调用和事务”的结构。Keel 解决的是这个落差：让聚合、命令、查询、事件、仓储、Unit of Work、Mediator、外部能力防腐层等战术概念在项目结构、生成结果和审阅证据中保持可见。

Keel 的生成器不替代业务判断。它把已建模的业务意图、设计输入和类型清单投影成稳定代码槽位，并通过 `plan.json`、生成输出和分析证据帮助团队审阅“哪些由生成器管理，哪些必须由人写”。

## 核心亮点

- 持续再生成：修改 [模型切片](docs/public/reference/model-input.md) 后通过 `keel update` 合并受管源码；检查冲突和手写逻辑，解决冲突后再 `keel accept`，用 `keel verify` 独立核验声明。
- DDD 战术建模：围绕 Aggregate、Entity、Value Object、Command、Query、Capability、Domain Event、Integration Event 等概念组织业务代码。
- Clean Architecture 分层：把 domain、application、adapter、start 的责任和依赖方向拆清楚。
- 生成器支撑作者流程：用 `model/` 下的模型切片、`types.valueObjectManifests`、`types.enumManifests` 和 `keel.yaml` 生成可审阅骨架。
- [领域源码归属](docs/public/reference/outputs.md)：根和子实体是 `SHARED` 入库源码，业务行为写在成员中；Endpoint、Query、Capability 消息是受限的 `ANNOTATED` 声明。模型定义业务与约束，[公司模板](docs/public/reference/db-schema.md)统一补齐项目原生映射。
- 明确所有权边界：通过 `keelAgentSnapshot`、`keelPlan` 和生成计划先审阅输出类型、目标 root、冲突策略、模板与 author-owned surface，再执行生成。
- 分析证据：通过 `keelAnalysisPlan` 与 `keelAnalysisGenerate` 输出确定性的 Flow JSON 与 archify 候选，辅助实现后的复盘。
- 参考项目锚点：`cap4k-reference-content-studio` 提供四层多模块项目、发布流程、Value Object 类型输入和外部能力边界示例。

## 两条最短路径

Learning Keel:

```text
mental model -> docs/public/index.md -> concepts -> architecture -> cap4k-reference-content-studio
```

先用本页建立心智模型，再进入 [Public Documentation](docs/public/index.md)，按 [concepts](docs/public/concepts/index.md) 和 [architecture](docs/public/architecture/index.md) 建立词汇与分层理解，最后用 `cap4k-reference-content-studio` 对照真实项目。

Creating new project:

```text
keel new -> architecture -> authoring -> generator inputs/plan/generation
```

使用 [`keel new`](docs/public/commands/new.md) 创建项目，再确认 [architecture](docs/public/architecture/index.md) 的分层边界，随后进入 [authoring](docs/public/authoring/index.md)，按 generator inputs、plan review、generation 的顺序推进。也可以按同一架构合同手工建立项目。

## 文档地图

- [docs/public/index.md](docs/public/index.md)：按读者目标进入文档。
- [concepts](docs/public/concepts/index.md)：DDD 战术概念和执行所有权。
- [architecture](docs/public/architecture/index.md)：Clean Architecture 分层、依赖规则和按层测试。
- [examples](docs/public/examples/index.md)：以 `cap4k-reference-content-studio` 为主的阅读与运行锚点。
- [authoring](docs/public/authoring/index.md)：从业务意图、技术设计、生成输入到实现和验证的作者循环。
- [generator](docs/public/generator/index.md)：项目检查、输入来源、计划审阅、生成任务和分析证据。
- [reference](docs/public/reference/index.md)：Gradle 插件、`keel.yaml`、JSON 输入、计划、输出、分析和运行时 SQL 的精确查表。

## 什么时候适合

- 你在做后端业务系统，且需要把业务规则、事务边界、读写分离和外部能力边界写清楚。
- 你希望生成器先产出可审阅骨架和计划，再由人补全关键业务逻辑。
- 你愿意把 Command、Query、Capability、Domain Event、Integration Event 等概念作为代码结构的一部分。
- 你需要把实现结果和分析证据交给团队或 AI 助手复查。

## 什么时候不适合

- 你只需要一次性产物，而不需要长期维护的领域边界、ownership evidence 和手写业务逻辑。
- 你需要的主要能力不在后端业务建模、分层实现和生成证据范围内。
- 你希望工具自动决定业务边界、业务规则、补偿策略或跨系统语义。
- 你的项目不准备采用 DDD 战术概念或 Clean Architecture 分层。

## 当前生成器入口

配置只有一处：项目根的 `keel.yaml`。CLI 与 Gradle 插件读同一份配置，产物逐字节一致。

```text
keel render --project <dir> [--out <dir>] [--plugin <jar>]... [--verbose]
```

`keel render` 同时将完整模型的 H2 DDL 写入输出根下的 `build/keel/views/schema.sql`（默认根为项目目录，指定 `--out` 时使用该目录）。这是可重新生成的只读视图，不入库、不更新 `keel.lock`，也不会连接数据库或自动执行迁移。

Gradle plugin id：

```kotlin
plugins {
    id("io.github.ldmoxeii.keel.pipeline")
}
```

<!-- CAPABILITY_CONTRACT:PUBLIC_TASKS -->
常用任务：

- `keelAgentSnapshot`：生成 `build/keel/agent/` 下的只读、分区化项目快照，供 agent 按需检查能力、输入、所有权、运行时、分析和诊断。
- `keelPlan`：根据当前输入生成 `build/keel/plan.json`，用于审阅生成输出和所有权。
- `keelGenerate`：按计划生成 checked-in source 或 output artifact。
- `keelGenerateSources`：生成参与源码集的 generated source。
- `keelUpdate`：支持未提交输入，按纯生成快照或 `keel.lock/v2` 的输入指纹重放基线，对 `SHARED` 文件做三方合并，`ANNOTATED` 仅允许添加声明注解和安全导入，`OWNED` 文件漂移时拒绝覆盖。
- `keelAccept`：冲突解决后显式确认，按已渲染输入指纹与最终源码字节更新锁。
- `keelAnalysisPlan`：生成 `build/keel/analysis-plan.json`。
- `keelAnalysisGenerate`：生成固定在 `build/keel/views/flows/` 的 Flow JSON、archify candidates 与 detail 子图。
<!-- /CAPABILITY_CONTRACT:PUBLIC_TASKS -->

精确字段、输出路径和任务关系见 [Gradle plugin reference](docs/public/reference/gradle-plugin.md) 与 [keel.yaml reference](docs/public/reference/keel-yaml.md)。

## License / links

- License: [MIT](LICENSE)
- English README: [README.en.md](README.en.md)
- Public docs: [docs/public/index.md](docs/public/index.md)
- Reference project: sibling repository `cap4k-reference-content-studio`; usage details: [reference-content-studio](docs/public/examples/reference-content-studio.md)
