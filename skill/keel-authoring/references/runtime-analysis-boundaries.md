# 执行边界与分析证据

## 事务和消息

契约模块独立发布共享类型；领域层维护不变量，应用层编排用例，适配层转换协议，启动模块装配运行时。

- 仓储读取、显式删除聚合根，工厂创建根。外层命令协调事务、工作单元及其稳定处理。一个本地用例可协调多个相关聚合；业务代码不查找或刷新工作单元。
- 命令不能调用查询。写决策通过仓储加载聚合或调用领域行为。应用入口先查询再发命令时，不假定能共享未提交状态或写工作单元。
- 可靠命令和持久化或延迟领域事件需要相应提供方。登记加入当前事务，不强制刷新整个持久化上下文。
- 集成事件的接入、解析、注册和分发归运行时。载荷归契约模块；应用订阅者解释类型化事实、保证幂等、转换语义并委派状态修改。事件方向不绑定中间件，提供方拓扑由 Spring 配置按 `eventName` 装配。

## 接口与传输

- `Mediator` 只负责分发。消费方构造公开请求，调用 `Mediator.endpoints.send` 或 `sendAsync`，不直接调用本地处理器、生成的远程处理器或传输客户端。需要防腐时从 `Mediator.capabilities` 经 `CapabilityHandler` 调用 Endpoint。核对能力是否就绪，静态目录不证明当前应用已装配。
- 模型中的 HTTP 入口按上下文、方法和路径自动生成强类型绑定，不另加重复的 Bean 或扩展。特殊映射且没有普通 HTTP 注册时才手写。无输入时构造请求而不解码；显式 `responseBody: none` 且无输出字段才表示 204，与内部 `Unit` 无关。
- RPC 用非空 `serviceId` 和非空 `operationNames` 选择操作。`keel-runtime-endpoint-rpc` 提供中立接口，`keel-runtime-endpoint-rpc-http` 承担一元 HTTP/JSON 调用，`keel-runtime-endpoint-rpc-http-starter` 负责装配。静态服务地址映射、超时、认证和请求头留在装配层，不默认重试。没有内置 OpenFeign、gRPC 或服务发现。流量方向不决定身份。

## 怎样解释观测结果

1. `analysis.json` v3 的 `graph` 和 `drift` 独立。分区分别核对状态、来源、新鲜度和诊断。保存 `keel verify` 输出的 JSON，运行 `keelAgentSnapshot --verification-report <file>` 引入漂移或冲突。未提供报告表示不可用，不是零漂移。
2. 只有配置和输入身份匹配才算新鲜。若为 `stale`、`unknown` 或 `missing`，按需重跑计划。若只报 `generation` 漂移，核对 CLI 是否传入与 Gradle 扩展类路径一致的所有 JAR，包括传递依赖。
3. 默认 Flow 从原始图按真实入口投影。入口包括 Spring HTTP 控制器、注册的 `EndpointMvcBinding` 和 `EndpointRpcProviderBinding`、没有上游证据的入站集成事件，以及直接发命令的 Spring `@Scheduled` 方法。契约、孤立处理器、消费端代理、普通内部分发或仅匹配名称后缀，都不是入口。
4. HTTP 与 RPC 注册通过请求或操作身份关联独立处理器，同一操作的不同协议仍是两个入口。只通向查询的绑定留在原始图。定时方法只查询、调用外部能力或做技术工作时不产生默认流程；时间触发证据不等于调度、重试或补偿。
5. 流程保留入口、命令、领域事件与集成事件，折叠处理器和实体方法路径，不把查询、外部能力与校验器列成默认节点。同一入口的连续证据保持一条流程，不同入口即使共享后续步骤也不自动拼接。通过 `index.json`、入口标识与共享节点关联。生成使用流水线的 `flow`。

6. 先检查图诊断，再核对 `keelAnalysisPlan` 的路径和 `keelAnalysisGenerate` 写出的 `build/keel/views/flows/index.json`。投影后只取无上游且有下游的合格入口，保留可达环，孤立环不造入口。区分合法零入口、`no-analysis-graph`、仅查询等候选的 `not-a-command-entry` 和关系端点缺失错误。
7. 从索引的 `json`、`architecture` 找主图和 Archify 候选，用主图明细节点的 `detail` 找 `detail/<detailId>.json` 和同名 `.architecture.json`。核对 `detailCount` 与明细文件对数。明细不还原所有调用，不能因缺边断言命令没有读取或副作用。

结构证据不能证明业务意图、执行顺序、共同事务、事务提交、消息送达、重试或补偿，也不能只因命令关联多个聚合就认定架构有误。
