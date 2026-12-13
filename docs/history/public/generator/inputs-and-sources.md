# Inputs And Sources

> 历史资料，不代表当前版本。请从 [Keel 使用入口](../../../public/index.md)查阅现行用法。

源生成读取 [模型切片](../../../public/reference/model-input.md)、[keel.yaml](../../../public/reference/keel-yaml.md) 及其选择的类型和模板。分析通道读取实际源码；两类输入不能互相替代。

## 模型中的 add-on 制品

在 `keel.yaml` 中启用内置贡献：

```yaml
pipelineExtensions:
  keel:
    contributions:
      only-engine-validator: {}
```

制品声明放在 `*.model.yaml`，例如：

```yaml
extensions:
  keel:
    only-engine-validator:
      - package: account
        name: ValidAccount
        message: 账号无效
        targets: [FIELD]
        valueType: String
```

`extensions.<扩展 ID>.<贡献 ID>` 的值是对象或列表。一个贡献跨切片追加声明时，各切片都使用列表，顶层列表按制品集合计算生成身份，私有字段中的嵌套列表则保留顺序。来源文件和切片顺序只用于定位与诊断，不决定制品内容。扩展和贡献 ID 必须同时匹配已安装的 `ArtifactAddonProvider`；声明本身不安装插件。外部插件通过 `keelPipeline` 或 CLI 的 `--plugin` 加载，在 `ArtifactAddonContext.modelInputs` 中逐切片读取 `file`、`path` 和 `content`，自行校验私有字段。核心模型字段仍严格校验。

Validator 生成注解及嵌套校验器骨架；手写校验逻辑和运行时 JSON Schema 不属于模型输入。

## 结构与物理映射

在模型中声明聚合、受管字段和约束；技术列与公司约定走 [项目原生映射](../../../public/reference/db-schema.md)。DDL 是只读视图。操作和入口分别建模，命令处理器的业务判断与事务选择写在代码中。

## Type Inputs

`types.valueObjectManifests` 和 `types.enumManifests` 是 type input，不是普通配置附件。

`types.valueObjectManifests` 用来声明 Value Object，尤其是 JSON-backed composite value、字段、owner 和 storage 方式。它帮助 generator 生成可提交的类型结构，并让 schema marker 与 domain type 对齐。

`types.enumManifests` 用来声明 Business Enum。除既有 `value` / `name` / `desc` shape 外，可通过有序 `fields` 显式声明类型化 constructor properties；每个 item 必须提供所有声明属性，nullable 属性也要显式写 `null`，且 schema 不提供默认值。首版支持 `String`、`Boolean`、`Byte`、`Short`、`Int`、`Long`、`Float`、`Double`、`BigInteger`、`BigDecimal` 和 canonical enum constant reference，不支持集合、Value Object 或 raw Kotlin expression。

manifest Business Enum 由 `keelGenerate` 首次物化到 domain `src/main/kotlin`，plan ownership 为 `CHECKED_IN_SOURCE`、conflict policy 为 `SKIP`。作者可在 checked-in enum 中增加领域逻辑；再次 `keelGenerate` 跳过已有文件，`keelUpdate` 按共享源码合并。它是 ordinary authoring source；`keelGenerateSources` 可以读取 manifest 以解析其他 build-owned artifacts 的类型，但不会物化或覆盖 Business Enum。基础 `value`、`description`、`valueOfOrNull` 和 nested `Converter` API 保持不变。

如果一个类型缺少值语义，不应为了生成方便放进 value-object manifest。如果一个 enum 实际隐藏复杂 policy，应回到 domain modeling 设计 policy，而不是把 enum 当作全部业务规则。

## Source Analysis Inputs

analysis generation 使用独立输入面，不和普通 source generation 混在一起。DSL selection 是 `analysis.inputDirs`。

compiler analysis output root 是 `build/cap4k-code-analysis`。analysis generator 读取的必要 IR 文件包括：

- `nodes.json`
- `rels.json`
- `aggregate-elements.json`；没有 Aggregate element 时也必须存在并写为 `[]`

`design-elements.json` 仍是可选 input。Compiler analysis may also emit design and aggregate metadata, but Flow uses only graph relationships. `keelAnalysisPlan` / `keelAnalysisGenerate` use source id `ir-analysis` and route to generator id `flow`.

这条路径用于观察已经存在的代码结构。Flow artifacts 是 observation evidence，不是 模型输入；analysis path 不生成 ordinary source skeleton，也不是 `keelPlan` / `keelGenerate` 的输入替身。

## 核对结果

先检查 `keelPlan` 的产物和归属，再按 [输出边界](../../../public/reference/outputs.md) 更新。核验实际声明使用 [keel verify](../../../public/commands/verify.md)，行为用项目测试验证。
