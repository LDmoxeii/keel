# 目标

模型 DDL 只读投影随 render 输出

# 范围

只改 CLI 的视图输出以及模型视图接线；和 G1/G5 不构成产品依赖，若 CLI 入口代码重叠按调度错峰。

## 目录与协作

- `brief.md`：范围、来源、验收。
- `specs/keel-ddl-view/spec.md`：完整目标行为。

## Source coverage

来源：`D:/code/only-workplace/qifu-website/issue.md` 的下列节及本批用户决定。源章节的复现路径与手改样例仅作证据。

| 来源 | 读取 | 行为或分类 | 目标规格 Requirement | 验收 | 状态与原因 |
| --- | --- | --- | --- | --- | --- |
| #11、D-016/D-052 |
| complete |
| H2 视图接线、确定性和只读语义 |
| ddl-render-projection, ddl-read-only-boundary |
| A1–A2 |
| covered；已定能力缺接线，无启动或迁移行为 |

# 决策

- 只有 `qifu-website` 验收和接入；不建兼容层。隔离副本通过后按 D4 在官网合规本地分支接入，保留已有改动；不推送官网、不部署、不改实际数据库。
- Q9 已授权接受通过的结果、归档、推送 Keel 合规分支、经 `scripts/create-pr.ps1` 建 PR、必要检查和保护规则通过后合并；未授权工作区清理或发布。
- 核对 Runtime、Generator、Analyzer、AgentFacts、Public Docs、Skill 的传播闭包，报告具体证据。

# 非目标

不加命令、方言、自动执行、实际 DB 对账或迁移。

# 验收标准

- **A1** 官网模型副本在正常及指定输出根 render 得到 schema.sql，空 H2 实际执行并核对两表与模型约束。
- **A2** 相同模型输出稳定，修改模型会变化；原项目源码、lock 不变，生成视图不进入 Git。
