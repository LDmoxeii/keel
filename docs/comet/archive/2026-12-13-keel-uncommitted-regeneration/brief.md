# 目标

普通 `keel update` 及 dry-run 可针对未提交的模型、配置和插件内容计算；纯生成基线可重放，用户代码安全，开发者一次提交本轮全部变化。唯一实际消费项目是 qifu-website；不保留旧锁格式读写或迁移工具。

# 范围

## 目录结构

- `brief.md`：当前修订范围、来源与验收。
- `specs/keel-regeneration-baseline/spec.md`：作为唯一持久基线的新锁、纯候选缓存、更新/接受、恢复和一次性官网接入。
- 涉及 Generator Core 再生成/基线、CLI 和 Gradle 共用行为、锁消费者、设计和官网隔离副本。G4 与 G5 待本项合入，不在本 change 内实现。

## Source coverage

来源为 `D:/code/only-workplace/qifu-website/issue.md` #15、原 G1 Shape 和后续用户明确需求。

| 来源 | 读取 | 行为或分类 | 目标规格 | 验收 | 状态与原因 |
| --- | --- | --- | --- | --- | --- |
| #15 dry-run | complete | 工作输入和手写变化可预演，源、锁、pending 和 Git 状态不变 | worktree-flow, safe-operations | A1, A6 | covered |
| #15 正式 update 仍要求先提交 | complete | 正式 update 同样允许未提交工作输入 | worktree-flow | A1 | superseded；沿用原 G1 的目标而非仅 dry-run |
| 原 Shape：纯 Base、pending、恢复、保护、证据 | complete | 同一迭代、冲突续作、重放、回退和无新写权限 | pure-base, stable-lock, safe-operations | A2–A6, A8 | covered |
| 原 Shape：存量两项目 v1 在线迁移 | complete | 无产品兼容；仅官网一次性换基线，保护用户和历史归属 | qifu-baseline-replacement | A7 | superseded；用户明确只服务官网且不兼容旧格式 |

# 决策

D4：隔离副本验证后接入真实官网合规本地分支；不推送官网、不部署、不触碰真实数据库。Q9 授权验收归档及 Keel 合规 PR 交付/合并。核对实际受影响的六个能力与投影。保留原 Run；本次旧提案未批准，不复用其旧验收项作结果。

# 非目标

不做 v1 支持或通用迁移、版本分发、自动 Git 修改、import 结构化合并、扩大 YAML add-on DSL、写入真实官网主分支或录入纯 Base 到 Git。

# 验收示例

1. 已有新锁时，模型、配置、codegen 改动未提交也能 dry-run 和正式 update，Git index 和 commit 不变。
2. 连续变更用纯 pending Base；冲突保留旧锁与纯 Theirs，人工解决后 accept 或再次 update 不丢结果。
3. 快照丢失或损坏只选择可验证重放路径；无可验证来源、扩展或工具身份时明确失败且源、锁不变。
4. 新锁确定、无 model.commit 或机器路径，HEAD 保有匹配内容时 squash/amend/rebase 后能复现，未知/v1 格式不自动 adoption。
5. 仅成功 update/accept 推进锁；过期输入、冲突标记、owned 漂移、非受管路径占用等不误推进。
6. dry-run 无写入；LF/CRLF、无锁首次接纳、受管/非受管、suppressed、删除/新增/重命名保护仍按合同；build 产物不入受管锁。
7. 官网隔离副本完成一次安全一致的基线重建，核对原受管/抑制路径和手写差异；不用 v1 runtime 兼容，也不把手写源码当纯 Base。
8. CLI、Gradle 和 evidence/verify consumers 使用同一身份和验证语义，不再输出或依赖 lockCommit。
