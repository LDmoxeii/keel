# specs/endpoint-contract/spec.md

# Endpoint Published Contract

## Purpose

Keel MUST model every externally invokable Actor operation as an explicit, transport-neutral Endpoint published contract. HTTP and RPC are bindings over this contract; internal Command, Query and Capability remain distinct application semantics and MUST NOT become published automatically.

Endpoint invocation MUST preserve Keel's Request + Handler + Response model and MUST be dispatched through Mediator. A Consumer RPC proxy is a local Handler selected by Mediator, not a service object directly called by business code.

The published language MUST live in a dependency-leaf `contract` module so a consumer can depend on operation and event shapes without depending on the Provider service implementation.

## Naming boundary

The Keel model tactical tag MUST be `endpoint`. `actor` identifies the Analyzer/Flow trigger-source family, while `endpoint` identifies the authored invokable operation. The framework MUST NOT use an `actor` tag, because an Actor may enter through HTTP, RPC, CLI, admin or another real binding and is not itself a Request/Response contract.

The primary artifact family MUST also be `endpoint`.

Product code, capability names, Public Docs and Skill MUST use `Endpoint` rather than the compound `ActorEndpoint`. `Actor` remains only the Analyzer/Flow trigger-source classification. The canonical capability identity MUST be `endpoint-contract`; the former `actor-endpoint-contract` capability is removed without alias or compatibility bridge.

## Canonical operation

An Endpoint declaration MUST represent exactly one operation and MUST contain:

- a canonical Kotlin package and type identity;
- a non-blank stable logical `operationName`;
- a description and optional aggregate/context associations used only as design metadata;
- one ordered Request semantic value definition;
- one ordered Response semantic value definition.

Request and Response MUST use dedicated Endpoint semantic roles. They MUST NOT reuse Command, Query, Capability or API payload roles even when their field shapes happen to be equal.

Canonical assembly MUST reject duplicate logical operation names across the assembled design, duplicate canonical type identities, blank operation names, invalid semantic fields and unresolved/unsupported types before artifact planning.

The canonical unit is one operation. A multi-operation service interface, facade or client grouping MAY be added later as a projection, but MUST NOT replace or redefine operation identity.

## Published Kotlin form

The framework-owned default artifact MUST generate one Kotlin object per operation. The object MUST:

- own a Request implementing the lightweight `EndpointRequest<Response>` marker;
- own its Response data contract;
- expose the stable logical operation name as a framework-owned constant;
- preserve ordered fields, nested DTOs, resolved canonical types, nullability and supported defaults;
- expose the generated operation constant and nested Request/Response identities used by typed bindings.

A representative shape is:

```kotlin
object CreateBookingEndpoint {
    const val OPERATION_NAME: String = "booking.create"

    data class Request(/* fields */) : EndpointRequest<Response>

    data class Response(/* result fields */)
}
```

The generated contract MUST NOT contain Spring stereotypes, Mediator implementation, Handler implementation, HTTP/RPC annotations, service discovery, retry, timeout, routing or persistence behavior.

The generated Request MUST NOT implement internal `Command`, `Query` or `CapabilityCall` markers. Provider-side translation to local application messages is the Provider Endpoint Handler's responsibility.

## Lightweight contract API

Keel MUST publish a minimal `keel-contract-api` artifact containing only stable primitives required by shared published contracts, including:

- `EndpointRequest<RESULT>`;
- the shared Integration Event identity annotation required by runtime catalogs/codecs.

This artifact MUST NOT contain Endpoint Handler dispatch, Supervisor or Mediator implementations and MUST NOT depend on Spring, Gradle, compiler APIs, persistence APIs, HTTP/RPC transports, broker clients or full `keel-runtime-core`.

The Provider service, Consumer service and generated business contract module MAY all depend on this lightweight artifact without acquiring Keel's application/runtime implementation surface.

No compatibility facade for the former Integration Event annotation package is required.

## Endpoint Mediator family

`keel-runtime-core` MUST provide a dedicated Endpoint application dispatch family:

```text
EndpointRequest<Response>
        ↓
EndpointSupervisor.send(request)
        ↓
EndpointHandler<Request, Response>
        ↓
Response
```

