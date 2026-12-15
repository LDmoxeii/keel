# Gradle Plugin

新工程用 [`keel new`](../commands/new.md) 创建。Gradle 插件不提供初始化任务。生成的根 `build.gradle.kts` 已通过版本目录应用插件，不要重复声明：

```kotlin
plugins {
    alias(libs.plugins.keel.pipeline)
}
```

别名对应 `gradle/libs.versions.toml` 中的 `keel-pipeline`，插件 ID 为 `io.github.ldmoxeii.keel.pipeline`。接入已有项目时，在 `settings.gradle.kts` 的插件仓库（`pluginManagement.repositories`）和依赖仓库中都加入 `mavenCentral()`，并为插件和运行时指定同一已发布版本。

<!-- CAPABILITY_CONTRACT:PUBLIC_TASKS -->
## 公开任务

| Task | Mutation boundary | Live external input | 主要输入 | 主要输出 |
| --- | --- | --- | --- | --- |
| `keelAgentSnapshot` | `build_evidence_only` | `false` | 已解析 Gradle configuration、本地 inputs 与既有 evidence | `build/keel/agent/` manifest-first snapshot |
| `keelPlan` | `build_evidence_only` | `true` | `model/` 下的模型切片、enum manifest、value-object manifest、keelPipeline 扩展 jar | `build/keel/plan.json` |
| `keelGenerate` | `managed_outputs` | `true` | source-generation plan | 写出 source-generation plan 中的文件 |
| `keelGenerateSources` | `managed_outputs` | `true` | generated source/resource task config | `<module>/build/generated/keel/main/kotlin` 与 `<module>/build/generated/keel/main/resources` |
| `keelUpdate` | `managed_outputs` | `true` | `keel.lock`、模型切片、当前与历史生成器 | 三方合并 `SHARED`，仅允许 `ANNOTATED` 声明添加注解与安全导入，校验 `OWNED`，冲突以标记保留 |
| `keelAccept` | `managed_outputs` | `true` | `keel.lock` 与已解决冲突的产物 | 推进 `keel.lock` 到已渲染的生成指纹与最终源码哈希 |
| `keelAnalysisPlan` | `build_evidence_only` | `false` | `analysis.inputDirs` | `build/keel/analysis-plan.json` |
| `keelAnalysisGenerate` | `managed_outputs` | `false` | analysis plan | 导出固定根下的 Flow JSON、archify candidates 与 detail 子图 |
<!-- /CAPABILITY_CONTRACT:PUBLIC_TASKS -->

`build/keel/*` 是 `build/` 下的本地 generated evidence，不是 committed source truth。

## 最小 Source Generation 入口

以 `keel new --project shop-api` 为例，根目录的 `keel.yaml` 如下。插件和 CLI 都从这里读取配置：

```yaml
project:
  basePackage: com.shop_api
  layout: multi-module

modules:
  contract: contract
  domain: domain
  application: application
  adapter: adapter
  start: start

model:
  dir: model
  include: ["*.model.yaml"]

regeneration:
  lockFile: keel.lock

templates:
  preset: ddd-default
  conflictPolicy: skip
```

在业务工程根目录执行 `.\gradlew.bat keelPlan`（Unix：`sh ./gradlew keelPlan`），检查 [`build/keel/plan.json`](plan-json.md) 中的目标路径和归属。分析任务另从 `analysis.inputDirs` 读取[编译器产物](analysis-outputs.md)，多模块工程按模块填写，例如 `domain/build/cap4k-code-analysis`。

`sources` 已从 `keel.yaml` 移除：模型是唯一结构声明来源，写 `sources` 会得到 `CONFIG` 错误。

同一份 `keel.yaml` 也是 CLI `keel render` 的输入。构建期扩展 jar 通过 `keelPipeline` 配置声明：

```kotlin
dependencies {
    keelPipeline(files("codegen/plugins/enum-translation.jar"))
}
```

`keel.yaml` 的完整键集见 [keel.yaml reference](keel-yaml.md)。

### 可选读模型

普通 Query 的输入和结果在 application，QueryHandler 在 adapter，可直接复用仓储或组合读取。需要独立读模型时，由项目通过 `keelPipeline` 选择产物扩展，运行依赖仍由项目声明。不要为联表读取改变写聚合的引用和生命周期。

`generators.aggregate-projection` 不再是内置选项。移除该项；若需独立生成，可让扩展从 `ArtifactAddonContext.model` 读取规范模型，在 adapter 中规划 `GENERATED_SOURCE`，模板放在 `keel/addons/<贡献 ID>/` 下。停用时移除对应依赖和扩展配置，重跑 `keelGenerateSources`、`keelPlan` 和 `keelAgentSnapshot`，按[产物归属](outputs.md#generated-source)检查旧文件。

### 扩展使用本地文件

需要额外文件的产物扩展可在 SPI v1 实现 `LocalInputArtifactAddonProvider`。例如在贡献的 `options` 中配置 `file: rules/labels.txt`，用以下方法声明必需输入：

```kotlin
override fun localInputPaths(options: Map<String, String>) = listOf(options.getValue("file"))
```

路径相对于项目根，以 `/` 分隔；使用可入库、非敏感的普通文件。声明只根据选项返回路径，不做 I/O。规划时用 `context.localInputs.getValue(context.options.getValue("file") as String)` 读取该贡献的字节。发现与 Agent 检查不调用扩展的 `plan`，也不连接在线服务。

只改文件内容也会触发 `keelGenerateSources` 重算，使旧计划证据过期；缺文件时按诊断中的扩展、贡献和路径恢复。未声明的文件访问不在跟踪范围内。扩展和贡献按各自 ID 排序，不改变模板覆盖目录等显式顺序。同一规范化输出路径只能有一个声明者，`OVERWRITE` 只决定如何处理磁盘上的已有文件。

## 任务边界

| Boundary | 说明 |
| --- | --- |
| `keelAgentSnapshot` | read-only project/capability inspection；默认不连接 live external source。 |
| `keelPlan` / `keelGenerate` | ordinary source generation，读取模型切片和 type manifests。 |
| `keelGenerateSources` | 输出 `GENERATED_SOURCE` 与 `GENERATED_RESOURCE`，roots 分别在 `<module>/build/generated/keel/main/kotlin` 与 `<module>/build/generated/keel/main/resources`。 |
| `keelUpdate` / `keelAccept` | 再生成与显式确认：按 lock 重渲染后三方合并 `SHARED`、核对 `ANNOTATED` 消息结构和 `OWNED` 文件，冲突解决后由 `keelAccept` 推进 lock。 |
| `keelAnalysisPlan` / `keelAnalysisGenerate` | analysis/observation path，使用 source id `ir-analysis` 和 generator id `flow`；输出固定在 `build/keel/views/flows/`。 |
