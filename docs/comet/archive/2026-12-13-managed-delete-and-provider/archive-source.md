# 归档材料来源

- Parent Run: keel-managed-field-lifecycle
- Archive Action: keel-managed-field-lifecycle:26
- Contract: keel-managed-field-lifecycle:7
- Candidate: 7184c29c2b694c85f455bdf3a7d242d2d861d816
- Verifier: subagent:/root/managed_delete_verify
- Integration Action: keel-managed-field-lifecycle:25

- brief.md
- specs/managed-field-policy-and-pipeline-extension/spec.md

## Parent 原始简报

# 目标

托管字段生命周期：唯一写入所有权、可信供值和真实持久化

# 范围

R1 负责 Mediator/已有执行上下文接入；R2 负责模型输入与数据库映射、canonical、registry、准入和写入；R3 接续真实删除及 provider 验证，共享 UoW 串写。

## 旧协议清理边界

本次不做全仓旧协议盘点。实施中若在本次改动直接经过的链路上发现旧入口，且现有替代已覆盖其仍受支持的行为，则移除旧入口及对应的文档、示例和诊断，不留兼容层，并在验收记录中注明删了什么、核对了哪些调用方。若删除会改变仍受支持的行为、需要决定替代方案，或牵涉本次范围外的子系统，只记录，不纳入本次清理。

## 目录与协作

- `brief.md`：范围、来源、验收。
- `specs/managed-field-policy-and-pipeline-extension/spec.md`：完整目标行为。
- [完整中文审阅稿](specs/managed-field-policy-and-pipeline-extension/spec.zh-CN.md)：可直接阅读的全量目标；将新增、替换的行为合并写到对应章节，并保留五个需求 ID 和 A1–A7。
- 关联规格由 Runtime 根据同目录 `delta.yaml` 生成；中文审阅稿不替代正式规格输入。
- `children.yaml` 定义子任务与验收；未分配项由父 Verify。

## Source coverage

来源：`D:/code/only-workplace/qifu-website/issue.md` 的下列节及本批用户决定。源章节的复现路径与手改样例仅作证据。

| 来源 | 读取 | 行为或分类 | 目标规格 Requirement | 验收 | 状态与原因 |
| --- | --- | --- | --- | --- | --- |
| #12 | complete | 类型化 Mediator 上下文、快照派生和恢复 | mediator-execution-context | A1–A2 | covered；不新建第二套执行状态 |
| #13 | complete | 应用只供值，管理一次写入权威 | managed-transitions, managed-admission-and-values | A3–A4, A6 | covered；当前匿名业务是样例，不是框架鉴权 |
| #14 | complete | 实际删除转换、物理行及事务证据 | managed-soft-delete | A5–A6 | covered；未承诺级联/孤儿入口，并非普通 UPDATE |
| 用户补充：托管通用能力 | complete | 创建即用、写前补齐及 provider/DB 所有权；字段是可扩展用例 | managed-transitions, managed-admission-and-values, managed-soft-delete | A3–A6 | covered；保留一个字段目录和可靠边界 |
| 用户补充：退役 DB 自定义注解 | complete | 结构化模型保留托管、引用和物理字段声明；普通描述不参与解析、不生成机器注释 | model-schema-input-no-db-annotations | A7 | covered；不改存量数据库，也不要求官网为这项清理改模型 |

# 决策

- 只有 `qifu-website` 验收和接入；不建兼容层。隔离副本通过后按 D4 在官网合规本地分支接入，保留已有改动；不推送官网、不部署、不改实际数据库。
- Q9 已授权接受通过的结果、归档、推送 Keel 合规分支、经 `scripts/create-pr.ps1` 建 PR、必要检查和保护规则通过后合并；未授权工作区清理或发布。
- 核对 Runtime、Generator、Analyzer、AgentFacts、Public Docs、Skill 的传播闭包，报告具体证据。
- execution-context：Mediator 上下文门面和传播。
- managed-admission-and-write：模型输入与数据库映射、退役 DB 自定义注解、字段策略/registry、可信供值、根子接纳与候选写入。
- managed-delete-and-provider：独立逻辑删除写路径、版本与生成值回读验证。
- 推荐多会话并行、最多两个无冲突 Builder；协调方式在整批 Shape 确认时选择。

# 非目标

不建每字段 Handler、通用脚本/回调平台、额外上下文存储、查询隔离/切库、审计历史、多 ORM SPI 或所有 JPA 旁路拦截。不恢复 DB/DDL 反向建模、不迁移存量数据库注释，也不为本项调整 DDL 方言或托管策略默认值。

# 验收示例

以下七项按顺序对应 A1–A7。

- 上下文可读、派生并只删除 Actor/替换租户或从空开始，其他值按所选行为保留。
- 嵌套和抛错恢复，显式句柄关闭还原，UoW 快照、现有传播和必需值校验不变。
- 根/owned 接纳时 ID、租户、组织可见；加载不重置，缺失或不匹配拒绝；不依赖根子隐式顺序。
- 同一 Actor 供应数值 ID 和名称，实际 INSERT/UPDATE 写正确审计，匿名创建与认证更新、clean/child-only 证实无额外根写；重复 owner、类型不符或不可用时点拒绝；自定义 workspace 策略不改核心。
- 真实 JPA 查询物理行核对墓碑、操作者和时间；并发版本冲突与回滚不落审计；新建取消和普通更新不产生删除审计；证实版本和数据库生成值不被应用写入，回读边界可观察，绕过入口不算支持。
- 父级用官网隔离副本验证可信上下文、现有租户/组织、数值/名称审计和接入；不存在的字段或软删路径用真实 JPA fixture，不给官网强塞列。
- 用结构化 `managed`、`references` 和物理字段声明生成，策略优先级、引用、主键及约束映射不变；保留普通描述，不生成或解释 DB 机器注释，说明文字碰巧含旧标记时不影响行为；`qifu-website` 不为这项清理改已有模型就能生成。