It MUST expose:

- `EndpointHandler<REQUEST : EndpointRequest<RESPONSE>, RESPONSE>` with one `handle(request)` operation;
- `EndpointSupervisor.send(request)`;
- `EndpointSupervisor.sendAsync(request)`;
- `Mediator.endpoints` as the static access surface.

The Supervisor MUST follow the established synchronous application dispatcher constraints for concrete Request-to-Handler resolution, duplicate/missing Handler failure, Bean Validation, invocation policy, invocation scope, execution-context propagation, causal frame management and asynchronous failure reporting.

Endpoint is a dedicated category. It MUST NOT restore an untyped/general Request dispatcher and MUST NOT apply Command, Query or Capability policy merely because field shapes are similar.

## Provider and Consumer perspectives

The published Request/Response and operation identity are shared, while Handler ownership is local to each process.

On a Provider service:

- the local `EndpointHandler<Request, Response>` is the business-facing implementation;
- it MAY translate the published Request into local Command/Query calls through their existing Mediator families;
- an HTTP/RPC Provider binding deserializes the Request and invokes `Mediator.endpoints.send(request)`;
- the binding MUST NOT bypass the Endpoint Supervisor by calling the Handler directly.

On a Consumer service:

- the local `EndpointHandler<Request, Response>` MAY be a generated RPC proxy;
- that proxy serializes the Request, invokes the remote Provider using the stable operation identity and returns the Response;
- application code MUST NOT directly inject or call the generated proxy;
- application code MAY directly invoke `Mediator.endpoints.send(publishedRequest)` when accepting the Provider's published language as a local dependency;
- when an anti-corruption boundary is required, application code MAY instead invoke a local `CapabilityCall` through `Mediator.capabilities`; its adapter-owned Capability Handler maps the local Request/Response to the published Endpoint Request/Response and invokes `Mediator.endpoints`.

The same Request type therefore participates in the same Mediator contract on both sides, while the locally registered Handler differs:

```text
Provider process: Request -> Mediator -> local business Handler
Consumer direct: published Request -> Endpoint Mediator -> RPC proxy Handler -> network
Consumer ACL: local Capability -> Capability Mediator -> mapping Handler -> Endpoint Mediator -> RPC proxy Handler -> network
```

A process MUST still have at most one applicable Endpoint Handler for a concrete Request. Supporting both a local Provider implementation and remote proxy for the same Request in one application requires an explicit future routing decision and is outside this Change.

## Contract module role

### 生成、装配和独立交付是三个不同判断

CLI 与 Gradle 都以项目的 `keel.yaml` 为输入。默认脚手架具有独立的 `contract` 模块。角色表达产物归属，不是第五个业务层。不得根据目录名推断依赖方向。

- 未选择 Endpoint 契约或已发布集成事件载荷等契约产物时，不为它们追加模块要求。单模块项目允许本地生成；角色仍是 `contract`，实际根是本工程，不自动具有独立消费资格。
- 多模块选择契约产物时，从 `modules.contract` 解析模块根。缺少必要角色或路径非法，规划时拒绝并标明角色及受影响产物。满足其他必要输入时，不因未选择的规划器缺少模块而失败。
- 多模块将契约与实现角色映射到同一模块时，普通规划和生成须指出混用、实际模块、相关产物与分离建议，不仅因此阻止本地使用。明确要求独立契约验收时，混用、缺少独立模块或反向依赖提供方实现均不能通过。
- 模块独立性按实际 Gradle 依赖和独立消费工程验证，允许轻量契约 API。普通渲染和目录检查本身不证明可发布。缺少依赖证据时标明未验证，不能把它报告成通过；要求证明可独立消费时，证据不足须说明缺口。AgentFacts 只投影已经取得的事实与检查范围。

All Endpoint primary artifacts and Integration Event payload artifacts MUST plan with:

- `moduleRole = "contract"`;
- `outputKind = CHECKED_IN_SOURCE`;
- AUTHORING lane ownership;
- the existing `keelPlan` and `keelGenerate` tasks.

The framework MUST NOT add a new public generation task and MUST NOT route these artifacts through the generated-source lane.

## Package and layout ownership

