# Keel Flow：从真实入口读静态因果链

Flow 回答的是「从这个入口出发，分析器能把哪些命令和事件连起来？」。它不是全量调用图，也不是运行轨迹。见[产品决策 D-044、D-045](./keel-product-family-positioning.md) 和[下游产物说明](../public/reference/analysis-outputs.md)。

## 哪些入口会出图

`flow` 只用分析图里的节点和关系。先投影，再选根：候选必须没有上游投影边，且至少有一条下游投影边。零入度本身不构成入口证据。

| 触发来源 | 主图 `trigger` | 需要的静态证据 |
| --- | --- | --- |
| Actor | `http` | Spring 注解控制器方法或已注册的 `EndpointMvcBinding`，分别通过 `ControllerMethodToCommand`、`EndpointHttpBindingToCommand` 指向命令 |
| Actor | `rpc` | `EndpointRpcProviderBinding` 注册及 `EndpointRpcProviderBindingToCommand`；消费端代理、本地分发、单独契约或处理器不算入口 |
| Time | `temporal` | Spring `@Scheduled` 方法及 `TemporalTriggerMethodToCommand`；不泛化到任意定时作业或延迟投递 |
| Event | `event` | 无上游的集成事件经 `IntegrationEventToHandler`、`IntegrationEventHandlerToCommand` 到达命令。已有上游的事件留在原图 |

同一操作的 HTTP、RPC 两个根各出一张图，即使共享命令。不能按名称、共享后缀或出站事件自动拼接跨服务流程。事件方向要看显式元数据，不能仅由图中的位置推出。

## 读主图和明细

例如，入站集成事件经处理器触发命令，命令经处理器和实体方法产生领域事件，监听器再发后续命令。证据连续时，这是**同一张图**：

```text
入站集成事件 → 明细① → 命令 → 明细② → 领域事件 → 明细③ → 后续命令
```

- 命令、领域事件、集成事件是可见边界。直接关系保留原关系类型；跨越命令处理器、领域或集成事件处理器、实体方法的路径用 `role=detail` 节点和两条 `kind=detail` 边表示。未知角色不自动穿透。没有下一个可见节点的处理器不单列。
- 同一入口内，起点、终点及投影关系类型相同的路径合并为一个明细，保留各路径上的原始节点和关系。分叉、汇合及可达的可见环仍可读；遍历避免反复访问，纯环不凭空产生入口。折叠规则由生成器决定，不是模板或读者配置。
- 纯查询入口不出图。即使命令内部执行了读取，分析器也不保证采集每次读取；已采集的 Query、Capability、校验和普通读取依赖也不属于默认因果边。明细只展开被折叠的因果路径，不还原所有调用。图上没有读取或副作用，不能证明代码没有执行它们。
- 标签依次取分析节点非空的 `name`、`fullName`、`id`。不按模型名称或路径补边。边表示静态可达性，不证明运行顺序、共同事务、提交、投递成功或重试结果。

## 从计划核对产物

启用 `flow` 后，`keelAnalysisPlan` 写 `build/keel/analysis-plan.json`。对照其中的 `items[].outputPath` 与 `keelAnalysisGenerate` 写出的文件。根固定为 `build/keel/views/flows/`，不通过 `artifactLayout` 重定向，不提交派生物。

| 相对路径 | 核对方式 |
| --- | --- |
| `index.json` | `flows[]` 的 `entryId`、`entryType` 对应分析节点；`json`、`architecture` 指向主图文件对。`nodeCount`、`edgeCount`、`detailCount` 分别按主图 `nodes`、`edges`、`details` 计数，包含折叠后的节点和边，而非原始图总数。 |
| `<slug>.json` | `entry` 含 `id` 和 `label`；另有 `trigger`、`nodes`、`edges`、`details`、`digest`。`details[]` 只含 `id`、`label`，用节点的 `detail` 匹配 `details[].id`。 |
| `detail/<detailId>.json` | `id`、`entryId`、`from`、`to` 定位主图中明细节点两侧的关系；`nodes`、`edges` 提供原始证据。主图与明细分别计算 `digest`，检查明细变化时不能只比主图摘要。 |
| `<slug>.architecture.json`、`detail/<detailId>.architecture.json` | 每份数据各配一份 Archify 候选。候选使用渲染标识，分析身份以数据 JSON 为准。主图 `drilldowns[].href` 对应明细候选的 `meta.output`（`<detailId>.html`）；外部渲染时主、子 HTML 放在同一目录。 |

同一输入的路径、排序和内容应稳定。Keel 不输出 HTML、Mermaid、Drawing Board 或独立过程图。

## 为什么没有图

先检查图输入与诊断，再读索引。有效图没有合格根时 `flows` 可以为空；`skipped` 也可以为空。存在出边却不符合命令入口条件的候选（例如只连查询的绑定）可记录 `entryId` 和 `not-a-command-entry`，不是每个未出图的方法都必有记录。规划器未收到分析图时，索引记录 `no-analysis-graph`。缺少必需输入文件、节点身份冲突或关系端点缺失属于证据问题，不是成功的零入口。
