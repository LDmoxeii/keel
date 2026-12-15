# Generation Tasks

<!-- CAPABILITY_CONTRACT:PUBLIC_TASKS -->
public pipeline plugin id 是 `io.github.ldmoxeii.keel.pipeline`。公开 Gradle tasks 包括：

- `keelAgentSnapshot`
- `keelPlan`
- `keelGenerate`
- `keelGenerateSources`
- `keelUpdate`
- `keelAccept`
- `keelAnalysisPlan`
- `keelAnalysisGenerate`
<!-- /CAPABILITY_CONTRACT:PUBLIC_TASKS -->

本页只解释任务职责和边界，不要求读者在阅读文档时运行它们。实际项目中应先阅读 plan evidence，再决定是否 generation。

## Public Task Sequence

只读项目检查入口是：

```text
keelAgentSnapshot -> manifest.json -> task-specific sections
```

source generation 的概念顺序是：

```text
keelPlan -> keelGenerate
```

build-owned generated source 与 resource 的入口是：

```text
keelGenerateSources
```

再生成与合并的入口是：

```text
keelUpdate -> 解决冲突 -> keelAccept
```

analysis evidence 的概念顺序是：

```text
keelAnalysisPlan -> keelAnalysisGenerate
```

这些序列服务于不同输出面。不要把 analysis tasks 当成 ordinary source generation，也不要把 `keelGenerateSources` 的输出当成 checked-in handwritten area。

## keelAgentSnapshot

`keelAgentSnapshot` 写出 `build/keel/agent/` 下的 versioned JSON snapshot。一次执行生成 manifest、project、capabilities、inputs、ownership、runtime、analysis 和 diagnostics 分区；读取方先读小型 manifest，再按任务选择详情。

该任务只观察 Gradle 已解析配置、本地项目输入和既有机器证据，不依赖 plan/generate/analysis/compile tasks，也不连接数据库等 live source。配置无效但 task 已启动时，它尽量留下 invalid snapshot 和 diagnostics，再以非零退出。

## keelPlan

`keelPlan` 使用 source generation config。它读取模型切片、enum manifest、value-object manifest、Gradle extension 和 generator configuration，写出本地 `build/keel/plan.json`。

`plan.json` 是 generation 前的 ownership evidence。它说明 planned output 的 `generatorId`、`templateId`、`outputKind`、`resolvedOutputRoot`、`conflictPolicy` 和 output path。它不是 business decision source，也不是已提交源码事实。

## keelGenerate

`keelGenerate` materialize source generation plan。它首次写 checked-in skeletons，并按 plan 处理其他 source-generation artifacts；已有 checked-in file 一律 SKIP，后续模型变化走 `keelUpdate`。

常见 checked-in skeleton root 是：

```text
<module>/src/main/kotlin
```

这些 skeleton 可以成为长期维护的入口，例如 Command、Query、Capability、Endpoint contract、Endpoint handler、Subscriber、Repository adapter、Factory、Creation、Domain Event、Integration Event contract、Value Object 或 enum。首次落地使用 `SKIP` 保护既有文件；此后的模板与模型变化由 `keelUpdate` 的三方合并同步。

生成后仍要在 intended handwritten slot 中写业务实现。不要把“文件生成了”解释成“业务完成了”。

## keelGenerateSources

`keelGenerateSources` 输出 `GENERATED_SOURCE` 与 `GENERATED_RESOURCE`。每个 target module 的受管 roots 是：

```text
<module>/build/generated/keel/main/kotlin
<module>/build/generated/keel/main/resources
```

该任务会把 Kotlin root 注册进 Kotlin `main` source set，把 resource root 注册进 `main` resources，并建立 `compileKotlin` / `processResources` 对生成任务的依赖。运行 source generation 时，Keel 会先清理受控 roots，再按当前计划重建；删除输入中的 persistence projection、Endpoint RPC selection 或其他 generated artifact 后，旧 source/resource 会随完整重建消失。这些 roots 由 build 拥有，常见 `conflictPolicy` 是 `OVERWRITE`。作者不应把它们作为长期手写业务逻辑或 metadata 位置，也不应把 generated snapshot 当成设计输入。

如果需要修改业务行为或装配 metadata，应回到 checked-in skeleton 的 handwritten slot、domain/application implementation、模型切片 或 generator configuration，而不是手改 build-owned output。

## keelUpdate