Endpoint 契约和已发布集成事件载荷有各自的包布局。默认布局必须确定，不得把已发布的载荷默认放进 application 或 adapter 的实现包。

Output path, canonical FQN, template identity and ownership metadata MUST remain stable for equal canonical input. Collision detection MUST run before rendering/writing.

## Integration Event published language

Inbound and outbound Integration Event payloads are published contracts and MUST be generated into the contract module. Their application subscriber artifacts MUST remain in the application module.

Moving the payload owner MUST NOT change existing Integration Event semantics:

- `eventName` remains the stable transport-neutral identity;
- direction remains explicit Design/Analyzer metadata and is not inferred from the runtime annotation;
- outbound remains the default variant;
- a subscriber remains legal only for inbound;
- an outbound declaration MUST NOT automatically create or convert an inbound contract;
- provider route topology remains runtime configuration keyed by `eventName`;
- subscription derives only from a real local Handler;
- ack, retry, completion boundaries, idempotency, inbox/dedup and per-consumer state remain owned by their existing runtime/application boundaries.

The runtime Integration Event catalog, codec and transports MUST consume the shared annotation from `keel-contract-api` without adding transport dependencies to the contract module.

## Binding extension boundary

The canonical Endpoint identity, generated Request/Response and Endpoint Mediator family support independent transport bindings without moving protocol metadata into the contract.

The shipped Spring MVC Provider binding MUST:

- reference the existing generated `OPERATION_NAME` plus Request/Response type evidence;
- keep method, route, codec, status, headers, security and error mapping outside the contract module;
- materialize a real route that invokes `Mediator.endpoints.send(request)`;
- reuse the same binding-neutral local Provider Handler that the shipped RPC binding also uses.

The shipped RPC Provider dispatcher MUST invoke the same Mediator family, and the shipped generated Consumer proxy MUST implement `EndpointHandler<Request, Response>`. RPC service identity and explicit operation selection belong to the binding/client projection; service discovery, address, timeout, retry, topology, authentication, codec and protocol client/stub details MUST remain absent from the canonical contract and `keel-runtime-core`.

The shipped RPC client artifact MUST be generated outside the contract module and depend on the published contract in one direction. Consumer business code MUST invoke the remote operation only through `Mediator.endpoints`; Feign/gRPC interfaces, `EndpointTransportInvoker` and generated remote Handlers remain transport/runtime implementation details.

One operation MAY have zero or multiple Provider bindings of different kinds. Binding identity and lifecycle MUST NOT redefine operation identity. HTTP and RPC protocol-specific cardinality and service grouping belong to their binding capabilities, not the canonical Endpoint contract.

## Analyzer and Flow

Compiled Endpoint structure supports typed binding evidence and structural verification. Observed code does not reconstruct the Endpoint model or register a second declaration source.

Analyzer Graph and Flow MUST treat a contract declaration, Provider Handler existence and local Endpoint Mediator dispatch as non-transport-entry evidence. Generating, compiling or locally dispatching an Endpoint Request alone MUST NOT create:

- an Actor graph node;
- an Endpoint HTTP or RPC Provider binding-to-Command/Query relationship;
- a Flow root;
- a flow count change.

Real typed Spring MVC and Endpoint RPC Provider bindings are production Actor evidence. Analyzer MUST join each binding to the independent Provider Handler through generated operation/Request evidence without assuming a shared class or file. Command-oriented HTTP or RPC Provider evidence can create a default Flow root; Query-oriented evidence remains raw Graph-only. Consumer RPC proxy, contract-only, Handler-only and local Endpoint dispatch remain non-entry evidence.

## Capability projections

Production descriptors and registries MUST declare the Endpoint authoring/runtime capabilities, tactical carrier, required source, tasks, output ownership and module roles. The shipped Endpoint HTTP capability MUST declare its Runtime implementation/starter ownership and Analyzer detector/relationship evidence. The shipped Endpoint RPC capability MUST declare Provider/Consumer Runtime ownership, explicit binding selection, generated Provider/client outputs, the `endpoint-client` role and RPC Provider Analyzer evidence. AgentFacts MUST derive project module, artifact and Runtime ownership facts from these production contracts rather than a second handwritten catalog.

