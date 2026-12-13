# 目标

受管 Kotlin 显式导入的局部三方合并

# 范围

基于 G1 已合入接口，在共用的 CLI/Gradle 再生成 merge 路径交付；关联 G1 canonical 链接，维护本项独立的可选局部语义，不覆盖 G1 基线合同。

## 目录与协作

- `brief.md`：范围、来源、验收。
- `specs/keel-kotlin-import-merge/spec.md`：完整目标行为。

## Source coverage

来源：`D:/code/only-workplace/qifu-website/issue.md` 的下列节及本批用户决定。源章节的复现路径与手改样例仅作证据。

| 来源 | 读取 | 行为或分类 | 目标规格 Requirement | 验收 | 状态与原因 |
| --- | --- | --- | --- | --- | --- |
| #18 | complete | 三方只增集合与谨慎回退 | checked-in-kotlin-import-union, unsafe-imports-use-normal-conflict | A1–A2 | covered；不代替正文三方处理 |
| #15 基线依赖 | complete | 使用 G1 真实纯 Base 并保留 lock 行为 | checked-in-kotlin-import-union | A1–A2 | covered；不用合并源码当基线 |

# 决策

- 只有 `qifu-website` 验收和接入；不建兼容层。隔离副本通过后按 D4 在官网合规本地分支接入，保留已有改动；不推送官网、不部署、不改实际数据库。
- Q9 已授权接受通过的结果、归档、推送 Keel 合规分支、经 `scripts/create-pr.ps1` 建 PR、必要检查和保护规则通过后合并；未授权工作区清理或发布。
- 核对 Runtime、Generator、Analyzer、AgentFacts、Public Docs、Skill 的传播闭包，报告具体证据。

# 非目标

不建全文件 AST/CST、不删未使用导入、不修改生成 planner 全局格式、不改变现行冲突/所有权规则。

# 验收标准

- **A1** 受管 Kotlin 两边同位置新增不同 import 时最终包含两条且无冲突；同条只保留一次，排序与连续更新一致。
- **A2** 同名/别名/星号/删除及不可靠注释不自动裁决；正文冲突不吞，CRLF 和无关行仍保留。
