---
generated_from_state_version: 8
---

# 验证

## 当前结果

- 结果: **已归档**
- 验证情况: **已完成检查，验证结果已确认**
- 目标周期: 1
- 迭代: 1
- 验证器尝试次数: 1
- 完成时间: 2026-12-13T04:13:25.679Z
- 摘要: A1、A2 均通过。独立核对批准 Shape、生产实现、测试及已有执行证据，未发现阻断问题。未重复执行已证实检查，未访问真实数据库。

## 验收

| 编号 | 结果 | 来源 | 验收项 | 原因 |
| --- | --- | --- | --- | --- |
| A1 | passed | brief.md | 官网模型副本在正常及指定输出根 render 得到 schema.sql，空 H2 实际执行并核对两表与模型约束。 | 实际 CLI 在默认及指定输出根生成标准路径 SQL。空 H2 执行证据确认 WEBSITE_CUSTOMER、WEBSITE_DEMAND 的主键、两组联合唯一约束、CUSTOMER_ID 外键及其引用目标和列可空性；当前三表模型亦通过。实现复用完整模型及既有 H2 DdlRenderer。 |
| A2 | passed | brief.md | 相同模型输出稳定，修改模型会变化；原项目源码、lock 不变，生成视图不进入 Git。 | 两表和三表副本分别在不同输出根与重复渲染时保持字节一致；新增 title 索引后 SQL 哈希变化且 H2 元数据确认索引。官网源码、模型、配置及 lock 哈希不变，标准视图被官网 Git 忽略且未跟踪。新增接线未引入数据库连接、迁移或反向模型输入。 |

## 检查

| Agent 报告的检查 | 结果 | 执行与证据 | 验收项 | 执行原因 |
| --- | --- | --- | --- | --- |
| CLI distribution and model-view tests | passed | 复用候选工作树 gradlew.bat --offline --max-workers=2 :generator:keel-generator-cli:distZip :model:keel-model-view:test；build/g2/dist.log 确认 BUILD SUCCESSFUL，模型视图测试 4 项通过。 | A1, A2 | — |
| CLI render regression suite | passed | 复用候选工作树 gradlew.bat --offline --max-workers=2 :generator:keel-generator-cli:test；build/g2/test.log 确认 BUILD SUCCESSFUL，15 项通过。核对测试变更覆盖输出根隔离、模型刷新、确定性及原代码产物 parity。 | A1, A2 | — |
| Qifu model copies and empty H2 execution | passed | 复用 pwsh -NoProfile -File build/g2/check.ps1；核读脚本及 build/g2/h2.log，确认两表及当前三表副本经实际 CLI 渲染，空 H2 RUNSCRIPT 成功，元数据符合主键、联合唯一、外键和列可空性要求。 | A1 | — |
| Read-only boundary and deterministic projection | passed | 复用 build/g2/check.ps1 与 build/g2/h2.log；默认根、指定根及重复执行哈希一致，新增索引后哈希变化且 H2 出现 IDX_WEBSITE_DEMAND_TITLE；官网 69 个输入文件及副本原有输入哈希不变。 | A2 | — |
| Capability closure and repository guards | passed | 复用 build/g2/guards.log 及候选检查记录：事实导出、能力契约、Skill、Runtime、PR 工作流和 git diff --check 通过。Generator 与 Public Docs 修改；Runtime、Analyzer、AgentFacts、Skill 无需变更。 | A1, A2 | — |
| Independent implementation and Git boundary review | passed | 候选工作树 git diff 核对 KeelCli.kt、build.gradle.kts、README.md：完整模型交给已有 DdlRenderer，仅写所选根的 build/keel/views/schema.sql。官网 git check-ignore -v 命中 .gitignore:3:**/build/；git ls-files 对该文件无输出。 | A1, A2 | 独立确认批准规格与实际接线一致，并直接核对官网仓库的忽略和跟踪状态。 |

### Builder 报告的证据

以下为 Builder 报告，不等同于 Runtime 检查凭据或独立验收结果。