Public Docs and the authoring Skill MUST describe only shipped behavior. They MUST describe the published contract, Endpoint Mediator family, independent Provider Handler, Spring MVC Provider binding and the generated RPC client artifact whose remote Handlers remain behind `Mediator.endpoints`. Feign/gRPC backends, dynamic discovery, automatic retry and local/remote Handler coexistence remain explicit non-goals.

Runtime, Generator, Analyzer, AgentFacts, Public Docs and Skill impact MUST each be recorded as modified, verified-no-change or not-applicable with evidence. HTTP binding authoring leaves Generator/Renderer unchanged; RPC binding adds generated Provider/client projections while preserving the existing Endpoint contract generator and Design Projection.

## Verification

Focused and functional evidence MUST demonstrate:

1. 按需解析契约角色并校验诊断；对照单模块、多模块独立、混用角色、无契约产物、缺失必要角色、反向依赖及无可用依赖证据；
2. first-class canonical Endpoint identity and dedicated semantic roles;
3. deterministic checked-in contract planning and rendering;
4. compile-valid generated Request/Response using `EndpointRequest` from a leaf contract module;
5. EndpointSupervisor sync/async dispatch, unique Handler selection, validation, scope and failure semantics;
6. Provider business Handler and generated Consumer remote Handler semantics both remain mediated rather than directly invoked, including direct Consumer Endpoint use and Capability anti-corruption mapping;
7. Provider/client single-direction dependency on contract and absence of Spring/HTTP/RPC metadata from generated contracts;
8. typed Spring MVC Provider registration and WebMvc.fn route materialization invoke the independent Provider Handler only through `Mediator.endpoints`;
9. typed RPC Provider registration and generated Consumer Handler/client artifact complete a real remote roundtrip while business code still invokes only `Mediator.endpoints`;
10. one operation can exist Handler-only or expose HTTP and RPC independently without changing contract/Handler identity;
11. Integration Event payload placement in contract and subscriber placement in application;
12. unchanged event direction, topology and runtime delivery semantics;
13. Real HTTP/RPC Provider binding evidence creates only the accepted Graph/Flow Actor entries;
14. descriptor, registry, AgentFacts, docs and Skill propagation;
15. unchanged Endpoint contract rendering and unchanged existing domain/application artifact ownership outside the declared RPC generated Provider/client projections.

## Compatibility

This is an intentional breaking architecture change. The former `actor-endpoint-contract` capability name and `ActorEndpoint` product vocabulary are removed. No alias, fallback capability, duplicate API, fallback package, duplicate annotation, old application-owned Integration Event generation or migration bridge is required.


# specs/keel-model-responsibility/spec.md

# Keel Model 的产品职责

本规格描述设计目标，不是当前 CLI 支持清单。具体模型语法、技术绑定与执行能力以对应实现和验证为准。

## Requirement: controlled-structure 独立于生成器的结构意图

Model 记录人和 AI 确认、需要持续审查或由框架维护的领域与应用结构。人决定业务边界、重大取舍与最终验收；AI 可研究和实现技术方案、验证、报告限制。业务规则和行为仍由需求、原生实现与测试表达，不以结构代替业务正确性。

- 判断是否纳入时，先问该事实变化是否需要独立于代码被感知、审查或传播。能从约定确定性推导的内容不要求重复声明；只影响内部算法的临时结构可以留在原生代码中。
- Model 是审查、协作、生成、分析和核验的共同输入。持续再生成仍是一等能力；未来执行技术可以演进，不因此废弃当前生成器、增加旁路或承诺无生成器工作流。

## Requirement: ownership-and-reference 引用不转移所有权

同一受控事实只有一个权威定义。逻辑上的一份模型允许多个切片，不要求镜像所有源码。按作用域识别类型，不能仅凭同名或同形认定共享。

