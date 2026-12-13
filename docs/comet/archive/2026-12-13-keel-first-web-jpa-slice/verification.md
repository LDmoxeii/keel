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
- 完成时间: 2026-12-13T04:38:21.300Z
- 摘要: 独立只读核验候选 2d77857d，A1–A7 全部通过。复用匹配的子项和父级实测，交叉核对实现、脚本与日志；未重复运行构建，未访问真实数据库，未将禁用测试计为通过。

## 验收

| 编号 | 结果 | 来源 | 验收项 | 原因 |
| --- | --- | --- | --- | --- |
| A1 | passed | brief.md | 以无 PATH 的 Windows/Unix 指令运行候选 CLI 的 --version 和 new；说明参数、Gradle 业务版本和固定布局，无需先构建业务工程。 | Windows 和 Unix 均有真实发行脚本显式路径运行证据；文档说明参数派生、固定五模块及根 Gradle 业务版本，无需预构建业务工程。 |
| A2 | passed | brief.md | new --help/-h 在无 --project 时 stdout/0 且不写文件；无效参数拒绝，非空目录无覆盖。 | new 独立帮助分支在项目解析之前处理 --help/-h；既有测试及双平台冒烟证明 stdout/0、不写文件，非法参数及非空目标退出 2 且不覆盖。 |
| A3 | passed | brief.md | 普通 Handler 用正确 import/短名，重名时类型无歧义；TODO 与手写逻辑不变。 | Planner 根据发布类型身份选择短名或限定名，模板仅在需要时导入，并统一用于父接口和方法；冲突编译、TODO 与手写更新回归通过。 |
| A4 | passed | brief.md | UUID7 和其他可达受管目录分支缩进正确，语义不变。 | 受管目录模板的 allocateTarget、validateTarget 及多行绑定按结构缩进；UUID7 和其他分支的渲染、生成树及编译检查通过，保留已有语义。 |
| A5 | passed | brief.md | 同一模型含聚合时在无 aggregate 启用键时生成完整基础产物，空模型无聚合输出。 | 模型源由 hasAggregates 决定 aggregate 激活，非模型源保留原合同；显式与隐式配置产物一致，空模型零聚合，实际冷启动模型生成成功。 |
| A6 | passed | brief.md | 起步工程模块依赖归属可观察，清理后重新生成的托管源码参与 Gradle 编译，应用使用 S*.predicate、adapter 可编译 typed Binding。 | domain 对外提供 JPA API 和版本约束，adapter 直接依赖 HTTP API，start 引入 HTTP/JPA starter；清理后五模块实际重新编译，覆盖 SCatalogItem.predicate 和 typed Binding。 |
| A7 | passed | brief.md | 父级联验：无 PATH → 空目录 new → 加模型 → 清理、生成并编译 → 启动命中明确注册的 Handler；不用手补依赖、不用兄弟仓或预览搬运、不依赖 G3。 | 父级 fixture 使用显式 CLI、空目录 new、模型及 update、隔离候选仓和 clean :start:test；随机端口 H2 测试实际通过，断言 POST 返回 200 及 handler:command:probe，未手补依赖、搬运预览或依赖 G3。 |

## 检查

| Agent 报告的检查 | 结果 | 执行与证据 | 验收项 | 执行原因 |
| --- | --- | --- | --- | --- |
| installDist; Windows/Unix explicit CLI --version, new, help and invalid-input smoke | passed | 复用 cli-onboarding aa7fb234 独立验收；核对 docs/public/commands/new.md 和 KeelCli.kt。双平台显式启动脚本、帮助、非法参数及非空目录保护均有对应证据。 | A1, A2 | — |
| EndpointHandlerCompileFunctionalTest; KeelRegenerationTest; DesignEndpointArtifactPlannerTest; PebbleArtifactRendererTest | passed | 复用 kotlin-template-quality 84b285c7；核对 DesignEndpointHandlerArtifactPlanner.kt、endpoint_handler.kt.peb、managed_field_catalog.kt.peb 的身份选择和缩进。 | A3, A4 | — |
| WebJpaScaffoldTest; PipelinePluginTest; KeelAgentSnapshotFunctionalTest; clean build keelPlan keelAgentSnapshot | passed | 复用 web-jpa-scaffolding 98f6fb9f，502 passed、13 disabled 不计通过；核对 DefaultPipelineRunner.kt 的模型聚合判断及各模块 Gradle 模板依赖。 | A5, A6 | — |
| Gradle combined CLI, regeneration, endpoint compile and managed-field renderer regression | passed | 复用集成检查，核实主工作树 build/parent-evidence/combined-tests.log:310 BUILD SUCCESSFUL；集成候选 HEAD 2d77857d 与 Runtime candidateCommit 一致。 | A1, A2, A3, A4, A5, A6 | — |
| WebJpaScaffoldTest; ScaffoldTest; git check-ignore | passed | 复用脚手架及生成目录忽略检查；build/parent-evidence/archetype-test.log:165 BUILD SUCCESSFUL。 | A5, A6, A7 | — |
| pwsh -NoProfile -File generator/examples/first-web-jpa/check.ps1 | passed | 复用父级冷启动实测；核对 fixture 脚本、ItemBindings.kt、ItemPredicate.kt、FirstSliceTest.kt。build/parent-evidence/first-slice-check.log:617-679 显示清理、五模块编译及 start:test 成功；TEST-example.slice.FirstSliceTest.xml 显示随机端口 64163，1 passed、0 skipped、0 failures、0 errors。 | A1, A3, A4, A5, A6, A7 | — |

### Builder 报告的证据

