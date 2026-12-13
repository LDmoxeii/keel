# 官方默认项目合同

## Runtime 模块

Keel 的运行时按能力拆分 starter：Core、JPA、Command JPA、Domain Event JPA、Integration Event HTTP、RabbitMQ、RocketMQ，以及独立的 [Endpoint HTTP](../endpoint-http-binding/spec.md) 与 [Endpoint RPC HTTP](../endpoint-rpc-binding/spec.md)。每个 starter 只传递其能力所需依赖；旧聚合 starter、Request JPA、Saga JPA、Locker JDBC 与 HTTP JPA 不存在，也没有兼容别名。

Core starter 提供 IoC、UUIDv7、Identifier strategy registry/generator、generated-own-ID registry、独立 Command/Query/Capability 同步分发、Domain Service、本地同步 Domain Event 和事件类型目录。UUIDv7 是唯一内置的 application-side Strong ID 分配策略；Core/JPA 默认组合不包含可靠 Command/Event 或 transport 实现。数据库分配的 identity 仍是 persistence policy，不是 application-side generator。

JPA starter 提供仓储、聚合工厂、命令工作单元、变更识别、持久化同步与 JPA 配置。区分新建意图与受管对象变更，保留子实体接纳、以根为单位归并变更、软删除和提供方分配身份与版本的约束。根与子实体的接纳、身份分配与核验遵循[聚合身份与项目持久化](../managed-field-policy-and-pipeline-extension/spec.md)。审计、版本等技术字段由项目与持久化提供方负责。按[工作单元契约](../application-execution-uow-stabilization/spec.md)在框架内部完成必要刷新和事件释放，应用不持有公开的 `save()` 或 `flush()` 生命周期入口。

Command JPA 与 Domain Event JPA 分别拥有可靠记录、内部 execution substrate、claim/lease/token、retry-policy snapshot、redrive 和 retention。它们不依赖公开 Locker provider，状态转换和 fenced acknowledgement 始终由 Runtime 自身拥有。可靠 Command 必须在当前 Command 事务内登记，并且只能在提交成功后唤醒 worker。Keel 不提供内置 Saga runtime、persistence、starter 或 generator。

HTTP、RabbitMQ 与 RocketMQ starter 分别拥有 transport publisher/subscriber adapter。HTTP 只使用显式静态 route 与固定接收端点，不提供动态 subscriber registry、管理端点或 JPA subscription carrier。transport 需要可靠 event repository 时必须明确失败，不得回退到不可靠发送。

## Mediator 与能力装配

`Mediator` 是纯静态 namespace，只暴露 canonical 名称及 Strong ID 所需 identifiers。`DefaultMediator`、`X`、`Mediator.instance` 和 `cmd/qry/req/repo/fac/svc` 等短别名不存在。

默认 provider 必须能被业务 bean 独立替换。未安装的可选 provider 在真正调用时抛出 `ProviderUnavailableException`，错误指出 provider；同一 provider 存在多个实现时，Spring 装配阶段确定性失败并列出冲突 bean。

## Application 与 Event 边界

Command、Query 与 Capability 是独立契约，不存在通用 Request 标记、处理器、调度器或 `Mediator.requests`。最外层命令协调 REQUIRED 写事务和工作单元；嵌套命令加入同一物理事务和工作单元。查询在只读事务中执行，不创建写工作单元。Capability 不创建、挂起或提交本地事务。[可靠命令](../runtime-reliable-command-state/spec.md)通过 `enqueue`、`schedule`、`delay` 登记，由可选的 `ReliableCommandSupervisor` 提供，不提供结果轮询接口。

本地 Domain Event 与入站 Integration Event 统一通过方法级 Spring `@EventListener` Handler 同步、串行、fail-fast 分发。不同方法级 `@Order` 值按数值从小到大执行；相同值不承诺次序。Handler 必须返回 `Unit/void`；`@Async`、`suspend`、`@TransactionalEventListener`、`defaultExecution=false`、多事件声明和多态订阅在启动发现阶段确定性失败。Handler 可以同步发送 Command、查询 Query、调用 Capability，也可以并行启动 `askAsync()` / `callAsync()`；Runtime 在方法返回后等待当前 Handler scope 登记的所有此类任务，任一失败都会使 Handler 失败。需要在当前调用栈之外改变状态的工作使用可靠 Command 的 `enqueue`、`schedule` 或 `delay`。

UoW 以非重入因果 frontier 释放 Domain Event：当前 frontier 执行期间产生的事件进入下一 frontier。需要 persist 或未来 schedule 的事件通过可选 `ReliableDomainEventProvider` 保存；未安装 provider 时在调用点失败。

事件类型不得通过 package/classpath scan 获取。transport 使用显式 `EventTypeCatalog`；生成的 `@EventListener` handler 签名或业务提供的 catalog 是合法注册来源。

## 领域生成与工程初始化

含聚合的模型必须生成工厂，不提供工厂开关。保留模型中的物理唯一约束与一对一归属推导，区分[标准唯一性支持](../keel-domain-source-ownership/spec.md)与已退役的、从数据库约束自动派生 Unique Query、Handler、Validator 的整套流程。不得恢复该流程的 DSL、规划器、模板或 Aggregate Specification 运行时与生成器。 本契约不新增 Unique 扩展。

官方初始化入口为 [`keel new`](../project-scaffolding/spec.md)。[已退役的 Bootstrap 子系统](../complete-ddd-authoring-workflow/spec.md)不提供任务、模板包、槽位或受管区合并。项目模板与[持续再生成](../keel-regeneration-baseline/spec.md)不依赖该子系统。

初始化工程提供有效的空模型切片。没有聚合时不生成聚合业务代码，工程仍须可编译。已接入构建期生成的模块保留 `compileKotlin` 对 `keelGenerateSources` 的依赖。加入聚合后依据模型区分应用侧分配与数据库分配的 ID，不在工程模板中硬编码实体 ID。

## 删除面

旧聚合 starter、generic Request API、Request JPA、Saga runtime/starter/generator、Locker API/runtime/starter/schema、旧 Mediator API、runtime enable 开关、event scan package、Reentrant annotation/aspect、Aggregate Specification 和旧版数据库派生 Unique 流程都不存在。公共文档、capability matrix、分析文档和 contributor-facing skills 不得继续把这些内容描述为可用能力。

## 验收

- Core、JPA 与每个可选 starter 的生产依赖边界可由 Gradle dependency/compile/test 证明。
- 关键旧 starter runtime tests 已迁入真实能力所有者并通过，不能通过把所有 optional 实现重新聚合进测试 production classpath 来通过。
- 生成器、渲染器与 Gradle 插件测试证明工厂默认生成、旧 Unique 流程与 Aggregate Specification 退役。按[初始化契约](../project-scaffolding/spec.md)验证空模型工程能构建、加入聚合后能生成与编译，并检查未恢复旧 Bootstrap 入口。
- 全仓 `check` 通过；已有配置 skip 必须如实报告，任何新增失败必须复现并修复。
