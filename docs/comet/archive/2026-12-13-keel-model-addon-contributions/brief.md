# 目标

模型切片的通用 add-on 声明与再生成安全

# 范围

模型装配器、贡献 API、Validator 和 G1 生成身份；加载器证据可提前，最终不与 G5 并写同一再生成文件。

## 目录与协作

- `brief.md`：范围、来源、验收。
- `specs/addon-packaging/spec.md`：完整目标行为。
- 关联规格由 Runtime 根据同目录 `delta.yaml` 生成。

## Source coverage

来源：`D:/code/only-workplace/qifu-website/issue.md` 的下列节及本批用户决定。源章节的复现路径与手改样例仅作证据。

| 来源 | 读取 | 行为或分类 | 目标规格 Requirement | 验收 | 状态与原因 |
| --- | --- | --- | --- | --- | --- |
| #17 | complete | 通用模型声明、真实 Validator 与外部证据 | addon-model-extension-input, validator-model-move | A1–A2 | covered；业务 schema 非生成声明 |
| #17、#15 前置 | complete | 有效输入与漏装保护 | addon-regeneration-safety | A3 | covered；G1 新基线落地后正式接线 |

# 决策

- 只有 `qifu-website` 验收和接入；不建兼容层。隔离副本通过后按 D4 在官网合规本地分支接入，保留已有改动；不推送官网、不部署、不改实际数据库。
- Q9 已授权接受通过的结果、归档、推送 Keel 合规分支、经 `scripts/create-pr.ps1` 建 PR、必要检查和保护规则通过后合并；未授权工作区清理或发布。
- 核对 Runtime、Generator、Analyzer、AgentFacts、Public Docs、Skill 的传播闭包，报告具体证据。

# 非目标

不增 Validator 专有核心字段、不保留 manifestFile 兼容路径、不改业务校验资源，不为每种插件重写 YAML loader。

# 验收标准

- **A1** 扩展内的私有内容与文件位置到达正确贡献并经其校验；核心字段拼错仍诊断；外部 add-on 无需修改核心 DSL。
- **A2** 真实官网模型副本改用 model extension 后生成同包同名制品，旧外置声明和 manifestFile 生产路径删除，手写校验及 JSON 资源不变。
- **A3** 只改扩展声明使生成身份改变并重新规划；缺少关联 add-on 时只读保留且诊断，update/accept 不删文件、不推进锁，明确删除仍走受管语义。
