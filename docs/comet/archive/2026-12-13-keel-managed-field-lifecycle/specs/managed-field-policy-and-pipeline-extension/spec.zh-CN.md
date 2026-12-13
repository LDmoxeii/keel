# 托管字段策略与流水线扩展：中文审阅稿

这是本 Change 的完整目标中文审阅稿，包括沿用的基线和本次新增或替换的行为。代码标识、策略键和验收 ID 保持原文。正式生成物是同目录的 [spec.md](spec.md)，本次五条需求的正式输入为 [delta.yaml](delta.yaml)；范围、协作和验收入口见 [brief.md](../../brief.md)。

## 先看本次变化

| 需求 ID | 变化 | 验收 |
|---|---|---|
| `managed-transitions` | 按生命周期和逻辑操作定义唯一字段写入方；受控软删除是独立的逻辑 `DELETE`，即使底层 SQL 是 `UPDATE`。 | A3–A5 |
| `mediator-execution-context` | 给现有执行上下文增加可读、可派生、可恢复的类型化入口，不引入第二套上下文。 | A1–A2 |
| `managed-admission-and-values` | 统一新对象接纳、真实插入和更新的供值规则：业务给事实，策略决定赋给哪些字段；缺值按操作明确处理。 | A3–A4、A6 |
| `managed-soft-delete` | 聚合根软删除的墓碑和删除审计一起写入、一起回滚；版本和数据库生成字段仍由各自的持久化方维护。 | A5–A6 |
| `model-schema-input-no-db-annotations` | `managed`、`references` 和结构化物理声明继续生效；删除 DB 机器注释协议，普通描述不参与生成决策。 | A7 |

## 1. 目标与既有能力边界

Keel 以精确的策略键表示每个由基础设施托管的持久化字段。在生成器规划之前，将策略解析为统一模型（Canonical Model）中的明确语义；运行时使用生成的元数据执行它。租户、组织、操作者、时间、版本、软删除都是这个机制的用例，不是固定字段清单，不靠属性名推断。

构建期采用一个 Pipeline Extension 安装入口。托管字段策略定义和制品扩展（Artifact Addon）是各有类型和权限的贡献，不是相互独立的发现入口。

该能力补充应用执行、工作单元（UoW）、owned 子实体工厂和语义值类型，保留以下规则：

- 最外层 `REQUIRED` Command 事务及其 UoW Context 仍是权威；先识别业务候选，再补值和最终识别脏字段。
- owned 子实体通过聚合图参与，不独立发领域事件。
- 纳入版本控制的 Factory、Behavior 只在首次生成时写入，已存在则 `SKIP`。
- 语义值类型不依赖持久化映射。本能力只定义 JPA/Hibernate 实现。

## 2. 模型输入与数据库映射

**本次需求：`model-schema-input-no-db-annotations`（A7）。**

### 模型是生成输入，DDL 是输出

- 模型字段 `managed` 选择精确策略，`references` 声明聚合引用。物理主键、列、类型、可空性、默认表达式、唯一性、生成列和关系证据来自模型及其物理映射，独立于策略选择。内部快照仍可传递这些结构化数据，但不读数据库或 SQL 来定义模型。DDL 只从模型派生，不作为生成输入。
- 删除整个 DB 自定义机器注释协议，包括 `@Managed`、`@RefAggregate`、`@RefId`，不恢复 `@IdStrategy` 或 `@Inherited`。不写、不读、不校验这些标记，不留兼容入口，也不改存量数据库注释。普通描述照常传递，不被合成注解覆盖；即便描述里有人写了相同外形的文本，也只当作文字，不当作配置，不剥离、不报注解错误。

### 策略选择和来源证据

- `managed` 中的键区分大小写，使用点分隔的小写 kebab-case 段，格式为 `[a-z][a-z0-9-]*(\.[a-z][a-z0-9-]*)*`。投影传递结构化策略键和引用，不把它们改写成普通注释，也不从注释或属性名猜策略。
- 保留原优先级：模型字段显式 `managed` → 配置已有的精确列默认策略 → 角色默认策略（如 ID 默认）→ 普通字段不托管，必须确定策略的字段则报错。证据记录**为何选中**（模型字段显式声明、列默认、ID 默认）和**由谁定义**（内置、`(extensionId, contributionId)`），不再记录数据库注解来源。
- `identifier.*` 只可用于物理主键列，每个物理主键仍必须解析到一个 ID 策略。非主键使用 ID 策略、主键使用非 ID 策略、物理复合主键都拒绝，不从 JDBC 自增标记推断数据库 ID。继续通过模型使用 `managed: version`、`managed: soft-delete` 等策略，不改这些策略的行为。

