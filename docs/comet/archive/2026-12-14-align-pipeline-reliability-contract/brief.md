# 目标

把“生成结果能否信任”作为 Pipeline 的验收依据。阶段数量不能证明安全；固定执行顺序和既有扩展边界仍然有效。仅确认目标，不宣告实现。产品负责人已确认方向；本轮与业务代码交付分开。

# 范围

## 目录结构

### 新建

- `specs/pipeline-reliability/spec.md`：跨 CLI、Gradle、计划与 Agent 证据的行为目标。归档后由 Comet 纳入正式规格。
- 本简报保留决策依据，GitHub 跟踪实施进度。测试证据看对应实现，不从规格反推现状。

## 决策依据与可复现实验

基线 [a422fda3](https://github.com/LDmoxeii/keel/commit/a422fda3571cd1befccb9113955cbce14e5dd47f)，Windows、JDK 17、Gradle 9.6.1。以下为治理前在独立副本中观察到的行为，不是修复通过记录。扩展为合成 SPI v1 实例，不代表已验证 only-engine 或支付项目。

- [#207](https://github.com/LDmoxeii/keel/issues/207)：以 keel new 多模块工程和 first-web-jpa/catalog.model.yaml 为底，扩展在 plan 读取项目 local.txt，渲染 domain/build/generated/keel/main/kotlin/alpha.kt。生成计划和源码后只改 One → Two。keelGenerateSources 仍 UP-TO-DATE，源码仍 class One，keelAgentSnapshot 的 ownership 为 fresh。强制重跑得到 class Two，重建计划后 localInputIdentity 仍为 6bd012b52277…；仅改模型注释则旧计划为 stale。先解决本地文件，不在本轮设计实时外部数据协议。
- [#205](https://github.com/LDmoxeii/keel/issues/205)：分别加载 alpha、beta 扩展及反序，独立目标的计划顺序随之改变。再让不同模板以 OVERWRITE 声明同一 build/generated/Shared.kt，keel render 在两个空目录均退出 0，末项分别胜出（Beta / Alpha）；已提交输入的工程上 update --dry-run 拒绝并退出 3。排序不能代替归属检查。
- [#203](https://github.com/LDmoxeii/keel/issues/203)：generator/examples/parity 启用 codegen/templates 覆盖。在 design/command.kt.peb 输入无敏感标记和错误语法 {% if %}，ParserException 回显原文，缺产物定位。改为 class {{ noSuchClassName }} 则退出 0，只写 class。区分明确必填值与可选变量；未单独构造第二遍故障。
- [#204](https://github.com/LDmoxeii/keel/issues/204)：parity 正常 render 四项；普通文件占用 build/keel/views 时退出 1，已写三个 Kotlin 文件。移开阻挡、相同输入重试与干净结果一致。另一组以目录占用 schema.sql，失败后把 orderId 改成 referenceNumber，重试受保护的旧源码仍保留 orderId。不能用覆盖手写源码解决。多模块实验移走扩展清单并改模型触发实际执行，规划失败前旧受管 alpha.kt 已被清理，恢复输入可重建；未观察到手写源码被删。
- [#202](https://github.com/LDmoxeii/keel/issues/202)：SchemaArtifactPlanner、DesignModuleRootResolver、ValueObjectArtifactPlanner 各有模块根校验，缺角色异常类型不同。只认定重复维护点，未证实业务回归；不预设统一规划框架。

## 责任边界

[#200](https://github.com/LDmoxeii/keel/issues/200) 统筹上述五项，待必要交付在同一主线完成并组合验证后再结案。建议顺序 #207、#205、#203、#204、#202，不是强制串行依赖。

- [#201](https://github.com/LDmoxeii/keel/issues/201)：重复声明 SubmitOrder 已可报告两个切片和字段路径。不能证明所有装配错误均可定位，但无需先承诺独立 Normalize / Enrich 阶段。可复现的定位缺口另议。
- [#213](https://github.com/LDmoxeii/keel/issues/213)：全局 overwrite 下重复 render 仍保留受保护源码的手工注释。#205 核对计划与证据中的有效归属和冲突，#204 核对实际写入及恢复。内部白名单和参数简化不独立立项。

# 非目标

不改现有实现、测试、历史归档、公开文档或 AgentFacts。不发布新 API，不裁定新的扩展输入协议，不要求文件系统级全局事务，不创建五个实现型 Change。当前不包含业务消费工程验证。

# 验收示例

- A1 正式目标区分有效输入、确定性与归属、失败诊断、写入恢复四项保证；明示不以六阶段物理拆分验收，不改变现有执行顺序和 SPI 权限。
- A2 简报记录 a422fda3 的触发步骤、对照和证据局限，区分实测、设计决定与尚未验证的下游行为；不得把目标写成现有支持。
- A3 八条议题的职责、历史去向和组合验收有可核对的对应关系；#201、#213 按不计划独立实施处理，不能计作能力交付。
- A4 只交付规格、决策记录和治理证据；不改生产、测试、公开支持范围，不创建实现 Change。归档后复核目标规格和现有合同无冲突。