`keelUpdate` 是再生成入口。它和 CLI `keel update` 允许配置、模型和 codegen 尚未提交。`keel.lock/v2` 用生成器坐标与版本、配置原始字节、规范模型、codegen 文件、插件内容及[扩展声明的本地文件](../reference/gradle-plugin.md#扩展使用本地文件)计算生成指纹；记录模型 add-on 的扩展与贡献 ID、受管源码的最终哈希和抑制路径，不记录提交号。跨 CLI 和 Gradle 使用时，`--plugin` 应提供与 `keelPipeline` 解析结果相同的全部 JAR（包括传递依赖）；JAR 所在目录和参数顺序不影响指纹。将锁、输入和代码一起提交，Keel 不修改 Git 索引。

三方合并优先使用 `build/keel/regeneration/pending/` 中校验通过的纯生成快照。快照不可用时，只有工作区输入指纹与锁相符才能自重放；否则使用当前 HEAD 中的锁和匹配输入重放，需提供精确的生成器和插件。无法验证时报 `BASELINE_UNAVAILABLE`，恢复匹配的锁和输入后重试。只有工作区和 HEAD 都没有锁时才首次接纳，保留已有文件。按所有权处理：

- `SHARED`：Base、磁盘现状、当前渲染结果三方合并；手写逻辑保留，真实冲突以 `<<<<<<<` 标记写回文件。
- `ANNOTATED`：Endpoint、Query、Capability 的消息声明只允许添加注解和安全导入，不能修改载荷或操作身份。
- `OWNED`：生成器可更新，未预期的手改报 `OWNED_FILE_DRIFT`，不覆盖、不合并。

对 `SHARED` Kotlin 源码及允许增强的 `ANNOTATED` 消息，若手写和生成两侧都只新增普通显式导入，且没有不同包的同名导入，Keel 会把可识别的导入块合并、去重并稳定排序。删除或替换导入、别名、星号及无法无损处理的注释仍走文本三方合并。正文冲突不会被导入合并掩盖，工作区的 CRLF 换行会保留。

模型扩展的规范化内容参与 `model.digest`。文件位置只用于诊断，等价拆分、改名或调换切片不改变身份。仅声明模型贡献时，v2 的 `extensions` 才写入可选 `modelAddons`，按 `extension`、`contribution` 排序且不重复。有效扩展身份为原 `extensions.digest` 与这些 ID 对按长度分帧后的 SHA-256；未声明时直接使用原摘要。CLI、Gradle 和 evidence 使用同一个 `generation.fingerprint`，其余四项仍是生成器坐标、版本、配置摘要、模型摘要。只读规划会报告未安装的贡献；若当前声明或锁中记录的模型贡献未加载，update 和 accept 会拒绝写入。移除制品时，先保持贡献已安装，删除相应声明并执行 update；手改过的源码仍按受管删除规则保留。

出现冲突块或所有权漂移时，任务以冲突状态退出，`keel.lock` 不推进。CLI `keel update --dry-run` 只报告计划，不写源码、锁或快照。文本冲突会保留本轮纯生成快照；人工解决后可继续 update 或 accept。

## keelAccept

`keelAccept` 是冲突解决后的显式确认。它重新渲染当前模型，确认产物中不再有冲突标记、`ANNOTATED` 增强未改变契约结构且 `OWNED` 文件与 lock 一致，然后把 `keel.lock` 推进到已渲染的生成指纹与最终源码哈希。存在未解决冲突，或输入指纹既不匹配有效快照也不匹配可重放的 HEAD 时拒绝推进。输入已变时先执行 update。

## Checked-In Source Vs Generated Outputs

`CHECKED_IN_SOURCE` 和 `GENERATED_SOURCE` 的区别是 ownership，不只是路径差异。

`CHECKED_IN_SOURCE`：

- 通常位于 `<module>/src/main/kotlin`。
- 可以作为稳定 skeleton 或 type source 提交。
- 首次 materialization 后由项目按普通提交源码维护。
- 首次落地固定 `SKIP` 保护已有文件；再生成走 `keelUpdate` 的三方合并。

`GENERATED_SOURCE`：

- 位于 `<module>/build/generated/keel/main/kotlin`。
- build 负责维护。
- 可以被再次生成覆盖。
- 不作为长期手写业务区。

`GENERATED_RESOURCE`：

- 位于 `<module>/build/generated/keel/main/resources`。
- build 负责维护并注册进 `main` resources。
- 可以被再次生成覆盖。
- 适合自动装配 metadata 等技术资源，不作为长期手写资源区。

`OUTPUT_ARTIFACT` 表示非源码 artifact output kind；具体使用情况仍以 `plan.json` 为准。

## Analysis Task Boundary

`keelAnalysisPlan` 和 `keelAnalysisGenerate` 不属于 ordinary source generation。它们使用 `analysis.inputDirs`、source id `ir-analysis`，并 route 到 generator id `flow`。

analysis tasks 读取 compiler analysis output root：

```text
build/cap4k-code-analysis
```

Flow 读取 `nodes.json` 和 `rels.json`；其他 compiler analysis files 可同时存在。Analysis output 用于观察现有代码结构，帮助 verification 检查真实入口、Command 与 Domain/Integration Event 之间的 causal flow；analysis outputs 不生成 source skeleton。

analysis evidence 详见 [Analysis Evidence](analysis-evidence.md) 和 [Analysis Outputs](../reference/analysis-outputs.md)。

## Review Discipline

使用 generation tasks 前后的审查重点是：

- 先读 plan，再 materialize output。
- 先区分 checked-in skeleton、build-owned generated source 与 generated resource，再决定在哪里写业务逻辑或装配 metadata。
- 确认首次落地固定 `SKIP`，并对再生成的 `SHARED` 合并结果、`ANNOTATED` 的受限增强与 build-owned output 的 `conflictPolicy` 分别审查。
- 先理解 analysis tasks 的观察边界，再把 flow evidence 用于 verification。

public docs 把任务名解释成 authoring loop 中的证据和 ownership 节点，而不是把它们当作线性命令清单。