## 3. Pipeline Extension 契约

### 安装与标识

- `PipelineExtensionProvider` 是构建期安装入口，提供有版本的 `PipelineExtensionDescriptor` 及类型化贡献。允许的贡献类型是 `ArtifactAddonProvider` 和 `ManagedFieldPolicyProvider`；未知类型报错，标记接口不授予插入执行钩子的能力。
- 发现路径为 `META-INF/services/com.only4.cap4k.plugin.pipeline.api.PipelineExtensionProvider`，构建期依赖配置为 `cap4kPipelineExtension`。旧 `cap4kAddon` 和直接发现 `ServiceLoader<ArtifactAddonProvider>` 入口移除，不留别名。
- 仓库分别配置扩展 ID、贡献 ID 和贡献级选项。贡献身份是 `(extensionId, contributionId)`；同一扩展下，不同类型也不能重用贡献 ID。Artifact Addon ID 还必须全局唯一，因为模板命名空间不含扩展 ID。

### 贡献权限与加载

- 托管字段策略贡献只从不可变项目配置及自身选项返回声明式定义。不得改来源快照或统一模型，不得规划无关制品、写文件或插入流水线阶段。
- Artifact Addon 在统一模型完成后规划制品，模板命名空间保持 `addons/<artifact-addon-id>/<path>`。同一扩展可以同时提供两类贡献，各自保留权限和诊断边界。
- 每次任务以 Keel API 的类加载器为父，给完整解析后的 `cap4kPipelineExtension` classpath 建一个 `URLClassLoader`。在同一个 classpath 发现一次提供方；校验 SPI 版本、扩展/贡献/Add-on ID 和配置引用；组装类型化注册表；保留 Add-on 的选项路由和模板归属；classpath 仍是 Gradle `@Classpath` 输入；任务结束关闭加载器。
- 非空 classpath 找不到提供方必须失败。提供方可以来自传递依赖，不承诺直接依赖与提供方一一对应，也不承诺一个扩展一个类加载器。构建期和应用运行时依赖必须分别显式声明，扩展不得暗改运行时依赖图。

## 4. 统一策略模型、生命周期与写入权威

**本次需求：`managed-transitions`；并在接纳、供值和软删除章节落实 `managed-admission-and-values`、`managed-soft-delete`。**

策略定义声明精确键、角色、默认创建入参、显式值规则、非空生命周期集、按操作的赋值方，以及语义类型。需要时另声明处理器标识（qualifier）、槽位（slot）和值适配器标识。字段名、列名、目标类型、可空性、主键身份及选择来源属于已解析字段，不属于可复用策略。每个字段在每次转换只能有一个实际赋值方；须能确定执行时点、可信输入、缺值行为、类型或适配方式、何时可见以及实际写列。

角色包括 `IDENTIFIER`、`VERSION`、`SOFT_DELETE`、`SCOPE`、`INITIALIZATION`、`ENRICHMENT`、`DATABASE_GENERATED`，用于校验和诊断。运行时由生命周期、操作权威和 qualifier 选中，不从属性命名推断。

### 创建入参与显式值

- `OMIT`、`OPTIONAL`、`REQUIRED` 只决定默认 Factory **首次生成**时的入参，不规定实体构造器，不限制手写 Factory，不决定 JPA 写列。
- `PRESERVE_IF_VALID`（有效则保留）、`REQUIRE`（须提供）、`REQUIRE_CONTEXT_MATCH`（须与上下文一致）要求 `ENTITY_ADMISSION`；`OVERWRITE`（由策略覆盖）原有用途要求 `ENTITY_ADMISSION` 或 `PERSISTENCE_ENRICHMENT`；受控软删除按独立删除权威处理。`FORBID`（禁止显式提供）可用于各阶段，受提供方/数据库占位规则限制。
- 定义只声明权威，不包含可执行校验。通用运行时校验语义类型、目标类型和可空性；具体所有者校验缺值、ID 版本和范围、哨兵、上下文相等及其他策略语义。

