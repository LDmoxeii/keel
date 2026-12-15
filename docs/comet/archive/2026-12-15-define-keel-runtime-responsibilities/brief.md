# 目标

明确 Keel Runtime 应当替业务开发者保证什么，以及哪些选择留给领域设计。按 [产品定位](../../../keel/keel-product-family-positioning.md#L10)，检验标准是：改一条退款规则时能否找到唯一负责的行为，改变执行方式时能否说清结果、失败和恢复由谁负责。

**本次只确认决策规格，不交付实现。** 把本轮讨论、主线行为和实验反例放在一起，避免一个具体缺陷把整轮 Issue 归类带进编码。先完成产品待办梳理，再安排可独立验收的实施变更。这里的缺陷、方向和研究问题不自动变成已批准的产品能力。

# 范围

## 目录结构

### 新建

- `specs/keel-runtime-responsibilities/spec.md`：跨领域行为、执行与持久化的职责及可观察结果。归档后随正式规格检索。
- `brief.md`：保留取舍、证据、差距和议题边界。`comet-state.yaml` 与后续验收报告由 Comet 维护。

### 明确不建

不建平行的行为注册表、运行时接口、实验工程或长期待办台账。三张议题共用一组判断标准，并非本次要并行交付的三个实现。

## 为什么不从 #221 的 API 开始

假设本地退款要求预算预占和退款单创建同成同败。Payment 判断额度，Refund 管自己的生命周期；一次申请可以由同一 Command 协调。渠道受理失败后的重试、释放或人工复核属于后续业务决定。只为保证两个本地步骤原子性而新增公共 UoW 不是唯一选择。反过来，就算永远不开放这个入口，合法的事件处理器仍然可能先查询、再发命令，**当前就存在写入丢失**。

由此分开三件事：用职责指导开发者组织代码；要求 Runtime 兑现它已经接管的执行语义；在证据足够时再选择替代机制。现有[执行契约](../../specs/application-execution-uow-stabilization/spec.md)、[领域源码归属](../../specs/keel-domain-source-ownership/spec.md)、[身份策略](../../specs/managed-field-policy-and-pipeline-extension/spec.md)和[默认项目契约](../../specs/official-default-project-contract/spec.md)继续适用。新规格补充跨机制的结果要求，不改旧归档，也不把待研究的方案写成现行接口。

## 主线核查与取舍

基线 [997ec8bf](https://github.com/LDmoxeii/keel/commit/997ec8bfecc09d6cd3d045540b2ebba9301afd43)。下表区分能由源码确认的职责和需要后续证据的改动。

| 机制 | 当前依据 | 判断与待研究问题 |
| --- | --- | --- |
| 行为与取数 | [实体成员和扩展](../../specs/keel-domain-source-ownership/spec.md#L50)、[战术建模](../../specs/complete-ddd-authoring-workflow/spec.md#L32)、[Mediator](../../../../runtime/keel-runtime-core/src/main/kotlin/com/only4/keel/ddd/core/Mediator.kt#L36) | 成员方法是起点，复杂规则按业务职责分出。同样的查询可先提取谓词。不因重复两次就增加一个手写仓储层，也不把 `Mediator.services` 的存在推导为每条规则都要注册领域服务。静态访问与注入按依赖能否看清、替换和测试来比较。 |
| 工厂与身份 | [工厂管理器](../../../../runtime/keel-runtime-core/src/main/kotlin/com/only4/keel/ddd/core/domain/aggregate/impl/DefaultAggregateFactorySupervisor.kt#L40)检查 Command 作用域，调用工厂后依次接纳身份、登记新建、调用可选的 `onCreate`。 | 业务构造和技术接纳可以分开研究。当前仍须生成工厂；未决定取消 Payload、允许裸构造自动登记或恢复 `Repository.add`。强类型表达身份，不决定由谁分配。 |
| 父子关联 | [OwnedEntityList](../../../../runtime/keel-runtime-core/src/main/kotlin/com/only4/keel/ddd/core/domain/aggregate/OwnedEntityList.kt#L16)在加入和替换时先接纳子身份、执行关系准备，再修改集合；归属还由 UoW 检查。 | 优先让业务使用“添加明细”之类的行为。隐藏集合类型是候选，不能以暴露可写集合为代价。没有独立需求就不增设 `OwnedEntityMap`。 |
| 仓储与查询 | [仓储管理器](../../../../runtime/keel-runtime-domain-repo-jpa/src/main/kotlin/com/only4/keel/ddd/domain/repo/impl/DefaultRepositorySupervisor.kt#L131)区分读取角色、根类型和删除权限；[产物归属](../../specs/keel-domain-source-ownership/spec.md#L67)区分入库源码与构建产物。 | 业务谓词和规则放在可维护源码，标准仓储仍按构建契约生成。简单查询可以复用仓储，复杂视图不倒逼写模型变形。是否提供独立读模型扩展由 [#206](https://github.com/LDmoxeii/keel/issues/206) 跟踪。 |
| UoW 与 Hibernate | [同步与稳定化](../../../../runtime/keel-runtime-domain-repo-jpa/src/main/kotlin/com/only4/keel/ddd/application/JpaUnitOfWork.kt#L419)处理登记、身份、归属、事件批次和刷新；[分类](../../../../runtime/keel-runtime-domain-repo-jpa/src/main/kotlin/com/only4/keel/ddd/application/JpaUnitOfWork.kt#L551)仍构造 CREATE、UPDATE、DELETE。 | 当前调用方筛选 CREATE 校验身份；挂起意图及 Hibernate `isDirty` 决定是否刷新。完整分类能否收缩，须先验证分类过程中的归属检查、孤儿删除、未加载关系、取消新建、仅子变化和迟到写入。不据此直接删除分类。 |

**历史核对。** [c09ea808](https://github.com/LDmoxeii/keel/commit/c09ea808eb6450fabbfe3480d153a6c15c7bb2dc) 引入 `detectAggregateChanges` 时将变更集交给审计增强器；[b56c575c](https://github.com/LDmoxeii/keel/commit/b56c575cbcc70cce5a94ce241e9014816530f572) 扩展到受管字段；[d249308a](https://github.com/LDmoxeii/keel/commit/d249308ae2b57c94f39ad9291964e15aea093ceb) 移除通用字段增强，保留身份校验。不能把整个 UoW 的历史职责都归给分类结果：新建回调在工厂管理器，删除回调在删除登记，事件释放在稳定化循环。保留这些保证不等于保留每一种历史实现。

## 证据与尚未兑现的结果

以下为独立样例的观察，非仓内已合并回归测试。支付、限额仅用作最小反例，未在真实消费工程验收。

### Query 与写 UoW：七组对照

在上述基线以 Kotlin 2.2.0、JDK 17、Spring 6.2.11、Hibernate 6.6.29.Final、H2 运行 JPA 样例，接入实际命令、查询、事件调度和生成的仓储适配器。预置目标行 `reserved=0`。直接调用对照在外层命令中尝试查询，被拒绝时尚未新建另一行。其余六组均由外层命令新建**另一行**并挂领域事件。同步事件处理器按下表跳过查询、同步查询或等待异步查询完成，再发送预占 70 的嵌套命令；误写组只在 Query 内调用变更方法，不发预占命令。饱和组占满一个工作线程和一个队列位置触发 `CALLER_RUNS`。等外层结束后用新 UoW 复查两行。

| 路径 | 调用观察 | 重读目标 / 另一行存在 | 判定 |
| --- | --- | --- | --- |
| 事件处理器不查询 | 命令返回 70 | 70 / 是 | 正常对照 |
| 外层命令先加载目标，再同步查询 | 查询 0，命令 70 | 70 / 是 | 正常对照 |
| 同步 Query 首次加载目标 | 查询 0，命令 70，无异常 | 0 / 是 | 合法写入丢失 |
| `askAsync` 在工作线程首次加载 | 查询 0，命令 70 | 70 / 是 | 正常对照 |
| 相同 `askAsync` 饱和后在调用线程执行 | 查询 0，命令 70，无异常 | 0 / 是 | 调度改变了写入结果 |
| 外层先加载，Query 错误地调用变更行为 | 查询 70，没有后续写命令 | 70 / 是 | 误写进入提交；不是合法用法 |
| 外层 Command 直接调用 Query | `InvocationNotAllowedException` | 0 / 否 | 现行限制生效 |

7 组中 4 组符合预期，3 组暴露差距。两组合法写入丢失时，后续命令拿到同一实例，Session 默认只读已恢复为 false，实例仍为只读；反向预加载时 Query 拿到原来的可写实例。单独的只读查询误改样例还观察到“内存 70、库中 0”，丢弃写入并不证明业务行为合法。后续验证须同时看作用域、实例状态、返回值、异常和提交后重读，不用改白名单或只恢复 Session 默认值代替证明。

定位：[调用政策](../../../../runtime/keel-runtime-core/src/main/kotlin/com/only4/keel/ddd/core/application/invocation/InvocationScope.kt#L135)、[查询调度](../../../../runtime/keel-runtime-core/src/main/kotlin/com/only4/keel/ddd/core/application/query/impl/DefaultQuerySupervisor.kt#L59)、[过载执行](../../../../runtime/keel-runtime-core/src/main/kotlin/com/only4/keel/ddd/core/application/async/ApplicationAsyncExecutor.kt#L46)、[只读边界](../../../../runtime/keel-runtime-domain-repo-jpa/src/main/kotlin/com/only4/keel/ddd/application/JpaQueryExecution.kt#L25)。

### 其他对照及其限度

- **身份与回调**：同一写 UoW 内让自定义工厂两次返回同一新根，经现有管理器得到一次分配、一条入库记录、两次 `onCreate`。身份去重不等于首次接纳语义。根和子共用分配逻辑的单独原型可在业务创建时取得应用侧 ID，重载和代理读取不再分配；不是当前所有构造器的行为。
- **读取与写入**：在 Keel 写 UoW 内，读取另一受管根后只观察和主动调用变更方法的结果不同。后一种情况下两根均可提交，抛异常则两根回滚。把仓储藏在函数后面不会自动获得只读保证。
- **Wow 9.1.1 对照**：命令聚合通过方法注入读取另一事件流的限额。读取 100 后并发降至 10，原请求仍按 100 接受 70；重放已记录的决策不再取数。另一次把所读状态改为 999，没有改写它自己的事件流。说明“拿到信息”“获得修改权”和“并发裁决”是三件事，不据此要求 Keel 改用事件溯源。
- **分析器**：在编译器样例中，直接调用成员或扩展、直接 `findOne` 能留下关系；经帮助函数、领域服务转发，以及 `exists`、`count`、返回列表的 `find`、内部调用和 Query 副作用没有得到等价的完整证据。对照 [IR 采集点](../../../../analyzer/keel-analyzer-compiler/src/main/kotlin/com/only4/keel/plugin/codeanalysis/compiler/Cap4kIrGenerationExtension.kt#L715)。缺边不代表没有访问，出现调用边也不代表已写库。领域服务样例中，显式注册与仅组件扫描结果不同，不能从存在接口推出完整自动装配能力。

## 后续分工（不变更远端）

| 议题 | 现状与建议边界 | 不在这张议题上作的决定 |
| --- | --- | --- |
| [#221](https://github.com/LDmoxeii/keel/issues/221) | 远端仍为 P2 功能。建议收窄成 P1 正确性缺陷：现有合法路径中，查询不能吞掉写入，线程调度不能改变提交结果，误写不能被包装成可靠只读。 | 不以新协调入口、公共局部 UoW、全禁查询或放开 Command 直接查询为前提。 |
| [#19](https://github.com/LDmoxeii/keel/issues/19) | P3 后端比较。先用同一组样例比较原生能力、现有 UoW 和最小改造的结果、加载成本、失败诊断及维护成本。比较范围另定后才考虑小型原型。 | 不预定更换 Hibernate、重造 ORM 或删除变更分类。 |
| [#103](https://github.com/LDmoxeii/keel/issues/103) | P1 事件基础设施研究。按同步失败、持久登记、投递重试、外部契约、延迟处理、可观测性与模块边界评估 Spring Modulith。 | 不预定采用、迁移或移除现有传输；内存演示不等于持久投递。 |

三者独立，不互设前置，也不把后两者视作已完成调研。#221 原验收项按下列方式保留可追溯性；远端范围修改前仍以原文为准：

- Q1–Q5：保留现行路径的调用与事务矩阵、合法写入、可见性与失败、只读隔离、异步过载对照。未测的查询可见性、异常传播等仍需验证，不能以七例代替全部验收。
- U1–U6：新增协调入口整体暂缓。若出现现有命令不能自然表达的业务需求，再评估共同提交、捕获异常后回滚、稳定化、查询复用与清理。U6 中已有独立和多根命令仍作为正确性回归对照。
- X1–X3：保留现行事件、可靠登记和稳定化不回退的要求，审计按项目原生机制；分析证据不推断共同事务，通用分析后续与 [#42](https://github.com/LDmoxeii/keel/issues/42) 分开；真实下游验证放到交付后，参照 [#27](https://github.com/LDmoxeii/keel/issues/27)，没有执行就不算通过。

首次接纳回调重复单列为生命周期差距，不并入查询缺陷。行为组织、身份与关联的简化建议也不塞给后端比较或事件选型。待整轮议题核对后统一决定实施顺序和承接方式。

# 非目标

不改生产代码、测试、生成模板、分析器、AgentFacts、公开指南或开发技能；不改既有归档和其他 Change，不新建、关闭或改写远端议题。不给业务添加新 DSL、强制单根写入检查、通用查询框架、Saga 引擎或公共持久化入口。不把示例实验、目标规格或本次文档验收当作功能交付。

# 验收示例

- 用一次退款说明 Endpoint、Command、领域行为、事务与事件分别负责什么，覆盖跨根共同回滚、同步联动和提交后外部失败，不以聚合数量判定正确性。
- 给出简单行为、复杂规则和跨聚合取数的组织示例；区分数据依赖、修改权和并发裁决，并界定 Model、生成器、分析器各能证明什么。
- 对照现行契约和源码，区分实体构造、身份分配、首次接纳与入库；覆盖根与子实体、三种身份来源、重复接纳和回载，保留归属保护。
- 沿源码和历史追踪工厂、受控集合、仓储、变更分类、Hibernate 与 UoW 的实际职责，列出可简化候选、保留的保证和反例，不预定替换方案。
- 记录 #221 七组对照的调用路径、返回值与提交后结果，区分合法写入丢失、误写和调用限制；给出后续正确性判据，标清其他实验的证据边界。
- 划分 #19、#103、#221 的范围及原验收项去向，核对与现有契约和其他待办无重复；只交付决策规格和依据，验收报告明示实现差距，不改生产代码或远端状态。
