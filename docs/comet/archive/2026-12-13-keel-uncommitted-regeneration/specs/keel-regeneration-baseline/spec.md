# Keel 未提交输入下的增量再生成与基线契约

## 目的

Keel must allow an existing or new project to edit generation inputs and run incremental regeneration before committing those inputs. A normal iteration may keep model/configuration, lock, generated skeleton, and handwritten implementation changes in one working tree and one eventual user-created Git commit.

The system must retain deterministic three-way merge behavior and the rule that handwritten source is never silently overwritten. It must not require a model-only commit, store generated Base source in Git, or depend on a particular historical commit remaining reachable after squash/rebase.

## Requirement: worktree-flow 未提交输入的完整迭代

### 术语与状态

- **Committed baseline**：当前 `HEAD` tree 中的一份 `keel.lock/v2` 与该 lock 指纹所代表的配置、模型、generator、template/extension 输入。它是唯一持久生成基线。lock 不保存 commit SHA；当前 `HEAD` 只是可供重放的内容载体。
- **Pending generation snapshot**：当前本地工作区最近一次已渲染的、纯 `CHECKED_IN_SOURCE` 输出树及 manifest，位于 `build/keel/regeneration/pending/`。它只支持同一未提交迭代连续 update；属于可删除缓存，不是第二份持久锁，也不是 Git 文件。
- **Base**：本次三方合并的上一版纯生成树。按“基线选择”规则唯一确定。
- **Theirs**：本次当前未提交输入渲染出的纯生成树。
- **Ours**：工作区中的实际受管源码，可能包含用户手写逻辑、上一轮合并和人工冲突解决。
- **merged output hash**：v2 lock 中每个受管路径的最终落盘字节哈希；用于保留现有 drift/ownership 语义，不代替纯生成 Base。

任一时刻只选择一个 Base。不能把 lock、工作树和快照的任意内容混拼成多套 Base；快照必须能证明它属于当前 lock 所代表的迭代链。

## Requirement: stable-lock 确定性锁身份

### 必须写出的契约

```yaml
schema: keel.lock/v2
generator:
  coordinate: io.github.ldmoxeii:keel-generator
  version: <immutable generator version>
config:
  file: keel.yaml
  digest: sha256:<raw-byte-sha256>
model:
  digest: sha256:<canonical-model-sha256>
extensions:
  digest: sha256:<effective-extension-and-custom-template-set-sha256>
generation:
  fingerprint: sha256:<complete-input-fingerprint>
outputs:
  - path: <project-relative checked-in source path>
    merged: sha256:<final-on-disk-byte-sha256>
suppressed: []
```

字段语义：

- `generator.coordinate` 与 `generator.version` 继续标识内置 Keel 生成器；同一已发布版本必须不可变。缺少 lock 所需的 generator 版本时维持现有明确失败，不以当前版本冒充旧 Base。
- `config.digest` 对 `keel.yaml` 原始字节求 SHA-256；不得把绝对项目路径放入指纹。
- `model.digest` 对装配后的完整 `canonicalYaml()` 求 SHA-256，与切片拆分、文件顺序无关。
- `extensions.digest` 对所有影响本次渲染的项目 `codegen/` 文件及 pipeline extension/plugin 内容身份作确定性摘要。文件以项目相对路径和原始字节参与；路径按 `/` 归一化后排序。plugin 以字节内容 SHA-256 和可用的稳定 extension identity 参与；使用集合式排序，不包含本机路径。无自定义文件/extension 时仍写稳定的空集合摘要。
- `generation.fingerprint` 是对 `generator.coordinate/version`、`config.digest`、`model.digest`、`extensions.digest` 做带长度边界的确定性序列化后再求 SHA-256。不得用易受 YAML 映射顺序影响的临时文本拼接，也不得把 HEAD SHA、mtime、绝对路径、机器名或环境变量纳入 fingerprint。
- `model.commit` 从 v2 删除。`outputs` 和 `suppressed` 保持按相对路径排序；只包含 `CHECKED_IN_SOURCE`，不包括 build 目录产物。
- v2 严格校验 schema、必需字段、类型、路径安全、重复路径和未知键；无效锁返回既有配置错误，不当成无锁。

