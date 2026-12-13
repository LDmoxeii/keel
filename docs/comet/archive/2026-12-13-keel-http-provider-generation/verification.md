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
- 完成时间: 2026-12-13T05:21:41.078Z
- 摘要: 独立验收 A1–A3 全部通过。复用已匹配的真实检查并只读核对源码、报告和 Analyzer 图；未重复运行构建，未访问真实数据库，未提交结果或推进状态。

## 验收

| 编号 | 结果 | 来源 | 验收项 | 原因 |
| --- | --- | --- | --- | --- |
| A1 | passed | brief.md | 模型直接在 adapter 生成 typed Binding，不用开关；普通 JSON 用 MVC，空输入不读 JSON；冲突明确报错且修改/删除路由没有旧注册。 | 模型 HTTP 路由直接生成 adapter 构建托管 typed bean，无启用开关；有输入使用 MVC JSON，空输入直接构造 Request，畸形 JSON 空输入实测仍成功。重复绑定及路由冲突测试通过，无 clean 改删路由后旧注册消失。 |
| A2 | passed | brief.md | 真实启动后 `/website/demands` 命中既有 Handler；旧路由无别名，租户/角色及异常语义正确，Analyzer 恰好识别一条有效入口并关联其 Handler。 | 真实 HTTP POST /website/demands 返回 200 并写入既有 Handler 对应业务数据，旧路径 404。访客跨租户按域名写入 1001 且审计 Actor 为空，非法域名保留 success=false，坏 JSON 400。Analyzer 唯一入口与既有 Handler 调用的 SubmitWebsiteDemandCmd.Request 一致。 |
| A3 | passed | brief.md | 官网保存配置真实 HTTP 成功响应 204 且空；模型、Handler 和现有调用方不依赖 success 字段，错误不伪装成功，其他端点不因内部 Unit 自动改状态。 | 官网模型显式 responseBody: none，发布 Response 为无字段对象，Handler 不再返回 success。真实保存 204 且空，坏 JSON 400、缺身份及非法配置 500，两个租户保存读取隔离。状态由 Endpoint 显式契约控制，其他端点仍按独立响应返回 200。 |

## 检查

| Agent 报告的检查 | 结果 | 执行与证据 | 验收项 | 执行原因 |
| --- | --- | --- | --- | --- |
| ./gradlew.bat check --max-workers=2 --no-configuration-cache | passed | 复用 Keel build/g3/check3.log、final-check.log；核实重复 operation、规范化路由冲突、手写特殊映射及完整构建通过。 | A1, A2, A3 | — |
| ./gradlew.bat :generator:keel-generator-gradle-plugin:test --offline --max-workers=2 --tests '*KeelRegenerationTest' --tests '*EndpointHandlerCompileFunctionalTest' | passed | 复用 9e5a2db5 build/g3/composed.log:245-315；模型改路由、删除注册及合成再生成测试通过。 | A1, A3 | — |
| pwsh -File generator/examples/first-web-jpa/check.ps1 | passed | 复用 build/g3/cold-final.log，S1 无手写普通 Binding 的真实启动链路成功。 | A1, A2 | — |
| pwsh -File build/g3/analyzer.ps1 | passed | 复用 build/g3/analyzer-isolated.log；独立核查 build/g3/site/adapter/build/cap4k-code-analysis/{nodes,rels}.json，website.demand.submit 唯一 HTTP 节点指向 SubmitWebsiteDemandCmd.Request，无 contactSubmit。 | A2, A3 | — |
| ./gradlew.bat -PkeelCheckout=C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel --offline --max-workers=2 :codegen:website-http-mock:clean :codegen:website-http-mock:jar keelAccept keelUpdate :start:test | passed | 复用 D:/code/only-workplace/qifu-website/build/g3-actual.log 及 start/build/test-results/test/TEST-*.xml。a3a3997 与隔离 5cd6cd0 同树，4 项零失败零跳过；随机端口 H2 HTTP 两项均通过。 | A1, A2, A3 | — |
| export-capability-contract-facts.ps1 / validate-capability-contract.ps1 / validate-keel-skills.ps1 / validate-current-runtime-facts.ps1 / test-pr-workflow.ps1 | passed | 复用 build/g3/{facts,validate-capability-contract,validate-keel-skills,validate-current-runtime-facts,pr-workflow}.log。生产 Generator descriptor、Public Docs、Skill 已更新，Runtime、Analyzer、AgentFacts 复用现有契约及派生机制。 | A1, A2, A3 | — |
| git show 05a53df6 / git grep / git rev-parse / 只读源码与测试报告核对 | passed | Keel 9e5a2db5：核对 planner、endpoint-http.kt.peb、模型 schema。官网 a3a3997：核对 SaveWebsiteComplexTemplateEndpoint、Handler、模型、MediatorShapesHttpTest.kt:42-108；未发现依赖旧保存 success 的其他调用方。 | A1, A2, A3 | 独立核实候选实现、官网实际调用方及隔离证据适用性。 |

