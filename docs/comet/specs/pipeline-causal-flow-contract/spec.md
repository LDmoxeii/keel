# Pipeline Causal Flow 合同

## 目标

Pipeline `flow` 是面向业务因果链的默认静态投影。它从一个有生产代码或明确 relationship evidence 的实际入口出发，沿可验证的 Command/Event 因果关系生成入口中心的最小有向子图，帮助人类和 Agent 阅读代码结构。

Flow 只陈述静态连接与可达性，不证明业务正确性、运行时执行顺序、事务边界、消息必达、重试结果或最终业务结果。

## 产品边界

- 一张 Flow 对应一个具体真实入口及其沿默认因果关系可达的最小投影。
- 默认产品不提供自动或独立 process projection，不把多个真实入口拼成一个业务过程。
- Pipeline generator `pipeline.generator.flow`、generator id `flow` 和 output id `flow` 是唯一公开 Flow 产品身份。
- `keelAnalysisPlan` 和 `keelAnalysisGenerate` 是 Flow planning 与 generation 的公开 task lane。
- 已退役的 `cap4k-plugin-code-analysis-flow-export`、`cap4kFlow*` tasks、plugin id、alias 和第二套 output contract 不得恢复。

## 事实输入

- Flow 只消费 `AnalyzerSnapshot.graph` 及其 completeness、freshness、source identity 和 diagnostics。
- 结构核验的漂移清单和其他非 Graph 证据不得补造 Flow 节点、边、入口或 process 关系。
- raw Graph 可以包含默认 Flow 不展示的技术事实，例如 Query、Capability、普通 `validator` observation 和 read-side dependency。
- `unique-validator` 等已退役 Aggregate Structure 类型不得因 Flow 重新出现。
- Graph 缺失、不可解析 relationship、identity 冲突或会使投影不可信的完整性问题必须产生可操作诊断；合法零 Flow 与分析不完整必须可区分。

## 可见节点与隐藏节点

默认可见节点：

- 具备入口证据的实际代码节点；
- Command；
- Domain Event；
- Integration Event。

默认隐藏但保留在 raw Graph 中的节点：

- Command Handler；
- Domain Event Handler；
- Integration Event Handler；
- Entity Method。

Query、Capability、普通 Validator、read-side dependency 和非 Command/Event 技术关系不进入默认业务因果链。

入口节点不是新增的抽象 `Entry` 节点。默认业务因果入口按触发来源解释为 Actor、Event、Time 三类：Actor 当前由annotated Spring HTTP Controller method、typed Spring MVC `EndpointMvcBinding` Provider registration与typed `EndpointRpcProviderBinding` Provider registration提供生产 evidence；Event当前由无上游Inbound Integration Event提供生产 evidence；Time当前由Spring `@Scheduled` method提供Temporal Trigger evidence。GraphQL、CLI、Admin、workflow、webhook、CDC、其他消息adapter和其他scheduler provider可以归入这些概念家族，但只有生产Analyzer提供真实节点和明确relationship evidence后才成为当前支持入口。入口类别不是Public Docs、Skill或永久手写封闭taxonomy，也不新增`entryFamily` wire。

Typed Endpoint HTTP Actor root MUST use the concrete `endpointhttpbinding` node derived from binding kind plus operation identity. Typed Endpoint RPC Actor root MUST use `endpointrpcproviderbinding` derived from binding kind、serviceId与operation identity。Contract declaration、Provider Handler单独存在、Consumer remote Handler/client artifact和local Endpoint dispatch不是entry。Command-oriented Provider binding具备Flow资格；Query-oriented binding保留raw Graph evidence但不得增加默认Flow数量。

Temporal Trigger 使用实际 scheduled method identity，node type 为 `temporaltriggermethod`，到 Command 的明确 relationship 为 `TemporalTriggerMethodToCommand`。独立周期 Job 可以成为 Time root；由已有业务链登记的 scheduled/delayed Command、可靠 worker 到期唤醒或延迟 Event delivery 是已有因果 continuation 或执行策略，不创建抽象 Temporal root。

