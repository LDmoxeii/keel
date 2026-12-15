---
generated_from_state_version: 8
---

# 验证

## 当前结果

- 结果: **已归档**
- 验证情况: **已在实现会话中完成验收**
- 目标周期: 1
- 迭代: 1
- 验证器尝试次数: 1
- 完成时间: 2026-12-15T16:35:38.934Z
- 摘要: 本地集成候选 32f11311 的 10 个子任务与 19 个验收项通过。完整 Gradle check 和仓库验证通过；交付主线、Issue 核对及真实业务采用另计。

## 验收

| 编号 | 结果 | 来源 | 验收项 | 原因 |
| --- | --- | --- | --- | --- |
| A1 | passed | brief.md | 扩展本地输入：用真实消费夹具仅修改、移除和恢复已声明文件，核对 Gradle 任务、CLI 计划身份、旧计划与 Agent 新鲜度。变化不能误报最新，缺少必需输入须指出扩展和文件，未变输入保留增量收益。发现及只读检查不执行规划或访问在线服务。 | 真实扩展修改、移除、恢复 local.txt，增量命中与强制结果、CLI 身份、历史重放、Agent 新鲜度相互印证；缺失时定位 first/alpha 与文件。 |
| A2 | passed | brief.md | 确定性与唯一归属：用真实 ServiceLoader 对调扩展与贡献顺序，等价输入的有效计划、诊断及渲染不变。不同声明者命中同一规范化输出路径时，即使采用 OVERWRITE 也要在写盘前报告路径及双方身份；计划、执行、Agent 结论一致。保留已有显式顺序、SPI 版本、命名空间及重复 ID 检查。 | 真实双向 ServiceLoader 与贡献顺序对照计划、渲染和诊断；OVERWRITE 同路径不写入，Agent 拒绝旧冲突计划。SPI 与重复 ID 检查保留。 |
| A3 | passed | brief.md | 模型值对象的 decimal 生成可编译的 java.math.BigDecimal，覆盖必填、可空、短名冲突与安全导入。用独立于聚合持久化的 Money 样例实际编译 Kotlin；不以 render 退出 0 为证，也不把类型修复留给模板。 | 修复前 Money.kt 的 Big_decimal 编译失败；同一模型重生成后 kotlinc、javap 证明为 java.math.BigDecimal，可空变体由实际调用方编译验证。同名外部类型与集合元素的导入和限定名均有规划测试。 |
| A4 | passed | brief.md | 合法写入：在真实 JPA 事务中重放事件处理器先读后写，分别覆盖不查询、命令预加载、Query 首载、异步工作线程和饱和回退。嵌套命令预占 70 且外层成功后，新 UoW 重读为 70，另一行也存在。核对实例状态、读取可见性、异常与最终提交，不因调度、首次加载顺序或默认只读标志改变结论。 | QueryIsolationJpaTest 先复现 14 例中 7 例失败，最终 18/18。五种路径分别核对线程、实例与实际重读，另一行及可靠登记存在，提交额度均 70。 |
| A5 | passed | brief.md | 查询边界：独立、同步嵌套及外层预加载后误调变更行为须可诊断，不能夹带提交或仅靠静默丢弃冒充正确；直接 Command 调 Query 仍拒绝，处理器合法查询仍可用。覆盖失败传播、外层回滚、作用域清理、单根及多根命令、事件稳定化与可靠登记；不引入公共 UoW 或跨线程共享 Session。 | 同线程和异步查询对误写、挂载事件和调用政策有诊断；未刷新合法写入保留；处理器失败后变更、另一行和可靠登记均回滚。414 项无跳过。 |
| A6 | passed | brief.md | 首次接纳：自定义工厂在一个写 UoW 内两次返回同一新根，验证身份分配、有效 onCreate、实际入库各一次。对照不同新根、同 ID 不同实例、可选回调、异常回滚、取消新建和重新加载，不用按 ID 全局去重，不把工厂调用当成业务出生。 | 实际 JPA 复现两次 onCreate，修复后跨嵌套查询同一实例分配、回调和行数都是 1；重新加载、不同根、同 ID 冲突、取消重登与异常回滚重试覆盖，六类 59 项无跳过。 |
| A7 | passed | brief.md | 模板诊断：在内置及扩展模板的解析、导入收集和最终求值环节构造失败，定位到可得的操作、来源、模板、模块角色、产物及原因，不回显模板正文、敏感值或无关绝对路径。明确必填值缺失不得静默生成残缺源码；可选缺省与 use(FQN) 仍正常。 | 内置与扩展的解析、导入收集及最终求值均有正反测试，空必填拒绝，正常可选和 use 保持可用。 |
| A8 | passed | brief.md | 可恢复写入：规划、渲染或边界检查失败不先清除上轮有效结果。注入中途写盘失败，核对产物、清单、锁和诊断；同输入恢复重试等价于正常执行，变更输入或手写代码后不把半成品当基线。保留显式合并冲突、路径保护及手写内容，失败不误推进锁。 | 以清单和锁被占用触发真实中途失败，与规划、路径失败分别核验产物、pending 指针与锁；同输入、改输入和手写保护、冲突与历史重放通过。五组 500 项无跳过。 |
| A9 | passed | brief.md | 类型作用域：两个聚合分别拥有同名 Money，显式共享单一定义，已有手写或库类型可按确定身份引用且不被接管。验证装配和生成换序确定、歧义、越域和重复定义定位；计划、实际输出与证据一致。 | 核对 Bill::Money、Refund::Money、shared::Money 分离，手写与库类型按全名引用；切片换序和生成物对照一致，非法越域、重复、歧义和错绑同名类型分别诊断。 |
| A10 | passed | brief.md | 聚合值对象：保持 Bill.total 为 Money，显式选择独立的 JSON 持久化映射，单一领域定义贯通生成、编译、JPA 存取、DDL 视图与再生成。无映射时纯值对象仍可用；需要存储时准确指出缺少映射的使用位置，不能默认 JSON、退化为标量或覆盖手写行为。 | 真实消费样例分离 storage 切片，缺映射定位到 Bill.total，不默认 JSON。DDL 建表、Hibernate 验证、跨事务读回和带手写行为再生成均通过。 |
| A11 | passed | brief.md | 模块根：比较 SchemaArtifactPlanner、DesignModuleRootResolver、ValueObjectArtifactPlanner，收敛相同规则，保留必要差异。验证单模块空根、多模块合法路径、缺角色、绝对与越界路径；同语义诊断一致，合法产物路径、归属和编译结果不变。 | 三个规划器族复用同一校验。单模块、缺角色、绝对和越界路径均有对照；正反斜杠与点段按实际输出路径比较，金额样例及结构漂移对照通过。 |
| A12 | passed | brief.md | 契约边界：对照独立 contract、契约与实现混用、单模块、无契约产物、缺必要角色及反向依赖。普通生成和独立消费分开判断；核实 Gradle 依赖及独立消费端编译，不引入提供方实现，保留轻量 API。CLI、Gradle、Agent 对未验证项不得报通过。 | 独立 TestKit 消费方编译并检查编译和运行类路径；提供方反向依赖、混用、隐藏轻量 API 和无契约场景对照通过。普通计划不冒充独立发布。 |
| A13 | passed | brief.md | 独立读模型：移除核心对 AggregateProjection 的专用注册、模板、任务和依赖注入。用外置 Addon 通过公开接缝在 adapter 生成并编译读模型；核对未启用、启用、输入变化和停用时的依赖、计划、Agent 证据、旧产物处理及手写保护；不改变普通 Query、仓储和写聚合。 | 检查独立 TestKit 消费夹具全生命周期。按文件证据清理，未知、已跟踪或被改动文件保留并提示；普通查询与写聚合无变化。旧参数明确失败。相关 531 项通过。 |
| A14 | passed | brief.md | Flow：以生产计划、实际文件与现有入口测试对齐现行规格、图设计和下游说明。核对 HTTP、RPC、定时、事件与纯查询反例，主图和明细 JSON、索引、Archify 候选配对、隐藏路径、循环及缺失证据。说明读取可见性和静态关系的局限，不恢复 Mermaid、Drawing Board 或自动跨服务拼接。 | HTTP、RPC、定时、事件及纯查询反例、重复边、可达环与无入口纯环均有检查。功能夹具实际比对 2 主图、3 明细、5 Archify 候选、1 索引，共 11 文件。37 项测试无跳过。 |
| A15 | passed | brief.md | 公开入口：校正中英文 README 及使用路径，验证 keel new、插件配置、可执行示例和产物位置。消除已退役的独立官方模板指引，保留生产仍使用的 cap4k 路径。区分源码演示、实际发布与未验证能力，不做教材重写。 | 从源代码创建并更新独立五模块工程，FirstSliceTest 2/2、两次结构验证无漂移。真实 new、render 和 keelPlan 对照插件别名、配置及产物位置，不宣称正式制品冷启动。 |
| A16 | passed | brief.md | 父级 PIPE-6：在同一集成提交以可执行消费夹具贯通 CLI、Gradle 和 Agent，依次变更输入、检查旧计划、换序、制造归属冲突、模板或写入故障、排障重试；比对文件、计划、诊断和锁，逐项映射 #200 的五个必需子项。 | 32f11311 实跑同一 Gradle TestKit 消费工程 FoundationPipelineTest。#207 只改声明文件使旧计划 stale；#205 双向换序比对计划、渲染与诊断，同路径冲突在 CLI、Gradle、Agent 一致拒绝；#203 故意损坏模板，错误指向模板和目标且无正文；#204 保留旧文件和锁，修复后与干净渲染一致，重复更新稳定；#202 采用同版本的统一模块根及独立消费检查。 |
| A17 | passed | brief.md | 父级工程迭代：用已有业务源码的独立消费样例演进模型和金额类型，保留手写行为，验证增量合并、冲突处理、历史基线重放、编译、持久化重读、受管结构核验和可选读模型；不以消费示例取代真实支付验证。 | 独立 billing 工程将已提交的 Bill.total 从 Long 演进为 BigDecimal，再映射 Money。冲突时 update 和 accept 均返回 3，解决后保留 ledgerRef；缺映射定位 Bill.total，显式 JSON 后 Spring/H2 独立事务重读 CNY 17.99。CLI verify 无漂移，外置 BillCard 编译及停用时 ownership=fresh，写源码和锁不变。无 pending 的干净克隆可重放并增加 Money.memo，重复更新稳定。 |
| A18 | passed | brief.md | 父级执行与投影：在集成版本核对查询隔离与首次接纳的组合、同步事件失败回滚和可靠登记，按实际变更核查 Runtime、Generator、Analyzer、AgentFacts、公开文档和 Skill 的直接与传递影响。业务提交不能只由静态图或生成计划推断。 | 事件路径中自定义工厂两次返回同一实例，首次接纳回调只触发一次；查询首载、预加载、工作线程和饱和回退等路径重读 70，后续监听器失败同时回滚写入和可靠登记。能力事实导出和影响核查覆盖六个面，Flow 不被用来推断事务。 |
| A19 | passed | brief.md | 父级交付：全部十项子任务集成后，在最终候选执行完整 Gradle check、能力事实导出与校验、当前运行时、开发及下游技能、能力契约和 PR 工作流测试及 git diff --check。归档报告列出真实证据、失败与限制，区分已验证候选、合并和下游采用，不能用跳过、旧证据或分支完成替代整体验收。 | 10 个子候选均为 32f11311 祖先。完整 Gradle check 通过，42 个模块的 238 份 JUnit 报告共 1602 项，0 失败、0 错误、0 跳过；buildSrc 测试、能力导出/契约、运行时事实、开发与下游技能、PR 工作流、影响核查及 git diff --check 均通过。 |

