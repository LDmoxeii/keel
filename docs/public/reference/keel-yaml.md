# keel.yaml

`keel.yaml` 是生成器的唯一配置源。Gradle 插件与 CLI 读同一份文件，构建脚本里没有配置块。业务建模解释见 [模型输入](model-input.md)。

## 位置与读取

- 固定路径 `<projectDir>/keel.yaml`；没有第二个候选位置，不支持拆分文件。
- 一次读取、一次解析；同一条命令只读一次文件，解析结果同时供配置侧与 `model:` 侧使用。
- YAML 1.2 core schema；同层重复键报错，只允许单个文档。只有 `true`/`false` 是布尔，`yes`/`on`/`off`/`no` 是字符串。
- 未知键一律报错。唯一例外是 `model:` 子树，它只由模型加载器解释。
- 不读环境变量决定行为；所有输入来自 CLI 参数或本文件。

## 段与解释方

一个键只有一个解释方。

| 段 | 解释方 | 说明 |
| --- | --- | --- |
| `project` | 配置侧 | `basePackage`、`layout` |
| `modules` | 配置侧 | 模块角色 → 仓库相对路径 |
| `analysis` / `database` / `regeneration` | 配置侧 | 分析输入、方言和再生成 |
| `types` | 配置侧 | 类型注册表与清单文件 |
| `generators` | 配置侧 | 生成器 id → options |
| `templates` | 配置侧 | 预设、覆盖目录、冲突策略 |
| `artifactLayout` | 配置侧 | 产物路径规则，只写需要覆盖的键 |
| `model` | 模型加载器 | 切片目录与 include 规则 |

## 完整形状

```yaml
project:
  basePackage: com.acme.demo        # 必填
  layout: multi-module              # single-module | multi-module，默认 multi-module

modules:                            # 角色 -> 仓库相对路径；multi-module 时必填
  contract: contract
  domain: demo-domain
  application: demo-application
  adapter: demo-adapter
  start: demo-start                 # 可选
  project: .                        # 可选，图类产物的落点，默认 .
  endpoint-client: demo-client      # endpoint-rpc 时使用

model:                              # 本段只由模型加载器解释
  dir: model
  include: ["*.model.yaml"]

types:
  registry:                         # 内联类型注册表
    Money:
      fqn: java.math.BigDecimal
      converter: { kind: nested }   # none | nested | explicit
  registryFile: ""                  # 项目相对路径；与内联 registry 合并，名字不得重复
  enumManifests: []                 # 项目相对路径列表
  valueObjectManifests: []

analysis: { inputDirs: [] }
database: { dialect: h2 }
regeneration: { lockFile: keel.lock }

generators: {}                      # id -> { options: {...} }

templates:
  preset: ddd-default
  overrideDirs: []                  # 项目相对路径；构造配置时解析为绝对路径
  conflictPolicy: skip              # skip | overwrite | fail，大小写不敏感
  templateConflictPolicies: {}      # templateId -> 策略

artifactLayout: {}                  # 只写需要覆盖的键，其余取默认值
```

## 段内规则

### project 与 modules

- `project.basePackage` 必填，且必须是合法的 Kotlin 包片段。
- `layout: multi-module` 时 `modules` 至少声明一个角色；`layout: single-module` 时 `modules` 必须为空或省略。
- 模块值是仓库相对路径，统一用 `/`；不允许绝对路径（含盘符相对路径 `C:outside`）、`..` 和空段。
- 当前生成器认识的模块角色是 `contract`、`domain`、`application`、`adapter`、`start`、`project`、`endpoint-client`；其它角色原样保存但不参与生成。

#### 契约源码与独立消费

默认脚手架把 Endpoint 和集成事件载荷放在独立的 `contract` 模块。它是产物角色，不是新的业务层。多模块只在规划这些产物时要求 `modules.contract`。与实现角色共用模块会提示具体路径和分离建议，但不阻止本地生成。单模块仍在项目根生成。

独立交付需要两类证据：

1. 在提供方运行 `./gradlew keelPlan --check-contract-dependencies`。按模块目录定位实际 Gradle 子项目，从消费方解析 JVM API 和运行时依赖图，检查轻量 `keel-contract-api` 是否暴露，拒绝反向依赖本构建的实现项目或 Keel Runtime。单模块、混用或无法解析必要证据时检查失败。无契约产物时不执行这项检查。
2. 在独立工程只依赖实际契约制品，编译使用其请求、响应或事件的代码，并核对 `compileClasspath` 与 `runtimeClasspath` 没有引入提供方实现。第一步不是任意第三方依赖的纯度分析，也不替代这一步。

普通 `keel render`、`keelPlan`、`keelGenerate` 和 Agent 快照只说明源码归属，不证明可独立消费。

### types

