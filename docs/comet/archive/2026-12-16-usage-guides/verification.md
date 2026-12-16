---
generated_from_state_version: 1
---

# 验证

## 当前结果

- 结果: **已归档**
- 验证情况: **已完成检查，验证结果已确认**
- 目标周期: 1
- 迭代: 1
- 验证器尝试次数: 1
- 完成时间: 2026-12-16T00:18:52+08:00
- 摘要: 公开操作入口与实际脚手架、生成计划及可执行源码示例一致。

## 验收

| 编号 | 结果 | 来源 | 验收项 | 原因 |
| --- | --- | --- | --- | --- |
| A15 | passed | brief.md | 公开入口：校正中英文 README 及使用路径，验证 keel new、插件配置、可执行示例和产物位置。消除已退役的独立官方模板指引，保留生产仍使用的 cap4k 路径。区分源码演示、实际发布与未验证能力，不做教材重写。 | 从源代码创建并更新独立五模块工程，FirstSliceTest 2/2、两次结构验证无漂移。真实 new、render 和 keelPlan 对照插件别名、配置及产物位置，不宣称正式制品冷启动。 |

## 检查

| Agent 报告的检查 | 结果 | 执行与证据 | 验收项 | 执行原因 |
| --- | --- | --- | --- | --- |
| pwsh -File generator/examples/first-web-jpa/check.ps1 | passed | 子树根执行，源码 CLI 和本地候选构建成功，模型漂移与合并断言通过，两次 verify 均 drift=[]，FirstSliceTest 2/2 通过。日志 build/a15-slice.log。 | A15 | — |
| keel new --help; keel new --project build/shop-api; keel render --project build/shop-api --out build/shop-render | passed | 子树根使用 installDist 的 CLI 0.6.0-dev。五模块、版本目录、插件别名及业务版本已核对，keel.yaml 与插件文档一致，生成 build/shop-render/build/keel/views/schema.sql。 | A15 | — |
| build/shop-api/gradlew.bat -p build/shop-api -I generator/examples/first-web-jpa/candidate.gradle -Dcandidate.repo=build/functional-repo keelPlan --max-workers=2 --offline | passed | 子树根传入仓库内候选绝对路径；build/shop-api/build/keel/plan.json 为 SUCCEEDED，初始 items 为空。未验证正式制品冷启动或独立消费工程。 | A15 | — |
| analyze.ps1 -Base HEAD; git diff --cached --check; 公开入口与生产路径核对 | passed | 提交前直接影响 projection.public-docs，无传递项。核对 Cap4kIrGenerationExtension.kt、EndpointRpcRouteResolver.kt，保留 build/cap4k-code-analysis 与 /cap4k/endpoints/rpc。父 Change 的 single-mainline-publishing 目标规格已使用 keel new，未改已接受规格。 | A15 | — |
| export-capability-contract-facts.ps1; validate-capability-contract.ps1; validate-current-runtime-facts.ps1; validate-keel-skills.ps1; test-development.ps1; test-capability-contract.ps1; test-pr-workflow.ps1 | passed | 子树根按 verification.md 以 build/keel/capability-contract-facts.json 核对公开引用及能力事实。首次契约测试因隔离副本缺少 value-binding 的三个链接目标失败，补齐测试输入后通过，未放宽校验。 | A15 | — |
| 候选 e4661a82 独立复核 | passed | 核对 README 双语、new 与插件文档、测试夹具补齐的三项链接输入及仍在使用的 cap4k 路径。未改放宽校验；git diff --check 通过。 | A15 | — |

### Builder 报告的证据

以下为 Builder 报告，不等同于 Runtime 检查凭据或独立验收结果。


## 阻塞项

_无。_

## 风险与跳过的工作

_未报告风险。_

## 之前的迭代

_没有之前的迭代。_



## 结论

公开操作入口与实际脚手架、生成计划及可执行源码示例一致。