### 固定生命周期和语义类型

- 新实体接纳（`ENTITY_ADMISSION`）、真实 `INSERT`/`UPDATE` 写前补齐（`PERSISTENCE_ENRICHMENT`）、受控逻辑 `DELETE`、持久化提供方执行（`PERSISTENCE_PROVIDER`）、数据库执行（`DATABASE`）及受支持的回读，各按固定边界执行；应用不能以占位值冒充数据库最终结果。
- 一个策略不能同时使用 `ENTITY_ADMISSION` 和 `PERSISTENCE_ENRICHMENT`：两者的可见性和候选语义不同，须用不同的精确策略。不同操作确有不同所有者时，接纳可与提供方或数据库所有权共存。没有公开的构造回调：Factory 可先准备值，但运行时 Initializer 不在任意构造器内执行。
- 语义类型必须是非空引用：`TargetField` 代表解析后的实体字段类型；`FixedFqn` 代表一个明确的 JVM 语义类型。审计时钟采用 `java.time.Instant`，数据库存储和外部序列化分别适配。

### 按操作指定写入方

赋值方枚举为 `CALLER`、`FRAMEWORK`、`MANAGED_HANDLER`、`PERSISTENCE_PROVIDER`、`DATABASE`、`NONE`。它规定语义转换由谁负责，不等同于 JPA `insertable` 或 `updatable`。

| 逻辑操作 | 赋值方 | 必须满足的规则 |
|---|---|---|
| `INSERT` | `CALLER` | 调用方提供，接纳 Initializer 校验。 |
| `UPDATE` | `CALLER` | 托管字段不允许该组合。 |
| `INSERT` | `FRAMEWORK` | 由内置接纳 Initializer 负责。 |
| `UPDATE` | `FRAMEWORK` | 不允许，使用 Handler 或提供方权威。 |
| `INSERT` | `MANAGED_HANDLER` | 接纳 Initializer 与写前 Enricher 二选一。 |
| `UPDATE` | `MANAGED_HANDLER` | 由写前 Enricher 负责。 |
| `INSERT` / `UPDATE` | `PERSISTENCE_PROVIDER` / `DATABASE` | 分别走提供方或数据库阶段。 |
| 受控逻辑 `DELETE` | 显式声明的删除写入方 | 墓碑由受控删除路径和提供方映射负责；声明的删除字段在真实删除写入时处理，不借用普通 `UPDATE` 赋值权威。 |
| 任一操作 | `NONE` | 不允许该字段发生此转换。 |

扩展定义的应用运行时策略使用 `MANAGED_HANDLER`；`FRAMEWORK` 留给有标准所有者的内置策略。非 `NONE` 的操作必须有唯一执行所有者。

### 处理器标识和槽位

策略以精确键查找，不按前缀匹配。需要应用运行时行为的策略必须有非空白 qualifier；同一 qualifier 在应用内只属于一种 Handler，不在接纳 Initializer 和 JPA 持久化 Enricher 间混用。同一实体同一 qualifier 只有一个字段时 slot 可以为空；多个字段的 slot 必须非空白且互不重复，不能混用有 slot 和无 slot。slot 只协调同一种 Handler 内的字段；`Ordered`、`@Order` 和注入列表顺序都不提供跨 qualifier 的语义顺序。

## 5. 标准策略目录

### ID 策略

| 键 | qualifier | 默认 Factory 入参 | 显式值 | 生命周期 | `INSERT` / `UPDATE` 权威 |
|---|---|---|---|---|---|
| `identifier.uuid7` | `identifier.uuid7` | `OMIT` | `PRESERVE_IF_VALID` | 接纳 | 框架 / 无 |
| `identifier.assigned` | `identifier.assigned` | `REQUIRED` | `REQUIRE` | 接纳 | 调用方 / 无 |
| `identifier.database-identity` | 无 | `OMIT` | `FORBID` | 数据库 | 数据库 / 无 |

