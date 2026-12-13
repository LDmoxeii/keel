# 分支、合并与发布

## 开始工作

`master` 是唯一长期源码分支，也是唯一允许的拉取请求（PR）目标分支。开发、文档、治理和发布流程的修改都从最新 `origin/master` 建立独立工作树，在同仓库的短期分支上完成。不要直接在 `master` 上开发或提交。

| 工作类型 | 分支名称 |
| --- | --- |
| 新功能或工程重构 | `feature/*` |
| 缺陷修复 | `fix/*` |
| 文档或审计 | `docs/*` |

用[工作树准备脚本](../scripts/prepare.ps1)检查分支。提交 PR 时，源分支只写分支名，不加仓库或远端前缀，也不能使用 `master` 或其他长期分支。

制品发布到哪里、本地是否用源码替代依赖，都不决定分支角色。不要设置长期的 `develop`、`release/*`、`verify/*` 或 `publish/*` 分支，也不要以 `develop` 作为新任务、版本准备或议题实施的默认基线。

## 创建拉取请求

仅在用户明确选择通过 PR 交付时，使用 [仓库交付脚本](../../../../scripts/create-pr.ps1)。脚本会忽略大小写查找 Git 跟踪的模板，对照标题、能力事实和正文规则校验填写结果，并在创建后重新核对远端正文。不要直接运行 `gh pr create` 绕过脚本。

仓库允许自动合并，不代表每个 PR 都会自动合并。创建 PR 与合并 PR 是两项不同的授权。

- 默认用脚本的 `-Draft` 创建草稿。只获准创建时，交付 PR 链接，不启用合并。
- 已获准合并该 PR 时，确认目标为 `master`、提交符合授权范围，草稿就绪后转为可审查状态。运行 `gh pr merge <编号> --auto --squash`，不绕过分支保护。要求都已满足时，该命令可能立即合并。
- 用 `gh pr view <编号> --json state,autoMergeRequest,mergedAt,mergeCommit` 核对结果。区分“已启用自动合并”和“已合入”；等待期间若主线更新，重新核查分支状态与必需的 `check`。

## 持续集成与分支保护

`master` 要求通过 PR 合并，并严格执行必需的 `check` 状态检查，管理员也不例外。能否跳过完整的 Gradle `check` 取决于[变更分类脚本](../scripts/classify-ci-change.ps1)对所有改动路径的判断。

| 路径类别 | 是否运行完整 Gradle 检查 |
| --- | --- |
| 文档：`docs/**`、`README*`、根目录下除 `AGENTS.md` 外的 Markdown 文件、`.github/ISSUE_TEMPLATE/**`、[PR 模板](../../../../.github/PULL_REQUEST_TEMPLATE.md) | 仅涉及文档与轻量治理文件时可跳过。 |
| 轻量治理：`AGENTS.md`、`.agents/skills/**`、`skill/**`、`.comet/config.yaml` | 可跳过，但本开发技能的 `scripts/`、`tests/` 和 Kotlin 工程 `impact/` 除外。 |
| 可执行开发工具、`.github/workflows/**`、`scripts/**`、`buildSrc/**`、`gradle/**`、Gradle 构建文件、源码、测试、测试样例和模板资源 | 必须运行，即便同时修改了轻量文件。 |

重命名和复制都要检查原路径和目标路径。任一侧需要完整检查，就不能跳过。无论是否跳过完整 Gradle 检查，持续集成（CI）的 `check` 作业都要导出能力事实，并验证能力契约、开发技能、运行时、PR 模板及工作流，确保模板、创建脚本和路径分类保持一致。

## 发布版本

1. 通过 PR 将短期分支合入 `master`。
2. 只为已包含在 `origin/master` 中的验收通过的提交推送发布标签，格式必须严格匹配 `v<major>.<minor>.<patch>`。
3. 由标签工作流发布到 Maven Central 并创建 GitHub Release。发布工作流不重复执行 Gradle `check`。

`master`、常规 CI、本地 Gradle 组合构建和下游构建都不能强制要求发布凭据。框架与下游工程联调时，显式启用 Gradle 组合构建（Composite Build）；随产品分发的脚手架不得包含相邻仓库路径、快照仓库、本地文件仓库或 `mavenLocal()`。

未经新的设计确认，不得引入阿里云仓库、Central Snapshot、其他远端快照渠道或 `com.only4` 兼容方案。

保留现有 `v2.0.1` 标签和历史版本晋级合并记录。若历史发布分支仍存在，不要向其合并、提交、打标签或发起新的晋级 PR。只有单主线工作流合入且必要的冒烟测试通过后，才可退役这些分支、相应保护规则和阿里云密钥。