## 检查

| Agent 报告的检查 | 结果 | 执行与证据 | 验收项 | 执行原因 |
| --- | --- | --- | --- | --- |
| C1 input-ownership · 72d82f6d #207 / #205 | passed | A1 真实扩展修改、移除、恢复 local.txt，增量命中与强制结果、CLI 身份、历史重放、Agent 新鲜度相互印证；缺失时定位 first/alpha 与文件。 A2 真实双向 ServiceLoader 与贡献顺序对照计划、渲染和诊断；OVERWRITE 同路径不写入，Agent 拒绝旧冲突计划。SPI 与重复 ID 检查保留。 | A1, A2 | — |
| C2 value-decimal · 420f6b85 #249 | passed | A3 修复前 Money.kt 的 Big_decimal 编译失败；同一模型重生成后 kotlinc、javap 证明为 java.math.BigDecimal，可空变体由实际调用方编译验证。同名外部类型与集合元素的导入和限定名均有规划测试。 | A3 | — |
| C3 query-isolation · ad0cadfb #221 | passed | A4 QueryIsolationJpaTest 先复现 14 例中 7 例失败，最终 18/18。五种路径分别核对线程、实例与实际重读，另一行及可靠登记存在，提交额度均 70。 A5 同线程和异步查询对误写、挂载事件和调用政策有诊断；未刷新合法写入保留；处理器失败后变更、另一行和可靠登记均回滚。414 项无跳过。 | A4, A5 | — |
| C4 root-admission · 602e6a42 #252 | passed | A6 实际 JPA 复现两次 onCreate，修复后跨嵌套查询同一实例分配、回调和行数都是 1；重新加载、不同根、同 ID 冲突、取消重登与异常回滚重试覆盖，六类 59 项无跳过。 | A6 | — |
| C5 render-recovery · c43cb6c8 #203 / #204 | passed | A7 内置与扩展的解析、导入收集及最终求值均有正反测试，空必填拒绝，正常可选和 use 保持可用。 A8 以清单和锁被占用触发真实中途失败，与规划、路径失败分别核验产物、pending 指针与锁；同输入、改输入和手写保护、冲突与历史重放通过。五组 500 项无跳过。 | A7, A8 | — |
| C6 value-binding · 24053633 #248 / #247 | passed | A9 核对 Bill::Money、Refund::Money、shared::Money 分离，手写与库类型按全名引用；切片换序和生成物对照一致，非法越域、重复、歧义和错绑同名类型分别诊断。 A10 真实消费样例分离 storage 切片，缺映射定位到 Bill.total，不默认 JSON。DDL 建表、Hibernate 验证、跨事务读回和带手写行为再生成均通过。 | A9, A10 | — |
| C7 module-boundaries · b5b9f8c0 #202 / #210 | passed | A11 三个规划器族复用同一校验。单模块、缺角色、绝对和越界路径均有对照；正反斜杠与点段按实际输出路径比较，金额样例及结构漂移对照通过。 A12 独立 TestKit 消费方编译并检查编译和运行类路径；提供方反向依赖、混用、隐藏轻量 API 和无契约场景对照通过。普通计划不冒充独立发布。 | A11, A12 | — |
| C8 read-model-addon · b6a3a246 #206 | passed | A13 检查独立 TestKit 消费夹具全生命周期。按文件证据清理，未知、已跟踪或被改动文件保留并提示；普通查询与写聚合无变化。旧参数明确失败。相关 531 项通过。 | A13 | — |
| C9 flow-contract · e2157927 #42 | passed | A14 HTTP、RPC、定时、事件及纯查询反例、重复边、可达环与无入口纯环均有检查。功能夹具实际比对 2 主图、3 明细、5 Archify 候选、1 索引，共 11 文件。37 项测试无跳过。 | A14 | — |
| C10 usage-guides · e4661a82 #99 | passed | A15 从源代码创建并更新独立五模块工程，FirstSliceTest 2/2、两次结构验证无漂移。真实 new、render 和 keelPlan 对照插件别名、配置及产物位置，不宣称正式制品冷启动。 | A15 | — |
| 集成冲突核对及定向消费回归 | passed | 在原集成树解决两次合并：保留外置 Addon、移除退役规划器和模板；契约诊断与 managedConfig 发布逻辑同时保留。be8be1c4 运行 ModelValueBindingTest、ReadModelAddonFunctionalTest、AddonInputOwnershipFunctionalTest 和历史版本重放；26c17f03 运行 ContractBoundaryFunctionalTest、PipelinePluginTest、Agent 快照及读模型组合，均通过。 | A9, A10, A11, A12, A13, A16, A17 | — |
| PIPE-6 · :tooling:keel-gradle-plugin:test --tests '*FoundationPipelineTest'（临时外部测试源） | passed | 32f11311 实跑同一 Gradle TestKit 消费工程 FoundationPipelineTest。#207 只改声明文件使旧计划 stale；#205 双向换序比对计划、渲染与诊断，同路径冲突在 CLI、Gradle、Agent 一致拒绝；#203 故意损坏模板，错误指向模板和目标且无正文；#204 保留旧文件和锁，修复后与干净渲染一致，重复更新稳定；#202 采用同版本的统一模块根及独立消费检查。 改动前相同探针复现解析异常回显标记；最终单工程改 One→Two→冲突→无效模板→Three；检查方法复用 AddonInputOwnershipFunctionalTest。 | A16 | — |
| 已有源码的持续再生成 · keel new/update/accept/verify + BillingEvolutionTest + :adapter:compileKotlin | passed | 独立 billing 工程将已提交的 Bill.total 从 Long 演进为 BigDecimal，再映射 Money。冲突时 update 和 accept 均返回 3，解决后保留 ledgerRef；缺映射定位 Bill.total，显式 JSON 后 Spring/H2 独立事务重读 CNY 17.99。CLI verify 无漂移，外置 BillCard 编译及停用时 ownership=fresh，写源码和锁不变。无 pending 的干净克隆可重放并增加 Money.memo，重复更新稳定。 基于 26c17f03 的生产代码；对 32f11311 已核对所有 src/main、构建与依赖输入无差异。另由 KeelRegenerationTest 核对历史生成器重放。 | A17 | — |
| JPA 联合试验 · :runtime:starters:keel-runtime-jpa-starter:test --tests '*CombinedFoundationJpaTest' | passed | 事件路径中自定义工厂两次返回同一实例，首次接纳回调只触发一次；查询首载、预加载、工作线程和饱和回退等路径重读 70，后续监听器失败同时回滚写入和可靠登记。能力事实导出和影响核查覆盖六个面，Flow 不被用来推断事务。 复用 QueryIsolationJpaTest，修改实验工厂以重复返回同一对象。修复前回调计数 2。修复后 18 项通过。 在 32f11311 增加重载后不触发 onCreate 的独立断言，实跑 18/18 无跳过。 | A18 | — |
| 影响传播 · analyze.ps1 -Base origin/master -FactsFile build/keel/capability-contract-facts.json | passed | Runtime 用提交后重读；Generator 用真实消费及失败恢复；Analyzer 用计划、图及反例；AgentFacts 用陈旧、失败与缺证据场景；公开文档和 Skill 对照现行产物、脚手架与路由。六面均直接命中，无额外未核查传递项。 | A18, A19 | — |
| 集成根 ./gradlew.bat check --max-workers=2 --console plain --continue；另在 buildSrc 运行 ../gradlew.bat test | passed | 10 个子候选均为 32f11311 祖先。完整 Gradle check 通过，42 个模块的 238 份 JUnit 报告共 1602 项，0 失败、0 错误、0 跳过；buildSrc 测试、能力导出/契约、运行时事实、开发与下游技能、PR 工作流、影响核查及 git diff --check 均通过。 check 8m43s；Kotlin daemon 出现增量缓存重复注册，Gradle 自动改用不依赖该守护进程的编译路径完成编译及测试。buildSrc 独立运行通过且其后无改动。 | A19 | — |
| 治理与差异：能力导出、validate-capability-contract、validate-current-runtime-facts、validate-keel-skills、test-development、test-capability-contract、test-pr-workflow、git diff --check origin/master HEAD | passed | 在最终集成根 32f11311 和 01f8adf7 主线之间验证：7 条路由、479 条生产路径、59 组闭包与 167 条边；守卫实际拒绝漏项和多余项。全部脚本成功，工作树干净。 | A19 | — |
| 父级按 ID 核对候选、证据与范围 | passed | 核实每个 Child 候选都是集成 HEAD 祖先；通过 19 项逐 ID 核对，重点检查 A9 和 A10 对应的类型解析与真实持久化证据。未改历史归档，未跟踪本机 Hook 或项目配置变更。 | A1, A2, A3, A4, A5, A6, A7, A8, A9, A10, A11, A12, A13, A14, A15, A16, A17, A18, A19 | 跨子任务集成存在退役文件冲突和两条文字对应次序差异，需在最终候选独立核对。 |