UUID7 是唯一内置的应用侧 ID 分配策略：保留有效显式 UUID7，拒绝非 v7 UUID，缺值最迟在接纳时分配。`assigned` 缺值报错，不分配；数据库 ID 禁止普通显式输入，允许直到提供方/数据库分配前为空。应用侧策略使用生成的、与字段类型相符的分配和校验支持；接纳后 ID 不可变。退役或不支持的策略在解析时拒绝，不暗中转换。

### 提供方及数据库策略

| 键 | 角色 / qualifier | 创建入参 / 显式值 | 生命周期 | `INSERT` / `UPDATE` 权威 |
|---|---|---|---|---|
| `version` | 版本 / 无 | 省略 / 禁止 | 提供方 | 提供方 / 提供方 |
| `soft-delete` | 软删除 / `soft-delete` | 省略 / 只保留有效活动哨兵 | 接纳、提供方 | 框架写入活动哨兵 / 普通更新不写墓碑 |
| `database.generated-on-insert` | 数据库生成 / 无 | 省略 / 禁止 | 数据库 | 数据库 / 无 |
| `database.generated-always` | 数据库生成 / 无 | 省略 / 禁止 | 数据库 | 数据库 / 数据库 |

软删除保留原有的生成式活动哨兵和插入参与规则；接纳时仅保留、校验活动哨兵，拒绝新实体带有墓碑。之后的墓碑转换属于仓储和提供方的受控逻辑 `DELETE`，不是普通业务 `UPDATE`。

### 运行时 Handler 策略

| 键 | qualifier / slot | 默认入参 / 显式值 | 时点 | `INSERT` / `UPDATE` 权威 |
|---|---|---|---|---|
| `scope.tenant` | `scope.tenant` / 无 | 省略 / 与上下文相等 | 接纳 | Handler / 无 |
| `initialization.request-context` | `initialization.request-context` / 无 | 省略 / 覆盖 | 接纳 | Handler / 无 |
| `enrichment.audit-time.created-at` | `enrichment.audit-time` / `created-at` | 省略 / 覆盖 | 写前补齐 | Handler / 无 |
| `enrichment.audit-time.updated-at` | `enrichment.audit-time` / `updated-at` | 省略 / 覆盖 | 写前补齐 | Handler / Handler |
| `enrichment.audit-actor.created-by` | `enrichment.audit-actor` / `created-by` | 省略 / 覆盖 | 写前补齐 | Handler / 无 |
| `enrichment.audit-actor.updated-by` | `enrichment.audit-actor` / `updated-by` | 省略 / 覆盖 | 写前补齐 | Handler / Handler |

框架提供默认审计时间 Enricher，使用外层 UoW 的稳定 `Instant`。项目或运行时集成提供可信租户、请求上下文事实和操作者值；使用相关策略但找不到唯一运行时所有者时，应用启动失败。不要求或生成审计基类。扩展可在统一模型和 JPA 的既有边界内定义 ID、归属、初始化或补齐策略，不能替换仓储、Query Schema、UoW 或持久化后端。

## 6. 统一解析、生成及规划证据

固定顺序：投影模型的物理映射、`managed` 和 `references` → 收集内置和扩展定义 → 校验精确键唯一 → 按显式模型字段与既有默认优先级选择 → 附上选择来源及定义归属 → 校验物理角色、字段类型、生命周期、操作权威、qualifier、slot 和适配器 → 产生唯一的已解析策略 → 把完成的统一模型交给生成器。

- 已解析策略是 Factory/构造、Behavior 及普通业务写入口、JPA 列参与和注解、生成目录、运行时绑定校验及计划诊断的唯一来源。生成器不得单独解释原始键；渲染器及模板不推断角色、类型、JPA 参与、运行时所有者或默认值。`FieldModel.managedRole`、`FieldModel.inherited` 和 `SpecialFieldWritePolicy` 不保留为第二套策略来源。
- 实体构造器、Factory 入参和 Command 请求彼此独立。纳入版本控制的 Factory/Behavior 已有则 `SKIP`，不承诺覆写、合并、补丁或模型演进后自动跟进。默认 Factory 可以在调用必需 ID 的构造器前准备该值；策略允许时，构造器或手写 Factory 可接收有效显式值，但默认 Factory 和 Command 不因此必须暴露该值。不能仅因持久化要访问字段就给业务开放不可变托管字段的 setter。
- JPA 从解析语义派生身份、版本、生成值、软删除和普通列映射，不把所有托管字段一律标为 `insertable=false, updatable=false`。Hibernate 注解形式按支持的版本选择；不支持的策略、类型、投影组合要带提供方证据报错。