如果基线重放需要某个旧 pipeline extension/plugin，必须按 lock 的 identity/digest 解析到精确内容。找不到时提供预期 identity/digest 与可操作恢复说明并安全失败；绝不将当前不同字节的 jar 当成旧 extension。

## 输入脏状态与一次迭代

`keel update` 和 `keel accept` 不得因以下文件在 Git index 或 working tree 中有未提交改动而失败：

- 当前配置文件（默认 `keel.yaml`）；
- `model/`；
- `codegen/`；
- Keel 配置的 lock 文件（可能是上次成功 update 写出的未提交候选 lock）。

不能要求整个 Git worktree clean。Git 仅用于读取当前 `HEAD` 的已提交输入树、lock 基线；Keel 不 stage、commit、checkout、reset、stash、merge branch 或改变用户 Git 状态。

可接受的正常序列：

```text
HEAD: committed v2 lock + matching old inputs
  edit model/config/codegen without committing
  keel update                  -> merge, write lock-v2 candidate, refresh build snapshot
  edit model again without committing
  keel update                  -> use prior pure snapshot as Base, merge again
  write/fix handwritten code
  keel accept                  -> only if current input fingerprint is rendered and markers are gone
  user git commit              -> inputs + lock + generated outputs + handwritten code together
```

零冲突 update 会如当前合同那样把 v2 lock 更新到当前工作区输入和最终落盘输出；该 lock 在提交前可以是未提交文件。lock 的工作区更新不要求立即提交。冲突 update 必须原样保留 lock 字节。

## Requirement: pure-base 纯生成基线与安全恢复

每次 update 都先完整装载当前配置/模型/扩展并渲染当前 `Theirs`；输入解析、扩展加载或规划失败时不改用户源码、lock 或快照。随后按以下顺序确定唯一 Base：

1. **有效 pending 快照优先。** 若 manifest 完整、所有文件哈希匹配，并且它的父 lock fingerprint 或候选 generation fingerprint 与当前工作区 v2 lock 的迭代链相符，则以该快照文件树作为 Base。它代表最近一次实际生成的纯输出，即使本次输入随后又发生变化。它不含人工 merge 结果。
2. **从当前工作区 lock 自重放。** 若没有有效 pending 快照，但工作区存在合法 v2 lock 且其 `generation.fingerprint` 与当前装载的完整输入 fingerprint 相同，则按当前工作区输入与 lock 所指 generator/extension 重新渲染同一纯候选作为 Base。此路径只在 lock 与当前输入完全一致时有效；输入已有后续修改时不得把新的 Theirs 当 Base。
3. **否则重放 committed baseline。** 从当前 `HEAD` tree 读取已提交 lock 和 lock 所声明的输入文件，使用该 v2 lock 中记录的 generator/extension identity 重新渲染 Base。重新计算 fingerprint 必须与锁完全相等。该过程按 tree 内容定位，不要求 lock 中存某个旧 commit SHA，也不要求当前 `HEAD` 的 SHA 等于历史 SHA；因此提交重写后，只要 lock 和输入仍在同一个当前提交树中即可重放。
4. **首次 adoption。** 只有当前工作区和 `HEAD` 均不存在任何 lock 时才执行既有 adoption：不覆盖已存在源码，只创建缺失文件，然后写 v2 lock 和纯候选快照。未知/损坏 lock 不能被忽略并触发 adoption。
5. **Fail-safe。** 若 pending 快照无效/丢失、工作区 lock 与当前输入不匹配、`HEAD` 不能提供 fingerprint 匹配的 v2 Base，返回明确的 `BASELINE_UNAVAILABLE`/前置条件失败，列出失败来源和修复方式；在该失败前不修改源码、lock 或快照。不允许拿当前 `Theirs` 当 Base、不允许空 Base 合并、不允许静默 adoption。

快照不存在但 committed baseline 可用时，回退会以更早的持久 Base 产生可能更大的冲突；这是可接受的恢复代价，优先安全而非自动猜测。

## Pending 快照内容、有效性与生命周期