### Builder 报告的证据

以下为 Builder 报告，不等同于 Runtime 检查凭据或独立验收结果。

- Keel 全量 check: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel; ./gradlew.bat check --continue --max-workers=2 --no-configuration-cache; ./gradlew.bat check --max-workers=2 --no-configuration-cache; 两次成功。check3.log 含 EndpointHandlerCompileFunctionalTest：无 clean，改 path 后覆盖，删除唯一 HTTP 入口后仅 :adapter:compileKotlin 自动触发 keelGenerateSources，旧文件不存在。特殊手写单独合法、与普通 JSON 同 operation 冲突失败，规范化路由冲突测试通过；保留特殊映射及 Analyzer Flow 功能测试。模型与 planner 验证显式无体、空输入与普通默认状态分离。初版导入规范、并发重建 JAR、CLI render 树变化已解决，原 golden 未修改; C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel/build/g3/final-check.log
- S1 首次冷启动: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel; pwsh -File generator/examples/first-web-jpa/check.ps1; 无手写 ItemBindings，独立 CLI new/update、候选制品、clean :start:test 成功；POST /catalog/items 返回 Handler → Command 的结果; C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel/build/g3/cold-final.log
- CLI 改删: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel; pwsh -File build/g3/cli-final.ps1; 独立 fixture 同一输出目录顺序执行三轮 keel update --project . 与 keel render --project . --out ../render-final。初版 cli-case.log 复现删除残留；最终创建、改路由、删除时两目录均无 CLI 制造的注册；未修改 G1 引擎; C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel/build/g3/cli-final.log
- facts: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel; pwsh -File scripts/export-capability-contract-facts.ps1; pipeline.generator.endpoint 由生产 descriptor 投影 authoring/generated_source、checked_in_source/generated_source 与 keelGenerateSources；AgentFacts 无手工目录; C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel/build/g3/facts.log
- validate-capability-contract: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel; pwsh -File scripts/validate-capability-contract.ps1 -FactsFile build/keel/capability-contract-facts.json; Generator 与 Public Docs、Skill 投影一致; C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel/build/g3/validate-capability-contract.log
- validate-keel-skills: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel; pwsh -File skill/scripts/validate-keel-skills.ps1 -FactsFile build/keel/capability-contract-facts.json; Skill 边界同步; C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel/build/g3/validate-keel-skills.log
- validate-current-runtime-facts: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel; pwsh -File scripts/validate-current-runtime-facts.ps1 -FactsFile build/keel/capability-contract-facts.json; Runtime 生产契约不变，复用 MVC 预设及冲突验证; C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel/build/g3/validate-current-runtime-facts.log
- pr-workflow: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel; pwsh -File scripts/test-pr-workflow.ps1; PR 模板与 workflow guards 通过; C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel/build/g3/pr-workflow.log
- 隔离官网实际 HTTP: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel/build/g3/site; ./gradlew.bat "-PkeelCheckout=C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel" :start:test --max-workers=2; site-final.log 首次全套测试发现 mock 与 servlet context 同进程 provider 重复，见 context-conflict.xml；仅 evidence.patch 设置 forkEvery=1 后 4/4 通过。551d145 副本，随机端口 H2。/website/demands 200，旧 contactSubmit 404；跨租户访客按域名写入 1001，Actor 审计为空；非法域名沿用 success=false。保存配置成功 204 零字节，坏 JSON 400，缺身份和不合法配置按应用现有异常处理返回 500。无输入详情忽略畸形 JSON，1001/1002 各自保存读取；tenant-before.xml 记录原查询跨租户实证。搜索调用方仅发现保存模型、发布契约、Handler，无额外保存客户端。; C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel/build/g3/site-isolated.log
- 官网 Analyzer 实证: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel; pwsh -File build/g3/analyzer.ps1; adapter/build/cap4k-code-analysis/{nodes,rels}.json：website.demand.submit 和 website.template.save 各一个真实 HTTP 节点，分别经独立 Handler 关联 SubmitWebsiteDemandCmd.Request、SaveWebsiteComplexTemplateCmd.Request 各一条边，无旧地址。Analyzer 生产代码无需改动; C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel/build/g3/analyzer-isolated.log
- 补丁与独立预览: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel; pwsh -File build/g3/preview-final.ps1; 从 site.tar 新建 preview-final，git apply --check 及应用 website.patch、tenant.patch、evidence.patch，keelGenerate 实测 mock.http 保留 /website/demands，未生成旧配置，keel.lock 哈希不变; C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel/build/g3/preview-final.log
- ./gradlew.bat :generator:keel-generator-gradle-plugin:test --offline --max-workers=2 --tests '*KeelRegenerationTest' --tests '*EndpointHandlerCompileFunctionalTest': passed — 9e5a2db5 G3 build/g3/composed.log，改删路由编译及 G1 合成测试通过。
- ./gradlew.bat -PkeelCheckout=C:/Users/LD_moxeii/.codex/worktrees/keel-http-provider-generation/keel --offline --max-workers=2 :codegen:website-http-mock:clean :codegen:website-http-mock:jar keelAccept keelUpdate :start:test: passed — 隔离 5cd6cd0 build/g3-site-final.log（先前并发重建同 JAR 时 ApplicationContextTest 缺类，改串行通过），实际 D:/code/only-workplace/qifu-website a3a3997 build/g3-actual.log：tree 相同，H2 + 真实 HTTP 全部4项通过，9 个绑定，旧 GeneratedHttpConfiguration 0，44 accepted，零更新/删除/抑制，git diff 无变化。
- 已知限制: CLI 不生成或清理 Gradle 所有的历史输出；修改模型后由 keelGenerateSources 或 adapter 编译清理。
- 已知限制: 官网没有独立角色授权表；核验的是现有 Actor 清除、租户和异常语义，没有新增鉴权。缺 Actor 和非法配置仍由现有应用返回 500。

## 阻塞项

_无。_

## 风险与跳过的工作

_未报告风险。_

## 之前的迭代

| 目标周期 | 迭代 | 尝试 | 结果 | 未解决项 | 摘要 | 完成时间 |
| ---: | ---: | ---: | --- | --- | --- | --- |
| 1 | 1 | 1 | pass | — | 独立验收 A1–A3 全部通过。复用已匹配的真实检查并只读核对源码、报告和 Analyzer 图；未重复运行构建，未访问真实数据库，未提交结果或推进状态。 | 2026-12-13T05:21:41.078Z |



## 结论

独立验收 A1–A3 全部通过。复用已匹配的真实检查并只读核对源码、报告和 Analyzer 图；未重复运行构建，未访问真实数据库，未提交结果或推进状态。