- Bill.total 引用 Money 是受控状态。Money 可以是聚合局部定义或上下文共享定义；共享由领域语义决定，不看使用次数。两个根各自的局部 Money 可同名，但归属和完整身份必须可区分。同一作用域重复声明、不可见引用、歧义引用与目标路径冲突必须在写入前定位到使用处和候选来源。已有无歧义的共享声明保持原有含义，显式共享只产生一份定义，不按文件遍历顺序选取类型。
- Model 可以只引用标准库、外部库或手写 Kotlin 类型。只需要引用时，使用明确的类型身份和必要使用约束，不接管其定义；需要读取成员或构造信息时，须有明确依据，不能按短名猜测。 引用外部定义不生成其替身、不把原有源码纳入受管文件；同一个引用在装配、渲染、核验和计划证据中须指向同一身份。
- 按既定身份规则可推导的 BillId 不要求再声明一遍。仅在聚合行为内使用的 RefundDecision 可由 Kotlin 独立表达；若后续进入受控字段或对外契约，重新审查该引用和边界，不自动把内部类型发布出去。

## Requirement: operation-completeness 按操作判断完备性

设计审查、类型解析、特定目标的生成、持久化映射和演进核验分别判断输入是否足够。不是一条强制状态机，不新增阶段字段。装配完整指受控范围内的相关定义及引用满足当前操作，不指覆盖所有业务实现。

- 评审可以先确认 Bill 需要 Money，即使技术映射尚未决定。未解析身份必须明确为待解决，不能当成已通过类型校验；设计可讨论不代表当前 loader 接受草稿。
- 执行完整生成时，需要的结构、绑定或映射不充分，就应指出缺什么及使用位置，不能静默生成残缺实现。只允许已有契约明确的骨架留白。
- 仅引用 Money 的类型名时，不要求生成器依赖所有方法体；实际消费的结构变化必须纳入相应操作的一致性判断。沿用 pipeline-reliability 的证据和失败恢复边界。

## Requirement: persistence-independence 领域语义独立于映射

技术映射依赖领域结构，不能反向决定领域概念的资格。业务金额精度与数据库存储精度可以相关，但不可互相冒充。默认约定、独立映射、模板、扩展或原生实现可补充不同维度的技术事实；不要求重复维护领域字段，也不指定单一物理布局。

- 新项目可按约定推导技术细节；存量项目可将旧列名映射到现有语义，不迫使 Bill.total 改用数据库字段名。不同使用位置可有不同映射需求。不得把缺少映射解释为应改掉领域类型。
- 领域资格与可选持久化投影遵循 semantic-value-types；不规定默认 JSON、Embedded 或自定义转换。实现有歧义、影响业务或涉及不可逆迁移时应显式报告关键取舍。

### 聚合字段引用值对象

- 模型声明的 decimal 要使用 Kotlin/JVM 可解析的 `java.math.BigDecimal`，保留可空性；短名冲突时使用无歧义的导入或全限定名。不能由模板猜测类型。
- 首条端到端路径复用已有显式 JSON 投影和分离的 JPA 转换器。项目按类型身份显式绑定技术映射，领域切片不重复定义 Money；不得仅因它出现在 Bill.total 上就推断序列化方式。既有清单的显式投影继续有效。
- 无持久化需求的值仍可独立生成。需要持久化而未解析到映射时，指出使用位置、目标类型和所缺投影，不降级成字符串或裸数值。映射成立时，业务属性仍为 Money；生成、编译、DDL 视图及实际写入和重读所用映射一致。再生成不覆盖手写行为或外部定义。
- 支持显式 JSON 不把它设为默认，不要求同时交付多列映射、嵌入对象或通用 ORM 语言。

## Requirement: independent-evidence 意图与实现独立核对

Model 表达受控意图，源码和运行结果是实现事实。Analyzer 提供证据，不自动改写设计。发现 Money 与标量表示不同，先检查是否有合法技术映射，再区分设计变化、实现偏差和分析局限；不能为了让检查通过而改写意图或覆盖手写行为。


# specs/pipeline-causal-flow-contract/spec.md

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


# specs/read-model-addon/spec.md

# 独立读模型扩展

## Requirement: query-ownership 查询契约与持久化实现解耦

Query 的输入、结果由应用契约表达，查询处理器实现在 adapter。简单读取可复用仓储，也可组合多次读取。需要联表或独立读模型，不要求修改写聚合的身份、所有权和生命周期，不自动推导跨根导航。