`commandsendermethod` 与 `CommandSenderMethodToCommand` 完全删除。普通未分类方法调用 Command 不再形成默认 Flow 入口，也不保留 raw fallback、alias 或迁移桥；未来真实入口必须新增对应 Analyzer detector。

## 因果关系与路径压缩

默认 Flow 只处理生产 Analyzer 明确识别的 causal relationship，以及从实际入口节点到 Command 的可验证显式 `*ToCommand` trigger relationship。当前显式入口关系包括 `ControllerMethodToCommand`、`EndpointHttpBindingToCommand`、`EndpointRpcProviderBindingToCommand` 与 `TemporalTriggerMethodToCommand`；Inbound Integration Event 通过 `IntegrationEventToHandler` / `IntegrationEventHandlerToCommand` 进入因果链。`EndpointHttpBindingToQuery`与`EndpointRpcProviderBindingToQuery`保留在raw Graph但不是causal Flow edge。relationship名称以`ToCommand`结尾不是入口资格的充分条件；source node role必须与该relationship匹配，generic sender fallback不存在。

当两个可见节点之间存在原始因果路径，且内部节点全部属于隐藏集合时，在因果投影中建立一条逻辑边。隐藏路径长度不设固定上限。最终视图用可下钻的明细节点保留被折叠的路径；下文箭头表示逻辑可达性，不要求输出中省略明细节点。

例如：

```text
Command
-> Command Handler
-> Entity Method A
-> Entity Method B
-> Domain Event
```

投影为：

```text
Command -> Domain Event
```

以及：

```text
Integration Event
-> Integration Event Handler
-> Command
-> Command Handler
-> Entity Method
-> Domain Event
-> Domain Event Handler
-> Follow-up Command
```

完整链投影为：

```text
Integration Event -> Command -> Domain Event -> Follow-up Command
```

Command 和 Event 是可见边界，因此路径在这些节点处分段压缩，不把整条链压成入口到最终 Command 的单边。

路径压缩只穿过已知隐藏因果角色。遇到既不可见、也不属于隐藏集合的未知 Graph 节点时，不把它自动视为透明中间节点。新增可压缩技术角色属于 Analyzer contract 变化，必须由生产代码、测试和 capability propagation 明确声明。

分叉、汇合和共享后缀必须保留。原始边与投影边使用稳定身份去重，不依赖输入目录或遍历顺序。等价投影边合并后的明细须保留各条原始因果路径涉及的节点和边，不丢失不同处理器的证据。原始图中的查询、校验和普通读取不是默认因果边。

## Root 与 Flow 数量

只有同时满足以下条件的节点才生成默认 Flow root：

1. 生产 Analyzer evidence 能证明节点属于当前支持的 Actor、Event 或 Time trigger，并具备入口资格；
2. 完成可见投影和隐藏路径压缩后，该节点没有上游因果边；
3. 该节点在最终投影中存在下游因果边。

入度为零只是必要条件，不是入口资格的充分条件。孤立 Command/Event、因观测证据缺失而失去上游的节点、仅因名称或包路径像入口的节点，都不得自动升级为 root。

有上游因果边的中间 Integration Event、Command、Temporal Trigger method 或其他节点不得制造重复 Flow。

两个各自具有真实入口证据、最终投影后均为零入度的入口必须分别生成两张 Flow，即使它们共享下游后缀。共享 Command、Event、节点名称或静态可达性不是自动 stitching 的充分证据。

## 循环、停止与确定性

- 默认 Flow 不强制为 DAG，不拒绝合法循环，不折叠强连通分量。
- 遍历使用稳定 visited node/edge 语义有限结束。
- 入口可达的 visible cycle 必须保留，不能静默截断或伪装成 DAG。
- 没有可证明入口的纯循环仍属于 raw Graph 事实，但不发明默认 Flow root。
- 节点、边、entry 和 index 使用稳定排序；重复 raw edge、projected edge 和重复 entry identity 的结果必须确定。

## 公开输出合同