- 固定根目录：`build/keel/regeneration/pending/`。该位置属于标准 build 输出，不得添加到 Git；仓库 `.gitignore` 必须继续忽略 `build/`。
- manifest 至少记录快照 schema、`generation.fingerprint`、父 v2 lock fingerprint（或无锁 adoption 的稳定来源身份）、生成器/extension identity、纯输出相对路径清单及每个文件的字节哈希。
- payload 只保存最近一次成功渲染的 `CHECKED_IN_SOURCE` 内容；不得保存 Ours、merged outputs、冲突解决内容、模型文件副本、lock 文件副本或任意 hand code。
- 写入先在同一 `build/keel/regeneration/` 下 staging 临时目录完整生成并校验，再以文件系统原子目录替换发布。不能先清空旧有效快照；写失败时旧快照保持可读。
- 只在 dry-run 以外、当前 `Theirs` 渲染成功且 merge 计划通过 `UNMANAGED_PATH_OCCUPIED` / `OWNED_FILE_DRIFT` 等写盘前硬检查后，才允许把本次纯候选作为 pending snapshot。若三方 merge 已把冲突标记文件写入工作区，仍保存纯 Theirs 快照，以便人工解决后继续；本次 lock 不推进。
- update 成功写入 source 后，快照必须与这次 Theirs 同步更新。快照写盘失败不得推进 lock；输出错误说明当前源码已经可能包含本次合并结果、lock 保持原值以及如何安全重跑。下次仍从旧有效快照或 HEAD Base 合并，不静默覆盖。
- `--dry-run` 不创建、删除、修复或替换快照，也不写源文件或 lock。
- 校验失败/损坏的快照不得读取其任何文件作为 Base。先忽略它并尝试 committed baseline；不存在 fallback 才安全失败。
- 用户运行 `gradle clean` 或手动删除整个 `build/` 不损害已提交 v2 基线；它只会失去 pending 优化，下一次使用 HEAD Base 或按 fail-safe 结束。

## Requirement: safe-operations 写入保护与状态推进

现有 classification 和三方合并业务语义必须保留：

- `Base` 是所选纯生成树，`Theirs` 是当前纯生成树，`Ours` 是工作区字节。
- `owned` 文件继续用 lock 里的 merged hash 检查 drift；存在非预期手改时报告 `OWNED_FILE_DRIFT`，不覆盖。
- `shared` 文件继续通过 LF 归一化后的 `git merge-file --diff3` 合并，必要时恢复 Ours 原换行风格；不能将整个文件替换成模板结果。
- `lock.outputs` 维护最后一次成功写盘/accept 的最终内容哈希。pending 快照的 path/content manifest 用来识别最近候选 Base 的路径集合，尤其覆盖冲突轮次中 lock 未推进的新增/删除路径；不能把快照中出现的已生成路径误当成陌生用户文件，也不能因 lock 仍旧而漏掉它。
- 不属于 lock/所选 Base 的现存路径继续视为 `UNMANAGED_PATH_OCCUPIED`，不覆盖。新增、删除、重命名、suppressed 和已修改后被模板移除的文件，按现有保护原则处理；删除判定不得删除用户改过的内容。
- 手工删除受管文件的 suppressed 语义保留；pending snapshot 本身不能使被用户 suppression 的文件复活。
- 存在未解决 `<<<<<<<`、`=======`、`>>>>>>>` 标记时 `accept` 明确失败且 lock 不变。用户可以手工解决，再以同一模型 accept，或先编辑模型并再次 update；再次 update 的 Base 是上次写入冲突输出时保存的纯 Theirs，以免把人工解决误判为新一轮相互冲突的改动。
- `UNMANAGED_PATH_OCCUPIED`、`OWNED_FILE_DRIFT` 等硬冲突在源文件和 lock 写入前完整检查。三方文本冲突仍按现有行为写可读标记并返回冲突退出码。

## Update、accept 与 lock 推进

### Update