| 策略 | `INSERT` | 普通 `UPDATE` | 受控逻辑 `DELETE` |
|---|---|---|---|
| 应用 ID | 写已确定的值 | 不写 | 不作为删除赋值列 |
| 数据库 ID | 提供方/数据库生成 | 不写 | 不作为删除赋值列 |
| 版本 | 提供方负责 | 提供方负责 | 保留原乐观锁条件，不由应用审计策略赋值 |
| 软删除 | 写活动哨兵 | 不写墓碑 | 提供方投影写墓碑 |
| 租户、上下文归属 | 接纳后写入 | 默认不写，除非另有精确策略 | 不自动推导删除赋值 |
| 创建审计字段 | 补齐后写入 | 不写 | 不写 |
| 更新审计字段 | 补齐后写入 | 补齐后写入 | 不把删除当作普通更新来写 |
| 声明的删除字段 | 不写删除审计 | 不写删除审计 | 与墓碑同一真实受控写入 |
| 插入时生成 / 始终生成 | 数据库生成及受支持的回读 | 前者不写；后者由数据库生成及受支持的回读 | 不额外承诺回读 |

规划证据（基线标识 `cap4kPlan`）应记录每个使用字段的精确键、选择来源和定义归属、角色、创建输入和显式值规则、生命周期、qualifier/slot、语义类型和目标类型、适配器、各适用操作的权威、最终 JPA 映射、生成的运行时绑定身份。不要把扩展实现类当作计划证据。

## 7. 生成目录、注册表、访问及适配

### 元数据与注册表

- 为聚合根和 owned 实体的每个使用字段生成构建所有的 `ManagedFieldCatalog`。`ManagedFieldBinding` 至少记录实体类型、统一模型字段名、JPA/Hibernate 实际持久化属性名、列名、目标类型、可空性、策略键、角色、显式值规则、生命周期、qualifier/slot、语义类型、适配器、操作权威及可选类型化支持。脏属性保护使用提供方识别的属性名，不靠列名猜。
- 应用 ID 绑定带与目标字段精确匹配的判空、分配和校验支持；软删除绑定带由已认可的存储/ID 对照推导的精确活动哨兵。内置 Initializer 使用生成支持，不以反射重推数据库含义；缺少或不匹配启动失败。扩展可不提供类型化运行时支持，把可执行逻辑留在其运行时 Handler。最终只保留一个托管字段目录和注册表，不另留 Strong-ID 专用并行目录。
- 应用启动时以生成目录、接纳 Initializer、JPA Enricher、Adapter、显式 Accessor 及用于校验写入范围的提供方元数据，构建应用级不可变注册表。UoW 只读。所有已用绑定必须在请求前完全解析；允许有未使用组件，但每个已用 qualifier 或适配器都必须恰有一个兼容所有者。

### 字段访问和适配

- 默认启动时从实体类及父类查找统一字段名对应的唯一兼容声明，缓存反射字段或 method-handle 访问。支持直存字段、用户父类、private/protected、Kotlin `private set` 的 backing field。反射只解决访问，不推断策略。多层同名不取最近声明，除非一个精确的自定义 Accessor 取代反射，否则失败。
- `ManagedFieldAccessor` 精确匹配实体类型、字段名和策略键，声明非空的实际提供方脏属性集合。启动时校验属性存在和类型匹配；空或未知范围、重复 Accessor 或类型不符都失败。精确 Accessor 优先于反射，是项目对非标准存储（例如替换不可变嵌入式元数据）的显式信任边界。
- Handler 给语义值，实体存目标 JVM 值。可直接赋值时使用原值；否则必须有唯一明确且兼容的 `ManagedValueAdapter`。框架不猜 `Instant` 换秒还是毫秒、转 `LocalDateTime` 用哪个时区、转何种文本，也不猜 UUID、租户或操作者的项目 ID 转换。
- `ManagedFieldHandle` 可读取目标值、无副作用地适配语义值和比较、经校验和已缓存 Accessor 赋值。只有可空字段能适配或写入 `null`；上下文匹配通过非写入的比较完成。