- CLI distribution and model-view tests: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-render-ddl-view/keel；命令：.\gradlew.bat --offline --max-workers=2 :generator:keel-generator-cli:distZip :model:keel-model-view:test；BUILD SUCCESSFUL，model-view 4 tests，0 failures/errors/skipped。日志 build/g2/dist.log。
- CLI render regression suite: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-render-ddl-view/keel；命令：.\gradlew.bat --offline --max-workers=2 :generator:keel-generator-cli:test；BUILD SUCCESSFUL，15 tests，0 failures/errors/skipped。覆盖默认根、指定根、索引、模型修改刷新、重复渲染确定性、模板覆盖及原代码产物 parity。日志 build/g2/test.log。
- Qifu model copies and empty H2 execution: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-render-ddl-view/keel；命令：pwsh -NoProfile -File build/g2/check.ps1；使用实际 distZip 中的 keel.bat render、官网副本的 website-audit-policy 与 website-http-mock 插件，以及缓存 H2 2.3.232。官网 3b483ed 两表副本和当前三表副本分别在默认及 --out 根生成 SQL，独立空 jdbc:h2:mem:g2 实际执行 RUNSCRIPT 并查询 INFORMATION_SCHEMA；核对 customer/demand 主键、两组联合唯一约束、customer_id 外键及引用目标、必填与可空列，另核对当前模板配置表主键及租户唯一约束。变更副本额外验证 title 索引。日志 build/g2/h2.log。
- Read-only boundary and deterministic projection: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-render-ddl-view/keel；命令：pwsh -NoProfile -File build/g2/check.ps1；默认根、指定根、重复执行的 schema.sql SHA256 一致，两表为 143D21D8B5A8B21EBBCC012E0429E353EEF2297F8BB8D32789908F416E12F8C9，三表为 04DCF6FCF499AEB98DDC353E19315A5BAE18AF4B8EBB48717DE7C12104045996。新增模型索引后哈希变化，H2 元数据确认 IDX_WEBSITE_DEMAND_TITLE。真实官网 69 个源码/模型/配置/lock 文件前后哈希一致；副本原有输入未修改，git check-ignore --no-index 命中 **/build/。日志 build/g2/h2.log。
- Capability closure and repository guards: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-render-ddl-view/keel；设置 GRADLE_OPTS=-Dorg.gradle.workers.max=2，执行 scripts/export-capability-contract-facts.ps1、scripts/validate-capability-contract.ps1 -FactsFile build/keel/capability-contract-facts.json、skill/scripts/validate-keel-skills.ps1 -FactsFile build/keel/capability-contract-facts.json、scripts/validate-current-runtime-facts.ps1 -FactsFile build/keel/capability-contract-facts.json、scripts/test-pr-workflow.ps1，全部通过；git diff --check 通过。Generator modified：CLI 模型视图接线；Public Docs modified：README；Runtime verified-no-change：未引入运行时数据库或迁移行为；Analyzer verified-no-change：没有分析入口或分析数据变化；AgentFacts verified-no-change：生产 facts 导出及契约校验通过，无新增 Gradle task/provider/section；Skill verified-no-change：现有路由不变且校验通过。日志 build/g2/guards.log。
- 已知限制: 按 G2 授权范围仅执行相关模块完整测试和治理检查，未执行全仓 Gradle check。
- 已知限制: 官网当前模型已包含第三张 website_complex_template_config 表，因此同时使用官网历史 3b483ed 两表副本落实原 A1，并额外验证当前完整三表模型。
- 已知限制: 官网既有代码生成依赖其自定义审计策略插件；临时副本复用了官网已构建的插件 JAR，不通过删除模型字段或放宽策略验证规避该依赖。

## 阻塞项

_无。_

## 风险与跳过的工作

_未报告风险。_

## 之前的迭代

| 目标周期 | 迭代 | 尝试 | 结果 | 未解决项 | 摘要 | 完成时间 |
| ---: | ---: | ---: | --- | --- | --- | --- |
| 1 | 1 | 1 | pass | — | A1、A2 均通过。独立核对批准 Shape、生产实现、测试及已有执行证据，未发现阻断问题。未重复执行已证实检查，未访问真实数据库。 | 2026-12-13T04:13:25.679Z |



## 结论

A1、A2 均通过。独立核对批准 Shape、生产实现、测试及已有执行证据，未发现阻断问题。未重复执行已证实检查，未访问真实数据库。