以下为 Builder 报告，不等同于 Runtime 检查凭据或独立验收结果。

- Git Bash sh ./gradlew :generator:keel-generator-cli:installDist; keel --version; keel new -h/--help; Windows and Unix new + invalid input smoke: passed — D:/code/only-workplace/keel/.worktrees/keel-first-web-jpa-slice-integration（复用项见对应 Child 目录，父级证据另保存在 C:/Users/LD_moxeii/.codex/worktrees/keel-first-web-jpa-slice/keel/build/parent-evidence）：cli-onboarding aa7fb234 独立复验通过，Git Bash 从干净源码树取发行版，Windows 与 Unix 显式路径查版本并创建五模块，非法和非空退出 2，无覆盖。复用子项证据。
- EndpointHandlerCompileFunctionalTest, KeelRegenerationTest, DesignEndpointArtifactPlannerTest and PebbleArtifactRendererTest: passed — D:/code/only-workplace/keel/.worktrees/keel-first-web-jpa-slice-integration（复用项见对应 Child 目录，父级证据另保存在 C:/Users/LD_moxeii/.codex/worktrees/keel-first-web-jpa-slice/keel/build/parent-evidence）：kotlin-template-quality 84b285c7 独立验收通过，覆盖发布身份、短名冲突、TODO、手写更新和多类目录缩进及编译。
- WebJpaScaffoldTest; PipelinePluginTest; KeelAgentSnapshotFunctionalTest; clean build keelPlan keelAgentSnapshot: passed — D:/code/only-workplace/keel/.worktrees/keel-first-web-jpa-slice-integration（复用项见对应 Child 目录，父级证据另保存在 C:/Users/LD_moxeii/.codex/worktrees/keel-first-web-jpa-slice/keel/build/parent-evidence）：web-jpa-scaffolding 98f6fb9f 独立验收通过，空模型零聚合，显式与隐式产物一致；502 tests passed / 13 disabled（不计通过），五模块依赖、空项目、SInvoice.predicate、typed Binding 实际编译及新鲜 plan。
- ./gradlew.bat :generator:keel-generator-gradle-plugin:test --tests '*KeelRegenerationTest*matches expected tree*' --tests '*EndpointHandlerCompileFunctionalTest' :generator:keel-generator-renderer-pebble:test --tests '*PebbleArtifactRendererTest*managed field catalog*' --tests '*PebbleArtifactRendererTest*endpoint handler*' :generator:keel-generator-cli:test --offline --max-workers=2 --console=plain: passed — D:/code/only-workplace/keel/.worktrees/keel-first-web-jpa-slice-integration（复用项见对应 Child 目录，父级证据另保存在 C:/Users/LD_moxeii/.codex/worktrees/keel-first-web-jpa-slice/keel/build/parent-evidence）：在本地汇总的 S2、M1、G2 基础上合成三个子项；实查生成树 30 项中 2 个 Handler 和受管目录格式变更，含 S2 的 deleteAuthority，保留 M1 Unit；更新快照后原断言及 CLI 回归通过。build/combined-tests.log。
- ./gradlew.bat --offline --max-workers=2 :generator:keel-generator-cli:test --tests '*WebJpaScaffoldTest' --tests '*ScaffoldTest'; git check-ignore -v build/keel/regeneration/pending/current adapter/build/generated/keel/main/kotlin/Example.kt: passed — D:/code/only-workplace/keel/.worktrees/keel-first-web-jpa-slice-integration（复用项见对应 Child 目录，父级证据另保存在 C:/Users/LD_moxeii/.codex/worktrees/keel-first-web-jpa-slice/keel/build/parent-evidence）：实测冷启动工程补足 .gitignore 后根与模块 build/ 均不入库，脚手架测试通过，build/archetype-test.log。
- pwsh -NoProfile -File generator/examples/first-web-jpa/check.ps1: passed — D:/code/only-workplace/keel/.worktrees/keel-first-web-jpa-slice-integration（复用项见对应 Child 目录，父级证据另保存在 C:/Users/LD_moxeii/.codex/worktrees/keel-first-web-jpa-slice/keel/build/parent-evidence）：外置候选仓真实验证通过：无 PATH 分发脚本 → new → 最小聚合、Command、HTTP → update → clean 重生成 → 五模块编译，application 使用 SCatalogItem.predicate。随机端口内存 H2 上 POST /catalog/items 得到 200 且 code=handler:command:probe，确认显式 Binding、Handler 和 Mediator 分发；未修改 Gradle 依赖、未用兄弟仓。build/first-slice-check.log 和 TEST-example.slice.FirstSliceTest.xml，1 passed。
- 已知限制: Unix 脚本用 Windows Git Bash 验证，父级用 Windows PowerShell 7。此切片验证显式 Binding；普通 HTTP 自动绑定归 G3。

## 阻塞项

_无。_

## 风险与跳过的工作

_未报告风险。_

## 之前的迭代

| 目标周期 | 迭代 | 尝试 | 结果 | 未解决项 | 摘要 | 完成时间 |
| ---: | ---: | ---: | --- | --- | --- | --- |
| 1 | 1 | 1 | pass | — | 独立只读核验候选 2d77857d，A1–A7 全部通过。复用匹配的子项和父级实测，交叉核对实现、脚本与日志；未重复运行构建，未访问真实数据库，未将禁用测试计为通过。 | 2026-12-13T04:38:21.300Z |



## 结论

独立只读核验候选 2d77857d，A1–A7 全部通过。复用匹配的子项和父级实测，交叉核对实现、脚本与日志；未重复运行构建，未访问真实数据库，未将禁用测试计为通过。