## Requirement: optional-read-model 读模型是可选扩展

- 默认生成链路、任务选择、构建依赖与事实目录不内置 AggregateProjection 专用规划、模板选择、JPA 依赖注入或专用 ID 判断。不得通过改包或保留核心分支伪装成剥离。
- 独立扩展由项目显式选择，沿用 `managed-field-policy-and-pipeline-extension` 的公开产物扩展边界。它读取已声明的规范模型事实，通过规划器与模板输出可在 adapter 编译使用的读模型。它不直接写盘、不修改规范模型或决定业务查询技术。
- 保持标准仓储、普通查询契约、内置 Validator 和其他扩展正常。没有选择读模型时，不得为其引入额外业务依赖。原配置仍请求已不可用的能力时明确定位并说明如何选择扩展，不静默忽略或用内置别名兜底。

## Requirement: addon-lifecycle 安装、变化与停用有据可查

独立消费夹具从无扩展开始，依次启用、仅修改已声明输入、停用并重建。逐步核对实际编译、计划、Gradle 增量行为、源码集、产物归属与 Agent 事实。输入、冲突和失败按 `pipeline-reliability` 处理。

只处理能够证明属于本扩展的派生物；停用后旧输出不能继续参与编译或成为当前能力。对手写、入库或归属不明内容保留现场并指出必要处理，不猜测删除。历史基线重放与合并保护依然有效。不要求官方发布扩展、特定 ORM、Jimmer、KSP 或完整 CQRS 框架。


# specs/single-mainline-publishing/spec.md

# 单主线发布与本地联调契约

## 目标模型

Keel 以 `master` 作为唯一长期源码分支。源码协作、制品发布目的地和未发布源码联调是三个独立边界：

- 工作分支通过 PR 进入 `master`；
- Maven Central 正式制品由 `master` 中的稳定版本 tag 发布；
- 本机同时开发 Keel 与 consumer 时使用 Gradle Composite Build；
- 公开消费工程和 `keel new` 生成的工程默认只消费 Maven Central 正式制品。

不再提供 Aliyun、Central Snapshot 或其他远程 Snapshot 通道。长期发布分支不得再保存与 `master` 不同的 group、version、fixture、workflow 或 build logic。

## 源码与 PR 治理

- 唯一长期源码分支是 `master`。
- 正常代码、文档、workflow、发布约定和治理规则都从短期 `feature/*`、`fix/*`、`docs/*` 分支通过 PR 进入 `master`。
- PR 创建脚本只接受 `master` 作为 base，并拒绝以受保护长期分支作为工作分支 head。
- required CI job context 保持 `check`。
- `master` PR 的 docs-only/full Gradle 分类保持现有合同；不再存在 publish-promotion PR 分类或“只接受同仓库 master 作为 publish branch head”的分支特例。
- release issue 记录制品动作、source commit/tag/version 和检查，不再以发布分支名作为 lane。

## Maven Central 正式发布

- GitHub Actions 监听粗粒度 `v*` tag trigger，但只接受精确 `v<major>.<minor>.<patch>`。
- workflow 从 tag 去掉 `v` 得到 plain release version，并通过 `release.version` 传给 Gradle。
- tag commit 必须被 `origin/master` 包含；不满足 containment 时必须在远程发布前失败。
- Central release 保留签名、Maven Central repository publish、Central Portal automatic publication 和 GitHub Release。
- Central 凭据和签名材料只在 release workflow 中读取；普通 clone、CI check、Composite Build 和 consumer 构建不要求这些凭据。
- 普通 branch push 和普通 `./gradlew publish` 不得激活 Central remote publish tasks。
- 已存在的 `v2.0.1` tag 及其 promotion merge 历史保持不可变；新 containment 只约束未来 tag。

## 无私有或 Snapshot 发布通道

- 删除 `.github/workflows/aliyun-snapshot.yml`，不再提供 Aliyun branch-push 或 manual-dispatch publish path。
- 删除 Gradle 中的 Aliyun repository、credentials、version property、group switching 和 remote task gating。
- 不保留历史 `com.only4:*` compatibility contract；公开、正式和本地 Composite Build 坐标统一以 `io.github.ldmoxeii:*` 为准。
- 当前不增加 Central Portal Snapshot 或其他远程 Snapshot repository。
- Aliyun repository secrets 在代码变更合并后作为远程治理收尾删除。
- 将来若出现跨机器消费未发布版本的真实需求，必须以独立 change 重新选择公开 Snapshot、CI-local repository 或其他方案，不能恢复长期发布分支。