`keelAnalysisGenerate` 将以下派生物写到固定的 `build/keel/views/flows/`，不作为入库源码或运行配置。主图、明细与索引必须相互一致。

| 产物 | 内容 |
| --- | --- |
| `<slug>.json` | 每个满足条件的入口一份。包含 `entry`（id、label）、`trigger`、`nodes`、`edges`、`details`、`digest`。不新增 entryFamily。 |
| `<slug>.architecture.json` | 主图对应的 Archify 候选，使用渲染工具可接受的标识，保留下钻关系。 |
| `detail/<detailId>.json` | 折叠路径的明细，含 id、entryId、from、to、nodes、edges 和 digest；能回到该入口投影中的具体关系。 |
| `detail/<detailId>.architecture.json` | 与明细一一对应的 Archify 候选。 |
| `index.json` | `flows` 逐项记录 entryId、entryType、json、architecture、nodeCount、edgeCount、detailCount；`skipped` 记录原因及可获得的入口标识。不得以漏报代替诊断。 |

- 主图的 `role=detail` 节点关联明细 ID；无后续可见因果节点的空处理器不独立形成业务步骤。不得从缺边推断代码没有执行副作用。
- 保留原始分析标识及标签语义；区分 JSON 序列化转义与修改源标签。相同证据的重复输出、路径和摘要必须稳定。HTML 渲染由外部工具负责，不恢复 Mermaid、Drawing Board、第二套导出或内置浏览器。
- 合法的零入口、整体缺失图及不完整或错误的关系证据必须可区分。无图时索引提供 `no-analysis-graph`，不符合命令入口的已识别候选记录 `not-a-command-entry`；不把损坏的图冒充成功。

## Issue #55 收口规则

Issue #55 观察到旧项目中“外部事实到达 follow-up Command 后，后续业务链出现在另一张 Flow”的现象。当前目标按以下规则判断：

- 如果 raw Graph evidence 连续，完整的 `Inbound Integration Event -> Command -> Domain Event -> follow-up Command` 必须在同一张 entry-centered Flow 中出现，不需要 process stitching。
- 如果拆分来自中间节点被错误提升为 root、隐藏路径未正确收缩或 relationship 丢失，应修复或以 regression fixture 防止回归。
- 如果两个节点各自具有独立入口证据且最终投影后均为零入度，两张 Flow 是正确结果。
- 多张真实入口 Flow 通过稳定 entry identity、index 和共享可见节点关联阅读；默认产品不自动推断它们属于同一个业务过程。
- 本次不使用长期未更新的 `cap4k-reference-content-studio` 作为验证门槛，使用仓库内等价 focused 与 Gradle functional fixture 提供自动化证据，不声明该下游项目兼容性。

## 算法、模板与用户定制边界

- Kotlin 生产代码负责入口、关系选择、压缩、循环、去重、标签、明细和索引，规划器负责文件配对与输出路径。
- 使用模板时，模板只写出规划器提供的内容，不决定节点、边、入口和 Flow 数量。
- 项目按现有配置选择 `flow`。输出根固定，不接受 artifactLayout 重定向；不允许模板注入遍历、入口或自动拼接算法。
- 本合同不新增 topology DSL、arbitrary user projection 或 process profile。
- 需要不同图的高级消费者可以读取 raw Graph 并在 Keel 产品边界之外生成自有视图。若未来多个项目形成稳定共同需求，应创建独立 Change，设计由插件拥有、命名明确、合同固定的 projection profile，而不是在模板中实现图语义。

## Capability 与公开投影

- 保留 `surface.analyzer`、`pipeline.generator.flow` 和 output `flow` 的当前 identity。
- Analyzer Graph partition 的 Flow consumer 仍只有 `pipeline.generator.flow`，不得新增未实现的 process consumer 或 output。
- `CapabilityContractFacts`、AgentFacts、Public Docs 和 Skill 必须表达 Actor / Event / Time trigger、annotated Controller、typed Endpoint HTTP与typed Endpoint RPC Provider等当前实际detectors、Command-oriented Endpoint root / Query non-root、Provider-only RPC entry、默认 entry-centered Flow、隐藏路径压缩、root-after-projection、cycle preservation 和唯一产品入口。
- Public Docs 与 Skill 必须说明连续 graph evidence 生成一张 Flow、两个真实 root 生成两张 Flow，以及共享后缀不触发自动 stitching。
- Public Docs、Skill 和 AgentFacts 不得宣称 process projection、process output 或用户自定义拓扑算法已经可用。
- Runtime 对本合同为 `verified-no-change` 或 `not-applicable`，除非实际实现修改了 Runtime contract。