- 加载当前工作区输入，并计算完整 `generation.fingerprint`；无需 `git status` 要求输入干净。
- 生成当前 `Theirs`，按基线算法选择唯一 Base，然后执行既有 path ownership 与三方 merge。
- dry-run 只报告计划，源、lock、快照字节都不变。
- 无硬错误且无 merge conflict：写源文件/删除；写 pending snapshot；最后原子写 v2 lock（本次 generator/config/model/extensions fingerprint、最终输出哈希和 suppressed 集）。输出摘要说明 lock 已更新到工作区，用户应将其与此次设计输入和代码一起提交。
- merge conflict：写 conflict outputs 并返回既有退出码 3；lock 字节不变；保存本次纯 Theirs snapshot；摘要列出文件并提示解决冲突后 accept 或再次 update。
- 任意 Base、输入、指纹、generator 或 extension 无法验证时，必须在写源文件前失败；不能降级成空 Base。

### Accept

- 保留当前扫描 lock 路径与 planned source 路径的冲突标记检查；有标记时列路径、退出 3、lock 不变。
- current `generation.fingerprint` 必须等于当前有效 pending snapshot 的候选 fingerprint，或等于可重放 HEAD v2 lock fingerprint；否则返回 `INPUTS_CHANGED_AFTER_RENDER`/前置条件失败并指示先 `keel update`。这防止输入已变而旧骨架未生成时错误接受。
- 无标记且指纹匹配时，以磁盘 Ours 的最终字节更新 v2 `outputs[].merged`，写当前输入 fingerprint，并保留 suppressed。accept 不记录 Git HEAD SHA，不 stage/commit。

### Lock 原子与提交责任

- `keel.lock` 写入使用同目录临时文件加原子替换；硬错误、冲突和 dry-run 不改 lock。lock 在源码更新完成后最后推进。
- Lock 写入不与 Git commit 自动绑定，也不声称文件系统写和用户 Git commit 是原子事务。用户正常操作是在最终状态一次 commit；Keel 提供输入与产物指纹校验，减少错误，不接管 Git 提交。
- lock 中不得再写 HEAD SHA 或生成基线的提交 hash。evidence/日志需报告 v2 fingerprint 而非 `lockCommit`。

## Requirement: qifu-baseline-replacement 仅官网一次性基线切换

- 新运行时只识别当前确定性锁，不读取或迁移 `keel.lock/v1`；未知格式及旧格式应明确失败，不误走无锁接纳。
- 官网实际已有旧锁。首先在隔离副本使用旧工具、模型与 Git 历史作为一次性取证输入，比对原受管/抑制及手工差异，使用真实旧纯产物与新纯产物完成明确的切换/重建。不能把旧合并源码当纯 Base，也不能通过删除实际官网锁后静默重新接管所有路径。
- 验证入库权属、受管路径增删、手写代码与新锁重放；有无法证明的基线或所有权则暂停实际目录变更。D4 允许通过后更新真实官网本地工作分支，不推送或部署、不修改实际 DB。
- 一次性取证属于现场执行，不进入 Keel 的长期命令、兼容代码或其他项目迁移测试。

## 对外可见失败与恢复语义

| 情况 | 必须结果 |
|---|---|
| 配置/模型/插件无法解析 | 既有配置/模型错误；不改源、lock、快照 |
| v2 lock schema/指纹无效 | 配置错误，指出文件和字段；不得当成无 lock |
| Base commitless replay 的 generator/extension 缺失 | 前置条件错误，报告精确缺失版本/identity/digest；不改源、lock |
| pending 快照损坏但 HEAD v2 基线可用 | 丢弃其逻辑有效性，回退 HEAD；可报告额外冲突风险，不静默取快照内容 |
| pending 无效且 HEAD 无匹配 lock/input | `BASELINE_UNAVAILABLE`，列出 snapshot 与 HEAD 失败原因；源和 lock 不变 |
| 新路径被未受管文件占用 | `UNMANAGED_PATH_OCCUPIED`，源和 lock 不变 |
| owned 文件漂移 | `OWNED_FILE_DRIFT`，源和 lock 不变 |
| shared 三方 merge 有冲突 | 写标准冲突标记，返回 3，lock 原字节不变，纯 Theirs 快照留在 build |
| accept 时标记仍存在 | 返回 3，lock 不变，列出路径 |
| accept 时输入比最近一次成功渲染更新 | 前置条件错误，提示先 update，lock 不变 |
| dry-run | 仅显示计划，源/lock/snapshot 均字节不变 |
| Git squash/rebase 后当前 HEAD 内 lock 与输入相符 | 可从当前 tree 重放，不因原提交 SHA 不可达而失败 |
| 用户只提交输入、未提交相应 lock | 若本机 pending 可验证则继续；否则 `BASELINE_UNAVAILABLE`，给出恢复建议，不猜测或覆盖 |