## 8. Mediator 执行上下文

**本次需求：`mediator-execution-context`（A1–A2）。**

- Mediator 能读取当前类型化不可变快照；可在继承快照基础上临时增加、删除或替换值，也可明确从空快照开始。只删 Actor 或只换租户时，其他值保留；从空开始则不带入旧值。
- 常规使用块作用域。嵌套调用、正常返回和抛异常均恢复外层值；确需跨调用寿命时可取得显式可关闭的安装句柄，关闭时恢复。沿用现有传播、下游必填值校验，不另建执行状态；空快照不是绕过校验的办法。
- 最外层物理 UoW 使用已经捕获的快照和稳定时钟。派生的调用上下文不反向覆盖已开始的 UoW；反复稳定化不更换上下文或时间。框架管理的异步执行按已有规则传播；RPC 出站映射和入站重建由适配器/安全边界负责。框架不解析身份、不自定租户来源，也不以裸 `ThreadLocal` 代替明确快照。

## 9. 接纳、写前补齐与审计

**本次需求：`managed-admission-and-values`（A3–A4、A6）。**

### 接纳时能用的 ID 和归属

- 新聚合根由 Factory Supervisor 接纳（`AGGREGATE_ROOT`）：构造 → 初始化并校验接纳字段 → 记录 `CREATE` 意图 → 可选 `onCreate` → 交给业务。因此策略接受的应用 ID 和租户、组织等归属在 `onCreate` 和返回前可用。
- 新 owned 子实体由 `OwnedEntityList` 或 owned-ONE 所有权边界接纳（`OWNED_CHILD`）：构造 → 所有权边界接纳 → 初始化并校验 → 挂入聚合图。字段在成功挂接前可用，但不能假定工厂内部先给根分配 ID 再接纳子。子实体没有聚合根回调或独立领域事件权威。
- 只有新实体正式进入聚合时初始化。加载、重复观察和稳定化不能重置现存对象。对同一新实例的初始化幂等：不二次分配 ID，不覆盖需保留的有效值，不授予重挂父级权限。持久化前 UoW 对新实体做无副作用校验；绕过接纳的图失败，读取或 flush 阶段不能补做 ID 分配或修复。
- `ManagedEntityInitializer` 只接收该实体、该 qualifier 的语义句柄，以及接纳种类和不可变上下文；只有初始化可以赋值，校验只读、适配和比较。不暴露裸实体、拓扑、生命周期状态或事件队列。
- 使用 `scope.tenant` 时必须有有效租户上下文：缺字段则从上下文填写，显式值相等则保留，不等或缺可信上下文则拒绝；默认 Factory 省略租户输入。组织、workspace、区域、法律实体等可按精确策略扩展，没有通用归属层级。字段归属不自动启用 Hibernate filter、查询条件、schema 选择、切库、授权或跨服务信任。继续用正常 Hibernate session 和事务集成，不排斥外部多租户插件。

### 候选识别、补齐和隔离

- `JpaPersistenceEnricher` 按精确 qualifier 工作。对聚合候选按实体身份分组，只给该 Enricher 自己拥有、当前实体确实参与的字段句柄：`CREATE` 需要 `INSERT=MANAGED_HANDLER`，`UPDATE` 需要 `UPDATE=MANAGED_HANDLER`。仅删除的实体不开放普通插入或更新的补齐句柄。
- 每一轮：识别候选 → 按策略补齐 → 最终脏检测 → flush → 推进提供方基线。仅加载、观察、登记干净实体不会产生审计变更或 SQL。只改 owned 子，可以补齐子实体；不为此抬升根审计或根版本。
- Enricher 不得改业务状态、拓扑、事件队列、生命周期或其他 qualifier 的字段。每次调用前后独立取提供方脏属性快照，差异只允许落在此调用获准的字段范围；不能把多个 Enricher 权限取并集。越权在 flush 前报错并指明相关实体、字段、策略和原因。
- 同一个物理 UoW 的多轮同步复用不可变快照和稳定 `Instant`。补齐结果由稳定上下文和当前候选状态确定，不得每轮取新时间或随机值。跨字段共享事实走上下文，需协调的字段由一个所有者用 slot 处理，不能靠插件或 Spring 排序绑定语义。

