# Outputs

先查 `plan.json` 的 `outputKind`、模块和实际路径，再看 `conflictPolicy` 与入库源码的 `ownership`。模块归属不等于可编辑性。

## Output Kinds

| `outputKind` | 典型 root | Ownership |
| --- | --- | --- |
| `CHECKED_IN_SOURCE` | `<module>/src/main/kotlin` | 首次 materialization 的 committed skeleton 或 type source；existing file 固定 SKIP。 |
| `GENERATED_SOURCE` | `<module>/build/generated/keel/main/kotlin` | build-owned generated source；可被覆盖。 |
| `GENERATED_RESOURCE` | `<module>/build/generated/keel/main/resources` | build-owned generated resource；可被覆盖并注册进 `main` resources。 |
| `OUTPUT_ARTIFACT` | artifact-specific root | non-source artifact output kind；具体使用情况以 `plan.json` 为准。 |

## Checked-In Source
`keelGenerate` 首次落地，已有源码固定 `SKIP`。`keelUpdate` 使用纯生成基线同步模型与模板变化，不能以删除受管文件代替更新。

- `SHARED`：根与子实体、工厂、清单业务枚举、Command 和手写处理器做三方合并。模型业务属性直接声明在具体实体。预设普通业务字段 `private set`，ID 和需维护的关联保留 `internal set`。在实体中写业务方法；可选公开无参 `onCreate` / `onDeleted` 优先于已有扩展，每次只调用一种，异常外抛。迁移扩展时同步修改调用方并移除重复实现；不生成独立行为文件。
- `ANNOTATED`：Endpoint、Query、Capability 消息及嵌套请求、结果仅允许添加类和属性注解与安全显式导入。操作身份、标记接口、字段、顺序、类型、可空性和默认值由模型决定。不要让公开契约依赖具体传输实现。
- `OWNED`：手改漂移不覆盖。增强目标删除、改名或竞争时解决冲突后再接纳；接纳不替代结构核验。

[公司统一映射](db-schema.md)放入项目模板，个性化接口、注解、额外属性与方法可留在实体源码。项目父类不能代替具体类中的业务声明。

## Generated Source

`keelGenerateSources` 同时导出 `GENERATED_SOURCE` 与 `GENERATED_RESOURCE`。Generated Kotlin root：

```text
<module>/build/generated/keel/main/kotlin
```

这个目录由构建维护，不放手写源码。`keelGenerateSources` 和 `keelGenerate` 先规划、渲染并检查路径，再一起写入当前产物、移除已确认归属的过期文件并更新 `build/keel/generated-source-managed-roots.json`。模板或路径错误不会先清空上轮结果。

受管目录只限定搜索范围。过期文件必须与清单中上次发布的路径和内容摘要一致，并且未被 Git 跟踪，才会自动删除。停用扩展后重新生成；若遇到手改、入库或无归属记录的旧文件，任务会指出路径并在写入前停止。先将需要保留的内容移出生成目录，或恢复已记录的生成版本，再重试。不要清空整个目录来解决冲突。

如果写入报 `rolled back`，排除存储故障后重试原命令。报 `restore before retry` 时，先按列出的相对路径比对保留的原件和当前文件，保留手改后再恢复、重试。不要强制覆盖源码。此恢复针对运行中报告的写入故障，不保证断电或进程被终止时跨目录原子提交。`keel update` 的显式合并冲突仍保留冲突标记和纯候选，锁不推进；解决后再接纳或更新。

强 ID、身份元数据、标准仓储、`S*`、独立转换器、字段派生的局部枚举、自动 HTTP 绑定与 RPC 基础设施由构建重建，不进入 `keel.lock`。模型唯一键落实在入库实体的 `@Table(uniqueConstraints = …)` 与模型 DDL 中，不另生成 `Unique*` 类。清单枚举及其嵌套 `Converter` 则随入库源码维护。

显式 JSON persistence projection 产生的 `<ValueObjectName>JsonAttributeConverter` 属于这里；Value Object class 本身仍留在 checked-in domain source。

## Generated Resource

Generated resource root：

```text
<module>/build/generated/keel/main/resources
```

`GENERATED_RESOURCE` 与 generated Kotlin 一样由 build 拥有，按同一批次更新和清理。Gradle 会把它注册进 `main` resources，并让资源消费任务依赖 `keelGenerateSources`。Endpoint RPC 的 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 属于这类输出；不要把生成的 metadata 复制到 checked-in resources 或直接手改。

## Output Artifact

`OUTPUT_ARTIFACT` 表示不属于 ordinary Kotlin source ownership 的 artifact。按 artifact-specific output 审查：

- `generatorId`
- `templateId`
- `resolvedOutputRoot`
- `outputPath`
- `conflictPolicy`

不要因为 enum value 存在，就假设某个 built-in planner 一定使用 `OUTPUT_ARTIFACT`。

## Generated Vs Handwritten Ownership

| Situation | 正确读法 |
| --- | --- |
| file is under `src/main/kotlin` | 它是 first-materialized checked-in source；确认 `outputKind` 和 `templateId` 后直接按项目源码管理，首次生成跳过已有文件，再生成按 `ownership` 处理。 |
| file is under `build/generated/keel/main/kotlin` | build owns it；改 input、template 或 source skeleton，不手改 generated source。 |
| file is under `build/generated/keel/main/resources` | build owns it；改 input、template 或 generator configuration，不手改 generated resource。 |
| skeleton has empty handler body | 它可能是 intended handwritten slot；不要只因空实现而删除。 |
| source snapshot was copied elsewhere | Snapshot 是 evidence 或 learning material，不是 active generator output。 |

## Review Fields

generation 前，或在 generated-capable surfaces 附近手写前，先检查：

- `generatorId`
- `templateId`
- `outputKind`
- `resolvedOutputRoot`
- `outputPath`
- `conflictPolicy`

这些字段共同定义 ownership。单个 path segment 不够。