### Builder 报告的证据

以下为 Builder 报告，不等同于 Runtime 检查凭据或独立验收结果。

- C1 input-ownership · 72d82f6d #207 / #205: passed — A1 真实扩展修改、移除、恢复 local.txt，增量命中与强制结果、CLI 身份、历史重放、Agent 新鲜度相互印证；缺失时定位 first/alpha 与文件。 A2 真实双向 ServiceLoader 与贡献顺序对照计划、渲染和诊断；OVERWRITE 同路径不写入，Agent 拒绝旧冲突计划。SPI 与重复 ID 检查保留。
- C2 value-decimal · 420f6b85 #249: passed — A3 修复前 Money.kt 的 Big_decimal 编译失败；同一模型重生成后 kotlinc、javap 证明为 java.math.BigDecimal，可空变体由实际调用方编译验证。同名外部类型与集合元素的导入和限定名均有规划测试。
- C3 query-isolation · ad0cadfb #221: passed — A4 QueryIsolationJpaTest 先复现 14 例中 7 例失败，最终 18/18。五种路径分别核对线程、实例与实际重读，另一行及可靠登记存在，提交额度均 70。 A5 同线程和异步查询对误写、挂载事件和调用政策有诊断；未刷新合法写入保留；处理器失败后变更、另一行和可靠登记均回滚。414 项无跳过。
- C4 root-admission · 602e6a42 #252: passed — A6 实际 JPA 复现两次 onCreate，修复后跨嵌套查询同一实例分配、回调和行数都是 1；重新加载、不同根、同 ID 冲突、取消重登与异常回滚重试覆盖，六类 59 项无跳过。
- C5 render-recovery · c43cb6c8 #203 / #204: passed — A7 内置与扩展的解析、导入收集及最终求值均有正反测试，空必填拒绝，正常可选和 use 保持可用。 A8 以清单和锁被占用触发真实中途失败，与规划、路径失败分别核验产物、pending 指针与锁；同输入、改输入和手写保护、冲突与历史重放通过。五组 500 项无跳过。
- C6 value-binding · 24053633 #248 / #247: passed — A9 核对 Bill::Money、Refund::Money、shared::Money 分离，手写与库类型按全名引用；切片换序和生成物对照一致，非法越域、重复、歧义和错绑同名类型分别诊断。 A10 真实消费样例分离 storage 切片，缺映射定位到 Bill.total，不默认 JSON。DDL 建表、Hibernate 验证、跨事务读回和带手写行为再生成均通过。
- C7 module-boundaries · b5b9f8c0 #202 / #210: passed — A11 三个规划器族复用同一校验。单模块、缺角色、绝对和越界路径均有对照；正反斜杠与点段按实际输出路径比较，金额样例及结构漂移对照通过。 A12 独立 TestKit 消费方编译并检查编译和运行类路径；提供方反向依赖、混用、隐藏轻量 API 和无契约场景对照通过。普通计划不冒充独立发布。
- C8 read-model-addon · b6a3a246 #206: passed — A13 检查独立 TestKit 消费夹具全生命周期。按文件证据清理，未知、已跟踪或被改动文件保留并提示；普通查询与写聚合无变化。旧参数明确失败。相关 531 项通过。
- C9 flow-contract · e2157927 #42: passed — A14 HTTP、RPC、定时、事件及纯查询反例、重复边、可达环与无入口纯环均有检查。功能夹具实际比对 2 主图、3 明细、5 Archify 候选、1 索引，共 11 文件。37 项测试无跳过。
- C10 usage-guides · e4661a82 #99: passed — A15 从源代码创建并更新独立五模块工程，FirstSliceTest 2/2、两次结构验证无漂移。真实 new、render 和 keelPlan 对照插件别名、配置及产物位置，不宣称正式制品冷启动。
- 集成冲突核对及定向消费回归: passed — 在原集成树解决两次合并：保留外置 Addon、移除退役规划器和模板；契约诊断与 managedConfig 发布逻辑同时保留。be8be1c4 运行 ModelValueBindingTest、ReadModelAddonFunctionalTest、AddonInputOwnershipFunctionalTest 和历史版本重放；26c17f03 运行 ContractBoundaryFunctionalTest、PipelinePluginTest、Agent 快照及读模型组合，均通过。
- PIPE-6 · :tooling:keel-gradle-plugin:test --tests '*FoundationPipelineTest'（临时外部测试源）: passed — 32f11311 实跑同一 Gradle TestKit 消费工程 FoundationPipelineTest。#207 只改声明文件使旧计划 stale；#205 双向换序比对计划、渲染与诊断，同路径冲突在 CLI、Gradle、Agent 一致拒绝；#203 故意损坏模板，错误指向模板和目标且无正文；#204 保留旧文件和锁，修复后与干净渲染一致，重复更新稳定；#202 采用同版本的统一模块根及独立消费检查。 改动前相同探针复现解析异常回显标记；最终单工程改 One→Two→冲突→无效模板→Three；检查方法复用 AddonInputOwnershipFunctionalTest。
- 已有源码的持续再生成 · keel new/update/accept/verify + BillingEvolutionTest + :adapter:compileKotlin: passed — 独立 billing 工程将已提交的 Bill.total 从 Long 演进为 BigDecimal，再映射 Money。冲突时 update 和 accept 均返回 3，解决后保留 ledgerRef；缺映射定位 Bill.total，显式 JSON 后 Spring/H2 独立事务重读 CNY 17.99。CLI verify 无漂移，外置 BillCard 编译及停用时 ownership=fresh，写源码和锁不变。无 pending 的干净克隆可重放并增加 Money.memo，重复更新稳定。 基于 26c17f03 的生产代码；对 32f11311 已核对所有 src/main、构建与依赖输入无差异。另由 KeelRegenerationTest 核对历史生成器重放。
- JPA 联合试验 · :runtime:starters:keel-runtime-jpa-starter:test --tests '*CombinedFoundationJpaTest': passed — 事件路径中自定义工厂两次返回同一实例，首次接纳回调只触发一次；查询首载、预加载、工作线程和饱和回退等路径重读 70，后续监听器失败同时回滚写入和可靠登记。能力事实导出和影响核查覆盖六个面，Flow 不被用来推断事务。 复用 QueryIsolationJpaTest，修改实验工厂以重复返回同一对象。修复前回调计数 2。修复后 18 项通过。 在 32f11311 增加重载后不触发 onCreate 的独立断言，实跑 18/18 无跳过。
- 影响传播 · analyze.ps1 -Base origin/master -FactsFile build/keel/capability-contract-facts.json: passed — Runtime 用提交后重读；Generator 用真实消费及失败恢复；Analyzer 用计划、图及反例；AgentFacts 用陈旧、失败与缺证据场景；公开文档和 Skill 对照现行产物、脚手架与路由。六面均直接命中，无额外未核查传递项。
- 集成根 ./gradlew.bat check --max-workers=2 --console plain --continue；另在 buildSrc 运行 ../gradlew.bat test: passed — 10 个子候选均为 32f11311 祖先。完整 Gradle check 通过，42 个模块的 238 份 JUnit 报告共 1602 项，0 失败、0 错误、0 跳过；buildSrc 测试、能力导出/契约、运行时事实、开发与下游技能、PR 工作流、影响核查及 git diff --check 均通过。 check 8m43s；Kotlin daemon 出现增量缓存重复注册，Gradle 自动改用不依赖该守护进程的编译路径完成编译及测试。buildSrc 独立运行通过且其后无改动。
- 治理与差异：能力导出、validate-capability-contract、validate-current-runtime-facts、validate-keel-skills、test-development、test-capability-contract、test-pr-workflow、git diff --check origin/master HEAD: passed — 在最终集成根 32f11311 和 01f8adf7 主线之间验证：7 条路由、479 条生产路径、59 组闭包与 167 条边；守卫实际拒绝漏项和多余项。全部脚本成功，工作树干净。
- 已知限制: 证据为本地 Windows 集成候选与独立测试消费工程；非正式发布、远程主线合入或真实支付工程采用。#27 交付后验证，#19、#103 仍为研究。
- 已知限制: 持久化实测显式 JSON 与 H2；不推断任意副作用、跨数据源快照或跨目录断电原子性。读模型退役配置明确失败；无归属、手改或已跟踪文件须人工移出或确认归属，不再按目录直接清除。
- 已知限制: 审计更正：value-binding 子验收中的 A9、A10 两条理由文字顺序互换，原测试与验收 ID 关联正确；父级按 ID 逐项纠正，不改历史回执。