### 可信供值、缺值和审计

- 业务/集成方提供租户、组织、操作者等类型化事实，已启用策略决定怎么分派。一份可信 Actor 可同时给出数值 ID 和名称；不让业务逐个遍历字段。增加 workspace 等用例应可通过显式策略和值源实现，不改核心，不新增任意生命周期钩子、跨实体写权限或依赖自定义执行顺序。
- 实际创建写入时补齐适用的创建和更新审计值，实际普通更新时只补更新值，纯删除不当作普通更新。缺值必须按操作和策略明确选“写空、拒绝或不参与写入”，不是“只要可空就自动写空”。只有列能写空且策略允许才写空；不参与写入不能成为将不可信预填写进 SQL 的路径；不伪造系统账号。匿名创建和认证更新按不同操作规则执行，业务仍负责授权。

## 10. 受控软删除、版本与生成值

**本次需求：`managed-soft-delete`（A5–A6）。**

- Keel 管理的聚合根软删除是独立逻辑 `DELETE`。只在真实受控写路径按声明写删除字段；墓碑、删除时间、删除人随同一次受控写入、处于同一事务，并保留原有乐观锁条件。并发版本冲突或事务回滚不留下审计或墓碑。
- 仅登记删除意图、普通更新、失败或重复请求、首次持久化前取消新建不制造删除审计。不承诺 owned 级联删除、孤儿移除、硬删、批量 JPQL、直接 `EntityManager` 或库外写入自动托管。该扩展不提供审计历史或全入口拦截。
- 版本由持久化提供方管理；数据库生成值由数据库管理。应用不写入它们，也不用占位值冒充。回读只承诺实际验证过的映射和操作时点，不假设 owned 实体或每次 `UPDATE` 都自动 `refresh`。

## 11. 失败时如何定位

| 边界 | 必须拒绝的情况和证据 |
|---|---|
| 模型/解析 | 模型中的策略键格式错误、合法但未定义的键、重复定义、主键冲突或复合键、类型/角色/阶段/显式值/赋值方不兼容、`references` 目标不成立、qualifier/slot 或 Handler 类型冲突、缺必需适配器、不支持的 JPA 映射。按问题报告模型字段、映射的表列和策略；普通描述不进入注解诊断。 |
| 扩展加载 | 非空 classpath 无 provider、重复扩展 ID、SPI 不支持、未知贡献、扩展内贡献 ID 重复、Add-on ID 全局重复、找不到配置引用、服务构造/链接失败、模板逃出 Add-on 命名空间、跨所有者策略键重复。 |
| 生成与启动 | 构造、目标类型、目录身份、字段声明、成员名或 JPA 映射不完整时生成失败，不回落到替代语义；已使用的所有者、适配器、字段、Accessor、写入范围、生成支持、实体/目录身份或 slot 缺失、重复、不兼容或不可访问时，应用不应接请求。 |
| UoW | 接纳字段无效、可信上下文缺失或不匹配、Enricher 越权或改动拓扑/事件/业务状态、最终脏属性违反映射规则时，在 flush 前拒绝。诊断按可用性给出聚合根类型和 ID、实体、字段/属性、策略键、阶段和操作、qualifier/slot、适配器、定义归属和选择来源。 |

## 12. 验收清单

### 本次变更验收

