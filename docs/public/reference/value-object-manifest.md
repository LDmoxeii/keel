# Value Object Manifest

先判断领域语义，再决定是否需要生成。领域值对象表达有名称的业务概念，没有独立的实体身份，按业务属性判等，通常不可变。它不必持久化、归属某个聚合、成为实体字段或被使用多次。只在退款行为中出现一次的 `RefundDecision` 也可以是值对象，直接用 Kotlin 表达即可。

“可复用”是能力，不是使用次数的门槛。命令、查询响应、事件等可以与值对象共用字段结构，但消息不会因为不可变或按值判等就自动成为领域值对象。

下文描述清单格式，不是模型切片的类型语法。省略持久化投影不会默认生成 JSON 转换器；这不等于可以把任意值对象直接映射为数据库列。不要把清单的 `aggregates`、`persistence` 键照搬到 `types.<名称>` 下。

模型切片用 `types.<名称>.kind: value-object` 声明值对象。下面的 `types.valueObjectManifests` 是 `keel.yaml` 中的清单路径列表。配置该列表不等于为模型中的同名类型补齐持久化映射，参见 [Bill.total 的已知限制](https://github.com/LDmoxeii/keel/issues/247)。

```yaml
types:
  valueObjectManifests:
    - design/value-objects.json
```

参考项目示例文件是 `design/value-objects.json`。

manifest root 必须是 JSON array；array 中每一项声明一个 Value Object type。

## Entry 结构

| Key | Type | Required | 说明 |
| --- | --- | --- | --- |
| `name` | string | yes | Value Object type name。 |
| `package` | string | yes | generated class package。 |
| `aggregates` | string array | no | 省略或为空表示 shared；non-empty list 表示 aggregate-owned，最多一个 owner。 |
| `persistence` | object | no | 省略表示纯 Value Object；当前只支持显式 `{ "kind": "json" }` 投影。 |
| `description` | string | no | description metadata。 |
| `fields` | field array | no | Value Object fields。 |

field item：

| Key | Type | Required |
| --- | --- | --- |
| `name` | string | yes |
| `type` | string | yes；使用 Kotlin-style type expression，nullability 写在类型中的 `?`。 |
| `defaultValue` | string | no |

`type` 会在 canonical compilation 阶段解析为 structured type tree。支持 builtin、named type、`List<T>`、`Set<T>`、`Map<K, V>`，并允许在任意层递归使用 `?`，例如 `List<Money?>?`。不支持 mutable collection、`Collection`、`Iterable`、`Sequence`、array、tuple 或任意 generic type。

## Shared 形态

```json
[
  {
    "name": "MoneyAmount",
    "package": "com.acme.demo.domain.values",
    "fields": [
      { "name": "amount", "type": "java.math.BigDecimal" },
      { "name": "currency", "type": "String" }
    ]
  }
]
```

`aggregates` 省略或为 `[]` 时表示 shared；manifest 会按 shared name 检查重复。这个声明没有 `persistence`，因此只生成纯 Value Object，不生成 persistence converter。

## Aggregate-Owned 形态

```json
[
  {
    "name": "MediaProcessingResultSnapshot",
    "aggregates": ["MediaProcessingTask"],
    "package": "com.only4.cap4k.reference.contentstudio.domain.aggregates.media_processing_task.values",
    "persistence": { "kind": "json" },
    "description": "media processing result snapshot",
    "fields": [
      { "name": "mediaProcessingTaskId", "type": "MediaProcessingTaskId" },
      { "name": "contentId", "type": "ContentId" },
      { "name": "externalTaskId", "type": "String" },
      { "name": "assetLocation", "type": "String" }
    ]
  }
]
```

`MediaProcessingResultSnapshot` 显式选择 JSON persistence projection。Value Object 本身仍是纯值；独立的 build-owned `MediaProcessingResultSnapshotJsonAttributeConverter` 负责 persistence conversion。

JSON projection 只把整个 Value Object 映射为一个数据库 attribute。它不会把 `amount`、`currency` 等内部成员展开成独立列，也不会生成可移植的 nested Criteria/Schema path。需要按内部成员稳定查询时，应先显式建模为普通列/关联；relational 或 embedded Value Object projection 不在当前能力内，不能把省略 `persistence` 或选择 JSON 理解为已经获得结构化查询能力。

## 归属与存储方式

- `aggregates` 可省略。
- 省略 `aggregates` 或写成 `aggregates: []` 表示 shared。
- `aggregates` 最多只能声明一个 owner。
- `persistence` 可省略；省略表示不生成 persistence projection。
- 当前唯一支持的 projection 是 `persistence: { "kind": "json" }`。
- persistence projection 只通过 `persistence` 字段声明；schema 不接受 `storage`。
- shared Value Object name 不能重复。
- 同一个 owner 下的 Value Object name 不能重复。
- 归属通过 `aggregates` 表达。

## 生成输出说明

| Output | 说明 |
| --- | --- |
| Value Object class | checked-in pure-value source，通常进入 domain package；existing file 固定 SKIP。 |
| JSON converter | 显式 `persistence.kind = "json"` 时生成独立 `<ValueObjectName>JsonAttributeConverter`，属于 build-owned generated source。 |

## 常见检查

- 在 `keel.yaml` 中直接为 `types.valueObjectManifests` 列出清单路径，不增加 `files` 层。
- 同一个 shared Value Object name 不能重复。
- 同一个 aggregate owner 下的 Value Object name 不能重复。
- `aggregates` 最多声明一个 owner。
- nullability 必须写在 `type` 中，不能再声明 `nullable`。
- 需要 JSON persistence 时显式声明 `persistence.kind = "json"`；否则省略 `persistence`。
- 显式 default 必须能被 semantic compiler 安全投影；不支持的表达式会按 field path 失败。