- `types.registry.<name>` 的类型名是简单名，不得覆盖 Kotlin 内建类型。
- `converter.kind: none` 与 `nested` 不接受 `fqn`；`explicit` 必须给 `fqn`。
- `registryFile` 读取 JSON 对象；与内联 `registry` 同名即报错。注册表文件保留既有 `converter: false | "nested" | "<Fqn>"` 形状。
- `enumManifests` 与 `valueObjectManifests` 在运行时分别接到 `enum-manifest` 与 `value-object-manifest` 源。

### generators

- 键是 Provider id，值只允许 `options`。
- `options` 是 `Map<String, Any?>`：字符串、布尔、整数、浮点、数组与嵌套映射都保留原类型，不统一转成字符串。
- 项目相对路径在进入 Provider 前按 `projectDir` 解析成绝对路径，因此 CLI 与 Gradle 得到同一组输入。
- options 的语义归各 Provider 所有，配置侧不做第二次解释。

### 模型中的同步操作与标准分页

在 `*.model.yaml` 声明内部同步操作。默认模板为无有效输入字段的 Command、Query 和 Capability 各生成独立的 `data object Request`，例如 `Mediator.queries.ask(HealthQry.Request)`。有字段时仍构造 `Request(...)`。没有业务输出的 Command 使用 `Command<Unit>`；有输出时返回操作自己的 `Response`。这不改变可靠消息编解码，也不决定 HTTP 请求体、响应体或状态码。

标准分页在 Query 与 HTTP Endpoint 各自声明，例如下例中的 `DemandSummary` 是模型中已声明的 read-model：

```yaml
operations:
  PageDemands:
    kind: query
    context: demand
    pageElement: DemandSummary
    input:
      keyword: { type: string }
endpoints:
  PageDemands:
    transport: http
    context: demand
    method: POST
    path: /demands/page
    pageElement: DemandSummary
    input:
      keyword: { type: string }
```

两侧请求都补齐 `pageNum: Int = 1` 和 `pageSize: Int = 10`，响应各自包含 `pageNum: Int`、`pageSize: Int`、`totalCount: Long` 和 `items` 列表。Handler 显式映射业务数据和各自的元素类型。`pageElement` 不与显式 `output`、手写页码/大小或 `paging: false` 混用。异型结果用显式 `output`；仅需 Query 分页输入可用 `paging: true`。列表本身不触发分页。

### templates

- [公司模板示例](db-schema.md)：`overrideDirs: [codegen/templates]` 下按 `aggregate/entity.kt.peb` 覆盖实体模板，不为父类附加列增加业务字段。
- `overrideDirs` 在构造配置时解析成绝对路径，模板解析器不依赖进程工作目录。
- `conflictPolicy` 与 `templateConflictPolicies` 的值是 `skip | overwrite | fail`。
- 预设模板从 `presets/<preset>/` 读取；扩展 jar 的模板从 `keel/<templateId>` 读取。
- 模板必填值用 `{{ required(value, "value") }}` 拒绝缺失或空白，可选值用条件或 `default`。Kotlin 类型声明中单独作为名称的插值也不能缺失。显式导入仍用 `use("java.time.Instant")`。排错时按 `phase` 区分模板查找、解析、导入收集和最终求值；结合生成器或扩展、模板、模块角色及相对产物路径定位，不依赖回显模板内容。

### artifactLayout

- `artifactLayout` 的键名与 API 字段同名，值形状与对应 data class 相同：
  - `PackageLayout`：`packageRoot`、`packageSuffix`、`defaultPackage`
  - `OutputRootLayout`：`outputRoot`
  - `ArtifactLayoutRule`：`id`
- 未写的键取 API 默认值，YAML 侧不复制默认值。

## 错误

格式固定：

```text
[keel.yaml] <键路径>: <期望>；实际 <实际>
```

| 场景 | 结果 |
| --- | --- |
| 文件不存在、YAML 语法错误、重复键、多文档 | `CONFIG` |
| 未知键、类型不符、必填缺失、绝对路径/`..`/盘符相对路径、`single-module` 却声明 `modules` | `CONFIG` |
| `model:` 子树错误 | 模型加载器自己的错误码，CLI 原样透出 |

## 两个入口

```text
keel render --project <dir> [--out <dir>] [--plugin <jar>]... [--verbose]
```

| 入口 | 配置读取 | 渲染 |
| --- | --- | --- |
| `keel render` | 一次读 `keel.yaml` | `KeelRenderer` → 共享渲染组装 → `DefaultPipelineRunner` |
| Gradle `keel*` 任务 | 每个任务读一次 `keel.yaml` | 同一渲染组装 → 同一个 `DefaultPipelineRunner` |

`keel render --project <dir>` 与 `./gradlew keelGenerate` 产出同一批文件、同样内容；差异只允许出现在 Gradle 自己的任务日志与 `build/` 元数据。

退出码固定：`0` 成功、`2` 配置/模型/插件装载错误、`1` 内部错误。成功时 stderr 为空，stdout 只写一行摘要（`--verbose` 时加 plan 明细）。
