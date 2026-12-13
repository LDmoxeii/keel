# Generator Input Projection

> 历史资料，不代表当前版本。请从 [Keel 使用入口](../../../public/index.md)查阅现行用法。

按 [模型输入](../../../public/reference/model-input.md) 把结构写进切片。聚合字段、引用和约束由模型表达，项目技术列由模板补充。模型上的操作、入口与事件不代替代码里的业务判断。用 [配置说明](../../../public/reference/keel-yaml.md) 确认切片目录和输出路径。

## Type Manifests

`types.enumManifests` 和 `types.valueObjectManifests` 是相邻类型输入路径。

`design/enums.json` 通过 `types.enumManifests` 管理 Business Enum。参考项目中，`ReleasePolicy` 包含 `IMMEDIATE` 和 `PAID`，`MediaProcessingResultStatus` 包含 `SUCCEEDED` 和 `FAILED`。这些 enum 帮助作者避免裸值漂移，并让 model field type、domain type 和 generated output 保持一致。

`design/value-objects.json` 通过 `types.valueObjectManifests` 管理 Value Object。参考项目中，`MediaProcessingResultSnapshot` 属于 `MediaProcessingTask` 聚合语境，显式声明 `persistence = { kind = "json" }`，并包含 `mediaProcessingTaskId`、`contentId`、`externalTaskId`、`resultStatus`、`assetSha256`、`assetLocation`、`completedAt` 等字段。省略 `persistence` 时只生成纯值，不再隐式采用 JSON。

type manifest 的目标是表达类型边界。不要把 adapter payload 直接投影成 Value Object，也不要把 enum 当作业务 policy 的全部。

## Module Layout

module layout 要和 [Architecture](../architecture/index.md) 对齐。需要生成 Endpoint 或 Integration Event payload 时，还要配置 dependency-leaf `contractModulePath`；`domainModulePath`、`applicationModulePath` 和 `adapterModulePath` 则继续指向内部实现层。参考项目的 Gradle extension 中这些角色可分别指向：

- `cap4k-reference-content-studio-contract`（仅在项目选择 contract-owned artifact 时需要）
- `cap4k-reference-content-studio-domain`
- `cap4k-reference-content-studio-application`
- `cap4k-reference-content-studio-adapter`

start module 不属于 generator module mapping；它由项目结构本身保留为 `cap4k-reference-content-studio-start`，负责运行时装配。`contractModulePath`、`domainModulePath`、`applicationModulePath` 和 `adapterModulePath` 决定 generated output 和 checked-in skeleton 应该落在哪里，也帮助 plan review 判断 module placement 是否正确。contract module 只承载 published Endpoint/Integration Event shape 与轻量 contract API 依赖，不依赖本服务 domain、application、adapter、Spring 或 transport implementation。

如果 plan output 显示 Query handler、capability-handler 或 persistence adapter 的物理位置和作者预期不同，先回到 module layout 和 generator input projection 检查，不要直接移动生成文件。

## keel.yaml Configuration

在 `keel new` 创建的 Web/JPA 工程中，`model/*.model.yaml` 装配后只要有聚合，就会规划入库实体和工厂，以及构建侧 Strong ID、Schema、标准仓储与身份元数据。无需在 `keel.yaml` 增加 `generators.aggregate: {}`；空模型不生成聚合代码。

修改模型后，用 `keel update --project .` 写入工厂和实体等需提交的源码。执行 Gradle `clean build` 时，`keelGenerateSources` 会为 domain 和 adapter 重建托管源码并接入 Kotlin 编译。application 可直接使用 domain 公开的 `S*.predicate`；模型中声明了 `transport: http`、`context`、`method` 和 `path` 的入口会在 adapter 生成 typed Binding，由 start 的 HTTP starter 注册，无需额外开关或手写注册。

`keel.yaml` 选择模型目录、类型清单和项目模板；构建脚本声明插件。例如：

```yaml
project:
  basePackage: com.only4.cap4k.reference.contentstudio
  layout: multi-module
modules:
  contract: cap4k-reference-content-studio-contract
  domain: cap4k-reference-content-studio-domain
  application: cap4k-reference-content-studio-application
  adapter: cap4k-reference-content-studio-adapter
types:
  enumManifests: [design/enums.json]
  valueObjectManifests: [design/value-objects.json]
model:
  dir: model
  include: ["*.model.yaml"]
templates:
  preset: ddd-default
  overrideDirs: [codegen/templates]
```

业务字段和约束来自模型。覆盖目录里的 `aggregate/entity.kt.peb` 统一生成项目父类与原生注解，业务方法写在具体实体中。

## Feedback Signals

这些信号说明输入投影需要回到前面的 authoring 圈：

- schema 中的 Aggregate table 和模型边界不一致。
- 检查 `operations` 中命令和查询的实际写入语义是否与设计一致。
- `types.valueObjectManifests` 中的类型没有值语义。
- `types.enumManifests` 中的 enum 被用来隐藏复杂 policy。
- module path 导致 generated output 落到错误层。
- `keel.yaml` 里声明了输入，但业务叙述和 tests 无法解释这些输入。

输入投影的目标是让 generator 看见正确事实，而不是让 generator 修正不清晰的设计。
