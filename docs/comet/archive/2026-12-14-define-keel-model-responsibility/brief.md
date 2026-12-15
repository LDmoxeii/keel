# 目标

人和 AI 用 Model 确认需持续掌控的领域及应用结构，而不是为生成器登记所有源码。以 #209 澄清值语义和工程角色，记录已经确认的设计取舍。只交付决定，不交付后续能力。

# 范围

## 目录结构

### 新建

- `specs/keel-model-responsibility/spec.md`：独立结构意图、信息归属、分操作完备性与演进原则。

### 修改

- `specs/semantic-value-types/delta.yaml`：澄清原“可供多个构件复用”的含义和领域资格，保留原有结构解析及投影合同。
- Build 时对齐 `docs/keel/keel-product-family-positioning.md` 的产品定位、第 5 节与模型消费者；核对 `docs/keel/keel-model-design.md`。D-036 的完整装配不等于枚举所有源码；D-063 不因此恢复多套业务输入。保留历史决定。
- 在 `docs/public/reference/value-object-manifest.md` 区分概念与当前可用入口。核对 `skill/keel-authoring/references/tactical-carriers.md`，仅纠正会导致错误选择的指引。不把未实现的局部声明、类型绑定或映射写成用法。

## 事实与决策

基线 [997ec8bf](https://github.com/LDmoxeii/keel/commit/997ec8bfecc09d6cd3d045540b2ebba9301afd43)。独立快照用 keel new 创建账单项目，使用默认多模块配置。完整输入见各议题。以下是历史复现，不是本次修复。

- [#209](https://github.com/LDmoxeii/keel/issues/209)：现有契约已允许不持久化，ValueObjectArtifactPlannerTest 区分纯类型与 JSON 投影。问题是资格与工程角色不能混同。
- [#247](https://github.com/LDmoxeii/keel/issues/247)：Bill.total 引用 Money 通过模型识别，到持久化装配报告缺少投影；仅用旧清单不能解析，双写也未解决。技术实现应有明确的映射依据，不能强制回填 JSON。
- [#248](https://github.com/LDmoxeii/keel/issues/248)：当前 ModelTypeProjection 使用共享包。试验中的聚合内 types、类型 owner 及 persistence 都被 Schema 拒绝，示例不是已接受的语法。局部与共享是作用域选择，原生绑定需独立评估。
- [#249](https://github.com/LDmoxeii/keel/issues/249)：对照组以 long 代替 Bill.total 的类型，独立 Money.amount 为 decimal(18,2)。render 返回 0，Kotlin 编译器拒绝 Big_decimal。此缺陷独立于值对象的资格和持久化设计。

## 决策边界

类型是否有价值语义、是否需要人审查、是否由 Keel 维护是不同问题。即使移除生成器，模型也可保留可对照的设计意图。日常技术选择可由 AI 依据约定实现并验证，影响业务语义、关键代价及不可逆迁移的决定由人负责。允许存量工程单独维护映射，不指定物理文件形式。

# 非目标

不修改生产代码、测试、配置格式、既有归档及 AgentFacts。不实现 #247–249，不为其创建执行 Change；不增加 ORM DSL、引入通用持久化框架、强制任一映射或承诺生成器可选化。不更改当前生成失败语义，不以 AI 补全为由允许伪成功。

# 验收示例

- A1 PRD 与 Model 目标规格明确受控边界、按操作判断完备性、单一事实来源与独立核验；保留持续再生成的一等能力，未来替代仅为展望。
- A2 以 Bill.total、Money、RefundDecision 对照定义、原生引用、推导、局部实现；分开领域语义、作用域与技术映射，不放宽当前执行入口，不引入成熟度状态机。
- A3 #209 在 semantic-value-types 正式目标、对外说明及必要的技能指引中一致区分领域值对象、结构 IR、消息和可选持久化；无复用次数门槛，既有类型可复用性与无隐式 JSON 约束不变。
- A4 对照 997ec8bf 证据与 #247、#248、#249 的实际范围，分清现状与目标。规格归档、审查差异及链接，不改生产、测试、Schema、AgentFacts 或既有归档，不把跟踪项当作已修复。