| ID | 要在验收时看到什么 |
|---|---|
| A1 | 能读、派生上下文；只删除 Actor、只替换租户或从空开始，其他值按所选行为保留。 |
| A2 | 嵌套和异常后恢复外层值，显式句柄关闭后还原；UoW 快照、已有传播、下游必填值校验保持原合同。 |
| A3 | 根和 owned 子在各自接纳边界就能读取 ID、租户、组织；加载不重置，缺值或不匹配拒绝，不依赖根子隐含顺序。 |
| A4 | 同一 Actor 同时供应数值 ID 和名称；真实 `INSERT`/`UPDATE` 写正确审计，覆盖匿名创建、认证更新、干净保存与只改子实体，证实后两者无额外根写。重复所有者、类型错误和不可用时点被拒绝；增加 workspace 策略不修改核心。 |
| A5 | 用真实 JPA 查询物理行，核对墓碑、删除操作者和时间；版本冲突与回滚不留下删除审计；新建取消和普通更新不写删除审计。证明版本与数据库生成值不是应用赋值、受支持的回读边界可观察，绕过入口不算支持。 |
| A6 | 在隔离的 `qifu-website` 副本验证可信上下文、既有租户和组织、数值/名称审计和接入；不存在的列或删除路径用真实 JPA fixture 补证，不为验收给官网强加列。隔离验证后按现有授权在 `qifu-website` 的合规本地分支接入，保留原有改动；不推送官网、不部署、不改实际数据库。 |
| A7 | 用结构化 `managed`、`references` 和物理字段声明生成，策略优先级、引用、主键及约束映射不变；保留普通描述，不生成或解释 DB 机器注释，说明文字碰巧含旧标记时不影响行为；`qifu-website` 不为这项清理改已有模型就能生成。 |

### 继续成立的基线场景

- 自定义或生成 Factory 下，UUID7 有效显式值保留、缺值在根 `onCreate` 或子挂接完成前确定；UoW 只观察和校验。`assigned` 缺值拒绝；数据库 ID 禁止普通显式输入，允许等到提供方 flush。
- 真正创建/更新才补值并进入最终 JPA 脏检测；干净实体没有审计 SQL。同步事件触发多轮同步仍使用同一时间和上下文；仅删除时不暴露或改变普通更新审计字段。
- 新租户绑定的根或子按已传播上下文填写空值、保留相等值、拒绝不匹配或无上下文；查询过滤仍在外部。
- private/父类字段能绑定；同名遮蔽没有精确 Accessor 时失败。`Instant` → epoch 毫秒必须明确选择唯一适配器；缺少或重复在启动失败。
- 改 Spring 顺序不赋予 qualifier 语义顺序；一个 Enricher 写了其他 qualifier 的字段或业务字段，即使另有 Enricher 有权改，也必须由本次调用的脏属性检查拒绝。
- 同一扩展贡献策略与制品时，统一解析只消费声明式定义，制品规划只消费已完成的统一模型并保留模板隔离。构建期扩展装了、运行时 Handler/Adapter 没装时，生成可成功，但用到该策略的应用启动失败；框架不隐式增加运行时依赖。

## 13. 迁移、不做的事与执行分工

最终只保留一条权威路径。DB 机器注释语法只以退役说明或历史证据出现，不再由生成器注入、由诊断推荐或作为活跃输入示例。旧 `DbIdStrategy`、`DbManagedRole`、`cap4kAddon`、直接发现 `ArtifactAddonProvider`、`JpaPersistenceAuditEnricher`、`GeneratedOwnIdRegistry` 不恢复；活跃文档、测试夹具、Skill 和示例使用结构化模型。本 Change 的唯一下游接入和验收对象是 `qifu-website`；不要求另给历史提及的 `only-engine` 做接入，也不建兼容层。

不提供可查询值对象的持久化、读模型生成、自动租户隔离或切库、审计历史、每字段一个 Handler、第二套执行状态、脚本与任意回调、公开多 ORM Provider SPI、全 JPA 旁路拦截、只改子时抬升根版本。交付核对 Runtime、Generator、Analyzer、AgentFacts、公开文档和 Skill 的影响范围。

| 执行单元 | 范围与依赖 |
|---|---|
| `execution-context` | A1–A2，Mediator 类型化上下文与传播。 |
| `managed-admission-and-write` | A3–A4、A7，模型输入与映射、删除 DB 自定义注解、策略、注册表、可信供值、接纳和真实写入。与 `execution-context` 按既定边界并行。 |
| `managed-delete-and-provider` | A5，接在 `managed-admission-and-write` 后，完成受控删除写入及提供方回读。 |
| 父级 Verify | 核对 A1–A7 的组合行为；负责 A6 的下游隔离验证和接入。 |
