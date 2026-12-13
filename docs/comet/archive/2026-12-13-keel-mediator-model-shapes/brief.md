# 目标

同步内部操作与标准分页从模型直接生成

# 范围

请求/结果生成、业务协议及官网使用；与 G3 的共享文件错峰，无 Build 硬依赖。

## 目录与协作

- `brief.md`：范围、来源、验收。
- `specs/keel-mediator-model-shapes/spec.md`：完整目标行为。

## Source coverage

来源：`D:/code/only-workplace/qifu-website/issue.md` 的下列节及本批用户决定。源章节的复现路径与手改样例仅作证据。

| 来源 | 读取 | 行为或分类 | 目标规格 Requirement | 验收 | 状态与原因 |
| --- | --- | --- | --- | --- | --- |
| #16 无参/无业务结果 | complete | 同步内部单例及 Unit 不跨协议边界 | internal-empty-request, internal-unit-result | A1–A2 | covered；无体 HTTP 与 D3 由 G3 验收 |
| #16 分页 | complete | 标准外壳、元素和真实语义 | standard-page-by-element | A3 | covered；不同形状仍显式声明 |

# 决策

- 只有 `qifu-website` 验收和接入；不建兼容层。隔离副本通过后按 D4 在官网合规本地分支接入，保留已有改动；不推送官网、不部署、不改实际数据库。
- Q9 已授权接受通过的结果、归档、推送 Keel 合规分支、经 `scripts/create-pr.ps1` 建 PR、必要检查和保护规则通过后合并；未授权工作区清理或发布。
- 核对 Runtime、Generator、Analyzer、AgentFacts、Public Docs、Skill 的传播闭包，报告具体证据。

# 非目标

不重写 Mediator 分发、事务、可靠消息编解码、HTTP 返回协议或预先支持任意异形分页。

# 验收标准

- **A1** 两个不同无参操作命中正确 Handler，无需 new Request；有参流程仍可生成并编译。
- **A2** 无业务结果的内部 Command 用 Unit 且事务、调用链正确，有结果的仍具类型；不由 Unit 隐式决定任何 HTTP 行为。
- **A3** 官网分页模型仅写筛选与元素，真实请求验证页码、大小、总数与列表；显式异型仍可表达。