## 阻塞项

_无。_

## 风险与跳过的工作

- 证据为本地 Windows 集成候选与独立测试消费工程；非正式发布、远程主线合入或真实支付工程采用。#27 交付后验证，#19、#103 仍为研究。
- 持久化实测显式 JSON 与 H2；不推断任意副作用、跨数据源快照或跨目录断电原子性。读模型退役配置明确失败；无归属、手改或已跟踪文件须人工移出或确认归属，不再按目录直接清除。
- 审计更正：value-binding 子验收中的 A9、A10 两条理由文字顺序互换，原测试与验收 ID 关联正确；父级按 ID 逐项纠正，不改历史回执。

## 之前的迭代

| 目标周期 | 迭代 | 尝试 | 结果 | 未解决项 | 摘要 | 完成时间 |
| ---: | ---: | ---: | --- | --- | --- | --- |
| 1 | 1 | 1 | pass | — | 本地集成候选 32f11311 的 10 个子任务与 19 个验收项通过。完整 Gradle check 和仓库验证通过；交付主线、Issue 核对及真实业务采用另计。 | 2026-12-15T16:35:38.934Z |



## 结论

本地集成候选 32f11311 的 10 个子任务与 19 个验收项通过。完整 Gradle check 和仓库验证通过；交付主线、Issue 核对及真实业务采用另计。