错误码沿用当前 CLI 分类：配置/锁损坏为 2，冲突/所有权为 3，缺基线、缺 generator、输入 stale 等前置条件为 4。若现有错误包装不能表达子原因，新增稳定错误标识但不改变已有 0–4 分类。

## 兼容行为必须保留

- `keel render` 独立于增量状态，不创建 lock 或 pending 快照。
- CLI 与 Gradle regeneration task 继续进入同一 `KeelUpdateEngine`、`KeelAcceptEngine` 和 lock codec，不实现两套算法。
- 无 lock adoption、`outputs`/`suppressed`、`owned`/`shared`、冲突标记、LF/CRLF 处理、dry-run、生成器版本查找语义继续有效。
- `keel evidence`、`verify` 等所有读取 lock 的 consumer 均按 v2 读取并输出 fingerprint；不得引用已删除的 `model.commit` 字段。
- 不将 snapshot 加入 Git、Keel lock outputs、业务源文件或本机路径依赖的配置；代码变更不会要求用户禁用 squash/rebase。

## 验收场景

1. **未提交输入的一轮迭代**：已有提交的 v2 lock；用户修改 `model/` 和 `keel.yaml` 而不 commit；update 成功，更新源码与工作区 lock；`git status` 仍显示用户的设计改动，Keel 未 stage/commit。
2. **同一迭代重复生成**：第一次 update 后手改 shared handler，再修改模型第二次 update；Base 使用第一次的纯 Theirs 快照，手写更改保留；只对同一位置的真实冲突输出标记。
3. **冲突后继续**：update 写冲突后 lock 不变，pending 是当前 Theirs；未解决标记时 accept 失败；用户解决后 accept 可推进 lock；或者改模型并再次 update 时按 pending Base 合并，不因再次生成丢掉人工解决内容。
4. **临时快照丢失**：对已提交 v2 项目删除 `build/keel/regeneration/pending/`，下一次 update 从 HEAD lock+HEAD inputs 重建。若当前工作区 lock/input 已脱离可重放 HEAD，命令 fail-safe，且源码/lock 保持不变。
5. **提交历史重写**：在隔离 Git fixture 中对包含 v2 lock+inputs 的提交执行 squash/amend/rebase 等 SHA 改写，再运行 update；由于 lock 无 model.commit，当前 HEAD 指纹匹配即可成功。
6. **未按一次提交流程提交 lock**：只提交输入不提交 lock；有匹配 pending 时可继续；新 clone/快照缺失时明确报基线不可恢复，不采用新模型当旧 Base。
7. **官网一次性切换**：按 qifu-baseline-replacement 在隔离副本证明手写、归属和可重放性；旧锁不会在新 Runtime 自动读取或触发接管。
8. **边界保护**：新增路径被占用、owned drift、suppression、模板删除、共享文件换行与 CRLF、dry-run、无效 snapshot、无 generator/extension 等情形满足上表。
9. **所有入口和消费者**：CLI、Gradle、analysis/evidence lock consumer 对相同 fixture 得到相同 lock 语义，`KeelAnalysisCommands` 不再读取 commit 字段。

## 明确排除

- CST/AST 结构化 merge、`.rej` 替代 Git 冲突标记、自动判断业务语义冲突。
- 把快照、模型副本或上一轮生成文件写进 Git，或为此新增用户可见 snapshot 配置。
- 自动 stage/commit、Git hook、提交消息生成、禁止 squash/rebase、强制用户提交模型后才生成。
- 通用多代 lock 迁移框架或无边界兼容旧版本。
- generator/addon 的发布平台、远程缓存或跨机器自动下载旧版本。