## 普通消费合同

- 公开消费端和 `keel new` 生成的工程使用 `mavenCentral()` 与确定的 Keel 正式版本。
- 默认配置不包含 Snapshot repository、本地 filesystem repository、sibling checkout path 或 `mavenLocal()`。
- clone 后的普通构建不需要任何发布凭据。
- 未显式启用本地联调时，consumer 按声明的正式版本从 Maven Central 解析。

## Gradle Composite Build 本地联调

- 消费端必须显式选择本地 Keel 仓库；默认行为不得因相邻目录恰好存在而改变。
- 正式支持形式以验证通过的 `settings.gradle.kts` included-build 配置为准；`--include-build` 可以作为便捷命令，但不能在缺少 plugin marker 证据时成为唯一承诺。
- 本地 included build 必须同时提供：
  - Gradle 插件 `io.github.ldmoxeii.keel.pipeline`；
  - `io.github.ldmoxeii:keel-runtime-core`；
  - `io.github.ldmoxeii:keel-runtime-domain-repo-jpa`；
  - `io.github.ldmoxeii:keel-runtime-jpa-starter`。
- runtime module substitution 依赖 `group = io.github.ldmoxeii` 与 `artifactId = project.name`，版本不同不阻止 Composite Build 替换。
- pipeline plugin marker 必须由 included build 的 `java-gradle-plugin` declaration 解析，不得依赖 TestKit `withPluginClasspath()`。
- 最小验收 consumer 使用仓库中不存在的 `999.0.0-local` plugin/runtime 版本，以排除 Maven Central 意外命中；它必须能运行 `keelPlan`、Kotlin compile、smoke test 和 dependency insight。
- 当前坐标不需要显式 dependency substitution。只有 artifactId/project name 漂移、多 publication、variant metadata 不一致或明确兼容历史坐标时，才允许增加最小显式 mapping。

## 本地仓库回退

如果真实 Composite Build 验证证明自定义 publication metadata 无法忠实替换，允许增加显式 workspace-local Maven repository 回退：

- repository 位于 workspace 受控目录，而不是全局 Maven cache；
- consumer 在 `pluginManagement` 和 `dependencyResolutionManagement` 中通过显式 local property 同时启用；
- repository 包含 pipeline marker、plugin implementation、三个默认 runtime modules 及其本地传递依赖；
- `keel new` 生成的工程和普通消费工程默认不启用该仓库；
- `mavenLocal()` 仍不是官方方案。

## 旧发布分支迁移

- 新 workflow、Gradle publication、CI/PR 治理、current analysis 和贡献者规则先通过普通 PR 合并到 `master`。
- 合并前不得移动或重建 `v2.0.1`。
- 删除旧 publish branches 前记录两个 branch tip，确认 Maven Central 正式发布所需 behavior 已迁移，且没有未关闭 promotion PR；Aliyun branch 中的私有 repository、`com.only4` 坐标和旧 fixture 不迁移。
- 新 workflow 合并并完成必要验证后，删除两个 publish branches 的 protection/rules 和远程 refs，再 prune 本地 refs/worktrees，并删除 Aliyun repository secrets。
- 当前治理文档不得继续把已删除分支描述为现行通道；历史 spec/plan 保留原始事实，但必须清楚标记已被新日期化治理 spec 取代。

## 非目标

- 当前不提供 Central Portal Snapshot。
- 不保留 Aliyun 私有发布能力或 `com.only4` 坐标兼容。
- 不恢复旧 publish branch 中已经退出主线的 bootstrap、codegen 或 fixture 内容。
- 不改变 runtime、generator、starter 或官方默认项目的业务能力。
- 不将本地联调设置写入随 `keel new` 分发的工程模板。
- 不把远程 branch deletion 混入落地代码 PR；它是合并和 smoke 后的操作性收尾。
