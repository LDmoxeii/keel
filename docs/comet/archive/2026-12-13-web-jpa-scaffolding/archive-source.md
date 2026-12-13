# 归档材料来源

- Parent Run: keel-first-web-jpa-slice
- Archive Action: keel-first-web-jpa-slice:20
- Contract: keel-first-web-jpa-slice:1
- Candidate: 98f6fb9fdf141c923f4c43b71f85c955f0681253
- Verifier: 01a26da5-fc2b-7382-8289-b260c2bbf3b8
- Integration Action: keel-first-web-jpa-slice:19

- brief.md
- specs/project-scaffolding/spec.md

## Parent 原始简报

# 目标

从 CLI 冷启动到可运行的 Web/JPA 切片

# 范围

CLI 文档/解析、默认 Pebble 模板、模型规划和 archetype 分工；父级拥有完整冷启动 fixture。

## 目录与协作

- `brief.md`：范围、来源、验收。
- `specs/project-scaffolding/spec.md`：完整目标行为。
- 关联规格由 Runtime 根据同目录 `delta.yaml` 生成。
- `children.yaml` 定义子任务与验收；未分配项由父 Verify。

## Source coverage

来源：`D:/code/only-workplace/qifu-website/issue.md` 的下列节及本批用户决定。源章节的复现路径与手改样例仅作证据。

| 来源 | 读取 | 行为或分类 | 目标规格 Requirement | 验收 | 状态与原因 |
| --- | --- | --- | --- | --- | --- |
| #1、#5 | complete | 可发现发行版、无 PATH、帮助与错误语义 | first-run-help | A1–A2 | covered；已验证的安装路径替代另建发行渠道 |
| #2、#3、#4 | complete | 参数说明、业务版本位置、固定模块结构 | first-run-help | A1–A2 | covered；交互向导、新建版本参数和单模块生成不在本批 |
| #6 | complete | 声明聚合即生成，空模型无产物 | model-driven-aggregate | A5 | covered；单纯预填键或全局开关方案已被替代 |
| #7、#8 | complete | 类型身份安全、模板缩进及现有行为 | default-kotlin-rendering | A3–A4 | covered；手改生成物只是证据 |
| #9 | complete | Web/JPA 真实可编译可运行切片 | runnable-jpa-web-scaffold | A6–A7 | covered；不依赖 #10，显式 Binding 证明基线 |

# 决策

- 只有 `qifu-website` 验收和接入；不建兼容层。隔离副本通过后按 D4 在官网合规本地分支接入，保留已有改动；不推送官网、不部署、不改实际数据库。
- Q9 已授权接受通过的结果、归档、推送 Keel 合规分支、经 `scripts/create-pr.ps1` 建 PR、必要检查和保护规则通过后合并；未授权工作区清理或发布。
- 核对 Runtime、Generator、Analyzer、AgentFacts、Public Docs、Skill 的传播闭包，报告具体证据。
- cli-onboarding：入门路径、帮助和参数语义。
- kotlin-template-quality：两类模板，保持类型身份与业务行为。
- web-jpa-scaffolding：模型启用和五模块接线。
- 推荐多会话并行、最多两个无冲突 Builder；协调方式在整批 Shape 确认时选择。

# 非目标

不做新 CLI 分发、交互向导、业务版本参数、单模块脚手架、全命令帮助、自动业务路由或改变 Handler 逻辑。

# 验收标准

- **A1** 以无 PATH 的 Windows/Unix 指令运行候选 CLI 的 --version 和 new；说明参数、Gradle 业务版本和固定布局，无需先构建业务工程。
- **A2** new --help/-h 在无 --project 时 stdout/0 且不写文件；无效参数拒绝，非空目录无覆盖。
- **A3** 普通 Handler 用正确 import/短名，重名时类型无歧义；TODO 与手写逻辑不变。
- **A4** UUID7 和其他可达受管目录分支缩进正确，语义不变。
- **A5** 同一模型含聚合时在无 aggregate 启用键时生成完整基础产物，空模型无聚合输出。
- **A6** 起步工程模块依赖归属可观察，清理后重新生成的托管源码参与 Gradle 编译，应用使用 S*.predicate、adapter 可编译 typed Binding。
- **A7** 父级联验：无 PATH → 空目录 new → 加模型 → 清理、生成并编译 → 启动命中明确注册的 Handler；不用手补依赖、不用兄弟仓或预览搬运、不依赖 G3。