## 验证合同

Focused tests 必须覆盖：

- 完整入站 Integration Event 到 follow-up Command 的单 fixture，并断言一张 Flow；
- Spring `@Scheduled` method 到 Command 的 Temporal Trigger fixture，并断言实际 method identity、`temporaltriggermethod`、`TemporalTriggerMethodToCommand` 和唯一 root；
- typed Spring MVC Endpoint binding到Command的fixture，断言operation-based `endpointhttpbinding` identity、`EndpointHttpBindingToCommand`与唯一root；对应Query fixture只保留`EndpointHttpBindingToQuery` Graph evidence且不增加flowCount；
- typed Endpoint RPC Provider binding到Command的fixture，断言`endpoint-rpc:<serviceId>:<operationName>` identity、`endpointrpcproviderbinding`、`EndpointRpcProviderBindingToCommand`与唯一root；对应Query fixture只保留`EndpointRpcProviderBindingToQuery` Graph evidence且不增加flowCount；
- 同一operation的HTTP与RPC Provider bindings产生两个真实entry并共享下游；Consumer proxy不增加第三个root；
- Endpoint contract-only、Handler-only、Consumer client、local dispatch和缺失registration fixtures均为零Endpoint Actor Flow；WebMvc.fn binding不与annotated Controller detector重复root，ordinary Controller fixture保持既有行为；
- 普通未分类 method 直接发送 Command 不生成 `commandsendermethod`、`CommandSenderMethodToCommand` 或默认 Flow；
- Handler 与任意长度 Entity Method 路径隐藏和收缩；
- 有上游节点不制造重复 root；
- 两个真实入口和共享下游保持两张 Flow；
- fan-out、merge、visible cycle、纯循环、稳定去重和 source evidence；
- 合法零 Flow 与无效 Graph evidence 的区别；
- 用包含方括号、引号、反斜杠、换行和路径的标签验证 JSON 可解析、标签无损，候选标识及下钻引用可解析；不改图身份、节点与关系来适配呈现。

Gradle functional fixture 必须实际执行 `keelAnalysisPlan` 和 `keelAnalysisGenerate`，并核对：

- 实际生成入口 JSON、索引、主图候选及适用的明细文件对，不生成 Mermaid 或 Drawing Board；
- 核对各类入口、关系、节点与边计数、明细计数、跳过原因和索引所指文件；合并路径仍保留原始证据；
- Handler 与 Entity Method 不作为主图独立业务节点；存在折叠路径时可在明细中定位；
- 不生成 process artifact、第二套 Flow output 或已退役 task。

Change Verify 还必须运行完整 Gradle `check`、capability facts export/validate/test、Skill validator、current Runtime facts validator、PR workflow tests 和 `git diff --check`。自动化证据与真实项目证据分别记录；未运行长期漂移的 downstream 项目必须明确声明，不得形成兼容性结论。

## 非目标

- 自动 process stitching；
- 跨服务或跨 bounded context 的业务过程推断；
- Runtime trace、事务或消息顺序重建；
- 普通 Validator raw Graph observation 的退役；
- 在已定义的明细子图之外新增通用技术图、历史浏览器或任意路径分析协议；
- 用户注入自定义图算法；
- 恢复 standalone flow-export。
- scheduler/Job runtime、Job generator、cron/misfire/retry/provider 管理。
- 在没有生产 Analyzer evidence 时宣称 CLI、GraphQL、workflow、CDC 或其他 scheduler provider 已成为当前支持入口；Consumer RPC outbound proxy仍不是默认入口。
