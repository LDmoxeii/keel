# 归档材料来源

- Parent Run: complete-keel-engineering-foundation
- Archive Action: complete-keel-engineering-foundation:25
- Contract: complete-keel-engineering-foundation:1
- Candidate: ad0cadfb9dc78722c065d8e652d4c371b58ffa3c
- Verifier: 01a27241-6cf4-7d23-a88a-2fe3d011a68e
- Integration Action: complete-keel-engineering-foundation:24

- brief.md
- specs/endpoint-contract/spec.md
- specs/keel-model-responsibility/spec.md
- specs/pipeline-causal-flow-contract/spec.md
- specs/read-model-addon/spec.md
- specs/single-mainline-publishing/spec.md

## Parent 原始简报

# 目标

把已经确定的 Keel 工程基础能力在同一版本上交付。一次需求变化后，开发者应能判断：输入是否生效、生成与手写代码能否安全共存、业务状态是否真正提交、出了问题能否定位和恢复。模型、生成、执行和核验要能用同一份工程互相印证。

原始请求是用一个 Supervisor Change 完成本轮工作，不是把两个 P0 单独发出去。选择 A：多会话。起点为 [01f8adf7](https://github.com/LDmoxeii/keel/commit/01f8adf7f10ee328c951bd53b5298ba6608f0433)，包括 [#246](https://github.com/LDmoxeii/keel/pull/246)、[#250](https://github.com/LDmoxeii/keel/pull/250)、[#251](https://github.com/LDmoxeii/keel/pull/251) 的已接受目标；既有决策合入不等于实现完成。

# 范围

## 目录结构

### 新建

- 本变更的 `children.yaml`：唯一调度依赖与子验收归属，父级保留 A16–A19。验收正文在下文；Comet 维护运行状态及后续验证报告。
- 本变更的 `specs/read-model-addon/spec.md`：独立读模型的选择、归属及停用语义。实现期在相关模块测试源集和独立消费夹具补充回归。

### 修改

- 本变更的 `specs/` 中另有四份基于已接受版本的完整目标：`keel-model-responsibility`（作用域与显式技术映射）、`endpoint-contract`（本地生成和独立消费）、`pipeline-causal-flow-contract`（现行图产物）、`single-mainline-publishing`（工程初始化入口）。归档前不直接覆盖正式规格或重写历史档案。
- C1/C5：`generator/` 的扩展发现、规划、渲染，`tooling/` 的 Gradle 与 CLI 写入，`regeneration/` 的锁与基线边界，`generator/keel-generator-agent/` 的新鲜度证据。
- C2/C6：`model/`、`generator/source/`、`generator/plan/`、相应模板、映射及核验调用方。C2 处理标量类型，不接管 C6 的作用域或存储策略。
- C3/C4：`runtime/keel-runtime-core/`、`runtime/keel-runtime-domain-repo-jpa/`、`runtime/starters/` 的作用域、身份接纳、回调及真实持久化测试。分别负责查询上下文和新建登记；若同改 UoW，集成时复查彼此的状态清理与异常路径。
- C7/C8：生成规划、模块根与角色、Gradle 接线及外置消费样例。C7 管理通用模块与依赖证据，C8 通过公开扩展使用它们；若同时触及同一接线点，错开修改或在后集成的一方复核。
- C9/C10：`docs/keel/keel-diagram-design.md`、`docs/public/`、`README.md`、`README.en.md`、下游操作技能及示例。C9 主责图示契约，C10 复查实际使用入口。各能力变更由对应子任务同步自己的测试和受影响投影，不将所有说明延迟到 C10。

### 移除与明确不建

移出内置 AggregateProjection 专用注册、选项判断、模板和无条件依赖，只处置能证明归属的派生产物。保留通用扩展能力、手写源码和历史基线重放。不要另建行为注册中心、迁移兼容层、第二份待办台账或手写事实目录。

## 来源覆盖与拆分

2026-12-15 逐条读取下列议题的当前范围、验收、约束和跟踪项。旧正文只保留来历，不把已取代的要求重新纳入。本表按本次交付单元列明有效来源；约束随对应验收项一并检查。C1–C10 是子任务简称，实际调度名及依赖以 `children.yaml` 为准。

| 来源条目与位置 | 读取状态 | 需要保留的内容 | 规格位置 | 验收 ID | 覆盖状态 | 理由或替代关系 |
| --- | --- | --- | --- | --- | --- | --- |
| C1 `input-ownership` · [#207](https://github.com/LDmoxeii/keel/issues/207)、[#205](https://github.com/LDmoxeii/keel/issues/205) | complete | 扩展输入和归属 | pipeline-reliability：有效输入、唯一归属；扩展 SPI | A1、A2 | covered | 先统一输入和归属，供 C5 使用 |
| C2 `value-decimal` · [#249](https://github.com/LDmoxeii/keel/issues/249) | complete | 值对象数值类型 | keel-model-responsibility：聚合字段引用值对象 | A3 | covered | 独立于 ORM 验证类型 |
| C3 `query-isolation` · [#221](https://github.com/LDmoxeii/keel/issues/221) | complete | 查询与写入 | keel-runtime-responsibilities：查询组合；application-execution-uow-stabilization | A4、A5 | covered | Q1–Q5、U6、X1；不恢复 U1–U5；X2 看 C9，X3 后置 |
| C4 `root-admission` · [#252](https://github.com/LDmoxeii/keel/issues/252) | complete | 首次接纳 | keel-runtime-responsibilities：首次接纳；身份策略 | A6 | covered | 单独处理重复回调，不扩大成工厂重写 |
| C5 `render-recovery` · [#203](https://github.com/LDmoxeii/keel/issues/203)、[#204](https://github.com/LDmoxeii/keel/issues/204) | complete | 诊断和写入恢复 | pipeline-reliability：失败诊断、恢复；keel-regeneration-baseline | A7、A8 | covered | 复用 C1 产物归属和冲突结论 |
| C6 `value-binding` · [#248](https://github.com/LDmoxeii/keel/issues/248)、[#247](https://github.com/LDmoxeii/keel/issues/247) | complete | 作用域与存储绑定 | keel-model-responsibility、semantic-value-types | A9、A10 | covered | 在 C2 可编译金额上验证两类职责 |
| C7 `module-boundaries` · [#202](https://github.com/LDmoxeii/keel/issues/202)、[#210](https://github.com/LDmoxeii/keel/issues/210) | complete | 模块根及独立消费 | endpoint-contract：模块角色；pipeline-reliability | A11、A12 | covered | 基于 C5、C6 更新后的规划器收敛规则 |
| C8 `read-model-addon` · [#206](https://github.com/LDmoxeii/keel/issues/206) | complete | 读模型扩展 | read-model-addon、产物扩展 SPI | A13 | covered | 复用 C5 的停用和失败保护 |
| C9 `flow-contract` · [#42](https://github.com/LDmoxeii/keel/issues/42) | complete | 静态因果链 | pipeline-causal-flow-contract：投影、产物、验证 | A14 | covered | 当前行为与旧规格冲突，不恢复旧渲染器 |
| C10 `usage-guides` · [#99](https://github.com/LDmoxeii/keel/issues/99) | complete | 公开使用入口 | single-mainline-publishing、project-scaffolding | A15 | covered | 基于 C7–C9 实际可用入口作最后校正 |
| [#200](https://github.com/LDmoxeii/keel/issues/200) 组合验收 | complete | PIPE-IN、5、3、4、2 → PIPE-6 | pipeline-reliability：组合验证 | A16 | covered | 五个子项在同一版本上证明，不重复建第 11 个子任务 |
| 父级整体交付 | complete | 同一工程、实际执行、真实证据 | 本简报及上述目标 | A17–A19 | covered | 子任务各自通过不能代替整体验收 |
| [#27](https://github.com/LDmoxeii/keel/issues/27)、[#19](https://github.com/LDmoxeii/keel/issues/19)、[#103](https://github.com/LDmoxeii/keel/issues/103) | complete | 真实消费和技术选型 | — | — | non-goal | 交付后实践或长期研究 |
| 旧的局部 UoW 入口、六阶段目标、可视化愿望清单、教材式重写 | complete | 历史提议 | — | — | superseded | 当前议题、决策规格及下列非目标取代旧清单 |

## 决策与集成

1. **一次确认，依赖调度。** 父任务维护目标和跨任务验收；按已选多会话方式派发，当前项目最多同时两个子任务。优先选择 C1 与 C2，空出位置后从实际就绪项选择，优先处理正确性问题。调度只使用 Comet 返回的独立工作树和任务包，串行接收并集成。文档与明确的类型修复从低推理强度开始，跨模块依赖、事务和恢复按风险提高，不无差别继承主线程设置。
2. **技术选择服务于最小可验证路径。** 金额用 BigDecimal，首条持久化路径复用显式 JSON 映射与已有转换器；不把映射写回领域定义，也不要求手写类型改归生成器。模块混用在普通生成时诊断，真正要求独立交付时才按依赖证据严格判定。无产物不增设模块门槛。完整目标在本次规格内，不预定新的 CLI 命令或框架。
3. **执行正确性不靠禁掉合法路径。** 对照 [七组查询与首次接纳实验](../../archive/2026-12-15-define-keel-runtime-responsibilities/brief.md#L44)。受支持路径的查询误写需要可发现的拒绝或隔离诊断，不得夹带提交，也不以无声丢失合法修改为修复。不承诺辨识任意 Kotlin 副作用或跨数据源的一致快照。
4. **先复现、后修复、再组合。** [生成实验](../../archive/2026-12-14-align-pipeline-reliability-contract/brief.md#L14) 和现有议题是复现入口，不能代替本次结果。每个子任务提交真实的正反例、受影响消费方检查和剩余限制；未运行、跳过或仍失败不能记为成功。需要调整已确认产品结果时，集中说明差异；一般实现细节由执行者处理。
5. **一次交付不等于一次性结案。** 逻辑依赖由 Comet 维护，不改变 GitHub 的原有父子关系。全量验证覆盖同一集成提交。先由父级完成候选验证和归档；在已授权的 Git 交付中通过仓库 PR 入口进入 master。主线核对和 Issue 结案在合入后，不能要求未合并的候选先取得合并凭据。逐项回填对应证据，#200 还须在同一主线核实必需子项与组合结果，不用自动关闭关键字代替该审计。

## 现有依据

沿用 [可靠性](../../specs/pipeline-reliability/spec.md)、[再生成基线](../../specs/keel-regeneration-baseline/spec.md)、[源码归属](../../specs/keel-domain-source-ownership/spec.md)、[值语义](../../specs/semantic-value-types/spec.md)、[扩展与身份](../../specs/managed-field-policy-and-pipeline-extension/spec.md)、[运行时职责](../../specs/keel-runtime-responsibilities/spec.md)、[执行与稳定化](../../specs/application-execution-uow-stabilization/spec.md)、[工程初始化](../../specs/project-scaffolding/spec.md)。新增或修订的目标由此 Change 的完整规格说明。验收侧使用真实生产事实和测试，不用旧规格、网页或待办标题反推支持范围。

# 非目标

不迁移支付工程或 only-engine，不做正式发布或消费端冷启动认证。不替换 Hibernate、不引入 Spring Modulith、公共局部 UoW、强制单根命令策略、通用查询框架或新可视化平台。不顺带取消工厂、Payload、受控集合或整套变更分类。不恢复旧 DSL、独立官方模板、Mermaid 或 Drawing Board。不要求跨目录全局事务；不删除用户工作区内容，不用恢复操作覆盖手写源码。

# 验收示例

## 子任务

- **A1** 扩展本地输入：用真实消费夹具仅修改、移除和恢复已声明文件，核对 Gradle 任务、CLI 计划身份、旧计划与 Agent 新鲜度。变化不能误报最新，缺少必需输入须指出扩展和文件，未变输入保留增量收益。发现及只读检查不执行规划或访问在线服务。
- **A2** 确定性与唯一归属：用真实 ServiceLoader 对调扩展与贡献顺序，等价输入的有效计划、诊断及渲染不变。不同声明者命中同一规范化输出路径时，即使采用 OVERWRITE 也要在写盘前报告路径及双方身份；计划、执行、Agent 结论一致。保留已有显式顺序、SPI 版本、命名空间及重复 ID 检查。
- **A3** 模型值对象的 decimal 生成可编译的 java.math.BigDecimal，覆盖必填、可空、短名冲突与安全导入。用独立于聚合持久化的 Money 样例实际编译 Kotlin；不以 render 退出 0 为证，也不把类型修复留给模板。
- **A4** 合法写入：在真实 JPA 事务中重放事件处理器先读后写，分别覆盖不查询、命令预加载、Query 首载、异步工作线程和饱和回退。嵌套命令预占 70 且外层成功后，新 UoW 重读为 70，另一行也存在。核对实例状态、读取可见性、异常与最终提交，不因调度、首次加载顺序或默认只读标志改变结论。
- **A5** 查询边界：独立、同步嵌套及外层预加载后误调变更行为须可诊断，不能夹带提交或仅靠静默丢弃冒充正确；直接 Command 调 Query 仍拒绝，处理器合法查询仍可用。覆盖失败传播、外层回滚、作用域清理、单根及多根命令、事件稳定化与可靠登记；不引入公共 UoW 或跨线程共享 Session。
- **A6** 首次接纳：自定义工厂在一个写 UoW 内两次返回同一新根，验证身份分配、有效 onCreate、实际入库各一次。对照不同新根、同 ID 不同实例、可选回调、异常回滚、取消新建和重新加载，不用按 ID 全局去重，不把工厂调用当成业务出生。
- **A7** 模板诊断：在内置及扩展模板的解析、导入收集和最终求值环节构造失败，定位到可得的操作、来源、模板、模块角色、产物及原因，不回显模板正文、敏感值或无关绝对路径。明确必填值缺失不得静默生成残缺源码；可选缺省与 use(FQN) 仍正常。
- **A8** 可恢复写入：规划、渲染或边界检查失败不先清除上轮有效结果。注入中途写盘失败，核对产物、清单、锁和诊断；同输入恢复重试等价于正常执行，变更输入或手写代码后不把半成品当基线。保留显式合并冲突、路径保护及手写内容，失败不误推进锁。
- **A9** 类型作用域：两个聚合分别拥有同名 Money，显式共享单一定义，已有手写或库类型可按确定身份引用且不被接管。验证装配和生成换序确定、歧义、越域和重复定义定位；计划、实际输出与证据一致。
- **A10** 聚合值对象：保持 Bill.total 为 Money，显式选择独立的 JSON 持久化映射，单一领域定义贯通生成、编译、JPA 存取、DDL 视图与再生成。无映射时纯值对象仍可用；需要存储时准确指出缺少映射的使用位置，不能默认 JSON、退化为标量或覆盖手写行为。
- **A11** 模块根：比较 SchemaArtifactPlanner、DesignModuleRootResolver、ValueObjectArtifactPlanner，收敛相同规则，保留必要差异。验证单模块空根、多模块合法路径、缺角色、绝对与越界路径；同语义诊断一致，合法产物路径、归属和编译结果不变。
- **A12** 契约边界：对照独立 contract、契约与实现混用、单模块、无契约产物、缺必要角色及反向依赖。普通生成和独立消费分开判断；核实 Gradle 依赖及独立消费端编译，不引入提供方实现，保留轻量 API。CLI、Gradle、Agent 对未验证项不得报通过。
- **A13** 独立读模型：移除核心对 AggregateProjection 的专用注册、模板、任务和依赖注入。用外置 Addon 通过公开接缝在 adapter 生成并编译读模型；核对未启用、启用、输入变化和停用时的依赖、计划、Agent 证据、旧产物处理及手写保护；不改变普通 Query、仓储和写聚合。
- **A14** Flow：以生产计划、实际文件与现有入口测试对齐现行规格、图设计和下游说明。核对 HTTP、RPC、定时、事件与纯查询反例，主图和明细 JSON、索引、Archify 候选配对、隐藏路径、循环及缺失证据。说明读取可见性和静态关系的局限，不恢复 Mermaid、Drawing Board 或自动跨服务拼接。
- **A15** 公开入口：校正中英文 README 及使用路径，验证 keel new、插件配置、可执行示例和产物位置。消除已退役的独立官方模板指引，保留生产仍使用的 cap4k 路径。区分源码演示、实际发布与未验证能力，不做教材重写。

## 父级集成

- **A16** 父级 PIPE-6：在同一集成提交以可执行消费夹具贯通 CLI、Gradle 和 Agent，依次变更输入、检查旧计划、换序、制造归属冲突、模板或写入故障、排障重试；比对文件、计划、诊断和锁，逐项映射 #200 的五个必需子项。
- **A17** 父级工程迭代：用已有业务源码的独立消费样例演进模型和金额类型，保留手写行为，验证增量合并、冲突处理、历史基线重放、编译、持久化重读、受管结构核验和可选读模型；不以消费示例取代真实支付验证。
- **A18** 父级执行与投影：在集成版本核对查询隔离与首次接纳的组合、同步事件失败回滚和可靠登记，按实际变更核查 Runtime、Generator、Analyzer、AgentFacts、公开文档和 Skill 的直接与传递影响。业务提交不能只由静态图或生成计划推断。
- **A19** 父级交付：全部十项子任务集成后，在最终候选执行完整 Gradle check、能力事实导出与校验、当前运行时、开发及下游技能、能力契约和 PR 工作流测试及 git diff --check。归档报告列出真实证据、失败与限制，区分已验证候选、合并和下游采用，不能用跳过、旧证据或分支完成替代整体验收。
